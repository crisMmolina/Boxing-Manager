package com.sigebox.central.ui.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DescuentoRepository;
import com.sigebox.central.db.LugarJuezRepository;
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
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.LugarJuez;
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
import java.util.function.IntFunction;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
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
            assertTrue(texts.contains("R" + r), "encabezado de round " + r + ": " + texts);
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
        assertTrue(texts.contains("RESULTADO PENDIENTE"), "con el desempate pendiente: " + texts);
        assertFalse(texts.contains("RESULTADO FINAL"), "sin resultado final todavía: " + texts);
    }

    /** Doce rounds, cinco jueces con nombre y 120 para la Roja del juez 1: lo más ancho que puede tener la tabla. */
    private static void doceRoundsYCincoJueces(Database base, String id) {
        doceRoundsYCincoJueces(base, id, j -> "Nombre Ficticio " + j);
    }

    private static void doceRoundsYCincoJueces(Database base, String id, IntFunction<String> nombre) {
        new PeleaRepository(base).save(new Pelea(id, "Roja Ficticia", "Azul Ficticia", 12, 5,
                EstadoPelea.TERMINADA, "2026-12-14"));
        for (int r = 1; r <= 12; r++) {
            new RoundRepository(base).save(new Round(id, r, EstadoRound.CERRADO, 1L, 2L, false));
            for (int j = 1; j <= 5; j++) {
                int roja = j == 1 ? 10 : 9 + (r + j) % 2;
                int azul = 9 + (r * j) % 2;
                new TarjetaRoundRepository(base).save(new TarjetaRound(id, j, r, roja, azul, EstadoTarjeta.ENVIADA,
                        OrigenTarjeta.JUEZ, 1L));
            }
        }
        for (int j = 1; j <= 5; j++) {
            new LugarJuezRepository(base).save(new LugarJuez(id, j, nombre.apply(j), "A", "fp",
                    EstadoConexion.CONECTADO, "central", 1L));
            new TarjetaFinalRepository(base).save(new TarjetaFinal(id, j, "ab".repeat(32), 1L), "firma");
        }
    }

    /** Ningún texto de la tabla se recorta ni parte, y la tabla cabe en el ancho de la pantalla a 1280. */
    @Test
    void laTablaDe12RoundsYCincoJuecesSeLeeCompletaA1280() throws Exception {
        doceRoundsYCincoJueces(db, F);
        var scene = FxTest.onFx(() -> escena(ResultStepScreen.build(service, () -> F, Optional::empty, () -> { },
                (n, s) -> { })));
        var tabla = FxTest.onFx(() -> nodos(scene.getRoot()).stream()
                .filter(n -> n.getStyleClass().contains("resultado-tabla")).findFirst().orElseThrow());
        var recortados = FxTest.onFx(() -> nodos(tabla).stream().filter(Labeled.class::isInstance)
                .map(Labeled.class::cast)
                .filter(l -> l.getWidth() + 0.5 < l.prefWidth(-1) || l.getHeight() + 0.5 < l.prefHeight(-1))
                .map(Labeled::getText).toList());
        assertEquals(List.of(), recortados, "texto recortado a 1280");
        var partidos = FxTest.onFx(() -> nodos(tabla).stream()
                .filter(n -> n.getStyleClass().contains("resultado-juez")).map(Labeled.class::cast)
                .filter(Labeled::isWrapText).map(Labeled::getText).toList());
        assertEquals(List.of(), partidos, "el nombre del juez parte en dos líneas");
        var visible = FxTest.onFx(() -> {
            var pagina = nodos(scene.getRoot()).stream().filter(ScrollPane.class::isInstance).findFirst().orElseThrow();
            return pagina.localToScene(pagina.getLayoutBounds()).getMaxX();
        });
        var fin = FxTest.onFx(() -> tabla.localToScene(tabla.getBoundsInLocal()).getMaxX());
        assertTrue(fin <= visible, "la tabla no cabe a 1280: termina en " + fin + " y se ve hasta " + visible);
    }

    /**
     * Un nombre de 80 caracteres (el máximo del esquema) no puede recortar cifras ni totales: si no cabe, se recorta el
     * nombre, con su nombre completo en un tooltip. La línea de la columna JUEZ queda alineada con la de su fila.
     */
    @Test
    void conUnNombreDeOchentaCaracteresNoSeRecortaNingunaCifra() throws Exception {
        doceRoundsYCincoJueces(db, F, j -> (j + " " + "Nombre de juez de ochenta caracteres ".repeat(3))
                .substring(0, 80));
        var scene = FxTest.onFx(() -> escena(ResultStepScreen.build(service, () -> F, Optional::empty, () -> { },
                (n, s) -> { })));
        var tabla = FxTest.onFx(() -> nodos(scene.getRoot()).stream()
                .filter(n -> n.getStyleClass().contains("resultado-tabla")).findFirst().orElseThrow());
        var recortadas = FxTest.onFx(() -> nodos(tabla).stream().filter(Labeled.class::isInstance)
                .map(Labeled.class::cast).filter(l -> !l.getStyleClass().contains("resultado-juez"))
                .filter(l -> l.getWidth() + 0.5 < l.prefWidth(-1) || l.getHeight() + 0.5 < l.prefHeight(-1))
                .map(Labeled::getText).toList());
        assertEquals(List.of(), recortadas, "cifra o total recortado con un nombre de 80 caracteres");
        var visible = FxTest.onFx(() -> {
            var pagina = nodos(scene.getRoot()).stream().filter(ScrollPane.class::isInstance).findFirst().orElseThrow();
            return pagina.localToScene(pagina.getLayoutBounds()).getMaxX();
        });
        var fin = FxTest.onFx(() -> tabla.localToScene(tabla.getBoundsInLocal()).getMaxX());
        assertTrue(fin <= visible, "la tabla no cabe a 1280: termina en " + fin + " y se ve hasta " + visible);

        var jueces = FxTest.onFx(() -> nodos(tabla).stream().filter(n -> n.getStyleClass().contains("resultado-juez"))
                .map(Labeled.class::cast).toList());
        assertEquals(5, jueces.size());
        for (var juez : jueces) {
            var tip = FxTest.onFx(() -> juez.getTooltip());
            assertNotNull(tip, "sin tooltip con el nombre completo: " + juez.getText());
            assertEquals(juez.getText(), tip.getText(), "el tooltip trae el nombre completo");
        }
        var alineadas = FxTest.onFx(() -> {
            var celdas = nodos(tabla).stream().filter(n -> Integer.valueOf(2).equals(GridPane.getRowIndex(n))).toList();
            var juezFila = celdas.stream().filter(n -> Integer.valueOf(0).equals(GridPane.getColumnIndex(n)))
                    .findFirst().orElseThrow();
            var cifraFila = celdas.stream().filter(n -> Integer.valueOf(1).equals(GridPane.getColumnIndex(n)))
                    .findFirst().orElseThrow();
            return juezFila.localToScene(juezFila.getBoundsInLocal()).getMaxY()
                    == cifraFila.localToScene(cifraFila.getBoundsInLocal()).getMaxY();
        });
        assertTrue(alineadas, "la línea de la columna JUEZ no coincide con la de su fila");
    }

    @Test
    void elConteoDeTarjetasEsVerdeSoloConTodasFirmadas() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        firmadas(1, 2);
        var conteo = FxTest.onFx(() -> nodos(pantalla()).stream()
                .filter(n -> n instanceof Labeled l && l.getText() != null && l.getText().contains("firmadas"))
                .findFirst().orElseThrow());
        assertTrue(conteo.getStyleClass().contains("resultado-firmadas-pendientes"), conteo.getStyleClass().toString());
        assertFalse(conteo.getStyleClass().contains("resultado-firmadas"), conteo.getStyleClass().toString());
        assertFalse(((Labeled) conteo).getText().startsWith("✓"), ((Labeled) conteo).getText());
    }

    @Test
    void elConteoEsVerdeConTodasFirmadas() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        firmadas(1, 2, 3);
        var conteo = FxTest.onFx(() -> nodos(pantalla()).stream()
                .filter(n -> n instanceof Labeled l && l.getText() != null && l.getText().contains("firmadas"))
                .findFirst().orElseThrow());
        assertTrue(conteo.getStyleClass().contains("resultado-firmadas"), conteo.getStyleClass().toString());
        assertTrue(((Labeled) conteo).getText().startsWith("✓"), ((Labeled) conteo).getText());
    }

    /** El estado del encabezado va con un punto de 8 px delante (v7 §5.6), como gráfico de su texto. */
    @Test
    void elEstadoDelEncabezadoLlevaSuPunto() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        firmadas(1, 2, 3);
        var contexto = FxTest.onFx(() -> nodos(pantalla()).stream()
                .filter(n -> n.getStyleClass().contains("page-context")).findFirst().orElseThrow());
        var punto = FxTest.onFx(() -> ((Labeled) contexto).getGraphic());
        assertNotNull(punto, "sin punto junto a «" + ((Labeled) contexto).getText() + "»");
        assertTrue(punto.getStyleClass().contains("estado-punto"), punto.getStyleClass().toString());
        assertEquals(8.0, FxTest.onFx(() -> ((Region) punto).getPrefWidth()), 0.01);
        assertEquals(8.0, FxTest.onFx(() -> ((Region) punto).getPrefHeight()), 0.01);
        assertEquals("Listo para cerrar", ((Labeled) contexto).getText(), "el texto del estado no cambia");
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
            case "doce-rounds-cinco-jueces" -> {
                doceRoundsYCincoJueces(base, F);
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
                "sin-pelea", "doce-rounds-cinco-jueces")) {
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

    /** La pantalla dentro de la app (barra lateral y página con desplazamiento) a 1280×800, ya dibujada. */
    private static Scene escena(Node pantalla) {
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
        return scene;
    }

    private static void captura(Path archivo, Node pantalla) throws Exception {
        WritableImage img = FxTest.onFx(() -> {
            var scene = escena(pantalla);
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
