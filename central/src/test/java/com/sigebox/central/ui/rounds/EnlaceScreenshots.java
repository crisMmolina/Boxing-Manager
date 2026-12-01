package com.sigebox.central.ui.rounds;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.Conn;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.server.JudgeHub.Presencia;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.setup.SetupScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.core.protocol.Challenge;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.Join;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.Ping;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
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
 * Capturas de DSK-059 para design-critic: el aviso fijo de En vivo, el anillo de Reconectando… y «visto hace» en
 * Jueces. No corre en CI: solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class EnlaceScreenshots {

    private static final String F = "pelea-1";

    @TempDir
    Path tmp;

    @Test
    void capturaLosEstadosDeEnlace() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        try (var db = Database.open(tmp.resolve("envivo.db"))) {
            var service = enVivo(db);
            shots(out, "01-envivo-juez-caido", () -> RoundsScreen.build(service, null, null, () -> F, () -> { },
                    null, fija(105_000, new Presencia(1, Enlace.CONECTADO, 103_000),
                            new Presencia(2, Enlace.SIN_CONEXION, 80_000), new Presencia(3, Enlace.CONECTADO, 104_000))));
            shots(out, "02-envivo-reconectando", () -> RoundsScreen.build(service, null, null, () -> F, () -> { },
                    null, fija(105_000, new Presencia(1, Enlace.CONECTADO, 103_000),
                            new Presencia(2, Enlace.RECONECTANDO, 93_000), new Presencia(3, Enlace.CONECTADO, 104_000))));
        }
        try (var db = Database.open(tmp.resolve("jueces.db"))) {
            var now = new AtomicLong(100_000);
            var tokens = new SeatTokens();
            var fights = new FightService(db, tokens, () -> LocalDate.of(2026, 11, 30));
            var hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
            var fight = fights.create("Marco Reyes", "Luis Vega", 3, 3).id();
            var c1 = join(hub, fights, fight, 1, "Ana Torres");
            join(hub, fights, fight, 2, "María López");
            for (long t = 105_000; t <= 110_000; t += 5_000) { // el lugar 1 manda su PING cada 5 s
                now.set(t);
                hub.onMessage(c1.id(), Messages.encode(new Ping(t)));
            }
            now.set(112_000);
            var screen = new SetupScreen(fights, hub, 8765, () -> { }, com.sigebox.central.ui.LiveRefresh.DIRECT);
            var screens = new Screens<Node>();
            screen.register(screens, "jueces", "Jueces");
            shots(out, "03-jueces-visto-hace", () -> screens.show("jueces"));
            hub.close();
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
        new TarjetaRoundRepository(db).save(new TarjetaRound(F, 1, 1, 10, 9, EstadoTarjeta.ENVIADA,
                OrigenTarjeta.JUEZ, 1L));
        return service;
    }

    private static JudgeHub.Presencias fija(long ahora, Presencia... p) {
        return new JudgeHub.Presencias() {
            @Override
            public List<Presencia> presencia(String fightId) {
                return List.of(p);
            }

            @Override
            public long ahora() {
                return ahora;
            }
        };
    }

    private static final class FakeConn implements Conn {
        private static int next;
        final String id = "s" + (++next);
        final List<Message> sent = new ArrayList<>();

        @Override
        public String id() {
            return id;
        }

        @Override
        public void send(String text) {
            sent.add(Messages.decode(text));
        }

        @Override
        public void close(int code, String reason) {
        }
    }

    private static FakeConn join(JudgeHub hub, FightService fights, String fight, int seat, String name)
            throws Exception {
        var gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        var keys = gen.generateKeyPair();
        var device = "D-" + seat;
        var code = fights.invite(fight, seat, "192.168.0.2", 8765).code();
        var c = new FakeConn();
        hub.onOpen(c);
        var nonce = ((Challenge) c.sent.get(0)).nonce();
        var sig = DeviceProof.sign(keys.getPrivate(), DeviceProof.joinText(fight, seat, code, device, nonce));
        hub.onMessage(c.id(), Messages.encode(new Join(fight, seat, code, name, device,
                DeviceProof.encodePublicKey(keys.getPublic()), nonce, sig)));
        hub.approve(fight, seat);
        return c;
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
