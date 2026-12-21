package com.sigebox.core.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.List;
import org.junit.jupiter.api.Test;

/** DIVISION_ENDED (spec 012, ADR 0008 §3): la central avisa al teléfono que su división terminó. */
class DivisionEndedTest {

    private static MessageType tipo() {
        return MessageType.fromWire("DIVISION_ENDED");
    }

    private static JsonObject fixture() {
        return ProtocolSchemaTest.fixture(tipo());
    }

    @Test
    void elFixtureSeLeeYDaPeleaYDivision() {
        var msg = assertInstanceOf(DivisionEnded.class, Messages.decode(fixture().toString()));
        assertEquals("pelea-ref-001", msg.fightId());
        assertEquals("Femenil · Sub 15 · 50 kg", msg.division());
        assertEquals(msg, Messages.decode(Messages.encode(msg)));
    }

    @Test
    void elFixtureYLoConstruidoEnJavaPasanElSchema() {
        assertTrue(ProtocolSchemaTest.valid(tipo(), fixture().toString()));
        var msg = new DivisionEnded("f-1", "Varonil · Sub 17 · 60 kg");
        String json = Messages.encode(msg);
        assertTrue(ProtocolSchemaTest.valid(tipo(), json), json);
        assertEquals(msg, Messages.decode(json));
    }

    @Test
    void sinDivisionNoSeLeeNiPasaElSchema() {
        JsonObject json = fixture();
        json.remove("division");
        assertThrows(ProtocolException.class, () -> Messages.decode(json.toString()));
        assertFalse(ProtocolSchemaTest.valid(tipo(), json.toString()));
    }

    @Test
    void conDivisionVaciaOSoloEspaciosFalla() {
        for (String division : List.of("", " ", "   ")) {
            JsonObject json = fixture();
            json.addProperty("division", division);
            assertThrows(ProtocolException.class, () -> Messages.decode(json.toString()), "[" + division + "]");
        }
        JsonObject vacia = fixture();
        vacia.addProperty("division", "");
        assertFalse(ProtocolSchemaTest.valid(tipo(), vacia.toString()));
    }

    @Test
    void conDivisionConControlOTipoIncorrectoFalla() {
        for (String division : List.of("Fe\nmenil", "Fe\u202Emenil", "x".repeat(121))) {
            JsonObject json = fixture();
            json.addProperty("division", division);
            assertThrows(ProtocolException.class, () -> Messages.decode(json.toString()));
            assertFalse(ProtocolSchemaTest.valid(tipo(), json.toString()));
        }
        JsonObject numero = fixture();
        numero.addProperty("division", 50);
        assertThrows(ProtocolException.class, () -> Messages.decode(numero.toString()));
    }

    @Test
    void sinPeleaFalla() {
        JsonObject sin = fixture();
        sin.remove("fightId");
        assertThrows(ProtocolException.class, () -> Messages.decode(sin.toString()));
        JsonObject vacia = fixture();
        vacia.addProperty("fightId", " ");
        assertThrows(ProtocolException.class, () -> Messages.decode(vacia.toString()));
    }

    @Test
    void conVDistintaDeUnoFalla() {
        for (int v : new int[] {0, 2}) {
            JsonObject json = fixture();
            json.addProperty("v", v);
            assertThrows(ProtocolException.class, () -> Messages.decode(json.toString()), "v=" + v);
            assertFalse(ProtocolSchemaTest.valid(tipo(), json.toString()));
        }
    }

    @Test
    void conIdQueNoEsUuidOTypeDeOtroMensajeFalla() {
        JsonObject id = fixture();
        id.addProperty("id", "no-es-uuid");
        assertThrows(ProtocolException.class, () -> Messages.decode(id.toString()));
        assertThrows(IllegalArgumentException.class,
                () -> new DivisionEnded(1, "00000024-0000-4000-8000-000000000024", "EVENT_ENDED", "f-1", "Div"));
    }

    @Test
    void elMensajeNuevoLlevaV1TypeEIdAleatorio() {
        var a = new DivisionEnded("f-1", "Div A");
        var b = new DivisionEnded("f-1", "Div A");
        assertEquals(1, a.v());
        assertEquals("DIVISION_ENDED", a.type());
        assertTrue(!a.id().equals(b.id()), "el id debe ser aleatorio");
    }
}
