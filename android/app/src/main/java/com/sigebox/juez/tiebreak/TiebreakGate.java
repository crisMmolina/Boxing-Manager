package com.sigebox.juez.tiebreak;

import androidx.lifecycle.Lifecycle;

/**
 * Cuándo abre la pantalla de puntuación la de desempate. A diferencia del tardío (AND-040), se abre aunque haya otra
 * pantalla encima: es otra actividad, así que queda arriba de todo. Una sola vez por pedido hasta volver al frente.
 */
public final class TiebreakGate {
    private TiebreakGate() {}

    public static boolean opens(Lifecycle.State state, boolean asked, boolean launched) {
        return asked && !launched && state.isAtLeast(Lifecycle.State.CREATED);
    }
}
