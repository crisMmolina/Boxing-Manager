package com.sigebox.juez.join;

import com.sigebox.juez.R;
import com.sigebox.juez.net.ConnectionState;

import java.util.List;
import java.util.Locale;

/** Texto principal de la pantalla de espera según el estado de la conexión. */
public final class WaitingText {
    private WaitingText() {}

    /**
     * v7 §5.9 (AND-048): la huella en 4 grupos de 4 caracteres hexadecimales en mayúsculas, a partir de
     * {@code DeviceProof.fingerprint} (SHA-256 en hex de la llave pública). Unidos son sus primeros 16 caracteres:
     * la misma cadena que la central muestra para aprobar (plan.md §Threat model: Spoofing).
     */
    public static List<String> grupos(String fingerprint) {
        String upper = fingerprint.toUpperCase(Locale.ROOT);
        if (upper.length() < 16) {
            throw new IllegalArgumentException("huella de menos de 16 caracteres");
        }
        return List.of(upper.substring(0, 4), upper.substring(4, 8), upper.substring(8, 12), upper.substring(12, 16));
    }

    public static int forState(ConnectionState state) {
        switch (state.status) {
            case CONNECTED:
                return R.string.status_connected;
            case DISCONNECTED:
                return R.string.status_disconnected;
            case REJECTED:
                return rejected(state);
            case CONNECTING:
            case WAITING_APPROVAL:
            default:
                return R.string.status_waiting_approval;
        }
    }

    private static int rejected(ConnectionState state) {
        if (state.rejectReason == null) {
            return R.string.join_rejected_generic;
        }
        switch (state.rejectReason) {
            case TOKEN_INVALID:
                return R.string.join_rejected_token_invalid;
            case TOKEN_USED:
                return R.string.join_rejected_token_used;
            case SEAT_TAKEN:
                return R.string.join_rejected_seat_taken;
            case BAD_SIGNATURE:
                return R.string.join_rejected_bad_signature;
            case REJECTED:
            default:
                return R.string.join_rejected_generic;
        }
    }
}
