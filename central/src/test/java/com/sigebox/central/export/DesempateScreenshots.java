package com.sigebox.central.export;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DesempateRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.service.ResultService;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-073: escribe en {@code SIGEBOX_SCREENSHOTS} el PDF de una pelea de 3 rounds decidida por desempate (una
 * elección capturada por el supervisor) para convertirlo a imagen y revisarlo. No corre en CI.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class DesempateScreenshots {

    private static final String F = "pelea-desempate";

    @TempDir
    Path dir;

    @Test
    void pdfDeUnaPeleaPorDesempate() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        try (var db = Database.open(dir.resolve("sigebox.db"))) {
            new PeleaRepository(db).save(new Pelea(F, "Juan Pérez", "Pedro Gómez", 3, 3, EstadoPelea.TERMINADA,
                    "2026-12-14"));
            // 29–28, 28–29 y 29–29: la suma de los tres jueces empata 86–86.
            int[][][] tarjetas = {
                {{10, 9}, {9, 10}, {10, 9}},
                {{9, 10}, {10, 9}, {9, 10}},
                {{10, 9}, {9, 10}, {10, 10}},
            };
            var rounds = new RoundRepository(db);
            var repo = new TarjetaRoundRepository(db);
            for (int r = 1; r <= 3; r++) {
                rounds.save(new Round(F, r, EstadoRound.CERRADO, 1L, 2L, false));
                for (int j = 0; j < 3; j++) {
                    repo.save(new TarjetaRound(F, j + 1, r, tarjetas[j][r - 1][0], tarjetas[j][r - 1][1],
                            EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 1L));
                }
            }
            var d = new DesempateRepository(db);
            d.pedir(F, 0L);
            d.guardar(F, 1, Esquina.ROJA, false, "firma", 1L);
            d.guardar(F, 2, Esquina.AZUL, true, null, 2L);
            d.guardar(F, 3, Esquina.ROJA, false, "firma", 3L);
            var service = new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            var base = service.sheet(F);
            var hoja = new ResultSheet(base.pelea(), base.resultado(), base.headline(), base.rows(),
                    base.terminacion(), service.desempate(F));
            Files.write(out.resolve("pelea-desempate.pdf"), new ExportService().pdf(hoja));
        }
    }
}
