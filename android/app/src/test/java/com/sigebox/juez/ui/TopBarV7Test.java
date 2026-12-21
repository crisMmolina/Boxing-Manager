package com.sigebox.juez.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.sigebox.juez.R;
import com.sigebox.juez.terms.TermsActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/**
 * AND-045 (spec 013 §Inventario, docs/design/v7.md §4 y §5.7): la barra superior v7 es marino con el logo
 * (el ring dibujado) y «BOX JUEZ» en Montserrat ExtraBold sin inclinar. Unido muestra «JUEZ N», el estado de
 * conexión como ícono sin texto (verde, ámbar o gris) y el «?». El ícono de la app es el ring blanco sobre rojo.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-xxhdpi")
public class TopBarV7Test {

    private static final File RES = new File("src/main/res");

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(new File(RES, path).toPath()), StandardCharsets.UTF_8);
    }

    private static Activity terms() {
        return Robolectric.buildActivity(TermsActivity.class).setup().get();
    }

    /** La barra completa como en las pantallas: dentro del margen, con sus márgenes negativos. */
    private static LinearLayout screenWithBar(Activity activity) {
        LinearLayout screen = new LinearLayout(activity);
        screen.setOrientation(LinearLayout.VERTICAL);
        int margin = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        screen.setPadding(margin, margin, margin, margin);
        screen.setClipToPadding(false);
        LayoutInflater.from(activity).inflate(R.layout.view_top_bar, screen, true);
        return screen;
    }

    private static void layout(View screen, int widthDp) {
        int width = Math.round(widthDp * screen.getResources().getDisplayMetrics().density);
        screen.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        screen.layout(0, 0, width, screen.getMeasuredHeight());
    }

    private static int color(Activity activity, int id) {
        return ContextCompat.getColor(activity, id);
    }

    private static int px(Activity activity, int dp) {
        return Math.round(dp * activity.getResources().getDisplayMetrics().density);
    }

    private static String shown(TextView text) {
        CharSequence value = text.getText();
        if (text.getTransformationMethod() != null) {
            value = text.getTransformationMethod().getTransformation(value, text);
        }
        return value.toString();
    }

    private static void assertBrandBar(Activity activity, ViewGroup bar) {
        assertTrue("barra marino (v7_cabecera)", bar.getBackground() instanceof ColorDrawable);
        assertEquals(color(activity, R.color.v7_cabecera), ((ColorDrawable) bar.getBackground()).getColor());
        assertTrue("el logo va primero", bar.getChildAt(0) instanceof ImageView);
        Drawable logo = ((ImageView) bar.getChildAt(0)).getDrawable();
        assertNotNull(logo);
        assertEquals("el logo es logo_v7", R.drawable.logo_v7, shadowOf(logo).getCreatedFromResId());
        TextView brand = (TextView) bar.getChildAt(1);
        assertEquals("BOX JUEZ", shown(brand));
        assertEquals(View.VISIBLE, brand.getVisibility());
        assertEquals("blanco sobre la cabecera", color(activity, R.color.v7_sobre_cabecera),
                brand.getCurrentTextColor());
    }

    @Test
    public void sinUnirseLaBarraLlevaElLogoYBoxJuez() {
        // Antes de empezar (solo marca).
        Activity activity = terms();
        assertBrandBar(activity, activity.findViewById(R.id.top_bar));

        // Unirse: la barra completa, todavía sin juez.
        LinearLayout screen = screenWithBar(activity);
        TopBar.bind(screen, false, activity.getString(R.string.status_disconnected));
        layout(screen, 390);
        ViewGroup bar = screen.findViewById(R.id.top_bar);
        assertBrandBar(activity, bar);
        assertEquals("sin juez no hay «JUEZ N»", View.GONE, bar.findViewById(R.id.top_judge).getVisibility());
        assertTrue("el logo mide al menos 24 dp (v7 §4.1)", bar.getChildAt(0).getHeight() >= px(activity, 24));
    }

    @Test
    public void unidoLaBarraDiceJuezNConIconoDeConexionSinTexto() {
        Activity activity = terms();
        LinearLayout screen = screenWithBar(activity);
        ViewGroup bar = screen.findViewById(R.id.top_bar);
        ConnectionChip chip = bar.findViewById(R.id.top_pill);

        Object[][] states = {
            {TopBar.Estado.CONECTADO, R.drawable.ic_wifi, R.color.v7_verde, R.color.v7_verde_suave,
                R.string.a11y_connected},
            {TopBar.Estado.ESPERANDO, R.drawable.ic_clock, R.color.v7_ambar, R.color.v7_ambar_suave,
                R.string.status_waiting_approval},
            {TopBar.Estado.SIN_CONEXION, R.drawable.ic_wifi_off, R.color.v7_gris, R.color.v7_gris_suave,
                R.string.a11y_disconnected},
        };
        for (Object[] state : states) {
            TopBar.Estado estado = (TopBar.Estado) state[0];
            TopBar.bind(screen, estado, "Juez 2");
            layout(screen, 390);

            TextView judge = bar.findViewById(R.id.top_judge);
            assertEquals(estado + ": JUEZ N visible", View.VISIBLE, judge.getVisibility());
            assertEquals(estado + ": en mayúsculas", "JUEZ 2", shown(judge));
            assertTrue(estado + ": «JUEZ 2» se lee completo", judge.getWidth()
                    >= judge.getPaint().measureText("JUEZ 2") + judge.getPaddingStart() + judge.getPaddingEnd());

            // El estado es un ícono: ningún texto visible dentro del chip.
            for (int i = 0; i < chip.getChildCount(); i++) {
                View child = chip.getChildAt(i);
                if (child instanceof TextView && child.getVisibility() == View.VISIBLE) {
                    throw new AssertionError(estado + ": el chip muestra texto «" + ((TextView) child).getText() + "»");
                }
            }
            assertEquals(estado + ": el punto viejo no se ve", View.GONE, chip.dot().getVisibility());
            ImageView icon = chip.findViewById(R.id.top_conn_icon);
            assertNotNull(estado + ": ícono de conexión", icon);
            assertEquals(View.VISIBLE, icon.getVisibility());
            assertEquals(estado + ": ícono", (int) state[1], shadowOf(icon.getDrawable()).getCreatedFromResId());
            ColorStateList tint = icon.getImageTintList();
            assertNotNull(estado + ": ícono teñido", tint);
            assertEquals(estado + ": color del ícono", color(activity, (int) state[2]), tint.getDefaultColor());
            ColorStateList soft = chip.getBackgroundTintList();
            assertNotNull(estado + ": fondo suave", soft);
            assertEquals(estado + ": color suave", color(activity, (int) state[3]), soft.getDefaultColor());
            assertEquals(estado + ": círculo de 32 dp (v7 §5.7)", px(activity, 32), chip.getWidth());
            // 31 dp de alto y no 32: ConnectionChip agranda el toque a 48 dp con (48 − alto + 1) / 2 por lado, y
            // ConnectionChipTouchTest toca 8 dp debajo; a 32 dp ese toque cae justo en el borde. 1 dp no se ve.
            assertEquals(estado + ": círculo de 32 dp (v7 §5.7)", px(activity, 31), chip.getHeight());
            String a11y = String.valueOf(chip.getContentDescription());
            assertTrue(estado + ": TalkBack dice el estado: " + a11y, a11y.toLowerCase(java.util.Locale.ROOT)
                    .contains(activity.getString((int) state[4]).toLowerCase(java.util.Locale.ROOT)));

            View help = bar.findViewById(R.id.top_help);
            assertNotNull(estado + ": el «?» sigue", help);
            assertEquals(View.VISIBLE, help.getVisibility());
        }
    }

    @Test
    public void elIconoDeLaAppEsElRingSobreRojo() throws IOException {
        String background = read("drawable/ic_launcher_background.xml");
        assertTrue("fondo rojo esquina #B22234", background.contains("android:fillColor=\"#B22234\""));
        assertFalse("sin el filete dorado anterior", background.contains("#C9A35E"));

        String foreground = read("drawable/ic_launcher_foreground.xml");
        assertTrue("lienzo adaptable de 108", foreground.contains("android:viewportWidth=\"108\""));
        // Los trazos de docs/design/logo/box-juez-icono.svg, tal cual.
        assertTrue("ring blanco", foreground.contains(
                "M38 35.5L70 35.5C71.38 35.5 72.5 36.62 72.5 38L72.5 70"));
        assertTrue("punto superior blanco", foreground.contains("M37 32C39.76 32 42 34.24 42 37"));
        assertTrue("punto inferior marino", foreground.contains("M71 66C73.76 66 76 68.24 76 71"));
        assertTrue("blanco", foreground.contains("android:fillColor=\"#FFFFFF\""));
        assertTrue("marino", foreground.contains("android:fillColor=\"#0A1F44\""));
        assertFalse("sin los guantes", foreground.contains("logo_negro"));

        for (String icon : new String[] {"mipmap-anydpi/ic_launcher.xml", "mipmap-anydpi/ic_launcher_round.xml"}) {
            String text = read(icon);
            assertTrue(icon, text.contains("@drawable/ic_launcher_background"));
            assertTrue(icon, text.contains("@drawable/ic_launcher_foreground"));
        }

        // Y se carga como ícono adaptable.
        Activity activity = terms();
        assertNotNull(ContextCompat.getDrawable(activity, R.mipmap.ic_launcher));
        assertNotNull(ContextCompat.getDrawable(activity, R.mipmap.ic_launcher_round));
    }

    @Test
    public void laMarcaEsUnDibujoNoTextoEnCursiva() throws IOException {
        String logo = read("drawable/logo_v7.xml");
        assertTrue("logo_v7 es un vector", logo.contains("<vector"));
        // El ring de docs/design/logo/sigebox-sobre-marino.svg (cuerdas, esquina roja y esquina azul).
        assertTrue("cuerdas", logo.contains("M5 5L48 5L48 48L5 48Z"));
        assertTrue("esquina roja", logo.contains("@color/v7_rojo_accion"));
        assertTrue("esquina azul", logo.contains("@color/v7_azul_accion"));

        Activity activity = terms();
        LinearLayout screen = screenWithBar(activity);
        TopBar.bind(screen, true, "Juez 2");
        layout(screen, 390);
        ViewGroup[] bars = {activity.findViewById(R.id.top_bar), screen.findViewById(R.id.top_bar)};
        for (ViewGroup bar : bars) {
            TextView brand = (TextView) bar.getChildAt(1);
            assertFalse("la marca ya no es BrandText (inclinada)", brand instanceof BrandText);
            assertEquals("sin inclinación", 0f, brand.getPaint().getTextSkewX(), 0f);
            Typeface face = brand.getTypeface();
            assertFalse("sin cursiva", face != null && face.isItalic());
            assertEquals("Montserrat ExtraBold",
                    androidx.core.content.res.ResourcesCompat.getFont(activity, R.font.montserrat_extrabold), face);
            assertEquals("la marca no se lee dos veces", View.IMPORTANT_FOR_ACCESSIBILITY_NO,
                    bar.getChildAt(0).getImportantForAccessibility());
        }
    }

    /** Capturas de la barra (claro y oscuro, conectado y sin conexión), solo con {@code SIGEBOX_SCREENSHOTS}. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w390dp-h844dp-port-xxhdpi")
    public void capturas() throws IOException {
        String dir = System.getenv("SIGEBOX_SCREENSHOTS");
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", dir != null && !dir.isEmpty());
        for (String theme : new String[] {"claro", "oscuro"}) {
            RuntimeEnvironment.setQualifiers(theme.equals("oscuro") ? "+night" : "+notnight");
            Activity activity = terms();
            shot(dir, "barra-marca-" + theme, activity.findViewById(R.id.top_bar).getRootView(), 390, 844);
            Object[][] states = {
                {"conectado", TopBar.Estado.CONECTADO, "Juez 2"},
                {"esperando", TopBar.Estado.ESPERANDO, "Juez 2"},
                {"sin-conexion", TopBar.Estado.SIN_CONEXION, "Juez 2"},
                {"sin-unirse", TopBar.Estado.SIN_CONEXION, activity.getString(R.string.status_disconnected)},
            };
            for (Object[] state : states) {
                LinearLayout screen = screenWithBar(activity);
                screen.setBackgroundColor(color(activity, R.color.v7_fondo));
                TopBar.bind(screen, (TopBar.Estado) state[1], (String) state[2]);
                shot(dir, "barra-" + state[0] + "-" + theme, screen, 390, 0);
            }
        }
    }

    private static void shot(String dir, String name, View view, int widthDp, int heightDp) throws IOException {
        float density = view.getResources().getDisplayMetrics().density;
        int width = Math.round(widthDp * density);
        int heightSpec = heightDp == 0
                ? View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                : View.MeasureSpec.makeMeasureSpec(Math.round(heightDp * density), View.MeasureSpec.EXACTLY);
        if (view.getWidth() != width || heightDp == 0) {
            view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), heightSpec);
            view.layout(0, 0, width, view.getMeasuredHeight());
        }
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        File out = new File(dir);
        out.mkdirs();
        try (FileOutputStream stream = new FileOutputStream(new File(out, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
        }
    }
}
