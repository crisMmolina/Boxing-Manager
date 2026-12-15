package com.sigebox.core.protocol;

/**
 * TIEBREAK_REQUEST (central → juez).
 *
 * <p>La suma total de la pelea empató: cada juez debe elegir ganador, sin puntos (spec 010, ADR 0006). {@code reason}
 * es el texto que el teléfono muestra antes de pedir la elección.
 */
public record TiebreakRequest(
        int v,
        String id,
        String type,
        String fightId,
        String reason) implements Message {

    public static final String TYPE = "TIEBREAK_REQUEST";

    public TiebreakRequest {
        Fields.base(v, id, type, TYPE);
        Fields.text(fightId, "fightId", 1, 64);
        Fields.text(reason, "reason", 1, 200);
    }

    /** Mensaje nuevo con {@code v = 1} e {@code id} aleatorio. */
    public TiebreakRequest(String fightId, String reason) {
        this(VERSION, Fields.newId(), TYPE, fightId, reason);
    }
}
