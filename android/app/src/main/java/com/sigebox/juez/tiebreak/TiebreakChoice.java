package com.sigebox.juez.tiebreak;

import com.sigebox.core.model.Esquina;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.SubmitTiebreak;

/** Arma {@code SUBMIT_TIEBREAK} firmado con la llave del teléfono, como la tarjeta final (no repudio). */
public final class TiebreakChoice {

    /** La llave del teléfono ({@code KeystoreSigner::sign}). */
    public interface Signer {
        String sign(String text);
    }

    private TiebreakChoice() {}

    public static SubmitTiebreak build(String fightId, int seat, Esquina winner, Signer signer) {
        String sig = signer.sign(DeviceProof.tiebreakText(fightId, seat, winner));
        return new SubmitTiebreak(fightId, seat, winner, sig);
    }
}
