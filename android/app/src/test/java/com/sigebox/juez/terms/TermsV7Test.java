package com.sigebox.juez.terms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.card.MaterialCardView;
import com.sigebox.juez.R;
import com.sigebox.juez.join.JoinActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

/**
 * AND-046 (spec 013, docs/design/v7.md §8.1 «Antes de empezar»): cabecera marino con el título y el subtítulo, cuatro
 * tarjetas-aviso con ícono (la de apuestas con borde rojo suave), enlace a los términos completos, «Leí y acepto» y
 * «Aceptar y continuar», que no continúa sin la casilla.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class TermsV7Test {

    private static final int[] CARDS = {
        R.id.terms_card_datos, R.id.terms_card_internet, R.id.terms_card_llave, R.id.terms_card_apuestas,
    };
    private static final int[] ICONS = {R.drawable.ic_monitor, R.drawable.ic_wifi, R.drawable.ic_key_round, R.drawable.ic_ban};
    private static final int[] LEADS = {
        R.string.terms_v7_datos_titulo, R.string.terms_v7_internet_titulo, R.string.terms_v7_llave_titulo,
        R.string.terms_v7_apuestas_titulo,
    };

    private static TermsActivity terms() {
        return Robolectric.buildActivity(TermsActivity.class).setup().get();
    }

    private static int color(TermsActivity activity, int id) {
        return ContextCompat.getColor(activity, id);
    }

    private static <T extends View> T first(View view, Class<T> type) {
        if (type.isInstance(view)) {
            return type.cast(view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = first(group.getChildAt(i), type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static String shown(TextView text) {
        CharSequence value = text.getText();
        if (text.getTransformationMethod() != null) {
            value = text.getTransformationMethod().getTransformation(value, text);
        }
        return value.toString();
    }

    @Test
    public void muestraCuatroTarjetasConSuIcono() {
        TermsActivity activity = terms();

        // Encabezado marino: «ANTES DE EMPEZAR» y el subtítulo, en la cabecera.
        TextView title = activity.findViewById(R.id.terms_title);
        TextView subtitle = activity.findViewById(R.id.terms_subtitle);
        assertEquals("ANTES DE EMPEZAR", shown(title));
        assertEquals("Lee esto una vez. Solo aparece la primera vez que abres la app.", subtitle.getText().toString());
        View header = (View) title.getParent();
        assertTrue("cabecera de color", header.getBackground() instanceof ColorDrawable);
        assertEquals(color(activity, R.color.v7_cabecera), ((ColorDrawable) header.getBackground()).getColor());
        assertEquals(color(activity, R.color.v7_sobre_cabecera), title.getCurrentTextColor());
        assertEquals(color(activity, R.color.v7_sobre_cabecera_2), subtitle.getCurrentTextColor());

        ViewGroup cards = activity.findViewById(R.id.terms_cards);
        assertEquals("cuatro tarjetas", 4, cards.getChildCount());
        for (int i = 0; i < CARDS.length; i++) {
            View card = cards.getChildAt(i);
            assertEquals("orden de las tarjetas", CARDS[i], card.getId());
            assertTrue("tarjeta v7", card instanceof MaterialCardView);
            assertEquals(color(activity, R.color.v7_superficie),
                    ((MaterialCardView) card).getCardBackgroundColor().getDefaultColor());
            ImageView icon = first(card, ImageView.class);
            assertNotNull("cada tarjeta lleva ícono", icon);
            assertNotNull(icon.getDrawable());
            assertEquals("ícono de la tarjeta " + i, ICONS[i], shadowOf(icon.getDrawable()).getCreatedFromResId());
            assertEquals("el ícono es decorativo: TalkBack lee el texto",
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO, icon.getImportantForAccessibility());
            TextView text = first(card, TextView.class);
            String body = text.getText().toString();
            assertTrue(body, body.startsWith(activity.getString(LEADS[i])));
        }
    }

    @Test
    public void laTarjetaDeApuestasVaConBordeRojo() {
        TermsActivity activity = terms();
        int linea = color(activity, R.color.v7_linea);
        for (int id : new int[] {R.id.terms_card_datos, R.id.terms_card_internet, R.id.terms_card_llave}) {
            MaterialCardView card = activity.findViewById(id);
            assertEquals("las demás con borde línea", linea, card.getStrokeColorStateList().getDefaultColor());
        }
        MaterialCardView bets = activity.findViewById(R.id.terms_card_apuestas);
        int stroke = bets.getStrokeColorStateList().getDefaultColor();
        int rojo = color(activity, R.color.v7_rojo_esquina);
        assertEquals("borde del rojo de la esquina", rojo & 0xFFFFFF, stroke & 0xFFFFFF);
        assertTrue("suave: no opaco", Color.alpha(stroke) < 255 && Color.alpha(stroke) > 0);
        assertTrue("borde visible", bets.getStrokeWidth() > 0);
        ImageView icon = first(bets, ImageView.class);
        assertEquals("el ícono de prohibido va en rojo", rojo, icon.getImageTintList().getDefaultColor());
    }

    @Test
    public void elEnlaceAbreLosTerminosCompletos() {
        TermsActivity activity = terms();
        TextView link = activity.findViewById(R.id.terms_full_link);
        assertEquals("Leer los términos completos", link.getText().toString());
        assertTrue("enlace subrayado", (link.getPaintFlags() & android.graphics.Paint.UNDERLINE_TEXT_FLAG) != 0);
        assertEquals("el enlace no usa el azul de la esquina", color(activity, R.color.v7_texto),
                link.getCurrentTextColor());
        assertTrue("área táctil de 48 dp",
                link.getMinHeight() >= Math.round(48 * activity.getResources().getDisplayMetrics().density));

        link.performClick();
        shadowOf(Looper.getMainLooper()).idle();
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull("el enlace abre los términos", dialog);
        assertTrue(dialog.isShowing());
        TextView body = dialog.findViewById(R.id.terms_body);
        assertNotNull("el texto completo de terms_body", body);
        assertEquals(activity.getString(R.string.terms_body), body.getText().toString());
    }

    @Test
    public void sinMarcarLaCasillaNoSeContinua() {
        TermsActivity activity = terms();
        CheckBox check = activity.findViewById(R.id.terms_check);
        Button accept = activity.findViewById(R.id.terms_accept);
        assertEquals("Leí y acepto", check.getText().toString());
        assertEquals("Aceptar y continuar", accept.getText().toString());
        assertFalse(check.isChecked());
        assertFalse("sin marcar está deshabilitado", accept.isEnabled());

        accept.performClick();
        assertNull("sin marcar no continúa", shadowOf(activity).getNextStartedActivity());
        assertFalse(new TermsStore(ApplicationProvider.getApplicationContext()).isAccepted());

        check.setChecked(true);
        assertTrue(accept.isEnabled());
        accept.performClick();
        assertTrue(new TermsStore(ApplicationProvider.getApplicationContext()).isAccepted());
        Intent next = shadowOf(activity).getNextStartedActivity();
        assertNotNull(next);
        assertEquals(JoinActivity.class.getName(), next.getComponent().getClassName());
    }
}
