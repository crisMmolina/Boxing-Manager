package com.sigebox.central.ui.torneo;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LlaveRepository;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.EstadoLlave;
import com.sigebox.central.service.TorneoService.Inscrito;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.central.ui.torneo.MoverLugarDialog.Movimiento;
import com.sigebox.central.ui.torneo.TorneoQuery.VistaDivision;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.Llave;
import com.sigebox.core.torneo.Ronda;
import com.sigebox.core.torneo.ResultadoCombate;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.beans.binding.Bindings;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Text;

/**
 * Llave de una división (spec 011 §B–§C, DESIGN §7.9–§7.10): el lienzo de la llave a la derecha, con desplazamiento y
 * zoom, y el panel de inscritos a la izquierda. La acción principal cambia con el estado: «Sortear» sin sorteo;
 * «Bloquear sorteo» (y «Volver a sortear») con sorteo; con la llave bloqueada no hay sorteo, se ve el candado con la
 * hora y el motivo, y ⋯ ofrece «Mover de lugar».
 *
 * <p>El acomodo lo hace y lo guarda {@link TorneoService#sortear} <b>antes</b> de animar: la pantalla solo lo muestra
 * ({@link SorteoAnimacion}: pelea por pelea, con zoom). Sin {@link TorneoService} (vista previa) la llave se ve sin acciones.
 */
public final class LlaveScreen {

    public static final String ID = "llave";

    static final double ANCHO_PANEL = 280;
    /** Alto del área donde se ve la llave; la llave se desplaza dentro de ella. */
    static final double ALTO_LLAVE = 460;
    static final double[] ZOOM = {0.5, 0.75, 1.0, 1.25, 1.5};
    /** Lo mínimo al ajustar a lo ancho: más chico, el texto de las cajas no se lee; lo demás se desplaza. */
    static final double ZOOM_AJUSTE_MIN = 0.85;
    /** Tope del ajuste automático: una llave chica crece hasta llenar el alto, pero no más de 250 % (DSK-081). */
    static final double ZOOM_AJUSTE_MAX = 2.5;
    /** Ancho que se resta al ajustar: la barra vertical del desplazamiento. */
    static final double MARGEN_BARRA = 16;
    /** Aire bajo la llave, para la barra de desplazamiento horizontal. */
    private static final double AIRE_BARRA = 32;

    static final String ERROR_SORTEO = "No se guardó el sorteo. La llave quedó como estaba.";
    static final String SIN_DIVISION = "Elige una división en Divisiones para ver su llave.";
    static final String CON_RESULTADO = "Ese combate ya tiene resultado";

    private static final String[] MESES = {"ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct",
        "nov", "dic"};

    /**
     * Lo que la llave usa para pelear y capturar sus combates (DSK-081): el servicio, el diálogo de papel (que
     * devuelve el resultado o vacío si se cancela) y el motivo para anular (vacío si se cancela).
     */
    public record Acciones(CombateService servicio, Papel papel, Supplier<Optional<String>> motivo) {

        /** Captura el resultado de papel de un combate entre {@code roja} y {@code azul}; vacío si se cancela. */
        @FunctionalInterface
        public interface Papel {
            Optional<ResultadoCombate> capturar(String roja, String azul, int maxRound);

            /** Como el anterior, con qué combate es («Semifinal 1 · Femenil · Sub 15 · 54 kg») para el diálogo. */
            default Optional<ResultadoCombate> capturar(String combate, String roja, String azul, int maxRound) {
                return capturar(roja, azul, maxRound);
            }
        }

        /** Las acciones de la app: el diálogo y el motivo reales. */
        public static Acciones de(CombateService servicio) {
            return new Acciones(servicio, new Papel() {
                @Override
                public Optional<ResultadoCombate> capturar(String roja, String azul, int maxRound) {
                    return ResultadoPapelDialog.mostrar(roja, azul, maxRound);
                }

                @Override
                public Optional<ResultadoCombate> capturar(String combate, String roja, String azul, int maxRound) {
                    return ResultadoPapelDialog.mostrar(combate, roja, azul, maxRound);
                }
            }, ResultadoPapelDialog::motivoDeAnular);
        }
    }

    /** La división con sus inscritos; se lee otra vez al corregir a uno. */
    private VistaDivision vista;
    /** Vuelve a leer la división; vacía sin mesa (vista previa). */
    private final Supplier<Optional<VistaDivision>> releer;
    private final Consumer<String> go;
    private final TorneoService torneo;
    private final String evento;
    private final LlaveRepository llaves;
    private final TorneoQuery.Dialogos dialogos;
    private final Function<MoverLugarDialog, Optional<Movimiento>> abrirMover;
    /** Null sin servicio de combates (la llave sin pelear ni capturar). */
    private final Acciones combates;
    /** Rounds del evento: el máximo que se puede capturar en un resultado de papel. */
    private final int rondasEvento;
    /** Pide el motivo para desbloquear el sorteo; vacío si la mesa cancela. */
    private final Supplier<Optional<String>> pedirMotivoDesbloqueo;

    private final VBox raiz = new VBox(16);
    { raiz.getStyleClass().add("llave-v7"); }
    private int zoom = 2;
    /** Verdadero hasta que la mesa toca el zoom: entonces la llave se ajusta al ancho de la pantalla. */
    private boolean ajuste = true;
    private String aviso;
    private boolean avisoReintentar;
    /** El combate que la mesa eligió en la llave; {@code null} deja que la barra elija el primero listo. */
    private IdCombate seleccionado;
    private SorteoAnimacion animacion;

    /** Vista previa sin acciones (antes de tener mesa): la llave sin sortear y los inscritos. */
    public LlaveScreen(VistaDivision vista, Consumer<String> go) {
        this(vista, go, null, null, null, null, null, null, 0, null, Optional::empty);
    }

    /** La llave con sus acciones: sortear, bloquear y mover, por {@link TorneoService}. */
    public LlaveScreen(TorneoQuery query, Database db, VistaDivision vista, Consumer<String> go,
            TorneoQuery.Dialogos dialogos) {
        this(query, db, vista, go, dialogos, MoverLugarDialog::mostrar);
    }

    /** Como el público; las pruebas pasan el diálogo de «Mover de lugar». */
    LlaveScreen(TorneoQuery query, Database db, VistaDivision vista, Consumer<String> go,
            TorneoQuery.Dialogos dialogos, Function<MoverLugarDialog, Optional<Movimiento>> abrirMover) {
        this(query, db, vista, go, dialogos, abrirMover, null);
    }

