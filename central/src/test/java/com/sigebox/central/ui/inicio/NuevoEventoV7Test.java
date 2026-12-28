package com.sigebox.central.ui.inicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.EstadoPelea;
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

    /** Último evento de {@link #cartelera()}: su pelea en curso se cierra con {@link #cerrarEnCurso()}. */
    private String ultimoEvento;

    /** Un evento con sus cuatro estados: una cerrada, una en curso, una saltada y una por pelear. */
    private Node cartelera() {
        var id = funciones.crear("Velada Inventada", LocalDate.of(2026, 5, 1), 3, 3, List.of(
                new Esquinas("Ana Uno", "Bea Dos"), new Esquinas("Carla Tres", "Dora Cuatro"),
                new Esquinas("Eva Cinco", "Fani Seis"), new Esquinas("Gus Siete", "Hugo Ocho"))).id();
        var primera = funciones.siguiente(id);
        new PeleaRepository(db).updateEstado(primera.id(), EstadoPelea.CERRADA);
        funciones.siguiente(id);
        funciones.saltar(id, 3);
        ultimoEvento = id;
        return new CarteleraScreen(funciones, () -> id).build();
    }

    /** Solo puede haber una pelea sin cerrar en la base: se cierra la de {@link #cartelera()} para armar otra. */
    private void cerrarEnCurso() {
        for (var fila : funciones.cartelera(ultimoEvento)) {
            if (fila.estado() == FuncionService.Estado.EN_CURSO) {
                new PeleaRepository(db).updateEstado(fila.peleaId(), EstadoPelea.CERRADA);
            }
        }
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
                // Cualquier botón que pinte el rojo de acción cuenta, tenga o no la clase.
                var pintados = todos(raiz).stream().filter(n -> n instanceof Button && Color.web("#B22234").equals(fondo(n)))
                        .toList();
                assertEquals(List.of(crear), pintados, "el rojo de acción solo lo pinta Crear evento");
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
    void elFocoSeVeConAnilloDeDosPixelesEnCampoYEnAccion() throws Exception {
        for (var modo : Theme.Mode.values()) {
            enFx(() -> {
                tema(modo);
                var color = Color.web(modo == Theme.Mode.LIGHT ? "#0A1F44" : "#F3F5F9"); // -sg7-texto
                var stage = new Stage(StageStyle.UNDECORATED);
                stage.setOpacity(0);
                var scene = escena(nuevoEvento(), 860, 700);
                stage.setScene(scene);
                stage.show();
                try {
                    var raiz = scene.getRoot();
                    var nombre = (TextField) todos(raiz).stream().filter(TextField.class::isInstance).findFirst().orElseThrow();
                    nombre.requestFocus();
                    raiz.applyCss();
                    raiz.layout();
                    assertTrue(nombre.isFocused(), "el campo Nombre recibe el foco");
                    assertAnillo(nombre, color, "campo con foco");

                    var crear = boton(raiz, "Crear evento");
                    crear.requestFocus();
                    raiz.applyCss();
                    raiz.layout();
                    assertTrue(crear.isFocused(), "Crear evento recibe el foco");
                    assertAnillo(crear, color, "acción con foco");
                } finally {
                    stage.close();
                }
                return null;
            });
        }
    }

    /** Un borde de 2 px del color dado: el anillo de foco de v7 (§6). */
    private static void assertAnillo(Node n, Color color, String que) {
        var borde = ((Region) n).getBorder();
        assertTrue(borde != null && !borde.getStrokes().isEmpty(), que + ": tiene borde");
        var trazo = borde.getStrokes().get(0);
        assertEquals(color, trazo.getTopStroke(), que + ": color del anillo");
        assertEquals(2.0, trazo.getWidths().getTop(), 0.01, que + ": grosor del anillo");
    }

    @Test
    void laCarteleraUsaEstadosConPunto() throws Exception {
        estadosDeLaCartelera(Theme.Mode.LIGHT);
    }

    @Test
    void laCarteleraUsaEstadosConPuntoEnOscuro() throws Exception {
        estadosDeLaCartelera(Theme.Mode.DARK);
    }

    private void estadosDeLaCartelera(Theme.Mode modo) throws Exception {
        enFx(() -> {
            tema(modo);
            boolean claro = modo == Theme.Mode.LIGHT;
            var raiz = escena(cartelera(), 860, 700).getRoot();
            todoEnMontserrat(raiz);
            assertEquals(0, conClase(raiz, "accion-principal").size(), "solo se consulta");
            var filas = conClase(raiz, "cartelera-fila");
            assertEquals(4, filas.size());
            // Roja antes del nombre, azul después y pegada a él: se sabe quién es cada esquina.
            for (var fila : filas) {
                var nombres = conClase(fila, "cartelera-nombres").get(0);
                var roja = conClase(fila, "cartelera-franja-red").get(0);
                var azul = conClase(fila, "cartelera-franja-blue").get(0);
                assertTrue(maxX(roja) <= minX(nombres), "la franja roja va antes del nombre");
                assertTrue(minX(azul) >= maxX(nombres), "la franja azul va después del nombre");
                assertTrue(minX(azul) - maxX(nombres) <= 12, "la franja azul va pegada al nombre azul");
            }
            var xRoja = filas.stream().map(f -> minX(conClase(f, "cartelera-franja-red").get(0))).distinct().toList();
            assertEquals(1, xRoja.size(), "las franjas rojas van en la misma columna en todas las filas: " + xRoja);
            assertTrue(todos(raiz).stream().anyMatch(n -> n instanceof Label l && "ROJA vs AZUL".equals(l.getText())),
                    "el encabezado dice quién es cada esquina");
            for (var fila : filas) {
                assertTrue(((Region) fila).getHeight() >= 48, "filas de 48 px (§5.5)");
                assertEquals(1, conClase(fila, "cartelera-franja-red").size());
                assertEquals(1, conClase(fila, "cartelera-franja-blue").size());
                assertEquals(1, conClase(fila, "cartelera-punto").size(), "el estado lleva punto y texto (§5.6)");
                assertFalse(((Label) conClase(fila, "cartelera-estado").get(0)).getText().isBlank());
            }
            // Orden de la fixture: cerrada, en curso, saltada, por pelear. Colores de §5.6 en cada tema.
            var punto = new Color[] {
                Color.web(claro ? "#475266" : "#C5CCD8"), // cerrada: gris
                Color.web(claro ? "#B22234" : "#FF7A8A"), // en curso: rojo-esquina
                Color.web(claro ? "#6A421D" : "#F2CF7A"), // saltada: ámbar
                Color.web(claro ? "#1F4FA8" : "#8DB4F0"), // por pelear: azul-esquina
            };
            for (int i = 0; i < punto.length; i++) {
                assertEquals(punto[i], fondo(conClase(filas.get(i), "cartelera-punto").get(0)), "punto de la fila " + (i + 1));
            }
            // §5.5: solo la fila en curso va activa, con fondo rojo-suave.
            assertEquals(Color.web(claro ? "#F7E9EA" : "#3B1A23"), fondo(filas.get(1)), "fila en curso: rojo-suave");
            for (int i : new int[] {0, 2, 3}) {
                assertTrue(conClase(filas.get(i), "activa").isEmpty(), "solo la fila en curso va activa");
            }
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

    private static double minX(Node n) {
        return n.localToScene(n.getBoundsInLocal()).getMinX();
    }

    private static double maxX(Node n) {
        return n.localToScene(n.getBoundsInLocal()).getMaxX();
    }

    @Test
    void conNombresLargosLaFranjaAzulSigueALaVista() throws Exception {
        enFx(() -> {
            var id = funciones.crear("Velada larga", LocalDate.of(2026, 5, 1), 3, 3, List.of(
                    new Esquinas("Maximiliano Alejandro Gutiérrez Fernández de la Cruz",
                            "Bartolomé Rodríguez Montes de Oca y Villaseñor"),
                    new Esquinas("Ana", "Bea"))).id();
            var raiz = escena(new CarteleraScreen(funciones, () -> id).build(), 860, 700).getRoot();
            for (var fila : conClase(raiz, "cartelera-fila")) {
                var azul = conClase(fila, "cartelera-franja-blue").get(0);
                assertTrue(azul.isVisible() && ((Region) azul).getWidth() == 4, "la franja azul conserva su ancho");
                assertTrue(maxX(azul) <= maxX(fila) + 0.5, "la franja azul cabe en la fila");
                assertTrue(minX(azul) >= maxX(conClase(fila, "cartelera-nombres").get(0)), "y sigue al nombre");
            }
            return null;
        });
    }

    /** Mientras llega la lectura, el skeleton de la cartelera usa -sg7-linea, no el cálido -sg-skeleton (v7 §8.4). */
    @Test
    void elSkeletonDeLaCarteleraUsaLaLineaDeV7() throws Exception {
        for (var modo : Theme.Mode.values()) {
            enFx(() -> {
                tema(modo);
                var id = funciones.crear("Cargando", LocalDate.of(2026, 5, 1), 3, 3, List.of(new Esquinas("Ana", "Bea"))).id();
                var raiz = escena(new CarteleraScreen(funciones, () -> id, tarea -> { }).build(), 860, 700).getRoot();
                var bloques = conClase(raiz, "skeleton");
                assertFalse(bloques.isEmpty(), "sin lectura todavía se ve el skeleton");
                assertEquals(900, ((Region) raiz.getChildrenUnmodifiable().get(0)).getMaxWidth(), "la cartelera no pasa de 900 px, como en main");
                assertEquals(Color.web(modo == Theme.Mode.LIGHT ? "#E5E9EE" : "#2A4470"), fondo(bloques.get(0)));
                return null;
            });
        }
    }

    @Test
    void unEventoSinPeleasLoDiceEnVezDeLasColumnas() throws Exception {
        for (var modo : Theme.Mode.values()) {
            enFx(() -> {
                tema(modo);
                var id = funciones.crear("Sin peleas", LocalDate.of(2026, 5, 1), 3, 3, List.of()).id();
                var raiz = escena(new CarteleraScreen(funciones, () -> id).build(), 860, 700).getRoot();
                assertTrue(todos(raiz).stream().anyMatch(n -> n instanceof Label l && "Este evento no tiene peleas.".equals(l.getText())));
                assertTrue(conClase(raiz, "cartelera-columnas").isEmpty(), "sin encabezado de columnas vacío");
                assertTrue(conClase(raiz, "cartelera-fila").isEmpty());
                return null;
            });
        }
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
                // Ventana de 1280 × 800 o 1100 × 700 menos la barra lateral de 240 px (v7 §5.1): la columna de contenido.
                for (int ancho : new int[] {1040, 860}) {
                    int alto = ancho == 1040 ? 800 : 700;
                    var sufijo = "-" + (ancho == 1040 ? "1280" : "1100") + "-" + tono + ".png";
                    guardar(out.resolve("nuevo-evento" + sufijo), escena(nuevoEvento(), ancho, alto).snapshot(null));
                    guardar(out.resolve("cartelera" + sufijo), escena(cartelera(), ancho, alto).snapshot(null));
                    cerrarEnCurso();
                }
                var error = escena(nuevoEvento(), 860, 700);
                ((DatePicker) todos(error.getRoot()).stream().filter(DatePicker.class::isInstance).findFirst().orElseThrow())
                        .setValue(null);
                boton(error.getRoot(), "Crear evento").fire();
                guardar(out.resolve("nuevo-evento-error-" + tono + ".png"), error.snapshot(null));
                guardar(out.resolve("cartelera-vacia-" + tono + ".png"),
                        escena(new CarteleraScreen(funciones, () -> null).build(), 860, 700).snapshot(null));
                var sinPeleas = funciones.crear("Evento sin peleas", LocalDate.of(2026, 5, 1), 3, 3, List.of()).id();
                guardar(out.resolve("cartelera-sin-peleas-" + tono + ".png"),
                        escena(new CarteleraScreen(funciones, () -> sinPeleas).build(), 860, 700).snapshot(null));
                var largos = funciones.crear("Velada con nombres largos", LocalDate.of(2026, 5, 1), 3, 3, List.of(
                        new Esquinas("Maximiliano Alejandro Gutiérrez Fernández de la Cruz",
                                "Bartolomé Rodríguez Montes de Oca y Villaseñor"),
                        new Esquinas("Ana Uno", "Bea Dos"))).id();
                guardar(out.resolve("cartelera-nombres-largos-1100-" + tono + ".png"),
                        escena(new CarteleraScreen(funciones, () -> largos).build(), 860, 700).snapshot(null));
                guardar(out.resolve("cartelera-cargando-" + tono + ".png"),
                        escena(new CarteleraScreen(funciones, () -> largos, tarea -> { }).build(), 860, 700).snapshot(null));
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
