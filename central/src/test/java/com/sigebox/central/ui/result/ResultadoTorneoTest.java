package com.sigebox.central.ui.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.export.ResultSheet;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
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
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-091 (spec 012 §D): Resultado sigue con la siguiente pelea del evento, no con la cartelera a mano. Un evento
 * de tres divisiones (A y B de cuatro, C de dos): sesión 1 = peleas 1 a 5, sesión 2 = las dos finales. Datos
 * inventados.
 */
class ResultadoTorneoTest {

    private static final String EVENTO = "ev-resultado";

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
            FilaConcentrado.cruda(11, "Joel Ficticio Diez", "Club Sur", "Varonil", "SUB 15", "66"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private ResultService resultados;
    private CombateService combates;
    private SesionService sesiones;
    private FuncionService funciones;
    private PeleasDelEvento peleas;
    private FuncionFlow flow;
    private int alPapel;
    private int alEvento;
    private int iniciadas;
    private final List<ResultStepScreen.Sellado> pedidos = new ArrayList<>();
    private final List<ResultSheet> mostradas = new ArrayList<>();

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        torneo = new TorneoService(db, () -> 11L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        for (var d : torneo.divisiones(EVENTO)) {
            torneo.sortear(EVENTO, d.id());
        }
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        combates = new CombateService(db, torneo, fights, resultados);
        sesiones = new SesionService(db, torneo, combates);
        funciones = new FuncionService(db, fights);
        peleas = new PeleasDelEvento(db, torneo, combates, sesiones, funciones);
        flow = new FuncionFlow(funciones, new FuncionQuery(db)).conTorneo(peleas, combates);
    }

    @AfterEach
    void close() {
        db.close();
    }

    // ------------------------------------------------------------------ ayudas

    private long combateDe(int numero) {
        return peleas.peleas(EVENTO).stream().filter(p -> p.numero() == numero).findFirst().orElseThrow().combateId();
    }

    /** Captura de papel de la siguiente pelea del evento. */
    private void papelDeLaSiguiente() {
        sesiones.capturarPapel(EVENTO, peleas.siguiente(EVENTO).orElseThrow().combateId(), Ganador.ROJA, Metodo.WP,
                null, new Votos(5, 0));
    }

    /** La pelea en vivo del combate {@code numero}, terminada por KO pero todavía sin cerrar. */
    private Pelea terminadaPorKo(int numero) {
        var pelea = combates.pelearEnVivo(EVENTO, combateDe(numero));
        var repo = new PeleaRepository(db);
        repo.updateEstado(pelea.id(), EstadoPelea.EN_CURSO);
        var rounds = new RoundRepository(db);
        rounds.save(new Round(pelea.id(), 1, EstadoRound.CERRADO, 1L, 2L, false));
        rounds.save(new Round(pelea.id(), 2, EstadoRound.ABIERTO, 3L, null, false));
        var tarjetas = new TarjetaRoundRepository(db);
        for (int juez = 1; juez <= pelea.jueces(); juez++) {
            for (int round = 1; round <= 2; round++) {
                tarjetas.save(new TarjetaRound(pelea.id(), juez, round, 10, 9, EstadoTarjeta.ENVIADA,
                        OrigenTarjeta.JUEZ, 2L));
            }
        }
        new TerminationService(db, (f, m) -> {
        }, () -> 9L).terminate(pelea.id(),
                new TerminationService.Input(MotivoTerminacion.KO, null, Esquina.ROJA, 2, "1:42", null),
                TerminationService.CONFIRM_WORD);
        return pelea;
    }

    /** Resultado como la app: la pelea activa de la central (ninguna si la última ya se cerró). */
    private Node pantalla(ResultStepScreen.Ask ask) throws Exception {
        var reporte = new ReporteDelEvento(funciones, resultados::sheet, new ExportService(), flow::funcionId);
        return FxTest.onFx(() -> ResultStepScreen.build(resultados,
                () -> new PeleaRepository(db).findActive().map(Pelea::id).orElse(null), flow::peek, () -> {
                    flow.start();
                    iniciadas++;
                }, (node, hoja) -> mostradas.add(hoja), f -> null, ask, reporte,
                (owner, texto, hacer, quedarse) -> true, new ResultStepScreen.Torneo(flow, () -> alPapel++, () -> alEvento++)));
    }

    private static final ResultStepScreen.Ask NO_CIERRA = (owner, sellado) -> false;

    private static void walk(Node node, List<Node> out) {
        out.add(node);
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> walk(child, out));
        }
    }

    private static List<String> textos(Node root) {
        var nodes = new ArrayList<Node>();
        walk(root, nodes);
        return nodes.stream().filter(Labeled.class::isInstance).map(n -> ((Labeled) n).getText()).toList();
    }

    private static Button boton(Node root, String texto) {
        var nodes = new ArrayList<Node>();
        walk(root, nodes);
        return nodes.stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> texto.equals(b.getText())).findFirst().orElseThrow(
                        () -> new AssertionError("no hay botón «" + texto + "»: " + textos(root)));
    }

    private static PageHeader encabezado(Node root) {
        var nodes = new ArrayList<Node>();
        walk(root, nodes);
        return nodes.stream().filter(PageHeader.class::isInstance).map(PageHeader.class::cast).findFirst()
                .orElseThrow();
    }

    // ------------------------------------------------------------------ número de pelea del evento

    @Test
    void cerrarPeleaYElEncabezadoUsanElNumeroDeLaPeleaDelEvento() throws Exception {
        for (int i = 0; i < 3; i++) {
            papelDeLaSiguiente(); // peleas 1 a 3, de papel
        }
        terminadaPorKo(4);
        var root = pantalla((owner, sellado) -> {
            pedidos.add(sellado);
            return false;
        });

        var cerrar = FxTest.onFx(() -> (Button) root.lookup("#cerrar-pelea"));
        assertNotNull(cerrar);
        assertEquals("CERRAR PELEA 4", cerrar.getText());
        assertEquals("PASO 4 DE 4 · PELEA 4", FxTest.onFx(() -> encabezado(root).eyebrowText()));
        assertEquals("Listo para cerrar", FxTest.onFx(() -> encabezado(root).contextText()),
                "el contexto del encabezado es el estado de la pelea");

        FxTest.onFx(() -> {
            cerrar.fire();
            return null;
        });
        assertEquals(1, pedidos.size());
        assertEquals(4, pedidos.get(0).numero());
    }

    // ------------------------------------------------------------------ la siguiente pelea del evento

    @Test
    void alCerrarLaPelea4OfreceIniciarLaPelea5YNoLaPrimeraDeLaCartelera() throws Exception {
        for (int i = 0; i < 3; i++) {
            papelDeLaSiguiente();
        }
        var cuarta = terminadaPorKo(4);
        resultados.close(cuarta.id());
        var root = pantalla(NO_CIERRA);

        var textos = FxTest.onFx(() -> textos(root));
        assertTrue(textos.contains("Iniciar pelea 5"), textos.toString());
        assertTrue(textos.contains("Capturar en papel"), textos.toString());
        assertTrue(textos.contains("Pelea 5 del evento"), textos.toString());
        assertFalse(textos.contains("Iniciar pelea 1"), textos.toString());
        assertTrue(textos.stream().noneMatch(t -> t.startsWith("Siguiente pelea")), textos.toString());
    }

    @Test
    void iniciarPeleaLaCreaPorElCaminoDeCombatesYLlevaAJueces() throws Exception {
        for (int i = 0; i < 4; i++) {
            papelDeLaSiguiente(); // peleas 1 a 4, de papel
        }
        var root = pantalla(NO_CIERRA);

        FxTest.onFx(() -> {
            boton(root, "Iniciar pelea 5").fire();
            return null;
        });

        assertEquals(1, iniciadas, "lleva a Jueces");
        var activa = new PeleaRepository(db).findActive().orElseThrow();
        assertEquals(Optional.of(5), peleas.numero(EVENTO, activa.id()));
        assertEquals(5, peleas.peleas(EVENTO).stream().filter(p -> activa.id().equals(p.peleaId()))
                .findFirst().orElseThrow().numero());
        assertEquals(0, alPapel);
    }

    @Test
    void capturarEnPapelLlevaASesionesSinCrearLaPelea() throws Exception {
        for (int i = 0; i < 4; i++) {
            papelDeLaSiguiente();
        }
        var root = pantalla(NO_CIERRA);

        FxTest.onFx(() -> {
            boton(root, "Capturar en papel").fire();
            return null;
        });

        assertEquals(1, alPapel);
        assertEquals(0, iniciadas);
        assertTrue(new PeleaRepository(db).findActive().isEmpty(), "no se crea ninguna pelea en vivo");
    }

    /**
     * El destino de cada botón lo decide el cableado de {@code App}: la prueba anterior solo cuenta el callback. Lee la
     * llamada a {@code ResultStepScreen.register} y exige, en orden, Jueces («Iniciar pelea»), Sesiones
     * («Capturar en papel») y Evento («Reporte del evento»). Si cambia un destino, falla.
     */
    @Test
    void elCableadoDeAppLlevaCadaBotonASuPantalla() throws Exception {
        var app = Files.readString(Path.of("src/main/java/com/sigebox/central/App.java"));
        var desde = app.indexOf("ResultStepScreen.register(screens, results, export, fightId, flow,");
        assertTrue(desde >= 0, "App.java registra Resultado con las peleas del evento");
        var hasta = app.indexOf("reporte);", desde);
        assertTrue(hasta > desde, "no se encontró el final de la llamada");
        var llamada = app.substring(desde, hasta);
        var destinos = new java.util.ArrayList<String>();
        var m = java.util.regex.Pattern.compile("show\\(screens, root, content, ([A-Za-z.]+)\\)").matcher(llamada);
        while (m.find()) {
            destinos.add(m.group(1));
        }
        assertEquals(List.of("JUECES", "SesionesScreen.ID", "FuncionScreen.ID"), destinos,
                "Iniciar pelea → Jueces, Capturar en papel → Sesiones, Reporte del evento → Evento");
    }

    // ------------------------------------------------------------------ Reporte del evento

    @Test
    void conTodasLasPeleasResueltasOfreceElReporteDelEvento() throws Exception {
        while (peleas.siguiente(EVENTO).isPresent()) {
            papelDeLaSiguiente();
        }
        assertTrue(peleas.resueltas(EVENTO));
        var root = pantalla(NO_CIERRA);

        var textos = FxTest.onFx(() -> textos(root));
        var reporte = FxTest.onFx(() -> (Button) root.lookup("#reporte-evento"));
        assertNotNull(reporte, textos.toString());
        assertEquals("Reporte del evento", reporte.getText());
        assertFalse(reporte.isDisabled());
        assertTrue(textos.stream().noneMatch(t -> t.startsWith("Iniciar pelea")), textos.toString());
        assertTrue(textos.stream().anyMatch(t -> t.endsWith("Genera el reporte del evento.")), textos.toString());

        FxTest.onFx(() -> {
            reporte.fire();
            return null;
        });
        assertEquals(1, alEvento, "el reporte se abre en Evento");
    }

    @Test
    void conUnaPeleaSinResolverElReporteSeVeDeshabilitadoConSuMotivo() throws Exception {
        for (int i = 0; i < 6; i++) {
            papelDeLaSiguiente();
        }
        var root = pantalla(NO_CIERRA);

        var reporte = FxTest.onFx(() -> (Button) root.lookup("#reporte-evento"));
        assertNotNull(reporte);
        assertTrue(reporte.isDisabled());
        assertTrue(FxTest.onFx(() -> textos(root)).contains("Falta 1 pelea por cerrar"));
    }

    // ------------------------------------------------------------------ evento anterior

    @Test
    void unEventoAnteriorSigueConSuCarteleraAMano() throws Exception {
        db.close();
        db = Database.open(dir.resolve("anterior.db"));
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        combates = new CombateService(db, new TorneoService(db, () -> 11L), fights, resultados);
        funciones = new FuncionService(db, fights);
        funciones.crear(3, 3, List.of(new Esquinas("Roja Antigua", "Azul Antigua")));
        peleas = new PeleasDelEvento(db, new TorneoService(db, () -> 11L), combates,
                new SesionService(db, new TorneoService(db, () -> 11L), combates), funciones);
        flow = new FuncionFlow(funciones, new FuncionQuery(db)).conTorneo(peleas, combates);
        assertFalse(flow.esTorneo());
        assertNull(flow.numero("sin-pelea").orElse(null));

        var root = pantalla(NO_CIERRA);

        var textos = FxTest.onFx(() -> textos(root));
        assertTrue(textos.contains("Siguiente pelea: Roja Antigua vs Azul Antigua"), textos.toString());
        assertTrue(textos.stream().noneMatch(t -> t.startsWith("Iniciar pelea")), textos.toString());
        assertTrue(textos.stream().noneMatch(t -> t.equals("Capturar en papel")), textos.toString());
    }

    // ------------------------------------------------------------------ capturas (no corren en CI)

    /**
     * Captura las pantallas de Resultado del torneo en claro y oscuro (DSK-091). Solo con
     * {@code SIGEBOX_SCREENSHOTS=<carpeta>} y una pantalla disponible.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLasPantallasEnClaroYOscuro() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        for (int i = 0; i < 3; i++) {
            papelDeLaSiguiente();
        }
        var cuarta = terminadaPorKo(4);
        var listaParaCerrar = pantalla(NO_CIERRA);
        foto(out, "resultado-listo-para-cerrar-pelea-4", listaParaCerrar);

        resultados.close(cuarta.id());
        foto(out, "resultado-iniciar-pelea-5", pantalla(NO_CIERRA));

        while (peleas.siguiente(EVENTO).isPresent()) {
            papelDeLaSiguiente();
        }
        foto(out, "resultado-reporte-del-evento", pantalla(NO_CIERRA));
    }

    private static void foto(Path out, String nombre, Node pantalla) throws Exception {
        for (var mode : Theme.Mode.values()) {
            var imagen = FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                var root = new BorderPane();
                root.getStyleClass().add("app-root");
                pantalla.getStyleClass().add("screen");
                var pagina = new VBox(pantalla);
                pagina.getStyleClass().add("content");
                pagina.setAlignment(Pos.TOP_CENTER);
                root.setCenter(pagina);
                var scene = new Scene(root, 1280, 800);
                Theme.apply(scene);
                root.applyCss();
                root.layout();
                var img = scene.snapshot(null);
                scene.setRoot(new StackPane()); // detiene los refrescos de la pantalla
                return img;
            });
            var buf = new BufferedImage((int) imagen.getWidth(), (int) imagen.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < buf.getHeight(); y++) {
                for (int x = 0; x < buf.getWidth(); x++) {
                    buf.setRGB(x, y, imagen.getPixelReader().getArgb(x, y));
                }
            }
            ImageIO.write(buf, "png",
                    out.resolve(nombre + "-" + (mode == Theme.Mode.LIGHT ? "claro" : "oscuro") + ".png").toFile());
        }
    }
}
