package com.sigebox.central.ui.theme;

import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.help.HelpButton;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javafx.animation.Animation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;

/**
 * Barra lateral de la central v7 (spec 013, docs/design/v7.md §5.1 y §5.2): el logo SIGEBOX, el bloque «EVENTO · nombre»
 * con su avance ("2 de 5") y los pasos con ícono en el orden de la spec 012 (Evento, Divisiones, Sesiones | Jueces, En
 * vivo, Resultado); los pasos terminados llevan ✓ y En vivo un punto que late mientras hay un round abierto. Abajo, los
 * enlaces (Inicio, Bitácora), el "?" de ayuda, el tema y el chip de conexión: jueces conectados sobre esperados y la
 * dirección {@code IP:puerto}. Misma API que {@link StepsBar}: {@link #select} y {@link #showEvent}.
 */
public final class SideNav extends VBox implements PageHeader.NavBar {

    /** Ícono de cada paso conocido; un paso sin ícono no lleva ninguno. */
    private static final Map<String, String> ICONS = Map.of("funcion", "calendar", "torneo", "layers", "sesiones",
            "list-ordered", "jueces", "users", "rounds", "activity", "resultado", "trophy");

    /** Paso ante el que va el separador de la barra: Evento, Divisiones y Sesiones | Jueces, En vivo y Resultado. */
    static final String SEPARA_ANTES = "jueces";

    /** Tamaño en px del «3/3» del chip. */
    private static final double CHIP_CIFRA = 15;

    /** Lo que dice el chip: jueces conectados sobre esperados y la dirección de la central. */
    record Conexion(int conectados, int esperados, String direccion) {

        String estado() {
            if (conectados <= 0) {
                return "ninguno";
            }
            return esperados > 0 && conectados >= esperados ? "todos" : "faltan";
        }
    }

    private final Map<String, Button> steps = new LinkedHashMap<>();
    private final Map<String, Button> links = new LinkedHashMap<>();
    private final Map<String, Node> checks = new LinkedHashMap<>();
    private final VBox stepsBox = new VBox(2);
    private final VBox eventBox = new VBox(2);
    private final Label eventName = new Label();
    private final Label eventProgress = new Label();
    private final StackPane liveDot = new StackPane();
    private final String liveId;
    private final HBox chip = new HBox(8);
    private final StackPane chipIcon = new StackPane();
    private final Label chipAddress = new Label();
    private final Cifra chipCount;
    private final LiveRefresh<Conexion> chipLive;
    private JudgeHub.Presencias hub;
    private String chipFight;
    private int chipExpected;
    private String chipDirection = "";
    private Conexion chipShown = new Conexion(0, 0, "");
    private Animation pulse;
    private String currentId;
    private boolean live;

