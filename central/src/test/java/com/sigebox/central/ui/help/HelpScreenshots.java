package com.sigebox.central.ui.help;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.server.JudgeHub.Presencia;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.Pelea;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * Capturas «después» de DSK-064 para design-critic: En vivo a 1100 × 700 con un juez sin conexión y el botón
 * «Cómo reconectar», con el panel cerrado y abierto, en los dos temas. La ventana se arma como en {@code App}: barra
 * lateral, contenido con desplazamiento y el panel a la derecha. No corre en CI: solo con
 * {@code SIGEBOX_SCREENSHOTS=<carpeta>} y una pantalla disponible.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class HelpScreenshots {

    private static final String F = "pelea-1";

    @TempDir
    Path tmp;

    @Test
    void capturaElBotonYElPanelEnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true); // capturas quietas
            return null;
        });
        HelpPanel.estado(() -> new HelpPanel.Estado("192.168.43.1:8765", 2, 3)); // datos de ejemplo
        try (var db = Database.open(tmp.resolve("envivo.db"))) {
            var service = enVivo(db);
            for (var mode : Theme.Mode.values()) {
                var suffix = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
                write(out.resolve("despues-cerrado-" + suffix + ".png"), capture(mode, service, false));
                write(out.resolve("despues-panel-" + suffix + ".png"), capture(mode, service, true));
            }
        } finally {
            HelpPanel.estado(null);
            Theme.setReducedMotion(null);
        }
    }

    private static RoundService enVivo(Database db) {
        new PeleaRepository(db).save(new Pelea(F, "Marco Reyes", "Luis Vega", 3, 3, EstadoPelea.EN_CURSO,
                "2026-11-30"));
        var seats = new LugarJuezRepository(db);
        seats.save(new LugarJuez(F, 1, "Ana Torres", "A", "fp", EstadoConexion.CONECTADO, "central", 1L));
        seats.save(new LugarJuez(F, 2, "María López", "B", "fp", EstadoConexion.DESCONECTADO, "central", 1L));
        seats.save(new LugarJuez(F, 3, "Diego Cruz", "C", "fp", EstadoConexion.CONECTADO, "central", 1L));
        var service = new RoundService(db, new RoundService.Broadcaster() {
            @Override
            public void roundOpened(String fightId, int round) {
            }

            @Override
            public void roundClosed(String fightId, int round, boolean forced) {
            }
        }, () -> 5_000L);
        service.openRound(F, 1);
        return service;
    }

    private static final JudgeHub.Presencias PRESENCIAS = new JudgeHub.Presencias() {
        @Override
        public List<Presencia> presencia(String fightId) {
            return List.of(new Presencia(1, Enlace.CONECTADO, 103_000), new Presencia(2, Enlace.SIN_CONEXION, 80_000),
                    new Presencia(3, Enlace.CONECTADO, 104_000));
        }

        @Override
        public long ahora() {
            return 105_000;
        }
    };

    /** La ventana de la central en En vivo, mostrada (así sale el anillo de foco); con el panel si {@code help}. */
    private static WritableImage capture(Theme.Mode mode, RoundService service, boolean help) throws Exception {
        var stage = FxTest.onFx(() -> {
            if (Theme.mode() != mode) {
                Theme.toggle();
            }
            var screens = new Screens<Node>();
            RoundsScreen.register(screens, service, () -> F, () -> { }, null, PRESENCIAS);
            var node = screens.show(RoundsScreen.ID);
            node.getStyleClass().add("screen");
            if (node instanceof Region r) {
                r.setMaxWidth(1100);
            }
            var page = new VBox(node);
            page.getStyleClass().add("content");
            page.setAlignment(Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            var root = new BorderPane(new StackPane(scroll));
            root.getStyleClass().add("app-root");
            var bar = new SideNav(Nav.STEPS, Nav.LINKS, RoundsScreen.ID, id -> { });
            bar.select(RoundsScreen.ID);
            root.setLeft(bar);
            var scene = new Scene(root, 1100, 700);
            Theme.apply(scene);
            var s = new Stage();
            s.setScene(scene);
            s.show();
            s.requestFocus();
            return s;
        });
        Thread.sleep(900); // el primer refresco de En vivo pinta las tarjetas
        FxTest.onFx(() -> {
            var reconnect = (Button) stage.getScene().getRoot().lookup(".reconnect");
            if (help) {
                reconnect.fire();
            } else {
                reconnect.requestFocus(); // el anillo de foco del botón nuevo
            }
            return null;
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
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }
}
