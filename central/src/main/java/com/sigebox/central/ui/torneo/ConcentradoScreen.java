package com.sigebox.central.ui.torneo;

import com.sigebox.central.service.ConcentradoImport;
import com.sigebox.central.service.TorneoService.EstadoFila;
import com.sigebox.central.service.TorneoService.Fila;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Skeleton;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.torneo.Concentrado;
import com.sigebox.core.torneo.FilaConcentrado;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Concentrado (spec 011 §A, DESIGN §7.7): subir el {@code .xlsx}, revisar cada fila con sus observaciones, corregirla
 * en un panel lateral o descartarla, y crear las divisiones con las filas listas. Receta «flujo»: un paso a la vez.
 * Registra también la entrada «Torneo» del evento ({@link #TORNEO}), que lleva aquí sin divisiones y a Divisiones con
 * ellas. Todo cambio pasa por {@code TorneoService}, que lo deja en la bitácora.
 */
public final class ConcentradoScreen {

    public static final String ID = "concentrado";
    /** La entrada «Torneo» de la barra del evento. */
    public static final String TORNEO = "torneo";

    private static final String BLOQUEADO = "Ya hay llaves bloqueadas: los cambios van a mano en Divisiones.";

    private enum Filtro { TODAS, POR_REVISAR, APARTADAS, DESCARTADAS }

    private final TorneoQuery query;
    private final Consumer<String> go;
    private final TorneoQuery.Dialogos dialogos;
    private final Executor lecturas;

    private final PageHeader header = new PageHeader("Concentrado").eyebrow("Torneo");
    private final Label next = Ui.next("Sube el concentrado del evento.");
    private final VBox body = new VBox(16);
    private final Label status = Ui.support("");
    private final VBox tabla = new VBox(0);
    private final TextField buscar = new TextField();
    private Runnable rehacerTabla = () -> { };

    private String error;
    private boolean leyendo;
    private Integer editando;
    /** La mesa está capturando una fila nueva a mano (DSK-129). */
    private boolean agregando;
    private Filtro filtro = Filtro.TODAS;
    private boolean compacto;

    public ConcentradoScreen(TorneoQuery query, Consumer<String> go, TorneoQuery.Dialogos dialogos,
            Executor lecturas) {
        this.query = query;
        this.go = go;
        this.dialogos = dialogos;
        this.lecturas = lecturas;
    }

    /** Registra «Torneo», Concentrado y Divisiones con los diálogos de la app; el archivo se lee en segundo plano. */
    public static void register(Screens<Node> screens, TorneoQuery query, Consumer<String> go) {
        register(screens, query, go, TorneoQuery.DIALOGOS, LiveRefresh.BACKGROUND, DivisionesScreen.EDITOR);
    }

    /** Igual, con diálogos y lector propios (las pruebas pasan respuestas fijas y leen en el mismo hilo). */
    public static void register(Screens<Node> screens, TorneoQuery query, Consumer<String> go,
            TorneoQuery.Dialogos dialogos, Executor lecturas) {
        register(screens, query, go, dialogos, lecturas, DivisionesScreen.soloNombreYClub(dialogos));
    }

    /** Como el anterior, con el diálogo de editar un inscrito de Divisiones (DSK-129). */
    private static void register(Screens<Node> screens, TorneoQuery query, Consumer<String> go,
            TorneoQuery.Dialogos dialogos, Executor lecturas, DivisionesScreen.Editor editor) {
        screens.register(TORNEO, "Torneo", () -> torneo(query, go, dialogos, lecturas, editor));
        screens.register(ID, "Concentrado", () -> new ConcentradoScreen(query, go, dialogos, lecturas).build());
        DivisionesScreen.register(screens, query, go, dialogos, editor);
    }

    /** La entrada «Torneo»: con divisiones, Divisiones; si no, el Concentrado (vacío invita a subirlo). */
    static Node torneo(TorneoQuery query, Consumer<String> go, TorneoQuery.Dialogos dialogos, Executor lecturas,
            DivisionesScreen.Editor editor) {
        boolean divisiones;
        try {
            divisiones = query.evento().map(query::conDivisiones).orElse(false);
        } catch (RuntimeException e) {
            divisiones = true; // Divisiones dice que no se pudo leer y deja reintentar
        }
        return divisiones ? new DivisionesScreen(query, go, dialogos, LlaveScreen::motivoDeDesbloquear,
                editor).build()
                : new ConcentradoScreen(query, go, dialogos, lecturas).build();
    }

    Node build() {
        // En la misma línea que los filtros, como en Divisiones: el rótulo va dentro del campo (v7, receta 22).
        buscar.setPromptText("Buscar");
        buscar.setAccessibleText("Buscar por nombre o club");
        buscar.getStyleClass().add("concentrado-buscar");
        buscar.setMinWidth(110);
        buscar.setPrefWidth(240);
        // Buscar solo rehace la tabla: el campo no pierde el foco.
        buscar.textProperty().addListener((o, a, b) -> rehacerTabla.run());
        // Lo que pasó con la última acción va arriba: al final de una tabla larga nadie lo lee.
        status.visibleProperty().bind(status.textProperty().isNotEmpty());
        status.managedProperty().bind(status.visibleProperty());
        var root = new VBox(16, header, next, status, body);
        root.getStyleClass().addAll("torneo-concentrado", "concentrado-v7");
        draw();
        return root;
    }

    private void draw() {
        var evento = query.evento().orElse(null);
        if (evento == null) {
            header.action(null);
            Ui.next(next, "Crea el evento en Evento.");
            body.getChildren().setAll(Ui.card(Ui.cardTitle("Aún no hay evento."),
                    Ui.support("El concentrado se sube dentro de un evento.")));
            return;
        }
        if (leyendo) {
            header.action(null);
            Ui.next(next, "Espera a que termine de leer el archivo.");
            var cifras = Skeleton.block(600, 120);
            body.getChildren().setAll(cifras, Skeleton.lines(8), Ui.support("Leyendo el archivo…"));
            return;
        }
        var filas = query.torneo().filas(evento);
        boolean bloqueadas = query.hayBloqueadas(evento);
        if (filas.isEmpty()) {
            vacio(evento);
        } else {
            revision(evento, filas, bloqueadas);
        }
    }

    private void vacio(String evento) {
        var subir = roja(error == null ? "Subir concentrado" : "Subir otro archivo");
        subir.setGraphic(icono("arrow-up", "on-primary"));
        subir.setOnAction(e -> subir());
        header.action(subir);
        Ui.next(next, "Sube el concentrado del evento.");
        var vacio = Ui.card(Ui.cardTitle("Aún no hay concentrado."),
                Ui.support("Un .xlsx con NOMBRE COMPLETO, ALCALDIA/CLUB, RAMA, CATEGORIA y DIVISION, de hasta 5 MB y "
                        + "5 000 filas."));
        var aMano = Ui.secondary("Agregar a mano");
        aMano.setOnAction(e -> agregar());
        vacio.getChildren().add(aMano);
        var nodos = new ArrayList<Node>();
        if (error != null) {
            nodos.add(aviso(error));
        }
        nodos.add(agregando ? panelNueva(evento) : vacio);
        body.getChildren().setAll(nodos);
    }

    private void revision(String evento, List<Fila> filas, boolean bloqueadas) {
        long listas = filas.stream().filter(f -> f.estado() == EstadoFila.OK && f.observaciones().isEmpty()).count();
        long revisar = filas.stream().filter(TorneoQuery::porRevisar).count();
        long apartadas = filas.stream().filter(f -> f.estado() == EstadoFila.APARTADA).count();
        long descartadas = filas.stream().filter(f -> f.estado() == EstadoFila.DESCARTADA).count();
        int crear = TorneoQuery.divisionesACrear(filas);

        // Encabezado: una principal y a lo más una secundaria (DESIGN §5.12).
        var subir = error == null ? Ui.secondary("Subir otro archivo") : roja("Subir otro archivo");
        subir.setOnAction(e -> subir());
        var avisos = new VBox(4);
        avisos.setAlignment(Pos.CENTER_RIGHT);
        Button principal;
        if (bloqueadas) {
            subir.setDisable(true);
            principal = Ui.primary("Ir a Divisiones");
            principal.setOnAction(e -> go.accept(DivisionesScreen.ID));
            avisos.getChildren().add(Ui.why(BLOQUEADO, subir));
        } else {
            principal = error == null ? roja(crearTexto(crear)) : Ui.secondary(crearTexto(crear));
            principal.setDisable(crear == 0);
            principal.setOnAction(e -> crear(evento));
            avisos.getChildren().add(Ui.why("No hay filas listas.", principal));
            if (apartadas > 0 && crear > 0) {
                avisos.getChildren().add(Ui.support(apartadas == 1 ? "1 fila apartada no entra hasta corregirla."
                        : apartadas + " filas apartadas no entran hasta corregirlas."));
            }
        }
        var acciones = new HBox(8, subir, principal);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        header.action(new VBox(6, acciones, avisos));
        ((VBox) header.actionNode()).setAlignment(Pos.CENTER_RIGHT);

        if (bloqueadas) {
            Ui.next(next, "Haz los cambios a mano en Divisiones.");
        } else if (crear == 0) {
            Ui.next(next, "Corrige las filas apartadas o sube otro archivo.");
        } else if (revisar + apartadas > 0) {
            Ui.next(next, "Revisa las filas marcadas y crea las divisiones.");
        } else {
            Ui.next(next, "Crea las divisiones.");
        }

        // Con el panel de la fila abierto la tabla cede ancho: el buscador baja y se ocultan club, rama y categoría.
        agregando = agregando && !bloqueadas;
        compacto = agregando || editando != null && !bloqueadas
                && filas.stream().anyMatch(f -> f.fila() == editando);
        var cifras = new HBox(compacto ? 8 : 16, cifra(listas, "filas listas"), cifra(revisar, "por revisar"),
                cifra(apartadas, "apartadas"));
        Pane filtros = compacto ? new FlowPane(8, 8) : new HBox(8);
        if (filtros instanceof HBox h) {
            h.setAlignment(Pos.CENTER_LEFT);
        } else {
            ((FlowPane) filtros).setPrefWrapLength(260); // con el panel abierto caben en dos renglones
        }
        filtros.getChildren().addAll(chip(Filtro.TODAS, "Todas " + filas.size()),
                chip(Filtro.POR_REVISAR, "Por revisar " + revisar), chip(Filtro.APARTADAS, "Apartadas " + apartadas),
                chip(Filtro.DESCARTADAS, "Descartadas " + descartadas));
        filtros.getChildren().forEach(c -> ((Region) c).setMinWidth(Region.USE_PREF_SIZE));
        Node barra;
        if (compacto) {
            barra = new VBox(8, filtros, buscar);
        } else {
            var b = new HBox(8, filtros, Ui.grow(), buscar);
            if (!bloqueadas) {
                var agregar = Ui.secondary("Agregar fila");
                agregar.setGraphic(icono("plus", null));
                agregar.setMinWidth(Region.USE_PREF_SIZE);
                agregar.setOnAction(e -> agregar());
                b.getChildren().add(agregar);
            }
            b.setAlignment(Pos.CENTER_LEFT);
            barra = b;
        }

        rehacerTabla = () -> filas(evento, filas, bloqueadas);
        rehacerTabla.run();
        barra.getStyleClass().add("concentrado-barra");
        var lista = new VBox(barra, encabezados(), tabla);
        lista.getStyleClass().add("concentrado-tabla");
        var principalCol = new VBox(16, cifras, lista);
        HBox.setHgrow(principalCol, Priority.ALWAYS);
        var nodos = new ArrayList<Node>();
        if (error != null) {
            nodos.add(aviso(error));
        }
        var fila = editando == null ? null
                : filas.stream().filter(f -> f.fila() == editando).findFirst().orElse(null);
        if (agregando) {
            nodos.add(new HBox(16, principalCol, panelNueva(evento)));
        } else if (fila != null && !bloqueadas) {
            var panel = panel(evento, fila);
            nodos.add(new HBox(16, principalCol, panel));
        } else {
            editando = null;
            nodos.add(principalCol);
        }
        body.getChildren().setAll(nodos);
    }

    private static String crearTexto(int n) {
        return n == 1 ? "Crear 1 división" : "Crear " + n + " divisiones";
    }

    private void filas(String evento, List<Fila> filas, boolean bloqueadas) {
        var texto = Concentrado.normalizar(buscar.getText());
        Predicate<Fila> pasa = switch (filtro) {
            case TODAS -> f -> true;
            case POR_REVISAR -> TorneoQuery::porRevisar;
            case APARTADAS -> f -> f.estado() == EstadoFila.APARTADA;
            case DESCARTADAS -> f -> f.estado() == EstadoFila.DESCARTADA;
        };
        var rows = new ArrayList<Node>();
        for (var f : filas) {
            if (pasa.test(f) && (texto.isEmpty() || f.nombre().contains(texto) || f.club().contains(texto))) {
                rows.add(row(evento, f, filas, bloqueadas));
            }
        }
        if (rows.isEmpty()) {
            var nada = Ui.support("Ninguna fila con ese filtro.");
            nada.getStyleClass().add("concentrado-nada");
            rows.add(nada);
        }
        tabla.getChildren().setAll(rows);
    }

    /** El encabezado de una columna, en mayúsculas como en Divisiones (v7 §5.5). */
    private static Label eyebrow(String texto) {
        return Ui.support(texto.toUpperCase(java.util.Locale.ROOT));
    }

    /** El final de cada renglón mide lo mismo con menú, sin él y en los encabezados: las columnas quedan alineadas. */
    private static Node lugarDelMenu(Node... menu) {
        var lugar = new StackPane(menu);
        lugar.setMinWidth(42);
        lugar.setMaxWidth(42);
        return lugar;
    }

    private Node encabezados() {
        var h = linea(eyebrow("#"), eyebrow("Nombre"), eyebrow("Club"), eyebrow("Rama"), eyebrow("Categoría"),
                eyebrow("Peso"), eyebrow("Estado"));
        h.getChildren().add(lugarDelMenu());
        h.setMinHeight(32);
        h.getStyleClass().add("concentrado-columnas");
        return h;
    }

    private Node row(String evento, Fila f, List<Fila> todas, boolean bloqueadas) {
        var line = linea(Ui.body(String.valueOf(f.fila())), Ui.body(TorneoQuery.bonito(f.nombre())),
                Ui.body(TorneoQuery.bonito(f.club())), Ui.body(TorneoQuery.bonito(f.rama())),
                Ui.body(TorneoQuery.bonito(f.categoria())), Ui.body(f.peso().isEmpty() ? "—" : f.peso()), estado(f));
        boolean editable = !bloqueadas && f.estado() != EstadoFila.DESCARTADA;
        if (editable) {
            var menu = new ActionMenu("Más acciones de la fila " + f.fila());
            menu.add("Editar", () -> editar(f.fila()));
            menu.separator();
            menu.add("Descartar fila", () -> act(() -> {
                query.torneo().descartar(evento, f.fila());
                return "Fila " + f.fila() + " descartada. Sigue a la vista, fuera de las divisiones.";
            }));
            menu.add("Quitar fila", () -> quitar(evento, f));
            line.getChildren().add(lugarDelMenu(menu));
        } else {
            line.getChildren().add(lugarDelMenu());
        }
        var box = new VBox(2, line);
        for (var o : TorneoQuery.observaciones(f, todas)) {
            var bajoElNombre = new HBox(observacion(o));
            bajoElNombre.setPadding(new javafx.geometry.Insets(0, 0, 6, compacto ? 32 : 52));
            box.getChildren().add(bajoElNombre);
        }
        box.getStyleClass().add("cartelera-row");
        line.setMinHeight(44);
        box.setMinHeight(Region.USE_PREF_SIZE); // la observación nunca se encima con la fila de abajo
        box.setAccessibleText("Fila " + f.fila());
        if (editable) {
            box.setOnMouseClicked(e -> {
                if (!(e.getTarget() instanceof Node n && esMenu(n))) {
                    editar(f.fila());
                }
            });
        }
        return box;
    }

    private static boolean esMenu(Node n) {
        for (var x = n; x != null; x = x.getParent()) {
            if (x instanceof ActionMenu) {
                return true;
            }
        }
        return false;
    }

    /** Una línea de la tabla: número, nombre (crece), club, rama, categoría, peso y estado. */
    private HBox linea(Node numero, Label nombre, Label club, Label rama, Label categoria, Label peso,
            Node estado) {
        ancho(numero, compacto ? 24 : 40);
        ancho(club, 150);
        ancho(rama, 80);
        ((Region) rama).setMinWidth(72); // «Femenil» y «Varonil» completas a 1100 px
        ancho(categoria, 110);
        ((Region) categoria).setMinWidth(88); // su encabezado completo a 1100 px (DSK-150)
        ancho(peso, 56);
        ancho(estado, 120);
        if (estado instanceof Region r) {
            r.setMinWidth(120);
        }
        // El nombre se ve completo, en dos renglones si hace falta (DSK-129); con el panel abierto manda él.
        for (var n : List.of(club, rama, categoria, peso)) {
            n.setVisible(!compacto);
            n.setManaged(!compacto);
        }
        nombre.setMinWidth(60);
        nombre.setPrefWidth(200);
        nombre.setMaxWidth(Double.MAX_VALUE);
        nombre.setWrapText(true);
        nombre.setMinHeight(Region.USE_PREF_SIZE);
        HBox.setHgrow(nombre, Priority.ALWAYS);
        var h = new HBox(compacto ? 8 : 12, numero, nombre, club, rama, categoria, peso, estado);
        h.setAlignment(Pos.CENTER_LEFT);
        h.setMinHeight(44);
        return h;
    }

    private static void ancho(Node n, double w) {
        if (n instanceof Region r) {
            r.setMinWidth(Math.min(w, 40));
            r.setPrefWidth(w);
            r.setMaxWidth(w);
        }
        if (n instanceof Label l) {
            l.setWrapText(false);
        }
    }

    /** El estado con punto y texto (v7 §5.6): lista en verde, por revisar en ámbar, apartada y descartada en gris. */
    private static Node estado(Fila f) {
        String texto;
        String clase;
        if (f.estado() == EstadoFila.DESCARTADA) {
            texto = "Descartada";
            clase = "fuera";
        } else if (f.estado() == EstadoFila.APARTADA) {
            texto = "Apartada";
            clase = "fuera";
        } else if (f.observaciones().isEmpty()) {
            texto = "Lista";
            clase = "lista";
        } else {
            texto = "Por revisar";
            clase = "revisar";
        }
        var punto = new Region();
        punto.getStyleClass().addAll("concentrado-punto", clase);
        var l = new Label(texto, punto);
        l.getStyleClass().add("concentrado-estado");
        l.setGraphicTextGap(8);
        l.setMinWidth(Region.USE_PREF_SIZE);
        var box = new HBox(l);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** Panel de 420 px a la derecha para corregir una fila (v7, receta 22). */
    private Node panel(String evento, Fila f) {
        var campos = new Campos(f);
        var guardar = Ui.primary("Guardar fila");
        guardar.setOnAction(e -> act(() -> {
            query.torneo().corregir(evento, campos.cruda(f.fila()));
            editando = null;
            return "Fila " + f.fila() + " corregida.";
        }));
        var observaciones = new VBox(4);
        for (var o : TorneoQuery.observaciones(f, query.torneo().filas(evento))) {
            var l = observacion(o);
            observaciones.getChildren().add(l);
        }
        return lateral("Fila " + f.fila(), observaciones, campos, guardar);
    }

    /** El mismo panel, vacío, para una fila nueva. Si falta algo, lo dice ahí y lo escrito se queda (DSK-129). */
    private Node panelNueva(String evento) {
        var campos = new Campos(null);
        var fallo = Ui.body("");
        fallo.setGraphic(icono("circle-alert", null));
        fallo.setGraphicTextGap(8);
        var fallos = new VBox(fallo);
        fallos.setVisible(false);
        fallos.setManaged(false);
        var guardar = Ui.primary("Guardar fila");
        guardar.setOnAction(e -> {
            try {
                var f = campos.cruda(0);
                var nueva = query.torneo().agregarFila(evento, f.nombre(), f.club(), f.rama(), f.categoria(), f.peso());
                agregando = false;
                error = null;
                filtro = Filtro.TODAS;
                status.setText("Fila " + nueva.fila() + " agregada.");
                draw();
            } catch (RuntimeException ex) {
                fallo.setText(mensaje(ex));
                fallos.setVisible(true);
                fallos.setManaged(true);
            }
        });
        Platform.runLater(campos.nombre::requestFocus);
        return lateral("Fila nueva", fallos, campos, guardar);
    }

    private Node lateral(String titulo, Node avisos, Campos campos, Button guardar) {
        var cancelar = Ui.secondary("Cancelar");
        cancelar.setOnAction(e -> {
            editando = null;
            agregando = false;
            draw();
        });
        var panel = new VBox(12, Ui.cardTitle(titulo), avisos,
                Ui.field("Nombre", "Ej. Ana Pérez", campos.nombre),
                Ui.field("Alcaldía o club", "Ej. Club Norte", campos.club), Ui.field("Rama", campos.rama),
                Ui.field("Categoría", "Ej. Sub 15", campos.categoria), Ui.field("Peso", "Ej. +80", campos.peso),
                new HBox(8, guardar, cancelar));
        panel.getStyleClass().add("concentrado-panel");
        panel.setMinWidth(380); // a 1100 px cede un poco: sin desplazamiento horizontal
        panel.setPrefWidth(420);
        panel.setMaxWidth(420);
        return panel;
    }

    /** Los cinco datos de una fila, para corregirla o para capturar una nueva ({@code null}). */
    private static final class Campos {

        private final TextField nombre = new TextField();
        private final TextField club = new TextField();
        private final ComboBox<String> rama = new ComboBox<>();
        private final TextField categoria = new TextField();
        private final TextField peso = new TextField();

        Campos(Fila f) {
            Concentrado.RAMAS.stream().sorted().map(TorneoQuery::bonito).forEach(rama.getItems()::add);
            rama.setPromptText("Ej. Femenil");
            rama.setMaxWidth(Double.MAX_VALUE);
            if (f != null) {
                nombre.setText(TorneoQuery.bonito(f.nombre()));
                club.setText(TorneoQuery.bonito(f.club()));
                rama.setValue(f.rama().isEmpty() ? null : TorneoQuery.bonito(f.rama()));
                categoria.setText(TorneoQuery.bonito(f.categoria()));
                peso.setText(f.peso());
            }
        }

        FilaConcentrado cruda(int fila) {
            return FilaConcentrado.cruda(fila, nombre.getText(), club.getText(), rama.getValue(), categoria.getText(),
                    peso.getText());
        }
    }

    private void agregar() {
        agregando = true;
        editando = null;
        status.setText("");
        draw();
    }

    /** Quita la fila de la lista (a diferencia de «Descartar fila», deja de verse), con confirmación. */
    private void quitar(String evento, Fila f) {
        if (dialogos.confirmar("Quitar fila", "La fila " + f.fila() + ", " + TorneoQuery.bonito(f.nombre())
                + ", sale del concentrado. «Descartar fila» la deja a la vista, fuera de las divisiones.", "Quitar")) {
            act(() -> {
                query.torneo().quitarFila(evento, f.fila());
                return "Fila " + f.fila() + " quitada.";
            });
        }
    }

    private void editar(int fila) {
        editando = fila;
        agregando = false;
        draw();
    }

    private Button chip(Filtro f, String texto) {
        var b = new Button(texto);
        b.getStyleClass().add("filtro-chip");
        if (f == filtro) {
            b.getStyleClass().add("activo");
        }
        b.setOnAction(e -> {
            filtro = f;
            draw();
        });
        return b;
    }

    /** Una de las tres cifras (v7 §5.4): el número grande y su leyenda. */
    private static VBox cifra(long n, String texto) {
        var num = new Label(String.valueOf(n));
        num.getStyleClass().add("concentrado-numero");
        var box = new VBox(0, num, Ui.support(texto));
        box.getStyleClass().add("concentrado-cifra");
        HBox.setHgrow(box, Priority.ALWAYS);
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    /** La acción principal de la pantalla, la única roja (v7 §10). */
    private static Button roja(String texto) {
        var b = Ui.primary(texto);
        b.getStyleClass().add("accion-principal");
        return b;
    }

    /** Aviso de atención (archivo rechazado, v7 §5.14): ícono y el arreglo, en ámbar, nunca en rojo. */
    private static Node aviso(String mensaje) {
        var l = Ui.body(mensaje);
        l.setGraphic(icono("circle-alert", null));
        l.setGraphicTextGap(10);
        var box = new HBox(l);
        box.getStyleClass().add("concentrado-aviso");
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** Lo que hay que revisar de una fila, con su ícono. */
    private static Label observacion(String texto) {
        var l = Ui.body(texto);
        l.getStyleClass().add("concentrado-observacion");
        l.setGraphic(icono("circle-alert", null));
        l.setGraphicTextGap(8);
        return l;
    }

    private static Node icono(String nombre, String clase) {
        var i = Icons.icon(nombre, 18);
        if (clase != null) {
            i.getStyleClass().add(clase);
        }
        return i;
    }

    /** Elige el archivo y lo lee fuera del hilo de JavaFX; mientras, skeleton. Un rechazo no cambia nada. */
    private void subir() {
        var evento = query.evento().orElse(null);
        if (evento == null) {
            return;
        }
        var owner = body.getScene() == null ? null : body.getScene().getWindow();
        var archivo = dialogos.archivo(owner).orElse(null);
        if (archivo == null) {
            return;
        }
        leyendo = true;
        agregando = false;
        status.setText("");
        draw();
        lecturas.execute(() -> {
            String fallo;
            try {
                query.torneo().subir(evento, archivo);
                fallo = null;
            } catch (ConcentradoImport.Rechazo ex) {
                fallo = ex.getMessage();
            } catch (RuntimeException ex) {
                fallo = mensaje(ex);
            }
            var f = fallo;
            enFx(() -> {
                leyendo = false;
                error = f;
                editando = null;
                filtro = Filtro.TODAS;
                draw();
            });
        });
    }

    private void crear(String evento) {
        if (query.conDivisiones(evento) && !dialogos.confirmar("Crear divisiones",
                "Las divisiones y los inscritos de ahora se reemplazan con los del concentrado.", "Crear divisiones")) {
            return;
        }
        try {
            var hechas = query.torneo().confirmar(evento);
            status.setText(hechas.size() == 1 ? "1 división creada." : hechas.size() + " divisiones creadas.");
            go.accept(DivisionesScreen.ID);
        } catch (RuntimeException ex) {
            status.setText(mensaje(ex));
            draw();
        }
    }

    private void act(java.util.function.Supplier<String> cambio) {
        try {
            status.setText(cambio.get());
        } catch (RuntimeException ex) {
            status.setText(mensaje(ex));
        }
        draw();
    }

    /** El mensaje de un error para la mesa, con mayúscula inicial y punto. */
    static String mensaje(RuntimeException ex) {
        var m = ex.getMessage() == null ? "No se pudo hacer el cambio" : ex.getMessage().strip();
        m = m.isEmpty() ? m : m.substring(0, 1).toUpperCase(Locale.ROOT) + m.substring(1);
        return m.endsWith(".") ? m : m + ".";
    }

    private static void enFx(Runnable r) {
        if (Platform.isFxApplicationThread()) {
            r.run();
        } else {
            Platform.runLater(r);
        }
    }
}
