package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.ResultadoPapelRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaFinal;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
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
 * DSK-080: pelea en vivo o captura de papel por combate, y el avance de la llave (spec 011 §D, ADR 0007).
 * Datos inventados.
 */
class CombateServiceTest {

    private static final String EVENTO = "ev-combates";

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

    private CombateService.LlaveVista llave() {
        return combates.llave(EVENTO, division);
    }

    private CombateService.Vista vista(int ronda, int posicion) {
        return llave().combates().stream()
                .filter(v -> v.combate().id().equals(new Avance.IdCombate(ronda, posicion)))
                .findFirst().orElseThrow();
    }

    /** Id del inscrito que ocupa el lugar {@code lugar} del sorteo. */
    private Long lugarId(int lugar) {
        return torneo.llave(EVENTO, division).orElseThrow().lugares().stream()
                .filter(l -> l.lugar() == lugar).findFirst().orElseThrow().inscritoId();
    }

    private String nombre(long inscritoId) {
        return torneo.inscritos(EVENTO).stream().filter(i -> i.id() == inscritoId).findFirst()
                .orElseThrow().nombre();
    }

    private void capturarWp(int ronda, int posicion, Ganador ganador, int roja, int azul) {
        combates.capturarPapel(EVENTO, vista(ronda, posicion).id(), ganador, Metodo.WP, null,
                new Votos(roja, azul), null, null);
    }

    /** Pelea en vivo llevada a su cierre por KO (la central la cierra como en la operación real). */
    private void cerrarConKo(String peleaId, Esquina ganadora) {
        cerrar(peleaId, new TerminationService.Input(MotivoTerminacion.KO, null, ganadora, 2, "1:42", null));
    }

    /** Pelea cerrada sin ganador (sin decisión u otro motivo): la llave no tiene ganador que avance. */
    private void cerrarSinGanador(String peleaId, MotivoTerminacion motivo, String textoOtro) {
        cerrar(peleaId, new TerminationService.Input(motivo, textoOtro, null, 2, "1:42", null));
    }

