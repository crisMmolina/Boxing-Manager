package com.sigebox.juez.late;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.sigebox.juez.R;
import com.sigebox.juez.score.CornerScore;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * AND-029 (spec 007, v6 «Esquina»): Round tardío como Puntuar. AND-051 (spec 013) lo pasa a v7: Niebla, sin anillo,
 * filas con borde de su esquina y Enviar marino.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-xxhdpi")
public class LateV6Test {

    private Context themed;

    @Before
    public void setUp() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        themed = new ContextThemeWrapper(activity, R.style.Theme_Sigebox);
    }

    private View inflate() {
        FrameLayout parent = new FrameLayout(themed);
        View view = LayoutInflater.from(themed).inflate(R.layout.activity_late_score, parent, false);
        parent.addView(view);
        return view;
    }

    private int color(int id) {
        return ContextCompat.getColor(themed, id);
    }

    // AND-051 (spec 013, v7): las aserciones v6 de arena, anillo, filas de arena, píldora dorada y textos sobre
    // arena se retiran con `uak allow AND-051 --tests` y afirman ahora el aspecto v7 (docs/design/v7.md §8.1).

    @Test
    public void tardioSePintaSobreNiebla() {
        View root = inflate();
        assertTrue(root.getBackground() instanceof ColorDrawable);
        assertEquals(color(R.color.v7_fondo), ((ColorDrawable) root.getBackground()).getColor());
    }

    @Test
    public void tardioYaNoMuestraSegmentosNiAnillo() {
        View root = inflate();
        assertEquals(View.GONE, root.findViewById(R.id.late_progress).getVisibility());
        assertTrue(root.findViewById(R.id.late_ring_number) == null);
    }

    @Test
    public void lasEsquinasSonFilasConElBordeDeSuColor() {
        View root = inflate();
        new CornerScore(root.findViewById(R.id.late_red_card), true, d -> { }).bind(10, true);
        new CornerScore(root.findViewById(R.id.late_blue_card), false, d -> { }).bind(9, true);
        assertEquals(color(R.color.v7_rojo_esquina), ((com.google.android.material.card.MaterialCardView)
                root.findViewById(R.id.late_red_card)).getStrokeColorStateList().getDefaultColor());
        assertEquals(color(R.color.v7_azul_esquina), ((com.google.android.material.card.MaterialCardView)
                root.findViewById(R.id.late_blue_card)).getStrokeColorStateList().getDefaultColor());
    }

    @Test
    public void enviarEsElBotonMarino() {
        MaterialButton send = inflate().findViewById(R.id.late_send);
        float dp = themed.getResources().getDisplayMetrics().density;
        assertEquals(16 * dp, send.getCornerRadius(), 1f);
        assertEquals(color(R.color.v7_marino),
                send.getBackgroundTintList().getColorForState(new int[] {android.R.attr.state_enabled}, 0));
    }

    @Test
    public void elTituloVaEnAmbarSobreLaCabecera() {
        View root = inflate();
        assertEquals(color(R.color.v7_ambar), ((TextView) root.findViewById(R.id.late_title)).getCurrentTextColor());
    }
}
