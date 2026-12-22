package com.sigebox.central.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * QA-015: recorrido v7 de la central. Con {@code SIGEBOX_SCREENSHOTS=<carpeta>} guarda una captura por pantalla de
 * {@code referencias/box-central-laptop.pdf} y {@code torneo.pdf}, más la marca de la barra, en claro y oscuro.
 * Sin la variable, el recorrido se salta sin fallar.
 */
class V7Recorrido {

    static final String VARIABLE = "SIGEBOX_SCREENSHOTS";

    /** Carpeta que usa la variable cuando no está puesta: el recorrido no debe escribir nada en ella. */
    static final Path SIN_VARIABLE = Path.of("..", ".uak-shots", "QA-015");

    /** Una captura por página de referencia, en claro y oscuro; la marca y Resultado a 1100 × 700 van aparte. */
    static final List<String> ESPERADAS = Stream.of(
                    "central-p1-eventos", "central-p2-evento", "central-p3-jueces", "central-p4-en-vivo",
                    "central-p5-resultado", "torneo-p1-divisiones", "torneo-p2-llave", "torneo-p3-sesiones",
                    "marca-barra", "central-p5-resultado-1100x700")
            .flatMap(base -> Stream.of(base + "-claro.png", base + "-oscuro.png"))
            .toList();

    @Test
    @EnabledIfEnvironmentVariable(named = VARIABLE, matches = ".+")
    void elRecorridoDeLaCentralGuardaOchoPantallas() throws Exception {
        var out = carpetaDesde(System.getenv(VARIABLE));
        var escritas = recorrer(out);
        assertEquals(ESPERADAS.stream().sorted().toList(), escritas.stream().sorted().toList(), "capturas escritas");
        for (var nombre : escritas) {
            assertTrue(Files.size(out.resolve(nombre)) > 0, nombre);
        }
    }

    @Test
    void sinLaVariableSeSalta() throws Exception {
        var antes = listado(SIN_VARIABLE);
        assertNull(carpetaDesde(null));
        assertEquals(List.of(), recorrer(carpetaDesde(null)));
        assertEquals(antes, listado(SIN_VARIABLE));
    }

    /** La carpeta de la variable, o {@code null} si no está puesta o está vacía. */
    static Path carpetaDesde(String valor) {
        return Path.of("sin-implementar");
    }

    /** Escribe el recorrido en {@code out} y devuelve los nombres escritos; vacío si {@code out} es {@code null}. */
    static List<String> recorrer(Path out) throws IOException {
        return List.of("sin-implementar");
    }

    private static List<String> listado(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }
}
