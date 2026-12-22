package com.sigebox.central.ui.termination;

import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.aceptar;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.boton;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.encadenar;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.modalDeArriba;
import static com.sigebox.central.ui.rounds.ModalesEnVivoTest.ventanaDeLaApp;
import static com.sigebox.central.ui.theme.ModalTest.modalAbierto;
import static com.sigebox.central.ui.theme.ModalTest.ventanas;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.service.TerminationService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import java.util.Arrays;
import java.util.Optional;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** DSK-116: terminar la pelea pide el motivo y confirma en modales de la misma ventana. */
class ModalesTerminarTest {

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

    /** Un motivo sin esquina ganadora y sin texto («Sin decisión» u otro así). */
    private static MotivoTerminacion sinEsquina() {
        return Arrays.stream(MotivoTerminacion.values())
                .filter(m -> m != MotivoTerminacion.OTRO && !TerminationService.requiresCorner(m)).findFirst()
                .orElseThrow();
    }

    @Test
    void terminarLaPeleaConfirmaEnUnModalDeLaMismaVentana() throws Exception {
        var escena = ventana.getScene();
        int antes = FxTest.onFx(() -> ventanas());
        var motivo = sinEsquina();
        var punto = new TerminationService.Punto(2, "1:30");
        Optional<TerminarEnVivo.Eleccion> r = encadenar(escena, () -> TerminarEnVivo.DIALOGS.ask(ventana, punto),
                s -> {
                    assertEquals(antes, ventanas(), "el motivo no abre una ventana aparte");
                    assertTrue(modalAbierto(s), "el motivo es un modal de la misma ventana");
                    @SuppressWarnings("unchecked")
                    var combo = (ComboBox<MotivoTerminacion>) modalDeArriba(s).lookup(".combo-box");
                    combo.setValue(motivo);
                    aceptar(s);
                },
                s -> {
                    assertEquals(antes, ventanas(), "la confirmación no abre una ventana aparte");
                    // Modo seguro: la confirmación empieza en «Volver», no en «Terminar pelea».
                    var foco = assertInstanceOf(Button.class, s.getFocusOwner());
                    assertEquals("Volver", foco.getText(), "el foco empieza en la opción segura");
                    aceptar(s);
                });
        assertEquals(Optional.of(new TerminarEnVivo.Eleccion(motivo, null, null)), r,
                "quien llama recibe el motivo elegido, como antes");

        Optional<TerminarEnVivo.Eleccion> vuelve = encadenar(escena, () -> TerminarEnVivo.DIALOGS.ask(ventana, punto),
                s -> {
                    @SuppressWarnings("unchecked")
                    var combo = (ComboBox<MotivoTerminacion>) modalDeArriba(s).lookup(".combo-box");
                    combo.setValue(motivo);
                    aceptar(s);
                },
                s -> boton(s, "Volver").fire());
        assertEquals(Optional.empty(), vuelve, "con «Volver» no se termina");
    }

    @Test
    void laPantallaDeTerminarConfirmaEnModales() throws Exception {
        var escena = ventana.getScene();
        int antes = FxTest.onFx(() -> ventanas());
        Optional<String> palabra = encadenar(escena, () -> TerminationScreen.confirmarTerminar("¿Terminar la pelea?"),
                s -> {
                    assertEquals(antes, ventanas());
                    assertEquals("Volver", ((Button) s.getFocusOwner()).getText());
                    aceptar(s);
                },
                s -> {
                    ((javafx.scene.control.TextField) modalDeArriba(s).lookup(".text-field"))
                            .setText(TerminationService.CONFIRM_WORD);
                    aceptar(s);
                });
        assertEquals(Optional.of(TerminationService.CONFIRM_WORD), palabra);
    }
}
