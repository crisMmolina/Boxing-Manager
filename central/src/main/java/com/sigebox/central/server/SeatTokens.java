package com.sigebox.central.server;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Credenciales de un solo uso por lugar: el token del QR (22 caracteres) y el código manual de 6
 * dígitos que el juez escribe si no puede escanear (contrato AND-004). Cualquiera de los dos une al
 * lugar y los dos quedan usados. Cada conexión tiene un solo intento de {@code JOIN} (un nonce).
 *
 * <p>DSK-066: los intentos fallidos no descartan la invitación (un tercero con su propia llave la inutilizaría). El
 * token (128 bits) no se adivina y se compara siempre; el código (6 dígitos) solo se compara si quien llama da cupo
 * ({@code codeBudget}), y ese cupo por lugar y global lo lleva {@link JudgeHub}.
 *
 * <p>El código es también el código de lugar de {@code CODE_LOOKUP} (ADR 0004): es único entre los
 * lugares de las peleas abiertas y {@link #forget} libera los de una pelea al cerrarse.
 */
public final class SeatTokens {

    public enum Check { OK, INVALID, USED }

    /** Lo que muestra la central por lugar: el token va en el QR y el código se lee en voz alta. */
    public record Invitation(String token, String code) {}

    /** El lugar al que pertenece un código. */
    public record Seat(String fightId, int seat) {}

    /**
     * Comprobaciones de código seguidas por lugar antes de que {@link JudgeHub} haga esperar al siguiente (cubo de
     * fichas). Ya no descarta la invitación (DSK-066).
     */
    public static final int MAX_FAILURES = 5;

    public static final int CODE_LENGTH = 6;

    private record Key(String fightId, int seat) {}

    private static final class Entry {
        final String token;
        final String code;
        /** Código de vuelta (DSK-055): el único que abre un lugar ya registrado. */
        final boolean rejoin;
        boolean used;

        Entry(String token, String code, boolean rejoin) {
            this.token = token;
            this.code = code;
            this.rejoin = rejoin;
        }
    }

    private final SecureRandom random;
    private final Map<Key, Entry> tokens = new HashMap<>();
    /** Comparaciones de código hechas con cupo (DSK-066). */
    private long codeChecks;

    public SeatTokens() {
        this(new SecureRandom());
    }

    SeatTokens(SecureRandom random) {
        this.random = random;
    }

    /** Emite (o reemplaza) el token del lugar: 22 caracteres base64url, 128 bits aleatorios. */
    public synchronized String issue(String fightId, int seat) {
        return issueInvitation(fightId, seat).token();
    }

    /** Emite (o reemplaza) el token y el código del lugar; los anteriores dejan de servir. */
    public synchronized Invitation issueInvitation(String fightId, int seat) {
        return issue(fightId, seat, false);
    }

    private Invitation issue(String fightId, int seat, boolean rejoin) {
        var bytes = new byte[16];
        random.nextBytes(bytes);
        var token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var key = new Key(fightId, seat);
        String code;
        // También distinto del código anterior del mismo lugar, que deja de servir.
        do {
            code = String.format("%0" + CODE_LENGTH + "d", random.nextInt(1_000_000));
        } while (codeTaken(code));
        tokens.put(key, new Entry(token, code, rejoin));
        return new Invitation(token, code);
    }

    /** Emite un código de vuelta para un lugar ya registrado (DSK-055); el anterior deja de servir. */
    public synchronized Invitation issueRejoin(String fightId, int seat) {
        return issue(fightId, seat, true);
    }

    /** {@code true} si el lugar tiene un código de vuelta sin usar. */
    public synchronized boolean rejoinOpen(String fightId, int seat) {
        var entry = tokens.get(new Key(fightId, seat));
        return entry != null && entry.rejoin && !entry.used;
    }

    /** Usa el código de vuelta si {@code token} es su token o su código; el código siempre se compara. */
    public synchronized boolean consumeRejoin(String fightId, int seat, String token) {
        return consumeRejoin(fightId, seat, token, () -> true);
    }

    /**
     * Usa el código de vuelta si {@code token} es su token o, con cupo de {@code codeBudget}, su código. Un intento
     * equivocado no lo descarta: lo usa otro teléfono y un intruso no debe poder quitárselo al juez (DSK-066).
     */
    public synchronized boolean consumeRejoin(String fightId, int seat, String token, BooleanSupplier codeBudget) {
        var entry = tokens.get(new Key(fightId, seat));
        if (entry == null || !entry.rejoin || entry.used) {
            return false;
        }
        boolean matches = matches(entry, token, codeBudget);
        if (matches) {
            entry.used = true;
        }
        return matches;
    }

    /** Descarta el código de vuelta del lugar (el teléfono ya volvió); una invitación normal sigue igual. */
    public synchronized void forgetRejoin(String fightId, int seat) {
        var key = new Key(fightId, seat);
        var entry = tokens.get(key);
        if (entry != null && entry.rejoin) {
            tokens.remove(key);
        }
    }

    /** Consume el token si coincide; el código siempre se compara. */
    public synchronized Check consume(String fightId, int seat, String token) {
        return consume(fightId, seat, token, () -> true);
    }

    /**
     * Consume el token si coincide con el token del lugar o, con cupo de {@code codeBudget}, con su código. Un fallo
     * no descarta la invitación (DSK-066).
     */
    public synchronized Check consume(String fightId, int seat, String token, BooleanSupplier codeBudget) {
        var entry = tokens.get(new Key(fightId, seat));
        if (entry == null || !matches(entry, token, codeBudget)) {
            return Check.INVALID;
        }
        if (entry.used) {
            return Check.USED;
        }
        entry.used = true;
        return Check.OK;
    }

    /**
     * El token se compara siempre (no se adivina). El código solo si {@code given} tiene forma de código y hay cupo:
     * sin cupo no se compara ni cuenta, así la fuerza bruta queda en lo que el cupo deja.
     */
    private boolean matches(Entry entry, String given, BooleanSupplier codeBudget) {
        if (equal(entry.token, given)) {
            return true;
        }
        if (!looksLikeCode(given) || !codeBudget.getAsBoolean()) {
            return false;
        }
        codeChecks++;
        return equal(entry.code, given);
    }

    private static boolean looksLikeCode(String given) {
        if (given == null || given.length() != CODE_LENGTH) {
            return false;
        }
        for (int i = 0; i < given.length(); i++) {
            if (given.charAt(i) < '0' || given.charAt(i) > '9') {
                return false;
            }
        }
        return true;
    }

    /** El lugar libre de {@code code}; vacío si no existe o ya se usó. */
    public synchronized Optional<Seat> lookup(String code) {
        if (code == null) {
            return Optional.empty();
        }
        Seat found = null;
        // Se recorren todos y se compara en tiempo constante: el tiempo no dice si el código existe.
        for (var e : tokens.entrySet()) {
            if (equal(e.getValue().code, code) && !e.getValue().used) {
                found = new Seat(e.getKey().fightId(), e.getKey().seat());
            }
        }
        return Optional.ofNullable(found);
    }

    /** Descarta los tokens y códigos de la pelea (al cerrarse); sus códigos quedan libres. */
    public synchronized void forget(String fightId) {
        tokens.keySet().removeIf(k -> k.fightId().equals(fightId));
    }

    /** Descarta el token y el código de un solo lugar (al bajar los jueces); los demás lugares siguen igual. */
    public synchronized void forget(String fightId, int seat) {
        tokens.remove(new Key(fightId, seat));
    }

    /** Códigos comparados (no tokens) desde que se creó; para probar que la fuerza bruta está acotada. */
    long codeChecks() {
        return codeChecks;
    }

    private boolean codeTaken(String code) {
        return tokens.values().stream().anyMatch(e -> e.code.equals(code));
    }

    private static boolean equal(String expected, String given) {
        return given != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
    }
}
