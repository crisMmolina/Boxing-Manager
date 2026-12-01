package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import javafx.css.PseudoClass;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

/** DSK-063: con foco, los botones principal y secundario muestran el anillo de 2 px en accent, en los dos temas. */
class FocusRingTest {

    private static final PseudoClass FOCUSED = PseudoClass.getPseudoClass("focused");

    /** Color y grosor del borde de cada botón: [secundario, principal, secundario con foco, principal con foco]. */
    private static List<Object> bordes(Theme.Mode mode) throws Exception {
        return FxTest.onFx(() -> {
            if (Theme.mode() != mode) {
                Theme.toggle();
            }
            var buttons = List.of(Ui.secondary("Esperar"), Ui.primary("Cerrar"), Ui.secondary("Esperar"),
                    Ui.primary("Cerrar"));
            buttons.get(2).pseudoClassStateChanged(FOCUSED, true);
            buttons.get(3).pseudoClassStateChanged(FOCUSED, true);
            var root = new HBox(buttons.toArray(Button[]::new));
            Theme.apply(new Scene(root));
            root.applyCss();
            return buttons.stream().map(b -> b.getBorder().getStrokes().get(0))
                    .<Object>map(s -> List.of(s.getTopStroke(), s.getWidths().getTop())).toList();
        });
    }

    private static Color color(Theme.Mode mode, String token) throws Exception {
        return Color.web(ThemeTest.cssColors(ThemeTest.read(mode.stylesheet())).get(token));
    }

    @Test
    void elAnilloDeFocoEsAccentEnPrincipalYSecundario() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var anillo = List.of(color(mode, "-sg-accent"), 2.0);
            var bordes = bordes(mode);
            assertEquals(anillo, bordes.get(2), "secundario con foco, tema " + mode);
            assertEquals(anillo, bordes.get(3), "principal con foco, tema " + mode);
        }
    }

    @Test
    void sinFocoElBordeDelSecundarioNoCambia() throws Exception {
        for (var mode : Theme.Mode.values()) {
            assertEquals(List.of(color(mode, "-sg-field-border"), 1.0), bordes(mode).get(0), "tema " + mode);
        }
    }
}
