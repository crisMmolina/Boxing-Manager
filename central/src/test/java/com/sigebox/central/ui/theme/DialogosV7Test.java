package com.sigebox.central.ui.theme;

import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.boton;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.encadenar;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.modalDeArriba;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.tecla;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.ventanaDeLaApp;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.service.TerminationService;
import com.sigebox.central.ui.funcion.ElegirPelea;
import com.sigebox.central.ui.rounds.Confirmacion;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.core.model.MotivoTerminacion;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * DSK-139 (docs/design/v7.md §8.4, recetas 26 a 30): el modal, «Terminar pelea», las confirmaciones y los menús siguen
 * la guía v7 en los dos temas.
 */
class DialogosV7Test {

    private static final TerminationService.Punto PUNTO = new TerminationService.Punto(2, "1:30");

    private Stage ventana;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrirVentana() throws Exception {
        ventana = ventanaDeLaApp();
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void cerrarVentana() throws Exception {
        FxTest.onFx(() -> {
            ventana.close();
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            Theme.setReducedMotion(null);
            return null;
        });
    }

    private void tema(Theme.Mode modo) throws Exception {
        FxTest.onFx(() -> {
            if (Theme.mode() != modo) {
                Theme.toggle();
            }
            Theme.apply(ventana.getScene());
            return null;
        });
    }

    /** El valor de {@code token} en la hoja del tema. */
    private static Color token(Theme.Mode modo, String token) {
        var hoja = Path.of("src/main/resources/com/sigebox/central", modo == Theme.Mode.DARK ? "dark.css" : "light.css");
        try {
            var m = Pattern.compile("-sg7-" + token + ":\\s*(#[0-9A-Fa-f]{6})")
                    .matcher(Files.readString(hoja, StandardCharsets.UTF_8));
            assertTrue(m.find(), "no está el token " + token);
            return Color.web(m.group(1));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static Paint fondo(Region r) {
        return r.getBackground().getFills().get(r.getBackground().getFills().size() - 1).getFill();
    }

    private static Paint borde(Region r) {
        return r.getBorder().getStrokes().get(0).getTopStroke();
    }

    private static double izquierda(Node n) {
        return n.localToScene(n.getBoundsInLocal()).getMinX();
    }

    /** Abre, revisa el modal con {@code revisar} y lo cancela con Esc. */
    private void conModal(Supplier<?> abrir, Consumer<Scene> revisar) throws Exception {
        encadenar(ventana.getScene(), abrir, s -> {
            revisar.accept(s);
            tecla(s, KeyCode.ESCAPE);
        });
    }

    private static Region modal(Scene s) {
        var m = (Region) modalDeArriba(s);
        s.getRoot().applyCss();
        s.getRoot().layout();
        return m;
    }

    private static List<Region> cuadros(Node raiz) {
        return raiz.lookupAll(".cuadro-esquina").stream().map(Region.class::cast).toList();
    }

    @Test
    void terminarPeleaUsaElModalV7() throws Exception {
        for (var modo : Theme.Mode.values()) {
            tema(modo);
            conModal(() -> TerminarEnVivo.DIALOGS.ask(ventana, PUNTO), s -> {
                var m = modal(s);
                assertEquals(16, m.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius(), modo + ": radio");
                assertEquals(token(modo, "superficie"), fondo(m), modo + ": fondo del modal");

                var titulo = (Label) m.lookup(".modal-titulo");
                var combos = m.lookupAll(".combo-box").stream().map(Region.class::cast).toList();
                assertEquals(2, combos.size());
                assertEquals(izquierda(titulo), izquierda(combos.get(0)), 1, modo + ": el cuerpo empieza donde el título");
                for (var c : combos) {
                    assertEquals(token(modo, "superficie"), fondo(c), modo + ": fondo del campo");
                }
                assertEquals(token(modo, "superficie"), fondo((Region) m.lookup(".text-field")), modo + ": fondo de Razón");
                assertEquals(token(modo, "campo"), borde((Region) m.lookup(".text-field")), modo + ": borde de Razón");

                var accion = (Button) m.lookup(".accion-principal");
                assertTrue(accion.isDisabled());
                assertEquals(1, accion.getOpacity(), modo + ": apagado no es rojo pálido");
                assertEquals(token(modo, "gris-suave"), fondo(accion), modo + ": acción apagada");
                assertEquals(token(modo, "gris"), accion.getTextFill(), modo + ": texto de la acción apagada");
            });
        }
    }

    @Test
    void laEsquinaGanadoraLlevaSuCuadroDeColor() throws Exception {
        for (var modo : Theme.Mode.values()) {
            tema(modo);
            conModal(() -> TerminarEnVivo.DIALOGS.ask(ventana, PUNTO), s -> {
                var combos = modal(s).lookupAll(".combo-box").stream().map(ComboBox.class::cast).toList();
                elegir(combos.get(0), MotivoTerminacion.values()[0]);
                elegir(combos.get(1), com.sigebox.core.model.Esquina.AZUL);
                var cuadros = cuadros(modal(s));
                assertEquals(1, cuadros.size());
                assertEquals(token(modo, "azul-esquina"), fondo(cuadros.get(0)));
            });
        }
    }

    @SuppressWarnings("unchecked")
    private static void elegir(ComboBox<?> combo, Object valor) {
        ((ComboBox<Object>) combo).setValue(valor);
    }

    /** Una sola acción roja, y lo seguro en contorno: aviso, dato escrito y cambio de pelea. */
    @Test
    void todasLasConfirmacionesTienenUnaAccionPrincipal() throws Exception {
        for (var modo : Theme.Mode.values()) {
            tema(modo);
            conModal(() -> Confirmacion.mostrar(Confirmacion.of("Se cierra sin la tarjeta del Juez 3.",
                    "Cerrar round 2", "Esperar")), s -> unaAccion(s, modo, "Cerrar round 2", "Esperar"));
            conModal(() -> {
                var d = Theme.dialog(new TextInputDialog());
                d.setHeaderText("Anular: Round 1 · −1 roja. ¿Por qué?");
                d.setContentText("Motivo");
                return Confirmacion.mostrar(d);
            }, s -> {
                unaAccion(s, modo, null, "Cancelar");
                var campo = (TextField) modal(s).lookup(".text-field");
                assertEquals(izquierda(modal(s).lookup(".modal-titulo")), izquierda(campo), 1, "el campo, alineado al título");
                assertEquals(token(modo, "superficie"), fondo(campo));
            });
            conModal(() -> ElegirPelea.DIALOGS.confirmarCambioDeDivision("Varonil", "Femenil"),
                    s -> unaAccion(s, modo, "Cambiar de división", "Cancelar"));
        }
    }

    private static void unaAccion(Scene s, Theme.Mode modo, String accion, String segura) {
        var m = modal(s);
        var rojas = m.lookupAll(".button").stream().map(Button.class::cast)
                .filter(b -> token(modo, "rojo-accion").equals(fondo(b))).toList();
        assertEquals(1, rojas.size(), modo + ": una sola acción roja");
        if (accion != null) {
            assertEquals(accion, rojas.get(0).getText());
        }
        var quedarse = boton(s, segura);
        assertEquals(token(modo, "superficie"), fondo(quedarse), modo + ": lo seguro no lleva relleno de color");
        // Con el foco, el contorno es el anillo; sin él, «campo».
        assertEquals(token(modo, quedarse.isFocused() ? "texto" : "campo"), borde(quedarse), modo + ": lo seguro, en contorno");
        var texto = m.lookupAll(".label").stream().map(Label.class::cast).filter(l -> l.getStyleClass().contains("body"))
                .findFirst();
        texto.ifPresent(l -> assertEquals(token(modo, "texto"), l.getTextFill(), modo + ": texto del cuerpo"));
    }

    @Test
    void laEsquinaDelDescuentoSaleEnElTitulo() throws Exception {
        tema(Theme.Mode.LIGHT);
        for (boolean roja : new boolean[] {true, false}) {
            conModal(() -> new Modal("Quitar 1 punto", new VBox(), "Aplicar")
                    .marca(Modal.cuadroEsquina(roja)).mostrar(), s -> {
                        var titulo = (Label) modal(s).lookup(".modal-titulo");
                        assertEquals(1, cuadros(titulo).size());
                        assertEquals(token(Theme.Mode.LIGHT, roja ? "rojo-esquina" : "azul-esquina"),
                                fondo(cuadros(titulo).get(0)));
                    });
        }
    }

    @Test
    void elMenuDeAccionesSigueLaGuia() throws Exception {
        for (var modo : Theme.Mode.values()) {
            tema(modo);
            FxTest.onFx(() -> {
                var menu = new ContextMenu(new MenuItem("Editar esquinas"), new MenuItem("Bajar"));
                ventana.getScene().getRoot().applyCss();
                menu.show(((javafx.scene.layout.BorderPane) ventana.getScene().getRoot()).getCenter(), Side.BOTTOM, 0, 4);
                try {
                    var raiz = menu.getScene().getRoot();
                    raiz.applyCss();
                    raiz.layout();
                    // El de afuera es el puente de JavaFX; el que pinta es el contenido.
                    var caja = raiz.lookupAll(".context-menu").stream().map(Region.class::cast)
                            .filter(r -> r.getBackground() != null).findFirst()
                            .orElseThrow(() -> new AssertionError(modo + ": el menú no tiene fondo · "
                                    + menu.getScene().getStylesheets() + menu.getScene().getRoot().getStylesheets()));
                    assertEquals(token(modo, "superficie"), fondo(caja), modo + ": fondo del menú");
                    assertEquals(token(modo, "linea"), borde(caja), modo + ": borde del menú");
                    assertEquals(12, caja.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius());
                    var opcion = (Region) raiz.lookup(".menu-item");
                    assertEquals(40, opcion.getHeight(), 0.5, modo + ": alto de la opción");
                    assertEquals(token(modo, "texto"), ((Label) opcion.lookup(".label")).getTextFill());
                    assertFalse(((Label) opcion.lookup(".label")).getFont().getName().contains("Bold"));
                } finally {
                    menu.hide();
                }
                return null;
            });
        }
    }
}
