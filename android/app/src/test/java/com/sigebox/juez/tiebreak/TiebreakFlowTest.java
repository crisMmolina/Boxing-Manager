package com.sigebox.juez.tiebreak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.os.SystemClock;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.card.MaterialCardView;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitTiebreak;
import com.sigebox.core.protocol.TiebreakRequest;
import com.sigebox.juez.R;
import com.sigebox.juez.data.Clock;
import com.sigebox.juez.data.Outbox;
import com.sigebox.juez.data.OutboxEntity;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.late.LateScoreActivity;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.score.ScoreActivity;
import com.sigebox.juez.ui.CornerNames;
import com.sigebox.juez.ui.HoldToSendButton;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

/**
 * AND-042 de punta a punta: la central pide desempate, el teléfono vibra y abre la pantalla (aunque haya otra
 * encima), el juez elige manteniendo, la elección firmada va a la bandeja y la pantalla se cierra con el ACK; tras un
 * cierre forzado sin ACK, la pantalla vuelve.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class TiebreakFlowTest {

    private static final String REASON =
            "La suma de los jueces quedó empatada. Las reglas no permiten empate: elige quién gana.";

    private SigeboxDatabase db;
    private JudgeConnection connection;
    private Outbox outbox;
    private TiebreakTestSigner signer;
    private Context app;

    @Before
    public void setUp() throws Exception {
        app = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        DeviceSigner device = ReflectionHelpers.callConstructor(
                Class.forName("com.sigebox.juez.net.JudgeSessionTest$TestSigner").asSubclass(DeviceSigner.class));
        JudgeRuntime runtime = ReflectionHelpers.callConstructor(JudgeRuntime.class,
                ClassParameter.from(Context.class, app),
                ClassParameter.from(SigeboxDatabase.class, db),
                ClassParameter.from(DeviceSigner.class, device));
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", runtime);
        connection = runtime.connection();
        outbox = new Outbox(db.outboxDao(), Clock.SYSTEM);
        signer = new TiebreakTestSigner();
        TiebreakActivity.signerForTests = signer;
        SessionEntity session = new SessionEntity();
        session.host = "192.168.43.1";
        session.port = 8765;
        session.fightId = "F1";
        session.seat = 1;
        session.token = "482913";
        session.judgeName = "Cris";
        session.approved = true;
        db.sessionDao().save(session);
        new CornerNames(app).remember(ended(null));
    }

    @After
    public void tearDown() {
        TiebreakActivity.signerForTests = null;
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", null);
        db.close();
    }

    // --- Abrir la pantalla ---

    @Test
    public void tiebreakRequestAbreLaPantallaDeDesempate() {
        ActivityController<ScoreActivity> score = score();
        dispatch(ended(null));
        dispatch(new TiebreakRequest("F1", "La suma total empató"));
        assertTiebreakStarted(score.get());
    }

    @Test
    public void conElTardioEncimaTambienSeAbre() {
        ActivityController<ScoreActivity> score = score();
        dispatch(ended(null));
        // La pantalla de tardío tapa a la de puntuación: queda detenida, pero sigue escuchando (AND-040).
        score.pause().stop();
        dispatch(new TiebreakRequest("F1", "La suma total empató"));
        assertTiebreakStarted(score.get());
    }

    @Test
    public void unStateConDesempatePendienteAbreLaPantalla() {
        ActivityController<ScoreActivity> score = score();
        dispatch(ended(Boolean.TRUE));
        assertTiebreakStarted(score.get());
    }

    @Test
    public void conLaEleccionYaConfirmadaUnStateRepetidoNoLaReabre() {
        SubmitTiebreak choice = TiebreakChoice.build("F1", 1, Esquina.ROJA, signer);
        outbox.enqueue(choice);
        outbox.onAck(new Ack(choice.id(), true, null, null));
        ActivityController<ScoreActivity> score = score();
        dispatch(ended(Boolean.TRUE));
        assertNoTiebreakStarted(score.get());
    }

    @Test
    public void trasUnCierreForzadoSinAckLaPantallaVuelve() {
        outbox.enqueue(TiebreakChoice.build("F1", 1, Esquina.AZUL, signer));
        ActivityController<ScoreActivity> score = score();
        assertTiebreakStarted(score.get());
    }

    // --- La pantalla ---

    @Test
    public void alAbrirVibraYPrimeroDicePorQueSePregunta() {
        TiebreakActivity screen = tiebreak().get();
        assertTrue("el teléfono vibra", vibrated());
        TextView reason = screen.findViewById(R.id.tiebreak_reason);
        assertEquals(REASON, reason.getText().toString());
        View red = screen.findViewById(R.id.tiebreak_red);
        View parent = (View) reason.getParent();
        assertTrue("el motivo va antes de las opciones",
                ((android.view.ViewGroup) parent).indexOfChild(reason)
                        < ((android.view.ViewGroup) parent).indexOfChild(red));
        assertEquals("Gana Roja", ((TextView) red.findViewById(R.id.tiebreak_option_label)).getText().toString());
        View blue = screen.findViewById(R.id.tiebreak_blue);
        assertEquals("Gana Azul", ((TextView) blue.findViewById(R.id.tiebreak_option_label)).getText().toString());
        assertFalse("sin elegir no se puede enviar", screen.findViewById(R.id.tiebreak_send).isEnabled());
    }

    @Test
    public void sinPuntosEnLaPantalla() {
        TiebreakActivity screen = tiebreak().get();
        String all = allText(screen.findViewById(R.id.tiebreak_root));
        assertFalse("ni un número de puntos: " + all, all.matches("(?s).*\\b(10|9|8|7)\\b.*"));
    }

    @Test
    public void atrasNoSaleSinElegir() {
        TiebreakActivity screen = tiebreak().get();
        screen.getOnBackPressedDispatcher().onBackPressed();
        settle();
        assertFalse(screen.isFinishing());
    }

    @Test
    public void eligeRojaManteniendoLaEnviaFirmadaYSeCierraConElAck() throws Exception {
        TiebreakActivity screen = tiebreak().get();
        MaterialCardView red = screen.findViewById(R.id.tiebreak_red);
        red.performClick();
        settle();
        assertTrue(red.isChecked());
        HoldToSendButton send = screen.findViewById(R.id.tiebreak_send);
        assertTrue(send.isEnabled());
        assertEquals("Mantén: gana Roja", send.getText().toString());

        // Un toque corto no envía.
        touch(send, MotionEvent.ACTION_DOWN);
        shadowOf(Looper.getMainLooper()).idleFor(200, TimeUnit.MILLISECONDS);
        touch(send, MotionEvent.ACTION_UP);
        settle();
        assertTrue(choices().isEmpty());

        touch(send, MotionEvent.ACTION_DOWN);
        shadowOf(Looper.getMainLooper()).idleFor(HoldToSendButton.HOLD_MS + 50, TimeUnit.MILLISECONDS);
        settle();

        List<SubmitTiebreak> choices = choices();
        assertEquals(1, choices.size());
        SubmitTiebreak choice = choices.get(0);
        assertEquals("F1", choice.fightId());
        assertEquals("el lugar de la sesión", Integer.valueOf(1), choice.seat());
        assertEquals(Esquina.ROJA, choice.winner());
        assertTrue(signer.verifies(DeviceProof.tiebreakText("F1", 1, Esquina.ROJA), choice.sig()));
        assertEquals("Enviando tu elección…",
                ((TextView) screen.findViewById(R.id.tiebreak_message)).getText().toString());
        screen.getOnBackPressedDispatcher().onBackPressed();
        settle();
        assertFalse("sin ACK no se sale", screen.isFinishing());

        outbox.onAck(new Ack(choice.id(), true, null, null));
        dispatch(new Ack(choice.id(), true, null, null));
        assertTrue("con el ACK vuelve a la pantalla de puntuación", screen.isFinishing());
    }

    @Test
    public void conLaEleccionSinAckLaPantallaMuestraEnviandoSinVolverAPreguntar() {
        outbox.enqueue(TiebreakChoice.build("F1", 1, Esquina.AZUL, signer));
        TiebreakActivity screen = tiebreak().get();
        assertEquals("Enviando tu elección…",
                ((TextView) screen.findViewById(R.id.tiebreak_message)).getText().toString());
        assertFalse(screen.findViewById(R.id.tiebreak_send).isEnabled());
        assertFalse(screen.findViewById(R.id.tiebreak_red).isEnabled());
    }

    @Test
    public void unStateViejoRepetidoAlAbrirNoCierraLaPantalla() {
        // La conexión guarda un STATE sin desempate de antes del pedido y lo repite a cada pantalla nueva.
        dispatch(ended(Boolean.FALSE));
        TiebreakActivity screen = tiebreak().get();
        assertFalse(screen.isFinishing());
        dispatch(ended(Boolean.FALSE));
        assertTrue("un STATE nuevo sin desempate pendiente sí la cierra", screen.isFinishing());
    }

    // --- TalkBack ---

    @Test
    public void talkBackLeeElMotivoYLasDosOpciones() {
        TiebreakActivity screen = tiebreak().get();
        TextView reason = screen.findViewById(R.id.tiebreak_reason);
        assertTrue(reason.isFocusable());
        assertTrue("TalkBack no se salta el motivo", reason.isImportantForAccessibility());
        assertEquals("Desempate", screen.getTitle().toString());

        CharSequence red = screen.findViewById(R.id.tiebreak_red).getContentDescription();
        CharSequence blue = screen.findViewById(R.id.tiebreak_blue).getContentDescription();
        assertEquals("Gana Roja, Juan Pérez", String.valueOf(red));
        assertEquals("Gana Azul, Luis Gómez", String.valueOf(blue));

        AccessibilityNodeInfo node = screen.findViewById(R.id.tiebreak_send).createAccessibilityNodeInfo();
        boolean labelled = false;
        for (AccessibilityNodeInfo.AccessibilityAction action : node.getActionList()) {
            if (action.getId() == AccessibilityNodeInfo.ACTION_CLICK && action.getLabel() != null) {
                labelled = "Enviar elección".contentEquals(action.getLabel());
            }
        }
        assertTrue("la acción de TalkBack envía sin mantener y dice «Enviar elección»", labelled);
        assertTrue(screen.findViewById(R.id.tiebreak_red).createAccessibilityNodeInfo().isCheckable());
    }

    // --- Ayudas ---

    private static State ended(Boolean pending) {
        return new State("F1", 1, "Cris", "Juan Pérez", "Luis Gómez", 3, EstadoPelea.TERMINADA, 3,
                EstadoRound.CERRADO, Collections.emptyList(), true, pending);
    }

    private ActivityController<ScoreActivity> score() {
        ActivityController<ScoreActivity> score = Robolectric.buildActivity(ScoreActivity.class,
                new Intent(app, ScoreActivity.class)).setup();
        settle();
        return score;
    }

    private ActivityController<TiebreakActivity> tiebreak() {
        ActivityController<TiebreakActivity> screen = Robolectric.buildActivity(TiebreakActivity.class,
                new Intent(app, TiebreakActivity.class)).setup();
        settle();
        return screen;
    }

    private static void assertTiebreakStarted(ScoreActivity score) {
        Intent started;
        while ((started = shadowOf(score).getNextStartedActivity()) != null) {
            if (TiebreakActivity.class.getName().equals(started.getComponent().getClassName())) {
                return;
            }
        }
        throw new AssertionError("no se abrió la pantalla de desempate");
    }

    private static void assertNoTiebreakStarted(ScoreActivity score) {
        Intent started;
        while ((started = shadowOf(score).getNextStartedActivity()) != null) {
            assertFalse("se abrió la pantalla de desempate",
                    TiebreakActivity.class.getName().equals(started.getComponent().getClassName()));
        }
    }

    private List<SubmitTiebreak> choices() {
        List<SubmitTiebreak> out = new java.util.ArrayList<>();
        for (OutboxEntity entity : outbox.pending()) {
            Message message = Messages.decode(entity.payload);
            if (message instanceof SubmitTiebreak choice) {
                out.add(choice);
            }
        }
        return out;
    }

    private boolean vibrated() {
        VibratorManager manager = (VibratorManager) app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
        Vibrator vibrator = manager.getDefaultVibrator();
        return shadowOf(vibrator).getMilliseconds() > 0 || shadowOf(vibrator).isVibrating();
    }

    private static void touch(View view, int action) {
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, 10f, 10f, 0);
        view.dispatchTouchEvent(e);
        e.recycle();
    }

    private static String allText(View view) {
        StringBuilder out = new StringBuilder();
        if (view instanceof TextView text && text.getVisibility() == View.VISIBLE) {
            out.append(text.getText()).append(' ');
        }
        if (view instanceof android.view.ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                out.append(allText(group.getChildAt(i)));
            }
        }
        return out.toString();
    }

    private void dispatch(Message message) {
        ConnectionTestAccess.dispatch(connection, message);
        settle();
    }

    private static void settle() {
        for (int i = 0; i < 10; i++) {
            try {
                Thread.sleep(30);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS);
        }
    }
}
