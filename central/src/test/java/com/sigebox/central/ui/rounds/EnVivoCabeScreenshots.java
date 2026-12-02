package com.sigebox.central.ui.rounds;

import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.Esquina;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.scene.image.WritableImage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * Capturas de DSK-060: En vivo dentro de la ventana de la app (barra lateral incluida) a 1280 × 800, 1280 × 720,
 * 1280 × 680 y 1100 × 700, en claro y oscuro. No corre en CI: solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class EnVivoCabeScreenshots {

    @TempDir
    Path tmp;

    @Test
    void capturaEnVivoEnCadaTamano() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        try (var rig = rig("tres", 3)) {
            shots(out, "01-envivo-1280x800", rig, 1280, 800);
            shots(out, "02-envivo-1280x720", rig, 1280, 720);
            rig.caido(2);
            shots(out, "03-envivo-1280x680-juez-caido", rig, 1280, 680);
        }
        try (var rig = rig("cinco", 5)) {
            shots(out, "04-envivo-1280x680-cinco-jueces", rig, 1280, 680);
            rig.caido(4);
            shots(out, "05-envivo-1100x700-cinco-jueces", rig, 1100, 700);
        }
    }

    /** Pelea en el round 2 con un descuento vigente a la azul y uno anulado a la roja. */
    private EnVivoRig rig(String name, int jueces) throws Exception {
        var rig = new EnVivoRig(Files.createDirectories(tmp.resolve(name)), jueces);
        rig.descuentos.poner(EnVivoRig.F, 1, Esquina.AZUL);
        long equivocado = rig.descuentos.poner(EnVivoRig.F, 2, Esquina.ROJA);
        rig.descuentos.anular(equivocado, "era a la azul");
        return rig;
    }

    private static void shots(Path out, String name, EnVivoRig rig, double width, double height) throws Exception {
        for (var mode : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            var suffix = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            write(out.resolve(name + "-" + suffix + ".png"), FxTest.onFx(() -> {
                var escena = EnVivoEscena.montar(rig.pantalla(), width, height);
                try {
                    return escena.scene.snapshot(null);
                } finally {
                    escena.desmontar();
                }
            }));
        }
    }

    private static void write(Path file, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }
}
