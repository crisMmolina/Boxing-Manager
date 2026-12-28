package com.sigebox.central.ui.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.FightService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.theme.FxTest;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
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
}
