package com.sigebox.central.ui.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.export.DescuentoExportadoTest.PeleaConDescuentos;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-125 (spec 014 §A): la tabla suma a la vista. Rounds como los puso el juez − DESC. = TOTAL. */
class DescuentoVisibleTest {

    @TempDir
    Path dir;

    private Database db;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
    }

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    private static List<String> textos(Node n) {
        var out = new ArrayList<String>();
        if (n instanceof Labeled l) {
            out.add(l.getText());
        } else if (n instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(h -> out.addAll(textos(h)));
        }
        return out;
    }

    /** Los textos de una fila de la tabla, por columna. */
    private static List<String> fila(GridPane tabla, int fila) {
        return tabla.getChildren().stream().filter(n -> GridPane.getRowIndex(n) == fila)
                .sorted(Comparator.comparingInt(GridPane::getColumnIndex))
                .flatMap(n -> textos(n).stream()).toList();
    }

    @Test
    void losRoundsMenosElDescuentoDanElTotalEnPantalla() throws Exception {
        var sheet = PeleaConDescuentos.delReporte(db);

        var fila = FxTest.onFx(() -> fila(ResultTable.v7(sheet), 2));

        assertEquals(List.of("Juez 1 · Juez Ficticio", "10", "10", "10", "10", "10", "9", "−2", "—", "28", "29",
                "Azul"), fila);
    }

    @Test
    void laTablaDiceEnQueRoundFueElDescuento() throws Exception {
        var sheet = PeleaConDescuentos.delReporte(db);

        var textos = FxTest.onFx(() -> textos(ResultTable.v7(sheet)));

        assertTrue(textos.contains("Descuentos: R1 Roja −2"), textos.toString());
    }

    @Test
    void elDescuentoDeUnRoundQueNoCuentaSeAvisa() throws Exception {
        var sheet = PeleaConDescuentos.conDescuentoSinContar(db);

        var tabla = FxTest.onFx(() -> ResultTable.v7(sheet));
        var textos = FxTest.onFx(() -> textos(tabla));

        assertEquals(List.of("Juez 1 · Juez Ficticio", "10", "10", "10", "10", "—", "−1", "—", "19", "20", "Azul"),
                FxTest.onFx(() -> fila(tabla, 2)));
        assertTrue(textos.contains("Descuentos: R1 Roja −1 · No contó en el total: R3 Azul −1"), textos.toString());
        assertFalse(textos.toString().contains("R3 Roja"), "un descuento anulado no sale: " + textos);
    }

    /** La pantalla dentro de la app, con su barra lateral. */
    private Scene escena(Database base, int ancho, int alto) {
        var pantalla = ResultStepScreen.build(PeleaConDescuentos.servicio(base), () -> PeleaConDescuentos.ID,
                Optional::empty, () -> { }, (n, s) -> { });
        var bar = new SideNav(Nav.STEPS, Nav.LINKS, RoundsScreen.ID, x -> { });
        Nav.apply(bar, ResultStepScreen.ID);
        var page = new VBox(pantalla);
        page.getStyleClass().add("content");
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        var root = new BorderPane(new StackPane(scroll));
        root.getStyleClass().add("app-root");
        root.setLeft(bar);
        var scene = new Scene(root, ancho, alto);
        Theme.apply(scene);
        root.applyCss();
        root.layout();
        return scene;
    }

    @Test
    void conDoceRoundsYDescuentosNadaSeRecortaA1280() throws Exception {
        PeleaConDescuentos.densa(db);
        var recortados = FxTest.onFx(() -> {
            var tabla = (GridPane) escena(db, 1280, 800).getRoot().lookup(".resultado-tabla");
            return tabla.getChildren().stream().filter(Labeled.class::isInstance).map(Labeled.class::cast)
                    .filter(l -> !l.getStyleClass().contains("resultado-juez")) // se corta a propósito, con tooltip
                    .filter(l -> !l.isWrapText() && l.getWidth() + 0.5 < l.prefWidth(-1)).map(Labeled::getText)
                    .toList();
        });
        assertEquals(List.of(), recortados);
    }

    /** Capturas y archivos para la revisión de diseño; no corre en la CI. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeLosDescuentos() throws Exception {
        var out = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        for (var caso : List.of("reporte", "sin-contar", "densa")) {
            try (var base = Database.open(dir.resolve(caso + ".db"))) {
                var sheet = switch (caso) {
                    case "reporte" -> PeleaConDescuentos.delReporte(base);
                    case "sin-contar" -> PeleaConDescuentos.conDescuentoSinContar(base);
                    default -> PeleaConDescuentos.densa(base);
                };
                var export = new ExportService();
                Files.write(out.resolve(caso + ".pdf"), export.pdf(sheet));
                Files.write(out.resolve(caso + ".xlsx"), export.xlsx(sheet));
                Files.writeString(out.resolve(caso + ".csv"), export.csv(sheet));
                for (var mode : List.of(Theme.Mode.DARK, Theme.Mode.LIGHT)) {
                    for (int[] t : new int[][] {{1280, 800}, {1100, 700}}) {
                        var png = out.resolve(caso + "-" + t[0] + (mode == Theme.Mode.LIGHT ? "-claro" : "-oscuro")
                                + ".png");
                        FxTest.onFx(() -> {
                            if (Theme.mode() != mode) {
                                Theme.toggle();
                            }
                            var scene = escena(base, t[0], t[1]);
                            scene.snapshot(null); // el primer dibujo de una escena nueva sale a medias
                            var foto = scene.snapshot(null);
                            var buf = new BufferedImage(t[0], t[1], BufferedImage.TYPE_INT_ARGB);
                            for (int y = 0; y < t[1]; y++) {
                                for (int x = 0; x < t[0]; x++) {
                                    buf.setRGB(x, y, foto.getPixelReader().getArgb(x, y));
                                }
                            }
                            ImageIO.write(buf, "png", png.toFile());
                            return null;
                        });
                    }
                }
            }
        }
    }
}
