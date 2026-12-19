package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.CombateRepository.CombateRow;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RecoveryService;
import com.sigebox.central.db.ResultadoPapelRepository;
import com.sigebox.central.db.ResultadoPapelRepository.ResultadoPapelRow;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Sorteo;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-078: sorteo con semilla, bloqueo, movimientos a mano y desbloqueo (spec 011 §C, ADR 0007). Datos inventados. */
class TorneoSorteoTest {

    private static final String EVENTO = "ev-sorteo";

    /** Cinco inscritos en una división (llave de 8: un combate y tres descansos) y dos en otra. */
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Eva Ficticia Cinco", "Club Centro", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(7, "Fabian Ficticio Seis", "Club Norte", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(8, "Gael Ficticio Siete", "Club Sur", "Varonil", "SUB 17", "60"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private final ArrayDeque<Long> semillas = new ArrayDeque<>();
    private long otra = 1_000L;

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        preparar(db);
        torneo = new TorneoService(db, () -> semillas.isEmpty() ? ++otra : semillas.poll());
    }

    @AfterEach
    void close() {
        db.close();
    }

    static void preparar(Database db) {
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        var t = new TorneoService(db);
        t.revisar(EVENTO, FILAS);
        t.confirmar(EVENTO);
    }

    static long cinco(TorneoService t) {
        return t.divisiones(EVENTO).stream().filter(d -> d.inscritos() == 5).findFirst().orElseThrow().id();
    }

    private long dos() {
        return torneo.divisiones(EVENTO).stream().filter(d -> d.inscritos() == 2).findFirst().orElseThrow().id();
    }

    /** Los ids de los inscritos activos de la división en su orden guardado (por id). */
    static List<Long> ids(TorneoService t, long divisionId) {
        return t.inscritos(EVENTO).stream().filter(i -> i.divisionId() == divisionId && !i.baja())
                .map(TorneoService.Inscrito::id).toList();
    }

    static List<Long> acomodo(TorneoService t, long divisionId) {
        var llave = t.llave(EVENTO, divisionId).orElseThrow();
        var out = new ArrayList<Long>();
        for (var l : llave.lugares()) {
            assertEquals(out.size() + 1, l.lugar());
            out.add(l.inscritoId());
        }
        return out;
    }

    private List<String> tipos() {
        return new FuncionRepository(db).bitacora(EVENTO);
    }

    private List<String> detalles(String tipo) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT detail FROM funcion_log WHERE funcion_id = ? AND type = ? ORDER BY id")) {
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

    private long conResultado(long divisionId, int ronda, int posicion) {
        long c = new CombateRepository(db).save(new CombateRow(0, divisionId, ronda, posicion, null, null, null, null, false));
        return new ResultadoPapelRepository(db).save(
                new ResultadoPapelRow(0, c, "ROJA", "WP", null, "3:0", null, null, 1, false, null, null));
    }

    // ---------------------------------------------------------------- criterio 1: sortear

    @Test
    void sortearDosVecesGuardaDosFilasConSemillasDistintas() {
        long d = cinco(torneo);
        semillas.addAll(List.of(11L, 22L));
        var primero = torneo.sortear(EVENTO, d);
        assertEquals(1, primero.numeroSorteo());
        assertEquals(11L, primero.semilla());
        var segundo = torneo.sortear(EVENTO, d);
        assertEquals(2, segundo.numeroSorteo());
        assertEquals(22L, segundo.semilla());
        assertEquals(8, segundo.tamano());
        assertFalse(segundo.bloqueada());

        var sorteos = torneo.sorteos(EVENTO, d);
        assertEquals(List.of(1, 2), sorteos.stream().map(TorneoService.SorteoHecho::numero).toList());
        assertEquals(List.of(11L, 22L), sorteos.stream().map(TorneoService.SorteoHecho::semilla).toList());
        assertEquals(segundo, torneo.llave(EVENTO, d).orElseThrow());
        assertEquals(List.copyOf(new java.util.TreeSet<>(ids(torneo, d))),
                acomodo(torneo, d).stream().sorted().toList());
        assertEquals(2, tipos().stream().filter("SORTEO"::equals).count());
        assertTrue(detalles("SORTEO").get(1).contains("sorteo 2"), detalles("SORTEO").toString());
        assertTrue(detalles("SORTEO").get(1).contains("semilla 22"), detalles("SORTEO").toString());
    }

    @Test
    void cadaSorteoUsaUnaSemillaNuevaAunqueLaFuenteRepita() {
        long d = cinco(torneo);
        semillas.addAll(List.of(11L, 11L, 33L));
        torneo.sortear(EVENTO, d);
        assertEquals(33L, torneo.sortear(EVENTO, d).semilla());
    }

    @Test
    void laFuenteDeSemillasPorOmisionDaSemillasDistintas() {
        var t = new TorneoService(db);
        long d = cinco(t);
        long s1 = t.sortear(EVENTO, d).semilla();
        long s2 = t.sortear(EVENTO, d).semilla();
        assertNotEquals(s1, s2);
    }

    @Test
    void unaDivisionSinInscritosNoSeSortea() {
        long vacia = torneo.crearDivision(EVENTO, "Mixto", "SUB 19", "70");
        assertThrows(IllegalStateException.class, () -> torneo.sortear(EVENTO, vacia));
        assertTrue(torneo.llave(EVENTO, vacia).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> torneo.sortear(EVENTO, 9_999L));
    }

    // ---------------------------------------------------------------- criterio 2: bloquear

    @Test
    void trasBloquearNoSeSorteaDeNuevo() {
        long d = cinco(torneo);
        assertThrows(IllegalStateException.class, () -> torneo.bloquear(EVENTO, d), "sin sorteo no se bloquea");
        semillas.add(5L);
        torneo.sortear(EVENTO, d);
        torneo.bloquear(EVENTO, d);
        var llave = torneo.llave(EVENTO, d).orElseThrow();
        assertTrue(llave.bloqueada());
        assertTrue(torneo.divisiones(EVENTO).stream().filter(x -> x.id() == d).findFirst().orElseThrow().bloqueada());
        assertThrows(IllegalStateException.class, () -> torneo.sortear(EVENTO, d));
        assertThrows(IllegalStateException.class, () -> torneo.bloquear(EVENTO, d));
        assertEquals(1, torneo.sorteos(EVENTO, d).size());
        assertEquals(List.of("SORTEO", "SORTEO_BLOQUEADO"),
                tipos().subList(tipos().size() - 2, tipos().size()));
    }

    @Test
    void crearLaPeleaDelPrimerCombateTambienBloquea() {
        long d = cinco(torneo);
        assertThrows(IllegalStateException.class, () -> torneo.bloquearPorPrimerCombate(EVENTO, d));
        torneo.sortear(EVENTO, d);
        assertTrue(torneo.bloquearPorPrimerCombate(EVENTO, d));
        var llave = torneo.llave(EVENTO, d).orElseThrow();
        assertTrue(llave.bloqueada());
        assertEquals(TorneoService.MOTIVO_PRIMER_COMBATE, llave.motivoBloqueo());
        assertFalse(torneo.bloquearPorPrimerCombate(EVENTO, d), "la segunda pelea ya no cambia nada");
        assertEquals(1, tipos().stream().filter("SORTEO_BLOQUEADO"::equals).count());
        assertThrows(IllegalStateException.class, () -> torneo.sortear(EVENTO, d));
    }

    // ---------------------------------------------------------------- criterio 3: mover

    @Test
    void moverIntercambiaDosLugaresConLaLlaveBloqueadaYMotivo() {
        long d = cinco(torneo);
        torneo.sortear(EVENTO, d);
        var antes = acomodo(torneo, d);
        assertThrows(IllegalStateException.class, () -> torneo.mover(EVENTO, d, 1, 2, "pedido de la mesa"),
                "sin bloquear se vuelve a sortear");
        torneo.bloquear(EVENTO, d);
        assertThrows(IllegalArgumentException.class, () -> torneo.mover(EVENTO, d, 1, 2, null));
        assertThrows(IllegalArgumentException.class, () -> torneo.mover(EVENTO, d, 1, 2, "   "));
        assertThrows(IllegalArgumentException.class, () -> torneo.mover(EVENTO, d, 2, 2, "pedido"));
        assertThrows(IllegalArgumentException.class, () -> torneo.mover(EVENTO, d, 0, 2, "pedido"));
        assertThrows(IllegalArgumentException.class, () -> torneo.mover(EVENTO, d, 1, 6, "pedido"));
        assertEquals(antes, acomodo(torneo, d));

        torneo.mover(EVENTO, d, 1, 4, "pedido de la mesa");
        var despues = new ArrayList<>(antes);
        despues.set(0, antes.get(3));
        despues.set(3, antes.get(0));
        assertEquals(despues, acomodo(torneo, d));
        assertEquals("LUGAR_MOVIDO", tipos().get(tipos().size() - 1));
        var det = detalles("LUGAR_MOVIDO").get(0);
        assertTrue(det.contains("división " + d) && det.contains("lugar 1") && det.contains("lugar 4")
                && det.contains("pedido de la mesa"), det);
    }

    @Test
    void moverSeRechazaSiUnCombateAfectadoTieneResultado() {
        long d = cinco(torneo);
        torneo.sortear(EVENTO, d);
        torneo.bloquear(EVENTO, d);
        var antes = acomodo(torneo, d);
        // N = 5, llave de 8: (1, 2) · (3, —) · (4, —) · (5, —). El combate 1 de la ronda 1 ya tiene resultado.
        long r1 = conResultado(d, 1, 1);
        assertThrows(IllegalStateException.class, () -> torneo.mover(EVENTO, d, 1, 4, "pedido"));
        assertThrows(IllegalStateException.class, () -> torneo.mover(EVENTO, d, 5, 2, "pedido"));
        assertEquals(antes, acomodo(torneo, d));
        torneo.mover(EVENTO, d, 3, 4, "pedido");
        // Ronda 2, combate 2: los lugares 4 y 5 ya pelearon.
        conResultado(d, 2, 2);
        assertThrows(IllegalStateException.class, () -> torneo.mover(EVENTO, d, 3, 5, "pedido"));
        // Un resultado anulado ya no cuenta.
        new ResultadoPapelRepository(db).anular(r1, "capturado mal", 2);
        torneo.mover(EVENTO, d, 1, 2, "pedido");
        assertEquals(2, tipos().stream().filter("LUGAR_MOVIDO"::equals).count());
    }

    // ---------------------------------------------------------------- criterio 4: desbloquear

    @Test
    void desbloquearSoloSinResultadosYConMotivo() {
        long d = cinco(torneo);
        torneo.sortear(EVENTO, d);
        assertThrows(IllegalStateException.class, () -> torneo.desbloquear(EVENTO, d, "error"), "no está bloqueada");
        torneo.bloquear(EVENTO, d);
        assertThrows(IllegalArgumentException.class, () -> torneo.desbloquear(EVENTO, d, ""));
        assertThrows(IllegalArgumentException.class, () -> torneo.desbloquear(EVENTO, d, null));
        long r = conResultado(d, 1, 1);
        assertThrows(IllegalStateException.class, () -> torneo.desbloquear(EVENTO, d, "se bloqueó por error"));
        assertTrue(torneo.llave(EVENTO, d).orElseThrow().bloqueada());

        new ResultadoPapelRepository(db).anular(r, "capturado mal", 2);
        torneo.desbloquear(EVENTO, d, "se bloqueó por error");
        assertFalse(torneo.llave(EVENTO, d).orElseThrow().bloqueada());
        assertEquals("SORTEO_DESBLOQUEADO", tipos().get(tipos().size() - 1));
        assertTrue(detalles("SORTEO_DESBLOQUEADO").get(0).contains("se bloqueó por error"));
        assertEquals(2, torneo.sortear(EVENTO, d).numeroSorteo(), "desbloqueada se puede volver a sortear");
    }

    // ---------------------------------------------------------------- criterio 5: reproducir

    @Test
    void elAcomodoGuardadoSeReproduceConLaSemillaGuardada() {
        var t = new TorneoService(db);
        for (long d : List.of(cinco(t), dos())) {
            t.sortear(EVENTO, d);
            t.sortear(EVENTO, d);
            long semilla = t.sorteos(EVENTO, d).get(1).semilla();
            assertEquals(semilla, t.llave(EVENTO, d).orElseThrow().semilla());
            assertEquals(Sorteo.sortear(ids(t, d), semilla).lugares(), acomodo(t, d));
        }
    }

    // ---------------------------------------------------------------- criterio 7: bitácora sin nombres

    @Test
    void laBitacoraDelSorteoNoLlevaNombres() {
        long d = cinco(torneo);
        torneo.sortear(EVENTO, d);
        torneo.bloquear(EVENTO, d);
        torneo.mover(EVENTO, d, 2, 3, "pedido de la mesa");
        torneo.desbloquear(EVENTO, d, "corrección");
        torneo.sortear(EVENTO, d);
        var todos = new ArrayList<String>();
        for (var tipo : List.of("SORTEO", "SORTEO_BLOQUEADO", "LUGAR_MOVIDO", "SORTEO_DESBLOQUEADO")) {
            var det = detalles(tipo);
            assertFalse(det.isEmpty(), tipo);
            todos.addAll(det);
        }
        for (var det : todos) {
            assertTrue(det.contains("división " + d), det);
            for (var f : FILAS) {
                assertFalse(det.contains(f.nombre().split(" ")[0]), det);
                assertFalse(det.contains(f.club()), det);
            }
        }
    }

    // ---------------------------------------------------------------- criterio 6: recuperación

    @Test
    void recoveryNoSeRompeConDivisionesSorteadasTrasUnCierreForzado() throws Exception {
        var file = dir.resolve("kill.db");
        var proc = new ProcessBuilder(javaExe(), "-cp", childClasspath(), Kill.class.getName(), file.toString())
                .redirectErrorStream(true).start();
        assertTrue(proc.waitFor(60, TimeUnit.SECONDS), "el proceso hijo no terminó");
        var out = new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(137, proc.exitValue(), out);
        assertTrue(out.contains("WROTE"), out);

        try (var kdb = Database.open(file)) {
            var rec = new RecoveryService(kdb).load().orElseThrow();
            assertEquals("p-kill", rec.pelea().id());
            var t = new TorneoService(kdb);
            long d = cinco(t);
            var llave = t.llave(EVENTO, d).orElseThrow();
            assertTrue(llave.bloqueada());
            assertEquals(2, llave.numeroSorteo());
            var esperado = new ArrayList<>(Sorteo.sortear(ids(t, d), 222L).lugares());
            var uno = esperado.get(0);
            esperado.set(0, esperado.get(1));
            esperado.set(1, uno);
            assertEquals(esperado, acomodo(t, d));
            assertThrows(IllegalStateException.class, () -> t.sortear(EVENTO, d));
            var tipos = new FuncionRepository(kdb).bitacora(EVENTO);
            assertEquals(List.of("SORTEO", "SORTEO", "SORTEO_BLOQUEADO", "LUGAR_MOVIDO"),
                    tipos.subList(tipos.size() - 4, tipos.size()));
        }
    }

    /**
     * Proceso hijo: sortea dos veces una división, la bloquea, mueve un lugar, deja una pelea en curso y muere con
     * {@link Runtime#halt} sin cerrar la conexión.
     */
    public static final class Kill {

        private Kill() {
        }

        public static void main(String[] args) {
            var db = Database.open(Path.of(args[0]));
            preparar(db);
            var cola = new ArrayDeque<>(List.of(111L, 222L));
            LongSupplier fuente = cola::poll;
            var t = new TorneoService(db, fuente);
            long d = cinco(t);
            t.sortear(EVENTO, d);
            t.sortear(EVENTO, d);
            t.bloquear(EVENTO, d);
            t.mover(EVENTO, d, 1, 2, "pedido de la mesa");
            new PeleaRepository(db).save(new Pelea("p-kill", "Rojo", "Azul", 3, 3, EstadoPelea.EN_CURSO, "2026-12-20"));
            System.out.println("WROTE");
            System.out.flush();
            Runtime.getRuntime().halt(137);
        }
    }

    private static String javaExe() {
        return ProcessHandle.current().info().command().orElse("java");
    }

    private static String childClasspath() throws Exception {
        var entries = new LinkedHashSet<String>();
        for (var c : new ArrayList<Class<?>>(List.of(
                Kill.class, Database.class, Pelea.class, Gson.class, org.sqlite.JDBC.class))) {
            entries.add(new File(c.getProtectionDomain().getCodeSource().getLocation().toURI()).getPath());
        }
        entries.addAll(List.of(System.getProperty("java.class.path").split(File.pathSeparator)));
        return String.join(File.pathSeparator, entries);
    }
}
