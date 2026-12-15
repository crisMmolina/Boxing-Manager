package com.sigebox.juez.tiebreak;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.lifecycle.Lifecycle;

import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.RoundClosed;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.TiebreakRequest;
import com.sigebox.juez.score.ScoreViewModel;

import java.util.Collections;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** AND-042: la pantalla de puntuación sabe cuándo la central pide desempate, aunque haya un tardío pendiente. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class ScoreTiebreakRequestTest {

    private ScoreViewModel vm;

    @Before
    public void setUp() {
        vm = new ScoreViewModel(message -> { });
        vm.setSession("F1", 2, "Cris");
        vm.onMessage(new State("F1", 2, "Cris", "Roja", "Azul", 3, EstadoPelea.EN_CURSO, 3, EstadoRound.ABIERTO,
                Collections.emptyList(), false));
    }

    @Test
    public void tiebreakRequestConLaTardiaPendientePideLaPantallaDeDesempate() {
        vm.onMessage(new RoundClosed("F1", 3, true, true));
        assertFalse(vm.tiebreakRequested());
        vm.onMessage(new TiebreakRequest("F1", "La suma total empató"));
        assertTrue(vm.tiebreakRequested());
    }

    @Test
    public void unStateConDesempatePendienteTambienLaPide() {
        vm.onMessage(TiebreakViewModelTest.state("F1", Boolean.TRUE));
        assertTrue(vm.tiebreakRequested());
    }

    @Test
    public void elPedidoDeOtraPeleaNoCuenta() {
        vm.onMessage(new TiebreakRequest("F0", "La suma total empató"));
        vm.onMessage(TiebreakViewModelTest.state("F0", Boolean.TRUE));
        assertFalse(vm.tiebreakRequested());
    }

    @Test
    public void unStateSinDesempatePendienteLoQuita() {
        vm.onMessage(new TiebreakRequest("F1", "La suma total empató"));
        vm.onMessage(TiebreakViewModelTest.state("F1", Boolean.FALSE));
        assertFalse(vm.tiebreakRequested());
    }

    @Test
    public void unStateSinElCampoNoLoQuita() {
        vm.onMessage(new TiebreakRequest("F1", "La suma total empató"));
        vm.onMessage(TiebreakViewModelTest.state("F1", null));
        assertTrue(vm.tiebreakRequested());
    }

    @Test
    public void laEleccionSinAckEnLaBandejaLaPideTrasUnCierreForzado() {
        vm.onTiebreakStatus(new TiebreakStatus(TiebreakStatus.State.SENDING, "m"));
        assertTrue(vm.tiebreakRequested());
    }

    @Test
    public void laEleccionConfirmadaQuitaElPedido() {
        vm.onMessage(new TiebreakRequest("F1", "La suma total empató"));
        vm.onTiebreakStatus(new TiebreakStatus(TiebreakStatus.State.SENT, null));
        assertFalse(vm.tiebreakRequested());
    }

    @Test
    public void seAbreConLaPantallaVivaAunqueHayaOtraEncimaYUnaSolaVez() {
        assertTrue(TiebreakGate.opens(Lifecycle.State.RESUMED, true, false));
        assertTrue("con el tardío encima esta pantalla queda detenida", TiebreakGate.opens(Lifecycle.State.CREATED, true, false));
        assertFalse(TiebreakGate.opens(Lifecycle.State.RESUMED, false, false));
        assertFalse("ya se lanzó", TiebreakGate.opens(Lifecycle.State.RESUMED, true, true));
        assertFalse(TiebreakGate.opens(Lifecycle.State.DESTROYED, true, false));
    }
}
