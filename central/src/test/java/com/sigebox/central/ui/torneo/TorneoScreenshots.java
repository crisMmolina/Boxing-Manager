package com.sigebox.central.ui.torneo;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LlaveRepository;
import com.sigebox.central.db.ResultadoPapelRepository;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.torneo.FilaConcentrado;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-076: captura «Torneo» vacío, el archivo rechazado, la revisión del concentrado (con y sin el panel de una fila)
 * y Divisiones, en los dos temas a 1280 × 800. Solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}. Datos inventados.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class TorneoScreenshots {

    private static final String EVENTO = "ev-copa";

    @TempDir
    Path dir;

    @Test
    void capturaElTorneoEnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        var db = Database.open(dir.resolve("torneo.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
        var query = new TorneoQuery(db, () -> Optional.of(EVENTO));
        var malo = Files.writeString(dir.resolve("concentrado.csv"), "no es excel");

        cada(out, "torneo-vacio", s -> FxTest.onFx(() -> app(query, ConcentradoScreen.TORNEO, null, null)));
        cada(out, "concentrado-rechazado", s -> FxTest.onFx(() -> app(query, ConcentradoScreen.TORNEO, malo,
                r -> boton(r, "Subir concentrado").fire())));

        query.torneo().revisar(EVENTO, filas());
        query.torneo().descartar(EVENTO, 14);
        cada(out, "concentrado-revision", s -> FxTest.onFx(() -> app(query, ConcentradoScreen.ID, null, null)));
        cada(out, "concentrado-corregir-fila", s -> FxTest.onFx(() -> app(query, ConcentradoScreen.ID, null,
                r -> menu(r, "Más acciones de la fila 6").getItems().get(0).fire())));

        var divisiones = query.torneo().confirmar(EVENTO);
        estados(db, divisiones);
        cada(out, "divisiones", s -> FxTest.onFx(() -> app(query, ConcentradoScreen.TORNEO, null,
                r -> menu(r, "Más acciones de la división Femenil · Sub 15 (2012-2013) · 54 kg").getItems().get(0).fire())));
        db.close();
    }

    /** Doce filas inventadas: listas, una repetida, una sin peso, una con rama no reconocida y una descartada. */
    private static List<FilaConcentrado> filas() {
        return List.of(
                FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15 (2012-2013)", "54"),
                FilaConcentrado.cruda(4, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15 (2012 - 2013)", "54 kg"),
                FilaConcentrado.cruda(5, "Ana Ficticia Uno", "Club Este", "Femenil", "SUB 17", "60"),
                FilaConcentrado.cruda(6, "Carla Ficticia Tres", "Club Oeste", "Femenil", "SUB 15 (2012-2013)", null),
                FilaConcentrado.cruda(7, "Dora Ficticia Cuatro", "Club Norte", "Mixto", "SUB 15 (2012-2013)", "54"),
                FilaConcentrado.cruda(8, "Elena Ficticia Cinco", "Club Centro", "Femenil", "SUB 15 (2012-2013)", "57"),
                FilaConcentrado.cruda(9, "Diego Ficticio Seis", "Club Este", "Varonil", "SUB 17", "mas de 90 kg"),
                FilaConcentrado.cruda(10, "Elias Ficticio Siete", "Club Oeste", "VARONIL", "SUB 17", "MAS 90 KG"),
                FilaConcentrado.cruda(11, "Fabian Ficticio Ocho", "Club Sur", "Varonil", "SUB 17", "+90"),
                FilaConcentrado.cruda(12, "Gael Ficticio Nueve", "Club Centro", "Varonil", "SUB 19", "75"),
                FilaConcentrado.cruda(13, "Hugo Ficticio Diez", "Club Norte", "Varonil", "SUB 19", "75"),
                FilaConcentrado.cruda(14, "Ivan Ficticio Once", "Club Norte", "Varonil", "SUB 19", "ochenta"));
    }

    /** Una sorteada, una bloqueada y una en curso, para que se vean sus chips. */
    private static void estados(Database db, List<Division> ds) {
        var llaves = new LlaveRepository(db);
        for (var d : ds) {
            if (d.peso().equals("+90")) {
                llaves.guardar(d.id(), 4);
                llaves.bloquear(d.id(), 1L, "boton");
                long c = new CombateRepository(db).save(
                        new CombateRepository.CombateRow(0, d.id(), 1, 1, null, null, null, null, false));
                new ResultadoPapelRepository(db).save(new ResultadoPapelRepository.ResultadoPapelRow(0, c, "ROJA",
                        "WO", null, null, null, null, 1L, false, null, null));
            } else if (d.peso().equals("75")) {
                llaves.guardar(d.id(), 2);
                llaves.registrarSorteo(d.id(), 7L, List.of(), 1L);
                llaves.bloquear(d.id(), 1L, "boton");
            }
        }
    }

    @FunctionalInterface
    private interface Captura {
        WritableImage tomar(String suffix) throws Exception;
    }

    private static void cada(Path out, String nombre, Captura captura) throws Exception {
        for (var mode : Theme.Mode.values()) {
            String suffix = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            write(out.resolve(nombre + "-" + suffix + ".png"), captura.tomar(suffix));
        }
    }

    /** La pantalla {@code id} dentro de la ventana principal, como la arma {@code App}, con «Torneo» en la barra. */
    private static WritableImage app(TorneoQuery query, String id, Path archivo, Consumer<Parent> antes) {
        var dialogos = new ConcentradoScreenTest.Dialogos();
        dialogos.archivo = archivo;
        var screens = new Screens<Node>();
        ConcentradoScreen.register(screens, query, x -> { }, dialogos, LiveRefresh.DIRECT);
        var root = new BorderPane();
        root.getStyleClass().add("app-root");
        var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
        Nav.apply(bar, ConcentradoScreen.TORNEO);
        bar.showProgress("Copa Inventada", 0, 0);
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
        var scene = new Scene(root, 1280, 800);
        Theme.apply(scene);
        root.applyCss();
        root.layout();
        if (antes != null) {
            antes.accept((Parent) node);
            root.applyCss();
            root.layout();
        }
        var img = scene.snapshot(null);
        scene.setRoot(new StackPane());
        return img;
    }

    private static javafx.scene.control.Button boton(Parent root, String texto) {
        return ConcentradoScreenTest.all(root).stream()
                .filter(n -> n instanceof javafx.scene.control.Button b && texto.equals(b.getText()))
                .map(javafx.scene.control.Button.class::cast).findFirst().orElseThrow();
    }

    private static ActionMenu menu(Parent root, String accesible) {
        return ConcentradoScreenTest.menu(root, accesible);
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
