package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-085: mover lugares o desbloquear la llave también mira los combates peleados en vivo, no solo el papel
 * (spec 011 §C). Datos inventados.
 */
class TorneoMoverEnVivoTest {

    private static final String EVENTO = "ev-mover-en-vivo";

    /** Cuatro inscritos: llave de 4; el combate (1, 1) es lugar 1 contra lugar 2 y el (1, 2) lugar 3 contra 4. */
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private ResultService resultados;
    private CombateService combates;
    private long division;

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 4, 5));
        torneo = new TorneoService(db, () -> 7L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        division = torneo.divisiones(EVENTO).get(0).id();
        torneo.sortear(EVENTO, division);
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
    }

    @AfterEach
    void close() {
        db.close();
    }

    private long combate(int ronda, int posicion) {
        return combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().id().equals(new Avance.IdCombate(ronda, posicion)))
                .findFirst().orElseThrow().id();
    }

    private Long lugarId(int lugar) {
        return torneo.llave(EVENTO, division).orElseThrow().lugares().stream()
                .filter(l -> l.lugar() == lugar).findFirst().orElseThrow().inscritoId();
    }

    /** La pelea en vivo llevada a su cierre por KO, como en la operación real. */
    private void cerrarConKo(String peleaId, Esquina ganadora) {
        new PeleaRepository(db).updateEstado(peleaId, EstadoPelea.EN_CURSO);
        var rounds = new RoundRepository(db);
        rounds.save(new Round(peleaId, 1, EstadoRound.CERRADO, 1L, 2L, false));
        rounds.save(new Round(peleaId, 2, EstadoRound.ABIERTO, 3L, null, false));
        var tarjetas = new TarjetaRoundRepository(db);
        for (int juez = 1; juez <= 5; juez++) {
            for (int round = 1; round <= 2; round++) {
                tarjetas.save(new TarjetaRound(peleaId, juez, round, 10, 9, EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 2L));
            }
        }
        new TerminationService(db, (f, m) -> {
        }, () -> 9L).terminate(peleaId,
                new TerminationService.Input(MotivoTerminacion.KO, null, ganadora, 2, "1:42", null),
                TerminationService.CONFIRM_WORD);
        resultados.close(peleaId);
    }

    @Test
    void moverUnLugarDeUnCombateEnVivoCerradoSeRechazaAunqueNoHayaPapel() {
        var pelea = combates.pelearEnVivo(EVENTO, combate(1, 1));
        cerrarConKo(pelea.id(), Esquina.AZUL);

        var ganador = assertThrows(IllegalStateException.class,
                () -> torneo.mover(EVENTO, division, 2, 3, "error de captura"));
        assertEquals("el lugar 2 ya peleó un combate con resultado", ganador.getMessage());
        var perdedor = assertThrows(IllegalStateException.class,
                () -> torneo.mover(EVENTO, division, 4, 1, "error de captura"));
        assertEquals("el lugar 1 ya peleó un combate con resultado", perdedor.getMessage());

        long tres = lugarId(3);
        long cuatro = lugarId(4);
        torneo.mover(EVENTO, division, 3, 4, "los lugares 3 y 4 no han peleado");
        assertEquals(cuatro, lugarId(3));
        assertEquals(tres, lugarId(4));
    }

    @Test
    void desbloquearSeRechazaConUnResultadoEnVivo() {
        var pelea = combates.pelearEnVivo(EVENTO, combate(1, 1));
        cerrarConKo(pelea.id(), Esquina.ROJA);

        var e = assertThrows(IllegalStateException.class,
                () -> torneo.desbloquear(EVENTO, division, "volver a sortear"));
        assertTrue(e.getMessage().contains("con resultado"), e.getMessage());
        assertTrue(torneo.llave(EVENTO, division).orElseThrow().bloqueada());
    }

    @Test
    void desbloquearSeRechazaConUnResultadoDePapel() {
        torneo.bloquear(EVENTO, division);
        combates.capturarPapel(EVENTO, combate(1, 2), Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), null, null);

        var e = assertThrows(IllegalStateException.class,
                () -> torneo.desbloquear(EVENTO, division, "volver a sortear"));
        assertTrue(e.getMessage().contains("con resultado"), e.getMessage());
        assertTrue(torneo.llave(EVENTO, division).orElseThrow().bloqueada());
    }

    @Test
    void unaPeleaEnVivoAbiertaNoEsResultadoPeroBloqueaMoverYDesbloquear() {
        combates.pelearEnVivo(EVENTO, combate(1, 1));

        var mover = assertThrows(IllegalStateException.class,
                () -> torneo.mover(EVENTO, division, 1, 3, "error de captura"));
        assertFalse(mover.getMessage().contains("con resultado"), mover.getMessage());
        assertTrue(mover.getMessage().contains("lugar 1"), mover.getMessage());
        var desbloquear = assertThrows(IllegalStateException.class,
                () -> torneo.desbloquear(EVENTO, division, "volver a sortear"));
        assertFalse(desbloquear.getMessage().contains("con resultado"), desbloquear.getMessage());
        assertTrue(desbloquear.getMessage().contains("pelea"), desbloquear.getMessage());
        assertTrue(torneo.llave(EVENTO, division).orElseThrow().bloqueada());
    }

    @Test
    void sinPeleasCreadasDesbloquearSePermite() {
        torneo.bloquear(EVENTO, division);
        combates.llave(EVENTO, division);

        assertDoesNotThrow(() -> torneo.desbloquear(EVENTO, division, "sorteo con un error"));
        assertFalse(torneo.llave(EVENTO, division).orElseThrow().bloqueada());
    }
}
