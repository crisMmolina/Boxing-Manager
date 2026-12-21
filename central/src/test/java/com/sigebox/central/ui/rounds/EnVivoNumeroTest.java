package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.App;
import com.sigebox.central.db.Database;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.theme.FxTest;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-104: el número «PELEA N» de Sesiones llega al encabezado de En vivo por {@link App#enVivo}. */
class EnVivoNumeroTest {

    @TempDir
    Path dir;

    private final AtomicLong now = new AtomicLong(100_000);
    private Database db;
    private FightService fights;
    private JudgeHub hub;
    private RoundService rounds;
    private TerminarEnVivo terminar;
    private String fight;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        var tokens = new SeatTokens();
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 1));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        fight = fights.create("Marco Reyes", "Luis Vega", 3, 1).id();
        rounds = RoundService.forHub(db, hub);
        terminar = new TerminarEnVivo(TerminationService.forHub(db, hub), ResultService.forHub(db, hub),
                (owner, punto) -> Optional.empty(), closed -> { });
    }

    @AfterEach
    void tearDown() {
        hub.close();
        db.close();
    }

    @Test
    void laAppDiceElNumeroDeLaPeleaEnElEncabezadoDeEnVivo() throws Exception {
        var textos = FxTest.onFx(() -> {
            var screens = new Screens<Node>();
            App.enVivo(screens, db, hub, rounds, () -> fight, () -> { }, terminar, id -> Optional.of(3));
            return textosDe(screens.show(RoundsScreen.ID));
        });
        // El eyebrow lo pasa PageHeader a mayúsculas: se compara sin distinguirlas.
        assertTrue(textos.stream().anyMatch(t -> t.equalsIgnoreCase("En vivo · Pelea 3")), textos.toString());
        assertTrue(textos.stream().anyMatch(t -> t.equalsIgnoreCase("Pelea en curso")), "el título es «Pelea en curso»");
    }

    @Test
    void sinNumeroElEncabezadoDiceEnVivoYNoInventaUno() throws Exception {
        var textos = FxTest.onFx(() -> {
            var screens = new Screens<Node>();
            App.enVivo(screens, db, hub, rounds, () -> fight, () -> { }, terminar);
            return textosDe(screens.show(RoundsScreen.ID));
        });
        assertTrue(textos.stream().anyMatch(t -> t.equalsIgnoreCase("En vivo")), textos.toString());
        assertFalse(textos.stream().anyMatch(t -> t.equalsIgnoreCase("En vivo · Pelea 3")), textos.toString());
    }

    private static List<String> textosDe(Node raiz) {
        var out = new ArrayList<String>();
        recoger(raiz, out);
        return out;
    }

    private static void recoger(Node n, List<String> out) {
        if (n instanceof Labeled l && l.getText() != null) {
            out.add(l.getText());
        }
        if (n instanceof Parent p) {
            for (var hijo : p.getChildrenUnmodifiable()) {
                recoger(hijo, out);
            }
        }
    }
}
