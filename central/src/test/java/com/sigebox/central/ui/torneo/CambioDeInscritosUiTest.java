package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.elegir;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.ModalTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Avance.IdCombate;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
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
 * DSK-130: agregar y quitar peleadores desde Divisiones con la llave sorteada o bloqueada, y la llave dibujada con sus
 * lugares libres (spec 011 §C). Datos inventados.
 */
class CambioDeInscritosUiTest {

    private static final String EVENTO = "ev-cambios-ui";
    private static final String TITULO = "Varonil · Sub 15 · 54 kg";

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private CombateService combates;
    private SesionService sesiones;
    private long division;
    private final List<String> fueA = new ArrayList<>();
    private final List<Scene> scenes = new ArrayList<>();
    private final DivisionesScreenTest.Dialogos base = new DivisionesScreenTest.Dialogos();
    /** Lo que dijo cada diálogo: su texto; y el motivo que se responde ({@code null} = cancelar). */
    private final List<String> dichos = new ArrayList<>();
    private String motivo = "no dio el peso";

    private final TorneoQuery.Dialogos dialogos = new TorneoQuery.Dialogos() {
        @Override
        public Optional<Path> archivo(javafx.stage.Window owner) {
            return Optional.empty();
        }

        @Override
        public boolean confirmar(String titulo, String texto, String accion) {
            dichos.add("confirmar: " + texto);
            return base.confirma;
        }

        @Override
        public Optional<String> motivo(String titulo, String texto, String accion) {
            dichos.add("motivo: " + texto);
            return Optional.ofNullable(motivo);
        }

        @Override
        public Optional<String[]> inscrito(String titulo, String nombre, String club) {
            return Optional.ofNullable(base.inscrito);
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
        public Optional<Long> elegirDivision(String titulo, List<Division> opciones) {
            return Optional.ofNullable(base.destino);
        }
    };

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

    private static Button accesible(Node root, String texto) {
        return all(root).stream().filter(n -> n instanceof Button b && texto.equals(b.getAccessibleText())
                && b.isVisible()).map(Button.class::cast).findFirst()
                .orElseThrow(() -> new AssertionError("falta el botón «" + texto + "»"));
    }

    private void dividir(int n) {
        division = torneo.crearDivision(EVENTO, "Varonil", "SUB 15", "54");
        for (int i = 1; i <= n; i++) {
            torneo.agregarInscrito(EVENTO, division, "Inscrito Ficticio " + (char) ('A' + i - 1), "Club Ficticio " + i);
        }
        torneo.sortear(EVENTO, division);
    }

    private Node divisiones() throws Exception {
        return FxTest.onFx(() -> {
            var root = poner(new DivisionesScreen(query, fueA::add, dialogos, Optional::empty, null).build());
            elegir(menu(root, "Más acciones de la división " + TITULO), "Ver inscritos");
            return root;
        });
    }

    private Node llave() throws Exception {
        return FxTest.onFx(() -> {
            var vista = query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division).findFirst()
                    .orElseThrow();
            return poner(new LlaveScreen(query, db, vista, fueA::add, dialogos, d -> Optional.empty(),
                    new LlaveScreen.Acciones(combates, (r, a, m) -> Optional.empty(), Optional::empty)).build());
        });
    }

