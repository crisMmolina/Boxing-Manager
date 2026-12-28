package com.sigebox.central.db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.sigebox.central.db.FuncionRepository.FuncionRow;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-133: el respaldo de la base con {@code VACUUM INTO}. Datos inventados; las carpetas son temporales.
 */
class RespaldoTest {

    @TempDir
    Path dir;

    @Test
    void elRespaldoTraeLoUltimoEscrito() throws Exception {
        var base = dir.resolve("sigebox.db");
        try (var db = Database.open(base)) {
            new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada de prueba", "2026-05-01", 6, 3));
            // Lo escrito sigue en el WAL: un respaldo que copie solo sigebox.db lo perdería.
            assertTrue(Files.size(dir.resolve("sigebox.db-wal")) > 0, "el dato debe estar en el WAL");

            var copia = dir.resolve("copia.db");
            Respaldo.guardar(db.file(), copia);

            try (var respaldo = Database.open(copia)) {
                assertTrue(new FuncionRepository(respaldo).find("ev-1").isPresent(),
                        "el respaldo debe traer el evento escrito antes de respaldar");
            }
        }
    }

    @Test
    void elRespaldoSeAbreComoBase() throws Exception {
        var base = dir.resolve("sigebox.db");
        try (var db = Database.open(base)) {
            new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada de prueba", "2026-05-01", 6, 3));
            var copia = dir.resolve("copia.db");
            Respaldo.guardar(db.file(), copia);

            try (var respaldo = Database.open(copia)) {
                assertEquals(db.schemaVersion(), respaldo.schemaVersion());
                assertEquals("ok", respaldo.pragma("integrity_check"));
                assertTrue(new FuncionRepository(respaldo).find("ev-1").isPresent(), "trae los datos, no solo el esquema");
                // Se puede seguir escribiendo en la copia, como en cualquier base.
                new FuncionRepository(respaldo).save(new FuncionRow("ev-2", "Otra velada", "2026-06-01", 4, 3));
                assertTrue(new FuncionRepository(respaldo).find("ev-2").isPresent());
            }
        }
    }

    @Test
    void siElDestinoFallaNoQuedaArchivoAMedias() throws Exception {
        // El origen no es una base: VACUUM INTO falla a mitad de camino.
        var origen = dir.resolve("roto.db");
        Files.writeString(origen, "no es una base SQLite", StandardCharsets.UTF_8);

        var nuevo = dir.resolve("nuevo.db");
        assertThrows(DbException.class, () -> Respaldo.guardar(origen, nuevo));
        assertFalse(Files.exists(nuevo), "un fallo no debe dejar el destino a medias");
        assertSinTemporales();

        // Si el destino ya existía, un fallo no lo toca.
        var existente = dir.resolve("existente.db");
        Files.writeString(existente, "respaldo anterior", StandardCharsets.UTF_8);
        assertThrows(DbException.class, () -> Respaldo.guardar(origen, existente));
        assertEquals("respaldo anterior", Files.readString(existente, StandardCharsets.UTF_8));
        assertSinTemporales();

        // Un destino que no se puede reemplazar (carpeta con contenido) también falla sin dejar nada.
        var carpeta = dir.resolve("carpeta.db");
        Files.createDirectories(carpeta);
        Files.writeString(carpeta.resolve("dentro.txt"), "x", StandardCharsets.UTF_8);
        var base = dir.resolve("sigebox.db");
        try (var db = Database.open(base)) {
            assertThrows(DbException.class, () -> Respaldo.guardar(db.file(), carpeta));
        }
        assertTrue(Files.isDirectory(carpeta));
        assertSinTemporales();
    }

    @Test
    void elDestinoConApostrofoAcentosYEspaciosFunciona() throws Exception {
        var carpeta = Files.createDirectories(dir.resolve("Ni'ño de la mesa áé"));
        var base = dir.resolve("sigebox.db");
        try (var db = Database.open(base)) {
            new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada de prueba", "2026-05-01", 6, 3));
            var destino = carpeta.resolve("sigebox-respaldo-2026-05-01-1200.db");
            Respaldo.guardar(db.file(), destino);
            try (var respaldo = Database.open(destino)) {
                assertTrue(new FuncionRepository(respaldo).find("ev-1").isPresent());
            }
        }
    }

