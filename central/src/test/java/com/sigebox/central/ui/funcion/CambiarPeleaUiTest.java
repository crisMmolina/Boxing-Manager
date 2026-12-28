package com.sigebox.central.ui.funcion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.PeleasDelEvento.PeleaDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.setup.SetupScreen;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.ModalTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.FilaConcentrado;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-132 (spec 014 §C): «Cambiar pelea» en Jueces y En vivo mientras no se abra el primer round, siempre con
 * confirmación. Datos inventados.
 */
class CambiarPeleaUiTest {

    private static final String EVENTO = "ev-cambiar-ui";

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Ezra Ficticio Cinco", "Club Norte", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 17", "60"));

    @TempDir
    Path dir;

    private Database db;
    private FightService fights;
    private JudgeHub hub;
    private RoundService rounds;
    private ResultService resultados;
    private FuncionFlow flow;
    private final List<Scene> escenas = new ArrayList<>();
    private final List<String> errores = new ArrayList<>();
    private int aJueces;

    /** Respuestas fijas: escoge la última de la lista de {@code rama} y confirma o no. */
    private static final class Dialogos implements ElegirPelea.Dialogos {
        private final String rama;
        private final boolean confirma;
        private List<PeleaDelEvento> lista = List.of();
        private Optional<String> divisionQueSeDeja = Optional.of("sin preguntar");
        private int preguntas;

        Dialogos(String rama, boolean confirma) {
            this.rama = rama;
            this.confirma = confirma;
        }

        @Override
        public Optional<PeleaDelEvento> elegir(List<PeleaDelEvento> peleas) {
            lista = peleas;
            return peleas.stream().filter(p -> p.division().rama().equalsIgnoreCase(rama)).reduce((a, b) -> b);
        }

        @Override
        public boolean confirmarCambioDeDivision(String anterior, String nueva) {
            throw new AssertionError("al cambiar la pelea se pregunta una sola vez");
        }

        @Override
        public boolean confirmarCambioDePelea(PeleaDelEvento nueva, Optional<String> division) {
            preguntas++;
            divisionQueSeDeja = division;
            return confirma;
        }
    }

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrir() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        var torneo = new TorneoService(db, () -> 7L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        torneo.divisiones(EVENTO).forEach(d -> torneo.sortear(EVENTO, d.id()));
        var tokens = new SeatTokens();
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 20));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), () -> 100_000L);
        fights.puerta(hub);
        resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        var combates = new CombateService(db, torneo, fights, resultados);
        rounds = new RoundService(db, new RoundService.Broadcaster() {
            @Override
            public void roundOpened(String fightId, int round) {
            }

            @Override
            public void roundClosed(String fightId, int round, boolean forced) {
            }
        }, () -> 5_000L);
        var funciones = new FuncionService(db, fights);
        flow = new FuncionFlow(funciones, new FuncionQuery(db));
        flow.conTorneo(new PeleasDelEvento(db, torneo, combates, new SesionService(db, torneo, combates), funciones),
                combates);
    }

    @AfterEach
    void cerrar() throws Exception {
        FxTest.onFx(() -> {
            escenas.forEach(s -> s.setRoot(new StackPane()));
            return null;
        });
        hub.close();
        db.close();
    }

    private ElegirPelea.Cambio cambio(ElegirPelea.Dialogos dialogos) {
        var eleccion = new ElegirPelea(flow, Runnable::run, Runnable::run, dialogos);
        return new ElegirPelea.Cambio(flow::puedeCambiar, (actual, aviso) -> eleccion.cambiar(actual, aviso, () -> aJueces++));
    }

    private Parent montar(Node pantalla) {
        var raiz = new StackPane(pantalla);
        escenas.add(new Scene(raiz, 1000, 800));
        raiz.applyCss();
        raiz.layout();
        return raiz;
    }

    private Parent jueces(ElegirPelea.Cambio cambio) throws Exception {
        return FxTest.onFx(() -> {
            return montar(pantallaJueces(cambio));
        });
    }

    private Node pantallaJueces(ElegirPelea.Cambio cambio) {
        var setup = new SetupScreen(fights, hub, 8765, () -> { }, Runnable::run);
        setup.alCambiarPelea(cambio);
        var screens = new Screens<Node>();
        setup.register(screens, "jueces", "Jueces");
        return screens.show("jueces");
    }

    private Parent enVivo(ElegirPelea.Cambio cambio) throws Exception {
        return FxTest.onFx(() -> {
            return montar(pantallaEnVivo(cambio));
        });
    }

    private Node pantallaEnVivo(ElegirPelea.Cambio cambio) {
        var screens = new Screens<Node>();
        Consumer<Consumer<String>> nada = aviso -> { };
        var terminar = new TerminarEnVivo(TerminationService.forHub(db, hub), resultados, (o, p) -> Optional.empty(),
                id -> { });
        RoundsScreen.register(screens, rounds, null, () -> fights.active().map(p -> p.id()).orElse(null), () -> { },
                terminar, null, id -> Optional.empty(), new RoundsScreen.Proxima(flow::siguientePelea, nada, nada, cambio));
        return screens.show(RoundsScreen.ID);
    }

    private static Optional<Button> boton(Parent raiz) {
        return Optional.ofNullable((Button) raiz.lookup("#cambiar-pelea"));
    }

    private static List<String> textos(Node n) {
        var out = new ArrayList<String>();
        if (n instanceof Labeled l && l.getText() != null) {
            out.add(l.getText());
        }
        if (n instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(h -> out.addAll(textos(h)));
        }
        return out;
    }

    @Test
    void juecesYEnVivoOfrecenCambiarHastaQueSeAbreElRound() throws Exception {
        var pelea = flow.start();
        var cambio = cambio(new Dialogos("Femenil", true));
        for (var raiz : List.of(jueces(cambio), enVivo(cambio))) {
            assertEquals("Cambiar pelea", boton(raiz).orElseThrow().getText());
        }

        rounds.openRound(pelea.id(), 1);

        assertTrue(boton(jueces(cambio)).isEmpty(), "con un round abierto, Jueces ya no lo ofrece");
        assertTrue(boton(enVivo(cambio)).isEmpty(), "ni En vivo");
    }

    /** A 1100 px, la ventana mínima, ni los nombres ni los dos botones quedan cortados con «...». */
    @Test
    void enLaVentanaMinimaElEncabezadoDeJuecesNoSeCorta() throws Exception {
        flow.start();
        var cortados = FxTest.onFx(() -> {
            Theme.loadFonts();
            var pantalla = pantallaJueces(cambio(new Dialogos("Femenil", true)));
            var pagina = new ScrollPane(pantalla); // como en la app: el alto no aprieta la página
            pagina.setFitToWidth(true);
            var raiz = new StackPane(pagina);
            var escena = new Scene(raiz, 780, 700); // el ancho útil de la ventana de 1100 sin la barra lateral
            escenas.add(escena);
            Theme.apply(escena);
            raiz.applyCss();
            raiz.layout();
            var out = new ArrayList<String>();
            for (var n : pantalla.lookup(".page-header").lookupAll(".text")) {
                if (n instanceof javafx.scene.text.Text t && t.getText().endsWith("...")) {
                    out.add(t.getText());
                }
            }
            return out;
        });
        assertEquals(List.of(), cortados);
    }

    @Test
    void unaPeleaDeCarteleraNoOfreceCambiar() throws Exception {
        fights.create("Roja a Mano", "Azul a Mano", 3, 3); // no es de un combate del torneo
        var cambio = cambio(new Dialogos("Femenil", true));

        assertTrue(boton(jueces(cambio)).isEmpty());
        assertTrue(boton(enVivo(cambio)).isEmpty());
    }

    @Test
    void cancelarLaConfirmacionNoCambiaNada() throws Exception {
        var pelea = flow.start();
        var dialogos = new Dialogos("Femenil", false);
        var raiz = jueces(cambio(dialogos));

        FxTest.onFx(() -> {
            boton(raiz).orElseThrow().fire();
            return null;
        });

        assertEquals(1, dialogos.preguntas);
        assertEquals(pelea.id(), fights.active().orElseThrow().id());
        assertEquals(0, aJueces);
    }

    @Test
    void confirmarCambiaLaPeleaYLlevaAJueces() throws Exception {
        var pelea = flow.start();
        var dialogos = new Dialogos("Varonil", true);
        var raiz = enVivo(cambio(dialogos));
        boolean eraVaronil = dialogos.elegir(flow.porPelear()).isEmpty();
        assertFalse(eraVaronil, "la primera del evento es de Femenil");

        FxTest.onFx(() -> {
            boton(raiz).orElseThrow().fire();
            return null;
        });

        var nueva = fights.active().orElseThrow();
        assertEquals("EZRA FICTICIO CINCO FITO FICTICIO SEIS", List.of(nueva.esquinaRoja(), nueva.esquinaAzul()).stream()
                .sorted().reduce((a, b) -> a + " " + b).orElseThrow());
        assertTrue(dialogos.divisionQueSeDeja.orElseThrow().contains("Femenil"), "avisa que sus jueces se vuelven a unir");
        assertFalse(dialogos.lista.stream().anyMatch(p -> pelea.id().equals(p.peleaId())), "la que se deja no se ofrece");
        assertEquals(1, aJueces);
    }

    @Test
    void siSeAbrioElRoundMientrasSeEscogiaLoDice() throws Exception {
        var pelea = flow.start();
        var eleccion = new ElegirPelea(flow, Runnable::run, Runnable::run, new Dialogos("Femenil", true));
        rounds.openRound(pelea.id(), 1);

        eleccion.cambiar(pelea.id(), errores::add, () -> aJueces++);

        assertEquals(1, errores.size());
        assertTrue(errores.get(0).contains("ya empezó"), errores.toString());
        assertEquals(pelea.id(), fights.active().orElseThrow().id());
        assertEquals(0, aJueces);
    }

    @Test
    void laConfirmacionDiceQuePasaConLosJueces() throws Exception {
        flow.start();
        var nueva = flow.porPelear().get(0);
        FxTest.onFx(() -> {
            var misma = String.join(" ", textos(ElegirPelea.avisoDeCambio(nueva, Optional.empty())));
            assertTrue(misma.contains(nueva.roja().nombre() + " vs " + nueva.azul().nombre()), misma);
            assertTrue(misma.contains("vuelve a estar por pelear"), misma);
            assertTrue(misma.contains("pasan solos"), misma);
            var otra = String.join(" ", textos(ElegirPelea.avisoDeCambio(nueva, Optional.of("Femenil · Sub 15 · 54 kg"))));
            assertTrue(otra.contains("«Femenil · Sub 15 · 54 kg» vuelven a Unirse"), otra);
            return null;
        });
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeCambiarPelea() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        flow.start();
        var otra = flow.porPelear().get(0);
        var cambio = cambio(new Dialogos("Femenil", true));
        for (var modo : Theme.Mode.values()) {
            tema(modo);
            for (var tamano : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
                var sufijo = "-" + tamano[0] + "x" + tamano[1] + (modo == Theme.Mode.LIGHT ? "-claro" : "-oscuro") + ".png";
                foto(out.resolve("jueces-cambiar" + sufijo), tamano, "jueces", () -> pantallaJueces(cambio));
                foto(out.resolve("en-vivo-cambiar" + sufijo), tamano, RoundsScreen.ID, () -> pantallaEnVivo(cambio));
                dialogo(out.resolve("confirmar-misma" + sufijo), tamano, otra, Optional.empty());
                dialogo(out.resolve("confirmar-otra" + sufijo), tamano, otra, Optional.of("Varonil · Sub 17 · 60 kg"));
            }
        }
        tema(Theme.Mode.LIGHT);
    }

    private static void tema(Theme.Mode modo) throws Exception {
        FxTest.onFx(() -> {
            if (Theme.mode() != modo) {
                Theme.toggle();
            }
            return null;
        });
    }

    /** La pantalla con su barra lateral, en una escena del tamaño dado y con el tema actual. */
    private static void foto(Path archivo, int[] tamano, String paso, Supplier<Node> pantalla) throws Exception {
        var img = FxTest.onFx(() -> {
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, id -> { });
            Nav.apply(bar, paso);
            bar.showProgress("Copa inventada", 0, 4);
            root.setLeft(bar);
            var node = pantalla.get();
            node.getStyleClass().add("screen");
            var page = new VBox(node);
            page.getStyleClass().add("content");
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            root.setCenter(scroll);
            var scene = new Scene(root, tamano[0], tamano[1]);
            Theme.apply(scene);
            for (int i = 0; i < 2; i++) { // En vivo se acomoda según su ancho en la segunda pasada
                root.applyCss();
                root.layout();
            }
            var foto = scene.snapshot(null);
            scene.setRoot(new StackPane());
            return foto;
        });
        guardarPng(img, archivo);
    }

    private static void dialogo(Path archivo, int[] tamano, PeleaDelEvento nueva, Optional<String> division)
            throws Exception {
        var ventana = ventana(tamano[0], tamano[1]);
        try {
            ModalTest.abrirYActuar(() -> ElegirPelea.DIALOGS.confirmarCambioDePelea(nueva, division),
                    () -> guardarPng(ventana.getScene().snapshot(null), archivo));
        } finally {
            FxTest.onFx(() -> {
                ventana.close();
                return null;
            });
        }
    }

    private static Stage ventana(double ancho, double alto) throws Exception {
        return FxTest.onFx(() -> {
            for (var w : List.copyOf(Window.getWindows())) {
                if (w instanceof Stage s && s.isShowing()) {
                    s.close();
                }
            }
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            raiz.setCenter(new Label("Pantalla de fondo"));
            var escena = new Scene(raiz, ancho, alto);
            Theme.apply(escena);
            var st = new Stage();
            st.setScene(escena);
            st.show();
            return st;
        });
    }

    private static void guardarPng(WritableImage img, Path archivo) {
        var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < buf.getHeight(); y++) {
            for (int x = 0; x < buf.getWidth(); x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        try {
            ImageIO.write(buf, "png", archivo.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
