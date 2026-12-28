package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.regex.Pattern;
import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import org.junit.jupiter.api.Test;

/** DSK-050: en el tema oscuro el texto secundario se lee (blanco, no gris) y el logo se ve sobre negro. */
class DarkContrastTest {

    private static final List<String> TEXT = List.of("-sg-ink-2", "-sg-ink-3", "-sg-nav-ink", "-sg-nav-ink-dim", "-sg-on-bar-2");
    private static final List<String> V5 = List.of(
            "/com/sigebox/central/v5-envivo.css", "/com/sigebox/central/v5-evento.css",
            "/com/sigebox/central/v5-resultado.css", "/com/sigebox/central/v5-shell.css");
    private static final Pattern LITERAL = Pattern.compile("#[0-9A-Fa-f]{3,8}\\b|rgba?\\(");

    @Test
    void textoSecundarioOscuroLlegaASieteAUno() throws Exception {
        var colors = ThemeTest.cssColors(ThemeTest.read(Theme.Mode.DARK.stylesheet()));
        for (var fg : TEXT) {
            for (var bg : List.of("-sg-bg", "-sg-surface")) {
                assertNotNull(colors.get(fg), fg);
                double c = ThemeTest.contrast(colors.get(fg), colors.get(bg));
                assertTrue(c >= 7.0, fg + " sobre " + bg + " = " + c);
            }
        }
    }

    @Test
    void hojasV5NoFijanColores() throws Exception {
        for (var r : V5) {
            var m = LITERAL.matcher(ThemeTest.read(r));
            boolean found = m.find();
            assertFalse(found, r + " fija un color: " + (found ? m.group() : ""));
        }
    }

    @Test
    void logoOscuroSeVeSobreNegro() throws Exception {
        for (var pieza : logoEn(Theme.Mode.DARK)) {
            for (var bg : List.of("#0A0A09", "#0E0E0C")) {
                var tono = hex((Color) pieza.getFill());
                double c = ThemeTest.contrast(tono, bg);
                assertTrue(c >= 3.0, pieza.getUserData() + " queda en " + tono + " sobre " + bg + " = " + c);
            }
        }
    }

    @Test
    void logoClaroNoCambia() throws Exception {
        for (var pieza : logoEn(Theme.Mode.LIGHT)) {
            assertEquals(Color.web((String) pieza.getUserData()), pieza.getFill());
        }
    }

    /** Las seis piezas del logo dibujado (cuatro de la careta, SIGE y BOX), ya recoloreadas para {@code modo}. */
    private static List<SVGPath> logoEn(Theme.Mode modo) throws Exception {
        var piezas = FxTest.onFx(() -> {
            var raiz = new Group(Logo.sigebox(28));
            // Pasa antes por el otro tema: así «no cambia nada» no puede dar verde.
            Logo.recolor(raiz, modo == Theme.Mode.DARK ? Theme.Mode.LIGHT : Theme.Mode.DARK);
            Logo.recolor(raiz, modo);
            return raiz.lookupAll("*").stream().filter(SVGPath.class::isInstance).map(SVGPath.class::cast).toList();
        });
        assertEquals(6, piezas.size(), "piezas del logo");
        return piezas;
    }

    private static String hex(Color c) {
        return String.format("#%02X%02X%02X", Math.round(c.getRed() * 255), Math.round(c.getGreen() * 255),
                Math.round(c.getBlue() * 255));
    }
}
