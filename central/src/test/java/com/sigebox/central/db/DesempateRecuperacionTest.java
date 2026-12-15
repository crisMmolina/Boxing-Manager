package com.sigebox.central.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.sigebox.core.model.EleccionDesempate;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-071: la tabla desempate (V4, solo agrega) y su recuperación tras un cierre forzado. */
class DesempateRecuperacionTest {

    @TempDir
    Path dir;

    @Test
    void laMigracionV4AgregaElDesempateYUnJuezEligeUnaSolaVez() {
        try (var db = Database.open(dir.resolve("sigebox.db"))) {
            assertEquals("V4__desempate.sql", Database.MIGRATIONS.get(3));
            assertEquals(Database.MIGRATIONS.size(), db.schemaVersion());
            new PeleaRepository(db).save(new Pelea("p", "R", "A", 1, 3, EstadoPelea.TERMINADA, "2026-12-14"));
            var repo = new DesempateRepository(db);
            assertFalse(repo.pedido("p"));
            repo.pedir("p", 1L);
            repo.pedir("p", 2L); // pedir de nuevo no duplica
            assertTrue(repo.pedido("p"));
            repo.guardar("p", 2, Esquina.AZUL, false, "firma", 3L);
            assertThrows(DbException.class, () -> repo.guardar("p", 2, Esquina.ROJA, true, null, 4L));
            assertEquals(List.of(new EleccionDesempate(2, Esquina.AZUL, false)), repo.byPelea("p"));
            assertEquals(Optional.empty(), repo.decisionCentral("p"));
        }
    }

    @Test
    void recoveryRestauraLasEleccionesTrasUnCierreForzado() throws Exception {
        var file = dir.resolve("kill.db");
        var proc = new ProcessBuilder(javaExe(), "-cp", childClasspath(), KillDesempate.class.getName(),
                file.toString()).redirectErrorStream(true).start();
        assertTrue(proc.waitFor(60, TimeUnit.SECONDS), "el proceso hijo no terminó");
        var out = new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(137, proc.exitValue(), out);
        assertTrue(out.contains("WROTE"), out);

        try (var db = Database.open(file)) {
            var rec = new RecoveryService(db).load().orElseThrow();
            assertEquals("p-kill", rec.pelea().id());
            assertTrue(rec.desempatePedido());
            assertEquals(List.of(new EleccionDesempate(1, Esquina.ROJA, false),
                    new EleccionDesempate(2, Esquina.AZUL, true)), rec.elecciones());
            assertEquals(Optional.of(Esquina.AZUL), rec.desempateCentral());
            assertEquals("firma-1", new DesempateRepository(db).firma("p-kill", 1).orElseThrow());
            assertTrue(new ProcessedMessages(db).seen("p-kill", 1, "msg-desempate"));
        }
    }

    private static String javaExe() {
        return ProcessHandle.current().info().command().orElse("java");
    }

    private static String childClasspath() throws Exception {
        var entries = new LinkedHashSet<String>();
        for (var c : new ArrayList<Class<?>>(List.of(
                KillDesempate.class, Database.class, Pelea.class, Gson.class, org.sqlite.JDBC.class))) {
            entries.add(new File(c.getProtectionDomain().getCodeSource().getLocation().toURI()).getPath());
        }
        entries.addAll(List.of(System.getProperty("java.class.path").split(File.pathSeparator)));
        return String.join(File.pathSeparator, entries);
    }
}
