package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.TorneoQuery.VistaDivision;
import com.sigebox.core.model.MotivoTerminacion;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-098: «Pelear en vivo» en la Llave crea la pelea por el mismo camino que Sesiones
 * ({@link CombateService#pelearEnVivo}) y lleva a Jueces (spec 012 §B). Si ya hay una pelea en vivo, la Llave se
 * queda donde está con el aviso y no cambia nada.
 */
class LlaveEnVivoTest {

    private static final String EVENTO = "ev-llave-en-vivo";

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private CombateService combates;
    private long division;
    private final List<Scene> scenes = new ArrayList<>();
    /** Las pantallas a las que la Llave pidió ir. */
    private final List<String> destinos = new ArrayList<>();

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
        division = torneo.crearDivision(EVENTO, "femenil", "SUB 15", "54");
        for (int i = 1; i <= 4; i++) {
            torneo.agregarInscrito(EVENTO, division, "Inscrita Ficticia " + i, "Club Ficticio");
        }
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
        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scenes.forEach(s -> s.setRoot(new StackPane()));
            Theme.setReducedMotion(null);
            return null;
        });
        db.close();
    }

    @Test
    void peleaEnVivoDesdeLaLlaveCreaLaPeleaYCambiaLaPantallaAJueces() throws Exception {
        var primero = combates.llave(EVENTO, division).combates().get(0);
        assertNull(primero.peleaId(), "antes de pelear no tiene pelea");
        var root = open();
        FxTest.onFx(() -> {
            pelear(root, 0);
            return null;
        });
        assertEquals(List.of("jueces"), destinos, "lleva a Jueces, como Sesiones");
        var despues = combates.llave(EVENTO, division).combates().get(0);
        assertNotNull(despues.peleaId(), "el combate quedó con su pelea en vivo");
    }

    @Test
    void conUnaPeleaEnVivoLaLlaveSeQuedaConElAvisoYNadaCambia() throws Exception {
        var primero = combates.llave(EVENTO, division).combates().get(0);
        combates.pelearEnVivo(EVENTO, primero.id());
        var root = open();
        int peleasAntes = peleas();
        int bitacoraAntes = bitacora();
        FxTest.onFx(() -> {
            pelear(root, 0);
            assertTrue(textos(root).stream().anyMatch(t -> t.toLowerCase().contains("pelea")),
                    "falta el aviso en la Llave: " + textos(root));
            return null;
        });
        assertEquals(List.of(), destinos, "se queda en la Llave");
        assertEquals(peleasAntes, peleas(), "no se creó otra pelea");
        assertEquals(bitacoraAntes, bitacora(), "la bitácora no cambió");
        var segundo = combates.llave(EVENTO, division).combates().get(1);
        assertNull(segundo.peleaId(), "el otro combate sigue sin pelea");
    }

    // ------------------------------------------------------------------ auxiliares

    /** Pulsa el {@code indice}-ésimo «Pelear en vivo» de la pantalla. */
    private static void pelear(Node root, int indice) {
        var botones = ConcentradoScreenTest.all(root).stream()
                .filter(n -> n instanceof Button b && "Pelear en vivo".equals(b.getText()) && b.isVisible())
                .map(Button.class::cast).toList();
        assertTrue(botones.size() > indice, "falta el botón «Pelear en vivo» " + indice);
        botones.get(indice).fire();
    }

    private int peleas() {
        return contar("SELECT COUNT(*) FROM fight");
    }

    private int bitacora() {
        return contar("SELECT COUNT(*) FROM funcion_log WHERE funcion_id = '" + EVENTO + "'");
    }

    private int contar(String sql) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement(sql); var rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        });
    }

    private VistaDivision vista() {
        return query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division).findFirst().orElseThrow();
    }

    /** Arma la Llave con las acciones reales del servicio; {@code destinos} guarda adónde pidió ir. */
    private Parent open() throws Exception {
        return FxTest.onFx(() -> {
            var acciones = new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.empty(), Optional::empty);
            var root = new StackPane(new LlaveScreen(query, db, vista(), destinos::add,
                    new DivisionesScreenTest.Dialogos(), d -> Optional.empty(), acciones).build());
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
