package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.App;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.DbException;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.Respaldo;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.JudgeHubTest.FakeConn;
import com.sigebox.central.server.JudgeHubTest.Phone;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.SubmitRound;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-151: después de «Restaurar respaldo» nada sigue saliendo de la base anterior, ni en las listas guardadas en memoria
 * ni en los teléfonos conectados. Datos inventados; hub, servicios y candado de verdad.
 */
class TrasRestaurarTest {

    private static final String EVENTO = "ev-tras-restaurar";

    /** División A (Femenil, 8 inscritas: cuatro combates de primera ronda) y división B (Varonil, 4: dos). */
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Elena Ficticia Cinco", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(7, "Flora Ficticia Seis", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(8, "Gala Ficticia Siete", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(9, "Hilda Ficticia Ocho", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(10, "Ezra Ficticio Uno", "Club Norte", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(11, "Fito Ficticio Dos", "Club Sur", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(12, "Gino Ficticio Tres", "Club Este", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(13, "Hugo Ficticio Cuatro", "Club Oeste", "Varonil", "SUB 17", "60"));

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private TorneoService torneo;
    private CombateService combates;
    private ResultService resultados;
    private JudgeHub hub;
    private FightService fights;
    private long divisionA;
    private long divisionB;

    @BeforeEach
    void abrir() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        torneo = new TorneoService(db, () -> 7L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        for (var d : torneo.divisiones(EVENTO)) {
            torneo.sortear(EVENTO, d.id());
            if (d.inscritos() == 8) {
                divisionA = d.id();
            } else {
                divisionB = d.id();
            }
        }
        tokens = new SeatTokens();
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 20));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), () -> 100_000L);
        fights.puerta(hub);
        resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        combates = new CombateService(db, torneo, fights, resultados);
        combates.alSiguiente(hub::nextFight);
        combates.alTerminarDivision(hub::divisionTerminada);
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

    private FakeConn open() {
        var c = new FakeConn();
        hub.onOpen(c);
        return c;
    }

    private void send(FakeConn c, Message m) {
        hub.onMessage(c.id(), Messages.encode(m));
    }

    /** Un teléfono aprobado en {@code pelea} con el lugar {@code lugar}; su conexión queda abierta. */
    private FakeConn aprobado(String pelea, int lugar, Phone telefono) {
        var c = open();
        send(c, telefono.join(pelea, lugar, tokens.issue(pelea, lugar), c.nonce()));
        assertInstanceOf(JoinPending.class, c.last());
        assertTrue(hub.approve(pelea, lugar));
        assertInstanceOf(JoinApproved.class, c.last());
        return c;
    }

    /**
     * Pelea cerrada con resultado por KO, como en la operación real ({@link TerminationService}). El juez 1 no mandó su
     * tarjeta del round 2: es la que reenviará después.
     */
    private void cerrar(String pelea) {
        new PeleaRepository(db).updateEstado(pelea, EstadoPelea.EN_CURSO);
        var rounds = new RoundRepository(db);
        rounds.save(new Round(pelea, 1, EstadoRound.CERRADO, 1L, 2L, false));
        rounds.save(new Round(pelea, 2, EstadoRound.ABIERTO, 3L, null, false));
        var tarjetas = new TarjetaRoundRepository(db);
        for (int juez = 1; juez <= 3; juez++) {
            for (int round = 1; round <= 2; round++) {
                if (juez == 1 && round == 2) {
                    continue;
                }
                tarjetas.save(new TarjetaRound(pelea, juez, round, 10, 9, EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 2L));
            }
        }
        new TerminationService(db, (f, m) -> {
        }, () -> 9L).terminate(pelea,
                new TerminationService.Input(MotivoTerminacion.KO, null, Esquina.ROJA, 2, "1:42", null),
                TerminationService.CONFIRM_WORD);
        resultados.close(pelea);
    }

    private void desconectar(FakeConn c) {
        hub.onClose(c.id());
    }

    private static <T extends Message> long cuantos(FakeConn c, Class<T> tipo) {
        return c.sent.stream().filter(tipo::isInstance).count();
    }

    private static SubmitRound tarjeta(String pelea, int lugar, int ronda, int rojo, int azul) {
        return new SubmitRound(1, UUID.randomUUID().toString(), SubmitRound.TYPE, pelea, lugar, ronda, rojo, azul);
    }


    /** El candado de la app, el mismo que usa «Restaurar respaldo». */
    private Respaldo.Candado candado() throws Exception {
        var m = App.class.getDeclaredMethod("candadoRestauracion", Database.class, JudgeHub.class, CombateService.class,
                FightService.class, TorneoService.class, SeatTokens.class);
        m.setAccessible(true);
        return (Respaldo.Candado) m.invoke(null, db, hub, combates, fights, torneo, tokens);
    }

    private Path guardar() {
        var copia = dir.resolve("copia.db");
        Respaldo.guardar(db.file(), copia);
        return copia;
    }

    private void restaurar(Path copia) throws Exception {
        try (var r = Respaldo.preparar(copia, db.file())) {
            Respaldo.restaurar(r, db, candado());
        }
    }

    private static long terminadas(PeleasDelEvento peleas) {
        return peleas.peleas(EVENTO).stream().filter(p -> p.estado() == PeleasDelEvento.Estado.RESULTADO_EN_VIVO).count();
    }

    @Test
    void trasRestaurarLaListaSaleDeLaBaseRestaurada() throws Exception {
        var peleas = new PeleasDelEvento(db, torneo, combates, new SesionService(db, torneo, combates),
                new FuncionService(db, fights));
        assertEquals(0, terminadas(peleas), "al guardar no hay ninguna pelea terminada");
        var copia = guardar();
        cerrar(combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1)).id());
        assertEquals(1, terminadas(peleas), "antes de restaurar hay una terminada");

        restaurar(copia);

        assertEquals(0, terminadas(peleas), "la lista es la del respaldo, sin esperar a otra escritura");
    }

    @Test
    void unTelefonoEnTraspasoNoGuardaTrasRestaurar() throws Exception {
        var telefono = new Phone("A-1");
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        desconectar(aprobado(a.id(), 1, telefono));
        new PeleaRepository(db).updateEstado(a.id(), EstadoPelea.EN_CURSO);
        new RoundRepository(db).save(new Round(a.id(), 1, EstadoRound.ABIERTO, 1L, null, false));
        var copia = guardar();
        cerrar(a.id());
        var b = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2));
        var enTraspaso = open();
        send(enTraspaso, telefono.hello(a.id(), 1, enTraspaso.nonce()));
        assertInstanceOf(NextFight.class, enTraspaso.last());
        cerrar(b.id());

        restaurar(copia);
        send(enTraspaso, tarjeta(a.id(), 1, 1, 10, 9));

        assertEquals(0, cuantos(enTraspaso, Ack.class), "sin aprobación nueva no hay ACK");
        assertEquals(0, new TarjetaRoundRepository(db).byPelea(a.id()).size(), "ni se guarda la tarjeta");
        assertTrue(enTraspaso.closedWith != null, "la conexión queda cerrada");
    }

    @Test
    void alRestaurarSeCierraTambienElQueTodaviaNoEntra() throws Exception {
        var copia = guardar();
        var sinEntrar = open();
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        var pendiente = open();
        send(pendiente, new Phone("A-2").join(a.id(), 2, tokens.issue(a.id(), 2), pendiente.nonce()));
        assertInstanceOf(JoinPending.class, pendiente.last());
        cerrar(a.id());

        restaurar(copia);

        assertTrue(sinEntrar.closedWith != null, "el que no había mandado nada");
        assertTrue(pendiente.closedWith != null, "el que esperaba aprobación");
    }

    @Test
    void unRechazoNoCierraNingunaConexion() throws Exception {
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        var juez = aprobado(a.id(), 1, new Phone("A-1"));
        var sinEntrar = open();
        var copia = guardar();

        assertThrows(DbException.class, () -> restaurar(copia), "hay una pelea sin cerrar");

        assertFalse(juez.closedWith != null);
        assertFalse(sinEntrar.closedWith != null);
    }
}
