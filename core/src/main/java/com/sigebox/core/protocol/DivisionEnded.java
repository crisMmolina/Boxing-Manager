package com.sigebox.core.protocol;

/**
 * DIVISION_ENDED (central → juez). <p>La pelea en vivo cambió de división: el teléfono entrega lo pendiente de su
 * bandeja, muestra «Terminó tu división» con el nombre de {@code division} y vuelve a Unirse. A diferencia de
 * {@code NEXT_FIGHT}, la central no copia los lugares: la pelea nueva pide códigos nuevos (spec 012, ADR 0008 §3).
 * Sin puntos, totales ni datos de otros jueces.
 */
public record DivisionEnded(int v, String id, String type, String fightId, String division) implements Message {

    public static final String TYPE = "DIVISION_ENDED";

    public DivisionEnded {
        Fields.base(v, id, type, TYPE);
        Fields.text(fightId, "fightId", 1, 64);
        Fields.text(division, "division", 1, 120);
    }

    /** Mensaje nuevo con {@code v = 1} e {@code id} aleatorio. */
    public DivisionEnded(String fightId, String division) {
        this(VERSION, Fields.newId(), TYPE, fightId, division);
    }
}
