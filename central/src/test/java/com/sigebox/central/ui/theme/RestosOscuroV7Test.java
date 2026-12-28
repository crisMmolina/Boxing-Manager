package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.server.JudgeHub.Presencia;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.setup.SetupScreen;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.Pelea;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Shape;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-146: En vivo, Jueces y las barras de desplazamiento sin restos del tema anterior (casi negro y dorado). En vez de
 * buscar los colores viejos, exige que cada color que se pinta sea un token -sg7- del tema. Datos inventados.
 */
class RestosOscuroV7Test {

    private static final PseudoClass FOCO = PseudoClass.getPseudoClass("focused");
    private static final PseudoClass PUNTERO = PseudoClass.getPseudoClass("hover");

    @TempDir
    Path dir;

    private Database db;
    private final List<Scene> escenas = new ArrayList<>();
    private JudgeHub hub;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrir() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        FxTest.onFx(() -> {
            escenas.forEach(s -> s.setRoot(new StackPane()));
            Theme.setReducedMotion(null);
            tema(Theme.Mode.LIGHT);
            return null;
        });
        if (hub != null) {
            hub.close();
        }
        db.close();
    }

    private static void tema(Theme.Mode modo) {
        if (Theme.mode() != modo) {
            Theme.toggle();
        }
    }

    private Parent montar(Node pantalla) {
        var pagina = new VBox(pantalla);
        pagina.getStyleClass().addAll("app-root", "content");
        var scene = new Scene(pagina, 1040, 900);
        Theme.apply(scene);
        escenas.add(scene);
        medir(pagina);
        return pagina;
    }

    private static void medir(Parent raiz) {
        for (int i = 0; i < 3; i++) {
            raiz.applyCss();
            raiz.layout();
        }
    }

    /** Tres jueces: uno envió, uno sigue calificando y uno se cayó con el round abierto. */
    private Node enVivo() {
        var f = "pelea-1";
        new PeleaRepository(db).save(new Pelea(f, "Roja Inventada", "Azul Inventado", 3, 3, EstadoPelea.EN_CURSO,
                "2026-12-01"));
        var lugares = new LugarJuezRepository(db);
        for (int n = 1; n <= 3; n++) {
            lugares.save(new LugarJuez(f, n, "Juez Inventado " + n, "D-" + n, "fp", EstadoConexion.CONECTADO, "central",
                    1L));
        }
        var rounds = new RoundService(db, new RoundService.Broadcaster() {
            @Override
            public void roundOpened(String fightId, int round) {
            }

            @Override
            public void roundClosed(String fightId, int round, boolean forced) {
            }
        }, () -> 5_000L);
        rounds.openRound(f, 1);
        var screens = new Screens<Node>();
        RoundsScreen.register(screens, rounds, new DescuentoService(db, ServerEvents.NONE, () -> 5_000L), () -> f,
                () -> { }, null, new JudgeHub.Presencias() {
                    @Override
                    public List<Presencia> presencia(String fightId) {
                        return List.of(new Presencia(1, Enlace.CONECTADO, 103_000),
                                new Presencia(2, Enlace.CONECTADO, 103_000),
                                new Presencia(3, Enlace.SIN_CONEXION, 80_000));
                    }

                    @Override
                    public long ahora() {
                        return 105_000;
                    }
                });
        return screens.show(RoundsScreen.ID);
    }

    private Node jueces() {
        var tokens = new SeatTokens();
        var fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 1));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), () -> 100_000L);
        fights.create("Roja Inventada", "Azul Inventado", 3, 3);
        var screens = new Screens<Node>();
        new SetupScreen(fights, hub, 8765, () -> { }, Runnable::run).register(screens, "jueces", "Jueces");
        return screens.show("jueces");
    }

    /** La lista «Red de esta laptop»: si esta máquina tiene una sola red, se pone igual que en {@code SetupScreen}. */
    private static ComboBox<?> red(Parent raiz) {
        var tarjeta = (Parent) raiz.lookup(".direccion-card");
        for (var n : todos(tarjeta)) {
            if (n instanceof ComboBox<?> c) {
                return c;
            }
        }
        var lista = new ComboBox<>(FXCollections.observableArrayList("192.168.0.2", "10.0.0.2"));
        lista.setValue("192.168.0.2");
        ((VBox) tarjeta.getChildrenUnmodifiable().get(0)).getChildren().add(Ui.field("Red de esta laptop", lista));
        medir(raiz);
        return lista;
    }

    private static List<Node> todos(Node n) {
        var out = new ArrayList<Node>();
        out.add(n);
        if (n instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(h -> out.addAll(todos(h)));
        }
        return out;
    }

    /** Los tokens -sg7- del tema puesto: color → nombre. */
    private static Map<Color, String> paleta() throws Exception {
        var out = new LinkedHashMap<Color, String>();
        Pattern.compile("(-sg7-[a-z0-9-]+):\\s*(#[0-9A-Fa-f]{6})").matcher(ThemeTest.read(Theme.mode().stylesheet()))
                .results().forEach(m -> out.putIfAbsent(Color.web(m.group(2)), m.group(1)));
        assertTrue(out.size() > 15, out.toString());
        return out;
    }

    /** Cada color opaco que se pinta bajo {@code raiz} y que no es un token v7, con el nodo que lo pinta. */
    private static List<String> ajenos(Node raiz) throws Exception {
        var paleta = paleta();
        var out = new TreeSet<String>();
        Predicate<Object> ajeno = p -> p != null && !(p instanceof Color c && (c.getOpacity() == 0 || paleta.containsKey(c)));
        for (var n : todos(raiz)) {
            if (!visible(n) || deUnQr(n)) {
                continue;
            }
            var quien = n.getClass().getSimpleName() + n.getStyleClass();
            if (n instanceof Region r) {
                if (r.getBackground() != null && r.getWidth() > 0) {
                    r.getBackground().getFills().stream().filter(f -> ajeno.test(f.getFill()))
                            .forEach(f -> out.add("fondo " + f.getFill() + " en " + quien));
                }
                if (r.getBorder() != null) {
                    r.getBorder().getStrokes().stream().filter(b -> b.getWidths().getTop() > 0)
                            .filter(b -> ajeno.test(b.getTopStroke()))
                            .forEach(b -> out.add("borde " + b.getTopStroke() + " en " + quien));
                }
            } else if (n instanceof Text t && !t.getText().isBlank() && ajeno.test(t.getFill())) {
                out.add("texto «" + t.getText() + "» " + t.getFill() + " en " + t.getParent().getStyleClass());
            } else if (n instanceof Shape s && !(n instanceof Text)) {
                if (ajeno.test(s.getStroke())) {
                    out.add("trazo " + s.getStroke() + " en " + quien + " de " + s.getParent().getStyleClass());
                }
                if (ajeno.test(s.getFill())) {
                    out.add("relleno " + s.getFill() + " en " + quien + " de " + s.getParent().getStyleClass());
                }
            }
        }
        return List.copyOf(out);
    }

    private static boolean visible(Node n) {
        for (var p = n; p != null; p = p.getParent()) {
            if (!p.isVisible()) {
                return false;
            }
        }
        return true;
    }

    /** El QR va en blanco y negro en los dos temas: así lo lee la cámara. */
    private static boolean deUnQr(Node n) {
        for (var p = n; p != null; p = p.getParent()) {
            if (p instanceof ImageView || p.getStyleClass().contains("seat-qr-box") || p.getStyleClass().contains("seat-qr")) {
                return true;
            }
        }
        return false;
    }

    private static Button boton(Node raiz, String texto) {
        return todos(raiz).stream().filter(n -> n instanceof Button b && b.getText() != null
                && b.getText().toLowerCase().startsWith(texto)).map(Button.class::cast).findFirst().orElseThrow();
    }

    @Test
    void enVivoOscuroNoUsaColoresAnteriores() throws Exception {
        FxTest.onFx(() -> {
            tema(Theme.Mode.DARK);
            var raiz = montar(enVivo());
            var aviso = (Region) raiz.lookup(".judge-down");
            assertTrue(aviso.isVisible(), "el juez 3 está caído");
            assertEquals(List.of(), ajenos(raiz));
            assertEquals(Color.web("#3D3212"), aviso.getBackground().getFills().get(0).getFill(), "ámbar suave (§5.14)");
            for (var nombre : List.of("cerrar round", "aplicar")) {
                var b = boton(raiz, nombre);
                for (var estado : List.of(FOCO, PUNTERO)) {
                    b.pseudoClassStateChanged(estado, true);
                    b.applyCss();
                    assertEquals(List.of(), ajenos(b), nombre + " con " + estado);
                    b.pseudoClassStateChanged(estado, false);
                }
            }
            return null;
        });
    }

    @Test
    void juecesOscuroNoUsaColoresAnteriores() throws Exception {
        FxTest.onFx(() -> {
            tema(Theme.Mode.DARK);
            var raiz = montar(jueces());
            var red = red(raiz);
            assertEquals(List.of(), ajenos(raiz));
            red.pseudoClassStateChanged(FOCO, true);
            red.applyCss();
            assertEquals(List.of(), ajenos(red), "la lista con foco");
            assertFalse(todos(raiz).stream().filter(n -> n.getStyleClass().contains("juez-gris")).toList().isEmpty(),
                    "el ícono sin conexión");
            return null;
        });
    }

    /** Abierta, la IP elegida y la que está bajo el puntero se leen: texto y fondo distintos, 4,5:1 o más. */
    @Test
    void laListaDeRedesAbiertaSeLee() throws Exception {
        for (var modo : Theme.Mode.values()) {
            var ventana = FxTest.onFx(() -> {
                tema(modo);
                db.close();
                db = Database.open(dir.resolve("lista-" + modo + ".db"));
                var raiz = montar(jueces());
                var stage = new Stage();
                stage.setScene(raiz.getScene());
                stage.show();
                red(raiz).show();
                return stage;
            });
            try {
                FxTest.onFx(() -> {
                    var red = red(ventana.getScene().getRoot());
                    var abierta = (Parent) ((ComboBoxListViewSkin<?>) red.getSkin()).getPopupContent();
                    medir(abierta);
                    var celdas = todos(abierta).stream().filter(n -> n instanceof ListCell<?> c && !c.isEmpty())
                            .map(n -> (ListCell<?>) n).toList();
                    assertTrue(celdas.stream().anyMatch(ListCell::isSelected), "la IP elegida está en la lista");
                    for (var celda : celdas) {
                        for (var puntero : List.of(false, true)) {
                            celda.pseudoClassStateChanged(PUNTERO, puntero);
                            celda.applyCss();
                            var fondos = celda.getBackground().getFills();
                            var fondo = (Color) fondos.get(fondos.size() - 1).getFill();
                            var quien = modo + " «" + celda.getText() + "» elegida=" + celda.isSelected() + " puntero="
                                    + puntero + ": " + celda.getTextFill() + " sobre " + fondo;
                            assertTrue(contraste((Color) celda.getTextFill(), fondo) >= 4.5, quien);
                            assertTrue(paleta().containsKey(fondo), quien);
                        }
                        celda.pseudoClassStateChanged(PUNTERO, false);
                    }
                    var capturas = System.getenv("SIGEBOX_SCREENSHOTS");
                    if (capturas != null && !capturas.isBlank()) {
                        guardar(Files.createDirectories(Path.of(capturas)).resolve("resto-jueces-lista-abierta-"
                                + (modo == Theme.Mode.LIGHT ? "claro.png" : "oscuro.png")), abierta.snapshot(null, null));
                    }
                    return null;
                });
            } finally {
                FxTest.onFx(() -> {
                    ventana.close();
                    return null;
                });
                hub.close();
                hub = null;
            }
        }
    }

    private static double contraste(Color a, Color b) {
        double x = luz(a);
        double y = luz(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double luz(Color c) {
        return 0.2126 * lineal(c.getRed()) + 0.7152 * lineal(c.getGreen()) + 0.0722 * lineal(c.getBlue());
    }

    private static double lineal(double v) {
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    @Test
    void lasBarrasDeDesplazamientoSiguenElTema() throws Exception {
        for (var modo : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                tema(modo);
                var grande = new Region();
                grande.setMinSize(3000, 3000);
                var lista = new ScrollPane(grande);
                lista.setPrefSize(600, 600);
                var raiz = montar(lista);
                var barras = todos(raiz).stream().filter(n -> n instanceof ScrollBar b && b.isVisible()).toList();
                assertEquals(2, barras.size(), "vertical y horizontal");
                for (var barra : barras) {
                    assertEquals(List.of(), ajenos(barra), modo.toString());
                    var pulgar = (Region) barra.lookup(".thumb");
                    var fondo = pulgar.getBackground().getFills().get(0).getFill();
                    assertEquals("-sg7-campo", paleta().get(fondo), "el pulgar se distingue del fondo");
                    assertTrue(Math.min(pulgar.getWidth(), pulgar.getHeight()) >= 6,
                            "se puede tomar con el ratón: " + pulgar.getWidth() + "x" + pulgar.getHeight() + " en "
                                    + ((Region) barra).getWidth() + "x" + ((Region) barra).getHeight());
                }
                return null;
            });
        }
    }

    @Test
    void laBarraDeLaAyudaTambienSigueElTema() throws Exception {
        for (var modo : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                tema(modo);
                var largo = new Region();
                largo.setMinHeight(3000);
                var lista = new ScrollPane(largo);
                lista.getStyleClass().add("help-scroll");
                lista.setPrefSize(300, 600);
                var panel = new VBox(lista); // como en HelpPanel
                panel.getStyleClass().add("help-panel");
                var raiz = montar(panel);
                var barra = todos(raiz).stream().filter(n -> n instanceof ScrollBar b && b.isVisible()).findFirst()
                        .orElseThrow();
                assertEquals(List.of(), ajenos(barra), modo.toString());
                var pulgar = (Region) barra.lookup(".thumb");
                pulgar.pseudoClassStateChanged(PUNTERO, true);
                pulgar.applyCss();
                assertEquals("-sg7-texto-2", paleta().get(pulgar.getBackground().getFills().get(0).getFill()),
                        "se aclara con el puntero, como las demás");
                return null;
            });
        }
    }

    // ------------------------------------------------------------ capturas

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturas() throws Exception {
        var out = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        FxTest.onFx(() -> {
            var vivo = montar(enVivo());
            db.close();
            db = Database.open(dir.resolve("jueces.db")); // solo puede haber una pelea sin cerrar
            var raiz = new VBox(jueces());
            var lista = new ScrollPane(raiz);
            lista.setPrefSize(980, 520);
            var conBarra = montar(lista);
            red(conBarra);
            for (var modo : Theme.Mode.values()) {
                tema(modo);
                var t = modo == Theme.Mode.LIGHT ? "-claro.png" : "-oscuro.png";
                foto(out.resolve("resto-en-vivo" + t), vivo.getScene());
                foto(out.resolve("resto-jueces-red" + t), conBarra.getScene());
            }
            return null;
        });
    }

    private static void foto(Path archivo, Scene scene) throws Exception {
        Theme.apply(scene);
        medir(scene.getRoot());
        scene.snapshot(null);
        guardar(archivo, scene.snapshot(null));
    }

    private static void guardar(Path archivo, WritableImage img) throws Exception {
        var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < buf.getHeight(); y++) {
            for (int x = 0; x < buf.getWidth(); x++) {
                buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", archivo.toFile());
    }
}
