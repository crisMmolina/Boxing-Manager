package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.text.Text;
import javafx.scene.image.WritableImage;
import javafx.scene.text.TextAlignment;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-122 · Pulido v7 de torneo (docs/design/v7.md §5.6 y §10.1; docs/specs/013-rediseno-v7/recorrido.md, torneo p1–p3):
 * el punto de «En curso» en rojo y «Terminada» con punto, los nombres de división que se cortan sin quedar iguales, el
 * nombre completo de un combate en tooltip, los conectores de la llave visibles en oscuro, y la ayuda y los botones de
 * Sesiones. Datos inventados.
 */
class TorneoPulidoV7Test {

    private static final String EVENTO = "ev-pulido-v7";
    private static final Color ROJO_ESQUINA = Color.web("#B22234");
    /** Superficie del tema oscuro (docs/design/v7.md §2.1, `superficie` en oscuro). */
    private static final Color SUPERFICIE_OSCURA = Color.web("#132B52");

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private CombateService combates;
    private SesionService sesiones;
    private final List<Scene> scenes = new ArrayList<>();
    private final List<String> destinos = new ArrayList<>();
    private final DivisionesScreenTest.Dialogos dialogos = new DivisionesScreenTest.Dialogos();
    private long division;

    private final SesionesScreen.Acciones acciones = new SesionesScreen.Acciones() {
        @Override
        public void enVivo(com.sigebox.core.model.Pelea pelea) {
        }

        @Override
        public Optional<SesionesScreen.Papel> papel(SesionService.PeleaSesion pelea) {
            return Optional.empty();
        }

        @Override
        public OptionalInt sesion(SesionService.PeleaSesion pelea, int cuantas) {
            return OptionalInt.empty();
        }

        @Override
        public String guardar(javafx.stage.Window owner, String nombre, byte[] datos) {
            return null;
        }
    };

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
        query = new TorneoQuery(db, () -> Optional.of(EVENTO));
        torneo = query.torneo();
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        combates = new CombateService(db, torneo, fights, resultados);
        query.conCombates(combates);
        sesiones = new SesionService(db, torneo, combates);
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
        modo(Theme.Mode.LIGHT);
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scenes.forEach(s -> s.setRoot(new StackPane()));
            Theme.setReducedMotion(null);
            return null;
        });
        modo(Theme.Mode.LIGHT);
        db.close();
    }

    // ------------------------------------------------------------------ divisiones

    /** En curso va en rojo (§10.1) y Terminada lleva punto redondo, no cuadrado (§5.6). */
    @Test
    void enCursoVaEnRojoYTerminadaConPunto() throws Exception {
        long enCurso = division("varonil", "Juvenil", "60", 4);
        torneo.sortear(EVENTO, enCurso);
        torneo.bloquear(EVENTO, enCurso);
        papel(enCurso);
        long terminada = division("femenil", "Sub 15", "54", 2);
        torneo.sortear(EVENTO, terminada);
        torneo.bloquear(EVENTO, terminada);
        papel(terminada);
        var root = abrirDivisiones(1280);
        FxTest.onFx(() -> {
            var enCursoPunto = nodos(root, "etapa-en-curso");
            assertEquals(1, enCursoPunto.size(), "una división en curso");
            var fondo = fondoDe(enCursoPunto.get(0));
            assertEquals(ROJO_ESQUINA, fondo.getFills().get(0).getFill(), "«En curso» va en rojo (§10.1)");
            var terminadaPunto = nodos(root, "etapa-terminada");
            assertEquals(1, terminadaPunto.size(), "una división terminada");
            var radio = fondoDe(terminadaPunto.get(0)).getFills().get(0).getRadii().getTopLeftHorizontalRadius();
            assertEquals(4, radio, 0.01, "«Terminada» lleva punto de 8 px (radio 4), no cuadrado");
            return null;
        });
    }

    /** El corte conserva la categoría y el peso, así dos divisiones largas no quedan con el mismo texto. */
    @Test
    void dosDivisionesLargasNoQuedanIguales() throws Exception {
        long a = division("varonil", "Juvenil", "60", 2);
        torneo.renombrarDivision(EVENTO, a, "Varonil Juvenil Sub Diecisiete Peso Pluma Especial Primavera 60 kg");
        long b = division("varonil", "Juvenil", "63", 2);
        torneo.renombrarDivision(EVENTO, b, "Varonil Juvenil Sub Diecisiete Peso Pluma Especial Primavera 63 kg");
        var root = abrirDivisiones(900);
        FxTest.onFx(() -> {
            var nombres = nodos(root, "division-nombre").stream().map(Label.class::cast).toList();
            assertEquals(2, nombres.size(), "dos divisiones en la lista");
            var cortados = nombres.stream().map(TorneoPulidoV7Test::visible).toList();
            for (var texto : cortados) {
                assertTrue(texto.contains("..."), "el nombre se corta a este ancho: " + texto);
            }
            assertNotEquals(cortados.get(0), cortados.get(1), "dos nombres cortados no deben quedar idénticos");
            assertTrue(cortados.stream().anyMatch(t -> t.endsWith("60 kg")), "el corte conserva el peso: " + cortados);
            assertTrue(cortados.stream().anyMatch(t -> t.endsWith("63 kg")), "el corte conserva el peso: " + cortados);
            return null;
        });
    }

    /**
     * La ventana mínima, 1100×700 con la barra lateral (lección #25): cada división se lee completa, sin cortar, y los
     * botones y chips del encabezado también.
     */
    @Test
    void enLaVentanaMinimaLosNombresDeDivisionSeLeenCompletos() throws Exception {
        tresDivisiones();
        var root = abrirDivisionesEnVentana(1100, 700);
        FxTest.onFx(() -> {
            var nombres = nodos(root, "division-nombre").stream().map(Label.class::cast).toList();
            assertEquals(3, nombres.size(), "tres divisiones en la lista");
            for (var l : nombres) {
                assertEquals(l.getText(), visible(l), "el nombre se corta a 1100×700: " + l.getText());
            }
            for (var texto : List.of("Avance del evento", "Ver concentrado", "Nueva división")) {
                var b = boton(root, texto).orElseThrow(() -> new AssertionError("falta «" + texto + "»"));
                assertEquals(b.getText(), visible(b), "el botón se corta a 1100×700: " + texto);
            }
            return null;
        });
    }

    /** Tres divisiones con inscritos: dos Femenil Sub 15 (54 y 57 kg) y una Varonil Juvenil de 63 kg. */
    private void tresDivisiones() {
        for (var peso : List.of("54", "57")) {
            long id = torneo.crearDivision(EVENTO, "femenil", "SUB 15", peso);
            torneo.agregarInscrito(EVENTO, id, "Inscrita Ficticia " + peso + " A", "Club Ficticio");
            torneo.agregarInscrito(EVENTO, id, "Inscrita Ficticia " + peso + " B", "Club Ficticio");
        }
        long juvenil = torneo.crearDivision(EVENTO, "varonil", "JUVENIL", "63");
        torneo.agregarInscrito(EVENTO, juvenil, "Inscrito Ficticio A", "Club Ficticio");
        torneo.agregarInscrito(EVENTO, juvenil, "Inscrito Ficticio B", "Club Ficticio");
    }

    /** Capturas de Divisiones a 1100×700 con la barra lateral, en claro y oscuro (solo con SIGEBOX_SCREENSHOTS). */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaDivisionesA1100x700EnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        tresDivisiones();
        for (var mode : Theme.Mode.values()) {
            modo(mode);
            var sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            var cerrada = abrirDivisionesEnVentana(1100, 700);
            escribirPng(out.resolve("divisiones-1100x700-" + sufijo + ".png"),
                    FxTest.onFx(() -> cerrada.getScene().snapshot(null)));
            // Con «Más filtros» abierto: la pantalla se arma ya abierta (el campo masFiltros, solo en esta captura).
            var abierta = abrirDivisionesEnVentana(1100, 700, true);
            escribirPng(out.resolve("divisiones-1100x700-filtros-" + sufijo + ".png"),
                    FxTest.onFx(() -> abierta.getScene().snapshot(null)));
        }
    }

    /** Divisiones a 1100×700 con nombres que llevan los años (como en el torneo real), en claro (solo con variable). */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaDivisionesConAniosA1100() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        for (var peso : List.of("54", "57")) {
            long id = torneo.crearDivision(EVENTO, "femenil", "SUB 15 (2012-2013)", peso);
            torneo.agregarInscrito(EVENTO, id, "Inscrita Ficticia " + peso + " A", "Club Ficticio");
            torneo.agregarInscrito(EVENTO, id, "Inscrita Ficticia " + peso + " B", "Club Ficticio");
        }
        long mixto = torneo.crearDivision(EVENTO, "mixto", "SUB 15 (2012-2013)", "54");
        torneo.agregarInscrito(EVENTO, mixto, "Inscrito Ficticio A", "Club Ficticio");
        torneo.agregarInscrito(EVENTO, mixto, "Inscrito Ficticio B", "Club Ficticio");
        modo(Theme.Mode.LIGHT);
        var root = abrirDivisionesEnVentana(1100, 700);
        escribirPng(out.resolve("divisiones-1100x700-anios-claro.png"),
                FxTest.onFx(() -> root.getScene().snapshot(null)));
    }

    private static void escribirPng(Path archivo, WritableImage img) throws Exception {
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

    /** La barra de filtros a 1100×700 con la barra lateral, cerrada y abierta: nada cortado ni fuera, nada encimado. */
    @Test
    void laBarraDeFiltrosCabeA1100CerradaYAbierta() throws Exception {
        tresDivisiones();
        var root = abrirDivisionesEnVentana(1100, 700);
        FxTest.onFx(() -> {
            comprobarBarra(root, "cerrada");
            return null;
        });
        FxTest.onFx(() -> {
            boton(root, "Más filtros").orElseThrow(() -> new AssertionError("falta «Más filtros»")).fire();
            root.applyCss();
            root.layout();
            return null;
        });
        FxTest.onFx(() -> {
            assertTrue(boton(root, "Menos filtros").isPresent(), "tras pulsar, el botón dice «Menos filtros»");
            var visibles = controlesVisibles(nodos(root, "divisiones-barra").get(0)).stream()
                    .map(TorneoPulidoV7Test::etiqueta).toList();
            assertTrue(visibles.contains("En curso") && visibles.contains("Terminadas"),
                    "con los filtros abiertos se ven «En curso» y «Terminadas»: " + visibles);
            comprobarBarra(root, "abierta");
            return null;
        });
    }

    /**
     * A 1280 la barra sigue en una sola fila, como hoy, con los filtros cerrados. Con ellos abiertos no se corta ni se
     * encima: si no cabe en una fila, va en dos (el ancho mínimo de todos los filtros no entra en ~1000 px).
     */
    @Test
    void laBarraDeFiltrosA1280CerradaEnUnaFilaAbiertaNoSeCorta() throws Exception {
        tresDivisiones();
        var root = abrirDivisionesEnVentana(1280, 800);
        FxTest.onFx(() -> {
            var barra = nodos(root, "divisiones-barra").get(0);
            var alturas = controlesVisibles(barra).stream().map(c -> Math.round(c.localToScene(0, 0).getY())).distinct().count();
            assertEquals(1, alturas, "a 1280 con los filtros cerrados la barra va en una fila");
            comprobarBarra(root, "cerrada a 1280");
            return null;
        });
        FxTest.onFx(() -> {
            boton(root, "Más filtros").orElseThrow(() -> new AssertionError("falta «Más filtros»")).fire();
            root.applyCss();
            root.layout();
            return null;
        });
        FxTest.onFx(() -> {
            comprobarBarra(root, "abierta a 1280");
            return null;
        });
    }

    /** Botones enteros, nada fuera de la barra y nada encimado entre sus controles visibles. */
    private static void comprobarBarra(Node root, String estado) {
        var barra = nodos(root, "divisiones-barra").get(0);
        var limite = barra.localToScene(barra.getBoundsInLocal()).getMaxX();
        var controles = controlesVisibles(barra);
        assertFalse(controles.isEmpty(), "la barra tiene controles (" + estado + ")");
        for (var c : controles) {
            var fin = c.localToScene(c.getBoundsInLocal()).getMaxX();
            assertTrue(fin <= limite + 0.5, "«" + etiqueta(c) + "» se sale de la barra (" + estado + ")");
            if (c instanceof Button b) {
                assertEquals(b.getText(), visible(b), "«" + b.getText() + "» se corta (" + estado + ")");
            }
        }
        for (int i = 0; i < controles.size(); i++) {
            for (int j = i + 1; j < controles.size(); j++) {
                var a = controles.get(i).localToScene(controles.get(i).getBoundsInLocal());
                var b = controles.get(j).localToScene(controles.get(j).getBoundsInLocal());
                double ancho = Math.min(a.getMaxX(), b.getMaxX()) - Math.max(a.getMinX(), b.getMinX());
                double alto = Math.min(a.getMaxY(), b.getMaxY()) - Math.max(a.getMinY(), b.getMinY());
                assertFalse(ancho > 0.5 && alto > 0.5,
                        "«" + etiqueta(controles.get(i)) + "» y «" + etiqueta(controles.get(j)) + "» se enciman (" + estado + ")");
            }
        }
    }

    private static List<Control> controlesVisibles(Node barra) {
        return all(barra).stream().filter(n -> (n instanceof Button || n instanceof TextField)
                && n.isVisible() && n.isManaged()).map(Control.class::cast).toList();
    }

    private static String etiqueta(Control c) {
        return c instanceof Button b ? b.getText() : c.getClass().getSimpleName();
    }

    // ------------------------------------------------------------------ llave

    /** Los conectores entre combates tienen al menos 3:1 contra la superficie en el tema oscuro (WCAG no-texto). */
    @Test
    void losConectoresDeLaLlaveSeVenEnOscuro() throws Exception {
        dividir(8);
        modo(Theme.Mode.DARK);
        var root = abrirLlave();
        FxTest.onFx(() -> {
            var lineas = nodos(root, "llave-linea");
            assertFalse(lineas.isEmpty(), "una llave de 8 tiene conectores");
            for (var n : lineas) {
                var trazo = (Color) ((Line) n).getStroke();
                double contraste = contraste(trazo, SUPERFICIE_OSCURA);
                assertTrue(contraste >= 3.0, "conector con contraste " + contraste + ": " + trazo);
            }
            return null;
        });
    }

    /** Un nombre cortado en la llave muestra su nombre completo en un tooltip. */
    @Test
    void unNombreDeLaLlaveTieneSuTooltip() throws Exception {
        dividir(8);
        var root = abrirLlave();
        FxTest.onFx(() -> {
            var nombres = nodos(root, "llave-nombre");
            assertFalse(nombres.isEmpty(), "la llave muestra nombres");
            for (var n : nombres) {
                var l = (Labeled) n;
                assertNotNull(l.getTooltip(), "falta el tooltip de «" + l.getText() + "»");
                assertEquals(l.getText(), l.getTooltip().getText(), "el tooltip dice el nombre completo");
            }
            return null;
        });
    }

    /** La barra del combate seleccionado muestra los dos nombres completos en un tooltip (se cortan a lo ancho). */
    @Test
    void laBarraDelCombateSeleccionadoTieneSuTooltip() throws Exception {
        dividir(4);
        var root = abrirLlave();
        FxTest.onFx(() -> {
            var nombres = nodos(root, "llave-barra-nombres");
            assertEquals(1, nombres.size(), "una barra del combate seleccionado");
            var barra = (Labeled) nombres.get(0);
            assertNotNull(barra.getTooltip(), "falta el tooltip con los nombres completos de la barra");
            assertTrue(barra.getTooltip().getText().equalsIgnoreCase(barra.getText()),
                    "el tooltip dice los nombres completos: " + barra.getTooltip().getText());
            return null;
        });
    }

    // ------------------------------------------------------------------ sesiones

    /** La ayuda va alineada a la izquierda, con el encabezado. */
    @Test
    void laAyudaDeSesionesVaAlaIzquierda() throws Exception {
        cincoDivisiones();
        var root = abrirSesiones();
        FxTest.onFx(() -> {
            var ayuda = all(root).stream()
                    .filter(n -> n instanceof Label l && SesionesScreen.AYUDA.equals(l.getText()))
                    .map(Label.class::cast).findFirst().orElseThrow(() -> new AssertionError("falta la ayuda"));
            assertEquals(TextAlignment.LEFT, ayuda.getTextAlignment(), "el texto de ayuda va a la izquierda");
            assertEquals(HPos.LEFT, ayuda.getAlignment().getHpos(), "la caja de la ayuda va a la izquierda");
            var encabezado = all(root).stream().filter(n -> n instanceof PageHeader).findFirst()
                    .orElseThrow(() -> new AssertionError("falta el encabezado"));
            assertEquals(encabezado.localToScene(0, 0).getX(), ayuda.localToScene(0, 0).getX(), 0.5,
                    "la ayuda empieza en el mismo borde que el encabezado");
            return null;
        });
    }

    /** PDF y Excel van en un solo grupo, pegados uno al otro. */
    @Test
    void pdfYExcelDeSesionesVanEnGrupo() throws Exception {
        cincoDivisiones();
        var root = abrirSesiones();
        FxTest.onFx(() -> {
            var pdf = boton(root, "PDF").orElseThrow(() -> new AssertionError("falta «PDF»"));
            var excel = boton(root, "Excel").orElseThrow(() -> new AssertionError("falta «Excel»"));
            var grupo = pdf.getParent();
            assertTrue(grupo.getStyleClass().contains("sesion-descarga"), "el grupo de descarga");
            assertSame(grupo, excel.getParent(), "PDF y Excel van en el mismo grupo");
            double hueco = excel.getBoundsInParent().getMinX() - pdf.getBoundsInParent().getMaxX();
            assertEquals(0, hueco, 0.5, "PDF y Excel van pegados, no como dos botones sueltos");
            return null;
        });
    }

    /** Entre PDF y Excel hay un divisor visible: el borde derecho del PDF se ve. */
    @Test
    void entreElPdfYElExcelHayUnDivisorVisible() throws Exception {
        cincoDivisiones();
        var root = abrirSesiones();
        FxTest.onFx(() -> {
            var pdf = boton(root, "PDF").orElseThrow(() -> new AssertionError("falta «PDF»"));
            assertTrue(anchoBorde(pdf, Lado.DERECHO) > 0, "el PDF no tiene borde a la derecha: no hay divisor");
            return null;
        });
    }

    /** El foco de teclado se ve en PDF y en Excel: el borde se engrosa y el fondo cambia. */
    @Test
    void elFocoDeTecladoSeVeEnPdfYExcel() throws Exception {
        cincoDivisiones();
        var root = abrirSesiones();
        for (var texto : List.of("PDF", "Excel")) {
            var boton = FxTest.onFx(() -> boton(root, texto).orElseThrow(() -> new AssertionError("falta " + texto)));
            FxTest.onFx(() -> {
                var antes = anchoBorde(boton, Lado.SUPERIOR);
                var fondoAntes = boton.getBackground() == null ? null : boton.getBackground().getFills().get(0).getFill();
                // Sin ventana activa no hay foco real: se activa el estado :focused que JavaFX pone con el foco.
                boton.requestFocus();
                boton.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("focused"), true);
                root.applyCss();
                root.layout();
                assertTrue(boton.getScene().getFocusOwner() == boton, "«" + texto + "» recibe el foco");
                var fondoDespues = boton.getBackground().getFills().get(0).getFill();
                assertTrue(anchoBorde(boton, Lado.SUPERIOR) > antes || !fondoAntes.equals(fondoDespues),
                        "«" + texto + "» con foco no se distingue de sin foco");
                return null;
            });
        }
    }

    private enum Lado { SUPERIOR, DERECHO }

    /** Ancho del borde del botón en el lado dado (0 si no tiene borde ahí). */
    private static double anchoBorde(Button b, Lado lado) {
        if (b.getBorder() == null || b.getBorder().getStrokes().isEmpty()) {
            return 0;
        }
        var anchos = b.getBorder().getStrokes().get(0).getWidths();
        return lado == Lado.SUPERIOR ? anchos.getTop() : anchos.getRight();
    }

    // ------------------------------------------------------------------ auxiliares

    private static void modo(Theme.Mode m) throws Exception {
        FxTest.onFx(() -> {
            if (Theme.mode() != m) {
                Theme.toggle();
            }
            return null;
        });
    }

    private static List<Node> nodos(Node root, String clase) {
        return all(root).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
    }

    private static Optional<Button> boton(Node root, String texto) {
        return all(root).stream().filter(n -> n instanceof Button b && texto.equals(b.getText()))
                .map(Button.class::cast).findFirst();
    }

    private static Background fondoDe(Node n) {
        var fondo = ((Region) n).getBackground();
        assertNotNull(fondo, "el CSS no pintó el punto de estado");
        return fondo;
    }

    /** El texto que se ve: el de la celda de JavaFX, ya cortado con «...». */
    private static String visible(Labeled l) {
        var texto = (Text) l.lookup(".text");
        return texto == null ? l.getText() : texto.getText();
    }

    /** Razón de contraste WCAG entre dos colores. */
    private static double contraste(Color a, Color b) {
        double la = luminancia(a);
        double lb = luminancia(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminancia(Color c) {
        return 0.2126 * lineal(c.getRed()) + 0.7152 * lineal(c.getGreen()) + 0.0722 * lineal(c.getBlue());
    }

    private static double lineal(double v) {
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    /** Una división de {@code n} inscritos, sin sortear. */
    private long division(String rama, String categoria, String peso, int n) {
        long id = torneo.crearDivision(EVENTO, rama, categoria, peso);
        for (int i = 1; i <= n; i++) {
            torneo.agregarInscrito(EVENTO, id, "Inscrito Ficticio " + peso + " " + i, "Club Ficticio " + i);
        }
        return id;
    }

    /** Una división de 8 inscritos, sorteada y bloqueada; la llave es la de la división. */
    private void dividir(int n) {
        division = division("femenil", "SUB 15", "54", n);
        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);
    }

    /** Un resultado de papel en el primer combate listo de la división. */
    private void papel(long divisionId) {
        var listo = combates.llave(EVENTO, divisionId).combates().stream()
                .filter(v -> v.combate().estado() == Avance.Estado.LISTO).findFirst().orElseThrow();
        combates.capturarPapel(EVENTO, listo.id(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), null, null);
    }

    /** Cinco divisiones de dos inscritos, sorteadas: los cinco combates de la sesión 1. */
    private void cincoDivisiones() {
        var filas = new ArrayList<FilaConcentrado>();
        var pesos = List.of("54", "57", "60", "63", "66");
        for (int k = 0; k < pesos.size(); k++) {
            filas.add(FilaConcentrado.cruda(2 + 2 * k, "Ana Ficticia " + k, "Club Norte", "Femenil", "SUB 15",
                    pesos.get(k)));
            filas.add(FilaConcentrado.cruda(3 + 2 * k, "Berta Ficticia " + k, "Club Sur", "Femenil", "SUB 15",
                    pesos.get(k)));
        }
        torneo.revisar(EVENTO, filas);
        torneo.confirmar(EVENTO);
        torneo.divisiones(EVENTO).forEach(d -> torneo.sortear(EVENTO, d.id()));
    }

    /** La pantalla de Divisiones dentro de la ventana de la app: barra lateral y columna de contenido (como en la app). */
    private Parent abrirDivisionesEnVentana(double ancho, double alto) throws Exception {
        return abrirDivisionesEnVentana(ancho, alto, false);
    }

    private Parent abrirDivisionesEnVentana(double ancho, double alto, boolean masAbiertos) throws Exception {
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        return FxTest.onFx(() -> {
            var pantalla = new DivisionesScreen(query, destinos::add, dialogos, () -> Optional.empty());
            if (masAbiertos) {
                try {
                    var campo = DivisionesScreen.class.getDeclaredField("masFiltros");
                    campo.setAccessible(true);
                    campo.setBoolean(pantalla, true);
                } catch (ReflectiveOperationException ex) {
                    throw new AssertionError("no se pudo abrir «Más filtros» para la captura", ex);
                }
            }
            var node = pantalla.build();
            node.getStyleClass().add("screen");
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
            Nav.apply(bar, ConcentradoScreen.TORNEO);
            bar.showProgress("Copa Inventada", 0, 0);
            var page = new VBox(node);
            page.getStyleClass().add("content");
            page.setAlignment(Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            root.setLeft(bar);
            root.setCenter(new StackPane(scroll));
            var scene = new Scene(root, ancho, alto);
            Theme.apply(scene);
            scenes.add(scene);
            root.applyCss();
            root.layout();
            root.applyCss();
            root.layout();
            return root;
        });
    }

    private Parent abrirDivisiones(double ancho) throws Exception {
        return FxTest.onFx(() -> {
            var root = new StackPane(new DivisionesScreen(query, destinos::add, dialogos, () -> Optional.empty())
                    .build());
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, ancho, 800);
            Theme.apply(scene);
            scenes.add(scene);
            root.applyCss();
            root.layout();
            return root;
        });
    }

    private Parent abrirLlave() throws Exception {
        return FxTest.onFx(() -> {
            var vista = query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division)
                    .findFirst().orElseThrow();
            var acciones = new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.empty(), Optional::empty);
            var root = new StackPane(new LlaveScreen(query, db, vista, destinos::add, dialogos, d -> Optional.empty(),
                    acciones).build());
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, 1280, 800);
            Theme.apply(scene);
            scenes.add(scene);
            root.applyCss();
            root.layout();
            return root;
        });
    }

    /** Sesiones como en la app y en las capturas: columna de 1100 px centrada (clase «screen», .screen = top-center). */
    private Parent abrirSesiones() throws Exception {
        return FxTest.onFx(() -> {
            var node = new SesionesScreen(query, sesiones, s -> { }, acciones).build();
            node.getStyleClass().add("screen");
            if (node instanceof Region r) {
                r.setMaxWidth(1100);
            }
            var page = new VBox(node);
            page.getStyleClass().add("content");
            page.setAlignment(Pos.TOP_CENTER);
            var root = new StackPane(new ScrollPane(page));
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, 1280, 800);
            Theme.apply(scene);
            scenes.add(scene);
            root.applyCss();
            root.layout();
            return root;
        });
    }
}
