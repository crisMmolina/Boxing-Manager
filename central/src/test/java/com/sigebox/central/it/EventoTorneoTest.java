package com.sigebox.central.it;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.sigebox.central.App;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeServer;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.PeleasDelEvento.PeleaDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.ui.Labels;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.inicio.InicioQuery;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.log.LogQuery;
import com.sigebox.central.ui.result.ReporteDelEvento;
import com.sigebox.central.ui.result.ResultStepScreen;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.protocol.CodeLookup;
import com.sigebox.core.protocol.DivisionEnded;
import com.sigebox.core.protocol.Join;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.ProtocolException;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.judgesim.LatencyStats;
import com.sigebox.judgesim.Script;
import com.sigebox.judgesim.SimJudge;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.dhatim.fastexcel.Workbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * QA-014 (spec 012): un evento de punta a punta como una sola cosa, con datos inventados y la central real armada como
 * en {@code App.Window}.
 *
 * <p>Concentrado de tres divisiones: A (femenil, 4 inscritos), B (varonil 60 kg, 4) y C (varonil 66 kg, 2). Sesión 1:
 * peleas 1 a 5; sesión 2: las finales 6 (A) y 7 (B). Van en vivo las peleas 1, 2, 3 y 7; las demás, en papel. Así hay
 * una pelea siguiente de la misma división (1→2), un cambio de división (2→3) y un regreso a la división de la
 * anterior en vivo con papel en medio (3→7).
 *
 * <p>Las pruebas {@code ...ComoLoArmaLaVentana} copian el cableado de {@code App.Window.main}: si {@code App} cambia
 * cómo arma esas piezas, la copia de aquí se cambia igual.
 */
class EventoTorneoTest {

    private static final int ROUNDS = 3;
    private static final int JUECES = 3;
    private static final int PELEAS = 7;
    private static final Set<Integer> EN_VIVO = Set.of(1, 2, 3, 7);
    private static final long TICK_MS = 100;
    private static final long ESPERA_MS = 60_000;

    /** Puntos {rojo, azul} por juez y round: gana la roja, sin empate que desempatar. */
    private static final int[][][] CARDS = {
        {{10, 9}, {10, 9}, {10, 9}},
        {{10, 9}, {10, 9}, {10, 9}},
        {{9, 10}, {9, 10}, {10, 9}},
    };

    private static final String[] ENCABEZADOS = {"NOMBRE COMPLETO", "ALCALDIA/CLUB", "RAMA", "CATEGORIA", "DIVISION"};

    @TempDir
    Path dir;

    private final HttpClient client = HttpClient.newHttpClient();
    private final SeatTokens tokens = new SeatTokens();
    private final List<SimJudge> judges = new CopyOnWriteArrayList<>();
    private final Map<SimJudge, Long> reintento = new ConcurrentHashMap<>();
    private final Map<SimJudge, List<Message>> recibidos = new ConcurrentHashMap<>();
    private final List<Message> enviados = new CopyOnWriteArrayList<>();
    private final AtomicInteger solicitudes = new AtomicInteger();
    private final LatencyStats stats = new LatencyStats();
    private final ScheduledExecutorService driver = Executors.newSingleThreadScheduledExecutor();
    private final Map<String, byte[]> guardados = new ConcurrentHashMap<>();
    private volatile int port;

    private Database db;
    private JudgeHub hub;
    private JudgeServer server;
    private FightService fights;
    private FuncionService service;
    private FuncionFlow flow;
    private ResultService results;
    private RoundService rounds;
    private TorneoQuery torneo;
    private CombateService combates;
    private SesionService sesiones;
    private PeleasDelEvento delEvento;
    private PeleaRepository peleas;
    private String evento;

