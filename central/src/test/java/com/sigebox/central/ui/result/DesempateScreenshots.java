package com.sigebox.central.ui.result;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaFinal;
import com.sigebox.core.model.TarjetaRound;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * Capturas de DSK-072 para la revisión visual: el aviso de empate, el progreso de las elecciones y «La central
 * decide», en los dos temas a 1280 × 800. Solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class DesempateScreenshots {

    @TempDir
    Path dir;

    @Test
    void capturaElDesempateEnLosDosTemas() throws Exception {
        FxTest.start();
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        for (var mode : Theme.Mode.values()) {
            String tema = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            captura(out.resolve("desempate-aviso-" + tema + ".png"), 3, 0);
            captura(out.resolve("desempate-progreso-" + tema + ".png"), 3, 2);
            captura(out.resolve("desempate-central-decide-" + tema + ".png"), 2, 2);
        }
    }

    /** Pelea empatada de {@code jueces} con el desempate pedido si {@code eligen > 0} y ese número de elecciones. */
    private void captura(Path file, int jueces, int eligen) throws Exception {
        String f = "P" + jueces + eligen + file.getFileName().toString().hashCode();
        try (var db = Database.open(dir.resolve(f + ".db"))) {
            var service = new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            new PeleaRepository(db).save(new Pelea(f, "Ana Pérez", "Bea Ruiz", 1, jueces, EstadoPelea.TERMINADA,
                    "2026-12-14"));
            new RoundRepository(db).save(new Round(f, 1, EstadoRound.CERRADO, 1L, 2L, false));
            int[][] puntos = jueces == 3 ? new int[][] {{10, 9}, {9, 10}, {10, 10}} : new int[][] {{10, 9}, {9, 10}};
            for (int j = 0; j < jueces; j++) {
                new TarjetaRoundRepository(db).save(new TarjetaRound(f, j + 1, 1, puntos[j][0], puntos[j][1],
                        EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 1L));
                new TarjetaFinalRepository(db).save(new TarjetaFinal(f, j + 1, "ab".repeat(32), 1L), "firma");
            }
            if (eligen > 0) {
                service.pedirDesempate(f);
            }
            for (int j = 1; j <= eligen; j++) {
                service.capturarDesempate(f, j, j % 2 == 1 ? Esquina.ROJA : Esquina.AZUL);
            }
            var img = FxTest.onFx(() -> {
                var root = new StackPane((Parent) ResultStepScreen.build(service, () -> f, Optional::empty, () -> { },
                        (n, s) -> { }, id -> null, (o, s) -> true, null, (o, t, h, q) -> false));
                root.getStyleClass().add("content");
                var scene = new Scene(root, 1280, 800);
                Theme.apply(scene);
                root.applyCss();
                root.layout();
                return scene.snapshot(null);
            });
            var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < buf.getHeight(); y++) {
                for (int x = 0; x < buf.getWidth(); x++) {
                    buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                }
            }
            ImageIO.write(buf, "png", file.toFile());
        }
    }
}
