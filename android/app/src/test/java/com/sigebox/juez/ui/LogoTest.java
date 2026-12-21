package com.sigebox.juez.ui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;

/**
 * DESIGN.md v4 §4: la carga dibuja el logo con los tokens logo_*, no con colores del framework. El ícono de la app es
 * el de la v7 (AND-045).
 */
public class LogoTest {

    private static final File DRAWABLE = new File("src/main/res/drawable");

    private static String read(String name) throws IOException {
        return new String(Files.readAllBytes(new File(DRAWABLE, name).toPath()), StandardCharsets.UTF_8);
    }

    private static void assertUsesLogoTokens(String name) throws IOException {
        String text = read(name);
        assertFalse(name + " usa colores del framework", text.contains("@android:color/"));
        for (String token : new String[] {"@color/logo_negro", "@color/logo_rojo", "@color/logo_claro"}) {
            assertTrue(name + " no usa " + token, text.contains(token));
        }
    }

    @Test
    public void laCargaUsaLosTokensDelLogo() throws IOException {
        assertUsesLogoTokens("splash.xml");
    }

    @Test
    public void laBarraUsaLosTokensDelLogo() throws IOException {
        assertUsesLogoTokens("logo.xml");
    }

    /** AND-045 (spec 013, v7 §4.2): el ícono ya no son los guantes sobre negro: es el ring blanco sobre rojo. */
    @Test
    public void elIconoEsElRingBlancoSobreRojo() throws IOException {
        String foreground = read("ic_launcher_foreground.xml");
        assertFalse("sin los guantes", foreground.contains("@color/logo_negro"));
        assertTrue("ring blanco", foreground.contains("android:fillColor=\"#FFFFFF\""));
        assertTrue("punto marino", foreground.contains("android:fillColor=\"#0A1F44\""));
        String background = read("ic_launcher_background.xml");
        assertTrue("fondo rojo esquina", background.contains("android:fillColor=\"#B22234\""));
        assertFalse("sin el filete dorado", background.contains("#C9A35E"));
    }
}