    /** La central armada como en {@code App.Window.main}, en un puerto libre y con una base temporal. */
    @BeforeEach
    void arrancar() throws Exception {
        FxTest.start();
        db = Database.open(dir.resolve("sigebox.db"));
        var holder = new JudgeHub[1];
        hub = new JudgeHub(db, tokens, new ServerEvents() {
            @Override
            public void onJoinRequested(ServerEvents.JoinRequest r) {
                solicitudes.incrementAndGet();
                driver.execute(() -> holder[0].approve(r.fightId(), r.seat())); // la mesa aprueba al instante
            }
        });
        holder[0] = hub;
        server = JudgeServer.start(hub, 0);
        port = server.port();
        peleas = new PeleaRepository(db);
        fights = new FightService(db, tokens);
        service = App.funciones(db, fights, hub);
        flow = new FuncionFlow(service, new FuncionQuery(db));
        results = ResultService.forHub(db, hub);
        rounds = RoundService.forHub(db, hub);
        torneo = new TorneoQuery(db, flow::funcionId);
        combates = new CombateService(db, torneo.torneo(), fights, results);
        torneo.conCombates(combates);
        combates.alSiguiente(hub::nextFight);
        combates.alTerminarDivision(hub::divisionTerminada);
        sesiones = new SesionService(db, torneo.torneo(), combates);
        delEvento = new PeleasDelEvento(db, torneo.torneo(), combates, sesiones, service);
        flow.conTorneo(delEvento, combates);
        driver.scheduleWithFixedDelay(this::conducir, 0, TICK_MS, TimeUnit.MILLISECONDS);
    }

    @AfterEach
    void cerrar() {
        driver.shutdownNow();
        server.close();
        hub.close();
        db.close();
    }

    // ------------------------------------------------------------------ el evento de punta a punta