    @Test
    void elDestinoNuncaEsLaBaseNiSusArchivosWalOShm() throws Exception {
        var base = dir.resolve("sigebox.db");
        try (var db = Database.open(base)) {
            new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada de prueba", "2026-05-01", 6, 3));
            var antes = Files.readAllBytes(base);
            for (var prohibido : List.of(base, dir.resolve("sigebox.db-wal"), dir.resolve("sigebox.db-shm"))) {
                assertThrows(DbException.class, () -> Respaldo.guardar(db.file(), prohibido));
            }
            assertArrayEquals(antes, Files.readAllBytes(base));
            assertTrue(new FuncionRepository(db).find("ev-1").isPresent());
        }
    }

    @Test
    void elNombreSugeridoTraeFechaYHora() {
        var ahora = LocalDateTime.of(2026, 12, 27, 19, 5);
        assertEquals("sigebox-respaldo-2026-12-27-1905.db", Respaldo.nombreSugerido(ahora));
    }

    /** Sin permiso o sin espacio, el mensaje lo dice y no lleva rutas. Sin tocar permisos reales. */
    @Test
    void sinEspacioOSinPermisoLoDiceElMensaje() {
        var lleno = Respaldo.traducir(new SQLException("database or disk is full", null, 13));
        assertEquals("No hay espacio suficiente en el disco.", lleno.getMessage());
        var lleno2 = Respaldo.traducir(new SQLException("otro texto", null, 13));
        assertEquals("No hay espacio suficiente en el disco.", lleno2.getMessage(), "el código 13 es SQLITE_FULL");

        var permiso = Respaldo.traducir(new AccessDeniedException(dir.resolve("Ni'ño de la mesa").toString()));
        assertEquals("No hay permiso para escribir en esa carpeta.", permiso.getMessage());
        assertFalse(permiso.getMessage().contains(dir.toString()), "el mensaje no lleva rutas");
    }

    /**
     * Mientras la central escribe (otra conexión, con datos suficientes), el respaldo termina sin error, la copia pasa
     * integrity_check y las escrituras avanzan durante la copia: ni el respaldo frena a la central ni la central
     * espera al respaldo (busy_timeout de 5 s; la prueba exige menos de 2 s por escritura).
     */
    @Test
    void unRespaldoNoFrenaLasEscriturasDeLaCentral() throws Exception {
        var base = dir.resolve("sigebox.db");
        try (var db = Database.open(base)) {
            var repo = new FuncionRepository(db);
            db.inTransaction(c -> {
                for (int i = 0; i < 20_000; i++) {
                    repo.save(new FuncionRow("f-" + i, "Velada ficticia " + i, "2026-05-01", 6, 3));
                }
                return null;
            });

            var escrituras = new AtomicInteger();
            var peorNanos = new AtomicLong();
            var fallo = new AtomicReference<Throwable>();
            var parar = new AtomicBoolean(false);
            var central = new Thread(() -> {
                try {
                    for (int i = 0; !parar.get(); i++) {
                        long t0 = System.nanoTime();
                        repo.save(new FuncionRow("viva-" + i, "Pelea en vivo " + i, "2026-05-02", 4, 3));
                        peorNanos.accumulateAndGet(System.nanoTime() - t0, Math::max);
                        escrituras.incrementAndGet();
                    }
                } catch (Throwable t) {
                    fallo.set(t);
                }
            });
            central.start();
            for (int i = 0; i < 1000 && escrituras.get() < 3 && fallo.get() == null; i++) {
                Thread.sleep(10);
            }

            int antes = escrituras.get();
            var copia = dir.resolve("copia.db");
            Respaldo.guardar(base, copia);
            int durante = escrituras.get() - antes;

            parar.set(true);
            central.join(10_000);
            assertNull(fallo.get(), "la central no debe fallar mientras se respalda");
            assertFalse(central.isAlive());
            assertTrue(durante > 0, "las escrituras deben avanzar durante la copia");
            assertTrue(peorNanos.get() < 2_000_000_000L, "ninguna escritura espera al respaldo");

            try (var respaldo = Database.open(copia)) {
                assertEquals("ok", respaldo.pragma("integrity_check"));
                assertTrue(new FuncionRepository(respaldo).find("f-19999").isPresent());
            }
        }
    }

    /** Un origen inexistente o vacío falla y no se crea: el respaldo no inventa una base. */
    @Test
    void unOrigenInexistenteOVacioFallaYNoSeCrea() throws Exception {
        var destino = dir.resolve("a.db");
        var inexistente = dir.resolve("no-existe.db");
        assertThrows(DbException.class, () -> Respaldo.guardar(inexistente, destino));
        assertFalse(Files.exists(inexistente), "el origen no debe crearse");

        var vacio = dir.resolve("vacio.db");
        Files.write(vacio, new byte[0]);
        assertThrows(DbException.class, () -> Respaldo.guardar(vacio, destino));
        assertEquals(0, Files.size(vacio));
        assertFalse(Files.exists(destino));
        assertSinTemporales();
    }

