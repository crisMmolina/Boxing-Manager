package com.sigebox.juez.ui;

import android.content.Context;
import android.content.SharedPreferences;

import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.State;

/**
 * Nombres de los boxeadores (DESIGN.md v3 §5.2), su club (AND-054, ADR 0009; opcional) y número de rounds de la pelea.
 * Solo es una caché de pantalla: llegan en {@code JOIN_APPROVED}, {@code STATE} o {@code NEXT_FIGHT}, a veces antes de
 * que abra la pantalla de puntuación.
 */
public final class CornerNames {
    private static final String PREFS = "sigebox_corner_names";

    private final SharedPreferences prefs;

    public CornerNames(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** @return {@code true} si el mensaje traía nombres (y, si los hay, clubes) */
    public boolean remember(Message message) {
        if (message instanceof JoinApproved approved) {
            save(approved.fightId(), approved.redCorner(), approved.blueCorner(), approved.rounds(),
                    approved.redClub(), approved.blueClub());
            return true;
        }
        if (message instanceof State state) {
            save(state.fightId(), state.redCorner(), state.blueCorner(), state.rounds(), state.redClub(),
                    state.blueClub());
            return true;
        }
        if (message instanceof NextFight next) {
            // Las esquinas son de la pelea nueva: así salen ya en la puntuación, antes de su primer STATE.
            save(next.nextFightId(), next.redCorner(), next.blueCorner(), next.rounds(), next.redClub(),
                    next.blueClub());
            return true;
        }
        return false;
    }

    public String red(String fightId) {
        return prefs.getString(fightId + ".red", null);
    }

    public String blue(String fightId) {
        return prefs.getString(fightId + ".blue", null);
    }

    /** Club de la esquina roja (CORE-018, ADR 0009), o {@code null} si la central no lo mandó. */
    public String redClub(String fightId) {
        return prefs.getString(fightId + ".redClub", null);
    }

    /** Club de la esquina azul, o {@code null} si la central no lo mandó. */
    public String blueClub(String fightId) {
        return prefs.getString(fightId + ".blueClub", null);
    }

    /** Rounds de la pelea, o {@code null} si no han llegado (para "Round 4 de 10" y la barra de progreso). */
    public Integer rounds(String fightId) {
        int rounds = prefs.getInt(fightId + ".rounds", 0);
        return rounds > 0 ? rounds : null;
    }

    /** Un club {@code null} (central sin club, mensajes viejos) borra el guardado: nunca queda uno de antes. */
    private void save(String fightId, String red, String blue, Integer rounds, String redClub, String blueClub) {
        prefs.edit().putString(fightId + ".red", red).putString(fightId + ".blue", blue)
                .putInt(fightId + ".rounds", rounds == null ? 0 : rounds)
                .putString(fightId + ".redClub", redClub).putString(fightId + ".blueClub", blueClub).apply();
    }
}
