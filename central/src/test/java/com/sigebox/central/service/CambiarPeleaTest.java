package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.EventLog;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.Conn;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.protocol.Challenge;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.DivisionEnded;
import com.sigebox.core.protocol.EventEnded;
import com.sigebox.core.protocol.FightClosed;
import com.sigebox.core.protocol.Hello;
import com.sigebox.core.protocol.Join;
import com.sigebox.core.protocol.JoinRejected;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.State;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-132 (spec 014 §C): cambiar la pelea en vivo antes de su primer round, con el hub de verdad. El combate que se deja
 * vuelve a «por pelear» y sus jueces siguen a la pelea nueva. Datos inventados.
 */
class CambiarPeleaTest {

    private static final String EVENTO = "ev-cambiar";

    /** División A (Femenil, 4 inscritas: dos combates y la final) y división B (Varonil, 2: un combate). */
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Ezra Ficticio Cinco", "Club Norte", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 17", "60"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private FightService fights;
    private CombateService combates;
    private RoundService rounds;
    private JudgeHub hub;
    private long divisionA;
    private long divisionB;

    /** Un teléfono: su llave, su lugar y lo que le llega por la conexión abierta. */
    private final class Telefono implements Conn {
        private final KeyPair llaves;
        private final String nombre;
        private final int lugar;
        private String id;
        private List<Message> recibidos = new ArrayList<>();
        private boolean cerrada;

        Telefono(int lugar) throws Exception {
            var gen = KeyPairGenerator.getInstance("EC");
            gen.initialize(new ECGenParameterSpec("secp256r1"));
            llaves = gen.generateKeyPair();
            nombre = "Tel-" + lugar;
            this.lugar = lugar;
        }

        private String abrir() {
            id = nombre + "-" + System.nanoTime();
            recibidos = new ArrayList<>();
            cerrada = false;
            hub.onOpen(this);
            return ((Challenge) recibidos.get(0)).nonce();
        }

        Telefono unirse(String pelea, String codigo) {
            var nonce = abrir();
            var firma = DeviceProof.sign(llaves.getPrivate(), DeviceProof.joinText(pelea, lugar, codigo, nombre, nonce));
            hub.onMessage(id, Messages.encode(new Join(pelea, lugar, codigo, "Juez " + lugar, nombre,
                    DeviceProof.encodePublicKey(llaves.getPublic()), nonce, firma)));
            return this;
        }

        Telefono saludar(String pelea) {
            var nonce = abrir();
            var firma = DeviceProof.sign(llaves.getPrivate(), DeviceProof.helloText(pelea, lugar, nombre, nonce));
            hub.onMessage(id, Messages.encode(new Hello(pelea, lugar, nombre, nonce, firma)));
            return this;
        }

        void apagar() {
            hub.onClose(id);
        }

        <T extends Message> List<T> de(Class<T> tipo) {
            return recibidos.stream().filter(tipo::isInstance).map(tipo::cast).toList();
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public void send(String text) {
            recibidos.add(Messages.decode(text));
        }

        @Override
        public void close(int code, String reason) {
            cerrada = true;
        }
    }

