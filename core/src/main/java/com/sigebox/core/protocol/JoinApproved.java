package com.sigebox.core.protocol;

/**
 * JOIN_APPROVED (central → juez).
 *
 * <p>El organizador aprobó al juez.
 *
 * <p>{@code redClub} y {@code blueClub} son opcionales (CORE-018, ADR 0009): el club de cada esquina, 1 a 60
 * caracteres; ausentes se omiten del JSON.
 */
public record JoinApproved(
        int v,
        String id,
        String type,
        String fightId,
        Integer seat,
        String judgeName,
        String redCorner,
        String blueCorner,
        Integer rounds,
        String redClub,
        String blueClub) implements Message {

    public static final String TYPE = "JOIN_APPROVED";

    public JoinApproved {
        Fields.base(v, id, type, TYPE);
        Fields.text(fightId, "fightId", 1, 64);
        Fields.range(seat, "seat", 1, 5);
        Fields.text(judgeName, "judgeName", 1, 80);
        Fields.text(redCorner, "redCorner", 1, 80);
        Fields.text(blueCorner, "blueCorner", 1, 80);
        Fields.range(rounds, "rounds", 1, 12);
        if (redClub != null) {
            Fields.text(redClub, "redClub", 1, 60);
        }
        if (blueClub != null) {
            Fields.text(blueClub, "blueClub", 1, 60);
        }
    }

    /** Mensaje nuevo con {@code v = 1} e {@code id} aleatorio. */
    public JoinApproved(
            String fightId,
            Integer seat,
            String judgeName,
            String redCorner,
            String blueCorner,
            Integer rounds) {
        this(fightId, seat, judgeName, redCorner, blueCorner, rounds, null, null);
    }

    /** Mensaje nuevo con el club de cada esquina ({@code null} = sin club). */
    public JoinApproved(
            String fightId,
            Integer seat,
            String judgeName,
            String redCorner,
            String blueCorner,
            Integer rounds,
            String redClub,
            String blueClub) {
        this(VERSION, Fields.newId(), TYPE, fightId, seat, judgeName, redCorner, blueCorner, rounds,
                redClub, blueClub);
    }
}
