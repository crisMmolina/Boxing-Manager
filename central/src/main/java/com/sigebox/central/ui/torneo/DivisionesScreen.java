package com.sigebox.central.ui.torneo;

import com.sigebox.central.export.ReporteAvance;
import com.sigebox.central.export.ReporteLlave;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.service.TorneoService.Inscrito;
import com.sigebox.central.service.TorneoService.Paso;
import com.sigebox.central.service.TorneoService.Regla;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.Cifra;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.central.ui.torneo.TorneoQuery.AvanceDivision;
import com.sigebox.central.ui.torneo.TorneoQuery.Etapa;
import com.sigebox.central.ui.torneo.TorneoQuery.VistaDivision;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Concentrado;
import com.sigebox.core.torneo.Ronda;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Divisiones (spec 011 §A, DESIGN §7.8; v7 en docs/design/v7.md §8.14): las cuatro cifras del torneo y la tabla de
 * divisiones con su rama y categoría, sus inscritos, su estado con punto y su avance. Desde aquí se crean, renombran y
 * unen divisiones, se agregan, editan, mueven o dan de baja inscritos, y se desbloquea una llave con el diálogo de la
 * Llave (spec 012 §G). Receta «lista»: filas, no tarjetas.
 */
public final class DivisionesScreen {

    public static final String ID = "divisiones";

    /** Dónde se desbloquea (spec 012 §G): la llave, no esta pantalla. */
    static final String DONDE_DESBLOQUEAR = "Ábrela y usa ⋯ › Desbloquear sorteo";
    static final String BLOQUEADA = "La llave ya está bloqueada: desbloquéala para cambiar sus inscritos.";
    /** Sorteada y bloqueada: agregar y quitar siguen, con motivo (spec 011 §C). */
    static final String BLOQUEADA_CON_MOTIVO = "Llave bloqueada: agregar o quitar pide un motivo.";
    /** Desbloquear solo hace falta para otro sorteo, no para agregar o quitar. */
    static final String PARA_VOLVER_A_SORTEAR = "Para volver a sortear: ⋯ › Desbloquear sorteo.";
    /** Por qué «Editar» no deja elegir otra división (DSK-129). */
    static final String SIN_CAMBIO_DE_DIVISION =
            "La llave ya está bloqueada: aquí se corrigen el nombre y el club. Para cambiar de división usa ⋯.";
    /** La entrada del menú ⋯ que desbloquea la llave de la división (DSK-107). */
    static final String DESBLOQUEAR = "Desbloquear sorteo";

    private static final String FOCO = "-fx-border-color: -sg-accent; -fx-border-width: 2px; -fx-border-radius: 8px;"
            + " -fx-padding: 10px 18px 10px 18px;"; // el borde ocupa 2 px: el contenido no se mueve

    /** Anchos de las columnas de la tabla: la de la división crece y las demás son fijas. */
    private static final double COL_INSCRITOS = 90;
    private static final double COL_ESTADO = 115;
    private static final double COL_AVANCE = 250;
    private static final double COL_MENU = 40;
    /** Hueco entre columnas de la fila y de su encabezado: 12 px, para que el nombre quepa a 1100 px. */
    private static final double COL_HUECO = 12;
    /** Ancho mínimo del buscador de la barra de filtros. */
    private static final double BUSCAR_MIN = 180;

    private enum Filtro { TODAS, VARONIL, FEMENIL, SIN_SORTEAR, EN_CURSO, TERMINADAS }

    private final TorneoQuery query;
    private final Consumer<String> go;
    private final TorneoQuery.Dialogos dialogos;
    /** Pide el motivo para desbloquear una llave; vacío si la mesa cancela. El mismo diálogo de la Llave (DSK-097). */
    private final Supplier<Optional<String>> pedirMotivoDesbloqueo;

    private final PageHeader header = new PageHeader("Divisiones");
    private final Label next = Ui.next("Abre una división para sortear su llave.");
    private final VBox body = new VBox(16);
    private final Label status = Ui.support("");
    private final VBox lista = new VBox();
    private final TextField buscar = new TextField();
    private final Set<Long> abiertas = new HashSet<>();
    private Filtro filtro = Filtro.TODAS;
    /** «Más filtros» muestra En curso y Terminadas, que siguen aquí detrás de los cuatro de la maqueta. */
    private boolean masFiltros;
    private final Editor editor;
    private String evento;
    private List<VistaDivision> ultimas;
    private Map<Long, AvanceDivision> avances = Map.of();

    public DivisionesScreen(TorneoQuery query, Consumer<String> go, TorneoQuery.Dialogos dialogos) {
        this(query, go, dialogos, LlaveScreen::motivoDeDesbloquear);
    }

    /** Como el público; las pruebas pasan el diálogo del motivo para desbloquear la llave (DSK-107). */
    DivisionesScreen(TorneoQuery query, Consumer<String> go, TorneoQuery.Dialogos dialogos,
            Supplier<Optional<String>> pedirMotivoDesbloqueo) {
        this(query, go, dialogos, pedirMotivoDesbloqueo, soloNombreYClub(dialogos));
    }

    /** Lo que la mesa corrigió de un inscrito: nombre, club y la división en la que queda. */
    record Edicion(String nombre, String club, long divisionId) {}

    /** El diálogo «Editar inscrito»; {@code motivo} dice por qué no se cambia de división, o {@code null} si se puede. */
    @FunctionalInterface
    interface Editor {
        Optional<Edicion> editar(String nombre, String club, Division actual, List<Division> otras, String motivo);
    }

    /** El editor de quien solo tiene {@link TorneoQuery.Dialogos}: nombre y club; la división queda como está. */
    static Editor soloNombreYClub(TorneoQuery.Dialogos dialogos) {
        return (nombre, club, actual, otras, motivo) -> dialogos.inscrito("Editar inscrito", nombre, club)
                .map(r -> new Edicion(r[0], r[1], actual.id()));
    }

    /** El editor de la app: el {@link Formulario} en un modal. */
    static final Editor EDITOR = (nombre, club, actual, otras, motivo) -> {
        var formulario = new Formulario(nombre, club, actual, otras, motivo);
        return new Modal("Editar inscrito", formulario.nodo(), "Guardar").mostrar() ? Optional.of(formulario.edicion())
                : Optional.empty();
    };

    /**
     * Nombre, club y división de un inscrito. La división se elige entre las que no están bloqueadas; si no se puede
     * cambiar, se lee como texto y {@code motivo} dice por qué.
     */
    static final class Formulario {

        private final TextField nombre;
        private final TextField club;
        private final ComboBox<String> division = new ComboBox<>();
        private final List<Division> opciones = new ArrayList<>();
        private final VBox nodo;

