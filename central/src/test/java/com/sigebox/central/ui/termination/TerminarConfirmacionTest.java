package com.sigebox.central.ui.termination;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sigebox.central.ui.theme.FxTest;
import java.util.List;
import javafx.scene.control.ButtonType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** DSK-058: terminar la pelea se confirma con «Terminar pelea» / «Volver». */
class TerminarConfirmacionTest {

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @Test
    void laConfirmacionDeTerminarDiceTerminarPeleaYVolver() throws Exception {
        var alert = FxTest.onFx(() -> TerminationScreen.confirmacion("¿Terminar la pelea por nocaut en el round 2?"));
        assertEquals(List.of("Volver", "Terminar pelea"),
                FxTest.onFx(() -> alert.getButtonTypes().stream().map(ButtonType::getText).toList()));
    }

    @Test
    void laPalabraDeTerminarDiceTerminarPeleaYVolver() throws Exception {
        var dialog = FxTest.onFx(TerminationScreen::palabraTerminar);
        assertEquals(List.of("Volver", "Terminar pelea"),
                FxTest.onFx(() -> dialog.getDialogPane().getButtonTypes().stream().map(ButtonType::getText).toList()));
    }
}
