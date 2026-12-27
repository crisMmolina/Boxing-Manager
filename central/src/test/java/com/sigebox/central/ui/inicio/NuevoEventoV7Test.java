package com.sigebox.central.ui.inicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Theme;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-137 · Nuevo evento y Cartelera v7 (docs/design/v7.md §8.4, recetas 20 y 21). Datos inventados. */
class NuevoEventoV7Test {

    @TempDir
    Path dir;

    private Database db;
    private FuncionService funciones;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrir() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        funciones = new FuncionService(db, new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20)));
        enFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        enFx(() -> {
            Theme.setReducedMotion(null);
            tema(Theme.Mode.LIGHT);
            return null;
        });
        db.close();
    }

    /** Corre en el hilo de JavaFX y relanza aquí también los {@link AssertionError}, que {@code onFx} perdería. */
    private static <T> T enFx(Callable<T> trabajo) throws Exception {
        var fallo = new AssertionError[1];
        T out = FxTest.onFx(() -> {
            try {
                return trabajo.call();
            } catch (AssertionError e) {
                fallo[0] = e;
                return null;
            }
        });
        if (fallo[0] != null) {
            throw fallo[0];
        }
        return out;
    }

    private static void tema(Theme.Mode modo) {
        if (Theme.mode() != modo) {
            Theme.toggle();
        }
    }

    /** La pantalla en la columna que le da la ventana mínima (1100 × 700 menos la barra). */
    private static Scene escena(Node pantalla, double ancho, double alto) {
        pantalla.getStyleClass().add("screen");
        var pagina = new VBox(pantalla);
        pagina.getStyleClass().addAll("content", "app-root");
        var scene = new Scene(pagina, ancho, alto);
        Theme.apply(scene);
        pagina.applyCss();
        pagina.layout();
        return scene;
    }

    private static List<Node> todos(Node nodo) {
        var out = new ArrayList<Node>();
        out.add(nodo);
        if (nodo instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(todos(c)));
        }
        return out;
    }

    private static List<Node> conClase(Node raiz, String clase) {
        return todos(raiz).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
    }

    private static Button boton(Node raiz, String texto) {
        return todos(raiz).stream().filter(n -> n instanceof Button b && texto.equals(b.getText()))
                .map(Button.class::cast).findFirst().orElseThrow();
    }

    private static Color fondo(Node n) {
        var f = ((Region) n).getBackground();
        return f == null ? null : (Color) f.getFills().get(0).getFill();
    }

    private static void todoEnMontserrat(Node raiz) {
        for (var n : todos(raiz)) {
            if (n instanceof Labeled l && l.getText() != null && !l.getText().isBlank()) {
                assertTrue(l.getFont().getFamily().startsWith("Montserrat"), l.getText() + ": " + l.getFont());
            }
        }
    }

    private Node nuevoEvento() {
        return new NuevoEventoScreen(funciones, id -> { }).build();
    }

    /** Un evento con una pelea cerrada, una saltada y otra por pelear. */
    private Node cartelera() {
        var id = funciones.crear("Velada Inventada", LocalDate.of(2026, 5, 1), 3, 3, List.of(new Esquinas("Ana Uno", "Bea Dos"),
                new Esquinas("Carla Tres", "Dora Cuatro"), new Esquinas("Eva Cinco", "Fani Seis"))).id();
        funciones.saltar(id, 2);
        return new CarteleraScreen(funciones, () -> id).build();
    }

    @Test
    void nuevoEventoTieneUnaSolaAccionRoja() throws Exception {
        for (var modo : Theme.Mode.values()) {
            enFx(() -> {
                tema(modo);
                boolean claro = modo == Theme.Mode.LIGHT;
                var raiz = escena(nuevoEvento(), 860, 700).getRoot();
                var rojas = conClase(raiz, "accion-principal");
                assertEquals(1, rojas.size());
                var crear = boton(raiz, "Crear evento");
                assertEquals(crear, rojas.get(0));
                assertEquals(Color.web("#B22234"), fondo(crear));
                assertTrue(crear.localToScene(crear.getBoundsInLocal()).getMaxY() <= 700, "se ve sin desplazarse");

                var header = (PageHeader) todos(raiz).stream().filter(PageHeader.class::isInstance).findFirst().orElseThrow();
                assertEquals("INICIO", header.eyebrowText());
                todoEnMontserrat(raiz);
                assertEquals(Color.web(claro ? "#FFFFFF" : "#132B52"), fondo(conClase(raiz, "card").get(0)));
                for (var b : conClase(raiz, "stepper-button")) {
                    assertEquals(Color.web(claro ? "#0A1F44" : "#F3F5F9"),
                            ((Region) b).getBorder().getStrokes().get(0).getTopStroke(), "− y + en contorno (§5.15)");
                }
                return null;
            });
        }
    }

    @Test
    void elErrorAlCrearSeVeComoAvisoYSinErrorNoOcupaLugar() throws Exception {
        enFx(() -> {
            var raiz = escena(nuevoEvento(), 860, 700).getRoot();
            var aviso = (Label) conClase(raiz, "evento-nuevo-error").get(0);
            assertFalse(aviso.isManaged(), "sin error no deja un hueco");
            var fecha = (DatePicker) todos(raiz).stream().filter(DatePicker.class::isInstance).findFirst().orElseThrow();
            fecha.setValue(null);
            boton(raiz, "Crear evento").fire();
            assertTrue(aviso.isManaged() && aviso.isVisible());
            assertTrue(aviso.getText().startsWith("No se pudo crear el evento."), aviso.getText());
            return null;
        });
    }

    @Test
    void laCarteleraUsaEstadosConPunto() throws Exception {
        enFx(() -> {
            var raiz = escena(cartelera(), 860, 700).getRoot();
            todoEnMontserrat(raiz);
            assertEquals(0, conClase(raiz, "accion-principal").size(), "solo se consulta");
            var filas = conClase(raiz, "cartelera-fila");
            assertEquals(3, filas.size());
            var x = filas.stream().map(f -> conClase(f, "cartelera-franja-blue").get(0)).map(f -> f.localToScene(0, 0).getX())
                    .distinct().toList();
            assertEquals(1, x.size(), "las franjas van en la misma columna en todas las filas: " + x);
            for (var fila : filas) {
                assertTrue(((Region) fila).getHeight() >= 48, "filas de 48 px (§5.5)");
                assertEquals(1, conClase(fila, "cartelera-franja-red").size());
                assertEquals(1, conClase(fila, "cartelera-franja-blue").size());
                assertEquals(1, conClase(fila, "cartelera-punto").size(), "el estado lleva punto y texto (§5.6)");
            }
            assertEquals(Color.web("#6A421D"), fondo(conClase(filas.get(1), "cartelera-punto").get(0)), "saltada: ámbar");
            assertEquals(Color.web("#1F4FA8"), fondo(conClase(filas.get(0), "cartelera-punto").get(0)), "por pelear: azul");
            return null;
        });
    }

    @Test
    void sinEventoElegidoLaCarteleraLoDice() throws Exception {
        enFx(() -> {
            var raiz = escena(new CarteleraScreen(funciones, () -> null).build(), 860, 700).getRoot();
            todoEnMontserrat(raiz);
            assertTrue(todos(raiz).stream().anyMatch(n -> n instanceof Label l && l.getText().endsWith("Elige un evento en Inicio.")));
            return null;
        });
    }

    // ------------------------------------------------------------ capturas

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturas() throws Exception {
        var out = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        for (var modo : Theme.Mode.values()) {
            var tono = modo == Theme.Mode.LIGHT ? "claro" : "oscuro";
            enFx(() -> {
                tema(modo);
                for (int ancho : new int[] {1040, 860}) {
                    var sufijo = "-" + (ancho == 1040 ? "1280" : "1100") + "-" + tono + ".png";
                    guardar(out.resolve("nuevo-evento" + sufijo), escena(nuevoEvento(), ancho, 700).snapshot(null));
                    guardar(out.resolve("cartelera" + sufijo), escena(cartelera(), ancho, 700).snapshot(null));
                }
                var error = escena(nuevoEvento(), 860, 700);
                ((DatePicker) todos(error.getRoot()).stream().filter(DatePicker.class::isInstance).findFirst().orElseThrow())
                        .setValue(null);
                boton(error.getRoot(), "Crear evento").fire();
                guardar(out.resolve("nuevo-evento-error-" + tono + ".png"), error.snapshot(null));
                guardar(out.resolve("cartelera-vacia-" + tono + ".png"),
                        escena(new CarteleraScreen(funciones, () -> null).build(), 860, 700).snapshot(null));
                return null;
            });
            // El calendario es una ventana aparte: se abre de verdad y se captura la suya.
            var stage = enFx(() -> {
                var s = new Stage(StageStyle.UNDECORATED);
                s.setOpacity(0);
                s.setScene(escena(nuevoEvento(), 860, 700));
                s.show();
                var raiz = s.getScene().getRoot();
                ((TextField) todos(raiz).stream().filter(n -> n instanceof TextField).findFirst().orElseThrow()).requestFocus();
                ((DatePicker) todos(raiz).stream().filter(DatePicker.class::isInstance).findFirst().orElseThrow()).show();
                return s;
            });
            Thread.sleep(400);
            enFx(() -> {
                guardar(out.resolve("nuevo-evento-foco-" + tono + ".png"), stage.getScene().snapshot(null));
                var popup = Window.getWindows().stream().filter(w -> w != stage && w.isShowing()
                        && w instanceof javafx.stage.PopupWindow).findFirst().orElseThrow();
                guardar(out.resolve("calendario-" + tono + ".png"), popup.getScene().snapshot(null));
                stage.close();
                return null;
            });
        }
    }

    private static void guardar(Path archivo, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out.setRGB(x, y, img.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(out, "png", archivo.toFile());
    }
}
