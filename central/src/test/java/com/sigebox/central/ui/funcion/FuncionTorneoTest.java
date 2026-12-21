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
import com.sigebox.central.ui.theme.Stepper;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.ConcentradoScreen;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.SesionesScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-092 (spec 012 §E): Evento es la puerta del torneo. Sin concentrado, «Subir concentrado» es la acción principal;
 * con divisiones, su resumen, la sesión en curso y la siguiente pelea con «Iniciar pelea N» o «Capturar en papel».
 * Un evento anterior sigue con su cartelera a mano. Datos inventados.
 */
class FuncionTorneoTest {

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Elio Ficticio Cinco", "Club Norte", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(8, "Gael Ficticio Siete", "Club Este", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(9, "Hugo Ficticio Ocho", "Club Oeste", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(10, "Ivo Ficticio Nueve", "Club Norte", "Varonil", "SUB 15", "66"),
            FilaConcentrado.cruda(11, "Joel Ficticio Diez", "Club Sur", "Varonil", "SUB 15", "66"),
            FilaConcentrado.cruda(12, "Kiko Ficticio Once", "Club Este", "Varonil", "SUB 15", "72"));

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
    private int iniciadas;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @BeforeEach
    void open() {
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
    void close() throws Exception {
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

    private static Button button(Node root, String text) {
        return all(root).stream().filter(n -> n instanceof Button b && text.equals(b.getText()))
                .map(Button.class::cast).findFirst().orElseThrow(() -> new AssertionError("sin botón " + text));
    }

    private Node abrir() throws Exception {
        return abrir(null);
    }

    private Node abrir(ReporteDelEvento reporte) throws Exception {
        var screens = new Screens<Node>();
        FuncionScreen.register(screens, flow, () -> iniciadas++, reporte, query, went::add);
        return FxTest.onFx(() -> {
            var node = screens.show(FuncionScreen.ID);
            scenes.add(new Scene(new StackPane(node), 1280, 800));
            return node;
        });
    }

    private String eventoTorneo() {
        var id = funciones.crear("Copa inventada", LocalDate.of(2026, 12, 20), 3, 3, List.of()).id();
        query.torneo().revisar(id, FILAS);
        query.torneo().confirmar(id);
        for (var d : query.divisiones(id)) {
            if (d.inscritos().size() > 1) {
                query.torneo().sortear(id, d.division().id());
            }
        }
        var primera = query.divisiones(id).get(0).division().id();
        query.torneo().bloquear(id, primera);
        return id;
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

    /** Todas las divisiones bloqueadas y cada pelea capturada en papel, en el orden del evento. */
    private void resolverTodo(String evento) {
        for (var d : query.divisiones(evento)) {
            if (d.inscritos().size() > 1 && !d.division().bloqueada()) {
                query.torneo().bloquear(evento, d.division().id());
            }
        }
        for (var p = flow.siguientePelea(); p.isPresent(); p = flow.siguientePelea()) {
            sesiones.capturarPapel(evento, p.get().combateId(), Ganador.ROJA, Metodo.RSC, 1, null);
        }
        assertTrue(peleas.resueltas(evento), "todas las peleas tienen resultado");
    }

    // ------------------------------------------------------------------ pruebas

    @Test
    void sinConcentradoSubirConcentradoEsLaAccionPrincipal() throws Exception {
        funciones.crear("Copa inventada", LocalDate.of(2026, 12, 20), 3, 3, List.of());
        var root = abrir();
        var header = FxTest.onFx(() -> all(root).stream().filter(n -> n instanceof PageHeader)
                .map(PageHeader.class::cast).findFirst().orElseThrow());
        var action = (Button) header.actionNode();
        assertEquals("Subir concentrado", action.getText());
        assertTrue(action.getStyleClass().contains("primary"));
        var t = FxTest.onFx(() -> texts(root));
        assertTrue(t.stream().noneMatch(s -> "Cartelera".equals(s) || "Agregar pelea".equals(s)), t.toString());
        FxTest.onFx(() -> {
            action.fire();
            return null;
        });
        assertEquals(List.of(ConcentradoScreen.ID), went);
    }

    @Test
    void sinEventoElFormularioNoPideNumeroDePeleasYCreaSinCartelera() throws Exception {
        var root = abrir();
        FxTest.onFx(() -> {
            assertTrue(all(root).stream().noneMatch(n -> n instanceof Stepper s
                    && s.getAccessibleText().startsWith("Peleas")), "sin stepper de peleas");
            button(root, "Crear evento").fire();
            return null;
        });
        var id = flow.funcionId().orElseThrow();
        assertTrue(funciones.cartelera(id).isEmpty(), "sin cartelera");
        var action = FxTest.onFx(() -> all(root).stream().filter(n -> n instanceof PageHeader)
                .map(PageHeader.class::cast).findFirst().orElseThrow().actionNode());
        assertEquals("Subir concentrado", ((Button) action).getText());
    }

    @Test
    void conDivisionesMuestraResumenSesionYSiguientePelea() throws Exception {
        eventoTorneo();
        var root = abrir();
        FxTest.onFx(() -> {
            var resumen = all(root).stream().filter(n -> "resumen-divisiones".equals(n.getId())).findFirst()
                    .orElseThrow();
            assertEquals("4 divisiones, 3 sorteadas, 1 bloqueada, 1 con campeón", resumen.getAccessibleText());
            var t = texts(root);
            assertTrue(t.contains("Sesión 1"), t.toString());
            assertTrue(t.contains("0 de 5 peleas con resultado"), t.toString());
            assertTrue(t.contains("Pelea 1 del evento"), t.toString());
            var iniciar = button(root, "Iniciar pelea 1");
            assertTrue(iniciar.getStyleClass().contains("primary"));
            assertTrue(button(root, "Capturar en papel").getStyleClass().contains("secondary"));
            button(root, "Capturar en papel").fire();
            iniciar.fire();
            return null;
        });
        assertEquals(List.of(SesionesScreen.ID), went, "capturar en papel lleva a Sesiones");
        assertEquals(1, iniciadas, "iniciar lleva a Jueces");
        var primera = peleas.peleas(flow.funcionId().orElseThrow()).get(0);
        assertEquals(1, primera.numero());
        assertEquals(PeleasDelEvento.Estado.EN_VIVO, primera.estado());
        FxTest.onFx(() -> {
            button(root, "Ver divisiones").fire();
            return null;
        });
        assertEquals(DivisionesScreen.ID, went.get(went.size() - 1));
    }

    @Test
    void unEventoAnteriorMuestraSuCarteleraComoHoy() throws Exception {
        funciones.crear("Velada anterior", LocalDate.of(2026, 10, 1), 4, 3,
                List.of(new Esquinas("Ana", "Bea"), new Esquinas("Caro", "Dani")));
        var root = abrir();
        FxTest.onFx(() -> {
            var header = all(root).stream().filter(n -> n instanceof PageHeader).map(PageHeader.class::cast)
                    .findFirst().orElseThrow();
            assertEquals("Siguiente pelea: Ana vs Bea", ((Button) header.actionNode()).getText());
            var t = texts(root);
            assertTrue(t.contains("Cartelera"), t.toString());
            assertTrue(t.contains("Agregar pelea"), t.toString());
            assertTrue(t.stream().noneMatch(s -> s != null && s.contains("concentrado")), t.toString());
            assertNull(all(root).stream().filter(n -> "resumen-divisiones".equals(n.getId())).findFirst()
                    .orElse(null));
            return null;
        });
    }

    /** {@code App} registra Evento con el torneo: «Iniciar pelea» va a Jueces y el resto, a la pantalla que pide. */
    @Test
    void elCableadoDeAppRegistraEventoConElTorneo() throws Exception {
        var app = Files.readString(Path.of("src/main/java/com/sigebox/central/App.java"));
        var desde = app.indexOf("FuncionScreen.register(screens, flow,");
        assertTrue(desde >= 0, "App.java registra Evento");
        var llamada = app.substring(desde, app.indexOf(";", desde));
        assertTrue(llamada.contains("show(screens, root, content, JUECES)"), llamada);
        assertTrue(llamada.contains("reporte, torneo,"), llamada);
        assertTrue(llamada.contains("id -> show(screens, root, content, id)"), llamada);
        assertTrue(app.indexOf("var torneo = new TorneoQuery(") < desde, "el torneo se arma antes de Evento");
    }

    // ------------------------------------------------------------------ el reporte del evento (DSK-111)

    @Test
    void elReporteQueArmaAppSeGeneraConElTorneoResuelto() throws Exception {
        var id = eventoTorneo();
        resolverTodo(id);
        var reporte = reporteComoEnApp();
        FxTest.onFx(() -> {
            var accion = reporte.accion(id, new Label());
            assertTrue(accion.listo(), "hay reporte; dice: " + accion.motivo().getText());
            accion.boton().getContextMenu().getItems().stream().filter(i -> "CSV".equals(i.getText())).findFirst()
                    .orElseThrow().fire();
            return null;
        });
        var csv = new String(guardados.get(0), StandardCharsets.UTF_8);
        for (var p : peleas.peleas(id)) {
            assertTrue(csv.contains(p.roja().nombre()) && csv.contains(p.azul().nombre()),
                    "pelea " + p.numero() + " en el reporte: " + csv);
        }
    }

    @Test
    void conTodasLasPeleasResueltasLaPuertaOfreceElReporte() throws Exception {
        var id = eventoTorneo();
        resolverTodo(id);
        var root = abrir(reporteComoEnApp());
        FxTest.onFx(() -> {
            var action = all(root).stream().filter(n -> n instanceof PageHeader).map(PageHeader.class::cast)
                    .findFirst().orElseThrow().actionNode();
            assertTrue(action instanceof Button, "el encabezado ofrece el reporte");
            var boton = (Button) action;
            assertEquals("reporte-evento", boton.getId());
            assertEquals("Reporte del evento", boton.getText());
            assertTrue(boton.getStyleClass().contains("primary") && !boton.isDisabled());
            return null;
        });
    }

    @Test
    void conPeleasPendientesLaPuertaNoOfreceElReporte() throws Exception {
        eventoTorneo();
        var root = abrir(reporteComoEnApp());
        FxTest.onFx(() -> {
            assertTrue(all(root).stream().noneMatch(n -> "reporte-evento".equals(n.getId())));
            return null;
        });
    }

    @Test
    void conElReporteConectadoUnEventoAnteriorSigueSaliendoDeSuCartelera() throws Exception {
        var id = funciones.crear("Velada anterior", LocalDate.of(2026, 10, 1), 4, 3,
                List.of(new Esquinas("Ana", "Bea"), new Esquinas("Caro", "Dani"))).id();
        funciones.saltar(id, 1);
        funciones.saltar(id, 2);
        var reporte = reporteComoEnApp();
        FxTest.onFx(() -> {
            var accion = reporte.accion(id, new Label());
            assertTrue(accion.listo(), "hay reporte; dice: " + accion.motivo().getText());
            accion.boton().getContextMenu().getItems().stream().filter(i -> "CSV".equals(i.getText())).findFirst()
                    .orElseThrow().fire();
            return null;
        });
        var csv = new String(guardados.get(0), StandardCharsets.UTF_8);
        for (var nombre : List.of("Ana", "Bea", "Caro", "Dani")) {
            assertTrue(csv.contains(nombre), nombre + " en el reporte: " + csv);
        }
    }

    /** La ventana conecta el reporte al torneo y ese mismo llega a Evento y a Resultado. */
    @Test
    void elCableadoDeAppConectaElReporteAlTorneo() throws Exception {
        var app = Files.readString(Path.of("src/main/java/com/sigebox/central/App.java"));
        var ventana = app.substring(app.indexOf("private void main(Scene scene, Loaded loaded)"));
        var desde = ventana.indexOf("var reporte = reporteDelEvento(");
        assertTrue(desde >= 0, "la ventana arma el reporte con reporteDelEvento");
        var llamada = ventana.substring(desde, ventana.indexOf(";", desde));
        assertTrue(llamada.contains("delEvento, combates, torneo.torneo())"), llamada);
        for (var pantalla : List.of("FuncionScreen.register(screens, flow,", "ResultStepScreen.register(screens,")) {
            int i = ventana.indexOf(pantalla);
            assertTrue(i > desde, pantalla + " va después del reporte");
            var registro = ventana.substring(i, ventana.indexOf("LogScreen.register", i));
            assertTrue(registro.contains("reporte"), registro);
        }
    }

    // ------------------------------------------------------------------ capturas

    /** Evento sin concentrado y con divisiones, a 1280 × 800 y 390 × 844, en los dos temas. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaEventoEnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        funciones.crear("Copa inventada", LocalDate.of(2026, 12, 19), 3, 3, List.of());
        capturas(out, "evento-sin-concentrado");
        var torneo = eventoTorneo();
        capturas(out, "evento-con-divisiones");
        resolverTodo(torneo);
        capturas(out, "evento-terminado", reporteComoEnApp());
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
    }

    private void capturas(Path out, String nombre) throws Exception {
        capturas(out, nombre, null);
    }

    private void capturas(Path out, String nombre, ReporteDelEvento reporte) throws Exception {
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            captura(out.resolve(nombre + "-1280-" + sufijo + ".png"), 1280, 800, true, reporte);
            captura(out.resolve(nombre + "-390-" + sufijo + ".png"), 390, 844, false, reporte);
        }
    }

    private void captura(Path archivo, int ancho, int alto, boolean conBarra, ReporteDelEvento reporte)
            throws Exception {
        var screens = new Screens<Node>();
        FuncionScreen.register(screens, flow, () -> { }, reporte, query, x -> { });
        var img = FxTest.onFx(() -> {
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            if (conBarra) {
                var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
                Nav.apply(bar, FuncionScreen.ID);
                if (reporte == null) {
                    bar.showProgress("Copa inventada", 0, 0);
                } else {
                    App.barra(bar, FuncionScreen.ID, flow.funcionId(), funciones, peleas);
                }
                root.setLeft(bar);
            }
            var node = screens.show(FuncionScreen.ID);
            node.getStyleClass().add("screen");
            if (node instanceof Region r) {
                r.setMaxWidth(1100);
            }
            var page = new VBox(node);
            page.getStyleClass().add("content");
            page.setAlignment(javafx.geometry.Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            root.setCenter(scroll);
            var scene = new Scene(root, ancho, alto);
            scenes.add(scene);
            Theme.apply(scene);
            root.applyCss();
            root.layout();
            return scene.snapshot(null);
        });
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
