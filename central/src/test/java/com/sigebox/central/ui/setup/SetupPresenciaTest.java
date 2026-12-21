package com.sigebox.central.ui.setup;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.server.Conn;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.FightService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.protocol.Challenge;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.Join;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-059: en Jueces cada lugar conectado dice su enlace y hace cuánto se le vio, al día sin redibujar. */
class SetupPresenciaTest {

    @TempDir
    Path dir;

    private Database db;
    private FightService fights;
    private JudgeHub hub;
    private String fight;
    private final AtomicLong now = new AtomicLong(100_000);
    private final List<Scene> scenes = new ArrayList<>();

    private static final class FakeConn implements Conn {
        private static int next;
        final String id = "p" + (++next);
        final List<Message> sent = new ArrayList<>();

        @Override
        public String id() {
            return id;
        }

        @Override
        public void send(String text) {
            sent.add(Messages.decode(text));
        }

        @Override
        public void close(int code, String reason) {
        }
    }

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        var tokens = new SeatTokens();
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 11, 30));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        fight = fights.create("Rojo", "Azul", 3, 1).id();
        var gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        var keys = gen.generateKeyPair();
        var code = fights.invite(fight, 1, "192.168.0.2", 8765).code();
        var c = new FakeConn();
        hub.onOpen(c);
        var nonce = ((Challenge) c.sent.get(0)).nonce();
        var sig = DeviceProof.sign(keys.getPrivate(), DeviceProof.joinText(fight, 1, code, "A-1", nonce));
        hub.onMessage(c.id(), Messages.encode(new Join(fight, 1, code, "Cris", "A-1",
                DeviceProof.encodePublicKey(keys.getPublic()), nonce, sig)));
        assertTrue(hub.approve(fight, 1));
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scenes.forEach(s -> s.setRoot(new StackPane()));
            return null;
        });
        hub.close();
        db.close();
    }

    private static List<Node> all(Node node) {
        var out = new ArrayList<Node>();
        out.add(node);
        if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(all(c)));
        }
        return out;
    }

    private static List<String> texts(Node root) {
        return all(root).stream().filter(n -> n instanceof Labeled l && l.getText() != null)
                .map(n -> ((Labeled) n).getText()).toList();
    }

    private Node open() throws Exception {
        var screen = new SetupScreen(fights, hub, 8765, () -> { }, LiveRefresh.DIRECT);
        return FxTest.onFx(() -> {
            var node = screen.build();
            scenes.add(new Scene(new StackPane(node), 1280, 800));
            return node;
        });
    }

    private static void await(Node root, String expected) throws Exception {
        long deadline = System.nanoTime() + 3_000_000_000L;
        while (System.nanoTime() < deadline) {
            if (FxTest.onFx(() -> texts(root).contains(expected))) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError(expected + " no apareció: " + FxTest.onFx(() -> texts(root)));
    }

    /** Como {@link #await}, pero la etiqueta puede llevar algo detrás (v7: «Visto hace 3 s · huella …»). */
    private static void awaitPrefijo(Node root, String prefijo) throws Exception {
        long deadline = System.nanoTime() + 3_000_000_000L;
        while (System.nanoTime() < deadline) {
            if (FxTest.onFx(() -> texts(root).stream().anyMatch(t -> t.startsWith(prefijo)))) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError(prefijo + " no apareció: " + FxTest.onFx(() -> texts(root)));
    }

    @Test
    void elLugarConectadoDiceHaceCuantoSeLeVioYAvanzaSinRedibujar() throws Exception {
        now.set(103_000);
        var root = open();
        awaitPrefijo(root, "Visto hace 3 s");
        Thread.sleep(1_500); // la primera lectura elige la IP y redibuja una vez; después ya no
        var card = FxTest.onFx(() -> all(root).stream().filter(n -> n.getStyleClass().contains("seat-card"))
                .findFirst().orElseThrow());
        now.set(107_000);
        awaitPrefijo(root, "Visto hace 7 s");
        var same = FxTest.onFx(() -> all(root).stream().filter(n -> n.getStyleClass().contains("seat-card"))
                .findFirst().orElseThrow());
        assertTrue(card == same, "la antigüedad se actualiza en su lugar: la tarjeta no se redibuja");
    }

    @Test
    void elLugarCalladoOnceSegundosDiceReconectando() throws Exception {
        now.set(111_000);
        var root = open();
        // El estado «Reconectando…» y su antigüedad van en una sola etiqueta: basta esta espera.
        await(root, "Reconectando… · visto hace 11 s");
    }
}