        Formulario(String nombre, String club, Division actual, List<Division> otras, String motivo) {
            this.nombre = new TextField(nombre);
            this.club = new TextField(club);
            opciones.add(actual);
            opciones.addAll(otras);
            opciones.forEach(d -> division.getItems().add(TorneoQuery.titulo(d)));
            division.getSelectionModel().selectFirst();
            division.setMaxWidth(Double.MAX_VALUE);
            var apoyo = Ui.support(motivo != null ? motivo
                    : "Rama, categoría y peso. Si la suya no está, créala con «Nueva división».");
            apoyo.setWrapText(true);
            nodo = new VBox(12, Ui.field("Nombre", "Ej. Ana Pérez", this.nombre),
                    Ui.field("Alcaldía o club", "Ej. Club Norte", this.club),
                    new VBox(4, motivo == null ? Ui.field("División", division)
                            : new VBox(4, Ui.support("División"), Ui.body(TorneoQuery.titulo(actual))), apoyo));
        }

        Node nodo() {
            return nodo;
        }

        Edicion edicion() {
            return new Edicion(nombre.getText(), club.getText(),
                    opciones.get(Math.max(0, division.getSelectionModel().getSelectedIndex())).id());
        }
    }

    /** Como el anterior; las pruebas pasan el diálogo de editar con división (DSK-129). */
    DivisionesScreen(TorneoQuery query, Consumer<String> go, TorneoQuery.Dialogos dialogos,
            Supplier<Optional<String>> pedirMotivoDesbloqueo, Editor editor) {
        this.query = query;
        this.go = go;
        this.dialogos = dialogos;
        this.pedirMotivoDesbloqueo = pedirMotivoDesbloqueo;
        this.editor = editor;
    }

    /** Registra Divisiones con {@code dialogos} y el diálogo de editar un inscrito (en la app, {@link #EDITOR}). */
    static void register(Screens<Node> screens, TorneoQuery query, Consumer<String> go,
            TorneoQuery.Dialogos dialogos, Editor editor) {
        screens.register(ID, "Divisiones", () -> new DivisionesScreen(query, go, dialogos,
                LlaveScreen::motivoDeDesbloquear, editor).build());
    }

    /** Registra Divisiones con {@code dialogos} ({@link TorneoQuery#DIALOGOS} en la app). */
    public static void register(Screens<Node> screens, TorneoQuery query, Consumer<String> go,
            TorneoQuery.Dialogos dialogos) {
        screens.register(ID, "Divisiones", () -> new DivisionesScreen(query, go, dialogos).build());
    }

    Node build() {
        buscar.setPromptText("Buscar división o inscrito");
        buscar.setAccessibleText("Buscar división o inscrito");
        buscar.getStyleClass().add("divisiones-buscar");
        buscar.textProperty().addListener((o, a, b) -> {
            if (ultimas != null) {
                llenar(ultimas);
            }
        });
        header.eyebrow("Torneo · Concentrado › Divisiones");
        // Lo que pasó con la última acción va arriba: al final de una tabla larga nadie lo lee.
        status.visibleProperty().bind(status.textProperty().isNotEmpty());
        status.managedProperty().bind(status.visibleProperty());
        var root = new VBox(16, header, next, status, body);
        root.getStyleClass().addAll("torneo-divisiones", "divisiones-v7");
        draw();
        return root;
    }

    private void draw() {
        List<VistaDivision> vistas;
        try {
            evento = query.evento().orElse(null);
            vistas = evento == null ? List.of() : query.divisiones(evento);
        } catch (RuntimeException ex) {
            error();
            return;
        }
        ultimas = vistas;
        var porId = new HashMap<Long, AvanceDivision>();
        if (evento != null) {
            vistas.forEach(v -> porId.put(v.division().id(), query.avance(evento, v)));
        }
        avances = porId;
        if (evento == null) {
            header.context(null).action(null);
            Ui.next(next, "Crea el evento en Evento.");
            body.getChildren().setAll(Ui.card(Ui.cardTitle("Aún no hay evento."),
                    Ui.support("Las divisiones salen del concentrado de un evento.")));
            return;
        }
        int inscritos = vistas.stream().mapToInt(v -> v.inscritos().size()).sum();
        header.context(query.nombreEvento(evento) + " · " + (vistas.size() == 1 ? "1 división" : vistas.size()
                + " divisiones") + " · " + TorneoQuery.inscritos(inscritos));
        if (vistas.isEmpty()) {
            var subir = principal("Subir concentrado");
            subir.setOnAction(e -> go.accept(ConcentradoScreen.ID));
            header.action(subir);
            Ui.next(next, "Sube el concentrado del evento.");
            body.getChildren().setAll(Ui.card(Ui.cardTitle("Aún no hay divisiones. Salen del concentrado."),
                    Ui.support("Al revisar el concentrado, «Crear divisiones» arma una por cada rama, categoría y "
                            + "peso.")));
            return;
        }
        var nueva = noSeCorta(principal("Nueva división"));
        nueva.setGraphic(icono("plus", "sobre-principal"));
        nueva.setOnAction(e -> nuevaDivision());
        var concentrado = noSeCorta(Ui.secondary("Ver concentrado"));
        concentrado.setOnAction(e -> go.accept(ConcentradoScreen.ID));
        // DSK-084: el avance del evento se descarga desde aquí, en PDF o Excel.
        var avance = noSeCorta(Ui.secondary("Avance del evento"));
        avance.setOnAction(e -> descargarEvento());
        var acciones = new HBox(8, avance, concentrado, nueva);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        header.action(acciones);
        Ui.next(next, "Abre una división para sortear su llave.");

        llenar(vistas);
        var tabla = new VBox(barra(), columnas(), lista);
        tabla.getStyleClass().add("divisiones-tabla");
        body.getChildren().setAll(cifras(TorneoQuery.cifras(vistas, avances)), tabla);
    }

    /** «No se pudieron leer las divisiones.»: la lista que ya estaba a la vista no se vacía. */
    private void error() {
        var reintentar = Ui.secondary("Reintentar");
        reintentar.setOnAction(e -> draw());
        var l = Ui.body("No se pudieron leer las divisiones.");
        l.setGraphic(icono("circle-alert", null));
        l.setGraphicTextGap(10);
        var aviso = new HBox(12, l, Ui.grow(), reintentar);
        aviso.getStyleClass().addAll("card", "hero", "compact");
        aviso.setStyle("-fx-background-radius: 12px;");
        aviso.setAlignment(Pos.CENTER_LEFT);
        Ui.next(next, "Reintenta leer las divisiones.");
        if (ultimas == null) {
            header.action(null);
            body.getChildren().setAll(aviso);
        } else {
            body.getChildren().add(0, aviso);
        }
    }

