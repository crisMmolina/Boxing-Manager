package com.sigebox.core.model;

/**
 * Elección de ganador de un juez en el desempate (CORE-010, ADR 0006): sin puntos, solo una esquina.
 *
 * @param capturada {@code true} si la capturó el supervisor en la central porque el juez no pudo contestar
 */
public record EleccionDesempate(int juez, Esquina esquina, boolean capturada) {

    public EleccionDesempate {
        if (juez < 1 || esquina == null) {
            throw new IllegalArgumentException("elección de desempate sin juez o sin esquina");
        }
    }
}
