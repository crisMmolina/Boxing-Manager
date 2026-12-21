package com.sigebox.core.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** CORE-018 (ADR 0009): {@code redClub} y {@code blueClub} opcionales en JOIN_APPROVED, STATE y NEXT_FIGHT. */
class ClubOpcionalTest {

    private static final List<MessageType> TIPOS =
            List.of(MessageType.JOIN_APPROVED, MessageType.STATE, MessageType.NEXT_FIGHT);

    private static String club(Message msg, boolean rojo) {
        if (msg instanceof JoinApproved m) {
            return rojo ? m.redClub() : m.blueClub();
        }
        if (msg instanceof State m) {
            return rojo ? m.redClub() : m.blueClub();
        }
        NextFight m = assertInstanceOf(NextFight.class, msg);
        return rojo ? m.redClub() : m.blueClub();
    }

    private static JsonObject conClub(MessageType type) {
        JsonObject json = ProtocolSchemaTest.fixture(type);
        json.addProperty("redClub", "Tlalpan");
        json.addProperty("blueClub", "Gimnasio Ñandú");
        return json;
    }

    @Test
    void elClubEsOpcionalYSeOmiteSiFalta() {
        // Con club: decodifica y vuelve a codificar igual.
        for (MessageType type : TIPOS) {
            String json = conClub(type).toString();
            Message msg = Messages.decode(json);
            assertEquals("Tlalpan", club(msg, true), type.name());
            assertEquals("Gimnasio Ñandú", club(msg, false), type.name());
            assertEquals(msg, Messages.decode(Messages.encode(msg)), type.name());
        }
        // Sin club: se omite al codificar, con los constructores de siempre.
        List<Message> sinClub = List.of(
                new JoinApproved("f-1", 2, "María", "Roja", "Azul", 4),
                new State("f-1", 2, "María", "Roja", "Azul", 4, EstadoPelea.EN_CURSO, 1, EstadoRound.ABIERTO,
                        new ArrayList<>(), false),
                new NextFight("f-1", "f-2", 2, "Roja", "Azul", 4));
        for (Message msg : sinClub) {
            String json = Messages.encode(msg);
            assertFalse(json.contains("Club"), json);
            assertNull(club(msg, true));
            assertNull(club(msg, false));
        }
        // Solo uno de los dos clubes.
        NextFight uno = new NextFight("f-1", "f-2", null, "Roja", "Azul", 4, "Tlalpan", null);
        String json = Messages.encode(uno);
        assertTrue(json.contains("\"redClub\":\"Tlalpan\""), json);
        assertFalse(json.contains("blueClub"), json);
        assertEquals("Tlalpan", ((NextFight) Messages.decode(json)).redClub());
        assertTrue(ProtocolSchemaTest.valid(MessageType.NEXT_FIGHT, json), json);
        // Clubes de 1 y de 60 caracteres valen; los constructores nuevos los conservan.
        String sesenta = "C".repeat(60);
        JoinApproved j = new JoinApproved("f-1", 2, "María", "Roja", "Azul", 4, "C", sesenta);
        assertEquals(sesenta, ((JoinApproved) Messages.decode(Messages.encode(j))).blueClub());
        State s = new State("f-1", 2, "María", "Roja", "Azul", 4, EstadoPelea.EN_CURSO, 1, EstadoRound.ABIERTO,
                new ArrayList<>(), false, true, "Tlalpan", "Iztapalapa");
        assertEquals(s, Messages.decode(Messages.encode(s)));
        assertEquals("Iztapalapa", s.blueClub());
        assertEquals(Boolean.TRUE, s.tiebreakPending());
    }

