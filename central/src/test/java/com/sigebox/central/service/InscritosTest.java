package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.TorneoService.EstadoFila;
import com.sigebox.central.service.TorneoService.Fila;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.FilaConcentrado;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-129: agregar, quitar y editar peleadores en el concentrado y en la llave (spec 014 §B). Datos inventados. */
class InscritosTest {

    private static final String EVENTO = "ev-inscritos";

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
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        torneo = new TorneoService(db, () -> 7L);
        torneo.revisar(EVENTO, FILAS);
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

    private void llaveBloqueada() {
        torneo.confirmar(EVENTO);
        division = torneo.divisiones(EVENTO).get(0).id();
        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);
    }

    private CombateService.Vista vista(int ronda, int posicion) {
        return combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().id().equals(new IdCombate(ronda, posicion))).findFirst().orElseThrow();
    }

    private Pelea pelea(String id) {
        return new PeleaRepository(db).find(id).orElseThrow();
    }

    private String nombre(long inscrito) {
        return torneo.inscritos(EVENTO).stream().filter(i -> i.id() == inscrito).findFirst().orElseThrow().nombre();
    }

    private void cerrarConKo(String peleaId, Esquina ganadora) {
        new PeleaRepository(db).updateEstado(peleaId, EstadoPelea.EN_CURSO);
        new RoundRepository(db).save(new Round(peleaId, 1, EstadoRound.ABIERTO, 1L, null, false));
        new TerminationService(db, (f, m) -> {
        }, () -> 9L).terminate(peleaId, new TerminationService.Input(MotivoTerminacion.KO, null, ganadora, 1, "1:42",
                null), TerminationService.CONFIRM_WORD);
        resultados.close(peleaId);
    }

    /** Los renglones de la bitácora del evento, «TIPO · detalle». */
    private List<String> bitacora() {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT type, detail FROM funcion_log ORDER BY id");
                    var rs = ps.executeQuery()) {
                var out = new ArrayList<String>();
                while (rs.next()) {
                    out.add(rs.getString(1) + " · " + rs.getString(2));
                }
                return out;
            }
        });
    }

    private String ultimoDeLaBitacora() {
        var todo = bitacora();
        return todo.get(todo.size() - 1);
    }

    // ------------------------------------------------------------ concentrado

    @Test
    void enElConcentradoSeAgregaYSeQuitaUnaFila() {
        var nueva = torneo.agregarFila(EVENTO, "Elena Ficticia Cinco", "Club Centro", "Femenil", "sub 15", "54 kg");

        assertEquals(List.of(2, 3, 4, 5, 6), torneo.filas(EVENTO).stream().map(Fila::fila).toList());
        assertEquals(6, nueva.fila(), "sigue al último número");
        assertEquals("ELENA FICTICIA CINCO", nueva.nombre());
        assertEquals(EstadoFila.OK, nueva.estado());
        assertEquals("CONCENTRADO_FILA_CORREGIDA · fila 6 agregada", ultimoDeLaBitacora());

        torneo.quitarFila(EVENTO, 3);

        assertEquals(List.of(2, 4, 5, 6), torneo.filas(EVENTO).stream().map(Fila::fila).toList(),
                "las demás conservan su número");
        assertEquals("CONCENTRADO_FILA_DESCARTADA · fila 3 quitada", ultimoDeLaBitacora());
        torneo.confirmar(EVENTO);
        assertEquals(List.of("ANA FICTICIA UNO", "CARLA FICTICIA TRES", "DORA FICTICIA CUATRO", "ELENA FICTICIA CINCO"),
                torneo.inscritos(EVENTO).stream().map(TorneoService.Inscrito::nombre).toList());
        assertTrue(bitacora().stream().noneMatch(r -> r.contains("FICTICIA")), "la bitácora no lleva nombres");
    }

    @Test
    void agregarYQuitarVuelvenARevisarSinTocarLasDescartadas() {
        torneo.descartar(EVENTO, 5);
        torneo.agregarFila(EVENTO, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54");

        assertFalse(fila(2).observaciones().isEmpty(), "la fila 2 se repite con la nueva");
        assertEquals(EstadoFila.DESCARTADA, fila(5).estado());

        torneo.quitarFila(EVENTO, 6);

        assertTrue(fila(2).observaciones().isEmpty(), "sin la repetida ya no hay aviso");
        assertEquals(EstadoFila.DESCARTADA, fila(5).estado());
    }

    @Test
    void sinConcentradoLaPrimeraFilaEsLaUnoYSePuedeQuitarLaUltima() {
        List.of(2, 3, 4, 5).forEach(f -> torneo.quitarFila(EVENTO, f));
        assertEquals(List.of(), torneo.filas(EVENTO));

        assertEquals(1, torneo.agregarFila(EVENTO, "Elena Ficticia", "", "Femenil", "SUB 15", "54").fila());
        assertThrows(IllegalArgumentException.class, () -> torneo.quitarFila(EVENTO, 9));
        assertThrows(IllegalArgumentException.class,
                () -> torneo.agregarFila(EVENTO, "  ", "Club", "Femenil", "SUB 15", "54"));
        assertEquals(1, torneo.filas(EVENTO).size());
    }

    @Test
    void conUnaLlaveBloqueadaElConcentradoNoSeAgregaNiSeQuita() {
        llaveBloqueada();

        assertThrows(IllegalStateException.class,
                () -> torneo.agregarFila(EVENTO, "Elena Ficticia", "", "Femenil", "SUB 15", "54"));
        assertThrows(IllegalStateException.class, () -> torneo.quitarFila(EVENTO, 2));
        assertEquals(4, torneo.filas(EVENTO).size());
    }

    private Fila fila(int numero) {
        return torneo.filas(EVENTO).stream().filter(f -> f.fila() == numero).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------ nombre corregido y pelea

    @Test
    void elNombreCorregidoLlegaALaPeleaSinEmpezar() {
        llaveBloqueada();
        var combate = vista(1, 1);
        var antes = combates.pelearEnVivo(EVENTO, combate.id());

        torneo.editarInscrito(EVENTO, combate.combate().azul(), "Corregida Ficticia Azul", "Club Nuevo");
        assertEquals(antes.esquinaRoja(), pelea(antes.id()).esquinaRoja(), "la otra esquina no cambia");
        assertEquals("CORREGIDA FICTICIA AZUL", pelea(antes.id()).esquinaAzul());

        torneo.editarInscrito(EVENTO, combate.combate().roja(), "Corregida Ficticia Roja", "Club Nuevo");
        assertEquals("CORREGIDA FICTICIA ROJA", pelea(antes.id()).esquinaRoja());
        assertEquals("CORREGIDA FICTICIA AZUL", pelea(antes.id()).esquinaAzul());
        assertEquals(antes.rounds(), pelea(antes.id()).rounds());
        assertEquals("INSCRITO_EDITADO · inscrito " + combate.combate().roja() + " · pelea " + antes.id(),
                ultimoDeLaBitacora());
        assertTrue(bitacora().stream().noneMatch(r -> r.contains("FICTICIA")), "la bitácora no lleva nombres");
    }

    @Test
    void conElMismoNombreEnLasDosEsquinasSoloCambiaLaDelInscrito() {
        llaveBloqueada();
        var combate = vista(1, 2);
        torneo.editarInscrito(EVENTO, combate.combate().roja(), "Igual Ficticia", "Club Norte");
        torneo.editarInscrito(EVENTO, combate.combate().azul(), "Igual Ficticia", "Club Sur");
        var pelea = combates.pelearEnVivo(EVENTO, combate.id());

        torneo.editarInscrito(EVENTO, combate.combate().azul(), "Distinta Ficticia", "Club Sur");

        assertEquals("IGUAL FICTICIA", pelea(pelea.id()).esquinaRoja());
        assertEquals("DISTINTA FICTICIA", pelea(pelea.id()).esquinaAzul());
    }

    @Test
    void conUnRoundAbiertoLaPeleaConservaElNombre() {
        llaveBloqueada();
        var combate = vista(1, 1);
        var pelea = combates.pelearEnVivo(EVENTO, combate.id());
        new RoundRepository(db).save(new Round(pelea.id(), 1, EstadoRound.ABIERTO, 1L, null, false));

        torneo.editarInscrito(EVENTO, combate.combate().roja(), "Corregida Ficticia", "Club Nuevo");

        assertEquals(pelea.esquinaRoja(), pelea(pelea.id()).esquinaRoja());
        assertEquals("CORREGIDA FICTICIA", nombre(combate.combate().roja()), "en la llave sí se corrige");
    }

    @Test
    void unaPeleaCerradaConservaSuNombre() {
        llaveBloqueada();
        long ganadora = vista(1, 1).combate().azul();
        var primera = combates.pelearEnVivo(EVENTO, vista(1, 1).id());
        cerrarConKo(primera.id(), Esquina.AZUL);
        var otra = combates.pelearEnVivo(EVENTO, vista(1, 2).id());
        cerrarConKo(otra.id(), Esquina.ROJA);
        // Quien ganó en la esquina azul pasa a la final por la roja: su pelea creada toma el nombre; la cerrada no.
        var laFinal = combates.pelearEnVivo(EVENTO, vista(2, 1).id());
        assertEquals(primera.esquinaAzul(), laFinal.esquinaRoja());

        torneo.editarInscrito(EVENTO, ganadora, "Corregida Ficticia", "Club Nuevo");

        assertEquals(primera.esquinaRoja(), pelea(primera.id()).esquinaRoja());
        assertEquals(primera.esquinaAzul(), pelea(primera.id()).esquinaAzul(), "la pelea cerrada no cambia");
        assertEquals("CORREGIDA FICTICIA", pelea(laFinal.id()).esquinaRoja());
        assertEquals(laFinal.esquinaAzul(), pelea(laFinal.id()).esquinaAzul());
    }

    @Test
    void unNombreQueLaPeleaNoAdmiteSeRechazaYNadaCambia() {
        llaveBloqueada();
        var combate = vista(1, 1);
        var pelea = combates.pelearEnVivo(EVENTO, combate.id());
        long id = combate.combate().roja();
        var largo = "F".repeat(FightService.MAX_NAME + 1);

        assertThrows(IllegalArgumentException.class, () -> torneo.editarInscrito(EVENTO, id, largo, "Club"));

        assertEquals(pelea.esquinaRoja(), nombre(id));
        assertEquals(pelea.esquinaRoja(), pelea(pelea.id()).esquinaRoja());
    }

    // ------------------------------------------------------------ editar con división

    @Test
    void editarTambienCambiaDeDivisionOTodoONada() {
        torneo.confirmar(EVENTO);
        division = torneo.divisiones(EVENTO).get(0).id();
        long destino = torneo.crearDivision(EVENTO, "Femenil", "SUB 17", "57");
        var ana = torneo.inscritos(EVENTO).get(0);

        torneo.editarInscrito(EVENTO, ana.id(), "Ana Corregida", "Club Nuevo", destino);

        var despues = torneo.inscritos(EVENTO).stream().filter(i -> i.id() == ana.id()).findFirst().orElseThrow();
        assertEquals("ANA CORREGIDA", despues.nombre());
        assertEquals(destino, despues.divisionId());

        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);
        assertThrows(IllegalStateException.class,
                () -> torneo.editarInscrito(EVENTO, ana.id(), "Otra Vez", "Club Nuevo", division));
        assertEquals("ANA CORREGIDA", nombre(ana.id()), "si no se puede mover, el nombre tampoco cambia");
    }
}
