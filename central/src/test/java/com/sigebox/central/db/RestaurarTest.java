package com.sigebox.central.db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.FuncionRepository.FuncionRow;
import com.sigebox.core.model.EstadoPelea;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-134: restaurar un respaldo (spec 014 §D, plan «Modelo de amenazas»). Datos inventados, carpetas temporales. */
class RestaurarTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 5, 1, 18, 30, 5);

    @TempDir
    Path dir;

    private Path base() throws Exception {
        return Files.createDirectories(dir.resolve("datos")).resolve("sigebox.db");
    }

    private Path conEventos(Path archivo, String... ids) {
        try (var db = Database.open(archivo)) {
            for (var id : ids) {
                if (new FuncionRepository(db).find(id).isPresent()) {
                    continue;
                }
                new FuncionRepository(db).save(new FuncionRow(id, "Velada " + id, "2026-05-01", 6, 3));
            }
        }
        return archivo;
    }

    /** Un respaldo como los de la app: guardado con «Guardar respaldo» desde otra base. */
    private Path respaldo(String... ids) {
        var origen = conEventos(dir.resolve("otra-" + ids.length + ".db"), ids);
        var out = dir.resolve("respaldo-" + ids.length + ".db");
        Respaldo.guardar(origen, out);
        return out;
    }

    private static List<String> eventos(Path archivo) throws Exception {
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + archivo); var st = c.createStatement();
                var rs = st.executeQuery("SELECT id FROM funcion ORDER BY id")) {
            var out = new java.util.ArrayList<String>();
            while (rs.next()) {
                out.add(rs.getString(1));
            }
            return out;
        }
    }

    private static void sql(Path archivo, String... sentencias) throws Exception {
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + archivo); var st = c.createStatement()) {
            for (var s : sentencias) {
                st.execute(s);
            }
        }
    }

    private List<String> enLaCarpeta() throws Exception {
        try (var s = Files.list(base().getParent())) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    /** Se rechaza al revisar y al restaurar, la base queda byte por byte igual y no aparece ningún archivo. */
    private void rechaza(Path archivo, String motivo) throws Exception {
        var base = conEventos(base(), "actual");
        var antes = Files.readAllBytes(base);
        var archivoAntes = Files.isRegularFile(archivo) ? Files.readAllBytes(archivo) : null;
        for (var e : List.of(assertThrows(DbException.class, () -> Respaldo.revisar(base, archivo)),
                assertThrows(DbException.class, () -> Respaldo.restaurar(base, archivo, AHORA)))) {
            assertTrue(e.getMessage().contains(motivo), e.getMessage());
            assertFalse(e.getMessage().contains(dir.toString()), "sin rutas: " + e.getMessage());
        }
        assertArrayEquals(antes, Files.readAllBytes(base), "la base sigue igual");
        assertEquals(List.of("sigebox.db"), enLaCarpeta(), "sin copias ni temporales");
        if (archivoAntes != null) {
            assertArrayEquals(archivoAntes, Files.readAllBytes(archivo), "el archivo elegido tampoco se toca");
        }
    }

    @Test
    void restaurarDejaLosEventosDelRespaldo() throws Exception {
        var base = conEventos(base(), "actual");
        var respaldo = respaldo("a", "b");
        var antes = Files.readAllBytes(respaldo);

        assertEquals(2, Respaldo.revisar(base, respaldo).eventos());
        assertEquals(List.of("actual"), eventos(base), "revisar no cambia nada");
        var hecho = Respaldo.restaurar(base, respaldo, AHORA);

        assertEquals(2, hecho.eventos());
        assertArrayEquals(antes, Files.readAllBytes(respaldo), "el respaldo elegido no se toca");
        try (var db = Database.open(base)) {
            assertEquals(List.of("a", "b"), List.of("a", "b").stream()
                    .filter(id -> new FuncionRepository(db).find(id).isPresent()).toList());
            assertEquals("ok", db.pragma("integrity_check"));
            // Plan §Repudiation: queda dicho en la bitácora de la base restaurada, sin rutas.
            var detalle = db.inTransaction(c -> {
                try (var st = c.createStatement(); var rs = st.executeQuery(
                        "SELECT detail FROM event_log WHERE type = 'BASE_RESTAURADA' AND fight_id IS NULL")) {
                    return rs.next() ? rs.getString(1) : null;
                }
            });
            assertTrue(detalle != null && detalle.contains(hecho.previa().getFileName().toString()), detalle);
            assertFalse(detalle.contains(dir.toString()), detalle);
        }
    }

    @Test
    void antesDeRestaurarSeGuardaLaBaseActual() throws Exception {
        var base = conEventos(base(), "actual");
        var hecho = Respaldo.restaurar(base, respaldo("a"), AHORA);
        assertEquals(base.getParent().toRealPath(), hecho.previa().getParent().toRealPath(), "junto a la base");
        assertEquals("sigebox-antes-de-restaurar-2026-05-01-183005.db", hecho.previa().getFileName().toString());
        assertEquals(List.of("actual"), eventos(hecho.previa()));

        // Otra restauración en el mismo segundo no pisa la primera copia.
        var otra = Respaldo.restaurar(base, respaldo("b", "c"), AHORA);
        assertNotEquals(hecho.previa(), otra.previa());
        assertEquals(List.of("actual"), eventos(hecho.previa()));
        assertEquals(List.of("a"), eventos(otra.previa()));

        // Y la copia sirve para volver.
        Respaldo.restaurar(base, hecho.previa(), AHORA.plusMinutes(1));
        assertEquals(List.of("actual"), eventos(base));
    }

    /** Un cierre forzado deja lo último solo en el WAL: va a la copia previa y no se cuela en la base restaurada. */
    @Test
    void loQueSigueEnElWalVaALaCopiaPrevia() throws Exception {
        var viva = dir.resolve("viva.db");
        var base = base();
        try (var db = Database.open(viva)) {
            db.pragma("wal_checkpoint(TRUNCATE)");
            new FuncionRepository(db).save(new FuncionRow("en-wal", "Velada", "2026-05-01", 6, 3));
            Files.copy(viva, base);
            Files.copy(dir.resolve("viva.db-wal"), base.resolveSibling("sigebox.db-wal"));
        }
        var hecho = Respaldo.restaurar(base, respaldo("a"), AHORA);
        assertEquals(List.of("en-wal"), eventos(hecho.previa()));
        assertEquals(List.of("a"), eventos(base));
        assertEquals(List.of(hecho.previa().getFileName().toString(), "sigebox.db"), enLaCarpeta(), "sin -wal ni -shm viejos");
    }

    @Test
    void unArchivoAjenoSeRechazaSinTocarNada() throws Exception {
        rechaza(Files.writeString(dir.resolve("nota.db"), "esto no es una base", StandardCharsets.UTF_8), "no es un respaldo");
        rechaza(Files.createFile(dir.resolve("vacio.db")), "no es un respaldo");
        rechaza(dir.resolve("no-existe.db"), "No se encontró");
        rechaza(dir, "No se encontró");
        var ajena = dir.resolve("ajena.db");
        sql(ajena, "CREATE TABLE clientes (id INTEGER)");
        rechaza(ajena, "no es un respaldo");
        // Dice ser de SIGEBOX pero le faltan tablas.
        var falsa = dir.resolve("falsa.db");
        sql(falsa, "CREATE TABLE schema_version (version INTEGER PRIMARY KEY, name TEXT NOT NULL, applied_ms INTEGER NOT NULL)",
                "INSERT INTO schema_version VALUES (6, 'V6__evento_abierto.sql', 0)");
        rechaza(falsa, "no es un respaldo");
    }

    @Test
    void unArchivoDanadoSeRechazaSinTocarNada() throws Exception {
        var cortado = respaldo("a");
        var bytes = Files.readAllBytes(cortado);
        rechaza(Files.write(dir.resolve("cortado.db"), java.util.Arrays.copyOf(bytes, bytes.length / 2)), "dañado");
        var basura = bytes.clone();
        java.util.Arrays.fill(basura, 4096, 4096 * 4, (byte) 0x5A);
        rechaza(Files.write(dir.resolve("basura.db"), basura), "dañado");
    }

    /** Nada que se ejecute solo ni columnas cambiadas: la base restaurada es la misma que crearía la app. */
    @Test
    void unRespaldoAlteradoSeRechaza() throws Exception {
        var conTrigger = respaldo("a");
        sql(conTrigger, "CREATE TRIGGER t AFTER INSERT ON round_card BEGIN DELETE FROM round_card; END");
        rechaza(conTrigger, "no es un respaldo");
        var conVista = respaldo("a", "b");
        sql(conVista, "CREATE VIEW v AS SELECT * FROM funcion");
        rechaza(conVista, "no es un respaldo");
        var conColumna = respaldo("a", "b", "c");
        sql(conColumna, "ALTER TABLE funcion ADD COLUMN extra TEXT");
        rechaza(conColumna, "no es un respaldo");
        var huerfana = respaldo("a", "b", "c", "d");
        sql(huerfana, "PRAGMA foreign_keys=OFF", "INSERT INTO round (fight_id, number, state) VALUES ('nadie', 1, 'CERRADO')");
        rechaza(huerfana, "dañado");
    }

    /** SQLite no distingue mayúsculas en el tipo, y lo que se llama «sqlite_…» suele saltarse las revisiones. */
    @Test
    void unTriggerOIndiceDisfrazadoSeRechaza() throws Exception {
        var casos = List.of(
                new String[] {"CREATE TRIGGER t AFTER INSERT ON round_card BEGIN UPDATE round_card SET red = 0, blue = 10; END",
                    "UPDATE sqlite_master SET type = 'TRIGGER' WHERE name = 't'"},
                new String[] {"CREATE TRIGGER t AFTER INSERT ON round_card BEGIN UPDATE round_card SET red = 0, blue = 10; END",
                    "UPDATE sqlite_master SET type = 'TRIGGER', name = 'sqlite_x', "
                            + "sql = replace(sql, 'TRIGGER t ', 'TRIGGER sqlite_x ') WHERE name = 't'"},
                new String[] {"CREATE UNIQUE INDEX i ON round_card (fight_id)",
                    "UPDATE sqlite_master SET name = 'sqlite_x', sql = replace(sql, 'INDEX i ', 'INDEX sqlite_x ') WHERE name = 'i'"});
        for (int i = 0; i < casos.size(); i++) {
            var alterado = Files.copy(respaldo("a"), dir.resolve("alterado-" + i + ".db"));
            sql(alterado, casos.get(i)[0], "PRAGMA writable_schema=ON", casos.get(i)[1]);
            rechaza(alterado, "");
        }
    }

    @Test
    void unDatoQueLaCentralNoSabeLeerSeRechaza() throws Exception {
        var estado = respaldo("a");
        sql(estado, "INSERT INTO fight (id, red_corner, blue_corner, rounds, judges, state, date, created_ms) VALUES "
                + "('p1', 'Ana Ficticia', 'Berta Ficticia', 3, 3, 'CERRADA', '2026-05-01', 1)",
                "INSERT INTO round (fight_id, number, state) VALUES ('p1', 1, 'BASURA')");
        rechaza(estado, "dañado");
        var contador = respaldo("a", "b");
        sql(contador, "INSERT INTO event_log (type, time_ms) VALUES ('SORTEO', 1)",
                "UPDATE sqlite_sequence SET seq = " + Long.MAX_VALUE);
        rechaza(contador, "dañado");
    }

    /** Lo que la mesa debe saber antes de reemplazar. */
    @Test
    void revisarDiceLoQuePuedeFaltarYQuienEntraAprobado() throws Exception {
        var base = conEventos(base(), "actual");
        assertEquals(new Respaldo.Contenido(1, false, 0, false), Respaldo.revisar(base, respaldo("a")));
        var origen = conEventos(dir.resolve("a-media-pelea.db"), "a", "b");
        sql(origen, "INSERT INTO fight (id, red_corner, blue_corner, rounds, judges, state, date, created_ms) VALUES "
                + "('p1', 'Ana Ficticia', 'Berta Ficticia', 3, 3, 'EN_CURSO', '2026-05-01', 1)",
                "INSERT INTO judge_seat (fight_id, number, name, public_key, connection, approved_by, approved_ms) VALUES "
                        + "('p1', 1, 'Juez Ficticio', 'llave', 'DESCONECTADO', 'mesa', 1)",
                "INSERT INTO judge_seat (fight_id, number, connection) VALUES ('p1', 2, 'DESCONECTADO')");
        var guardado = dir.resolve("guardado.db");
        Respaldo.guardar(origen, guardado);
        assertEquals(new Respaldo.Contenido(2, true, 1, false), Respaldo.revisar(base, guardado));
        // La misma base copiada a mano, sin su -wal.
        var mano = Files.copy(origen, dir.resolve("a-mano.db"));
        assertEquals(new Respaldo.Contenido(2, true, 1, true), Respaldo.revisar(base, mano));
    }

    @Test
    void alArrancarSeBorranSoloLosTemporalesViejosPropios() throws Exception {
        var base = conEventos(base(), "actual");
        var carpeta = base.getParent();
        var ahora = java.time.Instant.parse("2026-05-03T12:00:00Z");
        var ayer = java.nio.file.attribute.FileTime.from(ahora.minus(java.time.Duration.ofHours(25)));
        for (var n : List.of(".sigebox-respaldo-1.tmp", ".sigebox-respaldo-1.tmp-wal", "sigebox-respaldo-2026-05-01-1000.db",
                "sigebox-antes-de-restaurar-2026-05-01-100000.db", "nota.tmp")) {
            Files.setLastModifiedTime(Files.writeString(carpeta.resolve(n), "x"), ayer);
        }
        Files.setLastModifiedTime(Files.writeString(carpeta.resolve(".sigebox-respaldo-2.tmp"), "x"),
                java.nio.file.attribute.FileTime.from(ahora.minusSeconds(60)));
        Respaldo.limpiarTemporales(base, ahora);
        assertEquals(List.of(".sigebox-respaldo-2.tmp", "nota.tmp", "sigebox-antes-de-restaurar-2026-05-01-100000.db",
                "sigebox-respaldo-2026-05-01-1000.db", "sigebox.db"), enLaCarpeta());
        Respaldo.limpiarTemporales(dir.resolve("no-existe").resolve("sigebox.db"), ahora); // primer arranque
    }

    @Test
    void unEsquemaMasNuevoSeRechazaYUnoAnteriorSeActualiza() throws Exception {
        var nuevo = respaldo("a");
        sql(nuevo, "INSERT INTO schema_version VALUES (" + (Database.MIGRATIONS.size() + 1) + ", 'V99__futuro.sql', 0)");
        rechaza(nuevo, "más nueva");

        var viejo = respaldo("a", "b");
        sql(viejo, "DROP TABLE evento_abierto", "DELETE FROM schema_version WHERE version = 6");
        Respaldo.restaurar(base(), viejo, AHORA);
        try (var db = Database.open(base())) {
            assertEquals(Database.MIGRATIONS.size(), db.schemaVersion());
        }
        assertEquals(List.of("a", "b"), eventos(base()));
    }

    /** Copiar sigebox.db a mano deja fuera lo del -wal: se pide un respaldo hecho por la app. */
    @Test
    void unaCopiaAManoConSuWalSeRechaza() throws Exception {
        var mano = respaldo("a");
        Files.writeString(dir.resolve(mano.getFileName() + "-wal"), "x");
        rechaza(mano, "Guardar respaldo");
    }

    @Test
    void conPeleaSinCerrarNoSeRestaura() throws Exception {
        var base = conEventos(base(), "actual");
        sql(base, "INSERT INTO fight (id, red_corner, blue_corner, rounds, judges, state, date, created_ms) VALUES "
                + "('p1', 'Ana Ficticia', 'Berta Ficticia', 3, 3, '" + EstadoPelea.EN_CURSO.name() + "', '2026-05-01', 1)");
        var respaldo = respaldo("a");
        var e = assertThrows(DbException.class, () -> Respaldo.restaurar(base, respaldo, AHORA));
        assertTrue(e.getMessage().contains("pelea sin cerrar"), e.getMessage());
        assertEquals(List.of("actual"), eventos(base));
        assertEquals(List.of("sigebox.db"), enLaCarpeta());

        sql(base, "UPDATE fight SET state = '" + EstadoPelea.CERRADA.name() + "'");
        Respaldo.restaurar(base, respaldo, AHORA);
        assertEquals(List.of("a"), eventos(base));
    }

    /** Con la base abierta por otra conexión (otra central, una copia en curso) no se cambia el archivo debajo. */
    @Test
    void conLaBaseEnUsoNoSeReemplaza() throws Exception {
        var base = conEventos(base(), "actual");
        try (var otra = Database.open(base)) {
            var e = assertThrows(DbException.class, () -> Respaldo.restaurar(base, respaldo("a"), AHORA));
            assertTrue(e.getMessage().contains("en uso"), e.getMessage());
            assertEquals("Velada actual", new FuncionRepository(otra).find("actual").orElseThrow().nombre());
            assertTrue(enLaCarpeta().stream().allMatch(n -> n.startsWith("sigebox.db")), enLaCarpeta().toString());
        }
        rechaza(base, "en uso");
    }
}
