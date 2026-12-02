package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHubTest.FakeConn;
import com.sigebox.central.server.JudgeHubTest.Phone;
import com.sigebox.central.service.FightService;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.protocol.CodeInfo;
import com.sigebox.core.protocol.CodeLookup;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.JoinRejected;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-066: un intruso en la red (con sus propias llaves) no puede inutilizar el lugar de un juez probando tokens o
 * códigos, y la fuerza bruta sigue acotada. Reloj falso: 30 s de ataque sin esperas reales.
 */
class JudgeHubIntrusosTest {

    private static final String F = "PELEA1";
    private static final String HOST = "192.168.0.2";
    private static final int INTRUSOS = 10;
    /** Un JOIN de algún intruso cada 20 ms de reloj: 50 por segundo entre los 10. */
    private static final long PASO_MS = 20;
    private static final String FALLO = "intentos con token o código equivocado";

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private JudgeHub hub;
    private FightService fights;
    private final AtomicLong now = new AtomicLong(10_000);
    private final List<Phone> intrusos = new ArrayList<>();
    /** Respuestas que recibieron los intrusos y que les abrirían el lugar. */
    private final List<Message> aceptados = new ArrayList<>();
    private int intento;

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new PeleaRepository(db).save(new Pelea(F, "Rojo", "Azul", 3, 3, EstadoPelea.CREADA, "2026-12-01"));
        tokens = new SeatTokens();
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 1));
        for (int i = 0; i < INTRUSOS; i++) {
            intrusos.add(new Phone("intruso-" + i));
        }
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

    /**
     * Los 10 intrusos atacan {@code seat} durante {@code ms}: cada JOIN en su conexión, firmado con su llave, con un
     * código de 6 dígitos inventado (distinto de {@code evitar}) o un token inventado.
     */
    private void atacar(int seat, long ms, String evitar) {
        long fin = now.get() + ms;
        while (now.get() < fin) {
            var intruso = intrusos.get(intento % INTRUSOS);
            String guess = intento % 3 == 2
                    ? "t".repeat(20) + String.format("%02d", intento % 100)
                    : SeatTokensIntentosTest.otroCodigo(evitar, intento);
            intento++;
            var c = open();
            send(c, intruso.join(F, seat, guess, c.nonce()));
            var reply = c.last();
            if (reply instanceof JoinPending || reply instanceof JoinApproved) {
                aceptados.add(reply);
            }
            now.addAndGet(PASO_MS);
        }
    }

    private long fallosAnotados(int seat) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT count(*) FROM event_log WHERE fight_id = ? AND detail = ?")) {
                ps.setString(1, F);
                ps.setString(2, "lugar " + seat + " · " + FALLO);
                try (var rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getLong(1);
                }
            }
        });
    }

    @Test
    void cincoJoinConTokensInventadosNoBorranLaInvitacion() throws Exception {
        var porToken = tokens.issueInvitation(F, 1);
        var porCodigo = tokens.issueInvitation(F, 2);
        for (int i = 0; i < SeatTokens.MAX_FAILURES; i++) {
            for (int seat : new int[] {1, 2}) {
                var c = open();
                send(c, intrusos.get(i).join(F, seat, SeatTokensIntentosTest.otroCodigo(porCodigo.code(), i),
                        c.nonce()));
                assertEquals(JoinRejected.Reason.TOKEN_INVALID,
                        assertInstanceOf(JoinRejected.class, c.last()).reason());
            }
        }

        var juez = open();
        send(juez, new Phone("A-1").join(F, 1, porToken.token(), juez.nonce()));
        assertInstanceOf(JoinPending.class, juez.last(), "el token del QR sigue sirviendo");

        var otro = open();
        send(otro, new CodeLookup(porCodigo.code()));
        assertInstanceOf(CodeInfo.class, otro.last(), "el código sigue sirviendo");
        send(otro, new Phone("A-2").join(F, 2, porCodigo.code(), otro.nonce()));
        assertInstanceOf(JoinPending.class, otro.last());
    }

    @Test
    void elJuezLegitimoEntraConSuTokenMientrasDiezIntrusosAtacanSuLugar() throws Exception {
        var inv = tokens.issueInvitation(F, 1);
        atacar(1, 15_000, inv.code());

        long primerIntento = now.get();
        var juez = open();
        send(juez, new Phone("A-1").join(F, 1, inv.token(), juez.nonce()));
        assertInstanceOf(JoinPending.class, juez.last());
        assertTrue(now.get() - primerIntento < 2_000);

        atacar(1, 15_000, inv.code());
        assertTrue(aceptados.isEmpty(), "ningún intruso entra: " + aceptados);
        assertTrue(hub.connectedSeats(F).contains(1));
    }

    @Test
    void elJuezLegitimoEntraConSuCodigoMientrasDiezIntrusosAtacanSuLugar() throws Exception {
        var inv = tokens.issueInvitation(F, 1);
        atacar(1, 15_000, inv.code());

        long primerIntento = now.get();
        var juez = open();
        send(juez, new CodeLookup(inv.code()));
        assertInstanceOf(CodeInfo.class, juez.last());
        atacar(1, 500, inv.code()); // el teléfono tarda en mandar el JOIN; el ataque sigue
        send(juez, new Phone("A-1").join(F, 1, inv.code(), juez.nonce()));
        assertInstanceOf(JoinPending.class, juez.last());
        assertTrue(now.get() - primerIntento < 2_000);

        atacar(1, 14_500, inv.code());
        assertTrue(aceptados.isEmpty(), "ningún intruso entra: " + aceptados);
    }

    @Test
    void elTelefonoNuevoEntraConElCodigoDeVueltaMientrasDiezIntrusosAtacan() throws Exception {
        var primero = fights.invite(F, 1, HOST, 8765).code();
        var c = open();
        send(c, new Phone("A-1").join(F, 1, primero, c.nonce()));
        assertTrue(hub.approve(F, 1));
        hub.onClose(c.id());
        var vuelta = fights.reinvite(F, 1, HOST, 8765);
        atacar(1, 15_000, vuelta.code());

        long primerIntento = now.get();
        var nuevo = open();
        send(nuevo, new CodeLookup(vuelta.code()));
        assertInstanceOf(CodeInfo.class, nuevo.last());
        atacar(1, 500, vuelta.code());
        send(nuevo, new Phone("A-1b").join(F, 1, vuelta.code(), nuevo.nonce()));
        assertInstanceOf(JoinPending.class, nuevo.last());
        assertTrue(now.get() - primerIntento < 2_000);
        assertTrue(hub.replacementFingerprint(F, 1).isPresent());
        assertTrue(aceptados.isEmpty(), "ningún intruso entra: " + aceptados);
    }

    @Test
    void laFuerzaBrutaSigueAcotada() throws Exception {
        var inv = tokens.issueInvitation(F, 1);
        long antes = tokens.codeChecks();
        atacar(1, 30_000, inv.code());

        assertTrue(aceptados.isEmpty(), "ningún token ni código inventado se acepta: " + aceptados);
        assertTrue(intento >= 1_000, "el ataque fue de verdad: " + intento);
        long comprobados = tokens.codeChecks() - antes;
        long tope = SeatTokens.MAX_FAILURES + 30_000 / JudgeHub.JOIN_CODE_REFILL_MS;
        assertTrue(comprobados <= tope, comprobados + " códigos comprobados en 30 s; tope " + tope);
        assertTrue(comprobados > 0);

        // El lugar sigue vivo para su juez.
        var juez = open();
        send(juez, new Phone("A-1").join(F, 1, inv.token(), juez.nonce()));
        assertInstanceOf(JoinPending.class, juez.last());
    }

    @Test
    void losFallosSeAnotanUnaVezPorMinuto() throws Exception {
        var uno = tokens.issueInvitation(F, 1);
        var dos = tokens.issueInvitation(F, 2);
        atacar(1, 30_000, uno.code());
        assertEquals(1, fallosAnotados(1));
        atacar(2, 1_000, dos.code());
        assertEquals(1, fallosAnotados(2), "cada lugar anota el suyo");
        atacar(1, 29_000, uno.code());
        assertEquals(1, fallosAnotados(1), "a lo más una vez por minuto");
        atacar(1, 1_000, uno.code());
        assertEquals(2, fallosAnotados(1));
        assertFalse(aceptados.stream().anyMatch(JoinPending.class::isInstance));
    }
}
