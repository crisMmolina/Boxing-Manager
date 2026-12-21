package com.sigebox.juez.shots;

import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;

import androidx.room.Room;

import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitRound;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.wait.NextFightActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * AND-053: capturas de «Espera la siguiente pelea» v7 en claro y oscuro, a 390 × 844 dp: tarjetas entregadas,
 * tarjetas enviándose, «Terminó tu división», «El evento terminó» y el texto del sistema al 200 %. Los datos son los
 * de la referencia (juez p.8). Solo corre con {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class NextFightV7Shot {

    private static final String DIR = System.getenv("SIGEBOX_SCREENSHOTS");

    private Object originalConnections;
    private SigeboxDatabase db;
    private JudgeConnection connection;

    @Before
    public void setUp() throws Exception {
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", DIR != null && !DIR.isEmpty());
        Application app = RuntimeEnvironment.getApplication();
        android.provider.Settings.Global.putFloat(app.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        connection = ConnectionTestAccess.newConnection(db);
        originalConnections = ReflectionHelpers.getStaticField(NextFightActivity.class, "connections");
        ReflectionHelpers.setStaticField(NextFightActivity.class, "connections",
                (Function<Context, JudgeConnection>) c -> connection);
    }

    @After
    public void tearDown() {
        RuntimeEnvironment.setFontScale(1f);
        if (db != null) {
            ReflectionHelpers.setStaticField(NextFightActivity.class, "connections", originalConnections);
            db.close();
        }
    }

    @Test
    public void entregadasClaro() throws Exception {
        waiting("siguiente-entregadas-claro", false);
    }

    @Test
    @Config(qualifiers = "+night")
    public void entregadasOscuro() throws Exception {
        waiting("siguiente-entregadas-oscuro", false);
    }

    @Test
    public void enviandoClaro() throws Exception {
        waiting("siguiente-enviando-claro", true);
    }

    @Test
    @Config(qualifiers = "+night")
    public void enviandoOscuro() throws Exception {
        waiting("siguiente-enviando-oscuro", true);
    }

    @Test
    public void textoAl200PorCiento() throws Exception {
        RuntimeEnvironment.setFontScale(2f);
        waiting("siguiente-200-claro", false);
    }

    @Test
    public void finDivisionClaro() throws Exception {
        capture("fin-division-claro", division());
    }

    @Test
    @Config(qualifiers = "+night")
    public void finDivisionOscuro() throws Exception {
        capture("fin-division-oscuro", division());
    }

    @Test
    public void finEventoClaro() throws Exception {
        capture("fin-evento-claro", eventEnded());
    }

    @Test
    @Config(qualifiers = "+night")
    public void finEventoOscuro() throws Exception {
        capture("fin-evento-oscuro", eventEnded());
    }

    private void waiting(String name, boolean sending) throws Exception {
        ConnectionTestAccess.dispatch(connection, new State("4", 2, "Laura Méndez", "María López", "Ana Ruiz", 3,
                EstadoPelea.CERRADA, 3, EstadoRound.CERRADO, List.of(), true));
        if (sending) {
            connection.submit(new SubmitRound("4", 2, 3, 10, 9));
            for (int i = 0; i < 200 && connection.current().pendingAcks == 0; i++) {
                Thread.sleep(10);
            }
        }
        Application app = RuntimeEnvironment.getApplication();
        Activity activity = Robolectric.buildActivity(NextFightActivity.class,
                new Intent(app, NextFightActivity.class).putExtra(NextFightActivity.EXTRA_JUDGE_NAME, "Laura Méndez"))
                .setup().get();
        ConnectionTestAccess.dispatch(connection, new NextFight("4", "5", null, "Andrea Soto", "Karla Ruiz", 3, "Club Tlalpan",
                "Coyoacán"));
        save(name, activity);
    }

    private static Intent division() {
        return new Intent(RuntimeEnvironment.getApplication(), NextFightActivity.class)
                .putExtra(NextFightActivity.EXTRA_DIVISION, "Peso mosca · Juvenil")
                .putExtra(NextFightActivity.EXTRA_JUDGE_NAME, "Laura Méndez")
                .putExtra(NextFightActivity.EXTRA_HOST, "192.168.43.1");
    }

    private static Intent eventEnded() {
        return new Intent(RuntimeEnvironment.getApplication(), NextFightActivity.class)
                .putExtra(NextFightActivity.EXTRA_EVENT_ENDED, true)
                .putExtra(NextFightActivity.EXTRA_JUDGE_NAME, "Laura Méndez");
    }

    private static void capture(String name, Intent intent) throws IOException {
        save(name, Robolectric.buildActivity(NextFightActivity.class, intent).setup().get());
    }

    private static void save(String name, Activity activity) throws IOException {
        for (int i = 0; i < 6; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);
        }
        View root = activity.getWindow().getDecorView().getRootView();
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        File dir = new File(DIR);
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        activity.finish();
    }
}
