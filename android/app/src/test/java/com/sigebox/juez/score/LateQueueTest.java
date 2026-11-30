package com.sigebox.juez.score;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.lifecycle.Lifecycle;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.FightEnded;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.RoundClosed;
import com.sigebox.core.protocol.RoundOpened;
import com.sigebox.juez.net.ConnectionState;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** AND-040: cada round cerrado sin tarjeta se pide tarde, también el último, sin perder ninguno. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class LateQueueTest {

    private final List<Message> submitted = new ArrayList<>();

    private ScoreViewModel judge() {
        ScoreViewModel vm = new ScoreViewModel(submitted::add);
        vm.setSession("F1", 1, "Cris");
        vm.onConnection(new ConnectionState(ConnectionState.Status.CONNECTED, 1, EstadoRound.ABIERTO, 0, null));
        return vm;
    }

    @Test
    public void dosCierresSeguidosPidenLosDosTardiosEnOrden() {
        ScoreViewModel vm = judge();
        vm.onMessage(new RoundClosed("F1", 1, true, true));
        vm.onMessage(new RoundOpened("F1", 2));
        vm.onMessage(new RoundClosed("F1", 2, true, true));
        vm.onMessage(new FightEnded("F1", null));

        assertEquals(Integer.valueOf(1), vm.ui().getValue().lateRound);
        vm.lateHandled();
        assertEquals("el del último round no se pierde", Integer.valueOf(2), vm.ui().getValue().lateRound);
        vm.lateHandled();
        assertNull(vm.ui().getValue().lateRound);
    }

    @Test
    public void elMismoRoundNoSePideDosVeces() {
        ScoreViewModel vm = judge();
        vm.onMessage(new RoundClosed("F1", 1, true, true));
        vm.onMessage(new RoundClosed("F1", 1, true, true));
        vm.lateHandled();
        assertNull(vm.ui().getValue().lateRound);
    }

    @Test
    public void laPantallaDeTardioSoloSeAbreConLaDePuntuacionAlFrente() {
        ScoreViewModel vm = judge();
        vm.onMessage(new RoundClosed("F1", 2, true, true));
        ScoreUi ui = vm.ui().getValue();
        // Con otra pantalla de tardío encima, la de puntuación solo está pausada: abrirla ahí perdía el pedido.
        assertFalse(ScoreActivity.opensLate(Lifecycle.State.STARTED, ui));
        assertTrue(ScoreActivity.opensLate(Lifecycle.State.RESUMED, ui));
    }
}
