package com.sigebox.central.ui.result;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.ResultServiceTest;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.TarjetaFinal;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-070: captura «Exportar esta pelea» en la ventana de resultado y «Reporte del evento» en Evento y Resultado,
 * habilitado y deshabilitado, en los dos temas a 1280 × 800. Solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class ReporteScreenshots {

    @TempDir
    Path dir;

    @Test
    void capturaLasExportacionesEnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });

        // La ventana de una pelea cerrada.
        var db = Database.open(dir.resolve("pelea.db"));
        var ref = ResultServiceTest.Reference.load();
        var results = results(db);
        ref.into(db, EstadoPelea.TERMINADA);
        for (int seat = 1; seat <= ref.pelea().jueces(); seat++) {
            new TarjetaFinalRepository(db).save(new TarjetaFinal(ref.pelea().id(), seat, "ab".repeat(32), 1L), "firma");
        }
        results.close(ref.pelea().id());
        var sheet = results.sheet(ref.pelea().id());

        // Un evento de tres peleas: la 1 cerrada y las demás sin empezar; luego, la 2 cerrada y la 3 saltada.
        var edb = Database.open(dir.resolve("evento.db"));
        var funciones = new FuncionService(edb, new FightService(edb, new SeatTokens(), () -> LocalDate.of(2026, 11, 9)));
        var eresults = results(edb);
        var flow = new FuncionFlow(funciones, new FuncionQuery(edb));
        var id = funciones.crear("Velada de mayo", LocalDate.of(2026, 11, 9), 3, 3, List.of(
                new Esquinas("Ana Pérez", "Bea Ruiz"), new Esquinas("Caro Díaz", "Dani Gómez"),
                new Esquinas("Eli Mora", "Fer Soto"))).id();
        var peleas = new PeleaRepository(edb);
        peleas.updateEstado(flow.start().id(), EstadoPelea.CERRADA);
        var reporte = new ReporteDelEvento(funciones, f -> null, new ExportService(), flow::funcionId,
                (o, n, d) -> n);

        for (var mode : Theme.Mode.values()) {
            String suffix = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            write(out.resolve("ventana-exportar-esta-pelea-" + suffix + ".png"), FxTest.onFx(() ->
                    snapshot(ResultScreen.content(new Stage(), sheet, new ExportService(), (o, n, d) -> n))));
            write(out.resolve("evento-reporte-deshabilitado-" + suffix + ".png"),
                    FxTest.onFx(() -> app(FuncionScreen.ID, flow, eresults, reporte)));
            write(out.resolve("resultado-reporte-deshabilitado-" + suffix + ".png"),
                    FxTest.onFx(() -> app(ResultStepScreen.ID, flow, eresults, reporte)));
        }

        peleas.updateEstado(flow.start().id(), EstadoPelea.CERRADA);
        funciones.saltar(id, 3);
        for (var mode : Theme.Mode.values()) {
            String suffix = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            write(out.resolve("evento-reporte-habilitado-" + suffix + ".png"),
                    FxTest.onFx(() -> app(FuncionScreen.ID, flow, eresults, reporte)));
            write(out.resolve("resultado-reporte-habilitado-" + suffix + ".png"),
                    FxTest.onFx(() -> app(ResultStepScreen.ID, flow, eresults, reporte)));
        }
        db.close();
        edb.close();
    }

    private static ResultService results(Database db) {
        return new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
    }

    /** La pantalla {@code id} dentro de la ventana principal, como la arma {@code App}. */
    private static WritableImage app(String id, FuncionFlow flow, ResultService results, ReporteDelEvento reporte) {
        var screens = new Screens<Node>();
        FuncionScreen.register(screens, flow, () -> { }, reporte);
        ResultStepScreen.register(screens, results, new ExportService(), () -> null, flow::peek, () -> { },
                f -> null, reporte);
        var root = new BorderPane();
        root.getStyleClass().add("app-root");
        var bar = new SideNav(Nav.STEPS, Nav.LINKS, RoundsScreen.ID, x -> { });
        Nav.apply(bar, id);
        root.setLeft(bar);
        var node = screens.show(id);
        node.getStyleClass().add("screen");
        if (node instanceof javafx.scene.layout.Region r) {
            r.setMaxWidth(1100);
        }
        var page = new VBox(node);
        page.getStyleClass().add("content");
        page.setAlignment(javafx.geometry.Pos.TOP_CENTER);
        var scroll = new javafx.scene.control.ScrollPane(page);
        scroll.setFitToWidth(true);
        root.setCenter(new StackPane(scroll));
        return snapshot(root);
    }

    private static WritableImage snapshot(Parent root) {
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
