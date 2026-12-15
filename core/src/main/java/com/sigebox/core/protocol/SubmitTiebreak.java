package com.sigebox.core.protocol;

import com.sigebox.core.model.Esquina;

/**
 * SUBMIT_TIEBREAK (juez → central).
 *
 * <p>La elección de ganador de un juez en el desempate (spec 010, ADR 0006): solo ROJA o AZUL, sin puntos.
 * {@code sig} firma {@link DeviceProof#tiebreakText}, así el juez no puede negar su elección.
 */
public record SubmitTiebreak(
        int v,
        String id,
        String type,
        String fightId,
        Integer seat,
        Esquina winner,
        String sig) implements Message {

    public static final String TYPE = "SUBMIT_TIEBREAK";

    public SubmitTiebreak {
        Fields.base(v, id, type, TYPE);
        Fields.text(fightId, "fightId", 1, 64);
        Fields.range(seat, "seat", 1, 5);
        Fields.require(winner, "winner");
        Fields.text(sig, "sig", 40, 200);
        Fields.match(sig, "sig", Fields.BASE64);
    }

    /** Mensaje nuevo con {@code v = 1} e {@code id} aleatorio. */
    public SubmitTiebreak(String fightId, Integer seat, Esquina winner, String sig) {
        this(VERSION, Fields.newId(), TYPE, fightId, seat, winner, sig);
    }
}