    /**
     * @param liveId id del paso que muestra el punto en vivo (o {@code null})
     */
    public SideNav(List<StepsBar.Item> stepItems, List<StepsBar.Item> linkItems, String liveId,
            Consumer<String> onSelect) {
        this.liveId = liveId;
        cargarFuentes();
        chipCount = new Cifra("0/0", CHIP_CIFRA);
        getStyleClass().addAll("side-nav", "v7");
        setFillWidth(true);
        eventBox.getStyleClass().add("side-event");
        // En mayúsculas desde el código (LabelsTest toma todo literal en mayúsculas por un tipo de evento).
        var eventEyebrow = new Label("Evento".toUpperCase(java.util.Locale.ROOT));
        eventEyebrow.getStyleClass().add("side-event-eyebrow");
        eventName.getStyleClass().add("side-event-name");
        eventProgress.getStyleClass().add("side-event-progress");
        eventBox.getChildren().addAll(eventEyebrow, eventName, eventProgress);
        stepsBox.getStyleClass().add("side-steps");
        for (var item : stepItems) {
            if (item.id().equals(SEPARA_ANTES) && !stepsBox.getChildren().isEmpty()) {
                var sep = new Region();
                sep.getStyleClass().add("side-sep");
                stepsBox.getChildren().add(sep);
            }
            var b = new Button(item.label());
            b.getStyleClass().setAll("side-step");
            b.setMaxWidth(Double.MAX_VALUE);
            b.setAlignment(Pos.CENTER_LEFT);
            var icon = ICONS.get(item.id());
            if (icon != null) {
                b.setGraphic(Icons.icon(icon, 18));
            }
            var check = Icons.icon("check", 14);
            check.getStyleClass().add("side-check");
            show(check, false);
            checks.put(item.id(), check);
            var row = new HBox(b, check);
            row.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(b, javafx.scene.layout.Priority.ALWAYS);
            if (item.id().equals(liveId)) {
                var core = new Circle(4);
                core.getStyleClass().add("live-dot");
                var ring = new Circle(4);
                ring.getStyleClass().add("live-ring");
                liveDot.getChildren().addAll(ring, core);
                liveDot.getStyleClass().add("side-live");
                show(liveDot, false);
                row.getChildren().add(1, liveDot);
            }
            b.setOnAction(e -> onSelect.accept(item.id()));
            steps.put(item.id(), b);
            stepsBox.getChildren().add(row);
        }
        var bottom = new VBox(2);
        bottom.getStyleClass().add("side-bottom");
        for (var item : linkItems) {
            var b = new Button(item.label());
            b.getStyleClass().setAll("side-link");
            b.setMaxWidth(Double.MAX_VALUE);
            b.setAlignment(Pos.CENTER_LEFT);
            b.setOnAction(e -> onSelect.accept(item.id()));
            links.put(item.id(), b);
            bottom.getChildren().add(b);
        }
        // Ayuda y tema, cada uno en su fila con su etiqueta a la izquierda (alineada con Inicio y Bitácora) y su ícono a la
        // derecha. La ayuda reutiliza el botón de HelpButton (abre el panel) sin su zona de 36 px ni su estilo v5.
        var help = HelpButton.bar();
        help.getStyleClass().setAll("button", "side-help");
        help.setText("Ayuda de conexión");
        help.setGraphic(Icons.icon("circle-question-mark", 18));
        fila(help);
        var theme = new Button(Theme.mode().toggleLabel());
        theme.getStyleClass().setAll("side-link", "theme-toggle");
        theme.setGraphic(Icons.icon(temaIcono(Theme.mode()), 18));
        fila(theme);
        theme.setOnAction(e -> {
            var mode = Theme.toggle();
            var raiz = getScene() != null ? getScene().getRoot() : this;
            Logo.recolor(raiz, mode);
            marcasEnRojoEsquina(raiz);
            theme.setText(mode.toggleLabel());
            theme.setGraphic(Icons.icon(temaIcono(mode), 18));
        });
        bottom.getChildren().addAll(help, theme);
        var spacer = new Region();
        VBox.setVgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        var logo = Logo.sigebox(BRAND_HEIGHT);
        marcasEnRojoEsquina(logo);
        var brand = new HBox(logo);
        brand.getStyleClass().add("side-brand");
        brand.setAlignment(Pos.CENTER_LEFT);
        chip.getStyleClass().add("conexion-chip");
        chip.setAlignment(Pos.CENTER_LEFT);
        chipIcon.getStyleClass().add("conexion-icon");
        chipAddress.getStyleClass().add("conexion-direccion");
        chip.getChildren().addAll(chipIcon, chipCount, chipAddress);
        chipLive = LiveRefresh.watch(this, LiveRefresh.DIRECT, this::leerConexion, this::dibujarConexion);
        getChildren().addAll(brand, eventBox, stepsBox, spacer, bottom, chip);
        show(eventBox, false);
        show(chip, false);
    }

    /** El botón de tema ofrece el otro tema: luna para ir al oscuro, sol para ir al claro. */
    private static String temaIcono(Theme.Mode actual) {
        return actual == Theme.Mode.DARK ? "sun" : "moon";
    }

    /** Fila de la zona de abajo: texto a la izquierda y el ícono a su derecha. */
    private static void fila(Button b) {
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        b.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
    }

    private static boolean fuentesCargadas;

    /**
     * {@link Cifra} mide su celda con Montserrat ExtraBold y guarda el ancho por tamaño. Si la primera medida se hace sin
     * la fuente cargada sale con la de reserva, más angosta, y el «0» (la cifra más ancha) ya no cabe en su celda: el chip
     * dice «/3» en vez de «0/3». La app carga las fuentes al arrancar; esto lo asegura también fuera de ella.
     */
    private static synchronized void cargarFuentes() {
        if (!fuentesCargadas) {
            Theme.loadFonts();
            fuentesCargadas = true;
        }
    }

