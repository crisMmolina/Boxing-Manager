package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-108 · La Llave v7 (docs/design/v7.md recipe 15, torneo.pdf p.2): línea de bloqueo con candado, tarjetas con
 * insignia de método, franja de esquina y ✓ en el ganador, el campeón con el trofeo y la barra «Combate seleccionado».
 * Datos inventados.
 */
class LlaveV7Test {

    private static final String EVENTO = "ev-llave-v7";

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private CombateService combates;
    private long division;
    private final List<Scene> scenes = new ArrayList<>();
    private final List<String> destinos = new ArrayList<>();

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
        combates = new CombateService(db, torneo, fights, resultados);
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

    /** Una división de {@code n} inscritos, sorteada y bloqueada. */
    private void dividir(int n) {
        division = torneo.crearDivision(EVENTO, "femenil", "SUB 15", "54");
        for (int i = 1; i <= n; i++) {
            torneo.agregarInscrito(EVENTO, division, "Inscrita Ficticia " + i, "Club Ficticio " + i);
        }
        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);
    }

    // ------------------------------------------------------------------ línea de bloqueo

    @Test
    void laLineaDeBloqueoDiceFechaSorteoYMotivo() throws Exception {
        dividir(4);
        long ms = LocalDateTime.of(2026, 12, 18, 10, 42).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement(
                    "UPDATE llave SET numero_sorteo = 3, bloqueada_ms = ?, motivo_bloqueo = ? WHERE division_id = ?")) {
                ps.setLong(1, ms);
                ps.setString(2, TorneoService.MOTIVO_BOTON);
                ps.setLong(3, division);
                ps.executeUpdate();
            }
            return null;
        });
        var root = open();
        FxTest.onFx(() -> {
            var linea = nodos(root, "llave-bloqueo");
            assertEquals(1, linea.size(), "falta la línea de bloqueo");
            var fila = (HBox) linea.get(0);
            assertTrue(fila.getChildren().stream().anyMatch(n -> n.getStyleClass().contains("llave-candado")),
                    "la línea lleva el candado");
            assertEquals("Bloqueada el 18 dic, 10:42 · sorteo 3 · la mesa pulsó «Bloquear sorteo»",
                    textos(fila).get(0));
            assertTrue(textos(root).contains("FEMENIL · SUB 15 · 54 KG"), "el título es la división: " + textos(root));
            assertTrue(boton(root, "Divisiones").isPresent(), "falta «← Divisiones»");
            assertTrue(boton(root, "Mover de lugar").isPresent(), "falta «Mover de lugar»");
            assertTrue(boton(root, null).isPresent(), "falta el zoom");
            return null;
        });
    }

    // ------------------------------------------------------------------ insignias

    @Test
    void cadaCombateLlevaSuInsigniaDeMetodo() throws Exception {
        dividir(8);
        var lista = combates.llave(EVENTO, division).combates();
        combates.capturarPapel(EVENTO, lista.get(0).id(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0), null, null);
        combates.capturarPapel(EVENTO, lista.get(1).id(), Ganador.AZUL, Metodo.RSC, 2, null, null, null);
        combates.capturarPapel(EVENTO, lista.get(2).id(), Ganador.ROJA, Metodo.WO, null, null, null, null);
        combates.pelearEnVivo(EVENTO, lista.get(3).id());
        var root = open();
        FxTest.onFx(() -> {
            var insignias = nodos(root, "llave-insignia").stream().map(n -> ((Labeled) n).getText()).toList();
            assertEquals(List.of("WP 3:0 · papel", "RSC R2 · papel", "WO · papel", "En vivo", "Por pelear",
                    "Por definir", "Por definir"), insignias);
            assertEquals(3, nodos(root, "llave-insignia-papel").size(), "el papel lleva contorno punteado");
            assertEquals(1, nodos(root, "llave-insignia-vivo-red").size(), "«En vivo» va en rojo suave");
            assertEquals(7, nodos(root, "llave-caja").size());
            return null;
        });
    }

    // ------------------------------------------------------------------ ganador y campeón

    @Test
    void elGanadorLlevaPalomitaYSuFranja() throws Exception {
        dividir(4);
        var primero = combates.llave(EVENTO, division).combates().get(0);
        combates.capturarPapel(EVENTO, primero.id(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), null, null);
        var root = open();
        FxTest.onFx(() -> {
            assertEquals(1, nodos(root, "llave-palomita").size(), "una sola palomita: la del ganador");
            var ganador = nodos(root, "llave-ganador");
            assertEquals(1, ganador.size());
            var fila = (HBox) ganador.get(0).getParent().getParent();
            assertTrue(fila.getChildren().get(0).getStyleClass().contains("llave-franja-red"),
                    "el renglón de la Roja lleva su franja roja");
            assertTrue(fila.getChildren().get(fila.getChildren().size() - 1).getStyleClass().contains("llave-palomita"),
                    "la palomita va a la derecha del renglón");
            assertEquals(1, nodos(root, "llave-perdedor").size(), "el perdedor va más claro");
            assertTrue(nodos(root, "llave-franja-blue").size() >= 1, "las azules llevan su franja azul");
            var campeon = nodos(root, "llave-campeon");
            assertEquals(1, campeon.size());
            assertTrue(textos(campeon.get(0)).contains("En curso"), "el campeón en curso: " + textos(campeon.get(0)));
            assertEquals(1, nodos(campeon.get(0), "llave-medalla").size(), "el campeón lleva el trofeo");
            return null;
        });
    }

    // ------------------------------------------------------------------ barra del combate seleccionado

    @Test
    void laBarraDelSeleccionadoOfrecePelearYCapturarPapel() throws Exception {
        dividir(4);
        var root = open();
        FxTest.onFx(() -> {
            var t = textos(root);
            assertTrue(t.contains("COMBATE SELECCIONADO · SEMIFINAL 1"), t.toString());
            assertTrue(t.stream().anyMatch(x -> x.contains(" VS ") && x.equals(x.toUpperCase())), t.toString());
            var pelear = boton(root, "Pelear en vivo").orElseThrow(() -> new AssertionError("falta «Pelear en vivo»"));
            assertTrue(pelear.getStyleClass().contains("accion-principal"), "«Pelear en vivo» es la acción principal");
            assertEquals(1, cuantos(root, "Pelear en vivo"), "un solo «Pelear en vivo»: el del seleccionado");
            assertEquals(1, cuantos(root, "Capturar resultado de papel"));
            // Un clic en la otra tarjeta cambia la barra.
            var cajas = nodos(root, "llave-caja");
            javafx.event.Event.fireEvent(cajas.get(1), new javafx.scene.input.MouseEvent(
                    javafx.scene.input.MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, javafx.scene.input.MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, false, false, true, null));
            assertTrue(textos(root).contains("COMBATE SELECCIONADO · SEMIFINAL 2"), textos(root).toString());
            assertTrue(cajas.get(1).getStyleClass().contains("llave-seleccionada"));
            boton(root, "Pelear en vivo").orElseThrow().fire();
            return null;
        });
        assertEquals(List.of("jueces"), destinos, "«Pelear en vivo» lleva a Jueces");
        assertNotNull(combates.llave(EVENTO, division).combates().get(1).peleaId(),
                "la pelea es la del combate elegido");
    }

    // ------------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    /** La Llave de 8 inscritos como en torneo.pdf p.2 (papel, RSC, WO, en vivo) y otra sin bloquear, en los dos temas. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLaLlaveV7EnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        dividir(8);
        var lista = combates.llave(EVENTO, division).combates();
        combates.capturarPapel(EVENTO, lista.get(0).id(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0), null, null);
        combates.capturarPapel(EVENTO, lista.get(1).id(), Ganador.AZUL, Metodo.RSC, 2, null, null, null);
        combates.capturarPapel(EVENTO, lista.get(2).id(), Ganador.ROJA, Metodo.WO, null, null, null, null);
        combates.pelearEnVivo(EVENTO, lista.get(3).id());
        var sinBloquear = torneo.crearDivision(EVENTO, "varonil", "JUVENIL", "60");
        for (int i = 1; i <= 3; i++) {
            torneo.agregarInscrito(EVENTO, sinBloquear, "Inscrito Ficticio " + i, "Club Ficticio " + i);
        }
        torneo.sortear(EVENTO, sinBloquear);
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            escribir(out.resolve("llave-bloqueada-" + sufijo + ".png"), division);
            escribir(out.resolve("llave-sorteada-" + sufijo + ".png"), sinBloquear);
        }
    }

    /** La pantalla dentro de la ventana de la app (barra lateral y columna de 1100 px) a 1280 × 800. */
    private void escribir(Path archivo, long divisionId) throws Exception {
        var img = FxTest.onFx(() -> {
            var vista = query.divisiones(EVENTO).stream().filter(v -> v.division().id() == divisionId)
                    .findFirst().orElseThrow();
            var acciones = new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.empty(), Optional::empty);
            var node = new LlaveScreen(query, db, vista, x -> { }, new DivisionesScreenTest.Dialogos(),
                    d -> Optional.empty(), acciones).build();
            node.getStyleClass().add("screen");
            if (node instanceof Region r) {
                r.setMaxWidth(1100);
            }
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
            Nav.apply(bar, ConcentradoScreen.TORNEO);
            bar.showProgress("Copa Inventada", 0, 0);
            var page = new VBox(node);
            page.getStyleClass().add("content");
            page.setAlignment(Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            root.setLeft(bar);
            root.setCenter(new StackPane(scroll));
            var scene = new Scene(root, 1280, 800);
            Theme.apply(scene);
            scenes.add(scene);
            root.applyCss();
            root.layout();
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

    // ------------------------------------------------------------------ auxiliares

    private static List<Node> nodos(Node root, String clase) {
        return all(root).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
    }

    private static Optional<Button> boton(Node root, String texto) {
        return all(root).stream().filter(n -> n instanceof Button b && b.isVisible()
                && (texto == null ? "Alejar la llave".equals(b.getAccessibleText()) : texto.equals(b.getText())))
                .map(Button.class::cast).findFirst();
    }

    private static long cuantos(Node root, String texto) {
        return all(root).stream().filter(n -> n instanceof Button b && texto.equals(b.getText())).count();
    }

    private TorneoQuery.VistaDivision vista() {
        return query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division).findFirst().orElseThrow();
    }

    private Parent open() throws Exception {
        return FxTest.onFx(() -> {
            var acciones = new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.empty(), Optional::empty);
            var root = new StackPane(new LlaveScreen(query, db, vista(), destinos::add,
                    new DivisionesScreenTest.Dialogos(), d -> Optional.empty(), acciones).build());
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, 1280, 800);
            Theme.apply(scene);
            scenes.add(scene);
            root.applyCss();
            root.layout();
            return root;
        });
    }
}
