package com.sigebox.central.ui.result;

import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.aceptar;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.encadenar;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.ventanaDeLaApp;
import static com.sigebox.central.ui.theme.ModalTest.ventanas;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaFinal;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.torneo.FilaConcentrado;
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
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * DSK-126 (spec 014 §A): al cerrar o terminar una pelea la central se queda en Resultado, con el ganador, y no abre otra
 * ventana. Entra por el registro de la app y con la pelea activa de la base: al cerrarla deja de ser la activa, y aun
 * así el resultado sigue a la vista hasta que empieza otra. Datos inventados.
 */
class CierreEnPantallaTest {

    private static final String EVENTO = "ev-cierre";
    private static final String ROJA = "Ana Ficticia Uno";

    @TempDir
    Path dir;

    private Database db;
    private ResultService resultados;
    private CombateService combates;
    private PeleasDelEvento peleas;
    private FuncionFlow flow;
    private ResultStepScreen.UltimaCerrada ultima;
    private Screens<Node> screens;
    private Stage ventana;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
    }

    @BeforeEach
    void abrir() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        var torneo = new TorneoService(db, () -> 11L);
        torneo.revisar(EVENTO, List.of(
                FilaConcentrado.cruda(2, ROJA, "Club Norte", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(4, "Elio Ficticio Tres", "Club Norte", "Varonil", "SUB 15", "60"),
                FilaConcentrado.cruda(5, "Fito Ficticio Cuatro", "Club Sur", "Varonil", "SUB 15", "60")));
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
        var sesiones = new SesionService(db, torneo, combates);
        var funciones = new FuncionService(db, fights);
        peleas = new PeleasDelEvento(db, torneo, combates, sesiones, funciones);
        flow = new FuncionFlow(funciones, new FuncionQuery(db)).conTorneo(peleas, combates);
        ultima = new ResultStepScreen.UltimaCerrada(flow::funcionId);
        screens = new Screens<>();
        var export = new ExportService();
        ResultStepScreen.register(screens, resultados, export,
                () -> new PeleaRepository(db).findActive().map(Pelea::id).orElse(null), flow, flow::start, () -> { },
                () -> { }, ultima, new ReporteDelEvento(funciones, resultados::sheet, export, flow::funcionId));
        ventana = ventanaDeLaApp();
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        FxTest.onFx(() -> {
            ventana.close();
            Theme.setReducedMotion(null);
            return null;
        });
        db.close();
    }

    // ------------------------------------------------------------------ ayudas

    /** Va al paso Resultado como la app: lo construye de nuevo y lo pone en la ventana. */
    private Node irAResultado() {
        var node = screens.show(ResultStepScreen.ID);
        ((BorderPane) ventana.getScene().getRoot()).setCenter(node);
        ventana.getScene().getRoot().applyCss();
        ventana.getScene().getRoot().layout();
        return node;
    }

    /** La siguiente pelea del evento, en curso con {@code cerrados} rounds puntuados 10–9 para Roja y otro abierto. */
    private Pelea enCurso(int cerrados) {
        var pelea = combates.pelearEnVivo(EVENTO, peleas.siguiente(EVENTO).orElseThrow().combateId());
        new PeleaRepository(db).updateEstado(pelea.id(), EstadoPelea.EN_CURSO);
        for (int r = 1; r <= cerrados; r++) {
            new RoundRepository(db).save(new Round(pelea.id(), r, EstadoRound.CERRADO, 1L, 2L, false));
            for (int juez = 1; juez <= pelea.jueces(); juez++) {
                new TarjetaRoundRepository(db).save(new TarjetaRound(pelea.id(), juez, r, 10, 9, EstadoTarjeta.ENVIADA,
                        OrigenTarjeta.JUEZ, 2L));
            }
        }
        if (cerrados < pelea.rounds()) {
            new RoundRepository(db).save(new Round(pelea.id(), cerrados + 1, EstadoRound.ABIERTO, 3L, null, false));
        }
        return pelea;
    }

    /** Pelea completa, terminada y con las tarjetas finales firmadas: lista para «CERRAR PELEA». */
    private Pelea listaParaCerrar() {
        var pelea = enCurso(3);
        new PeleaRepository(db).updateEstado(pelea.id(), EstadoPelea.TERMINADA);
        for (int juez = 1; juez <= pelea.jueces(); juez++) {
            new TarjetaFinalRepository(db).save(new TarjetaFinal(pelea.id(), juez, "ab".repeat(32), 1L), "firma");
        }
        return pelea;
    }

    private TerminarEnVivo terminar(MotivoTerminacion motivo, Esquina ganadora) {
        return new TerminarEnVivo(new TerminationService(db, (f, m) -> { }, () -> 9L), resultados,
                (owner, punto) -> Optional.of(new TerminarEnVivo.Eleccion(motivo, null, ganadora)),
                ultima.alTerminar(this::irAResultado));
    }

    private List<String> textos() throws Exception {
        return FxTest.onFx(() -> textos(ventana.getScene().getRoot()));
    }

    private static List<String> textos(Node node) {
        var out = new ArrayList<String>();
        if (node instanceof Labeled l && l.getText() != null) {
            out.add(l.getText());
        }
        if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(textos(c)));
        }
        return out;
    }

    private void cierraConElBoton() throws Exception {
        encadenar(ventana.getScene(), () -> {
            ((Button) irAResultado().lookup("#cerrar-pelea")).fire();
            return true;
        }, (Scene s) -> aceptar(s));
    }

    // ------------------------------------------------------------------ cerrar

    @Test
    void cerrarLaPeleaNoAbreOtraVentana() throws Exception {
        var pelea = listaParaCerrar();
        int antes = FxTest.onFx(() -> ventanas());

        cierraConElBoton();

        assertTrue(resultados.stored(pelea.id()).isPresent(), "la pelea se cerró");
        assertEquals(antes, FxTest.onFx(() -> ventanas()), "no abre una ventana aparte");
        assertFalse(textos().contains("Ver resultado"), textos().toString());
        assertFalse(Files.readString(Path.of("src/main/java/com/sigebox/central/App.java"))
                .contains("ResultScreen.show("), "App tampoco la abre");
    }

    @Test
    void alCerrarSeVeElNombreDelGanador() throws Exception {
        var pelea = listaParaCerrar();
        cierraConElBoton();
        assertTrue(new PeleaRepository(db).findActive().isEmpty(), "ya no hay pelea activa");

        // Recién cerrada, y también al volver al paso desde otra pantalla.
        for (int vez = 0; vez < 2; vez++) {
            var textos = textos();
            assertTrue(textos.contains("GANA ROJA"), textos.toString());
            assertTrue(textos.contains(pelea.esquinaRoja() + " vence a " + pelea.esquinaAzul()
                    + " por decisión unánime (WP)"), textos.toString());
            assertTrue(textos.contains("TOTAL"), "la tabla sigue a la vista: " + textos);
            assertTrue(textos.contains("Pelea cerrada"), textos.toString());
            assertNotNull(FxTest.onFx(() -> ventana.getScene().lookup("#iniciar-pelea")), "sigue la pelea 2: " + textos);
            assertTrue(textos.contains("Iniciar pelea 2"), textos.toString());
            assertTrue(textos.contains("Capturar en papel"), textos.toString());
            FxTest.onFx(this::irAResultado);
        }
    }

    @Test
    void laSiguientePeleaQuitaElResultadoAnterior() throws Exception {
        listaParaCerrar();
        cierraConElBoton();
        enCurso(1);
        FxTest.onFx(this::irAResultado);

        assertFalse(textos().contains("GANA ROJA"), textos().toString());
        assertTrue(textos().contains("Pelea en curso"), textos().toString());
    }

    @Test
    void enOtroEventoNoSeVeElResultadoDelAnterior() throws Exception {
        var evento = new String[] {"uno"};
        var cerrada = new ResultStepScreen.UltimaCerrada(() -> Optional.ofNullable(evento[0]));
        cerrada.recuerda("P1");
        assertEquals("P1", cerrada.pelea());
        evento[0] = "dos";
        assertNull(cerrada.pelea());
    }

    // ------------------------------------------------------------------ terminar desde En vivo

    @Test
    void terminarLaPeleaNoAbreOtraVentana() throws Exception {
        var pelea = enCurso(0); // en el primer round, sin ninguna tarjeta
        int antes = FxTest.onFx(() -> ventanas());

        FxTest.onFx(() -> {
            terminar(MotivoTerminacion.KO, Esquina.ROJA).terminar(ventana, pelea.id());
            return null;
        });

        assertEquals(antes, FxTest.onFx(() -> ventanas()), "no abre una ventana aparte");
        var textos = textos();
        assertTrue(textos.contains("GANA ROJA"), textos.toString());
        assertTrue(textos.stream().anyMatch(t -> t.startsWith(pelea.esquinaRoja() + " vence a "
                + pelea.esquinaAzul() + " por KO (round 1")), textos.toString());
    }

    @ParameterizedTest
    @EnumSource(value = MotivoTerminacion.class, names = {"KO", "KOT", "DESCALIFICACION"})
    void elBannerDiceQuienGanaYComo(MotivoTerminacion motivo) throws Exception {
        var pelea = enCurso(1);
        FxTest.onFx(() -> {
            terminar(motivo, Esquina.AZUL).terminar(ventana, pelea.id());
            return null;
        });

        var textos = textos();
        assertTrue(textos.contains("GANA AZUL"), textos.toString());
        assertTrue(textos.stream().anyMatch(t -> t.startsWith(pelea.esquinaAzul() + " vence a "
                + pelea.esquinaRoja() + " por ") && t.contains("round 2")), textos.toString());
    }

    @Test
    void sinDecisionLoDiceSinGanador() throws Exception {
        var pelea = enCurso(1);
        FxTest.onFx(() -> {
            terminar(MotivoTerminacion.SIN_DECISION, null).terminar(ventana, pelea.id());
            return null;
        });

        var textos = textos();
        assertTrue(textos.contains("SIN DECISIÓN"), textos.toString());
        assertTrue(textos.stream().noneMatch(t -> t.startsWith("GANA ") || t.contains(" vence a ")), textos.toString());
    }

    // ------------------------------------------------------------------ medidas y capturas

    @Test
    void elBannerSeVeSinDesplazarA1100x700() throws Exception {
        listaParaCerrar();
        cierraConElBoton();
        double abajo = FxTest.onFx(() -> {
            var escena = escena(irAResultado(), 1100, 700);
            return escena.lookup(".resultado-banner").localToScene(
                    escena.lookup(".resultado-banner").getBoundsInLocal()).getMaxY();
        });
        assertTrue(abajo < 700, "el banner termina en " + abajo);
    }

    /** «Qué sigue» pide iniciar la siguiente pelea: su botón se ve entero, sin desplazar, en la ventana mínima. */
    @Test
    void iniciarLaSiguienteSeVeSinDesplazarA1100x700() throws Exception {
        listaParaCerrar();
        cierraConElBoton();
        FxTest.onFx(() -> {
            var pantalla = irAResultado();
            var escena = escena(pantalla, 1100, 700);
            assertTrue(textos(pantalla).contains("Sigue: pelea 2"), textos(pantalla).toString());
            // También con los números de un evento grande: «PELEA 127» e «Iniciar pelea 128».
            for (boolean grande : new boolean[] {false, true}) {
                if (grande) {
                    ((PageHeader) escena.lookup(".page-header")).paso(4, 127);
                    ((Button) escena.lookup("#iniciar-pelea")).setText("Iniciar pelea 128");
                    escena.getRoot().applyCss();
                    escena.getRoot().layout();
                }
                for (var n : escena.lookup(".page-header").lookupAll(".label, .button")) {
                    var l = (Labeled) n;
                    if (!l.isVisible() || !l.isManaged()) {
                        continue;
                    }
                    var caja = l.localToScene(l.getBoundsInLocal());
                    assertTrue(caja.getMaxY() < 700 && caja.getMaxX() < 1100, l.getText() + " en " + caja);
                    assertTrue(l.getWidth() + 0.5 >= l.prefWidth(-1), "«" + l.getText() + "» se recorta");
                }
            }
            return null;
        });
    }

    /** El paso dentro de la app: barra lateral y página con desplazamiento. */
    private static Scene escena(Node pantalla, int ancho, int alto) {
        var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
        Nav.apply(bar, ResultStepScreen.ID);
        var page = new VBox(pantalla);
        page.getStyleClass().add("content");
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        var root = new BorderPane(new StackPane(scroll));
        root.getStyleClass().add("app-root");
        root.setLeft(bar);
        var scene = new Scene(root, ancho, alto);
        Theme.apply(scene);
        root.applyCss();
        root.layout();
        return scene;
    }

    /** Capturas para la revisión de diseño; no corre en la CI. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDelCierre() throws Exception {
        var out = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        listaParaCerrar();
        cierraConElBoton();
        capturar(out, "decision");
        var pelea = enCurso(1);
        FxTest.onFx(() -> {
            terminar(MotivoTerminacion.KO, Esquina.AZUL).terminar(ventana, pelea.id());
            return null;
        });
        capturar(out, "ko-ultima");
    }

    private void capturar(Path out, String nombre) throws Exception {
        for (var mode : List.of(Theme.Mode.DARK, Theme.Mode.LIGHT)) {
            for (int[] t : new int[][] {{1280, 800}, {1100, 700}}) {
                var png = out.resolve(nombre + "-" + t[0] + (mode == Theme.Mode.LIGHT ? "-claro" : "-oscuro") + ".png");
                FxTest.onFx(() -> {
                    if (Theme.mode() != mode) {
                        Theme.toggle();
                    }
                    var scene = escena(irAResultado(), t[0], t[1]);
                    scene.snapshot(null); // el primer dibujo de una escena nueva sale a medias
                    var foto = scene.snapshot(null);
                    var buf = new BufferedImage(t[0], t[1], BufferedImage.TYPE_INT_ARGB);
                    for (int y = 0; y < t[1]; y++) {
                        for (int x = 0; x < t[0]; x++) {
                            buf.setRGB(x, y, foto.getPixelReader().getArgb(x, y));
                        }
                    }
                    ImageIO.write(buf, "png", png.toFile());
                    return null;
                });
            }
        }
    }
}