    @Test
    void unEventoNuevoSeJuegaEnOrdenConJuecesPorDivisionUnSoloNumeroYSuBitacora() throws Exception {
        crearEventoConLlaves();
        assertTrue(service.cartelera(evento).isEmpty(), "un evento nuevo no tiene cartelera a mano");
        var plan = delEvento.peleas(evento);
        assertEquals(PELEAS, plan.size(), "tres divisiones: 3 + 3 + 1 peleas");
        var divisionA = plan.get(0).division();
        var divisionB = plan.get(2).division();

        var resultado = resultadoDelEvento();
        var bitacora = new LogQuery(db); // como en App
        var nombrePorNumero = new LinkedHashMap<Integer, PeleaDelEvento>();
        var juecesPorDivision = new LinkedHashMap<Long, List<SimJudge>>();
        var codigosPorDivision = new LinkedHashMap<Long, Set<String>>();
        String anteriorEnVivo = null;
        Long divisionAnterior = null;

        assertEquals("1 de 7", barra(), "antes de empezar");
        assertInicio(0, "Sin empezar");

        for (int k = 1; k <= PELEAS; k++) {
            var siguiente = flow.siguientePelea().orElseThrow();
            assertEquals(k, siguiente.numero(), "las peleas salen en el orden de las sesiones");
            assertEquals(k <= 5 ? 1 : 2, siguiente.sesion(), "sesión de la pelea " + k);
            assertEquals(k, numeroEnSesiones(siguiente.combateId()), "Sesiones numera igual la pelea " + k);
            nombrePorNumero.put(k, siguiente);

            if (!EN_VIVO.contains(k)) {
                capturarPapel(siguiente, k);
            } else {
                long division = siguiente.division().id();
                // La primera la inicia el botón de Evento; las demás, el de Resultado.
                iniciarDesde(k == 1 ? evento(null) : resultado, k == 1 ? FuncionScreen.ID : ResultStepScreen.ID,
                        "Iniciar pelea " + k);
                var fight = peleas.findActive().orElseThrow(() -> new AssertionError("sin pelea activa")).id();
                assertEquals(fight, pelea(k).peleaId(), "la pelea activa es la " + k);
                assertEquals(k, numeroEnSesiones(siguiente.combateId()), "Sesiones, con la pelea " + k + " en vivo");
                assertEquals(k + " de 7", barra(), "la barra con la pelea en vivo");

                if (divisionAnterior != null && divisionAnterior == division) {
                    var mismos = juecesPorDivision.get(division);
                    var previa = anteriorEnVivo;
                    await(() -> listos(mismos, fight), "los jueces pasan solos a la pelea " + fight);
                    for (var juez : mismos) {
                        var aviso = ultimo(juez, NextFight.class);
                        assertEquals(previa, aviso.fightId(), "NEXT_FIGHT sale de la pelea anterior");
                        assertEquals(fight, aviso.nextFightId(), "NEXT_FIGHT lleva a la pelea nueva");
                        assertEquals(juez.seat(), aviso.seat(), "conserva su lugar");
                    }
                } else {
                    if (divisionAnterior != null) {
                        var salientes = juecesPorDivision.get(divisionAnterior);
                        var previa = anteriorEnVivo;
                        var nombre = divisionA.nombre();
                        await(() -> salientes.stream().allMatch(j -> j.phase() == SimJudge.Phase.DONE
                                && cuantos(j, DivisionEnded.class) == 1), "DIVISION_ENDED a la división anterior");
                        for (var juez : salientes) {
                            var aviso = ultimo(juez, DivisionEnded.class);
                            assertEquals(previa, aviso.fightId());
                            assertEquals(nombre, aviso.division(), "el aviso nombra la división que terminó");
                        }
                        var lugares = new LugarJuezRepository(db);
                        for (int lugar = 1; lugar <= JUECES; lugar++) {
                            assertTrue(lugares.find(fight, lugar).map(l -> l.aprobadoEnMs() == null).orElse(true),
                                    "al cambiar de división no se copian lugares");
                        }
                        assertTrue(hub.connectedSeats(fight).isEmpty(), "nadie pasa solo a otra división");
                    }
                    var codigos = new HashSet<String>();
                    juecesPorDivision.put(division, unirJueces(fight, codigos));
                    codigosPorDivision.put(division, codigos);
                }
                anteriorEnVivo = fight;
                divisionAnterior = division;

                jugar(fight);
                assertEquals("Cerrar pelea " + k, textoDelBoton(resultado, "cerrar-pelea"), "Resultado numera igual");
                results.close(fight); // lo que hace «Cerrar pelea» tras confirmar
                await(() -> judges.stream().filter(j -> fight.equals(j.fightId()))
                        .allMatch(j -> j.phase() == SimJudge.Phase.DONE), "FIGHT_CLOSED de la pelea " + k);

                var nombreEnBitacora = "Pelea " + k + " · " + siguiente.roja().nombre() + " vs "
                        + siguiente.azul().nombre();
                assertEquals(nombreEnBitacora, bitacora.nombres().get(fight), "la Bitácora numera igual");
                assertFalse(bitacora.find(new LogQuery.Filtro(fight, null, null), 500).isEmpty(),
                        "la pelea " + k + " tiene sus filas en la Bitácora");
            }
            assertEquals(Math.min(k + 1, PELEAS) + " de 7", barra(), "la barra tras la pelea " + k);
            assertInicio(k, k == PELEAS ? "Terminado" : "En curso");
        }

        // Jueces por división: un JOIN por juez y por división jugada en vivo, y nada más.
        var divisionesEnVivo = new HashSet<Long>();
        EN_VIVO.forEach(n -> divisionesEnVivo.add(nombrePorNumero.get(n).division().id()));
        assertEquals(Set.of(divisionA.id(), divisionB.id()), divisionesEnVivo);
        long joins = enviados.stream().filter(Join.class::isInstance).count();
        assertEquals((long) JUECES * divisionesEnVivo.size(), joins, "JOIN = jueces × divisiones jugadas en vivo");
        assertEquals(joins, enviados.stream().filter(CodeLookup.class::isInstance).count(), "un código por JOIN");
        assertEquals(joins, solicitudes.get(), "la mesa aprueba lo mismo");
        var codigosA = codigosPorDivision.get(divisionA.id());
        assertTrue(codigosPorDivision.get(divisionB.id()).stream().noneMatch(codigosA::contains), "códigos nuevos");
        for (var juez : juecesPorDivision.get(divisionA.id())) {
            assertEquals(1, cuantos(juez, NextFight.class), "A: un NEXT_FIGHT (pelea 1 a 2)");
            assertEquals(1, cuantos(juez, DivisionEnded.class), "A: un DIVISION_ENDED");
        }
        for (var juez : juecesPorDivision.get(divisionB.id())) {
            assertEquals(1, cuantos(juez, NextFight.class), "B: un NEXT_FIGHT (3 a 7); el papel no cuenta");
            assertEquals(0, cuantos(juez, DivisionEnded.class), "B no termina");
        }

        // La Bitácora del evento trae sorteo, bloqueo, papel y en vivo.
        assertEquals(evento, bitacora.evento().orElseThrow());
        assertAll(
                () -> assertEquals(3, filas(bitacora, "SORTEO"), "un sorteo por división"),
                () -> assertEquals(3, filas(bitacora, "SORTEO_BLOQUEADO"), "un bloqueo por división"),
                () -> assertEquals(PELEAS - EN_VIVO.size(), filas(bitacora, "RESULTADO_PAPEL")),
                () -> assertEquals(EN_VIVO.size(), filas(bitacora, "COMBATE_EN_VIVO")),
                () -> assertEquals(EN_VIVO.size(), filas(bitacora, "FIGHT_CLOSED")),
                () -> assertEquals(2 * JUECES, filas(bitacora, "NEXT_FIGHT_SENT")),
                () -> assertEquals(JUECES, filas(bitacora, "DIVISION_ENDED_SENT")));

        // Sesiones y el Reporte del evento dicen el mismo número para cada pelea, en vivo o de papel.
        for (var e : nombrePorNumero.entrySet()) {
            assertEquals(e.getKey(), numeroEnSesiones(e.getValue().combateId()), "Sesiones al final");
        }
        // Ojo: aquí el reporte lo arma la prueba con las peleas del torneo; App no lo hace (ver las pruebas de abajo).
        var reporte = reporteComoEnApp().conTorneo(delEvento, combates, torneo.torneo());
        var renglones = csv(reporte);
        assertEquals(PELEAS, renglones.size(), "el reporte trae todas las peleas");
        for (int k = 1; k <= PELEAS; k++) {
            var fila = renglones.get(k - 1);
            var pelea = nombrePorNumero.get(k);
            assertEquals(String.valueOf(k), fila[0], "el reporte numera igual");
            assertEquals(pelea.roja().nombre(), fila[2], "roja de la pelea " + k);
            assertEquals(pelea.azul().nombre(), fila[4], "azul de la pelea " + k);
        }
    }

