package com.sigebox.central.export;

import com.sigebox.central.db.Database;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.ResultServiceTest;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-068: escribe el PDF de la pelea de referencia en {@code SIGEBOX_SCREENSHOTS} para convertirlo a
 * imagen y revisar la hoja membretada. No corre en CI.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class PdfScreenshots {

    @TempDir
    Path dir;

    @Test
    void pdfDeLaPeleaDeReferencia() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        try (var db = Database.open(dir.resolve("sigebox.db"))) {
            var ref = ResultServiceTest.Reference.load();
            ref.into(db, EstadoPelea.TERMINADA);
            var service = new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            Files.write(out.resolve("pelea-referencia.pdf"), new ExportService().pdf(service.sheet(ref.pelea().id())));
        }
    }
}
