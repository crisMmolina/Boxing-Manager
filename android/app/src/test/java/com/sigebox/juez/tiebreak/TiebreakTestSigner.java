package com.sigebox.juez.tiebreak;

import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.juez.net.DeviceSigner;

import org.robolectric.util.ReflectionHelpers;

/** La llave en memoria de las pruebas de red (Robolectric no tiene AndroidKeyStore). */
final class TiebreakTestSigner implements TiebreakChoice.Signer {
    final DeviceSigner device;

    TiebreakTestSigner() {
        try {
            device = ReflectionHelpers.callConstructor(Class.forName("com.sigebox.juez.net.JudgeSessionTest$TestSigner")
                    .asSubclass(DeviceSigner.class));
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String sign(String text) {
        return device.sign(text);
    }

    boolean verifies(String text, String sig) {
        return DeviceProof.verify(device.publicKey(), text, sig);
    }
}