    // ------------------------------------------------------------------ lo que la ventana de la app no cumple

    @Test
    void inicioComoLoArmaLaVentanaCuentaLasPeleasDelTorneo() throws Exception {
        crearEventoConLlaves();
        jugarTodoEnPapel();

        var inicio = new InicioQuery(db, service); // App.java:187
        var fila = inicio.eventos().get(0);

        assertEquals("7 de 7 peleas · 3 divisiones", fila.resumen(), "«N de M» en Inicio");
        assertEquals("Terminado", fila.estado());
    }

    @Test
    void elReporteDelEventoComoLoArmaLaVentanaSePuedeGenerar() throws Exception {
        crearEventoConLlaves();
        jugarTodoEnPapel();

        var reporte = reporteComoEnApp();
        var accion = FxTest.onFx(() -> reporte.accion(evento, new Label()));

        assertTrue(accion.listo(), "con todas las peleas resueltas hay reporte; dice: " + accion.motivo().getText());
    }

    @Test
    void eventoTerminadoOfreceElReporteDelEvento() throws Exception {
        crearEventoConLlaves();
        jugarTodoEnPapel();
        // Con el reporte ya conectado al torneo: aun así, la puerta del torneo tiene que ofrecerlo.
        var reporte = reporteComoEnApp().conTorneo(delEvento, combates, torneo.torneo());
        var pantalla = evento(reporte);

        boolean hayBoton = FxTest.onFx(() -> {
            var node = pantalla.show(FuncionScreen.ID);
            boolean hay = botones(node).stream().anyMatch(b -> "reporte-evento".equals(b.getId()));
            soltar(node);
            return hay;
        });

        assertTrue(hayBoton, "Evento, con todas las peleas resueltas, ofrece «Reporte del evento»");
    }

