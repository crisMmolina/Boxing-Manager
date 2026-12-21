package com.sigebox.juez.shots;

import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.tiebreak.TiebreakActivity;
import com.sigebox.juez.ui.CornerNames;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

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

/**
 * AND-052: capturas del desempate v7 (v7.md §8.1 p.7) a 390 × 844 dp: sin elegir, Roja elegida, Azul elegida y
 * manteniendo (barra roja a la mitad), en claro y oscuro, y texto al 200 %. Solo corre con
 * {@code SIGEBOX_SCREENSHOTS=<carpeta>}; deja {@code desempate-v7-*.png}.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class TiebreakV7Shot {

    private static final String DIR = System.getenv("SIGEBOX_SCREENSHOTS");

    private SigeboxDatabase db;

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
        SessionEntity session = new SessionEntity();
        session.host = "192.168.43.1";
        session.port = 8765;
        session.fightId = "4";
        session.seat = 2;
        session.token = "482913";
        session.judgeName = "María López";
        session.approved = true;
        db.sessionDao().save(session);
        new CornerNames(app).remember(new com.sigebox.core.protocol.State("4", 2, "María López",
                "Diego Ramírez", "Óscar Villa", 3, EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO,
                Collections.emptyList(), true, Boolean.TRUE));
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

    // Cada tema en su propia prueba: cambiar de tema a mitad de una prueba deja colores en caché en Robolectric.
    @Test
    public void sinElegirClaro() throws Exception {
        capture("desempate-v7-sin-elegir-claro", 0, false);
    }

    @Test
    public void rojaElegidaClaro() throws Exception {
        capture("desempate-v7-roja-claro", R.id.tiebreak_red, false);
    }

    @Test
    public void azulElegidaClaro() throws Exception {
        capture("desempate-v7-azul-claro", R.id.tiebreak_blue, false);
    }

    @Test
    public void manteniendoClaro() throws Exception {
        capture("desempate-v7-manteniendo-claro", R.id.tiebreak_red, true);
    }

    @Test
    @Config(qualifiers = "+night")
    public void sinElegirOscuro() throws Exception {
        capture("desempate-v7-sin-elegir-oscuro", 0, false);
    }

    @Test
    @Config(qualifiers = "+night")
    public void rojaElegidaOscuro() throws Exception {
        capture("desempate-v7-roja-oscuro", R.id.tiebreak_red, false);
    }

    @Test
    @Config(qualifiers = "+night")
    public void azulElegidaOscuro() throws Exception {
        capture("desempate-v7-azul-oscuro", R.id.tiebreak_blue, false);
    }

    @Test
    @Config(qualifiers = "+night")
    public void manteniendoOscuro() throws Exception {
        capture("desempate-v7-manteniendo-oscuro", R.id.tiebreak_red, true);
    }

    @Test
    public void texto200() throws Exception {
        RuntimeEnvironment.setFontScale(2f);
        capture("desempate-v7-200", R.id.tiebreak_red, false);
    }

    private void capture(String name, int pick, boolean holding) throws Exception {
        Activity activity = Robolectric.buildActivity(TiebreakActivity.class,
                new Intent(ApplicationProvider.getApplicationContext(), TiebreakActivity.class)).setup().get();
        settle();
        if (pick != 0) {
            activity.findViewById(pick).performClick();
            settle();
        }
        if (holding) {
            android.provider.Settings.Global.putFloat(activity.getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            View send = activity.findViewById(R.id.tiebreak_send);
            long now = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent down = android.view.MotionEvent.obtain(now, now,
                    android.view.MotionEvent.ACTION_DOWN, 10f, 10f, 0);
            send.dispatchTouchEvent(down);
            down.recycle();
            shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS);
        }
        shot(name, activity);
        activity.finish();
    }

    private static void settle() throws InterruptedException {
        for (int i = 0; i < 10; i++) {
            Thread.sleep(30);
            shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS);
        }
    }

    /** La pantalla completa, con todo el contenido del ScrollView aunque no quepa (texto al 200 %). */
    private static void shot(String name, Activity activity) throws IOException {
        View root = activity.getWindow().getDecorView().getRootView();
        View content = activity.findViewById(R.id.tiebreak_root);
        View inner = ((android.view.ViewGroup) content).getChildAt(0);
        int extra = Math.max(0, inner.getHeight() - content.getHeight());
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight() + extra, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        if (extra == 0) {
            root.draw(canvas);
        } else {
            canvas.drawColor(activity.getColor(R.color.v7_fondo));
            canvas.translate(0, content.getTop());
            inner.draw(canvas);
        }
        File dir = new File(DIR);
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