    @Test
    void unClubVacioOConCaracteresDeControlSeRechaza() {
        for (String malo : new String[] {"", " ", "Tlal‮pan", "Tlal\npan", "C".repeat(61)}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new JoinApproved("f-1", 2, "María", "Roja", "Azul", 4, malo, null), "JOIN rojo");
            assertThrows(IllegalArgumentException.class,
                    () -> new JoinApproved("f-1", 2, "María", "Roja", "Azul", 4, null, malo), "JOIN azul");
            assertThrows(IllegalArgumentException.class,
                    () -> new NextFight("f-1", "f-2", 2, "Roja", "Azul", 4, malo, null), "NEXT rojo");
            assertThrows(IllegalArgumentException.class,
                    () -> new NextFight("f-1", "f-2", 2, "Roja", "Azul", 4, null, malo), "NEXT azul");
            assertThrows(IllegalArgumentException.class,
                    () -> new State("f-1", 2, "María", "Roja", "Azul", 4, EstadoPelea.EN_CURSO, 1,
                            EstadoRound.ABIERTO, new ArrayList<>(), false, false, malo, null), "STATE rojo");
            assertThrows(IllegalArgumentException.class,
                    () -> new State("f-1", 2, "María", "Roja", "Azul", 4, EstadoPelea.EN_CURSO, 1,
                            EstadoRound.ABIERTO, new ArrayList<>(), false, false, null, malo), "STATE azul");
            // Decodificado y por el Schema, igual.
            for (MessageType type : TIPOS) {
                for (String campo : new String[] {"redClub", "blueClub"}) {
                    JsonObject json = ProtocolSchemaTest.fixture(type);
                    json.addProperty(campo, malo);
                    String texto = json.toString();
                    assertThrows(ProtocolException.class, () -> Messages.decode(texto), type + " " + campo);
                    if (malo.isEmpty() || malo.length() > 60 || malo.indexOf('‮') >= 0
                            || malo.indexOf('\n') >= 0) {
                        assertFalse(ProtocolSchemaTest.valid(type, texto), type + " " + campo);
                    }
                }
            }
        }
    }

    @Test
    void unMensajeSinClubSigueDecodificandoIgual() {
        for (MessageType type : TIPOS) {
            JsonObject json = ProtocolSchemaTest.fixture(type);
            assertFalse(json.has("redClub") || json.has("blueClub"), "el ejemplo base no lleva club");
            String texto = json.toString();
            assertTrue(ProtocolSchemaTest.valid(type, texto), type.name());
            Message msg = Messages.decode(texto);
            assertNull(club(msg, true));
            assertNull(club(msg, false));
            assertEquals(msg, Messages.decode(Messages.encode(msg)));
            assertFalse(Messages.encode(msg).contains("Club"));
        }
    }

    @Test
    void losConstructoresDeSiempreSiguenCompilando() {
        // Si esto compila, los constructores que usan la central y el teléfono se conservan.
        JoinApproved j = new JoinApproved("f-1", 2, "María", "Roja", "Azul", 4);
        NextFight n = new NextFight("f-1", "f-2", null, "Roja", "Azul", 4);
        State s = new State("f-1", 2, "María", "Roja", "Azul", 4, EstadoPelea.EN_CURSO, 1, EstadoRound.ABIERTO,
                new ArrayList<>(), false);
        State t = new State("f-1", 2, "María", "Roja", "Azul", 4, EstadoPelea.EN_CURSO, 1, EstadoRound.ABIERTO,
                new ArrayList<>(), false, true);
        assertNull(j.redClub());
        assertNull(n.blueClub());
        assertNull(s.redClub());
        assertNull(t.blueClub());
        assertEquals(Boolean.TRUE, t.tiebreakPending());
    }

    @Test
    void losEjemplosConClubPasanSuSchema() {
        for (MessageType type : TIPOS) {
            String json = conClub(type).toString();
            assertTrue(ProtocolSchemaTest.valid(type, json), type + " " + json);
            // Los límites del Schema: 1 y 60 caracteres valen.
            JsonObject limite = ProtocolSchemaTest.fixture(type);
            limite.addProperty("redClub", "C");
            limite.addProperty("blueClub", "C".repeat(60));
            assertTrue(ProtocolSchemaTest.valid(type, limite.toString()), type.name());
            // Otro nombre de campo sigue prohibido (additionalProperties: false).
            JsonObject raro = conClub(type);
            raro.addProperty("club", "x");
            assertFalse(ProtocolSchemaTest.valid(type, raro.toString()), type.name());
        }
    }
}
