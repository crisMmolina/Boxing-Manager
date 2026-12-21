package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.SesionService.PeleaSesion;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-082: las sesiones del evento (spec 011 §E): la propuesta de {@code core} se guarda, los combates nuevos
 * entran solos y los cambios a mano quedan fijados y en la bitácora. Datos inventados.
 */
class SesionServiceTest {

    private static final String EVENTO = "ev-sesiones";

    /** Dos divisiones de cuatro: dos combates cada una en la primera ronda y su final. */
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Elio Ficticio Cinco", "Club Norte", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(8, "Gael Ficticio Siete", "Club Este", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(9, "Hugo Ficticio Ocho", "Club Oeste", "Varonil", "SUB 15", "60"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private CombateService combates;
    private SesionService sesiones;
    private long femenil;
    private long varonil;

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        torneo = new TorneoService(db, () -> 11L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        for (var d : torneo.divisiones(EVENTO)) {
            if ("femenil".equalsIgnoreCase(d.rama())) {
                femenil = d.id();
            } else {
                varonil = d.id();
            }
            torneo.sortear(EVENTO, d.id());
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
        sesiones = new SesionService(db, torneo, combates);
    }

    @AfterEach
    void close() {
        db.close();
    }

    // ------------------------------------------------------------------ propuesta

    @Test
    void dosDivisionesDeCuatroDanUnaSesionUnoDeCuatroCombatesConSuNumero() {
        var todas = sesiones.sesiones(EVENTO);
        var uno = todas.get(0);
        assertEquals(1, uno.numero());
        assertEquals(4, uno.peleas().size());
        assertEquals(List.of(1, 2, 3, 4), uno.peleas().stream().map(PeleaSesion::numero).toList());
        assertEquals(List.of(1, 2, 3, 4), uno.peleas().stream().map(PeleaSesion::orden).toList());
        // Por rama: Femenil antes que Varonil.
        assertEquals(List.of(femenil, femenil, varonil, varonil),
                uno.peleas().stream().map(p -> p.division().id()).toList());
        assertTrue(uno.peleas().stream().allMatch(p -> p.roja() != null && p.azul() != null));
        assertTrue(uno.peleas().stream().noneMatch(PeleaSesion::fijado));
        // Las finales esperan a sus dos esquinas: la sesión 2 existe, sin peleas.
        assertEquals(2, todas.size());
        assertTrue(todas.get(1).peleas().isEmpty());
        assertEquals(2, todas.get(1).esperan());

        // La propuesta queda guardada en cada combate.
        var guardados = new CombateRepository(db).bySesion(EVENTO, 1);
        assertEquals(4, guardados.size());
        assertEquals(List.of(1, 2, 3, 4), guardados.stream().map(CombateRepository.CombateRow::numero).toList());
        assertEquals(uno.peleas().stream().map(PeleaSesion::combateId).toList(),
                guardados.stream().map(CombateRepository.CombateRow::id).toList());
    }

    @Test
    void moverElTresAlLugarUnoLoDejaFijadoYEnLaBitacora() {
        var antes = sesiones.sesiones(EVENTO).get(0).peleas();
        long tercero = antes.get(2).combateId();

        sesiones.mover(EVENTO, tercero, 1);

        var despues = sesiones.sesiones(EVENTO).get(0).peleas();
        assertEquals(List.of(tercero, antes.get(0).combateId(), antes.get(1).combateId(), antes.get(3).combateId()),
                despues.stream().map(PeleaSesion::combateId).toList());
        assertEquals(List.of(1, 2, 3, 4), despues.stream().map(PeleaSesion::numero).toList(),
                "los números se recorren");
        assertTrue(despues.get(0).fijado(), "el que se movió queda fijado a mano");
        assertFalse(despues.get(1).fijado());
        var fila = new CombateRepository(db).find(tercero).orElseThrow();
        assertTrue(fila.fijadoAMano());
        assertEquals(1, fila.orden());
        assertEquals(List.of("combate " + tercero + " · sesión 1 · lugar 3 → lugar 1"), detalles("SESION_ORDEN"));
    }

    @Test
    void subirYBajarDosVecesConservaLosFijadosSinChocar() {
        var antes = ids(1);
        sesiones.mover(EVENTO, antes.get(3), 1);
        sesiones.mover(EVENTO, antes.get(2), 1);
        assertEquals(List.of(antes.get(2), antes.get(3), antes.get(0), antes.get(1)), ids(1));
        sesiones.mover(EVENTO, antes.get(0), 4);
        assertEquals(List.of(antes.get(2), antes.get(3), antes.get(1), antes.get(0)), ids(1));
        assertEquals(3, detalles("SESION_ORDEN").size());
    }

    @Test
    void moverAOtraSesionLoFijaYQuedaEnLaBitacora() {
        var antes = ids(1);
        long movido = antes.get(1);

        sesiones.cambiarSesion(EVENTO, movido, 2);

        assertEquals(List.of(antes.get(0), antes.get(2), antes.get(3)), ids(1));
        var dos = sesiones.sesiones(EVENTO).get(1);
        assertEquals(List.of(movido), dos.peleas().stream().map(PeleaSesion::combateId).toList());
        assertTrue(dos.peleas().get(0).fijado());
        assertEquals(4, dos.peleas().get(0).numero(), "el número corre en todo el evento");
        assertEquals(List.of("combate " + movido + " · sesión 1 → sesión 2"), detalles("SESION_MOVIDA"));
    }

    @Test
    void losCombatesNuevosEntranASuSesionSinTocarLosFijados() {
        var antes = ids(1);
        // A mano: el último de la sesión 1 pasa al primer lugar y uno de Varonil se va a la sesión 2.
        sesiones.mover(EVENTO, antes.get(3), 1);
        sesiones.cambiarSesion(EVENTO, antes.get(2), 2);
        assertEquals(List.of(antes.get(3), antes.get(0), antes.get(1)), ids(1));

        // Femenil resuelve su primera ronda desde papel: su final se vuelve pelea y entra sola a la sesión 2.
        sesiones.capturarPapel(EVENTO, antes.get(0), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        sesiones.capturarPapel(EVENTO, antes.get(1), Ganador.AZUL, Metodo.RSC, 2, null);

        var todas = sesiones.sesiones(EVENTO);
        assertEquals(List.of(antes.get(3), antes.get(0), antes.get(1)), ids(1), "la sesión 1 sigue como la dejó la mesa");
        var dos = todas.get(1).peleas();
        assertEquals(2, dos.size());
        assertEquals(antes.get(2), dos.get(0).combateId(), "el fijado conserva su lugar");
        assertTrue(dos.get(0).fijado());
        var final_ = dos.get(1);
        assertEquals(femenil, final_.division().id());
        assertEquals(2, final_.ronda());
        assertFalse(final_.fijado());
        assertEquals(Avance.Estado.LISTO, final_.estado());
        assertEquals(List.of(4, 5), dos.stream().map(PeleaSesion::numero).toList());
        assertEquals(1, todas.get(1).esperan(), "la final de Varonil sigue esperando");
        var fila = new CombateRepository(db).find(final_.combateId()).orElseThrow();
        assertEquals(2, fila.sesion());
        assertEquals(5, fila.numero());
    }

    // ------------------------------------------------------------------ bloqueos

    @Test
    void unCombateConResultadoNoSeMueveNiCambiaDeSesion() {
        var antes = ids(1);
        sesiones.capturarPapel(EVENTO, antes.get(0), Ganador.ROJA, Metodo.WO, null, null);

        var e1 = assertThrows(IllegalStateException.class, () -> sesiones.mover(EVENTO, antes.get(0), 3));
        assertEquals("Ese combate ya tiene resultado.", e1.getMessage());
        var e2 = assertThrows(IllegalStateException.class, () -> sesiones.cambiarSesion(EVENTO, antes.get(0), 2));
        assertEquals("Ese combate ya tiene resultado.", e2.getMessage());
        assertEquals(antes, ids(1));
        assertTrue(detalles("SESION_ORDEN").isEmpty());
        assertTrue(detalles("SESION_MOVIDA").isEmpty());
        var uno = sesiones.sesiones(EVENTO).get(0);
        assertTrue(uno.peleas().get(0).papel());
        assertEquals(1, uno.conResultado());
    }

    @Test
    void unCombateEnVivoNoSeMueveYNoMuestraResultado() {
        var antes = ids(1);
        sesiones.pelearEnVivo(EVENTO, antes.get(1));
        assertTrue(sesiones.hayPeleaEnVivo());

        var e = assertThrows(IllegalStateException.class, () -> sesiones.mover(EVENTO, antes.get(1), 1));
        assertEquals("Ese combate se está peleando.", e.getMessage());
        var pelea = sesiones.sesiones(EVENTO).get(0).peleas().get(1);
        assertTrue(pelea.enVivo());
        assertTrue(pelea.bloqueada());
        assertEquals(null, pelea.resultado());
    }

    @Test
    void elNumeroDeUnCombatePeleadoNoCambiaCuandoEntraOtraDivisionAntes() {
        var antes = ids(1);
        sesiones.capturarPapel(EVENTO, antes.get(0), Ganador.AZUL, Metodo.KO, 1, null);
        assertEquals(1, sesiones.sesiones(EVENTO).get(0).peleas().get(0).numero());

        // Una división nueva que va antes por categoría (Sub 13 < Sub 15) se sortea después.
        long nueva = torneo.crearDivision(EVENTO, "Femenil", "SUB 13", "46");
        torneo.agregarInscrito(EVENTO, nueva, "Iris Ficticia Nueve", "Club Norte");
        torneo.agregarInscrito(EVENTO, nueva, "Julia Ficticia Diez", "Club Sur");
        torneo.sortear(EVENTO, nueva);

        var uno = sesiones.sesiones(EVENTO).get(0).peleas();
        assertEquals(5, uno.size());
        var peleado = uno.stream().filter(p -> p.combateId() == antes.get(0)).findFirst().orElseThrow();
        assertEquals(1, peleado.numero(), "el número de un combate peleado no se recorre");
        assertEquals(1, peleado.orden());
        assertTrue(uno.stream().anyMatch(p -> p.division().id() == nueva));
    }

    @Test
    void unCombateQueNoEsDelEventoSeRechaza() {
        sesiones.sesiones(EVENTO);
        assertThrows(IllegalArgumentException.class, () -> sesiones.mover(EVENTO, 9999, 1));
        assertThrows(IllegalArgumentException.class, () -> sesiones.mover(EVENTO, ids(1).get(0), 9));
    }

    // ------------------------------------------------------------------ auxiliares

    private List<Long> ids(int sesion) {
        return sesiones.sesiones(EVENTO).get(sesion - 1).peleas().stream().map(PeleaSesion::combateId).toList();
    }

    private List<String> detalles(String tipo) {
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
}
