package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.elegir;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.ui.torneo.TorneoQuery.VistaDivision;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LlaveRepository;
import com.sigebox.central.db.ResultadoPapelRepository;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.torneo.TorneoQuery.EstadoDivision;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.torneo.FilaConcentrado;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import javax.imageio.ImageIO;

/** DSK-076: Divisiones (spec 011 §A, DESIGN §7.8): lista, estados y cambios a mano. Datos inventados. */
class DivisionesScreenTest {

    private static final String EVENTO = "ev-divisiones";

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

    /** Respuestas fijas; anota lo que se pidió confirmar. */
    static final class Dialogos implements TorneoQuery.Dialogos {
        String[] inscrito;
        String[] division;
        String nombre;
        Long destino;
        boolean confirma = true;
        final List<String> confirmaciones = new ArrayList<>();
        /** DSK-084: adónde se guarda una descarga; vacío = cancelada. */
        Path guardado;

        @Override
        public Optional<Path> guardar(javafx.stage.Window owner, String nombre) {
            return Optional.ofNullable(guardado);
        }

        @Override
        public Optional<Path> archivo(javafx.stage.Window owner) {
            return Optional.empty();
        }

        @Override
        public boolean confirmar(String titulo, String texto, String accion) {
            confirmaciones.add(accion);
            return confirma;
        }

        @Override
        public Optional<String[]> inscrito(String titulo, String nombre, String club) {
            return Optional.ofNullable(inscrito);
        }

        @Override
        public Optional<String[]> division() {
            return Optional.ofNullable(division);
        }

        @Override
        public Optional<String> nombre(String actual) {
            return Optional.ofNullable(nombre);
        }

        @Override
        public Optional<Long> elegirDivision(String titulo, List<Division> opciones) {
            return Optional.ofNullable(destino);
        }
    }

