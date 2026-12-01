package com.sigebox.central.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeServer;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.TarjetaRound;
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
 * QA-006: escenario de judge-sim {@code demo_data/escenarios/tardio_ultimo_round.json} contra la central real. El
 * juez 1 no califica el round 1 ni el último; la central los cierra sin él y él los manda tardíos (bug AND-040).
 */
class TardioUltimoRoundTest {

    static final Path SCRIPT = Path.of("..", "demo_data", "escenarios", "tardio_ultimo_round.json");

    @TempDir
    Path dir;

    private final HttpClient client = HttpClient.newHttpClient();
    private final List<SimJudge> judges = new ArrayList<>();
    private final ScheduledExecutorService driver = Executors.newSingleThreadScheduledExecutor();
    private volatile int port;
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
    void losTardiosDelRound1YDelUltimoLleganYLaPeleaSePuedeCerrar() throws Exception {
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
                    stats, System::currentTimeMillis, line -> { }));
        }
        driver.scheduleWithFixedDelay(this::drive, 0, 100, TimeUnit.MILLISECONDS);
        await(() -> judges.stream().allMatch(j -> j.phase() == SimJudge.Phase.APPROVED), 20_000, "aprobación");

        var roundService = RoundService.forHub(db, hub);
        var results = ResultService.forHub(db, hub);
        for (int n = 1; n <= rounds; n++) {
            int round = n;
            boolean late = script.plansFor(1).get(n).late();
            roundService.openRound(f, n);
            await(() -> roundService.board(f, round).missing().equals(late ? List.of(1) : List.of()), 10_000,
                    "tarjetas del round " + n);
            roundService.closeRound(f, n, late ? RoundService.CONFIRM_WORD : null);
        }

        var tarjetas = new TarjetaRoundRepository(db);
        await(() -> tarjetas.byPelea(f).size() == seats * rounds, 10_000, "las " + seats * rounds + " tarjetas");
        for (int n : List.of(1, rounds)) {
            TarjetaRound card = tarjetas.find(f, 1, n).orElseThrow();
            assertEquals(EstadoTarjeta.TARDIA, card.estado(), "round " + n + " del juez 1");
            var plan = script.plansFor(1).get(n);
            assertEquals(List.of(plan.red(), plan.blue()), List.of(card.rojo(), card.azul()), "round " + n);
        }
        await(() -> results.canClose(f), 10_000, "las tarjetas finales tras los tardíos");
        assertTrue(results.missingFinalCards(f).isEmpty());
        results.close(f);
        assertEquals(EstadoPelea.CERRADA, new com.sigebox.central.db.PeleaRepository(db).find(f).orElseThrow().estado());
    }

    private void drive() {
        try {
            for (var j : judges) {
                if (j.phase() == SimJudge.Phase.DISCONNECTED) {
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
