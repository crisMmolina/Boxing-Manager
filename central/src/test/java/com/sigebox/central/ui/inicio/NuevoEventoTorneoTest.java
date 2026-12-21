package com.sigebox.central.ui.inicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Stepper;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-092 (spec 012 §E): «Nuevo evento» pide solo nombre, fecha, rounds y jueces; crea el evento sin cartelera (las
 * peleas salen de las llaves) y lleva a Evento.
 */
class NuevoEventoTorneoTest {

    @TempDir
    Path dir;

    private Database db;
    private FuncionService funciones;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        funciones = new FuncionService(db, new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 21)));
    }

    @AfterEach
    void close() {
        db.close();
    }

    private static List<Node> all(Node root) {
        var out = new ArrayList<Node>();
        out.add(root);
        if (root instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(all(c)));
        }
        return out;
    }

    private int filasDeCartelera() {
        return db.inTransaction(c -> {
            try (var st = c.createStatement(); var rs = st.executeQuery("SELECT COUNT(*) FROM funcion_card")) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        });
    }

    @Test
    void nuevoEventoPideNombreFechaRoundsYJuecesYCreaSinCartelera() throws Exception {
        var screens = new Screens<Node>();
        var went = new ArrayList<String>();
        InicioScreen.register(screens, new InicioQuery(db, funciones), funciones, went::add);
        FxTest.onFx(() -> {
            var root = screens.show(NuevoEventoScreen.ID);
            var labels = all(root).stream().filter(n -> n instanceof Label l && l.getLabelFor() != null)
                    .map(Label.class::cast).toList();
            assertEquals(List.of("Nombre (opcional)", "Fecha", "Rounds por pelea", "Jueces"),
                    labels.stream().map(Label::getText).toList());
            assertTrue(all(root).stream().noneMatch(n -> n instanceof Label l && l.getText() != null
                    && l.getText().contains("Número de peleas")), "no pide número de peleas");
            assertEquals(2, all(root).stream().filter(n -> n instanceof Stepper).count(), "solo rounds y jueces");
            ((TextField) labels.get(0).getLabelFor()).setText("Copa inventada");
            ((DatePicker) labels.get(1).getLabelFor()).setValue(LocalDate.of(2026, 12, 20));
            ((Stepper) labels.get(2).getLabelFor()).setValue(3);
            ((Stepper) labels.get(3).getLabelFor()).setValue(5);
            all(root).stream().filter(n -> n instanceof Button b && "Crear evento".equals(b.getText()))
                    .map(Button.class::cast).findFirst().orElseThrow().fire();
            return null;
        });
        assertEquals(List.of(FuncionScreen.ID), went, "lleva a Evento");
        var eventos = new InicioQuery(db, funciones).eventos();
        assertEquals(1, eventos.size());
        var f = funciones.funcion(eventos.get(0).id());
        assertEquals("Copa inventada", f.nombre());
        assertEquals("2026-12-20", f.fecha());
        assertEquals(List.of(3, 5), List.of(f.baseRounds(), f.baseJueces()));
        assertEquals(0, filasDeCartelera(), "crear un evento nuevo no deja filas en funcion_card");
        assertTrue(funciones.cartelera(f.id()).isEmpty());
    }
}