    /** Como el anterior, con los combates de la llave: pelear en vivo, capturar papel y anular (DSK-081). */
    LlaveScreen(TorneoQuery query, Database db, VistaDivision vista, Consumer<String> go,
            TorneoQuery.Dialogos dialogos, Function<MoverLugarDialog, Optional<Movimiento>> abrirMover,
            Acciones combates) {
        this(query, db, vista, go, dialogos, abrirMover, combates, LlaveScreen::motivoDeDesbloquear);
    }

    /** Como el anterior; las pruebas pasan el diálogo del motivo para desbloquear el sorteo (DSK-097). */
    LlaveScreen(TorneoQuery query, Database db, VistaDivision vista, Consumer<String> go,
            TorneoQuery.Dialogos dialogos, Function<MoverLugarDialog, Optional<Movimiento>> abrirMover,
            Acciones combates, Supplier<Optional<String>> pedirMotivoDesbloqueo) {
        this(vista, go, query.torneo(), query.evento().orElseThrow(), new LlaveRepository(db), dialogos, abrirMover,
                combates, new FuncionRepository(db).find(query.evento().orElseThrow())
                        .map(FuncionRepository.FuncionRow::baseRounds).orElse(0), pedirMotivoDesbloqueo,
                () -> query.divisiones(query.evento().orElseThrow()).stream()
                        .filter(v -> v.division().id() == vista.division().id()).findFirst());
    }

