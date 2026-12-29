package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.JudgeHubTest.FakeConn;
import com.sigebox.central.server.JudgeHubTest.Phone;
import com.sigebox.central.service.FightService;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.CodeLookup;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.FinalCardHash;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitFinalCard;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * AND-059: el teléfono de un juez se descompone después del último round. La central deja cambiarlo con la pelea ya
 * terminada, le devuelve al repuesto las tarjetas de ese lugar y acepta su tarjeta final firmada con la llave nueva.
 */
class RepuestoTarjetaFinalTest {

    private static final String F = "PELEA1";
    private static final String HOST = "192.168.0.2";

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private JudgeHub hub;
    private FightService fights;
    private final AtomicLong now = new AtomicLong(10_000);
    private Phone phone;

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new PeleaRepository(db).save(new Pelea(F, "Rojo", "Azul", 3, 3, EstadoPelea.CREADA, "2026-11-17"));
        tokens = new SeatTokens();
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 11, 17));
        phone = new Phone("A-1");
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

    private void lookup(FakeConn c, String code) {
        send(c, new CodeLookup(code));
        now.addAndGet(1_000);
    }

    /** El lugar 1 aprobado para {@link #phone} y sin conexión; devuelve el código con el que se unió. */
    private String approvedAndDisconnected() {
        var code = fights.invite(F, 1, HOST, 8765).code();
        var c = open();
        send(c, phone.join(F, 1, code, c.nonce()));
        assertInstanceOf(JoinPending.class, c.last());
        assertTrue(hub.approve(F, 1));
        hub.onClose(c.id());
        assertFalse(hub.connectedSeats(F).contains(1));
        return code;
    }

    @Test
    void elRepuestoAprobadoTrasElUltimoRoundFirmaConLasTarjetasQueLeDevuelveLaCentral() throws Exception {
        approvedAndDisconnected();
        var rounds = new RoundRepository(db);
        var tarjetas = new TarjetaRoundRepository(db);
        for (int round = 1; round <= 3; round++) {
            rounds.save(new Round(F, round, EstadoRound.CERRADO, 1L, 2L, false));
            tarjetas.save(new TarjetaRound(F, 1, round, 10, 9, EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 2L));
            tarjetas.save(new TarjetaRound(F, 2, round, 9, 10, EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 2L));
        }
        new PeleaRepository(db).updateEstado(F, EstadoPelea.TERMINADA);

        var code = fights.reinvite(F, 1, HOST, 8765).code();
        var nuevo = new Phone("B-2");
        var c = open();
        lookup(c, code);
        send(c, nuevo.join(F, 1, code, c.nonce()));
        assertTrue(hub.approveReplacement(F, 1), "el cambio se permite con la pelea terminada");

        var state = c.sent.stream().filter(State.class::isInstance).map(State.class::cast).findFirst().orElseThrow();
        assertEquals(EstadoPelea.TERMINADA, state.fightStatus());
        assertFalse(state.finalCardSent());
        assertEquals(List.of(1, 2, 3), state.cards().stream().map(State.OwnCard::round).toList());
        assertTrue(state.cards().stream().allMatch(t -> t.red() == 10 && t.blue() == 9), "solo las de su lugar");

        var sig = DeviceProof.sign(nuevo.keys.getPrivate(), DeviceProof.finalCardText(F, 1, state.cards()));
        send(c, new SubmitFinalCard(F, 1, FinalCardHash.of(F, 1, state.cards()), sig));
        assertTrue(assertInstanceOf(Ack.class, c.last()).ok());
        assertEquals(List.of(1), new TarjetaFinalRepository(db).byPelea(F).stream().map(t -> t.juez()).toList());
    }
}
