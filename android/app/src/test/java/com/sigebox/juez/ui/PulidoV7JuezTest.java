package com.sigebox.juez.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputLayout;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.State;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.join.JoinActivity;
import com.sigebox.juez.terms.TermsActivity;
import com.sigebox.juez.terms.TermsStore;
import com.sigebox.juez.tiebreak.TiebreakActivity;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

/**
 * AND-055 · Pulido v7 del juez (docs/design/v7.md §5.13 y §5.18; recorrido QA-015, p2, p7 y p8). Unirme sin íconos de
 * Wi-Fi de más, la esquina sin elegir del Desempate con el borde de su color y la tarjeta de la siguiente pelea con
 * sus franjas dentro del borde redondeado.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-xxhdpi")
public class PulidoV7JuezTest {

    private static final File RES = new File("src/main/res");

    private SigeboxDatabase db;
    private Context app;

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(new File(RES, path).toPath()), StandardCharsets.UTF_8);
    }

    /** El bloque XML de un elemento: desde su marca de id hasta el cierre de su etiqueta. */
    private static String elementoConId(String xml, String id) {
        int start = xml.indexOf("android:id=\"" + id + "\"");
        int end = xml.indexOf("/>", start);
        return xml.substring(start, end);
    }

    private static int color(Context context, int res) {
        return context.getResources().getColor(res, context.getTheme());
    }

    private static Activity activity() {
        return Robolectric.buildActivity(TermsActivity.class).setup().get();
    }

    /** Infla un layout de pantalla dentro de la actividad, como lo haría la pantalla. */
    private static View inflate(Activity activity, int layout) {
        return LayoutInflater.from(activity).inflate(layout, null, false);
    }

    @Before
    public void setUp() throws Exception {
        app = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        DeviceSigner device = ReflectionHelpers.callConstructor(
                Class.forName("com.sigebox.juez.net.JudgeSessionTest$TestSigner").asSubclass(DeviceSigner.class));
        JudgeRuntime runtime = ReflectionHelpers.callConstructor(JudgeRuntime.class,
                ClassParameter.from(Context.class, app),
                ClassParameter.from(SigeboxDatabase.class, db),
                ClassParameter.from(DeviceSigner.class, device));
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", runtime);
        SessionEntity session = new SessionEntity();
        session.host = "192.168.43.1";
        session.port = 8765;
        session.fightId = "4";
        session.seat = 1;
        session.token = "482913";
        session.judgeName = "Cris";
        session.approved = true;
        db.sessionDao().save(session);
        new CornerNames(app).remember(new State("4", 1, "Cris", "Diego Ramírez", "Óscar Villa", 3,
                EstadoPelea.TERMINADA, 3, EstadoRound.CERRADO, Collections.emptyList(), true, Boolean.TRUE));
    }

    @After
    public void tearDown() {
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", null);
        db.close();
    }

    @Test
    public void unirmeNoMuestraIconosDeWifiExtra() throws IOException {
        Activity activity = activity();
        View join = inflate(activity, R.layout.activity_join);
        TextInputLayout host = join.findViewById(R.id.join_host_layout);
        assertNull("el campo IP no lleva ícono de Wi-Fi", host.getStartIconDrawable());

        String xml = read("layout/activity_join.xml");
        assertFalse("«Escanear QR» no usa el ícono de QR", xml.contains("@drawable/ic_qr_code"));
        assertTrue("«Escanear QR» usa el marco de escaneo de 24 dp con trazo de 2 (AND-055, critic)",
                elementoConId(xml, "@+id/join_scan").contains("app:icon=\"@drawable/ic_scan_frame\""));
        assertTrue("la IP va en Montserrat",
                elementoConId(xml, "@id/join_host").contains("android:fontFamily=\"@font/montserrat_medium\""));
        assertTrue("el ejemplo de la IP (placeholder) también va en Montserrat",
                elementoConId(xml, "@+id/join_host_layout")
                        .contains("app:placeholderTextAppearance=\"@style/TextAppearance.Sigebox.V7.Texto\""));
    }

    @Test
    public void laEsquinaSinElegirLlevaBordeDeSuColor() {
        TiebreakActivity screen = Robolectric.buildActivity(TiebreakActivity.class,
                new Intent(app, TiebreakActivity.class)).setup().get();
        settle();
        MaterialCardView red = screen.findViewById(R.id.tiebreak_red);
        MaterialCardView blue = screen.findViewById(R.id.tiebreak_blue);
        assertFalse("la Roja no está elegida", red.isChecked());
        assertFalse("la Azul no está elegida", blue.isChecked());
        assertEquals("Roja sin elegir: borde del color de su esquina, no gris", color(screen, R.color.v7_rojo_esquina),
                red.getStrokeColorStateList().getDefaultColor());
        assertEquals("Azul sin elegir: borde del color de su esquina, no gris", color(screen, R.color.v7_azul_esquina),
                blue.getStrokeColorStateList().getDefaultColor());
    }

    @Test
    public void unirmeNoMuestraElWifiTachadoEnLaCabecera() {
        new TermsStore(app).accept();
        Activity join = Robolectric.buildActivity(JoinActivity.class).setup().get();
        ConnectionChip pill = join.findViewById(R.id.top_pill);
        assertEquals("sin el ícono de Wi-Fi tachado en la cabecera de Unirme", View.GONE, pill.getVisibility());
    }

    @Test
    public void lasFranjasDeLaTarjetaQuedanDentroDelBorde() {
        Activity activity = activity();
        View next = inflate(activity, R.layout.activity_next_fight);
        FightCard.bind(next, "5", "Andrea Soto", "Karla Ruiz", 3);
        MaterialCardView card = next.findViewById(R.id.fight_card);
        boolean[] izquierda = {true, false};
        int[] ids = {R.id.fight_red_stripe, R.id.fight_blue_stripe};
        for (int i = 0; i < ids.length; i++) {
            View stripe = next.findViewById(ids[i]);
            int bottom = ((LinearLayout.LayoutParams) stripe.getLayoutParams()).bottomMargin;
            assertEquals("la franja llega hasta el fondo de la tarjeta", 0, bottom);
            assertTrue("la franja tiene la esquina redondeada de la tarjeta",
                    stripe.getBackground() instanceof FightCard.FranjaDeEsquina);
            FightCard.FranjaDeEsquina franja = (FightCard.FranjaDeEsquina) stripe.getBackground();
            assertEquals("el radio es el de la tarjeta", card.getRadius(), franja.radio(), 0.01f);
            assertEquals("el lado de la franja", izquierda[i], franja.esIzquierda());
        }
    }

    @Test
    public void elAvisoSinConexionVaEnMontserrat() throws IOException {
        String xml = read("layout/activity_score.xml");
        assertTrue("«Sin conexión» va en Montserrat",
                elementoConId(xml, "@+id/score_message").contains("android:fontFamily=\"@font/montserrat_medium\""));
        assertTrue("el botón «Cómo reconectar» va en Montserrat",
                elementoConId(xml, "@id/score_reconnect").contains("android:fontFamily=\"@font/montserrat_medium\""));
    }

    @Test
    public void laCabeceraDeEsperaUsaElTokenDeCabecera() {
        Activity activity = activity();
        View next = inflate(activity, R.layout.activity_next_fight);
        ColorDrawable bar = (ColorDrawable) next.findViewById(R.id.top_bar).getBackground();
        assertEquals("cabecera v7 de la guía, como las demás pantallas del juez",
                color(activity, R.color.v7_cabecera), bar.getColor());
    }

    private static void settle() {
        for (int i = 0; i < 10; i++) {
            try {
                Thread.sleep(30);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS);
        }
    }
}
