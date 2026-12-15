package com.sigebox.central.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeServer;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EleccionDesempate;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.Ganador;
import com.sigebox.judgesim.LatencyStats;
import com.sigebox.judgesim.Script;
import com.sigebox.judgesim.SimJudge;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * QA-011: escenario de judge-sim {@code demo_data/escenarios/desempate_empate.json} contra la central real (spec 010).
 * La suma total empata; la mesa pide desempate con el juez 1 desconectado, el 2 elige Roja y el 3 Azul, y el 1 elige
 * Roja al volver (su {@code STATE} trae {@code tiebreakPending}). Gana Roja por desempate y la pelea se cierra.
 */
class DesempateTest {

    static final Path SCRIPT = Path.of("..", "demo_data", "escenarios", "desempate_empate.json");

    @TempDir
    Path dir;

    private final HttpClient client = HttpClient.newHttpClient();
    private final List<SimJudge> judges = new ArrayList<>();
    private final ScheduledExecutorService driver = Executors.newSingleThreadScheduledExecutor();
    private volatile int port;
    /** El juez 1 no reconecta mientras esté fuera de línea. */
    private volatile boolean offline;
    private Database db;
    private JudgeHub hub;
    private JudgeServer server;

    @AfterEach
    void tearDown() {
        driver.shutdownNow();
        if (server != null) {
            server.close();
        }
        if (hub != null) {
            hub.close();
        }
        if (db != null) {
            db.close();
        }
    }

    @Test
    void peleaEmpatadaSeResuelvePorDesempateConUnJuezQueEligeAlVolver() throws Exception {
        var script = Script.load(SCRIPT);
        int rounds = script.pelea().rounds();
        int seats = script.pelea().jueces();
        db = Database.open(dir.resolve("sigebox.db"));
        var tokens = new SeatTokens();
        var holder = new JudgeHub[1];
        hub = new JudgeHub(db, tokens, new ServerEvents() {
            @Override
            public void onJoinRequested(JoinRequest r) {
                driver.execute(() -> holder[0].approve(r.fightId(), r.seat()));
            }
        });
        holder[0] = hub;
        server = JudgeServer.start(hub, 0);
        port = server.port();
        var f = new FightService(db, tokens).create(script.pelea().esquinaRoja(), script.pelea().esquinaAzul(),
                rounds, seats).id();
        var stats = new LatencyStats();
        for (int seat = 1; seat <= seats; seat++) {
            judges.add(new SimJudge(f, seat, hub.issueToken(f, seat), script.nameFor(seat), script.plansFor(seat),
                    stats, System::currentTimeMillis, line -> { }).desempate(script.desempateFor(seat)));
        }
        driver.scheduleWithFixedDelay(this::drive, 0, 100, TimeUnit.MILLISECONDS);
        await(() -> judges.stream().allMatch(j -> j.phase() == SimJudge.Phase.APPROVED), 20_000, "aprobación");

        var roundService = RoundService.forHub(db, hub);
        var results = ResultService.forHub(db, hub);
        for (int n = 1; n <= rounds; n++) {
            int round = n;
            roundService.openRound(f, n);
            await(() -> roundService.board(f, round).missing().isEmpty(), 10_000, "tarjetas del round " + n);
            roundService.closeRound(f, n, null);
        }
        await(() -> results.missingFinalCards(f).isEmpty(), 10_000, "las tarjetas finales");
        assertEquals(Ganador.EMPATE, results.compute(f).ganador());
        assertTrue(results.requiereDesempate(f), "la suma total empata");
        assertFalse(results.canClose(f), "sin desempate no se cierra");

        // El juez 1 se desconecta antes del pedido y no vuelve hasta que los otros eligen.
        offline = true;
        var juez1 = judges.get(0);
        juez1.drop();
        await(() -> juez1.phase() == SimJudge.Phase.DISCONNECTED, 5_000, "la desconexión del juez 1");
        await(() -> !hub.connectedSeats(f).contains(1), 5_000, "que la central cierre la sesión del juez 1");
        results.pedirDesempate(f);
        await(() -> results.desempate(f).elecciones().size() == 2, 10_000, "las elecciones de los jueces 2 y 3");
        var parcial = results.desempate(f);
        assertEquals(List.of(1, 1), List.of(parcial.votosRoja(), parcial.votosAzul()));
        assertFalse(parcial.listo(), "falta el juez 1");
        assertFalse(results.canClose(f));

        offline = false;
        await(() -> results.desempate(f).elecciones().size() == 3, 10_000, "la elección del juez 1 al volver");
        var veredicto = results.desempate(f);
        assertTrue(veredicto.requerido() && veredicto.listo());
        assertEquals(Ganador.ROJA, veredicto.ganador(), "gana Roja por desempate");
        assertEquals(List.of(2, 1, 0), List.of(veredicto.votosRoja(), veredicto.votosAzul(), veredicto.capturadas()));
        assertTrue(veredicto.elecciones().contains(new EleccionDesempate(1, Esquina.ROJA, false)), "juez 1 desde su teléfono");
        assertTrue(results.canClose(f));
        results.close(f);
        assertEquals(EstadoPelea.CERRADA, new PeleaRepository(db).find(f).orElseThrow().estado());
        await(() -> judges.stream().allMatch(j -> j.phase() == SimJudge.Phase.DONE), 10_000, "FIGHT_CLOSED en los jueces");
    }

    private void drive() {
        try {
            for (var j : judges) {
                if (j.phase() == SimJudge.Phase.DISCONNECTED && !(offline && j == judges.get(0))) {
                    connect(j);
                }
                j.tick();
            }
        } catch (RuntimeException e) {
            e.printStackTrace();
        }
    }

    private void connect(SimJudge judge) {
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

    private static void await(BooleanSupplier condition, long timeoutMs, String what) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                fail("tiempo agotado esperando " + what);
            }
            Thread.sleep(50);
        }
    }
}
