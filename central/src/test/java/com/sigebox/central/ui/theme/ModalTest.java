package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** DSK-115: «Modal» abre el contenido encima de la pantalla, en la misma ventana, y espera la respuesta. */
public class ModalTest {

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @AfterEach
    void sinMovimientoReducido() {
        Theme.setReducedMotion(null);
    }

    /** Una ventana de la app: la raíz lleva la clase {@code app-root}, como la de {@code App}. */
    static Stage ventana() throws Exception {
        return FxTest.onFx(() -> {
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            raiz.setCenter(new Label("Pantalla de fondo"));
            var st = new Stage();
            st.setScene(new Scene(raiz, 1100, 700));
            st.show();
            return st;
        });
    }

    public static int ventanas() {
        return Window.getWindows().size();
    }

    public static boolean modalAbierto(Scene escena) {
        return !escena.getRoot().lookupAll(".modal").isEmpty();
    }

    static void tecla(Node destino, KeyCode codigo) {
        Event.fireEvent(destino, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", codigo, false, false, false, false));
    }

    static void clicEnVelo(Node velo) {
        velo.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1, false, false,
                false, false, true, false, false, false, false, true, null));
    }

    /** Cierra cualquier diálogo que siga abierto, con Esc, para que la prueba no se quede esperando. */
    static void cerrarTodo() {
        for (var w : List.copyOf(Window.getWindows())) {
            if (w.isShowing() && w.getScene() != null) {
                var destino = w.getScene().getFocusOwner() != null ? w.getScene().getFocusOwner()
                        : w.getScene().getRoot();
                tecla(destino, KeyCode.ESCAPE);
            }
        }
    }

    /**
     * Ejecuta {@code abrir} en el hilo de JavaFX, que queda en el bucle anidado del modal, y mientras tanto corre
     * {@code durante} (en ese mismo bucle). Devuelve lo que devuelve {@code abrir}.
     */
    public static <T> T abrirYActuar(Supplier<T> abrir, Runnable durante) throws Exception {
        FxTest.start();
        var fallo = new AtomicReference<Throwable>();
        var hecho = new CountDownLatch(1);
        var out = new CompletableFuture<T>();
        Platform.runLater(() -> {
            Platform.runLater(() -> {
                try {
                    durante.run();
                } catch (Throwable t) {
                    fallo.set(t);
                } finally {
                    cerrarTodo();
                    hecho.countDown();
                }
            });
            try {
                out.complete(abrir.get());
            } catch (Throwable t) {
                out.completeExceptionally(t);
            }
        });
        T resultado;
        try {
            resultado = out.get(15, TimeUnit.SECONDS);
            if (!hecho.await(15, TimeUnit.SECONDS)) {
                throw new AssertionError("el bloque de comprobación no terminó");
            }
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof Exception ex) {
                throw ex;
            }
            throw new AssertionError(e.getCause());
        }
        if (fallo.get() != null) {
            if (fallo.get() instanceof Error err) {
                throw err;
            }
            throw (Exception) fallo.get();
        }
        return resultado;
    }

    static Node cuadro(Scene escena) {
        return escena.getRoot().lookup(".modal");
    }

    static Node velo(Scene escena) {
        return escena.getRoot().lookup(".modal-velo");
    }

    static VBox formulario(double ancho, double alto) {
        var caja = new VBox(12, new Label("Cuerpo del modal"), new TextField(), new Button("Guardar"));
        var relleno = new Region();
        relleno.setPrefSize(ancho, alto);
        caja.getChildren().add(relleno);
        return caja;
    }

    @Test
    void elModalSeAbreEnLaMismaVentanaSinCrearOtra() throws Exception {
        var st = ventana();
        try {
            int antes = FxTest.onFx(ModalTest::ventanas);
            var aceptado = abrirYActuar(() -> new Modal("Mover de lugar", formulario(200, 80), "Intercambiar")
                    .mostrar(), () -> {
                        assertEquals(antes, ventanas(), "el modal no debe crear una ventana nueva");
                        assertTrue(modalAbierto(st.getScene()), "el modal debe estar dentro de la escena");
                        assertTrue(velo(st.getScene()) != null, "debe haber un velo oscuro");
                    });
            assertFalse(aceptado, "Esc cancela");
            assertEquals(antes, FxTest.onFx(ModalTest::ventanas));
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void elModalMideComoMucho560DeAncho() throws Exception {
        var st = ventana();
        try {
            abrirYActuar(() -> new Modal("Mover de lugar", formulario(2000, 1500), "Intercambiar").mostrar(), () -> {
                var escena = st.getScene();
                escena.getRoot().layout();
                var c = cuadro(escena);
                assertTrue(c != null, "debe haber un modal");
                assertTrue(c.getLayoutBounds().getWidth() <= 560.5,
                        "ancho " + c.getLayoutBounds().getWidth() + " > 560");
                assertTrue(c.getLayoutBounds().getHeight() <= 0.8 * escena.getHeight() + 0.5,
                        "alto " + c.getLayoutBounds().getHeight() + " > 80 % de " + escena.getHeight());
                assertTrue(c.lookup(".scroll-pane") instanceof ScrollPane, "el contenido se desplaza por dentro");
            });
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void elModalCreceConSuContenidoHastaElOchentaPorCientoSinDesplazarse() throws Exception {
        var st = FxTest.onFx(() -> {
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            var s = new Stage();
            s.setScene(new Scene(raiz, 1100, 700));
            s.show();
            return s;
        });
        try {
            // Contenido de unos 380 px: con el encabezado y los botones, el cuadro debe medir más de 400 px.
            abrirYActuar(() -> new Modal("Resultado de papel", formulario(200, 380), "Guardar resultado").mostrar(),
                    () -> {
                        var escena = st.getScene();
                        escena.getRoot().layout();
                        var c = cuadro(escena);
                        assertTrue(c != null, "debe haber un modal");
                        double alto = c.getLayoutBounds().getHeight();
                        assertTrue(alto > 400, "el cuadro debe crecer con su contenido: mide " + alto + " px");
                        assertTrue(alto <= 0.8 * escena.getHeight() + 0.5, "no debe pasar del 80 % del alto: " + alto);
                        assertTrue(c.getLayoutBounds().getWidth() <= 560.5, "no debe pasar de 560 px de ancho");
                    });
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void escOElVeloCancelanSinCambios() throws Exception {
        var st = ventana();
        try {
            var cancelado = abrirYActuar(() -> new Modal("Mover de lugar", formulario(200, 80), "Intercambiar")
                    .mostrar(), () -> {
                        assertTrue(modalAbierto(st.getScene()), "el modal debe abrirse");
                        tecla(st.getScene().getFocusOwner(), KeyCode.ESCAPE);
                        assertFalse(modalAbierto(st.getScene()), "Esc debe cerrar el modal");
                    });
            assertFalse(cancelado, "Esc debe cancelar");
            assertFalse(modalAbierto(st.getScene()), "al cancelar no debe quedar nada abierto");

            var porVelo = abrirYActuar(() -> new Modal("Mover de lugar", formulario(200, 80), "Intercambiar")
                    .mostrar(), () -> {
                        assertTrue(modalAbierto(st.getScene()), "el modal debe abrirse");
                        clicEnVelo(velo(st.getScene()));
                        assertFalse(modalAbierto(st.getScene()), "un clic en el velo debe cerrar el modal");
                    });
            assertFalse(porVelo, "un clic en el velo debe cancelar");
            assertFalse(modalAbierto(st.getScene()));
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void enterAceptaLaAccionPrincipalYNoCierraSiEstaDeshabilitada() throws Exception {
        var st = ventana();
        try {
            var listo = new javafx.beans.property.SimpleBooleanProperty(false);
            var aceptado = abrirYActuar(() -> new Modal("Anular", formulario(200, 80), "Anular").aceptable(listo)
                    .mostrar(), () -> {
                        assertTrue(modalAbierto(st.getScene()), "el modal debe abrirse");
                        tecla(st.getScene().getFocusOwner(), KeyCode.ENTER);
                        assertTrue(modalAbierto(st.getScene()), "con la acción deshabilitada Enter no cierra");
                        listo.set(true);
                        tecla(st.getScene().getFocusOwner(), KeyCode.ENTER);
                    });
            assertTrue(aceptado, "Enter acepta cuando la acción principal está habilitada");
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void elFocoEmpiezaEnElPrimerCampoYNoSaleDelModal() throws Exception {
        var st = ventana();
        try {
            abrirYActuar(() -> new Modal("Mover de lugar", formulario(200, 80), "Intercambiar").mostrar(), () -> {
                var escena = st.getScene();
                var c = cuadro(escena);
                assertTrue(escena.getFocusOwner() instanceof TextField, "el foco debe empezar en el primer campo");
                for (int i = 0; i < 6; i++) {
                    tecla(escena.getFocusOwner(), KeyCode.TAB);
                    assertTrue(escena.getFocusOwner() != null && c.getScene().getFocusOwner() != null
                            && esDescendiente(escena.getFocusOwner(), (javafx.scene.Parent) c),
                            "el foco no debe salir del modal");
                }
            });
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void conMovimientoReducidoElModalAparecePorCompleto() throws Exception {
        var st = ventana();
        try {
            Theme.setReducedMotion(true);
            abrirYActuar(() -> new Modal("Mover de lugar", formulario(200, 80), "Intercambiar").mostrar(), () -> {
                var c = cuadro(st.getScene());
                assertTrue(c != null, "debe abrirse el modal");
                assertEquals(1.0, c.getOpacity(), 0.0001, "sin animación: opacidad completa");
            });
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    static boolean esDescendiente(javafx.scene.Node nodo, javafx.scene.Parent padre) {
        for (javafx.scene.Node n = nodo; n != null; n = n.getParent()) {
            if (n == padre) {
                return true;
            }
        }
        return false;
    }
}
