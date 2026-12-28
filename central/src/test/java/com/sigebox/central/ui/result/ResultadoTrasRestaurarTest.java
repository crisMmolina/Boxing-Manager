package com.sigebox.central.ui.result;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.Respaldo;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-151: Resultado recuerda la última pelea cerrada; tras restaurar, esa pelea puede no estar. Datos inventados. */
class ResultadoTrasRestaurarTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @Test
    void resultadoAbreSiLaPeleaRecordadaYaNoExiste() {
        var archivo = dir.resolve("sigebox.db");
        var respaldo = dir.resolve("respaldo.db");
        try (var db = Database.open(archivo)) {
            new FuncionRepository(db).save(new FuncionRepository.FuncionRow("ev-1", "Copa inventada", "2026-12-20", 3, 3));
            Respaldo.guardar(archivo, respaldo); // antes de la pelea
            var pelea = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20))
                    .create("Rojo inventado", "Azul inventado", 3, 3);
            new PeleaRepository(db).updateEstado(pelea.id(), EstadoPelea.CERRADA);
            var ultima = new ResultStepScreen.UltimaCerrada(Optional::empty);
            ultima.recuerda(pelea.id());
            assertEquals(pelea.id(), ultima.pelea());

            try (var r = Respaldo.preparar(respaldo, archivo)) {
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
            }
            assertTrue(new PeleaRepository(db).find(pelea.id()).isEmpty(), "el respaldo no trae esa pelea");
            ultima.olvidar();

            var resultados = new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            assertDoesNotThrow(() -> FxTest.onFx(() -> ResultStepScreen.build(resultados, () -> null, Optional::empty,
                    () -> { }, (nodo, hoja) -> { }, id -> null, (owner, sellado) -> false, null,
                    DesempatePanel.DIALOGO, null, new ExportService(), Exportar.DIALOGO, ultima)), "Resultado abre");
            assertNull(ultima.pelea(), "ya no recuerda la pelea de la base anterior");
        }
    }
}
