package com.sigebox.juez.shots;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.view.View;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.State;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.score.ScoreActivity;
import com.sigebox.juez.terms.TermsStore;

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
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * AND-041: capturas del aviso sin conexión de Puntuar con «Cómo reconectar» y de la hoja «Recuperar la conexión»
 * que abre, en claro y oscuro, a 390 × 844 dp; la hoja también con el texto del sistema al 200 % y desplazada
 * hasta el final. Como el arnés de AND-026, solo corre con {@code SIGEBOX_SCREENSHOTS=<carpeta>}; deja
 * {@code aviso-*.png}, {@code hoja-*.png}, {@code hoja-fin-*.png} y {@code hoja-200-claro.png}.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class HelpShot {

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
        SessionEntity session = new SessionEntity();
        session.host = "192.168.43.1";
        session.port = 8765;
        session.fightId = "F1";
        session.seat = 2;
        session.token = "482913";
        session.judgeName = "María López";
        session.approved = true;
        db.sessionDao().save(session);
        new TermsStore(app).accept();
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
    public void avisoClaro() throws Exception {
        shot("aviso-claro", score(), null);
    }

    @Test
    @Config(qualifiers = "+night")
    public void avisoOscuro() throws Exception {
        shot("aviso-oscuro", score(), null);
    }

    @Test
    public void hojaClaro() throws Exception {
        sheet("hoja-claro", false);
    }

    @Test
    @Config(qualifiers = "+night")
    public void hojaOscuro() throws Exception {
        sheet("hoja-oscuro", false);
    }

    @Test
    public void hojaAlFinalClaro() throws Exception {
        sheet("hoja-fin-claro", true);
    }

    @Test
    @Config(qualifiers = "+night")
    public void hojaAlFinalOscuro() throws Exception {
        sheet("hoja-fin-oscuro", true);
    }

    @Test
    public void hojaConElTextoAl200PorCiento() throws Exception {
        RuntimeEnvironment.setFontScale(2f);
        sheet("hoja-200-claro", false);
    }

    /** Round 3 de 12 abierto; la conexión de prueba nunca arranca, así que Puntuar está sin conexión. */
    private Activity score() {
        Context app = ApplicationProvider.getApplicationContext();
        Activity activity = Robolectric.buildActivity(ScoreActivity.class,
                new Intent(app, ScoreActivity.class)).setup().get();
        settle();
        ConnectionTestAccess.dispatch(connection, new State("F1", 2, "María López", "Roja", "Azul", 12,
                EstadoPelea.EN_CURSO, 3, EstadoRound.ABIERTO, Collections.emptyList(), false));
        settle();
        return activity;
    }

    private void sheet(String name, boolean end) throws Exception {
        Activity activity = score();
        activity.findViewById(R.id.score_reconnect).performClick();
        settle();
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull("«Cómo reconectar» abre la hoja", dialog);
        if (end) {
            dialog.findViewById(R.id.help_scroll).scrollBy(0, 100_000);
            settle();
        }
        shot(name, activity, dialog);
        dialog.dismiss();
        activity.finish();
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

    /** La pantalla y, si hay hoja, el velo y la hoja pegada abajo, como se ven en el teléfono. */
    private static void shot(String name, Activity activity, Dialog dialog) throws IOException {
        View root = activity.getWindow().getDecorView().getRootView();
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        root.draw(canvas);
        if (dialog != null) {
            canvas.drawColor(Color.argb(82, 0, 0, 0));
            View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            canvas.save();
            canvas.translate((root.getWidth() - sheet.getWidth()) / 2f, root.getHeight() - sheet.getHeight());
            sheet.draw(canvas);
            canvas.restore();
        }
        File dir = new File(DIR);
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
