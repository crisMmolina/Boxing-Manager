package com.sigebox.juez.shots;

import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;

import androidx.room.Room;

import com.sigebox.core.protocol.CodeUnknown;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.join.JoinActivity;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.JudgeConnection;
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
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * AND-047: capturas de Unirme v7 en claro y oscuro, a 390 × 844 dp: vacía, escribiendo el código (como la referencia
 * juez p.2), código completo, código no válido y con el texto del sistema al 200 %. Solo corre con
 * {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class JoinV7Shot {

    private static final String DIR = System.getenv("SIGEBOX_SCREENSHOTS");

    private Object originalConnections;
    private SigeboxDatabase db;
    private JudgeConnection connection;

    @Before
    public void setUp() throws Exception {
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", DIR != null && !DIR.isEmpty());
        Application app = RuntimeEnvironment.getApplication();
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        connection = ConnectionTestAccess.newConnection(db);
        originalConnections = ReflectionHelpers.getStaticField(JoinActivity.class, "connections");
        ReflectionHelpers.setStaticField(JoinActivity.class, "connections",
                (Function<Context, JudgeConnection>) c -> connection);
        new TermsStore(app).accept();
    }

    @After
    public void tearDown() {
        RuntimeEnvironment.setFontScale(1f);
        if (db != null) {
            ReflectionHelpers.setStaticField(JoinActivity.class, "connections", originalConnections);
            connection.stop();
            db.close();
        }
    }

    private enum Estado { VACIA, ESCRIBIENDO, COMPLETO, NO_VALIDO }

    @Test
    public void vaciaClaro() throws Exception {
        capture("unirme-vacia-claro", Estado.VACIA);
    }

    @Test
    @Config(qualifiers = "+night")
    public void vaciaOscuro() throws Exception {
        capture("unirme-vacia-oscuro", Estado.VACIA);
    }

    @Test
    public void escribiendoClaro() throws Exception {
        capture("unirme-escribiendo-claro", Estado.ESCRIBIENDO);
    }

    @Test
    @Config(qualifiers = "+night")
    public void escribiendoOscuro() throws Exception {
        capture("unirme-escribiendo-oscuro", Estado.ESCRIBIENDO);
    }

    @Test
    public void completoClaro() throws Exception {
        capture("unirme-completo-claro", Estado.COMPLETO);
    }

    @Test
    @Config(qualifiers = "+night")
    public void completoOscuro() throws Exception {
        capture("unirme-completo-oscuro", Estado.COMPLETO);
    }

    @Test
    public void noValidoClaro() throws Exception {
        capture("unirme-no-valido-claro", Estado.NO_VALIDO);
    }

    @Test
    @Config(qualifiers = "+night")
    public void noValidoOscuro() throws Exception {
        capture("unirme-no-valido-oscuro", Estado.NO_VALIDO);
    }

    @Test
    public void textoAl200PorCiento() throws Exception {
        RuntimeEnvironment.setFontScale(2f);
        capture("unirme-200-claro", Estado.ESCRIBIENDO);
    }

    private void capture(String name, Estado estado) throws IOException {
        JoinActivity activity = Robolectric.buildActivity(JoinActivity.class).setup().get();
        EditText code = activity.findViewById(R.id.join_code);
        if (estado != Estado.VACIA) {
            ((EditText) activity.findViewById(R.id.join_name)).setText("Laura Méndez");
            code.requestFocus();
            InputConnection keyboard = code.onCreateInputConnection(new EditorInfo());
            for (char c : "481".toCharArray()) {
                keyboard.commitText(String.valueOf(c), 1);
            }
        }
        if (estado == Estado.COMPLETO || estado == Estado.NO_VALIDO) {
            ((EditText) activity.findViewById(R.id.join_host)).setText("192.168.43.1");
            code.requestFocus();
            code.append("592");
            settle();
        }
        if (estado == Estado.NO_VALIDO) {
            ConnectionTestAccess.dispatch(connection, new CodeUnknown("481592"));
        }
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
