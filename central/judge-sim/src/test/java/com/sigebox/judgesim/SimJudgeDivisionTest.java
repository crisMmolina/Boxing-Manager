package com.sigebox.judgesim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.core.protocol.Challenge;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.DivisionEnded;
import com.sigebox.core.protocol.Join;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.RoundOpened;
import com.sigebox.core.protocol.SubmitRound;
import com.sigebox.judgesim.SimJudgeTest.FakeTransport;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** Spec 012: {@code judge-sim} atiende {@code DIVISION_ENDED} como el teléfono: entrega lo pendiente y cierra. */
class SimJudgeDivisionTest {

    private static final String F = "K7Q2MX";
    private static final String DIVISION = "Femenil · Sub 15 · 50 kg";

    private final AtomicLong now = new AtomicLong(1_000);
    private final List<String> logs = new ArrayList<>();
    private final LatencyStats stats = new LatencyStats();

    private static void deliver(SimJudge j, Message m) {
        j.onMessage(Messages.encode(m));
    }

    private SimJudge aprobado(FakeTransport t) {
        var j = new SimJudge(F, 2, "t".repeat(22), "María López", Map.of(1, new Script.Plan(1, 10, 9, false)), stats,
                now::get, logs::add);
        j.connected(t);
        deliver(j, new Challenge(DeviceProof.newNonce(new java.security.SecureRandom())));
        assertInstanceOf(Join.class, t.last());
        deliver(j, new JoinPending(F, 2));
        deliver(j, new JoinApproved(F, 2, "María López", "Roja", "Azul", 4));
        assertEquals(SimJudge.Phase.APPROVED, j.phase());
        return j;
    }

    @Test
    void divisionEndedEntregaLoPendienteCierraSuSesionYLoReporta() {
        var t = new FakeTransport();
        var j = aprobado(t);
        deliver(j, new RoundOpened(F, 1)); // queda sin ACK: pendiente
        assertEquals(1, j.pendingIds().size());
        int enviosAntes = t.of(SubmitRound.class).size();

        deliver(j, new DivisionEnded(F, DIVISION));

        assertEquals(SimJudge.Phase.DONE, j.phase());
        assertTrue(t.closed, "cierra su sesión");
        assertTrue(t.of(SubmitRound.class).size() > enviosAntes, "entrega lo pendiente antes de cerrar");
        assertTrue(logs.stream().anyMatch(l -> l.contains(DIVISION)), logs.toString());
        assertFalse(logs.stream().anyMatch(l -> l.contains("inválido")), logs.toString());
    }

    @Test
    void divisionEndedDeOtraPeleaSeIgnora() {
        var t = new FakeTransport();
        var j = aprobado(t);

        deliver(j, new DivisionEnded("OTRA01", DIVISION));

        assertEquals(SimJudge.Phase.APPROVED, j.phase());
        assertFalse(t.closed);
    }
}
