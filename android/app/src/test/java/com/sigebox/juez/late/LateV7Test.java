package com.sigebox.juez.late;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.lifecycle.MutableLiveData;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.protocol.State;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionState;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.score.ScoreActivity;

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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * AND-051 (spec 013, docs/design/v7.md §8.1 «Round tardío», referencia juez p. 6): cabecera ámbar suave con la línea
 * ámbar de 4 dp (§5.14), la píldora «ROUND N CERRADO», CALIFICA EL ROUND N y el porqué; «Pelea N · Juez N»; una fila
 * por esquina con borde de 2 dp de su color (§5.13) y − valor +; el aviso de que la mesa no puede seguir y ENVIAR
 * ROUND TARDÍO, gris mientras falte una esquina.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class LateV7Test {

    private static final String SHOTS = System.getenv("SIGEBOX_SCREENSHOTS");

    private SigeboxDatabase db;
    private JudgeConnection connection;
    private Activity activity;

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
        android.provider.Settings.Global.putFloat(app.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
        saveSession();
    }

    @After
    public void tearDown() {
        RuntimeEnvironment.setFontScale(1f);
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", null);
        db.close();
    }

    private void saveSession() {
        db.clearAllTables();
        SessionEntity session = new SessionEntity();
        session.host = "192.168.43.1";
        session.port = 8765;
        session.fightId = "4";
        session.seat = 2;
        session.token = "482913";
        session.judgeName = "María López";
        session.approved = true;
        db.sessionDao().save(session);
    }

    /** El round 2 de 3 se cerró sin la tarjeta de este juez: la central pide el tardío. */
    private Activity open(boolean online) {
        Context app = ApplicationProvider.getApplicationContext();
        activity = Robolectric.buildActivity(LateScoreActivity.class,
                new Intent(app, LateScoreActivity.class).putExtra(ScoreActivity.EXTRA_ROUND, 2)).setup().get();
        settle();
        if (online) {
            MutableLiveData<ConnectionState> live = ReflectionHelpers.getField(connection, "liveState");
            live.setValue(new ConnectionState(ConnectionState.Status.CONNECTED, 2, EstadoRound.CERRADO, 0, null));
        }
        List<State.OwnCard> cards = Collections.singletonList(new State.OwnCard(1, 10, 9, EstadoTarjeta.ENVIADA));
        ConnectionTestAccess.dispatch(connection, new State("4", 2, "María López", "Diego Ramírez", "Óscar Villa", 3,
                EstadoPelea.EN_CURSO, 2, EstadoRound.CERRADO, cards, false));
        settle();
        return activity;
    }

    private int color(int id) {
        return ContextCompat.getColor(activity, id);
    }

    private float dp(float value) {
        return value * activity.getResources().getDisplayMetrics().density;
    }

    private String text(int id) {
        TextView view = activity.findViewById(id);
        assertNotNull("falta " + activity.getResources().getResourceEntryName(id), view);
        return view.getText().toString();
    }

    private void tap(int card, int button) {
        activity.findViewById(card).findViewById(button).performClick();
        settle();
    }

    @Test
    public void elEncabezadoAmbarDiceRoundCerradoYCalifica() {
        open(true);
        View header = activity.findViewById(R.id.late_header);
        assertNotNull("falta la cabecera del tardío", header);
        assertTrue(header.getBackground() instanceof ColorDrawable);
        assertEquals("cabecera en ámbar suave", color(R.color.v7_ambar_suave),
                ((ColorDrawable) header.getBackground()).getColor());
        View line = activity.findViewById(R.id.late_header_line);
        assertEquals("línea inferior ámbar", color(R.color.v7_ambar), ((ColorDrawable) line.getBackground()).getColor());
        assertEquals("línea de 4 dp", dp(4), line.getHeight(), 1f);

        TextView pill = activity.findViewById(R.id.late_status);
        assertEquals("Round 2 cerrado", pill.getText().toString());
        assertTrue("la píldora va en mayúsculas", pill.isAllCaps());
        assertEquals("texto de la píldora en ámbar suave sobre ámbar", color(R.color.v7_ambar_suave),
                pill.getCurrentTextColor());
        MaterialCardView pillBox = activity.findViewById(R.id.late_status_pill);
        assertEquals(color(R.color.v7_ambar), pillBox.getCardBackgroundColor().getDefaultColor());

        TextView title = activity.findViewById(R.id.late_title);
        assertEquals("Califica el round 2", title.getText().toString());
        assertTrue("el título va en mayúsculas", title.isAllCaps());
        assertEquals(color(R.color.v7_ambar), title.getCurrentTextColor());
        assertEquals("Se cerró sin tu calificación y es obligatoria. Califica ahora este round.",
                text(R.id.late_body));
        assertEquals("todo el fondo es Niebla", color(R.color.v7_fondo),
                ((ColorDrawable) activity.findViewById(R.id.late_root).getBackground()).getColor());
    }

    @Test
    public void unaFilaPorEsquinaConSuBordeYGuionSiFalta() {
        open(true);
        assertEquals("Pelea 4 · Juez 2", text(R.id.late_fight));
        MaterialCardView red = activity.findViewById(R.id.late_red_card);
        MaterialCardView blue = activity.findViewById(R.id.late_blue_card);
        assertEquals("borde de la Roja", color(R.color.v7_rojo_esquina), red.getStrokeColorStateList().getDefaultColor());
        assertEquals("borde de la Azul", color(R.color.v7_azul_esquina), blue.getStrokeColorStateList().getDefaultColor());
        assertEquals("borde de 2 dp", dp(2), red.getStrokeWidth(), 1f);
        assertEquals(color(R.color.v7_superficie), red.getCardBackgroundColor().getDefaultColor());

        assertEquals("Roja", ((TextView) red.findViewById(R.id.corner_label)).getText().toString());
        assertEquals("Azul", ((TextView) blue.findViewById(R.id.corner_label)).getText().toString());
        assertEquals("Diego Ramírez", ((TextView) red.findViewById(R.id.corner_name)).getText().toString());
        assertEquals("Óscar Villa", ((TextView) blue.findViewById(R.id.corner_name)).getText().toString());
        assertEquals(color(R.color.v7_rojo_esquina),
                ((TextView) red.findViewById(R.id.corner_label)).getCurrentTextColor());

        TextView redValue = red.findViewById(R.id.corner_value);
        TextView blueValue = blue.findViewById(R.id.corner_value);
        assertEquals("—", redValue.getText().toString());
        assertEquals("—", blueValue.getText().toString());
        tap(R.id.late_red_card, R.id.corner_plus);
        assertEquals("10", redValue.getText().toString());
        assertEquals("—", blueValue.getText().toString());
        assertEquals("la cifra va en texto", color(R.color.v7_texto), redValue.getCurrentTextColor());

        // − y + en la misma fila que la cifra: − a la izquierda, + a la derecha.
        View minus = red.findViewById(R.id.corner_minus);
        View plus = red.findViewById(R.id.corner_plus);
        assertTrue(minus.getLeft() < redValue.getLeft() && redValue.getLeft() < plus.getLeft());
        assertEquals(dp(56), plus.getHeight(), 1f);
    }

    @Test
    public void avisaQueLaMesaNoPuedeSeguir() {
        open(true);
        TextView blocks = activity.findViewById(R.id.late_blocks_table);
        assertNotNull(blocks);
        assertEquals(View.VISIBLE, blocks.getVisibility());
        assertEquals("La mesa no puede seguir la pelea hasta recibir este round.", blocks.getText().toString());
        View send = activity.findViewById(R.id.late_send);
        View blue = activity.findViewById(R.id.late_blue_card);
        assertTrue("el aviso va entre las esquinas y Enviar",
                blocks.getBottom() <= send.getTop() && blocks.getTop() >= blue.getBottom());
    }

    @Test
    public void enviarSigueDesactivadoHastaTenerLasDos() {
        open(true);
        MaterialButton send = activity.findViewById(R.id.late_send);
        assertEquals("ENVIAR ROUND TARDÍO", send.getText().toString().toUpperCase(new java.util.Locale("es")));
        assertTrue(send.isAllCaps());
        assertFalse("sin calificar no se envía", send.isEnabled());
        assertEquals("deshabilitado en gris suave", color(R.color.v7_gris_suave),
                send.getBackgroundTintList().getColorForState(send.getDrawableState(), 0));
        assertEquals(color(R.color.v7_gris), send.getCurrentTextColor());

        tap(R.id.late_red_card, R.id.corner_plus);
        assertFalse("falta la Azul", send.isEnabled());
        tap(R.id.late_blue_card, R.id.corner_plus);
        tap(R.id.late_blue_card, R.id.corner_minus);
        assertTrue("con las dos esquinas se envía", send.isEnabled());
        assertEquals("habilitado en marino", color(R.color.v7_marino),
                send.getBackgroundTintList().getColorForState(send.getDrawableState(), 0));
        assertEquals(dp(56), send.getHeight(), 1f);
        assertEquals(dp(16), send.getCornerRadius(), 1f);
    }

    /** Capturas 390 × 844 dp en claro y oscuro; solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}. */
    @Test
    public void capturaTardioV7EnClaroYOscuro() throws Exception {
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", SHOTS != null && !SHOTS.isEmpty());
        for (String theme : new String[] {"claro", "oscuro"}) {
            RuntimeEnvironment.setQualifiers(theme.equals("oscuro") ? "+night" : "+notnight");
            RuntimeEnvironment.setFontScale(1f);
            saveSession();
            shot("tardio-v7-vacio-" + theme, open(true));
            saveSession();
            open(true);
            tap(R.id.late_red_card, R.id.corner_plus);
            shot("tardio-v7-una-" + theme, activity);
            tap(R.id.late_blue_card, R.id.corner_plus);
            tap(R.id.late_blue_card, R.id.corner_minus);
            shot("tardio-v7-listo-" + theme, activity);
            RuntimeEnvironment.setFontScale(2f);
            saveSession();
            open(true);
            tap(R.id.late_red_card, R.id.corner_plus);
            shot("tardio-v7-letra-200-" + theme, activity);
        }
        assertTrue(new File(SHOTS, "tardio-v7-vacio-claro.png").length() > 0);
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

    private static void shot(String name, Activity activity) throws IOException {
        View root = activity.getWindow().getDecorView().getRootView();
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        File dir = new File(SHOTS);
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
