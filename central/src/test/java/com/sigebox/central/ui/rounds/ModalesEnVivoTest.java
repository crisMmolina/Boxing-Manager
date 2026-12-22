package com.sigebox.central.ui.rounds;

import static com.sigebox.central.ui.theme.ModalTest.modalAbierto;
import static com.sigebox.central.ui.theme.ModalTest.ventanas;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.Esquina;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-116: en En vivo, cerrar un round y los descuentos preguntan en modales de la misma ventana. */
public class ModalesEnVivoTest {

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
            Theme.setReducedMotion(null);
            return null;
        });
    }

    /** Una ventana como la de la app: su raíz lleva {@code app-root}, donde se abren los modales. */
    public static Stage ventanaDeLaApp() throws Exception {
        return FxTest.onFx(() -> {
            var raiz = new BorderPane(new Label("En vivo"));
            raiz.getStyleClass().add("app-root");
            var st = new Stage();
            st.setScene(new Scene(raiz, 1100, 700));
            st.show();
            return st;
        });
    }

    /** El cuadro del modal de arriba (el último abierto), o null. */
    public static Node modalDeArriba(Scene escena) {
        var todos = new ArrayList<>(escena.getRoot().lookupAll(".modal"));
        return todos.isEmpty() ? null : todos.get(todos.size() - 1);
    }

    /** El botón del modal de arriba con ese texto. */
    public static Button boton(Scene escena, String texto) {
        return modalDeArriba(escena).lookupAll(".button").stream().map(Button.class::cast)
                .filter(b -> texto.equals(b.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("no hay botón «" + texto + "» en el modal"));
    }

    /** Pulsa la acción principal del modal de arriba. */
    public static void aceptar(Scene escena) {
        ((Button) modalDeArriba(escena).lookup(".accion-principal")).fire();
    }

    public static void tecla(Scene escena, KeyCode codigo) {
        var destino = escena.getFocusOwner() != null ? escena.getFocusOwner() : escena.getRoot();
        Event.fireEvent(destino, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", codigo, false, false, false, false));
    }

    /**
     * Corre {@code abrir} en el hilo de JavaFX y, por cada modal que se abre en {@code escena}, el paso que le toca
     * (en el bucle de ese modal). Si al final queda un modal abierto, lo cancela con Esc. Devuelve lo que devuelve
     * {@code abrir}.
     */
    @SafeVarargs
    public static <T> T encadenar(Scene escena, Supplier<T> abrir, Consumer<Scene>... pasos) throws Exception {
        var fallo = new AtomicReference<Throwable>();
        var out = new CompletableFuture<T>();
        Platform.runLater(() -> {
            paso(escena, pasos, 0, null, fallo, 0);
            try {
                out.complete(abrir.get());
            } catch (Throwable t) {
                out.completeExceptionally(t);
            }
        });
        T r;
        try {
            r = out.get(20, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof Exception ex) {
                throw ex;
            }
            throw new AssertionError(e.getCause());
        }
        if (fallo.get() instanceof Error err) {
            throw err;
        }
        if (fallo.get() != null) {
            throw (Exception) fallo.get();
        }
        return r;
    }

    /** Espera (volviendo a la cola) a que haya un modal nuevo y le aplica el paso {@code i}. */
    private static void paso(Scene escena, Consumer<Scene>[] pasos, int i, Node anterior,
            AtomicReference<Throwable> fallo, int intentos) {
        Platform.runLater(() -> {
            var arriba = modalDeArriba(escena);
            boolean nuevo = arriba != null && arriba != anterior && arriba.getScene() != null;
            if (!nuevo) {
                if (intentos < 400 && (i < pasos.length || arriba != null)) {
                    paso(escena, pasos, i, anterior, fallo, intentos + 1);
                }
                return;
            }
            if (i >= pasos.length || fallo.get() != null) {
                tecla(escena, KeyCode.ESCAPE);
                return;
            }
            try {
                pasos[i].accept(escena);
            } catch (Throwable t) {
                fallo.set(t);
                tecla(escena, KeyCode.ESCAPE);
            }
            paso(escena, pasos, i + 1, arriba, fallo, 0);
        });
    }

    @Test
    void cerrarRoundConfirmaEnUnModalDeLaMismaVentana() throws Exception {
        var escena = ventana.getScene();
        int antes = FxTest.onFx(() -> ventanas());
        // Cancelar el aviso: no se cierra el round y no se pide la palabra.
        Optional<String> cancelado = encadenar(escena, () -> RoundsScreen.confirmarCierre(3, List.of(2)), s -> {
            assertEquals(antes, ventanas(), "el aviso no abre una ventana aparte");
            assertTrue(modalAbierto(s), "el aviso es un modal de la misma ventana");
            // Modo seguro: el foco empieza en «Esperar» y Enter no acepta el aviso.
            var foco = assertInstanceOf(Button.class, s.getFocusOwner(), "el foco empieza en un botón");
            assertEquals("Esperar", foco.getText(), "el foco empieza en la opción segura");
            boton(s, "Esperar").fire();
        });
        assertEquals(Optional.empty(), cancelado, "con «Esperar» no se cierra el round");

        // Aceptar el aviso y escribir la palabra: quien llama recibe la palabra, como antes.
        Optional<String> palabra = encadenar(escena, () -> RoundsScreen.confirmarCierre(3, List.of(2)),
                s -> aceptar(s),
                s -> {
                    assertEquals(antes, ventanas(), "la palabra no abre una ventana aparte");
                    var campo = (TextField) modalDeArriba(s).lookup(".text-field");
                    campo.setText(com.sigebox.central.service.RoundService.CONFIRM_WORD);
                    aceptar(s);
                });
        assertEquals(Optional.of(com.sigebox.central.service.RoundService.CONFIRM_WORD), palabra);
    }

    @Test
    void elAvisoDeCierreNoSeAceptaConEnter() throws Exception {
        var escena = ventana.getScene();
        var segundos = new ArrayList<String>();
        Optional<String> r = encadenar(escena, () -> RoundsScreen.confirmarCierre(2, List.of(1, 3)), s -> {
            // Enter (con el foco donde lo deja el modal) no debe pasar al paso de la palabra.
            tecla(s, KeyCode.ENTER);
            if (modalAbierto(s)) {
                boton(s, "Esperar").fire();
            }
        }, s -> segundos.add("se abrió la palabra"));
        assertEquals(Optional.empty(), r, "Enter no cierra el round");
        assertEquals(List.of(), segundos, "Enter no acepta el aviso");
    }

    @Test
    void elDescuentoPideRoundYMotivoEnModales() throws Exception {
        var escena = ventana.getScene();
        int antes = FxTest.onFx(() -> ventanas());
        Optional<Integer> round = encadenar(escena,
                () -> DescuentosPanel.DIALOGS.round(Esquina.ROJA, "¿En qué round?", List.of(1, 2, 3), 2), s -> {
                    assertEquals(antes, ventanas(), "el round no abre una ventana aparte");
                    assertTrue(modalAbierto(s));
                    @SuppressWarnings("unchecked")
                    var combo = (ComboBox<Integer>) modalDeArriba(s).lookup(".combo-box");
                    combo.setValue(3);
                    aceptar(s);
                });
        assertEquals(Optional.of(3), round, "quien llama recibe el round elegido");

        Optional<String> motivo = encadenar(escena, () -> DescuentosPanel.DIALOGS.motivo("¿Por qué se anula?"), s -> {
            assertEquals(antes, ventanas(), "el motivo no abre una ventana aparte");
            ((TextField) modalDeArriba(s).lookup(".text-field")).setText("Se aplicó a la esquina equivocada");
            aceptar(s);
        });
        assertEquals(Optional.of("Se aplicó a la esquina equivocada"), motivo);

        Optional<String> sinMotivo = encadenar(escena, () -> DescuentosPanel.DIALOGS.motivo("¿Por qué se anula?"),
                s -> tecla(s, KeyCode.ESCAPE));
        assertEquals(Optional.empty(), sinMotivo, "Esc no anula");
    }

    /** Capturas para el crítico: cada modal sobre la pantalla real de En vivo, en claro y en oscuro. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeLosModalesDeEnVivo(@TempDir java.nio.file.Path dir) throws Exception {
        var out = java.nio.file.Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        java.nio.file.Files.createDirectories(out);
        try (var rig = new EnVivoRig(dir, 3)) {
            for (var modo : Theme.Mode.values()) {
                var suf = modo == Theme.Mode.LIGHT ? "claro" : "oscuro";
                var st = FxTest.onFx(() -> {
                    if (Theme.mode() != modo) {
                        Theme.toggle();
                    }
                    var pantalla = rig.pantalla();
                    pantalla.getStyleClass().add("screen");
                    var pagina = new javafx.scene.layout.VBox(pantalla);
                    pagina.getStyleClass().add("content");
                    var raiz = new BorderPane(new javafx.scene.control.ScrollPane(pagina));
                    ((javafx.scene.control.ScrollPane) raiz.getCenter()).setFitToWidth(true);
                    raiz.getStyleClass().add("app-root");
                    var escena = new Scene(raiz, 1280, 800);
                    Theme.apply(escena);
                    var stage = new Stage();
                    stage.setScene(escena);
                    stage.show();
                    return stage;
                });
                var s = st.getScene();
                try {
                    encadenar(s, () -> RoundsScreen.confirmarCierre(2, List.of(3)),
                            e -> {
                                png(out, "1-cierre-aviso-" + suf, e);
                                aceptar(e);
                            },
                            e -> {
                                png(out, "2-cierre-palabra-" + suf, e);
                                tecla(e, KeyCode.ESCAPE);
                            });
                    encadenar(s, () -> DescuentosPanel.DIALOGS.round(Esquina.ROJA, "¿En qué round va el −1 a Roja?",
                            List.of(1, 2), 2), e -> {
                                png(out, "3-descuento-round-" + suf, e);
                                tecla(e, KeyCode.ESCAPE);
                            });
                    encadenar(s, () -> DescuentosPanel.DIALOGS.motivo("¿Por qué se anula el −1 a Azul del round 1?"),
                            e -> {
                                png(out, "4-descuento-motivo-" + suf, e);
                                tecla(e, KeyCode.ESCAPE);
                            });
                    encadenar(s, () -> com.sigebox.central.ui.termination.TerminarEnVivo.DIALOGS.ask(st,
                            new com.sigebox.central.service.TerminationService.Punto(2, "1:30")), e -> {
                                png(out, "5-terminar-" + suf, e);
                                tecla(e, KeyCode.ESCAPE);
                            });
                } finally {
                    FxTest.onFx(() -> {
                        st.close();
                        return null;
                    });
                }
            }
        } finally {
            FxTest.onFx(() -> {
                if (Theme.mode() != Theme.Mode.LIGHT) {
                    Theme.toggle();
                }
                return null;
            });
        }
    }

    private static void png(java.nio.file.Path out, String nombre, Scene escena) {
        var img = escena.snapshot(null);
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        try {
            javax.imageio.ImageIO.write(buf, "png", out.resolve(nombre + ".png").toFile());
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }
}
