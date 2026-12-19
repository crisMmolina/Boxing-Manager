package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.elegir;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.SideNav;
import java.awt.image.BufferedImage;
import javafx.geometry.Pos;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.torneo.FilaConcentrado;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-086: la Llave (spec 011 §B–§C, DESIGN §7.8–§7.9) se abre desde Divisiones y vuelve a ella. Datos inventados. */
class DivisionesLlaveTest {

    private static final String EVENTO = "ev-divisiones-llave";
    private static final String SUB15 = "Femenil · Sub 15 · 54 kg";
    private static final String SUB17 = "Femenil · Sub 17 · 60 kg";

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private final DivisionesScreenTest.Dialogos dialogos = new DivisionesScreenTest.Dialogos();
    private final List<String> fueA = new ArrayList<>();
    private final List<Scene> scenes = new ArrayList<>();
    private Screens<Node> screens;
    private StackPane ventana;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
        query = new TorneoQuery(db, () -> Optional.of(EVENTO));
        torneo = query.torneo();
        torneo.revisar(EVENTO, List.of(
                FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(4, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(5, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(6, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 17", "60"),
                FilaConcentrado.cruda(7, "Elena Ficticia Cinco", "Club Centro", "Femenil", "SUB 17", "60")));
        torneo.confirmar(EVENTO);
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scenes.forEach(s -> s.setRoot(new StackPane()));
            Theme.setReducedMotion(null);
            return null;
        });
        db.close();
    }

    /** La ventana como la arma {@code App}: «Torneo», Concentrado, Divisiones y Llave en el mismo registro. */
    private Node abrir(String id) throws Exception {
        screens = new Screens<Node>();
        ConcentradoScreen.register(screens, query, this::ir, dialogos, LiveRefresh.DIRECT);
        LlaveScreen.register(screens, query, db, this::ir, dialogos);
        return FxTest.onFx(() -> {
            ventana = new StackPane();
            scenes.add(new Scene(ventana, 1280, 800));
            ir(id);
            return ventana;
        });
    }

    private void ir(String id) {
        fueA.add(id);
        ventana.getChildren().setAll(screens.show(id));
        ventana.applyCss();
        ventana.layout();
    }

    private Node fila(String titulo) {
        var menu = menu(ventana, "Más acciones de la división " + titulo);
        for (Node n = menu; n != null; n = n.getParent()) {
            if (n.getStyleClass().contains("cartelera-row")) {
                return n;
            }
        }
        throw new AssertionError("sin fila " + titulo);
    }

