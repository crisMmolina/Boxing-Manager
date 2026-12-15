package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHubTest.FakeConn;
import com.sigebox.central.server.JudgeHubTest.Phone;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.protocol.CodeInfo;
import com.sigebox.core.protocol.CodeLookup;
import com.sigebox.core.protocol.CodeUnknown;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.Ping;
import com.sigebox.core.protocol.Pong;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-067: una inundación de {@code CODE_LOOKUP} con códigos inventados no hace que la central rechace un código
 * válido, y la fuerza bruta sigue acotada. Reloj falso: la inundación corre sin esperas reales.
 */
class JudgeHubBusquedasTest {

    private static final String F = "PELEA1";
    private static final int INTRUSOS = 10;
    /** Una búsqueda de algún intruso cada 20 ms: 5 por segundo en cada conexión, que la central cierra por abuso. */
    private static final long RAPIDA_MS = 20;
    /** Una búsqueda de algún intruso cada 100 ms: una por segundo en cada conexión, lo que la central admite. */
    private static final long PAUSADA_MS = 100;
    /** Lo más que espera su respuesta un juez con 10 conexiones por delante. */
    private static final long ESPERA_MAXIMA_MS = 3_000;

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private JudgeHub hub;
    private final AtomicLong now = new AtomicLong(10_000);
    /** La conexión abierta de cada intruso; cuando la central se la cierra abre otra y sigue. */
    private final FakeConn[] abiertas = new FakeConn[INTRUSOS];
    /** Todas las conexiones que abrieron los intrusos. */
    private final List<FakeConn> intrusas = new ArrayList<>();
    private String valido;
    private int intento;
    /**
     * Intrusos pacientes: cada uno manda una sola búsqueda por conexión, espera su respuesta y abre otra conexión. Así
     * la central no cierra ninguna por abuso y siempre hay 10 búsquedas inventadas delante de la del juez.
     */
    private boolean pacientes;

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        new PeleaRepository(db).save(new Pelea(F, "Rojo", "Azul", 3, 3, EstadoPelea.CREADA, "2026-12-01"));
        tokens = new SeatTokens();
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        valido = tokens.issueInvitation(F, 1).code();
    }

    @AfterEach
    void tearDown() {
        hub.close();
        db.close();
    }

    private FakeConn open() {
        var c = new FakeConn();
        hub.onOpen(c);
        return c;
    }

    private void send(FakeConn c, Message m) {
        hub.onMessage(c.id(), Messages.encode(m));
    }

    /**
     * El intruso de turno manda un {@code CODE_LOOKUP} con un código inventado, el reloj avanza {@code pasoMs} y la
     * central atiende su fila de búsquedas en espera.
     */
    private void paso(long pasoMs) {
        int i = intento % INTRUSOS;
        boolean contestada = pacientes && abiertas[i] != null && abiertas[i].sent.size() > 1;
        boolean nueva = abiertas[i] == null || abiertas[i].closedWith != null || contestada;
        if (nueva) {
            if (contestada && abiertas[i].closedWith == null) {
                hub.onClose(abiertas[i].id());
            }
            abiertas[i] = open();
            intrusas.add(abiertas[i]);
        }
        if (nueva || !pacientes) {
            send(abiertas[i], new CodeLookup(SeatTokensIntentosTest.otroCodigo(valido, intento)));
        }
        intento++;
        now.addAndGet(pasoMs);
        hub.drainWaitingLookups(); // lo que hace el temporizador de la central cuando vuelve a haber cupo
    }

    /** Las 10 conexiones mandan códigos inventados sin parar durante {@code ms}. */
    private void inundar(long ms, long pasoMs) {
        long fin = now.get() + ms;
        while (now.get() < fin) {
            paso(pasoMs);
        }
    }

    /** La inundación sigue hasta que {@code c} recibe la respuesta a su búsqueda; devuelve cuánto esperó. */
    private long esperarRespuesta(FakeConn c, long pasoMs) {
        long desde = now.get();
        while (c.sent.size() < 2 && now.get() - desde < 2 * ESPERA_MAXIMA_MS) {
            paso(pasoMs);
        }
        return now.get() - desde;
    }

    private static long cuantos(FakeConn c, Class<? extends Message> tipo) {
        return c.sent.stream().filter(tipo::isInstance).count();
    }

    /**
     * 20 jueces, uno tras otro y en momentos distintos de la inundación, buscan el código válido una sola vez: la
     * primera respuesta de cada uno es {@code CODE_INFO}. El último se une con ese código.
     */
    private void veinteBusquedasLegitimas(long pasoMs) throws Exception {
        inundar(5_000, pasoMs);
        long peor = 0;
        for (int k = 1; k <= 20; k++) {
            var juez = open();
            send(juez, new CodeLookup(valido));
            long espera = esperarRespuesta(juez, pasoMs);
            assertEquals(2, juez.sent.size(), "búsqueda legítima " + k + " de 20: una sola respuesta");
            assertInstanceOf(CodeInfo.class, juez.sent.get(1), "búsqueda legítima " + k + " de 20");
            peor = Math.max(peor, espera);
            if (k < 20) {
                hub.onClose(juez.id()); // se va sin unirse: el código sigue libre para el siguiente
            } else {
                inundar(200, pasoMs); // el teléfono tarda en mandar el JOIN; la inundación sigue
                send(juez, new Phone("A-1").join(F, 1, valido, juez.nonce()));
                assertInstanceOf(JoinPending.class, juez.last());
            }
            inundar(370, pasoMs);
        }
        assertTrue(peor < ESPERA_MAXIMA_MS, "la que más esperó: " + peor + " ms");
        assertTrue(hub.connectedSeats(F).contains(1));
        assertTrue(intrusas.stream().noneMatch(c -> cuantos(c, CodeInfo.class) > 0), "ningún intruso acierta");
    }

    @Test
    void veinteBusquedasLegitimasRecibenCodeInfoAlPrimerIntentoBajoUnaInundacionRapida() throws Exception {
        veinteBusquedasLegitimas(RAPIDA_MS);
    }

    @Test
    void veinteBusquedasLegitimasRecibenCodeInfoAlPrimerIntentoBajoUnaInundacionPausada() throws Exception {
        veinteBusquedasLegitimas(PAUSADA_MS);
    }

    @Test
    void veinteBusquedasLegitimasRecibenCodeInfoAlPrimerIntentoConDiezInventadasSiempreDelante() throws Exception {
        pacientes = true;
        veinteBusquedasLegitimas(RAPIDA_MS);
    }

    @Test
    void laFuerzaBrutaSigueAcotadaYCadaCodeUnknownCuentaParaCerrar() {
        long[] pasos = {RAPIDA_MS, PAUSADA_MS, RAPIDA_MS};
        boolean[] conPacientes = {false, false, true};
        for (int modo = 0; modo < pasos.length; modo++) {
            pacientes = conPacientes[modo];
            long antes = hub.lookupsChecked();
            int desde = intento;
            inundar(30_000, pasos[modo]);

            assertTrue(intento - desde >= 300, "la inundación fue de verdad: " + (intento - desde));
            long comprobadas = hub.lookupsChecked() - antes;
            long tope = JudgeHub.GLOBAL_LOOKUPS_PER_SECOND * (30 + 1);
            assertTrue(comprobadas <= tope, comprobadas + " búsquedas comprobadas en 30 s; tope " + tope);
            assertTrue(comprobadas > 0);
        }
        assertTrue(intrusas.stream().noneMatch(c -> cuantos(c, CodeInfo.class) > 0), "ningún intruso acierta");
        for (var c : intrusas) {
            long fallos = cuantos(c, CodeUnknown.class);
            assertTrue(fallos <= JudgeHub.MAX_UNKNOWN_CODES, "una conexión recibió " + fallos + " CODE_UNKNOWN");
            if (fallos == JudgeHub.MAX_UNKNOWN_CODES) {
                assertEquals(Conn.POLICY, c.closedWith, "al llegar al máximo de fallos se cierra");
            }
        }
        assertTrue(intrusas.stream().anyMatch(c -> c.closedWith != null));
    }

    /** Gasta el cupo del segundo en curso con búsquedas de conexiones distintas. */
    private void gastarElCupo() {
        for (int i = 0; i < JudgeHub.GLOBAL_LOOKUPS_PER_SECOND; i++) {
            var c = open();
            send(c, new CodeLookup(SeatTokensIntentosTest.otroCodigo(valido, i)));
            assertInstanceOf(CodeUnknown.class, c.last());
        }
    }

    @Test
    void sinCupoLaBusquedaEsperaSuTurnoYRecibeCodeInfoSinReenviar() {
        gastarElCupo();
        var juez = open();
        send(juez, new CodeLookup(valido)); // mismo segundo: ya no hay cupo
        assertEquals(1, juez.sent.size(), "ni CODE_INFO ni CODE_UNKNOWN: espera");
        assertEquals(JudgeHub.GLOBAL_LOOKUPS_PER_SECOND, hub.lookupsChecked(), "el tope es de toda la central");

        now.addAndGet(999);
        hub.drainWaitingLookups();
        assertEquals(1, juez.sent.size(), "el cupo vuelve al cumplirse el segundo, no antes");

        now.addAndGet(1);
        hub.drainWaitingLookups();
        assertEquals(2, juez.sent.size());
        assertInstanceOf(CodeInfo.class, juez.last());
        assertNull(juez.closedWith);
    }

    @Test
    void lasBusquedasEnEsperaSeAtiendenEnOrdenDeLlegada() {
        gastarElCupo();
        var fila = new ArrayList<FakeConn>();
        for (int i = 0; i < JudgeHub.GLOBAL_LOOKUPS_PER_SECOND + 2; i++) {
            now.addAndGet(10);
            var c = open();
            send(c, new CodeLookup(valido));
            fila.add(c);
        }
        assertTrue(fila.stream().allMatch(c -> c.sent.size() == 1), "todas esperan");

        now.addAndGet(1_000); // vuelve el cupo de un segundo: alcanza para las 5 primeras
        hub.drainWaitingLookups();
        for (int i = 0; i < fila.size(); i++) {
            boolean atendida = i < JudgeHub.GLOBAL_LOOKUPS_PER_SECOND;
            assertEquals(atendida ? 2 : 1, fila.get(i).sent.size(), "en la fila, la " + (i + 1) + ".ª");
        }
        now.addAndGet(1_000);
        hub.drainWaitingLookups();
        assertTrue(fila.stream().allMatch(c -> c.last() instanceof CodeInfo));
    }

    @Test
    void otraBusquedaMientrasLaPrimeraEsperaNoSeConsultaYCuenta() {
        gastarElCupo();
        var c = open();
        send(c, new CodeLookup(valido)); // espera
        long antes = hub.lookupsChecked();
        for (int i = 1; i < JudgeHub.MAX_UNKNOWN_CODES; i++) {
            now.addAndGet(100);
            send(c, new CodeLookup(valido)); // insiste sin esperar su turno: ni siendo el bueno se consulta
            assertInstanceOf(CodeUnknown.class, c.last());
            assertNull(c.closedWith, "aún no: " + i);
        }
        now.addAndGet(100);
        send(c, new CodeLookup(valido));
        assertEquals(Conn.POLICY, c.closedWith, "al 5.º CODE_UNKNOWN se cierra");

        now.addAndGet(1_000);
        hub.drainWaitingLookups();
        assertEquals(0, cuantos(c, CodeInfo.class), "su búsqueda en espera se fue con la conexión");
        assertEquals(antes, hub.lookupsChecked(), "ninguna de las suyas se consultó");
    }

    @Test
    void laBusquedaEnEsperaDeUnaConexionQueSeCierraNoGastaCupo() {
        gastarElCupo();
        var seFue = open();
        send(seFue, new CodeLookup(valido));
        var fila = new ArrayList<FakeConn>();
        for (int i = 0; i < JudgeHub.GLOBAL_LOOKUPS_PER_SECOND; i++) {
            var c = open();
            send(c, new CodeLookup(valido));
            fila.add(c);
        }
        hub.onClose(seFue.id());
        long antes = hub.lookupsChecked();

        now.addAndGet(1_000);
        hub.drainWaitingLookups();
        assertEquals(1, seFue.sent.size(), "a la que se fue no se le contesta");
        assertTrue(fila.stream().allMatch(c -> c.last() instanceof CodeInfo), "las 5 que siguen entran en ese segundo");
        assertEquals(antes + JudgeHub.GLOBAL_LOOKUPS_PER_SECOND, hub.lookupsChecked());
    }

    @Test
    void quienSeUneMientrasSuBusquedaEsperaNoRecibeRespuestaNiGastaCupo() throws Exception {
        var inv = tokens.issueInvitation(F, 2);
        gastarElCupo();
        var juez = open();
        send(juez, new CodeLookup(inv.code())); // espera
        send(juez, new Phone("A-2").join(F, 2, inv.token(), juez.nonce())); // se une con el token del QR
        assertInstanceOf(JoinPending.class, juez.last());
        send(juez, new Ping(7L));
        assertInstanceOf(Pong.class, juez.last(), "ya unido, su latido se contesta aunque su búsqueda siga en la fila");
        long antes = hub.lookupsChecked();

        now.addAndGet(1_000);
        hub.drainWaitingLookups();
        assertEquals(0, cuantos(juez, CodeInfo.class) + cuantos(juez, CodeUnknown.class), "ya no se le contesta");
        assertEquals(antes, hub.lookupsChecked());
    }

    @Test
    void elLatidoDeUnTelefonoQueEsperaSuBusquedaNoCierraLaConexion() {
        gastarElCupo();
        var juez = open();
        send(juez, new CodeLookup(valido));
        send(juez, new Ping(1L)); // el teléfono manda PING cada 5 s aunque aún no se haya unido
        assertNull(juez.closedWith);
        assertEquals(1, juez.sent.size(), "sin PONG: aún no está autenticado");

        now.addAndGet(1_000);
        hub.drainWaitingLookups();
        assertInstanceOf(CodeInfo.class, juez.last());

        var otro = open();
        send(otro, new Ping(1L));
        assertEquals(Conn.POLICY, otro.closedWith, "sin búsqueda en espera, un PING antes de unirse sigue cerrando");
    }

    @Test
    void elTemporizadorAtiendeLaFilaSinQueLlegueOtroMensaje() throws Exception {
        try (var real = new JudgeHub(db, tokens, ServerEvents.NONE)) { // con el reloj de verdad
            for (int i = 0; i < JudgeHub.GLOBAL_LOOKUPS_PER_SECOND; i++) {
                var c = new FakeConn();
                real.onOpen(c);
                real.onMessage(c.id(), Messages.encode(new CodeLookup(SeatTokensIntentosTest.otroCodigo(valido, i))));
            }
            var juez = new FakeConn();
            real.onOpen(juez);
            real.onMessage(juez.id(), Messages.encode(new CodeLookup(valido)));
            assertEquals(1, recibidos(real, juez), "sin cupo: espera");

            long limite = System.nanoTime() + Duration.ofSeconds(5).toNanos();
            while (recibidos(real, juez) < 2 && System.nanoTime() < limite) {
                Thread.sleep(20);
            }
            assertEquals(2, recibidos(real, juez), "nadie mandó nada más: la atendió el temporizador");
            assertInstanceOf(CodeInfo.class, juez.last());
        }
    }

    /** Cuántos mensajes recibió {@code c}, leído con el candado del hub: el temporizador escribe desde otro hilo. */
    private static int recibidos(JudgeHub hub, FakeConn c) {
        return hub.exclusivo(c.sent::size);
    }
}