    /** Alto en px del logo de la barra. */
    private static final double BRAND_HEIGHT = 28;

    /** Relleno original de la ruta «BOX» en el dibujo de {@link Logo} (la esquina roja usa el mismo). */
    private static final String ROJO_ESQUINA_DIBUJO = "#B22234";
    /** «BOX» en rojo-esquina de §2.1: claro y oscuro (§4.1, 5,62:1 sobre la superficie oscura). */
    private static final Color ROJO_ESQUINA_CLARO = Color.web("#B22234");
    private static final Color ROJO_ESQUINA_OSCURO = Color.web("#FF7A8A");

    /**
     * DSK-123 (docs/design/v7.md §4.1): «BOX» va en rojo-esquina en los dos temas. {@link Logo} pinta cada ruta con su
     * relleno de dibujo, así que en oscuro «BOX» quedaba en #B22234 (2,1:1 sobre la superficie). Aquí se corrige la ruta
     * roja de la palabra (la de más a la derecha; la esquina roja del ring va a la izquierda), en cada logo bajo {@code raiz}.
     */
    static void marcasEnRojoEsquina(Node raiz) {
        var color = Theme.mode() == Theme.Mode.DARK ? ROJO_ESQUINA_OSCURO : ROJO_ESQUINA_CLARO;
        for (var logo : raiz.lookupAll(".logo")) {
            rutas(logo).stream()
                    .filter(p -> ROJO_ESQUINA_DIBUJO.equalsIgnoreCase(String.valueOf(p.getUserData())))
                    .max(java.util.Comparator.comparingDouble(p -> p.getBoundsInParent().getMinX()))
                    .ifPresent(p -> p.setFill(color));
        }
    }

    private static List<SVGPath> rutas(Node n) {
        var out = new java.util.ArrayList<SVGPath>();
        if (n instanceof SVGPath p) {
            out.add(p);
        } else if (n instanceof javafx.scene.Parent parent) {
            for (var hijo : parent.getChildrenUnmodifiable()) {
                out.addAll(rutas(hijo));
            }
        }
        return out;
    }

    // ---- Chip de conexión (v7 §5.2) ----

    /**
     * De dónde sale la cuenta del chip: las presencias del hub, en memoria; el chip nunca consulta la base de datos.
     * Se redibuja cada segundo y al momento con los avisos del servidor ({@link LiveRefresh#EVENTS}) mientras la barra
     * está en escena.
     */
    public void conexion(JudgeHub.Presencias hub) {
        this.hub = hub;
        refrescarConexion();
    }

    /**
     * La pelea a la que pertenece el chip: sus jueces conectados (de {@code fightId}, o ninguno si es {@code null})
     * sobre los {@code esperados} y la dirección que se da a los jueces.
     */
    public void showConexion(String fightId, int esperados, String direccion) {
        chipFight = fightId;
        chipExpected = Math.max(0, esperados);
        chipDirection = direccion == null ? "" : direccion;
        refrescarConexion();
    }

    /** Vuelve a leer las presencias del hub y redibuja el chip ya. */
    public void refrescarConexion() {
        chipLive.poke();
    }

    private Conexion leerConexion() {
        int conectados = 0;
        if (hub != null && chipFight != null) {
            conectados = (int) hub.presencia(chipFight).stream()
                    .filter(p -> p.enlace() == JudgeHub.Enlace.CONECTADO).count();
        }
        return new Conexion(conectados, chipExpected, chipDirection);
    }

    private void dibujarConexion(Conexion c) {
        chipShown = c;
        var cuenta = c.conectados() + "/" + c.esperados();
        if (!chipCount.getText().equals(cuenta)) {
            chipCount.setText(cuenta);
        }
        chipAddress.setText(c.direccion());
        show(chipAddress, !c.direccion().isEmpty());
        chip.getStyleClass().removeAll("chip-todos", "chip-faltan", "chip-ninguno");
        chip.getStyleClass().add("chip-" + c.estado());
        chipIcon.getChildren().setAll(Icons.icon(c.conectados() > 0 ? "wifi" : "wifi-off", 18));
        chip.setAccessibleText("Jueces conectados: " + c.conectados() + " de " + c.esperados()
                + (c.direccion().isEmpty() ? "" : ". Dirección " + c.direccion()));
    }

