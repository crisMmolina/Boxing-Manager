package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.server.JudgeHub.Presencia;
import com.sigebox.central.server.JudgeHub.Presencias;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.inicio.Nav;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.text.Text;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * DSK-100 · Shell v7 de la central (docs/design/v7.md §5.1 a §5.3, spec 013): la barra lateral con el orden de la spec
 * 012, el chip de conexión que sale de las presencias del hub (sin base de datos), el encabezado «PASO N DE 4 · PELEA N»
 * y el logo SIGEBOX como dibujo.
 */
class ShellV7Test {

    private static final Path LOGO_SVG = Path.of("..", "docs", "design", "logo", "sigebox.svg");
    private static final Path LOGO_SOBRE_MARINO_SVG = Path.of("..", "docs", "design", "logo",
            "sigebox-sobre-marino.svg");
    private static final String DIRECCION = "192.168.43.1:8765";

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @AfterEach
    void movimientoDelSistema() {
        Theme.setReducedMotion(null);
    }

    /** El hub visto por las pantallas ({@code JudgeHub.Presencias}), con los enlaces que diga la prueba. */
    private static final class HubFalso implements Presencias {
        final List<Presencia> lugares = new ArrayList<>();
        int lecturas;

        HubFalso conectado(int seat) {
            lugares.add(new Presencia(seat, Enlace.CONECTADO, 1_000));
            return this;
        }

        HubFalso con(int seat, Enlace enlace) {
            lugares.add(new Presencia(seat, enlace, 1_000));
            return this;
        }

        @Override
        public List<Presencia> presencia(String fightId) {
            lecturas++;
            return "p1".equals(fightId) ? List.copyOf(lugares) : List.of();
        }

        @Override
        public long ahora() {
            return 5_000;
        }
    }