    @Test
    void laBitacoraNombraConSuNumeroLasPeleasDePapel() throws Exception {
        crearEventoConLlaves();
        // Hasta una pelea cuyo id de combate no coincida con su número: ahí se ve cuál de los dos dice la Bitácora.
        int numero = 0;
        PeleaDelEvento pelea;
        do {
            pelea = flow.siguientePelea().orElseThrow();
            capturarPapel(pelea, ++numero);
        } while (pelea.combateId() == numero);
        assertEquals(numero, numeroEnSesiones(pelea.combateId()), "el número que dice Sesiones");

        var bitacora = new LogQuery(db); // como en App
        var nombres = bitacora.nombres();
        var textos = bitacora.find(new LogQuery.Filtro(null, null, "RESULTADO_PAPEL"), 500).stream()
                .map(e -> LogQuery.nombre(nombres, e.peleaId()) + " | " + Labels.mensaje(e.tipo(), e.detalle()))
                .toList();

        var nombre = "Pelea " + numero + " · " + pelea.roja().nombre() + " vs " + pelea.azul().nombre();
        var mensaje = "Sesiones dice «" + nombre + "» (combate " + pelea.combateId() + "); la Bitácora dice " + textos;
        assertTrue(textos.stream().anyMatch(t -> t.contains(nombre)), mensaje);
    }

    // ------------------------------------------------------------------ el evento

    /** Como «Nuevo evento» y luego Concentrado, Sortear y Bloquear sorteo. */
    private void crearEventoConLlaves() throws IOException {
        evento = service.crear("Copa Inventada", java.time.LocalDate.of(2026, 12, 20), ROUNDS, JUECES, List.of())
                .id();
        var archivo = dir.resolve("concentrado.xlsx");
        escribirConcentrado(archivo);
        torneo.torneo().subir(evento, archivo);
        var divisiones = torneo.torneo().confirmar(evento);
        assertEquals(3, divisiones.size(), "tres divisiones");
        for (var d : divisiones) {
            torneo.torneo().sortear(evento, d.id());
            torneo.torneo().bloquear(evento, d.id());
            assertTrue(torneo.torneo().llave(evento, d.id()).orElseThrow().bloqueada(), "bloqueada: " + d.nombre());
        }
    }

    private static void escribirConcentrado(Path archivo) throws IOException {
        var filas = List.of(
                new String[] {"Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"},
                new String[] {"Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"},
                new String[] {"Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"},
                new String[] {"Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"},
                new String[] {"Elio Ficticio Cinco", "Club Norte", "Varonil", "SUB 15", "60"},
                new String[] {"Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 15", "60"},
                new String[] {"Gael Ficticio Siete", "Club Este", "Varonil", "SUB 15", "60"},
                new String[] {"Hugo Ficticio Ocho", "Club Oeste", "Varonil", "SUB 15", "60"},
                new String[] {"Ivo Ficticio Nueve", "Club Norte", "Varonil", "SUB 15", "66"},
                new String[] {"Joel Ficticio Diez", "Club Sur", "Varonil", "SUB 15", "66"});
        try (var out = Files.newOutputStream(archivo)) {
            var wb = new Workbook(out, "Prueba", "1.0");
            var ws = wb.newWorksheet("Concentrado");
            ws.value(0, 0, "CONCENTRADO COPA INVENTADA");
            for (int c = 0; c < ENCABEZADOS.length; c++) {
                ws.value(1, c, ENCABEZADOS[c]);
            }
            for (int r = 0; r < filas.size(); r++) {
                for (int c = 0; c < ENCABEZADOS.length; c++) {
                    ws.value(r + 2, c, filas.get(r)[c]);
                }
            }
            wb.finish();
        }
    }

    private PeleaDelEvento pelea(int numero) {
        return delEvento.peleas(evento).stream().filter(p -> p.numero() == numero).findFirst().orElseThrow();
    }

