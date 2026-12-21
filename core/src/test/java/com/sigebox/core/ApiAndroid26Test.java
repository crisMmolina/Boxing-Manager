package com.sigebox.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Guarda de API 26: {@code core/src/main} corre en Android 8 (CLAUDE.md, §Constraints), así que no puede usar APIs de
 * Java 9 a 17. El build compila con {@code release 17} y no lo nota; esta prueba sí. Recorre el código (sin comentarios
 * ni literales de texto) y falla nombrando archivo y línea.
 */
class ApiAndroid26Test {

    private static final Path RAIZ = Path.of("src", "main", "java");

    /** Las APIs prohibidas, cada una con su patrón sobre el código ya limpio de comentarios y literales. */
    private static final String[][] PROHIBIDAS = {
        {"List.of", "\\bList\\.of\\b"},
        {"List.copyOf", "\\bList\\.copyOf\\b"},
        {"Set.of", "\\bSet\\.of\\b"},
        {"Set.copyOf", "\\bSet\\.copyOf\\b"},
        {"Map.of", "\\bMap\\.of\\b"},
        {"Map.copyOf", "\\bMap\\.copyOf\\b"},
        {"Map.entry", "\\bMap\\.entry\\b"},
        // Stream.toList() (Java 16). Collectors.toList() sí existe en API 26 y es el reemplazo: no se marca.
        {".toList()", "(?<!Collectors)\\.toList\\(\\)"},
        {".isBlank()", "\\.isBlank\\(\\)"},
        {".strip()", "\\.strip\\(\\)"},
        {".repeat(", "\\.repeat\\("},
        {"HexFormat", "\\bHexFormat\\b"},
    };

    @Test
    void coreMainNoUsaAPIsPosterioresAAndroid8() throws IOException {
        // Antes de confiar en la prueba: el limpiador debe ignorar comentarios y literales, y dejar el código.
        String muestra = "int a = 1; // List.of(x)\n/* HexFormat */ String s = \"List.copyOf\"; Set.of();\n";
        String limpio = sinComentariosNiLiterales(muestra);
        assertTrue(!limpio.contains("List.of") && !limpio.contains("HexFormat") && !limpio.contains("copyOf"),
                () -> "el limpiador deja comentarios o literales: " + limpio);
        assertTrue(limpio.contains("Set.of();"), () -> "el limpiador borra código: " + limpio);

        assertTrue(Files.isDirectory(RAIZ), () -> "no existe " + RAIZ.toAbsolutePath());
        List<Path> archivos = new ArrayList<>();
        try (Stream<Path> recorrido = Files.walk(RAIZ)) {
            recorrido.filter(p -> p.toString().endsWith(".java") && Files.isRegularFile(p)).sorted()
                    .forEach(archivos::add);
        }
        assertTrue(archivos.size() > 0, () -> "no hay fuentes Java en " + RAIZ.toAbsolutePath());

        List<String> hallazgos = new ArrayList<>();
        for (Path archivo : archivos) {
            String fuente = new String(Files.readAllBytes(archivo), StandardCharsets.UTF_8);
            String[] lineas = sinComentariosNiLiterales(fuente).split("\n", -1);
            String[] originales = fuente.split("\n", -1);
            for (int i = 0; i < lineas.length; i++) {
                for (String[] prohibida : PROHIBIDAS) {
                    Matcher m = Pattern.compile(prohibida[1]).matcher(lineas[i]);
                    if (m.find()) {
                        hallazgos.add(archivo.toString().replace('\\', '/') + ":" + (i + 1) + " usa " + prohibida[0]
                                + " → " + originales[i].trim());
                    }
                }
            }
        }
        assertTrue(hallazgos.isEmpty(),
                () -> "APIs que no existen en Android 8 (API 26), en core/src/main:\n" + String.join("\n", hallazgos));
    }

    /**
     * Reemplaza por espacios los comentarios ({@code //}, {@code /* *}{@code /}) y el contenido de los literales de
     * cadena y de carácter, conservando los saltos de línea, para que el número de línea siga siendo el real. No
     * soporta bloques de texto ({@code """}): el proyecto no los usa.
     */
    static String sinComentariosNiLiterales(String fuente) {
        StringBuilder out = new StringBuilder(fuente.length());
        int i = 0;
        int n = fuente.length();
        while (i < n) {
            char c = fuente.charAt(i);
            char siguiente = i + 1 < n ? fuente.charAt(i + 1) : '\0';
            if (c == '/' && siguiente == '/') {
                while (i < n && fuente.charAt(i) != '\n') {
                    out.append(' ');
                    i++;
                }
            } else if (c == '/' && siguiente == '*') {
                out.append("  ");
                i += 2;
                while (i < n && !(fuente.charAt(i) == '*' && i + 1 < n && fuente.charAt(i + 1) == '/')) {
                    out.append(fuente.charAt(i) == '\n' ? '\n' : ' ');
                    i++;
                }
                if (i < n) {
                    out.append("  ");
                    i += 2;
                }
            } else if (c == '"' || c == '\'') {
                out.append(c);
                i++;
                while (i < n && fuente.charAt(i) != c && fuente.charAt(i) != '\n') {
                    if (fuente.charAt(i) == '\\' && i + 1 < n) {
                        out.append("  ");
                        i += 2;
                    } else {
                        out.append(' ');
                        i++;
                    }
                }
                if (i < n && fuente.charAt(i) == c) {
                    out.append(c);
                    i++;
                }
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }
}
