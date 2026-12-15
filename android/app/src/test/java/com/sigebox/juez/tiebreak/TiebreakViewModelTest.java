package com.sigebox.juez.tiebreak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitTiebreak;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** AND-042: elegir Roja o Azul, firmarlo con la llave del teléfono y esperar el ACK; sin salir antes de elegir. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class TiebreakViewModelTest {

    private static final String OTHER = "00000000-0000-4000-8000-0000000000aa";
    private static final String PENDING = "00000000-0000-4000-8000-0000000000bb";

    private final List<Message> sent = new ArrayList<>();
    private TiebreakTestSigner signer;
    private TiebreakViewModel vm;

    @Before
    public void setUp() {
        signer = new TiebreakTestSigner();
        vm = new TiebreakViewModel(signer, sent::add);
    }

    private TiebreakUi ui() {
        return vm.ui().getValue();
    }

    private static TiebreakStatus none() {
        return new TiebreakStatus(TiebreakStatus.State.NOT_SENT, null);
    }

    @Test
    public void sinElegirNoSeEnviaNiSeSale() {
        vm.onSession("F1", 2, none());
        assertEquals(TiebreakUi.Phase.CHOOSING, ui().phase);
        assertFalse(ui().sendEnabled);
        assertFalse(ui().canLeave());
        vm.submit();
        assertTrue(sent.isEmpty());
    }

    @Test
    public void eligeAzulYLaEnviaFirmadaConLaPeleaYElLugarDeLaSesion() {
        vm.onSession("F1", 2, none());
        vm.select(Esquina.ROJA);
        vm.select(Esquina.AZUL);
        assertEquals(Esquina.AZUL, ui().selected);
        assertTrue(ui().sendEnabled);

        vm.submit();

        assertEquals(1, sent.size());
        SubmitTiebreak choice = (SubmitTiebreak) sent.get(0);
        assertEquals("F1", choice.fightId());
        assertEquals(Integer.valueOf(2), choice.seat());
        assertEquals(Esquina.AZUL, choice.winner());
        assertTrue("la firma cubre DeviceProof.tiebreakText",
                signer.verifies(DeviceProof.tiebreakText("F1", 2, Esquina.AZUL), choice.sig()));
        assertEquals(TiebreakUi.Phase.SENDING, ui().phase);
        assertFalse("hasta el ACK la pantalla se queda", ui().canLeave());
        assertFalse(ui().sendEnabled);
        vm.submit();
        assertEquals("no se manda dos veces", 1, sent.size());
    }

    @Test
    public void elAckDeLaEleccionCierraLaPantalla() {
        vm.onSession("F1", 2, none());
        vm.select(Esquina.ROJA);
        vm.submit();
        String id = sent.get(0).id();

        vm.onMessage(new Ack(OTHER, true, null, null));
        assertEquals(TiebreakUi.Phase.SENDING, ui().phase);

        vm.onMessage(new Ack(id, true, null, null));
        assertEquals(TiebreakUi.Phase.SENT, ui().phase);
        assertTrue(ui().done());
        assertTrue(ui().canLeave());
    }

    @Test
    public void unRechazoDeLaCentralNoDejaAlJuezAtrapado() {
        vm.onSession("F1", 2, none());
        vm.select(Esquina.ROJA);
        vm.submit();
        vm.onMessage(new Ack(sent.get(0).id(), false, null, Ack.Error.FIGHT_NOT_ACTIVE));
        assertEquals(TiebreakUi.Phase.REJECTED, ui().phase);
        assertTrue(ui().canLeave());
    }

    @Test
    public void conLaEleccionSinAckEnLaBandejaMuestraEnviandoYEsperaSuAck() {
        vm.onSession("F1", 2, new TiebreakStatus(TiebreakStatus.State.SENDING, PENDING));
        assertEquals(TiebreakUi.Phase.SENDING, ui().phase);
        assertFalse(ui().canLeave());
        vm.select(Esquina.ROJA);
        vm.submit();
        assertTrue("no se elige otra vez", sent.isEmpty());

        vm.onMessage(new Ack(PENDING, true, null, null));
        assertTrue(ui().done());
    }

    @Test
    public void conLaEleccionYaConfirmadaSeCierraSinPreguntar() {
        vm.onSession("F1", 2, new TiebreakStatus(TiebreakStatus.State.SENT, null));
        assertTrue(ui().done());
    }

    @Test
    public void siLaCentralYaNoPideDesempateSeCierraSinElegir() {
        vm.onSession("F1", 2, none());
        vm.onMessage(state("F1", Boolean.FALSE));
        assertEquals(TiebreakUi.Phase.RESOLVED, ui().phase);
        assertTrue(ui().done());
    }

    @Test
    public void unStateDeOtraPeleaOConDesempatePendienteNoCierra() {
        vm.onSession("F1", 2, none());
        vm.onMessage(state("F2", Boolean.FALSE));
        vm.onMessage(state("F1", Boolean.TRUE));
        vm.onMessage(state("F1", null));
        assertEquals(TiebreakUi.Phase.CHOOSING, ui().phase);
    }

    @Test
    public void antesDeLeerLaSesionNoSeEnvia() {
        assertEquals(TiebreakUi.Phase.LOADING, ui().phase);
        vm.select(Esquina.ROJA);
        vm.submit();
        assertTrue(sent.isEmpty());
        assertFalse(ui().canLeave());
    }

    @Test
    public void laEleccionSeArmaConElTextoCanonico() {
        SubmitTiebreak built = TiebreakChoice.build("F9", 3, Esquina.ROJA, signer);
        assertNotNull(built);
        assertEquals("F9", built.fightId());
        assertEquals(Integer.valueOf(3), built.seat());
        assertEquals(Esquina.ROJA, built.winner());
        assertTrue(signer.verifies(DeviceProof.tiebreakText("F9", 3, Esquina.ROJA), built.sig()));
    }

    static State state(String fight, Boolean pending) {
        return new State(fight, 2, "Cris", "Roja", "Azul", 3, EstadoPelea.TERMINADA, 3,
                com.sigebox.core.model.EstadoRound.CERRADO, Collections.emptyList(), true, pending);
    }
}
