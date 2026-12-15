package com.sigebox.central.ui.funcion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.result.Exportar;
import com.sigebox.central.ui.result.ReporteDelEvento;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Ui;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-070: Evento ofrece «Reporte del evento»; principal con todas las peleas cerradas o saltadas. */
class FuncionReporteTest {

    @TempDir
    Path dir;

    private Database db;
    private FuncionService funciones;
    private final List<String> guardados = new ArrayList<>();
    private final List<byte[]> datos = new ArrayList<>();
    private final List<Scene> scenes = new ArrayList<>();

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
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

    private String evento(int peleas, int saltadas) {
        var cartelera = new ArrayList<Esquinas>();
        for (int i = 1; i <= peleas; i++) {
            cartelera.add(new Esquinas("Roja " + i, "Azul " + i));
        }
        var id = funciones.crear("Velada de mayo", LocalDate.of(2026, 11, 9), 3, 3, cartelera).id();
        for (int i = 1; i <= saltadas; i++) {
            funciones.saltar(id, i);
        }
        return id;
    }

    private Node open() throws Exception {
        var flow = new FuncionFlow(funciones, new FuncionQuery(db));
        Exportar.Guardar guardar = (owner, nombre, bytes) -> {
            guardados.add(nombre);
            datos.add(bytes);
            return nombre;
        };
        var reporte = new ReporteDelEvento(funciones, id -> {
            throw new AssertionError("sin peleas cerradas no se pide ninguna hoja");
        }, new ExportService(), flow::funcionId, guardar);
        var screens = new Screens<Node>();
        FuncionScreen.register(screens, flow, () -> { }, reporte);
        return FxTest.onFx(() -> {
            var node = screens.show(FuncionScreen.ID);
            scenes.add(new Scene(new StackPane(node), 1280, 800));
            node.applyCss();
            ((Parent) node).layout();
            return node;
        });
    }

    private static Button principal(Node root) {
        var header = all(root).stream().filter(PageHeader.class::isInstance).map(PageHeader.class::cast)
                .findFirst().orElseThrow();
        return (Button) header.actionNode();
    }

    @Test
    void conTodasCerradasOSaltadasEventoMuestraElReporteComoAccionPrincipal() throws Exception {
        evento(2, 2);
        var root = open();

        FxTest.onFx(() -> {
            var b = principal(root);
            assertEquals("Reporte del evento", b.getText());
            assertTrue(b.getStyleClass().contains("primary"));
            assertFalse(b.isDisable());
            assertEquals(List.of("PDF", "CSV", "Excel"), b.getContextMenu().getItems().stream()
                    .map(MenuItem::getText).toList());
            assertEquals(1, buttons(root, "Reporte del evento").size(), "un solo botón del reporte");
            return null;
        });
    }

    @Test
    void antesDeCerrarTodasEventoMuestraElReporteDeshabilitadoConSuMotivo() throws Exception {
        evento(3, 1);
        var root = open();

        FxTest.onFx(() -> {
            assertTrue(principal(root).getText().startsWith("Siguiente pelea: "), "la acción principal sigue");
            var reporte = buttons(root, "Reporte del evento");
            assertEquals(1, reporte.size());
            var b = reporte.get(0);
            assertTrue(b.isDisable());
            var why = (Label) b.getProperties().get(Ui.WHY);
            assertEquals("Faltan 2 peleas por cerrar", why.getText());
            assertTrue(why.isVisible() && why.getScene() != null);
            return null;
        });
    }

    @Test
    void elReporteSeVuelveAGenerarDespuesDesdeEvento() throws Exception {
        evento(2, 2);
        var primera = open();
        FxTest.onFx(() -> {
            principal(primera).getContextMenu().getItems().get(0).fire();
            return null;
        });

        var despues = open(); // otra visita a Evento, más tarde
        FxTest.onFx(() -> {
            principal(despues).getContextMenu().getItems().get(0).fire();
            return null;
        });

        assertEquals(List.of("reporte-velada-de-mayo-2026-11-09.pdf", "reporte-velada-de-mayo-2026-11-09.pdf"),
                guardados);
        for (var pdf : datos) {
            assertTrue(new String(pdf, 0, 4, StandardCharsets.US_ASCII).startsWith("%PDF"));
        }
    }
}