    /** Tres divisiones: Femenil Sub 15 54 kg (2), Femenil Sub 17 60 kg (1) y Varonil Sub 17 +90 kg (2). */
    private List<Division> tres() {
        torneo.revisar(EVENTO, List.of(
                FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(4, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(5, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 17", "60"),
                FilaConcentrado.cruda(6, "Diego Ficticio Cuatro", "Club Este", "Varonil", "SUB 17", "MAS 90 KG"),
                FilaConcentrado.cruda(7, "Elias Ficticio Cinco", "Club Oeste", "Varonil", "SUB 17", "+90")));
        return torneo.confirmar(EVENTO);
    }

    private Division division(String peso) {
        return torneo.divisiones(EVENTO).stream().filter(d -> d.peso().equals(peso)).findFirst().orElseThrow();
    }

    private Node open() throws Exception {
        var screens = new Screens<Node>();
        DivisionesScreen.register(screens, query, fueA::add, dialogos);
        return FxTest.onFx(() -> {
            var node = screens.show(DivisionesScreen.ID);
            var root = new StackPane(node);
            scenes.add(new Scene(root, 1280, 800));
            root.applyCss();
            root.layout();
            return root;
        });
    }

    private static final String SUB15 = "Femenil · Sub 15 · 54 kg";
    private static final String SUB17 = "Femenil · Sub 17 · 60 kg";
    private static final String VARONIL = "Varonil · Sub 17 · +90 kg";

    // ------------------------------------------------------------ criterio 3

    @Test
    void cadaDivisionMuestraRamaCategoriaPesoInscritosYEstadoAunConUnSoloInscrito() throws Exception {
        tres();
        var root = open();
        FxTest.onFx(() -> {
            var t = textos(root);
            assertTrue(t.contains("Divisiones"), t.toString());
            assertTrue(t.contains("Copa Inventada · 3 divisiones · 5 inscritos"), t.toString());
            assertTrue(t.containsAll(List.of(SUB15, SUB17, VARONIL)), t.toString());
            assertTrue(t.contains("Femenil · Sub 15"), "título de grupo: " + t);
            assertTrue(t.contains("2 inscritos") && t.contains("1 inscrito"), t.toString());
            assertTrue(t.contains("Sin sortear"), t.toString());
            assertTrue(t.contains("Campeona sin combates"), "la división de un inscrito aparece igual: " + t);
            return null;
        });
    }

    @Test
    void elEstadoSaleDeLaLlaveYDeSusCombates() throws Exception {
        tres();
        var llaves = new LlaveRepository(db);
        var sub15 = division("54");
        var varonil = division("+90");
        assertEquals(EstadoDivision.SIN_SORTEAR, estado(sub15));
        llaves.guardar(sub15.id(), 2);
        llaves.registrarSorteo(sub15.id(), 42L, List.of(), 1L);
        assertEquals(EstadoDivision.SORTEADA, estado(sub15));
        llaves.bloquear(sub15.id(), 2L, "boton");
        assertEquals(EstadoDivision.BLOQUEADA, estado(sub15));
        llaves.guardar(varonil.id(), 2);
        llaves.bloquear(varonil.id(), 2L, "boton");
        var combate = new CombateRepository(db).save(
                new CombateRepository.CombateRow(0, varonil.id(), 1, 1, null, null, null, null, false));
        new ResultadoPapelRepository(db).save(new ResultadoPapelRepository.ResultadoPapelRow(0, combate, "ROJA", "WO",
                null, null, null, null, 3L, false, null, null));
        assertEquals(EstadoDivision.EN_CURSO, estado(varonil));
        assertEquals(EstadoDivision.CON_CAMPEON, estado(division("60")));
        var root = open();
        FxTest.onFx(() -> {
            var t = textos(root);
            assertTrue(t.contains("Bloqueada") && t.contains("En curso"), t.toString());
            return null;
        });
    }

    private EstadoDivision estado(Division d) {
        return query.divisiones(EVENTO).stream().filter(v -> v.division().id() == d.id()).findFirst().orElseThrow()
                .estado();
    }

    // ------------------------------------------------------------ criterio 4

    @Test
    void agregarEditarMoverYDarDeBajaUnInscritoDesdeLaPantalla() throws Exception {
        tres();
        var sub15 = division("54");
        var sub17 = division("60");
        var root = open();
        dialogos.inscrito = new String[] {"Fernanda Ficticia Seis", "Club Centro"};
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la división " + SUB15), "Agregar inscrito");
            return null;
        });
        assertEquals(3, division("54").inscritos());

        var ana = torneo.inscritos(EVENTO).stream().filter(i -> i.nombre().equals("ANA FICTICIA UNO")).findFirst()
                .orElseThrow();
        dialogos.inscrito = new String[] {"Ana Ficticia Corregida", "Club Norte"};
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la división " + SUB15), "Ver inscritos");
            assertTrue(textos(root).contains("Ana Ficticia Uno"), textos(root).toString());
            elegir(menu(root, "Más acciones de Ana Ficticia Uno"), "Editar");
            return null;
        });
        assertEquals("ANA FICTICIA CORREGIDA", torneo.inscritos(EVENTO).stream().filter(i -> i.id() == ana.id())
                .findFirst().orElseThrow().nombre());

        dialogos.destino = sub17.id();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de Ana Ficticia Corregida"), "Mover a otra división");
            return null;
        });
        assertEquals(sub17.id(), torneo.inscritos(EVENTO).stream().filter(i -> i.id() == ana.id()).findFirst()
                .orElseThrow().divisionId());

        var berta = torneo.inscritos(EVENTO).stream().filter(i -> i.nombre().equals("BERTA FICTICIA DOS"))
                .findFirst().orElseThrow();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de Berta Ficticia Dos"), "Dar de baja");
            return null;
        });
        assertTrue(dialogos.confirmaciones.contains("Dar de baja"), "pide confirmación");
        assertTrue(torneo.inscritos(EVENTO).stream().filter(i -> i.id() == berta.id()).findFirst().orElseThrow()
                .baja());
        assertEquals(sub15.id(), division("54").id());
    }

    @Test
    void sinConfirmarNoSeDaDeBaja() throws Exception {
        tres();
        var root = open();
        dialogos.confirma = false;
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la división " + SUB15), "Ver inscritos");
            elegir(menu(root, "Más acciones de Berta Ficticia Dos"), "Dar de baja");
            return null;
        });
        assertTrue(torneo.inscritos(EVENTO).stream().noneMatch(TorneoService.Inscrito::baja));
    }

    @Test
    void crearRenombrarYUnirDivisionesDesdeLaPantalla() throws Exception {
        tres();
        var root = open();
        dialogos.division = new String[] {"femenil", "Sub 15", "57"};
        FxTest.onFx(() -> {
            boton(root, "Nueva división").orElseThrow().fire();
            assertTrue(textos(root).contains("Femenil · Sub 15 · 57 kg"), textos(root).toString());
            return null;
        });
        assertEquals(4, torneo.divisiones(EVENTO).size());

        dialogos.nombre = "Femenil Sub 15 ligeras";
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la división Femenil · Sub 15 · 57 kg"), "Renombrar");
            return null;
        });
        assertEquals("Femenil Sub 15 ligeras", division("57").nombre());

        var destino = division("54");
        dialogos.destino = destino.id();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la división Femenil Sub 15 ligeras"), "Unir con otra división");
            return null;
        });
        assertTrue(dialogos.confirmaciones.contains("Unir"), "pide confirmación");
        assertEquals(3, torneo.divisiones(EVENTO).size());
    }

    @Test
    void conLaLlaveBloqueadaMoverYUnirQuedanDeshabilitadosConSuMotivo() throws Exception {
        tres();
        var sub15 = division("54");
        var llaves = new LlaveRepository(db);
        llaves.guardar(sub15.id(), 2);
        llaves.bloquear(sub15.id(), 1L, "boton");
        var root = open();
        FxTest.onFx(() -> {
            var m = menu(root, "Más acciones de la división " + SUB15);
            assertTrue(m.getItems().stream().filter(i -> "Unir con otra división".equals(i.getText())).findFirst()
                    .orElseThrow().isDisable());
            elegir(m, "Ver inscritos");
            var mi = menu(root, "Más acciones de Ana Ficticia Uno");
            assertTrue(mi.getItems().stream().filter(i -> "Mover a otra división".equals(i.getText())).findFirst()
                    .orElseThrow().isDisable());
            assertTrue(textos(root).contains(
                    "La llave ya está bloqueada: desbloquéala para cambiar sus inscritos."), textos(root).toString());
            return null;
        });
    }

    @Test
    void conLaLlaveBloqueadaElAvisoDiceDondeDesbloquearla() throws Exception {
        tres();
        var sub15 = division("54");
        var llaves = new LlaveRepository(db);
        llaves.guardar(sub15.id(), 2);
        llaves.bloquear(sub15.id(), 1L, "boton");
        var root = open();
        FxTest.onFx(() -> {
            assertTrue(textos(root).contains("Ábrela y usa ⋯ › Desbloquear sorteo"), textos(root).toString());
            return null;
        });
    }

    // ------------------------------------------------------------ criterio 5

    @Test
    void sinDivisionesInvitaASubirElConcentrado() throws Exception {
        var root = open();
        FxTest.onFx(() -> {
            assertTrue(textos(root).contains("Aún no hay divisiones. Salen del concentrado."), textos(root).toString());
            boton(root, "Subir concentrado").orElseThrow().fire();
            return null;
        });
        assertEquals(List.of(ConcentradoScreen.ID), fueA);
    }

    @Test
    void unFiltroSinResultadosLoDiceYDejaVerTodas() throws Exception {
        tres();
        var root = open();
        FxTest.onFx(() -> {
            all(root).stream().filter(n -> n instanceof javafx.scene.control.Button b
                    && b.getText().startsWith("En curso")).map(javafx.scene.control.Button.class::cast).findFirst()
                    .orElseThrow().fire();
            assertTrue(textos(root).contains("Ninguna división en curso."), textos(root).toString());
            assertFalse(textos(root).contains(SUB15));
            boton(root, "Ver todas").orElseThrow().fire();
            assertTrue(textos(root).contains(SUB15));
            return null;
        });
    }

    @Test
    void siNoSePuedenLeerLoDiceYDejaReintentar() throws Exception {
        tres();
        var veces = new AtomicInteger();
        query = new TorneoQuery(db, () -> {
            if (veces.getAndIncrement() == 0) {
                throw new IllegalStateException("base ocupada");
            }
            return Optional.of(EVENTO);
        });
        var root = open();
        FxTest.onFx(() -> {
            assertTrue(textos(root).contains("No se pudieron leer las divisiones."), textos(root).toString());
            boton(root, "Reintentar").orElseThrow().fire();
            assertTrue(textos(root).contains(SUB15), textos(root).toString());
            return null;
        });
    }
    // ---- DSK-084: descargas de la llave y del avance (mapeo y botones de la fila) ----

    private static TorneoService.Inscrito inscrito(long id, String nombre) {
        return new TorneoService.Inscrito(id, 7L, nombre, "Club", false);
    }

    private static VistaDivision vistaCon(List<TorneoService.Inscrito> lista) {
        var d = new Division(7L, "Femenil", "SUB 15", "54", SUB15, 1, lista.size(), false);
        return new VistaDivision(d, EstadoDivision.EN_CURSO, lista);
    }

    private static List<TorneoService.Inscrito> cuatro() {
        return List.of(inscrito(1, "Ana Ficticia"), inscrito(2, "Berta Ficticia"),
                inscrito(3, "Carla Ficticia"), inscrito(4, "Dora Ficticia"));
    }

    private static CombateService.Vista combate(long id, int ronda, int posicion, Long roja, Long azul,
            Avance.Estado estado, ResultadoCombate resultado, boolean papel) {
        return new CombateService.Vista(id, new Avance.Combate<Long>(new Avance.IdCombate(ronda, posicion), roja,
                azul, estado, resultado), "pelea-" + id, papel);
    }

    private static ResultadoCombate wpPapel(Ganador ganador) {
        return new ResultadoCombate(ganador, Metodo.WP, null, new Votos(3, 2), Origen.PAPEL);
    }

    private static ResultadoCombate wo() {
        return new ResultadoCombate(Ganador.AZUL, Metodo.WO, null, null, Origen.SISTEMA);
    }

    private static ResultadoCombate dwo() {
        return new ResultadoCombate(Ganador.NINGUNO, Metodo.DWO, null, null, Origen.SISTEMA);
    }

    @Test
    void laLlaveDeUnaDivisionSaleConNombresYResultadoExplicito() {
        var v = vistaCon(cuatro());
        var lv = new CombateService.LlaveVista(7L, List.of(
                combate(10, 1, 1, 1L, 2L, Avance.Estado.DECIDIDO, wpPapel(Ganador.ROJA), true),
                combate(11, 1, 2, 3L, 4L, Avance.Estado.LISTO, null, false),
                combate(12, 2, 1, null, null, Avance.Estado.PENDIENTE, null, false)), Optional.empty());
        var r = DivisionesScreen.llaveDe(EVENTO, "2026-12-20", v, lv);
        assertEquals(3, r.combates().size(), "un renglón por combate");
        assertEquals("Ana Ficticia", r.combates().get(0).roja());
        assertEquals("Berta Ficticia", r.combates().get(0).azul());
        assertEquals("Gana Roja · WP 3:2 · Papel", r.combates().get(0).resultado());
        assertEquals("Por pelear", r.combates().get(1).resultado());
        assertEquals("Por definir", r.combates().get(2).resultado());
        assertEquals(null, r.campeon(), "sin campeón todavía");
    }

    @Test
    void laLlaveConCampeonLoNombra() {
        var lv = new CombateService.LlaveVista(7L, List.of(), Optional.of(1L));
        var r = DivisionesScreen.llaveDe(EVENTO, "2026-12-20", vistaCon(cuatro()), lv);
        assertEquals("Ana Ficticia", r.campeon());
    }

    @Test
    void elAvanceDeUnaDivisionCuentaSusCombatesYDiceEnQueRondaVa() {
        var lv = new CombateService.LlaveVista(7L, List.of(
                combate(10, 1, 1, 1L, 2L, Avance.Estado.DECIDIDO, wpPapel(Ganador.ROJA), true),
                combate(11, 1, 2, 3L, 4L, Avance.Estado.DECIDIDO, wo(), false),
                combate(12, 2, 1, 1L, 3L, Avance.Estado.LISTO, null, false)), Optional.empty());
        var d = DivisionesScreen.divisionDe(vistaCon(cuatro()), lv);
        assertEquals("Final", d.ronda(), "la ronda pendiente es la final");
        assertEquals(1, d.jugados(), "un combate peleado");
        assertEquals(1, d.papel(), "ese combate es de papel");
        assertEquals(0, d.enVivo());
        assertEquals(1, d.wo(), "un WO");
        assertEquals(0, d.dwo());
        assertEquals(null, d.campeon());
    }

    @Test
    void elAvanceConCampeonDiceLaUltimaRondaYElCampeon() {
        var lv = new CombateService.LlaveVista(7L, List.of(
                combate(10, 1, 1, 1L, 2L, Avance.Estado.DECIDIDO, wpPapel(Ganador.ROJA), true),
                combate(11, 1, 2, 3L, 4L, Avance.Estado.DECIDIDO,
                        new ResultadoCombate(Ganador.AZUL, Metodo.WP, null, new Votos(3, 2), Origen.SISTEMA), false),
                combate(12, 2, 1, 1L, 4L, Avance.Estado.DECIDIDO,
                        new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(3, 0), Origen.SISTEMA), false)),
                Optional.of(1L));
        var d = DivisionesScreen.divisionDe(vistaCon(cuatro()), lv);
        assertEquals("Final", d.ronda());
        assertEquals("Ana Ficticia", d.campeon());
        assertEquals(3, d.jugados(), "tres combates peleados");
        assertEquals(1, d.papel());
        assertEquals(2, d.enVivo(), "los otros dos fueron en vivo");
    }

    @Test
    void elDwoSeCuentaAparte() {
        var lv = new CombateService.LlaveVista(7L, List.of(
                combate(10, 1, 1, null, null, Avance.Estado.VACIO, dwo(), false)), Optional.empty());
        var d = DivisionesScreen.divisionDe(vistaCon(cuatro()), lv);
        assertEquals(1, d.dwo(), "un DWO");
        assertEquals(0, d.jugados(), "un DWO no es un combate peleado");
    }

    @Test
    void elAvanceDeUnaDivisionLlevaSuNombre() {
        var a = DivisionesScreen.avanceDe(EVENTO, "2026-12-20", vistaCon(cuatro()),
                new CombateService.LlaveVista(7L, List.of(), Optional.empty()));
        assertEquals(SUB15, a.division(), "el nombre de la división");
    }

    @Test
    void lasFilasDeDivisionesTraenLosBotonesDeDescarga() throws Exception {
        tres();
        var root = open();
        var items = FxTest.onFx(() -> menu(root, "Más acciones de la división " + SUB15).getItems().stream()
                .map(MenuItem::getText).toList());
        assertTrue(items.contains("Descargar llave"), "la llave se descarga desde la fila: " + items);
        assertTrue(items.contains("Descargar avance"), "el avance se descarga desde la fila: " + items);
        assertTrue(FxTest.onFx(() -> boton(root, "Avance del evento").isPresent()),
                "el avance del evento se descarga desde Divisiones");
    }

    @Test
    void descargarLaLlaveEscribeUnPdf() throws Exception {
        tres();
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, com.sigebox.core.model.MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        var fights = new FightService(db, new SeatTokens(), () -> java.time.LocalDate.of(2026, 12, 20));
        query.conCombates(new CombateService(db, torneo, fights, resultados));
        dialogos.guardado = dir.resolve("llave.pdf");
        var root = open();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la división " + SUB15), "Descargar llave");
            return null;
        });
        var bytes = java.nio.file.Files.readAllBytes(dialogos.guardado);
        assertTrue(new String(bytes, 0, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF"),
                "la llave sale en PDF");
    }

    // ---- DSK-084: capturas de Divisiones con los botones de descarga (solo con SIGEBOX_SCREENSHOTS) ----

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaDivisionesConLosBotonesDeDescarga() throws Exception {
        tres();
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        capturaEn(out.resolve("1280.png"), 1280, 800);
        capturaEn(out.resolve("390.png"), 390, 844);
    }

    /** DSK-097: Divisiones con una llave bloqueada, con el aviso que dice dónde desbloquearla. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaDivisionesConLaLlaveBloqueadaYDondeDesbloquearla() throws Exception {
        tres();
        var sub15 = division("54");
        var llaves = new LlaveRepository(db);
        llaves.guardar(sub15.id(), 2);
        llaves.bloquear(sub15.id(), 1L, "boton");
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        capturaEn(out.resolve("divisiones-bloqueada-claro.png"), 1280, 800);
        FxTest.onFx(() -> {
            Theme.toggle();
            return null;
        });
        capturaEn(out.resolve("divisiones-bloqueada-oscuro.png"), 1280, 800);
        FxTest.onFx(() -> {
            Theme.toggle();
            return null;
        });
    }

    private void capturaEn(Path file, int ancho, int alto) throws Exception {
        var screens = new Screens<Node>();
        DivisionesScreen.register(screens, query, fueA::add, dialogos);
        WritableImage img = FxTest.onFx(() -> {
            var root = new StackPane(screens.show(DivisionesScreen.ID));
            var escena = new Scene(root, ancho, alto);
            Theme.apply(escena);
            scenes.add(escena);
            root.applyCss();
            root.layout();
            return escena.snapshot(null);
        });
        var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < buf.getHeight(); y++) {
            for (int x = 0; x < buf.getWidth(); x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }
}