    /** La acción principal de la pantalla: roja (v7 §5.3, la única de la pantalla). */
    /** Un botón de encabezado o de filtro que no se encoge: su texto entero, aunque la barra se estreche (v7 §8.2). */
    private static Button noSeCorta(Button b) {
        b.setMinWidth(Region.USE_PREF_SIZE);
        return b;
    }

    private static Button principal(String texto) {
        var b = new Button(texto);
        b.getStyleClass().add("accion-principal");
        return b;
    }

    // ---------------------------------------------------------------- cifras, filtros y columnas

    /** Las cuatro cifras del torneo (v7 §5.4): el número en ExtraBold con su leyenda debajo. */
    private static Node cifras(TorneoQuery.Cifras c) {
        cargarFuentes();
        var fila = new HBox(16, cifra(c.divisiones(), "división", "divisiones"),
                cifra(c.inscritos(), "inscrito", "inscritos"),
                cifra(c.bloqueadas(), "llave bloqueada", "llaves bloqueadas"),
                cifra(c.campeones(), "campeón", "campeones"));
        fila.getStyleClass().add("divisiones-cifras");
        return fila;
    }

    /**
     * {@link Cifra} mide su celda con Montserrat ExtraBold y guarda el ancho por tamaño: sin la fuente cargada la primera
     * medida sale con la de reserva y la cifra más ancha ya no cabe (se pinta en blanco). La app carga las fuentes al
     * arrancar; esto lo asegura también fuera de ella.
     */
    private static synchronized void cargarFuentes() {
        if (!fuentesCargadas) {
            Theme.loadFonts();
            fuentesCargadas = true;
        }
    }

    private static boolean fuentesCargadas;

    private static Node cifra(int n, String singular, String plural) {
        var leyenda = new Label(n == 1 ? singular : plural);
        leyenda.getStyleClass().add("cifra-leyenda");
        var tarjeta = new VBox(0, new Cifra(String.valueOf(n), 44), leyenda);
        tarjeta.getStyleClass().add("divisiones-cifra");
        tarjeta.setAccessibleText(n + " " + leyenda.getText());
        tarjeta.setMinWidth(0);
        tarjeta.setPrefWidth(0);
        tarjeta.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(tarjeta, Priority.ALWAYS);
        return tarjeta;
    }

    /**
     * El buscador y los filtros por rama y estado. En curso y Terminadas quedan detrás de «Más filtros»; con él abierto
     * van en una segunda fila, para que ningún control se corte ni se encime en la tarjeta de 1100 px.
     */
    private Node barra() {
        buscar.setMaxWidth(Double.MAX_VALUE);
        buscar.setMinWidth(BUSCAR_MIN);
        HBox.setHgrow(buscar, Priority.ALWAYS);
        masFiltros = masFiltros || filtro == Filtro.EN_CURSO || filtro == Filtro.TERMINADAS;
        var mas = noSeCorta(new Button());
        mas.getStyleClass().add("filtro-mas");
        var fila = new HBox(8, buscar, chip(Filtro.TODAS, "Todas"), chip(Filtro.VARONIL, "Varonil"),
                chip(Filtro.FEMENIL, "Femenil"), mas);
        fila.setAlignment(Pos.CENTER_LEFT);
        // Con la segunda fila abierta, los tres estados van juntos ahí y el buscador recupera su ancho (DSK-150).
        var sinSortear = chip(Filtro.SIN_SORTEAR, "Sin sortear");
        var segunda = new HBox(8, chip(Filtro.EN_CURSO, "En curso"), chip(Filtro.TERMINADAS, "Terminadas"));
        segunda.setAlignment(Pos.CENTER_LEFT);
        var barra = new VBox(8, fila, segunda);
        barra.getStyleClass().add("divisiones-barra");
        barra.setAlignment(Pos.CENTER_LEFT);
        Runnable pintar = () -> {
            mas.setText(masFiltros ? "Menos filtros" : "Más filtros");
            fila.getChildren().remove(sinSortear);
            segunda.getChildren().remove(sinSortear);
            segunda.getChildren().forEach(c -> mostrar(c, masFiltros));
            if (masFiltros) {
                segunda.getChildren().add(0, sinSortear);
            } else {
                fila.getChildren().add(fila.getChildren().indexOf(mas), sinSortear);
            }
            mostrar(segunda, masFiltros);
        };
        mas.setOnAction(e -> {
            masFiltros = !masFiltros;
            pintar.run();
        });
        pintar.run();
        return barra;
    }

    private static void mostrar(Node n, boolean si) {
        n.setVisible(si);
        n.setManaged(si);
    }

    private Button chip(Filtro f, String texto) {
        var b = noSeCorta(new Button(texto));
        b.getStyleClass().addAll("filtro-chip", f == filtro ? "activo" : "inactivo");
        b.setOnAction(e -> {
            filtro = f;
            draw();
        });
        return b;
    }

    /** El encabezado de las columnas, con los mismos anchos que cada fila. */
    private static Node columnas() {
        var division = columna("División", -1);
        var fila = new HBox(COL_HUECO, division, columna("Inscritos", COL_INSCRITOS), columna("Estado", COL_ESTADO),
                columna("Avance", COL_AVANCE), fijo(new Region(), COL_MENU));
        fila.getStyleClass().add("divisiones-columnas");
        return fila;
    }

    private static Label columna(String texto, double ancho) {
        var l = new Label(texto.toUpperCase(java.util.Locale.ROOT)); // eyebrow en mayúsculas (v7 §5.5)
        l.getStyleClass().add("divisiones-columna");
        if (ancho < 0) {
            HBox.setHgrow(l, Priority.ALWAYS);
            l.setMaxWidth(Double.MAX_VALUE);
        } else {
            fijo(l, ancho);
        }
        return l;
    }

    private static <T extends Region> T fijo(T n, double ancho) {
        n.setMinWidth(ancho);
        n.setPrefWidth(ancho);
        n.setMaxWidth(ancho);
        return n;
    }

    private boolean pasa(Filtro f, VistaDivision v) {
        var etapa = avances.get(v.division().id()).etapa();
        return switch (f) {
            case TODAS -> true;
            case VARONIL -> "varonil".equalsIgnoreCase(v.division().rama());
            case FEMENIL -> v.femenil();
            case SIN_SORTEAR -> etapa == Etapa.SIN_SORTEAR;
            case EN_CURSO -> etapa == Etapa.SORTEADA || etapa == Etapa.BLOQUEADA || etapa == Etapa.EN_CURSO;
            case TERMINADAS -> etapa == Etapa.TERMINADA;
        };
    }

