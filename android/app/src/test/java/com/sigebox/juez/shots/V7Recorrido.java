package com.sigebox.juez.shots;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * QA-015: recorrido v7 del juez. Con {@code SIGEBOX_SCREENSHOTS=<carpeta>} guarda una captura por pantalla de
 * {@code referencias/box-juez-telefono.pdf} (8 páginas), más la marca de la cabecera, en claro y oscuro, a 390 × 844
 * dp. Sin la variable, el recorrido se salta sin fallar.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class V7Recorrido {

    static final String VARIABLE = "SIGEBOX_SCREENSHOTS";

    /** Carpeta que usa la variable cuando no está puesta: el recorrido no debe escribir nada en ella. */
    static final File SIN_VARIABLE = new File("../../.uak-shots/QA-015");

    /** Una captura por página de referencia, en claro y oscuro, más la marca de la cabecera. */
    static final List<String> ESPERADAS = Stream.of(
                    "juez-p1-antes-de-empezar", "juez-p2-unirme", "juez-p3-esperando", "juez-p4-puntuar",
                    "juez-p5-tu-tarjeta", "juez-p6-round-tardio", "juez-p7-desempate",
                    "juez-p8-espera-siguiente-pelea", "marca-cabecera")
            .flatMap(base -> Stream.of(base + "-claro.png", base + "-oscuro.png"))
            .collect(Collectors.toList());

    @Test
    public void elRecorridoDelJuezGuardaOchoPantallas() throws Exception {
        String dir = System.getenv(VARIABLE);
        assumeTrue("solo con " + VARIABLE, dir != null && !dir.isEmpty());
        File out = carpetaDesde(dir);
        List<String> escritas = recorrer(out);
        assertEquals("capturas escritas",
                ESPERADAS.stream().sorted().collect(Collectors.toList()),
                escritas.stream().sorted().collect(Collectors.toList()));
        for (String nombre : escritas) {
            assertTrue(nombre, new File(out, nombre).length() > 0);
        }
    }

    @Test
    public void sinLaVariableSeSalta() throws Exception {
        List<String> antes = listado(SIN_VARIABLE);
        assertNull(carpetaDesde(null));
        assertEquals(Collections.emptyList(), recorrer(carpetaDesde(null)));
        assertEquals(antes, listado(SIN_VARIABLE));
    }

    /** La carpeta de la variable, o {@code null} si no está puesta o está vacía. */
    static File carpetaDesde(String valor) {
        return new File("sin-implementar");
    }

    /** Escribe el recorrido en {@code out} y devuelve los nombres escritos; vacío si {@code out} es {@code null}. */
    static List<String> recorrer(File out) throws IOException {
        return Arrays.asList("sin-implementar");
    }

    private static List<String> listado(File dir) {
        String[] nombres = dir.list();
        if (nombres == null) {
            return Collections.emptyList();
        }
        return Arrays.stream(nombres).sorted().collect(Collectors.toList());
    }
}
