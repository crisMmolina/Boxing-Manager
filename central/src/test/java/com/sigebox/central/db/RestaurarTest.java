package com.sigebox.central.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.FuncionRepository.FuncionRow;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-134: restaurar un respaldo (spec 014 §D, plan «Modelo de amenazas»). Datos inventados. Todas las carpetas son
 * temporales: nada de este archivo toca %APPDATA% ni las carpetas de respaldo del torneo.
 */
class RestaurarTest {

    @TempDir
    Path dir;

    @AfterEach
    void sinFallosInyectados() {
        Respaldo.pruebaDeFallos = (paso, conexion) -> { };
    }

    @Test
    void restaurarDejaLosEventosDelRespaldo() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        try (var db = Database.open(base)) {
            new FuncionRepository(db).save(new FuncionRow("ev-3", "Velada tres", "2026-05-03", 6, 3));
            try (var r = Respaldo.preparar(respaldo, base)) {
                assertEquals(2, r.eventos());
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
            }
            assertEquals(List.of("ev-1", "ev-2"), ids(db), "la base debe quedar con los eventos del respaldo");
            assertEquals("wal", db.pragma("journal_mode"), "la base restaurada sigue en WAL");
            assertEquals("1", db.pragma("foreign_keys"), "las claves foráneas siguen activas");
            new FuncionRepository(db).save(new FuncionRow("ev-4", "Velada cuatro", "2026-05-04", 6, 3));
            assertEquals(List.of("ev-1", "ev-2", "ev-4"), ids(db), "una escritura normal funciona tras restaurar");
        }
    }

    @Test
    void antesDeRestaurarSeGuardaLaBaseActual() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1", "ev-actual");
        try (var db = Database.open(base)) {
            Path previa;
            try (var r = Respaldo.preparar(respaldo, base)) {
                previa = Respaldo.restaurar(r, db, trabajo -> trabajo.run()).copiaPrevia();
            }
            assertTrue(Files.isRegularFile(previa), "la copia previa debe existir junto a la base");
            assertTrue(previa.getParent().equals(base.toAbsolutePath().getParent()), "queda junto a la base");
            try (var antes = Database.open(previa)) {
                assertEquals(List.of("ev-1", "ev-actual"), ids(antes), "la copia previa tiene la base de antes");
            }
        }
    }

    @Test
    void unArchivoAjenoSeRechazaSinTocarNada() throws Exception {
        var ajeno = dir.resolve("ajeno.db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + ajeno)) {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE notas (texto TEXT)");
                st.execute("CREATE TRIGGER borrar AFTER INSERT ON notas BEGIN DELETE FROM notas; END");
            }
        }
        var antes = Files.readAllBytes(ajeno);
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        assertThrows(DbException.class, () -> Respaldo.preparar(ajeno, base));
        assertEquals(List.of(), sobras(dir, ajeno, base), "no debe quedar nada junto al archivo");
        assertTrue(java.util.Arrays.equals(antes, Files.readAllBytes(ajeno)), "el archivo ajeno no cambia");
    }

    @Test
    void conPeleaSinCerrarNoSeRestaura() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        try (var db = Database.open(base)) {
            new FightService(db, new SeatTokens()).create("Rojo de prueba", "Azul de prueba", 3, 3);
            var antes = volcado(db);
            try (var r = Respaldo.preparar(respaldo, base)) {
                assertThrows(DbException.class, () -> Respaldo.restaurar(r, db, trabajo -> trabajo.run()));
            }
            assertEquals(antes, volcado(db), "con una pelea sin cerrar la base no cambia");
        }
    }

    @Test
    void esquemaMasNuevoSeRechaza() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + respaldo);
                var st = c.createStatement()) {
            st.execute("INSERT INTO schema_version (version, name, applied_ms) VALUES (99, 'V99__futuro.sql', 0)");
        }
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        assertThrows(DbException.class, () -> Respaldo.preparar(respaldo, base));
    }

    @Test
    void esquemaAnteriorSeMigraSoloEnLaCopia() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + respaldo);
                var st = c.createStatement()) {
            st.execute("DROP TABLE evento_abierto");
            st.execute("DELETE FROM schema_version WHERE version = 6");
        }
        var antes = Files.readAllBytes(respaldo);
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1", "ev-actual");
        try (var db = Database.open(base)) {
            try (var r = Respaldo.preparar(respaldo, base)) {
                assertEquals(5, r.version());
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
            }
            assertEquals(List.of("ev-1"), ids(db));
            assertEquals(6, db.schemaVersion(), "la base restaurada queda en la versión actual");
        }
        assertTrue(java.util.Arrays.equals(antes, Files.readAllBytes(respaldo)), "el respaldo original no cambia");
    }

    @Test
    void conTriggerAjenoSeRechazaSinTocarNada() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + respaldo);
                var st = c.createStatement()) {
            st.execute("CREATE TRIGGER espia AFTER INSERT ON funcion BEGIN SELECT 1; END");
        }
        var antes = Files.readAllBytes(respaldo);
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        assertThrows(DbException.class, () -> Respaldo.preparar(respaldo, base));
        assertTrue(java.util.Arrays.equals(antes, Files.readAllBytes(respaldo)));
    }

    @Test
    void laMismaBaseSeRechaza() throws Exception {
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        var antes = volcadoDe(base);
        assertThrows(DbException.class, () -> Respaldo.preparar(base, base));
        assertEquals(antes, volcadoDe(base), "la base en uso no cambia");
    }

    @Test
    void unRespaldoVacioODanadoSeRechaza() throws Exception {
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        var roto = dir.resolve("roto.db");
        Files.write(roto, "esto no es una base".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThrows(DbException.class, () -> Respaldo.preparar(roto, base));
        var vacio = respaldoCon(dir.resolve("vacio.db"));
        assertThrows(DbException.class, () -> Respaldo.preparar(vacio, base));
    }

    @Test
    void copiaPreviaQueFallaAbortaSinTocarLaBase() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1", "ev-actual");
        try (var db = Database.open(base)) {
            var antes = volcado(db);
            var carpetaAntes = sobras(dir, respaldo, base);
            Respaldo.pruebaDeFallos = (paso, conexion) -> {
                if (paso.equals("previa")) {
                    throw new DbException("fallo inyectado", null);
                }
            };
            try (var r = Respaldo.preparar(respaldo, base)) {
                assertThrows(DbException.class, () -> Respaldo.restaurar(r, db, trabajo -> trabajo.run()));
            }
            assertEquals(antes, volcado(db), "sin copia previa no se reemplaza nada");
            assertEquals(carpetaAntes, sobras(dir, respaldo, base), "no queda ninguna copia a medias");
        }
    }

    /**
     * Si algo falla después de reemplazar, la base vuelve a la copia previa y queda igual que antes. El fallo se
     * inyecta justo tras el reemplazo, porque un fallo dentro de la copia no se pudo forzar de forma segura (ver el
     * informe de DSK-134).
     */
    @Test
    void siFallaDespuesDeReemplazarVuelveALaBaseAnterior() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2", "ev-3");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        try (var db = Database.open(base)) {
            var antes = volcado(db);
            Respaldo.pruebaDeFallos = (paso, conexion) -> {
                if (paso.equals("verificar")) {
                    throw new DbException("fallo inyectado tras reemplazar", null);
                }
            };
            try (var r = Respaldo.preparar(respaldo, base)) {
                assertThrows(DbException.class, () -> Respaldo.restaurar(r, db, trabajo -> trabajo.run()));
            }
            assertEquals(antes, volcado(db), "al fallar, la base vuelve a ser la anterior");
        }
    }

    @Test
    void dobleClicNoRestauraDosVeces() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        try (var db = Database.open(base)) {
            try (var r = Respaldo.preparar(respaldo, base)) {
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
                assertThrows(DbException.class, () -> Respaldo.restaurar(r, db, trabajo -> trabajo.run()));
            }
        }
    }

    @Test
    void rutasConEspaciosYAcentosFuncionan() throws Exception {
        var carpeta = Files.createDirectories(dir.resolve("Mis respaldos ñandú"));
        var respaldo = respaldoCon(carpeta.resolve("copia de la función.db"), "ev-1", "ev-2");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        try (var db = Database.open(base)) {
            try (var r = Respaldo.preparar(respaldo, base)) {
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
            }
            assertEquals(List.of("ev-1", "ev-2"), ids(db));
        }
    }

    @Test
    void laBitacoraDeLaBaseRestauradaRegistraLaRestauracion() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        try (var db = Database.open(base)) {
            try (var r = Respaldo.preparar(respaldo, base)) {
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
            }
            var tipos = db.inTransaction(c -> {
                var out = new ArrayList<String>();
                try (var st = c.createStatement();
                        var rs = st.executeQuery("SELECT type FROM funcion_log WHERE type = 'BASE_RESTAURADA'")) {
                    while (rs.next()) {
                        out.add(rs.getString(1));
                    }
                }
                return out;
            });
            assertEquals(1, tipos.size(), "la base restaurada guarda una entrada de bitácora");
        }
    }

    /** Un respaldo con los eventos dados, ya cerrado (sin WAL pendiente). */
    private static Path respaldoCon(Path archivo, String... eventos) throws Exception {
        try (var db = Database.open(archivo)) {
            for (var id : eventos) {
                new FuncionRepository(db).save(new FuncionRow(id, "Velada " + id, "2026-05-01", 6, 3));
            }
        }
        return archivo;
    }

    private static List<String> ids(Database db) {
        return db.inTransaction(c -> {
            var out = new ArrayList<String>();
            try (var st = c.createStatement(); var rs = st.executeQuery("SELECT id FROM funcion ORDER BY id")) {
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
            }
            return out;
        });
    }

    /** Todo el contenido de las tablas, para comparar antes y después sin depender de los bytes del archivo. */
    private static Map<String, List<String>> volcado(Database db) {
        return db.inTransaction(c -> {
            var tablas = new ArrayList<String>();
            try (var st = c.createStatement();
                    var rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name")) {
                while (rs.next()) {
                    tablas.add(rs.getString(1));
                }
            }
            var out = new TreeMap<String, List<String>>();
            for (var t : tablas) {
                var filas = new ArrayList<String>();
                try (var st = c.createStatement(); var rs = st.executeQuery("SELECT * FROM \"" + t + "\"")) {
                    int n = rs.getMetaData().getColumnCount();
                    while (rs.next()) {
                        var fila = new StringBuilder();
                        for (int i = 1; i <= n; i++) {
                            fila.append(rs.getObject(i)).append('|');
                        }
                        filas.add(fila.toString());
                    }
                }
                out.put(t, filas);
            }
            return out;
        });
    }

    private static Map<String, List<String>> volcadoDe(Path base) {
        try (var db = Database.open(base)) {
            return volcado(db);
        }
    }

    /** Los archivos de una carpeta, sin contar los que la prueba ya conocía. */
    private static List<String> sobras(Path carpeta, Path... conocidos) throws java.io.IOException {
        var nombres = new ArrayList<String>();
        try (var lista = Files.list(carpeta)) {
            lista.forEach(p -> nombres.add(p.getFileName().toString()));
        }
        var conocidosNombres = new ArrayList<String>();
        for (var c : conocidos) {
            conocidosNombres.add(c.getFileName().toString());
        }
        nombres.removeIf(conocidosNombres::contains);
        nombres.removeIf(n -> n.endsWith("-wal") || n.endsWith("-shm"));
        return nombres.stream().sorted().toList();
    }
}
