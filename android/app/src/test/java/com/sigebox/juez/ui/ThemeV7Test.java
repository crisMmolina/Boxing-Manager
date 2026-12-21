package com.sigebox.juez.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.TypedValue;

import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.test.core.app.ApplicationProvider;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * AND-044 (spec 013, docs/design/v7.md §2.1 y §3): los tokens v7 del juez son los de la guía en claro y en
 * oscuro, Montserrat y su licencia van en el APK, y los estilos de cifras usan cifras tabulares. Los recursos se
 * buscan por nombre para que falte uno sea un fallo de la prueba y no de compilación.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class ThemeV7Test {

    /** docs/design/v7.md §2.1, columna «Claro». */
    private static Map<String, String> claro() {
        Map<String, String> t = new LinkedHashMap<>();
        t.put("v7_fondo", "#F3F5F9");
        t.put("v7_superficie", "#FFFFFF");
        t.put("v7_cabecera", "#0A1F44");
        t.put("v7_marino", "#0A1F44");
        t.put("v7_rojo_esquina", "#B22234");
        t.put("v7_rojo_accion", "#B22234");
        t.put("v7_azul_esquina", "#1F4FA8");
        t.put("v7_azul_accion", "#1F4FA8");
        t.put("v7_texto", "#0A1F44");
        t.put("v7_texto_2", "#2E3D5F");
        t.put("v7_sobre", "#FFFFFF");
        t.put("v7_sobre_cabecera", "#FFFFFF");
        t.put("v7_sobre_cabecera_2", "#B9C6DE");
        t.put("v7_linea", "#E5E9EE");
        t.put("v7_campo", "#6B7385");
        t.put("v7_rojo_suave", "#F7E9EA");
        t.put("v7_azul_suave", "#E7EDF7");
        t.put("v7_verde", "#285130");
        t.put("v7_verde_suave", "#E1FAE7");
        t.put("v7_ambar", "#6A421D");
        t.put("v7_ambar_suave", "#FAF2CA");
        t.put("v7_gris", "#475266");
        t.put("v7_gris_suave", "#D7DBE2");
        return t;
    }

    /** docs/design/v7.md §2.1, columna «Oscuro». */
    private static Map<String, String> oscuro() {
        Map<String, String> t = new LinkedHashMap<>();
        t.put("v7_fondo", "#0A1F44");
        t.put("v7_superficie", "#132B52");
        t.put("v7_cabecera", "#061430");
        t.put("v7_marino", "#1D3A6B");
        t.put("v7_rojo_esquina", "#FF7A8A");
        t.put("v7_rojo_accion", "#B22234");
        t.put("v7_azul_esquina", "#8DB4F0");
        t.put("v7_azul_accion", "#1F4FA8");
        t.put("v7_texto", "#F3F5F9");
        t.put("v7_texto_2", "#B9C6DE");
        t.put("v7_sobre", "#F3F5F9");
        t.put("v7_sobre_cabecera", "#F3F5F9");
        t.put("v7_sobre_cabecera_2", "#B9C6DE");
        t.put("v7_linea", "#2A4470");
        t.put("v7_campo", "#8794AD");
        t.put("v7_rojo_suave", "#3B1A23");
        t.put("v7_azul_suave", "#172C4F");
        t.put("v7_verde", "#8EE5AE");
        t.put("v7_verde_suave", "#173A2A");
        t.put("v7_ambar", "#F2CF7A");
        t.put("v7_ambar_suave", "#3D3212");
        t.put("v7_gris", "#C5CCD8");
        t.put("v7_gris_suave", "#252F40");
        return t;
    }

    /** Estilos de texto v7 (§3.2): nombre → fuente esperada. */
    private static final String[][] ESTILOS = {
        {"TextAppearance.Sigebox.V7.Titulo", "montserrat_extrabold"},
        {"TextAppearance.Sigebox.V7.Eyebrow", "montserrat_extrabold"},
        {"TextAppearance.Sigebox.V7.CifraEsquina", "montserrat_extrabold"},
        {"TextAppearance.Sigebox.V7.CifraGrande", "montserrat_extrabold"},
        {"TextAppearance.Sigebox.V7.Boton", "montserrat_extrabold"},
        {"TextAppearance.Sigebox.V7.Nombre", "montserrat_medium"},
        {"TextAppearance.Sigebox.V7.Texto", "montserrat_medium"},
        {"TextAppearance.Sigebox.V7.Leyenda", "montserrat_medium"},
    };

    /** Los números que cambian (§3.1): cifra de esquina y cifra grande, con su tamaño en sp. */
    private static final Object[][] CIFRAS = {
        {"TextAppearance.Sigebox.V7.CifraEsquina", 88f},
        {"TextAppearance.Sigebox.V7.CifraGrande", 48f},
    };

    private static final File FUENTES = new File("src/main/res/font");

    private static Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    private static int id(String name, String type) {
        Context context = context();
        return context.getResources().getIdentifier(name, type, context.getPackageName());
    }

    private static int estilo(String name) {
        int style = id(name, "style");
        return style != 0 ? style : id(name.replace('.', '_'), "style");
    }

    private static void assertTokens(Map<String, String> expected) {
        Context context = context();
        List<String> failures = new ArrayList<>();
        for (Map.Entry<String, String> e : expected.entrySet()) {
            int id = id(e.getKey(), "color");
            if (id == 0) {
                failures.add("falta el token " + e.getKey());
                continue;
            }
            int color = ContextCompat.getColor(context, id);
            String actual = String.format("#%06X", color & 0xFFFFFF);
            if (!e.getValue().equals(actual) || (color >>> 24) != 0xFF) {
                failures.add(e.getKey() + ": " + String.format("#%08X", color) + " en vez de " + e.getValue());
            }
        }
        assertTrue(failures.toString(), failures.isEmpty());
    }

    @Test
    public void tokensV7ClaroComoDesign() {
        assertTokens(claro());
    }

    @Test
    @Config(qualifiers = "+night")
    public void tokensV7OscuroComoDesign() {
        assertTokens(oscuro());
    }

    @Test
    public void montserratYSuLicenciaVanEnElApk() throws IOException {
        Context context = context();
        for (String font : new String[] {"montserrat_extrabold", "montserrat_medium", "montserrat"}) {
            int id = id(font, "font");
            assertTrue("falta la fuente " + font, id != 0);
            assertNotNull("no carga la fuente " + font, ResourcesCompat.getFont(context, id));
        }
        int licencia = id("montserrat_ofl", "raw");
        assertTrue("falta res/raw/montserrat_ofl.txt", licencia != 0);
        String texto;
        try (InputStream in = context.getResources().openRawResource(licencia)) {
            texto = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue("la licencia no es la OFL 1.1", texto.contains("SIL Open Font License, Version 1.1"));
        assertTrue("la licencia no es la de Montserrat", texto.contains("github.com/JulietaUla/Montserrat"));
        for (String[] e : ESTILOS) {
            int style = estilo(e[0]);
            assertTrue("falta el estilo " + e[0], style != 0);
            TypedArray a = context.obtainStyledAttributes(style, new int[] {android.R.attr.fontFamily});
            TypedValue value = new TypedValue();
            boolean found = a.getValue(0, value);
            a.recycle();
            assertTrue(e[0] + " sin fontFamily", found && value.resourceId != 0);
            assertEquals(e[0], e[1], context.getResources().getResourceEntryName(value.resourceId));
        }
    }

    @Test
    public void losNumerosV7UsanCifrasTabulares() throws IOException {
        Context context = context();
        float sp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1, context.getResources().getDisplayMetrics());
        for (Object[] c : CIFRAS) {
            String name = (String) c[0];
            int style = estilo(name);
            assertTrue("falta el estilo " + name, style != 0);
            TypedArray a = context.obtainStyledAttributes(style, new int[] {android.R.attr.fontFeatureSettings});
            String features = a.getString(0);
            a.recycle();
            assertEquals(name + " sin cifras tabulares", "tnum", features);
            TypedArray b = context.obtainStyledAttributes(style, new int[] {android.R.attr.textSize});
            float size = b.getDimension(0, 0);
            b.recycle();
            assertEquals(name + " tamaño", (Float) c[1] * sp, size, 0.5f);
        }
        // «tnum» solo funciona si el TTF trae la característica en su tabla GSUB (§3.1).
        for (String ttf : new String[] {"montserrat_extrabold.ttf", "montserrat_medium.ttf"}) {
            File file = new File(FUENTES, ttf);
            assertTrue("falta " + file, file.isFile());
            assertTrue(ttf + " no trae tnum en GSUB", features(Files.readAllBytes(file.toPath())).contains("tnum"));
        }
    }

    /** Etiquetas de la FeatureList de la tabla GSUB de un TTF (OpenType, tablas big-endian). */
    private static List<String> features(byte[] ttf) {
        ByteBuffer b = ByteBuffer.wrap(ttf);
        List<String> tags = new ArrayList<>();
        int tables = b.getShort(4) & 0xFFFF;
        for (int i = 0; i < tables; i++) {
            int record = 12 + 16 * i;
            String tag = new String(ttf, record, 4, StandardCharsets.US_ASCII);
            if (!tag.equals("GSUB")) {
                continue;
            }
            int gsub = b.getInt(record + 8);
            int list = gsub + (b.getShort(gsub + 6) & 0xFFFF);
            int count = b.getShort(list) & 0xFFFF;
            for (int f = 0; f < count; f++) {
                tags.add(new String(ttf, list + 2 + 6 * f, 4, StandardCharsets.US_ASCII));
            }
        }
        return tags;
    }
}
