package com.sigebox.central.ui.result;

import com.sigebox.central.service.ResultServiceTest;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.Descuento;
import com.sigebox.core.model.Esquina;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Captura la confirmación de «Cerrar pelea» (DSK-057) en los dos temas, tal como la arma el diálogo de la app.
 * No corre en CI: solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class CierreScreenshots {

    @Test
    void capturaLaConfirmacionEnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var pelea = ResultServiceTest.Reference.load().pelea();
        var sellado = new ResultStepScreen.Sellado(3, pelea, List.of(1, 2, 3),
                List.of(new Descuento(1L, pelea.id(), 2, Esquina.ROJA, Descuento.PUNTOS, false, null)));
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        for (var mode : Theme.Mode.values()) {
            var img = FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                var content = ResultStepScreen.confirmacion(sellado, () -> { }, () -> { });
                content.setPadding(new Insets(24));
                var scene = new Scene(content);
                Theme.apply(scene);
                content.applyCss();
                content.layout();
                return scene.snapshot(null);
            });
            int w = (int) img.getWidth();
            int h = (int) img.getHeight();
            var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                }
            }
            ImageIO.write(buf, "png", out.resolve("confirmar-cierre-" + (mode == Theme.Mode.LIGHT ? "claro" : "oscuro")
                    + ".png").toFile());
        }
    }
}