    /**
     * Los archivos de SQLite no son destino, ni por su nombre de {@code -journal} ni por una unión de carpeta que
     * apunte a la carpeta de la base. Sin ningún cambio en la base.
     */
    @Test
    void elJournalYUnaUnionHaciaLaBaseSeRechazan() throws Exception {
        var base = dir.resolve("sigebox.db");
        try (var db = Database.open(base)) {
            new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada de prueba", "2026-05-01", 6, 3));
            var antes = Files.readAllBytes(base);
            assertThrows(DbException.class, () -> Respaldo.guardar(base, dir.resolve("sigebox.db-journal")));

            // Por la ruta de red de la misma carpeta (\\\\localhost\\C$\\…), si esta máquina la abre.
            var local = dir.toAbsolutePath().toString();
            if (OS.WINDOWS.isCurrentOs() && local.charAt(1) == ':') {
                var red = Path.of("\\\\localhost\\" + local.charAt(0) + "$" + local.substring(2));
                if (Files.isDirectory(red)) {
                    assertThrows(DbException.class, () -> Respaldo.guardar(base, red.resolve("sigebox.db-journal")));
                }
            }

            var union = dir.resolve("union");
            assumeTrue(enlazarCarpeta(union, dir), "sin permiso para crear una unión de carpeta en esta máquina");
            try {
                assertThrows(DbException.class, () -> Respaldo.guardar(base, union.resolve("sigebox.db")));
                assertThrows(DbException.class, () -> Respaldo.guardar(base, union.resolve("sigebox.db-journal")));
                assertArrayEquals(antes, Files.readAllBytes(base), "la base no debe cambiar");
            } finally {
                // Quita solo la unión; la carpeta real y la base quedan.
                Files.delete(union);
            }
            assertTrue(new FuncionRepository(db).find("ev-1").isPresent());
        }
    }

    /** Unión de carpeta en Windows (no pide permisos) y enlace simbólico en los demás sistemas. */
    private static boolean enlazarCarpeta(Path enlace, Path carpeta) throws Exception {
        if (!OS.WINDOWS.isCurrentOs()) {
            Files.createSymbolicLink(enlace, carpeta);
            return true;
        }
        return new ProcessBuilder("cmd", "/c", "mklink", "/J", enlace.toString(), carpeta.toString())
                .inheritIO().start().waitFor() == 0;
    }

    /**
     * Un destino que no se puede reemplazar (aquí, de solo lectura) falla, conserva el respaldo anterior y no deja el
     * temporal: no hay movimiento no atómico de respaldo.
     */
    @Test
    @EnabledOnOs(value = OS.WINDOWS, disabledReason = "solo Windows impide reemplazar un archivo de solo lectura")
    void sobreUnRespaldoAnteriorQueNoSePuedeReemplazarNoPasaNada() throws Exception {
        var base = dir.resolve("sigebox.db");
        try (var db = Database.open(base)) {
            new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada de prueba", "2026-05-01", 6, 3));
            var anterior = dir.resolve("anterior.db");
            Files.writeString(anterior, "respaldo anterior", StandardCharsets.UTF_8);
            Files.setAttribute(anterior, "dos:readonly", true);
            try {
                assertThrows(DbException.class, () -> Respaldo.guardar(db.file(), anterior));
                assertEquals("respaldo anterior", Files.readString(anterior, StandardCharsets.UTF_8));
                assertSinTemporales();
            } finally {
                Files.setAttribute(anterior, "dos:readonly", false);
            }
        }
    }

    /** Sin movimiento atómico no hay respaldo: el mensaje lo dice y no lleva rutas. */
    @Test
    void elMovimientoNoAtomicoSeRechazaConUnMensaje() {
        var sinAtomico = Respaldo.traducir(new AtomicMoveNotSupportedException("a", "b", "x"));
        assertTrue(sinAtomico.getMessage().contains("de forma segura"), sinAtomico.getMessage());
        assertFalse(sinAtomico.getMessage().contains(dir.toString()));
    }

    /** Ningún temporal de {@link Respaldo} queda en la carpeta de la prueba. */
    private void assertSinTemporales() throws IOException {
        try (var lista = Files.list(dir)) {
            assertEquals(0, lista.filter(p -> p.getFileName().toString().startsWith(".sigebox-respaldo-")).count());
        }
    }
}