    /** Lo que dice el chip: «2/3 192.168.43.1:8765» (sin dirección, solo la cuenta). */
    public String chipText() {
        return chipShown.conectados() + "/" + chipShown.esperados()
                + (chipShown.direccion().isEmpty() ? "" : " " + chipShown.direccion());
    }

    /** «todos» (verde), «faltan» (ámbar) o «ninguno» (gris), según los jueces conectados sobre los esperados. */
    public String chipEstado() {
        return chipShown.estado();
    }

    /** {@code true} si el chip se ve: solo dentro de un evento. */
    public boolean chipVisible() {
        return chip.isVisible();
    }

    /** Marca el paso o enlace de la pantalla visible; un id que no está en la barra no marca ninguno. */
    public void select(String id) {
        currentId = steps.containsKey(id) || links.containsKey(id) ? id : null;
        for (var group : List.of(steps, links)) {
            group.forEach((k, b) -> {
                b.getStyleClass().remove("current");
                if (k.equals(currentId)) {
                    b.getStyleClass().add("current");
                }
            });
        }
    }

    /** Igual que {@link StepsBar#showEvent}: fuera de un evento solo logo, "?", tema y {@code keepLink}. */
    public void showEvent(boolean inEvent, String keepLink) {
        show(stepsBox, inEvent);
        show(eventBox, inEvent && !eventName.getText().isEmpty());
        links.forEach((k, b) -> show(b, inEvent || k.equals(keepLink)));
        show(chip, inEvent);
        setLive(live && inEvent);
    }

    /** Evento actual y su avance: pelea {@code current} de {@code total}; {@code name} nulo lo oculta. */
    public void showProgress(String name, int current, int total) {
        eventName.setText(name == null ? "" : name);
        eventProgress.setText(name == null || total <= 0 ? "" : current + " de " + total);
        show(eventBox, name != null && stepsBox.isVisible());
    }

    /** Marca con ✓ los pasos terminados ({@code done}) y quita la marca a los demás. */
    public void markDone(java.util.Collection<String> done) {
        checks.forEach((k, c) -> {
            show(c, done.contains(k));
            steps.get(k).getStyleClass().remove("done");
            if (done.contains(k)) {
                steps.get(k).getStyleClass().add("done");
            }
        });
    }

    /** Punto en vivo junto al paso {@code liveId}: late mientras hay un round abierto (sin latido si se reduce). */
    public void setLive(boolean on) {
        live = on;
        boolean visible = on && liveId != null && stepsBox.isVisible();
        show(liveDot, visible);
        if (visible && pulse == null && !liveDot.getChildren().isEmpty()) {
            pulse = Motion.pulse(liveDot.getChildren().get(0));
        } else if (!visible && pulse != null) {
            pulse.stop();
            pulse = null;
        }
    }

    /** {@code true} si el punto en vivo se ve. */
    public boolean isLive() {
        return liveDot.isVisible();
    }

    /** {@code true} si el punto en vivo late (falso con movimiento reducido). */
    public boolean isPulsing() {
        return pulse != null;
    }

    /** Texto del avance del evento ("2 de 5"), vacío si no hay. */
    public String progressText() {
        return eventProgress.getText();
    }

    /** {@code true} si el paso lleva ✓. */
    public boolean isDone(String id) {
        var c = checks.get(id);
        return c != null && c.isVisible();
    }

    /** {@code true} si el paso tiene ícono. */
    public boolean hasIcon(String id) {
        var b = steps.get(id);
        return b != null && b.getGraphic() != null;
    }

    private static void show(Node node, boolean on) {
        node.setVisible(on);
        node.setManaged(on);
    }

    /** Id del paso o enlace activo, o {@code null}. */
    public String currentId() {
        return currentId;
    }

    /** Ids de los pasos en orden. */
    public List<String> stepIds() {
        return List.copyOf(steps.keySet());
    }
}
