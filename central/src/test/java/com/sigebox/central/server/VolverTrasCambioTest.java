package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.JudgeHubTest.FakeConn;
import com.sigebox.central.server.JudgeHubTest.Phone;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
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
import com.sigebox.core.protocol.DivisionEnded;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitRound;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-149: un teléfono que vuelve (HELLO) de una pelea ya cerrada se entera de que su división cambió aunque la pelea
 * que tenía se haya copiado y descartado después. Datos inventados; hub y servicios de verdad.
 */
class VolverTrasCambioTest {

    private static final String EVENTO = "ev-volver";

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
    private long divisionA;
    private long divisionB;
    /** Hora de la central: cada aprobación toma la del momento; las pruebas la adelantan cuando hace falta. */
    private final AtomicLong reloj = new AtomicLong(100_000L);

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
        var fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 20));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), reloj::get);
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

    private String nombre(long division) {
        return torneo.divisiones(EVENTO).stream().filter(d -> d.id() == division).findFirst().orElseThrow().nombre();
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
                // Cada juez puntúa distinto: así se ve si una respuesta trae la tarjeta de otro.
                tarjetas.save(new TarjetaRound(pelea, juez, round, 4 + juez, 10 - juez, EstadoTarjeta.ENVIADA,
                        OrigenTarjeta.JUEZ, 2L));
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

    private static int indice(FakeConn c, Class<? extends Message> tipo) {
        for (int i = 0; i < c.sent.size(); i++) {
            if (tipo.isInstance(c.sent.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private static SubmitRound tarjeta(String pelea, int lugar, int ronda, int rojo, int azul) {
        return new SubmitRound(1, UUID.randomUUID().toString(), SubmitRound.TYPE, pelea, lugar, ronda, rojo, azul);
    }

    @Test
    void elQueVuelveDeUnaPeleaCerradaSeEnteraDelCambioDeDivision() throws Exception {
        var telefono = new Phone("A-1");
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        var uno = aprobado(a.id(), 1, telefono);
        desconectar(uno);
        cerrar(a.id());
        var b = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2)); // misma división: copia su lugar
        var c = combates.cambiarPelea(EVENTO, b.id(), combate(divisionB, 1, 1)); // otra división: B se descarta

        var vuelve = open();
        send(vuelve, telefono.hello(a.id(), 1, vuelve.nonce()));

        assertEquals(0, cuantos(vuelve, NextFight.class), "no es la misma división");
        var fin = assertInstanceOf(DivisionEnded.class, vuelve.last());
        assertEquals(a.id(), fin.fightId(), "la pelea que el teléfono conoce");
        assertEquals(nombre(divisionA), fin.division());
        assertTrue(indice(vuelve, State.class) < indice(vuelve, DivisionEnded.class), "primero su estado");

        // Vuelve a Unirse a la pelea nueva con su código y queda aprobado.
        var otra = open();
        send(otra, telefono.join(c.id(), 1, tokens.issue(c.id(), 1), otra.nonce()));
        assertInstanceOf(JoinPending.class, otra.last());
        assertTrue(hub.approve(c.id(), 1));
        assertInstanceOf(JoinApproved.class, otra.last());
    }

    @Test
    void siLaNuevaEsDeLaMismaDivisionPasaAElla() throws Exception {
        var telefono = new Phone("A-1");
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        var uno = aprobado(a.id(), 1, telefono);
        desconectar(uno);
        cerrar(a.id());
        var b = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2));
        var c = combates.cambiarPelea(EVENTO, b.id(), combate(divisionA, 1, 3));

        var vuelve = open();
        send(vuelve, telefono.hello(a.id(), 1, vuelve.nonce()));

        var aviso = assertInstanceOf(NextFight.class, vuelve.last());
        assertEquals(a.id(), aviso.fightId());
        assertEquals(c.id(), aviso.nextFightId());
        assertEquals(1, aviso.seat());
        assertEquals(0, cuantos(vuelve, DivisionEnded.class));
    }

    @Test
    void sinPeleaEnVivoNoSeAvisaTodavia() throws Exception {
        var telefono = new Phone("A-1");
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        desconectar(aprobado(a.id(), 1, telefono));
        cerrar(a.id());
        var b = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2));
        var c = combates.cambiarPelea(EVENTO, b.id(), combate(divisionB, 1, 1));
        cerrar(c.id()); // la de la otra división también se cierra: no hay ninguna en vivo

        var pronto = open();
        send(pronto, telefono.hello(a.id(), 1, pronto.nonce()));

        assertInstanceOf(State.class, pronto.last());
        assertEquals(0, cuantos(pronto, DivisionEnded.class), "todavía no hay otra en vivo");
        assertEquals(0, cuantos(pronto, NextFight.class));

        // Cuando ya hay una pelea en vivo de otra división, sí se avisa.
        combates.pelearEnVivo(EVENTO, combate(divisionB, 1, 2));
        var luego = open();
        send(luego, telefono.hello(a.id(), 1, luego.nonce()));

        assertEquals(nombre(divisionA), assertInstanceOf(DivisionEnded.class, luego.last()).division());
    }

    @Test
    void variasDescartadasSeguidasAvisanLaDivisionDelTelefono() throws Exception {
        var telefono = new Phone("A-1");
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        desconectar(aprobado(a.id(), 1, telefono));
        cerrar(a.id());
        var b = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2));
        var b2 = combates.cambiarPelea(EVENTO, b.id(), combate(divisionA, 1, 3));
        combates.cambiarPelea(EVENTO, b2.id(), combate(divisionB, 1, 1));

        var vuelve = open();
        send(vuelve, telefono.hello(a.id(), 1, vuelve.nonce()));

        assertEquals(nombre(divisionA), assertInstanceOf(DivisionEnded.class, vuelve.last()).division());
        assertEquals(0, cuantos(vuelve, NextFight.class));
    }

    @Test
    void laTarjetaPendienteDeLaPeleaCerradaSigueConSuAck() throws Exception {
        var telefono = new Phone("A-1");
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        desconectar(aprobado(a.id(), 1, telefono)); // se queda sin conexión antes de mandar su tarjeta del round 2
        cerrar(a.id());
        var b = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2));
        combates.cambiarPelea(EVENTO, b.id(), combate(divisionB, 1, 1));

        var vuelve = open();
        send(vuelve, telefono.hello(a.id(), 1, vuelve.nonce()));
        assertInstanceOf(DivisionEnded.class, vuelve.last());

        var card = tarjeta(a.id(), 1, 2, 7, 10);
        send(vuelve, card);
        var primera = assertInstanceOf(Ack.class, vuelve.last());
        assertTrue(primera.ok(), String.valueOf(primera.error()));
        assertEquals(card.id(), primera.ackId());

        // Si el teléfono pierde el ACK y lo reenvía, recibe el mismo ACK y la tarjeta no cambia.
        send(vuelve, card);
        var segunda = assertInstanceOf(Ack.class, vuelve.last());
        assertTrue(segunda.ok());
        assertEquals(card.id(), segunda.ackId());
        var guardada = new TarjetaRoundRepository(db).find(a.id(), 1, 2).orElseThrow();
        assertEquals(7, guardada.rojo());
        assertEquals(10, guardada.azul());
    }

    @Test
    void reiniciarLaCentralNoPierdeElAviso() throws Exception {
        var telefono = new Phone("A-1");
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        desconectar(aprobado(a.id(), 1, telefono));
        cerrar(a.id());
        var b = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2));
        combates.cambiarPelea(EVENTO, b.id(), combate(divisionB, 1, 1));

        // La central se reinicia sobre la misma base: nada de lo que hay en memoria sobrevive.
        hub.close();
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), () -> 200_000L);

        var vuelve = open();
        send(vuelve, telefono.hello(a.id(), 1, vuelve.nonce()));

        assertEquals(nombre(divisionA), assertInstanceOf(DivisionEnded.class, vuelve.last()).division());
    }

    @Test
    void laPeleaCambiadaAntesDeLaDelTelefonoNoCuentaComoSuDivision() throws Exception {
        var telefono = new Phone("A-1");
        var z = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        desconectar(aprobado(z.id(), 1, telefono));
        // Z se cambia antes de empezar; A recibe el lugar de Z y termina.
        var a = combates.cambiarPelea(EVENTO, z.id(), combate(divisionA, 1, 2));
        cerrar(a.id());
        combates.pelearEnVivo(EVENTO, combate(divisionB, 1, 1));

        var vuelve = open();
        send(vuelve, telefono.hello(a.id(), 1, vuelve.nonce()));

        assertInstanceOf(State.class, vuelve.last());
        assertEquals(0, cuantos(vuelve, DivisionEnded.class));
        assertEquals(0, cuantos(vuelve, NextFight.class));
    }

    @Test
    void sinDivisionSigueLaCarteleraComoAntes() throws Exception {
        var telefono = new Phone("A-1");
        var funciones = new FuncionService(db, new FightService(db, tokens, () -> LocalDate.of(2026, 12, 20)));
        var f = funciones.crear(3, 2, List.of(new FuncionService.Esquinas("Ana", "Bea"),
                new FuncionService.Esquinas("Caro", "Dani")));
        var p1 = funciones.siguiente(f.id());
        desconectar(aprobado(p1.id(), 1, telefono));
        new PeleaRepository(db).updateEstado(p1.id(), EstadoPelea.CERRADA); // sin combate del torneo: sin llave
        var p2 = funciones.siguiente(f.id());

        var vuelve = open();
        send(vuelve, telefono.hello(p1.id(), 1, vuelve.nonce()));

        var aviso = assertInstanceOf(NextFight.class, vuelve.last());
        assertEquals(p2.id(), aviso.nextFightId());
        assertEquals(0, cuantos(vuelve, DivisionEnded.class));
    }

    /** La pelea heredada tiene que ser del mismo teléfono: otro juez, con la misma hora de aprobación, no cuenta. */
    @Test
    void elLugarHeredadoEsDeEseTelefono() throws Exception {
        var mio = new Phone("A-1");
        var otro = new Phone("B-2");
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        desconectar(aprobado(a.id(), 1, mio));
        cerrar(a.id());
        var b = combates.pelearEnVivo(EVENTO, combate(divisionB, 1, 1)); // otra división: no copia el lugar de A
        var de = aprobado(b.id(), 1, otro); // misma hora de aprobación que la de A, otra llave
        combates.cambiarPelea(EVENTO, b.id(), combate(divisionA, 1, 2));

        var viejo = open();
        send(viejo, mio.hello(a.id(), 1, viejo.nonce()));

        assertInstanceOf(State.class, viejo.last());
        assertEquals(0, cuantos(viejo, DivisionEnded.class), "el lugar de B es de otro teléfono");
        var aviso = assertInstanceOf(DivisionEnded.class, de.last());
        assertEquals(b.id(), aviso.fightId());
        assertEquals(nombre(divisionB), aviso.division());
    }

    /** La misma llave aprobada en otra hora no hereda el lugar de A: la herencia es por aprobación, no solo por llave. */
    @Test
    void unaAprobacionPosteriorDeLaMismaLlaveNoEsLaHeredada() throws Exception {
        var mio = new Phone("A-1");
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        desconectar(aprobado(a.id(), 1, mio));
        cerrar(a.id());
        reloj.set(200_000L);
        var b = combates.pelearEnVivo(EVENTO, combate(divisionB, 1, 1));
        var otraVez = aprobado(b.id(), 1, mio); // la misma llave, aprobada más tarde
        combates.cambiarPelea(EVENTO, b.id(), combate(divisionA, 1, 2));

        var viejo = open();
        send(viejo, mio.hello(a.id(), 1, viejo.nonce()));

        assertInstanceOf(State.class, viejo.last());
        assertEquals(0, cuantos(viejo, DivisionEnded.class), "su lugar en B no vino de A");
        assertInstanceOf(DivisionEnded.class, otraVez.last());
    }

    /** A cerrada; B de su división copia el lugar; B cambiada por C de otra división; C cambiada por D de la del juez. */
    private record Cadena(String a, String d) {}

    private Cadena cadenaHastaD(Phone mio) throws Exception {
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        desconectar(aprobado(a.id(), 1, mio));
        cerrar(a.id());
        var b = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2));
        var c = combates.cambiarPelea(EVENTO, b.id(), combate(divisionB, 1, 1));
        var d = combates.cambiarPelea(EVENTO, c.id(), combate(divisionA, 1, 3));
        return new Cadena(a.id(), d.id());
    }

    @Test
    void conLugarEnLaDeLaDivisionDelJuezPasaAEllaConNextFight() throws Exception {
        var mio = new Phone("A-1");
        var cadena = cadenaHastaD(mio);
        aprobado(cadena.d(), 1, mio); // sigue en D con su lugar

        var vuelve = open();
        send(vuelve, mio.hello(cadena.a(), 1, vuelve.nonce()));

        var aviso = assertInstanceOf(NextFight.class, vuelve.last());
        assertEquals(cadena.a(), aviso.fightId());
        assertEquals(cadena.d(), aviso.nextFightId());
        assertEquals(1, aviso.seat());
        assertEquals(0, cuantos(vuelve, DivisionEnded.class));
    }

    @Test
    void sinLugarEnLaDeLaDivisionDelJuezAvisaDivisionEnded() throws Exception {
        var mio = new Phone("A-1");
        var cadena = cadenaHastaD(mio);

        var vuelve = open();
        send(vuelve, mio.hello(cadena.a(), 1, vuelve.nonce()));

        var fin = assertInstanceOf(DivisionEnded.class, vuelve.last());
        assertEquals(cadena.a(), fin.fightId());
        assertEquals(nombre(divisionA), fin.division());
        assertEquals(0, cuantos(vuelve, NextFight.class));
    }

    private static State estadoDe(FakeConn c) {
        return c.sent.stream().filter(State.class::isInstance).map(State.class::cast).findFirst().orElseThrow();
    }

    /** Con dos jueces en la pelea: cada uno recibe su STATE con sus tarjetas, y el aviso no trae datos de nadie. */
    @Test
    void elAvisoYElStateNoTraenTarjetasDeOtroJuez() throws Exception {
        var mio = new Phone("A-1");
        var otro = new Phone("B-2");
        var a = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 1));
        desconectar(aprobado(a.id(), 1, mio));
        desconectar(aprobado(a.id(), 2, otro));
        cerrar(a.id());
        var b = combates.pelearEnVivo(EVENTO, combate(divisionA, 1, 2)); // copia los dos lugares
        combates.cambiarPelea(EVENTO, b.id(), combate(divisionB, 1, 1));

        var vuelve = open();
        send(vuelve, mio.hello(a.id(), 1, vuelve.nonce()));
        var estado = estadoDe(vuelve);
        assertEquals(1, estado.seat());
        assertFalse(estado.cards().isEmpty());
        for (var t : estado.cards()) { // juez 1 puntúa 5-9
            assertEquals(5, t.red());
            assertEquals(9, t.blue());
        }
        var fin = assertInstanceOf(DivisionEnded.class, vuelve.last());
        assertEquals(a.id(), fin.fightId());

        var otroVuelve = open();
        send(otroVuelve, otro.hello(a.id(), 2, otroVuelve.nonce()));
        var estadoOtro = estadoDe(otroVuelve);
        assertEquals(2, estadoOtro.seat());
        assertFalse(estadoOtro.cards().isEmpty());
        for (var t : estadoOtro.cards()) { // juez 2 puntúa 6-8
            assertEquals(6, t.red());
            assertEquals(8, t.blue());
        }
    }
}
