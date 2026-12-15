package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DesempateRepository;
import com.sigebox.central.db.EventLog;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHubTest.FakeConn;
import com.sigebox.central.server.JudgeHubTest.Phone;
import com.sigebox.core.model.EleccionDesempate;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitTiebreak;
import com.sigebox.core.protocol.TiebreakRequest;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-071: SUBMIT_TIEBREAK se guarda antes del ACK, de la sesión y con firma; STATE dice si falta elegir. */
class JudgeHubDesempateTest {

    private static final String F = "pelea-1";

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private JudgeHub hub;
    private DesempateRepository desempates;

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        new PeleaRepository(db).save(new Pelea(F, "Rojo", "Azul", 3, 2, EstadoPelea.EN_CURSO, "2026-10-25"));
        tokens = new SeatTokens();
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), () -> 1_000L);
        desempates = new DesempateRepository(db);
    }

    @AfterEach
    void tearDown() {
        hub.close();
        db.close();
    }

    private FakeConn open() {
        var c = new FakeConn();
        hub.onOpen(c);
        return c;
    }

    private void send(Conn c, Message m) {
        hub.onMessage(c.id(), Messages.encode(m));
    }

    private FakeConn approvedJudge(Phone phone, int seat) {
        var c = open();
        send(c, phone.join(F, seat, tokens.issue(F, seat), c.nonce()));
        assertInstanceOf(JoinPending.class, c.last());
        assertTrue(hub.approve(F, seat));
        assertInstanceOf(JoinApproved.class, c.last());
        return c;
    }

    /** Pelea terminada con el desempate pedido. */
    private void pedido() {
        new PeleaRepository(db).updateEstado(F, EstadoPelea.TERMINADA);
        desempates.pedir(F, 1L);
    }

    private static SubmitTiebreak eleccion(Phone phone, String id, String fightId, int seat, Esquina winner) {
        var sig = DeviceProof.sign(phone.keys.getPrivate(), DeviceProof.tiebreakText(fightId, seat, winner));
        return new SubmitTiebreak(1, id, SubmitTiebreak.TYPE, fightId, seat, winner, sig);
    }

    /** Conexión que avisa cada envío antes de guardarlo. */
    static final class Espia implements Conn {
        final FakeConn base = new FakeConn();
        final java.util.function.Consumer<String> alEnviar;

        Espia(java.util.function.Consumer<String> alEnviar) {
            this.alEnviar = alEnviar;
        }

        @Override
        public String id() {
            return base.id();
        }

        @Override
        public void send(String text) {
            alEnviar.accept(text);
            base.send(text);
        }

        @Override
        public void close(int code, String reason) {
            base.close(code, reason);
        }

        Message last() {
            return base.last();
        }

        String nonce() {
            return base.nonce();
        }
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }

    @Test
    void laEleccionFirmadaSeGuardaAntesDelAckYUnReenvioRecibeElMismoAck() throws Exception {
        var phone = new Phone("A");
        // Al salir el ACK, la elección ya debe estar en la tabla desempate.
        var guardadaAlAck = new ArrayList<Boolean>();
        var c = new Espia(text -> {
            if (Messages.decode(text) instanceof Ack) {
                guardadaAlAck.add(desempates.find(F, 1).isPresent());
            }
        });
        hub.onOpen(c);
        send(c, phone.join(F, 1, tokens.issue(F, 1), c.nonce()));
        assertTrue(hub.approve(F, 1));
        pedido();

        var id = newId();
        var m = eleccion(phone, id, F, 1, Esquina.AZUL);
        send(c, m);
        var primero = (Ack) c.last();
        send(c, m); // mismo id: el ACK se perdió
        var segundo = (Ack) c.last();

        assertEquals(List.of(true, true), guardadaAlAck);
        assertTrue(primero.ok());
        assertTrue(segundo.ok());
        assertEquals(id, primero.ackId());
        assertEquals(id, segundo.ackId());
        assertEquals(List.of(new EleccionDesempate(1, Esquina.AZUL, false)), desempates.byPelea(F));
        assertEquals(m.sig(), desempates.firma(F, 1).orElseThrow());
        assertEquals(1, new EventLog(db).byPelea(F).stream().filter(e -> "SUBMIT_TIEBREAK".equals(e.tipo())).count());

        send(c, eleccion(phone, newId(), F, 1, Esquina.ROJA)); // otro id: ya eligió
        assertEquals(Ack.Error.ALREADY_FINAL, ((Ack) c.last()).error());
        assertEquals(Esquina.AZUL, desempates.find(F, 1).orElseThrow().esquina());
    }

    @Test
    void lugarYPeleaSalenDeLaSesionNoDelMensaje() throws Exception {
        var phone = new Phone("A");
        var c = approvedJudge(phone, 1);
        pedido();

        send(c, eleccion(phone, newId(), F, 2, Esquina.ROJA)); // dice ser el lugar 2
        assertEquals(Ack.Error.WRONG_SESSION, ((Ack) c.last()).error());
        send(c, eleccion(phone, newId(), "otra-pelea", 1, Esquina.ROJA));
        assertEquals(Ack.Error.WRONG_SESSION, ((Ack) c.last()).error());
        assertTrue(desempates.byPelea(F).isEmpty());
    }

    @Test
    void unaFirmaInvalidaSeRechazaYNoSeGuarda() throws Exception {
        var phone = new Phone("A");
        var c = approvedJudge(phone, 1);
        pedido();

        // Firmó AZUL y el mensaje dice ROJA.
        var firmada = eleccion(phone, newId(), F, 1, Esquina.AZUL);
        send(c, new SubmitTiebreak(1, newId(), SubmitTiebreak.TYPE, F, 1, Esquina.ROJA, firmada.sig()));
        assertEquals(Ack.Error.BAD_SIGNATURE, ((Ack) c.last()).error());
        // Firmada con otra llave.
        send(c, eleccion(new Phone("A"), newId(), F, 1, Esquina.ROJA));
        assertEquals(Ack.Error.BAD_SIGNATURE, ((Ack) c.last()).error());
        assertTrue(desempates.byPelea(F).isEmpty());
    }

    @Test
    void sinDesempatePedidoLaEleccionNoSeAcepta() throws Exception {
        var phone = new Phone("A");
        var c = approvedJudge(phone, 1);
        new PeleaRepository(db).updateEstado(F, EstadoPelea.TERMINADA);

        send(c, eleccion(phone, newId(), F, 1, Esquina.ROJA));
        assertEquals(Ack.Error.FIGHT_NOT_ACTIVE, ((Ack) c.last()).error());
        assertTrue(desempates.byPelea(F).isEmpty());
    }

    @Test
    void elPedidoLlegaALosJuecesAprobadosSinTotalesNiGanador() throws Exception {
        var j1 = approvedJudge(new Phone("A"), 1);
        var j2 = approvedJudge(new Phone("B"), 2);
        pedido();

        hub.tiebreakRequested(F);

        for (var c : List.of(j1, j2)) {
            var req = assertInstanceOf(TiebreakRequest.class, c.last());
            assertEquals(F, req.fightId());
            var json = Messages.encode(req);
            assertFalse(json.contains("total"));
            assertFalse(json.contains("winner"));
        }
    }

    @Test
    void unJuezQueVuelveConHelloRecibeTiebreakPendingMientrasNoElija() throws Exception {
        var phone = new Phone("A");
        approvedJudge(phone, 1);
        new PeleaRepository(db).updateEstado(F, EstadoPelea.TERMINADA);

        var antes = open();
        send(antes, phone.hello(F, 1, antes.nonce()));
        assertNull(assertInstanceOf(State.class, antes.last()).tiebreakPending()); // aún no se pide

        desempates.pedir(F, 1L);
        var c = open();
        send(c, phone.hello(F, 1, c.nonce()));
        assertEquals(Boolean.TRUE, assertInstanceOf(State.class, c.last()).tiebreakPending());

        send(c, eleccion(phone, newId(), F, 1, Esquina.ROJA));
        assertTrue(((Ack) c.last()).ok());
        var despues = open();
        send(despues, phone.hello(F, 1, despues.nonce()));
        assertEquals(Boolean.FALSE, assertInstanceOf(State.class, despues.last()).tiebreakPending());
    }
}