    private void cerrar(String peleaId, TerminationService.Input entrada) {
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
        }, () -> 9L).terminate(peleaId, entrada, TerminationService.CONFIRM_WORD);
        resultados.close(peleaId);
    }

    @Test
    void pelearEnVivoCreaLaPeleaConLosNombresYLaConfiguracionDelEvento() {
        var pelea = combates.pelearEnVivo(EVENTO, vista(1, 1).id());

        assertEquals(nombre(lugarId(1)), pelea.esquinaRoja());
        assertEquals(nombre(lugarId(2)), pelea.esquinaAzul());
        assertEquals(4, pelea.rounds());
        assertEquals(5, pelea.jueces());
        assertEquals(pelea.id(), vista(1, 1).peleaId());
        var l = torneo.llave(EVENTO, division).orElseThrow();
        assertTrue(l.bloqueada(), "la primera pelea bloquea el sorteo");
        assertEquals(TorneoService.MOTIVO_PRIMER_COMBATE, l.motivoBloqueo());
    }

    @Test
    void unCombateNoSePeleaDosVecesNiAntesDeEstarListo() {
        var uno = vista(1, 1).id();
        combates.pelearEnVivo(EVENTO, uno);
        assertThrows(IllegalStateException.class, () -> combates.pelearEnVivo(EVENTO, uno));
        assertThrows(IllegalStateException.class, () -> combates.pelearEnVivo(EVENTO, vista(2, 1).id()));
    }

    @Test
    void alCerrarseLaPeleaSuResultadoAlimentaLaLlaveYElGanadorAvanza() {
        var pelea = combates.pelearEnVivo(EVENTO, vista(1, 1).id());
        cerrarConKo(pelea.id(), Esquina.AZUL);

        var c = vista(1, 1);
        assertEquals(Avance.Estado.DECIDIDO, c.combate().estado());
        assertEquals(Optional.of(lugarId(2)), c.combate().ganador());
        assertFalse(c.papel());
        assertEquals(Ganador.AZUL, c.combate().resultado().ganador());
        assertEquals(Metodo.KO, c.combate().resultado().metodo());
        assertEquals(lugarId(2), vista(2, 1).combate().roja(), "el ganador ocupa su lugar de la ronda siguiente");
        var enVivo = assertThrows(IllegalStateException.class,
                () -> combates.anular(EVENTO, c.id(), "error de captura"));
        assertTrue(enVivo.getMessage().contains("en vivo"), enVivo.getMessage());
    }

    /**
     * Una pelea en vivo cerrada sin ganador (SIN_DECISION u OTRO) no rompe la llave: el combate queda listo y se
     * captura en papel.
     */
    @Test
    void unaPeleaCerradaSinGanadorNoRompeLaLlaveYElCombateSeCapturaEnPapel() {
        var sinDecision = combates.pelearEnVivo(EVENTO, vista(1, 1).id());
        cerrarSinGanador(sinDecision.id(), MotivoTerminacion.SIN_DECISION, null);

        var uno = vista(1, 1);
        assertEquals(Avance.Estado.LISTO, uno.combate().estado());
        assertEquals(sinDecision.id(), uno.peleaId());
        assertFalse(uno.papel());
        assertNull(uno.combate().resultado());

        var otro = combates.pelearEnVivo(EVENTO, vista(1, 2).id());
        cerrarSinGanador(otro.id(), MotivoTerminacion.OTRO, "Corte de luz en la sede");
        assertEquals(Avance.Estado.LISTO, vista(1, 2).combate().estado());
        assertEquals(otro.id(), vista(1, 2).peleaId());

        combates.capturarPapel(EVENTO, vista(1, 1).id(), Ganador.AZUL, Metodo.WP, null, new Votos(3, 2), null, null);
        combates.capturarPapel(EVENTO, vista(1, 2).id(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), null, null);
        assertTrue(vista(1, 1).papel());
        assertEquals(lugarId(2), vista(2, 1).combate().roja(), "el ganador en papel avanza");
        assertEquals(lugarId(3), vista(2, 1).combate().azul(), "el ganador en papel avanza");
    }

    /**
     * Pelea en vivo terminada por tarjetas con la suma empatada (40-37, 37-40 y tres 38-38): el empate pide el
     * desempate, y el ganador de la central avanza igual que en una pelea sin empate.
     */
    @Test
    void unaPeleaEmpatadaPorTarjetasSeDesempataYElGanadorDelDesempateAvanza() {
        var pelea = combates.pelearEnVivo(EVENTO, vista(1, 1).id());
        empatarPorTarjetas(pelea.id());

        resultados.pedirDesempate(pelea.id());
        for (int juez = 1; juez <= 3; juez++) {
            resultados.capturarDesempate(pelea.id(), juez, Esquina.ROJA);
        }
        for (int juez = 4; juez <= 5; juez++) {
            resultados.capturarDesempate(pelea.id(), juez, Esquina.AZUL);
        }
        resultados.close(pelea.id());

        var c = vista(1, 1);
        assertEquals(Avance.Estado.DECIDIDO, c.combate().estado(), "el empate se resolvió con el desempate");
        assertEquals(Optional.of(lugarId(1)), c.combate().ganador());
        assertEquals(Ganador.ROJA, c.combate().resultado().ganador());
        assertEquals(Metodo.WP, c.combate().resultado().metodo());
        assertEquals(lugarId(1), vista(2, 1).combate().roja(), "el ganador del desempate ocupa su lugar");
    }

    /** Cuatro rounds (la función de la prueba): 40-37, 37-40 y tres 38-38, todas las tarjetas finales enviadas. */
    private void empatarPorTarjetas(String peleaId) {
        new PeleaRepository(db).updateEstado(peleaId, EstadoPelea.TERMINADA);
        var rounds = new RoundRepository(db);
        for (int round = 1; round <= 4; round++) {
            rounds.save(new Round(peleaId, round, EstadoRound.CERRADO, 1L, 2L, false));
        }
        int[][][] cartas = {
            {{10, 9}, {10, 9}, {10, 9}, {10, 10}},
            {{9, 10}, {9, 10}, {9, 10}, {10, 10}},
            {{10, 9}, {9, 10}, {10, 9}, {9, 10}},
            {{10, 9}, {9, 10}, {10, 9}, {9, 10}},
            {{10, 9}, {9, 10}, {10, 9}, {9, 10}}
        };
        var tarjetas = new TarjetaRoundRepository(db);
        var finales = new TarjetaFinalRepository(db);
        for (int juez = 1; juez <= 5; juez++) {
            for (int round = 1; round <= 4; round++) {
                int[] carta = cartas[juez - 1][round - 1];
                tarjetas.save(new TarjetaRound(peleaId, juez, round, carta[0], carta[1], EstadoTarjeta.ENVIADA,
                        OrigenTarjeta.JUEZ, 2L));
            }
            finales.save(new TarjetaFinal(peleaId, juez, "ab".repeat(32), 1L), "firma");
        }
    }

    /**
     * Pelea cerrada por decisión técnica con la suma empatada y mayoría 3-2 a la roja: no pide desempate (hay
     * terminación), así que el combate no tiene ganador que avance y queda listo para papel, sin romper la llave.
     */
    @Test
    void unaDecisionTecnicaConSumaEmpatadaNoRompeLaLlaveYQuedaListaParaPapel() {
        var pelea = combates.pelearEnVivo(EVENTO, vista(1, 1).id());
        cerrarDecisionTecnicaEmpatada(pelea.id());

        var uno = vista(1, 1);
        assertEquals(Avance.Estado.LISTO, uno.combate().estado());
        assertEquals(pelea.id(), uno.peleaId());
        assertNull(uno.combate().resultado());
        assertFalse(uno.papel());
    }

    /**
     * Como {@link #cerrar}, con la decisión técnica y las tarjetas del round 1: tres 10-9, un 9-10 y un 8-10 (47-47),
     * repetidas en el round 2 para que el empate también sea de los dos rounds.
     */
    private void cerrarDecisionTecnicaEmpatada(String peleaId) {
        new PeleaRepository(db).updateEstado(peleaId, EstadoPelea.EN_CURSO);
        var rounds = new RoundRepository(db);
        rounds.save(new Round(peleaId, 1, EstadoRound.CERRADO, 1L, 2L, false));
        rounds.save(new Round(peleaId, 2, EstadoRound.ABIERTO, 3L, null, false));
        int[][] cartas = {{10, 9}, {10, 9}, {10, 9}, {9, 10}, {8, 10}};
        var tarjetas = new TarjetaRoundRepository(db);
        for (int juez = 1; juez <= 5; juez++) {
            for (int round = 1; round <= 2; round++) {
                tarjetas.save(new TarjetaRound(peleaId, juez, round, cartas[juez - 1][0], cartas[juez - 1][1],
                        EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 2L));
            }
        }
        new TerminationService(db, (f, m) -> {
        }, () -> 9L).terminate(peleaId,
                new TerminationService.Input(MotivoTerminacion.DECISION_TECNICA, null, null, 2, "1:42", null),
                TerminationService.CONFIRM_WORD);
        resultados.close(peleaId);
    }

    @Test
    void capturarPapelGuardaLaVotacionComoSeEscribioYLaMarcaComoPapel() {
        long id = combates.capturarPapel(EVENTO, vista(1, 1).id(), Ganador.ROJA, Metodo.WP, null,
                new Votos(3, 2), "[{\"juez\":1,\"rojo\":10,\"azul\":9}]", null);

        var guardado = new ResultadoPapelRepository(db).find(id).orElseThrow();
        assertEquals("ROJA", guardado.ganador());
        assertEquals("WP", guardado.metodo());
        assertEquals("3:2", guardado.votos());
        assertEquals("[{\"juez\":1,\"rojo\":10,\"azul\":9}]", guardado.totalesJson());
        assertFalse(guardado.anulado());
        var c = vista(1, 1);
        assertTrue(c.papel());
        assertEquals(Origen.PAPEL, c.combate().resultado().origen());
        assertEquals(Optional.of(lugarId(1)), c.combate().ganador());
        assertEquals(lugarId(1), vista(2, 1).combate().roja());
        assertTrue(funciones().stream().anyMatch(t -> t.equals("RESULTADO_PAPEL")), funciones().toString());
    }

    @Test
    void capturarPapelRechazaLoQueCoreNoAcepta() {
        long id = vista(1, 1).id();
        // WP sin votación, DWO con ganador, RSC sin round, WP con un empate: core no los acepta.
        assertThrows(IllegalArgumentException.class,
                () -> combates.capturarPapel(EVENTO, id, Ganador.ROJA, Metodo.WP, null, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> combates.capturarPapel(EVENTO, id, Ganador.ROJA, Metodo.DWO, null, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> combates.capturarPapel(EVENTO, id, Ganador.ROJA, Metodo.RSC, null, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> combates.capturarPapel(EVENTO, id, Ganador.ROJA, Metodo.WP, null, new Votos(2, 2), null, null));
        assertFalse(vista(1, 1).papel());
        assertTrue(new ResultadoPapelRepository(db).byCombate(id).isEmpty());
    }

    @Test
    void dwoHaceQueElRivalGanePorWoEnLaRondaSiguienteYLaBitacoraLoDice() {
        capturarWp(1, 2, Ganador.ROJA, 3, 2); // gana el lugar 3 y pasa a la final como Azul
        combates.capturarPapel(EVENTO, vista(1, 1).id(), Ganador.NINGUNO, Metodo.DWO, null, null, null, null);

        var siguiente = vista(2, 1);
        assertEquals(Avance.Estado.WO, siguiente.combate().estado());
        assertEquals(Optional.of(lugarId(3)), siguiente.combate().ganador());
        assertEquals(Metodo.WO, siguiente.combate().resultado().metodo());
        assertTrue(funciones().contains("AVANCE_WO"), funciones().toString());
    }

    @Test
    void anularRehaceElAvanceYSeRechazaSiElGanadorYaPeleo() {
        capturarWp(1, 1, Ganador.ROJA, 3, 2);
        capturarWp(1, 2, Ganador.AZUL, 5, 0);
        capturarWp(2, 1, Ganador.ROJA, 3, 0);
        long primera = vista(1, 1).id();
        long final2 = vista(2, 1).id();

        // El ganador de (1,1) ya peleó en (2,1): no se anula hasta que ese resultado se anule.
        assertThrows(IllegalStateException.class, () -> combates.anular(EVENTO, primera, "error de captura"));
        assertThrows(IllegalArgumentException.class, () -> combates.anular(EVENTO, final2, " "));

        combates.anular(EVENTO, final2, "error de captura");
        combates.anular(EVENTO, primera, "error de captura");

        var c = vista(1, 1);
        assertFalse(c.papel());
        assertEquals(Avance.Estado.LISTO, c.combate().estado());
        var siguiente = vista(2, 1);
        assertEquals(Avance.Estado.PENDIENTE, siguiente.combate().estado());
        assertNull(siguiente.combate().roja());
        var historia = new ResultadoPapelRepository(db).byCombate(primera);
        assertEquals(1, historia.size(), "anular no borra");
        assertTrue(historia.get(0).anulado());
        assertEquals("error de captura", historia.get(0).motivoAnulacion());
        // Con el resultado anterior anulado, se puede capturar otro.
        capturarWp(1, 1, Ganador.AZUL, 3, 2);
        assertEquals(Optional.of(lugarId(2)), vista(1, 1).combate().ganador());
    }

    @Test
    void losCombatesEnVivoYDePapelConvivenEnLaMismaDivision() {
        capturarWp(1, 1, Ganador.ROJA, 3, 2);
        var pelea = combates.pelearEnVivo(EVENTO, vista(1, 2).id());

        assertTrue(vista(1, 1).papel());
        assertEquals(pelea.id(), vista(1, 2).peleaId());
        assertFalse(vista(1, 2).papel());
        assertEquals(2, llave().combates().stream().filter(v -> v.combate().id().ronda() == 1).count());
    }

    private List<String> funciones() {
        return new FuncionRepository(db).bitacora(EVENTO);
    }
}
