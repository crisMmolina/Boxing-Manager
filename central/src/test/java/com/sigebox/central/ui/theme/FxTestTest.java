package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.Test;

/** QA-010: lo que falla dentro de {@link FxTest#onFx} hace fallar la prueba que lo llama. */
class FxTestTest {

    @Test
    void unaAsercionQueFallaDentroDeOnFxSeRelanza() {
        var error = assertThrows(AssertionError.class, () -> FxTest.onFx(() -> {
            assertTrue(false, "dentro de onFx");
            return null;
        }));

        assertTrue(error.getMessage().contains("dentro de onFx"), error.getMessage());
    }

    @Test
    void cualquierOtroErrorDentroDeOnFxSeRelanza() {
        assertThrows(StackOverflowError.class, () -> FxTest.onFx(() -> {
            throw new StackOverflowError();
        }));
    }

    @Test
    void unaExcepcionDentroDeOnFxSeRelanzaComoAntes() {
        var error = assertThrows(IOException.class, () -> FxTest.onFx(() -> {
            throw new IOException("sin disco");
        }));

        assertEquals("sin disco", error.getMessage());
    }

    @Test
    void onFxDevuelveElValorDelTrabajo() throws Exception {
        assertEquals("listo", FxTest.onFx(() -> "listo"));
    }
}
