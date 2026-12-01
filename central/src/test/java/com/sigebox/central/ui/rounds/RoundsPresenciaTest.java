package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.server.JudgeHub.Presencia;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.Pelea;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-059: En vivo dice el enlace de cada juez, desde cuándo, y avisa fijo si uno cae con el round abierto. */
class RoundsPresenciaTest {

    private static final String F = "pelea-1";

    @TempDir
    Path dir;

    private Database db;
    private RoundService service;
    private final AtomicLong now = new AtomicLong(105_000);
    private final Map<Integer, Presencia> estado = new ConcurrentHashMap<>();
    private final JudgeHub.Presencias presencias = new JudgeHub.Presencias() {
        @Override
        public List<Presencia> presencia(String fightId) {
            return List.copyOf(estado.values());
        }

        @Override
        public long ahora() {
            return now.get();
        }
    };

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        new PeleaRepository(db).save(new Pelea(F, "Rojo", "Azul", 3, 2, EstadoPelea.EN_CURSO, "2026-11-30"));
        var seats = new LugarJuezRepository(db);
        seats.save(new LugarJuez(F, 1, "Ana", "A", "fp", EstadoConexion.CONECTADO, "central", 1L));
        seats.save(new LugarJuez(F, 2, "María López", "B", "fp", EstadoConexion.CONECTADO, "central", 1L));
        service = new RoundService(db, new RoundService.Broadcaster() {
            @Override
            public void roundOpened(String fightId, int round) {
            }

            @Override
            public void roundClosed(String fightId, int round, boolean forced) {
            }
        }, () -> 5_000L);
        estado.put(1, new Presencia(1, Enlace.CONECTADO, 103_000));
        estado.put(2, new Presencia(2, Enlace.CONECTADO, 104_000));
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    private static List<Node> all(Node root) {
        var out = new ArrayList<Node>();
        out.add(root);
        if (root instanceof Labeled l && l.getGraphic() != null) {
            out.addAll(all(l.getGraphic()));
        }
        if (root instanceof Parent p) {
            for (var c : p.getChildrenUnmodifiable()) {
                out.addAll(all(c));
            }
        }
        return out;
    }

    private static List<String> texts(Node root) {
        return all(root).stream().filter(n -> n instanceof Labeled l && n.isVisible()).map(n -> ((Labeled) n).getText())
                .filter(t -> t != null && !t.isBlank()).toList();
    }

    private Node build() throws Exception {
        return FxTest.onFx(() -> RoundsScreen.build(service, null, null, () -> F, () -> { }, null, presencias));
    }

    private static Node aviso(Node root) {
        return root.lookup("#" + RoundsScreen.AVISO_ID);
    }

    /** Espera hasta 3 s a que el refresco de 500 ms deje el aviso como se pide. */
    private static String avisoTexto(Node root, boolean visible) throws Exception {
        long deadline = System.nanoTime() + 3_000_000_000L;
        String last = null;
        while (System.nanoTime() < deadline) {
            last = FxTest.onFx(() -> {
                var a = aviso(root);
                return a != null && a.isVisible() && a.isManaged() ? ((Labeled) a).getText() : null;
            });
            if ((last != null) == visible) {
                return last;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("aviso " + (visible ? "no apareció" : "no se fue") + ": " + last);
    }

    /** Espera hasta 3 s a que el aviso diga {@code expected}. */
    private static void avisoDice(Node root, String expected) throws Exception {
        long deadline = System.nanoTime() + 3_000_000_000L;
        String last = null;
        while (System.nanoTime() < deadline) {
            last = FxTest.onFx(() -> ((Labeled) aviso(root)).getText());
            if (expected.equals(last)) {
                return;
            }
            Thread.sleep(50);
        }
        assertEquals(expected, last);
    }

    @Test
    void conElRoundAbiertoYUnJuezCaidoHayUnAvisoFijoBajoElEncabezado() throws Exception {
        service.openRound(F, 1);
        estado.put(2, new Presencia(2, Enlace.SIN_CONEXION, 80_000));
        var root = build();
        assertEquals("Juez 2 sin conexión desde hace 25 s", avisoTexto(root, true));
        var orden = FxTest.onFx(() -> ((Parent) root).getChildrenUnmodifiable().indexOf(aviso(root)));
        assertEquals(1, orden, "el aviso va justo bajo el título de En vivo");
        var botones = FxTest.onFx(() -> all(aviso(root)).stream().filter(Button.class::isInstance)
                .map(n -> ((Button) n).getText()).toList());
        assertFalse(botones.stream().anyMatch(t -> t != null && t.matches("(?i).*(cerrar|ocultar|×|x).*")),
                "el aviso no se cierra a mano: " + botones);

        now.set(110_000);
        avisoDice(root, "Juez 2 sin conexión desde hace 30 s"); // la antigüedad avanza sola

        estado.put(2, new Presencia(2, Enlace.CONECTADO, 110_000));
        avisoTexto(root, false);
    }

    @Test
    void conElRoundPorAbrirNoHayAvisoFijo() throws Exception {
        estado.put(2, new Presencia(2, Enlace.SIN_CONEXION, 80_000));
        var root = build();
        Thread.sleep(700);
        assertEquals(null, avisoTexto(root, false));
    }

    @Test
    void cadaJuezDiceSuEnlaceYHaceCuantoSeLeVio() throws Exception {
        service.openRound(F, 1);
        estado.put(2, new Presencia(2, Enlace.RECONECTANDO, 93_000));
        var root = build();
        var cards = FxTest.onFx(() -> all(root).stream().filter(n -> n.getStyleClass().contains("judge-card"))
                .map(RoundsPresenciaTest::texts).toList());
        assertTrue(cards.get(0).contains("Conectado · visto hace 2 s"), cards.toString());
        assertTrue(cards.get(1).contains("Reconectando… · visto hace 12 s"), cards.toString());
        var trazos = FxTest.onFx(() -> all(root).stream().filter(n -> "Juez 2, reconectando".equals(n.getAccessibleText()))
                .count());
        assertEquals(1L, trazos, "el anillo discontinuo de Reconectando está en la tarjeta del juez 2");
    }

    @Test
    void laTarjetaDelJuezDiceSinConexionUnaSolaVez() throws Exception {
        service.openRound(F, 1);
        estado.put(2, new Presencia(2, Enlace.SIN_CONEXION, 80_000));
        var root = build();
        var card = FxTest.onFx(() -> all(root).stream().filter(n -> n.getStyleClass().contains("judge-card"))
                .map(RoundsPresenciaTest::texts).toList().get(1));
        assertEquals(1L, card.stream().filter(t -> t.toLowerCase().contains("sin conexión")).count(), card.toString());
        assertTrue(card.contains("visto hace 25 s"), "se conserva hace cuánto se le vio: " + card);
        assertTrue(card.contains("Cómo reconectar"), "la ayuda va en la tarjeta: " + card);
    }

    @Test
    void sinPresenciasSeVeComoAntes() throws Exception {
        var texts = FxTest.onFx(() -> texts(RoundsScreen.build(service, () -> F)));
        assertFalse(texts.stream().anyMatch(t -> t.contains("visto hace")), texts.toString());
    }
}
