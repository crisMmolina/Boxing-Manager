package com.sigebox.central.db;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.management.UnixOperatingSystemMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-152: si una base no se puede abrir, su archivo queda libre. En Windows un archivo tomado no se puede borrar, así que
 * la prueba lo borra; en los demás sistemas, además, cuenta los archivos que el proceso tiene abiertos.
 */
class AperturaFallidaTest {

    private static final int VECES = 25;

    @TempDir
    Path dir;

    @Test
    void abrirUnArchivoDanadoNoDejaLaConexionAbierta() throws Exception {
        var malo = Files.writeString(dir.resolve("no-es-una-base.db"), "x".repeat(5000));

        quedaLibre(malo);
    }

    @Test
    void siFallaUnaMigracionTambienSeCierra() throws Exception {
        // Una base de SQLite válida con otra forma de schema_version: abre, y falla al leer su versión.
        var ajena = dir.resolve("ajena.db");
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + ajena); var st = c.createStatement()) {
            st.execute("CREATE TABLE schema_version (otra TEXT)");
        }

        quedaLibre(ajena);
    }

    private static void quedaLibre(Path archivo) throws Exception {
        assertThrows(DbException.class, () -> Database.open(archivo)); // la primera carga lo que el driver necesita
        long antes = abiertos();
        for (int i = 0; i < VECES; i++) {
            var error = assertThrows(DbException.class, () -> Database.open(archivo));
            assertNotNull(error.getCause(), "conserva el error original");
        }
        long despues = abiertos();
        assertTrue(despues - antes < VECES, "quedaron abiertos " + (despues - antes) + " archivos tras " + VECES + " intentos");
        Files.delete(archivo);
        assertFalse(Files.exists(archivo));
    }

    /** Archivos abiertos por el proceso; 0 donde el sistema no lo dice (Windows, que lo prueba el borrado). */
    private static long abiertos() {
        return ManagementFactory.getOperatingSystemMXBean() instanceof UnixOperatingSystemMXBean so
                ? so.getOpenFileDescriptorCount() : 0;
    }
}
