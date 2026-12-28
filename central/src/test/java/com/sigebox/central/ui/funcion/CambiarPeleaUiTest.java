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
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.setup.SetupScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.model.MotivoTerminacion;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
        var combates = new CombateService(db, torneo, fights, new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        }));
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
            var setup = new SetupScreen(fights, hub, 8765, () -> { }, Runnable::run);
            setup.alCambiarPelea(cambio);
            var screens = new Screens<Node>();
            setup.register(screens, "jueces", "Jueces");
            return montar(screens.show("jueces"));
        });
    }

    private Parent enVivo(ElegirPelea.Cambio cambio) throws Exception {
        return FxTest.onFx(() -> {
            var screens = new Screens<Node>();
            Consumer<Consumer<String>> nada = aviso -> { };
            RoundsScreen.register(screens, rounds, null, () -> fights.active().map(p -> p.id()).orElse(null), () -> { },
                    null, null, id -> Optional.empty(), new RoundsScreen.Proxima(flow::siguientePelea, nada, nada, cambio));
            return montar(screens.show(RoundsScreen.ID));
        });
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
}
