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
 * AND-042: capturas de la pantalla de desempate a 390 × 844 dp, en claro, oscuro y texto al 200 %. Como el arnés de
 * AND-026, solo corre con {@code SIGEBOX_SCREENSHOTS=<carpeta>}; deja {@code desempate-*.png}.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class TiebreakShot {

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
        session.fightId = "F1";
        session.seat = 2;
        session.token = "482913";
        session.judgeName = "María López";
        session.approved = true;
        db.sessionDao().save(session);
        new CornerNames(app).remember(new com.sigebox.core.protocol.State("F1", 2, "María López",
                "Juan Pérez Hernández", "Luis Gómez", 3, EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO,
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
        capture("desempate-sin-elegir-claro", false);
    }

    @Test
    public void rojaElegidaClaro() throws Exception {
        capture("desempate-roja-claro", true);
    }

    @Test
    @Config(qualifiers = "+night")
    public void sinElegirOscuro() throws Exception {
        capture("desempate-sin-elegir-oscuro", false);
    }

    @Test
    @Config(qualifiers = "+night")
    public void rojaElegidaOscuro() throws Exception {
        capture("desempate-roja-oscuro", true);
    }

    @Test
    public void texto200() throws Exception {
        RuntimeEnvironment.setFontScale(2f);
        capture("desempate-200", true);
    }

    private void capture(String name, boolean pickRed) throws Exception {
        Activity activity = Robolectric.buildActivity(TiebreakActivity.class,
                new Intent(ApplicationProvider.getApplicationContext(), TiebreakActivity.class)).setup().get();
        settle();
        if (pickRed) {
            activity.findViewById(R.id.tiebreak_red).performClick();
            settle();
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
            canvas.drawColor(activity.getColor(R.color.arena));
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
