package com.sigebox.central.ui.result;

import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.aceptar;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.boton;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.encadenar;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.tecla;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.ventanaDeLaApp;
import static com.sigebox.central.ui.theme.ModalTest.modalAbierto;
import static com.sigebox.central.ui.theme.ModalTest.ventanas;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import java.util.List;
import java.util.function.Supplier;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * DSK-116: «Cerrar pelea» y el desempate confirman en un modal de la misma ventana, en modo seguro: el foco empieza
 * en la opción segura, Enter no acepta y cancelar no sella (DSK-057).
 */
class ModalesResultadoTest {

    private static final ResultStepScreen.Sellado SELLADO = new ResultStepScreen.Sellado(7,
            new Pelea("pelea-ficticia", "Ana Ficticia", "Berta Ficticia", 3, 3, EstadoPelea.TERMINADA, "2026-12-22"),
            List.of(1, 2, 3), List.of());

    private Stage ventana;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrirVentana() throws Exception {
        ventana = ventanaDeLaApp();
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void cerrarVentana() throws Exception {
        FxTest.onFx(() -> {
            ventana.close();
            Theme.setReducedMotion(null);
            return null;
        });
    }

    /** Abre {@code abrir}, comprueba que es un modal seguro de la misma ventana y responde con la opción segura. */
    private boolean cancelaConLaOpcionSegura(Supplier<Boolean> abrir, String segura) throws Exception {
        var escena = ventana.getScene();
        int antes = FxTest.onFx(() -> ventanas());
        return encadenar(escena, abrir, s -> {
            assertEquals(antes, ventanas(), "no abre una ventana aparte");
            assertTrue(modalAbierto(s), "es un modal de la misma ventana");
            var foco = assertInstanceOf(Button.class, s.getFocusOwner(), "el foco empieza en un botón");
            assertEquals(segura, foco.getText(), "el foco empieza en la opción segura");
            boton(s, segura).fire();
        });
    }

    /** Enter, con el foco donde lo deja el modal, no acepta: si el modal sigue abierto se elige la opción segura. */
    private boolean pulsaEnter(Supplier<Boolean> abrir, String segura) throws Exception {
        return encadenar(ventana.getScene(), abrir, s -> {
            tecla(s, KeyCode.ENTER);
            if (modalAbierto(s)) {
                boton(s, segura).fire();
            }
        });
    }

    private boolean acepta(Supplier<Boolean> abrir) throws Exception {
        return encadenar(ventana.getScene(), abrir, (Scene s) -> aceptar(s));
    }

    @Test
    void cerrarLaPeleaEsUnModalSeguroDeLaMismaVentana() throws Exception {
        Supplier<Boolean> cerrar = () -> ResultStepScreen.DIALOGS.confirma(ventana, SELLADO);
        assertFalse(cancelaConLaOpcionSegura(cerrar, "Seguir revisando"), "«Seguir revisando» no sella");
        assertFalse(pulsaEnter(cerrar, "Seguir revisando"), "Enter no sella la pelea");
        assertTrue(acepta(cerrar), "«Cerrar pelea 7» sella");
    }

    @Test
    void elDesempateConfirmaEnUnModalSeguroDeLaMismaVentana() throws Exception {
        Supplier<Boolean> desempate = () -> DesempatePanel.DIALOGO.confirma(ventana,
                "La suma total empata. ¿Dar el desempate a Roja?", "Dar el desempate a Roja", "Volver");
        assertFalse(cancelaConLaOpcionSegura(desempate, "Volver"), "«Volver» no decide el desempate");
        assertFalse(pulsaEnter(desempate, "Volver"), "Enter no decide el desempate");
        assertTrue(acepta(desempate), "la acción decide el desempate");
    }
}