    private int numeroEnSesiones(long combateId) {
        return sesiones.sesiones(evento).stream().flatMap(s -> s.peleas().stream())
                .filter(p -> p.combateId() == combateId).findFirst().orElseThrow().numero();
    }

    private void capturarPapel(PeleaDelEvento pelea, int numero) {
        sesiones.capturarPapel(evento, pelea.combateId(), numero % 2 == 0 ? Ganador.AZUL : Ganador.ROJA, Metodo.RSC, 1,
                null);
    }

    private void jugarTodoEnPapel() {
        for (int k = 1; k <= PELEAS; k++) {
            var siguiente = flow.siguientePelea().orElseThrow();
            assertEquals(k, siguiente.numero());
            capturarPapel(siguiente, k);
        }
        assertTrue(delEvento.resueltas(evento), "todas las peleas tienen resultado");
    }

    // ------------------------------------------------------------------ las pantallas, registradas como en App

    /** El reporte como lo arma {@code App.java:210}; la prueba solo cambia a dónde se guarda. */
    private ReporteDelEvento reporteComoEnApp() {
        return new ReporteDelEvento(service, results::sheet, new ExportService(), flow::funcionId,
                (owner, nombre, datos) -> {
                    guardados.put(nombre.substring(nombre.lastIndexOf('.') + 1), datos);
                    return nombre;
                });
    }

    /** La pantalla Evento; {@code reporte} nulo usa el de la app. */
    private Screens<Node> evento(ReporteDelEvento reporte) {
        var screens = new Screens<Node>();
        FuncionScreen.register(screens, flow, () -> { }, reporte == null ? reporteComoEnApp() : reporte, torneo,
                id -> { });
        return screens;
    }

    private Screens<Node> resultadoDelEvento() {
        var screens = new Screens<Node>();
        ResultStepScreen.register(screens, results, new ExportService(),
                () -> peleas.findActive().map(p -> p.id()).orElse(null), flow, () -> flow.start(), () -> { },
                () -> { }, reporteComoEnApp());
        return screens;
    }

    /** Pulsa el botón {@code texto} de la pantalla registrada (Evento o Resultado). */
    private void iniciarDesde(Screens<Node> screens, String id, String texto) throws Exception {
        FxTest.onFx(() -> {
            var node = screens.show(id);
            var boton = botones(node).stream().filter(b -> texto.equals(b.getText())).findFirst()
                    .orElseThrow(() -> new AssertionError(id + " no ofrece «" + texto + "»: "
                            + botones(node).stream().map(Button::getText).toList()));
            boton.fire();
            soltar(node);
            return null;
        });
    }

    private String textoDelBoton(Screens<Node> screens, String id) throws Exception {
        return FxTest.onFx(() -> {
            var node = screens.show(ResultStepScreen.ID);
            return botones(node).stream().filter(b -> id.equals(b.getId())).map(Button::getText).findFirst()
                    .orElse("sin botón " + id);
        });
    }

