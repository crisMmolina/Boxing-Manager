package com.sigebox.central;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DbException;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.Respaldo;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.Conn;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeServer;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.InicioQuery;
import com.sigebox.central.ui.inicio.InicioScreen;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.inicio.RespaldoAccion;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.protocol.Challenge;
import com.sigebox.core.protocol.CodeUnknown;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.Hello;
import com.sigebox.core.protocol.Join;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitRound;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.JoinRejected;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.judgesim.LatencyStats;
import com.sigebox.judgesim.Script;
import com.sigebox.judgesim.SimJudge;
import java.awt.image.BufferedImage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-134 en la app: el candado de «Restaurar respaldo» con los servicios y el hub reales, un teléfono simulado que
 * de verdad se conecta por WebSocket, y el diálogo real ({@link com.sigebox.central.ui.theme.Modal}). Datos inventados;
 * carpetas temporales. Las esperas tienen tope; no hay pausas fijas.
 */
class RestaurarAppTest {

    private static final String EVENTO = "ev-restaurar-app";
    private static final int ROUNDS = 2;
    private static final long ESPERA_S = 30;
    private static final long ESPERA_MS = 60_000;
    private static final long TICK_MS = 50;

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Ezra Ficticio Cinco", "Club Norte", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 17", "60"));

    @TempDir
    Path dir;

    private final SeatTokens tokens = new SeatTokens();
    private final HttpClient client = HttpClient.newHttpClient();
    private final ScheduledExecutorService driver = Executors.newSingleThreadScheduledExecutor();
    private final List<SimJudge> judges = new CopyOnWriteArrayList<>();
    private final List<String> codigosUnidos = new CopyOnWriteArrayList<>();
    private final Map<SimJudge, Long> reintento = new ConcurrentHashMap<>();
    private final Map<SimJudge, List<Message>> recibidos = new ConcurrentHashMap<>();
    private volatile int port;

    private Database db;
    private JudgeHub hub;
    private JudgeServer server;
    private FightService fights;
    private ResultService results;
    private RoundService rounds;
    private TorneoService torneo;
    private CombateService combates;

    @BeforeAll
    static void arrancarFx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void arrancar() {
        db = Database.open(dir.resolve("sigebox.db"));
        var holder = new JudgeHub[1];
        hub = new JudgeHub(db, tokens, new ServerEvents() {
            @Override
            public void onJoinRequested(ServerEvents.JoinRequest r) {
                driver.execute(() -> holder[0].approve(r.fightId(), r.seat())); // la mesa aprueba al instante
            }
        });
        holder[0] = hub;
        server = JudgeServer.start(hub, 0);
        port = server.port();
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", ROUNDS, 3));
        torneo = new TorneoService(db);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        torneo.divisiones(EVENTO).forEach(d -> torneo.sortear(EVENTO, d.id()));
        fights = new FightService(db, tokens);
        fights.puerta(hub);
        results = ResultService.forHub(db, hub);
        rounds = RoundService.forHub(db, hub);
        combates = new CombateService(db, torneo, fights, results);
        combates.alSiguiente(hub::nextFight);
        combates.alTerminarDivision(hub::divisionTerminada);
        driver.scheduleWithFixedDelay(this::conducir, 0, TICK_MS, TimeUnit.MILLISECONDS);
    }

    @AfterEach
    void cerrar() {
        driver.shutdownNow();
        server.close();
        hub.close();
        db.close();
    }

    /**
     * Restaurar, un cambio de pelea y un mensaje de teléfono a la vez. Si el orden de candados fuera otro, esta prueba
     * se colgaría: cada espera tiene tope y, con el hub tomado, el mensaje debe poder entrar.
     */
    @Test
    void restaurarConUnCambioDePeleaYUnMensajeNoSeBloquean() throws Exception {
        var vieja = combates.pelearEnVivo(EVENTO, combate(4, 1));
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        var candado = App.candadoRestauracion(db, hub, combates, fights, torneo, tokens);
        var pool = Executors.newFixedThreadPool(3);
        var barrera = new CyclicBarrier(3);
        try (var r = Respaldo.preparar(respaldo, db.file())) {
            var cambio = pool.submit(() -> {
                barrera.await(ESPERA_S, TimeUnit.SECONDS);
                return combates.cambiarPelea(EVENTO, vieja.id(), combate(4, 2));
            });
            var mensaje = pool.submit(() -> {
                barrera.await(ESPERA_S, TimeUnit.SECONDS);
                hub.onMessage("conexion-ajena", "{\"type\":\"HELLO\"}");
                return null;
            });
            var restauracion = pool.submit(() -> {
                barrera.await(ESPERA_S, TimeUnit.SECONDS);
                try {
                    Respaldo.restaurar(r, db, candado);
                    return "restaurada";
                } catch (DbException e) {
                    return e.getMessage();
                }
            });
            cambio.get(ESPERA_S, TimeUnit.SECONDS);
            mensaje.get(ESPERA_S, TimeUnit.SECONDS);
            var resultado = restauracion.get(ESPERA_S, TimeUnit.SECONDS);
            // Con la pelea «vieja» abierta, la restauración se rechaza; lo que se fija aquí es que nadie se bloquea.
            assertTrue(resultado.equals("restaurada") || resultado.contains("pelea sin cerrar"), resultado);
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * Un teléfono que ya jugó su pelea sigue unido a la base anterior. Al restaurar, la conexión se corta, el código
     * viejo se rechaza y ese teléfono no puede aprobarse ni mandar tarjetas a la base restaurada.
     */
    @Test
    void unTelefonoConectadoNoSeQuedaTrasRestaurarNiPuedeMandarTarjetas() throws Exception {
        var pelea = combates.pelearEnVivo(EVENTO, combate(4, 1));
        var jueces = unir(pelea.id());
        jugar(pelea.id());
        assertEquals(List.of(1, 2, 3), hub.connectedSeats(pelea.id()),
                "los teléfonos siguen unidos a la pelea cerrada antes de restaurar");
        var respaldo = respaldoCon(dir.resolve("respaldo-telefono.db"), "ev-1", "ev-2");
        try (var r = Respaldo.preparar(respaldo, db.file())) {
            Respaldo.restaurar(r, db, App.candadoRestauracion(db, hub, combates, fights, torneo, tokens));
        }
        await(() -> hub.connectedSeats(pelea.id()).isEmpty(), "los teléfonos de la base anterior se desconectan");
        assertTrue(jueces.stream().allMatch(j -> cuantos(j, JoinApproved.class) == 1),
                "ningún teléfono se aprueba de nuevo");
        // Un teléfono que sigue con el código de la base anterior intenta unirse a la base restaurada.
        var viejo = SimJudge.withCode(codigosUnidos.get(0), 1, "Juez con código viejo", plans(), new LatencyStats(),
                System::currentTimeMillis, line -> { });
        judges.add(viejo);
        esperarRechazo(viejo);
        assertTrue(viejo.phase() != SimJudge.Phase.APPROVED, "el código viejo no aprueba al teléfono");
        assertEquals(0, cuantos(viejo, JoinApproved.class), "no hay aprobación con el código viejo");
        assertTrue(hub.connectedSeats(pelea.id()).isEmpty(), "ningún teléfono queda conectado a la pelea anterior");
        assertTrue(new TarjetaRoundRepository(db).byPelea(pelea.id()).isEmpty(),
                "la base restaurada no tiene tarjetas de la pelea anterior");
    }

    /**
     * Tras restaurar, un código de la base anterior ya no sirve: el candado suelta los tokens de cada pelea de la base
     * anterior, y el hub no conserva conexiones de esas peleas.
     */
    @Test
    void trasRestaurarLosCodigosDeLaBaseAnteriorYaNoSirven() throws Exception {
        var pelea = fights.create("Rojo de prueba", "Azul de prueba", ROUNDS, 3);
        var codigo = tokens.issueInvitation(pelea.id(), 1).code();
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("UPDATE fight SET state = 'CERRADA' WHERE id = ?")) {
                ps.setString(1, pelea.id());
                ps.executeUpdate();
            }
            return null;
        });
        assertTrue(tokens.lookup(codigo).isPresent(), "antes de restaurar el código sirve");
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2");
        try (var r = Respaldo.preparar(respaldo, db.file())) {
            Respaldo.restaurar(r, db, App.candadoRestauracion(db, hub, combates, fights, torneo, tokens));
        }
        assertTrue(tokens.lookup(codigo).isEmpty(), "el código de la base anterior ya no sirve");
        assertTrue(hub.connectedSeats(pelea.id()).isEmpty(), "ningún teléfono queda conectado a la pelea anterior");
        var funciones = new FuncionRepository(db);
        assertTrue(funciones.find("ev-1").isPresent() && funciones.find("ev-2").isPresent(),
                "la base restaurada trae los eventos del respaldo");
        assertTrue(funciones.find(EVENTO).isEmpty(), "el evento de la base anterior ya no está");
    }

    // --- Diálogo real: foco, Enter, Esc y la acción roja -----------------------------------------------------

    /** Un diálogo de prueba. Sin {@code durante} responde {@code confirma}; con él, muestra el modal real. */
    private static final class Dialogo implements RespaldoAccion.Dialogos {
        private final Path elegido;
        private final boolean confirma;
        private final Runnable durante;
        private final AtomicReference<Throwable> fallo = new AtomicReference<>();
        final CountDownLatch inspeccionado = new CountDownLatch(1);
        final List<String> textos = new CopyOnWriteArrayList<>();
        final AtomicInteger preguntas = new AtomicInteger();

        Dialogo(Path elegido, boolean confirma) {
            this(elegido, confirma, null);
        }

        Dialogo(Path elegido, boolean confirma, Runnable durante) {
            this.elegido = elegido;
            this.confirma = confirma;
            this.durante = durante;
        }

        @Override
        public boolean confirmar(String titulo, String texto, String accion) {
            return false;
        }

        @Override
        public Optional<Path> destino(Window owner, String nombre) {
            return Optional.empty();
        }

        @Override
        public Optional<Path> origen(Window owner) {
            return Optional.of(elegido);
        }

        @Override
        public boolean confirmarPeligroso(String titulo, String texto, String accion, String cancelar) {
            textos.addAll(List.of(titulo, texto, accion, cancelar));
            preguntas.incrementAndGet();
            if (durante == null) {
                inspeccionado.countDown();
                return confirma;
            }
            // El modal real espera en un bucle anidado: la inspección corre dentro de ese bucle, en JavaFX.
            Platform.runLater(() -> {
                try {
                    durante.run();
                } catch (Throwable t) {
                    fallo.set(t);
                } finally {
                    cerrarModal();
                    inspeccionado.countDown();
                }
            });
            return RespaldoAccion.DIALOGOS.confirmarPeligroso(titulo, texto, accion, cancelar);
        }

        void comprobarFallo() throws Throwable {
            if (fallo.get() != null) {
                throw fallo.get();
            }
        }
    }

    /** El modal abierto en cualquier ventana, o {@code null}. Solo en JavaFX. */
    private static Node modalAbierto() {
        for (Window w : Window.getWindows()) {
            if (w.getScene() != null && w.getScene().getRoot().lookup(".modal") != null) {
                return w.getScene().getRoot().lookup(".modal");
            }
        }
        return null;
    }

    private static Button botonDelModal(String texto) {
        var modal = modalAbierto();
        for (var n : modal.lookupAll(".button")) {
            if (n instanceof Button b && texto.equals(b.getText())) {
                return b;
            }
        }
        throw new AssertionError("no hay un botón «" + texto + "» en el modal");
    }

    private static void tecla(Node destino, KeyCode codigo) {
        Event.fireEvent(destino, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", codigo, false, false, false, false));
    }

    /** Esc sobre lo que tiene el foco dentro del modal; si el modal ya cerró, no hace nada. */
    private static void cerrarModal() {
        var modal = modalAbierto();
        if (modal != null) {
            var foco = modal.getScene().getFocusOwner();
            tecla(foco != null ? foco : modal, KeyCode.ESCAPE);
        }
    }

    /** El color que se pinta en el borde izquierdo del botón (dentro del relleno, lejos del texto). */
    private static Color colorPintado(Button b) {
        b.applyCss();
        b.layout();
        var params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        WritableImage img = b.snapshot(params, null);
        return img.getPixelReader().getColor(6, (int) (img.getHeight() / 2));
    }

    private static boolean rojo(Color c) {
        return c.getRed() > 0.5 && c.getGreen() < 0.3 && c.getBlue() < 0.3;
    }

    /** Elegir un respaldo bueno, confirmar la inspección y esperar el mensaje final en la etiqueta. */
    private void restaurarConDialogo(Runnable inspeccion, String mensajeFinal) throws Throwable {
        var respaldo = respaldoCon(dir.resolve("respaldo-dialogo.db"), "ev-1", "ev-2");
        var dialogo = new Dialogo(respaldo, false, inspeccion);
        var accion = new RespaldoAccion(db.file(), dialogo).restaurando(db, trabajo -> trabajo.run(), () -> { });
        var ventana = ventana(consulta(db), accion, new int[] {1100, 700});
        try {
            pulsar(ventana);
            assertTrue(dialogo.inspeccionado.await(ESPERA_S, TimeUnit.SECONDS), "el modal se abrió y se inspeccionó");
            dialogo.comprobarFallo();
            esperarTexto(accion.estado(), mensajeFinal);
            assertEquals(1, eventos(db), "la base no cambió: sigue con su único evento");
        } finally {
            cerrarStage(ventana);
        }
    }

    /** Espera el rechazo del código viejo, o falla diciendo qué sí recibió el teléfono. */
    private void esperarRechazo(SimJudge j) throws InterruptedException {
        long limite = System.currentTimeMillis() + ESPERA_MS;
        while (cuantos(j, JoinRejected.class) + cuantos(j, CodeUnknown.class) < 1) {
            if (System.currentTimeMillis() > limite) {
                fail("el teléfono " + j.seat() + " no recibió rechazo; fase " + j.phase() + "; recibió "
                        + recibidos.getOrDefault(j, List.of()).stream().map(m -> m.getClass().getSimpleName()).toList());
            }
            Thread.sleep(50);
        }
    }


    /** El foco empieza en «Cancelar» y Enter no restaura por accidente. */
    @Test
    void elFocoEmpiezaEnCancelarYEnterNoRestaura() throws Throwable {
        var foco = new AtomicReference<String>();
        restaurarConDialogo(() -> {
            var modal = modalAbierto();
            assertTrue(modal != null, "el modal está abierto");
            var f = modal.getScene().getFocusOwner();
            foco.set(f instanceof Button b ? b.getText() : String.valueOf(f));
            tecla(f, KeyCode.ENTER);
        }, "No se restauró nada.");
        assertEquals("Cancelar", foco.get(), "el foco empieza en la opción segura");
    }

    /** Esc cancela el diálogo: no se restaura y la base queda igual. */
    @Test
    void escCancelaElDialogo() throws Throwable {
        restaurarConDialogo(() -> {
            var modal = modalAbierto();
            assertTrue(modal != null, "el modal está abierto");
            tecla(modal.getScene().getFocusOwner(), KeyCode.ESCAPE);
        }, "No se restauró nada.");
    }

    /** Una sola acción roja en el diálogo, y es la de restaurar; «Cancelar» no es roja. */
    @Test
    void laAccionRojaEsUnaSolaYSeVePintadaComoRoja() throws Throwable {
        var rojos = new ArrayList<String>();
        var colores = new ArrayList<String>();
        restaurarConDialogo(() -> {
            var modal = modalAbierto();
            assertTrue(modal != null, "el modal está abierto");
            for (var n : modal.lookupAll(".button")) {
                if (n instanceof Button b && b.isVisible()) {
                    var c = colorPintado(b);
                    colores.add(b.getText() + "=" + c);
                    if (rojo(c)) {
                        rojos.add(b.getText());
                    }
                }
            }
        }, "No se restauró nada.");
        assertEquals(List.of("Restaurar respaldo"), rojos, "una sola acción roja: " + colores);
    }

    // --- Mensajes, doble clic y pantalla --------------------------------------------------------------------

    /** Confirmar restaura una vez aunque haya doble clic; el mensaje dice dónde queda la base anterior. */
    @Test
    void confirmarRestauraYDiceDondeQuedaLaAnterior() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2");
        var dialogo = new Dialogo(respaldo, true);
        var accion = new RespaldoAccion(db.file(), dialogo).restaurando(db, trabajo -> trabajo.run(), () -> { });
        var boton = FxTest.onFx(accion::restaurarBoton);
        FxTest.onFx(() -> {
            boton.fire();
            boton.fire();
            return null;
        });
        assertTrue(dialogo.inspeccionado.await(ESPERA_S, TimeUnit.SECONDS), "el diálogo se pregunta");
        esperarTexto(accion.estado(), "Base restaurada: 2 eventos");
        assertEquals(1, dialogo.preguntas.get(), "con un doble clic se pregunta una sola vez");
        var mensaje = textoDe(accion.estado());
        assertTrue(mensaje.contains("antes-de-restaurar"), mensaje);
        assertTrue(mensaje.contains("junto a la base"), mensaje);
        assertEquals(2, eventos(db), "la base trae los eventos del respaldo");
    }

    /** Un respaldo que no sirve se muestra en pantalla con su motivo, y la base no cambia. */
    @Test
    void unRechazoSeMuestraEnPantallaYNoCambiaLaBase() throws Exception {
        var danado = dir.resolve("danado.db");
        Files.writeString(danado, "esto no es una base");
        var dialogo = new Dialogo(danado, true);
        var accion = new RespaldoAccion(db.file(), dialogo).restaurando(db, trabajo -> trabajo.run(), () -> { });
        var boton = FxTest.onFx(accion::restaurarBoton);
        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        esperarTexto(accion.estado(), "No se restauró nada.");
        assertEquals(0, dialogo.preguntas.get(), "un respaldo dañado no llega a preguntar");
        assertEquals(1, eventos(db), "la base no cambió");
    }

    @Test
    void elBotonDeRestaurarVaJuntoAGuardarConLaListaVacia() throws Exception {
        try (var vacia = Database.open(dir.resolve("vacia.db"))) {
            var query = new InicioQuery(vacia, new FuncionService(vacia, fights));
            var accion = new RespaldoAccion(vacia.file(), new Dialogo(null, false));
            var inicio = FxTest.onFx(() -> new InicioScreen(query, id -> { }, () -> { }).conRespaldo(accion).build());
            var restaurar = FxTest.onFx(() -> inicio.lookup("#inicio-restaurar"));
            assertTrue(restaurar instanceof Button, "el botón existe aunque no haya eventos");
            assertTrue(FxTest.onFx(restaurar::isVisible), "el botón se ve");
        }
    }

    /**
     * Capturas de cada estado, en claro y oscuro, a 1100×700 y 1280×800, en {@code SIGEBOX_SCREENSHOTS}. Las fotos se
     * escriben aquí; se miran a mano.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeLosEstadosDeRestaurar() throws Throwable {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        try {
            for (var tema : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
                var sufijoTema = tema == Theme.Mode.LIGHT ? "claro" : "oscuro";
                FxTest.onFx(() -> {
                    if (Theme.mode() != tema) {
                        Theme.toggle();
                    }
                    return null;
                });
                for (var medida : List.of(new int[] {1100, 700}, new int[] {1280, 800})) {
                    var sufijo = sufijoTema + "-" + medida[0] + "x" + medida[1];
                    capturarEstados(out, sufijo, medida);
                }
            }
        } finally {
            FxTest.onFx(() -> {
                Theme.setReducedMotion(null);
                if (Theme.mode() != Theme.Mode.LIGHT) {
                    Theme.toggle();
                }
                return null;
            });
        }
    }

    private void capturarEstados(Path out, String sufijo, int[] medida) throws Throwable {
        capturarDialogo(out, sufijo, medida);
        capturarEnCursoYExito(out, sufijo, medida);
        capturarRechazo(out, sufijo, medida, "05-rechazo-danado", rechazoDanado(sufijo));
        capturarRechazo(out, sufijo, medida, "06-rechazo-mas-nuevo", respaldoDeVersionNueva(sufijo));
        capturarPeleaAbierta(out, sufijo, medida);
        capturarInicioVacio(out, sufijo, medida);
    }

    /** 01 el diálogo con el número de eventos; 02 el foco en «Cancelar». Se cierra con Esc. */
    private void capturarDialogo(Path out, String sufijo, int[] medida) throws Throwable {
        try (var base = baseNueva("cap-dialogo-" + sufijo + ".db", true, false)) {
            var respaldo = respaldoCon(dir.resolve("cap-dialogo-r-" + sufijo + ".db"), "ev-1", "ev-2");
            var st = new AtomicReference<Stage>();
            var dialogo = new Dialogo(respaldo, false, () -> {
                var s = st.get();
                try {
                    write(out.resolve("01-dialogo-" + sufijo + ".png"), dibujarAqui(s));
                    var cancelar = botonDelModal("Cancelar");
                    assertTrue(s.getScene().getFocusOwner() == cancelar, "el foco está en «Cancelar»");
                    write(out.resolve("02-foco-" + sufijo + ".png"), recortar(dibujarAqui(s), cancelar));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            var accion = new RespaldoAccion(base.file(), dialogo).restaurando(base, trabajo -> trabajo.run(), () -> { });
            var ventana = ventana(consulta(base), accion, medida);
            st.set(ventana);
            try {
                pulsar(ventana);
                assertTrue(dialogo.inspeccionado.await(ESPERA_S, TimeUnit.SECONDS), "el modal se inspeccionó");
                dialogo.comprobarFallo();
                esperarTexto(accion.estado(), "No se restauró nada.");
            } finally {
                cerrarStage(ventana);
            }
        }
    }

    /** 03 en curso (la copia espera un candado de prueba); 04 éxito con el nombre de la base anterior. */
    private void capturarEnCursoYExito(Path out, String sufijo, int[] medida) throws Throwable {
        try (var base = baseNueva("cap-exito-" + sufijo + ".db", true, false)) {
            var respaldo = respaldoCon(dir.resolve("cap-exito-r-" + sufijo + ".db"), "ev-1", "ev-2");
            var suelta = new CountDownLatch(1);
            var dialogo = new Dialogo(respaldo, false, () -> botonDelModal("Restaurar respaldo").fire());
            Respaldo.Candado candado = trabajo -> {
                esperar(suelta);
                trabajo.run();
            };
            var accion = new RespaldoAccion(base.file(), dialogo).restaurando(base, candado, () -> { });
            var ventana = ventana(consulta(base), accion, medida);
            try {
                pulsar(ventana);
                esperarTexto(accion.estado(), "Restaurando el respaldo");
                write(out.resolve("03-en-curso-" + sufijo + ".png"), foto(ventana));
                suelta.countDown();
                esperarTexto(accion.estado(), "Base restaurada");
                write(out.resolve("04-exito-" + sufijo + ".png"), foto(ventana));
            } finally {
                suelta.countDown();
                cerrarStage(ventana);
            }
        }
    }

    /** 05 y 06: un respaldo que no se acepta, con su motivo en la pantalla. */
    private void capturarRechazo(Path out, String sufijo, int[] medida, String nombre, Path archivo) throws Throwable {
        try (var base = baseNueva("cap-" + nombre + "-" + sufijo + ".db", true, false)) {
            var accion = new RespaldoAccion(base.file(), new Dialogo(archivo, false))
                    .restaurando(base, trabajo -> trabajo.run(), () -> { });
            var ventana = ventana(consulta(base), accion, medida);
            try {
                pulsar(ventana);
                esperarTexto(accion.estado(), "No se restauró nada.");
                write(out.resolve(nombre + "-" + sufijo + ".png"), foto(ventana));
            } finally {
                cerrarStage(ventana);
            }
        }
    }

    /** 07: la base tiene una pelea sin cerrar; el modal acepta y la restauración se rechaza en pantalla. */
    private void capturarPeleaAbierta(Path out, String sufijo, int[] medida) throws Throwable {
        try (var base = baseNueva("cap-abierta-" + sufijo + ".db", true, true)) {
            var respaldo = respaldoCon(dir.resolve("cap-abierta-r-" + sufijo + ".db"), "ev-1", "ev-2");
            var dialogo = new Dialogo(respaldo, false, () -> botonDelModal("Restaurar respaldo").fire());
            var accion = new RespaldoAccion(base.file(), dialogo).restaurando(base, trabajo -> trabajo.run(), () -> { });
            var ventana = ventana(consulta(base), accion, medida);
            try {
                pulsar(ventana);
                esperarTexto(accion.estado(), "No se restauró nada.");
                write(out.resolve("07-rechazo-pelea-abierta-" + sufijo + ".png"), foto(ventana));
            } finally {
                cerrarStage(ventana);
            }
        }
    }

    /** 08: Inicio sin ningún evento, con los tres botones. */
    private void capturarInicioVacio(Path out, String sufijo, int[] medida) throws Throwable {
        try (var base = baseNueva("cap-vacia-" + sufijo + ".db", false, false)) {
            var accion = new RespaldoAccion(base.file(), new Dialogo(null, false))
                    .restaurando(base, trabajo -> trabajo.run(), () -> { });
            var ventana = ventana(consulta(base), accion, medida);
            try {
                write(out.resolve("08-inicio-vacia-" + sufijo + ".png"), foto(ventana));
            } finally {
                cerrarStage(ventana);
            }
        }
    }

    private Database baseNueva(String nombre, boolean eventos, boolean peleaAbierta) {
        var base = Database.open(dir.resolve(nombre));
        if (eventos) {
            new FuncionRepository(base).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", ROUNDS, 3));
        }
        if (peleaAbierta) {
            new FightService(base, new SeatTokens()).create("Rojo de prueba", "Azul de prueba", ROUNDS, 3);
        }
        return base;
    }

    private static InicioQuery consulta(Database base) {
        return new InicioQuery(base, new FuncionService(base, new FightService(base, new SeatTokens())));
    }

    private Path rechazoDanado(String sufijo) throws Exception {
        var danado = dir.resolve("cap-danado-" + sufijo + ".db");
        Files.writeString(danado, "esto no es una base");
        return danado;
    }

    /** Un respaldo con un esquema de una versión que esta central no conoce. */
    private Path respaldoDeVersionNueva(String sufijo) throws Exception {
        var archivo = dir.resolve("cap-version-nueva-" + sufijo + ".db");
        try (var base = Database.open(archivo)) {
            base.inTransaction(c -> {
                try (var st = c.createStatement()) {
                    st.execute("INSERT INTO schema_version (version, name, applied_ms) VALUES (99, 'futuro', 0)");
                }
                return null;
            });
        }
        return archivo;
    }

    /** Pulsa «Restaurar respaldo» de la ventana, en JavaFX. */
    private static void pulsar(Stage ventana) throws Exception {
        FxTest.onFx(() -> {
            ((Button) ventana.getScene().lookup("#inicio-restaurar")).fire();
            return null;
        });
    }

    private static void esperar(CountDownLatch suelta) {
        try {
            if (!suelta.await(ESPERA_S, TimeUnit.SECONDS)) {
                throw new IllegalStateException("el candado de prueba no se soltó");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static String textoDeFx(Label etiqueta) throws Exception {
        return FxTest.onFx(etiqueta::getText);
    }

    /** Marco de la app (barra lateral, Inicio) con el botón de restaurar y su acción, como en la app. */
    private static Stage ventana(InicioQuery query, RespaldoAccion accion, int[] medida) throws Exception {
        return ventanaDeInicio(() -> new InicioScreen(query, id -> { }, () -> { }).conRespaldo(accion).build(), medida);
    }

    /** Como {@link #ventana}, con la pantalla de Inicio que arma {@code inicio}, en el hilo de JavaFX. */
    private static Stage ventanaDeInicio(Supplier<Node> inicio, int[] medida) throws Exception {
        return FxTest.onFx(() -> {
            var nodo = inicio.get();
            var bar = new SideNav(Nav.STEPS, Nav.LINKS, com.sigebox.central.ui.rounds.RoundsScreen.ID, x -> { });
            Nav.apply(bar, InicioScreen.ID);
            nodo.getStyleClass().add("screen");
            var page = new VBox(nodo);
            page.getStyleClass().add("content");
            page.setAlignment(Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            root.setLeft(bar);
            root.setCenter(new StackPane(scroll));
            var st = new Stage();
            var escena = new Scene(root, medida[0], medida[1]);
            Theme.apply(escena);
            st.setScene(escena);
            st.show();
            return st;
        });
    }

    private static void cerrarStage(Stage stage) throws Exception {
        FxTest.onFx(() -> {
            stage.close();
            return null;
        });
    }

    /** La foto de la ventana (y del modal si está abierto), desde el hilo de la prueba. */
    private static WritableImage foto(Stage stage) throws Exception {
        var holder = new AtomicReference<WritableImage>();
        FxTest.onFx(() -> {
            holder.set(dibujarAqui(stage));
            return null;
        });
        return holder.get();
    }

    /** La foto en el hilo de JavaFX (dentro de un bucle anidado del modal no se puede usar {@code onFx}). */
    private static WritableImage dibujarAqui(Stage stage) {
        var escena = stage.getScene();
        escena.getRoot().applyCss();
        escena.getRoot().layout();
        escena.snapshot(null);
        return escena.snapshot(null);
    }

    private static WritableImage recortar(WritableImage img, Button boton) {
        Bounds b = boton.localToScene(boton.getBoundsInLocal());
        int x = Math.max(0, (int) b.getMinX() - 16);
        int y = Math.max(0, (int) b.getMinY() - 16);
        int w = Math.min((int) img.getWidth() - x, (int) b.getWidth() + 32 + 200);
        int h = Math.min((int) img.getHeight() - y, (int) b.getHeight() + 32);
        return new WritableImage(img.getPixelReader(), x, y, w, h);
    }

    private static void write(Path file, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }

    // --- Jueces simulados por WebSocket (mismo patrón que it/CambiarPeleaIT) ---------------------------------

    /**
     * Revisión de seguridad (B2): si la restauración falla, los teléfonos y los códigos de la base anterior se sueltan
     * igual, porque no se sabe con certeza qué base quedó.
     */
    /**
     * N2 (revisión de seguridad): un rechazo antes de copiar («hay una pelea sin cerrar») no toca la base. Los dos
     * teléfonos conectados siguen conectados, ninguna conexión se corta y un código que nadie usó sigue valiendo.
     */
    @Test
    void unRechazoAntesDeCopiarNoSueltaTelefonosNiCodigos() throws Exception {
        var pelea = fights.create("Rojo de prueba", "Azul de prueba", 3, 3).id();
        var conectados = new ArrayList<ConexionFalsa>();
        for (int asiento = 1; asiento <= 2; asiento++) {
            var c = new ConexionFalsa();
            hub.onOpen(c);
            var telefono = Telefono.nuevo("telefono-" + asiento);
            hub.onMessage(c.id(), Messages.encode(telefono.join(pelea, asiento, tokens.issue(pelea, asiento), c.nonce())));
            await(() -> c.recibio(JoinApproved.class), "el teléfono del lugar " + asiento + " entra");
            conectados.add(c);
        }
        setEstado(pelea, "EN_CURSO");
        var libre = tokens.issueInvitation(pelea, 3).token();
        var respaldo = dir.resolve("respaldo-rechazo.db");
        Respaldo.guardar(db.file(), respaldo);
        var candado = App.candadoRestauracion(db, hub, combates, fights, torneo, tokens);
        assertThrows(DbException.class, () -> {
            try (var r = Respaldo.preparar(respaldo, db.file())) {
                Respaldo.restaurar(r, db, candado);
            }
        });
        assertEquals(List.of(1, 2), hub.connectedSeats(pelea), "los dos teléfonos siguen conectados");
        assertTrue(conectados.stream().allMatch(c -> c.cerrada == null), "ninguna conexión se corta");
        var nuevo = new ConexionFalsa();
        hub.onOpen(nuevo);
        hub.onMessage(nuevo.id(), Messages.encode(Telefono.nuevo("telefono-3").join(pelea, 3, libre, nuevo.nonce())));
        await(() -> nuevo.recibio(JoinApproved.class), "el código sin usar sigue valiendo tras el rechazo");
    }

    /**
     * N2: si la vuelta atrás no se pudo comprobar, no se sabe qué base quedó: los teléfonos y códigos de la base anterior
     * se sueltan igual.
     */
    @Test
    void unaVueltaAtrasNoComprobadaSueltaTelefonosYCodigos() throws Exception {
        // Pelea en curso con los tres teléfonos aprobados: sin cerrarla, los jueces no se desconectan solos.
        var pelea = combates.pelearEnVivo(EVENTO, combate(4, 1));
        unir(pelea.id());
        assertEquals(List.of(1, 2, 3), hub.connectedSeats(pelea.id()));
        var candado = App.candadoRestauracion(db, hub, combates, fights, torneo, tokens);
        assertThrows(DbException.class,
                () -> candado.exclusivo(() -> {
                    throw Respaldo.vueltaSinComprobar("No se pudo comprobar la vuelta atrás.", null);
                }));
        await(() -> hub.connectedSeats(pelea.id()).isEmpty(),
                "los teléfonos se sueltan si la vuelta atrás no se pudo comprobar");
        assertCodigoViejoRechazado();
    }

    /**
     * N3 (revisión de seguridad): un teléfono de la pelea anterior, ya CERRADA en el respaldo, no vuelve aprobado a la
     * pelea siguiente al restaurar. Su HELLO sobre la pelea cerrada se corta, su tarjeta no se guarda, y con un código
     * nuevo sí entra. La clave pública se conserva.
     */
    @Test
    void unTelefonoDeUnaPeleaCerradaNoVuelveAprobadoPorUnRespaldo() throws Exception {
        var funciones = App.funciones(db, fights, hub);
        var evento = funciones.crear("Velada de prueba", java.time.LocalDate.of(2026, 5, 1), 2, 1,
                List.of(new FuncionService.Esquinas("R1", "A1"), new FuncionService.Esquinas("R2", "A2")));
        var f1 = funciones.siguiente(evento.id()).id();
        var a = Telefono.nuevo("telefono-A");
        var c1 = new ConexionFalsa();
        hub.onOpen(c1);
        hub.onMessage(c1.id(), Messages.encode(a.join(f1, 1, tokens.issue(f1, 1), c1.nonce())));
        await(() -> c1.recibio(JoinApproved.class), "el teléfono A entra a la primera pelea");
        setEstado(f1, "CERRADA");
        var respaldo = dir.resolve("respaldo-entre-peleas.db");
        Respaldo.guardar(db.file(), respaldo);
        try (var r = Respaldo.preparar(respaldo, db.file())) {
            Respaldo.restaurar(r, db, App.candadoRestauracion(db, hub, combates, fights, torneo, tokens));
        }
        await(() -> c1.cerrada != null, "la conexión del teléfono A sobre la pelea cerrada se corta al restaurar");

        var f2 = App.funciones(db, fights, hub).siguiente(evento.id()).id();
        assertEquals(0, q("SELECT COUNT(*) FROM judge_seat WHERE fight_id = '" + f2 + "' AND approved_ms IS NOT NULL"),
                "el teléfono A no nace aprobado en la pelea siguiente");
        assertEquals(1, q("SELECT COUNT(*) FROM judge_seat WHERE fight_id = '" + f1 + "' AND public_key IS NOT NULL"),
                "la clave pública de la pelea cerrada se conserva");

        var c2 = new ConexionFalsa();
        hub.onOpen(c2);
        hub.onMessage(c2.id(), Messages.encode(a.hello(f1, 1, c2.nonce())));
        assertTrue(c2.cerrada != null, "el HELLO del teléfono A sobre la pelea cerrada se cierra");
        var c3 = new ConexionFalsa();
        hub.onOpen(c3);
        hub.onMessage(c3.id(), Messages.encode(a.hello(f2, 1, c3.nonce())));
        hub.onMessage(c3.id(), Messages.encode(new SubmitRound(f2, 1, 1, 10, 9)));
        assertTrue(new TarjetaRoundRepository(db).byPelea(f2).isEmpty(), "su tarjeta no se guarda");

        var nuevo = new ConexionFalsa();
        hub.onOpen(nuevo);
        hub.onMessage(nuevo.id(), Messages.encode(a.join(f2, 1, tokens.issue(f2, 1), nuevo.nonce())));
        await(() -> nuevo.recibio(JoinApproved.class), "el mismo teléfono con un código nuevo sí entra");
    }

    /** Un número de una consulta de una columna (para comprobar la base viva en las pruebas). */
    private long q(String sql) {
        return db.inTransaction(c -> {
            try (var st = c.createStatement(); var rs = st.executeQuery(sql)) {
                rs.next();
                return rs.getLong(1);
            }
        });
    }

    /**
     * Revisión de seguridad (B3): tras restaurar una pelea abierta del respaldo, el lugar acepta una invitación nueva y
     * aprobación de un teléfono nuevo; el código de la base anterior ya no entra.
     */
    @Test
    void unaPeleaAbiertaRestauradaAceptaUnCodigoNuevoYNoElViejo() throws Exception {
        var pelea = combates.pelearEnVivo(EVENTO, combate(4, 1));
        unir(pelea.id());
        var respaldo = dir.resolve("respaldo-abierta.db");
        Respaldo.guardar(db.file(), respaldo);
        jugar(pelea.id());
        try (var r = Respaldo.preparar(respaldo, db.file())) {
            Respaldo.restaurar(r, db, App.candadoRestauracion(db, hub, combates, fights, torneo, tokens));
        }
        await(() -> hub.connectedSeats(pelea.id()).isEmpty(), "los teléfonos de la base anterior se desconectan");
        assertCodigoViejoRechazado();
        var codigo = fights.invite(pelea.id(), 1, "localhost", port).code();
        var nuevo = SimJudge.withCode(codigo, 1, "Juez con código nuevo", plans(), new LatencyStats(),
                System::currentTimeMillis, line -> { });
        judges.add(nuevo);
        await(() -> pelea.id().equals(nuevo.fightId()) && nuevo.phase() == SimJudge.Phase.APPROVED,
                "el teléfono con código nuevo entra y queda aprobado en la pelea abierta restaurada");
    }

    /** El código de la base anterior no entra: el teléfono recibe un rechazo y no queda aprobado. */
    private void assertCodigoViejoRechazado() throws Exception {
        var viejo = SimJudge.withCode(codigosUnidos.get(0), 1, "Juez con código viejo", plans(), new LatencyStats(),
                System::currentTimeMillis, line -> { });
        judges.add(viejo);
        esperarRechazo(viejo);
        assertTrue(viejo.phase() != SimJudge.Phase.APPROVED, "el código viejo no aprueba al teléfono");
    }

    /**
     * Revisión (punto 4), a nivel de socket: el teléfono de la base anterior se corta al restaurar, su HELLO se cierra y
     * su tarjeta no se guarda; el mismo teléfono con código nuevo y aprobación sí entra.
     */
    @Test
    void elTelefonoRevocadoNoEntraNiMandaTarjetasYElMismoConCodigoNuevoSi() throws Exception {
        var pelea = fights.create("Rojo de prueba", "Azul de prueba", 3, 3).id();
        var a = Telefono.nuevo("telefono-A");
        var c1 = new ConexionFalsa();
        hub.onOpen(c1);
        hub.onMessage(c1.id(), Messages.encode(a.join(pelea, 1, tokens.issue(pelea, 1), c1.nonce())));
        await(() -> c1.recibio(JoinApproved.class), "el teléfono entra con su código");
        setEstado(pelea, "EN_CURSO");
        var respaldo = dir.resolve("respaldo-revocado.db");
        Respaldo.guardar(db.file(), respaldo);
        setEstado(pelea, "CERRADA");
        try (var r = Respaldo.preparar(respaldo, db.file())) {
            Respaldo.restaurar(r, db, App.candadoRestauracion(db, hub, combates, fights, torneo, tokens));
        }
        await(() -> c1.cerrada != null, "la conexión del teléfono de la base anterior se corta al restaurar");

        var c2 = new ConexionFalsa();
        hub.onOpen(c2);
        hub.onMessage(c2.id(), Messages.encode(a.hello(pelea, 1, c2.nonce())));
        assertTrue(c2.cerrada != null, "el HELLO del teléfono revocado se cierra");
        assertFalse(c2.recibio(State.class), "el teléfono revocado no recibe STATE");
        hub.onMessage(c2.id(), Messages.encode(new SubmitRound(pelea, 1, 1, 10, 9)));
        assertTrue(new TarjetaRoundRepository(db).byPelea(pelea).isEmpty(), "su tarjeta no se guarda");

        var c3 = new ConexionFalsa();
        hub.onOpen(c3);
        hub.onMessage(c3.id(), Messages.encode(a.join(pelea, 1, tokens.issue(pelea, 1), c3.nonce())));
        await(() -> c3.recibio(JoinApproved.class), "el mismo teléfono con código nuevo entra aprobado");
    }

    /** Revisión (punto 5): mientras se restaura, «Nuevo evento» también está apagado, y vuelve al terminar. */
    @Test
    void mientrasSeRestauraNuevoEventoEstaApagado() throws Throwable {
        try (var base = baseNueva("nuevo-apagado.db", true, false)) {
            var respaldo = respaldoCon(dir.resolve("nuevo-apagado-r.db"), "ev-1");
            var suelta = new CountDownLatch(1);
            Respaldo.Candado candado = trabajo -> {
                esperar(suelta);
                trabajo.run();
            };
            var accion = new RespaldoAccion(base.file(), new Dialogo(respaldo, true))
                    .restaurando(base, candado, () -> { });
            var ventana = ventana(consulta(base), accion, new int[] {1100, 700});
            try {
                pulsar(ventana);
                esperarTexto(accion.estado(), "Restaurando el respaldo");
                var nuevo = FxTest.onFx(() -> (Button) ventana.getScene().lookup("#inicio-nuevo"));
                assertTrue(FxTest.onFx(() -> nuevo.isDisable()), "«Nuevo evento» se apaga mientras se restaura");
                suelta.countDown();
                esperarTexto(accion.estado(), "Base restaurada");
                assertFalse(FxTest.onFx(() -> nuevo.isDisable()), "«Nuevo evento» vuelve a encenderse al terminar");
            } finally {
                suelta.countDown();
                cerrarStage(ventana);
            }
        }
    }

    /**
     * Revisión (N2): con una pelea sin cerrar, «Restaurar respaldo» se apaga junto con «Nuevo evento», con el mismo dato
     * de Inicio. El servicio sigue rechazando la restauración por su cuenta.
     */
    @Test
    void conUnaPeleaAbiertaRestaurarRespaldoTambienEstaApagado() throws Throwable {
        try (var base = baseNueva("restaurar-apagado.db", true, true)) {
            var respaldo = respaldoCon(dir.resolve("restaurar-apagado-r.db"), "ev-1");
            var accion = new RespaldoAccion(base.file(), new Dialogo(respaldo, true))
                    .restaurando(base, Runnable::run, () -> { });
            // Inicio como la app: register con el mismo dato de «pelea sin cerrar» que el arranque real.
            var pantallas = new Screens<Node>();
            var funciones = new FuncionService(base, new FightService(base, new SeatTokens()));
            InicioScreen.register(pantallas, consulta(base), funciones, id -> { },
                    () -> new PeleaRepository(base).findActive().isPresent(), accion);
            var ventana = ventanaDeInicio(() -> pantallas.show(InicioScreen.ID), new int[] {1100, 700});
            try {
                var restaurar = FxTest.onFx(() -> (Button) ventana.getScene().lookup("#inicio-restaurar"));
                var nuevo = FxTest.onFx(() -> (Button) ventana.getScene().lookup("#inicio-nuevo"));
                await(() -> {
                    try {
                        return FxTest.onFx(nuevo::isDisable);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }, "«Nuevo evento» se apaga con una pelea sin cerrar");
                assertTrue(FxTest.onFx(restaurar::isDisable),
                        "«Restaurar respaldo» se apaga con una pelea sin cerrar, igual que «Nuevo evento»");
            } finally {
                cerrarStage(ventana);
            }
        }
    }

    /** Un teléfono de prueba: llave propia, y los mensajes firmados como los manda el teléfono real. */
    private record Telefono(KeyPair llave, String dispositivo) {
        static Telefono nuevo(String dispositivo) throws Exception {
            var g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec("secp256r1"));
            return new Telefono(g.generateKeyPair(), dispositivo);
        }

        String clave() {
            return DeviceProof.encodePublicKey(llave.getPublic());
        }

        Join join(String pelea, int asiento, String token, String nonce) {
            return new Join(pelea, asiento, token, "Juez Ficticio", dispositivo, clave(), nonce,
                    DeviceProof.sign(llave.getPrivate(), DeviceProof.joinText(pelea, asiento, token, dispositivo, nonce)));
        }

        Hello hello(String pelea, int asiento, String nonce) {
            return new Hello(pelea, asiento, dispositivo, nonce,
                    DeviceProof.sign(llave.getPrivate(), DeviceProof.helloText(pelea, asiento, dispositivo, nonce)));
        }
    }

    /** Una conexión falsa: recoge lo que la central manda y registra si la cierra. */
    private static final class ConexionFalsa implements Conn {
        private static final AtomicInteger NUMERO = new AtomicInteger();
        private final String id = "falsa-" + NUMERO.incrementAndGet();
        private final List<Message> enviados = new CopyOnWriteArrayList<>();
        private volatile Integer cerrada;

        @Override
        public String id() {
            return id;
        }

        @Override
        public void send(String texto) {
            enviados.add(Messages.decode(texto));
        }

        @Override
        public void close(int codigo, String razon) {
            cerrada = codigo;
        }

        String nonce() {
            return ((Challenge) enviados.get(0)).nonce();
        }

        boolean recibio(Class<?> tipo) {
            return enviados.stream().anyMatch(tipo::isInstance);
        }
    }

    /** Pone la pelea en el estado dado en la base viva (para preparar un respaldo o abrir la restauración). */
    private void setEstado(String pelea, String estado) {
        db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.executeUpdate("UPDATE fight SET state = '" + estado + "' WHERE id = '" + pelea + "'");
            }
            return null;
        });
    }

    private static TreeMap<Integer, Script.Plan> plans() {
        var plans = new TreeMap<Integer, Script.Plan>();
        for (int r = 1; r <= ROUNDS; r++) {
            plans.put(r, new Script.Plan(r, 10, 9, false));
        }
        return plans;
    }

    /** Tres jueces entran con el código de cada lugar de {@code pelea} y la mesa los aprueba. */
    private List<SimJudge> unir(String pelea) throws InterruptedException {
        var nuevos = new ArrayList<SimJudge>();
        for (int n = 1; n <= 3; n++) {
            var plans = new TreeMap<Integer, Script.Plan>();
            for (int r = 1; r <= ROUNDS; r++) {
                plans.put(r, new Script.Plan(r, 10, 9, false));
            }
            var codigo = fights.invite(pelea, n, "localhost", port).code();
            codigosUnidos.add(codigo);
            nuevos.add(SimJudge.withCode(codigo, n, "Juez " + n, plans, new LatencyStats(), System::currentTimeMillis,
                    line -> { }));
        }
        judges.addAll(nuevos);
        await(() -> nuevos.stream().allMatch(j -> pelea.equals(j.fightId()) && j.phase() == SimJudge.Phase.APPROVED)
                && hub.connectedSeats(pelea).equals(List.of(1, 2, 3)), "los jueces aprobados en " + pelea);
        return nuevos;
    }

    /** Todos los rounds, las tarjetas finales y el cierre. */
    private void jugar(String pelea) throws InterruptedException {
        for (int n = 1; n <= ROUNDS; n++) {
            int round = n;
            rounds.openRound(pelea, n);
            await(() -> rounds.board(pelea, round).missing().isEmpty(), "tarjetas del round " + round);
            rounds.closeRound(pelea, n, null);
        }
        await(() -> results.canClose(pelea), "tarjetas finales de " + pelea);
        results.close(pelea);
    }

    private long cuantos(SimJudge juez, Class<? extends Message> tipo) {
        return recibidos.getOrDefault(juez, List.of()).stream().filter(tipo::isInstance).count();
    }

    /** Lo que hace el bucle de JudgeSim: conectar a los que no están conectados y avanzar cada uno. */
    private void conducir() {
        try {
            long now = System.currentTimeMillis();
            for (var j : judges) {
                if (j.phase() == SimJudge.Phase.DISCONNECTED && now >= reintento.getOrDefault(j, 0L)) {
                    reintento.put(j, now + 500);
                    conectar(j);
                }
                j.tick();
            }
        } catch (RuntimeException e) {
            e.printStackTrace();
        }
    }

    private void conectar(SimJudge judge) {
        judge.connecting();
        var uri = URI.create("ws://localhost:" + port + JudgeServer.PATH);
        client.newWebSocketBuilder().buildAsync(uri, new WebSocket.Listener() {
            private final StringBuilder partial = new StringBuilder();
            private SimJudge.Transport transport;

            @Override
            public void onOpen(WebSocket ws) {
                transport = new SimJudge.Transport() {
                    @Override
                    public void send(String text) {
                        ws.sendText(text, true);
                    }

                    @Override
                    public void close() {
                        ws.abort();
                    }
                };
                judge.connected(transport);
                ws.request(1);
            }

            @Override
            public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
                partial.append(data);
                if (last) {
                    var text = partial.toString();
                    partial.setLength(0);
                    recibidos.computeIfAbsent(judge, k -> new CopyOnWriteArrayList<>()).add(Messages.decode(text));
                    judge.onMessage(text);
                }
                ws.request(1);
                return null;
            }

            @Override
            public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
                judge.disconnected(transport);
                return null;
            }

            @Override
            public void onError(WebSocket ws, Throwable error) {
                judge.disconnected(transport);
            }
        }).orTimeout(5, TimeUnit.SECONDS).exceptionally(e -> {
            judge.connectFailed();
            return null;
        });
    }

    private static void await(BooleanSupplier condicion, String que) throws InterruptedException {
        long limite = System.currentTimeMillis() + ESPERA_MS;
        while (!condicion.getAsBoolean()) {
            if (System.currentTimeMillis() > limite) {
                fail("tiempo agotado esperando " + que);
            }
            Thread.sleep(50);
        }
    }

    // --- Ayudas comunes --------------------------------------------------------------------------------------

    /** Espera a que la etiqueta muestre el fragmento, con tope de tiempo, sin dormir a ciegas. */
    private static void esperarTexto(Label etiqueta, String fragmento) throws Exception {
        var listo = new CountDownLatch(1);
        FxTest.onFx(() -> {
            if (etiqueta.getText() != null && etiqueta.getText().contains(fragmento)) {
                listo.countDown();
            }
            etiqueta.textProperty().addListener((obs, viejo, nuevo) -> {
                if (nuevo != null && nuevo.contains(fragmento)) {
                    listo.countDown();
                }
            });
            return null;
        });
        assertTrue(listo.await(ESPERA_S, TimeUnit.SECONDS),
                "esperaba «" + fragmento + "» y quedó: " + textoDeFx(etiqueta));
    }

    private static String textoDe(Label etiqueta) throws Exception {
        return textoDeFx(etiqueta);
    }

    private long eventos(Database base) {
        return base.inTransaction(c -> {
            try (var st = c.createStatement(); var rs = st.executeQuery("SELECT count(*) FROM funcion")) {
                rs.next();
                return rs.getLong(1);
            }
        });
    }

    private long combate(int inscritos, int posicion) {
        var division = torneo.divisiones(EVENTO).stream().filter(d -> d.inscritos() == inscritos).findFirst()
                .orElseThrow();
        return combates.llave(EVENTO, division.id()).combates().stream()
                .filter(v -> v.combate().id().equals(new Avance.IdCombate(1, posicion))).findFirst().orElseThrow().id();
    }

    private static Path respaldoCon(Path archivo, String... eventos) throws Exception {
        try (var db = Database.open(archivo)) {
            for (var id : eventos) {
                new FuncionRepository(db).save(new FuncionRepository.FuncionRow(id, "Velada " + id, "2026-05-01", 6, 3));
            }
        }
        return archivo;
    }
}
