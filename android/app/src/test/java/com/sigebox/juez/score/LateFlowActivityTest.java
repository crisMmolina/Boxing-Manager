package com.sigebox.juez.score;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.FightEnded;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.RoundClosed;
import com.sigebox.core.protocol.RoundOpened;
import com.sigebox.core.protocol.State;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeRuntime;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

/**
 * AND-040, reproducido a mano el 2026-11-30: con la pantalla de tardío del round 1 encima, la central cierra el
 * round 2 (el último). Al volver, la pantalla de puntuación debe abrir el tardío del round 2.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class LateFlowActivityTest {

    private SigeboxDatabase db;
    private JudgeConnection connection;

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
        session.seat = 1;
        session.token = "482913";
        session.judgeName = "Cris";
        session.approved = true;
        db.sessionDao().save(session);
    }

    @After
    public void tearDown() {
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", null);
        db.close();
    }

    @Test
    public void conElTardioDelRound1EncimaElCierreDelUltimoRoundTambienSePide() {
        ActivityController<ScoreActivity> score = Robolectric.buildActivity(ScoreActivity.class,
                new Intent(ApplicationProvider.getApplicationContext(), ScoreActivity.class)).setup();
        settle();
        dispatch(new State("F1", 1, "Cris", "Roja", "Azul", 2, EstadoPelea.EN_CURSO, 1, EstadoRound.ABIERTO,
                Collections.emptyList(), false));

        dispatch(new RoundClosed("F1", 1, true, true));
        assertEquals(1, lateRound(shadowOf(score.get()).getNextStartedActivity()));

        // La pantalla de tardío del round 1 tapa a la de puntuación mientras la central sigue.
        score.pause().stop();
        dispatch(new RoundOpened("F1", 2));
        dispatch(new RoundClosed("F1", 2, true, true));
        dispatch(new FightEnded("F1", null));

        // El juez envía el tardío del round 1 y vuelve.
        score.start().resume();
        settle();
        assertEquals(2, lateRound(shadowOf(score.get()).getNextStartedActivity()));
    }

    private static int lateRound(Intent started) {
        assertNotNull("no se abrió la pantalla de tardío", started);
        assertEquals(ScoreActivity.LATE_ACTIVITY, started.getComponent().getClassName());
        return started.getIntExtra(ScoreActivity.EXTRA_ROUND, 0);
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
            shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS);
        }
    }
}
