package com.sigebox.central.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeServer;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.core.protocol.DivisionEnded;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.judgesim.LatencyStats;
import com.sigebox.judgesim.Script;
import com.sigebox.judgesim.SimJudge;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-132: cambiar la pelea antes de su primer round con la central y tres jueces de verdad ({@link SimJudge}) por
 * WebSocket. En la misma división pasan solos a la pelea nueva y la califican entera; en otra, vuelven a Unirse.
 * Datos inventados.
 */
class CambiarPeleaIT {

    private static final String EVENTO = "ev-cambiar-it";
    private static final int ROUNDS = 2;
    private static final long TICK_MS = 100;
    private static final long ESPERA_MS = 60_000;

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Ezra Ficticio Cinco", "Club Norte", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 17", "60"));

    @TempDir
    Path dir;

    private final HttpClient client = HttpClient.newHttpClient();
    private final SeatTokens tokens = new SeatTokens();
    private final List<SimJudge> judges = new CopyOnWriteArrayList<>();
    private final Map<SimJudge, Long> reintento = new ConcurrentHashMap<>();
    private final Map<SimJudge, List<Message>> recibidos = new ConcurrentHashMap<>();
    private final ScheduledExecutorService driver = Executors.newSingleThreadScheduledExecutor();
    private volatile int port;

    private Database db;
    private JudgeHub hub;
    private JudgeServer server;
    private FightService fights;
    private ResultService results;
    private RoundService rounds;
    private TorneoService torneo;
    private CombateService combates;

    @BeforeEach
    void arrancar() throws Exception {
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

    @Test
    void losJuecesPasanSolosYCalificanLaPeleaNueva() throws Exception {
        var vieja = combates.pelearEnVivo(EVENTO, combate(4, 1));
        var jueces = unir(vieja.id());

        var nueva = combates.cambiarPelea(EVENTO, vieja.id(), combate(4, 2));

        await(() -> listos(jueces, nueva.id()), "los jueces pasan solos a la pelea nueva");
        jugar(nueva.id());
        for (var j : jueces) {
            assertEquals(1, cuantos(j, NextFight.class), "un solo aviso");
            assertEquals(1, cuantos(j, JoinPending.class), "se unió una sola vez, en la pelea que se dejó");
        }
        assertTrue(new TarjetaRoundRepository(db).byPelea(vieja.id()).isEmpty(), "ninguna tarjeta quedó en la que se dejó");
        // El combate que se dejó se pelea después, con los mismos jueces.
        var otra = combates.pelearEnVivo(EVENTO, combate(4, 1));
        await(() -> listos(jueces, otra.id()), "los mismos jueces siguen en el combate que se había dejado");
    }

    @Test
    void enOtraDivisionLosJuecesVuelvenAUnirse() throws Exception {
        var vieja = combates.pelearEnVivo(EVENTO, combate(4, 1));
        var jueces = unir(vieja.id());

        var nueva = combates.cambiarPelea(EVENTO, vieja.id(), combate(2, 1));

        await(() -> jueces.stream().allMatch(j -> j.phase() == SimJudge.Phase.DONE), "el aviso llega a sus teléfonos");
        for (var j : jueces) {
            assertEquals(1, cuantos(j, DivisionEnded.class));
            assertEquals(0, cuantos(j, NextFight.class));
        }
        judges.clear();
        unir(nueva.id()); // con los códigos de la pelea nueva
        jugar(nueva.id());
    }

    /** El combate {@code posicion} de la primera ronda de la división con {@code inscritos} inscritos. */
    private long combate(int inscritos, int posicion) {
        var division = torneo.divisiones(EVENTO).stream().filter(d -> d.inscritos() == inscritos).findFirst()
                .orElseThrow();
        return combates.llave(EVENTO, division.id()).combates().stream()
                .filter(v -> v.combate().id().equals(new Avance.IdCombate(1, posicion))).findFirst().orElseThrow().id();
    }

    /** Tres jueces nuevos entran con el código de cada lugar de {@code pelea} y la mesa los aprueba. */
    private List<SimJudge> unir(String pelea) throws InterruptedException {
        var nuevos = new ArrayList<SimJudge>();
        for (int n = 1; n <= 3; n++) {
            var plans = new TreeMap<Integer, Script.Plan>();
            for (int r = 1; r <= ROUNDS; r++) {
                plans.put(r, new Script.Plan(r, 10, 9, false));
            }
            nuevos.add(SimJudge.withCode(fights.invite(pelea, n, "localhost", port).code(), n, "Juez " + n, plans,
                    new LatencyStats(), System::currentTimeMillis, line -> { }));
        }
        judges.addAll(nuevos);
        await(() -> listos(nuevos, pelea), "los jueces aprobados en " + pelea);
        return nuevos;
    }

    private boolean listos(List<SimJudge> jueces, String pelea) {
        return jueces.stream().allMatch(j -> pelea.equals(j.fightId()) && j.phase() == SimJudge.Phase.APPROVED)
                && hub.connectedSeats(pelea).equals(List.of(1, 2, 3));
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
}
