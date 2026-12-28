package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.result.DesempatePanel;
import com.sigebox.central.ui.result.Exportar;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaFinal;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.ui.rounds.Confirmacion;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.MotivoTerminacion;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Point2D;
import javafx.util.Duration;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.css.PseudoClass;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * DSK-139 · Rediseño v7 de «Terminar pelea», las confirmaciones, el desempate y el menú ⋯ (docs/design/v7.md §8.4,
 * recetas 26 a 30). Mide lo que se pinta (fondos, bordes, texto, radio, opacidad y foco) en los dos temas, con los
 * tokens {@code -sg7-*} de la guía §2.1, y no los lee del CSS para que la prueba no siga al archivo.
 */
class DialogosV7Test {

    private static final PseudoClass FOCUSED = PseudoClass.getPseudoClass("focused");
    private static final Pattern LITERAL = Pattern.compile("#[0-9A-Fa-f]{3,8}\\b|rgba?\\(|hsla?\\(");
    private static final String TITULO_TERMINAR = "Se termina en el round 3 (2:10) y se cierra con su resultado.";

    private Theme.Mode original;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        Theme.loadFonts(); // como App.start: las fuentes de la app antes de crear escenas
    }

    @BeforeEach
    void guardarTema() {
        original = Theme.mode();
        Theme.setReducedMotion(true); // sin fundido: la opacidad que se mide es la del estado final
    }

    @AfterEach
    void restaurarTema() throws Exception {
        FxTest.onFx(() -> {
            if (Theme.mode() != original) {
                Theme.toggle();
            }
            Theme.setReducedMotion(null);
            return null;
        });
    }

    // ---- Pruebas ----

    /** Recetas 26 y 27: «Terminar pelea» abre el Modal v7 (no una ventana), con su pregunta y su esquina. */
    @Test
    void terminarPeleaUsaElModalV7() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = ventana(mode);
            try {
                var punto = new TerminationService.Punto(3, "2:10");
                int ventanas = FxTest.onFx(ModalTest::ventanas);
                ModalTest.abrirYActuar(() -> TerminarEnVivo.DIALOGS.ask(st, punto), () -> {
                    var raiz = raiz(st);
                    var modal = modal(raiz);
                    assertNotNull(modal, "Terminar pelea debe abrir un .modal (" + mode + ")");
                    assertEquals(ventanas, ModalTest.ventanas(), "Terminar pelea no debe abrir una ventana (" + mode + ")");
                    assertEquals(TITULO_TERMINAR, titulo(raiz), "el título dice qué pasa (" + mode + ")");
                    assertEquals(hex(token(mode, "-sg7-superficie")), hex(fondo(modal)), "superficie de la caja");
                    assertEquals(16.0, radio(modal), 0.01, "radio de la caja (receta 26)");

                    var volver = cancelar(modal);
                    assertEquals(hex(token(mode, "-sg7-campo")), hex(borde(volver)), "contorno de Cancelar es campo");
                    assertEquals(1.5, grosor(volver), 0.01, "contorno de Cancelar de 1,5 px");
                    assertEquals(hex(token(mode, "-sg7-texto")), hex(texto(volver)), "texto de Cancelar");

                    var terminar = boton(modal, "Terminar pelea");
                    assertTrue(terminar.isDisabled(), "sin motivo, Terminar pelea está deshabilitada");
                    assertEquals(hex(token(mode, "-sg7-gris-suave")), hex(fondo(terminar)),
                            "deshabilitada: fondo gris-suave, no rojo pálido");
                    assertEquals(hex(token(mode, "-sg7-gris")), hex(texto(terminar)), "deshabilitada: texto gris");
                    assertEquals(1.0, opacidad(terminar), 0.001, "deshabilitada sin opacidad (§5.15)");

                    // Motivo que pide esquina y la esquina Roja: su cuadro de color va en la elección (receta 27).
                    var motivo = combo(modal, MotivoTerminacion.class);
                    motivo.getSelectionModel().select(Arrays.stream(MotivoTerminacion.values())
                            .filter(TerminationService::requiresCorner).findFirst().orElseThrow());
                    var esquina = combo(modal, Esquina.class);
                    esquina.getSelectionModel().select(Esquina.ROJA);
                    raiz.applyCss();
                    raiz.layout();
                    Node cuadro = ((ListCell<?>) esquina.getButtonCell()).getGraphic();
                    assertNotNull(cuadro, "la esquina ganadora no lleva su cuadro de color (" + mode + ")");
                    assertTrue(cuadro.getStyleClass().contains("corner-red"), "cuadro de la Roja: " + cuadro.getStyleClass());
                    assertEquals(hex(token(mode, "-sg7-rojo-esquina")), hex(fondo(cuadro)), "color del cuadro de la Roja");
                    assertEquals(hex(token(mode, "-sg7-superficie")), hex(fondo(modal)), "superficie tras elegir");
                });
            } finally {
                cerrar(st);
            }
        }
    }

    /** Receta 28 y §5.15: en cada confirmación hay como mucho una acción roja; deshabilitada no es roja. */
    @Test
    void todasLasConfirmacionesTienenUnaAccionPrincipal() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = ventana(mode);
            try {
                for (var habilitada : List.of(true, false)) {
                    for (var caso : casos()) {
                        ModalTest.abrirYActuar(() -> {
                            var dialogo = caso.dialogo().get();
                            dialogo.getDialogPane().getButtonTypes().stream()
                                    .filter(t -> t.getButtonData() == ButtonBar.ButtonData.OK_DONE)
                                    .findFirst()
                                    .map(t -> dialogo.getDialogPane().lookupButton(t))
                                    .ifPresent(n -> n.setDisable(!habilitada));
                            return Confirmacion.mostrar(dialogo);
                        }, () -> {
                            var raiz = raiz(st);
                            var modal = modal(raiz);
                            var nombre = caso.nombre() + (habilitada ? " habilitada" : " deshabilitada") + " (" + mode + ")";
                            assertNotNull(modal, "debe abrirse el modal: " + nombre);
                            assertEquals(1, modal.lookupAll(".accion-principal").size(), "una sola acción principal: " + nombre);
                            var accion = boton(modal, caso.hacer());
                            var rojas = modal.lookupAll(".button").stream()
                                    .filter(n -> n instanceof Button b && hex(token(mode, "-sg7-rojo-accion")).equals(hex(fondo(b))))
                                    .count();
                            if (habilitada) {
                                assertEquals(1, rojas, "la acción habilitada es la única roja: " + nombre);
                                assertEquals(hex(token(mode, "-sg7-rojo-accion")), hex(fondo(accion)), nombre);
                                assertEquals(1.0, opacidad(accion), 0.001, nombre);
                            } else {
                                assertEquals(0, rojas, "deshabilitada no pinta rojo: " + nombre);
                                assertEquals(hex(token(mode, "-sg7-gris-suave")), hex(fondo(accion)), nombre);
                                assertEquals(hex(token(mode, "-sg7-gris")), hex(texto(accion)), nombre);
                                assertEquals(1.0, opacidad(accion), 0.001, nombre);
                            }
                        });
                    }
                }
            } finally {
                cerrar(st);
            }
        }
    }

    /** §2.3 y recetas 26 a 28: texto y bordes del modal cumplen AA; el foco es marino (claro en oscuro). */
    @Test
    void contrasteDelModalV7EnLosDosTemas() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = ventana(mode);
            try {
                ModalTest.abrirYActuar(() -> Confirmacion.mostrar(Confirmacion.of("¿Cerrar el round 2 sin tarjeta del Juez 3?",
                        "Cerrar round", "Esperar")), () -> {
                            var raiz = raiz(st);
                            var modal = modal(raiz);
                            var fondo = hex(token(mode, "-sg7-superficie"));
                            assertTrue(contraste(hex(texto(raiz.lookup(".modal-titulo"))), fondo) >= 4.5,
                                    "título sobre superficie " + mode);
                            var esperar = boton(modal, "Esperar");
                            assertTrue(contraste(hex(texto(esperar)), fondo) >= 4.5, "Cancelar " + mode);
                            assertTrue(contraste(hex(borde(esperar)), fondo) >= 3.0, "contorno de Cancelar " + mode);
                            var cerrar = boton(modal, "Cerrar round");
                            assertTrue(contraste(hex(texto(cerrar)), hex(fondo(cerrar))) >= 4.5, "acción " + mode);
                            // Foco: anillo marino en claro y claro en oscuro (-sg7-texto), 2 px, sobre la superficie.
                            esperar.pseudoClassStateChanged(FOCUSED, true);
                            raiz.applyCss();
                            var anillo = mode == Theme.Mode.DARK ? token(mode, "-sg7-texto") : token(mode, "-sg7-marino");
                            assertEquals(hex(anillo), hex(borde(esperar)), "anillo de foco del Cancelar " + mode);
                            assertEquals(2.0, grosor(esperar), 0.01, "anillo de foco de 2 px");
                            assertEquals(javafx.geometry.Insets.EMPTY,
                                    ((Region) esperar).getBorder().getStrokes().get(0).getInsets(),
                                    "el anillo cae dentro del botón: con foco no crece " + mode);
                            assertTrue(contraste(hex(borde(esperar)), fondo) >= 3.0, "foco sobre superficie " + mode);
                        });
            } finally {
                cerrar(st);
            }
        }
    }

    /** §8.4: el texto seleccionado se distingue del campo (≥3:1) y se lee (≥4.5:1) en los dos temas, sin dorado. */
    @Test
    void seleccionDeTextoSeDistingueEnLosDosTemas() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = ventana(mode);
            try {
                ModalTest.abrirYActuar(() -> Confirmacion.mostrar(motivoAnular()), () -> {
                    var campo = modal(raiz(st)).lookup(".text-field");
                    var seleccion = hex(estilo(campo, "-fx-highlight-fill"));
                    assertTrue(contraste(seleccion, hex(token(mode, "-sg7-superficie"))) >= 3.0,
                            "selección " + seleccion + " sobre el campo " + mode);
                    assertTrue(contraste(hex(estilo(campo, "-fx-highlight-text-fill")), seleccion) >= 4.5,
                            "texto seleccionado " + mode);
                });
            } finally {
                cerrar(st);
            }
        }
    }

    /** §8.4 y receta 26: el valor de una lista y el ejemplo de un campo usan los tokens v7, no la tinta v5. */
    @Test
    void valoresYEjemplosDelModalEnTintaV7() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = ventana(mode);
            try {
                ModalTest.abrirYActuar(() -> TerminarEnVivo.DIALOGS.ask(st, new TerminationService.Punto(3, "2:10")), () -> {
                    var raiz = raiz(st);
                    var motivo = combo(modal(raiz), MotivoTerminacion.class);
                    motivo.setValue(MotivoTerminacion.KO);
                    raiz.applyCss();
                    raiz.layout();
                    assertEquals(hex(token(mode, "-sg7-texto")), hex(texto(motivo.lookup(".list-cell"))), "valor " + mode);
                    var razon = modal(raiz).lookup(".text-field");
                    assertTrue(razon.isDisabled(), "con KO la razón no se escribe");
                    assertEquals(hex(token(mode, "-sg7-gris")), hex(estilo(razon, "-fx-prompt-text-fill")),
                            "ejemplo deshabilitado " + mode);
                    motivo.setValue(MotivoTerminacion.OTRO);
                    raiz.applyCss();
                    assertEquals(hex(token(mode, "-sg7-campo")), hex(estilo(razon, "-fx-prompt-text-fill")),
                            "ejemplo " + mode);
                });
            } finally {
                cerrar(st);
            }
        }
    }

    /** Receta 26 en «Cambiar rounds y jueces»: los contadores van en contorno v7 y su foco no es dorado ni se recorta. */
    @Test
    void contadoresDelModalEnV7() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = ventana(mode);
            try {
                ModalTest.abrirYActuar(() -> FuncionScreen.DIALOGS.roundsJueces(filaDePrueba()), () -> {
                    var raiz = raiz(st);
                    var contador = modal(raiz).lookup(".stepper");
                    contador.requestFocus();
                    raiz.applyCss();
                    raiz.layout();
                    assertEquals(hex(token(mode, "-sg7-texto")), hex(borde(contador)), "anillo del contador " + mode);
                    assertEquals(javafx.geometry.Insets.EMPTY,
                            ((Region) contador).getBorder().getStrokes().get(0).getInsets(),
                            "el anillo cae dentro del contador: el modal no lo recorta");
                    var mas = contador.lookup(".stepper-button");
                    var superficie = hex(token(mode, "-sg7-superficie"));
                    assertEquals(superficie, hex(fondo(mas)), "fondo del botón " + mode);
                    assertTrue(contraste(hex(borde(mas)), superficie) >= 3.0, "contorno del botón " + mode);
                    assertEquals(hex(token(mode, "-sg7-texto")), hex(texto(contador.lookup(".stepper-value"))),
                            "cifra " + mode);
                });
            } finally {
                cerrar(st);
            }
        }
    }

    private static FuncionService.Fila filaDePrueba() {
        return new FuncionService.Fila(1, "Ana Ficticia", "Bea Ficticia", 6, 3, false,
                FuncionService.Estado.PROGRAMADA, null);
    }

    /** El color que el CSS le puso a una propiedad de {@code n} que no tiene getter público. */
    private static Color estilo(Node n, String propiedad) {
        for (var meta : n.getCssMetaData()) {
            if (meta.getProperty().equals(propiedad)) {
                @SuppressWarnings("unchecked")
                var m = (javafx.css.CssMetaData<Node, ?>) meta;
                return color((Paint) m.getStyleableProperty(n).getValue());
            }
        }
        throw new AssertionError("sin la propiedad " + propiedad);
    }

    /** Receta 26: los campos del modal van en superficie con borde campo; alineados con el título, sin sangría. */
    @Test
    void camposDelModalAlineadosConElTitulo() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = ventana(mode);
            try {
                ModalTest.abrirYActuar(() -> Confirmacion.mostrar(Confirmacion.palabra("Escribe TERMINAR para confirmar",
                        "Terminar pelea", "Volver")), () -> {
                            var raiz = raiz(st);
                            var modal = modal(raiz);
                            assertNotNull(modal, "palabra debe abrir un .modal; hijos de la raíz: "
                                    + raiz.getChildrenUnmodifiable() + " ventanas: " + Window.getWindows().stream()
                                    .map(w -> w.getClass().getSimpleName() + ":" + (w.getScene() == null ? "-"
                                            : w.getScene().getRoot().getStyleClass() + ":" + w.getScene().getRoot()
                                                    .getChildrenUnmodifiable().size()))
                                    .toList() + " modalesAbiertos=" + ModalTest.modalAbierto(st.getScene()));
                            var campo = (TextField) modal.lookup(".text-field");
                            assertNotNull(campo, "falta el campo de la palabra");
                            var x = pantalla(raiz.lookup(".modal-titulo")).getX();
                            assertEquals(x, pantalla(campo).getX(), 0.5, "el campo empieza donde el título (" + mode + ")");
                            assertEquals(hex(token(mode, "-sg7-superficie")), hex(fondo(campo)), "fondo del campo " + mode);
                            // Sin foco: borde campo de 1,5 px. Con foco (el campo abre enfocado): anillo texto de 2 px.
                            if (campo.isFocused()) {
                                assertEquals(hex(token(mode, "-sg7-texto")), hex(borde(campo)), "anillo del campo " + mode);
                                assertEquals(2.0, grosor(campo), 0.01, "anillo del campo de 2 px");
                            } else {
                                assertEquals(hex(token(mode, "-sg7-campo")), hex(borde(campo)), "borde del campo " + mode);
                                assertEquals(1.5, grosor(campo), 0.01, "borde del campo de 1,5 px");
                            }
                        });
            } finally {
                cerrar(st);
            }
        }
    }

    /** §6 y receta 27: el teclado en «Terminar pelea». Enter no acepta con la acción deshabilitada, Tab no sale del modal y Esc cancela. */
    @Test
    void tecladoDelModalV7() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = ventana(mode);
            try {
                var punto = new TerminationService.Punto(3, "2:10");
                ModalTest.abrirYActuar(() -> TerminarEnVivo.DIALOGS.ask(st, punto), () -> {
                    var escena = st.getScene();
                    ModalTest.tecla(escena.getFocusOwner(), KeyCode.ENTER);
                    assertTrue(ModalTest.modalAbierto(escena), "Enter no debe aceptar con la acción deshabilitada (" + mode + ")");
                    for (int i = 0; i < 8; i++) {
                        ModalTest.tecla(escena.getFocusOwner(), KeyCode.TAB);
                        assertTrue(dentroDelModal(escena.getFocusOwner()), "Tab no debe salir del modal (" + mode + ")");
                    }
                    ModalTest.tecla(escena.getFocusOwner(), KeyCode.ESCAPE);
                    assertFalse(ModalTest.modalAbierto(escena), "Esc debe cancelar el modal (" + mode + ")");
                });
            } finally {
                cerrar(st);
            }
        }
    }

    private static boolean dentroDelModal(Node nodo) {
        for (Node n = nodo; n != null; n = n.getParent()) {
            if (n.getStyleClass().contains("modal")) {
                return true;
            }
        }
        return false;
    }

    /** Receta 28: la pregunta va de título y la consecuencia, en el cuerpo (sin palabras nuevas). */
    @Test
    void laPreguntaEsElTituloDeLaConfirmacion() throws Exception {
        var st = ventana(Theme.Mode.LIGHT);
        try {
            ModalTest.abrirYActuar(() -> Confirmacion.mostrar(Confirmacion.of(
                    "¿Terminar la pelea por KO en el round 3? Se cierra con su resultado y no se puede deshacer.",
                    "Terminar pelea", "Volver")), () -> {
                        var raiz = raiz(st);
                        assertEquals("¿Terminar la pelea por KO en el round 3?", titulo(raiz), "el título es la pregunta");
                        var textos = modal(raiz).lookupAll(".label").stream().filter(Labeled.class::isInstance)
                                .map(n -> ((Labeled) n).getText()).toList();
                        assertTrue(textos.contains("Se cierra con su resultado y no se puede deshacer."),
                                "el cuerpo es la consecuencia: " + textos);
                    });
        } finally {
            cerrar(st);
        }
    }

    /** Receta 26 y 30: la letra del modal y del menú es Montserrat (título ExtraBold 20 px, opciones Medium 14 px). */
    @Test
    void letraMontserratEnModalYMenu() throws Exception {
        var st = ventana(Theme.Mode.LIGHT);
        try {
            var punto = new TerminationService.Punto(3, "2:10");
            ModalTest.abrirYActuar(() -> TerminarEnVivo.DIALOGS.ask(st, punto), () -> {
                var titulo = (Labeled) raiz(st).lookup(".modal-titulo");
                assertNotNull(titulo, "el modal debe tener su título");
                titulo.applyCss();
                assertEquals("Montserrat ExtraBold", titulo.getFont().getFamily(),
                        "el título del modal se pinta en " + titulo.getFont().getFamily() + " " + titulo.getFont().getStyle());
                assertEquals(20.0, titulo.getFont().getSize(), 0.01, "tamaño del título (receta 26)");
            });
        } finally {
            cerrar(st);
        }
        var menu = FxTest.onFx(() -> {
            var m = new ActionMenu("Más acciones de la pelea 3");
            m.add("Editar la pelea", () -> { });
            var raiz = new BorderPane(m);
            raiz.getStyleClass().add("app-root");
            var s = new Stage();
            var scene = new Scene(raiz, 1100, 700);
            Theme.apply(scene);
            s.setScene(scene);
            s.show();
            return s;
        });
        try {
            FxTest.onFx(() -> {
                var m = (ActionMenu) ((BorderPane) menu.getScene().getRoot()).getCenter();
                m.show();
                return null;
            });
            FxTest.onFx(() -> {
                var popup = popupDeMenu();
                assertNotNull(popup, "el menú debe abrirse");
                var etiqueta = (Labeled) popup.lookup(".menu-item .label");
                assertNotNull(etiqueta, "la opción debe tener su etiqueta");
                etiqueta.applyCss();
                assertEquals("Montserrat Medium", etiqueta.getFont().getFamily(),
                        "la opción del menú se pinta en " + etiqueta.getFont().getFamily() + " " + etiqueta.getFont().getStyle());
                assertEquals(14.0, etiqueta.getFont().getSize(), 0.01, "tamaño de la opción (receta 30)");
                return null;
            });
        } finally {
            cerrar(menu);
        }
    }

    /** Receta 27: el cuerpo ocupa todo el ancho del modal y los campos empiezan donde el título (medido en el diálogo real). */
    @Test
    void cuerpoDeTerminarOcupaTodoElAncho() throws Exception {
        var st = ventana(Theme.Mode.LIGHT);
        try {
            var punto = new TerminationService.Punto(3, "2:10");
            ModalTest.abrirYActuar(() -> TerminarEnVivo.DIALOGS.ask(st, punto), () -> {
                var raiz = raiz(st);
                var titulo = caja(raiz.lookup(".modal-titulo"));
                var cuerpo = caja(raiz.lookup(".modal-cuerpo"));
                var campo = caja(raiz.lookup(".field"));
                assertEquals(titulo.getMinX(), campo.getMinX(), 0.5,
                        "el campo empieza donde el título: título=" + titulo.getMinX() + " campo=" + campo.getMinX());
                assertEquals(cuerpo.getWidth(), campo.getWidth(), 1.0,
                        "el campo ocupa el ancho del cuerpo: cuerpo=" + cuerpo.getWidth() + " campo=" + campo.getWidth());
            });
        } finally {
            cerrar(st);
        }
    }

    /**
     * Receta 30: las esquinas de radio 12 del menú no muestran un triángulo del fondo (el de {@code .root}) y el
     * separador es una línea de 1 px de {@code linea}. La esquina se lee de una captura con la escena transparente.
     */
    @Test
    void esquinasYSeparadorDelMenuV7() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                var menu = new ActionMenu("Más acciones de la pelea 3");
                menu.add("Editar la pelea", () -> { });
                menu.separator();
                menu.add("Eliminar", () -> { });
                var raiz = new BorderPane(menu);
                raiz.getStyleClass().add("app-root");
                var s = new Stage();
                var scene = new Scene(raiz, 1100, 700);
                Theme.apply(scene);
                s.setScene(scene);
                s.show();
                menu.show();
                return s;
            });
            try {
                Thread.sleep(300);
                FxTest.onFx(() -> {
                    var popup = popupDeMenu();
                    assertNotNull(popup, "el menú debe abrirse");
                    var escena = popup.getScene();
                    escena.getRoot().applyCss();
                    escena.getRoot().layout();
                    var lista = caja(popup);
                    var img = escena.snapshot(null);
                    int x = (int) Math.round(lista.getMinX()) + 1;
                    int y = (int) Math.round(lista.getMinY()) + 1;
                    int alfa = (img.getPixelReader().getArgb(x, y) >>> 24) & 0xff;
                    assertTrue(alfa < 255, "la esquina del menú (" + mode + ") es opaca: alfa=" + alfa
                            + ", el fondo de la raíz la tapa");
                    var linea = popup.lookup(".separator .line");
                    assertNotNull(linea, "el separador pinta su línea");
                    assertEquals(1.0, caja(linea).getHeight(), 0.01, "el separador mide 1 px (" + mode + ")");
                    return null;
                });
            } finally {
                cerrar(st);
            }
        }
    }

    /** Receta 30: la lista desplegable de «Esquina ganadora» es la misma lista que el menú ⋯ (superficie, 40 px, Montserrat). */
    @Test
    void listaDesplegableComoElMenuV7() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = ventana(mode);
            try {
                var punto = new TerminationService.Punto(3, "2:10");
                // La comprobación corre en el hilo de JavaFX dentro del bucle del modal: no hace falta onFx.
                ModalTest.abrirYActuar(() -> TerminarEnVivo.DIALOGS.ask(st, punto), () -> {
                    // La esquina solo se habilita con un motivo que la pide: se elige uno antes de abrir su lista.
                    combo(modal(raiz(st)), MotivoTerminacion.class).getSelectionModel().select(
                            Arrays.stream(MotivoTerminacion.values()).filter(TerminationService::requiresCorner)
                                    .findFirst().orElseThrow());
                    var esquina = combo(modal(raiz(st)), Esquina.class);
                    esquina.show();
                    try {
                    var lista = listaAbierta();
                    assertNotNull(lista, "la lista desplegable debe abrirse (" + mode + ")");
                    lista.applyCss();
                    ((Parent) lista).layout();
                    assertEquals(hex(token(mode, "-sg7-superficie")), hex(fondo(lista)),
                            "la lista desplegable tiene la superficie de la guía (" + mode + ")");
                    var celda = (Labeled) lista.lookup(".list-cell");
                    assertNotNull(celda, "la lista muestra sus opciones");
                    celda.applyCss();
                    assertEquals("Montserrat Medium", celda.getFont().getFamily(), "letra de la opción (" + mode + ")");
                    assertEquals(14.0, celda.getFont().getSize(), 0.01, "tamaño de la opción (" + mode + ")");
                    assertEquals(40.0, caja(celda).getHeight(), 0.5, "opción de 40 px (receta 30, " + mode + ")");
                    } finally {
                        esquina.hide(); // Esc cierra la lista y no el modal: se oculta antes de volver a `abrirYActuar`
                    }
                });
            } finally {
                cerrar(st);
            }
        }
    }

    /** La lista de la ventana emergente de una lista desplegable abierta, o null. */
    private static Node listaAbierta() {
        for (var w : Window.getWindows()) {
            if (w instanceof PopupWindow p && p.isShowing() && p.getScene() != null
                    && p.getScene().getRoot().lookup(".list-view") != null) {
                return p.getScene().getRoot().lookup(".list-view");
            }
        }
        return null;
    }

    /** Receta 28: el cuadro de la esquina y su nombre van centrados en la misma línea. */
    @Test
    void marcaDeEsquinaCentrada() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = ventana(mode);
            try {
                FxTest.onFx(() -> {
                    var fila = Confirmacion.marca("Roja", "corner-red");
                    var raiz = (BorderPane) st.getScene().getRoot();
                    raiz.setCenter(fila);
                    raiz.applyCss();
                    raiz.layout();
                    var cuadro = caja(fila.getChildren().get(0));
                    var t = caja(fila.getChildren().get(1));
                    var px = st.getScene().snapshot(null).getPixelReader();
                    // Fondo: un píxel a la derecha del texto. Tinta: la R mayúscula, sin la o ni la j.
                    int fondo = px.getArgb((int) Math.ceil(t.getMaxX()) + 6, (int) Math.floor(t.getMinY()) + 1);
                    int xIni = (int) Math.floor(t.getMinX());
                    int filaTop = Integer.MAX_VALUE;
                    int filaBase = Integer.MIN_VALUE;
                    for (int y = (int) Math.floor(t.getMinY()); y < (int) Math.ceil(t.getMaxY()); y++) {
                        for (int x = xIni; x < xIni + 6; x++) {
                            if (diferencia(px.getArgb(x, y), fondo) > 90) {
                                filaTop = Math.min(filaTop, y);
                                filaBase = Math.max(filaBase, y);
                            }
                        }
                    }
                    assertTrue(filaTop <= filaBase, "no se encuentra la tinta de la R (" + mode + ")");
                    double centroMayusculas = (filaTop + filaBase + 1) / 2.0;
                    double centroCuadro = (cuadro.getMinY() + cuadro.getMaxY()) / 2.0;
                    assertEquals(centroMayusculas, centroCuadro, 1.0,
                            "el centro del cuadro (" + centroCuadro + ") no cae en el de las mayúsculas ("
                                    + centroMayusculas + ") (" + mode + ")");
                    return null;
                });
            } finally {
                cerrar(st);
            }
        }
    }

    private static int diferencia(int argb, int fondo) {
        int d = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            d += Math.abs(((argb >> shift) & 0xff) - ((fondo >> shift) & 0xff));
        }
        return d;
    }

    /** Receta 30: el menú ⋯ es una superficie con radio 12, borde linea y opciones de 40 px. */
    @Test
    void menuDeAccionesV7() throws Exception {
        for (var mode : Theme.Mode.values()) {
            var st = FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                var menu = new ActionMenu("Más acciones de la pelea 3");
                menu.add("Editar la pelea", () -> { });
                menu.add("Anular resultado", () -> { });
                menu.separator();
                menu.add("Eliminar", () -> { });
                var raiz = new BorderPane(menu);
                raiz.getStyleClass().add("app-root");
                var s = new Stage();
                var scene = new Scene(raiz, 1100, 700);
                Theme.apply(scene);
                s.setScene(scene);
                s.show();
                return s;
            });
            try {
                FxTest.onFx(() -> {
                    var menu = (ActionMenu) ((BorderPane) st.getScene().getRoot()).getCenter();
                    menu.show();
                    return null;
                });
                FxTest.onFx(() -> {
                    var popup = popupDeMenu();
                    assertNotNull(popup, "el menú ⋯ debe abrir su lista; ventanas: " + Window.getWindows().stream()
                            .map(w -> w.getClass().getSimpleName() + (w.isShowing() ? "" : "(oculta)")
                                    + (w.getScene() == null ? "" : w.getScene().getRoot().getStyleClass().toString()))
                            .toList());
                    var raiz = popup.getScene().getRoot();
                    raiz.applyCss();
                    raiz.layout();
                    assertNotNull(fondo(popup), "el menú no pinta su fondo; árbol: " + arbol(raiz, ""));
                    assertNotNull(borde(popup), "el menú no pinta su borde");
                    assertEquals(hex(token(mode, "-sg7-superficie")), hex(fondo(popup)), "superficie del menú " + mode);
                    assertEquals(12.0, radio(popup), 0.01, "radio del menú (receta 30)");
                    assertEquals(Color.TRANSPARENT, popup.getScene().getFill(),
                            "la escena del menú debe ser transparente para que el radio 12 no deje esquinas cuadradas");
                    var linea = popup.lookup(".separator .line");
                    assertNotNull(linea, "el separador del menú debe pintar su línea");
                    assertEquals(hex(token(mode, "-sg7-linea")), hex(fondo(linea)),
                            "el separador del menú es «linea» en " + mode + " (no el negro por defecto)");
                    assertEquals(hex(token(mode, "-sg7-linea")), hex(borde(popup)), "borde del menú");
                    var opcion = popup.lookup(".menu-item");
                    assertNotNull(opcion, "falta una opción del menú");
                    assertTrue(opcion.getBoundsInParent().getHeight() >= 40.0,
                            "opción de 40 px: " + opcion.getBoundsInParent().getHeight());
                    assertEquals(hex(token(mode, "-sg7-texto")), hex(texto(opcion.lookup(".label"))),
                            "texto de la opción " + mode);
                    ((ActionMenu) ((BorderPane) st.getScene().getRoot()).getCenter()).hide();
                    return null;
                });
            } finally {
                cerrar(st);
            }
        }
    }

    /**
     * Capturas para el crítico (SIGEBOX_SCREENSHOTS): cada receta con sus estados, en claro y oscuro, a 1280×800 y
     * 1100×700, con el {@link Modal} real. El render de JavaFX se sincroniza en un pulso, así que cada estado se
     * captura tras una pausa corta. El descuento replica la forma de {@code DescuentosPanel.rondaDialog}, que es
     * paquete privado, con la misma marca de esquina.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeDialogosV7() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        for (var mode : Theme.Mode.values()) {
            for (var tam : List.of(new double[] {1280, 800}, new double[] {1100, 700})) {
                var sufijo = (mode == Theme.Mode.DARK ? "oscuro" : "claro") + "-" + (int) tam[0] + "x" + (int) tam[1];
                var st = ventana(mode, tam[0], tam[1]);
                try {
                    var punto = new TerminationService.Punto(3, "2:10");
                    abrirYCapturar(st, () -> TerminarEnVivo.DIALOGS.ask(st, punto), List.of(
                            new Paso(null, out.resolve("terminar-incompleto-" + sufijo + ".png")),
                            new Paso(() -> {
                                var modal = modal(raiz(st));
                                combo(modal, MotivoTerminacion.class).getSelectionModel().select(
                                        Arrays.stream(MotivoTerminacion.values()).filter(TerminationService::requiresCorner)
                                                .findFirst().orElseThrow());
                                combo(modal, Esquina.class).getSelectionModel().select(Esquina.AZUL);
                            }, out.resolve("terminar-completo-" + sufijo + ".png")),
                            new Paso(() -> cancelar(modal(raiz(st))).requestFocus(),
                                    out.resolve("terminar-foco-" + sufijo + ".png")),
                            new Paso(() -> combo(modal(raiz(st)), Esquina.class).show(),
                                    out.resolve("lista-esquina-" + sufijo + ".png"), true),
                            new Paso(() -> combo(modal(raiz(st)), Esquina.class).hide(), null)));

                    // Textos reales: RoundsScreen.cierreSinJueces / palabraCierre, TerminationScreen y DescuentosPanel.
                    abrirYCapturar(st, () -> Confirmacion.mostrar(Confirmacion.of(
                            "Falta la tarjeta de el juez 3. Si cierras, se le pedirá tardía.",
                            "Cerrar round 2 sin el juez 3", "Esperar")), List.of(
                            new Paso(null, out.resolve("aviso-cierre-" + sufijo + ".png"))));

                    abrirYCapturar(st, () -> Confirmacion.mostrar(Confirmacion.palabra(
                            "Escribe AVANZAR para cerrar el round 2", "Cerrar round 2", "Esperar")), List.of(
                            new Paso(null, out.resolve("palabra-avanzar-" + sufijo + ".png"))));

                    abrirYCapturar(st, () -> Confirmacion.mostrar(Confirmacion.of(
                            "¿Terminar la pelea por KO en el round 3? Se cierra con su resultado y no se puede deshacer.",
                            "Terminar pelea", "Volver")), List.of(
                            new Paso(null, out.resolve("aviso-terminar-" + sufijo + ".png"))));

                    abrirYCapturar(st, () -> Confirmacion.mostrar(Confirmacion.palabra(
                            "Escribe TERMINAR para confirmar", "Terminar pelea", "Volver")), List.of(
                            new Paso(null, out.resolve("palabra-terminar-" + sufijo + ".png"))));

                    abrirYCapturar(st, () -> Confirmacion.mostrar(descuento()), List.of(
                            new Paso(null, out.resolve("descuento-" + sufijo + ".png"))));

                    abrirYCapturar(st, () -> Confirmacion.mostrar(motivoAnular()), List.of(
                            new Paso(null, out.resolve("anular-" + sufijo + ".png"))));

                    abrirYCapturar(st, () -> FuncionScreen.DIALOGS.roundsJueces(filaDePrueba()), List.of(
                            new Paso(null, out.resolve("rounds-jueces-" + sufijo + ".png"))));

                    capturarMenu(mode, out.resolve("menu-" + sufijo + ".png"));
                } finally {
                    cerrar(st);
                }
            }
        }
    }

    /**
     * Receta 29: la tarjeta de Desempate con el panel real ({@code DesempatePanel.of}) dentro de su tarjeta de Resultado,
     * en los dos temas a 1100×700: sin pedir, «N de M jueces eligieron», dividido con Roja y Azul, y el menú «Capturar
     * su elección» abierto. Solo con SIGEBOX_SCREENSHOTS. Datos ficticios.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeDesempateV7() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var dir = Files.createTempDirectory("desempate-v7");
        for (var mode : Theme.Mode.values()) {
            var sufijo = mode == Theme.Mode.DARK ? "oscuro" : "claro";
            capturaDesempate(dir, mode, out.resolve("desempate-sin-pedir-" + sufijo + ".png"), 3, 0, Pulsa.NADA);
            capturaDesempate(dir, mode, out.resolve("desempate-n-de-m-" + sufijo + ".png"), 3, 2, Pulsa.NADA);
            capturaDesempate(dir, mode, out.resolve("desempate-dividido-" + sufijo + ".png"), 2, 2, Pulsa.NADA);
            capturaDesempate(dir, mode, out.resolve("desempate-capturar-menu-" + sufijo + ".png"), 3, 2, Pulsa.MENU);
            // Las confirmaciones reales: el diálogo abierto por cada acción, con la misma marca y textos que la app.
            capturaDesempate(dir, mode, out.resolve("desempate-confirmar-pedir-" + sufijo + ".png"), 3, 0, Pulsa.PEDIR);
            capturaDesempate(dir, mode, out.resolve("desempate-confirmar-decidir-" + sufijo + ".png"), 2, 2,
                    Pulsa.DECIDIR);
            capturaDesempate(dir, mode, out.resolve("desempate-confirmar-capturar-" + sufijo + ".png"), 3, 2,
                    Pulsa.CAPTURAR);
        }
    }

    /** Qué se pulsa en la tarjeta de Desempate antes de capturar: nada, el menú «Capturar su elección», o una acción. */
    private enum Pulsa { NADA, MENU, PEDIR, DECIDIR, CAPTURAR }

    private static void capturaDesempate(Path dir, Theme.Mode mode, Path file, int jueces, int eligen, Pulsa pulsa)
            throws Exception {
        var fallo = new AtomicReference<Throwable>();
        FxTest.onFx(() -> {
            if (Theme.mode() != mode) {
                Theme.toggle();
            }
            return null;
        });
        var f = "P" + jueces + eligen + pulsa + mode;
        try (var db = Database.open(dir.resolve(f + ".db"))) {
            var service = new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            new PeleaRepository(db).save(new Pelea(f, "Ana Pérez", "Bea Ruiz", 1, jueces, EstadoPelea.TERMINADA,
                    "2026-12-14"));
            new RoundRepository(db).save(new Round(f, 1, EstadoRound.CERRADO, 1L, 2L, false));
            int[][] puntos = jueces == 3 ? new int[][] {{10, 9}, {9, 10}, {10, 10}} : new int[][] {{10, 9}, {9, 10}};
            for (int j = 0; j < jueces; j++) {
                new TarjetaRoundRepository(db).save(new TarjetaRound(f, j + 1, 1, puntos[j][0], puntos[j][1],
                        EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 1L));
                new TarjetaFinalRepository(db).save(new TarjetaFinal(f, j + 1, "ab".repeat(32), 1L), "firma");
            }
            if (eligen > 0) {
                service.pedirDesempate(f);
            }
            for (int j = 1; j <= eligen; j++) {
                service.capturarDesempate(f, j, j % 2 == 1 ? Esquina.ROJA : Esquina.AZUL);
            }
            DesempatePanel.Confirma confirma = (o, texto, hacer, quedarse) -> {
                // Con la confirmación abierta, se captura su escena y se cierra con Esc (como cancelarla).
                var alert = Confirmacion.of(texto, hacer, quedarse);
                alert.initOwner(o);
                var pausa = new PauseTransition(Duration.millis(350));
                pausa.setOnFinished(e -> {
                    try {
                        capturar(o.getScene(), file);
                    } catch (Throwable t) {
                        fallo.set(t);
                    } finally {
                        ModalTest.cerrarTodo();
                    }
                });
                pausa.play();
                return Confirmacion.acepta(Confirmacion.mostrar(alert));
            };
            var stage = FxTest.onFx(() -> {
                var card = Ui.card();
                card.getStyleClass().add("resultado-tarjeta");
                card.getChildren().add(DesempatePanel.of(service, f, jueces, confirma, new Label(),
                        () -> { }));
                card.setMaxWidth(Region.USE_PREF_SIZE); // la tarjeta mide lo suyo, como en la página de Resultado
                card.setMaxHeight(Region.USE_PREF_SIZE);
                var pagina = new StackPane(card);
                pagina.setPadding(new javafx.geometry.Insets(24));
                StackPane.setAlignment(card, javafx.geometry.Pos.TOP_LEFT);
                pagina.getStyleClass().add("resultado-v7");
                var root = new BorderPane(pagina); // como en la app: el modal queda fuera de la página de Resultado
                root.getStyleClass().add("app-root");
                var s = new Stage();
                var scene = new Scene(root, 1100, 700);
                Theme.apply(scene);
                s.setScene(scene);
                s.show();
                return s;
            });
            try {
                if (pulsa == Pulsa.PEDIR || pulsa == Pulsa.DECIDIR || pulsa == Pulsa.CAPTURAR) {
                    FxTest.onFx(() -> {
                        if (pulsa == Pulsa.PEDIR) {
                            ((Button) stage.getScene().lookup("#pedir-desempate")).fire();
                        } else if (pulsa == Pulsa.DECIDIR) {
                            ((Button) stage.getScene().lookup("#decide-azul")).fire();
                        } else {
                            ((Button) stage.getScene().lookup("#capturar-3")).getContextMenu().getItems().get(0).fire();
                        }
                        return null;
                    });
                    assertNull(fallo.get(), "la captura de la confirmación falló");
                } else if (pulsa == Pulsa.MENU) {
                    FxTest.onFx(() -> {
                        ((Button) stage.getScene().lookup("#capturar-3")).fire();
                        return null;
                    });
                    Thread.sleep(400); // un pulso: la lista pinta su hoja y su diseño
                    FxTest.onFx(() -> {
                        var pop = popupDeMenu();
                        assertNotNull(pop, "el menú «Capturar su elección» debe abrirse");
                        capturar(pop.getScene(), file);
                        return null;
                    });
                } else {
                    FxTest.onFx(() -> {
                        capturar(stage.getScene(), file);
                        return null;
                    });
                }
            } finally {
                cerrar(stage);
            }
        }
    }

    /** Un paso de captura: una acción sobre el diálogo abierto (o ninguna) y el PNG tras esperar un pulso. */
    private record Paso(Runnable accion, Path captura, boolean lista) {
        Paso(Runnable accion, Path captura) {
            this(accion, captura, false);
        }
    }

    /**
     * Abre el diálogo con {@code abrir} en el bucle anidado del modal y aplica cada paso capturando tras una pausa.
     * Al terminar, cierra con Esc para que {@code abrir} devuelva el control.
     */
    private static void abrirYCapturar(Stage st, Supplier<?> abrir, List<Paso> pasos) throws Exception {
        var fallo = new AtomicReference<Throwable>();
        var fin = new CountDownLatch(1);
        FxTest.start();
        Platform.runLater(() -> {
            var siguiente = new int[] {0};
            Runnable[] paso = new Runnable[1];
            paso[0] = () -> {
                try {
                    if (siguiente[0] >= pasos.size()) {
                        ModalTest.cerrarTodo();
                        return;
                    }
                    var actual = pasos.get(siguiente[0]++);
                    if (actual.accion() != null) {
                        actual.accion().run();
                    }
                    var pausa = new PauseTransition(Duration.millis(250));
                    pausa.setOnFinished(e -> {
                        try {
                            if (actual.captura() != null) {
                                // La lista desplegable es otra ventana: se captura su escena, no la del modal.
                                capturar(actual.lista() ? listaAbierta().getScene() : st.getScene(), actual.captura());
                            }
                        } catch (Throwable t) {
                            fallo.set(t);
                            ModalTest.cerrarTodo();
                        }
                        paso[0].run();
                    });
                    pausa.play();
                } catch (Throwable t) {
                    fallo.set(t);
                    ModalTest.cerrarTodo();
                }
            };
            var primera = new PauseTransition(Duration.millis(250));
            primera.setOnFinished(e -> paso[0].run());
            primera.play();
            try {
                abrir.get();
            } catch (Throwable t) {
                fallo.set(t);
            } finally {
                fin.countDown();
            }
        });
        if (!fin.await(60, TimeUnit.SECONDS)) {
            throw new AssertionError("la captura no terminó");
        }
        if (fallo.get() instanceof Error err) {
            throw err;
        }
        if (fallo.get() != null) {
            throw new AssertionError(fallo.get());
        }
    }

    /**
     * Un descuento como el de {@code DescuentosPanel.rondaDialog} con textos reales: la pregunta, el cuadro de la Roja
     * con su nombre (receta 28) y el botón rojo «Aplicar −1 a Roja en el round 1».
     */
    private static Dialog<Integer> descuento() {
        var d = new ChoiceDialog<>(1, List.of(1, 2, 3));
        d.setTitle("Descuento");
        d.setHeaderText("Quitar 1 punto a la esquina roja. ¿En qué round?");
        d.setContentText("Round");
        d.getDialogPane().getButtonTypes().setAll(new ButtonType("No aplicar", ButtonBar.ButtonData.CANCEL_CLOSE),
                new ButtonType("Aplicar \u22121 a Roja en el round 1", ButtonBar.ButtonData.OK_DONE));
        d.getDialogPane().getProperties().put(Confirmacion.MARCA, Confirmacion.marca("Roja", "corner-red"));
        return Theme.dialog(d);
    }

    /**
     * Receta 30 en el grupo de exportar (Resultado): {@code Exportar.menu} abierto con PDF, CSV y Excel, en los dos
     * temas. Solo con SIGEBOX_SCREENSHOTS. Datos ficticios.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaDelMenuExportarV7() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        for (var mode : Theme.Mode.values()) {
            var sufijo = mode == Theme.Mode.DARK ? "oscuro" : "claro";
            var st = FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                var boton = Exportar.menu(Ui.secondary("Exportar"), () -> "resultado-pelea-3", () -> new byte[0],
                        () -> new byte[0], () -> new byte[0], new Label(), Exportar.DIALOGO);
                var raiz = new StackPane(boton);
                raiz.getStyleClass().add("app-root");
                raiz.setPadding(new javafx.geometry.Insets(24));
                StackPane.setAlignment(boton, javafx.geometry.Pos.TOP_LEFT);
                var s = new Stage();
                var scene = new Scene(raiz, 1100, 700);
                Theme.apply(scene);
                s.setScene(scene);
                s.show();
                return s;
            });
            try {
                FxTest.onFx(() -> {
                    ((Button) st.getScene().lookup(".button")).fire();
                    return null;
                });
                Thread.sleep(400); // un pulso: la lista pinta su hoja y su diseño
                FxTest.onFx(() -> {
                    var pop = popupDeMenu();
                    assertNotNull(pop, "el menú de exportar debe abrirse");
                    capturar(pop.getScene(), out.resolve("exportar-menu-" + sufijo + ".png"));
                    return null;
                });
            } finally {
                cerrar(st);
            }
        }
    }

    /** Anular un descuento como {@code DescuentosPanel.motivoDialog(ROJA, …)}, con su pregunta real y su marca. */
    private static TextInputDialog motivoAnular() {
        var d = new TextInputDialog();
        d.setTitle("Anular descuento");
        d.setHeaderText("Anular: Round 1 · −1 roja. ¿Por qué?");
        d.setContentText("Motivo");
        d.getDialogPane().getButtonTypes().setAll(new ButtonType("No anular", ButtonBar.ButtonData.CANCEL_CLOSE),
                new ButtonType("Anular descuento", ButtonBar.ButtonData.OK_DONE));
        d.getDialogPane().getProperties().put(Confirmacion.MARCA, Confirmacion.marca("Roja", "corner-red"));
        return Theme.dialog(d);
    }

    private static void capturarMenu(Theme.Mode mode, Path archivo) throws Exception {
        var st = FxTest.onFx(() -> {
            if (Theme.mode() != mode) {
                Theme.toggle();
            }
            var menu = new ActionMenu("Más acciones de la pelea 3");
            menu.add("Editar la pelea", () -> { });
            menu.separator();
            menu.add("Quitar", () -> { });
            menu.add("Dar de baja", () -> { });
            var s = new Stage();
            var scene = new Scene(new BorderPane(menu), 1100, 700);
            Theme.apply(scene);
            s.setScene(scene);
            s.show();
            menu.show();
            return s;
        });
        try {
            Thread.sleep(400); // un pulso para que la lista pinte su hoja y su diseño
            FxTest.onFx(() -> {
                var popup = popupDeMenu();
                assertNotNull(popup, "el menú debe abrirse para capturarlo");
                capturar(popup.getScene(), archivo);
                return null;
            });
        } finally {
            cerrar(st);
        }
    }

    private static void capturar(Scene escena, Path archivo) {
        escena.getRoot().applyCss();
        escena.getRoot().layout();
        var img = escena.snapshot(null);
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        try {
            Files.createDirectories(archivo.getParent());
            ImageIO.write(buf, "png", archivo.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** La hoja nueva no lleva colores literales y el rojo y el azul solo van en su esquina o en la acción principal. */
    @Test
    void hojaDialogosV7SinLiteralesNiRojoFueraDeSuEsquina() throws Exception {
        var css = ThemeTest.read(ThemeV7Test.DIR + "v7-dialogos.css");
        var sinComentarios = ThemeV7Test.sinComentarios(css);
        assertFalse(LITERAL.matcher(sinComentarios).find(), "colores literales en v7-dialogos.css");
        assertEquals(List.of(), ThemeV7Test.fueraDeSuEsquina(css), "v7-dialogos.css");
    }

    // ---- Ayudas ----

    private record Caso(String nombre, Supplier<Dialog<?>> dialogo, String hacer) {
    }

    /** Las confirmaciones de §8.4 que este módulo construye: aviso, palabra, elección y motivo. */
    private static List<Caso> casos() {
        return List.of(
                new Caso("aviso de cerrar round", () -> Confirmacion.of("¿Cerrar el round 2 sin tarjeta del Juez 3?",
                        "Cerrar round", "Esperar"), "Cerrar round"),
                new Caso("aviso de terminar", () -> Confirmacion.of("¿Terminar la pelea por Corte en el round 3?",
                        "Terminar pelea", "Volver"), "Terminar pelea"),
                new Caso("palabra", () -> Confirmacion.palabra("Escribe TERMINAR para confirmar", "Terminar pelea",
                        "Volver"), "Terminar pelea"),
                new Caso("elección de descuento", () -> {
                    var d = new ChoiceDialog<>(1, List.of(1, 2, 3));
                    d.getDialogPane().getButtonTypes().setAll(new ButtonType("No aplicar", ButtonBar.ButtonData.CANCEL_CLOSE),
                            new ButtonType("Aplicar \u22121 a Roja en el round 1", ButtonBar.ButtonData.OK_DONE));
                    return Theme.dialog(d);
                }, "Aplicar \u22121 a Roja en el round 1"),
                new Caso("motivo de anular", () -> {
                    var d = Theme.dialog(new TextInputDialog());
                    d.getDialogPane().getButtonTypes().setAll(new ButtonType("No anular", ButtonBar.ButtonData.CANCEL_CLOSE),
                            new ButtonType("Anular descuento", ButtonBar.ButtonData.OK_DONE));
                    return d;
                }, "Anular descuento"));
    }

    /** Una ventana de la app con su tema: la raíz lleva {@code app-root}, como la de App. */
    private static Stage ventana(Theme.Mode mode) throws Exception {
        return ventana(mode, 1100, 700);
    }

    private static Stage ventana(Theme.Mode mode, double ancho, double alto) throws Exception {
        return FxTest.onFx(() -> {
            if (Theme.mode() != mode) {
                Theme.toggle();
            }
            var raiz = new BorderPane(new Label("Pantalla de fondo"));
            raiz.getStyleClass().add("app-root");
            var s = new Stage();
            var scene = new Scene(raiz, ancho, alto);
            Theme.apply(scene);
            s.setScene(scene);
            s.show();
            return s;
        });
    }

    private static void cerrar(Stage st) throws Exception {
        FxTest.onFx(() -> {
            st.close();
            return null;
        });
    }

    private static Parent raiz(Stage st) {
        var raiz = st.getScene().getRoot();
        raiz.applyCss();
        raiz.layout();
        return (Parent) raiz;
    }

    private static Node modal(Node raiz) {
        return raiz.lookup(".modal");
    }

    private static String titulo(Node raiz) {
        return ((Labeled) raiz.lookup(".modal-titulo")).getText();
    }

    /** El botón de cancelar del modal (el de la clase {@code modal-cancelar}), sea cual sea su texto. */
    private static Button cancelar(Node modal) {
        return modal.lookupAll(".modal-cancelar").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .findFirst().orElseThrow(() -> new AssertionError("falta el botón de cancelar del modal"));
    }

    /** Árbol de nodos con sus clases, para ver dónde pinta cada uno (solo para los mensajes de fallo). */
    private static String arbol(Node n, String sangria) {
        var out = new StringBuilder(sangria + n.getClass().getSimpleName() + n.getStyleClass() + "\n");
        if (n instanceof Parent p && sangria.length() < 12) {
            for (var hijo : p.getChildrenUnmodifiable()) {
                out.append(arbol(hijo, sangria + "  "));
            }
        }
        return out.toString();
    }

    private static Button boton(Node modal, String texto) {
        return modal.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> texto.equals(b.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("falta el botón «" + texto + "»"));
    }

    @SuppressWarnings("unchecked")
    private static <E> ComboBox<E> combo(Node modal, Class<E> tipo) {
        return modal.lookupAll(".combo-box").stream().filter(ComboBox.class::isInstance).map(n -> (ComboBox<E>) n)
                .filter(c -> !c.getItems().isEmpty() && tipo.isInstance(c.getItems().get(0))).findFirst()
                .orElseThrow(() -> new AssertionError("falta el selector de " + tipo.getSimpleName()));
    }

    /** La lista de un menú abierto: el nodo {@code context-menu} dentro de la ventana emergente. */
    private static Node popupDeMenu() {
        for (var w : Window.getWindows()) {
            if (w instanceof PopupWindow p && p.isShowing() && p.getScene() != null) {
                // El envoltorio (CSSBridge) también lleva la clase; la lista pintada es la que no contiene otra.
                for (var n : p.getScene().getRoot().lookupAll(".context-menu")) {
                    if (n.lookupAll(".context-menu").size() == 1) {
                        return n;
                    }
                }
            }
        }
        return null;
    }

    /** Valor de un token de la guía §2.1 en el tema dado (columna 3 = claro, 4 = oscuro). */
    private static Color token(Theme.Mode mode, String nombre) {
        try {
            Map<String, String> tokens = ThemeV7Test.tokensDeLaGuia(mode == Theme.Mode.DARK ? 4 : 3);
            return Color.web(tokens.get(nombre));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Color color(Paint p) {
        return p instanceof Color c ? c : null;
    }

    private static Color fondo(Node n) {
        if (!(n instanceof Region r) || r.getBackground() == null || r.getBackground().getFills().isEmpty()) {
            return null;
        }
        return color(r.getBackground().getFills().get(0).getFill());
    }

    private static double radio(Node n) {
        return ((Region) n).getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius();
    }

    private static Color borde(Node n) {
        if (!(n instanceof Region r) || r.getBorder() == null || r.getBorder().getStrokes().isEmpty()) {
            return null;
        }
        return color(r.getBorder().getStrokes().get(0).getTopStroke());
    }

    private static double grosor(Node n) {
        return ((Region) n).getBorder().getStrokes().get(0).getWidths().getTop();
    }

    private static Color texto(Node n) {
        return n instanceof Labeled l ? color(l.getTextFill()) : null;
    }

    private static double opacidad(Node n) {
        double o = 1;
        for (Node c = n; c != null; c = c.getParent()) {
            o *= c.getOpacity();
        }
        return o;
    }

    /** La caja del nodo en coordenadas de su escena (ancho y posición reales). */
    private static javafx.geometry.Bounds caja(Node n) {
        return n.localToScene(n.getBoundsInLocal());
    }

    private static Point2D pantalla(Node n) {
        return n.localToScene(0, 0);
    }

    private static String hex(Color c) {
        if (c == null) {
            throw new AssertionError("el nodo no tiene color pintado (fondo, borde o texto ausentes)");
        }
        return String.format("#%02X%02X%02X", Math.round(c.getRed() * 255), Math.round(c.getGreen() * 255),
                Math.round(c.getBlue() * 255));
    }

    private static double contraste(String a, String b) {
        return ThemeTest.contrast(a, b);
    }
}
