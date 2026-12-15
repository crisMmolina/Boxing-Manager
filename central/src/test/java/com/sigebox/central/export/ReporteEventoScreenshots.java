package com.sigebox.central.export;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DescuentoRepository;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.ResultServiceTest;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Pelea;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-069: escribe el reporte de un evento de ejemplo (PDF, CSV y Excel) en {@code SIGEBOX_SCREENSHOTS}
 * para revisarlo como imagen. No corre en CI.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class ReporteEventoScreenshots {

    @TempDir
    Path dir;

    @Test
    void reporteDeUnEventoDeEjemplo() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        try (var db = Database.open(dir.resolve("sigebox.db"))) {
            var r = ResultServiceTest.Reference.load();
            r.into(db, EstadoPelea.TERMINADA);
            var service = new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            var id = r.pelea().id();
            var ref = service.sheet(id);
            new DescuentoRepository(db).save(id, 2, Esquina.ROJA, 1L);
            var d = service.sheet(id);
            var p = ref.pelea();
            var segunda = new ResultSheet(new Pelea("pelea-ref-002", "Carlos Peña", "Diego Ruiz", p.rounds(),
                    p.jueces(), p.estado(), p.fecha()), d.resultado(), d.headline(), d.rows(), null);
            var export = new ExportService();
            var completo = new ReporteEvento("Función de prueba", p.fecha(), List.of(
                    ReporteEvento.Entrada.cerrada(1, ref),
                    ReporteEvento.Entrada.cerrada(2, segunda),
                    ReporteEvento.Entrada.saltada(3, "Raúl Soto", "Iván Cruz")));
            Files.write(out.resolve("reporte-evento.pdf"), export.pdf(completo));
            Files.write(out.resolve("reporte-evento.csv"), export.csvBytes(completo));
            Files.write(out.resolve("reporte-evento.xlsx"), export.xlsx(completo));
            var incompleto = new ReporteEvento("Función de prueba", p.fecha(), List.of(
                    ReporteEvento.Entrada.cerrada(1, ref),
                    ReporteEvento.Entrada.sinCerrar(2, "Carlos Peña", "Diego Ruiz"),
                    ReporteEvento.Entrada.saltada(3, "Raúl Soto", "Iván Cruz")));
            Files.write(out.resolve("reporte-evento-sin-cerrar.pdf"), export.pdf(incompleto));
        }
    }
}
