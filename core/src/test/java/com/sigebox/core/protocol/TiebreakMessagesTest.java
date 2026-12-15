package com.sigebox.core.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.List;
import org.junit.jupiter.api.Test;

/** CORE-009 (spec 010, ADR 0006): los mensajes de desempate y el campo opcional de STATE. */
class TiebreakMessagesTest {

    private static KeyPair keys() throws Exception {
        var gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        return gen.generateKeyPair();
    }

    @Test
    void losDosMensajesNuevosSonDelProtocolo() {
        assertEquals(TiebreakRequest.class, MessageType.fromWire("TIEBREAK_REQUEST").dtoClass());
        assertEquals(SubmitTiebreak.class, MessageType.fromWire("SUBMIT_TIEBREAK").dtoClass());
    }

    @Test
    void elPedidoDeDesempateIdaYVuelta() {
        var sent = new TiebreakRequest("F1", "La suma de los jueces quedó empatada.");
        var back = assertInstanceOf(TiebreakRequest.class, Messages.decode(Messages.encode(sent)));
        assertEquals("F1", back.fightId());
        assertEquals("La suma de los jueces quedó empatada.", back.reason());
    }

    @Test
    void laEleccionDelJuezIdaYVuelta() {
        var sent = new SubmitTiebreak("F1", 2, Esquina.AZUL, ProtocolSchemaTest.fixture(MessageType.SUBMIT_TIEBREAK)
                .get("sig").getAsString());
        var back = assertInstanceOf(SubmitTiebreak.class, Messages.decode(Messages.encode(sent)));
        assertEquals(Esquina.AZUL, back.winner());
        assertEquals(Integer.valueOf(2), back.seat());
    }

    @Test
    void unGanadorQueNoEsRojaNiAzulSeRechaza() {
        JsonObject json = ProtocolSchemaTest.fixture(MessageType.SUBMIT_TIEBREAK);
        json.addProperty("winner", "EMPATE");
        assertThrows(ProtocolException.class, () -> Messages.decode(json.toString()));
        json.remove("winner");
        assertThrows(ProtocolException.class, () -> Messages.decode(json.toString()), "sin ganador no se acepta");
    }

    @Test
    void unStateViejoSinElCampoSeSigueLeyendo() {
        JsonObject json = ProtocolSchemaTest.fixture(MessageType.STATE);
        json.remove("tiebreakPending");
        var state = assertInstanceOf(State.class, Messages.decode(json.toString()));
        assertNull(state.tiebreakPending());
    }

    @Test
    void elStatePuedeDecirQueFaltaElegirGanador() {
        var state = new State("F1", 1, "Ana", "Roja", "Azul", 3, EstadoPelea.TERMINADA, 3, null, List.of(), true,
                true);
        var back = assertInstanceOf(State.class, Messages.decode(Messages.encode(state)));
        assertEquals(Boolean.TRUE, back.tiebreakPending());
    }

    @Test
    void laFirmaDeLaEleccionNoSirveConOtraLlaveNiOtraEsquina() throws Exception {
        var juez = keys();
        var otro = keys();
        var text = DeviceProof.tiebreakText("F1", 2, Esquina.ROJA);
        var sig = DeviceProof.sign(juez.getPrivate(), text);
        assertTrue(DeviceProof.verify(DeviceProof.encodePublicKey(juez.getPublic()), text, sig));
        assertFalse(DeviceProof.verify(DeviceProof.encodePublicKey(otro.getPublic()), text, sig));
        assertFalse(DeviceProof.verify(DeviceProof.encodePublicKey(juez.getPublic()),
                DeviceProof.tiebreakText("F1", 2, Esquina.AZUL), sig), "cambiar la esquina invalida la firma");
    }

    @Test
    void elTextoFirmadoEsCanonico() {
        assertEquals("SIGEBOX-TIEBREAK-v1\nF1\n2\nROJA\n", DeviceProof.tiebreakText("F1", 2, Esquina.ROJA));
        assertThrows(IllegalArgumentException.class, () -> DeviceProof.tiebreakText("F1\nX", 2, Esquina.ROJA));
    }
}
