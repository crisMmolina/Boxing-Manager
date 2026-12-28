package com.sigebox.juez.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.sigebox.juez.R;
import com.sigebox.juez.terms.TermsActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** AND-057 (spec 014 §E): el logo elegido en DSN-012, la careta, en el ícono, el arranque y la barra superior. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w360dp-h740dp-xhdpi")
public class MarcaNuevaJuezTest {

    private static final File RES = new File("src/main/res");
    private static final File ELEGIDO = new File("../../docs/design/logo/opciones/elegido.svg");

    private static String leer(File archivo) throws IOException {
        return new String(Files.readAllBytes(archivo.toPath()), StandardCharsets.UTF_8);
    }

    /** Las cuatro piezas del dibujo elegido: id → trazo. */
    private static Map<String, String> piezas() throws IOException {
        Map<String, String> piezas = new LinkedHashMap<>();
        Matcher m = Pattern.compile("<path id=\"([^\"]+)\"[^>]* d=\"([^\"]+)\"").matcher(leer(ELEGIDO));
        while (m.find()) {
            piezas.put(m.group(1), m.group(2));
        }
        assertEquals("casco, frente y dos pómulos", 4, piezas.size());
        return piezas;
    }

    private static void assertPieza(String archivo, String pieza, String color) throws IOException {
        String trazo = piezas().get(pieza);
        String xml = leer(new File(RES, archivo));
        assertTrue(archivo + " lleva «" + pieza + "» en " + color, Pattern.compile("android:fillColor=\""
                + Pattern.quote(color) + "\"\\s+android:pathData=\"" + Pattern.quote(trazo) + "\"").matcher(xml).find());
    }

    private static void assertCareta(String archivo, String casco, String rojo, String azul) throws IOException {
        assertPieza(archivo, "casco", casco);
        assertPieza(archivo, "frente", casco);
        assertPieza(archivo, "pomulo-rojo", rojo);
        assertPieza(archivo, "pomulo-azul", azul);
        assertEquals(archivo + " no lleva nada más", 4, leer(new File(RES, archivo)).split("<path").length - 1);
    }

    private static Activity terminos() {
        return Robolectric.buildActivity(TermsActivity.class).setup().get();
    }

    private static String hex(Context context, int color) {
        return String.format("#%06X", ContextCompat.getColor(context, color) & 0xFFFFFF);
    }

    @Test
    public void elIconoYElArranqueUsanElDibujoElegido() throws IOException {
        assertCareta("drawable/ic_launcher_foreground.xml", "#FFFFFF", "#FFFFFF", "#0A1F44");
        assertCareta("drawable/splash.xml", "@color/v7_texto", "@color/v7_rojo_esquina", "@color/v7_azul_esquina");
        assertCareta("drawable/logo_v7.xml", "@color/v7_sobre_cabecera", "@color/logo_careta_roja",
                "@color/logo_careta_azul");
        for (String icono : new String[] {"mipmap-anydpi/ic_launcher.xml", "mipmap-anydpi/ic_launcher_round.xml"}) {
            assertTrue(icono + ": el monocromo es el mismo dibujo", leer(new File(RES, icono))
                    .contains("<monochrome android:drawable=\"@drawable/ic_launcher_foreground\""));
        }
    }

    /** Sobre la cabecera marino el logo no cambia con el tema: siempre los tonos claros de DSN-012. */
    @Test
    @Config(qualifiers = "+night")
    public void losPomulosDeLaBarraSonLosClarosTambienDeNoche() {
        Activity activity = terminos();
        assertEquals("#FF7A8A", hex(activity, R.color.logo_careta_roja));
        assertEquals("#8DB4F0", hex(activity, R.color.logo_careta_azul));
    }

    @Test
    public void elIconoCabeEnElCirculoSeguro() {
        Drawable frente = ((AdaptiveIconDrawable) terminos().getDrawable(R.mipmap.ic_launcher)).getForeground();
        int lado = 432; // 108 dp a 4 px
        Bitmap bitmap = pintar(frente, lado);
        double lejos = 0;
        int pintados = 0;
        for (int y = 0; y < lado; y++) {
            for (int x = 0; x < lado; x++) {
                if (Color.alpha(bitmap.getPixel(x, y)) > 0) {
                    pintados++;
                    lejos = Math.max(lejos, Math.hypot(x + 0.5 - lado / 2.0, y + 0.5 - lado / 2.0) * 108 / lado);
                }
            }
        }
        assertTrue("se dibuja", pintados > 0);
        assertTrue("ninguna máscara lo recorta (radio 33): " + lejos, lejos <= 33);
        assertTrue("se ve grande en el ícono: " + lejos, lejos >= 24);
    }

