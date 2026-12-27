package com.sigebox.juez.shots;

import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.sigebox.juez.R;
import com.sigebox.juez.join.ScanActivity;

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

/**
 * QA-016: capturas de las pantallas del juez que ningún otro arnés de esta carpeta monta: «Escanear QR» y el arranque,
 * en claro y oscuro, a 390 × 844 dp. Solo corre con {@code SIGEBOX_SCREENSHOTS=<carpeta>}. La lista completa de
 * pantallas y el arnés que captura cada una están en {@code docs/specs/014-correcciones-uso/pantallas.md}.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class Sondeo {

    private static final String DIR = System.getenv("SIGEBOX_SCREENSHOTS");

    @Before
    public void setUp() {
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", DIR != null && !DIR.isEmpty());
    }

    @Test
    public void escanearClaro() throws Exception {
        escanear("escanear-claro");
    }

    @Test
    @Config(qualifiers = "+night")
    public void escanearOscuro() throws Exception {
        escanear("escanear-oscuro");
    }

    @Test
    public void arranqueClaro() throws Exception {
        arranque("arranque-claro");
    }

    @Test
    @Config(qualifiers = "+night")
    public void arranqueOscuro() throws Exception {
        arranque("arranque-oscuro");
    }

    /** Con el permiso ya dado; en la máquina de pruebas no hay cámara y el visor queda vacío. */
    private static void escanear(String name) throws IOException {
        Application app = RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA);
        com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(app); // en el teléfono lo hace su ContentProvider
        Activity activity = Robolectric.buildActivity(ScanActivity.class).create().start().postCreate(null).resume()
                .visible().get();
        shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS);
        View root = activity.getWindow().getDecorView().getRootView();
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        write(name, bitmap);
        activity.finish();
    }

    /** El fondo de ventana del tema de arranque, que Android pinta antes del primer cuadro. */
    private static void arranque(String name) throws IOException {
        Application app = RuntimeEnvironment.getApplication();
        Drawable splash = ContextCompat.getDrawable(app, R.drawable.splash);
        var metrics = app.getResources().getDisplayMetrics();
        Bitmap bitmap = Bitmap.createBitmap(metrics.widthPixels, metrics.heightPixels, Bitmap.Config.ARGB_8888);
        splash.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
        splash.draw(new Canvas(bitmap));
        write(name, bitmap);
    }

    private static void write(String name, Bitmap bitmap) throws IOException {
        File dir = new File(DIR);
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
