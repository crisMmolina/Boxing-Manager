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

import com.sigebox.core.protocol.JoinRejected;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.join.WaitingActivity;
import com.sigebox.juez.net.ConnectionState;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.JudgeConnection;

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
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * AND-048: capturas de «Esperando aprobación» v7 en claro y oscuro, a 390 × 844 dp: esperando, sin conexión,
 * rechazado y con el texto del sistema al 200 %. Solo corre con {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class WaitingV7Shot {

    private static final String DIR = System.getenv("SIGEBOX_SCREENSHOTS");
    /** La huella de la referencia (juez p.3): 7F3A C21E 09B4 D85A. */
    private static final String FINGERPRINT = "7f3ac21e09b4d85a6c1e0f9a2b3c4d5e6f708192a3b4c5d6e7f8091a2b3c4d5e";

    private Object originalConnections;
    private Object originalDeviceIds;
    private SigeboxDatabase db;

    @Before
    public void setUp() throws Exception {
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", DIR != null && !DIR.isEmpty());
        Application app = RuntimeEnvironment.getApplication();
        android.provider.Settings.Global.putFloat(app.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        JudgeConnection connection = ConnectionTestAccess.newConnection(db);
        originalConnections = ReflectionHelpers.getStaticField(WaitingActivity.class, "connections");
        originalDeviceIds = ReflectionHelpers.getStaticField(WaitingActivity.class, "deviceIds");
        ReflectionHelpers.setStaticField(WaitingActivity.class, "connections",
                (Function<Context, JudgeConnection>) c -> connection);
        ReflectionHelpers.setStaticField(WaitingActivity.class, "deviceIds",
                (Function<Context, String>) c -> FINGERPRINT);
    }

    @After
    public void tearDown() {
        RuntimeEnvironment.setFontScale(1f);
        if (db != null) {
            ReflectionHelpers.setStaticField(WaitingActivity.class, "connections", originalConnections);
            ReflectionHelpers.setStaticField(WaitingActivity.class, "deviceIds", originalDeviceIds);
            db.close();
        }
    }

    @Test
    public void esperandoClaro() throws Exception {
        capture("esperando-claro", ConnectionState.Status.WAITING_APPROVAL, null);
    }

    @Test
    @Config(qualifiers = "+night")
    public void esperandoOscuro() throws Exception {
        capture("esperando-oscuro", ConnectionState.Status.WAITING_APPROVAL, null);
    }

    @Test
    public void sinConexionClaro() throws Exception {
        capture("esperando-sin-conexion-claro", ConnectionState.Status.DISCONNECTED, null);
    }

    @Test
    @Config(qualifiers = "+night")
    public void sinConexionOscuro() throws Exception {
        capture("esperando-sin-conexion-oscuro", ConnectionState.Status.DISCONNECTED, null);
    }

    @Test
    public void rechazadoClaro() throws Exception {
        capture("esperando-rechazado-claro", ConnectionState.Status.REJECTED, JoinRejected.Reason.SEAT_TAKEN);
    }

    @Test
    @Config(qualifiers = "+night")
    public void rechazadoOscuro() throws Exception {
        capture("esperando-rechazado-oscuro", ConnectionState.Status.REJECTED, JoinRejected.Reason.SEAT_TAKEN);
    }

    @Test
    public void textoAl200PorCiento() throws Exception {
        RuntimeEnvironment.setFontScale(2f);
        capture("esperando-200-claro", ConnectionState.Status.WAITING_APPROVAL, null);
    }

    private static void capture(String name, ConnectionState.Status status, JoinRejected.Reason reason)
            throws IOException {
        Application app = RuntimeEnvironment.getApplication();
        Activity activity = Robolectric.buildActivity(WaitingActivity.class,
                new Intent(app, WaitingActivity.class)
                        .putExtra(WaitingActivity.EXTRA_SEAT, 2)
                        .putExtra(WaitingActivity.EXTRA_NAME, "Laura Méndez")
                        .putExtra(WaitingActivity.EXTRA_FIGHT, "4"))
                .setup().get();
        ReflectionHelpers.callInstanceMethod(activity, "render",
                ClassParameter.from(ConnectionState.class, new ConnectionState(status, null, null, 0, reason)));
        settle();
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

    private static void settle() {
        for (int i = 0; i < 6; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);
        }
    }
}
