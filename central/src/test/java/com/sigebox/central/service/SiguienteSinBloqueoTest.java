package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.core.model.Pelea;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-148: Jueces lee {@link FightService} en segundo plano mientras la mesa pasa a la siguiente pelea de la cartelera.
 * Si {@code siguiente} toma la base antes que las peleas, los dos hilos se esperan para siempre.
 */
class SiguienteSinBloqueoTest {

    private static final long LIMITE_MS = 10_000;

    @TempDir(cleanup = CleanupMode.ON_SUCCESS)
    Path dir;

    private Database db;
    private FightService fights;
    private FuncionService funciones;
    private Thread lectura;
    private Thread mesa;

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 10, 26));
        funciones = new FuncionService(db, fights);
    }

    @AfterEach
    void tearDown() {
        // Con los hilos trabados, cerrar la base también se quedaría esperando y la prueba no terminaría.
        if (!viva(lectura) && !viva(mesa)) {
            db.close();
        }
    }

    @Test
    void pasarALaSiguienteNoSeTrabaConUnaLecturaEnCurso() throws Exception {
        var f = funciones.crear(4, 3, List.of(new FuncionService.Esquinas("Ana", "Bea")));
        var leyendo = new CountDownLatch(1);
        var mesaEsperando = new CountDownLatch(1);
        var leida = new AtomicReference<Optional<Pelea>>();
        var creada = new AtomicReference<Pelea>();

        // La lectura ya tiene el candado de las peleas y le falta el de la base, como active() o pendingSeats().
        lectura = hilo("lectura", () -> {
            synchronized (fights) {
                leyendo.countDown();
                esperar(mesaEsperando);
                leida.set(fights.active());
            }
        });
        assertTrue(leyendo.await(LIMITE_MS, TimeUnit.MILLISECONDS), "la lectura empezó");
        mesa = hilo("mesa", () -> creada.set(funciones.siguiente(f.id())));
        assertTrue(quedaEsperando(mesa), "la mesa espera a que termine la lectura");
        mesaEsperando.countDown();

        lectura.join(LIMITE_MS);
        mesa.join(LIMITE_MS);

        assertFalse(viva(lectura) || viva(mesa), "la lectura y la mesa se quedaron esperando una a la otra");
        assertEquals(Optional.empty(), leida.get(), "la lectura terminó antes de que se creara la pelea");
        assertEquals(creada.get().id(), fights.active().orElseThrow().id(), "la pelea quedó creada");
        assertEquals(creada.get().id(), funciones.cartelera(f.id()).get(0).peleaId(), "y anotada en la cartelera");
    }

    private static Thread hilo(String nombre, Runnable trabajo) {
        return Thread.ofPlatform().daemon().name(nombre).start(trabajo);
    }

    private static boolean viva(Thread hilo) {
        return hilo != null && hilo.isAlive();
    }

    /** Espera a que {@code hilo} se detenga en un candado ajeno. */
    private static boolean quedaEsperando(Thread hilo) throws InterruptedException {
        long fin = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(LIMITE_MS);
        while (System.nanoTime() < fin) {
            if (hilo.getState() == Thread.State.BLOCKED) {
                return true;
            }
            Thread.sleep(5);
        }
        return false;
    }

    private static void esperar(CountDownLatch senal) {
        try {
            senal.await(2 * LIMITE_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
