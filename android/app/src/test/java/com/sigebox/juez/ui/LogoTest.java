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

    private static void assertUsesLogoTokens(String name, String... tokens) throws IOException {
        String text = read(name);
        assertFalse(name + " usa colores del framework", text.contains("@android:color/"));
        for (String token : tokens) {
            assertTrue(name + " no usa " + token, text.contains(token));
        }
        for (String guantes : new String[] {"@color/logo_negro", "@color/logo_rojo", "@color/logo_claro"}) {
            assertFalse(name + " todavía pinta los guantes: " + guantes, text.contains(guantes));
        }
    }

    @Test
    public void laCargaUsaLosTokensDelLogo() throws IOException {
        assertUsesLogoTokens("splash.xml", "@color/v7_fondo", "@color/v7_texto", "@color/v7_rojo_esquina",
                "@color/v7_azul_esquina");
    }

    @Test
    public void laBarraUsaLosTokensDelLogo() throws IOException {
        assertUsesLogoTokens("logo_v7.xml", "@color/v7_sobre_cabecera", "@color/logo_careta_roja",
                "@color/logo_careta_azul");
        assertFalse("los guantes ya no están en la app", new File(DRAWABLE, "logo.xml").exists());
    }

    /** AND-057 (DSN-012): el ícono es la careta blanca, con el pómulo derecho marino, sobre rojo. */
    @Test
    public void elIconoEsLaCaretaBlancaSobreRojo() throws IOException {
        String foreground = read("ic_launcher_foreground.xml");
        assertFalse("sin los guantes", foreground.contains("@color/logo_negro"));
        assertTrue("careta blanca", foreground.contains("android:fillColor=\"#FFFFFF\""));
        assertTrue("pómulo marino", foreground.contains("android:fillColor=\"#0A1F44\""));
        String background = read("ic_launcher_background.xml");
        assertTrue("fondo rojo esquina", background.contains("android:fillColor=\"#B22234\""));
        assertFalse("sin el filete dorado", background.contains("#C9A35E"));
    }
}
