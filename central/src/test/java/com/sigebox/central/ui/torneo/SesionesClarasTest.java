package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.SesionService.PeleaSesion;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.torneo.FilaConcentrado;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-135: Sesiones se explica sola (spec 014, punto 8). Datos inventados. */
class SesionesClarasTest {

    private static final String EVENTO = "ev-sesiones-claras";

    /** Femenil 54 con tres (un descanso), Varonil 60 con dos, Varonil 66 con tres y Femenil 70 con una sola (campeona). */
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Elio Ficticio Cuatro", "Club Norte", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(6, "Fito Ficticio Cinco", "Club Sur", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(7, "Gael Ficticio Seis", "Club Este", "Varonil", "SUB 15", "66"),
            FilaConcentrado.cruda(8, "Hugo Ficticio Siete", "Club Oeste", "Varonil", "SUB 15", "66"),
            FilaConcentrado.cruda(9, "Iván Ficticio Ocho", "Club Norte", "Varonil", "SUB 15", "66"),
            FilaConcentrado.cruda(10, "Julia Ficticia Nueve", "Club Sur", "Femenil", "SUB 15", "70"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private SesionService sesiones;
    private final List<String> fueA = new ArrayList<>();
    private final List<Scene> scenes = new ArrayList<>();

    private final SesionesScreen.Acciones acciones = new SesionesScreen.Acciones() {
        @Override
        public void enVivo(Pelea pelea) {
        }

        @Override
        public Optional<SesionesScreen.Papel> papel(PeleaSesion pelea) {
            return Optional.empty();
        }

        @Override
        public OptionalInt sesion(PeleaSesion pelea, int cuantas) {
            return OptionalInt.empty();
        }
    };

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
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        var combates = new CombateService(db, torneo, fights, resultados);
        query.conCombates(combates);
        sesiones = new SesionService(db, torneo, combates);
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

    private void inscribir() {
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
    }

    private void sortear(String rama, String peso) {
        var d = torneo.divisiones(EVENTO).stream()
                .filter(x -> x.rama().equalsIgnoreCase(rama) && x.peso().equals(peso)).findFirst().orElseThrow();
        torneo.sortear(EVENTO, d.id());
    }

    /** El nombre del inscrito que descansa en la primera ronda: el que no sale en ninguna pelea de la sesión 1. */
    private String descansa(String... division) {
        var pelean = sesiones.sesiones(EVENTO).get(0).peleas().stream()
                .flatMap(p -> java.util.stream.Stream.of(p.roja().nombre(), p.azul().nombre())).toList();
        // El concentrado guarda los nombres en mayúsculas.
        return java.util.Arrays.stream(division).map(n -> n.toUpperCase(java.util.Locale.ROOT))
                .filter(n -> !pelean.contains(n)).findFirst().orElseThrow();
    }

    @Test
    void laSesionUnoDiceQueSonLasPrimerasPeleas() throws Exception {
        inscribir();
        sortear("Femenil", "54");
        sortear("Varonil", "60");
        var root = open();
        FxTest.onFx(() -> {
            var tarjetas = cartas(root);
            var uno = leidos(tarjetas.get(0));
            assertTrue(uno.contains("SESIÓN 1") && uno.contains("· primeras peleas de cada división"), uno.toString());
            assertTrue(uno.contains("Primera ronda · 0 de 2 con resultado"), uno.toString());
            var dos = leidos(tarjetas.get(1));
            assertTrue(dos.contains("SESIÓN 2"), dos.toString());
            assertTrue(dos.contains("Segunda ronda · 0 de 1 con resultado"), dos.toString());
            assertFalse(dos.stream().anyMatch(x -> x.contains("primeras peleas")), dos.toString());
            return null;
        });
    }

    @Test
    void avisaCuantasDivisionesFaltanPorSortear() throws Exception {
        inscribir();
        sortear("Femenil", "54");
        var faltanDos = open();
        FxTest.onFx(() -> {
            // La de una sola inscrita no cuenta: es campeona sin combates.
            assertTrue(leidos(faltanDos).contains("Faltan 2 divisiones por sortear; sus peleas aún no salen aquí:"
                    + " Varonil · Sub 15 · 60 kg y Varonil · Sub 15 · 66 kg."), leidos(faltanDos).toString());
            boton(faltanDos, "Ir a Divisiones").orElseThrow().fire();
            return null;
        });
        assertEquals(List.of(DivisionesScreen.ID), fueA);
        sortear("Varonil", "60");
        var faltaUna = open();
        FxTest.onFx(() -> {
            assertTrue(leidos(faltaUna).contains("Falta 1 división por sortear; sus peleas aún no salen aquí:"
                    + " Varonil · Sub 15 · 66 kg."), leidos(faltaUna).toString());
            return null;
        });
        sortear("Varonil", "66");
        var ninguna = open();
        FxTest.onFx(() -> {
            assertFalse(leidos(ninguna).stream().anyMatch(x -> x.contains("por sortear")), leidos(ninguna).toString());
            return null;
        });
    }

    @Test
    void sinNingunaSorteadaTambienDiceCuantasFaltan() throws Exception {
        inscribir();
        var root = open();
        FxTest.onFx(() -> {
            assertTrue(leidos(root).stream().anyMatch(x -> x.startsWith("Faltan 3 divisiones por sortear")),
                    leidos(root).toString());
            return null;
        });
    }

    @Test
    void avisaQuienPasaPorDescanso() throws Exception {
        inscribir();
        sortear("Varonil", "60");
        var sinDescanso = open();
        FxTest.onFx(() -> {
            assertFalse(leidos(sinDescanso).stream().anyMatch(x -> x.contains("descanso")),
                    leidos(sinDescanso).toString());
            return null;
        });
        sortear("Femenil", "54");
        var fem = descansa("Ana Ficticia Uno", "Berta Ficticia Dos", "Carla Ficticia Tres");
        var uno = open();
        FxTest.onFx(() -> {
            assertTrue(leidos(cartas(uno).get(0)).contains("1 inscrito pasa directo a la segunda ronda por descanso: "
                    + fem + "."), leidos(uno).toString());
            assertFalse(leidos(cartas(uno).get(1)).stream().anyMatch(x -> x.contains("por descanso")),
                    "solo se dice en la sesión 1");
            return null;
        });
        sortear("Varonil", "66");
        var var66 = descansa("Gael Ficticio Seis", "Hugo Ficticio Siete", "Iván Ficticio Ocho");
        var dos = open();
        FxTest.onFx(() -> {
            assertTrue(leidos(cartas(dos).get(0)).contains("2 inscritos pasan directo a la segunda ronda por descanso: "
                    + fem + " y " + var66 + "."), leidos(dos).toString());
            return null;
        });
    }

    @Test
    void unaListaLargaNoLlenaLaPantalla() {
        assertEquals("A", SesionesScreen.lista(List.of("A")));
        assertEquals("A, B, C y D", SesionesScreen.lista(List.of("A", "B", "C", "D")));
        assertEquals("A, B, C y 3 más", SesionesScreen.lista(List.of("A", "B", "C", "D", "E", "F")));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLasSesionesExplicadas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        inscribir();
        capturar(out, "sesiones-sin-sorteo", 1280, 800);
        sortear("Femenil", "54");
        sortear("Varonil", "66");
        capturar(out, "sesiones-claras", 1280, 800);
        capturar(out, "sesiones-claras-1100", 1100, 700);
    }

    // ------------------------------------------------------------------ auxiliares

    /** Los textos de {@code n}, con espacios normales donde un nombre no se deja cortar. */
    private static List<String> leidos(Node n) {
        return textos(n).stream().map(x -> x.replace('\u00a0', ' ')).toList();
    }

    private static List<Node> cartas(Node root) {
        return all(root).stream().filter(n -> n.getStyleClass().contains("sesion-card")).toList();
    }

    private Parent open() throws Exception {
        return FxTest.onFx(() -> {
            var root = new StackPane(new SesionesScreen(query, sesiones, fueA::add, acciones).build());
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, 1280, 800);
            Theme.apply(scene);
            scenes.add(scene);
            root.applyCss();
            root.layout();
            return root;
        });
    }

    /** La pantalla con el hueco de la barra lateral (240 px), para verla al ancho real de la ventana. */
    private void capturar(Path out, String nombre, double ancho, double alto) throws Exception {
        for (var mode : Theme.Mode.values()) {
            var img = FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                var page = new VBox(new SesionesScreen(query, sesiones, fueA::add, acciones).build());
                page.getStyleClass().add("content");
                var scroll = new javafx.scene.control.ScrollPane(page);
                scroll.setFitToWidth(true);
                var root = new BorderPane(scroll);
                var barra = new javafx.scene.layout.Region();
                barra.setMinWidth(240);
                root.setLeft(barra);
                root.getStyleClass().add("app-root");
                var scene = new Scene(root, ancho, alto);
                scenes.add(scene);
                Theme.apply(scene);
                root.applyCss();
                root.layout();
                return scene.snapshot(null);
            });
            write(out.resolve(nombre + (mode == Theme.Mode.LIGHT ? "-claro" : "-oscuro") + ".png"), img);
        }
    }

    private static void write(Path file, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }
}
