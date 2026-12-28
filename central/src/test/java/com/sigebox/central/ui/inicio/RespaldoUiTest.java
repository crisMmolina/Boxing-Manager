package com.sigebox.central.ui.inicio;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.FuncionRepository.FuncionRow;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.ui.theme.FxTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-133 (docs/design/v7.md §5.14–5.15): «Guardar respaldo» en Inicio. Diálogos y ejecutor fijos; datos inventados
 * y carpetas temporales. No abre la base real de ningún torneo.
 */
class RespaldoUiTest {

    @TempDir
    Path dir;

    private Database db;
    private ExecutorService fondo;

    @BeforeEach
    void abrirBase() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada de prueba", "2026-05-01", 6, 3));
        fondo = Executors.newSingleThreadExecutor();
        FxTest.start();
    }

    @AfterEach
    void cerrar() {
        fondo.shutdownNow();
        db.close();
    }

    @Test
    void elBotonDiceGuardarRespaldoYElDialogoIncluyeTodo() throws Exception {
        var dialogos = new Dialogos();
        dialogos.confirma = false;
        var accion = accion(dialogos, fondo);
        var boton = FxTest.onFx(accion::boton);

        FxTest.onFx(() -> {
            assertEquals("Guardar respaldo", boton.getText());
            boton.fire();
            return null;
        });

        assertTrue(dialogos.textoVisto.contains("todos los eventos"), dialogos.textoVisto);
        assertTrue(dialogos.textoVisto.contains("datos de los peleadores"), dialogos.textoVisto);
    }

    @Test
    void cancelarEnElDialogoNoPideDestinoNiEscribe() throws Exception {
        var dialogos = new Dialogos();
        dialogos.confirma = false;
        var accion = accion(dialogos, fondo);
        var boton = FxTest.onFx(accion::boton);
        var estado = FxTest.onFx(accion::estado);

        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });

        assertEquals(0, dialogos.pidioDestino);
        assertEquals("", FxTest.onFx(estado::getText));
        assertEquals(List.of(), archivosDelRespaldo());
    }

    @Test
    void guardarEscribeElArchivoConSuNombreYLoDice() throws Exception {
        var dialogos = new Dialogos();
        dialogos.destino = dir.resolve("sigebox-respaldo-2026-12-27-1905.db");
        var accion = accion(dialogos, fondo);
        var boton = FxTest.onFx(accion::boton);
        var estado = FxTest.onFx(accion::estado);

        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        var texto = esperarEstado(estado, "Respaldo guardado");

        assertTrue(texto.contains("sigebox-respaldo-2026-12-27-1905.db"), texto);
        assertTrue(Files.exists(dialogos.destino));
        assertTrue(FxTest.onFx(() -> estado.getStyleClass().contains("respaldo-exito")));
        assertNotNull(FxTest.onFx(estado::getGraphic));
        try (var copia = Database.open(dialogos.destino)) {
            assertTrue(new FuncionRepository(copia).find("ev-1").isPresent());
        }
    }

    @Test
    void unFalloAvisaConIconoYNoDejaArchivo() throws Exception {
        // Un destino que es una carpeta con contenido no se puede reemplazar: el respaldo falla.
        var carpeta = Files.createDirectories(dir.resolve("carpeta.db"));
        Files.writeString(carpeta.resolve("dentro.txt"), "x", StandardCharsets.UTF_8);
        var dialogos = new Dialogos();
        dialogos.destino = carpeta;
        var accion = accion(dialogos, fondo);
        var boton = FxTest.onFx(accion::boton);
        var estado = FxTest.onFx(accion::estado);

        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        var texto = esperarEstado(estado, "No se guardó el respaldo");

        assertTrue(FxTest.onFx(() -> estado.getStyleClass().contains("respaldo-fallo")));
        assertNotNull(FxTest.onFx(estado::getGraphic));
        assertTrue(texto.length() > "No se guardó el respaldo".length(), "debe decir por qué");
        assertTrue(Files.isDirectory(carpeta));
        assertEquals(List.of(), archivosDelRespaldo());
    }

    @Test
    void elDestinoQueEsLaBaseSeRechazaSinTocarla() throws Exception {
        var base = dir.resolve("sigebox.db");
        var antes = Files.readAllBytes(base);
        var dialogos = new Dialogos();
        dialogos.destino = base;
        var accion = accion(dialogos, fondo);
        var boton = FxTest.onFx(accion::boton);
        var estado = FxTest.onFx(accion::estado);

        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        esperarEstado(estado, "No se guardó el respaldo");

        assertTrue(FxTest.onFx(() -> estado.getStyleClass().contains("respaldo-fallo")));
        assertArrayEquals(antes, Files.readAllBytes(base), "la base no debe cambiar");
        assertTrue(new FuncionRepository(db).find("ev-1").isPresent());
    }

    @Test
    void mientrasCorreElBotonEstaDeshabilitado() throws Exception {
        var pendiente = new AtomicReference<Runnable>();
        var listo = new CountDownLatch(1);
        var dialogos = new Dialogos();
        dialogos.destino = dir.resolve("sigebox-respaldo-2026-12-27-1905.db");
        var accion = accion(dialogos, task -> {
            pendiente.set(task);
            listo.countDown();
        });
        var boton = FxTest.onFx(accion::boton);
        var estado = FxTest.onFx(accion::estado);

        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        assertTrue(listo.await(5, TimeUnit.SECONDS));

        assertTrue(FxTest.onFx(boton::isDisable), "con el respaldo en curso, el botón no se pulsa");
        assertTrue(FxTest.onFx(() -> estado.getText().startsWith("Guardando")));

        var hilo = new Thread(pendiente.get());
        hilo.start();
        hilo.join(10_000);
        esperarEstado(estado, "Respaldo guardado");
        assertFalse(FxTest.onFx(boton::isDisable));
    }

    @Test
    void laInicioTraeElBotonDeRespaldo() throws Exception {
        var funciones = new FuncionService(db, new FightService(db, new SeatTokens(), LocalDate::now));
        var query = new InicioQuery(db, funciones);
        var dialogos = new Dialogos();
        var accion = accion(dialogos, fondo);

        Node raiz = FxTest.onFx(() -> new InicioScreen(query, id -> { }, () -> { })
                .conRespaldo(accion).build());
        Node boton = FxTest.onFx(() -> raiz.lookup("#inicio-respaldo"));

        assertNotNull(boton);
        assertTrue(boton instanceof Button);
        assertEquals("Guardar respaldo", ((Button) boton).getText());
    }

    private RespaldoAccion accion(Dialogos dialogos, Executor trabajo) {
        return new RespaldoAccion(dir.resolve("sigebox.db"), dialogos, trabajo,
                () -> LocalDateTime.of(2026, 12, 27, 19, 5));
    }

    /** Espera a que el estado empiece por {@code prefijo} (el trabajo corre en otro hilo) y devuelve su texto. */
    private static String esperarEstado(Label estado, String prefijo) throws Exception {
        String texto = "";
        for (int i = 0; i < 100; i++) {
            texto = FxTest.onFx(estado::getText);
            if (texto != null && texto.startsWith(prefijo)) {
                return texto;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("el estado no llegó a «" + prefijo + "»: «" + texto + "»");
    }

    private List<Path> archivosDelRespaldo() throws Exception {
        var out = new ArrayList<Path>();
        try (var lista = Files.list(dir)) {
            lista.filter(p -> p.getFileName().toString().startsWith("sigebox-respaldo-")
                    || p.getFileName().toString().startsWith(".sigebox-respaldo-")).forEach(out::add);
        }
        return out;
    }

    /** Diálogos fijos: lo que la mesa confirma y dónde guarda. */
    private static final class Dialogos implements RespaldoAccion.Dialogos {
        boolean confirma = true;
        Path destino;
        String textoVisto = "";
        int pidioDestino;

        @Override
        public boolean confirmar(String titulo, String texto, String accion) {
            textoVisto = texto;
            return confirma;
        }

        @Override
        public Optional<Path> destino(Window owner, String nombre) {
            pidioDestino++;
            return Optional.ofNullable(destino);
        }
    }
}
