package com.sigebox.juez.ui;

import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.test.core.app.ApplicationProvider;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * AND-044 (spec 013, docs/design/v7.md §2.3): cada par de color v7 que usa una pantalla pasa AA en claro y en
 * oscuro (texto 4,5:1; bordes, franjas e íconos 3:1). Una tarea que agrega un par lo agrega aquí y a la guía.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class ContrastV7Test {

    private static final double TEXT = 4.5;
    private static final double UI = 3.0;

    /** §2.3, filas de tipo «texto». */
    private static final String[][] TEXT_PAIRS = {
        {"v7_texto", "v7_fondo"}, {"v7_texto", "v7_superficie"},
        {"v7_texto_2", "v7_fondo"}, {"v7_texto_2", "v7_superficie"},
        {"v7_sobre", "v7_marino"}, {"v7_sobre", "v7_rojo_accion"}, {"v7_sobre", "v7_azul_accion"},
        {"v7_rojo_esquina", "v7_superficie"}, {"v7_azul_esquina", "v7_superficie"},
        {"v7_rojo_esquina", "v7_fondo"}, {"v7_azul_esquina", "v7_fondo"},
        {"v7_rojo_esquina", "v7_rojo_suave"}, {"v7_azul_esquina", "v7_azul_suave"},
        {"v7_verde", "v7_verde_suave"}, {"v7_ambar", "v7_ambar_suave"}, {"v7_gris", "v7_gris_suave"},
        {"v7_sobre_cabecera", "v7_cabecera"}, {"v7_sobre_cabecera_2", "v7_cabecera"},
    };

    /** §2.3, filas de tipo «UI». */
    private static final String[][] UI_PAIRS = {
        {"v7_campo", "v7_superficie"},
        {"v7_rojo_esquina", "v7_superficie"}, {"v7_azul_esquina", "v7_superficie"},
        {"v7_verde", "v7_verde_suave"}, {"v7_ambar", "v7_ambar_suave"}, {"v7_gris", "v7_gris_suave"},
    };

    private static int color(Context context, String name, List<String> failures) {
        int id = context.getResources().getIdentifier(name, "color", context.getPackageName());
        if (id == 0) {
            failures.add("falta el token " + name);
            return 0;
        }
        return ContextCompat.getColor(context, id);
    }

    private static void collect(String[][] pairs, double minimum, List<String> failures) {
        Context context = ApplicationProvider.getApplicationContext();
        for (String[] pair : pairs) {
            int before = failures.size();
            int fg = color(context, pair[0], failures);
            int bg = color(context, pair[1], failures);
            if (failures.size() > before) {
                continue;
            }
            double ratio = ColorUtils.calculateContrast(fg, ColorUtils.setAlphaComponent(bg, 255));
            if (ratio < minimum) {
                failures.add(String.format("%s sobre %s: %.2f < %.1f", pair[0], pair[1], ratio, minimum));
            }
        }
    }

    private static void assertAa() {
        List<String> failures = new ArrayList<>();
        collect(TEXT_PAIRS, TEXT, failures);
        collect(UI_PAIRS, UI, failures);
        assertTrue(failures.toString(), failures.isEmpty());
    }

    @Test
    public void cadaParV7QueUsaUnaPantallaCumpleAA() {
        assertAa();
    }

    @Test
    @Config(qualifiers = "+night")
    public void cadaParV7QueUsaUnaPantallaCumpleAAEnOscuro() {
        assertAa();
    }
}
