package com.sigebox.juez.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import com.sigebox.juez.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/**
 * AND-041 (DESIGN.md §5.8 y §9): el chip «Sin conexión» mide 28 dp pero se toca en 48 dp; el «?» de la barra
 * mide 48 dp y TalkBack lo lee «Ayuda de conexión».
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class ConnectionChipTouchTest {

    private Activity activity;
    private View bar;
    private ConnectionChip chip;
    private int opened;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.Theme_Sigebox);
        FrameLayout root = new FrameLayout(activity);
        bar = LayoutInflater.from(activity).inflate(R.layout.view_top_bar, root, false);
        root.addView(bar);
        activity.setContentView(root);
        chip = bar.findViewById(R.id.top_pill);
        TopBar.bind(bar, false, "Juez 2");
        chip.setOnHelpListener(v -> opened++);
        ShadowLooper.idleMainLooper();
    }

    private int px(int dp) {
        return Math.round(dp * activity.getResources().getDisplayMetrics().density);
    }

    private void tap(float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(now, now + 20, MotionEvent.ACTION_UP, x, y, 0);
        bar.dispatchTouchEvent(down);
        bar.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void sinConexionElChipSeTocaEn48dp() {
        assertTrue("el chip está medido", chip.getHeight() > 0 && chip.getHeight() < px(48));
        float x = chip.getLeft() + chip.getWidth() / 2f;

        tap(x, chip.getTop() - px(8));
        assertEquals("8 dp arriba del chip también abre la ayuda", 1, opened);
        tap(x, chip.getBottom() + px(8));
        assertEquals("8 dp abajo del chip también abre la ayuda", 2, opened);
    }

    @Test
    public void conectadoElChipNoSeToca() {
        chip.setConnected(true);
        ShadowLooper.idleMainLooper();
        tap(chip.getLeft() + chip.getWidth() / 2f, chip.getTop() - px(8));
        assertEquals(0, opened);
        assertFalse(chip.isClickable());
    }

    @Test
    public void elSignoDeLaBarraMide48dpYTalkBackLoLee() {
        View help = bar.findViewById(R.id.top_help);
        assertEquals(px(48), help.getWidth());
        assertEquals(px(48), help.getHeight());
        assertEquals(activity.getString(R.string.help_a11y), String.valueOf(help.getContentDescription()));
        assertTrue(help.hasOnClickListeners());
    }
}
