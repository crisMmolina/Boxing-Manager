package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** DSK-060: fichas iguales que llenan el ancho y bajan de línea cuando no caben. */
class TilesTest {

    private static final double ALTO = 94;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    private static Tiles fichas(int n) {
        var t = new Tiles(240, 12);
        for (int i = 0; i < n; i++) {
            var r = new Region();
            r.setPrefHeight(ALTO);
            r.setMaxWidth(Double.MAX_VALUE);
            t.getChildren().add(r);
        }
        return t;
    }

    /** "x,y ancho" de cada ficha tras acomodarlas en {@code width}. */
    private static List<String> acomodo(Tiles t, double width) throws Exception {
        return FxTest.onFx(() -> {
            t.resize(width, t.prefHeight(width));
            t.layout();
            return t.getChildren().stream().map(c -> (int) c.getLayoutX() + "," + (int) c.getLayoutY() + " "
                    + (int) c.getLayoutBounds().getWidth()).toList();
        });
    }

    @Test
    void conAnchoDeSobraVanEnUnaFilaYLaLlenanConElMismoAncho() throws Exception {
        assertEquals(List.of("0,0 304", "316,0 304", "632,0 304"), acomodo(fichas(3), 936));
    }

    @Test
    void lasQueNoCabenBajanDeLinea() throws Exception {
        assertEquals(List.of("0,0 314", "326,0 314", "0,106 314"), acomodo(fichas(3), 640));
    }

    @Test
    void seRepartenParejoEntreLasFilas() throws Exception {
        // En 760 px caben tres, pero cuatro fichas van de dos en dos y no tres y una.
        assertEquals(List.of("0,0 374", "386,0 374", "0,106 374", "386,106 374"), acomodo(fichas(4), 760));
        assertEquals(List.of("0,0 245", "257,0 245", "514,0 245", "0,106 245", "257,106 245"),
                acomodo(fichas(5), 760));
    }

    @Test
    void elAltoEsElDeSusFilasConSuSeparacion() throws Exception {
        assertEquals(ALTO, FxTest.onFx(() -> fichas(3).prefHeight(936)));
        assertEquals(2 * ALTO + 12, FxTest.onFx(() -> fichas(3).prefHeight(640)));
        assertEquals(0.0, FxTest.onFx(() -> fichas(0).prefHeight(640)));
    }

    @Test
    void conTopeDeUnaColumnaVaUnaPorRenglon() throws Exception {
        var t = fichas(3);
        t.acomodar(300, 6, 1);
        assertEquals(List.of("0,0 936", "0,100 936", "0,200 936"), acomodo(t, 936));
        assertEquals(3 * ALTO + 12, FxTest.onFx(() -> t.prefHeight(936)));
    }
}
