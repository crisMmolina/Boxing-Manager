package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.elegir;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LlaveRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.Cifra;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-107 · Divisiones v7 (docs/design/v7.md §8.14, spec 013): las cuatro cifras del torneo, los filtros por rama, la
 * barra de avance de cada división y el menú ⋯ con «Desbloquear sorteo», que abre el diálogo de la Llave (DSK-097).
 * Datos inventados.
 */
class DivisionesV7Test {

    private static final String EVENTO = "ev-divisiones-v7";
    private static final String SUB15 = "Femenil · Sub 15 · 54 kg";
    private static final String SUB17 = "Femenil · Sub 17 · 60 kg";
    private static final String VARONIL = "Varonil · Sub 17 · +90 kg";
    private static final String JUVENIL = "Varonil · Juvenil · 60 kg";
    private static final String DESBLOQUEAR = "Desbloquear sorteo";

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private CombateService combates;
    private final List<String> fueA = new ArrayList<>();
    private final List<Scene> scenes = new ArrayList<>();
    private final DivisionesScreenTest.Dialogos dialogos = new DivisionesScreenTest.Dialogos();
    /** Lo que responde el diálogo del motivo (vacío = la mesa cancela) y cuántas veces se abrió. */
    private Optional<String> motivo = Optional.empty();
    private int pedidos;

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

    // ------------------------------------------------------------------ datos

