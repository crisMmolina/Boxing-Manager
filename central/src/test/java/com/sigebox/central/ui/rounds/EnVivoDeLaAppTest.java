package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.App;
import com.sigebox.central.db.Database;
import com.sigebox.central.server.Conn;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.protocol.Challenge;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.Join;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.Ping;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-065: la pantalla En vivo que registra la app trae la tarjeta Descuentos (ADR 0005). De DSK-031 a DSK-065 la
 * tarjeta solo se armaba en las pruebas: {@code App} registraba En vivo sin el servicio de descuentos y el operador
 * no tenía cómo quitar un punto. Estas pruebas arman la pantalla con {@link App#enVivo}, el mismo método que usa la
 * ventana, sobre una base y un hub reales.
 */
class EnVivoDeLaAppTest {

    @TempDir
    Path dir;

    private final AtomicLong now = new AtomicLong(100_000);
    private Database db;
    private FightService fights;
    private JudgeHub hub;
    private RoundService rounds;
    private TerminarEnVivo terminar;
    private String fight;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        var tokens = new SeatTokens();
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 1));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        fight = fights.create("Marco Reyes", "Luis Vega", 3, 1).id();
        rounds = RoundService.forHub(db, hub);
        terminar = new TerminarEnVivo(TerminationService.forHub(db, hub), ResultService.forHub(db, hub),
                (owner, punto) -> Optional.empty(), closed -> { });
    }

    @AfterEach
    void tearDown() {
        hub.close();
        db.close();
    }

    /** La pantalla tal como la registra la app. */
    private Node enVivo(Supplier<String> fightId) throws Exception {
        return FxTest.onFx(() -> {
            var screens = new Screens<Node>();
            App.enVivo(screens, db, hub, rounds, fightId, () -> { }, terminar);
            return screens.show(RoundsScreen.ID);
        });
    }

    @Test
    void laPantallaQueRegistraLaAppTraeMenosUnoRojaYMenosUnoAzul() throws Exception {
        var root = enVivo(() -> fight);

        assertTrue(FxTest.onFx(() -> button(root, DescuentosPanel.ROJA_ID)).isPresent(),
                "En vivo de la app no trae «−1 roja»");
        assertTrue(FxTest.onFx(() -> button(root, DescuentosPanel.AZUL_ID)).isPresent(),
                "En vivo de la app no trae «−1 azul»");
        assertTrue(FxTest.onFx(() -> texts(root)).contains("Descuentos"), "falta la tarjeta Descuentos");
    }

    @Test
    void losDescuentosVienenJuntoATerminarPeleaYAlEstadoDeCadaTelefono() throws Exception {
        var juez = join(1, "Ana Torres");
        hub.onMessage(juez.id(), Messages.encode(new Ping(now.get())));
        now.set(103_000);

        var root = enVivo(() -> fight);

        assertTrue(FxTest.onFx(() -> button(root, RoundsScreen.END_ID)).isPresent(), "falta «Terminar pelea»");
        assertTrue(FxTest.onFx(() -> texts(root)).contains("Conectado · visto hace 3 s"),
                "falta desde cuándo se vio al teléfono del juez");
        assertTrue(FxTest.onFx(() -> button(root, DescuentosPanel.ROJA_ID)).isPresent(),
                "En vivo de la app no trae «−1 roja»");
        assertTrue(FxTest.onFx(() -> button(root, DescuentosPanel.AZUL_ID)).isPresent(),
                "En vivo de la app no trae «−1 azul»");
    }

    @Test
    void conLaPeleaEnCursoLosBotonesEstanEncendidosYSinPeleaActivaApagados() throws Exception {
        var conPelea = enVivo(() -> fight);
        var roja = FxTest.onFx(() -> button(conPelea, DescuentosPanel.ROJA_ID));
        var azul = FxTest.onFx(() -> button(conPelea, DescuentosPanel.AZUL_ID));
        assertTrue(roja.isPresent() && azul.isPresent(), "En vivo de la app no trae los botones de descuento");
        assertFalse(FxTest.onFx(() -> roja.get().isDisable()), "«−1 roja» debe estar encendido");
        assertFalse(FxTest.onFx(() -> azul.get().isDisable()), "«−1 azul» debe estar encendido");

        var sinPelea = enVivo(() -> null);
        assertTrue(FxTest.onFx(() -> button(sinPelea, DescuentosPanel.ROJA_ID).orElseThrow().isDisable()),
                "«−1 roja» debe estar apagado sin pelea activa");
        assertTrue(FxTest.onFx(() -> button(sinPelea, DescuentosPanel.AZUL_ID).orElseThrow().isDisable()),
                "«−1 azul» debe estar apagado sin pelea activa");
    }

    @Test
    void conTerminarYElEstadoDeLosTelefonosMenosUnoRojaPideElRoundLoGuardaYLoLista() throws Exception {
        var service = new DescuentoService(db, ServerEvents.NONE, now::get);
        var esquinas = new ArrayList<Esquina>();
        var opciones = new ArrayList<List<Integer>>();
        var ask = new DescuentosPanel.Ask() {
            @Override
            public Optional<Integer> round(String pregunta, List<Integer> rounds, int actual) {
                return Optional.of(2);
            }

            @Override
            public Optional<Integer> round(Esquina esquina, String pregunta, List<Integer> rounds, int actual) {
                esquinas.add(esquina);
                opciones.add(rounds);
                return Optional.of(2);
            }

            @Override
            public Optional<String> motivo(String pregunta) {
                return Optional.empty();
            }
        };
        var root = FxTest.onFx(
                () -> RoundsScreen.build(rounds, service, ask, () -> fight, () -> { }, terminar, hub.presencias()));
        assertTrue(FxTest.onFx(() -> button(root, RoundsScreen.END_ID)).isPresent(), "falta «Terminar pelea»");

        FxTest.onFx(() -> {
            button(root, DescuentosPanel.ROJA_ID).orElseThrow().fire();
            return null;
        });

        assertEquals(List.of(Esquina.ROJA), esquinas);
        assertEquals(List.of(List.of(1, 2, 3)), opciones);
        var guardados = service.listar(fight);
        assertEquals(1, guardados.size());
        assertEquals(2, guardados.get(0).round());
        assertEquals(Esquina.ROJA, guardados.get(0).esquina());
        assertFalse(guardados.get(0).anulado());
        assertTrue(FxTest.onFx(() -> texts(root)).contains("Round 2 · −1 roja"));
    }

    /** Un juez que se une al lugar {@code seat} con su teléfono y queda aprobado. */
    private FakeConn join(int seat, String name) throws Exception {
        var gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        var keys = gen.generateKeyPair();
        var device = "D-" + seat;
        var code = fights.invite(fight, seat, "192.168.0.2", 8765).code();
        var c = new FakeConn("s" + seat);
        hub.onOpen(c);
        var nonce = ((Challenge) c.sent.get(0)).nonce();
        var sig = DeviceProof.sign(keys.getPrivate(), DeviceProof.joinText(fight, seat, code, device, nonce));
        hub.onMessage(c.id(), Messages.encode(new Join(fight, seat, code, name, device,
                DeviceProof.encodePublicKey(keys.getPublic()), nonce, sig)));
        hub.approve(fight, seat);
        return c;
    }

    private static final class FakeConn implements Conn {
        private final String id;
        final List<Message> sent = new ArrayList<>();

        FakeConn(String id) {
            this.id = id;
        }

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

    private static Optional<Button> button(Node root, String id) {
        return all(root).stream().filter(n -> id.equals(n.getId())).filter(Button.class::isInstance)
                .map(Button.class::cast).findFirst();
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
        return all(root).stream().filter(Labeled.class::isInstance).map(n -> ((Labeled) n).getText())
                .filter(t -> t != null && !t.isEmpty()).toList();
    }
}
