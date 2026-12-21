package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.elegir;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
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
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.TorneoQuery.VistaDivision;
import com.sigebox.core.model.MotivoTerminacion;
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
import java.util.function.Supplier;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-097: desde la Llave bloqueada, ⋯ › «Desbloquear sorteo» pide el motivo y llama a
 * {@link TorneoService#desbloquear} (spec 012 §G, spec 011 §C). Con un resultado o una pelea en vivo la opción queda
 * deshabilitada y la pantalla dice por qué.
 */
class LlaveDesbloquearTest {

    private static final String EVENTO = "ev-desbloquear";
    private static final String OPCION = "Desbloquear sorteo";

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private CombateService combates;
    private long division;
    private final List<Scene> scenes = new ArrayList<>();
    /** Lo que responde el diálogo de motivo (vacío = la mesa cancela) y cuántas veces se abrió. */
    private Optional<String> motivo = Optional.empty();
    private int pedidos;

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
        division = torneo.crearDivision(EVENTO, "femenil", "SUB 15", "54");
        for (int i = 1; i <= 4; i++) {
            torneo.agregarInscrito(EVENTO, division, "Inscrita Ficticia " + i, "Club Ficticio");
        }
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
        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);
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

    @Test
    void desbloquearConMotivoDejaLaLlaveSorteadaYVuelveAOfrecerSortear() throws Exception {
        motivo = Optional.of("se bloqueó por error");
        var root = open();
        FxTest.onFx(() -> {
            assertTrue(boton(root, "Volver a sortear").isEmpty(), "bloqueada: no se ofrece sortear");
            elegir(menu(root, "Más acciones de la llave"), OPCION);
            return null;
        });
        assertEquals(1, pedidos, "pide el motivo una vez");
        var estado = torneo.llave(EVENTO, division).orElseThrow();
        assertFalse(estado.bloqueada(), "la llave quedó sin bloquear");
        assertEquals(1, estado.numeroSorteo(), "sigue sorteada");
        FxTest.onFx(() -> {
            var nueva = reabrir();
            assertTrue(boton(nueva, "Volver a sortear").isPresent(), "vuelve a ofrecer sortear");
            assertTrue(boton(nueva, "Bloquear sorteo").isPresent(), "y bloquear de nuevo");
            return null;
        });
    }

    @Test
    void sinMotivoOCancelandoLaLlaveSigueBloqueada() throws Exception {
        motivo = Optional.empty();
        var root = open();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la llave"), OPCION);
            return null;
        });
        assertEquals(1, pedidos);
        assertTrue(torneo.llave(EVENTO, division).orElseThrow().bloqueada(), "cancelar no desbloquea");
    }

    @Test
    void elDesbloqueoQuedaEnLaBitacoraConSuMotivo() throws Exception {
        motivo = Optional.of("se bloqueó por error");
        var root = open();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la llave"), OPCION);
            return null;
        });
        var detalle = detalleDe("SORTEO_DESBLOQUEADO");
        assertEquals(1, detalle.size(), "una entrada SORTEO_DESBLOQUEADO: " + detalle);
        assertTrue(detalle.get(0).contains("se bloqueó por error"), detalle.get(0));
    }

    @Test
    void conUnResultadoLaOpcionEstaDeshabilitadaConSuMotivo() throws Exception {
        var primero = combates.llave(EVENTO, division).combates().get(0);
        combates.capturarPapel(EVENTO, primero.id(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), null, null);
        var root = open();
        FxTest.onFx(() -> {
            var item = menu(root, "Más acciones de la llave").getItems().stream()
                    .filter(i -> OPCION.equals(i.getText())).findFirst()
                    .orElseThrow(() -> new AssertionError("falta «" + OPCION + "»"));
            assertTrue(item.isDisable(), "con un resultado no se desbloquea");
            assertTrue(textos(root).stream().anyMatch(t -> t.contains("resultado") && t.contains("desbloque")),
                    "falta el motivo: " + textos(root));
            return null;
        });
        assertEquals(0, pedidos, "deshabilitada: no pide motivo");
        assertTrue(torneo.llave(EVENTO, division).orElseThrow().bloqueada());
    }

    @Test
    void conUnaPeleaEnVivoLaOpcionEstaDeshabilitadaConSuMotivo() throws Exception {
        var primero = combates.llave(EVENTO, division).combates().get(0);
        combates.pelearEnVivo(EVENTO, primero.id());
        var root = open();
        FxTest.onFx(() -> {
            var item = menu(root, "Más acciones de la llave").getItems().stream()
                    .filter(i -> OPCION.equals(i.getText())).findFirst()
                    .orElseThrow(() -> new AssertionError("falta «" + OPCION + "»"));
            assertTrue(item.isDisable(), "con una pelea en vivo no se desbloquea");
            assertTrue(textos(root).stream().anyMatch(t -> t.contains("pelea en vivo") && t.contains("desbloque")),
                    "falta el motivo: " + textos(root));
            return null;
        });
        assertEquals(0, pedidos);
    }

    // ------------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLaLlaveBloqueadaYLaOpcionDeshabilitadaEnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        capturarAmbosTemas(out, "llave-bloqueada");
        var primero = combates.llave(EVENTO, division).combates().get(0);
        combates.capturarPapel(EVENTO, primero.id(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), null, null);
        capturarAmbosTemas(out, "llave-desbloqueo-deshabilitado");
    }

    private void capturarAmbosTemas(Path out, String nombre) throws Exception {
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            var img = FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                var root = reabrir();
                Theme.apply(root.getScene());
                root.applyCss();
                root.layout();
                return root.getScene().snapshot(null);
            });
            escribir(out.resolve(nombre + "-" + sufijo + ".png"), img);
        }
    }

    private static void escribir(Path file, WritableImage img) throws Exception {
        var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < buf.getHeight(); y++) {
            for (int x = 0; x < buf.getWidth(); x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }

    // ------------------------------------------------------------------ auxiliares

    private List<String> detalleDe(String tipo) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT detail FROM funcion_log WHERE funcion_id = ? AND type = ?")) {
                ps.setString(1, EVENTO);
                ps.setString(2, tipo);
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<String>();
                    while (rs.next()) {
                        out.add(rs.getString(1));
                    }
                    return out;
                }
            }
        });
    }

    private VistaDivision vista() {
        return query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division).findFirst().orElseThrow();
    }

    private Parent open() throws Exception {
        return FxTest.onFx(this::reabrir);
    }

    /** Arma la pantalla de nuevo con el estado guardado (en el hilo de JavaFX). */
    private Parent reabrir() {
        Supplier<Optional<String>> pedir = () -> {
            pedidos++;
            return motivo;
        };
        var acciones = new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.empty(), Optional::empty);
        var root = new StackPane(new LlaveScreen(query, db, vista(), x -> { }, new DivisionesScreenTest.Dialogos(),
                d -> Optional.empty(), acciones, pedir).build());
        root.getStyleClass().add("app-root");
        var scene = new Scene(root, 1280, 800);
        Theme.apply(scene);
        scenes.add(scene);
        root.applyCss();
        root.layout();
        return root;
    }
}
