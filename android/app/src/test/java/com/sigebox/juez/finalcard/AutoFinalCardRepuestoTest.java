package com.sigebox.juez.finalcard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.FightEnded;
import com.sigebox.core.protocol.FinalCardHash;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.RoundClosed;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitFinalCard;
import com.sigebox.core.protocol.SubmitRound;
import com.sigebox.juez.data.Outbox;
import com.sigebox.juez.data.OutboxEntity;
import com.sigebox.juez.data.SessionStore;
import com.sigebox.juez.data.SigeboxDatabase;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Un teléfono de repuesto (AND-059) no tiene en su bandeja los rounds que mandó el anterior: los toma de las tarjetas
 * propias que la central le devuelve en {@code STATE}. Lo que el juez marcó en este teléfono siempre manda.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class AutoFinalCardRepuestoTest {

    private SigeboxDatabase db;
    private Outbox outbox;
    private KeyPair keys;
    private AutoFinalCard auto;
    private SessionStore store;
    private long now = 1_000;

    @Before
    public void setUp() throws Exception {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), SigeboxDatabase.class)
                .allowMainThreadQueries()
                .build();
        outbox = new Outbox(db.outboxDao(), () -> now++);
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        keys = gen.generateKeyPair();
        store = new SessionStore(db.sessionDao());
        store.saveJoin("10.0.0.1", 8443, "F1", 2, "tok123", "María López");
        store.markApproved();
        auto = newAuto();
    }

    @After
    public void tearDown() {
        db.close();
    }

    private AutoFinalCard newAuto() {
        return new AutoFinalCard(() -> db.getOpenHelper().getReadableDatabase(), store::load, this::sign,
                outbox::enqueue, Runnable::run);
    }

    private String sign(String text) {
        try {
            Signature signature = Signature.getInstance("SHA256withECDSA");
            signature.initSign(keys.getPrivate());
            signature.update(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private SubmitRound send(int round, boolean acked) {
        SubmitRound submit = new SubmitRound("F1", 2, round, 10, 9);
        outbox.enqueue(submit);
        if (acked) {
            outbox.onAck(new Ack(submit.id(), true, EstadoTarjeta.ENVIADA, null));
        }
        return submit;
    }

    private static State.OwnCard card(int round, int red, int blue) {
        return new State.OwnCard(round, red, blue, EstadoTarjeta.ENVIADA);
    }

    private static State state(EstadoPelea fight, int current, EstadoRound round, State.OwnCard... cards) {
        return new State("F1", 2, "María López", "Roja", "Azul", 3, fight, current, round, List.of(cards), false);
    }

    /** La única tarjeta final de la bandeja, firmada sobre {@code cards}. */
    private void assertFinal(State.OwnCard... cards) {
        List<SubmitFinalCard> sent = finals();
        assertEquals("tarjetas finales en la bandeja", 1, sent.size());
        assertEquals(FinalCardHash.of("F1", 2, List.of(cards)), sent.get(0).hash());
        assertTrue("firmada con la llave del repuesto", DeviceProof.verify(
                DeviceProof.encodePublicKey(keys.getPublic()),
                DeviceProof.finalCardText("F1", 2, List.of(cards)), sent.get(0).sig()));
    }

    private List<SubmitFinalCard> finals() {
        List<SubmitFinalCard> found = new ArrayList<>();
        for (OutboxEntity row : db.outboxDao().unacked()) {
            if (SubmitFinalCard.TYPE.equals(row.type)) {
                found.add((SubmitFinalCard) Messages.decode(row.payload));
            }
        }
        return found;
    }

    @Test
    public void elRepuestoQueLlegaConLaPeleaTerminadaMandaLaTarjetaFinal() {
        auto.onMessage(state(EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO, card(1, 10, 9), card(2, 9, 10),
                card(3, 10, 8)));
        assertFinal(card(1, 10, 9), card(2, 9, 10), card(3, 10, 8));
    }

    /** Pelea real que se quedó atorada: la central había corregido el round 1 antes de cambiar el teléfono. */
    @Test
    public void elRepuestoFirmaLaTarjetaComoQuedoCorregidaEnLaCentral() {
        auto.onMessage(state(EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO,
                new State.OwnCard(1, 10, 9, EstadoTarjeta.CORREGIDA), card(2, 9, 10), card(3, 10, 9)));
        assertFinal(card(1, 10, 9), card(2, 9, 10), card(3, 10, 9));
    }

    @Test
    public void elRepuestoAMediaPeleaJuntaLosRoundsDeLaCentralConLosSuyos() {
        auto.onMessage(state(EstadoPelea.EN_CURSO, 3, EstadoRound.ABIERTO, card(1, 9, 10), card(2, 9, 10)));
        SubmitRound third = send(3, false);
        auto.onMessage(new RoundClosed("F1", 3, false, false));
        assertEquals("sin el ACK del round 3 todavía espera", 0, finals().size());

        Ack ack = new Ack(third.id(), true, EstadoTarjeta.ENVIADA, null);
        outbox.onAck(ack);
        auto.onMessage(ack);
        assertFinal(card(1, 9, 10), card(2, 9, 10), card(3, 10, 9));
    }

    @Test
    public void loQueElJuezMarcoEnEsteTelefonoMandaSobreElState() {
        send(1, true);
        send(2, true);
        send(3, true);
        auto.onMessage(state(EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO, card(1, 7, 10), card(2, 10, 9),
                card(3, 10, 9)));
        assertFinal(card(1, 10, 9), card(2, 10, 9), card(3, 10, 9));
    }

    @Test
    public void unRoundSinAckNoSeRellenaConElState() {
        send(3, false);
        auto.onMessage(state(EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO, card(1, 10, 9), card(2, 10, 9),
                card(3, 8, 10)));
        assertEquals(0, finals().size());
    }

    @Test
    public void siFaltaUnRoundEnLosDosLadosNoManda() {
        auto.onMessage(state(EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO, card(1, 10, 9), card(3, 10, 9)));
        assertEquals(0, finals().size());
    }

    @Test
    public void lasTarjetasDeUnaPeleaNoPasanALaSiguiente() {
        auto.onMessage(state(EstadoPelea.EN_CURSO, 2, EstadoRound.CERRADO, card(1, 10, 9), card(2, 10, 9),
                card(3, 10, 9)));
        store.saveJoin("10.0.0.1", 8443, "F2", 2, "tok456", "María López");
        store.markApproved();
        auto.onMessage(new State("F2", 2, "María López", "Roja", "Azul", 3, EstadoPelea.TERMINADA, 3,
                EstadoRound.CERRADO, List.of(), false));
        assertEquals(0, finals().size());
    }

    @Test
    public void lasTarjetasDeOtroLugarNoSeFirman() {
        auto.onMessage(new State("F1", 3, "María López", "Roja", "Azul", 3, EstadoPelea.TERMINADA, 3,
                EstadoRound.CERRADO, List.of(card(1, 10, 9), card(2, 10, 9), card(3, 10, 9)), false));
        assertEquals(0, finals().size());
    }

    /** El juez marcó 10-9 sin conexión, la mesa capturó otro puntaje y la central rechazó el del juez. */
    @Test
    public void unRoundRechazadoNoSeFirmaConOtroPuntaje() {
        send(1, true);
        send(2, true);
        SubmitRound third = send(3, false);
        auto.onMessage(state(EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO, card(1, 10, 9), card(2, 10, 9),
                new State.OwnCard(3, 8, 10, EstadoTarjeta.CAPTURADA)));
        Ack rejected = new Ack(third.id(), false, null, Ack.Error.ROUND_NOT_OPEN);
        outbox.onAck(rejected);
        auto.onMessage(rejected);
        assertEquals("el juez nunca marcó 8-10", 0, finals().size());
    }

    @Test
    public void unRoundRechazadoSeFirmaSiLaCentralTieneElMismoPuntaje() {
        send(1, true);
        send(2, true);
        SubmitRound third = send(3, false);
        outbox.onAck(new Ack(third.id(), false, null, Ack.Error.ROUND_NOT_OPEN));
        auto.onMessage(state(EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO, card(1, 10, 9), card(2, 10, 9),
                card(3, 10, 9)));
        assertFinal(card(1, 10, 9), card(2, 10, 9), card(3, 10, 9));
    }

    /** El mismo teléfono fue antes el juez 1 de esta pelea y ya había mandado su tarjeta final. */
    @Test
    public void loQueMandoDesdeOtroLugarNoCuentaParaEste() {
        for (int round = 1; round <= 3; round++) {
            SubmitRound other = new SubmitRound("F1", 1, round, 8, 10);
            outbox.enqueue(other);
            outbox.onAck(new Ack(other.id(), true, EstadoTarjeta.ENVIADA, null));
        }
        SubmitFinalCard previous = FinalCard.build("F1", 1,
                List.of(card(1, 8, 10), card(2, 8, 10), card(3, 8, 10)), this::sign);
        outbox.enqueue(previous);
        outbox.onAck(new Ack(previous.id(), true, null, null));

        auto.onMessage(state(EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO, card(1, 10, 9), card(2, 10, 9),
                card(3, 10, 9)));
        assertFinal(card(1, 10, 9), card(2, 10, 9), card(3, 10, 9));
    }
}
