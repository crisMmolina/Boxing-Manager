package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** DSK-066: los fallos de terceros no descartan la invitación; el código solo se compara con cupo. */
class SeatTokensIntentosTest {

    private static final String F = "PELEA1";

    @Test
    void cincoTokensOCodigosInventadosNoDescartanLaInvitacion() {
        var t = new SeatTokens();
        var porToken = t.issueInvitation(F, 1);
        var porCodigo = t.issueInvitation(F, 2);
        for (int i = 0; i < 10 * SeatTokens.MAX_FAILURES; i++) {
            assertEquals(SeatTokens.Check.INVALID, t.consume(F, 1, "x".repeat(21) + i % 10));
            assertEquals(SeatTokens.Check.INVALID, t.consume(F, 2, otroCodigo(porCodigo.code(), i)));
        }
        assertEquals(SeatTokens.Check.OK, t.consume(F, 1, porToken.token()));
        assertEquals(new SeatTokens.Seat(F, 2), t.lookup(porCodigo.code()).orElseThrow());
        assertEquals(SeatTokens.Check.OK, t.consume(F, 2, porCodigo.code()));
    }

    @Test
    void sinCupoNoSeComparaElCodigoPeroElTokenSi() {
        var t = new SeatTokens();
        var inv = t.issueInvitation(F, 1);
        var pedidos = new AtomicInteger();
        long antes = t.codeChecks();

        assertEquals(SeatTokens.Check.INVALID, t.consume(F, 1, inv.code(), () -> {
            pedidos.incrementAndGet();
            return false;
        }), "sin cupo el código correcto no se comprueba");
        assertEquals(1, pedidos.get());
        assertEquals(antes, t.codeChecks(), "sin cupo no cuenta como comprobación");

        assertEquals(SeatTokens.Check.INVALID, t.consume(F, 1, "y".repeat(22), () -> {
            pedidos.incrementAndGet();
            return true;
        }));
        assertEquals(1, pedidos.get(), "lo que no tiene forma de código no gasta cupo");

        assertEquals(SeatTokens.Check.OK, t.consume(F, 1, inv.token(), () -> {
            pedidos.incrementAndGet();
            return false;
        }), "el token correcto entra aunque no haya cupo");
        assertEquals(1, pedidos.get());
    }

    @Test
    void elCodigoDeVueltaSobreviveALosFallosYSoloSeComparaConCupo() {
        var t = new SeatTokens();
        var inv = t.issueRejoin(F, 1);
        for (int i = 0; i < 10 * SeatTokens.MAX_FAILURES; i++) {
            assertFalse(t.consumeRejoin(F, 1, otroCodigo(inv.code(), i)));
        }
        assertTrue(t.rejoinOpen(F, 1));
        assertFalse(t.consumeRejoin(F, 1, inv.code(), () -> false));
        assertTrue(t.rejoinOpen(F, 1));
        assertTrue(t.consumeRejoin(F, 1, inv.code(), () -> true));

        var otra = t.issueRejoin(F, 1);
        assertTrue(t.consumeRejoin(F, 1, otra.token(), () -> false), "el token de vuelta entra sin cupo");
    }

    /** Un código de 6 dígitos distinto de {@code real}. */
    static String otroCodigo(String real, int i) {
        return String.format("%06d", (Integer.parseInt(real) + 1 + i) % 1_000_000);
    }
}
