package com.sigebox.juez.score;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.test.core.app.ApplicationProvider;

import com.sigebox.juez.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * AND-028 (spec 007, v6 «Esquina»), al día con AND-049 (spec 013, v7): Puntuar sobre Niebla, barra segmentada de
 * rounds en la cabecera (reemplaza al anillo), las dos esquinas lado a lado (cifra de 88, − y + de 56 dp) y
 * "Enviar round" en el tercio inferior.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-xxhdpi")
public class ScoreV6Test {

    private Context themed;

    @Before
    public void setUp() {
        scale(1f);
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        themed = new ContextThemeWrapper(activity, R.style.Theme_Sigebox);
    }

    @After
    public void tearDown() {
        scale(1f);
    }

    private static void scale(float value) {
        Context app = ApplicationProvider.getApplicationContext();
        Settings.Global.putFloat(app.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, value);
    }

    private View inflate(int layout) {
        FrameLayout parent = new FrameLayout(themed);
        View view = LayoutInflater.from(themed).inflate(layout, parent, false);
        parent.addView(view);
        return view;
    }

    private int color(int id) {
        return ContextCompat.getColor(themed, id);
    }

    private float dp(float value) {
        return value * themed.getResources().getDisplayMetrics().density;
    }

    /** Puntuar con el contenido visible, medido a 390 × 844 dp. */
    private View laidOut() {
        View root = inflate(R.layout.activity_score);
        root.findViewById(R.id.score_skeleton).setVisibility(View.GONE);
        root.findViewById(R.id.score_content).setVisibility(View.VISIBLE);
        int w = Math.round(dp(390));
        int h = Math.round(dp(844));
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        return root;
    }

    private static int top(View view, View ancestor) {
        int y = 0;
        View v = view;
        while (v != ancestor && v != null) {
            y += v.getTop();
            v = (View) v.getParent();
        }
        return y;
    }

    // --- Fondo (v7: Niebla; AND-049 retira «Puntuar sobre arena», spec 013) ---

    @Test
    @Config(qualifiers = "+night")
    public void enOscuroElFondoEsElDeV7() {
        View root = inflate(R.layout.activity_score);
        assertEquals(color(R.color.v7_fondo), ((ColorDrawable) root.getBackground()).getColor());
        assertEquals("en oscuro el fondo es marino", 0xFF0A1F44, color(R.color.v7_fondo));
    }

    // --- Barra segmentada de rounds (v7 §5.10; reemplaza al anillo v6) ---

    private static int segmentColor(LinearLayout bar, int i) {
        return ((GradientDrawable) bar.getChildAt(i).getBackground()).getColor().getDefaultColor();
    }

    @Test
    public void laBarraTieneUnSegmentoPorRoundConSusColores() {
        View root = inflate(R.layout.activity_score);
        LinearLayout bar = root.findViewById(R.id.score_round_bar);
        assertNotNull(bar);
        ScoreActivity.RoundBar.bind(bar, 12, 3, false);
        assertEquals(12, bar.getChildCount());
        int sent = ScoreActivity.RoundBar.color(themed, ScoreActivity.RoundBar.SENT);
        assertEquals(sent, segmentColor(bar, 0));
        assertEquals(sent, segmentColor(bar, 1));
        assertEquals(color(R.color.v7_sobre_cabecera), segmentColor(bar, 2));
        for (int i = 3; i < 12; i++) {
            assertEquals(ScoreActivity.RoundBar.color(themed, ScoreActivity.RoundBar.PENDING), segmentColor(bar, i));
        }
    }

    @Test
    public void conElRoundEnviadoElActualCuentaComoCerrado() {
        LinearLayout bar = inflate(R.layout.activity_score).findViewById(R.id.score_round_bar);
        ScoreActivity.RoundBar.bind(bar, 4, 3, true);
        assertEquals(ScoreActivity.RoundBar.color(themed, ScoreActivity.RoundBar.SENT), segmentColor(bar, 2));
        assertEquals(ScoreActivity.RoundBar.color(themed, ScoreActivity.RoundBar.PENDING), segmentColor(bar, 3));
    }

    @Test
    public void laCabeceraDiceElRoundYDeCuantos() {
        assertEquals("Round 3 de 12", ScoreActivity.RoundBar.title(themed, 3, 12).toString());
        assertEquals("Round 3", ScoreActivity.RoundBar.title(themed, 3, null).toString());
        assertEquals("Esperando round", ScoreActivity.RoundBar.title(themed, 0, 12).toString());
    }

