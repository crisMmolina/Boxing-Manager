package com.sigebox.juez.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.sigebox.juez.R;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** AND-050 · «Tu tarjeta» v7 (docs/design/v7.md §8.1 p.5 y §5.11): hoja, barra roja sobre marino y Revisar. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class ConfirmSheetV7Test {

    private Activity activity;
    private final AtomicInteger sent = new AtomicInteger();
    private BottomSheetDialog dialog;
    private HoldToSendButton button;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.Theme_Sigebox);
    }

    private void showSheet(float animationScale) {
        Settings.Global.putFloat(activity.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE,
                animationScale);
        dialog = ConfirmSheet.show(activity,
                new ConfirmSheet.Card("4", 2, 3, 10, 9, "Diego Ramírez", "Óscar Villa"), sent::incrementAndGet);
        ShadowLooper.idleMainLooper();
        button = dialog.findViewById(R.id.confirm_send);
        assertNotNull(button);
        if (button.getWidth() == 0) {
            int w = View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY);
            int h = View.MeasureSpec.makeMeasureSpec(168, View.MeasureSpec.EXACTLY);
            button.measure(w, h);
            button.layout(0, 0, 1000, 168);
        }
    }

    private void touch(int action) {
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, 10f, 10f, 0);
        button.dispatchTouchEvent(e);
        e.recycle();
    }

    private static void advance(long ms) {
        ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS);
    }

    private String shown(int id) {
        TextView view = dialog.findViewById(id);
        assertNotNull(view);
        CharSequence text = view.getTransformationMethod() != null
                ? view.getTransformationMethod().getTransformation(view.getText(), view)
                : view.getText();
        return text.toString();
    }

    /** Cuántos píxeles de una fila del botón (arriba del texto) son del color dado. */
    private int pixels(int color) {
        Bitmap bitmap = Bitmap.createBitmap(button.getWidth(), button.getHeight(), Bitmap.Config.ARGB_8888);
        button.draw(new Canvas(bitmap));
        int y = button.getHeight() / 5;
        int count = 0;
        for (int x = 0; x < bitmap.getWidth(); x++) {
            if ((bitmap.getPixel(x, y) & 0xFFFFFF) == (color & 0xFFFFFF)) {
                count++;
            }
        }
        return count;
    }

    @Test
    public void laHojaDiceTuTarjetaPeleaYRound() {
        showSheet(1f);
        assertEquals("TU TARJETA", shown(R.id.confirm_title));
        assertEquals("Pelea 4 · Round 2 de 3", shown(R.id.confirm_round));
        assertEquals("ROJA", shown(R.id.confirm_red_label));
        assertEquals("AZUL", shown(R.id.confirm_blue_label));
        assertEquals("10", shown(R.id.confirm_red));
        assertEquals("9", shown(R.id.confirm_blue));
        assertEquals("Diego Ramírez", shown(R.id.confirm_red_name));
        assertEquals("Óscar Villa", shown(R.id.confirm_blue_name));
        assertEquals("MANTÉN PARA ENVIAR", shown(R.id.confirm_send));
        assertEquals("Mantén presionado hasta que la barra se llene. Un toque no envía.", shown(R.id.confirm_help));
        assertEquals(ContextCompat.getColor(activity, R.color.v7_rojo_esquina),
                ((TextView) dialog.findViewById(R.id.confirm_red)).getCurrentTextColor());
        assertEquals(ContextCompat.getColor(activity, R.color.v7_azul_esquina),
                ((TextView) dialog.findViewById(R.id.confirm_blue)).getCurrentTextColor());
    }

    @Test
    public void sinPeleaNiNombresLaHojaDiceSoloElRound() {
        Settings.Global.putFloat(activity.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        dialog = ConfirmSheet.show(activity, 3, 10, 9, sent::incrementAndGet);
        ShadowLooper.idleMainLooper();
        assertEquals("Round 3", shown(R.id.confirm_round));
        assertEquals(View.GONE, dialog.findViewById(R.id.confirm_red_name).getVisibility());
    }

    @Test
    public void laBarraSeLlenaMientrasSeMantiene() {
        showSheet(1f);
        int rojo = ContextCompat.getColor(activity, R.color.v7_rojo_accion);
        int marino = ContextCompat.getColor(activity, R.color.v7_marino);
        assertEquals("en reposo no hay rojo", 0, pixels(rojo));
        assertTrue("en reposo el fondo es marino", pixels(marino) > button.getWidth() * 0.9);
        touch(MotionEvent.ACTION_DOWN);
        advance(HoldToSendButton.HOLD_MS / 2);
        float half = button.getWidth() / 2f;
        assertEquals("a mitad del tiempo la barra va a la mitad", half, button.fillWidth(), button.getWidth() * 0.06f);
        int red = pixels(rojo);
        assertTrue("la parte roja ocupa cerca de la mitad: " + red + " de " + button.getWidth(),
                Math.abs(red - half) < button.getWidth() * 0.08f);
        assertTrue("el resto sigue marino", pixels(marino) > button.getWidth() * 0.35);
        assertEquals("aún no envía", 0, sent.get());
        touch(MotionEvent.ACTION_UP);
        assertEquals("soltar reinicia la barra", 0f, button.fillWidth(), 0f);
        advance(HoldToSendButton.HOLD_MS);
        assertEquals("soltar antes no envía", 0, sent.get());
        touch(MotionEvent.ACTION_DOWN);
        touch(MotionEvent.ACTION_UP);
        advance(HoldToSendButton.HOLD_MS * 2);
        assertEquals("un toque no envía", 0, sent.get());
        touch(MotionEvent.ACTION_DOWN);
        advance(HoldToSendButton.HOLD_MS);
        assertEquals("mantener todo el tiempo envía una vez", 1, sent.get());
        assertFalse(dialog.isShowing());
    }

    @Test
    public void conMovimientoReducidoNoSeAnimaPeroExigeMantener() {
        showSheet(0f);
        int rojo = ContextCompat.getColor(activity, R.color.v7_rojo_accion);
        touch(MotionEvent.ACTION_DOWN);
        advance(HoldToSendButton.HOLD_MS / 2);
        assertEquals("la barra no se anima", 0f, button.fillWidth(), 0f);
        assertEquals("ni un píxel rojo", 0, pixels(rojo));
        touch(MotionEvent.ACTION_UP);
        advance(HoldToSendButton.HOLD_MS);
        assertEquals("soltar antes no envía", 0, sent.get());
        touch(MotionEvent.ACTION_DOWN);
        advance(HoldToSendButton.HOLD_MS - 1);
        assertEquals("exige el tiempo completo", 0, sent.get());
        advance(1);
        assertEquals(1, sent.get());
    }

    @Test
    public void revisarCierraSinEnviar() {
        showSheet(1f);
        assertEquals("Revisar", shown(R.id.confirm_review));
        dialog.findViewById(R.id.confirm_review).performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(dialog.isShowing());
        advance(HoldToSendButton.HOLD_MS * 2);
        assertEquals(0, sent.get());
    }
}
