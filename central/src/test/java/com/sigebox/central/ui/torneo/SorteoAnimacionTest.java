package com.sigebox.central.ui.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** DSK-079: la animación del sorteo (DESIGN §7.10): escalones, duración ≤ 4 s, «Saltar» y movimiento reducido. */
class SorteoAnimacionTest {

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @AfterEach
    void movimiento() throws Exception {
        FxTest.onFx(() -> {
            Theme.setReducedMotion(null);
            return null;
        });
    }

    @Test
    void conMovimientoReducidoTerminaEn0msConTodosLosNombresEnSuLugar() throws Exception {
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            var p = piezas(6, 4);
            int[] fin = {0};
            var a = new SorteoAnimacion(p.nombres, p.cruces, p.pasan, () -> fin[0]++);
            a.play();
            assertFalse(a.corriendo(), "con movimiento reducido no hay animación en curso");
            assertEquals(0.0, a.duracionMs(), 1e-9, "con movimiento reducido dura 0 ms");
            assertEquals(1, fin[0], "el final se avisa una vez");
            enSuLugar(p);
            return null;
        });
    }

    @Test
    void saltarDejaElEstadoFinalYAvisaUnaVez() throws Exception {
        FxTest.onFx(() -> {
            Theme.setReducedMotion(false);
            var p = piezas(6, 4);
            int[] fin = {0};
            var a = new SorteoAnimacion(p.nombres, p.cruces, p.pasan, () -> fin[0]++);
            a.play();
            assertTrue(a.corriendo(), "la animación debe estar en curso");
            assertTrue(a.duracionMs() > 0);
            assertEquals(0.0, p.nombres.get(5).getOpacity(), 1e-9, "el último nombre todavía no llega");
            a.saltar();
            assertFalse(a.corriendo());
            assertEquals(1, fin[0]);
            enSuLugar(p);
            a.saltar();
            assertEquals(1, fin[0], "saltar dos veces no avisa dos veces");
            return null;
        });
    }

    // ------------------------------------------------------------------ auxiliares

    private record Piezas(List<Node> nombres, List<Node> cruces, List<Node> pasan) {
    }

    private static Piezas piezas(int nombres, int cruces) {
        var n = new ArrayList<Node>();
        for (int i = 1; i <= nombres; i++) {
            n.add(new Label("Inscrito Ficticio " + i));
        }
        var c = new ArrayList<Node>();
        var p = new ArrayList<Node>();
        for (int j = 0; j < cruces; j++) {
            c.add(new Region());
            p.add(j % 2 == 1 ? new Label("Pasa " + j) : null);
        }
        return new Piezas(n, c, p);
    }

    private static void enSuLugar(Piezas p) {
        for (var lista : List.of(p.nombres, p.cruces, p.pasan)) {
            for (var nodo : lista) {
                if (nodo == null) {
                    continue;
                }
                assertEquals(1.0, nodo.getOpacity(), 1e-9, "no quedó visible: " + nodo);
                assertEquals(0.0, nodo.getTranslateX(), 1e-9, "no quedó en su lugar: " + nodo);
                assertEquals(0.0, nodo.getTranslateY(), 1e-9, "no quedó en su lugar: " + nodo);
            }
        }
    }
}
