package com.sigebox.central.ui.funcion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.App;
import com.sigebox.central.db.Database;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.result.ReporteDelEvento;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-102 · Evento v7 (docs/design/v7.md §8.2, referencia {@code box-central-laptop.pdf} p.2; spec 013): la puerta
 * del torneo con la siguiente pelea, la base del evento y la tabla «Peleas del evento» con franjas de esquina y estado
 * con punto. Un evento anterior se ve con la misma tabla (su cartelera a mano). Datos inventados.
 */
class FuncionV7Test {

    private static final String SIGUIENTE = "siguiente";

    @TempDir
    Path dir;

    private Database db;
    private FuncionService funciones;
    private FuncionFlow flow;
    private TorneoQuery query;
    private PeleasDelEvento peleas;
    private CombateService combates;
    private SesionService sesiones;
    private ResultService resultados;
    private final List<byte[]> guardados = new ArrayList<>();
    private final List<String> went = new ArrayList<>();
    private final List<Scene> scenes = new ArrayList<>();

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            // Como App.start: las fuentes antes de cualquier Cifra (su ancho de celda se mide una vez).
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        funciones = new FuncionService(db, fights);
        flow = new FuncionFlow(funciones, new FuncionQuery(db));
        query = new TorneoQuery(db, flow::funcionId);
        combates = new CombateService(db, query.torneo(), fights, resultados);
        query.conCombates(combates);
        sesiones = new SesionService(db, query.torneo(), combates);
        peleas = new PeleasDelEvento(db, query.torneo(), combates, sesiones, funciones);
        flow.conTorneo(peleas, combates);
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scenes.forEach(s -> s.setRoot(new StackPane()));
            return null;
        });
        db.close();
    }

    // ------------------------------------------------------------------ ayudas

    private static List<Node> all(Node node) {
        var out = new ArrayList<Node>();
        out.add(node);
        if (node instanceof Labeled l && l.getGraphic() != null) {
            out.addAll(all(l.getGraphic()));
        }
        if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(all(c)));
        }
        return out;
    }

    private static List<String> texts(Node root) {
        return all(root).stream().filter(n -> n instanceof Labeled).map(n -> ((Labeled) n).getText()).toList();
    }

    private static List<Node> conClase(Node root, String clase) {
        return all(root).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
    }

    private static Button button(Node root, String text) {
        return all(root).stream().filter(n -> n instanceof Button b && text.equals(b.getText()))
                .map(Button.class::cast).findFirst().orElseThrow(() -> new AssertionError("sin botón " + text));
    }

    private static PageHeader header(Node root) {
        return all(root).stream().filter(PageHeader.class::isInstance).map(PageHeader.class::cast).findFirst()
                .orElseThrow();
    }

    private Node abrir() throws Exception {
        var screens = new Screens<Node>();
        FuncionScreen.register(screens, flow, () -> { }, reporteComoEnApp(), query, went::add);
        return FxTest.onFx(() -> {
            var node = screens.show(FuncionScreen.ID);
            scenes.add(new Scene(new StackPane(node), 1280, 800));
            return node;
        });
    }

    /** El reporte como lo arma la ventana: el de App, guardando en memoria en vez de abrir el diálogo. */
    private ReporteDelEvento reporteComoEnApp() {
        var base = new ReporteDelEvento(funciones, resultados::sheet, new ExportService(), flow::funcionId,
                (owner, nombre, datos) -> {
                    guardados.add(datos);
                    return nombre;
                });
        return App.reporteDelEvento(base, peleas, combates, query.torneo());
    }

    /** Un evento de doce peleas: doce divisiones de dos peleadores cada una, todas sorteadas y bloqueadas. */
    private String eventoDeDocePeleas() {
        return eventoDeDocePeleas(i -> "Peleador Ficticio " + i);
    }

    /** Lo mismo con nombres de ochenta caracteres: la prueba de ancho (1100 × 700) con datos largos. */
    private String eventoDeDocePeleasLargos() {
        return eventoDeDocePeleas(FuncionV7Test::nombreLargo);
    }

    private static String nombreLargo(int i) {
        return ("Peleador ficticio con un nombre muy largo para la prueba de ancho número " + i + " ")
                .repeat(2).substring(0, 80);
    }

    private String eventoDeDocePeleas(java.util.function.IntFunction<String> nombre) {
        var filas = IntStream.range(0, 24).mapToObj(i -> FilaConcentrado.cruda(i + 2,
                nombre.apply(i), "Club " + (i % 4), "Femenil", "SUB 15", String.valueOf(40 + 2 * (i / 2))))
                .toList();
        var id = funciones.crear("Velada inventada", LocalDate.of(2026, 12, 20), 3, 3, List.of()).id();
        query.torneo().revisar(id, filas);
        query.torneo().confirmar(id);
        for (var d : query.divisiones(id)) {
            if (d.inscritos().size() > 1) {
                query.torneo().sortear(id, d.division().id());
                query.torneo().bloquear(id, d.division().id());
            }
        }
        return id;
    }

    /** Captura en papel las primeras {@code n} peleas del evento, en orden. */
    private void resolver(int n) {
        for (int i = 0; i < n; i++) {
            var p = flow.siguientePelea().orElseThrow();
            sesiones.capturarPapel(flow.funcionId().orElseThrow(), p.combateId(), Ganador.ROJA, Metodo.RSC, 1, null);
        }
    }

    // ------------------------------------------------------------------ pruebas

    @Test
    void laSiguientePeleaDiceNDeMYSeIniciaDesdeSuTarjeta() throws Exception {
        eventoDeDocePeleas();
        resolver(7);
        assertEquals(12, peleas.peleas(flow.funcionId().orElseThrow()).size(), "doce peleas");
        var root = abrir();

        FxTest.onFx(() -> {
            var t = texts(root);
            assertTrue(t.contains("SIGUIENTE PELEA · 8 DE 12"), t.toString());
            assertTrue(t.contains("Pelea 8 del evento"), t.toString());
            var iniciar = button(root, "Iniciar pelea 8");
            assertTrue(iniciar.getStyleClass().contains("primary"), "la acción principal");
            assertTrue(iniciar.getStyleClass().contains("accion-principal"), "en rojo");
            assertTrue(iniciar.getGraphic() != null, "la flecha va como gráfico");
            assertTrue(button(root, "Capturar en papel").getStyleClass().contains("secondary"));
            return null;
        });
    }

    @Test
    void elConteoDeLasPeleasDelEventoPorEstado() throws Exception {
        var id = eventoDeDocePeleas();
        resolver(2);
        flow.start(); // la tercera queda en vivo
        var root = abrir();

        FxTest.onFx(() -> {
            var t = texts(root);
            assertTrue(t.contains("PELEAS DEL EVENTO"), t.toString());
            assertTrue(t.stream().anyMatch(s -> s != null && s.contains("2 papel")), t.toString());
            assertTrue(t.stream().anyMatch(s -> s != null && s.contains("1 en vivo")), t.toString());
            assertTrue(t.stream().anyMatch(s -> s != null && s.contains("9 por pelear")), t.toString());
            return null;
        });
        assertEquals(12, peleas.peleas(id).size());
    }

    @Test
    void cadaFilaLlevaFranjasDeEsquinaYEstadoConPunto() throws Exception {
        eventoDeDocePeleas();
        resolver(1);
        var root = abrir();

        FxTest.onFx(() -> {
            var filas = conClase(root, "fila-evento");
            assertEquals(12, filas.size(), "una fila por pelea");
            for (var fila : filas) {
                var franjas = conClase(fila, "franja");
                assertEquals(2, franjas.size(), "una franja roja y una azul por fila");
                assertEquals(1, conClase(fila, "red").stream().filter(n -> n.getStyleClass().contains("franja"))
                        .count());
                assertEquals(1, conClase(fila, "blue").stream().filter(n -> n.getStyleClass().contains("franja"))
                        .count());
                var punto = conClase(fila, "punto-estado");
                assertEquals(1, punto.size(), "un punto de estado por fila");
                var texto = texts(fila).stream().filter(s -> s != null && !s.isBlank()).toList();
                assertTrue(texto.stream().anyMatch(s -> s.equals("Por pelear") || s.equals("Con resultado")
                        || s.equals("En vivo") || s.equals("Por definir") || s.equals("Papel")), texto.toString());
            }
            return null;
        });
    }

    @Test
    void laSiguienteVaResaltada() throws Exception {
        eventoDeDocePeleas();
        resolver(3);
        var siguiente = flow.siguientePelea().orElseThrow();
        var root = abrir();

        FxTest.onFx(() -> {
            var resaltadas = conClase(root, SIGUIENTE);
            assertEquals(1, resaltadas.size(), "una sola fila resaltada");
            var t = texts(resaltadas.get(0));
            assertTrue(t.contains(siguiente.roja().nombre()), t.toString());
            assertTrue(resaltadas.get(0).getStyleClass().contains("red"), "con el rojo suave de la esquina Roja");
            return null;
        });
    }

    @Test
    void unEventoAnteriorSeVeConLaMismaTabla() throws Exception {
        funciones.crear("Velada anterior", LocalDate.of(2026, 10, 1), 4, 3,
                List.of(new Esquinas("Ana", "Bea"), new Esquinas("Caro", "Dani")));
        var root = abrir();

        FxTest.onFx(() -> {
            var t = texts(root);
            assertTrue(t.contains("Cartelera"), t.toString());
            assertTrue(t.contains("Por pelear"), t.toString());
            assertEquals(2, conClase(root, "fila-evento").size(), "una fila por pelea de la cartelera");
            assertEquals(4, conClase(root, "franja").size(), "franjas roja y azul en cada fila");
            assertEquals(2, conClase(root, "punto-estado").size(), "punto de estado en cada fila");
            assertEquals("Siguiente pelea: Ana vs Bea", ((Button) header(root).actionNode()).getText());
            assertTrue(t.contains("Agregar pelea"), t.toString());
            assertNull(all(root).stream().filter(n -> "resumen-divisiones".equals(n.getId())).findFirst()
                    .orElse(null), "los eventos anteriores no tienen resumen de divisiones");
            return null;
        });
    }

    /**
     * Con la ventana mínima de la app (1100 × 700) y nombres largos, ningún nodo visible sale del visor del contenido
     * (la app no tiene barra horizontal, así que lo que se pase queda recortado) y ningún texto se acorta con «...».
     * Se mide contra el visor real del ScrollPane (sin la barra lateral ni la barra vertical), no contra 1100.
     */
    @Test
    void conDatosLargosA1100x700NadaSaleDeLaVentanaNiSeCorta() throws Exception {
        eventoDeDocePeleasLargos();
        resolver(7);
        var scene = FxTest.onFx(() -> escena(1100, 700));
        FxTest.onFx(() -> {
            var problemas = fueraDelVisorOCortado(scene);
            assertTrue(problemas.isEmpty(), "fuera del visor o cortado: " + problemas);
            return null;
        });
    }

    /** Lo mismo con «Cambiar» abierto: los steppers también caben en el visor. */
    @Test
    void conCambiarAbiertoA1100x700TampocoSaleDelVisor() throws Exception {
        eventoDeDocePeleasLargos();
        resolver(7);
        var scene = FxTest.onFx(() -> escena(1100, 700));
        FxTest.onFx(() -> {
            var cambiar = all(scene.getRoot()).stream().filter(n -> n instanceof Hyperlink h
                    && "Cambiar".equals(h.getText())).findFirst().orElseThrow();
            ((Hyperlink) cambiar).fire();
            return null;
        });
        FxTest.onFx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            assertTrue(all(scene.getRoot()).stream().anyMatch(n -> n instanceof Labeled l && "Listo".equals(l.getText())),
                    "«Cambiar» abre los steppers");
            var problemas = fueraDelVisorOCortado(scene);
            assertTrue(problemas.isEmpty(), "fuera del visor o cortado: " + problemas);
            return null;
        });
    }

    /** El evento anterior (la cartelera, con la misma tabla) con nombres largos, a 1100 × 700. */
    @Test
    void unEventoAnteriorLargoA1100x700NadaSaleDelVisor() throws Exception {
        funciones.crear("Velada anterior", LocalDate.of(2026, 10, 1), 4, 3,
                List.of(new Esquinas(nombreLargo(0), nombreLargo(1)), new Esquinas(nombreLargo(2), nombreLargo(3))));
        var scene = FxTest.onFx(() -> escena(1100, 700));
        FxTest.onFx(() -> {
            var problemas = fueraDelVisorOCortado(scene);
            assertTrue(problemas.isEmpty(), "fuera del visor o cortado: " + problemas);
            return null;
        });
    }

    /** Visible y dentro del árbol de presentación: ni él ni sus padres (hasta la raíz) están ocultos o sin espacio. */
    private static boolean visibleEnElArbol(Node n, Node raiz) {
        for (Node p = n; p != null; p = p.getParent()) {
            if (!p.isVisible() || !p.isManaged()) {
                return false;
            }
            if (p == raiz) {
                break;
            }
        }
        return n.getScene() != null;
    }

    /**
     * Lo que sale del visor del ScrollPane o se acorta: un nodo visible del contenido fuera de sus bordes, y un
     * {@link Labeled} cuyo texto interior no es el suyo (JavaFX lo corta con «...»). Llamar en el hilo de JavaFX.
     */
    private static List<String> fueraDelVisorOCortado(Scene scene) {
        scene.getRoot().applyCss(); // el texto interior de cada etiqueta existe tras su primera pasada de estilo y diseño
        scene.getRoot().layout();
        var scroll = all(scene.getRoot()).stream().filter(n -> n instanceof ScrollPane).map(n -> (ScrollPane) n)
                .findFirst().orElseThrow();
        var vp = scroll.lookup(".viewport");
        var visor = vp.localToScene(vp.getLayoutBounds());
        var problemas = new ArrayList<String>();
        for (var n : all(scroll.getContent())) {
            if (!visibleEnElArbol(n, scroll.getContent())) {
                continue;
            }
            var b = n.localToScene(n.getLayoutBounds());
            if (b.getWidth() > 0 && (b.getMinX() < visor.getMinX() - 0.5 || b.getMaxX() > visor.getMaxX() + 0.5)) {
                problemas.add(n.getClass().getSimpleName() + " x " + Math.round(b.getMinX()) + "–"
                        + Math.round(b.getMaxX()) + " (visor " + Math.round(visor.getMinX()) + "–"
                        + Math.round(visor.getMaxX()) + ")"
                        + (n instanceof Labeled l ? " «" + l.getText() + "»" : ""));
            }
            // Las celdas de Cifra tienen el ancho de su caché por tamaño (Cifra.anchoDeCelda), que se mide la primera
            // vez en la JVM: si otra prueba la midió antes de cargar las fuentes, la celda queda angosta. Eso es de la
            // prueba, no de la ventana: sus posiciones sí se miden arriba.
            if (n instanceof Labeled l && l.getText() != null && !l.getText().isEmpty()
                    && !l.getStyleClass().contains("cifra-celda")
                    && l.lookup(".text") instanceof Text t && !l.getText().equals(t.getText())) {
                problemas.add("cortado: «" + l.getText() + "» se muestra «" + t.getText() + "»");
            }
        }
        return problemas;
    }

    // ------------------------------------------------------------------ capturas

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaEventoV7EnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        funciones.crear("Velada inventada", LocalDate.of(2026, 12, 19), 3, 3, List.of());
        capturas(out, "evento-v7-sin-concentrado");
        eventoDeDocePeleas();
        resolver(7);
        capturas(out, "evento-v7-con-peleas");
        resolver(5);
        capturas(out, "evento-v7-todo-resuelto");
        funciones.crear("Velada anterior", LocalDate.of(2026, 10, 1), 4, 3,
                List.of(new Esquinas("Ana", "Bea"), new Esquinas("Caro", "Dani"), new Esquinas("Eli", "Fer")));
        capturas(out, "evento-v7-anterior");
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaEventoLargoA1100x700() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        eventoDeDocePeleasLargos();
        resolver(7);
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            captura(out.resolve("evento-v7-largo-1100x700-" + sufijo + ".png"), 1100, 700);
        }
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
    }

    /** La misma ventana mínima con nombres cortos: la base y la siguiente pelea a su ancho real. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaEventoCortoA1100x700() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        eventoDeDocePeleas();
        resolver(7);
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            captura(out.resolve("evento-v7-corto-1100x700-" + sufijo + ".png"), 1100, 700);
        }
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
    }

    private void capturas(Path out, String nombre) throws Exception {
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            captura(out.resolve(nombre + "-1280-" + sufijo + ".png"), 1280, 800);
            captura(out.resolve(nombre + "-1280x720-" + sufijo + ".png"), 1280, 720);
            captura(out.resolve(nombre + "-1280x1250-" + sufijo + ".png"), 1280, 1250);
        }
    }

    /** La ventana de Evento a ese tamaño, con la barra y el contenido ya diseñados. Llamar en el hilo de JavaFX. */
    private Scene escena(int ancho, int alto) {
        var screens = new Screens<Node>();
        FuncionScreen.register(screens, flow, () -> { }, reporteComoEnApp(), query, x -> { });
        var root = new BorderPane();
        root.getStyleClass().add("app-root");
        var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
        Nav.apply(bar, FuncionScreen.ID);
        App.barra(bar, FuncionScreen.ID, flow.funcionId(), funciones, peleas);
        root.setLeft(bar);
        var node = screens.show(FuncionScreen.ID);
        node.getStyleClass().add("screen");
        if (node instanceof Region r) {
            r.setMaxWidth(1100);
        }
        var page = new VBox(node);
        page.getStyleClass().add("content");
        var scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        root.setCenter(scroll);
        var scene = new Scene(root, ancho, alto);
        scenes.add(scene);
        Theme.apply(scene);
        root.applyCss();
        root.layout();
        return scene;
    }

    private void captura(Path archivo, int ancho, int alto) throws Exception {
        var img = FxTest.onFx(() -> escena(ancho, alto).snapshot(null));
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", archivo.toFile());
    }
}