    private static void clic(Node n) {
        Event.fireEvent(n, new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, true, null));
    }

    private void enLaLlaveDe(String titulo) {
        assertEquals(LlaveScreen.ID, screens.currentId(), "fue a: " + fueA);
        var t = textos(ventana);
        assertTrue(t.contains("Llave"), t.toString());
        assertTrue(t.contains("Divisiones › " + titulo), "el encabezado conserva la división: " + t);
        assertTrue(boton(ventana, "Volver a Divisiones").isPresent(), "falta «Volver a Divisiones»");
    }

    // ------------------------------------------------------------ criterio 1

    @Test
    void clicEnLaFilaAbreLaLlaveDeEsaDivision() throws Exception {
        abrir(ConcentradoScreen.TORNEO);
        FxTest.onFx(() -> {
            clic(fila(SUB17));
            enLaLlaveDe(SUB17);
            assertTrue(textos(ventana).contains("Inscritos (2)"), textos(ventana).toString());
            return null;
        });
    }

    @Test
    void enterEnLaFilaAbreLaLlave() throws Exception {
        abrir(DivisionesScreen.ID);
        FxTest.onFx(() -> {
            var f = fila(SUB15);
            assertTrue(f.isFocusTraversable(), "la fila se alcanza con Tab");
            f.requestFocus();
            assertTrue(f.getStyle().contains("-sg-accent"), "la fila con foco lleva el anillo: " + f.getStyle());
            Event.fireEvent(f, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            enLaLlaveDe(SUB15);
            return null;
        });
    }

    @Test
    void verLlaveDelMenuAbreLaLlaveYVerInscritosSigueExpandiendo() throws Exception {
        abrir(DivisionesScreen.ID);
        FxTest.onFx(() -> {
            var opciones = menu(ventana, "Más acciones de la división " + SUB15).getItems().stream()
                    .map(i -> i.getText()).toList();
            assertTrue(opciones.contains("Ver inscritos") && opciones.contains("Ver llave"), opciones.toString());
            elegir(menu(ventana, "Más acciones de la división " + SUB15), "Ver inscritos");
            assertEquals(DivisionesScreen.ID, screens.currentId(), "«Ver inscritos» no sale de Divisiones");
            assertTrue(textos(ventana).contains("Ana Ficticia Uno"), "expande los inscritos: " + textos(ventana));
            elegir(menu(ventana, "Más acciones de la división " + SUB15), "Ver llave");
            enLaLlaveDe(SUB15);
            return null;
        });
    }

    // ------------------------------------------------------------ criterio 2

    @Test
    void volverADivisionesRegresaALaListaYOtraDivisionAbreLaSuya() throws Exception {
        abrir(DivisionesScreen.ID);
        FxTest.onFx(() -> {
            clic(fila(SUB15));
            enLaLlaveDe(SUB15);
            boton(ventana, "Volver a Divisiones").orElseThrow().fire();
            assertEquals(DivisionesScreen.ID, screens.currentId());
            assertTrue(textos(ventana).contains(SUB17), textos(ventana).toString());
            clic(fila(SUB17));
            enLaLlaveDe(SUB17);
            return null;
        });
    }

    @Test
    void laLlaveConSuDivisionPermiteSortear() throws Exception {
        abrir(DivisionesScreen.ID);
        FxTest.onFx(() -> {
            clic(fila(SUB15));
            boton(ventana, "Sortear").orElseThrow(() -> new AssertionError("falta «Sortear»")).fire();
            return null;
        });
        var sub15 = torneo.divisiones(EVENTO).stream().filter(d -> d.peso().equals("54")).findFirst().orElseThrow();
        assertEquals(1, torneo.llave(EVENTO, sub15.id()).orElseThrow().numeroSorteo());
    }

    @Test
    void sinDivisionElegidaLaLlaveInvitaAVolverADivisiones() throws Exception {
        abrir(LlaveScreen.ID);
        FxTest.onFx(() -> {
            var t = textos(ventana);
            assertTrue(t.contains("Elige una división en Divisiones para ver su llave."), t.toString());
            boton(ventana, "Volver a Divisiones").orElseThrow().fire();
            assertEquals(DivisionesScreen.ID, screens.currentId());
            return null;
        });
    }

    // ------------------------------------------------------------ criterio 3

    @Test
    void laLlaveQuedaRegistradaEnScreensYAppLaRegistra() throws Exception {
        var s = new Screens<Node>();
        LlaveScreen.register(s, query, db, x -> { });
        assertTrue(s.all().stream().anyMatch(x -> x.id().equals(LlaveScreen.ID) && x.title().equals("Llave")),
                s.all().toString());
        var app = Files.readString(Path.of("src/main/java/com/sigebox/central/App.java"));
        assertTrue(app.contains("LlaveScreen.register(screens"), "App.java registra la Llave");
    }

    // ------------------------------------------------------------ criterio 4

    /** Capturas Divisiones → Llave a 1280 × 800 en los dos temas. Solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaDivisionesALlaveEnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            captura(out.resolve("divisiones-lista-" + sufijo + ".png"), DivisionesScreen.ID, null);
            captura(out.resolve("divisiones-foco-" + sufijo + ".png"), DivisionesScreen.ID,
                    () -> {
                        fila(SUB15).requestFocus();
                        assertTrue(fila(SUB15).getStyle().contains("-sg-accent"), "la fila con foco lleva el anillo");
                    });
            captura(out.resolve("llave-desde-divisiones-" + sufijo + ".png"), DivisionesScreen.ID,
                    () -> clic(fila(SUB15)));
            query = new TorneoQuery(db, () -> Optional.of(EVENTO)); // ventana nueva: sin división elegida
            captura(out.resolve("llave-sin-division-" + sufijo + ".png"), LlaveScreen.ID, null);
        }
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
    }

    /** La pantalla dentro de la ventana principal, como la arma {@code App}, con «Torneo» en la barra. */
    private void captura(Path archivo, String id, Runnable antes) throws Exception {
        screens = new Screens<Node>();
        ConcentradoScreen.register(screens, query, this::ir, dialogos, LiveRefresh.DIRECT);
        LlaveScreen.register(screens, query, db, this::ir, dialogos);
        var img = FxTest.onFx(() -> {
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
            Nav.apply(bar, ConcentradoScreen.TORNEO);
            bar.showProgress("Copa Inventada", 0, 0);
            root.setLeft(bar);
            ventana = new StackPane();
            ventana.setAlignment(Pos.TOP_CENTER);
            ventana.getStyleClass().add("content");
            var scroll = new ScrollPane(ventana);
            scroll.setFitToWidth(true);
            root.setCenter(new StackPane(scroll));
            var scene = new Scene(root, 1280, 800);
            scenes.add(scene);
            Theme.apply(scene);
            ir(id);
            root.applyCss(); // la piel del desplazamiento mete la pantalla en la escena
            root.layout();
            if (antes != null) {
                antes.run();
            }
            for (var n : ventana.getChildren()) {
                n.getStyleClass().add("screen");
                if (n instanceof Region r) {
                    r.setMaxWidth(1100);
                }
            }
            root.applyCss();
            root.layout();
            return scene.snapshot(null);
        });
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
}
