package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.server.JudgeHub.Presencia;
import com.sigebox.central.server.JudgeHubTest.FakeConn;
import com.sigebox.central.server.JudgeHubTest.Phone;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.Ping;
import com.sigebox.core.protocol.Pong;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-059: el hub sabe desde cuándo calla cada lugar (los PING cuentan) y lo dice en tres estados, sin parpadeo. */
class JudgeHubPresenciaTest {

    private static final String F = "PELEA1";

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private JudgeHub hub;
    private final AtomicLong now = new AtomicLong(100_000);
    private Phone phone;

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new PeleaRepository(db).save(new Pelea(F, "Rojo", "Azul", 3, 2, EstadoPelea.EN_CURSO, "2026-11-30"));
        tokens = new SeatTokens();
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), now::get);
        phone = new Phone("A-1");
    }

    @AfterEach
    void tearDown() {
        hub.close();
        db.close();
    }

    private void send(FakeConn c, Message m) {
        hub.onMessage(c.id(), Messages.encode(m));
    }

    /** El lugar 1 aprobado y con conexión, en la hora actual del reloj falso. */
    private FakeConn approved() {
        var c = new FakeConn();
        hub.onOpen(c);
        send(c, phone.join(F, 1, hub.issueToken(F, 1), c.nonce()));
        assertInstanceOf(JoinPending.class, c.last());
        assertTrue(hub.approve(F, 1));
        assertInstanceOf(JoinApproved.class, c.last());
        return c;
    }

    /** Un teléfono que ya fue aprobado vuelve con HELLO. */
    private FakeConn hello() {
        var c = new FakeConn();
        hub.onOpen(c);
        send(c, phone.hello(F, 1, c.nonce()));
        return c;
    }

    private Presencia seat1() {
        var p = hub.presencia(F).stream().filter(x -> x.seat() == 1).findFirst();
        assertTrue(p.isPresent(), "el lugar 1 debe tener presencia: " + hub.presencia(F));
        return p.get();
    }

    private void at(long ms) {
        now.set(100_000 + ms);
    }

    @Test
    void unaSesionAprobadaSinMensajesOnceSegundosPasaAReconectando() {
        approved();
        at(9_000);
        assertEquals(Enlace.CONECTADO, seat1().enlace());
        at(11_000);
        assertEquals(Enlace.RECONECTANDO, seat1().enlace());
    }

    @Test
    void losPingCuentanComoTrafico() {
        var c = approved();
        at(6_000);
        send(c, new Ping(6_000L));
        assertInstanceOf(Pong.class, c.last(), "el protocolo no cambia: el PING se sigue contestando");
        at(11_000);
        var p = seat1();
        assertEquals(Enlace.CONECTADO, p.enlace(), "5 s desde el PING, no 11 desde la conexión");
        assertEquals(106_000, p.vistoMs());
    }

    @Test
    void alCerrarLaConexionQuedaSinConexionConLaHoraDelUltimoMensaje() {
        var c = approved();
        at(4_000);
        send(c, new Ping(4_000L));
        at(7_000);
        hub.onClose(c.id());
        at(32_000);
        var p = seat1();
        assertEquals(Enlace.SIN_CONEXION, p.enlace());
        assertEquals(104_000, p.vistoMs(), "sin conexión desde el último mensaje, no desde el cierre");
    }

    @Test
    void unMensajeQueNoSePuedeLeerNoCuentaComoVisto() {
        var c = approved();
        at(8_000);
        hub.onMessage(c.id(), "x".repeat(JudgeHub.MAX_MESSAGE_CHARS + 1));
        at(11_000);
        assertEquals(Enlace.SIN_CONEXION, seat1().enlace(), "el mensaje enorme cierra la conexión");
        assertEquals(100_000, seat1().vistoMs());
    }

    @Test
    void unPingDeCadaDiezYMedioSegundosNoParpadea() {
        var c = approved();
        int cambios = 0;
        var antes = seat1().enlace();
        long siguientePing = 10_500;
        for (long t = 0; t <= 60_000; t += 250) {
            at(t);
            if (t == siguientePing) {
                send(c, new Ping(t));
                siguientePing += 10_500;
            }
            var ahora = seat1().enlace();
            if (ahora != antes) {
                cambios++;
                antes = ahora;
            }
        }
        assertEquals(1, cambios, "entra a Reconectando una vez y se queda mientras el tráfico siga a saltos");
        assertEquals(Enlace.RECONECTANDO, antes);
    }

    @Test
    void trasUnHuecoVuelveAConectadoCuandoElTraficoSeSostiene() {
        var c = approved();
        at(12_000);
        assertEquals(Enlace.RECONECTANDO, seat1().enlace());
        at(13_000);
        send(c, new Ping(13_000L));
        assertEquals(Enlace.RECONECTANDO, seat1().enlace(), "un solo mensaje tras el hueco no basta");
        for (long t = 18_000; t <= 28_000; t += 5_000) {
            at(t);
            send(c, new Ping(t));
        }
        assertEquals(Enlace.CONECTADO, seat1().enlace());
    }

    @Test
    void alVolverConHelloPasaPorReconectandoYLuegoConectado() {
        var c = approved();
        at(2_000);
        hub.onClose(c.id());
        at(30_000);
        assertEquals(Enlace.SIN_CONEXION, seat1().enlace());
        var again = hello();
        assertEquals(Enlace.RECONECTANDO, seat1().enlace());
        assertEquals(130_000, seat1().vistoMs());
        for (long t = 35_000; t <= 45_000; t += 5_000) {
            at(t);
            send(again, new Ping(t));
        }
        assertEquals(Enlace.CONECTADO, seat1().enlace());
    }

    @Test
    void laPrimeraConexionEsConectadaSinEsperar() {
        approved();
        assertEquals(Enlace.CONECTADO, seat1().enlace());
        assertEquals(100_000, seat1().vistoMs());
    }
}