    @Test
    public void laBarraSuperiorNoSeDescuadraConElLogo() throws IOException {
        for (float letra : new float[] {1f, 1.3f, 2f}) {
            RuntimeEnvironment.setFontScale(letra);
            Activity activity = terminos();
            ViewGroup barra = barra(activity);
            View logo = barra.getChildAt(0);
            TextView marca = (TextView) barra.getChildAt(1);
            View chip = barra.findViewById(R.id.top_pill);
            String donde = "letra " + letra;
            assertEquals(donde + ": el logo mide 28 dp", px(activity, 28), logo.getWidth());
            assertEquals(donde + ": el logo es cuadrado", logo.getWidth(), logo.getHeight());
            assertTrue(donde + ": el logo entero dentro de la barra",
                    logo.getTop() >= 0 && logo.getBottom() <= barra.getHeight());
            assertEquals(donde + ": la marca va a 10 dp del logo", px(activity, 10), marca.getLeft() - logo.getRight());
            assertEquals(donde + ": la marca en una línea", 1, marca.getLineCount());
            assertTrue(donde + ": la marca completa", marca.getWidth() >= marca.getLayout().getLineWidth(0));
            assertTrue(donde + ": el estado no se encima", chip.getLeft() >= marca.getRight());
            assertEquals(donde + ": el estado mide 32 dp", px(activity, 32), chip.getWidth());
            assertTrue(donde + ": el estado no se sale", chip.getRight() <= barra.getWidth());
        }
        RuntimeEnvironment.setFontScale(1f);
        assertPieza("drawable/logo_v7.xml", "casco", "@color/v7_sobre_cabecera");
    }

    /** Capturas del ícono (círculo, cuadro redondeado y 48 px), el arranque y la barra; solo con la variable. */
    @Test
    public void capturasDeLaMarca() throws IOException {
        String carpeta = System.getenv("SIGEBOX_SCREENSHOTS");
        assumeTrue(carpeta != null && !carpeta.isEmpty());
        for (String tema : new String[] {"claro", "oscuro"}) {
            RuntimeEnvironment.setQualifiers(tema.equals("oscuro") ? "+night" : "+notnight");
            Activity activity = terminos();
            guardar(carpeta, "icono-circulo-" + tema, icono(activity, 432, true));
            guardar(carpeta, "icono-cuadro-" + tema, icono(activity, 432, false));
            guardar(carpeta, "icono-48px-" + tema, icono(activity, 48, true));
            Context arranque = new ContextThemeWrapper(activity.getApplicationContext(), R.style.Theme_Sigebox_Splash);
            Drawable splash = arranque.getDrawable(R.drawable.splash);
            Bitmap pantalla = Bitmap.createBitmap(720, 1480, Bitmap.Config.ARGB_8888);
            splash.setBounds(0, 0, 720, 1480);
            splash.draw(new Canvas(pantalla));
            guardar(carpeta, "arranque-" + tema, pantalla);
            for (float letra : new float[] {1f, 2f}) {
                RuntimeEnvironment.setFontScale(letra);
                ViewGroup barra = barra(terminos());
                Bitmap foto = Bitmap.createBitmap(barra.getWidth(), barra.getHeight(), Bitmap.Config.ARGB_8888);
                barra.draw(new Canvas(foto));
                guardar(carpeta, "barra-letra-" + (int) letra + "x-" + tema, foto);
            }
            RuntimeEnvironment.setFontScale(1f);
        }
    }

    private static ViewGroup barra(Activity activity) {
        LinearLayout pantalla = new LinearLayout(activity);
        pantalla.setOrientation(LinearLayout.VERTICAL);
        int margen = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        pantalla.setPadding(margen, margen, margen, margen);
        LayoutInflater.from(activity).inflate(R.layout.view_top_bar, pantalla, true);
        TopBar.bind(pantalla, true, "Juez 2");
        pantalla.measure(View.MeasureSpec.makeMeasureSpec(px(activity, 360), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        pantalla.layout(0, 0, pantalla.getMeasuredWidth(), pantalla.getMeasuredHeight());
        return pantalla.findViewById(R.id.top_bar);
    }

    private static Bitmap pintar(Drawable dibujo, int lado) {
        Bitmap bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888);
        dibujo.setBounds(0, 0, lado, lado);
        dibujo.draw(new Canvas(bitmap));
        return bitmap;
    }

    /** El ícono como lo recorta el teléfono: se ven los 72 dp del centro de los 108. */
    private static Bitmap icono(Activity activity, int lado, boolean circulo) {
        AdaptiveIconDrawable icono = (AdaptiveIconDrawable) activity.getDrawable(R.mipmap.ic_launcher);
        Bitmap bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Path mascara = new Path();
        if (circulo) {
            mascara.addCircle(lado / 2f, lado / 2f, lado / 2f, Path.Direction.CW);
        } else {
            mascara.addRoundRect(0, 0, lado, lado, lado / 5f, lado / 5f, Path.Direction.CW);
        }
        canvas.clipPath(mascara);
        for (Drawable capa : new Drawable[] {icono.getBackground(), icono.getForeground()}) {
            capa.setBounds(-lado / 4, -lado / 4, lado + lado / 4, lado + lado / 4);
            capa.draw(canvas);
        }
        return bitmap;
    }

    private static int px(Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    private static void guardar(String carpeta, String nombre, Bitmap bitmap) throws IOException {
        File dir = new File(carpeta);
        assertFalse("no se pudo crear " + dir, !dir.isDirectory() && !dir.mkdirs());
        try (FileOutputStream out = new FileOutputStream(new File(dir, nombre + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
