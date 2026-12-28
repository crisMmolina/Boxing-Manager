package com.sigebox.central.ui.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.Respaldo;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.FightService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.inicio.RespaldoAccion;
import com.sigebox.central.ui.theme.FxTest;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-151: tras restaurar un respaldo con la misma pelea abierta, Jueces no enseña códigos que la central ya olvidó. */
class CodigosTrasRestaurarTest {

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private JudgeHub hub;
    private SetupScreen jueces;
    private String pelea;
    private final List<Scene> escenas = new ArrayList<>();

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrir() {
        db = Database.open(dir.resolve("sigebox.db"));
        tokens = new SeatTokens();
        var fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 20));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE);
        pelea = fights.create("Rojo inventado", "Azul inventado", 3, 1).id();
        jueces = new SetupScreen(fights, hub, 8765, () -> { }, LiveRefresh.DIRECT);
    }

    @AfterEach
    void cerrar() throws Exception {
        FxTest.onFx(() -> {
            escenas.forEach(s -> s.setRoot(new StackPane()));
            return null;
        });
        hub.close();
        db.close();
    }

    private static List<String> textos(Node node) {
        var out = new ArrayList<String>();
        if (node instanceof Labeled l && l.getText() != null) {
            out.add(l.getText());
        }
        if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(textos(c)));
        }
        return out;
    }

    /** El código de 6 dígitos que se lee en la tarjeta del juez 1. */
    private String codigoEnPantalla() throws Exception {
        var codigos = FxTest.onFx(() -> {
            var node = jueces.build();
            escenas.add(new Scene(new StackPane(node), 1280, 800));
            return textos(node);
        }).stream().map(t -> t.replaceAll("\\s", "")).filter(t -> t.matches("\\d{6}")).toList();
        assertEquals(1, codigos.size(), "un solo código: " + codigos);
        return codigos.get(0);
    }

    @Test
    void juecesEmiteCodigosNuevosTrasRestaurar() throws Exception {
        assertTrue(tokens.lookup(codigoEnPantalla()).isPresent(), "el código que se enseña sirve");

        tokens.forget(pelea); // lo que hace la restauración con las peleas de la base anterior
        jueces.olvidarCodigos();

        assertTrue(tokens.lookup(codigoEnPantalla()).isPresent(), "el de después de restaurar también sirve");
    }

    /** Si no se sabe qué base quedó, las peleas se sueltan igual: la app también tiene que olvidar lo que recordaba. */
    @Test
    void siLaVueltaNoSeComprobaTambienSeOlvidaLoAnterior() throws Exception {
        var respaldo = dir.resolve("respaldo.db");
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow("ev-1", "Copa inventada", "2026-12-20", 3, 3));
        Respaldo.guardar(dir.resolve("sigebox.db"), respaldo);
        var olvidos = new AtomicInteger();
        var dialogos = new RespaldoAccion.Dialogos() {
            @Override
            public boolean confirmar(String titulo, String texto, String accion) {
                return true;
            }

            @Override
            public Optional<Path> destino(Window owner, String nombre) {
                return Optional.empty();
            }

            @Override
            public Optional<Path> origen(Window owner) {
                return Optional.of(respaldo);
            }
        };
        var accion = new RespaldoAccion(dir.resolve("sigebox.db"), dialogos).restaurando(db, trabajo -> {
            throw Respaldo.vueltaSinComprobar("No se sabe qué base quedó.", null);
        }, olvidos::incrementAndGet);
        var estado = FxTest.onFx(() -> {
            accion.restaurarBoton().fire();
            return accion.estado();
        });
        var limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (!FxTest.onFx(() -> textos(estado)).contains("No se sabe qué base quedó.")) {
            assertTrue(System.nanoTime() < limite, "sale el aviso: " + FxTest.onFx(() -> textos(estado)));
            Thread.sleep(20);
        }
        assertEquals(1, olvidos.get(), "también se olvida lo de la base anterior");
    }
}