    @BeforeEach
    void abrir() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        torneo = new TorneoService(db, () -> 7L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        for (var d : torneo.divisiones(EVENTO)) {
            torneo.sortear(EVENTO, d.id());
            if (d.inscritos() == 4) {
                divisionA = d.id();
            } else {
                divisionB = d.id();
            }
        }
        var tokens = new SeatTokens();
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 20));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), () -> 100_000L);
        fights.puerta(hub);
        combates = new CombateService(db, torneo, fights, new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        }));
        combates.alSiguiente(hub::nextFight);
        combates.alTerminarDivision(hub::divisionTerminada);
        rounds = new RoundService(db, new RoundService.Broadcaster() {
            @Override
            public void roundOpened(String fightId, int round) {
                hub.roundOpened(fightId, round);
            }

            @Override
            public void roundClosed(String fightId, int round, boolean forced) {
                hub.roundClosed(fightId, round, forced);
            }
        }, () -> 5_000L);
    }

    @AfterEach
    void cerrar() {
        hub.close();
        db.close();
    }

    private long combate(long division, int ronda, int posicion) {
        return combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().id().equals(new Avance.IdCombate(ronda, posicion)))
                .findFirst().orElseThrow().id();
    }

    private String peleaDe(long combate) {
        return new CombateRepository(db).find(combate).orElseThrow().peleaId();
    }

    private EstadoPelea estado(String pelea) {
        return new PeleaRepository(db).find(pelea).orElseThrow().estado();
    }

    private String codigo(String pelea, int lugar) {
        return fights.invite(pelea, lugar, "192.168.0.2", 8765).code();
    }

    private Telefono aprobado(String pelea, int lugar) throws Exception {
        var t = new Telefono(lugar).unirse(pelea, codigo(pelea, lugar));
        assertTrue(hub.approve(pelea, lugar));
        return t;
    }

    private List<String> bitacora(String tipo) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement(
                    "SELECT detail FROM funcion_log WHERE funcion_id = ? AND type = ? ORDER BY id")) {
                ps.setString(1, EVENTO);
                ps.setString(2, tipo);
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<String>();
                    while (rs.next()) {
                        out.add(rs.getString(1));
                    }
                    return out;
                }
            }
        });
    }

    @Test
    void cambiarAntesDelPrimerRoundDejaElCombatePorPelear() {
        long primero = combate(divisionA, 1, 1);
        long segundo = combate(divisionA, 1, 2);
        var vieja = combates.pelearEnVivo(EVENTO, primero);

        var nueva = combates.cambiarPelea(EVENTO, vieja.id(), segundo);

        assertNull(peleaDe(primero), "el combate que se deja vuelve a estar por pelear");
        assertEquals(nueva.id(), peleaDe(segundo));
        assertEquals(nueva.id(), fights.active().orElseThrow().id(), "la única pelea sin cerrar es la nueva");
        assertEquals(EstadoPelea.CERRADA, estado(vieja.id()), "se conserva, cerrada y sin resultado");
        var cambio = bitacora("PELEA_CAMBIADA");
        assertEquals(1, cambio.size());
        assertTrue(cambio.get(0).contains("combate " + primero) && cambio.get(0).contains(nueva.id()), cambio.get(0));
        assertTrue(new EventLog(db).byPelea(vieja.id()).stream().anyMatch(e -> e.tipo().equals("PELEA_CAMBIADA")));
        // Y se puede volver a la primera: no quedó gastada.
        var otra = combates.cambiarPelea(EVENTO, nueva.id(), primero);
        assertEquals(otra.id(), peleaDe(primero));
        assertNull(peleaDe(segundo));
    }

    @Test
    void conUnRoundAbiertoNoSeCambia() {
        long primero = combate(divisionA, 1, 1);
        var vieja = combates.pelearEnVivo(EVENTO, primero);
        rounds.openRound(vieja.id(), 1);

        assertThrows(IllegalStateException.class,
                () -> combates.cambiarPelea(EVENTO, vieja.id(), combate(divisionA, 1, 2)));

        assertEquals(vieja.id(), peleaDe(primero));
        assertEquals(EstadoPelea.EN_CURSO, estado(vieja.id()));
        assertNull(peleaDe(combate(divisionA, 1, 2)));
        assertEquals(List.of(), bitacora("PELEA_CAMBIADA"));
    }

    @Test
    void unaPeleaCambiadaYaNoAbreRounds() {
        var vieja = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        combates.cambiarPelea(EVENTO, vieja.id(), combate(divisionA, 1, 2));

        assertThrows(IllegalStateException.class, () -> rounds.openRound(vieja.id(), 1));

        assertEquals(EstadoPelea.CERRADA, estado(vieja.id()));
    }

    @Test
    void losJuecesSiguenALaPeleaNueva() throws Exception {
        // La primera pelea del evento: no hay otra anterior de la que copiar los lugares.
        var vieja = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        var uno = aprobado(vieja.id(), 1);
        var dos = aprobado(vieja.id(), 2);

        var nueva = combates.cambiarPelea(EVENTO, vieja.id(), combate(divisionA, 1, 2));

        for (var t : List.of(uno, dos)) {
            var aviso = t.de(NextFight.class);
            assertEquals(1, aviso.size());
            assertEquals(vieja.id(), aviso.get(0).fightId());
            assertEquals(nueva.id(), aviso.get(0).nextFightId());
            assertEquals(t.lugar, aviso.get(0).seat());
            assertEquals(List.of(), t.de(FightClosed.class), "no terminó ninguna pelea");
            assertEquals(List.of(), t.de(EventEnded.class), "ni el evento");
            t.apagar();
            assertEquals(nueva.id(), t.saludar(nueva.id()).de(State.class).get(0).fightId(), "sin aprobarlo otra vez");
        }
        rounds.openRound(nueva.id(), 1);
        assertEquals(List.of(1, 2), hub.connectedSeats(nueva.id()));
    }

    @Test
    void aOtraDivisionLosJuecesVuelvenAUnirse() throws Exception {
        var vieja = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        var uno = aprobado(vieja.id(), 1);

        var nueva = combates.cambiarPelea(EVENTO, vieja.id(), combate(divisionB, 1, 1));

        assertEquals(1, uno.de(DivisionEnded.class).size());
        assertEquals(List.of(), uno.de(NextFight.class));
        assertEquals(List.of(), new LugarJuezRepository(db).byPelea(nueva.id()), "la pelea nueva pide códigos nuevos");
    }

    @Test
    void siFallaElCambioNoCambiaNada() throws Exception {
        long primero = combate(divisionA, 1, 1);
        long segundo = combate(divisionA, 1, 2);
        var vieja = combates.pelearEnVivo(EVENTO, primero);
        var uno = aprobado(vieja.id(), 1);
        int antes = uno.recibidos.size();
        db.inTransaction(c -> { // un nombre que la pelea nueva no acepta: falla al crearla, ya con la vieja descartada
            try (var st = c.createStatement()) {
                st.executeUpdate("UPDATE peleador SET nombre = '" + "X".repeat(FightService.MAX_NAME + 1)
                        + "' WHERE nombre NOT IN ('" + vieja.esquinaRoja() + "','" + vieja.esquinaAzul() + "')");
            }
            return null;
        });

        assertThrows(RuntimeException.class, () -> combates.cambiarPelea(EVENTO, vieja.id(), segundo));

        assertEquals(vieja.id(), peleaDe(primero));
        assertNull(peleaDe(segundo));
        assertEquals(vieja.id(), fights.active().orElseThrow().id());
        assertEquals(EstadoPelea.CREADA, estado(vieja.id()));
        assertEquals(List.of(), bitacora("PELEA_CAMBIADA"));
        assertEquals(antes, uno.recibidos.size(), "a los teléfonos no se les avisó nada");
        assertFalse(uno.cerrada);
    }

    @Test
    void elTelefonoSinConexionPasaALaPeleaNueva() throws Exception {
        var vieja = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        var uno = aprobado(vieja.id(), 1);
        uno.apagar();
        var nueva = combates.cambiarPelea(EVENTO, vieja.id(), combate(divisionA, 1, 2));

        uno.saludar(vieja.id()); // no se enteró: vuelve con la pelea que tenía

        var aviso = uno.de(NextFight.class);
        assertEquals(1, aviso.size());
        assertEquals(nueva.id(), aviso.get(0).nextFightId());
        assertEquals(1, aviso.get(0).seat());
    }

    @Test
    void elTelefonoSinConexionDeOtraDivisionVuelveAUnirse() throws Exception {
        var vieja = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        var uno = aprobado(vieja.id(), 1);
        uno.apagar();
        combates.cambiarPelea(EVENTO, vieja.id(), combate(divisionB, 1, 1));

        uno.saludar(vieja.id());

        assertEquals(List.of(), uno.de(NextFight.class));
        var fin = uno.de(DivisionEnded.class);
        assertEquals(1, fin.size());
        assertEquals(torneo.divisiones(EVENTO).stream().filter(d -> d.id() == divisionA).findFirst().orElseThrow()
                .nombre(), fin.get(0).division());
    }

    @Test
    void elQueEsperabaAprobacionRecibeQueSuCodigoNoSirve() throws Exception {
        var vieja = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        var pendiente = new Telefono(1).unirse(vieja.id(), codigo(vieja.id(), 1));
        var codigoViejo = codigo(vieja.id(), 2);

        combates.cambiarPelea(EVENTO, vieja.id(), combate(divisionA, 1, 2));

        assertEquals(List.of(JoinRejected.Reason.TOKEN_INVALID),
                pendiente.de(JoinRejected.class).stream().map(JoinRejected::reason).toList());
        assertTrue(pendiente.cerrada);
        assertFalse(hub.approve(vieja.id(), 1), "ya no se puede aprobar en la pelea que se dejó");
        var tarde = new Telefono(2).unirse(vieja.id(), codigoViejo);
        assertEquals(JoinRejected.Reason.TOKEN_INVALID, tarde.de(JoinRejected.class).get(0).reason());
    }
}
