package com.sigebox.juez.join;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;

import com.google.android.material.button.MaterialButton;
import com.sigebox.juez.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * AND-030 (spec 007, v6 «Esquina»): Unirse, Esperando, Siguiente pelea y Términos usan la misma familia que
 * Puntuar: una sola acción principal en píldora llena de 56 dp y lo demás en píldora de contorno.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class FlowV6Test {

    private Context themed;

    @Before
    public void setUp() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        themed = new ContextThemeWrapper(activity, R.style.Theme_Sigebox);
    }

    private MaterialButton button(int layout, int id) {
        FrameLayout parent = new FrameLayout(themed);
        View root = LayoutInflater.from(themed).inflate(layout, parent, false);
        parent.addView(root);
        return root.findViewById(id);
    }

    private float dp(float v) {
        return v * themed.getResources().getDisplayMetrics().density;
    }

    private void assertPill(MaterialButton b, String name) {
        assertTrue(name + " mide " + b.getMinHeight(), b.getMinHeight() >= dp(56) - 1);
        assertEquals(name + " radio completo", dp(28), b.getCornerRadius(), 1f);
    }

    private void assertFilled(MaterialButton b, String name) {
        assertPill(b, name);
        assertEquals(name + " es llena (sin contorno)", 0, b.getStrokeWidth());
    }

    private void assertOutline(MaterialButton b, String name) {
        assertPill(b, name);
        assertTrue(name + " es de contorno", b.getStrokeWidth() >= dp(2) - 1);
    }

    /**
     * AND-047 (spec 013, v7 §8.1 p.2 y §5.15): Unirme ya es v7; «Escanear QR» (roja) y Unirme (marino) son llenas,
     * de 56 dp, con radio 16 dp.
     */
    @Test
    public void unirseEscanearEsLaPrincipalYUnirmeLaSecundaria() {
        for (int id : new int[] {R.id.join_scan, R.id.join_submit}) {
            MaterialButton b = button(R.layout.activity_join, id);
            String name = themed.getResources().getResourceEntryName(id);
            assertTrue(name + " mide " + b.getMinHeight(), b.getMinHeight() >= dp(56) - 1);
            assertEquals(name + " radio v7", dp(16), b.getCornerRadius(), 1f);
            assertEquals(name + " es llena (sin contorno)", 0, b.getStrokeWidth());
        }
    }

    /** AND-046 (spec 013, v7 §5.15): Términos ya es v7; su principal es llena, de 56 dp, con radio 16 dp. */
    @Test
    public void terminosAceptarEsLaPrincipal() {
        MaterialButton b = button(R.layout.activity_terms, R.id.terms_accept);
        assertTrue("terms_accept mide " + b.getMinHeight(), b.getMinHeight() >= dp(56) - 1);
        assertEquals("terms_accept radio v7", dp(16), b.getCornerRadius(), 1f);
        assertEquals("terms_accept es llena (sin contorno)", 0, b.getStrokeWidth());
    }

    /** AND-048 (spec 013, v7 §5.15): Esperando ya es v7; Cancelar es de contorno, de 56 dp, con radio 16 dp. */
    @Test
    public void esperandoYSiguienteSoloTienenSecundarias() {
        MaterialButton cancel = button(R.layout.activity_waiting, R.id.waiting_cancel);
        assertTrue("waiting_cancel mide " + cancel.getMinHeight(), cancel.getMinHeight() >= dp(56) - 1);
        assertEquals("waiting_cancel radio v7", dp(16), cancel.getCornerRadius(), 1f);
        assertTrue("waiting_cancel es de contorno", cancel.getStrokeWidth() >= dp(1.5f) - 1);
        // AND-053 (spec 013, v7 §5.15): «Volver a Unirse» solo aparece al terminar, como única acción: principal
        // marino llena, de 56 dp y radio 16 dp.
        MaterialButton back = button(R.layout.activity_next_fight, R.id.next_fight_back);
        assertTrue("next_fight_back mide " + back.getMinHeight(), back.getMinHeight() >= dp(56) - 1);
        assertEquals("next_fight_back radio v7", dp(16), back.getCornerRadius(), 1f);
        assertEquals("next_fight_back es llena (sin contorno)", 0, back.getStrokeWidth());
    }
}