    /** Tres divisiones: Femenil Sub 15 54 kg (2), Femenil Sub 17 60 kg (1, campeona sin combates) y Varonil Sub 17 (2). */
    private void tres() {
        torneo.revisar(EVENTO, List.of(
                FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(4, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(5, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 17", "60"),
                FilaConcentrado.cruda(6, "Diego Ficticio Cuatro", "Club Este", "Varonil", "SUB 17", "MAS 90 KG"),
                FilaConcentrado.cruda(7, "Elias Ficticio Cinco", "Club Oeste", "Varonil", "SUB 17", "+90")));
        torneo.confirmar(EVENTO);
    }

    private Division division(String peso) {
        return torneo.divisiones(EVENTO).stream().filter(d -> d.peso().equals(peso)).findFirst().orElseThrow();
    }

    /** Una división varonil de cuatro inscritos (3 combates), sin sortear. */
    private long juvenil() {
        long id = torneo.crearDivision(EVENTO, "varonil", "Juvenil", "60");
        for (var nombre : List.of("Ivan Ficticio", "Jorge Ficticio", "Kevin Ficticio", "Luis Ficticio")) {
            torneo.agregarInscrito(EVENTO, id, nombre, "Club Ficticio");
        }
        return id;
    }

    private void bloquearSinSorteo(Division d) {
        var llaves = new LlaveRepository(db);
        llaves.guardar(d.id(), 2);
        llaves.bloquear(d.id(), 1L, "boton");
    }

    private void papel(long division) {
        var listo = combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().estado() == Avance.Estado.LISTO).findFirst().orElseThrow();
        combates.capturarPapel(EVENTO, listo.id(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), null, null);
    }

    // ------------------------------------------------------------------ pantalla

    private Node open() throws Exception {
        return FxTest.onFx(() -> {
            Supplier<Optional<String>> pedir = () -> {
                pedidos++;
                return motivo;
            };
            var root = new StackPane(new DivisionesScreen(query, fueA::add, dialogos, pedir).build());
            scenes.add(new Scene(root, 1280, 800));
            root.applyCss();
            root.layout();
            return root;
        });
    }

    private static List<Cifra> cifras(Node root) {
        return all(root).stream().filter(n -> n instanceof Cifra).map(Cifra.class::cast).toList();
    }

    private static Node fila(Node root, String titulo) {
        for (Node n = menu(root, "Más acciones de la división " + titulo); n != null; n = n.getParent()) {
            if (n.getStyleClass().contains("cartelera-row")) {
                return n;
            }
        }
        throw new AssertionError("sin fila " + titulo);
    }

    private static List<String> opcionesDe(Node root, String titulo) {
        return menu(root, "Más acciones de la división " + titulo).getItems().stream().map(MenuItem::getText).toList();
    }

    private static MenuItem opcion(Node root, String titulo, String texto) {
        return menu(root, "Más acciones de la división " + titulo).getItems().stream()
                .filter(i -> texto.equals(i.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("sin opción " + texto));
    }

    // ------------------------------------------------------------------ criterios

    @Test
    void elEncabezadoLlevaElRastroDelTorneoYLasAccionesDelEvento() throws Exception {
        tres();
        var root = open();
        FxTest.onFx(() -> {
            var t = textos(root);
            assertTrue(t.contains("TORNEO · CONCENTRADO › DIVISIONES"), "falta el rastro: " + t);
            assertTrue(t.contains("DIVISIONES"), "el título va en mayúsculas: " + t);
            assertTrue(t.contains("Copa Inventada · 3 divisiones · 5 inscritos"), t.toString());
            var nueva = boton(root, "Nueva división").orElseThrow();
            assertTrue(nueva.getStyleClass().contains("accion-principal"), "la acción principal es la roja");
            assertTrue(boton(root, "Avance del evento").isPresent());
            assertFalse(boton(root, "Avance del evento").orElseThrow().getStyleClass().contains("accion-principal"),
                    "«Avance del evento» es de contorno");
            return null;
        });
    }

    @Test
    void lasCuatroCifrasCuentanDivisionesInscritosBloqueadasYCampeones() throws Exception {
        tres();
        bloquearSinSorteo(division("54"));
        var root = open();
        FxTest.onFx(() -> {
            var c = cifras(root);
            assertEquals(List.of("3", "5", "1", "1"), c.stream().map(Cifra::getText).toList(),
                    "divisiones, inscritos, llaves bloqueadas y campeones");
            var t = textos(root);
            assertTrue(t.containsAll(List.of("divisiones", "inscritos", "llave bloqueada", "campeón")), t.toString());
            return null;
        });
    }

    @Test
    void conVariasLlavesBloqueadasYUnCampeonDeLlaveLasCifrasLoContaron() throws Exception {
        tres();
        long id = juvenil();
        torneo.sortear(EVENTO, id);
        torneo.bloquear(EVENTO, id);
        papel(id);
        papel(id);
        papel(id);
        bloquearSinSorteo(division("54"));
        var root = open();
        FxTest.onFx(() -> {
            assertEquals(List.of("4", "9", "2", "2"), cifras(root).stream().map(Cifra::getText).toList(),
                    "el campeón de una llave terminada también cuenta");
            assertTrue(textos(root).containsAll(List.of("divisiones", "inscritos", "llaves bloqueadas", "campeones")),
                    textos(root).toString());
            return null;
        });
    }

    @Test
    void filtrarPorVaronilMuestraSoloEsaRama() throws Exception {
        tres();
        var root = open();
        FxTest.onFx(() -> {
            for (var chip : List.of("Todas", "Varonil", "Femenil", "Sin sortear")) {
                assertTrue(boton(root, chip).isPresent(), "falta el filtro «" + chip + "»");
            }
            var buscar = all(root).stream().filter(n -> n instanceof TextField).map(TextField.class::cast).findFirst()
                    .orElseThrow();
            assertEquals("Buscar división o inscrito", buscar.getPromptText());
            assertTrue(textos(root).containsAll(List.of(SUB15, SUB17, VARONIL)), textos(root).toString());

            boton(root, "Varonil").orElseThrow().fire();
            var t = textos(root);
            assertTrue(t.contains(VARONIL), t.toString());
            assertFalse(t.contains(SUB15) || t.contains(SUB17), "solo la rama varonil: " + t);

            boton(root, "Femenil").orElseThrow().fire();
            t = textos(root);
            assertTrue(t.containsAll(List.of(SUB15, SUB17)), t.toString());
            assertFalse(t.contains(VARONIL), "solo la rama femenil: " + t);

            boton(root, "Todas").orElseThrow().fire();
            assertTrue(textos(root).containsAll(List.of(SUB15, SUB17, VARONIL)), textos(root).toString());
            return null;
        });
    }

    @Test
    void losFiltrosEnCursoYTerminadasSeConservanDetrasDeMasFiltros() throws Exception {
        tres();
        var root = open();
        FxTest.onFx(() -> {
            var enCurso = all(root).stream().filter(n -> n instanceof Button b && b.getText().startsWith("En curso"))
                    .map(Button.class::cast).findFirst().orElseThrow();
            assertFalse(enCurso.isVisible(), "al empezar no se ven");
            boton(root, "Más filtros").orElseThrow().fire();
            assertTrue(enCurso.isVisible(), "«Más filtros» los muestra");
            assertTrue(boton(root, "Terminadas").isPresent());
            boton(root, "Terminadas").orElseThrow().fire();
            assertTrue(textos(root).contains(SUB17), "la de un inscrito ya tiene campeona: " + textos(root));
            assertFalse(textos(root).contains(SUB15), textos(root).toString());
            return null;
        });
    }

    @Test
    void elAvanceEsUnaBarraConNDeMYLaRonda() throws Exception {
        tres();
        long id = juvenil();
        var vacia = open();
        FxTest.onFx(() -> {
            var t = textos(vacia);
            assertTrue(t.contains("Llave de 4"), "el tamaño de la llave: " + t);
            assertTrue(t.contains("—"), "sin sortear no hay avance: " + t);
            assertTrue(all(vacia).stream().noneMatch(n -> n instanceof ProgressBar), "sin avance no hay barra");
            return null;
        });

        torneo.sortear(EVENTO, id);
        var sorteada = open();
        FxTest.onFx(() -> {
            assertTrue(textos(sorteada).contains("Falta bloquear"), textos(sorteada).toString());
            return null;
        });

        torneo.bloquear(EVENTO, id);
        var bloqueada = open();
        FxTest.onFx(() -> {
            assertTrue(textos(bloqueada).contains("0 de 3 · Por pelear"), textos(bloqueada).toString());
            return null;
        });

        papel(id);
        var enCurso = open();
        FxTest.onFx(() -> {
            assertTrue(textos(enCurso).contains("1 de 3 · Semifinal"), textos(enCurso).toString());
            var barras = all(fila(enCurso, JUVENIL)).stream().filter(n -> n instanceof ProgressBar)
                    .map(ProgressBar.class::cast).toList();
            assertEquals(1, barras.size(), "una barra en la fila en curso");
            assertEquals(1.0 / 3.0, barras.get(0).getProgress(), 1e-9);
            return null;
        });

        papel(id);
        papel(id);
        var terminada = open();
        FxTest.onFx(() -> {
            var t = textos(terminada);
            var campeon = combates.llave(EVENTO, id).campeon().orElseThrow();
            var nombre = torneo.inscritos(EVENTO).stream().filter(i -> i.id() == campeon).findFirst().orElseThrow();
            assertTrue(t.contains("Campeón:") && t.contains(TorneoQuery.bonito(nombre.nombre())),
                    "el campeón de la llave (" + nombre.nombre() + "): " + t);
            assertTrue(t.contains("Terminada"), t.toString());
            assertTrue(all(fila(terminada, JUVENIL)).stream().noneMatch(n -> n instanceof ProgressBar),
                    "terminada: nombre del campeón, sin barra");
            return null;
        });
    }

    @Test
    void elMenuTraeVerLlaveInscritosDescargarYDesbloquear() throws Exception {
        tres();
        bloquearSinSorteo(division("54"));
        var root = open();
        FxTest.onFx(() -> {
            var items = menu(root, "Más acciones de la división " + SUB15).getItems().stream()
                    .map(MenuItem::getText).toList();
            for (var esperado : List.of("Ver llave", "Ver inscritos", "Descargar llave", DESBLOQUEAR)) {
                assertTrue(items.contains(esperado), "falta «" + esperado + "»: " + items);
            }
            assertFalse(opcion(root, SUB15, DESBLOQUEAR).isDisable(), "bloqueada y sin resultados: se puede");
            assertTrue(opcion(root, SUB17, DESBLOQUEAR).isDisable(), "sin bloquear no hay qué desbloquear");
            assertTrue(opcion(root, VARONIL, DESBLOQUEAR).isDisable());
            return null;
        });
    }

    /** DSK-112: la entrada del menú ⋯ se llama como en la Llave, «Desbloquear sorteo», y no «Desbloquear llave…». */
    @Test
    void elMenuDeDivisionesNombraLaAccionComoLaLlave() throws Exception {
        tres();
        bloquearSinSorteo(division("54"));
        var root = open();
        FxTest.onFx(() -> {
            var items = menu(root, "Más acciones de la división " + SUB15).getItems().stream()
                    .map(MenuItem::getText).toList();
            assertTrue(items.contains("Desbloquear sorteo"), "falta «Desbloquear sorteo»: " + items);
            assertTrue(items.stream().noneMatch(t -> t != null && t.startsWith("Desbloquear llave")),
                    "ya no se llama «Desbloquear llave…»: " + items);
            return null;
        });
    }

    @Test
    void desbloquearDesdeElMenuUsaElDialogoDeLaLlave() throws Exception {
        tres();
        var sub15 = division("54");
        torneo.sortear(EVENTO, sub15.id());
        torneo.bloquear(EVENTO, sub15.id());
        var root = open();

        motivo = Optional.empty();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la división " + SUB15), DESBLOQUEAR);
            return null;
        });
        assertEquals(1, pedidos, "pide el motivo una vez");
        assertTrue(torneo.llave(EVENTO, sub15.id()).orElseThrow().bloqueada(), "cancelar no desbloquea");

        motivo = Optional.of("se bloqueó por error");
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la división " + SUB15), DESBLOQUEAR);
            return null;
        });
        assertEquals(2, pedidos);
        assertFalse(torneo.llave(EVENTO, sub15.id()).orElseThrow().bloqueada(), "quedó sorteada, sin bloquear");
        var bitacora = detalleDe("SORTEO_DESBLOQUEADO");
        assertEquals(1, bitacora.size(), bitacora.toString());
        assertTrue(bitacora.get(0).contains("se bloqueó por error"), bitacora.get(0));
        FxTest.onFx(() -> {
            assertTrue(textos(root).contains("Falta bloquear"), "la fila ya dice que falta bloquear");
            assertTrue(opcion(root, SUB15, DESBLOQUEAR).isDisable(), "ya no está bloqueada");
            return null;
        });
    }

    @Test
    void conUnResultadoOUnaPeleaEnVivoLaEntradaEstaDesactivadaConSuMotivo() throws Exception {
        long id = juvenil();
        torneo.sortear(EVENTO, id);
        torneo.bloquear(EVENTO, id);
        papel(id);
        var root = open();
        FxTest.onFx(() -> {
            assertTrue(opcion(root, JUVENIL, DESBLOQUEAR).isDisable(), "con un resultado no se desbloquea");
            var motivoDicho = "No se puede desbloquear la llave: ya hay un combate con resultado.";
            assertTrue(opcionesDe(root, JUVENIL).contains(motivoDicho), "falta el motivo en el menú: "
                    + opcionesDe(root, JUVENIL));
            assertFalse(textos(root).contains(motivoDicho), "el motivo no se repite bajo la fila");
            return null;
        });
        assertEquals(0, pedidos, "desactivada: no pide motivo");

        long otra = torneo.crearDivision(EVENTO, "femenil", "Juvenil", "51");
        for (var nombre : List.of("Marta Ficticia", "Nora Ficticia")) {
            torneo.agregarInscrito(EVENTO, otra, nombre, "Club Ficticio");
        }
        torneo.sortear(EVENTO, otra);
        torneo.bloquear(EVENTO, otra);
        combates.pelearEnVivo(EVENTO, combates.llave(EVENTO, otra).combates().get(0).id());
        var conPelea = open();
        FxTest.onFx(() -> {
            assertTrue(opcion(conPelea, "Femenil · Juvenil · 51 kg", DESBLOQUEAR).isDisable());
            assertTrue(opcionesDe(conPelea, "Femenil · Juvenil · 51 kg").contains("No se puede desbloquear la llave: "
                    + "hay una pelea en vivo de esta división."), opcionesDe(conPelea, "Femenil · Juvenil · 51 kg").toString());
            return null;
        });
        assertEquals(0, pedidos);
    }

    @Test
    void laOpcionTieneSuEtiquetaAccesibleYLaFilaSigueAbriendoLaLlave() throws Exception {
        tres();
        var root = open();
        FxTest.onFx(() -> {
            var f = fila(root, SUB15);
            assertNotNull(f.getAccessibleText());
            assertTrue(f.isFocusTraversable());
            elegir(menu(root, "Más acciones de la división " + SUB15), "Ver llave");
            assertEquals(List.of(LlaveScreen.ID), fueA);
            return null;
        });
    }

    // ------------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    /** Divisiones con todos los estados, en la ventana como la arma {@code App}, a 1280 × 800 en los dos temas. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaDivisionesEnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        datosDeLaCaptura();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            captura(out.resolve("divisiones-" + sufijo + ".png"), false, 0);
            captura(out.resolve("divisiones-abajo-" + sufijo + ".png"), false, 1);
            captura(out.resolve("divisiones-filtrada-" + sufijo + ".png"), true, 0);
        }
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
    }

    private void datosDeLaCaptura() {
        torneo.revisar(EVENTO, List.of(
                FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "ELITE", "57"),
                FilaConcentrado.cruda(4, "Berta Ficticia Dos", "Club Sur", "Femenil", "ELITE", "57"),
                FilaConcentrado.cruda(5, "Carla Ficticia Tres", "Club Este", "Femenil", "ELITE", "57"),
                FilaConcentrado.cruda(6, "Dora Ficticia Cuatro", "Club Este", "Femenil", "ELITE", "57"),
                FilaConcentrado.cruda(7, "Elena Ficticia Cinco", "Club Oeste", "Femenil", "JUVENIL", "51"),
                FilaConcentrado.cruda(8, "Fabi Ficticia Seis", "Club Oeste", "Femenil", "JUVENIL", "51"),
                FilaConcentrado.cruda(9, "Gina Ficticia Siete", "Club Oeste", "Femenil", "JUVENIL", "51"),
                FilaConcentrado.cruda(10, "Hugo Ficticio Ocho", "Club Norte", "Varonil", "ELITE", "75"),
                FilaConcentrado.cruda(11, "Ivan Ficticio Nueve", "Club Sur", "Varonil", "ELITE", "75"),
                FilaConcentrado.cruda(12, "Jose Ficticio Diez", "Club Sur", "Varonil", "ELITE", "75"),
                FilaConcentrado.cruda(13, "Kevin Ficticio Once", "Club Sur", "Varonil", "ELITE", "75"),
                FilaConcentrado.cruda(14, "Leo Ficticio Doce", "Club Este", "Varonil", "ELITE", "75"),
                FilaConcentrado.cruda(15, "Mario Ficticio Trece", "Club Este", "Varonil", "ELITE", "75"),
                FilaConcentrado.cruda(16, "Nico Ficticio Catorce", "Club Este", "Varonil", "SUB 17", "81")));
        torneo.confirmar(EVENTO);
        // Varonil Juvenil 60 kg: cuatro inscritos, con un combate decidido (En curso) y otra con su campeón (Terminada).
        long enCurso = juvenil();
        torneo.sortear(EVENTO, enCurso);
        torneo.bloquear(EVENTO, enCurso);
        papel(enCurso);
        long terminada = torneo.crearDivision(EVENTO, "varonil", "Juvenil", "69");
        for (var nombre : List.of("Oscar Ficticio", "Pablo Ficticio", "Raul Ficticio", "Saul Ficticio")) {
            torneo.agregarInscrito(EVENTO, terminada, nombre, "Club Ficticio");
        }
        torneo.sortear(EVENTO, terminada);
        torneo.bloquear(EVENTO, terminada);
        papel(terminada);
        papel(terminada);
        papel(terminada);
        // Femenil Elite 57 kg bloqueada sin resultados; Varonil Elite 75 kg sorteada; Femenil Juvenil 51 kg sin sortear.
        var elite = division("57");
        torneo.sortear(EVENTO, elite.id());
        torneo.bloquear(EVENTO, elite.id());
        torneo.sortear(EVENTO, division("75").id());
    }

    private void captura(Path archivo, boolean filtrada, double desplazamiento) throws Exception {
        WritableImage img = FxTest.onFx(() -> {
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
            Nav.apply(bar, DivisionesScreen.ID);
            bar.showProgress("Copa Inventada", 0, 0);
            root.setLeft(bar);
            var contenido = new StackPane(new DivisionesScreen(query, fueA::add, dialogos, () -> Optional.empty())
                    .build());
            contenido.setAlignment(Pos.TOP_CENTER);
            contenido.getStyleClass().add("content");
            var scroll = new ScrollPane(contenido);
            scroll.setFitToWidth(true);
            root.setCenter(new StackPane(scroll));
            var scene = new Scene(root, 1280, 800);
            scenes.add(scene);
            Theme.apply(scene);
            root.applyCss();
            root.layout();
            if (filtrada) {
                boton(root, "Varonil").orElseThrow().fire();
            }
            root.applyCss();
            root.layout();
            scroll.setVvalue(desplazamiento);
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

    private List<String> detalleDe(String tipo) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT detail FROM funcion_log WHERE funcion_id = ? AND type = ?")) {
                ps.setString(1, EVENTO);
                ps.setString(2, tipo);
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<String>();
                    while (rs.next()) {
                        out.add(rs.getString(1));
                    }
                    return out;
                }
            }
        });
    }
}
