package com.sigebox.central.ui.rounds;

import com.sigebox.central.App;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.TarjetaRound;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * Capturas de DSK-065: En vivo tal como lo registra la app ({@link App#enVivo}), con la tarjeta Descuentos, un
 * descuento vigente y uno anulado. No corre en CI: solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class EnVivoDeLaAppScreenshots {

    private static final String F = "pelea-1";

    @TempDir
    Path tmp;

    @Test
    void capturaEnVivoConLaTarjetaDescuentos() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        try (var db = Database.open(tmp.resolve("envivo.db"))) {
            var hub = new JudgeHub(db, new SeatTokens(), ServerEvents.NONE);
            try {
                var rounds = pelea(db);
                var terminar = new TerminarEnVivo(TerminationService.forHub(db, hub), ResultService.forHub(db, hub),
                        TerminarEnVivo.DIALOGS, closed -> { });
                shots(out, "01-envivo-app-descuentos", () -> {
                    var screens = new Screens<Node>();
                    App.enVivo(screens, db, hub, rounds, () -> F, () -> { }, terminar);
                    return screens.show(RoundsScreen.ID);
                });
            } finally {
                hub.close();
            }
        }
    }

    /** Pelea en el round 2 con tres jueces, un descuento vigente a la azul y uno anulado a la roja. */
    private static RoundService pelea(Database db) {
        new PeleaRepository(db).save(new Pelea(F, "Marco Reyes", "Luis Vega", 3, 3, EstadoPelea.EN_CURSO,
                "2026-12-01"));
        var seats = new LugarJuezRepository(db);
        seats.save(new LugarJuez(F, 1, "Ana Torres", "A", "fp", EstadoConexion.CONECTADO, "central", 1L));
        seats.save(new LugarJuez(F, 2, "María López", "B", "fp", EstadoConexion.CONECTADO, "central", 1L));
        seats.save(new LugarJuez(F, 3, "Diego Cruz", "C", "fp", EstadoConexion.CONECTADO, "central", 1L));
        var rounds = new RoundService(db, new RoundService.Broadcaster() {
            @Override
            public void roundOpened(String fightId, int round) {
            }

            @Override
            public void roundClosed(String fightId, int round, boolean forced) {
            }
        }, () -> 5_000L);
        rounds.openRound(F, 1);
        rounds.closeRound(F, 1, RoundService.CONFIRM_WORD);
        rounds.openRound(F, 2);
        new TarjetaRoundRepository(db).save(new TarjetaRound(F, 1, 2, 10, 9, EstadoTarjeta.ENVIADA,
                OrigenTarjeta.JUEZ, 1L));
        var descuentos = new DescuentoService(db, ServerEvents.NONE, () -> 5_000L);
        descuentos.poner(F, 1, Esquina.AZUL);
        long equivocado = descuentos.poner(F, 2, Esquina.ROJA);
        descuentos.anular(equivocado, "era a la azul");
        return rounds;
    }

    private static void shots(Path out, String name, Supplier<Node> screen) throws Exception {
        for (var mode : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            var suffix = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            write(out.resolve(name + "-" + suffix + ".png"), FxTest.onFx(() -> snapshot(screen.get())));
        }
    }

    private static WritableImage snapshot(Node node) {
        node.getStyleClass().add("screen");
        if (node instanceof Region r) {
            r.setMaxWidth(1100);
        }
        var page = new VBox(node);
        page.getStyleClass().add("content");
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        var root = new BorderPane(new StackPane(scroll));
        root.getStyleClass().add("app-root");
        var scene = new Scene(root, 1280, 800);
        Theme.apply(scene);
        root.applyCss();
        root.layout();
        var img = scene.snapshot(null);
        scene.setRoot(new StackPane());
        return img;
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
