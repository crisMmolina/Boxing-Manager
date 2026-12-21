package com.sigebox.central.ui.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DescuentoRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.ResultServiceTest;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.Cifra;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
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
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-105 · Resultado v7 (docs/design/v7.md §8.2, referencia box-central-laptop.pdf p.5): el banner del ganador, la
 * tabla con R/A por round, descuentos y totales, el conteo de tarjetas firmadas y el grupo de exportar. Los números
 * salen de {@code core}; la pantalla no calcula nada. Usa la pelea de referencia (dividida 2–1 Roja) y datos inventados.
 */
class ResultadoV7Test {

    private static final String F = "PELEA1";

    @TempDir
    Path dir;

    private Database db;
    private ResultService service;
    private ResultServiceTest.Reference ref;
    private String fight;
    private final List<String> guardados = new ArrayList<>();
    /** Las bases de las capturas: cada estado tiene la suya y se cierran al final. */
    private final List<Database> dbs = new ArrayList<>();

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        ref = ResultServiceTest.Reference.load();
        fight = ref.pelea().id();
        service = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
    }

    @AfterEach
    void tearDown() {
        db.close();
        dbs.forEach(Database::close);
    }

    /** Todas las tarjetas finales de la pelea de referencia, de los jueces que se indiquen. */
    private void firmadas(int... jueces) {
        for (int seat : jueces) {
            new TarjetaFinalRepository(db).save(new TarjetaFinal(fight, seat, "ab".repeat(32), 1L), "firma");
        }
    }

    private Node pantalla() {
        return ResultStepScreen.build(service, () -> fight, Optional::empty, () -> { }, (n, s) -> { });
    }

    private static List<Node> nodos(Node root) {
        var out = new ArrayList<Node>();
        out.add(root);
        if (root instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(nodos(c)));
        }
        return out;
    }

    private static List<String> textos(Node root) {
        return nodos(root).stream().filter(Labeled.class::isInstance).map(n -> ((Labeled) n).getText())
                .filter(t -> t != null && !t.isBlank()).toList();
    }

    private static Node banner(Node root) {
        return nodos(root).stream().filter(n -> n.getStyleClass().contains("resultado-banner")).findFirst()
                .orElse(null);
    }

    @Test
    void elBannerVaEnElColorDelGanadorConElMarcador() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        firmadas(1, 2, 3);
        var root = FxTest.onFx(this::pantalla);

        var b = FxTest.onFx(() -> banner(root));
        assertNotNull(b, "sin banner con las tarjetas finales firmadas");
        assertTrue(b.getStyleClass().contains("banner-red"), b.getStyleClass().toString());
        var texts = FxTest.onFx(() -> textos(root));
        assertTrue(texts.contains("RESULTADO FINAL"), texts.toString());
        assertTrue(texts.contains("GANA ROJA"), texts.toString());
        assertTrue(texts.contains(ref.pelea().esquinaRoja() + " vence a " + ref.pelea().esquinaAzul()
                + " por decisión dividida (WP)"), texts.toString());
        var marcador = FxTest.onFx(() -> nodos(root).stream().filter(Cifra.class::isInstance)
                .map(c -> ((Cifra) c).getText()).toList());
        assertTrue(marcador.contains("2:1"), marcador.toString());
    }

    @Test
    void laTablaTieneRAPorRoundDescuentosYTotales() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        firmadas(1, 2, 3);
        new DescuentoRepository(db).save(fight, 2, Esquina.ROJA, 1L); // un −1 a la Roja en el round 2
        var root = FxTest.onFx(this::pantalla);
        var texts = FxTest.onFx(() -> textos(root));
        var sheet = service.sheet(fight);
        int rounds = ref.pelea().rounds();

        for (int r = 1; r <= rounds; r++) {
            assertTrue(texts.contains("ROUND " + r), "encabezado de round " + r + ": " + texts);
        }
        assertTrue(texts.contains("DESC."), texts.toString());
        assertTrue(texts.contains("TOTAL"), texts.toString());
        assertTrue(texts.contains("GANADOR"), texts.toString());
        assertEquals(rounds + 2, texts.stream().filter("R"::equals).count(), "R por round, descuentos y total");
        assertEquals(rounds + 2, texts.stream().filter("A"::equals).count(), "A por round, descuentos y total");
        for (var row : sheet.rows()) {
            assertTrue(texts.contains(String.valueOf(row.totalRed())), "total rojo del juez " + row.seat());
            assertTrue(texts.contains(String.valueOf(row.totalBlue())), "total azul del juez " + row.seat());
        }
        assertTrue(texts.contains("−1"), "el descuento de la referencia (−1) va en su columna: " + texts);
        assertFalse(texts.contains("Suma"), texts.toString());
        assertFalse(texts.contains("Descuentos"), texts.toString());
    }

    @Test
    void diceTarjetasFinalesFirmadasNDeM() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        firmadas(1, 2, 3);
        var todas = FxTest.onFx(() -> textos(pantalla()));
        assertTrue(todas.stream().anyMatch(t -> t.contains("Tarjetas finales firmadas: 3 de 3")), todas.toString());

        // Otra base con solo dos tarjetas finales: la pelea aún no tiene ganador que mostrar.
        var otra = Database.open(dir.resolve("dos.db"));
        try {
            var servicio = new ResultService(otra, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            ref.into(otra, EstadoPelea.TERMINADA);
            new TarjetaFinalRepository(otra).save(new TarjetaFinal(fight, 1, "ab".repeat(32), 1L), "firma");
            new TarjetaFinalRepository(otra).save(new TarjetaFinal(fight, 2, "ab".repeat(32), 1L), "firma");
            var root = FxTest.onFx(() -> ResultStepScreen.build(servicio, () -> fight, Optional::empty, () -> { },
                    (n, s) -> { }));
            var dos = FxTest.onFx(() -> textos(root));
            assertTrue(dos.stream().anyMatch(t -> t.contains("Tarjetas finales firmadas: 2 de 3")), dos.toString());
            assertNull(FxTest.onFx(() -> banner(root)), "sin las tres tarjetas no hay ganador que mostrar");
        } finally {
            otra.close();
        }
    }

    @Test
    void pdfCsvYExcelVanJuntos() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        firmadas(1, 2, 3);
        var root = FxTest.onFx(() -> ResultStepScreen.build(service, () -> fight, Optional::empty, () -> { },
                (n, s) -> { }, f -> null, (owner, sellado) -> true, null, DesempatePanel.DIALOGO, null,
                new ExportService(), (owner, nombre, datos) -> {
                    guardados.add(nombre + ":" + datos.length);
                    return nombre;
                }));

        var pdf = FxTest.onFx(() -> (Button) root.lookup("#exportar-pdf"));
        var csv = FxTest.onFx(() -> (Button) root.lookup("#exportar-csv"));
        var xlsx = FxTest.onFx(() -> (Button) root.lookup("#exportar-xlsx"));
        assertNotNull(pdf, "sin botón PDF");
        assertNotNull(csv, "sin botón CSV");
        assertNotNull(xlsx, "sin botón Excel");
        assertTrue(FxTest.onFx(() -> pdf.getParent() == csv.getParent() && csv.getParent() == xlsx.getParent()),
                "PDF, CSV y Excel van en el mismo grupo");
        assertTrue(FxTest.onFx(() -> pdf.getParent().getStyleClass().contains("exportar-grupo")));
        FxTest.onFx(() -> {
            pdf.fire();
            csv.fire();
            xlsx.fire();
            return null;
        });
        assertEquals(3, guardados.size(), guardados.toString());
        assertTrue(guardados.get(0).contains(".pdf:"), guardados.toString());
        assertTrue(guardados.get(1).contains(".csv:"), guardados.toString());
        assertTrue(guardados.get(2).contains(".xlsx:"), guardados.toString());
    }

    /** Tres jueces 10–9, 9–10 y 10–10 con sus tarjetas finales: la suma empata 29–29 y el desempate queda pendiente. */
    private static void empateDeTres(Database base) {
        new PeleaRepository(base).save(new Pelea(F, "Ana", "Bea", 1, 3, EstadoPelea.TERMINADA, "2026-12-14"));
        new RoundRepository(base).save(new Round(F, 1, EstadoRound.CERRADO, 1L, 2L, false));
        int[][] tarjetas = {{10, 9}, {9, 10}, {10, 10}};
        for (int j = 0; j < tarjetas.length; j++) {
            new TarjetaRoundRepository(base).save(new TarjetaRound(F, j + 1, 1, tarjetas[j][0], tarjetas[j][1],
                    EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 1L));
            new TarjetaFinalRepository(base).save(new TarjetaFinal(F, j + 1, "ab".repeat(32), 1L), "firma");
        }
    }

    @Test
    void empateSinDesempateNoPintaGanador() throws Exception {
        empateDeTres(db);
        var root = FxTest.onFx(() -> ResultStepScreen.build(service, () -> F, Optional::empty, () -> { },
                (n, s) -> { }));

        var b = FxTest.onFx(() -> banner(root));
        assertNotNull(b, "el empate también muestra su banner");
        assertTrue(b.getStyleClass().contains("banner-marino"), b.getStyleClass().toString());
        var texts = FxTest.onFx(() -> textos(root));
        assertFalse(texts.stream().anyMatch(t -> t.startsWith("GANA ")), "un empate no tiene ganador: " + texts);
        assertTrue(texts.contains("EMPATE"), texts.toString());
    }

    /** Una pantalla del paso Resultado en su estado, con su propia base (datos inventados). */
    private Node estado(String nombre) throws Exception {
        var base = Database.open(dir.resolve(nombre + ".db"));
        dbs.add(base);
        var servicio = new ResultService(base, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        String id = fight;
        switch (nombre) {
            case "sin-pelea" -> id = null;
            case "en-curso" -> {
                ref.into(base, EstadoPelea.EN_CURSO);
            }
            case "esperando-tarjetas" -> {
                ref.into(base, EstadoPelea.TERMINADA);
                for (int seat = 1; seat <= 2; seat++) {
                    new TarjetaFinalRepository(base).save(new TarjetaFinal(fight, seat, "ab".repeat(32), 1L), "firma");
                }
            }
            case "listo-para-cerrar" -> {
                ref.into(base, EstadoPelea.TERMINADA);
                for (int seat = 1; seat <= 3; seat++) {
                    new TarjetaFinalRepository(base).save(new TarjetaFinal(fight, seat, "ab".repeat(32), 1L), "firma");
                }
            }
            case "cerrada" -> {
                ref.into(base, EstadoPelea.TERMINADA);
                for (int seat = 1; seat <= 3; seat++) {
                    new TarjetaFinalRepository(base).save(new TarjetaFinal(fight, seat, "ab".repeat(32), 1L), "firma");
                }
                servicio.close(fight);
            }
            case "empate-desempate" -> {
                empateDeTres(base);
                id = F;
            }
            default -> throw new IllegalArgumentException(nombre);
        }
        var fightId = id;
        return ResultStepScreen.build(servicio, () -> fightId, Optional::empty, () -> { }, (n, s) -> { },
                f -> fightId == null ? null : 8, (owner, sellado) -> true, null, DesempatePanel.DIALOGO, null,
                new ExportService(), Exportar.DIALOGO);
    }

    /** Captura cada estado del paso Resultado en claro y oscuro a 1280×800 (docs/design/v7.md, referencia p.5). */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaResultadoEnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        for (var nombre : List.of("listo-para-cerrar", "en-curso", "esperando-tarjetas", "empate-desempate", "cerrada",
                "sin-pelea")) {
            var pantalla = FxTest.onFx(() -> estado(nombre));
            for (var mode : Theme.Mode.values()) {
                FxTest.onFx(() -> {
                    if (Theme.mode() != mode) {
                        Theme.toggle();
                    }
                    return null;
                });
                String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
                captura(out.resolve(nombre + "-" + sufijo + ".png"), pantalla);
            }
        }
        Files.copy(out.resolve("listo-para-cerrar-claro.png"), out.resolve("1280.png"),
                StandardCopyOption.REPLACE_EXISTING);
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
    }

    private static void captura(Path archivo, Node pantalla) throws Exception {
        WritableImage img = FxTest.onFx(() -> {
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            var bar = new SideNav(Nav.STEPS, Nav.LINKS, RoundsScreen.ID, x -> { });
            Nav.apply(bar, ResultStepScreen.ID);
            root.setLeft(bar);
            var page = new VBox(pantalla);
            page.getStyleClass().add("content");
            page.setAlignment(Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            root.setCenter(new StackPane(scroll));
            var scene = new Scene(root, 1280, 800);
            Theme.apply(scene);
            root.applyCss();
            root.layout();
            scene.snapshot(null); // el primer dibujo de una escena nueva sale a medias: se descarta
            return scene.snapshot(null);
        });
        var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < buf.getHeight(); y++) {
            for (int x = 0; x < buf.getWidth(); x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", archivo.toFile());
    }
}
