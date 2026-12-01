package com.sigebox.central.ui.help;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import java.util.ArrayList;
import java.util.List;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** DSK-064: «Cómo reconectar» se lee como ayuda y su guía tiene jerarquía, estado arriba y cierre rápido (§5.8). */
class HelpRedisenoTest {

    @AfterEach
    void sinEstado() {
        HelpPanel.estado(null);
    }

    /**
     * Corre {@code trabajo} en el hilo de JavaFX y relanza aquí sus aserciones: {@link FxTest#onFx} solo devuelve
     * las {@link Exception}, así que un {@link AssertionError} lanzado dentro se perdería y la prueba pasaría.
     */
    private static void enFx(Runnable trabajo) throws Exception {
        var fallo = FxTest.onFx(() -> {
            try {
                trabajo.run();
                return null;
            } catch (AssertionError e) {
                return e;
            }
        });
        if (fallo != null) {
            throw fallo;
        }
    }

    /** Todos los nodos, entrando al contenido de los {@link ScrollPane} y al gráfico de botones y etiquetas. */
    private static List<Node> all(Node root) {
        var out = new ArrayList<Node>();
        out.add(root);
        if (root instanceof Labeled l && l.getGraphic() != null) {
            out.addAll(all(l.getGraphic()));
        }
        if (root instanceof ScrollPane s && s.getContent() != null) {
            out.addAll(all(s.getContent()));
        } else if (root instanceof Parent p) {
            for (var c : p.getChildrenUnmodifiable()) {
                out.addAll(all(c));
            }
        }
        return out;
    }

    private static List<Node> conClase(Node root, String clase) {
        return all(root).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
    }

    /** Ventana de 1100 × 700 con barra lateral, contenido ancho y el botón dentro; con el tema aplicado. */
    private static Scene ventana(Button boton) {
        var barra = new Region();
        barra.setPrefWidth(232);
        barra.setMinWidth(232);
        var tarjetas = new HBox(16, boton, new Region());
        tarjetas.setMinWidth(900); // tres tarjetas de juez no ceden: quien cede es la columna
        var root = new BorderPane(new StackPane(tarjetas));
        root.setLeft(barra);
        var scene = new Scene(root, 1100, 700);
        Theme.apply(scene);
        return scene;
    }

    @Test
    void elBotonReconectarLlevaIconoYNoElSignoSuelto() throws Exception {
        enFx(() -> {
            var b = HelpButton.reconnect();
            assertEquals(ContentDisplay.GRAPHIC_ONLY, b.getContentDisplay(), "el «?» de texto no se pinta");
            assertNotNull(b.getGraphic(), "falta el gráfico con el ícono");
            assertEquals(1, conClase(b.getGraphic(), "icon").size(), "un ícono de ayuda");
            var textos = all(b.getGraphic()).stream().filter(Label.class::isInstance).map(n -> ((Label) n).getText())
                    .toList();
            assertEquals(List.of("Cómo reconectar"), textos);
            assertEquals("Cómo reconectar", b.getAccessibleText());
            var scene = ventana(b);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            assertEquals(36, b.getHeight(), 0.5, "36 px de alto (§5.8)");
        });
    }

    @Test
    void elTituloDelPasoVaEnNegritaYElCuerpoEnTintaDeApoyo() throws Exception {
        enFx(() -> {
            Theme.loadFonts();
            var b = HelpButton.reconnect();
            var scene = ventana(b);
            b.fire();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            var panel = ((BorderPane) scene.getRoot()).getRight();
            var titulos = conClase(panel, "help-step-title");
            var cuerpos = conClase(panel, "help-step-body");
            assertEquals(12, titulos.size(), "cada paso tiene su título (6 + 6)");
            assertEquals(12, cuerpos.size(), "cada paso tiene su cuerpo (6 + 6)");
            var titulo = (Label) titulos.get(0);
            var cuerpo = (Label) cuerpos.get(0);
            assertEquals("Enciende el hotspot.", titulo.getText());
            assertTrue(titulo.getFont().getStyle().toLowerCase().contains("bold"), titulo.getFont().toString());
            assertFalse(cuerpo.getFont().getStyle().toLowerCase().contains("bold"), cuerpo.getFont().toString());
            assertNotEquals(titulo.getTextFill(), cuerpo.getTextFill(), "el cuerpo va en tinta de apoyo (ink_2)");
            assertEquals(12, conClase(panel, "help-number").stream()
                    .filter(n -> n.getAccessibleText() != null && n.getAccessibleText().startsWith("Paso ")).count());
        });
    }

