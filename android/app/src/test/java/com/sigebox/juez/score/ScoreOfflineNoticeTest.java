package com.sigebox.juez.score;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.lifecycle.MutableLiveData;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.button.MaterialButton;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.State;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionState;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeRuntime;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

/**
 * AND-041 (DESIGN.md §5.8 y §5.10): sin conexión, Puntuar muestra una franja con el anillo, el aviso y el botón
 * «Cómo reconectar» de 48 dp, que abre la hoja de ayuda. Los demás mensajes siguen centrados y sin botón.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class ScoreOfflineNoticeTest {

    private SigeboxDatabase db;
    private JudgeConnection connection;
    private ScoreActivity activity;

    @Before
    public void setUp() throws Exception {
        Context app = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        DeviceSigner signer = ReflectionHelpers.callConstructor(
                Class.forName("com.sigebox.juez.net.JudgeSessionTest$TestSigner").asSubclass(DeviceSigner.class));
        JudgeRuntime runtime = ReflectionHelpers.callConstructor(JudgeRuntime.class,
                ClassParameter.from(Context.class, app),
                ClassParameter.from(SigeboxDatabase.class, db),
                ClassParameter.from(DeviceSigner.class, signer));
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", runtime);
        connection = runtime.connection();
        SessionEntity session = new SessionEntity();
        session.host = "192.168.43.1";
        session.port = 8765;
        session.fightId = "F1";
        session.seat = 2;
        session.token = "482913";
        session.judgeName = "María López";
        session.approved = true;
        db.sessionDao().save(session);
        activity = Robolectric.buildActivity(ScoreActivity.class,
                new Intent(app, ScoreActivity.class)).setup().get();
        settle();
        // Round 3 abierto; la conexión de prueba nunca arranca, así que la pantalla está sin conexión.
        ConnectionTestAccess.dispatch(connection, new State("F1", 2, "María López", "Roja", "Azul", 12,
                EstadoPelea.EN_CURSO, 3, EstadoRound.ABIERTO, Collections.emptyList(), false));
        settle();
    }

    @After
    public void tearDown() {
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", null);
        db.close();
    }

    private int px(int dp) {
        return Math.round(dp * activity.getResources().getDisplayMetrics().density);
    }

    @Test
    public void elAvisoSinConexionLlevaElBotonComoReconectarDe48dp() {
        TextView message = activity.findViewById(R.id.score_message);
        assertEquals(View.VISIBLE, message.getVisibility());
        assertEquals(activity.getString(R.string.score_offline), message.getText().toString());

        View button = activity.findViewById(R.id.score_reconnect);
        assertNotNull("botón «Cómo reconectar» en el aviso", button);
        assertTrue(button instanceof MaterialButton);
        MaterialButton reconnect = (MaterialButton) button;
        assertEquals(View.VISIBLE, reconnect.getVisibility());
        assertEquals("Cómo reconectar", reconnect.getText().toString());
        assertNotNull("ícono de ayuda a la izquierda", reconnect.getIcon());
        assertEquals(MaterialButton.ICON_GRAVITY_TEXT_START, reconnect.getIconGravity());
        assertEquals("ícono de 20 dp", px(20), reconnect.getIconSize());
        assertTrue("zona táctil de 48 dp o más: " + reconnect.getHeight(), reconnect.getHeight() >= px(48));
        assertTrue("no pasa del ancho del aviso", reconnect.getWidth() < message.getRootView().getWidth());
        assertEquals("una sola línea, nunca partido", 1, reconnect.getLineCount());

        View notice = activity.findViewById(R.id.score_notice);
        assertNotNull("franja del aviso", notice);
        assertNotNull("la franja se pinta sobre arena_2", notice.getBackground());
        assertEquals("anillo de sin conexión", View.VISIBLE,
                activity.findViewById(R.id.score_offline_dot).getVisibility());
        assertEquals(ContextCompat.getColor(activity, R.color.on_arena), message.getCurrentTextColor());
        assertTrue("el botón va debajo del texto", top(reconnect, notice) >= top(message, notice) + message.getHeight());
    }

    @Test
    public void elBotonComoReconectarAbreLaHoja() {
        View reconnect = activity.findViewById(R.id.score_reconnect);
        assertNotNull("botón «Cómo reconectar» en el aviso", reconnect);
        reconnect.performClick();
        settle();

        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull("abre la hoja de ayuda", dialog);
        assertTrue(dialog.isShowing());
        assertEquals(activity.getString(R.string.help_title),
                ((TextView) dialog.findViewById(R.id.help_title)).getText().toString());
        assertEquals(activity.getString(R.string.help_state, activity.getString(R.string.status_disconnected)),
                ((TextView) dialog.findViewById(R.id.help_state)).getText().toString());
    }

    @Test
    public void conConexionLosDemasMensajesVanCentradosYSinBoton() {
        MutableLiveData<ConnectionState> live = ReflectionHelpers.getField(connection, "liveState");
        live.setValue(new ConnectionState(ConnectionState.Status.CONNECTED, 3, EstadoRound.CERRADO, 0, null));
        ConnectionTestAccess.dispatch(connection, new State("F1", 2, "María López", "Roja", "Azul", 12,
                EstadoPelea.EN_CURSO, 3, EstadoRound.CERRADO, Collections.emptyList(), false));
        settle();

        TextView message = activity.findViewById(R.id.score_message);
        assertEquals(View.VISIBLE, message.getVisibility());
        assertEquals(activity.getString(R.string.score_waiting_open, 3), message.getText().toString());
        assertEquals(Gravity.CENTER_HORIZONTAL, message.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK);
        assertEquals(ContextCompat.getColor(activity, R.color.on_arena_2), message.getCurrentTextColor());
        View reconnect = activity.findViewById(R.id.score_reconnect);
        assertNotNull(reconnect);
        assertEquals(View.GONE, reconnect.getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.score_offline_dot).getVisibility());
        assertEquals("sin franja", null, activity.findViewById(R.id.score_notice).getBackground());
    }

    private static int top(View view, View ancestor) {
        int y = 0;
        View v = view;
        while (v != ancestor && v != null) {
            y += v.getTop();
            v = (View) v.getParent();
        }
        return y;
    }

    private static void settle() {
        for (int i = 0; i < 10; i++) {
            try {
                Thread.sleep(30);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS);
        }
    }
}