    private LlaveScreen(VistaDivision vista, Consumer<String> go, TorneoService torneo, String evento,
            LlaveRepository llaves, TorneoQuery.Dialogos dialogos,
            Function<MoverLugarDialog, Optional<Movimiento>> abrirMover, Acciones combates, int rondasEvento,
            Supplier<Optional<String>> pedirMotivoDesbloqueo, Supplier<Optional<VistaDivision>> releer) {
        this.pedirMotivoDesbloqueo = pedirMotivoDesbloqueo;
        this.releer = releer;
        this.vista = vista;
        this.go = go;
        this.torneo = torneo;
        this.evento = evento;
        this.llaves = llaves;
        this.dialogos = dialogos;
        this.abrirMover = abrirMover;
        this.combates = combates;
        this.rondasEvento = rondasEvento;
        raiz.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && animacion != null && animacion.corriendo()) {
                animacion.saltar();
                e.consume();
            }
        });
    }

    /**
     * La división que se abrió desde Divisiones, por consulta (una por ventana). Débil: una consulta que ya no se usa
     * no queda retenida aquí.
     */
    private static final Map<TorneoQuery, Long> ELEGIDA = Collections.synchronizedMap(new WeakHashMap<>());

    /** Registra la Llave con los diálogos de la app; muestra la división que se abrió desde Divisiones. */
    public static void register(Screens<Node> screens, TorneoQuery query, Database db, Consumer<String> go) {
        register(screens, query, db, go, TorneoQuery.DIALOGOS);
    }

    /** Como el anterior, con {@code dialogos} ({@link TorneoQuery#DIALOGOS} en la app). */
    public static void register(Screens<Node> screens, TorneoQuery query, Database db, Consumer<String> go,
            TorneoQuery.Dialogos dialogos) {
        register(screens, query, db, go, dialogos, null);
    }

    /**
     * Como el anterior, con el servicio de combates: la llave pelea en vivo y captura de papel sus combates (DSK-081).
     * Sin servicio ({@code null}), la llave se ve sin esas acciones.
     */
    public static void register(Screens<Node> screens, TorneoQuery query, Database db, Consumer<String> go,
            TorneoQuery.Dialogos dialogos, CombateService servicio) {
        var combates = servicio == null ? null : Acciones.de(servicio);
        screens.register(ID, "Llave", () -> {
            Optional<VistaDivision> vista;
            try {
                vista = elegida(query);
            } catch (RuntimeException ex) {
                return sinDivision(go, "No se pudo leer la división. Vuelve a Divisiones y ábrela otra vez.");
            }
            return vista.map(v -> new LlaveScreen(query, db, v, go, dialogos, MoverLugarDialog::mostrar, combates)
                    .build()).orElseGet(() -> sinDivision(go, SIN_DIVISION));
        });
    }

    /** Abre la Llave de {@code divisionId} (desde una fila de Divisiones o desde ⋯ › «Ver llave»). */
    static void abrir(TorneoQuery query, long divisionId, Consumer<String> go) {
        ELEGIDA.put(query, divisionId);
        go.accept(ID);
    }

    /** La división elegida, leída de nuevo (sus inscritos pudieron cambiar); vacía si ya no existe. */
    private static Optional<VistaDivision> elegida(TorneoQuery query) {
        var id = ELEGIDA.get(query);
        var evento = query.evento();
        if (id == null || evento.isEmpty()) {
            return Optional.empty();
        }
        return query.divisiones(evento.get()).stream().filter(v -> v.division().id() == id).findFirst();
    }

    /** Sin división elegida (o ya unida a otra): la Llave invita a volver a Divisiones. */
    private static Node sinDivision(Consumer<String> go, String texto) {
        var header = new PageHeader("Llave");
        header.context("Divisiones");
        var volver = Ui.primary("Volver a Divisiones");
        volver.setOnAction(x -> go.accept(DivisionesScreen.ID));
        header.action(volver);
        var raiz = new VBox(16, header, Ui.next("Abre una división para ver su llave."),
                Ui.card(Ui.cardTitle(texto), Ui.support("Cada división tiene su llave: ábrela con un clic en su fila.")));
        raiz.getStyleClass().add("torneo-llave");
        return raiz;
    }

    public Node build() {
        pintar(false);
        return raiz;
    }

    // ------------------------------------------------------------------ estado

    private long divisionId() {
        return vista.division().id();
    }

    private Optional<EstadoLlave> estado() {
        return torneo == null ? Optional.empty() : torneo.llave(evento, divisionId());
    }

    private static boolean sorteada(Optional<EstadoLlave> e) {
        return e.map(x -> x.semilla() != null).orElse(false);
    }

    /** La forma de la llave: la guardada si ya se sorteó; si no, la que tocará con los inscritos de hoy. */
    private Llave forma(Optional<EstadoLlave> e) {
        return sorteada(e) ? e.orElseThrow().forma() : Llave.para(Math.max(1, vista.inscritos().size()));
    }

    /** El nombre de cada lugar (índice = lugar − 1) según el acomodo guardado; vacío sin sorteo. */
    private List<String> nombres(Optional<EstadoLlave> e) {
        int n = vista.inscritos().size();
        if (!sorteada(e)) {
            return n == 1 ? List.of(vista.inscritos().get(0).nombre()) : List.of();
        }
        Map<Long, String> porId = new HashMap<>();
        for (Inscrito i : vista.inscritos()) {
            porId.put(i.id(), i.nombre());
        }
        var lugares = e.orElseThrow().lugares();
        int max = lugares.stream().mapToInt(TorneoService.Lugar::lugar).max().orElse(0);
        var out = new ArrayList<String>();
        for (int i = 0; i < max; i++) {
            out.add(null);
        }
        for (var l : lugares) {
            out.set(l.lugar() - 1, porId.get(l.inscritoId()));
        }
        return out;
    }

    /** El club de cada lugar (índice = lugar − 1) según el acomodo guardado; vacío sin sorteo. */
    private List<String> clubes(Optional<EstadoLlave> e) {
        int n = vista.inscritos().size();
        if (!sorteada(e)) {
            return n == 1 ? List.of(vista.inscritos().get(0).club() == null ? "" : vista.inscritos().get(0).club())
                    : List.of();
        }
        Map<Long, String> porId = new HashMap<>();
        for (Inscrito i : vista.inscritos()) {
            porId.put(i.id(), i.club());
        }
        var lugares = e.orElseThrow().lugares();
        int max = lugares.stream().mapToInt(TorneoService.Lugar::lugar).max().orElse(0);
        var out = new ArrayList<String>();
        for (int i = 0; i < max; i++) {
            out.add(null);
        }
        for (var l : lugares) {
            out.set(l.lugar() - 1, porId.get(l.inscritoId()));
        }
        return out;
    }

    // ------------------------------------------------------------------ pintar

    /** La animación del último sorteo (para pruebas y capturas); {@code null} si no hubo. */
    SorteoAnimacion animacion() {
        return animacion;
    }

    /** Vuelve a armar la pantalla con el estado guardado; con {@code animar}, el sorteo recién hecho se anima. */
    private void pintar(boolean animar) {
        var e = estado();
        boolean sorteada = sorteada(e);
        boolean bloqueada = e.map(EstadoLlave::bloqueada).orElse(false);
        int n = vista.inscritos().size();
        boolean conMesa = torneo != null && n >= 2;
        var lv = llaveDeCombates();
        // Con un resultado la llave ya no se sortea (DSK-081): se ve bloqueada aunque no se haya cerrado el sorteo.
        boolean conResultados = lv.map(this::hayResultados).orElse(false);
        boolean cerrada = bloqueada || conResultados;

        // Encabezado v7 (recipe 15): «← Divisiones», el título de la división y la línea de bloqueo.
        var volver = new Button("Divisiones");
        volver.getStyleClass().add("llave-volver");
        volver.setGraphic(flechaAtras());
        volver.setAccessibleText("Volver a Divisiones");
        volver.setOnAction(x -> go.accept(DivisionesScreen.ID));
        var titulo = Ui.screenTitle(vista.titulo().toUpperCase(Locale.ROOT));
        titulo.getStyleClass().add("page-title-v7");
        titulo.setWrapText(true);
        var acciones = new HBox(8);
        acciones.setAlignment(Pos.CENTER_RIGHT);

        String siguiente;
        String sinDesbloqueo = null;
        Node contexto = null;
        Button principal = null;
        if (cerrada) {
            contexto = lineaDeBloqueo(bloqueada ? textoBloqueo(e.orElseThrow())
                    : "Con resultados la llave ya no se sortea.");
            siguiente = "";
        } else if (sorteada) {
            contexto = contexto(textoSorteo(e.orElseThrow()));
            siguiente = listo(e.orElseThrow());
        } else {
            siguiente = conMesa ? "sortea la llave para acomodar a los inscritos." : "Revisa los inscritos antes de sortear.";
        }

        var origenes = new HashMap<Long, Label>();
        var nombres = nombres(e);
        var cajas = lv.map(this::cajas).orElse(Map.of());
        String campeon = lv.flatMap(l -> l.campeon()).map(this::nombreInscrito).orElse(null);
        LlaveView llave = n == 0 ? null
                : new LlaveView(forma(e), nombres, vista.femenil(), cajas, campeon, clubes(e));
        var zoomBotones = new ArrayList<Button>();
        var zoomLabel = new Text();
        zoomLabel.getStyleClass().add("llave-zoom-porcentaje");
        if (llave != null) {
            acciones.getChildren().add(zoomControles(llave, zoomLabel, zoomBotones));
        }

        if (conMesa && !cerrada && !sorteada) {
            principal = Ui.primary("Sortear");
            principal.setGraphic(icono("on-primary", "P:m18 14 4 4-4 4", "P:m18 2 4 4-4 4",
                    "P:M2 18h1.973a4 4 0 0 0 3.3-1.7l5.454-8.6a4 4 0 0 1 3.3-1.7H22",
                    "P:M2 6h1.972a4 4 0 0 1 3.27 1.7l.53.76", "P:M22 18h-6.041a4 4 0 0 1-3.3-1.8l-.36-.45"));
            principal.setOnAction(x -> sortear());
            acciones.getChildren().add(principal);
        } else if (conMesa && sorteada && !cerrada) {
            var otra = Ui.secondary("Volver a sortear");
            otra.setGraphic(Icons.icon("rotate-ccw", 16));
            otra.setOnAction(x -> sortear());
            principal = Ui.primary("Bloquear sorteo");
            principal.setGraphic(candado("on-primary"));
            principal.setOnAction(x -> bloquear());
            acciones.getChildren().addAll(otra, principal);
        } else if (conMesa && bloqueada) {
            var mover = Ui.secondary("Mover de lugar");
            mover.setOnAction(x -> mover());
            var mas = new ActionMenu("Más acciones de la llave");
            var desbloquear = mas.add("Desbloquear sorteo", this::desbloquear);
            sinDesbloqueo = lv.flatMap(this::motivoSinDesbloqueo).orElse(null);
            desbloquear.setDisable(sinDesbloqueo != null);
            acciones.getChildren().addAll(mover, mas);
        }

        // Los botones no se encogen: el título es el que se parte en dos renglones si falta sitio.
        acciones.getChildren().forEach(x -> {
            if (x instanceof Button b) {
                b.setMinWidth(Region.USE_PREF_SIZE);
            }
        });
        var izquierda = new VBox(2, volver, titulo);
        izquierda.setMinWidth(220);
        HBox.setHgrow(izquierda, Priority.SOMETIMES);
        if (contexto != null) {
            izquierda.getChildren().add(contexto);
        }
        var header = new HBox(16, izquierda, Ui.grow(), acciones);
        header.getStyleClass().addAll("page-header", "v7");

        var next = Ui.next(siguiente.isEmpty() ? "" : siguiente.substring(0, 1).toUpperCase() + siguiente.substring(1));
        var hijos = new ArrayList<Node>();
        hijos.add(header);
        if (sinDesbloqueo != null) {
            // La opción «Desbloquear sorteo» queda deshabilitada: aquí se dice por qué (DSK-097).
            var porQue = contexto(sinDesbloqueo);
            porQue.getStyleClass().add("llave-desbloqueo-motivo");
            hijos.add(porQue);
        }
        if (!cerrada) {
            hijos.add(next);
        }
        if (aviso != null) {
            hijos.add(aviso());
        }

        var capa = new Pane();
        capa.setMouseTransparent(true);
        capa.setPickOnBounds(false);
        capa.setManaged(false);
        ScrollPane[] desplazable = new ScrollPane[1];
        var cuerpo = new VBox(16, lienzo(llave, zoomLabel, desplazable));
        cuerpo.setAlignment(Pos.TOP_LEFT);
        // La barra del combate seleccionado (recipe 15); la llave elige el combate con un clic en su tarjeta.
        if (llave != null && lv.isPresent()) {
            var barra = new HBox(16);
            barra.getStyleClass().add("llave-barra");
            // Sin combate elegido (antes de sortear) la barra no ocupa lugar.
            barra.visibleProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(barra.getChildren()));
            barra.managedProperty().bind(barra.visibleProperty());
            elegido(lv.get()).ifPresent(v -> {
                seleccionado = v.combate().id();
                llave.seleccionar(seleccionado);
            });
            llenarBarra(barra, lv.get());
            Consumer<IdCombate> seleccionar = id -> {
                seleccionado = id;
                llave.seleccionar(id);
                llenarBarra(barra, lv.get());
            };
            llave.alSeleccionar(seleccionar);
            // Un descanso no es un combate: un clic en quien descansa elige el de la segunda ronda, que ya es suyo.
            for (int i = 0; i < llave.pasan().size(); i++) {
                if (llave.pasan().get(i) != null) {
                    var siguienteCombate = new IdCombate(2, i / 2 + 1);
                    llave.cruces().get(i).setOnMouseClicked(x -> seleccionar.accept(siguienteCombate));
                }
            }
            cuerpo.getChildren().add(barra);
        }
        // Antes de bloquear, la lista de inscritos (de donde viaja el sorteo) va bajo la llave.
        if (!cerrada) {
            cuerpo.getChildren().add(panelInscritos(origenes));
        }
        var capas = new StackPane(cuerpo, capa);
        capas.setAlignment(Pos.TOP_LEFT);
        hijos.add(capas);
        raiz.getChildren().setAll(hijos);

        if (animar && llave != null && sorteada) {
            // Durante la animación, «Saltar» ocupa el lugar de la principal y no hay otra acción habilitada.
            var saltar = Ui.secondary("Saltar");
            saltar.setGraphic(Icons.icon("skip-forward", 16));
            acciones.getChildren().removeIf(x -> x instanceof Button b && b != volver);
            acciones.getChildren().add(saltar);
            volver.setDisable(true);
            zoomBotones.forEach(b -> b.setDisable(true));
            var porLugar = new ArrayList<Node>();
            e.orElseThrow().lugares().stream().sorted((a, b) -> Integer.compare(a.lugar(), b.lugar()))
                    .forEach(l -> porLugar.add(origenes.get(l.inscritoId())));
            animacion = new SorteoAnimacion(llave.nombresPorLugar(), llave.cruces(), llave.pasan(), () -> {
                // Al terminar: vuelven las acciones y el foco pasa a «Bloquear sorteo» (DESIGN §7.10).
                pintar(false);
                boton("Bloquear sorteo").ifPresent(Button::requestFocus);
            }).desde(porLugar, capa, desplazable[0]).camara(desplazable[0]);
            saltar.setOnAction(x -> animacion.saltar());
            Ui.next(next, "Así queda el sorteo " + e.orElseThrow().numeroSorteo()
                    + ". «Saltar» o Esc lo deja listo.");
            saltar.requestFocus();
            animacion.play();
        }
    }

    /** «←» de «← Divisiones»: la flecha de {@link Icons} girada media vuelta. */
    private static Node flechaAtras() {
        var flecha = Icons.icon("arrow-right", 18);
        flecha.setRotate(180);
        return flecha;
    }

    /** La línea del candado y su texto, bajo el título: «Bloqueada el 18 dic, 10:42 · sorteo 3 · motivo». */
    private static Node lineaDeBloqueo(String texto) {
        var fila = new HBox(8, candado(null), contexto(texto));
        fila.getStyleClass().add("llave-bloqueo");
        fila.setAlignment(Pos.CENTER_LEFT);
        return fila;
    }

    // ------------------------------------------------------------------ combates (DSK-081)

    /** La llave con sus combates, o vacío sin servicio de combates, sin mesa o sin al menos dos inscritos. */
    private Optional<CombateService.LlaveVista> llaveDeCombates() {
        if (combates == null || torneo == null || vista.inscritos().size() < 2) {
            return Optional.empty();
        }
        return Optional.of(combates.servicio().llave(evento, divisionId()));
    }

    /** Lo que la llave dibuja de cada combate: sus esquinas ya sabidas, sus clubes, quién ganó, cómo y en qué va. */
    private Map<IdCombate, LlaveView.Caja> cajas(CombateService.LlaveVista lv) {
        var salida = new HashMap<IdCombate, LlaveView.Caja>();
        for (var v : lv.combates()) {
            var c = v.combate();
            var r = c.resultado();
            Esquina ganadora = r == null ? null : switch (r.ganador()) {
                case ROJA -> Esquina.ROJA;
                case AZUL -> Esquina.AZUL;
                case NINGUNO -> null;
            };
            var estado = r != null ? LlaveView.Estado.DECIDIDO
                    : v.peleaId() != null ? LlaveView.Estado.EN_VIVO
                    : c.estado() == Avance.Estado.LISTO ? LlaveView.Estado.POR_PELEAR : LlaveView.Estado.POR_DEFINIR;
            salida.put(c.id(), new LlaveView.Caja(nombreInscrito(c.roja()), nombreInscrito(c.azul()), ganadora,
                    r == null ? null : detalle(r), v.papel(), estado, clubInscrito(c.roja()),
                    clubInscrito(c.azul())));
        }
        return salida;
    }

    /** Hay algún combate decidido (en vivo o de papel): con uno, la llave ya no se sortea. */
    private boolean hayResultados(CombateService.LlaveVista lv) {
        return lv.combates().stream()
                .anyMatch(v -> v.papel() || v.combate().estado() == Avance.Estado.DECIDIDO);
    }

    /** Por qué no se puede desbloquear el sorteo (un combate con resultado o con pelea en vivo); vacío si sí se puede. */
    private Optional<String> motivoSinDesbloqueo(CombateService.LlaveVista lv) {
        if (hayResultados(lv)) {
            return Optional.of("No se puede desbloquear el sorteo: ya hay un combate con resultado.");
        }
        if (lv.combates().stream().anyMatch(v -> v.peleaId() != null)) {
            return Optional.of("No se puede desbloquear el sorteo: hay una pelea en vivo de esta división.");
        }
        return Optional.empty();
    }

    /** El método y la decisión tal como se leen en la llave: «WP 3:2», «RSC R3», «WO», «DWO». */
    static String detalle(ResultadoCombate r) {
        return switch (r.metodo()) {
            case WP -> r.votos() == null ? "WP" : "WP " + r.votos().texto();
            case RSC, KO -> r.round() == null ? r.metodo().name() : r.metodo().name() + " R" + r.round();
            default -> r.metodo().name();
        };
    }

    private String clubInscrito(Long id) {
        if (id == null) {
            return null;
        }
        return vista.inscritos().stream().filter(i -> i.id() == id).map(Inscrito::club)
                .filter(c -> c != null && !c.isBlank()).findFirst().orElse(null);
    }

    private String nombreInscrito(Long id) {
        if (id == null) {
            return null;
        }
        return vista.inscritos().stream().filter(i -> i.id() == id).map(Inscrito::nombre).findFirst().orElse(null);
    }

    /**
     * El combate de la barra: el que la mesa eligió con un clic y sigue en la llave; si no, el primero listo sin
     * pelea, luego el que se pelea en vivo y, al final, el primero.
     */
    private Optional<CombateService.Vista> elegido(CombateService.LlaveVista lv) {
        var lista = lv.combates();
        var actual = lista.stream().filter(v -> v.combate().id().equals(seleccionado)).findFirst();
        if (actual.isPresent()) {
            return actual;
        }
        var listo = lista.stream()
                .filter(v -> v.combate().estado() == Avance.Estado.LISTO && v.peleaId() == null).findFirst();
        if (listo.isPresent()) {
            return listo;
        }
        return lista.stream().filter(v -> v.peleaId() != null).findFirst()
                .or(() -> lista.stream().findFirst());
    }

    /**
     * La barra «COMBATE SELECCIONADO · SEMIFINAL 2» con los dos nombres y, a la derecha, «Pelear en vivo» (la acción
     * principal) y «Capturar resultado de papel» si el combate está listo, o «Anular resultado» si es de papel.
     */
    private void llenarBarra(HBox barra, CombateService.LlaveVista lv) {
        var elegido = elegido(lv);
        if (elegido.isEmpty()) {
            barra.getChildren().clear();
            return;
        }
        var v = elegido.get();
        var c = v.combate();
        String roja = nombreInscrito(c.roja());
        String azul = nombreInscrito(c.azul());
        var eyebrow = new Label(("Combate seleccionado · " + tituloCorto(c.id())).toUpperCase(Locale.ROOT));
        eyebrow.getStyleClass().add("llave-barra-eyebrow");
        var nombres = new Label((Optional.ofNullable(roja).orElse("Por definir") + " vs "
                + Optional.ofNullable(azul).orElse("Por definir")).toUpperCase(Locale.ROOT));
        nombres.getStyleClass().add("llave-barra-nombres");
        // Si no caben en un renglón, bajan a otro: los dos nombres se leen siempre completos.
        nombres.setWrapText(true);
        nombres.setMinHeight(Region.USE_PREF_SIZE);
        nombres.setTooltip(new Tooltip((Optional.ofNullable(roja).orElse("Por definir") + " vs "
                + Optional.ofNullable(azul).orElse("Por definir"))));
        var izquierda = new VBox(2, eyebrow, nombres);
        izquierda.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(izquierda, Priority.ALWAYS);
        // DSK-129: nombre y club se corrigen siempre, también con la llave bloqueada o el combate ya peleado.
        var editar = new HBox(8);
        editar.setAlignment(Pos.CENTER_LEFT);
        botonEditar(c.roja(), "Editar roja").ifPresent(editar.getChildren()::add);
        botonEditar(c.azul(), "Editar azul").ifPresent(editar.getChildren()::add);
        var botones = new HBox(12);
        botones.setAlignment(Pos.CENTER_RIGHT);
        if (c.estado() == Avance.Estado.LISTO && v.peleaId() == null) {
            // La acción principal de la pantalla va en rojo (v7.css .accion-principal); no es Ui.primary (marino).
            var pelear = new Button("Pelear en vivo");
            pelear.getStyleClass().add("accion-principal");
            pelear.setMinWidth(Region.USE_PREF_SIZE);
            pelear.setOnAction(x -> pelearEnVivo(v));
            var papel = Ui.secondary("Capturar resultado de papel");
            papel.setMinWidth(Region.USE_PREF_SIZE);
            papel.setOnAction(x -> capturarPapel(v, roja, azul));
            botones.getChildren().addAll(pelear, papel);
        } else if (c.estado() == Avance.Estado.LISTO) {
            izquierda.getChildren().add(apoyo("Pelea en vivo en curso."));
        } else if (v.papel()) {
            var anular = Ui.secondary("Anular resultado");
            anular.setOnAction(x -> anular(v));
            botones.getChildren().add(anular);
            izquierda.getChildren().add(apoyo("Resultado de papel: " + detalle(c.resultado()) + "."));
        } else if (c.resultado() != null) {
            izquierda.getChildren().add(apoyo("Resultado: " + detalle(c.resultado()) + "."));
        } else {
            izquierda.getChildren().add(apoyo("Espera el resultado de los combates anteriores."));
        }
        if (!editar.getChildren().isEmpty()) {
            izquierda.getChildren().add(editar);
        }
        barra.getChildren().setAll(izquierda, botones);
    }

    /** «Editar» de un inscrito de la división; vacío si no hay mesa o si {@code id} no es de un inscrito. */
    private Optional<Button> botonEditar(Long id, String texto) {
        if (torneo == null || dialogos == null || id == null) {
            return Optional.empty();
        }
        return vista.inscritos().stream().filter(i -> i.id() == id).findFirst().map(i -> {
            var b = new Button(texto);
            b.getStyleClass().add("llave-volver");
            b.setGraphic(Icons.icon("pencil", 16));
            b.setAccessibleText("Editar a " + TorneoQuery.bonito(i.nombre()));
            b.setTooltip(new Tooltip("Corregir nombre y club de " + TorneoQuery.bonito(i.nombre())));
            b.setMinWidth(Region.USE_PREF_SIZE);
            b.setOnAction(x -> editar(i));
            return b;
        });
    }

    /** Corrige nombre y club; la llave se vuelve a dibujar con el mismo combate elegido. */
    private void editar(Inscrito i) {
        var r = dialogos.inscrito("Editar inscrito", TorneoQuery.bonito(i.nombre()), TorneoQuery.bonito(i.club()));
        if (r.isEmpty()) {
            return;
        }
        try {
            torneo.editarInscrito(evento, i.id(), r.get()[0], r.get()[1]);
            vista = releer.get().orElse(vista);
            aviso = null;
        } catch (RuntimeException ex) {
            aviso = "No se corrigió: " + ex.getMessage() + ".";
        }
        avisoReintentar = false;
        pintar(false);
    }

    private static Label apoyo(String texto) {
        var l = new Label(texto);
        l.getStyleClass().add("llave-barra-apoyo");
        return l;
    }

    /** «Semifinal 2»; la final, que es una sola, va sin número. */
    private String tituloCorto(IdCombate id) {
        int jugadores = forma(estado()).tamano() >> (id.ronda() - 1);
        var ronda = new Ronda(jugadores).nombre();
        return jugadores == 2 ? ronda : ronda + " " + id.posicion();
    }

    /**
     * Crea la pelea por el mismo camino que Sesiones y lleva a Jueces (spec 012 §B). Si no se puede (por ejemplo, ya
     * hay una pelea en vivo), no cambia nada: la Llave se queda con el aviso.
     */
    private void pelearEnVivo(CombateService.Vista v) {
        try {
            combates.servicio().pelearEnVivo(evento, v.id());
        } catch (IllegalStateException | IllegalArgumentException ex) {
            aviso = ex.getMessage();
            pintar(false);
            return;
        }
        aviso = null;
        go.accept(Nav.JUECES);
    }

    private void capturarPapel(CombateService.Vista v, String roja, String azul) {
        var cual = tituloCorto(v.combate().id()) + " · " + TorneoQuery.titulo(vista.division());
        combates.papel().capturar(cual, roja, azul, rondasEvento).ifPresent(r -> {
            try {
                combates.servicio().capturarPapel(evento, v.id(), r.ganador(), r.metodo(), r.round(), r.votos(),
                        null, null);
                aviso = null;
                seleccionado = null;
            } catch (IllegalStateException | IllegalArgumentException ex) {
                aviso = ex.getMessage();
            }
        });
        pintar(false);
    }

    private void anular(CombateService.Vista v) {
        combates.motivo().get().ifPresent(m -> {
            try {
                combates.servicio().anular(evento, v.id(), m);
                aviso = null;
            } catch (IllegalStateException | IllegalArgumentException ex) {
                aviso = ex.getMessage();
            }
        });
        pintar(false);
    }

    private Optional<Button> boton(String texto) {
        return todos(raiz).stream().filter(x -> x instanceof Button b && texto.equals(b.getText()))
                .map(Button.class::cast).findFirst();
    }

    private static List<Node> todos(Node n) {
        var out = new ArrayList<Node>();
        out.add(n);
        if (n instanceof javafx.scene.Parent p) {
            for (var h : p.getChildrenUnmodifiable()) {
                out.addAll(todos(h));
            }
        }
        return out;
    }

    private static Label contexto(String texto) {
        var l = new Label(texto);
        l.getStyleClass().add("llave-contexto");
        l.setWrapText(true); // la semilla o la línea del bloqueo se leen completas a 1100 px (DSK-150)
        l.setMinHeight(Region.USE_PREF_SIZE);
        return l;
    }

    private Node aviso() {
        var texto = new Label(aviso);
        texto.setWrapText(true);
        var icono = Icons.icon("circle-alert", 18);
        var fila = new HBox(10, icono, texto);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("llave-aviso");
        if (avisoReintentar) {
            var reintentar = Ui.secondary("Reintentar");
            reintentar.setOnAction(x -> sortear());
            fila.getChildren().addAll(Ui.grow(), reintentar);
        }
        return fila;
    }

    /** «Sorteo 3 listo. 4 combates y ningún descanso.» */
    private static String listo(EstadoLlave e) {
        int n = e.lugares().size();
        var llave = e.forma();
        long combates = llave.primeraRonda().stream().filter(c -> c.segundo() != null).count();
        int descansos = llave.tamano() - n;
        return "Sorteo " + e.numeroSorteo() + " listo. " + combates + (combates == 1 ? " combate" : " combates")
                + " y " + (descansos == 0 ? "ningún descanso" : descansos == 1 ? "1 descanso" : descansos + " descansos")
                + ".";
    }

    /** «Sorteo 3 · semilla 5F3A9C21». */
    private static String textoSorteo(EstadoLlave e) {
        return "Sorteo " + e.numeroSorteo() + " · semilla " + Long.toHexString(e.semilla()).toUpperCase();
    }

    /** «Bloqueada el 18 dic, 10:42 · sorteo 3 · la mesa pulsó «Bloquear sorteo»». */
    private String textoBloqueo(EstadoLlave e) {
        var ms = llaves.find(divisionId()).map(LlaveRepository.LlaveRow::bloqueadaMs).orElse(null);
        var texto = new StringBuilder("Bloqueada");
        if (ms != null) {
            var t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault());
            texto.append(" el ").append(t.getDayOfMonth()).append(' ').append(MESES[t.getMonthValue() - 1])
                    .append(", ").append(String.format("%02d:%02d", t.getHour(), t.getMinute()));
        }
        texto.append(" · sorteo ").append(e.numeroSorteo());
        String motivo = e.motivoBloqueo();
        if (TorneoService.MOTIVO_BOTON.equals(motivo)) {
            texto.append(" · la mesa pulsó «Bloquear sorteo»");
        } else if (TorneoService.MOTIVO_PRIMER_COMBATE.equals(motivo)) {
            texto.append(" · empezó el primer combate");
        } else if (motivo != null && !motivo.isBlank()) {
            texto.append(" · ").append(motivo);
        }
        return texto.toString();
    }

    // ------------------------------------------------------------------ acciones

    private void sortear() {
        if (animacion != null && animacion.corriendo()) {
            return;
        }
        try {
            torneo.sortear(evento, divisionId());
        } catch (RuntimeException ex) {
            aviso = ERROR_SORTEO;
            avisoReintentar = true;
            pintar(false);
            return;
        }
        aviso = null;
        avisoReintentar = false;
        pintar(true);
    }

    private void bloquear() {
        if (!dialogos.confirmar("Bloquear sorteo", "Ya no se podrá volver a sortear " + vista.titulo()
                + ". Para cambiar a alguien de lugar quedará «Mover de lugar», con motivo.", "Bloquear sorteo")) {
            return;
        }
        try {
            torneo.bloquear(evento, divisionId());
            aviso = null;
        } catch (IllegalStateException ex) {
            aviso = "No se bloqueó el sorteo: " + ex.getMessage() + ".";
        }
        avisoReintentar = false;
        pintar(false);
    }

    /** Desbloquea el sorteo con motivo obligatorio: la llave queda sorteada, sin bloquear, y se puede volver a sortear. */
    private void desbloquear() {
        var motivo = pedirMotivoDesbloqueo.get();
        if (motivo.isEmpty() || motivo.get().isBlank()) {
            return;
        }
        try {
            torneo.desbloquear(evento, divisionId(), motivo.get().strip());
            aviso = null;
        } catch (IllegalStateException | IllegalArgumentException ex) {
            aviso = "No se desbloqueó el sorteo: " + ex.getMessage() + ".";
        }
        avisoReintentar = false;
        pintar(false);
    }

    /** Diálogo del desbloqueo: confirma qué pasa y pide el motivo (obligatorio); vacío si se cancela. */
    static Optional<String> motivoDeDesbloquear() {
        var motivo = new TextField();
        motivo.setPromptText("Ej. se bloqueó por error");
        var conMotivo = Bindings.createBooleanBinding(
                () -> motivo.getText() != null && !motivo.getText().isBlank(), motivo.textProperty());
        var aceptado = new Modal("Desbloquear sorteo", new VBox(16,
                Ui.body("La llave queda sorteada y sin bloquear: se podrá volver a sortear o mover de lugar. "
                        + "El desbloqueo queda en la bitácora con su motivo."),
                Ui.field("Motivo", motivo)), "Desbloquear sorteo").aceptable(conMotivo).mostrar();
        return aceptado ? Optional.of(motivo.getText().strip()).filter(s -> !s.isEmpty()) : Optional.empty();
    }

    private void mover() {
        var nombres = nombres(estado());
        var etiquetas = new ArrayList<String>();
        for (int i = 0; i < nombres.size(); i++) {
            etiquetas.add("Lugar " + (i + 1) + (nombres.get(i) == null ? "" : " · " + nombres.get(i)));
        }
        var m = abrirMover.apply(new MoverLugarDialog(etiquetas));
        if (m.isEmpty()) {
            return;
        }
        try {
            torneo.mover(evento, divisionId(), m.get().a(), m.get().b(), m.get().motivo());
            aviso = null;
        } catch (IllegalStateException ex) {
            // El servicio rechaza si un combate por el que pasa alguno de los dos lugares ya tiene resultado.
            aviso = CON_RESULTADO + ". Elige lugares cuyos combates no tengan resultado; nada cambió.";
        } catch (IllegalArgumentException ex) {
            aviso = "No se movió: " + ex.getMessage() + ".";
        }
        avisoReintentar = false;
        pintar(false);
    }

    // ------------------------------------------------------------------ panel y lienzo

    private VBox panelInscritos(Map<Long, Label> origenes) {
        var lista = new VBox(10);
        if (vista.inscritos().isEmpty()) {
            lista.getChildren().add(Ui.support("Esta división no tiene inscritos."));
        }
        for (Inscrito i : vista.inscritos()) {
            var nombre = new Label(i.nombre());
            nombre.getStyleClass().add("llave-inscrito-nombre");
            nombre.setWrapText(true);
            nombre.setMaxWidth(Double.MAX_VALUE);
            nombre.setMinHeight(Region.USE_PREF_SIZE);
            origenes.put(i.id(), nombre);
            var club = new Label(i.club() == null ? "" : i.club());
            club.getStyleClass().add("llave-inscrito-club");
            club.setMinHeight(Region.USE_PREF_SIZE);
            club.setVisible(i.club() != null && !i.club().isBlank());
            var textos = new VBox(0, nombre, club);
            HBox.setHgrow(textos, Priority.ALWAYS);
            var linea = new HBox(8, textos);
            linea.setAlignment(Pos.CENTER_LEFT);
            botonEditar(i.id(), "Editar").ifPresent(linea.getChildren()::add);
            lista.getChildren().add(linea);
        }
        var titulo = new Label("Inscritos (" + vista.inscritos().size() + ")");
        titulo.getStyleClass().add("llave-inscritos-titulo");
        var panel = new VBox(12, titulo, lista);
        panel.getStyleClass().add("llave-inscritos");
        panel.setPrefWidth(ANCHO_PANEL);
        panel.setMinWidth(ANCHO_PANEL);
        panel.setMaxWidth(ANCHO_PANEL);
        return panel;
    }

    /** Los controles de zoom de arriba a la derecha: − y + (el porcentaje va entre los dos). */
    private HBox zoomControles(LlaveView llave, Text zoomLabel, List<Button> zoomBotones) {
        var alejar = new Button();
        alejar.getStyleClass().add("llave-zoom");
        alejar.setGraphic(Icons.icon("minus", 18));
        alejar.setAccessibleText("Alejar la llave");
        var acercar = new Button();
        acercar.getStyleClass().add("llave-zoom");
        acercar.setGraphic(Icons.icon("plus", 18));
        acercar.setAccessibleText("Acercar la llave");
        alejar.setOnAction(e -> cambiarZoom(llave, zoomLabel, -1));
        acercar.setOnAction(e -> cambiarZoom(llave, zoomLabel, 1));
        zoomBotones.add(alejar);
        zoomBotones.add(acercar);
        aplicarZoom(llave, zoomLabel);
        // El porcentaje va en una caja de ancho fijo: «85 %» y «100 %» no mueven los botones.
        var porcentaje = new StackPane(zoomLabel);
        porcentaje.setMinWidth(52);
        porcentaje.setPrefWidth(52);
        var barra = new HBox(4, alejar, porcentaje, acercar);
        barra.setAlignment(Pos.CENTER);
        return barra;
    }

    /** La tarjeta blanca con la llave dentro de un desplazamiento (con zoom y ajuste al ancho). */
    private VBox lienzo(LlaveView llave, Text zoomLabel, ScrollPane[] desplazableOut) {
        if (llave == null) {
            return new VBox();
        }
        // El alto sale del ancho que recibe: la escala depende del ancho y el alto de la llave, de la escala. Pedirlo
        // después de medir dejaba el área del tamaño de la escala anterior (cortaba la última fila o sobraba espacio).
        var desplazable = new ScrollPane(new Group(llave)) {
            @Override
            public javafx.geometry.Orientation getContentBias() {
                return javafx.geometry.Orientation.HORIZONTAL;
            }

            @Override
            protected double computePrefHeight(double ancho) {
                double escala = ajuste && ancho > 0
                        ? escalaAjustada(llave.getPrefWidth(), llave.getPrefHeight(), ancho - MARGEN_BARRA, ALTO_LLAVE)
                        : llave.getScaleY();
                // ALTO_LLAVE es lo que se ve de la llave: si no cabe a lo ancho, su barra horizontal va aparte.
                double barra = ancho > 0 && escala * llave.getPrefWidth() > ancho ? MARGEN_BARRA : 0;
                return Math.min(ALTO_LLAVE, escala * llave.getPrefHeight() + AIRE_BARRA) + barra
                        + getInsets().getTop() + getInsets().getBottom();
            }
        };
        desplazable.setFitToWidth(false);
        desplazable.setFitToHeight(false);
        desplazable.setPannable(true);
        llave.scaleYProperty().addListener((o, a, b) -> desplazable.requestLayout()); // el zoom a mano también la mide
        HBox.setHgrow(desplazable, Priority.ALWAYS);
        // Mientras no se toque el zoom, la llave cabe a lo ancho (entre 85 % y 100 %; lo demás se desplaza).
        desplazable.widthProperty().addListener((o, viejo, nuevo) -> {
            if (ajuste) {
                ajustar(llave, zoomLabel, nuevo.doubleValue() - MARGEN_BARRA);
            }
        });
        if (ajuste && desplazable.getWidth() > 0) {
            ajustar(llave, zoomLabel, desplazable.getWidth() - MARGEN_BARRA);
        }
        desplazableOut[0] = desplazable;

        // El marco recorta la cámara del sorteo (DSK-114): al acercarse, la llave no se sale de la tarjeta.
        var marco = new StackPane(desplazable);
        var recorte = new javafx.scene.shape.Rectangle();
        recorte.widthProperty().bind(marco.widthProperty());
        recorte.heightProperty().bind(marco.heightProperty());
        marco.setClip(recorte);
        var tarjeta = new VBox(marco);
        tarjeta.getStyleClass().add("llave-lienzo");
        HBox.setHgrow(tarjeta, Priority.ALWAYS);
        return tarjeta;
    }

    private void cambiarZoom(LlaveView llave, Text etiqueta, int paso) {
        ajuste = false;
        zoom = Math.max(0, Math.min(ZOOM.length - 1, zoom + paso));
        aplicarZoom(llave, etiqueta);
    }

    private void aplicarZoom(LlaveView llave, Text etiqueta) {
        poner(llave, etiqueta, ZOOM[zoom]);
    }

    private static void ajustar(LlaveView llave, Text etiqueta, double ancho) {
        poner(llave, etiqueta, escalaAjustada(llave.getPrefWidth(), llave.getPrefHeight(), ancho, ALTO_LLAVE));
    }

    /** Escala para que la llave quepa en el área (DSK-081): {@code min(ancho, alto)}, entre 85 % y 250 %. */
    static double escalaAjustada(double anchoLlave, double altoLlave, double ancho, double alto) {
        double z = Math.min(ancho / anchoLlave, alto / altoLlave);
        return Math.max(ZOOM_AJUSTE_MIN, Math.min(ZOOM_AJUSTE_MAX, z));
    }

    private static void poner(LlaveView llave, Text etiqueta, double z) {
        llave.setScaleX(z);
        llave.setScaleY(z);
        etiqueta.setText(Math.round(z * 100) + " %");
    }

    // ------------------------------------------------------------------ íconos (Lucide, trazo 2 en 24)

    /** Candado de 14 px: el de la llave bloqueada. */
    private static Pane candado(String variante) {
        var p = icono(variante, "P:M7 11V7a5 5 0 0 1 10 0v4");
        var cuerpo = new Rectangle(3, 11, 18, 11);
        cuerpo.setArcWidth(4);
        cuerpo.setArcHeight(4);
        trazo(cuerpo);
        ((Group) p.getChildren().get(0)).getChildren().add(cuerpo);
        p.getStyleClass().add("llave-candado");
        return p;
    }

    /** Un ícono de línea con los trazos {@code "P:<path>"}, como {@link Icons}, de 16 px. */
    private static Pane icono(String variante, String... trazos) {
        var group = new Group();
        for (var t : trazos) {
            var s = new SVGPath();
            s.setContent(t.substring(2));
            trazo(s);
            group.getChildren().add(s);
        }
        group.getTransforms().add(new javafx.scene.transform.Scale(16 / 24.0, 16 / 24.0, 0, 0));
        var holder = new Pane(group);
        holder.getStyleClass().add("icon");
        if (variante != null) {
            holder.getStyleClass().add(variante);
        }
        holder.setPrefSize(16, 16);
        holder.setMinSize(16, 16);
        holder.setMaxSize(16, 16);
        holder.setMouseTransparent(true);
        return holder;
    }

    private static void trazo(Shape s) {
        s.setFill(null);
        s.setStrokeWidth(2);
        s.setStrokeLineCap(StrokeLineCap.ROUND);
        s.setStrokeLineJoin(StrokeLineJoin.ROUND);
        s.getStyleClass().add("icon-shape");
    }
}
