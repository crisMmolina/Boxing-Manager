package com.sigebox.central;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DbException;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.Respaldo;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-134 en la app: el candado de «Restaurar respaldo» con los servicios y el hub reales. Sigue el orden vigente de
 * DSK-132 (combates → hub → peleas → torneo → base) y no se bloquea con un cambio de pelea ni con un mensaje de
 * teléfono. Datos inventados; carpetas temporales.
 */
class RestaurarAppTest {

    private static final String EVENTO = "ev-restaurar-app";
    private static final int ROUNDS = 2;
    private static final long ESPERA_S = 30;

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Ezra Ficticio Cinco", "Club Norte", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 17", "60"));

    @TempDir
    Path dir;

    private final SeatTokens tokens = new SeatTokens();
    private Database db;
    private JudgeHub hub;
    private FightService fights;
    private TorneoService torneo;
    private CombateService combates;

    @BeforeEach
    void arrancar() {
        db = Database.open(dir.resolve("sigebox.db"));
        hub = new JudgeHub(db, tokens, new ServerEvents() { });
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", ROUNDS, 3));
        torneo = new TorneoService(db);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        torneo.divisiones(EVENTO).forEach(d -> torneo.sortear(EVENTO, d.id()));
        fights = new FightService(db, tokens);
        fights.puerta(hub);
        var results = ResultService.forHub(db, hub);
        combates = new CombateService(db, torneo, fights, results);
        combates.alSiguiente(hub::nextFight);
        combates.alTerminarDivision(hub::divisionTerminada);
    }

    @AfterEach
    void cerrar() {
        hub.close();
        db.close();
    }

    /**
     * Restaurar, un cambio de pelea y un mensaje de teléfono a la vez. Si el orden de candados fuera otro, esta prueba
     * se colgaría: cada espera tiene tope y, con el hub tomado, el mensaje debe poder entrar.
     */
    @Test
    void restaurarConUnCambioDePeleaYUnMensajeNoSeBloquean() throws Exception {
        var vieja = combates.pelearEnVivo(EVENTO, combate(4, 1));
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        var candado = App.candadoRestauracion(db, hub, combates, fights, torneo, tokens);
        var pool = Executors.newFixedThreadPool(3);
        var barrera = new CyclicBarrier(3);
        try (var r = Respaldo.preparar(respaldo, db.file())) {
            var cambio = pool.submit(() -> {
                barrera.await(ESPERA_S, TimeUnit.SECONDS);
                return combates.cambiarPelea(EVENTO, vieja.id(), combate(4, 2));
            });
            var mensaje = pool.submit(() -> {
                barrera.await(ESPERA_S, TimeUnit.SECONDS);
                hub.onMessage("conexion-ajena", "{\"type\":\"HELLO\"}");
                return null;
            });
            var restauracion = pool.submit(() -> {
                barrera.await(ESPERA_S, TimeUnit.SECONDS);
                try {
                    Respaldo.restaurar(r, db, candado);
                    return "restaurada";
                } catch (DbException e) {
                    return e.getMessage();
                }
            });
            cambio.get(ESPERA_S, TimeUnit.SECONDS);
            mensaje.get(ESPERA_S, TimeUnit.SECONDS);
            var resultado = restauracion.get(ESPERA_S, TimeUnit.SECONDS);
            // Con la pelea «vieja» abierta, la restauración se rechaza; lo que se fija aquí es que nadie se bloquea.
            assertTrue(resultado.equals("restaurada") || resultado.contains("pelea sin cerrar"), resultado);
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * Tras restaurar, un código de la base anterior ya no sirve: el candado suelta los tokens de cada pelea de la base
     * anterior, y el hub no conserva conexiones de esas peleas.
     */
    @Test
    void trasRestaurarLosCodigosDeLaBaseAnteriorYaNoSirven() throws Exception {
        var pelea = fights.create("Rojo de prueba", "Azul de prueba", ROUNDS, 3);
        var codigo = tokens.issueInvitation(pelea.id(), 1).code();
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("UPDATE fight SET state = 'CERRADA' WHERE id = ?")) {
                ps.setString(1, pelea.id());
                ps.executeUpdate();
            }
            return null;
        });
        assertTrue(tokens.lookup(codigo).isPresent(), "antes de restaurar el código sirve");
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2");
        try (var r = Respaldo.preparar(respaldo, db.file())) {
            Respaldo.restaurar(r, db, App.candadoRestauracion(db, hub, combates, fights, torneo, tokens));
        }
        assertTrue(tokens.lookup(codigo).isEmpty(), "el código de la base anterior ya no sirve");
        assertTrue(hub.connectedSeats(pelea.id()).isEmpty(), "ningún teléfono queda conectado a la pelea anterior");
        var funciones = new FuncionRepository(db);
        assertTrue(funciones.find("ev-1").isPresent() && funciones.find("ev-2").isPresent(),
                "la base restaurada trae los eventos del respaldo");
        assertTrue(funciones.find(EVENTO).isEmpty(), "el evento de la base anterior ya no está");
    }

    private long combate(int inscritos, int posicion) {
        var division = torneo.divisiones(EVENTO).stream().filter(d -> d.inscritos() == inscritos).findFirst()
                .orElseThrow();
        return combates.llave(EVENTO, division.id()).combates().stream()
                .filter(v -> v.combate().id().equals(new Avance.IdCombate(1, posicion))).findFirst().orElseThrow().id();
    }

    private static Path respaldoCon(Path archivo, String... eventos) throws Exception {
        try (var db = Database.open(archivo)) {
            for (var id : eventos) {
                new FuncionRepository(db).save(new FuncionRepository.FuncionRow(id, "Velada " + id, "2026-05-01", 6, 3));
            }
        }
        return archivo;
    }
}