    @Test
    void ningunPasoPasaDe160CaracteresNiSuTituloDeSeisPalabras() {
        var guide = ConnectionGuide.load();
        for (var section : guide.sections()) {
            assertEquals(6, section.steps().size(), section.name());
            for (var step : section.steps()) {
                assertFalse(step.lead().isBlank(), "paso sin título: " + step);
                assertFalse(step.text().isBlank(), "paso sin cuerpo: " + step);
                assertTrue(step.lead().endsWith("."), "el título termina en punto: " + step.lead());
                assertTrue(step.lead().split("\\s+").length <= 6, "título de más de 6 palabras: " + step.lead());
                assertTrue(step.text().length() <= 160, step.text().length() + " caracteres: " + step.text());
                assertFalse(step.text().contains("docs/"), "sin rutas de archivos: " + step.text());
            }
        }
    }

    @Test
    void elPanelCabeEnteroEnUnaVentanaDe1100() throws Exception {
        enFx(() -> {
            var b = HelpButton.reconnect();
            var scene = ventana(b);
            var root = (BorderPane) scene.getRoot();
            b.fire();
            root.applyCss();
            root.layout();
            var panel = (HelpPanel) root.getRight();
            var limites = panel.getBoundsInParent();
            assertEquals(420, limites.getWidth(), 0.5, "el panel no se encoge");
            assertTrue(limites.getMaxX() <= 1100.5, "el panel se sale de la ventana: " + limites);
            assertTrue(limites.getMaxY() <= 700.5, "el panel se sale por abajo: " + limites);
            var listo = panel.closeButton();
            var pie = listo.localToScene(listo.getBoundsInLocal());
            assertTrue(pie.getMaxY() <= 700.5 && pie.getMaxX() <= 1100.5, "«Listo» queda dentro: " + pie);
            assertEquals(44, listo.getHeight(), 0.5);
            var scroll = all(panel).stream().filter(ScrollPane.class::isInstance).map(ScrollPane.class::cast)
                    .findFirst().orElseThrow();
            assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scroll.getHbarPolicy(), "sin desplazamiento horizontal");
            assertFalse(all(scroll).contains(listo), "«Listo» queda fijo, fuera del desplazamiento");
        });
    }

    @Test
    void escapeYLaEquisCierranYDevuelvenElFoco() throws Exception {
        enFx(() -> {
            var b = HelpButton.reconnect();
            var scene = ventana(b);
            var root = (BorderPane) scene.getRoot();

            b.fire();
            var panel = (HelpPanel) root.getRight();
            assertSame(panel.closeButton(), scene.getFocusOwner(), "al abrir, el foco va a «Listo»");
            Event.fireEvent(panel.closeButton(),
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertNull(root.getRight(), "Esc cierra el panel");
            assertSame(b, scene.getFocusOwner(), "Esc devuelve el foco al botón que abrió");

            b.fire();
            var equis = conClase(root.getRight(), "help-close");
            assertEquals(1, equis.size(), "falta la «X»");
            assertEquals("Cerrar ayuda", equis.get(0).getAccessibleText());
            ((Button) equis.get(0)).fire();
            assertNull(root.getRight(), "la «X» cierra el panel");
            assertSame(b, scene.getFocusOwner(), "la «X» devuelve el foco al botón que abrió");

            Event.fireEvent(b, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertNull(root.getRight(), "sin panel, Esc no hace nada");
        });
    }

    @Test
    void elPanelDiceLaDireccionYCuantosJuecesEstanConectados() throws Exception {
        enFx(() -> {
            HelpPanel.estado(() -> new HelpPanel.Estado("192.168.43.1:8765", 2, 3));
            var b = HelpButton.reconnect();
            var root = new BorderPane(new StackPane(b));
            b.fire();
            var bloque = conClase(root.getRight(), "help-status");
            assertEquals(1, bloque.size(), "falta el bloque de estado");
            var textos = HelpPanel.texts(bloque.get(0));
            assertEquals(List.of("Dirección para los jueces", "192.168.43.1:8765", "2 de 3 jueces conectados"), textos);
            var todos = HelpPanel.texts(root.getRight());
            assertTrue(todos.indexOf("192.168.43.1:8765") < todos.indexOf("En la central (laptop)"),
                    "el estado va arriba de los pasos");
        });
    }

    @Test
    void sinProveedorDeDatosElPanelNoPintaElBloqueDeEstado() throws Exception {
        enFx(() -> {
            HelpPanel.estado(null);
            var b = HelpButton.reconnect();
            var root = new BorderPane(new StackPane(b));
            b.fire();
            assertTrue(conClase(root.getRight(), "help-status").isEmpty());
            HelpPanel.estado(() -> null); // el proveedor aún no tiene datos
            ((HelpPanel) root.getRight()).close();
            b.fire();
            assertTrue(conClase(root.getRight(), "help-status").isEmpty());
        });
    }

    @Test
    void elSignoDeLaBarraEsElIconoDeAyuda() throws Exception {
        enFx(() -> {
            var bar = HelpButton.bar();
            assertEquals("?", bar.getText());
            assertEquals(ContentDisplay.GRAPHIC_ONLY, bar.getContentDisplay());
            assertNotNull(bar.getGraphic());
            assertTrue(bar.getGraphic().getStyleClass().contains("icon"));
        });
    }
}
