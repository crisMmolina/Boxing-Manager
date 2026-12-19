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
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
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

    private final PageHeader header = new PageHeader("Concentrado");
    private final Label next = Ui.next("Sube el concentrado del evento.");
    private final VBox body = new VBox(16);
    private final Label status = Ui.support("");
    private final VBox tabla = new VBox(0);
    private final TextField buscar = new TextField();
    private VBox busca;
    private Runnable rehacerTabla = () -> { };

    private String error;
    private boolean leyendo;
    private Integer editando;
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
        register(screens, query, go, TorneoQuery.DIALOGOS, LiveRefresh.BACKGROUND);
    }

    /** Igual, con diálogos y lector propios (las pruebas pasan respuestas fijas y leen en el mismo hilo). */
    public static void register(Screens<Node> screens, TorneoQuery query, Consumer<String> go,
            TorneoQuery.Dialogos dialogos, Executor lecturas) {
        screens.register(TORNEO, "Torneo", () -> torneo(query, go, dialogos, lecturas));
        screens.register(ID, "Concentrado", () -> new ConcentradoScreen(query, go, dialogos, lecturas).build());
        DivisionesScreen.register(screens, query, go, dialogos);
    }

    /** La entrada «Torneo»: con divisiones, Divisiones; si no, el Concentrado (vacío invita a subirlo). */
    static Node torneo(TorneoQuery query, Consumer<String> go, TorneoQuery.Dialogos dialogos, Executor lecturas) {
        boolean divisiones;
        try {
            divisiones = query.evento().map(query::conDivisiones).orElse(false);
        } catch (RuntimeException e) {
            divisiones = true; // Divisiones dice que no se pudo leer y deja reintentar
        }
        return divisiones ? new DivisionesScreen(query, go, dialogos).build()
                : new ConcentradoScreen(query, go, dialogos, lecturas).build();
    }

    Node build() {
        buscar.setPromptText("Ej. Ana Pérez");
        busca = Ui.field("Buscar", buscar);
        busca.setPrefWidth(240);
        // Buscar solo rehace la tabla: el campo no pierde el foco.
        buscar.textProperty().addListener((o, a, b) -> rehacerTabla.run());
        var root = new VBox(16, header, next, body, status);
        root.getStyleClass().add("torneo-concentrado");
        draw();
        return root;
    }

    private void draw() {
        var evento = query.evento().orElse(null);
        if (evento == null) {
            header.context(null).action(null);
            Ui.next(next, "Crea el evento en Evento.");
            body.getChildren().setAll(Ui.card(Ui.cardTitle("Aún no hay evento."),
                    Ui.support("El concentrado se sube dentro de un evento.")));
            return;
        }
        header.context(query.nombreEvento(evento) + " · Concentrado");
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
            vacio();
        } else {
            revision(evento, filas, bloqueadas);
        }
    }

    private void vacio() {
        var subir = error == null ? Ui.primary("Subir concentrado") : Ui.primary("Subir otro archivo");
        subir.setGraphic(icono("arrow-up", "on-primary"));
        subir.setOnAction(e -> subir());
        header.action(subir);
        Ui.next(next, "Sube el concentrado del evento.");
        var vacio = Ui.card(Ui.cardTitle("Aún no hay concentrado."),
                Ui.support("Un .xlsx con NOMBRE COMPLETO, ALCALDIA/CLUB, RAMA, CATEGORIA y DIVISION, de hasta 5 MB y "
                        + "5 000 filas."));
        body.getChildren().setAll(error == null ? List.of(vacio) : List.of(aviso(error), vacio));
    }

    private void revision(String evento, List<Fila> filas, boolean bloqueadas) {
        long listas = filas.stream().filter(f -> f.estado() == EstadoFila.OK && f.observaciones().isEmpty()).count();
        long revisar = filas.stream().filter(TorneoQuery::porRevisar).count();
        long apartadas = filas.stream().filter(f -> f.estado() == EstadoFila.APARTADA).count();
        long descartadas = filas.stream().filter(f -> f.estado() == EstadoFila.DESCARTADA).count();
        int crear = TorneoQuery.divisionesACrear(filas);

        // Encabezado: una principal y a lo más una secundaria (DESIGN §5.12).
        var subir = error == null ? Ui.secondary("Subir otro archivo") : Ui.primary("Subir otro archivo");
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
            principal = error == null ? Ui.primary(crearTexto(crear)) : Ui.secondary(crearTexto(crear));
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

        var cifras = Ui.card(new HBox(48, cifra(listas, "filas listas", true), cifra(revisar, "por revisar", false),
                cifra(apartadas, "apartadas", false)));
        var filtros = new HBox(8);
        filtros.setAlignment(Pos.CENTER_LEFT);
        filtros.getChildren().addAll(chip(Filtro.TODAS, "Todas " + filas.size()),
                chip(Filtro.POR_REVISAR, "Por revisar " + revisar), chip(Filtro.APARTADAS, "Apartadas " + apartadas),
                chip(Filtro.DESCARTADAS, "Descartadas " + descartadas));
        filtros.getChildren().forEach(c -> ((Region) c).setMinWidth(Region.USE_PREF_SIZE));
        // Con el panel de la fila abierto la tabla cede ancho: el buscador baja y se ocultan club, rama y categoría.
        compacto = editando != null && !bloqueadas
                && filas.stream().anyMatch(f -> f.fila() == editando);
        Node barra;
        if (compacto) {
            barra = new VBox(8, filtros, busca);
        } else {
            var b = new HBox(12, filtros, Ui.grow(), busca);
            b.setAlignment(Pos.BOTTOM_LEFT);
            barra = b;
        }

        rehacerTabla = () -> filas(evento, filas, bloqueadas);
        rehacerTabla.run();
        var lista = new VBox(12, barra, encabezados(), tabla);
        var principalCol = new VBox(16, cifras, lista);
        HBox.setHgrow(principalCol, Priority.ALWAYS);
        var nodos = new ArrayList<Node>();
        if (error != null) {
            nodos.add(aviso(error));
        }
        var fila = editando == null ? null
                : filas.stream().filter(f -> f.fila() == editando).findFirst().orElse(null);
        if (fila != null && !bloqueadas) {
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
            rows.add(Ui.support("Ninguna fila con ese filtro."));
        }
        tabla.getChildren().setAll(rows);
    }

    private Node encabezados() {
        var h = linea(Ui.support("#"), Ui.support("Nombre"), Ui.support("Club"), Ui.support("Rama"),
                Ui.support("Categoría"), Ui.support("Peso"), Ui.support("Estado"));
        var slot = new Region();
        slot.setMinWidth(36);
        h.getChildren().add(slot);
        h.setMinHeight(32);
        h.setPadding(new javafx.geometry.Insets(0, 14, 0, 14)); // como el relleno de las filas (.cartelera-row)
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
            line.getChildren().add(menu);
        } else {
            var slot = new Region();
            slot.setMinWidth(36);
            line.getChildren().add(slot);
        }
        var box = new VBox(2, line);
        for (var o : TorneoQuery.observaciones(f, todas)) {
            var l = Ui.body(o);
            l.setGraphic(icono("circle-alert", null));
            l.setGraphicTextGap(8);
            l.setPadding(new javafx.geometry.Insets(0, 0, 0, 52));
            box.getChildren().add(l);
        }
        box.getStyleClass().add("cartelera-row");
        box.setMinHeight(44);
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
        ancho(numero, 40);
        ancho(club, 150);
        ancho(rama, 90);
        ancho(categoria, 150);
        ancho(peso, 56);
        ancho(estado, 120);
        if (estado instanceof Region r) {
            r.setMinWidth(120);
        }
        for (var n : List.of(club, rama, categoria)) {
            n.setVisible(!compacto);
            n.setManaged(!compacto);
        }
        nombre.setMinWidth(60);
        nombre.setPrefWidth(200);
        nombre.setMaxWidth(Double.MAX_VALUE);
        nombre.setWrapText(false);
        HBox.setHgrow(nombre, Priority.ALWAYS);
        var h = new HBox(12, numero, nombre, club, rama, categoria, peso, estado);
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

    private static Node estado(Fila f) {
        Label chip;
        if (f.estado() == EstadoFila.DESCARTADA) {
            chip = Ui.chip("Descartada", "neutral", null);
        } else if (f.estado() == EstadoFila.APARTADA) {
            chip = Ui.chip("Apartada", "neutral", null);
        } else if (f.observaciones().isEmpty()) {
            chip = Ui.chip("Lista", "success", "check");
        } else {
            chip = Ui.chip("Por revisar", "pending", "circle-alert");
        }
        chip.setMinWidth(Region.USE_PREF_SIZE);
        var box = new HBox(chip);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** Panel lateral de 420 px para corregir una fila (DESIGN §7.7, como la ayuda §5.8). */
    private Node panel(String evento, Fila f) {
        var nombre = new TextField(TorneoQuery.bonito(f.nombre()));
        var club = new TextField(TorneoQuery.bonito(f.club()));
        var rama = new ComboBox<String>();
        Concentrado.RAMAS.stream().sorted().map(TorneoQuery::bonito).forEach(rama.getItems()::add);
        rama.setValue(f.rama().isEmpty() ? null : TorneoQuery.bonito(f.rama()));
        rama.setPromptText("Ej. Femenil");
        rama.setMaxWidth(Double.MAX_VALUE);
        var categoria = new TextField(TorneoQuery.bonito(f.categoria()));
        var peso = new TextField(f.peso());
        var guardar = Ui.primary("Guardar fila");
        guardar.setOnAction(e -> act(() -> {
            query.torneo().corregir(evento, FilaConcentrado.cruda(f.fila(), nombre.getText(), club.getText(),
                    rama.getValue(), categoria.getText(), peso.getText()));
            editando = null;
            return "Fila " + f.fila() + " corregida.";
        }));
        var cancelar = Ui.secondary("Cancelar");
        cancelar.setOnAction(e -> {
            editando = null;
            draw();
        });
        var observaciones = new VBox(4);
        for (var o : TorneoQuery.observaciones(f, query.torneo().filas(evento))) {
            var l = Ui.body(o);
            l.setGraphic(icono("circle-alert", null));
            l.setGraphicTextGap(8);
            observaciones.getChildren().add(l);
        }
        var panel = new VBox(12, Ui.cardTitle("Fila " + f.fila()), observaciones,
                Ui.field("Nombre", "Ej. Ana Pérez", nombre), Ui.field("Alcaldía o club", "Ej. Club Norte", club),
                Ui.field("Rama", rama), Ui.field("Categoría", "Ej. Sub 15", categoria),
                Ui.field("Peso", "Ej. +80", peso), new HBox(8, guardar, cancelar));
        panel.getStyleClass().add("help-panel");
        panel.setMinWidth(420);
        panel.setPrefWidth(420);
        panel.setMaxWidth(420);
        return panel;
    }

    private void editar(int fila) {
        editando = fila;
        draw();
    }

    private Button chip(Filtro f, String texto) {
        var b = new Button(texto);
        b.getStyleClass().setAll("chip", f == filtro ? "pending" : "neutral");
        b.setOnAction(e -> {
            filtro = f;
            draw();
        });
        return b;
    }

    private static VBox cifra(long n, String texto, boolean grande) {
        var num = grande ? Ui.statBig(String.valueOf(n)) : Ui.numeral(String.valueOf(n), "neutral");
        if (!grande) {
            num.setStyle("-fx-font-size: 32px;");
        }
        var box = new VBox(0, num, Ui.support(texto));
        box.setAlignment(Pos.BOTTOM_LEFT);
        return box;
    }

    /** Aviso de error (archivo rechazado): ícono y el arreglo, sobre {@code surface_2}, nunca en rojo. */
    private static Node aviso(String mensaje) {
        var l = Ui.body(mensaje);
        l.setGraphic(icono("circle-alert", null));
        l.setGraphicTextGap(10);
        var box = new HBox(l);
        box.getStyleClass().addAll("card", "hero", "compact");
        box.setStyle("-fx-background-radius: 12px;");
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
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
