package com.sigebox.juez.tiebreak;

import android.database.Cursor;

import androidx.sqlite.db.SupportSQLiteDatabase;

import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.SubmitTiebreak;

/**
 * La elección de desempate de una pelea, leída de la bandeja de salida (AND-042): sobrevive a un cierre forzado, a
 * diferencia de un campo en memoria. Cuenta el último envío de la pelea.
 */
public final class TiebreakStatus {

    public enum State {
        /** El juez aún no elige. */
        NOT_SENT,
        /** En la bandeja sin {@code ACK}: se reenvía sola y la pantalla espera. */
        SENDING,
        /** La central la confirmó. */
        SENT,
        /** La central la rechazó (p. ej. la pelea ya no pide desempate): reenviar no lo arreglaría. */
        REJECTED
    }

    public final State state;
    /** Id del envío pendiente, para reconocer su {@code ACK}; {@code null} si no hay. */
    public final String messageId;

    TiebreakStatus(State state, String messageId) {
        this.state = state;
        this.messageId = messageId;
    }

    /** Hace I/O: llamar fuera del hilo principal. */
    public static TiebreakStatus load(SupportSQLiteDatabase db, String fightId) {
        TiebreakStatus status = new TiebreakStatus(State.NOT_SENT, null);
        try (Cursor cursor = db.query("SELECT message_id, payload, acked, ack_ok FROM outbox"
                + " WHERE type = ? ORDER BY created_at, rowid", new Object[] {SubmitTiebreak.TYPE})) {
            while (cursor.moveToNext()) {
                Message message;
                try {
                    message = Messages.decode(cursor.getString(1));
                } catch (RuntimeException e) {
                    continue;
                }
                if (!fightId.equals(((SubmitTiebreak) message).fightId())) {
                    continue;
                }
                if (cursor.getInt(2) == 0) {
                    status = new TiebreakStatus(State.SENDING, cursor.getString(0));
                } else {
                    boolean ok = !cursor.isNull(3) && cursor.getInt(3) != 0;
                    status = new TiebreakStatus(ok ? State.SENT : State.REJECTED, null);
                }
            }
        }
        return status;
    }

    /** La pantalla de desempate hace falta: falta elegir o falta el {@code ACK} de la elección. */
    public boolean needsScreen() {
        return state == State.NOT_SENT || state == State.SENDING;
    }
}
