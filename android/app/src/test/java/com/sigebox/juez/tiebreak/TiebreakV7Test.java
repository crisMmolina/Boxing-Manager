package com.sigebox.juez.tiebreak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.text.method.TransformationMethod;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.card.MaterialCardView;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.State;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.ui.CornerNames;
import com.sigebox.juez.ui.HoldToSendButton;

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
 * AND-052 · Desempate v7 (docs/design/v7.md §8.1 p.7 y §5.13): eyebrow «PELEA N · PELEA EMPATADA», título
 * «DESEMPATE», dos tarjetas altas «ESQUINA ROJA · GANA ROJA · nombre»; la elegida con borde y superficie de su color y
 * palomita; el botón mantener dice «MANTÉN: GANA …» y sin elección está desactivado.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class TiebreakV7Test {

    private SigeboxDatabase db;
    private Context app;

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
        TiebreakActivity.signerForTests = new TiebreakTestSigner();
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
        TiebreakActivity.signerForTests = null;
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", null);
        db.close();
    }

    @Test
    public void cadaOpcionEsUnaTarjetaGrandeConGanaYElNombre() {
        TiebreakActivity screen = open();
        assertEquals("PELEA 4 · PELEA EMPATADA", shown(screen.findViewById(R.id.tiebreak_status)));
        assertEquals("DESEMPATE", shown(screen.findViewById(R.id.tiebreak_title)));
        assertEquals("La suma de los jueces quedó empatada. Las reglas no permiten empate: elige quién gana.",
                shown(screen.findViewById(R.id.tiebreak_reason)));

        float density = screen.getResources().getDisplayMetrics().density;
        checkOption(screen, R.id.tiebreak_red, "ESQUINA ROJA", "GANA ROJA", "Diego Ramírez", R.color.v7_rojo_esquina,
                density);
        checkOption(screen, R.id.tiebreak_blue, "ESQUINA AZUL", "GANA AZUL", "Óscar Villa", R.color.v7_azul_esquina,
                density);
    }

    @Test
    public void laElegidaLlevaPalomitaYSuColor() {
        TiebreakActivity screen = open();
        MaterialCardView red = screen.findViewById(R.id.tiebreak_red);
        MaterialCardView blue = screen.findViewById(R.id.tiebreak_blue);
        View redCheck = red.findViewById(R.id.tiebreak_option_check);
        View blueCheck = blue.findViewById(R.id.tiebreak_option_check);
        assertFalse("sin elegir no hay palomita", redCheck.getVisibility() == View.VISIBLE);
        assertFalse(blueCheck.getVisibility() == View.VISIBLE);
        assertEquals(color(screen, R.color.v7_superficie), red.getCardBackgroundColor().getDefaultColor());

        blue.performClick();
        settle();
        float density = screen.getResources().getDisplayMetrics().density;
        assertTrue(blue.isChecked());
        assertEquals("la elegida lleva palomita", View.VISIBLE, blueCheck.getVisibility());
        assertFalse(redCheck.getVisibility() == View.VISIBLE);
        assertEquals("superficie de su color", color(screen, R.color.v7_azul_suave),
                blue.getCardBackgroundColor().getDefaultColor());
        assertEquals("borde de su color", color(screen, R.color.v7_azul_esquina), blue.getStrokeColorStateList()
                .getDefaultColor());
        assertEquals("borde de 3 dp", Math.round(3 * density), blue.getStrokeWidth());
        assertEquals("la otra vuelve a la superficie", color(screen, R.color.v7_superficie),
                red.getCardBackgroundColor().getDefaultColor());
        assertEquals("sin elegir, la Roja lleva borde de su esquina (AND-055, v7 §5.13)",
                color(screen, R.color.v7_rojo_esquina), red.getStrokeColorStateList().getDefaultColor());

        red.performClick();
        settle();
        assertEquals(View.VISIBLE, redCheck.getVisibility());
        assertFalse(blueCheck.getVisibility() == View.VISIBLE);
        assertEquals(color(screen, R.color.v7_rojo_suave), red.getCardBackgroundColor().getDefaultColor());
        assertEquals(color(screen, R.color.v7_rojo_esquina), red.getStrokeColorStateList().getDefaultColor());
        assertEquals(color(screen, R.color.v7_superficie), blue.getCardBackgroundColor().getDefaultColor());
    }

    @Test
    public void elBotonDiceManténGanaLaEsquinaElegida() {
        TiebreakActivity screen = open();
        HoldToSendButton send = screen.findViewById(R.id.tiebreak_send);
        float density = screen.getResources().getDisplayMetrics().density;
        assertFalse("sin elección está desactivado", send.isEnabled());
        assertEquals("MANTÉN PARA ENVIAR", shown(send));
        assertTrue("al menos 56 dp de alto", send.getMinimumHeight() >= Math.round(56 * density));

        screen.findViewById(R.id.tiebreak_blue).performClick();
        settle();
        assertTrue(send.isEnabled());
        assertEquals("MANTÉN: GANA AZUL", shown(send));
        assertEquals("fondo marino", color(screen, R.color.v7_marino),
                send.getBackgroundTintList().getColorForState(send.getDrawableState(), 0));

        screen.findViewById(R.id.tiebreak_red).performClick();
        settle();
        assertEquals("MANTÉN: GANA ROJA", shown(send));
    }

    // --- Ayudas ---

    private void checkOption(TiebreakActivity screen, int id, String corner, String wins, String name, int colorRes,
            float density) {
        MaterialCardView card = screen.findViewById(id);
        assertTrue("tarjeta alta (≥ 184 dp)", card.getMinimumHeight() >= Math.round(184 * density));
        TextView cornerLabel = card.findViewById(R.id.tiebreak_option_corner);
        assertEquals(corner, shown(cornerLabel));
        assertEquals(color(screen, colorRes), cornerLabel.getCurrentTextColor());
        TextView label = card.findViewById(R.id.tiebreak_option_label);
        assertEquals(wins, shown(label));
        assertEquals("«GANA …» en 40 sp", 40f, label.getTextSize() / screen.getResources().getDisplayMetrics()
                .scaledDensity, 0.5f);
        assertEquals(color(screen, colorRes), label.getCurrentTextColor());
        TextView nameView = card.findViewById(R.id.tiebreak_option_name);
        assertEquals(View.VISIBLE, nameView.getVisibility());
        assertEquals(name, shown(nameView));
        View parent = (View) label.getParent();
        assertTrue("el nombre va debajo de «GANA …»", ((android.view.ViewGroup) parent).indexOfChild(nameView)
                > ((android.view.ViewGroup) parent).indexOfChild(label));
    }

    /** El texto como se ve: con {@code textAllCaps} pasa por su transformación. */
    private static String shown(TextView view) {
        CharSequence text = view.getText();
        TransformationMethod method = view.getTransformationMethod();
        return String.valueOf(method == null ? text : method.getTransformation(text, view));
    }

    private static int color(Context context, int res) {
        return ContextCompat.getColor(context, res);
    }

    private TiebreakActivity open() {
        TiebreakActivity screen = Robolectric.buildActivity(TiebreakActivity.class,
                new Intent(app, TiebreakActivity.class)).setup().get();
        settle();
        return screen;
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
