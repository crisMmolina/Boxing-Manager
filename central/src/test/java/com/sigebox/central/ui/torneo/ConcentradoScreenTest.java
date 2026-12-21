package com.sigebox.central.ui.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LlaveRepository;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.EstadoFila;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Skeleton;
import com.sigebox.central.ui.theme.StepsBar;
import com.sigebox.core.torneo.FilaConcentrado;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import org.dhatim.fastexcel.Workbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-076: la entrada «Torneo» y el Concentrado (subir, revisar, corregir, crear divisiones). Datos inventados. */
class ConcentradoScreenTest {

    private static final String EVENTO = "ev-torneo";

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private final List<String> fueA = new ArrayList<>();
    private final List<Scene> scenes = new ArrayList<>();
    private final Dialogos dialogos = new Dialogos();

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
        query = new TorneoQuery(db, () -> Optional.of(EVENTO));
        torneo = query.torneo();
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scenes.forEach(s -> s.setRoot(new StackPane()));
            return null;
        });
        db.close();
    }

    /** Respuestas fijas a los diálogos. */
    static final class Dialogos implements TorneoQuery.Dialogos {
        Path archivo;
        boolean confirma = true;

        @Override
        public Optional<Path> archivo(javafx.stage.Window owner) {
            return Optional.ofNullable(archivo);
        }

        @Override
        public boolean confirmar(String titulo, String texto, String accion) {
            return confirma;
        }

        @Override
        public Optional<String[]> inscrito(String titulo, String nombre, String club) {
            return Optional.empty();
        }

        @Override
        public Optional<String[]> division() {
            return Optional.empty();
        }

        @Override
        public Optional<String> nombre(String actual) {
            return Optional.empty();
        }

        @Override
        public Optional<Long> elegirDivision(String titulo, List<TorneoService.Division> opciones) {
            return Optional.empty();
        }
    }

    static List<Node> all(Node node) {
        var out = new ArrayList<Node>();
        out.add(node);
        if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(all(c)));
        }
        return out;
    }

    static List<String> textos(Node root) {
        return all(root).stream().filter(n -> n instanceof Label && n.isVisible())
                .map(n -> ((Label) n).getText()).toList();
    }

    static Optional<Button> boton(Node root, String texto) {
        return all(root).stream().filter(n -> n instanceof Button b && texto.equals(b.getText()) && b.isVisible())
                .map(Button.class::cast).findFirst();
    }

    static ActionMenu menu(Node root, String accesible) {
        return all(root).stream().filter(n -> n instanceof ActionMenu m && accesible.equals(m.getAccessibleText()))
                .map(ActionMenu.class::cast).findFirst().orElseThrow(() -> new AssertionError("sin menú " + accesible));
    }

    static void elegir(ActionMenu menu, String texto) {
        menu.getItems().stream().filter(i -> texto.equals(i.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("sin opción " + texto)).fire();
    }

    private Node open(String id, Executor lecturas) throws Exception {
        var screens = new Screens<Node>();
        ConcentradoScreen.register(screens, query, fueA::add, dialogos, lecturas);
        return FxTest.onFx(() -> {
            var node = screens.show(id);
            var root = new StackPane(node);
            scenes.add(new Scene(root, 1280, 800));
            root.applyCss();
            root.layout();
            return root;
        });
    }

    private Node open(String id) throws Exception {
        return open(id, LiveRefresh.DIRECT);
    }

    /** Cinco filas: dos listas de una división, una repetida, una sin peso y una con rama que no se reconoce. */
    private static List<FilaConcentrado> cinco() {
        return List.of(
                FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(4, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(5, "Ana Ficticia Uno", "Club Este", "Femenil", "SUB 17", "60"),
                FilaConcentrado.cruda(6, "Carla Ficticia Tres", "Club Oeste", "Femenil", "SUB 15", null),
                FilaConcentrado.cruda(7, "Dora Ficticia Cuatro", "Club Norte", "Mixto", "SUB 15", "54"));
    }

    static Path xlsx(Path archivo) throws IOException {
        try (var out = Files.newOutputStream(archivo)) {
            var wb = new Workbook(out, "Prueba", "1.0");
            var ws = wb.newWorksheet("Concentrado");
            String[] enc = {"NOMBRE COMPLETO", "ALCALDIA/CLUB", "RAMA", "CATEGORIA", "DIVISION"};
            for (int c = 0; c < enc.length; c++) {
                ws.value(0, c, enc[c]);
            }
            String[][] filas = {
                {"Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"},
                {"Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"},
                {"Ana Ficticia Uno", "Club Este", "Femenil", "SUB 17", "60"},
                {"Carla Ficticia Tres", "Club Oeste", "Femenil", "SUB 15", ""},
                {"Dora Ficticia Cuatro", "Club Norte", "Mixto", "SUB 15", "54"},
            };
            for (int r = 0; r < filas.length; r++) {
                for (int c = 0; c < filas[r].length; c++) {
                    if (!filas[r][c].isEmpty()) {
                        ws.value(r + 1, c, filas[r][c]);
                    }
                }
            }
            wb.finish();
        }
        return archivo;
    }

    // ------------------------------------------------------------ criterio 1: la entrada «Torneo»

    @Test
    void dentroDelEventoHayUnaEntradaTorneoQueSinConcentradoInvitaASubirlo() throws Exception {
        assertTrue(Nav.STEPS_CON_TORNEO.stream().anyMatch(i -> i.id().equals(ConcentradoScreen.TORNEO)
                && i.label().equals("Divisiones")), "la barra del evento tiene «Divisiones», la entrada «Torneo»");
        assertEquals(List.of("Evento", "Divisiones", "Sesiones", "Jueces", "En vivo", "Resultado"),
                Nav.STEPS_CON_TORNEO.stream().map(StepsBar.Item::label).toList(), "el orden del evento");
        assertTrue(Nav.STEPS_CON_TORNEO.containsAll(Nav.STEPS), "los cuatro pasos de la pelea no cambian");
        assertTrue(Nav.inEvent(ConcentradoScreen.TORNEO));
        var screens = new Screens<Node>();
        ConcentradoScreen.register(screens, query, fueA::add, dialogos, LiveRefresh.DIRECT);
        assertTrue(screens.all().stream().anyMatch(s -> s.id().equals(ConcentradoScreen.TORNEO)
                && s.title().equals("Torneo")));
        assertTrue(screens.all().stream().anyMatch(s -> s.id().equals(DivisionesScreen.ID)));

        var root = open(ConcentradoScreen.TORNEO);
        FxTest.onFx(() -> {
            assertTrue(boton(root, "Subir concentrado").isPresent(), textos(root).toString());
            assertTrue(textos(root).contains("Aún no hay concentrado."), textos(root).toString());
            assertTrue(textos(root).stream().anyMatch(t -> t.startsWith("Qué sigue: ")), textos(root).toString());
            return null;
        });
    }

    @Test
    void conConcentradoLaEntradaTorneoMuestraLasDivisiones() throws Exception {
        torneo.revisar(EVENTO, cinco());
        torneo.confirmar(EVENTO);
        var root = open(ConcentradoScreen.TORNEO);
        FxTest.onFx(() -> {
            assertTrue(textos(root).contains("Divisiones"), textos(root).toString());
            assertTrue(boton(root, "Nueva división").isPresent());
            return null;
        });
    }

    // ------------------------------------------------------------ criterio 2: revisión

    @Test
    void subirUnArchivoMuestraLaRevisionConSusObservaciones() throws Exception {
        dialogos.archivo = xlsx(dir.resolve("concentrado.xlsx"));
        var root = open(ConcentradoScreen.TORNEO);
        FxTest.onFx(() -> {
            boton(root, "Subir concentrado").orElseThrow().fire();
            var t = textos(root);
            assertTrue(t.contains("Falta el peso."), t.toString());
            assertTrue(t.stream().anyMatch(x -> x.startsWith("Nombre repetido (fila ")), t.toString());
            assertTrue(t.contains("Rama no reconocida: «MIXTO»."), t.toString());
            assertTrue(t.contains("Apartada"), t.toString());
            assertTrue(boton(root, "Crear 3 divisiones").isPresent(), t.toString());
            assertTrue(t.contains("1 fila apartada no entra hasta corregirla."), t.toString());
            return null;
        });
        assertEquals(5, torneo.filas(EVENTO).size());
    }

    @Test
    void mientrasSeLeeElArchivoHaySkeletonYNuncaUnaPantallaVacia() throws Exception {
        dialogos.archivo = xlsx(dir.resolve("concentrado.xlsx"));
        var pendientes = new ArrayList<Runnable>();
        var root = open(ConcentradoScreen.ID, pendientes::add);
        FxTest.onFx(() -> {
            boton(root, "Subir concentrado").orElseThrow().fire();
            assertTrue(all(root).stream().anyMatch(n -> n instanceof Skeleton), "skeleton al leer");
            assertTrue(textos(root).contains("Leyendo el archivo…"), textos(root).toString());
            return null;
        });
        pendientes.forEach(Runnable::run);
        FxTest.onFx(() -> {
            assertTrue(all(root).stream().noneMatch(n -> n instanceof Skeleton), "sin skeleton al terminar");
            assertTrue(textos(root).contains("Falta el peso."), textos(root).toString());
            return null;
        });
    }

    @Test
    void corregirUnaFilaEnSuLugarLaVuelveARevisar() throws Exception {
        torneo.revisar(EVENTO, cinco());
        var root = open(ConcentradoScreen.ID);
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la fila 6"), "Editar");
            assertTrue(boton(root, "Guardar fila").isPresent(), "el panel de la fila");
            var peso = all(root).stream().filter(n -> n instanceof TextField f && "Ej. +80".equals(f.getPromptText()))
                    .map(TextField.class::cast).findFirst().orElseThrow();
            peso.setText("57");
            boton(root, "Guardar fila").orElseThrow().fire();
            assertFalse(boton(root, "Guardar fila").isPresent(), "el panel se cierra");
            return null;
        });
        var fila = torneo.filas(EVENTO).stream().filter(f -> f.fila() == 6).findFirst().orElseThrow();
        assertEquals(EstadoFila.OK, fila.estado());
        assertEquals("57", fila.peso());
    }

    @Test
    void elPanelDeLaFilaTieneSusCamposConEtiquetaYLaRamaPorElegir() throws Exception {
        torneo.revisar(EVENTO, cinco());
        var root = open(ConcentradoScreen.ID);
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la fila 7"), "Editar");
            var t = textos(root);
            for (var etiqueta : List.of("Nombre", "Alcaldía o club", "Rama", "Categoría", "Peso")) {
                assertTrue(t.contains(etiqueta), etiqueta + " en " + t);
            }
            assertTrue(all(root).stream().anyMatch(n -> n instanceof ComboBox<?>), "rama por elegir");
            return null;
        });
    }

    @Test
    void descartarUnaFilaLaDejaVisiblePeroFuera() throws Exception {
        torneo.revisar(EVENTO, cinco());
        var root = open(ConcentradoScreen.ID);
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la fila 7"), "Descartar fila");
            assertTrue(textos(root).contains("Descartada"), textos(root).toString());
            return null;
        });
        assertEquals(EstadoFila.DESCARTADA,
                torneo.filas(EVENTO).stream().filter(f -> f.fila() == 7).findFirst().orElseThrow().estado());
    }

    @Test
    void crearDivisionesSoloUsaLasFilasListasYLlevaADivisiones() throws Exception {
        torneo.revisar(EVENTO, cinco());
        torneo.descartar(EVENTO, 7);
        var root = open(ConcentradoScreen.ID);
        FxTest.onFx(() -> {
            boton(root, "Crear 2 divisiones").orElseThrow(() -> new AssertionError(textos(root).toString())).fire();
            return null;
        });
        assertEquals(2, torneo.divisiones(EVENTO).size());
        assertEquals(3, torneo.inscritos(EVENTO).size(), "sin la apartada ni la descartada");
        assertEquals(List.of(DivisionesScreen.ID), fueA);
    }

    @Test
    void sinFilasListasCrearQuedaDeshabilitadoConSuMotivo() throws Exception {
        torneo.revisar(EVENTO, List.of(FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "", "")));
        var root = open(ConcentradoScreen.ID);
        FxTest.onFx(() -> {
            var crear = all(root).stream().filter(n -> n instanceof Button b && b.getText().startsWith("Crear "))
                    .map(Button.class::cast).findFirst().orElseThrow();
            assertTrue(crear.isDisabled());
            assertTrue(textos(root).contains("No hay filas listas."), textos(root).toString());
            return null;
        });
    }

    // ------------------------------------------------------------ criterio 5: error y bloqueado

    @Test
    void unArchivoRechazadoDiceElArregloYNoCambiaNada() throws Exception {
        torneo.revisar(EVENTO, cinco());
        var malo = Files.writeString(dir.resolve("concentrado.txt"), "no es excel");
        dialogos.archivo = malo;
        var root = open(ConcentradoScreen.ID);
        FxTest.onFx(() -> {
            boton(root, "Subir otro archivo").orElseThrow().fire();
            assertTrue(textos(root).contains("El concentrado debe ser un archivo .xlsx de Excel."),
                    textos(root).toString());
            assertTrue(boton(root, "Subir otro archivo").orElseThrow().getStyleClass().contains("primary"),
                    "la acción principal pasa a «Subir otro archivo»");
            return null;
        });
        assertEquals(5, torneo.filas(EVENTO).size(), "nada cambió");
    }

    @Test
    void conUnaLlaveBloqueadaLaTablaSeVePeroNoSeEdita() throws Exception {
        torneo.revisar(EVENTO, cinco());
        var d = torneo.confirmar(EVENTO).get(0);
        var llaves = new LlaveRepository(db);
        llaves.guardar(d.id(), 2);
        llaves.bloquear(d.id(), 1L, "boton");
        var root = open(ConcentradoScreen.ID);
        FxTest.onFx(() -> {
            assertTrue(boton(root, "Subir otro archivo").orElseThrow().isDisabled());
            assertTrue(textos(root).contains("Ya hay llaves bloqueadas: los cambios van a mano en Divisiones."),
                    textos(root).toString());
            assertTrue(all(root).stream().noneMatch(n -> n instanceof ActionMenu), "no se edita");
            boton(root, "Ir a Divisiones").orElseThrow().fire();
            return null;
        });
        assertEquals(List.of(DivisionesScreen.ID), fueA);
    }

    @Test
    void laBarraConTorneoNoRepiteIds() {
        var ids = new java.util.HashSet<String>();
        Nav.STEPS_CON_TORNEO.stream().map(StepsBar.Item::id).forEach(id -> assertTrue(ids.add(id), id));
        Nav.LINKS.stream().map(StepsBar.Item::id).forEach(id -> assertTrue(ids.add(id), id));
    }
}
