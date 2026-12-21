package com.sigebox.central.ui.theme;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

/**
 * Número de la v7 (docs/design/v7.md §3.1 y §5.4): Montserrat ExtraBold con cifras de ancho fijo. JavaFX no tiene
 * {@code font-feature-settings} ({@code tnum}), así que cada carácter va en su propia celda: las cifras ocupan el ancho
 * de la más ancha («0» a «9») y el resto de los caracteres (« », «/», «:», «−») su ancho natural. Así «1» y «8» miden
 * lo mismo y el número no baila al cambiar.
 *
 * <p>La familia y el tamaño van en el estilo de cada celda; el color lo pone la hoja de la pantalla con
 * {@code .cifra .cifra-celda { -fx-text-fill: ...; }} (por ejemplo, el color de la esquina).
 */
public final class Cifra extends HBox {

    /** Familia de Montserrat ExtraBold, empaquetada en {@link Theme#FONTS}. */
    public static final String FAMILIA = "Montserrat ExtraBold";

    private static final Map<Double, Double> CELDAS = new HashMap<>();

    private final double size;
    private final double celda;
    private String text = "";

    /** Número de {@code size} px; {@code texto} puede llevar separadores («2/3», «2:1», «592 017»). */
    public Cifra(String texto, double size) {
        this.size = size;
        this.celda = anchoDeCelda(size);
        getStyleClass().add("cifra");
        setAlignment(Pos.CENTER_LEFT);
        setFillHeight(false);
        setAccessibleRole(AccessibleRole.TEXT);
        setText(texto);
    }

    /** Ancho de la celda de una cifra a {@code size} px: el de la cifra más ancha de Montserrat ExtraBold. */
    public static double anchoDeCelda(double size) {
        synchronized (CELDAS) {
            return CELDAS.computeIfAbsent(size, s -> {
                var font = Font.font(FAMILIA, s);
                var max = 0.0;
                for (char c = '0'; c <= '9'; c++) {
                    max = Math.max(max, ancho(String.valueOf(c), font));
                }
                return Math.ceil(max);
            });
        }
    }

    private static double ancho(String s, Font font) {
        var t = new Text(s);
        t.setFont(font);
        return t.getLayoutBounds().getWidth();
    }

    /** Cambia el número; las celdas se rehacen y cada cifra conserva el mismo ancho. */
    public void setText(String texto) {
        text = texto == null ? "" : texto;
        setAccessibleText(text);
        var estilo = String.format(Locale.ROOT, "-fx-font-family: \"%s\"; -fx-font-size: %.1fpx; -fx-padding: 0;",
                FAMILIA, size);
        var font = Font.font(FAMILIA, size);
        getChildren().clear();
        for (int i = 0; i < text.length(); i++) {
            var ch = String.valueOf(text.charAt(i));
            var label = new Label(ch);
            label.getStyleClass().add("cifra-celda");
            label.setStyle(estilo);
            label.setAlignment(Pos.CENTER);
            label.setFocusTraversable(false);
            double w = Character.isDigit(text.charAt(i)) ? celda : Math.ceil(ancho(ch, font));
            label.setMinWidth(w);
            label.setPrefWidth(w);
            label.setMaxWidth(w);
            getChildren().add(label);
        }
    }

    public String getText() {
        return text;
    }

    /** Tamaño de la cifra en px. */
    public double size() {
        return size;
    }
}
