package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.theme.ModalTest.abrirYActuar;
import static com.sigebox.central.ui.theme.ModalTest.modalAbierto;
import static com.sigebox.central.ui.theme.ModalTest.ventanas;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.theme.FxTest;
import java.util.List;
import java.util.Optional;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** DSK-115: mover de lugar y el resultado en papel se abren como modal en la misma ventana. */
class ModalesTorneoTest {

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    private static Stage ventana() throws Exception {
        return FxTest.onFx(() -> {
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            raiz.setCenter(new Label("Llave de la división"));
            var st = new Stage();
            st.setScene(new Scene(raiz, 1100, 700));
            st.show();
            return st;
        });
    }

    @Test
    void moverLugarAbreUnModalEnLaMismaVentana() throws Exception {
        var st = ventana();
        try {
            int antes = FxTest.onFx(() -> ventanas());
            var d = new MoverLugarDialog(List.of("Lugar 1 · Ana Ficticia", "Lugar 2 · Berta Ficticia"));
            Optional<MoverLugarDialog.Movimiento> r = abrirYActuar(() -> MoverLugarDialog.mostrar(d), () -> {
                assertEquals(antes, ventanas(), "mover de lugar no debe abrir una ventana aparte");
                assertTrue(modalAbierto(st.getScene()), "mover de lugar debe abrir un modal");
            });
            assertEquals(Optional.empty(), r, "al cancelar no hay movimiento");
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void alCancelarMoverLugarNoHayMovimientoAunqueYaEstenElegidos() throws Exception {
        var st = ventana();
        try {
            var d = new MoverLugarDialog(List.of("Lugar 1 · Ana Ficticia", "Lugar 2 · Berta Ficticia"));
            d.elegir(1, 2);
            d.motivo("Error de captura ficticio");
            Optional<MoverLugarDialog.Movimiento> r = abrirYActuar(() -> MoverLugarDialog.mostrar(d), () -> {
                assertTrue(modalAbierto(st.getScene()), "mover de lugar debe abrir un modal");
            });
            assertEquals(Optional.empty(), r, "cancelar no mueve, aunque los lugares y el motivo estén escritos");
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void alCancelarElResultadoEnPapelNoSeGuardaAunqueEstaCompleto() throws Exception {
        var st = ventana();
        try {
            var d = new ResultadoPapelDialog("Ana Ficticia", "Bea Ficticia", 3);
            d.ganador(com.sigebox.core.torneo.ResultadoCombate.Ganador.ROJA);
            d.metodo(com.sigebox.core.torneo.Metodo.WP);
            d.votos("3:2");
            var r = abrirYActuar(() -> ResultadoPapelDialog.capturar(d), () -> {
                assertTrue(modalAbierto(st.getScene()), "el resultado en papel debe abrir un modal");
            });
            assertEquals(Optional.empty(), r, "cancelar no guarda, aunque el resultado esté completo");
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void resultadoEnPapelAbreUnModalEnLaMismaVentana() throws Exception {
        var st = ventana();
        try {
            int antes = FxTest.onFx(() -> ventanas());
            var r = abrirYActuar(() -> ResultadoPapelDialog.mostrar("Ana Ficticia", "Bea Ficticia", 3), () -> {
                assertEquals(antes, ventanas(), "el resultado en papel no debe abrir una ventana aparte");
                assertTrue(modalAbierto(st.getScene()), "el resultado en papel debe abrir un modal");
            });
            assertEquals(Optional.empty(), r, "al cancelar no hay resultado");
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }
}
