package com.sigebox.central.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.FuncionRepository.FuncionRow;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.core.model.MotivoTerminacion;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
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

    @Test
    void conLaBaseOcupadaSeRechazaEnUnTiempoAcotado() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        try (var db = Database.open(base)) {
            var antes = volcado(db);
            try (var otra = DriverManager.getConnection("jdbc:sqlite:" + base); var st = otra.createStatement()) {
                st.execute("BEGIN EXCLUSIVE"); // otra conexión escribe: la restauración no puede esperar para siempre
                long t0 = System.nanoTime();
                try (var r = Respaldo.preparar(respaldo, base)) {
                    var error = assertThrows(DbException.class, () -> Respaldo.restaurar(r, db, trabajo -> trabajo.run()));
                    assertTrue(error.getMessage().contains("ocupada"), error.getMessage());
                }
                long segundos = TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - t0);
                assertTrue(segundos < 30, "debe rendirse en un tiempo acotado: " + segundos + " s");
                st.execute("ROLLBACK");
            }
            assertEquals(antes, volcado(db), "con la base ocupada no cambia nada");
        }
    }

    /**
     * Corte real: una JVM hija restaura un respaldo grande y se mata mientras la copia escribe en el WAL. Lo que
     * reabre debe ser la base anterior o la restaurada, completa y con {@code integrity_check} en ok. La espera es por
     * una condición (el WAL crece), no por un tiempo fijo.
     */
    @Test
    void unCorteABitadDeLaCopiaDejaUnaBaseCompletaYVerificable() throws Exception {
        var respaldo = dir.resolve("respaldo.db");
        try (var db = Database.open(respaldo)) {
            db.inTransaction(c -> {
                try (var st = c.createStatement()) {
                    st.execute("WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 60000) "
                            + "INSERT INTO funcion (id, nombre, date, base_rounds, base_judges, created_ms) "
                            + "SELECT 'ev-' || i, 'Velada ' || i, '2026-05-01', 6, 3, i FROM n");
                }
                return null;
            });
        }
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var proceso = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                Hijo.class.getName(), base.toString(), respaldo.toString())
                .redirectErrorStream(true).redirectOutput(dir.resolve("hijo.log").toFile()).start();
        var wal = base.resolveSibling("sigebox.db-wal");
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        while (proceso.isAlive() && !(Files.isRegularFile(wal) && Files.size(wal) > 64 * 1024)
                && System.nanoTime() < limite) {
            proceso.waitFor(1, TimeUnit.MILLISECONDS);
        }
        boolean enMitad = proceso.isAlive();
        proceso.destroyForcibly();
        assertTrue(proceso.waitFor(30, TimeUnit.SECONDS), "el hijo debe morir");
        System.out.println("corte en mitad de la copia: " + enMitad);
        try (var db = Database.open(base)) {
            assertEquals("ok", db.pragma("integrity_check"));
            int eventos = db.inTransaction(c -> {
                try (var st = c.createStatement(); var rs = st.executeQuery("SELECT count(*) FROM funcion")) {
                    rs.next();
                    return rs.getInt(1);
                }
            });
            assertTrue(eventos == 1 || eventos == 60001, "anterior o restaurada, nunca mezcla: " + eventos);
        }
    }

    /** Una base nacida en cada versión posible (2 a la última) y migrada hasta hoy: su respaldo se restaura. */
    @Test
    void unaBaseNacidaEnCualquierVersionSeRestaura() throws Exception {
        for (int version = 2; version <= Database.MIGRATIONS.size(); version++) {
            var vieja = dir.resolve("vieja-v" + version + ".db");
            try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + vieja); var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS schema_version (version INTEGER PRIMARY KEY, name TEXT NOT NULL,"
                        + " applied_ms INTEGER NOT NULL)");
                for (int i = 0; i < version; i++) {
                    for (var sentencia : Database.statements(migracion(i))) {
                        st.execute(sentencia);
                    }
                    st.execute("INSERT INTO schema_version (version, name, applied_ms) VALUES (" + (i + 1) + ", '"
                            + Database.MIGRATIONS.get(i) + "', 0)");
                }
                var columnas = version >= 3 ? "id, date, base_rounds, base_judges, created_ms, nombre" : "id, date,"
                        + " base_rounds, base_judges, created_ms";
                var valores = version >= 3 ? "'ev-v" + version + "', '2026-01-01', 6, 3, 1, 'Velada v" + version + "'"
                        : "'ev-v" + version + "', '2026-01-01', 6, 3, 1";
                st.execute("INSERT INTO funcion (" + columnas + ") VALUES (" + valores + ")");
            }
            var respaldo = dir.resolve("respaldo-v" + version + ".db");
            Respaldo.guardar(vieja, respaldo);
            var base = respaldoCon(dir.resolve("sigebox-v" + version + ".db"), "ev-live");
            try (var db = Database.open(base); var r = Respaldo.preparar(respaldo, base)) {
                assertEquals(version, r.version());
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
                assertEquals(Database.MIGRATIONS.size(), db.schemaVersion(), "la base restaurada queda en la versión actual");
                assertTrue(ids(db).contains("ev-v" + version), "trae el evento de la base nacida en v" + version);
            }
        }
    }

    /** Pelea abierta dentro del respaldo: la base restaurada la trae como activa, igual que tras un reinicio. */
    @Test
    void conPeleaAbiertaEnElRespaldoLaBaseSeAbreComoAlArrancar() throws Exception {
        var respaldo = dir.resolve("respaldo.db");
        try (var db = Database.open(respaldo)) {
            new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada uno", "2026-05-01", 6, 3));
            new FightService(db, new SeatTokens()).create("Rojo de prueba", "Azul de prueba", 3, 3);
        }
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        try (var db = Database.open(base)) {
            try (var r = Respaldo.preparar(respaldo, base)) {
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
            }
            var activa = new RecoveryService(db).load();
            assertTrue(activa.isPresent(), "la pelea abierta del respaldo queda como activa");
            assertEquals(6, db.schemaVersion());
        }
    }

    /**
     * Revisión de seguridad (B1): otra conexión tiene la base justo cuando se reemplaza. La restauración no puede decir
     * «Base restaurada» si la base sigue con lo de antes.
     */
    @Test
    void conLaBaseTomadaEnElReemplazoNoSeDiceRestauradaSinCambiarNada() throws Exception {
        var a = respaldoCon(dir.resolve("a.db"), "A");
        var b = respaldoCon(dir.resolve("b.db"), "B");
        var base = respaldoCon(dir.resolve("sigebox.db"), "X");
        try (var db = Database.open(base)) {
            try (var r = Respaldo.preparar(a, base)) {
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
            }
            try (var otra = DriverManager.getConnection("jdbc:sqlite:" + base);
                    var st = otra.createStatement()) {
                Respaldo.pruebaDeFallos = (paso, conexion) -> {
                    if (paso.equals("reemplazo")) {
                        try {
                            st.execute("BEGIN IMMEDIATE");
                        } catch (java.sql.SQLException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                };
                try (var r = Respaldo.preparar(b, base)) {
                    assertThrows(DbException.class, () -> Respaldo.restaurar(r, db, trabajo -> trabajo.run()));
                } finally {
                    Respaldo.pruebaDeFallos = (paso, conexion) -> { };
                    st.execute("ROLLBACK");
                }
            }
            assertEquals(List.of("A"), ids(db), "con la base tomada no se cambia nada: sigue el respaldo anterior");
        }
    }

    /**
     * Revisión de seguridad (B1): disco lleno a mitad del reemplazo. Mismo número de eventos que el respaldo anterior,
     * así que el conteo no basta para saber si la base cambió.
     */
    @Test
    void conDiscoLlenoNoSeDiceRestauradaSinCambiarNada() throws Exception {
        var a = respaldoCon(dir.resolve("a.db"), "A");
        var grande = respaldoCon(dir.resolve("grande.db"), "B");
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + grande)) {
            c.setAutoCommit(false);
            try (var ps = c.prepareStatement(
                    "INSERT INTO funcion_log (funcion_id, type, detail, time_ms) VALUES ('B', 'NOTA', ?, 1)")) {
                var texto = "x".repeat(1024);
                for (int i = 0; i < 4000; i++) {
                    ps.setString(1, texto);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            c.commit();
        }
        var base = respaldoCon(dir.resolve("sigebox.db"), "X");
        try (var db = Database.open(base)) {
            try (var r = Respaldo.preparar(a, base)) {
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
            }
            Respaldo.pruebaDeFallos = (paso, conexion) -> {
                if (paso.equals("reemplazo")) {
                    try (var st = conexion.createStatement()) {
                        st.execute("PRAGMA max_page_count=70");
                    } catch (java.sql.SQLException e) {
                        throw new IllegalStateException(e);
                    }
                }
            };
            try (var r = Respaldo.preparar(grande, base)) {
                assertThrows(DbException.class, () -> Respaldo.restaurar(r, db, trabajo -> trabajo.run()));
            } finally {
                Respaldo.pruebaDeFallos = (paso, conexion) -> { };
            }
            assertEquals(List.of("A"), ids(db), "con el disco lleno no se cambia nada: sigue el respaldo anterior");
        }
    }

    /**
     * Revisión de seguridad (B2): si también falla la vuelta atrás, el mensaje no puede prometer que la base anterior
     * sigue igual. Dice dónde está la copia previa.
     */
    @Test
    void siTampocoVuelveLaBaseAnteriorElMensajeDiceDondeEstaLaAnterior() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2", "ev-3");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        try (var db = Database.open(base)) {
            Respaldo.pruebaDeFallos = (paso, conexion) -> {
                if (paso.equals("verificar") || paso.equals("revertir")) {
                    throw new DbException("fallo inyectado", null);
                }
            };
            DbException error;
            try (var r = Respaldo.preparar(respaldo, base)) {
                error = assertThrows(DbException.class, () -> Respaldo.restaurar(r, db, trabajo -> trabajo.run()));
            } finally {
                Respaldo.pruebaDeFallos = (paso, conexion) -> { };
            }
            assertFalse(error.getMessage().contains("sigue igual"),
                    "no se promete una base que no se comprobó: " + error.getMessage());
            assertTrue(error.getMessage().contains("sigebox-respaldo-antes-de-restaurar-"),
                    "el mensaje dice dónde está la copia de la base anterior: " + error.getMessage());
        }
    }

    /**
     * Revisión de seguridad (B3): una pelea abierta en el respaldo llega con los teléfonos aprobados de antes. Esas
     * llaves no pueden seguir valiendo en la base restaurada.
     */
    @Test
    void laPeleaAbiertaDelRespaldoNoDejaEntrarLasLlavesDeLaBaseAnterior() throws Exception {
        var respaldo = dir.resolve("respaldo.db");
        String pelea;
        try (var db = Database.open(respaldo)) {
            new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada uno", "2026-05-01", 6, 3));
            pelea = new FightService(db, new SeatTokens()).create("Rojo de prueba", "Azul de prueba", 3, 3).id();
            var sql = "INSERT INTO judge_seat (fight_id, number, name, device, credential_hash, public_key, connection, "
                    + "approved_by, approved_ms) VALUES ('" + pelea + "', 1, 'Juez', 'telefono-1', 'hash', "
                    + "'llave-vieja', 'CONECTADO', 'mesa', 5)";
            var estado = "UPDATE fight SET state = 'EN_CURSO' WHERE id = '" + pelea + "'";
            db.inTransaction(c -> {
                try (var st = c.createStatement()) {
                    assertEquals(1, st.executeUpdate(sql), "el lugar 1 existe");
                    st.executeUpdate(estado);
                }
                return null;
            });
        }
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        try (var db = Database.open(base)) {
            try (var r = Respaldo.preparar(respaldo, base)) {
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
            }
            var lugar = db.inTransaction(c -> {
                try (var ps = c.prepareStatement("SELECT COALESCE(public_key, '-') || '|' || COALESCE(approved_ms, '-')"
                        + " || '|' || connection FROM judge_seat WHERE fight_id = ? AND number = 1")) {
                    ps.setString(1, pelea);
                    try (var rs = ps.executeQuery()) {
                        rs.next();
                        return rs.getString(1);
                    }
                }
            });
            assertEquals("-|-|RECHAZADO", lugar,
                    "la llave y la aprobación de la base anterior se quitan; el lugar queda rechazado");
        }
    }

    /**
     * Revisión de seguridad (B4): un respaldo con esquema válido pero un estado inventado no se acepta; si se aceptara,
     * la central no arrancaría después.
     */
    @Test
    void unEstadoInventadoEnUnRespaldoConEsquemaBuenoSeRechaza() throws Exception {
        String[] sentencias = {
            "UPDATE fight SET state = 'XXX'",
            "INSERT INTO judge_seat (fight_id, number, name, device, credential_hash, public_key, connection, "
                    + "approved_by, approved_ms) SELECT id, 1, 'Juez', 'telefono-1', 'hash', NULL, 'XXX', NULL, NULL "
                    + "FROM fight",
            "INSERT INTO round (fight_id, number, state, opened_ms) SELECT id, 1, 'XXX', 1 FROM fight",
        };
        for (int i = 0; i < sentencias.length; i++) {
            var sql = sentencias[i];
            var respaldo = dir.resolve("malo-" + i + ".db");
            try (var db = Database.open(respaldo)) {
                new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada uno", "2026-05-01", 6, 3));
                new FightService(db, new SeatTokens()).create("Rojo de prueba", "Azul de prueba", 3, 3);
                db.inTransaction(c -> {
                    try (var st = c.createStatement()) {
                        assertTrue(st.executeUpdate(sql) > 0, "la sentencia toca una fila: " + sql);
                    }
                    return null;
                });
            }
            var base = respaldoCon(dir.resolve("sigebox-" + i + ".db"), "ev-1");
            assertThrows(DbException.class, () -> Respaldo.preparar(respaldo, base).close(), sql);
        }
    }

    /**
     * Revisión (punto 3): un {@code schema_version} generado que falla al leerse se rechaza por estructura. Antes de
     * comparar la estructura no se consulta nada del archivo, así que el mensaje no puede ser el de «está dañado».
     */
    @Test
    void unSchemaVersionGeneradoSeRechazaPorEstructuraSinConsultarlo() throws Exception {
        var respaldo = respaldoCon(dir.resolve("generado.db"), "ev-1");
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + respaldo); var st = c.createStatement()) {
            st.execute("DROP TABLE schema_version");
            st.execute("CREATE TABLE schema_version (version INTEGER AS (abs(-9223372036854775808)) VIRTUAL, "
                    + "name TEXT, applied_ms INTEGER)");
        }
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        var error = assertThrows(DbException.class, () -> Respaldo.preparar(respaldo, base).close());
        assertTrue(error.getMessage().contains("estructura"), error.getMessage());
    }

    /** Revisión (punto 3): una tabla virtual llamada schema_version no se toma por una versión «más nueva». */
    @Test
    void unaTablaVirtualLlamadaSchemaVersionNoSeTomaPorVersionNueva() throws Exception {
        var respaldo = respaldoCon(dir.resolve("virtual.db"), "ev-1");
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + respaldo); var st = c.createStatement()) {
            st.execute("DROP TABLE schema_version");
            st.execute("CREATE VIRTUAL TABLE schema_version USING fts5(version)");
            st.execute("INSERT INTO schema_version(version) VALUES ('99')");
        }
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        var error = assertThrows(DbException.class, () -> Respaldo.preparar(respaldo, base).close());
        assertTrue(error.getMessage().contains("estructura"), error.getMessage());
        assertFalse(error.getMessage().contains("más nueva"), error.getMessage());
    }

    /** Revisión (punto 2): sin espacio para la copia y la copia previa, se rechaza antes de copiar nada. */
    @Test
    void sinEspacioEnDiscoSeRechazaAntesDeCopiar() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        var base = respaldoCon(dir.resolve("sigebox.db"), "ev-1");
        Respaldo.espacioLibre = ruta -> 1L;
        try {
            var error = assertThrows(DbException.class, () -> Respaldo.preparar(respaldo, base).close());
            assertTrue(error.getMessage().contains("espacio"), error.getMessage());
        } finally {
            Respaldo.espacioLibre = ruta -> java.nio.file.Files.getFileStore(ruta).getUsableSpace();
        }
    }

    /**
     * Revisión (punto 1): al arrancar se borran las carpetas sigebox-restaurar-* viejas de la carpeta temporal. Las
     * recientes (otra central podría estar restaurando), las de otro nombre y las que no son carpetas se dejan.
     */
    @Test
    void alArrancarSeBarrenLasCarpetasTemporalesDeRestauracionViejas() throws Exception {
        var tmp = dir.resolve("tmp");
        Files.createDirectories(tmp);
        var vieja = Files.createDirectories(tmp.resolve("sigebox-restaurar-111"));
        Files.writeString(vieja.resolve("respaldo.db"), "datos de un menor");
        var reciente = Files.createDirectories(tmp.resolve("sigebox-restaurar-222"));
        var otra = Files.createDirectories(tmp.resolve("otra-app-333"));
        var ahora = java.time.Instant.now();
        var hace4h = java.nio.file.attribute.FileTime.from(ahora.minus(java.time.Duration.ofHours(4)));
        Files.setLastModifiedTime(vieja, hace4h);
        Files.setLastModifiedTime(otra, hace4h);
        assertEquals(1, Respaldo.barrerRestosTemporales(tmp, ahora));
        assertFalse(Files.exists(vieja), "la carpeta vieja de restauración se borra");
        assertTrue(Files.exists(reciente), "una carpeta reciente se deja: otra central podría estar restaurando");
        assertTrue(Files.exists(otra), "una carpeta de otro nombre no se toca");
    }

    /** N1: una carpeta abandonada pierde solo lo que creó la restauración; un archivo ajeno dentro se queda. */
    @Test
    void laCarpetaAbandonadaSoloPierdeLoQueCreoLaRestauracion() throws Exception {
        var tmp = Files.createDirectories(dir.resolve("tmp"));
        var restos = Files.createDirectories(tmp.resolve("sigebox-restaurar-333"));
        Files.writeString(restos.resolve("respaldo.db"), "copia");
        Files.writeString(restos.resolve("respaldo.db-wal"), "wal");
        Files.writeString(restos.resolve("referencia-1.db"), "referencia");
        Files.writeString(restos.resolve("notas.txt"), "no la creó la restauración");
        var ahora = java.time.Instant.now().plus(java.time.Duration.ofHours(4));
        assertEquals(0, Respaldo.barrerRestosTemporales(tmp, ahora));
        assertFalse(Files.exists(restos.resolve("respaldo.db")), "la copia de trabajo se borra");
        assertFalse(Files.exists(restos.resolve("respaldo.db-wal")), "su WAL se borra");
        assertFalse(Files.exists(restos.resolve("referencia-1.db")), "la referencia de esquema se borra");
        assertTrue(Files.exists(restos.resolve("notas.txt")), "un archivo que no creó la restauración se queda");
        assertTrue(Files.isDirectory(restos), "la carpeta no se borra mientras tenga algo dentro");
    }

    /**
     * N1 (revisión de seguridad): una unión de carpetas en el primer nivel no se sigue. Lo que hay detrás no se toca,
     * aunque la unión sea «vieja».
     */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void elBarridoNoEntraNiBorraPorUnaUnionDeCarpetasDePrimerNivel() throws Exception {
        var tmp = Files.createDirectories(dir.resolve("tmp"));
        var ajeno = Files.createDirectories(dir.resolve("ajeno-primer-nivel"));
        Files.writeString(ajeno.resolve("datos-de-otra-app.txt"), "no es de la restauración");
        junction(tmp.resolve("sigebox-restaurar-111"), ajeno);
        var ahora = java.time.Instant.now().plus(java.time.Duration.ofHours(4));
        assertEquals(0, Respaldo.barrerRestosTemporales(tmp, ahora));
        assertTrue(Files.exists(ajeno.resolve("datos-de-otra-app.txt")),
                "el barrido no sigue la unión: el archivo de detrás sobrevive");
        assertTrue(Files.isDirectory(ajeno), "la carpeta de detrás sigue en su sitio");
    }

    /**
     * N1: una unión dentro de la carpeta temporal no lleva a borrar lo de su destino. Se borra lo que creó la
     * restauración; la unión y lo ajeno se quedan.
     */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void unaUnionDentroDeLaCarpetaTemporalNoLlevaAlDestino() throws Exception {
        var tmp = Files.createDirectories(dir.resolve("tmp"));
        var restos = Files.createDirectories(tmp.resolve("sigebox-restaurar-222"));
        Files.writeString(restos.resolve("respaldo.db"), "copia de trabajo");
        Files.writeString(restos.resolve("referencia-1.db"), "referencia");
        Files.writeString(restos.resolve("notas.txt"), "no la creó la restauración");
        var ajeno = Files.createDirectories(dir.resolve("ajeno-interior"));
        Files.writeString(ajeno.resolve("datos.txt"), "fuera de la carpeta temporal");
        junction(restos.resolve("enlace"), ajeno);
        var ahora = java.time.Instant.now().plus(java.time.Duration.ofHours(4));
        assertEquals(0, Respaldo.barrerRestosTemporales(tmp, ahora));
        assertTrue(Files.exists(ajeno.resolve("datos.txt")), "lo que hay detrás de la unión sobrevive");
        assertFalse(Files.exists(restos.resolve("respaldo.db")), "lo que creó la restauración se borra");
        assertFalse(Files.exists(restos.resolve("referencia-1.db")), "la referencia de esquema se borra");
        assertTrue(Files.exists(restos.resolve("notas.txt")), "un archivo ajeno dentro se queda");
        assertTrue(Files.exists(restos.resolve("enlace"), java.nio.file.LinkOption.NOFOLLOW_LINKS),
                "la unión se queda: no se sigue ni se borra");
    }

    /** Crea una unión de carpetas con {@code mklink /J}: no necesita permisos de administrador. */
    private static void junction(Path enlace, Path destino) throws Exception {
        var proceso = new ProcessBuilder("cmd", "/c", "mklink", "/J", enlace.toString(), destino.toString())
                .redirectErrorStream(true).start();
        var salida = new String(proceso.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, proceso.waitFor(), salida);
    }

    /** Respaldo y base en el mismo disco: hacen falta los dos tamaños y el WAL de la base. */
    @Test
    void conElMismoDiscoCuentaLaBaseYSuWal() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo-disco.db"), "ev-1");
        var carpeta = Files.createDirectories(dir.resolve("base-disco"));
        var base = carpeta.resolve("sigebox.db");
        var wal = carpeta.resolve("sigebox.db-wal");
        Files.write(base, new byte[1024 * 1024]);
        Files.write(wal, new byte[1024 * 1024]);
        long margen = 64L * 1024 * 1024;
        long necesario = Files.size(respaldo) + Files.size(base) + Files.size(wal) + margen;
        var original = Respaldo.espacioLibre;
        try {
            Respaldo.espacioLibre = new Respaldo.EspacioLibre() {
                @Override
                public long de(Path ruta) {
                    return necesario - 1;
                }

                @Override
                public boolean mismoDisco(Path a, Path b) {
                    return true;
                }
            };
            assertThrows(DbException.class, () -> Respaldo.preparar(respaldo, base).close(),
                    "sin el WAL de la base no alcanza");
            Respaldo.espacioLibre = new Respaldo.EspacioLibre() {
                @Override
                public long de(Path ruta) {
                    return necesario;
                }

                @Override
                public boolean mismoDisco(Path a, Path b) {
                    return true;
                }
            };
            try (var r = Respaldo.preparar(respaldo, base)) {
                assertEquals(1, r.eventos());
            }
        } finally {
            Respaldo.espacioLibre = original;
        }
    }

    /** Lo que la central muestra del respaldo y de la bitácora usa «1 evento», no «1 eventos». */
    @Test
    void elTextoDeEventosVaEnSingularConUno() {
        assertEquals("1 evento", Respaldo.cuantosEventos(1));
        assertEquals("2 eventos", Respaldo.cuantosEventos(2));
        assertEquals("0 eventos", Respaldo.cuantosEventos(0));
    }

    /** La bitácora de una restauración de un solo evento dice «1 evento». */
    @Test
    void laBitacoraDeUnaRestauracionDeUnEventoDiceEventoEnSingular() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo-uno.db"), "ev-x");
        var viva = respaldoCon(dir.resolve("viva-uno.db"), "ev-1", "ev-2");
        try (var db = Database.open(viva)) {
            try (var r = Respaldo.preparar(respaldo, db.file())) {
                Respaldo.restaurar(r, db, Runnable::run);
            }
            var detalle = db.inTransaction(c -> {
                try (var st = c.createStatement();
                        var rs = st.executeQuery("SELECT detail FROM funcion_log WHERE type = 'BASE_RESTAURADA'")) {
                    return rs.next() ? rs.getString(1) : null;
                }
            });
            assertEquals("Base restaurada desde un respaldo de 1 evento.", detalle);
        }
    }

    /**
     * Revisión de contenido (no bloqueante): valores inventados en la bitácora de pelea y en los resultados se rechazan,
     * igual que los de estado.
     */
    @Test
    void unValorInventadoEnTerminacionResultadoOTarjetaSeRechaza() throws Exception {
        String[] sentencias = {
            "INSERT INTO termination (fight_id, reason, other_text, winner_corner, round, time, notes) "
                    + "SELECT id, 'XXX', NULL, NULL, 1, NULL, NULL FROM fight",
            "INSERT INTO termination (fight_id, reason, other_text, winner_corner, round, time, notes) "
                    + "SELECT id, '" + MotivoTerminacion.values()[0].name() + "', NULL, 'XXX', 1, NULL, NULL FROM fight",
            "INSERT INTO result (fight_id, winner, decision_type, reason, totals_json, count_json, computed_ms) "
                    + "SELECT id, 'XXX', NULL, NULL, '{}', '{}', 1 FROM fight",
            "INSERT INTO card_version (fight_id, judge, round, red_before, blue_before, red_after, blue_after, who, "
                    + "reason, time_ms) SELECT id, 1, 1, NULL, NULL, 10, 9, 'XXX', NULL, 1 FROM fight",
        };
        for (int i = 0; i < sentencias.length; i++) {
            var sql = sentencias[i];
            var respaldo = dir.resolve("valor-" + i + ".db");
            try (var db = Database.open(respaldo)) {
                new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada uno", "2026-05-01", 6, 3));
                new FightService(db, new SeatTokens()).create("Rojo de prueba", "Azul de prueba", 3, 3);
                db.inTransaction(c -> {
                    try (var st = c.createStatement()) {
                        assertTrue(st.executeUpdate(sql) > 0, "la sentencia toca una fila: " + sql);
                    }
                    return null;
                });
            }
            var base = respaldoCon(dir.resolve("sigebox-valor-" + i + ".db"), "ev-1");
            assertThrows(DbException.class, () -> Respaldo.preparar(respaldo, base).close(), sql);
        }
    }

    /** Una fecha de evento que no existe (31 de febrero) hace que el respaldo se rechace. */
    @Test
    void unaFechaDeEventoQueNoExisteSeRechaza() throws Exception {
        var respaldo = dir.resolve("fecha-mala.db");
        try (var db = Database.open(respaldo)) {
            new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada uno", "2026-05-01", 6, 3));
            db.inTransaction(c -> {
                try (var st = c.createStatement()) {
                    st.executeUpdate("UPDATE funcion SET date = '2026-02-31'");
                }
                return null;
            });
        }
        var base = respaldoCon(dir.resolve("sigebox-fecha.db"), "ev-1");
        assertThrows(DbException.class, () -> Respaldo.preparar(respaldo, base).close());
    }

    private static String migracion(int i) throws IOException {
        try (var in = RestaurarTest.class.getResourceAsStream("/db/" + Database.MIGRATIONS.get(i))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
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

    /**
     * Proceso hijo del corte real: restaura {@code args[1]} sobre {@code args[0]} con el camino de la app. La prueba lo
     * mata a mitad de la copia; no es una prueba por sí misma (sin {@code @Test}).
     */
    static final class Hijo {

        private Hijo() {
        }

        public static void main(String[] args) {
            try (var db = Database.open(Path.of(args[0]))) {
                try (var r = Respaldo.preparar(Path.of(args[1]), db.file())) {
                    Respaldo.restaurar(r, db, trabajo -> trabajo.run());
                }
            }
            System.exit(0);
        }
    }
}
