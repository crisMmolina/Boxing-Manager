package com.sigebox.central.ui.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.export.ReporteEvento;
import com.sigebox.central.export.ResultSheet;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.FuncionService.Estado;
import com.sigebox.central.service.FuncionService.Fila;
import com.sigebox.central.service.FuncionService.Funcion;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.ResultServiceTest;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.TarjetaFinal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-070: el reporte del evento es la exportación principal; la de cada pelea queda en un botón secundario
 * «Exportar esta pelea» (DESIGN §7.4).
 */
class ReporteDelEventoTest {

    @TempDir
    Path dir;

    private Database db;
    private ResultServiceTest.Reference ref;
    private String fight;
    private ResultService service;
    private FuncionService funciones;
    private final List<String> guardados = new ArrayList<>();
    private final List<byte[]> datos = new ArrayList<>();
    private final List<Scene> scenes = new ArrayList<>();

    /** Guarda sin abrir el diálogo: anota el nombre sugerido y los bytes. */
    private final Exportar.Guardar guardar = (owner, nombre, bytes) -> {
        guardados.add(nombre);
        datos.add(bytes);
        return nombre;
    };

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
        funciones = new FuncionService(db, new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 11, 9)));
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scenes.forEach(s -> s.setRoot(new StackPane()));
            return null;
        });
        db.close();
    }

    private static List<Node> all(Node node) {
        var out = new ArrayList<Node>();
        out.add(node);
        if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(all(c)));
        }
        return out;
    }

    private static List<Button> buttons(Node root, String text) {
        return all(root).stream().filter(n -> n instanceof Button b && text.equals(b.getText()))
                .map(Button.class::cast).toList();
    }

    private static List<String> items(Button b) {
        return b.getContextMenu().getItems().stream().map(MenuItem::getText).toList();
    }

    private static void fire(Button b, String item) {
        b.getContextMenu().getItems().stream().filter(i -> item.equals(i.getText())).findFirst().orElseThrow().fire();
    }

    private void closedFight() {
        ref.into(db, EstadoPelea.TERMINADA);
        for (int seat = 1; seat <= ref.pelea().jueces(); seat++) {
            new TarjetaFinalRepository(db).save(new TarjetaFinal(fight, seat, "ab".repeat(32), 1L), "firma");
        }
        service.close(fight);
    }

    private ReporteDelEvento reporte() {
        return new ReporteDelEvento(funciones, service::sheet, new ExportService(),
                () -> Optional.ofNullable(latest()), guardar);
    }

    private String latest;

    private String latest() {
        return latest;
    }

    /** Un evento con {@code peleas} peleas, de las que salta las primeras {@code saltadas}. */
    private String evento(int peleas, int saltadas) {
        var cartelera = new ArrayList<Esquinas>();
        for (int i = 1; i <= peleas; i++) {
            cartelera.add(new Esquinas("Roja " + i, "Azul " + i));
        }
        latest = funciones.crear("Velada de mayo", LocalDate.of(2026, 11, 9), 3, 3, cartelera).id();
        for (int i = 1; i <= saltadas; i++) {
            funciones.saltar(latest, i);
        }
        return latest;
    }

    /** El paso Resultado con la pelea {@code fightId} activa (null: ninguna) y el reporte del evento. */
    private Node step(String fightId) throws Exception {
        var reporte = reporte();
        return FxTest.onFx(() -> {
            var node = ResultStepScreen.build(service, () -> fightId, Optional::empty, () -> { }, (n, s) -> { },
                    f -> null, ResultStepScreen.DIALOGS, reporte);
            scenes.add(new Scene(new StackPane(node), 1280, 800));
            return node;
        });
    }

    // Criterio 1: la ventana de resultado de una pelea.

    @Test
    void laVentanaDeLaPeleaExportaDesdeUnSoloBotonSecundario() throws Exception {
        closedFight();
        var sheet = service.sheet(fight);

        var root = FxTest.onFx(() -> {
            var r = ResultScreen.content(new Stage(), sheet, new ExportService(), guardar);
            scenes.add(new Scene(r, 1280, 800));
            return r;
        });

        FxTest.onFx(() -> {
            for (var viejo : List.of("Exportar PDF", "Exportar CSV", "Exportar Excel")) {
                assertTrue(buttons(root, viejo).isEmpty(), viejo + " ya no es un botón suelto");
            }
            assertTrue(all(root).stream().noneMatch(n -> n instanceof ButtonBase b && b.getStyleClass().contains("primary")),
                    "la ventana de la pelea no tiene acción principal");
            var exportar = buttons(root, "Exportar esta pelea");
            assertEquals(1, exportar.size());
            assertTrue(exportar.get(0).getStyleClass().contains("secondary"));
            assertEquals(List.of("PDF", "CSV", "Excel"), items(exportar.get(0)));
            fire(exportar.get(0), "PDF");
            fire(exportar.get(0), "CSV");
            fire(exportar.get(0), "Excel");
            return null;
        });

        assertEquals(List.of("resultado-" + fight + ".pdf", "resultado-" + fight + ".csv",
                "resultado-" + fight + ".xlsx"), guardados);
        assertTrue(new String(datos.get(0), 0, 4, StandardCharsets.US_ASCII).startsWith("%PDF"));
        assertTrue(datos.get(1).length > 0 && datos.get(2).length > 0);
    }

    // Criterios 2 y 3: el motivo y el armado del reporte, sin JavaFX.

    @Test
    void elMotivoDiceCuantasPeleasFaltanPorCerrar() {
        var cerrada = new Fila(1, "A", "B", 3, 3, false, Estado.CERRADA, "p1");
        var saltada = new Fila(2, "C", "D", 3, 3, false, Estado.SALTADA, null);
        var enCurso = new Fila(3, "E", "F", 3, 3, false, Estado.EN_CURSO, "p3");
        var programada = new Fila(4, "G", "H", 3, 3, false, Estado.PROGRAMADA, null);

        assertEquals("Faltan 2 peleas por cerrar", ReporteDelEvento.motivo(List.of(cerrada, saltada, enCurso, programada)));
        assertEquals("Falta 1 pelea por cerrar", ReporteDelEvento.motivo(List.of(cerrada, programada)));
        assertEquals("", ReporteDelEvento.motivo(List.of(cerrada, saltada)));
        assertEquals("El evento no tiene peleas", ReporteDelEvento.motivo(List.of()));
    }

    @Test
    void elReporteLlevaCadaPeleaConSuEstadoYLaHojaSoloDeLasCerradas() throws Exception {
        closedFight();
        ResultSheet hoja = service.sheet(fight);
        var f = new Funcion("f1", "Velada de mayo", "2026-11-09", 3, 3);
        var rows = List.of(new Fila(2, "C", "D", 3, 3, false, Estado.SALTADA, null),
                new Fila(1, "A", "B", 3, 3, false, Estado.CERRADA, fight),
                new Fila(3, "E", "F", 3, 3, false, Estado.PROGRAMADA, null));

        var reporte = ReporteDelEvento.reporte(f, rows, id -> {
            assertEquals(fight, id);
            return hoja;
        });

        assertEquals("Velada de mayo", reporte.nombre());
        assertEquals("2026-11-09", reporte.fecha());
        assertEquals(List.of(ReporteEvento.Estado.CERRADA, ReporteEvento.Estado.SALTADA,
                ReporteEvento.Estado.SIN_CERRAR), reporte.peleas().stream().map(ReporteEvento.Entrada::estado).toList());
        assertEquals(hoja, reporte.peleas().get(0).hoja());
        assertNull(reporte.peleas().get(1).hoja());
    }

    @Test
    void elArchivoSugeridoLlevaElEventoYSuFecha() {
        assertEquals("reporte-velada-de-mayo-2026-11-09",
                ReporteDelEvento.archivo(new Funcion("f", "Velada de mayo", "2026-11-09", 3, 3)));
        assertEquals("reporte-funcion-de-ninos-2026-11-09",
                ReporteDelEvento.archivo(new Funcion("f", "Función de Niños", "2026-11-09", 3, 3)));
        assertEquals("reporte-evento-2026-11-09", ReporteDelEvento.archivo(new Funcion("f", null, "2026-11-09", 3, 3)));
    }

    // Criterio 2: Resultado con el evento completo.

    @Test
    void conTodasLasPeleasCerradasOSaltadasResultadoMuestraElReporteComoAccionPrincipal() throws Exception {
        evento(2, 2);
        var root = step(null);

        var boton = FxTest.onFx(() -> {
            var header = all(root).stream().filter(PageHeader.class::isInstance).map(PageHeader.class::cast)
                    .findFirst().orElseThrow();
            assertTrue(header.actionNode() instanceof Button, "la acción del encabezado es un botón");
            var b = (Button) header.actionNode();
            assertEquals("Reporte del evento", b.getText());
            assertTrue(b.getStyleClass().contains("primary"));
            assertFalse(b.isDisable());
            assertEquals(List.of("PDF", "CSV", "Excel"), items(b));
            fire(b, "PDF");
            fire(b, "CSV");
            fire(b, "Excel");
            return b;
        });

        assertNotNull(boton);
        assertEquals(List.of("reporte-velada-de-mayo-2026-11-09.pdf", "reporte-velada-de-mayo-2026-11-09.csv",
                "reporte-velada-de-mayo-2026-11-09.xlsx"), guardados);
        assertTrue(new String(datos.get(0), 0, 4, StandardCharsets.US_ASCII).startsWith("%PDF"));
    }

    // Criterio 3: Resultado antes de cerrar todas.

    @Test
    void antesDeCerrarTodasResultadoMuestraElReporteDeshabilitadoConSuMotivo() throws Exception {
        evento(3, 1);
        var root = step(null);

        FxTest.onFx(() -> {
            root.applyCss();
            ((Parent) root).layout();
            var reporte = buttons(root, "Reporte del evento");
            assertEquals(1, reporte.size());
            var b = reporte.get(0);
            assertTrue(b.isDisable());
            assertFalse(b.getStyleClass().contains("primary"), "deshabilitado no es la acción principal");
            var why = (Label) b.getProperties().get(Ui.WHY);
            assertEquals("Faltan 2 peleas por cerrar", why.getText());
            assertTrue(why.isVisible() && why.getScene() != null);
            return null;
        });
    }

    @Test
    void conUnaPeleaPorCerrarElMotivoVaEnSingular() throws Exception {
        evento(3, 2);
        var root = step(null);

        var why = FxTest.onFx(() -> ((Label) buttons(root, "Reporte del evento").get(0).getProperties().get(Ui.WHY))
                .getText());
        assertEquals("Falta 1 pelea por cerrar", why);
    }

    // Criterio 5: una pelea suelta, sin evento.

    @Test
    void unaPeleaSueltaNoMuestraElReporteDelEvento() throws Exception {
        closedFight();
        var sinEvento = step(fight);
        assertTrue(FxTest.onFx(() -> buttons(sinEvento, "Reporte del evento")).isEmpty());

        evento(2, 2); // hay un evento, pero la pelea activa no es de su cartelera
        var fuera = step(fight);
        assertTrue(FxTest.onFx(() -> buttons(fuera, "Reporte del evento")).isEmpty());
    }
}