    private static SideNav barra() {
        return new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, "rounds", id -> { });
    }

    private static List<Node> todos(Node raiz) {
        var out = new ArrayList<Node>();
        out.add(raiz);
        if (raiz instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(todos(c)));
        }
        return out;
    }

    private static List<Button> botones(Node raiz, String clase) {
        return todos(raiz).stream().filter(n -> n instanceof Button && n.getStyleClass().contains(clase))
                .map(n -> (Button) n).toList();
    }

    // ---- Barra lateral ----

    @Test
    void laBarraSigueElOrdenDelEventoConPalomitas() throws Exception {
        FxTest.onFx(() -> {
            var nav = barra();
            nav.showEvent(true, null);
            nav.showProgress("Copa Norte", 8, 12);
            assertTrue(nav.getStyleClass().contains("v7"), "la barra lleva el look v7");
            assertEquals(List.of("Evento", "Divisiones", "Sesiones", "Jueces", "En vivo", "Resultado"),
                    botones(nav, "side-step").stream().map(Button::getText).toList());
            var hijos = todos(nav);
            var resultado = botones(nav, "side-step").get(5);
            var inicio = botones(nav, "side-link").stream().filter(b -> "Inicio".equals(b.getText())).findFirst()
                    .orElseThrow();
            var bitacora = botones(nav, "side-link").stream().filter(b -> "Bitácora".equals(b.getText()))
                    .findFirst().orElseThrow();
            assertTrue(hijos.indexOf(inicio) > hijos.indexOf(resultado), "Inicio va abajo de los pasos");
            assertTrue(hijos.indexOf(bitacora) > hijos.indexOf(inicio), "Bitácora va abajo de Inicio");

            // Un separador entre Sesiones y Jueces (spec 012 §E): ni un botón ni parte de los pasos.
            var separadores = todos(nav).stream().filter(n -> n.getStyleClass().contains("side-sep")).toList();
            assertEquals(1, separadores.size());
            assertTrue(hijos.indexOf(separadores.get(0)) > hijos.indexOf(botones(nav, "side-step").get(2)));
            assertTrue(hijos.indexOf(separadores.get(0)) < hijos.indexOf(botones(nav, "side-step").get(3)));

            // Bloque «EVENTO · nombre».
            var textos = todos(nav).stream().filter(n -> n instanceof javafx.scene.control.Label)
                    .map(n -> ((javafx.scene.control.Label) n).getText()).toList();
            assertTrue(textos.contains("EVENTO"), textos.toString());
            assertTrue(textos.contains("Copa Norte"), textos.toString());

            // ✓ en los pasos terminados y marca del activo.
            nav.markDone(List.of("funcion", "torneo", "sesiones"));
            nav.select("jueces");
            assertTrue(nav.isDone("funcion") && nav.isDone("torneo") && nav.isDone("sesiones"));
            assertFalse(nav.isDone("jueces"));
            assertEquals(List.of("Jueces"), botones(nav, "current").stream().map(Button::getText).toList());
            return null;
        });
    }

    // ---- Chip de conexión ----

    @Test
    void elChipDiceConectadosSobreEsperadosYLaDireccion() throws Exception {
        FxTest.onFx(() -> {
            var nav = barra();
            var hub = new HubFalso().conectado(1).conectado(2).con(3, Enlace.SIN_CONEXION);
            nav.conexion(hub);
            nav.showEvent(true, null);
            nav.showConexion("p1", 3, DIRECCION);
            assertEquals("2/3 " + DIRECCION, nav.chipText());
            assertEquals("faltan", nav.chipEstado(), "faltan jueces: ámbar");
            assertTrue(nav.chipVisible());

            // Reconectando no cuenta como conectado.
            hub.lugares.set(2, new Presencia(3, Enlace.RECONECTANDO, 1_000));
            nav.refrescarConexion();
            assertEquals("2/3 " + DIRECCION, nav.chipText());

            // Todos conectados: verde; ninguno: gris; nunca más de lo esperado en el texto, siempre N/M.
            hub.lugares.set(2, new Presencia(3, Enlace.CONECTADO, 1_000));
            nav.refrescarConexion();
            assertEquals("3/3 " + DIRECCION, nav.chipText());
            assertEquals("todos", nav.chipEstado());
            nav.showConexion("sin-conexiones", 3, DIRECCION);
            assertEquals("0/3 " + DIRECCION, nav.chipText());
            assertEquals("ninguno", nav.chipEstado());

            // Fuera de un evento no hay chip.
            nav.showEvent(false, "inicio");
            assertFalse(nav.chipVisible());
            return null;
        });
    }

    @Test
    void elChipCambiaAlConectarseUnJuez() throws Exception {
        FxTest.onFx(() -> {
            var nav = barra();
            var hub = new HubFalso().conectado(1).conectado(2);
            nav.conexion(hub);
            nav.showEvent(true, null);
            nav.showConexion("p1", 3, DIRECCION);
            assertEquals("2/3 " + DIRECCION, nav.chipText());

            // La barra en una escena escucha los avisos del servidor: sin base de datos, solo lo que dice el hub.
            var escena = new Scene(nav, 300, 600);
            assertNotNull(escena.getRoot());
            hub.conectado(3);
            LiveRefresh.EVENTS.onJudgeConnected("p1", 3);
            assertEquals("3/3 " + DIRECCION, nav.chipText(), "se conectó el tercer juez");
            hub.lugares.remove(2);
            LiveRefresh.EVENTS.onJudgeDisconnected("p1", 3);
            assertEquals("2/3 " + DIRECCION, nav.chipText(), "se cayó un juez");
            assertEquals("faltan", nav.chipEstado());
            escena.setRoot(new javafx.scene.layout.StackPane()); // la barra sale de la escena: deja de escuchar
            return null;
        });
    }

    /**
     * El defecto: sin la fuente cargada, la celda del «0» salía más angosta que el glifo y no se pintaba («/3»). La prueba
     * no carga las fuentes antes de armar la barra y cuenta los píxeles pintados en cada celda del chip.
     */
    @Test
    void elChipSinJuecesPintaElCeroCompleto() throws Exception {
        var tintas = FxTest.onFx(() -> {
            var nav = barra(); // sin Theme.loadFonts() antes: la barra debe asegurar la fuente
            nav.conexion(new HubFalso());
            nav.showEvent(true, null);
            nav.showConexion("p1", 3, DIRECCION);
            var root = new BorderPane(new VBox());
            root.setLeft(nav);
            var escena = new Scene(root, 1280, 800);
            Theme.apply(escena);
            root.applyCss();
            root.layout();
            assertEquals("0/3 " + DIRECCION, nav.chipText());
            var imagen = escena.snapshot(null);
            var celdas = todos(nav).stream().filter(n -> n.getStyleClass().contains("cifra-celda"))
                    .map(n -> (javafx.scene.control.Label) n).toList();
            assertEquals(List.of("0", "/", "3"), celdas.stream().map(javafx.scene.control.Label::getText).toList());
            var out = new ArrayList<Integer>();
            for (var c : celdas) {
                assertTrue(c.isVisible() && c.getWidth() > 0, c.getText());
                var b = c.localToScene(c.getBoundsInLocal());
                int fondo = imagen.getPixelReader().getArgb((int) b.getMinX() + 1, (int) b.getMinY());
                int pintados = 0;
                for (int x = (int) b.getMinX(); x < (int) b.getMaxX(); x++) {
                    for (int y = (int) b.getMinY(); y < (int) b.getMaxY(); y++) {
                        if (imagen.getPixelReader().getArgb(x, y) != fondo) {
                            pintados++;
                        }
                    }
                }
                out.add(pintados);
            }
            return out;
        });
        // Con el defecto el «0» tenía 2 píxeles; bien pintado tiene unos 95, y el «3» y la «/» más de 50.
        for (int i = 0; i < 3; i++) {
            assertTrue(tintas.get(i) > 40, "celda " + i + " casi vacía: " + tintas);
        }
    }

    @Test
    void ayudaYTemaTienenSuFilaConSuIconoYElTextoAlineado() throws Exception {
        FxTest.onFx(() -> {
            var nav = barra();
            var ayuda = botones(nav, "side-help");
            assertEquals(1, ayuda.size());
            assertEquals("Ayuda de conexión", ayuda.get(0).getText());
            assertFalse(ayuda.get(0).getStyleClass().contains("help-button"), "sin la zona de 36 px de la v5");
            var tema = botones(nav, "theme-toggle");
            assertEquals(1, tema.size());
            assertNotNull(tema.get(0).getGraphic(), "el tema lleva su ícono (sol o luna)");
            assertTrue(tema.get(0).getText().startsWith("Tema"));
            for (var b : List.of(ayuda.get(0), tema.get(0))) {
                assertEquals(javafx.scene.control.ContentDisplay.RIGHT, b.getContentDisplay());
                assertEquals(javafx.geometry.Pos.CENTER_LEFT, b.getAlignment());
            }
            assertTrue(!trazos(ayuda.get(0).getGraphic()).equals(trazos(tema.get(0).getGraphic())),
                    "el tema no lleva el ícono de la ayuda");
            return null;
        });
    }

    private static List<String> trazos(Node icono) {
        return todos(icono).stream().filter(n -> n instanceof SVGPath).map(n -> ((SVGPath) n).getContent()).toList();
    }

    // ---- Encabezado ----

    @Test
    void elEncabezadoDicePasoNDe4YPelea() throws Exception {
        FxTest.onFx(() -> {
            var h = new PageHeader("Jueces").paso(2, 8);
            assertEquals("PASO 2 DE 4 · PELEA 8", h.eyebrowText());
            assertEquals("JUECES", h.titleShown(), "el título va en mayúsculas");
            assertEquals("Jueces", h.titleText(), "el texto del título no cambia");
            assertTrue(h.getStyleClass().contains("v7"));
            var b = Ui.primary("Iniciar pelea");
            h.action(b);
            assertEquals(b, h.actionNode(), "las acciones van a la derecha");
            assertTrue(h.getChildren().indexOf(h.actionNode().getParent()) > 0);

            assertEquals("PASO 1 DE 4", new PageHeader("Evento").paso(1, null).eyebrowText());
            assertEquals("", new PageHeader("Evento").eyebrowText());
            assertEquals("TORNEO", new PageHeader("Divisiones").eyebrow("Torneo").eyebrowText());
            return null;
        });
    }

    // ---- Logo ----

    @Test
    void elLogoEsUnDibujoNoTexto() throws Exception {
        FxTest.onFx(() -> {
            var inicial = Theme.mode();
            if (inicial == Theme.Mode.DARK) {
                Theme.toggle();
            }
            try {
                var logo = Logo.sigebox(28);
                assertTrue(logo.getStyleClass().contains("logo"));
                assertEquals(28, logo.getBoundsInParent().getHeight(), 0.5);
                var nodos = todos(logo);
                assertTrue(nodos.stream().noneMatch(n -> n instanceof Text || n instanceof Labeled),
                        "la marca no lleva texto ni fuente");
                var trazos = nodos.stream().filter(n -> n instanceof SVGPath).map(n -> (SVGPath) n).toList();
                assertEquals(7, trazos.size(), "cuerdas, cuerda interior, postes, esquinas roja y azul, SIGE y BOX");
                assertTrue(trazos.stream().allMatch(Shape.class::isInstance));
                assertEquals(leer(LOGO_SVG).replaceAll("\\s+", " ").strip(),
                        Logo.SIGEBOX_SVG.replaceAll("\\s+", " ").strip(),
                        "el dibujo es el de docs/design/logo/sigebox.svg");

                // Los mismos trazos y colores que el archivo de diseño: en claro y, en oscuro, sobre marino.
                assertEquals(rutas(leer(LOGO_SVG)), trazos.stream().map(SVGPath::getContent).toList());
                assertEquals(rellenos(leer(LOGO_SVG)), colores(trazos));
                Theme.toggle();
                var oscuro = todos(Logo.sigebox(28)).stream().filter(n -> n instanceof SVGPath)
                        .map(n -> (SVGPath) n).toList();
                assertEquals(rellenos(leer(LOGO_SOBRE_MARINO_SVG)), colores(oscuro), "en oscuro: sigebox-sobre-marino");

                // El logo de la barra es ese dibujo, una sola vez, y no queda «Box Central» en texto.
                var barra = barra();
                assertEquals(1, todos(barra).stream().filter(n -> n.getStyleClass().contains("logo")).count(),
                        "la barra lleva el logo una vez");
                assertEquals(0, todos(barra).stream().filter(n -> n.getStyleClass().contains("brand-name")).count(),
                        "la marca de la barra es el dibujo, no «Box Central» en texto");

                // Al cambiar de tema con la barra abierta, el logo se repinta (el botón de tema llama a recolor).
                Theme.toggle();
                Logo.recolor(barra, Theme.mode());
                var logoDeLaBarra = todos(barra).stream().filter(n -> n.getStyleClass().contains("logo")).findFirst()
                        .orElseThrow();
                var claro = todos(logoDeLaBarra).stream().filter(n -> n instanceof SVGPath).map(n -> (SVGPath) n)
                        .toList();
                assertEquals(rellenos(leer(LOGO_SVG)), colores(claro), "de vuelta en claro");
            } finally {
                if (Theme.mode() != inicial) {
                    Theme.toggle();
                }
            }
            return null;
        });
    }

    // ---- Capturas (solo con SIGEBOX_SCREENSHOTS=<carpeta> y una pantalla) ----

    /** La barra y el encabezado v7 en claro y oscuro, 1280×800: evidencia de DSK-100 para el design-critic. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDelShell() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        var inicial = Theme.mode();
        try {
            for (var mode : Theme.Mode.values()) {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                var sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
                for (var caso : List.of("faltan", "todos", "ninguno")) {
                    escribir(out.resolve("shell-" + sufijo + "-" + caso + ".png"),
                            FxTest.onFx(() -> instantanea(caso)));
                }
            }
        } finally {
            if (Theme.mode() != inicial) {
                Theme.toggle();
            }
        }
    }

    private static WritableImage instantanea(String caso) {
        var nav = barra();
        var hub = new HubFalso();
        if (!caso.equals("ninguno")) {
            hub.conectado(1).conectado(2);
        }
        if (caso.equals("todos")) {
            hub.conectado(3);
        }
        nav.conexion(hub);
        nav.showEvent(true, null);
        nav.showProgress("Copa Norte 2026", 8, 12);
        nav.markDone(List.of("funcion", "torneo", "sesiones"));
        nav.select("jueces");
        nav.showConexion("p1", 3, DIRECCION);
        var cabecera = new PageHeader("Jueces").paso(2, 8);
        cabecera.action(Ui.primary("Iniciar pelea"));
        var centro = new VBox(24, cabecera, Ui.card(Ui.cardTitle("Tarjeta de ejemplo"), Ui.support("Contenido.")));
        centro.getStyleClass().add("content");
        var root = new BorderPane(centro);
        root.getStyleClass().add("app-root");
        root.setLeft(nav);
        var scene = new Scene(root, 1280, 800);
        Theme.apply(scene);
        root.applyCss();
        root.layout();
        return scene.snapshot(null);
    }

    private static void escribir(Path file, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }

    private static List<String> colores(List<SVGPath> trazos) {
        return trazos.stream().map(p -> String.format("#%02X%02X%02X",
                Math.round(((javafx.scene.paint.Color) p.getFill()).getRed() * 255),
                Math.round(((javafx.scene.paint.Color) p.getFill()).getGreen() * 255),
                Math.round(((javafx.scene.paint.Color) p.getFill()).getBlue() * 255))).toList();
    }

    private static List<String> rutas(String svg) {
        return Pattern.compile("<path [^>]*\\bd=\"([^\"]+)\"").matcher(svg).results().map(m -> m.group(1)).toList();
    }

    private static List<String> rellenos(String svg) {
        return Pattern.compile("<path [^>]*\\bfill=\"(#[0-9A-Fa-f]{6})\"").matcher(svg).results()
                .map(m -> m.group(1).toUpperCase()).toList();
    }

    private static String leer(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
