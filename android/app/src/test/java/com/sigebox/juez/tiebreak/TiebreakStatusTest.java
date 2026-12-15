package com.sigebox.juez.tiebreak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.sigebox.core.model.Esquina;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.SubmitRound;
import com.sigebox.core.protocol.SubmitTiebreak;
import com.sigebox.juez.data.Clock;
import com.sigebox.juez.data.Outbox;
import com.sigebox.juez.data.SigeboxDatabase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** AND-042: la elección guardada en la bandeja de salida sobrevive a un cierre forzado y dice si falta su ACK. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class TiebreakStatusTest {

    private SigeboxDatabase db;
    private Outbox outbox;
    private final TiebreakTestSigner signer = new TiebreakTestSigner();

    @Before
    public void setUp() {
        Context app = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        outbox = new Outbox(db.outboxDao(), Clock.SYSTEM);
    }

    @After
    public void tearDown() {
        db.close();
    }

    private TiebreakStatus load(String fight) {
        return TiebreakStatus.load(db.getOpenHelper().getReadableDatabase(), fight);
    }

    @Test
    public void sinEleccionEnLaBandejaNoSeHaEnviado() {
        outbox.enqueue(new SubmitRound("F1", 2, 3, 10, 9));
        TiebreakStatus status = load("F1");
        assertEquals(TiebreakStatus.State.NOT_SENT, status.state);
        assertTrue("sin elegir, la pantalla hace falta", status.needsScreen());
    }

    @Test
    public void conLaEleccionSinAckSigueEnviandoseYLaPantallaVuelve() {
        SubmitTiebreak choice = TiebreakChoice.build("F1", 2, Esquina.ROJA, signer);
        outbox.enqueue(choice);
        TiebreakStatus status = load("F1");
        assertEquals(TiebreakStatus.State.SENDING, status.state);
        assertEquals(choice.id(), status.messageId);
        assertTrue(status.needsScreen());
    }

    @Test
    public void conElAckYaNoHaceFaltaLaPantalla() {
        SubmitTiebreak choice = TiebreakChoice.build("F1", 2, Esquina.AZUL, signer);
        outbox.enqueue(choice);
        outbox.onAck(new Ack(choice.id(), true, null, null));
        TiebreakStatus status = load("F1");
        assertEquals(TiebreakStatus.State.SENT, status.state);
        assertFalse(status.needsScreen());
    }

    @Test
    public void unRechazoTampocoVuelveAPreguntar() {
        SubmitTiebreak choice = TiebreakChoice.build("F1", 2, Esquina.AZUL, signer);
        outbox.enqueue(choice);
        outbox.onAck(new Ack(choice.id(), false, null, Ack.Error.FIGHT_NOT_ACTIVE));
        assertEquals(TiebreakStatus.State.REJECTED, load("F1").state);
        assertFalse(load("F1").needsScreen());
    }

    @Test
    public void laEleccionDeOtraPeleaNoCuenta() {
        outbox.enqueue(TiebreakChoice.build("F0", 2, Esquina.ROJA, signer));
        assertEquals(TiebreakStatus.State.NOT_SENT, load("F1").state);
    }
}