    private void llenar(List<VistaDivision> vistas) {
        var texto = Concentrado.normalizar(buscar.getText());
        var grupos = new LinkedHashMap<String, List<VistaDivision>>();
        for (var v : vistas) {
            boolean coincide = texto.isEmpty() || Concentrado.normalizar(v.titulo()).contains(texto)
                    || v.inscritos().stream().anyMatch(i -> i.nombre().contains(texto));
            if (pasa(filtro, v) && coincide) {
                grupos.computeIfAbsent(v.grupo(), k -> new ArrayList<>()).add(v);
            }
        }
        var nodos = new ArrayList<Node>();
        if (grupos.isEmpty()) {
            var todas = Ui.secondary("Ver todas");
            todas.setOnAction(e -> {
                filtro = Filtro.TODAS;
                buscar.setText("");
                draw();
            });
            var vacio = new HBox(12, Ui.body(vacio()), todas);
            vacio.setAlignment(Pos.CENTER_LEFT);
            vacio.getStyleClass().add("divisiones-vacio");
            nodos.add(vacio);
        }
        grupos.forEach((grupo, suyas) -> {
            var titulo = new Label(grupo);
            titulo.getStyleClass().add("division-grupo");
            titulo.setMaxWidth(Double.MAX_VALUE);
            nodos.add(titulo);
            suyas.forEach(v -> nodos.add(fila(v)));
        });
        lista.getChildren().setAll(nodos);
    }

    private String vacio() {
        if (!buscar.getText().isBlank()) {
            return "Ninguna división con ese nombre.";
        }
        return switch (filtro) {
            case SIN_SORTEAR -> "Ninguna división sin sortear.";
            case EN_CURSO -> "Ninguna división en curso.";
            case TERMINADAS -> "Ninguna división terminada.";
            case VARONIL -> "Ninguna división varonil.";
            case FEMENIL -> "Ninguna división femenil.";
            case TODAS -> "Ninguna división.";
        };
    }

    // ---------------------------------------------------------------- filas