    private static List<Button> botones(Node node) {
        var out = new ArrayList<Button>();
        if (node instanceof Button b) {
            out.add(b);
        } else if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(hijo -> out.addAll(botones(hijo)));
        }
        return out;
    }

    /** Evento se redibuja con un temporizador mientras vive: ponerla en una escena y quitarla lo detiene. */
    private static void soltar(Node node) {
        var raiz = new StackPane(node);
        new Scene(raiz);
        raiz.getChildren().clear();
    }

    private String barra() throws Exception {
        return FxTest.onFx(() -> {
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, id -> { });
            App.barra(bar, ResultStepScreen.ID, flow.funcionId(), service, delEvento);
            return bar.progressText();
        });
    }

    /** Ojo: esta consulta la arma la prueba con las peleas del torneo; {@code App.java:187} no las pasa. */
    private void assertInicio(int jugadas, String estado) {
        var fila = new InicioQuery(db, service, delEvento).eventos().get(0);
        assertEquals(jugadas + " de 7 peleas · 3 divisiones", fila.resumen(), "Inicio");
        assertEquals(estado, fila.estado(), "Inicio");
    }

    /** Los renglones de peleas del CSV del reporte, tal como los guarda su menú. */
    private List<String[]> csv(ReporteDelEvento reporte) throws Exception {
        var status = FxTest.onFx(() -> {
            var texto = new Label();
            var accion = reporte.accion(evento, texto);
            assertTrue(accion.listo(), "el reporte está listo: " + accion.motivo().getText());
            accion.boton().getContextMenu().getItems().stream().filter(i -> "CSV".equals(i.getText())).findFirst()
                    .orElseThrow().fire();
            return texto.getText();
        });
        assertTrue(guardados.containsKey("csv"), "se guardó el CSV: " + status);
        var lineas = new String(guardados.get("csv"), StandardCharsets.UTF_8).split("\r\n");
        var out = new ArrayList<String[]>();
        boolean tabla = false;
        for (var linea : lineas) {
            if (linea.startsWith("pelea,")) {
                tabla = true;
            } else if (tabla) {
                if (linea.isEmpty()) {
                    break;
                }
                out.add(linea.split(",", -1));
            }
        }
        return out;
    }

    private static long filas(LogQuery bitacora, String tipo) {
        return bitacora.find(new LogQuery.Filtro(null, null, tipo), 500).size();
    }

    // ------------------------------------------------------------------ los jueces de judge-sim

    /** Tres jueces nuevos entran con el código de cada lugar de {@code fightId} y la mesa los aprueba. */
    private List<SimJudge> unirJueces(String fightId, Set<String> codigos) throws InterruptedException {
        var nuevos = new ArrayList<SimJudge>();
        for (int seat = 1; seat <= JUECES; seat++) {
            var code = fights.invite(fightId, seat, "localhost", port).code();
            codigos.add(code);
            nuevos.add(SimJudge.withCode(code, seat, "Juez " + seat, plans(seat), stats, System::currentTimeMillis,
                    line -> { }));
        }
        judges.addAll(nuevos);
        await(() -> listos(nuevos, fightId), "aprobación de " + fightId);
        return nuevos;
    }

    private boolean listos(List<SimJudge> jueces, String fightId) {
        return jueces.stream().allMatch(j -> fightId.equals(j.fightId()) && j.phase() == SimJudge.Phase.APPROVED)
                && hub.connectedSeats(fightId).equals(List.of(1, 2, 3));
    }

    /** Los tres rounds: los jueces puntúan y la pelea queda lista para cerrar. */
    private void jugar(String fightId) throws InterruptedException {
        for (int n = 1; n <= ROUNDS; n++) {
            int round = n;
            rounds.openRound(fightId, n);
            await(() -> rounds.board(fightId, round).missing().isEmpty(), "tarjetas del round " + round);
            rounds.closeRound(fightId, n, null);
        }
        await(() -> results.canClose(fightId), "tarjetas finales de " + fightId);
    }

    private static Map<Integer, Script.Plan> plans(int seat) {
        var plans = new TreeMap<Integer, Script.Plan>();
        for (int n = 1; n <= ROUNDS; n++) {
            var card = CARDS[seat - 1][n - 1];
            plans.put(n, new Script.Plan(n, card[0], card[1], false));
        }
        return plans;
    }

    private long cuantos(SimJudge juez, Class<? extends Message> tipo) {
        return recibidos.getOrDefault(juez, List.of()).stream().filter(tipo::isInstance).count();
    }

    private <T extends Message> T ultimo(SimJudge juez, Class<T> tipo) {
        return recibidos.getOrDefault(juez, List.of()).stream().filter(tipo::isInstance).map(tipo::cast)
                .reduce((a, b) -> b).orElseThrow(() -> new AssertionError("el juez no recibió " + tipo.getSimpleName()));
    }

    private static Message decodificar(String texto) {
        try {
            return Messages.decode(texto);
        } catch (ProtocolException e) {
            throw new AssertionError("mensaje inválido: " + texto, e);
        }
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
                        enviados.add(decodificar(text));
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
                    recibidos.computeIfAbsent(judge, k -> new CopyOnWriteArrayList<>()).add(decodificar(text));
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
}
