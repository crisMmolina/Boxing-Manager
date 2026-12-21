package com.sigebox.central.ui.inicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.App;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.ConcentradoScreen;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.LlaveScreen;
import com.sigebox.central.ui.torneo.SesionesScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import javafx.event.Event;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-093 (spec 012 §E): la barra lateral sigue el orden del evento. Datos inventados. */
class NavTorneoTest {

    private static final String EVENTO = "ev-barra";

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private SesionService sesiones;
    private PeleasDelEvento peleas;
    private FuncionService funciones;
    private Screens<Node> screens;
    private StackPane content;
    private SideNav bar;
    private Scene scene;

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
        query = new TorneoQuery(db, () -> Optional.of(EVENTO));
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        var combates = new CombateService(db, query.torneo(), fights, resultados);
        sesiones = new SesionService(db, query.torneo(), combates);
        funciones = new FuncionService(db, fights);
        peleas = new PeleasDelEvento(db, query.torneo(), combates, sesiones, funciones);
        FxTest.onFx(() -> {
            ventana();
            return null;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scene.setRoot(new StackPane());
            return null;
        });
        db.close();
    }

    /** La barra y las pantallas del torneo, enlazadas como en {@code App}. */
    private void ventana() {
        screens = new Screens<>();
        content = new StackPane();
        ConcentradoScreen.register(screens, query, this::ir, TorneoQuery.DIALOGOS, LiveRefresh.DIRECT);
        LlaveScreen.register(screens, query, db, this::ir);
        bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, this::ir);
        screens.onChange(s -> {
            Nav.apply(bar, s.id());
            Nav.markDone(bar, s.id());
        });
        scene = new Scene(new StackPane(bar, content), 1280, 800);
    }

    private void ir(String id) {
        content.getChildren().setAll(screens.show(id));
    }

    private void conDivisiones() {
        query.torneo().revisar(EVENTO, FILAS);
        query.torneo().confirmar(EVENTO);
    }

    private void sortear() {
        conDivisiones();
        query.torneo().divisiones(EVENTO).forEach(d -> query.torneo().sortear(EVENTO, d.id()));
    }

    // ------------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLaBarraEnSusEstados() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            ventanaDeLaApp();
            return null;
        });
        capturar(out, "divisiones-sin-concentrado", () -> pulsar("Divisiones"));
        sortear();
        var primera = sesiones.sesiones(EVENTO).get(0).peleas().get(0);
        sesiones.capturarPapel(EVENTO, primera.combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        capturar(out, "divisiones", () -> pulsar("Divisiones"));
        capturar(out, "llave", () -> {
            pulsar("Divisiones");
            var fila = all(content).stream().filter(n -> n.getStyleClass().contains("cartelera-row")).findFirst()
                    .orElseThrow(() -> new AssertionError("sin filas de división"));
            Event.fireEvent(fila, new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10, MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, false, false, true, null));
            assertEquals(LlaveScreen.ID, screens.currentId());
        });
        capturar(out, "sesiones", () -> pulsar("Sesiones"));
        // La barra sola con un round abierto en En vivo: ✓ en los pasos anteriores y el punto en vivo.
        for (var mode : Theme.Mode.values()) {
            var img = FxTest.onFx(() -> {
                tema(mode);
                Nav.apply(bar, RoundsScreen.ID);
                Nav.markDone(bar, RoundsScreen.ID);
                bar.setLive(true);
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                return bar.snapshot(null, null);
            });
            escribir(out.resolve("barra-en-vivo-" + sufijo(mode) + ".png"), img);
        }
    }

    /** La ventana principal como la arma {@code App}: barra a la izquierda y la pantalla con desplazamiento. */
    private void ventanaDeLaApp() {
        ventana();
        SesionesScreen.register(screens, query, sesiones, this::ir, SesionesScreen.acciones(() -> { }));
        screens.onChange(s -> {
            Nav.apply(bar, s.id());
            Nav.showProgress(bar, peleas, EVENTO, "Copa Inventada");
            Nav.markDone(bar, s.id());
        });
        content = new StackPane();
        var root = new BorderPane();
        root.getStyleClass().add("app-root");
        root.setLeft(bar);
        var page = new VBox(content);
        page.getStyleClass().add("content");
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        root.setCenter(scroll);
        scene = new Scene(root, 1280, 800);
        Theme.apply(scene);
        content.getStyleClass().add("screen");
        content.setMaxWidth(1100);
    }

    private void capturar(Path out, String nombre, Runnable llegar) throws Exception {
        for (var mode : Theme.Mode.values()) {
            var img = FxTest.onFx(() -> {
                tema(mode);
                llegar.run();
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                return scene.snapshot(null);
            });
            escribir(out.resolve(nombre + "-1280-" + sufijo(mode) + ".png"), img);
        }
    }

    private static void tema(Theme.Mode mode) {
        if (Theme.mode() != mode) {
            Theme.toggle();
        }
    }

    private static String sufijo(Theme.Mode mode) {
        return mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
    }

    private static void escribir(Path archivo, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", archivo.toFile());
    }

    private static List<Node> all(Node node) {
        var out = new ArrayList<Node>();
        out.add(node);
        if (node instanceof ScrollPane s && s.getContent() != null) {
            out.addAll(all(s.getContent()));
        } else if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(all(c)));
        }
        return out;
    }

    private List<Button> botones(String clase) {
        return all(bar).stream().filter(n -> n instanceof Button && n.getStyleClass().contains(clase))
                .map(n -> (Button) n).toList();
    }

    private void pulsar(String paso) {
        botones("side-step").stream().filter(b -> paso.equals(b.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("sin paso " + paso)).fire();
    }

    /** Textos de los botones de la barra marcados como actuales: nunca hay más de uno. */
    private List<String> activos() {
        return all(bar).stream().filter(n -> n instanceof Button && n.getStyleClass().contains("current"))
                .map(n -> ((Button) n).getText()).toList();
    }

    private List<String> clasesDeLaPantalla() {
        return content.getChildren().get(0).getStyleClass();
    }

    @Test
    void losPasosSiguenElOrdenDelEventoConInicioYBitacoraComoEnlaces() throws Exception {
        FxTest.onFx(() -> {
            assertEquals(List.of("Evento", "Divisiones", "Sesiones", "Jueces", "En vivo", "Resultado"),
                    botones("side-step").stream().map(Button::getText).toList());
            assertEquals(List.of("Inicio", "Bitácora"), botones("side-link").stream()
                    .filter(b -> !b.getStyleClass().contains("theme-toggle")).map(Button::getText).toList());
            return null;
        });
    }

    /** Los trazos de un ícono, para saber cuál es. */
    private static List<String> trazos(Node icono) {
        return all(icono).stream().filter(n -> n instanceof SVGPath).map(n -> ((SVGPath) n).getContent()).toList();
    }

    @Test
    void cadaPasoLlevaIconoYDivisionesYSesionesLosDeLaGuia() throws Exception {
        FxTest.onFx(() -> {
            for (var paso : Nav.STEPS_CON_TORNEO) {
                assertTrue(bar.hasIcon(paso.id()), "sin ícono: " + paso.label());
            }
            var iconos = botones("side-step").stream().collect(Collectors.toMap(Button::getText,
                    b -> trazos(b.getGraphic())));
            assertEquals(trazos(Icons.icon("layers", 18)), iconos.get("Divisiones"));
            assertEquals(trazos(Icons.icon("list-ordered", 18)), iconos.get("Sesiones"));
            return null;
        });
    }

    @Test
    void divisionesAbreElConcentradoSiNoHayConcentrado() throws Exception {
        FxTest.onFx(() -> {
            pulsar("Divisiones");
            assertTrue(clasesDeLaPantalla().contains("torneo-concentrado"), clasesDeLaPantalla().toString());
            assertEquals(List.of("Divisiones"), activos());
            return null;
        });
    }

    @Test
    void divisionesAbreDivisionesSiYaHayConcentrado() throws Exception {
        conDivisiones();
        FxTest.onFx(() -> {
            pulsar("Divisiones");
            assertTrue(clasesDeLaPantalla().contains("torneo-divisiones"), clasesDeLaPantalla().toString());
            assertEquals(List.of("Divisiones"), activos());
            return null;
        });
    }

    @Test
    void enConcentradoDivisionesYLlaveDivisionesQuedaActiva() throws Exception {
        conDivisiones();
        FxTest.onFx(() -> {
            for (var id : List.of(ConcentradoScreen.ID, DivisionesScreen.ID, LlaveScreen.ID)) {
                ir(id);
                assertEquals(id, screens.currentId());
                assertEquals(List.of("Divisiones"), activos(), id);
            }
            return null;
        });
    }

    @Test
    void elAvanceCuentaLasPeleasDelEventoYNoLaCartelera() throws Exception {
        sortear();
        FxTest.onFx(() -> {
            ir(ConcentradoScreen.TORNEO);
            Nav.showProgress(bar, peleas, EVENTO, "Copa Inventada");
            assertEquals("1 de 3", bar.progressText(), "dos semifinales y la final, sin cartelera a mano");
            return null;
        });
        var primera = sesiones.sesiones(EVENTO).get(0).peleas().get(0);
        sesiones.capturarPapel(EVENTO, primera.combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        FxTest.onFx(() -> {
            Nav.showProgress(bar, peleas, EVENTO, "Copa Inventada");
            assertEquals("2 de 3", bar.progressText());
            return null;
        });
    }

    @Test
    void laVentanaPoneElAvanceDelEventoYLosChecksDeLaBarraNueva() throws Exception {
        sortear();
        FxTest.onFx(() -> {
            ir(ConcentradoScreen.TORNEO);
            App.barra(bar, RoundsScreen.ID, Optional.of(EVENTO), funciones, peleas);
            assertEquals("1 de 3", bar.progressText());
            assertTrue(bar.isDone(ConcentradoScreen.TORNEO) && bar.isDone("sesiones"), "Divisiones y Sesiones");
            App.barra(bar, RoundsScreen.ID, Optional.empty(), funciones, peleas);
            assertEquals("", bar.progressText(), "sin evento no hay avance");
            return null;
        });
    }

    @Test
    void losPasosAnterioresAlActualEnLaBarraLlevanCheck() throws Exception {
        FxTest.onFx(() -> {
            Nav.markDone(bar, RoundsScreen.ID);
            for (var id : List.of("funcion", ConcentradoScreen.TORNEO, "sesiones", Nav.JUECES)) {
                assertTrue(bar.isDone(id), id);
            }
            Nav.markDone(bar, LlaveScreen.ID);
            assertEquals(List.of("funcion"), bar.stepIds().stream().filter(bar::isDone).toList());
            return null;
        });
    }
}
