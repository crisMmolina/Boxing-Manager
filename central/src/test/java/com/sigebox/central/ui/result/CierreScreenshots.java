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
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Captura la confirmación de «Cerrar pelea» (DSK-057) en los dos temas, tal como la arma el diálogo de la app.
 * No corre en CI: solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>} y una pantalla disponible.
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
        var sinNada = new ResultStepScreen.Sellado(null, pelea, List.of(), List.of());
        for (var mode : Theme.Mode.values()) {
            String suffix = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            write(out.resolve("confirmar-cierre-" + suffix + ".png"), capture(mode, sellado));
            write(out.resolve("confirmar-cierre-sin-numero-" + suffix + ".png"), capture(mode, sinNada));
        }
    }

    /** La confirmación en una ventana mostrada, como en la app: así el anillo de foco sale en la captura. */
    private static WritableImage capture(Theme.Mode mode, ResultStepScreen.Sellado sellado) throws Exception {
        var stage = FxTest.onFx(() -> {
            if (Theme.mode() != mode) {
                Theme.toggle();
            }
            var content = ResultStepScreen.confirmacion(sellado, () -> { }, () -> { });
            content.setPadding(new Insets(24));
            var scene = new Scene(content);
            Theme.apply(scene);
            var s = new Stage();
            s.setScene(scene);
            s.show();
            s.requestFocus();
            return s;
        });
        Thread.sleep(500);
        return FxTest.onFx(() -> {
            var img = stage.getScene().snapshot(null);
            stage.close();
            return img;
        });
    }

    private static void write(Path file, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }
}
