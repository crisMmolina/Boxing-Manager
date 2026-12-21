package com.sigebox.juez.shots;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.view.View;
import android.widget.CheckBox;

import com.sigebox.juez.R;
import com.sigebox.juez.terms.TermsActivity;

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

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * AND-046: capturas de «Antes de empezar» v7 en claro y oscuro, a 390 × 844 dp: sin marcar, marcada, con los términos
 * completos abiertos y con el texto del sistema al 200 %. Solo corre con {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class TermsV7Shot {

    private static final String DIR = System.getenv("SIGEBOX_SCREENSHOTS");

    @Before
    public void setUp() {
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", DIR != null && !DIR.isEmpty());
        android.provider.Settings.Global.putFloat(RuntimeEnvironment.getApplication().getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
    }

    @After
    public void tearDown() {
        RuntimeEnvironment.setFontScale(1f);
    }

    @Test
    public void terminosClaro() throws Exception {
        capture("terminos-claro", false, false);
    }

    @Test
    @Config(qualifiers = "+night")
    public void terminosOscuro() throws Exception {
        capture("terminos-oscuro", false, false);
    }

    @Test
    public void marcadaClaro() throws Exception {
        capture("terminos-marcada-claro", true, false);
    }

    @Test
    @Config(qualifiers = "+night")
    public void marcadaOscuro() throws Exception {
        capture("terminos-marcada-oscuro", true, false);
    }

    @Test
    public void completosClaro() throws Exception {
        capture("terminos-completos-claro", false, true);
    }

    @Test
    @Config(qualifiers = "+night")
    public void completosOscuro() throws Exception {
        capture("terminos-completos-oscuro", false, true);
    }

    @Test
    public void textoAl200PorCiento() throws Exception {
        RuntimeEnvironment.setFontScale(2f);
        capture("terminos-200-claro", false, false);
    }

    private static void capture(String name, boolean checked, boolean full) throws IOException {
        Activity activity = Robolectric.buildActivity(TermsActivity.class).setup().get();
        settle();
        if (checked) {
            ((CheckBox) activity.findViewById(R.id.terms_check)).setChecked(true);
            settle();
        }
        Dialog dialog = null;
        if (full) {
            activity.findViewById(R.id.terms_full_link).performClick();
            settle();
            dialog = ShadowDialog.getLatestDialog();
            assertNotNull(dialog);
        }
        View root = activity.getWindow().getDecorView().getRootView();
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        root.draw(canvas);
        if (dialog != null) {
            canvas.drawColor(Color.argb(82, 0, 0, 0));
            View window = dialog.getWindow().getDecorView();
            canvas.save();
            canvas.translate((root.getWidth() - window.getWidth()) / 2f, (root.getHeight() - window.getHeight()) / 2f);
            window.draw(canvas);
            canvas.restore();
        }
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