    private CombateService.Vista combate(int ronda, int posicion) {
        return combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().id().equals(new IdCombate(ronda, posicion))).findFirst().orElseThrow();
    }

    private String nombre(long id) {
        return torneo.inscritos(EVENTO).stream().filter(i -> i.id() == id).findFirst()
                .map(i -> TorneoQuery.bonito(i.nombre())).orElseThrow();
    }

    private static javafx.scene.control.MenuItem entrada(Node root, String menu, String texto) {
        return menu(root, menu).getItems().stream().filter(i -> texto.equals(i.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("falta «" + texto + "» en " + menu(root, menu).getItems().stream()
                        .map(javafx.scene.control.MenuItem::getText).toList()));
    }

    private long activos() {
        return torneo.inscritos(EVENTO).stream().filter(i -> !i.baja()).count();
    }

    // ------------------------------------------------------------ pruebas

    @Test
    void bloqueadaDarDeBajaPideMotivoYLaLlaveLoDibujaLibre() throws Exception {
        dividir(4);
        torneo.bloquear(EVENTO, division);
        var c = combate(1, 1).combate();
        var baja = nombre(c.roja());
        var root = divisiones();
        motivo = null;
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de " + baja), "Dar de baja");
            return null;
        });
        assertEquals(4, activos(), "sin motivo no cambia nada");
        motivo = "no dio el peso";
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de " + baja), "Dar de baja");
            return null;
        });
        assertEquals(3, activos());
        assertTrue(dichos.get(0).startsWith("motivo: ") && dichos.get(0).contains("su rival avanza"), dichos.toString());

        torneo.darDeBaja(EVENTO, c.azul(), "no llegó");
        var llave = llave();
        FxTest.onFx(() -> {
            var t = textos(llave);
            assertTrue(t.contains(LlaveView.LIBRE), t.toString());
            assertFalse(t.contains(baja), t.toString());
            assertFalse(t.stream().anyMatch(x -> x.startsWith("Lugar 0")), t.toString());
            return null;
        });
        // Al decidirse el otro cruce, su ganador ya es campeón y sale en la final contra el lugar libre.
        var otro = combate(1, 2);
        combates.capturarPapel(EVENTO, otro.id(), com.sigebox.core.torneo.ResultadoCombate.Ganador.AZUL,
                com.sigebox.core.torneo.Metodo.WP, null, new com.sigebox.core.torneo.ResultadoCombate.Votos(5, 0), null,
                null);
        var gana = nombre(otro.combate().azul());
        var fin = llave();
        FxTest.onFx(() -> {
            var t = textos(fin);
            assertTrue(t.stream().filter(gana::equalsIgnoreCase).count() >= 3, "cruce, final y campeón: " + t);
            assertEquals(2, t.stream().filter(LlaveView.LIBRE::equals).count(), t.toString());
            assertTrue(t.contains(LlaveView.SIN_RIVAL), t.toString());
            return null;
        });
    }

    @Test
    void bloqueadaConDescansoAgregarPideMotivoYElCombateQuedaListo() throws Exception {
        dividir(3);
        torneo.bloquear(EVENTO, division);
        base.inscrito = new String[] {"Nuevo Ficticio", "Club Nuevo"};
        var root = divisiones();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la división " + TITULO), "Agregar inscrito");
            return null;
        });
        assertTrue(dichos.get(0).startsWith("motivo: ") && dichos.get(0).contains("descanso"), dichos.toString());
        assertEquals(4, activos());
        assertEquals(com.sigebox.core.torneo.Avance.Estado.LISTO, combate(1, 2).combate().estado());
    }

    @Test
    void sinLugarElMenuDicePorQueYConResultadoNoSeQuita() throws Exception {
        dividir(4);
        torneo.bloquear(EVENTO, division);
        var antes = divisiones();
        FxTest.onFx(() -> {
            var m = "Más acciones de la división " + TITULO;
            assertTrue(entrada(antes, m, "Agregar inscrito").isDisable());
            entrada(antes, m, "No hay lugar libre en la llave: desbloquéala para volver a sortear.");
            assertFalse(entrada(antes, m, "Desbloquear sorteo").isDisable(), "la salida está en el mismo menú");
            assertTrue(textos(antes).contains("Para volver a sortear: ⋯ › Desbloquear sorteo."),
                    "desbloquear es para otro sorteo, no para agregar o quitar: " + textos(antes));
            return null;
        });
        var c = combate(1, 1);
        combates.capturarPapel(EVENTO, c.id(), com.sigebox.core.torneo.ResultadoCombate.Ganador.ROJA,
                com.sigebox.core.torneo.Metodo.WP, null, new com.sigebox.core.torneo.ResultadoCombate.Votos(5, 0), null,
                null);
        var root = divisiones();
        FxTest.onFx(() -> {
            assertTrue(entrada(root, "Más acciones de la división " + TITULO, "Desbloquear sorteo").isDisable());
            var m = "Más acciones de " + nombre(c.combate().azul());
            assertTrue(entrada(root, m, "Dar de baja").isDisable());
            assertTrue(entrada(root, m, "Mover a otra división").isDisable());
            entrada(root, m, "No se quita: ya tiene un combate con resultado.");
            return null;
        });
    }

    @Test
    void sorteadaAvisaQueHayQueVolverASortear() throws Exception {
        dividir(4);
        var baja = nombre(combate(1, 1).combate().roja());
        var root = divisiones();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de " + baja), "Dar de baja");
            assertTrue(textos(root).stream().anyMatch(x -> x.contains("Vuelve a sortear " + TITULO)),
                    textos(root).toString());
            return null;
        });
        assertTrue(dichos.get(0).startsWith("confirmar: ") && dichos.get(0).contains("hay que volver a sortear"),
                dichos.toString());
        assertEquals(TorneoQuery.EstadoDivision.SIN_SORTEAR, query.divisiones(EVENTO).get(0).estado());
    }

    @Test
    void moverAUnaDivisionBloqueadaConDescansoPideMotivo() throws Exception {
        dividir(4);
        torneo.bloquear(EVENTO, division);
        long origen = division;
        long otra = torneo.crearDivision(EVENTO, "Varonil", "SUB 17", "60");
        for (int i = 1; i <= 3; i++) {
            torneo.agregarInscrito(EVENTO, otra, "Otro Ficticio " + (char) ('A' + i - 1), "Club Ficticio " + i);
        }
        torneo.sortear(EVENTO, otra);
        torneo.bloquear(EVENTO, otra);
        division = origen;
        long quien = combate(1, 1).combate().roja();
        base.destino = otra;
        var root = divisiones();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de " + nombre(quien)), "Mover a otra división");
            return null;
        });
        assertTrue(dichos.get(0).startsWith("motivo: "), dichos.toString());
        assertEquals(4, torneo.llave(EVENTO, otra).orElseThrow().lugares().size());
        assertEquals(3, torneo.llave(EVENTO, origen).orElseThrow().lugares().size());
    }

    @Test
    void editarLaDivisionAvisaIgualQueMover() throws Exception {
        dividir(4);
        long origen = division;
        long otra = torneo.crearDivision(EVENTO, "Varonil", "SUB 17", "60");
        long quien = combate(1, 1).combate().roja();
        var editor = (DivisionesScreen.Editor) (nombre, club, actual, otras, motivo) ->
                Optional.of(new DivisionesScreen.Edicion("Nombre Corregido", club, otra));
        var root = FxTest.onFx(() -> {
            var r = poner(new DivisionesScreen(query, fueA::add, dialogos, Optional::empty, editor).build());
            elegir(menu(r, "Más acciones de la división " + TITULO), "Ver inscritos");
            return r;
        });
        base.confirma = false;
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de " + nombre(quien)), "Editar");
            return null;
        });
        assertTrue(dichos.get(0).contains("hay que volver a sortear"), dichos.toString());
        assertEquals(4, torneo.llave(EVENTO, origen).orElseThrow().lugares().size(), "cancelar no toca el sorteo");

        base.confirma = true;
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de " + nombre(quien)), "Editar");
            return null;
        });
        assertEquals("Nombre Corregido", nombre(quien));
        assertEquals(otra, torneo.inscritos(EVENTO).stream().filter(i -> i.id() == quien).findFirst().orElseThrow()
                .divisionId());
    }

    // ------------------------------------------------------------ capturas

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
        dividir(7);
        var ver = (Consumer<Node>) n -> elegir(menu(n, "Más acciones de la división " + TITULO), "Ver inscritos");
        capturar(out, screens, List.of(new Caso("baja-sorteada", DivisionesScreen.ID, ver,
                n -> elegir(menu(n, "Más acciones de Inscrito Ficticio B"), "Dar de baja"))));
        torneo.bloquear(EVENTO, division);
        LlaveScreen.abrir(query, division, id -> { });
        capturar(out, screens, List.of(new Caso("llave-antes", LlaveScreen.ID, n -> { }, null),
                new Caso("divisiones-bloqueada", DivisionesScreen.ID, ver, null),
                new Caso("baja-bloqueada", DivisionesScreen.ID, ver,
                        n -> elegir(menu(n, "Más acciones de Inscrito Ficticio B"), "Dar de baja"))));
        var c = combate(1, 2).combate();
        torneo.darDeBaja(EVENTO, c.roja(), "no dio el peso");
        LlaveScreen.abrir(query, division, id -> { });
        capturar(out, screens, List.of(new Caso("llave-rival-avanza", LlaveScreen.ID, n -> { }, null)));
        torneo.darDeBaja(EVENTO, c.azul(), "no llegó");
        torneo.agregarInscrito(EVENTO, division, "Nuevo Ficticio", "Club Nuevo", "llegó tarde");
        LlaveScreen.abrir(query, division, id -> { });
        capturar(out, screens, List.of(new Caso("llave-lugar-libre", LlaveScreen.ID, n -> { }, null)));
        Files.copy(out.resolve("llave-lugar-libre-1280-claro.png"), out.resolve("1280.png"),
                StandardCopyOption.REPLACE_EXISTING);
        var uno = combate(1, 1);
        combates.capturarPapel(EVENTO, uno.id(), com.sigebox.core.torneo.ResultadoCombate.Ganador.ROJA,
                com.sigebox.core.torneo.Metodo.WP, null, new com.sigebox.core.torneo.ResultadoCombate.Votos(5, 0), null,
                null);
        capturar(out, screens, List.of(new Caso("llave-pasa-por-wo", LlaveScreen.ID, n -> { }, null)));
        capturarMenu(out.resolve("menu-sin-quitar.png"), screens, ver, "Más acciones de "
                + nombre(uno.combate().azul()));
        torneo.agregarInscrito(EVENTO, division, "Otro Ficticio", "Club Nuevo", "llegó tarde");
        torneo.agregarInscrito(EVENTO, division, "Otra Ficticia", "Club Nuevo", "llegó tarde");
        capturarMenu(out.resolve("menu-sin-lugar.png"), screens, ver, "Más acciones de la división " + TITULO);
        // El PDF de la misma llave: sin «Por definir» donde ya no hay nadie.
        var v = query.divisiones(EVENTO).get(0);
        Files.write(out.resolve("llave.pdf"), DivisionesScreen.llaveDe("Copa Inventada", "20/12/2026", v,
                combates.llave(EVENTO, division)).pdf(java.time.Clock.systemDefaultZone()));
    }

    /** El menú ⋯ abierto: vive en su propia ventana, así que se fotografía aparte. */
    private void capturarMenu(Path archivo, Screens<Node> screens, Consumer<Node> antes, String accesible)
            throws Exception {
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            var stage = new Stage();
            stage.setScene(((Node) poner(screens.show(DivisionesScreen.ID))).getScene());
            stage.show();
            var raiz = stage.getScene().getRoot();
            antes.accept(raiz);
            raiz.applyCss();
            raiz.layout();
            var menu = menu(raiz, accesible);
            menu.show();
            var popup = menu.getItems().get(0).getParentPopup().getScene();
            popup.getRoot().applyCss();
            popup.getRoot().layout();
            var img = popup.snapshot(null);
            var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < buf.getHeight(); y++) {
                for (int x = 0; x < buf.getWidth(); x++) {
                    buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                }
            }
            ImageIO.write(buf, "png", archivo.toFile());
            stage.close();
            return null;
        });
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
