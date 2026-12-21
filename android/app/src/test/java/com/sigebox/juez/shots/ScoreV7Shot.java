package com.sigebox.juez.shots;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;

import androidx.lifecycle.MutableLiveData;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.State;
import com.sigebox.juez.R;
import com.sigebox.juez.data.OutboxEntity;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionState;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.score.ScoreActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * AND-049: capturas de Puntuar v7 a 390 × 844 dp, en claro y oscuro, con los estados de la tarea: round abierto sin
 * calificar, calificado 10–9 con el round 1 en la lista de enviados, round enviado, sin conexión y letra al 200 %.
 * Solo corre con {@code SIGEBOX_SCREENSHOTS=<carpeta>}; deja {@code puntuar-v7-<estado>-<tema>.png}.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class ScoreV7Shot {

    private static final String DIR = System.getenv("SIGEBOX_SCREENSHOTS");

    private SigeboxDatabase db;
    private JudgeConnection connection;

    @Before
    public void setUp() throws Exception {
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", DIR != null && !DIR.isEmpty());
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
        android.provider.Settings.Global.putFloat(app.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
    }

    @After
    public void tearDown() {
        RuntimeEnvironment.setFontScale(1f);
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", null);
        if (db != null) {
            db.close();
        }
    }

    private void freshSession() {
        db.clearAllTables();
        SessionEntity session = new SessionEntity();
        session.host = "192.168.43.1";
        session.port = 8765;
        session.fightId = "4";
        session.seat = 2;
        session.token = "482913";
        session.judgeName = "María López";
        session.approved = true;
        db.sessionDao().save(session);
    }

    @Test
    public void capturaPuntuarV7EnClaroYOscuro() throws Exception {
        for (String theme : new String[] {"claro", "oscuro"}) {
            RuntimeEnvironment.setQualifiers(theme.equals("oscuro") ? "+night" : "+notnight");
            RuntimeEnvironment.setFontScale(1f);
            freshSession();
            shot("puntuar-v7-abierto-" + theme, open(true));
            freshSession();
            shot("puntuar-v7-puntos-" + theme, scored(open(true)));
            freshSession();
            shot("puntuar-v7-enviado-" + theme, sent(scored(open(true))));
            freshSession();
            shot("puntuar-v7-sin-conexion-" + theme, scored(open(false)));
            RuntimeEnvironment.setFontScale(2f);
            freshSession();
            shot("puntuar-v7-letra-200-" + theme, scored(open(true)));
        }
        assertTrue(new File(DIR, "puntuar-v7-puntos-claro.png").length() > 0);
    }

    /** Round 2 de 3 abierto, el round 1 ya enviado (10–9). */
    private Activity open(boolean online) {
        Context app = ApplicationProvider.getApplicationContext();
        Activity activity = Robolectric.buildActivity(ScoreActivity.class, new Intent(app, ScoreActivity.class))
                .setup().get();
        settle();
        List<State.OwnCard> cards = Collections.singletonList(new State.OwnCard(1, 10, 9, EstadoTarjeta.ENVIADA));
        if (online) {
            MutableLiveData<ConnectionState> live = ReflectionHelpers.getField(connection, "liveState");
            live.setValue(new ConnectionState(ConnectionState.Status.CONNECTED, 2, EstadoRound.ABIERTO, 0, null));
        }
        ConnectionTestAccess.dispatch(connection, new State("4", 2, "María López", "Diego Ramírez", "Óscar Villa", 3,
                EstadoPelea.EN_CURSO, 2, EstadoRound.ABIERTO, cards, false));
        settle();
        return activity;
    }

    private Activity scored(Activity activity) {
        activity.findViewById(R.id.score_red_card).findViewById(R.id.corner_plus).performClick();
        activity.findViewById(R.id.score_blue_card).findViewById(R.id.corner_minus).performClick();
        settle();
        return activity;
    }

    private Activity sent(Activity activity) {
        activity.findViewById(R.id.score_send).performClick();
        settle();
        android.app.Dialog sheet = ShadowDialog.getLatestDialog();
        if (sheet != null) {
            sheet.findViewById(R.id.confirm_send).performClick();
            settle();
            sheet.dismiss();
        }
        for (OutboxEntity pending : db.outboxDao().unacked()) {
            ConnectionTestAccess.dispatch(connection, new Ack(pending.messageId, true, EstadoTarjeta.ENVIADA, null));
        }
        settle();
        return activity;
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

    private static void shot(String name, Activity activity) throws IOException {
        View root = activity.getWindow().getDecorView().getRootView();
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        File dir = new File(DIR);
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
