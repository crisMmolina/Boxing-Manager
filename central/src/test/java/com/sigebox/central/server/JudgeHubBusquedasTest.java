package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHubTest.FakeConn;
import com.sigebox.central.server.JudgeHubTest.Phone;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.protocol.CodeInfo;
import com.sigebox.core.protocol.CodeLookup;
import com.sigebox.core.protocol.CodeUnknown;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-067: una inundación de {@code CODE_LOOKUP} con códigos inventados no hace que la central rechace un código
 * válido, y la fuerza bruta sigue acotada. Reloj falso: la inundación corre sin esperas reales.
 */
class JudgeHubBusquedasTest {

    private static final String F = "PELEA1";
    private static final int INTRUSOS = 10;
    /** Una búsqueda de algún intruso cada 20 ms: 5 por segundo en cada conexión, que la central cierra por abuso. */
    private static final long RAPIDA_MS = 20;
    /** Una búsqueda de algún intruso cada 100 ms: una por segundo en cada conexión, lo que la central admite. */
    private static final long PAUSADA_MS = 100;
    /** Lo más que espera su respuesta un juez con 10 conexiones por delante. */
    private static final long ESPERA_MAXIMA_MS = 3_000;

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private JudgeHub hub;
    private final AtomicLong now = new AtomicLong(10_000);
    /** La conexión abierta de cada intruso; cuando la central se la cierra abre otra y sigue. */
    private final FakeConn[] abiertas = new FakeConn[INTRUSOS];
    /** Todas las conexiones que abrieron los intrusos. */
    private final List<FakeConn> intrusas = new ArrayList<>();
    private String valido;
    private int intento;

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        new PeleaRepository(db).save(new Pelea(F, "Rojo", "Azul", 3, 3, EstadoPelea.CREADA, "2026-12-01"));
        tokens = new SeatTokens();
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        valido = tokens.issueInvitation(F, 1).code();
    }

    @AfterEach
    void tearDown() {
        hub.close();
        db.close();
    }

    private FakeConn open() {
        var c = new FakeConn();
        hub.onOpen(c);
        return c;
    }

    private void send(FakeConn c, Message m) {
        hub.onMessage(c.id(), Messages.encode(m));
    }

    /** El intruso de turno manda un {@code CODE_LOOKUP} con un código inventado y el reloj avanza {@code pasoMs}. */
    private void paso(long pasoMs) {
        int i = intento % INTRUSOS;
        if (abiertas[i] == null || abiertas[i].closedWith != null) {
            abiertas[i] = open();
            intrusas.add(abiertas[i]);
        }
        send(abiertas[i], new CodeLookup(SeatTokensIntentosTest.otroCodigo(valido, intento)));
        intento++;
        now.addAndGet(pasoMs);
    }

    /** Las 10 conexiones mandan códigos inventados sin parar durante {@code ms}. */
    private void inundar(long ms, long pasoMs) {
        long fin = now.get() + ms;
        while (now.get() < fin) {
            paso(pasoMs);
        }
    }

    /** La inundación sigue hasta que {@code c} recibe la respuesta a su búsqueda; devuelve cuánto esperó. */
    private long esperarRespuesta(FakeConn c, long pasoMs) {
        long desde = now.get();
        while (c.sent.size() < 2 && now.get() - desde < 2 * ESPERA_MAXIMA_MS) {
            paso(pasoMs);
        }
        return now.get() - desde;
    }

    private static long cuantos(FakeConn c, Class<? extends Message> tipo) {
        return c.sent.stream().filter(tipo::isInstance).count();
    }

    /**
     * 20 jueces, uno tras otro y en momentos distintos de la inundación, buscan el código válido una sola vez: la
     * primera respuesta de cada uno es {@code CODE_INFO}. El último se une con ese código.
     */
    private void veinteBusquedasLegitimas(long pasoMs) throws Exception {
        inundar(5_000, pasoMs);
        long peor = 0;
        for (int k = 1; k <= 20; k++) {
            var juez = open();
            send(juez, new CodeLookup(valido));
            long espera = esperarRespuesta(juez, pasoMs);
            assertEquals(2, juez.sent.size(), "búsqueda legítima " + k + " de 20: una sola respuesta");
            assertInstanceOf(CodeInfo.class, juez.sent.get(1), "búsqueda legítima " + k + " de 20");
            peor = Math.max(peor, espera);
            if (k < 20) {
                hub.onClose(juez.id()); // se va sin unirse: el código sigue libre para el siguiente
            } else {
                inundar(200, pasoMs); // el teléfono tarda en mandar el JOIN; la inundación sigue
                send(juez, new Phone("A-1").join(F, 1, valido, juez.nonce()));
                assertInstanceOf(JoinPending.class, juez.last());
            }
            inundar(370, pasoMs);
        }
        assertTrue(peor < ESPERA_MAXIMA_MS, "la que más esperó: " + peor + " ms");
        assertTrue(hub.connectedSeats(F).contains(1));
        assertTrue(intrusas.stream().noneMatch(c -> cuantos(c, CodeInfo.class) > 0), "ningún intruso acierta");
    }

    @Test
    void veinteBusquedasLegitimasRecibenCodeInfoAlPrimerIntentoBajoUnaInundacionRapida() throws Exception {
        veinteBusquedasLegitimas(RAPIDA_MS);
    }

    @Test
    void veinteBusquedasLegitimasRecibenCodeInfoAlPrimerIntentoBajoUnaInundacionPausada() throws Exception {
        veinteBusquedasLegitimas(PAUSADA_MS);
    }

    @Test
    void laFuerzaBrutaSigueAcotadaYCadaCodeUnknownCuentaParaCerrar() {
        for (long pasoMs : new long[] {RAPIDA_MS, PAUSADA_MS}) {
            long antes = hub.lookupsChecked();
            int desde = intento;
            inundar(30_000, pasoMs);

            assertTrue(intento - desde >= 300, "la inundación fue de verdad: " + (intento - desde));
            long comprobadas = hub.lookupsChecked() - antes;
            long tope = JudgeHub.GLOBAL_LOOKUPS_PER_SECOND * (30 + 1);
            assertTrue(comprobadas <= tope, comprobadas + " búsquedas comprobadas en 30 s; tope " + tope);
            assertTrue(comprobadas > 0);
        }
        assertTrue(intrusas.stream().noneMatch(c -> cuantos(c, CodeInfo.class) > 0), "ningún intruso acierta");
        for (var c : intrusas) {
            long fallos = cuantos(c, CodeUnknown.class);
            assertTrue(fallos <= JudgeHub.MAX_UNKNOWN_CODES, "una conexión recibió " + fallos + " CODE_UNKNOWN");
            if (fallos == JudgeHub.MAX_UNKNOWN_CODES) {
                assertEquals(Conn.POLICY, c.closedWith, "al llegar al máximo de fallos se cierra");
            }
        }
        assertTrue(intrusas.stream().anyMatch(c -> c.closedWith != null));
    }
}
