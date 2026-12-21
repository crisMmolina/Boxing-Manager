package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-089: un solo camino para pelear en vivo; los jueces siguen su división (spec 012 §B, ADR 0008 §3, ADR 0002).
 * El hub es falso: solo anota a quién se avisaría. Datos inventados.
 */
class CombateEnVivoJuecesTest {

    private static final String EVENTO = "ev-jueces";

    /** División A (Femenil, 4 inscritas: dos combates y la final) y división B (Varonil, 2: un combate). */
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
    private TorneoService torneo;
    private ResultService resultados;
    private CombateService combates;
    private long divisionA;
    private long divisionB;
    private final List<String> nextFight = new ArrayList<>();
    private final List<String> divisionEnded = new ArrayList<>();

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 4, 5));
        torneo = new TorneoService(db, () -> 7L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        for (var d : torneo.divisiones(EVENTO)) {
            torneo.sortear(EVENTO, d.id());
            if (d.inscritos() == 4) {
                divisionA = d.id();
            } else {
                divisionB = d.id();
            }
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
        combates.alSiguiente((anterior, nueva) -> nextFight.add(anterior + "→" + nueva));
        combates.alTerminarDivision((anterior, division) -> divisionEnded.add(anterior + "|" + division));
    }

    @AfterEach
    void close() {
        db.close();
    }

    private long combate(long division, int ronda, int posicion) {
        return combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().id().equals(new Avance.IdCombate(ronda, posicion)))
                .findFirst().orElseThrow().id();
    }

    private String nombreDivision(long id) {
        return torneo.divisiones(EVENTO).stream().filter(d -> d.id() == id).findFirst().orElseThrow().nombre();
    }

    /** Tres jueces aprobados en la pelea (con su llave pública, como los deja el hub al aprobar). */
    private void aprobarTresJueces(String peleaId) {
        var lugares = new LugarJuezRepository(db);
        for (int n = 1; n <= 3; n++) {
            lugares.save(new LugarJuez(peleaId, n, "Juez " + n, "Tel " + n, "huella-" + n,
                    EstadoConexion.CONECTADO, "mesa", 1_000L + n));
            lugares.savePublicKey(peleaId, n, "llave-" + n);
        }
    }

    /** Cierra la pelea por KO como en la operación real. */
    private void cerrarConKo(String peleaId) {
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
                new TerminationService.Input(MotivoTerminacion.KO, null, Esquina.ROJA, 2, "1:42", null),
                TerminationService.CONFIRM_WORD);
        resultados.close(peleaId);
    }

    private List<String> tiposDeLugares(String peleaId) {
        return new LugarJuezRepository(db).byPelea(peleaId).stream()
                .map(l -> l.numero() + ":" + l.nombre() + ":" + l.huellaCredencial()).toList();
    }

    private List<String> bitacora(String tipo) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement(
                    "SELECT detail FROM funcion_log WHERE funcion_id = ? AND type = ? ORDER BY id")) {
                ps.setString(1, EVENTO);
                ps.setString(2, tipo);
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<String>();
                    while (rs.next()) {
                        out.add(rs.getString(1));
                    }
                    return out;
                }
            }
        });
    }

    @Test
    void mismaDivisionCopiaLosLugaresAprobadosYAvisaNextFight() {
        var primera = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        aprobarTresJueces(primera.id());
        cerrarConKo(primera.id());

        var segunda = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2));

        assertEquals(List.of("1:Juez 1:huella-1", "2:Juez 2:huella-2", "3:Juez 3:huella-3"),
                tiposDeLugares(segunda.id()), "los tres lugares aprobados pasan a la pelea nueva");
        assertEquals("llave-2", new LugarJuezRepository(db).publicKey(segunda.id(), 2).orElseThrow());
        assertEquals(List.of(primera.id() + "→" + segunda.id()), nextFight);
        assertEquals(List.of(), divisionEnded);
    }

    @Test
    void otraDivisionNoCopiaLugaresYAvisaDivisionEndedConElNombreDeLaAnterior() {
        var primera = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        aprobarTresJueces(primera.id());
        cerrarConKo(primera.id());

        var segunda = combates.pelearEnVivo(EVENTO, combate(divisionB, 1, 1));

        assertEquals(List.of(), tiposDeLugares(segunda.id()), "la pelea nueva pide códigos nuevos");
        assertEquals(List.of(), nextFight);
        assertEquals(List.of(primera.id() + "|" + nombreDivision(divisionA)), divisionEnded);
        assertTrue(nombreDivision(divisionA).length() > 0);
    }

    @Test
    void unCombateDePapelEntreDosEnVivoNoCuentaComoPeleaAnterior() {
        var primera = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        aprobarTresJueces(primera.id());
        cerrarConKo(primera.id());
        combates.capturarPapel(EVENTO, combate(divisionB, 1, 1), Ganador.ROJA, Metodo.WP, null,
                new com.sigebox.core.torneo.ResultadoCombate.Votos(3, 0), null, null);

        var segunda = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2));

        assertEquals(List.of(primera.id() + "→" + segunda.id()), nextFight, "la anterior en vivo sigue siendo la A");
        assertEquals(List.of(), divisionEnded, "el papel de B no terminó la división de los jueces");
        assertEquals(3, tiposDeLugares(segunda.id()).size());
    }

    @Test
    void laPrimeraPeleaEnVivoDelEventoNoAvisaANadie() {
        combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));

        assertEquals(List.of(), nextFight);
        assertEquals(List.of(), divisionEnded);
    }

    @Test
    void laBitacoraDiceMismaDivisionOCambioDeDivision() {
        var primera = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        cerrarConKo(primera.id());
        var segunda = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2));
        cerrarConKo(segunda.id());
        combates.pelearEnVivo(EVENTO, combate(divisionB, 1, 1));

        var detalles = bitacora("COMBATE_EN_VIVO");
        assertEquals(3, detalles.size());
        assertTrue(detalles.get(0).contains("primera pelea en vivo"), detalles.get(0));
        assertTrue(detalles.get(1).contains("misma división"), detalles.get(1));
        assertTrue(detalles.get(2).contains("cambio de división"), detalles.get(2));
        assertNotEquals(detalles.get(1), detalles.get(2));
    }
}