    private Node fila(VistaDivision v) {
        var d = v.division();
        var a = avances.get(d.id());
        boolean bloqueada = d.bloqueada();
        int n = v.inscritos().size();
        var nombre = new Label(v.titulo());
        nombre.getStyleClass().add("division-nombre");
        // Un nombre que se corta en la fila se lee completo al pasar el puntero.
        nombre.setTooltip(new Tooltip(v.titulo()));
        var llave = new Label(a.tamano() > 0 ? "Llave de " + a.tamano() : n == 0 ? "Sin inscritos" : "Sin combates");
        llave.getStyleClass().add("division-llave");
        boolean abierta = abiertas.contains(d.id());
        // DSK-129: los inscritos se abren desde la fila, sin pasar por ⋯.
        var ver = enlace(abierta ? "Ocultar" : "Ver inscritos",
                (abierta ? "Ocultar inscritos de " : "Ver inscritos de ") + v.titulo());
        ver.setStyle("-fx-min-height: 28px; -fx-padding: 0;"); // en el renglón bajo el nombre: la fila no crece
        llave.setMinWidth(Region.USE_PREF_SIZE);
        ver.setOnAction(e -> alternar(d.id()));
        var bajo = new HBox(12, llave, ver);
        bajo.setAlignment(Pos.CENTER_LEFT);
        var division = new VBox(2, nombre, bajo);
        division.setMinWidth(0);
        HBox.setHgrow(division, Priority.ALWAYS);
        var inscritos = new Label(TorneoQuery.inscritos(n));
        inscritos.getStyleClass().add("division-inscritos");
        var estado = estado(a.etapa());
        var menu = new ActionMenu("Más acciones de la división " + v.titulo());
        menu.add("Ver llave", () -> LlaveScreen.abrir(query, d.id(), go));
        menu.add(abierta ? "Ocultar inscritos" : "Ver inscritos", () -> alternar(d.id()));
        // DSK-084: la llave y el avance de la división se descargan en PDF o Excel (la extensión la elige la mesa).
        menu.add("Descargar llave", () -> descargar(v, true));
        menu.add("Descargar avance", () -> descargar(v, false));
        menu.separator();
        menu.add("Renombrar", () -> dialogos.nombre(v.titulo()).ifPresent(nuevo -> act(() -> {
            query.torneo().renombrarDivision(evento, d.id(), nuevo);
            return "División renombrada: " + nuevo.strip() + ".";
        })));
        var alAgregar = query.torneo().alAgregar(evento, d.id());
        menu.add("Agregar inscrito", () -> agregar(v, alAgregar)).setDisable(alAgregar.paso() == Paso.NO);
        if (alAgregar.paso() == Paso.NO) {
            // El motivo va bajo la entrada desactivada; si desbloquear es la salida, «Desbloquear sorteo» está abajo.
            menu.add(frase(alAgregar.porQue()), () -> { }).setDisable(true);
        }
        menu.add("Unir con otra división", () -> unir(v)).setDisable(bloqueada);
        menu.separator();
        // DSK-107: el mismo diálogo de la Llave (confirmación, motivo obligatorio, bitácora); con un resultado o una
        // pelea en vivo la entrada queda desactivada y la fila dice por qué.
        var sinDesbloqueo = TorneoQuery.motivoSinDesbloqueo(v, a);
        menu.add(DESBLOQUEAR, () -> desbloquear(v)).setDisable(sinDesbloqueo.isPresent());
        // El motivo va en el menú, bajo la entrada desactivada: así no se repite bajo cada fila de la lista.
        sinDesbloqueo.ifPresent(motivo -> menu.add(motivo, () -> { }).setDisable(true));
        var linea = new HBox(COL_HUECO, division, fijo(inscritos, COL_INSCRITOS), fijo(estado, COL_ESTADO),
                fijo(avance(v, a), COL_AVANCE), fijo(menu, COL_MENU));
        linea.setAlignment(Pos.CENTER_LEFT);
        linea.setMinHeight(48);
        var box = new VBox(4, linea);
        box.getStyleClass().add("cartelera-row");
        box.setAccessibleText(v.titulo() + ", " + TorneoQuery.inscritos(n) + ", " + textoDe(a.etapa()));
        // DSK-086 (DESIGN §7.8): la fila entera abre su Llave con clic o Enter; ⋯ › «Ver inscritos» la expande.
        box.setCursor(Cursor.HAND);
        box.setAccessibleHelp("Enter abre su llave.");
        box.setFocusTraversable(true);
        // Foco visible (DESIGN §7.9): anillo de 2 px `accent`, como el de los botones. Sigue al dueño del foco de la
        // escena (no a la ventana activa) y suelta la escena cuando la fila sale de ella.
        ChangeListener<Node> foco = (o, antes, dueno) -> box.setStyle(dueno == box ? FOCO : "");
        box.sceneProperty().addListener((o, antes, ahora) -> {
            if (antes != null) {
                antes.focusOwnerProperty().removeListener(foco);
            }
            if (ahora != null) {
                ahora.focusOwnerProperty().addListener(foco);
            }
        });
        box.setOnMouseClicked(e -> {
            if (!(e.getTarget() instanceof Node t && (esAccion(t, box) || t != box && enInscrito(t, box)))) {
                LlaveScreen.abrir(query, d.id(), go);
            }
        });
        box.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && !(e.getTarget() instanceof Node t && esAccion(t, box))) {
                e.consume();
                LlaveScreen.abrir(query, d.id(), go);
            }
        });
        if (bloqueada && v.estado() != TorneoQuery.EstadoDivision.EN_CURSO) {
            boolean sorteada = query.torneo().llave(evento, d.id()).filter(l -> l.semilla() != null).isPresent();
            var aviso = new HBox(8, aviso(sorteada ? BLOQUEADA_CON_MOTIVO : BLOQUEADA),
                    aviso(sorteada ? PARA_VOLVER_A_SORTEAR : DONDE_DESBLOQUEAR));
            box.getChildren().add(aviso);
        }
        // Al buscar a alguien por su nombre, su división muestra a quien coincide, aunque esté cerrada (DSK-129).
        var texto = Concentrado.normalizar(buscar.getText());
        var hallados = abierta || texto.isEmpty() ? List.<Inscrito>of()
                : v.inscritos().stream().filter(i -> i.nombre().contains(texto)).toList();
        hallados.forEach(i -> box.getChildren().add(inscrito(v, i)));
        if (abierta) {
            for (var i : v.inscritos()) {
                box.getChildren().add(inscrito(v, i));
            }
            if (v.inscritos().isEmpty()) {
                var l = Ui.support("Sin inscritos. Agrega uno desde ⋯.");
                l.setPadding(new Insets(0, 0, 0, 24));
                box.getChildren().add(l);
            }
        }
        return box;
    }

    private static Label aviso(String texto) {
        var l = new Label(texto);
        l.getStyleClass().add("division-aviso");
        return l;
    }

    private static String textoDe(Etapa e) {
        return switch (e) {
            case SIN_SORTEAR -> "Sin sortear";
            case SORTEADA -> "Sorteada";
            case BLOQUEADA -> "Bloqueada";
            case EN_CURSO -> "En curso";
            case TERMINADA -> "Terminada";
        };
    }

    /** Estado con punto (v7 §5.6): el punto de 8 px y su texto; nunca solo el color. */
    private static Region estado(Etapa e) {
        // La forma también distingue: círculo, aro (sorteada) y cuadrado (terminada); el tono solo no basta en oscuro.
        var punto = new Region();
        fijo(punto, 8);
        punto.setMinHeight(8);
        punto.setPrefHeight(8);
        punto.setMaxHeight(8);
        punto.getStyleClass().addAll("estado-punto", "etapa-" + e.name().toLowerCase(java.util.Locale.ROOT)
                .replace('_', '-'));
        // «En curso» es el único punto rojo fuera de la esquina (§10.1): su clase lleva «red», como la regla de color.
        if (e == Etapa.EN_CURSO) {
            punto.getStyleClass().add("punto-en-curso-red");
        }
        var texto = new Label(textoDe(e));
        texto.getStyleClass().add("estado-texto");
        var box = new HBox(8, punto, texto);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /**
     * El avance de la división: «—» sin sortear, «Falta bloquear», «0 de 3 · Por pelear» con la llave bloqueada, la
     * barra con «N de M · ronda» en curso y «Campeón: nombre» al terminar.
     */
    private Region avance(VistaDivision v, AvanceDivision a) {
        var box = new HBox(10);
        box.setAlignment(Pos.CENTER_LEFT);
        switch (a.etapa()) {
            case SIN_SORTEAR -> box.getChildren().add(texto("—"));
            case SORTEADA -> box.getChildren().add(texto("Falta bloquear"));
            case BLOQUEADA -> box.getChildren().add(texto(a.total() > 0
                    ? a.decididos() + " de " + a.total() + " · Por pelear" : "Por pelear"));
            case EN_CURSO -> {
                if (a.total() == 0) {
                    box.getChildren().add(texto("—"));
                    break;
                }
                var barra = new ProgressBar((double) a.decididos() / a.total());
                barra.getStyleClass().add("avance-barra");
                barra.setAccessibleText("Avance de " + v.titulo() + ": " + a.decididos() + " de " + a.total());
                fijo(barra, 120);
                box.getChildren().addAll(barra, texto(a.decididos() + " de " + a.total()
                        + (a.ronda() == null ? "" : " · " + a.ronda())));
            }
            case TERMINADA -> {
                var prefijo = new Label(v.femenil() ? "Campeona:" : "Campeón:");
                prefijo.getStyleClass().add("avance-campeon");
                box.getChildren().addAll(prefijo, texto(a.campeon()));
                if (a.tamano() == 0) {
                    // Un solo inscrito: no hay combates y el campeón es él (spec 011 §B).
                    var sin = new Label(v.femenil() ? "Campeona sin combates" : "Campeón sin combates");
                    sin.getStyleClass().add("division-llave");
                    var dos = new VBox(2, box, sin);
                    dos.setMinWidth(0);
                    return dos;
                }
            }
        }
        return box;
    }

    private static Label texto(String s) {
        var l = new Label(s);
        l.getStyleClass().add("avance-texto");
        return l;
    }

    /** Desbloquea la llave con el diálogo de la Llave: confirma qué pasa, pide el motivo y lo deja en la bitácora. */
    private void desbloquear(VistaDivision v) {
        var motivo = pedirMotivoDesbloqueo.get();
        if (motivo.isEmpty() || motivo.get().isBlank()) {
            return;
        }
        act(() -> {
            query.torneo().desbloquear(evento, v.division().id(), motivo.get().strip());
            return "Llave desbloqueada: " + v.titulo() + ". Quedó sorteada, sin bloquear.";
        });
    }

    /** «entra en un descanso» → «Entra en un descanso.» */
    private static String frase(String porQue) {
        return Character.toUpperCase(porQue.charAt(0)) + porQue.substring(1) + ".";
    }

    /**
     * Avisa qué le pasa a la llave antes de un cambio de inscritos (spec 011 §C) y, si está bloqueada, pide el motivo.
     * Vacío si la mesa cancela; {@code ""} si no hacía falta motivo.
     */
    private Optional<String> avisar(String titulo, String texto, String accion, boolean siempre, Regla... reglas) {
        boolean conMotivo = Stream.of(reglas).anyMatch(r -> r.paso() == Paso.CON_MOTIVO);
        var avisos = Stream.of(reglas).filter(r -> r.paso() != Paso.LIBRE).map(r -> frase(r.porQue())).distinct()
                .collect(Collectors.joining(" "));
        if (avisos.isEmpty() && !siempre) {
            return Optional.of("");
        }
        var todo = (texto + " " + avisos).strip();
        return conMotivo ? dialogos.motivo(titulo, todo, accion)
                : dialogos.confirmar(titulo, todo, accion) ? Optional.of("") : Optional.empty();
    }

    /** «Agregar inscrito»: sus datos y, si la división ya está sorteada, qué le pasa a la llave. */
    private void agregar(VistaDivision v, Regla regla) {
        dialogos.inscrito("Agregar inscrito", "", "").ifPresent(r -> {
            var nombre = TorneoQuery.bonito(r[0]);
            avisar("Agregar a " + nombre, "", "Agregar", false, regla).ifPresent(motivo -> act(() -> {
                query.torneo().agregarInscrito(evento, v.division().id(), r[0], r[1], motivo);
                return "Inscrito agregado a " + v.titulo() + "." + despues(v, regla);
            }));
        });
    }

    /** Lo que sigue después del cambio: volver a sortear, o dónde se ve. */
    private static String despues(VistaDivision v, Regla regla) {
        return switch (regla.paso()) {
            case VOLVER_A_SORTEAR -> " Vuelve a sortear " + v.titulo() + ".";
            case CON_MOTIVO -> " La llave y Sesiones ya tienen el cambio.";
            default -> "";
        };
    }

    /** Pasa al inscrito a {@code destino} con las reglas de quitar en la suya y de agregar en la otra. */
    private void mover(VistaDivision v, Inscrito i, String nombre, long destino, String a) {
        avisarMover(v, i, nombre, destino, a).ifPresent(m -> act(() -> {
            query.torneo().moverInscrito(evento, i.id(), destino, m);
            abiertas.add(destino);
            return nombre + " pasó a " + a + ".";
        }));
    }

    /** Lo que le pasa a cada llave al mover a alguien; el motivo (vacío si no se pide) o nada si se cancela. */
    private Optional<String> avisarMover(VistaDivision v, Inscrito i, String nombre, long destino, String a) {
        var sale = query.torneo().alQuitar(evento, i.id());
        var entra = query.torneo().alAgregar(evento, destino);
        var texto = nombre + " pasa de " + v.titulo() + " a " + a + ".";
        if (sale.paso() == Paso.LIBRE && entra.paso() == Paso.LIBRE) {
            texto = "";
        } else if (sale.paso() != Paso.LIBRE) {
            texto += " En " + v.titulo() + ": " + sale.porQue() + ".";
        }
        if (entra.paso() != Paso.LIBRE) {
            texto += " En " + a + ": " + entra.porQue() + ".";
        }
        boolean conMotivo = sale.paso() == Paso.CON_MOTIVO || entra.paso() == Paso.CON_MOTIVO;
        return texto.isEmpty() ? Optional.of("")
                : conMotivo ? dialogos.motivo("Mover a otra división", texto, "Mover")
                : dialogos.confirmar("Mover a otra división", texto, "Mover") ? Optional.of("")
                : Optional.<String>empty();
    }

    private Node inscrito(VistaDivision v, Inscrito i) {
        var nombre = TorneoQuery.bonito(i.nombre());
        var menu = new ActionMenu("Más acciones de " + nombre);
        menu.add("Editar", () -> editar(v, i));
        var alQuitar = query.torneo().alQuitar(evento, i.id());
        boolean fijo = alQuitar.paso() == Paso.NO;
        menu.add("Mover a otra división", () -> {
            var opciones = destinos(v.division());
            dialogos.elegirDivision("Mover a " + nombre + " a otra división", opciones)
                    .ifPresent(destino -> mover(v, i, nombre, destino, titulo(opciones, destino)));
        }).setDisable(fijo);
        menu.separator();
        menu.add("Dar de baja", () -> avisar("Dar de baja", nombre + " sale de " + v.titulo()
                + ". Queda marcado como baja en la bitácora; no se borra.", "Dar de baja", true, alQuitar)
                .ifPresent(motivo -> act(() -> {
                    query.torneo().darDeBaja(evento, i.id(), motivo);
                    return nombre + " dado de baja." + despues(v, alQuitar);
                }))).setDisable(fijo);
        if (fijo) {
            menu.add("No se quita: " + alQuitar.porQue() + ".", () -> { }).setDisable(true);
        }
        var club = Ui.support(TorneoQuery.bonito(i.club()));
        var editar = enlace("Editar", "Editar a " + nombre);
        editar.setOnAction(e -> editar(v, i));
        var avatar = Ui.avatar(nombre);
        // El texto de Divisiones es marino, como el círculo: sin esto las iniciales no se ven.
        avatar.getChildren().forEach(n -> n.setStyle("-fx-text-fill: -sg7-sobre;"));
        var linea = new HBox(12, avatar, Ui.body(nombre), club, Ui.grow(), editar, menu);
        linea.setAlignment(Pos.CENTER_LEFT);
        linea.setPadding(new Insets(0, 0, 0, 24));
        linea.setMinHeight(44);
        linea.getStyleClass().add("division-inscrito");
        linea.setCursor(Cursor.DEFAULT);
        return linea;
    }

    /**
     * Corrige nombre y club, y lo cambia de división si la suya no está bloqueada (DSK-129). Cambiarlo de división avisa
     * lo mismo que «Mover a otra división»: desde aquí tampoco se descarta un sorteo sin decirlo. A quien no puede salir
     * de la suya no se le ofrece otra, y si se cancela el aviso se dice que tampoco se guardó el nombre (DSK-144).
     */
    private void editar(VistaDivision v, Inscrito i) {
        var d = v.division();
        var alQuitar = query.torneo().alQuitar(evento, i.id());
        var motivo = alQuitar.paso() == Paso.NO
                ? "No cambia de división: " + alQuitar.porQue() + ". Aquí se corrigen el nombre y el club."
                : d.bloqueada() ? SIN_CAMBIO_DE_DIVISION : null;
        editor.editar(TorneoQuery.bonito(i.nombre()), TorneoQuery.bonito(i.club()), d,
                motivo == null ? paraEditar(d) : List.of(), motivo)
                .ifPresent(e -> {
                    if (e.divisionId() == d.id()) {
                        act(() -> {
                            query.torneo().editarInscrito(evento, i.id(), e.nombre(), e.club(), d.id());
                            return "Inscrito corregido.";
                        });
                        return;
                    }
                    var a = titulo(query.torneo().divisiones(evento), e.divisionId());
                    avisarMover(v, i, TorneoQuery.bonito(e.nombre()), e.divisionId(), a).ifPresentOrElse(m -> act(() -> {
                        query.torneo().editarInscrito(evento, i.id(), e.nombre(), e.club(), e.divisionId(), m);
                        abiertas.add(e.divisionId());
                        return "Inscrito corregido. Pasó a " + a + ".";
                    }), () -> act(() -> "No se guardó nada: " + TorneoQuery.bonito(i.nombre()) + " sigue en "
                            + v.titulo() + ", sin cambios."));
                });
    }

    private void unir(VistaDivision v) {
        var opciones = otras(v.division());
        dialogos.elegirDivision("Unir " + v.titulo() + " con otra división", opciones).ifPresent(destino -> {
            var a = titulo(opciones, destino);
            if (dialogos.confirmar("Unir divisiones", "Los inscritos de " + v.titulo() + " pasan a " + a + " y "
                    + v.titulo() + " desaparece.", "Unir")) {
                act(() -> {
                    query.torneo().unirDivisiones(evento, destino, v.division().id());
                    abiertas.remove(v.division().id());
                    return v.titulo() + " se unió a " + a + ".";
                });
            }
        });
    }

    /** Las demás divisiones sin bloquear del evento (los destinos posibles). */
    private List<Division> otras(Division d) {
        return query.torneo().divisiones(evento).stream().filter(o -> o.id() != d.id() && !o.bloqueada()).toList();
    }

    /** Las divisiones que «Editar» ofrece: sin bloquear y donde todavía cabe alguien (DSK-145). */
    private List<Division> paraEditar(Division d) {
        return destinos(d).stream().filter(o -> !o.bloqueada()).toList();
    }

    /** Las demás divisiones donde cabe alguien más: sin bloquear, o bloqueadas con un descanso libre. */
    private List<Division> destinos(Division d) {
        return query.torneo().divisiones(evento).stream()
                .filter(o -> o.id() != d.id() && query.torneo().alAgregar(evento, o.id()).paso() != Paso.NO).toList();
    }

    private static String titulo(List<Division> opciones, long id) {
        return opciones.stream().filter(o -> o.id() == id).findFirst().map(TorneoQuery::titulo).orElse("otra división");
    }

    private void nuevaDivision() {
        dialogos.division().ifPresent(r -> act(() -> {
            long id = query.torneo().crearDivision(evento, r[0], r[1], r[2]);
            var d = query.torneo().divisiones(evento).stream().filter(x -> x.id() == id).findFirst();
            return "División creada: " + d.map(TorneoQuery::titulo).orElse("") + ".";
        }));
    }

    private void alternar(long id) {
        if (!abiertas.remove(id)) {
            abiertas.add(id);
        }
        draw();
    }

    /** Verdadero si {@code n} está en un renglón de inscrito expandido (no en la línea de la división). */
    private static boolean enInscrito(Node n, Node box) {
        for (var x = n; x != null && x != box; x = x.getParent()) {
            if (x.getStyleClass().contains("division-inscrito")) {
                return true;
            }
        }
        return false;
    }

    /** Verdadero si {@code n} es de un botón o un menú de la fila: su clic o su Enter no abre la Llave. */
    private static boolean esAccion(Node n, Node box) {
        for (var x = n; x != null && x != box; x = x.getParent()) {
            if (x instanceof ButtonBase) {
                return true;
            }
        }
        return false;
    }

    /** Una acción en texto, a la vista dentro de una fila. */
    private static Button enlace(String texto, String accesible) {
        var b = new Button(texto);
        b.getStyleClass().add("filtro-mas");
        b.setAccessibleText(accesible);
        b.setMinWidth(Region.USE_PREF_SIZE);
        return b;
    }

    private static Node icono(String nombre, String clase) {
        var i = Icons.icon(nombre, 18);
        if (clase != null) {
            i.getStyleClass().add(clase);
        }
        return i;
    }

    private void act(Supplier<String> cambio) {
        try {
            status.setText(cambio.get());
        } catch (RuntimeException ex) {
            status.setText(ConcentradoScreen.mensaje(ex));
        }
        draw();
    }

    // ---- DSK-084: descargas de la llave y del avance (PDF o Excel, según la extensión que elija la mesa) ----

    /** La llave de una división para exportar: un renglón por combate, con nombres y resultado explícito. */
    public static ReporteLlave llaveDe(String evento, String fecha, VistaDivision v, CombateService.LlaveVista lv) {
        var solo = unicoInscrito(v, lv);
        // Sin sorteo, la llave vacía se dibuja para quienes siguen inscritos: las bajas no ocupan lugar.
        int inscritos = lv.combates().isEmpty() ? (int) v.inscritos().stream().filter(i -> !i.baja()).count()
                : v.inscritos().size();
        var filas = new ArrayList<>(renglones(v, lv));
        // Un cruce sin nadie (se quitó a los dos) no es un combate, pero la llave dibujada lo muestra libre.
        lv.combates().stream().filter(DivisionesScreen::sinNadie).forEach(x -> filas.add(new ReporteLlave.Renglon(1,
                x.combate().id().posicion(), LlaveView.LIBRE, LlaveView.LIBRE, "")));
        return new ReporteLlave(evento, v.titulo(), fecha, inscritos, filas, campeonDe(v, lv),
                solo == null ? null : solo.club());
    }

    /** El avance de una división: los mismos renglones que la llave, con su campeón o «En curso». */
    static ReporteAvance avanceDe(String evento, String fecha, VistaDivision v, CombateService.LlaveVista lv) {
        return new ReporteAvance(evento, v.titulo(), fecha, renglones(v, lv), campeonDe(v, lv));
    }

    /** Una división en el avance del evento: la ronda en la que va, el campeón y los totales de sus combates. */
    static ReporteAvance.Division divisionDe(VistaDivision v, CombateService.LlaveVista lv) {
        int jugados = 0;
        int enVivo = 0;
        int papel = 0;
        int wo = 0;
        int dwo = 0;
        for (var x : lv.combates()) {
            var r = x.combate().resultado();
            if (r == null) {
                continue;
            }
            switch (r.metodo()) {
                case WO -> wo++;
                case DWO -> dwo++;
                default -> {
                    jugados++;
                    if (x.papel()) {
                        papel++;
                    } else {
                        enVivo++;
                    }
                }
            }
        }
        return new ReporteAvance.Division(v.titulo(), rondaDe(lv), campeonDe(v, lv), jugados, enVivo, papel, wo, dwo);
    }

    /** Un renglón por combate: ronda, posición, nombres y el resultado tal como se lee en la llave. */
    private static List<ReporteLlave.Renglon> renglones(VistaDivision v, CombateService.LlaveVista lv) {
        return lv.combates().stream().filter(x -> !sinNadie(x)).map(x -> new ReporteLlave.Renglon(
                x.combate().id().ronda(), x.combate().id().posicion(), esquina(x, x.combate().roja(), v),
                esquina(x, x.combate().azul(), v), resultadoTexto(x), club(x.combate().roja(), v),
                club(x.combate().azul(), v))).toList();
    }

    /** Un cruce de la primera ronda al que se le quitó a su gente. */
    private static boolean sinNadie(CombateService.Vista x) {
        return x.combate().id().ronda() == 1 && x.combate().estado() == Avance.Estado.VACIO;
    }

    /** El nombre de la esquina; en un WO del avance, la que falta no está «por definir»: no tiene rival. */
    private static String esquina(CombateService.Vista x, Long id, VistaDivision v) {
        return id == null && x.combate().estado() == Avance.Estado.WO ? LlaveView.SIN_RIVAL : nombre(id, v);
    }

    /** «Gana Roja · WP 3:2», «Sin ganador · DWO», «Por pelear», «Por definir» o «Descanso», como en la llave. */
    static String resultadoTexto(CombateService.Vista x) {
        var c = x.combate();
        var r = c.resultado();
        if (r == null) {
            return switch (c.estado()) {
                case DESCANSO -> "Descanso";
                case PENDIENTE, VACIO -> "Por definir";
                default -> "Por pelear";
            };
        }
        String quien = switch (r.ganador()) {
            case ROJA -> "Gana Roja";
            case AZUL -> "Gana Azul";
            default -> "Sin ganador";
        };
        return quien + " · " + LlaveScreen.detalle(r) + (x.papel() ? " · Papel" : "");
    }

    private static String club(Long id, VistaDivision v) {
        return id == null ? null
                : v.inscritos().stream().filter(i -> i.id() == id).map(Inscrito::club).findFirst().orElse(null);
    }

    private static String nombre(Long id, VistaDivision v) {
        if (id == null) {
            return "Por definir";
        }
        return v.inscritos().stream().filter(i -> i.id() == id).map(Inscrito::nombre).findFirst()
                .orElse("Por definir");
    }

    /**
     * El campeón: el de la llave o, en una división de un solo inscrito (que no se sortea y no tiene combates), ese
     * inscrito. Antes salía nulo y la llave de 1 se descargaba en blanco, con «En curso» (DSK-118).
     */
    private static String campeonDe(VistaDivision v, CombateService.LlaveVista lv) {
        var solo = unicoInscrito(v, lv);
        if (solo != null) {
            return solo.nombre();
        }
        return lv.campeon().map(id -> nombre(id, v)).orElse(null);
    }

    /** El único inscrito activo de una división sin combates, o {@code null} si hay más (o ninguno). */
    private static Inscrito unicoInscrito(VistaDivision v, CombateService.LlaveVista lv) {
        if (!lv.combates().isEmpty()) {
            return null;
        }
        var activos = v.inscritos().stream().filter(i -> !i.baja()).toList();
        return activos.size() == 1 ? activos.get(0) : null;
    }

    /**
     * La ronda en la que va la división: la primera con un combate sin decidir; si todo está decidido, la última
     * (la final). Sin combates, «Sin empezar». El tamaño sale de la ronda más alta: la llave tiene 2^rondas.
     */
    static String rondaDe(CombateService.LlaveVista lv) {
        if (lv.combates().isEmpty()) {
            return "Sin empezar";
        }
        int ultima = lv.combates().stream().mapToInt(x -> x.combate().id().ronda()).max().orElse(1);
        int tamano = 1 << ultima;
        int ronda = lv.combates().stream()
                .filter(x -> x.combate().estado() == Avance.Estado.LISTO
                        || x.combate().estado() == Avance.Estado.PENDIENTE)
                .mapToInt(x -> x.combate().id().ronda()).min().orElse(ultima);
        return new Ronda(tamano >> (ronda - 1)).nombre();
    }

    /** Guarda la llave o el avance de una división; PDF o Excel según la extensión que elija la mesa. */
    private void descargar(VistaDivision v, boolean llave) {
        var servicio = query.combates().orElse(null);
        if (servicio == null) {
            status.setText("Sin servicio de combates: no hay nada que descargar.");
            return;
        }
        var lv = servicio.llave(evento, v.division().id());
        var evento = query.nombreEvento(this.evento);
        var fecha = query.fechaEvento(this.evento);
        var nombre = (llave ? "Llave " : "Avance ") + v.titulo();
        dialogos.guardar(ventana(), nombre + ".pdf").ifPresent(p -> act(() -> {
            byte[] bytes;
            boolean excel = p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".xlsx");
            var reloj = java.time.Clock.systemDefaultZone();
            if (llave) {
                var l = llaveDe(evento, fecha, v, lv);
                bytes = excel ? l.xlsx() : l.pdf(reloj);
            } else {
                var a = avanceDe(evento, fecha, v, lv);
                bytes = excel ? a.xlsx() : a.pdf(reloj);
            }
            escribir(p, bytes);
            return nombre + " guardada en " + p.getFileName() + ".";
        }));
    }

    /** El avance del evento: una fila por división, con su ronda, su campeón y los totales. */
    private void descargarEvento() {
        var servicio = query.combates().orElse(null);
        if (servicio == null) {
            status.setText("Sin servicio de combates: no hay nada que descargar.");
            return;
        }
        var nombre = query.nombreEvento(evento);
        var fecha = query.fechaEvento(evento);
        var filas = query.divisiones(evento).stream()
                .map(v -> divisionDe(v, servicio.llave(evento, v.division().id()))).toList();
        var reporte = new ReporteAvance.Evento(nombre, fecha, filas);
        dialogos.guardar(ventana(), "Avance del evento " + nombre + ".pdf").ifPresent(p -> act(() -> {
            boolean excel = p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".xlsx");
            escribir(p, excel ? reporte.xlsx() : reporte.pdf(java.time.Clock.systemDefaultZone()));
            return "Avance del evento guardado en " + p.getFileName() + ".";
        }));
    }

    private void escribir(Path p, byte[] bytes) {
        try {
            java.nio.file.Files.write(p, bytes);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private javafx.stage.Window ventana() {
        return body.getScene() == null ? null : body.getScene().getWindow();
    }
}
