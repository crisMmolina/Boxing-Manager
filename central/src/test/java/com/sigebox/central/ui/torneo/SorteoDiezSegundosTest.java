package com.sigebox.central.ui.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** DSK-120: cada pelea del sorteo tarda 10 s; el acomodo se ve igual que en DSK-114, solo más lento. */
class SorteoDiezSegundosTest {

    @Test
    void cadaPeleaTardaDiezSegundos() {
        assertEquals(10_000, SorteoAnimacion.PELEA_MS, 1e-9);
        for (int cruces : new int[] {1, 2, 4, 8, 16, 32, 64}) {
            assertEquals(cruces * 10_000.0, SorteoAnimacion.duracionMs(cruces), 1e-6, cruces + " cruces");
        }
        assertEquals(0.0, SorteoAnimacion.duracionMs(0), 1e-9, "sin cruces no hay animación");
    }

    /** Las fases de DSK-114 en una pelea de 4 s, como fracción de la pelea: el mismo ritmo, estirado a 10 s. */
    @Test
    void lasFasesConservanSuProporcion() {
        double p = SorteoAnimacion.PELEA_MS;
        assertEquals(800.0 / 4000, SorteoAnimacion.ACERCAR_MS / p, 1e-9, "acercar la cámara");
        assertEquals(600.0 / 4000, SorteoAnimacion.VIAJE_MS / p, 1e-9, "viaje de cada nombre");
        assertEquals(800.0 / 4000, SorteoAnimacion.PRIMER_NOMBRE / p, 1e-9, "llega el primer nombre");
        assertEquals(1400.0 / 4000, SorteoAnimacion.SEGUNDO_NOMBRE / p, 1e-9, "llega el segundo nombre");
        assertEquals(2200.0 / 4000, SorteoAnimacion.CRUCE_INICIO / p, 1e-9, "se forma el cruce");
        assertEquals(400.0 / 4000, SorteoAnimacion.CRUCE_MS / p, 1e-9, "lo que tarda el cruce");
    }
}
