package com.sigebox.juez.shots;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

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
import com.sigebox.juez.join.JoinActivity;
import com.sigebox.juez.join.WaitingActivity;
import com.sigebox.juez.late.LateScoreActivity;
import com.sigebox.juez.net.ConnectionState;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.score.ScoreActivity;
import com.sigebox.juez.terms.TermsActivity;
import com.sigebox.juez.terms.TermsStore;
import com.sigebox.juez.tiebreak.TiebreakActivity;
import com.sigebox.juez.ui.CornerNames;
import com.sigebox.juez.ui.ConfirmSheet;
import com.sigebox.juez.wait.NextFightActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * QA-015: recorrido v7 del juez. Con {@code SIGEBOX_SCREENSHOTS=<carpeta>} guarda una captura por pantalla de
 * {@code referencias/box-juez-telefono.pdf} (8 páginas) en claro y oscuro, a 390 × 844 dp, más la marca de la
 * cabecera. Sin la variable, el recorrido se salta sin fallar. Datos inventados.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class V7Recorrido {

    static final String VARIABLE = "SIGEBOX_SCREENSHOTS";

    /** Carpeta que usa la variable cuando no está puesta: el recorrido no debe escribir nada en ella. */
    static final File SIN_VARIABLE = new File("../../.uak-shots/QA-015");

    /** Una captura por página de referencia, en claro y oscuro, más la marca de la cabecera. */
    static final List<String> ESPERADAS = Stream.of(
                    "juez-p1-antes-de-empezar", "juez-p2-unirme", "juez-p3-esperando", "juez-p4-puntuar",
                    "juez-p5-tu-tarjeta", "juez-p6-round-tardio", "juez-p7-desempate",
                    "juez-p8-espera-siguiente-pelea", "marca-cabecera")
            .flatMap(base -> Stream.of(base + "-claro.png", base + "-oscuro.png"))
            .collect(Collectors.toList());

    /** La huella de la referencia (juez p.3): 7F3A C21E 09B4 D85A, ficticia. */
    private static final String HUELLA = "7f3ac21e09b4d85a6c1e0f9a2b3c4d5e6f708192a3b4c5d6e7f8091a2b3c4d5e";

    @Test
    public void elRecorridoDelJuezGuardaOchoPantallas() throws Exception {
        String dir = System.getenv(VARIABLE);
        assumeTrue("solo con " + VARIABLE, dir != null && !dir.isEmpty());
        File out = carpetaDesde(dir);
        List<String> escritas = recorrer(out);
        assertEquals("capturas escritas",
                ESPERADAS.stream().sorted().collect(Collectors.toList()),
                escritas.stream().sorted().collect(Collectors.toList()));
        for (String nombre : escritas) {
            assertTrue(nombre, new File(out, nombre).length() > 0);
        }
    }

    @Test
    public void sinLaVariableSeSalta() throws Exception {
        List<String> antes = listado(SIN_VARIABLE);
        assertNull(carpetaDesde(null));
        assertEquals(Collections.emptyList(), recorrer(carpetaDesde(null)));
        assertEquals(antes, listado(SIN_VARIABLE));
    }

    /** La carpeta de la variable, o {@code null} si no está puesta o está vacía. */
    static File carpetaDesde(String valor) {
        return valor == null || valor.isEmpty() ? null : new File(valor);
    }

    /**
     * Corre el recorrido completo y escribe cada captura en {@code out}. Devuelve los nombres escritos; vacío si
     * {@code out} es {@code null} (sin la variable).
     */
    static List<String> recorrer(File out) throws Exception {
        if (out == null) {
            return Collections.emptyList();
        }
        out.mkdirs();
        Context app = ApplicationProvider.getApplicationContext();
        android.provider.Settings.Global.putFloat(app.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
        new TermsStore(app).accept();
        SigeboxDatabase db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        DeviceSigner signer = ReflectionHelpers.callConstructor(
                Class.forName("com.sigebox.juez.net.JudgeSessionTest$TestSigner").asSubclass(DeviceSigner.class));
        JudgeRuntime runtime = ReflectionHelpers.callConstructor(JudgeRuntime.class,
                ClassParameter.from(Context.class, app),
                ClassParameter.from(SigeboxDatabase.class, db),
                ClassParameter.from(DeviceSigner.class, signer));
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", runtime);
        JudgeConnection connection = runtime.connection();
        Object originalConnections = ReflectionHelpers.getStaticField(WaitingActivity.class, "connections");
        Object originalDeviceIds = ReflectionHelpers.getStaticField(WaitingActivity.class, "deviceIds");
        List<String> escritas = new ArrayList<>();
        try {
            for (String tema : new String[] {"claro", "oscuro"}) {
                RuntimeEnvironment.setQualifiers(tema.equals("oscuro") ? "+night" : "+notnight");
                Recorrido r = new Recorrido(app, db, connection, out, tema, escritas);
                r.capturar();
            }
        } finally {
            ReflectionHelpers.setStaticField(WaitingActivity.class, "connections", originalConnections);
            ReflectionHelpers.setStaticField(WaitingActivity.class, "deviceIds", originalDeviceIds);
            ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", null);
            db.close();
        }
        return escritas;
    }

    /** Las ocho pantallas en un tema, con su estado falso. */
    private static final class Recorrido {

        private final Context app;
        private final SigeboxDatabase db;
        private final JudgeConnection connection;
        private final File out;
        private final String tema;
        private final List<String> escritas;

        Recorrido(Context app, SigeboxDatabase db, JudgeConnection connection, File out, String tema,
                List<String> escritas) {
            this.app = app;
            this.db = db;
            this.connection = connection;
            this.out = out;
            this.tema = tema;
            this.escritas = escritas;
        }

        void capturar() throws Exception {
            sesion("4");
            paso("juez-p1-antes-de-empezar", () -> abrir(TermsActivity.class, new Intent()));
            paso("juez-p2-unirme", () -> abrir(JoinActivity.class, new Intent()));
            paso("juez-p3-esperando", this::esperando);
            sesion("4");
            paso("juez-p4-puntuar", this::puntuar);
            paso("juez-p5-tu-tarjeta", this::tuTarjeta);
            sesion("4");
            paso("juez-p6-round-tardio", () -> abrir(LateScoreActivity.class, new Intent()
                    .putExtra(ScoreActivity.EXTRA_ROUND, 3)));
            sesion("4");
            paso("juez-p7-desempate", this::desempate);
            sesion("4");
            paso("juez-p8-espera-siguiente-pelea", this::siguientePelea);
            marca();
        }

        /** Guarda la captura de la pantalla {@code nombre} en este tema. */
        private void paso(String nombre, Pantalla pantalla) throws Exception {
            Activity activity = pantalla.abrir();
            // Con un mantener a medias no se asienta: el asentado completaría el envío antes de la captura.
            if (sosteniendo == null) {
                settle();
            }
            escribir(nombre + "-" + tema + ".png", raiz(activity));
            soltar();
            activity.finish();
        }

        /** El botón que queda a medio mantener para la captura, o {@code null}. */
        private View sosteniendo;

        /** La cabecera del juez (ring y «BOX JUEZ»), recortada de la primera pantalla. */
        private void marca() throws IOException {
            Activity activity = abrir(TermsActivity.class, new Intent());
            settle();
            Bitmap completa = raiz(activity);
            int alto = Math.min(240, completa.getHeight());
            escribir("marca-cabecera-" + tema + ".png", Bitmap.createBitmap(completa, 0, 0, completa.getWidth(), alto));
            activity.finish();
        }

        private void sesion(String idPelea) {
            db.clearAllTables();
            SessionEntity session = new SessionEntity();
            session.host = "192.168.43.1";
            session.port = 8765;
            session.fightId = idPelea;
            session.seat = 2;
            session.token = "482913";
            session.judgeName = "María López";
            session.approved = true;
            db.sessionDao().save(session);
        }

        /** Esperando aprobación: el estado de espera con la huella de la referencia. */
        private Activity esperando() {
            ReflectionHelpers.setStaticField(WaitingActivity.class, "connections",
                    (Function<Context, JudgeConnection>) c -> connection);
            ReflectionHelpers.setStaticField(WaitingActivity.class, "deviceIds",
                    (Function<Context, String>) c -> HUELLA);
            Activity activity = Robolectric.buildActivity(WaitingActivity.class,
                    new Intent(app, WaitingActivity.class)
                            .putExtra(WaitingActivity.EXTRA_SEAT, 2)
                            .putExtra(WaitingActivity.EXTRA_NAME, "Laura Méndez")
                            .putExtra(WaitingActivity.EXTRA_FIGHT, "4"))
                    .setup().get();
            ReflectionHelpers.callInstanceMethod(activity, "render",
                    ClassParameter.from(ConnectionState.class,
                            new ConnectionState(ConnectionState.Status.WAITING_APPROVAL, null, null, 0, null)));
            return activity;
        }

        /** Puntuar con el round 3 calificado 10–9, aún sin enviar. */
        private Activity puntuar() {
            Activity activity = abrir(ScoreActivity.class, new Intent());
            conectado();
            despachar(new State("4", 2, "María López", "Diego Ramírez", "Óscar Villa", 3, EstadoPelea.EN_CURSO, 2,
                    EstadoRound.ABIERTO, Collections.emptyList(), false));
            activity.findViewById(R.id.score_red_card).findViewById(R.id.corner_plus).performClick();
            activity.findViewById(R.id.score_blue_card).findViewById(R.id.corner_minus).performClick();
            settle();
            return activity;
        }

        /** La hoja «Tu tarjeta» sobre la pantalla, con el 10–9 del round 3. */
        private Activity tuTarjeta() {
            // Borrador limpio: puntuar() aplica sus clics sobre un borrador nuevo (si no, el fondo y la hoja no coinciden).
            sesion("4");
            Activity activity = puntuar();
            Dialog dialog = ConfirmSheet.show(activity,
                    new ConfirmSheet.Card("4", 2, 3, 10, 9, "Diego Ramírez", "Óscar Villa"), () -> { });
            ShadowLooper.idleMainLooper();
            mantener(dialog.findViewById(R.id.confirm_send));
            tarjeta = dialog;
            return activity;
        }

        /**
         * Mantiene el botón a medio camino, como en la referencia. Con las animaciones apagadas el anillo no avanza
         * (HoldToSendButton no programa su avance), así que la escala se enciende solo durante este toque.
         */
        private void mantener(View boton) {
            var resolver = app.getContentResolver();
            android.provider.Settings.Global.putFloat(resolver,
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            long ahora = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent abajo = android.view.MotionEvent.obtain(ahora, ahora,
                    android.view.MotionEvent.ACTION_DOWN, 10f, 10f, 0);
            boton.dispatchTouchEvent(abajo);
            abajo.recycle();
            // Medio tiempo de HOLD_MS (800 ms): el anillo queda a la mitad y no llega a completar el envío.
            ShadowLooper.idleMainLooper(com.sigebox.juez.ui.HoldToSendButton.HOLD_MS / 2, TimeUnit.MILLISECONDS);
            android.provider.Settings.Global.putFloat(resolver,
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
            sosteniendo = boton;
        }

        /** Suelta el toque a medio mantener después de la captura, para que el envío no llegue a completarse. */
        private void soltar() {
            if (sosteniendo == null) {
                return;
            }
            long ahora = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent arriba = android.view.MotionEvent.obtain(ahora, ahora,
                    android.view.MotionEvent.ACTION_UP, 10f, 10f, 0);
            sosteniendo.dispatchTouchEvent(arriba);
            arriba.recycle();
            sosteniendo = null;
        }

        /** Publica la conexión como conectada, como la ve la pantalla de un juez ya aprobado y en línea. */
        private void conectado() {
            ReflectionHelpers.callInstanceMethod(ReflectionHelpers.getField(connection, "liveState"), "setValue",
                    ClassParameter.from(Object.class, new ConnectionState(ConnectionState.Status.CONNECTED, 2,
                            EstadoRound.ABIERTO, 0, null)));
            settle();
        }

        private Dialog tarjeta;

        /** Desempate con la esquina roja elegida. */
        private Activity desempate() {
            new CornerNames(app).remember(new State("4", 2, "María López", "Diego Ramírez", "Óscar Villa", 3,
                    EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO, Collections.emptyList(), true, Boolean.TRUE));
            Activity activity = Robolectric.buildActivity(TiebreakActivity.class,
                    new Intent(app, TiebreakActivity.class)).setup().get();
            settle();
            activity.findViewById(R.id.tiebreak_red).performClick();
            settle();
            mantener(activity.findViewById(R.id.tiebreak_send));
            return activity;
        }

        /** Entre peleas: la tarjeta «PELEA 5» con las esquinas que llegan por NEXT_FIGHT (receta 8 de v7). */
        private Activity siguientePelea() {
            Object originalConnections = ReflectionHelpers.getStaticField(NextFightActivity.class, "connections");
            ReflectionHelpers.setStaticField(NextFightActivity.class, "connections",
                    (Function<Context, JudgeConnection>) c -> connection);
            try {
                Activity activity = abrir(NextFightActivity.class, new Intent()
                        .putExtra(NextFightActivity.EXTRA_JUDGE_NAME, "María López"));
                despachar(new com.sigebox.core.protocol.NextFight("4", "5", 2, "Andrea Soto", "Karla Ruiz", 3));
                return activity;
            } finally {
                ReflectionHelpers.setStaticField(NextFightActivity.class, "connections", originalConnections);
            }
        }

        private Activity abrir(Class<? extends Activity> tipo, Intent extras) {
            Intent intent = new Intent(app, tipo).putExtras(extras);
            Activity activity = Robolectric.buildActivity(tipo, intent).setup().get();
            settle();
            return activity;
        }

        private void despachar(com.sigebox.core.protocol.Message mensaje) {
            ConnectionTestAccess.dispatch(connection, mensaje);
            settle();
        }

        /** Hoja y velo: el diálogo se dibuja sobre la pantalla, como en el teléfono. */
        private Bitmap raiz(Activity activity) {
            View root = activity.getWindow().getDecorView().getRootView();
            Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            root.draw(canvas);
            if (tarjeta != null) {
                canvas.drawColor(Color.argb(82, 0, 0, 0));
                View sheet = tarjeta.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                canvas.save();
                canvas.translate((root.getWidth() - sheet.getWidth()) / 2f, root.getHeight() - sheet.getHeight());
                sheet.draw(canvas);
                canvas.restore();
                tarjeta.dismiss();
                tarjeta = null;
            }
            return bitmap;
        }

        private void escribir(String nombre, Bitmap bitmap) throws IOException {
            out.mkdirs();
            try (FileOutputStream stream = new FileOutputStream(new File(out, nombre))) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
            }
            escritas.add(nombre);
        }
    }

    @FunctionalInterface
    private interface Pantalla {
        Activity abrir() throws Exception;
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

    private static List<String> listado(File dir) {
        String[] nombres = dir.list();
        if (nombres == null) {
            return Collections.emptyList();
        }
        return Arrays.stream(nombres).sorted().collect(Collectors.toList());
    }
}
