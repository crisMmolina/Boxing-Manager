package com.sigebox.juez.tiebreak;

import com.sigebox.core.model.Esquina;

/** Lo que muestra la pantalla de desempate: nunca puntos ni totales. */
public final class TiebreakUi {

    public enum Phase { LOADING, CHOOSING, SENDING, SENT, REJECTED, RESOLVED }

    public final Phase phase;
    public final Esquina selected;
    public final boolean sendEnabled;

    TiebreakUi(Phase phase, Esquina selected, boolean sendEnabled) {
        this.phase = phase;
        this.selected = selected;
        this.sendEnabled = sendEnabled;
    }

    /** No se sale sin elegir ni antes del {@code ACK} (como el round tardío); un rechazo no deja atrapado al juez. */
    public boolean canLeave() {
        return done();
    }

    /** La pantalla ya no hace falta: la central confirmó, rechazó o ya no pide desempate. */
    public boolean done() {
        return phase == Phase.SENT || phase == Phase.REJECTED || phase == Phase.RESOLVED;
    }
}
