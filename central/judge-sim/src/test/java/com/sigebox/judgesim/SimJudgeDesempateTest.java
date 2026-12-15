package com.sigebox.judgesim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.Challenge;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.Hello;
import com.sigebox.core.protocol.Join;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitTiebreak;
import com.sigebox.core.protocol.TiebreakRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** QA-011: el juez simulado contesta el desempate (spec 010) con la elección del guion, firmada. */
class SimJudgeDesempateTest {

    private static final String F = "pelea-1";
    private static final String TOKEN = "t".repeat(22);
    private static final String REASON = "La suma de los jueces quedó empatada.";

    private final AtomicLong now = new AtomicLong(1_000);
    private final List<String> logs = new ArrayList<>();
    private String publicKey;

    private SimJudge judge(Esquina winner) {
        return new SimJudge(F, 2, TOKEN, "María López", Map.of(), new LatencyStats(), now::get, logs::add)
                .desempate(winner);
    }

    private static void deliver(SimJudge j, Message m) {
        j.onMessage(Messages.encode(m));
    }

    private SimJudgeTest.FakeTransport joinAndApprove(SimJudge j) {
        var t = new SimJudgeTest.FakeTransport();
        j.connected(t);
        deliver(j, new Challenge(DeviceProof.newNonce(new SecureRandom())));
        publicKey = assertInstanceOf(Join.class, t.last()).publicKey();
        deliver(j, new JoinApproved(F, 2, "María López", "Roja", "Azul", 3));
        return t;
    }

    /** Se cae y vuelve con HELLO; la central contesta con {@code STATE}. */
    private SimJudgeTest.FakeTransport comeBack(SimJudge j, Boolean tiebreakPending) {
        j.drop();
        var t = new SimJudgeTest.FakeTransport();
        j.connected(t);
        deliver(j, new Challenge(DeviceProof.newNonce(new SecureRandom())));
        assertInstanceOf(Hello.class, t.last());
        deliver(j, new State(F, 2, "María López", "Roja", "Azul", 3, EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO,
                List.of(), true, tiebreakPending));
        return t;
    }

    private void assertSigned(SubmitTiebreak m, Esquina winner) {
        assertEquals(F, m.fightId());
        assertEquals(2, m.seat());
        assertEquals(winner, m.winner());
        assertTrue(DeviceProof.verify(publicKey, DeviceProof.tiebreakText(F, 2, winner), m.sig()), "firma");
    }

    @Test
    void contestaElPedidoConLaEleccionDelGuionFirmadaYLaReenviaHastaElAck() {
        var j = judge(Esquina.AZUL);
        var t = joinAndApprove(j);

        deliver(j, new TiebreakRequest(F, REASON));
        var sent = t.of(SubmitTiebreak.class);
        assertEquals(1, sent.size());
        assertSigned(sent.get(0), Esquina.AZUL);

        now.addAndGet(SimJudge.RETRY_MS);
        j.tick();
        var retries = t.of(SubmitTiebreak.class);
        assertEquals(2, retries.size());
        assertEquals(retries.get(0).id(), retries.get(1).id());

        deliver(j, new Ack(retries.get(0).id(), true, null, null));
        now.addAndGet(SimJudge.RETRY_MS * 3);
        j.tick();
        deliver(j, new TiebreakRequest(F, REASON)); // pedido otra vez: ya eligió
        assertEquals(2, t.of(SubmitTiebreak.class).size());
        assertTrue(j.pendingIds().isEmpty());
    }

    @Test
    void alVolverConStateDeDesempatePendienteVota() {
        var j = judge(Esquina.ROJA);
        joinAndApprove(j);

        var t = comeBack(j, true);
        var sent = t.of(SubmitTiebreak.class);
        assertEquals(1, sent.size());
        assertSigned(sent.get(0), Esquina.ROJA);
    }

    @Test
    void sinDesempatePendienteEnElStateNoVota() {
        var j = judge(Esquina.ROJA);
        joinAndApprove(j);

        assertTrue(comeBack(j, null).of(SubmitTiebreak.class).isEmpty());
        assertTrue(comeBack(j, false).of(SubmitTiebreak.class).isEmpty());
    }

    @Test
    void siYaVotoNoVuelveAVotarAunqueElStateDigaPendiente() {
        var j = judge(Esquina.ROJA);
        var t = joinAndApprove(j);
        deliver(j, new TiebreakRequest(F, REASON));
        var vote = t.of(SubmitTiebreak.class).get(0);
        deliver(j, new Ack(vote.id(), true, null, null));

        assertTrue(comeBack(j, true).of(SubmitTiebreak.class).isEmpty());
    }

    @Test
    void conAlreadyFinalDejaDeReenviar() {
        var j = judge(Esquina.ROJA);
        var t = joinAndApprove(j);
        deliver(j, new TiebreakRequest(F, REASON));
        var vote = t.of(SubmitTiebreak.class).get(0);

        deliver(j, new Ack(vote.id(), false, null, Ack.Error.ALREADY_FINAL));
        now.addAndGet(SimJudge.RETRY_MS * 3);
        j.tick();
        assertEquals(1, t.of(SubmitTiebreak.class).size());
        assertTrue(j.pendingIds().isEmpty());
    }

    @Test
    void sinEleccionEnElGuionNoContesta() {
        var j = judge(null);
        var t = joinAndApprove(j);

        deliver(j, new TiebreakRequest(F, REASON));
        assertTrue(t.of(SubmitTiebreak.class).isEmpty());
    }

    @Test
    void elGuionTraeLaEleccionDeCadaJuez() {
        var script = Script.load(escenario());
        assertEquals(Esquina.ROJA, script.desempateFor(1));
        assertEquals(Esquina.ROJA, script.desempateFor(2));
        assertEquals(Esquina.AZUL, script.desempateFor(3));
        assertNull(script.desempateFor(4));
        assertNull(Script.load(ScriptAndStatsTest.referenceFight()).desempateFor(1), "guion sin desempate");
    }

    private static Path escenario() {
        return ScriptAndStatsTest.referenceFight().resolveSibling("escenarios/desempate_empate.json");
    }

    @Test
    void lasTarjetasDelEscenarioSumanEmpate() throws Exception {
        var script = Script.load(escenario());
        assertTrue(Files.exists(escenario()));
        int rojo = script.tarjetas().stream().mapToInt(c -> c.rojo()).sum();
        int azul = script.tarjetas().stream().mapToInt(c -> c.azul()).sum();
        assertEquals(rojo, azul);
    }
}
