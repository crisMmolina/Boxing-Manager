package com.sigebox.central.ui.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.App;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.Conn;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.protocol.Challenge;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.Join;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.Predicate;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-103 (spec 013, docs/design/v7.md §8.2 · 11 y §5.17): Conecta a los jueces v7. Una tarjeta por lugar con su estado
 * en ícono, la huella en cuatro grupos como en el teléfono, «Visto hace N s» desde {@link JudgeHub} y la línea que dice
 * qué falta para iniciar la pelea. Datos inventados.
 */
class SetupV7Test {

    @TempDir
    Path dir;

    private Database db;
    private FightService fights;
    private JudgeHub hub;
    private String fight;
    private final AtomicLong now = new AtomicLong(100_000);
    private final List<Scene> scenes = new ArrayList<>();
    /** La llave pública de cada lugar que se unió en la prueba, para calcular su huella esperada. */
    private final Map<Integer, PublicKey> llaves = new HashMap<>();

    private static final class FakeConn implements Conn {
        private static int next;
        final String id = "v7-" + (++next);
        final List<Message> sent = new ArrayList<>();

        @Override
        public String id() {
            return id;
        }

        @Override
        public void send(String text) {
            sent.add(Messages.decode(text));
        }

        @Override
        public void close(int code, String reason) {
        }
    }

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        var tokens = new SeatTokens();
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 11, 30));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        fight = fights.create("Rojo", "Azul", 3, 3).id();
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scenes.forEach(s -> s.setRoot(new StackPane()));
            return null;
        });
        hub.close();
        db.close();
    }

    /**
     * Cambia a una base nueva con una pelea de {@code jueces} lugares: {@code setUp} ya abrió una de tres y solo puede
     * haber una pelea sin cerrar.
     */
    private void peleaDe(int jueces) throws Exception {
        hub.close();
        db.close();
        db = Database.open(dir.resolve("jueces-" + jueces + "-" + System.nanoTime() + ".db"));
        var tokens = new SeatTokens();
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 11, 30));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        fight = fights.create("Rojo", "Azul", 3, jueces).id();
    }

    /** Une al juez del lugar {@code seat}; con {@code aprobar} queda aprobado y conectado, si no, pide aprobación. */
    private String unir(int seat, boolean aprobar) throws Exception {
        var gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        var keys = gen.generateKeyPair();
        llaves.put(seat, keys.getPublic());
        var code = fights.invite(fight, seat, "192.168.0.2", 8765).code();
        var c = new FakeConn();
        hub.onOpen(c);
        var nonce = ((Challenge) c.sent.get(0)).nonce();
        var sig = DeviceProof.sign(keys.getPrivate(), DeviceProof.joinText(fight, seat, code, "T-" + seat, nonce));
        hub.onMessage(c.id(), Messages.encode(new Join(fight, seat, code, "Juez " + seat, "T-" + seat,
                DeviceProof.encodePublicKey(keys.getPublic()), nonce, sig)));
        if (aprobar) {
            assertTrue(hub.approve(fight, seat));
        }
        return c.id();
    }

    private Node open() throws Exception {
        return abrir(id -> Optional.empty());
    }

    private Node abrir(Function<String, Optional<Integer>> numero) throws Exception {
        var screen = new SetupScreen(fights, hub, 8765, () -> { }, LiveRefresh.DIRECT);
        screen.alNumeroDePelea(numero);
        return FxTest.onFx(() -> {
            var node = screen.build();
            scenes.add(new Scene(new StackPane(node), 1280, 800));
            return node;
        });
    }

    private static List<Node> all(Node node) {
        var out = new ArrayList<Node>();
        out.add(node);
        if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(all(c)));
        }
        return out;
    }

    private static List<String> texts(Node root) {
        return all(root).stream().filter(n -> n instanceof Labeled l && l.getText() != null)
                .map(n -> ((Labeled) n).getText()).toList();
    }

    /** Espera (hasta 3 s) a que {@code lista} diga cierto sobre los textos de la pantalla leídos en JavaFX. */
    private void esperar(Node root, Predicate<List<String>> lista, String que) throws Exception {
        long limite = System.nanoTime() + 3_000_000_000L;
        while (System.nanoTime() < limite) {
            if (FxTest.onFx(() -> lista.test(texts(root)))) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError(que + " no apareció: " + FxTest.onFx(() -> texts(root)));
    }

    private void esperarTexto(Node root, String texto) throws Exception {
        esperar(root, t -> t.contains(texto), "«" + texto + "»");
    }

    private static List<Node> tarjetas(Node root) {
        return all(root).stream().filter(n -> n.getStyleClass().contains("juez-tarjeta")).toList();
    }

    /** El texto de accesibilidad del ícono de estado de una tarjeta (el estado no va solo en color). */
    private static String estadoDe(Node tarjeta) {
        return all(tarjeta).stream().filter(n -> n.getStyleClass().contains("juez-estado"))
                .map(Node::getAccessibleText).findFirst().orElse("");
    }

    private static Button boton(Node root, String text) {
        return all(root).stream().filter(n -> n instanceof Button b && b.getText() != null && b.getText().startsWith(text))
                .map(n -> (Button) n).findFirst().orElse(null);
    }

    @Test
    void cadaLugarTieneSuTarjetaConSuEstado() throws Exception {
        unir(1, true);
        unir(2, false);
        var root = open();
        esperar(root, t -> t.stream().anyMatch(x -> x.startsWith("Visto hace")), "la tarjeta conectada");
        FxTest.onFx(() -> {
            var cards = tarjetas(root);
            assertEquals(3, cards.size(), "una tarjeta por lugar");

            var conectado = cards.get(0);
            assertEquals("Conectado", estadoDe(conectado));
            assertTrue(all(conectado).stream().anyMatch(n -> n instanceof Labeled l
                    && l.getText() != null && l.getText().startsWith("Visto hace")), "visto hace en la conectada");

            var pendiente = cards.get(1);
            assertEquals("Esperando aprobación", estadoDe(pendiente));
            assertTrue(pendiente.getStyleClass().contains("juez-pendiente"), "borde ámbar de pendiente");
            assertTrue(boton(pendiente, "Aprobar") != null && boton(pendiente, "Rechazar") != null,
                    "Aprobar y Rechazar en la pendiente");

            var sin = cards.get(2);
            assertEquals("Sin conectar", estadoDe(sin));
            assertTrue(all(sin).stream().anyMatch(n -> n instanceof ImageView && n.getStyleClass().contains("seat-qr")),
                    "QR en la tarjeta sin conectar");
            assertTrue(all(sin).stream().anyMatch(n -> n instanceof Labeled l && l.getText() != null
                    && l.getText().matches("\\d{3} \\d{3}")), "código de 6 números en la tarjeta sin conectar");
            assertTrue(boton(sin, "Nuevo código") != null, "Nuevo código en la tarjeta sin conectar");
            return null;
        });
    }

    @Test
    void laHuellaSeFormateaEnCuatroGrupos() {
        // Las primeras 16 hex de la huella, en mayúsculas y en 4 grupos de 4: la misma cadena que el teléfono.
        assertEquals("7F3A C21E 09B4 D85A", SetupScreen.huellaEnGrupos("7f3ac21e09b4d85a" + "ee".repeat(24)));
    }

    @Test
    void laHuellaPendienteVaEnCuatroGruposComoEnElTelefono() throws Exception {
        unir(1, false);
        var root = open();
        var esperada = SetupScreen.huellaEnGrupos(DeviceProof.fingerprint(DeviceProof.encodePublicKey(llaves.get(1))));
        // Cada grupo es su propia celda, en orden: leídos de corrido, dan la cadena de cuatro grupos.
        esperar(root, t -> String.join(" ", t).contains(esperada), "la huella en cuatro grupos " + esperada);
    }

    @Test
    void unJuezConectadoDiceVistoHaceNSegundos() throws Exception {
        unir(1, true); // su último mensaje llega a los 100 s del reloj falso
        now.set(102_000);
        var root = open();
        // La etiqueta lleva la huella detrás: «Visto hace 2 s · huella XXXX·XXXX».
        esperar(root, t -> t.stream().anyMatch(x -> x.startsWith("Visto hace 2 s")), "Visto hace 2 s");
        now.set(105_000);
        esperar(root, t -> t.stream().anyMatch(x -> x.startsWith("Visto hace 5 s")), "Visto hace 5 s");
    }

    @Test
    void laConectadaMuestraLosOchoHexDeSuHuella() throws Exception {
        unir(1, true);
        var root = open();
        var corta = SetupScreen.huellaCorta(DeviceProof.fingerprint(DeviceProof.encodePublicKey(llaves.get(1))));
        esperar(root, t -> t.stream().anyMatch(x -> x.endsWith(" · huella " + corta)), "huella " + corta);
    }

    @Test
    void elEncabezadoLlevaElNumeroDePelea() throws Exception {
        var root = abrir(id -> Optional.of(8));
        esperar(root, t -> t.contains("PASO 2 DE 4 · PELEA 8"), "el eyebrow con el número de pelea");
    }

    /**
     * DSK-103: el cableado real de App. Un torneo de verdad (revisar, confirmar, sortear, bloquear y pelear en vivo)
     * da la pelea activa; el encabezado debe mostrar el número que Sesiones le da, por {@code PeleasDelEvento::numero}.
     */
    @Test
    void elEncabezadoMuestraElNumeroDePeleaConElCableadoDeApp() throws Exception {
        var evento = "ev-torneo-v7";
        var torneoDb = Database.open(dir.resolve("torneo.db"));
        var tokens = new SeatTokens();
        var fightsT = new FightService(torneoDb, tokens, () -> LocalDate.of(2026, 12, 20));
        var hubT = new JudgeHub(torneoDb, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        try {
            new FuncionRepository(torneoDb)
                    .save(new FuncionRepository.FuncionRow(evento, "Copa Inventada", "2026-12-20", 3, 3));
            var query = new TorneoQuery(torneoDb, () -> Optional.of(evento));
            var torneo = query.torneo();
            var resultados = new ResultService(torneoDb, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            var combates = new CombateService(torneoDb, torneo, fightsT, resultados);
            query.conCombates(combates);
            torneo.revisar(evento, List.of(
                    FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "ELITE", "57"),
                    FilaConcentrado.cruda(4, "Berta Ficticia Dos", "Club Sur", "Femenil", "ELITE", "57"),
                    FilaConcentrado.cruda(5, "Carla Ficticia Tres", "Club Este", "Femenil", "ELITE", "57"),
                    FilaConcentrado.cruda(6, "Dora Ficticia Cuatro", "Club Este", "Femenil", "ELITE", "57")));
            var division = torneo.confirmar(evento).get(0).id();
            torneo.sortear(evento, division);
            torneo.bloquear(evento, division);
            var combate = combates.llave(evento, division).combates().get(0).id();
            var pelea = combates.pelearEnVivo(evento, combate);

            var delEvento = new PeleasDelEvento(torneoDb, torneo, combates,
                    new SesionService(torneoDb, torneo, combates), App.funciones(torneoDb, fightsT, hubT));
            var esperado = delEvento.numero(pelea.id()).orElseThrow();

            // Igual que App: el número de pelea llega desde PeleasDelEvento, no de un valor fijo.
            var screen = new SetupScreen(fightsT, hubT, 8765, () -> { }, LiveRefresh.DIRECT);
            screen.alNumeroDePelea(delEvento::numero);
            var root = FxTest.onFx(() -> {
                var node = screen.build();
                scenes.add(new Scene(new StackPane(node), 1280, 800));
                return node;
            });
            esperar(root, t -> t.contains("PASO 2 DE 4 · PELEA " + esperado), "el número de pelea del evento " + esperado);
        } finally {
            hubT.close();
            torneoDb.close();
        }
    }

    @Test
    void laLineaDiceQueFaltaParaIniciar() throws Exception {
        unir(1, true);
        unir(2, false);
        var root = open();
        esperarTexto(root, "Falta conectar al Juez 3 y aprobar al Juez 2 para iniciar la pelea.");
        hub.approve(fight, 2);
        esperarTexto(root, "Falta conectar al Juez 3 para iniciar la pelea.");
        unir(3, true);
        esperar(root, t -> !t.contains("Falta conectar al Juez 3 para iniciar la pelea."), "la línea sin faltantes");
    }

    @Test
    void iniciarSeHabilitaSoloConTodosAprobados() throws Exception {
        unir(1, true);
        unir(2, true);
        unir(3, false);
        var root = open();
        esperar(root, t -> t.stream().anyMatch(x -> x.startsWith("Iniciar pelea")), "el botón de iniciar");
        FxTest.onFx(() -> {
            assertTrue(boton(root, "Iniciar pelea").isDisabled(), "con un lugar pendiente no se inicia");
            return null;
        });
        hub.approve(fight, 3);
        long limite = System.nanoTime() + 3_000_000_000L;
        while (FxTest.onFx(() -> boton(root, "Iniciar pelea").isDisabled()) && System.nanoTime() < limite) {
            Thread.sleep(50);
        }
        assertFalse(FxTest.onFx(() -> boton(root, "Iniciar pelea").isDisabled()), "con todos aprobados sí se inicia");
    }

    @Test
    void elEncabezadoEsPaso2De4ConectaALosJueces() throws Exception {
        var root = open();
        esperar(root, t -> t.contains("CONECTA A LOS JUECES"), "el título v7");
        assertTrue(FxTest.onFx(() -> texts(root)).contains("PASO 2 DE 4"), "el eyebrow dice paso 2 de 4");
    }

    /** Con cuatro jueces a 1280×720: tarjetas y «Iniciar pelea» dentro de la ventana, sin texto recortado. */
    @Test
    void cuatroJuecesCabenEnLaVentanaSinRecortes() throws Exception {
        peleaDe(4);
        unir(1, true);
        unir(2, false);
        unir(4, true);
        var root = abrir(id -> Optional.of(8));
        esperar(root, t -> t.stream().anyMatch(x -> x.startsWith("Visto hace")), "la tarjeta conectada");
        cabeEnLaVentana(ventana(root, 1280, 720), root, 4);
    }

    /** Con cinco jueces (el máximo) a 1280×720: el Juez 5 no se recorta ni sale de la ventana. */
    @Test
    void cincoJuecesCabenEnLaVentanaSinRecortes() throws Exception {
        peleaDe(5);
        unir(1, true);
        unir(2, false);
        unir(4, true);
        var root = abrir(id -> Optional.of(8));
        esperar(root, t -> t.stream().anyMatch(x -> x.startsWith("Visto hace")), "la tarjeta conectada");
        cabeEnLaVentana(ventana(root, 1280, 720), root, 5);
    }

    /** Con tres jueces en la ventana mínima de 1100×700: la huella y «Visto hace · huella» no se salen de su tarjeta. */
    @Test
    void tresJuecesCabenEnLaVentanaMinimaSinRecortes() throws Exception {
        unir(1, true);
        unir(2, false);
        var root = abrir(id -> Optional.of(8));
        esperar(root, t -> t.stream().anyMatch(x -> x.startsWith("Visto hace")), "la tarjeta conectada");
        cabeEnLaVentana(ventana(root, 1100, 700), root, 3);
    }

    /**
     * Monta la pantalla como en la app ({@code App.show}): barra lateral y, en la columna de 1100 px, un ScrollPane sin
     * barra horizontal. Así una tarjeta que no cabe se recorta igual que en la central.
     */
    private Scene ventana(Node pantalla, int ancho, int alto) throws Exception {
        return FxTest.onFx(() -> {
            Theme.loadFonts();
            if (pantalla.getParent() instanceof Pane padre) {
                padre.getChildren().remove(pantalla);
            }
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
            Nav.apply(bar, Nav.JUECES);
            bar.showProgress("Velada inventada", 0, 0);
            root.setLeft(bar);
            pantalla.getStyleClass().add("screen");
            ((Region) pantalla).setMaxWidth(1100);
            var page = new VBox(pantalla);
            page.getStyleClass().add("content");
            page.setAlignment(Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            root.setCenter(scroll);
            var scene = new Scene(root, ancho, alto);
            Theme.apply(scene);
            scenes.add(scene);
            return scene;
        });
    }

    private static Bounds enEscena(Node n) {
        return n.localToScene(n.getBoundsInLocal());
    }

    /** Un texto está recortado si JavaFX lo ha acortado con «…» o le ha dado menos sitio del que pide. */
    private static boolean recortado(Labeled l) {
        if (l.getText().contains("…")) {
            return true;
        }
        if (l.isWrapText()) {
            return l.getHeight() + 0.5 < l.prefHeight(l.getWidth());
        }
        return l.getWidth() + 0.5 < l.prefWidth(-1);
    }

    private static boolean dentro(Bounds por, Bounds caja) {
        return por.getMinX() >= caja.getMinX() - 1 && por.getMaxX() <= caja.getMaxX() + 1
                && por.getMinY() >= caja.getMinY() - 1 && por.getMaxY() <= caja.getMaxY() + 1;
    }

    private static boolean solapan(Bounds a, Bounds b) {
        double x = Math.min(a.getMaxX(), b.getMaxX()) - Math.max(a.getMinX(), b.getMinX());
        double y = Math.min(a.getMaxY(), b.getMaxY()) - Math.max(a.getMinY(), b.getMinY());
        return x > 1 && y > 1;
    }

    /**
     * Mide la pantalla ya montada en su ventana. En horizontal, cada tarjeta y «Iniciar pelea» caben en la ventana (la
     * central no tiene barra horizontal); en vertical, las tarjetas caben en la pantalla, que se desplaza. Ningún texto
     * recortado ni fuera de su tarjeta, ninguna tarjeta encima de otra. La huella nunca se recorta: es lo que se compara.
     */
    private void cabeEnLaVentana(Scene escena, Node pantalla, int jueces) throws Exception {
        FxTest.onFx(() -> {
            escena.getRoot().applyCss();
            ((Parent) escena.getRoot()).layout();
            ((Parent) escena.getRoot()).layout();
            var ventana = new BoundingBox(0, 0, escena.getWidth(), escena.getHeight());
            var anchoVentana = new BoundingBox(0, 0, escena.getWidth(), Double.MAX_VALUE);
            var pagina = enEscena(pantalla);
            assertTrue(pagina.getMaxX() <= escena.getWidth() + 1, "la pantalla sale de la ventana: " + pagina);
            var tarjetas = tarjetas(pantalla);
            assertEquals(jueces, tarjetas.size(), "una tarjeta por juez");
            for (var t : tarjetas) {
                var caja = enEscena(t);
                assertTrue(dentro(caja, anchoVentana), "la tarjeta sale de la ventana: " + caja);
                assertTrue(dentro(caja, pagina), "la tarjeta sale de la pantalla: " + caja);
                for (var n : all(t)) {
                    if (n instanceof Labeled l && l.isVisible() && l.getText() != null && !l.getText().isEmpty()) {
                        assertFalse(recortado(l), "texto recortado: «" + l.getText() + "» en " + enEscena(l));
                        assertTrue(dentro(enEscena(l), caja), "«" + l.getText() + "» sale de su tarjeta");
                    }
                }
            }
            for (int i = 0; i < tarjetas.size(); i++) {
                for (int j = i + 1; j < tarjetas.size(); j++) {
                    assertFalse(solapan(enEscena(tarjetas.get(i)), enEscena(tarjetas.get(j))),
                            "las tarjetas " + (i + 1) + " y " + (j + 1) + " se enciman");
                }
            }
            var start = boton(pantalla, "Iniciar pelea");
            assertNotNull(start, "el botón Iniciar pelea");
            assertTrue(dentro(enEscena(start), ventana), "Iniciar pelea sale de la ventana: " + enEscena(start));
            assertFalse(recortado(start), "Iniciar pelea recortado");
            return null;
        });
    }

    /**
     * Captura de los estados que la referencia no muestra («Sin conexión», «Rechazado») y de 4 y 5 jueces, en claro y
     * oscuro. Datos inventados.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaEstadosYCuatroYCincoJueces() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        peleaDe(4);
        var caido = unir(1, true);
        unir(2, true);
        unir(3, false);
        unir(4, false);
        hub.onClose(caido); // el juez 1 estaba aprobado y se cae: sin conexión
        assertTrue(hub.reject(fight, 3)); // el juez 3 queda rechazado
        var estados = abrir(id -> Optional.of(8));
        esperar(estados, t -> t.stream().anyMatch(x -> x.startsWith("Visto hace")), "la tarjeta conectada");
        FxTest.onFx(() -> {
            var cards = tarjetas(estados);
            assertEquals(List.of("Sin conexión", "Conectado", "Rechazado", "Esperando aprobación"),
                    cards.stream().map(SetupV7Test::estadoDe).toList(), "un estado por tarjeta");
            return null;
        });
        capturar(out, "juez-estados", estados);

        peleaDe(4);
        unir(1, true);
        unir(2, false);
        unir(4, true);
        var cuatro = abrir(id -> Optional.of(8));
        esperar(cuatro, t -> t.stream().anyMatch(x -> x.startsWith("Visto hace")), "la tarjeta conectada");
        capturar(out, "juez-cuatro", cuatro);

        peleaDe(5);
        unir(1, true);
        unir(2, false);
        unir(4, true);
        var cinco = abrir(id -> Optional.of(8));
        esperar(cinco, t -> t.stream().anyMatch(x -> x.startsWith("Visto hace")), "la tarjeta conectada");
        capturar(out, "juez-cinco", cinco);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaJuecesEnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        unir(1, true);
        unir(2, false);
        var mezcla = abrir(id -> Optional.of(8)); // conectado, pendiente y sin conectar
        esperar(mezcla, t -> t.stream().anyMatch(x -> x.startsWith("Visto hace")), "la tarjeta conectada");
        capturar(out, "juez", mezcla);
        Files.copy(out.resolve("juez-claro.png"), out.resolve("1280.png"), StandardCopyOption.REPLACE_EXISTING);
        hub.approve(fight, 2);
        unir(3, true);
        var listo = abrir(id -> Optional.of(8)); // todos aprobados: Iniciar pelea habilitado
        esperar(listo, t -> t.contains("Todos los jueces están conectados y aprobados. Puedes iniciar la pelea."), "listo");
        capturar(out, "juez-listo", listo);
        // Sin pelea: otra base sin ninguna, para el estado vacío.
        var vacioDb = Database.open(dir.resolve("vacio.db"));
        try {
            var vacioHub = new JudgeHub(vacioDb, new SeatTokens(), ServerEvents.NONE, Duration.ofSeconds(30), now::get);
            var vacioFights = new FightService(vacioDb, new SeatTokens(), () -> LocalDate.of(2026, 11, 30));
            var vacio = FxTest.onFx(() -> {
                var node = new SetupScreen(vacioFights, vacioHub, 8765, () -> { }, LiveRefresh.DIRECT).build();
                scenes.add(new Scene(new StackPane(node), 1280, 800));
                return node;
            });
            esperar(vacio, t -> t.stream().anyMatch(x -> x.startsWith("Crea la pelea")), "el estado vacío");
            capturar(out, "juez-vacio", vacio);
            vacioHub.close();
        } finally {
            vacioDb.close();
        }
    }

    /**
     * Guarda claro y oscuro de la pantalla a 1280×800, dentro de la barra lateral como en la app; deja el tema claro
     * al terminar.
     */
    private void capturar(Path out, String nombre, Node pantalla) throws Exception {
        var escena = FxTest.onFx(() -> {
            if (pantalla.getParent() instanceof Pane padre) {
                padre.getChildren().remove(pantalla);
            }
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
            Nav.apply(bar, Nav.JUECES);
            bar.showProgress("Velada inventada", 0, 0);
            root.setLeft(bar);
            var centro = new StackPane(pantalla);
            centro.getStyleClass().add("content");
            root.setCenter(centro);
            var scene = new Scene(root, 1280, 800);
            scenes.add(scene);
            return scene;
        });
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            var img = FxTest.onFx(() -> {
                Theme.apply(escena);
                escena.getRoot().applyCss();
                escena.getRoot().layout();
                escena.snapshot(null); // el primer dibujo de una escena nueva sale a medias: se descarta
                return escena.snapshot(null);
            });
            var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
            var px = img.getPixelReader();
            for (int y = 0; y < buf.getHeight(); y++) {
                for (int x = 0; x < buf.getWidth(); x++) {
                    buf.setRGB(x, y, px.getArgb(x, y));
                }
            }
            ImageIO.write(buf, "png", out.resolve(nombre + "-" + sufijo + ".png").toFile());
        }
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
    }
}