    @Test
    public void elCambioDeRoundSeVeAlInstanteSinAnimacion() {
        LinearLayout bar = inflate(R.layout.activity_score).findViewById(R.id.score_round_bar);
        ScoreActivity.RoundBar.bind(bar, 12, 2, false);
        ScoreActivity.RoundBar.bind(bar, 12, 3, false);
        assertEquals(color(R.color.v7_sobre_cabecera), segmentColor(bar, 2));
        for (int i = 0; i < bar.getChildCount(); i++) {
            assertNull("sin animación", bar.getChildAt(i).getAnimation());
        }
    }

    @Test
    public void conReducirMovimientoLaBarraCambiaIgual() {
        scale(0f);
        LinearLayout bar = inflate(R.layout.activity_score).findViewById(R.id.score_round_bar);
        ScoreActivity.RoundBar.bind(bar, 12, 2, false);
        ScoreActivity.RoundBar.bind(bar, 12, 3, false);
        assertEquals(color(R.color.v7_sobre_cabecera), segmentColor(bar, 2));
        assertEquals(ScoreActivity.RoundBar.color(themed, ScoreActivity.RoundBar.SENT), segmentColor(bar, 1));
    }

    // --- Tarjetas de esquina (v7 §5.13) ---

    @Test
    public void cadaEsquinaTieneCifraDe88YBotonesDe56dp() {
        View root = laidOut();
        for (int id : new int[] {R.id.score_red_card, R.id.score_blue_card}) {
            View row = root.findViewById(id);
            TextView value = row.findViewById(R.id.corner_value);
            assertEquals("cifra de 88", dp(88), value.getTextSize(), 1f);
            for (int button : new int[] {R.id.corner_minus, R.id.corner_plus}) {
                View b = row.findViewById(button);
                assertTrue("botón de " + b.getWidth() + " px", b.getWidth() >= dp(56) - 1 && b.getHeight() >= dp(56) - 1);
            }
        }
    }

    @Test
    public void rojaVaALaIzquierdaDeAzul() {
        View root = laidOut();
        View red = root.findViewById(R.id.score_red_card);
        View blue = root.findViewById(R.id.score_blue_card);
        assertEquals(top(red, root), top(blue, root));
        assertTrue(red.getLeft() + red.getWidth() <= blue.getLeft());
    }

    @Test
    public void elNumeroDeCadaEsquinaUsaSuColorV7() {
        View root = inflate(R.layout.activity_score);
        new CornerScore(root.findViewById(R.id.score_red_card), true, d -> { }).bind(10, true);
        new CornerScore(root.findViewById(R.id.score_blue_card), false, d -> { }).bind(9, true);
        assertEquals(color(R.color.v7_rojo_esquina),
                ((TextView) root.findViewById(R.id.score_red_card).findViewById(R.id.corner_value)).getCurrentTextColor());
        assertEquals(color(R.color.v7_azul_esquina),
                ((TextView) root.findViewById(R.id.score_blue_card).findViewById(R.id.corner_value)).getCurrentTextColor());
    }

    /** v7 §5.13: el + va en el color de acción de su esquina con el ícono en «sobre color» (AA de §2.3). */
    @Test
    public void elMasDeCadaEsquinaUsaSuColorDeAccionConIconoClaro() {
        View root = inflate(R.layout.activity_score);
        new CornerScore(root.findViewById(R.id.score_red_card), true, d -> { }).bind(9, true);
        new CornerScore(root.findViewById(R.id.score_blue_card), false, d -> { }).bind(9, true);
        com.google.android.material.button.MaterialButton redPlus =
                root.findViewById(R.id.score_red_card).findViewById(R.id.corner_plus);
        com.google.android.material.button.MaterialButton bluePlus =
                root.findViewById(R.id.score_blue_card).findViewById(R.id.corner_plus);
        assertEquals(color(R.color.v7_rojo_accion), redPlus.getBackgroundTintList().getDefaultColor());
        assertEquals(color(R.color.v7_azul_accion), bluePlus.getBackgroundTintList().getDefaultColor());
        assertEquals(color(R.color.v7_sobre), redPlus.getIconTint().getDefaultColor());
        assertEquals(color(R.color.v7_sobre), bluePlus.getIconTint().getDefaultColor());
    }

    // --- Enviar ---

    @Test
    public void enviarVaEnElTercioInferiorConRadio16() {
        View root = laidOut();
        View send = root.findViewById(R.id.score_send);
        assertTrue("alto " + send.getHeight(), send.getHeight() >= dp(56) - 1);
        int h = root.getHeight();
        assertTrue("arriba de " + (2 * h / 3) + ": " + top(send, root), top(send, root) >= 2 * h / 3);
        assertEquals(dp(16), ((com.google.android.material.button.MaterialButton) send).getCornerRadius(), 1f);
    }
}
