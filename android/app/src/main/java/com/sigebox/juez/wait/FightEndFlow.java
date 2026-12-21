package com.sigebox.juez.wait;

import com.sigebox.core.protocol.DivisionEnded;
import com.sigebox.core.protocol.EventEnded;
import com.sigebox.core.protocol.FightClosed;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.join.JoinRequest;
import com.sigebox.juez.net.ConnectionState;
import com.sigebox.juez.net.JudgeListener;

import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Spec 004: {@code FIGHT_CLOSED} de la pelea del juez lleva a "Espera la siguiente pelea"; {@code EVENT_ENDED} borra
 * la sesión del lugar y lleva a "El evento terminó"; {@code DIVISION_ENDED} hace lo mismo y lleva a "Terminó tu
 * división" (spec 012). Con envíos sin {@code ACK} en la bandeja, el cambio espera a que
 * se vacíe (principio 1): sin plazo, porque borrar la sesión antes dejaría esos envíos sin entregar.
 */
public final class FightEndFlow implements JudgeListener {

    /** Las pantallas a las que lleva el cierre. */
    public interface Screens {
        void waitNextFight();

        void eventEnded(String judgeName);

        /** La división terminó (spec 012); {@code host} ya viene como se escribe en Unirse (con puerto si no es 8765). */
        default void divisionEnded(String judgeName, String host, String division) {}
    }

    private final Supplier<SessionEntity> session;
    private final Runnable clearSession;
    private final IntSupplier pending;
    private final Runnable stopConnection;
    private final Screens screens;

    // Solo en el hilo de la conexión.
    private String closedFight;
    private boolean eventEnded;
    /** Nombre de la división que terminó, a la espera de los {@code ACK} pendientes. */
    private String divisionEnded;

    public FightEndFlow(Supplier<SessionEntity> session, Runnable clearSession, IntSupplier pending,
            Runnable stopConnection, Screens screens) {
        this.session = session;
        this.clearSession = clearSession;
        this.pending = pending;
        this.stopConnection = stopConnection;
        this.screens = screens;
    }

    @Override
    public void onMessage(Message message) {
        if (message instanceof FightClosed closed) {
            SessionEntity current = session.get();
            if (current != null && current.approved && closed.fightId().equals(current.fightId)) {
                closedFight = closed.fightId();
                advance();
            }
        } else if (message instanceof EventEnded) {
            // Sin comparar la pelea: un teléfono sin lugar en la última conserva una anterior en la sesión.
            if (session.get() != null) {
                eventEnded = true;
                advance();
            }
        } else if (message instanceof DivisionEnded ended) {
            // Igual que EVENT_ENDED: sin comparar la pelea, un teléfono sin lugar en la última conserva una anterior.
            if (session.get() != null) {
                divisionEnded = ended.division();
                advance();
            }
        } else if (message instanceof NextFight) {
            closedFight = null; // la central ya abrió la siguiente: manda el aviso global de NEXT_FIGHT
        }
    }

    @Override
    public void onState(ConnectionState state) {
        if ((closedFight != null || eventEnded || divisionEnded != null) && state.pendingAcks == 0) {
            advance();
        }
    }

    private void advance() {
        if (pending.getAsInt() > 0) {
            return;
        }
        SessionEntity current = session.get();
        boolean ended = eventEnded;
        String closed = closedFight;
        String division = divisionEnded;
        eventEnded = false;
        divisionEnded = null;
        closedFight = null;
        if (current == null) {
            return;
        }
        if (ended) {
            clearSession.run();
            stopConnection.run();
            screens.eventEnded(current.judgeName);
        } else if (division != null) {
            // La central no copia los lugares a la nueva división (ADR 0008 §3): el lugar de esta ya no sirve.
            clearSession.run();
            stopConnection.run();
            screens.divisionEnded(current.judgeName, hostAsTyped(current), division);
        } else if (closed.equals(current.fightId)) {
            screens.waitNextFight();
        }
    }

    /** La IP como se escribe en Unirse: con puerto solo si no es el de siempre. */
    private static String hostAsTyped(SessionEntity session) {
        return session.port == JoinRequest.DEFAULT_PORT || session.port == 0
                ? session.host : session.host + ":" + session.port;
    }
}
