package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.elegir;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.export.ReporteSesion;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.ModalTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.DivisionesScreen.Edicion;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.FilaConcentrado;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.event.Event;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-129: agregar, quitar y editar peleadores donde se buscan: el concentrado, Divisiones y la Llave (spec 014 §B).
 * Datos inventados.
 */
class InscritosUiTest {

    private static final String EVENTO = "ev-inscritos-ui";
    private static final String SUB15 = "Femenil · Sub 15 · 54 kg";

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Diego Ficticio Cinco", "Club Este", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(7, "Elias Ficticio Seis", "Club Oeste", "Varonil", "SUB 17", "60"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private CombateService combates;
    private SesionService sesiones;
    private final List<String> fueA = new ArrayList<>();
    private final List<Scene> scenes = new ArrayList<>();
    private final DivisionesScreenTest.Dialogos dialogos = new DivisionesScreenTest.Dialogos();

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
        query = new TorneoQuery(db, () -> Optional.of(EVENTO));
        torneo = query.torneo();
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        combates = new CombateService(db, torneo, fights, resultados);
        query.conCombates(combates);
        sesiones = new SesionService(db, torneo, combates);
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scenes.forEach(s -> s.setRoot(new StackPane()));
            Theme.setReducedMotion(null);
            return null;
        });
        db.close();
    }

    // ------------------------------------------------------------ apoyo

    private Node poner(Node node) {
        var root = new StackPane(node);
        root.getStyleClass().add("app-root");
        var scene = new Scene(root, 1280, 800);
        Theme.apply(scene);
        scenes.add(scene);
        root.applyCss();
        root.layout();
        return root;
    }

    private Node concentrado() throws Exception {
        var screens = new Screens<Node>();
        ConcentradoScreen.register(screens, query, fueA::add, dialogos, LiveRefresh.DIRECT);
        return FxTest.onFx(() -> poner(screens.show(ConcentradoScreen.ID)));
    }

    private Node divisiones(DivisionesScreen.Editor editor) throws Exception {
        return FxTest.onFx(() -> poner(
                new DivisionesScreen(query, fueA::add, dialogos, Optional::empty, editor).build()));
    }

    private Node llave(long division) throws Exception {
        return FxTest.onFx(() -> {
            var vista = query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division).findFirst()
                    .orElseThrow();
            return poner(new LlaveScreen(query, db, vista, fueA::add, dialogos, d -> Optional.empty(),
                    new LlaveScreen.Acciones(combates, (r, a, m) -> Optional.empty(), Optional::empty)).build());
        });
    }

    private void crearDivisiones() {
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
    }

    private Division division(String peso) {
        return torneo.divisiones(EVENTO).stream().filter(d -> d.peso().equals(peso)).findFirst().orElseThrow();
    }

    private long inscrito(String nombre) {
        return torneo.inscritos(EVENTO).stream().filter(i -> i.nombre().equals(nombre)).findFirst().orElseThrow().id();
    }

    private static Button pulsable(Node root, String texto) {
        return boton(root, texto).orElseThrow(() -> new AssertionError("falta el botón «" + texto + "»"));
    }

    private static Button accesible(Node root, String texto) {
        return all(root).stream().filter(n -> n instanceof Button b && texto.equals(b.getAccessibleText())
                && b.isVisible()).map(Button.class::cast).findFirst()
                .orElseThrow(() -> new AssertionError("falta el botón «" + texto + "»"));
    }

    private static TextField campo(Node root, String ejemplo) {
        var iguales = all(root).stream().filter(n -> n instanceof TextField t && ejemplo.equals(t.getPromptText()))
                .map(TextField.class::cast).toList();
        assertFalse(iguales.isEmpty(), "falta el campo con ejemplo «" + ejemplo + "»");
        return iguales.get(iguales.size() - 1); // el del panel va después del buscador
    }

    /** Un clic de verdad (no {@code fire()}): burbujea hasta la fila, como en la app. */
    private static void clic(Node n) {
        Event.fireEvent(n, new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, MouseButton.PRIMARY, 1, false, false,
                false, false, true, false, false, true, false, true, null));
    }

    // ------------------------------------------------------------ concentrado

    @Test
    void enElConcentradoSeAgregaYSeQuitaUnaFila() throws Exception {
        torneo.revisar(EVENTO, FILAS);
        var root = concentrado();
        FxTest.onFx(() -> {
            pulsable(root, "Agregar fila").fire();
            assertTrue(textos(root).contains("Fila nueva"), textos(root).toString());
            campo(root, "Ej. Ana Pérez").setText("Elena Ficticia Siete");
            campo(root, "Ej. Club Norte").setText("Club Centro");
            rama(root).setValue("Femenil");
            campo(root, "Ej. Sub 15").setText("Sub 15");
            campo(root, "Ej. +80").setText("54");
            pulsable(root, "Guardar fila").fire();
            assertTrue(textos(root).contains("Elena Ficticia Siete"), textos(root).toString());
            assertTrue(textos(root).contains("Fila 8 agregada."), textos(root).toString());
            return null;
        });
        assertEquals(7, torneo.filas(EVENTO).size());

        FxTest.onFx(() -> {
            dialogos.confirma = false;
            elegir(menu(root, "Más acciones de la fila 3"), "Quitar fila");
            assertTrue(textos(root).contains("Berta Ficticia Dos"), "sin confirmar no se quita");
            dialogos.confirma = true;
            elegir(menu(root, "Más acciones de la fila 3"), "Quitar fila");
            assertFalse(textos(root).contains("Berta Ficticia Dos"), textos(root).toString());
            assertTrue(textos(root).contains("Fila 3 quitada."), textos(root).toString());
            return null;
        });
        assertEquals(List.of("Quitar", "Quitar"), dialogos.confirmaciones);
        assertEquals(6, torneo.filas(EVENTO).size());
    }

    @SuppressWarnings("unchecked")
    private static ComboBox<String> rama(Node root) {
        return all(root).stream().filter(n -> n instanceof ComboBox).map(n -> (ComboBox<String>) n).findFirst()
                .orElseThrow(() -> new AssertionError("falta la rama"));
    }

    @Test
    void conElPanelAbiertoLosNombresSeLeenCompletos() throws Exception {
        torneo.revisar(EVENTO, FILAS);
        var root = concentrado();
        FxTest.onFx(() -> {
            pulsable(root, "Agregar fila").fire();
            root.getScene().getRoot().resize(790, 700); // lo que le queda a la pantalla a 1100 px
            root.applyCss();
            ((javafx.scene.Parent) root).layout();
            for (var nombre : List.of("Ana Ficticia Uno", "Berta Ficticia Dos", "Dora Ficticia Cuatro")) {
                var l = all(root).stream().filter(n -> n instanceof javafx.scene.control.Label x
                        && nombre.equals(x.getText())).map(javafx.scene.control.Label.class::cast).findFirst()
                        .orElseThrow();
                assertTrue(l.getHeight() + 0.5 >= l.prefHeight(l.getWidth()) && l.getWidth() >= 140,
                        nombre + " en " + l.getWidth() + "x" + l.getHeight());
            }
            return null;
        });
    }

    @Test
    void sinArchivoElConcentradoSeCapturaAMano() throws Exception {
        var root = concentrado();
        FxTest.onFx(() -> {
            pulsable(root, "Agregar a mano").fire();
            campo(root, "Ej. Ana Pérez").setText("Elena Ficticia Siete");
            rama(root).setValue("Femenil");
            campo(root, "Ej. Sub 15").setText("Sub 15");
            campo(root, "Ej. +80").setText("54");
            pulsable(root, "Guardar fila").fire();
            assertTrue(textos(root).contains("Elena Ficticia Siete"), textos(root).toString());
            pulsable(root, "Crear 1 división").fire();
            return null;
        });
        assertEquals(1, torneo.divisiones(EVENTO).size());
        assertEquals(List.of(DivisionesScreen.ID), fueA);
    }

    @Test
    void unaFilaSinNombreNoSeAgregaYLoEscritoSigueAhi() throws Exception {
        torneo.revisar(EVENTO, FILAS);
        var root = concentrado();
        FxTest.onFx(() -> {
            pulsable(root, "Agregar fila").fire();
            campo(root, "Ej. Club Norte").setText("Club Centro");
            pulsable(root, "Guardar fila").fire();
            assertTrue(textos(root).contains("Falta el nombre."), textos(root).toString());
            assertEquals("Club Centro", campo(root, "Ej. Club Norte").getText());
            return null;
        });
        assertEquals(6, torneo.filas(EVENTO).size());
    }

    // ------------------------------------------------------------ Divisiones

    @Test
    void verInscritosYEditarEstanALaVistaYNoAbrenLaLlave() throws Exception {
        crearDivisiones();
        var pedidos = new ArrayList<String>();
        var root = divisiones((nombre, club, actual, otras, motivo) -> {
            pedidos.add(nombre + "|" + club + "|" + TorneoQuery.titulo(actual) + "|" + otras.size() + "|" + motivo);
            return Optional.of(new Edicion("Ana Corregida", "Club Nuevo", division("60").id()));
        });
        FxTest.onFx(() -> {
            var ver = accesible(root, "Ver inscritos de " + SUB15);
            clic(ver);
            ver.fire();
            assertTrue(textos(root).contains("Ana Ficticia Uno"), textos(root).toString());
            var editar = accesible(root, "Editar a Ana Ficticia Uno");
            clic(editar);
            Event.fireEvent(editar, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false,
                    false));
            assertEquals(List.of(), fueA, "un botón de la fila no abre la Llave");
            editar.fire();
            assertTrue(textos(root).contains("Ana Corregida"), "la división nueva queda abierta: " + textos(root));
            return null;
        });
        assertEquals(List.of("Ana Ficticia Uno|Club Norte|" + SUB15 + "|1|null"), pedidos);
        var ana = torneo.inscritos(EVENTO).get(0);
        assertEquals("ANA CORREGIDA", ana.nombre());
        assertEquals("CLUB NUEVO", ana.club());
        assertEquals(division("60").id(), ana.divisionId());
    }

    @Test
    void conLaLlaveBloqueadaEditarDicePorQueNoCambiaDeDivision() throws Exception {
        crearDivisiones();
        torneo.sortear(EVENTO, division("54").id());
        torneo.bloquear(EVENTO, division("54").id());
        var motivos = new ArrayList<String>();
        var root = divisiones((nombre, club, actual, otras, motivo) -> {
            motivos.add(motivo);
            return Optional.of(new Edicion("Ana Corregida", club, actual.id()));
        });
        FxTest.onFx(() -> {
            accesible(root, "Ver inscritos de " + SUB15).fire();
            accesible(root, "Editar a Ana Ficticia Uno").fire();
            return null;
        });
        assertEquals(1, motivos.size());
        assertNotNull(motivos.get(0), "con la llave bloqueada la división no se cambia");
        assertEquals("ANA CORREGIDA", torneo.inscritos(EVENTO).get(0).nombre(), "el nombre sí");
    }

    @Test
    void elFormularioDeEditarMuestraLaDivisionYLaDejaCambiar() throws Exception {
        crearDivisiones();
        var actual = division("54");
        var otra = division("60");
        FxTest.onFx(() -> {
            var libre = new DivisionesScreen.Formulario("Ana", "Club Norte", actual, List.of(otra), null);
            poner(libre.nodo());
            assertEquals(actual.id(), libre.edicion().divisionId(), "empieza en su división");
            assertEquals(List.of(SUB15, "Varonil · Sub 17 · 60 kg"), rama(libre.nodo()).getItems());
            rama(libre.nodo()).getSelectionModel().select(1);
            assertEquals(new Edicion("Ana", "Club Norte", otra.id()), libre.edicion());

            var fija = new DivisionesScreen.Formulario("Ana", "Club Norte", actual, List.of(otra), "Porque sí.");
            poner(fija.nodo());
            assertTrue(all(fija.nodo()).stream().noneMatch(n -> n instanceof ComboBox), "no se elige otra");
            assertTrue(textos(fija.nodo()).contains(SUB15), "su división se lee: " + textos(fija.nodo()));
            assertEquals(actual.id(), fija.edicion().divisionId());
            assertTrue(textos(fija.nodo()).contains("Porque sí."), textos(fija.nodo()).toString());
            return null;
        });
    }

    @Test
    void buscarPorNombreLlevaAlInscrito() throws Exception {
        crearDivisiones();
        var root = divisiones(null);
        FxTest.onFx(() -> {
            var buscar = all(root).stream().filter(n -> n instanceof TextField t
                    && "Buscar división o inscrito".equals(t.getAccessibleText())).map(TextField.class::cast)
                    .findFirst().orElseThrow();
            buscar.setText("berta");
            var t = textos(root);
            assertTrue(t.contains("Berta Ficticia Dos"), "se ve a quien se busca: " + t);
            assertFalse(t.contains("Ana Ficticia Uno"), "solo a quien se busca: " + t);
            accesible(root, "Editar a Berta Ficticia Dos");
            buscar.setText("sub 15");
            assertTrue(textos(root).contains(SUB15));
            assertFalse(textos(root).contains("Berta Ficticia Dos"), "el título de la división no la despliega");
            buscar.setText("");
            assertFalse(textos(root).contains("Berta Ficticia Dos"), "al borrar vuelve a quedar cerrada");
            return null;
        });
    }

    // ------------------------------------------------------------ Llave

    @Test
    void editarDesdeLaLlaveCambiaElNombreEnSesiones() throws Exception {
        crearDivisiones();
        long division = division("54").id();
        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);
        long roja = combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().id().equals(new IdCombate(1, 2))).findFirst().orElseThrow().combate().roja();
        var antes = TorneoQuery.bonito(torneo.inscritos(EVENTO).stream().filter(i -> i.id() == roja).findFirst()
                .orElseThrow().nombre());
        var root = llave(division);
        dialogos.inscrito = new String[] {"Corregida Ficticia", "Club Nuevo"};
        FxTest.onFx(() -> {
            // Un clic en el nombre, dentro de la tarjeta de su combate, lo trae a la barra con «Editar».
            clic(all(root).stream().filter(n -> n.getStyleClass().contains("llave-nombre")
                    && n instanceof javafx.scene.control.Label l && l.getText().equalsIgnoreCase(antes)).findFirst()
                    .orElseThrow(() -> new AssertionError("la llave no muestra a " + antes)));
            accesible(root, "Editar a " + antes).fire();
            root.applyCss(); // la llave nueva va dentro de un desplazable, que se llena al aplicar el estilo
            ((javafx.scene.Parent) root).layout();
            var t = textos(root);
            assertTrue(t.stream().anyMatch(x -> x.equalsIgnoreCase("Corregida Ficticia")), "la llave se repinta: " + t);
            assertTrue(t.stream().noneMatch(x -> x.toLowerCase().contains(antes.toLowerCase())), t.toString());
            accesible(root, "Editar a Corregida Ficticia"); // sigue elegido el mismo combate
            return null;
        });
        assertEquals("CORREGIDA FICTICIA", torneo.inscritos(EVENTO).stream().filter(i -> i.id() == roja).findFirst()
                .orElseThrow().nombre());

        var screens = new Screens<Node>();
        SesionesScreen.register(screens, query, sesiones, fueA::add, SesionesScreen.acciones(() -> { }));
        var pantalla = FxTest.onFx(() -> poner(screens.show(SesionesScreen.ID)));
        FxTest.onFx(() -> {
            var t = textos(pantalla);
            assertTrue(t.stream().anyMatch(x -> x.toLowerCase().contains("corregida ficticia")), t.toString());
            assertTrue(t.stream().noneMatch(x -> x.toLowerCase().contains(antes.toLowerCase())), t.toString());
            return null;
        });
    }

    @Test
    void quienDescansaEnLaPrimeraRondaTambienSeEditaConUnClic() throws Exception {
        crearDivisiones();
        long division = division("54").id();
        for (String extra : List.of("Elena Ficticia Siete", "Fabiola Ficticia Ocho")) {
            torneo.agregarInscrito(EVENTO, division, extra, "Club Centro");
        }
        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);
        // Llave de 8 con 6: dos descansos. El de abajo prueba que se elige el combate de su mitad.
        var segunda = combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().id().equals(new IdCombate(2, 2))).findFirst().orElseThrow().combate();
        long descansa = segunda.roja() != null ? segunda.roja() : segunda.azul();
        var antes = TorneoQuery.bonito(torneo.inscritos(EVENTO).stream().filter(i -> i.id() == descansa).findFirst()
                .orElseThrow().nombre());
        var root = llave(division);
        dialogos.inscrito = new String[] {"Corregida Ficticia", "Club Nuevo"};
        FxTest.onFx(() -> {
            var nombres = all(root).stream().filter(n -> n.getStyleClass().contains("llave-nombre")
                    && n instanceof javafx.scene.control.Label l && l.getText().equalsIgnoreCase(antes)).toList();
            assertEquals(2, nombres.size(), "sale en su descanso y en la segunda ronda");
            clic(nombres.stream().min(java.util.Comparator.comparingDouble(
                    n -> n.localToScene(n.getBoundsInLocal()).getMinX())).orElseThrow());
            accesible(root, "Editar a " + antes).fire();
            return null;
        });
        assertEquals("CORREGIDA FICTICIA", torneo.inscritos(EVENTO).stream().filter(i -> i.id() == descansa)
                .findFirst().orElseThrow().nombre());
    }

    @Test
    void elNombreCorregidoSaleEnLosReportes() throws Exception {
        crearDivisiones();
        long division = division("54").id();
        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);

        torneo.editarInscrito(EVENTO, inscrito("ANA FICTICIA UNO"), "Corregida Ficticia", "Club Nuevo");

        var vista = query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division).findFirst()
                .orElseThrow();
        var llave = DivisionesScreen.llaveDe("Copa Inventada", "2026-12-20", vista,
                combates.llave(EVENTO, division)).toString().toLowerCase();
        var sesion = ReporteSesion.de("Copa Inventada", "20/12/2026", sesiones.sesiones(EVENTO).get(0)).toString()
                .toLowerCase();
        for (var reporte : List.of(llave, sesion)) {
            assertTrue(reporte.contains("corregida ficticia"), reporte);
            assertFalse(reporte.contains("ana ficticia uno"), reporte);
        }
    }

    @Test
    void antesDeBloquearLosInscritosDeLaLlaveTambienSeEditan() throws Exception {
        crearDivisiones();
        var root = llave(division("54").id());
        dialogos.inscrito = new String[] {"Berta Corregida", "Club Nuevo"};
        FxTest.onFx(() -> {
            accesible(root, "Editar a Berta Ficticia Dos").fire();
            assertTrue(textos(root).stream().anyMatch(x -> x.equalsIgnoreCase("Berta Corregida")),
                    textos(root).toString());
            return null;
        });
        assertNull(torneo.inscritos(EVENTO).stream().filter(i -> i.nombre().equals("BERTA FICTICIA DOS")).findFirst()
                .orElse(null));
        assertTrue(inscrito("BERTA CORREGIDA") > 0);
    }

    // ------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    /** Una foto: la pantalla, lo que la mesa hace en ella y, si abre un modal, con qué se abre. */
    private record Caso(String nombre, String pantalla, Consumer<Node> antes, Consumer<Node> modal) {}

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        var screens = new Screens<Node>();
        ConcentradoScreen.register(screens, query, id -> { });
        LlaveScreen.register(screens, query, db, id -> { }, TorneoQuery.DIALOGOS, combates);
        capturar(out, screens, List.of(new Caso("concentrado-vacio", ConcentradoScreen.ID, n -> { }, null)));
        crearDivisiones();
        torneo.sortear(EVENTO, division("54").id());
        capturar(out, screens, List.of(
                new Caso("concentrado", ConcentradoScreen.ID, n -> { }, null),
                new Caso("concentrado-fila-nueva", ConcentradoScreen.ID, n -> pulsable(n, "Agregar fila").fire(), null),
                new Caso("concentrado-quitar", ConcentradoScreen.ID, n -> { },
                        n -> elegir(menu(n, "Más acciones de la fila 3"), "Quitar fila")),
                new Caso("divisiones-inscritos", DivisionesScreen.ID,
                        n -> accesible(n, "Ver inscritos de " + SUB15).fire(), null),
                new Caso("divisiones-buscar", DivisionesScreen.ID, n -> all(n).stream()
                        .filter(x -> x instanceof TextField t && "Buscar división o inscrito".equals(
                                t.getAccessibleText())).map(TextField.class::cast).findFirst().orElseThrow()
                        .setText("berta"), null),
                new Caso("editar-inscrito", DivisionesScreen.ID,
                        n -> accesible(n, "Ver inscritos de " + SUB15).fire(),
                        n -> accesible(n, "Editar a Ana Ficticia Uno").fire())));
        LlaveScreen.abrir(query, division("54").id(), id -> { });
        capturar(out, screens, List.of(new Caso("llave-sorteada", LlaveScreen.ID, n -> { }, null),
                new Caso("llave-inscritos", LlaveScreen.ID, InscritosUiTest::alFondo, null)));
        torneo.bloquear(EVENTO, division("54").id());
        capturar(out, screens, List.of(new Caso("llave-bloqueada", LlaveScreen.ID, n -> { }, null),
                new Caso("editar-bloqueada", DivisionesScreen.ID,
                        n -> accesible(n, "Ver inscritos de " + SUB15).fire(),
                        n -> accesible(n, "Editar a Ana Ficticia Uno").fire())));
        torneo.agregarInscrito(EVENTO, division("60").id(), "Fito Ficticio Siete", "Club Sur");
        torneo.sortear(EVENTO, division("60").id());
        torneo.bloquear(EVENTO, division("60").id());
        LlaveScreen.abrir(query, division("60").id(), id -> { });
        capturar(out, screens, List.of(new Caso("llave-con-descanso", LlaveScreen.ID, n -> { }, null)));
        Files.copy(out.resolve("divisiones-inscritos-1280-claro.png"), out.resolve("1280.png"),
                StandardCopyOption.REPLACE_EXISTING);
    }

    /** Baja la página hasta el final, donde la llave sin bloquear lista a sus inscritos. */
    private static void alFondo(Node n) {
        n.getScene().getRoot().applyCss();
        n.getScene().getRoot().layout();
        ScrollPane pagina = null;
        for (Node x = n; x != null; x = x.getParent()) {
            if (x instanceof ScrollPane s) {
                pagina = s;
            }
        }
        pagina.setVvalue(1);
    }

    private void capturar(Path out, Screens<Node> screens, List<Caso> casos) throws Exception {
        for (var caso : casos) {
            for (var tema : List.of(Theme.Mode.DARK, Theme.Mode.LIGHT)) {
                for (var medida : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
                    var archivo = out.resolve(caso.nombre() + "-" + medida[0] + "-"
                            + (tema == Theme.Mode.LIGHT ? "claro" : "oscuro") + ".png");
                    foto(archivo, screens, caso, tema, medida[0], medida[1]);
                }
            }
        }
    }

    private static void foto(Path archivo, Screens<Node> screens, Caso caso, Theme.Mode tema, int ancho, int alto)
            throws Exception {
        var foto = new WritableImage[1];
        Stage st = FxTest.onFx(() -> {
            if (Theme.mode() != tema) {
                Theme.toggle();
            }
            var node = (Region) screens.show(caso.pantalla());
            node.setMaxWidth(1100);
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
            Nav.apply(bar, ConcentradoScreen.TORNEO);
            bar.showProgress("Copa Inventada", 0, 0);
            var page = new VBox(node);
            page.setFocusTraversable(true);
            page.getStyleClass().add("content");
            page.setAlignment(Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            root.setLeft(bar);
            root.setCenter(new StackPane(scroll));
            var scene = new Scene(root, ancho, alto);
            Theme.apply(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            caso.antes().accept(node);
            page.requestFocus(); // sin el anillo de foco del primer botón de la barra
            return stage;
        });
        try {
            Runnable tomar = () -> {
                var root = st.getScene().getRoot();
                root.applyCss();
                root.layout();
                st.getScene().snapshot(null); // el primer dibujo sale a medias: se descarta
                foto[0] = st.getScene().snapshot(null);
            };
            if (caso.modal() == null) {
                FxTest.onFx(() -> {
                    tomar.run();
                    return null;
                });
            } else {
                ModalTest.abrirYActuar(() -> {
                    caso.modal().accept(st.getScene().getRoot());
                    return null;
                }, tomar);
            }
            var buf = new BufferedImage((int) foto[0].getWidth(), (int) foto[0].getHeight(),
                    BufferedImage.TYPE_INT_ARGB);
            var px = foto[0].getPixelReader();
            for (int y = 0; y < buf.getHeight(); y++) {
                for (int x = 0; x < buf.getWidth(); x++) {
                    buf.setRGB(x, y, px.getArgb(x, y));
                }
            }
            ImageIO.write(buf, "png", archivo.toFile());
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }
}
