package com.sigebox.juez.shots;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;

import com.sigebox.juez.join.JoinActivity;
import com.sigebox.juez.terms.TermsStore;
import com.sigebox.juez.wait.NextFightActivity;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * AND-043: «Terminó tu división» y Unirse con Nombre e IP ya escritos, en claro, oscuro y con el texto al 200 %, a
 * 390 × 844 dp. Solo corre con {@code SIGEBOX_SCREENSHOTS=<carpeta>}; deja {@code fin-division-*.png} y
 * {@code unirse-division-*.png}.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class DivisionShot {

    private static final String DIR = System.getenv("SIGEBOX_SCREENSHOTS");

    @Before
    public void setUp() {
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", DIR != null && !DIR.isEmpty());
        Context app = ApplicationProvider.getApplicationContext();
        new TermsStore(app).accept();
        android.provider.Settings.Global.putFloat(app.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
    }

    // Cada tema en su propia prueba: cambiar de tema a mitad de una prueba deja colores en caché en Robolectric.
    @Test
    public void claro() throws Exception {
        capture("claro");
    }

    @Test
    @Config(qualifiers = "+night")
    public void oscuro() throws Exception {
        capture("oscuro");
    }

    @Test
    public void texto200() throws Exception {
        RuntimeEnvironment.setFontScale(2f);
        capture("claro-200");
    }

    private void capture(String suffix) throws Exception {
        Context app = ApplicationProvider.getApplicationContext();
        shot("fin-division-" + suffix, open(NextFightActivity.class, new Intent(app, NextFightActivity.class)
                .putExtra(NextFightActivity.EXTRA_DIVISION, "Peso mosca · Juvenil")
                .putExtra(NextFightActivity.EXTRA_JUDGE_NAME, "María López")
                .putExtra(NextFightActivity.EXTRA_HOST, "192.168.43.1")));
        shot("unirse-division-" + suffix, open(JoinActivity.class, new Intent(app, JoinActivity.class)
                .putExtra(JoinActivity.EXTRA_JUDGE_NAME, "María López")
                .putExtra(JoinActivity.EXTRA_HOST, "192.168.43.1")));
    }

    private static <T extends Activity> Activity open(Class<T> type, Intent intent) {
        Activity activity = Robolectric.buildActivity(type, intent).setup().get();
        for (int i = 0; i < 10; i++) {
            try {
                Thread.sleep(30);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS);
        }
        return activity;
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
