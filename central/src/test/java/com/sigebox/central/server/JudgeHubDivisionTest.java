package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.EventLog;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHubTest.FakeConn;
import com.sigebox.central.server.JudgeHubTest.Phone;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.DivisionEnded;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.State;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Spec 012 / ADR 0008 §3: la central avisa {@code DIVISION_ENDED} a los teléfonos de la pelea que cierra la división. */
class JudgeHubDivisionTest {

    private static final String DIVISION = "Femenil · Sub 15 · 50 kg";

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private JudgeHub hub;
    private FuncionService funciones;

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        tokens = new SeatTokens();
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), () -> 1_000L);
        funciones = new FuncionService(db, new FightService(db, tokens, () -> LocalDate.of(2026, 10, 26)));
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

    private void send(FakeConn c, Message m) {
        hub.onMessage(c.id(), Messages.encode(m));
    }

    private FakeConn approvedJudge(String fightId, Phone phone, int seat) {
        var c = open();
        send(c, phone.join(fightId, seat, tokens.issue(fightId, seat), c.nonce()));
        assertInstanceOf(JoinPending.class, c.last());
        assertTrue(hub.approve(fightId, seat));
        assertInstanceOf(JoinApproved.class, c.last());
        return c;
    }

    private List<String> bitacora(String peleaId) {
        return new EventLog(db).byPelea(peleaId).stream().map(e -> e.tipo()).toList();
    }

    private static long cuantos(FakeConn c) {
        return c.sent.stream().filter(DivisionEnded.class::isInstance).count();
    }

    @Test
    void divisionTerminadaAvisaSoloALosAprobadosDeEsaPeleaYDejaBitacoraPorTelefono() throws Exception {
        var f = funciones.crear(3, 2, List.of(new FuncionService.Esquinas("Ana", "Bea"),
                new FuncionService.Esquinas("Caro", "Dani")));
        var a = funciones.siguiente(f.id());
        var c1 = approvedJudge(a.id(), new Phone("A-1"), 1);
        var telefono2 = new Phone("A-2");
        var c2 = approvedJudge(a.id(), telefono2, 2);
        var pendiente = open(); // sin aprobar
        send(pendiente, new Phone("A-3").join(a.id(), 3, tokens.issue(a.id(), 3), pendiente.nonce()));
        new PeleaRepository(db).updateEstado(a.id(), EstadoPelea.CERRADA);
        var b = funciones.siguiente(f.id());
        // siguiente() copia los lugares aprobados: el juez 2 entra a la pelea B con HELLO, sin aprobación.
        var otra = open();
        send(otra, telefono2.hello(b.id(), 2, otra.nonce()));
        assertInstanceOf(State.class, otra.last());

        hub.divisionTerminada(a.id(), DIVISION);

        for (var c : List.of(c1, c2)) {
            var m = assertInstanceOf(DivisionEnded.class, c.last());
            assertEquals(a.id(), m.fightId());
            assertEquals(DIVISION, m.division());
        }
        assertEquals(0, cuantos(otra), "los de otras peleas no reciben nada");
        assertEquals(0, cuantos(pendiente), "el que no está aprobado tampoco");
        assertEquals(2, bitacora(a.id()).stream().filter("DIVISION_ENDED_SENT"::equals).count());
        assertFalse(bitacora(b.id()).contains("DIVISION_ENDED_SENT"));
    }

    @Test
    void unDivisionEndedQueLlegaDeUnTelefonoSeRechazaYQuedaEnLaBitacora() throws Exception {
        var f = funciones.crear(3, 2, List.of(new FuncionService.Esquinas("Ana", "Bea")));
        var p = funciones.siguiente(f.id());
        var c1 = approvedJudge(p.id(), new Phone("A-1"), 1);

        var falso = new DivisionEnded(p.id(), DIVISION);
        send(c1, falso);

        var ack = assertInstanceOf(Ack.class, c1.last());
        assertFalse(ack.ok());
        assertEquals(falso.id(), ack.ackId());
        assertEquals(Ack.Error.MALFORMED, ack.error());
        assertEquals(0, cuantos(c1), "no hay eco");
        assertTrue(bitacora(p.id()).contains("DIVISION_ENDED_REJECTED"));
    }
}
