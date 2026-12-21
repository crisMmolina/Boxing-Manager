package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.ResultadoPapelRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-087: un DWO en la primera ronda no rompe la vista de sesiones. {@link SesionService#leer} arma los resultados
 * solo con los guardados (como {@link CombateService#llave}), nunca con el WO que {@code Avance} sintetiza. Datos
 * inventados.
 */
class SesionServiceDwoTest {

    private static final String EVENTO = "ev-dwo-sesiones";

    /** Cuatro inscritos en una división: llave de 4, dos combates en la primera ronda y la final. */
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private CombateService combates;
    private SesionService sesiones;
    private long division;

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 4, 5));
        torneo = new TorneoService(db, () -> 9L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        division = torneo.divisiones(EVENTO).get(0).id();
        torneo.sortear(EVENTO, division);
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
        sesiones = new SesionService(db, torneo, combates);
    }

    @AfterEach
    void close() {
        db.close();
    }

    /** Un DWO en (1,1) con papel WP en (1,2): el ganador del (1,2) pasa a la final por WO. */
    @Test
    void dwoEnPrimeraRondaYPapelEnOtroCombateNoRompenLaVistaDeSesiones() {
        combates.capturarPapel(EVENTO, vista(1, 1).id(), Ganador.NINGUNO, Metodo.DWO, null, null, null, null);
        combates.capturarPapel(EVENTO, vista(1, 2).id(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), null, null);

        var todas = assertDoesNotThrow(() -> sesiones.sesiones(EVENTO));

        assertFalse(todas.isEmpty(), "la vista de sesiones devuelve sus sesiones");
        var siguiente = vista(2, 1);
        assertEquals(Avance.Estado.WO, siguiente.combate().estado());
        assertEquals(Optional.of(lugarId(3)), siguiente.combate().ganador());
        assertEquals(Metodo.WO, siguiente.combate().resultado().metodo());
        assertEquals(Origen.SISTEMA, siguiente.combate().resultado().origen());
    }

    /** Capturar papel en otro combate del mismo evento después del DWO sigue funcionando, desde sesiones. */
    @Test
    void capturarPapelEnOtroCombateDespuesDelDwoSigueFuncionando() {
        assertDoesNotThrow(() -> sesiones.capturarPapel(EVENTO, vista(1, 1).id(), Ganador.NINGUNO, Metodo.DWO,
                null, null));

        assertDoesNotThrow(() -> sesiones.capturarPapel(EVENTO, vista(1, 2).id(), Ganador.AZUL, Metodo.WP, null,
                new Votos(3, 2)));

        assertTrue(vista(1, 2).papel());
        assertEquals(Optional.of(lugarId(4)), vista(2, 1).combate().ganador(), "gana el azul del (1,2)");
        assertEquals(Avance.Estado.WO, vista(2, 1).combate().estado());
    }

    /** El WO del avance no se guarda como resultado de papel y releer la sesión no lo cambia. */
    @Test
    void elWoDelAvanceNoSeGuardaNiCambiaAlRelerLaSesion() {
        combates.capturarPapel(EVENTO, vista(1, 1).id(), Ganador.NINGUNO, Metodo.DWO, null, null, null, null);
        combates.capturarPapel(EVENTO, vista(1, 2).id(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), null, null);
        long finalId = vista(2, 1).id();

        assertDoesNotThrow(() -> sesiones.sesiones(EVENTO));
        assertDoesNotThrow(() -> sesiones.sesiones(EVENTO));

        assertTrue(new ResultadoPapelRepository(db).byCombate(finalId).isEmpty(),
                "el WO que calcula core no se guarda como papel");
        assertFalse(vista(2, 1).papel());
        assertEquals(Avance.Estado.WO, vista(2, 1).combate().estado());
        assertEquals(Optional.of(lugarId(3)), vista(2, 1).combate().ganador());
    }

    // ------------------------------------------------------------------ auxiliares

    private CombateService.Vista vista(int ronda, int posicion) {
        return combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().id().equals(new Avance.IdCombate(ronda, posicion)))
                .findFirst().orElseThrow();
    }

    /** Id del inscrito que ocupa el lugar {@code lugar} del sorteo. */
    private Long lugarId(int lugar) {
        return torneo.llave(EVENTO, division).orElseThrow().lugares().stream()
                .filter(l -> l.lugar() == lugar).findFirst().orElseThrow().inscritoId();
    }
}
