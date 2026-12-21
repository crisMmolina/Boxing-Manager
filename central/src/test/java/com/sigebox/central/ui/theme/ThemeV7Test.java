package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;
import javafx.css.CssParser;
import javafx.scene.Scene;
import javafx.scene.layout.HBox;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import org.junit.jupiter.api.Test;

/**
 * DSK-099 · Tokens v7 «Rojo, blanco y azul» (docs/design/v7.md): los {@code -sg7-*} se agregan a los temas sin tocar
 * los de v4/v5, las hojas v7 entran por {@code app.css}, el rojo y el azul solo pintan su esquina (y el rojo la acción
 * principal), Montserrat va empaquetada con su OFL y {@link Cifra} da el mismo ancho a cada cifra.
 */
class ThemeV7Test {

    /** Guía v7; las pruebas leen sus tablas para que el CSS no se separe de ella. */
    static final Path GUIA = Path.of("..", "docs", "design", "v7.md");

    static final String DIR = "/com/sigebox/central/";

    /** Hojas de pantalla v7: se crean vacías aquí y cada tarea de pantalla (DSK-100 a DSK-110) es dueña de la suya. */
    static final List<String> PANTALLAS = List.of("v7-shell.css", "v7-inicio.css", "v7-evento.css", "v7-jueces.css",
            "v7-envivo.css", "v7-resultado.css", "v7-divisiones.css", "v7-llave.css", "v7-sesiones.css");

    private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}\\b");
    private static final Pattern CODE = Pattern.compile("`([^`]+)`");
    private static final Pattern LITERAL = Pattern.compile("#[0-9A-Fa-f]{3,8}\\b|rgba?\\(|hsla?\\(");
    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^}]*)\\}");

    static List<String> hojasV7() {
        var out = new ArrayList<String>();
        out.add("v7.css");
        out.addAll(PANTALLAS);
        return out;
    }

    /** Filas de la tabla que sigue al encabezado (o línea) {@code inicio} de la guía, hasta el siguiente encabezado. */
    static List<String[]> tabla(String inicio, String fin) throws IOException {
        var rows = new ArrayList<String[]>();
        var dentro = false;
        for (var line : Files.readAllLines(GUIA, StandardCharsets.UTF_8)) {
            if (line.startsWith(inicio)) {
                dentro = true;
            } else if (dentro && (line.startsWith("#") || (fin != null && line.startsWith(fin)))) {
                break;
            } else if (dentro && line.startsWith("|") && !line.startsWith("|---")) {
                rows.add(line.substring(1).split("\\|"));
            }
        }
        assertFalse(rows.isEmpty(), "la guía no tiene la tabla de " + inicio);
        rows.remove(0); // encabezado de la tabla
        return rows;
    }

    /** Tokens {@code -sg7-*} de la guía §2.1 en un tema ({@code columna} 3 = claro, 4 = oscuro). */
    static Map<String, String> tokensDeLaGuia(int columna) throws IOException {
        var out = new LinkedHashMap<String, String>();
        for (var row : tabla("### 2.1 Tokens", null)) {
            var css = CODE.matcher(row[2]).results().map(m -> m.group(1)).findFirst().orElseThrow();
            var hex = HEX.matcher(row[columna]).results().map(m -> m.group()).findFirst().orElseThrow();
            out.put(css, hex.toUpperCase());
        }
        return out;
    }

    /** Valor de cada token {@code -sg7-*} definido en una hoja de tema. */
    static Map<String, String> coloresV7(String css) {
        var out = new LinkedHashMap<String, String>();
        Pattern.compile("(-sg7-[a-z0-9-]+):\\s*(#[0-9A-Fa-f]{6})\\s*;").matcher(css).results()
                .forEach(m -> out.put(m.group(1), m.group(2).toUpperCase()));
        return out;
    }

    /** Nombre CSS de un token de la tabla §2.3 ({@code rojo-acción} → {@code -sg7-rojo-accion}). */
    static String nombreCss(String token) {
        var sinAcentos = Normalizer.normalize(token.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return "-sg7-" + sinAcentos;
    }

    /** Pares [primer plano, fondo, tipo] de la tabla §2.3 de un tema ({@code **Claro**} u {@code **Oscuro**}). */
    static List<String[]> paresDeLaGuia(String tema, String siguiente) throws IOException {
        var out = new ArrayList<String[]>();
        for (var row : tabla(tema, siguiente)) {
            var fg = CODE.matcher(row[1]).results().map(m -> m.group(1)).findFirst().orElseThrow();
            var bg = CODE.matcher(row[2]).results().map(m -> m.group(1)).findFirst().orElseThrow();
            out.add(new String[] {nombreCss(fg), nombreCss(bg), row[3].trim()});
        }
        return out;
    }

    static String sinComentarios(String css) {
        return css.replaceAll("(?s)/\\*.*?\\*/", "");
    }

    /** Selectores de las reglas de {@code css} que usan el rojo o el azul fuera de su lugar. */
    static List<String> fueraDeSuEsquina(String css) {
        var out = new ArrayList<String>();
        RULE.matcher(sinComentarios(css)).results().forEach(m -> {
            var selector = m.group(1).trim();
            var cuerpo = m.group(2);
            if (cuerpo.contains("-sg7-rojo") && !selector.contains("red") && !selector.contains(".accion-principal")) {
                out.add("rojo en " + selector);
            }
            if (cuerpo.contains("-sg7-azul") && !selector.contains("blue")) {
                out.add("azul en " + selector);
            }
        });
        return out;
    }

    // ---- Tokens ----

    @Test
    void tokensV7ClaroYOscuroComoLaGuia() throws IOException {
        var claro = tokensDeLaGuia(3);
        var oscuro = tokensDeLaGuia(4);
        assertEquals(23, claro.size(), "la guía §2.1 define 23 tokens v7: " + claro.keySet());
        assertEquals(claro.keySet(), oscuro.keySet());
        assertEquals("#0A1F44", claro.get("-sg7-marino"));
        assertEquals(claro, coloresV7(ThemeTest.read(Theme.Mode.LIGHT.stylesheet())), "light.css");
        assertEquals(oscuro, coloresV7(ThemeTest.read(Theme.Mode.DARK.stylesheet())), "dark.css");
    }

    @Test
    void cadaParV7CumpleAA() throws IOException {
        var porTema = Map.of(
                Theme.Mode.LIGHT, paresDeLaGuia("**Claro**", "**Oscuro**"),
                Theme.Mode.DARK, paresDeLaGuia("**Oscuro**", null));
        assertTrue(porTema.get(Theme.Mode.LIGHT).size() >= 21, "pares claros de §2.3");
        assertTrue(porTema.get(Theme.Mode.DARK).size() >= 21, "pares oscuros de §2.3");
        var fallas = new ArrayList<String>();
        for (var mode : Theme.Mode.values()) {
            var colores = coloresV7(ThemeTest.read(mode.stylesheet()));
            var pares = new ArrayList<>(porTema.get(mode));
            pares.addAll(paresDeLasHojas()); // cada par texto/fondo que pinta una hoja v7 se mide en los dos temas
            for (var p : pares) {
                assertNotNull(colores.get(p[0]), mode + " no define " + p[0]);
                assertNotNull(colores.get(p[1]), mode + " no define " + p[1]);
                double min = p[2].equals("texto") ? 4.5 : 3.0;
                double c = ThemeTest.contrast(colores.get(p[0]), colores.get(p[1]));
                if (c < min) {
                    fallas.add(mode + " " + p[0] + "/" + p[1] + " = " + String.format("%.2f", c) + " < " + min);
                }
            }
        }
        assertTrue(fallas.isEmpty(), fallas.toString());
    }

    /** Pares [texto, fondo, "texto"] de cada regla de las hojas v7 que fija los dos con un token {@code -sg7-}. */
    private static List<String[]> paresDeLasHojas() throws IOException {
        var out = new ArrayList<String[]>();
        var fill = Pattern.compile("-fx-text-fill:\\s*(-sg7-[a-z0-9-]+)\\s*;");
        var fondo = Pattern.compile("-fx-background-color:\\s*(-sg7-[a-z0-9-]+)\\s*;");
        for (var hoja : hojasV7()) {
            RULE.matcher(ThemeTest.read(DIR + hoja)).results().forEach(m -> {
                var f = fill.matcher(m.group(2));
                var b = fondo.matcher(m.group(2));
                if (f.find() && b.find()) {
                    out.add(new String[] {f.group(1), b.group(1), "texto"});
                }
            });
        }
        return out;
    }

    // ---- Hojas ----

    @Test
    void appCssImportaLasHojasV7() throws IOException {
        var app = ThemeTest.read(Theme.STYLESHEET);
        var definidosClaro = coloresV7(ThemeTest.read(Theme.Mode.LIGHT.stylesheet())).keySet();
        var definidosOscuro = coloresV7(ThemeTest.read(Theme.Mode.DARK.stylesheet())).keySet();
        for (var hoja : hojasV7()) {
            assertTrue(app.contains("@import \"" + hoja + "\";"), "app.css no importa " + hoja);
            var css = ThemeTest.read(DIR + hoja);
            var literal = LITERAL.matcher(css);
            assertFalse(literal.find(), hoja + " fija un color; solo usa variables -sg7-");
            assertFalse(css.toLowerCase().contains("italic"), hoja + " pone algo en cursiva");
            assertTrue(Pattern.compile("(-sg7-[a-z0-9-]+):").matcher(css).results().findAny().isEmpty(),
                    hoja + " define tokens; viven en light.css y dark.css");
            var usados = new TreeSet<String>();
            Pattern.compile("(-sg7?-[a-z0-9-]+)\\b").matcher(sinComentarios(css)).results().forEach(m -> usados.add(m.group(1)));
            for (var v : usados) {
                if (v.startsWith("-sg7-")) {
                    assertTrue(definidosClaro.contains(v), "light.css no define " + v + " (" + hoja + ")");
                    assertTrue(definidosOscuro.contains(v), "dark.css no define " + v + " (" + hoja + ")");
                }
            }
            CssParser.errorsProperty().clear();
            var url = Theme.class.getResource(DIR + hoja);
            assertNotNull(url, hoja);
            new CssParser().parse(url);
            assertTrue(CssParser.errorsProperty().isEmpty(), hoja + ": " + CssParser.errorsProperty());
        }
        // Las de pantalla nacen vacías: solo su comentario de cabecera.
        for (var hoja : PANTALLAS) {
            assertTrue(RULE.matcher(ThemeTest.read(DIR + hoja)).results().findAny().isEmpty(), hoja + " nace vacía");
        }
        // La acción principal lleva anillo de foco.
        assertTrue(Pattern.compile("\\.accion-principal:focused\\s*\\{[^}]*-fx-border-color:\\s*-sg7-[a-z0-9-]+")
                .matcher(ThemeTest.read(DIR + "v7.css")).find(), "v7.css: .accion-principal:focused sin anillo de foco");
        assertEquals(2, Theme.stylesheets(Theme.Mode.LIGHT).size(), "Theme.stylesheets no cambia");
    }

    @Test
    void elRojoV7SoloPintaLaEsquinaRojaYLaAccionPrincipal() throws IOException {
        // La regla misma: atrapa el rojo y el azul fuera de su lugar y deja pasar la esquina y la acción principal.
        assertEquals(List.of("rojo en .chip", "azul en .corner-red"), fueraDeSuEsquina(
                ".chip { -fx-background-color: -sg7-rojo-suave; }\n"
                        + ".corner-red { -fx-text-fill: -sg7-rojo-esquina; -fx-border-color: -sg7-azul-esquina; }\n"
                        + ".corner-blue .cifra { -fx-text-fill: -sg7-azul-esquina; }\n"
                        + ".accion-principal { -fx-background-color: -sg7-rojo-accion; }"));
        var usos = 0;
        for (var hoja : hojasV7()) {
            var css = ThemeTest.read(DIR + hoja);
            usos += Pattern.compile("-sg7-(rojo|azul)").matcher(sinComentarios(css)).results().count();
            assertEquals(List.of(), fueraDeSuEsquina(css), hoja);
        }
        assertTrue(usos > 0, "v7.css usa el rojo de la acción principal");
    }

    // ---- Fuentes ----

    @Test
    void montserratYSuLicenciaVanIncluidas() throws Exception {
        for (var font : List.of("Montserrat-ExtraBold.ttf", "Montserrat-Medium.ttf")) {
            assertTrue(Theme.FONTS.contains(font), "Theme.FONTS sin " + font);
            try (var in = Theme.class.getResourceAsStream(Theme.FONT_DIR + font)) {
                assertNotNull(in, font);
                assertTrue(in.readAllBytes().length > 50_000, font);
            }
        }
        var ofl = ThemeTest.read(Theme.FONT_DIR + "Montserrat-OFL.txt");
        assertTrue(ofl.contains("SIL Open Font License"), "Montserrat-OFL.txt");
        assertTrue(ofl.contains("Montserrat"), "Montserrat-OFL.txt");
        FxTest.start();
        var familias = FxTest.onFx(Theme::loadFonts);
        assertTrue(familias.contains(Cifra.FAMILIA), familias.toString());
        assertTrue(Font.getFamilies().contains("Montserrat Medium") || Font.getFamilies().contains("Montserrat"),
                Font.getFamilies().toString());
    }

    @Test
    void cadaCifraOcupaElMismoAncho() throws Exception {
        FxTest.start();
        var anchos = FxTest.onFx(() -> {
            Theme.loadFonts();
            var font = Font.font(Cifra.FAMILIA, 44);
            assertEquals(Cifra.FAMILIA, font.getFamily(), "Montserrat ExtraBold cargada");
            // Sin la celda, Montserrat dibuja «1» más angosto que «8»: la prueba mide algo.
            assertNotEquals(new Text("1") {{ setFont(font); }}.getLayoutBounds().getWidth(),
                    new Text("8") {{ setFont(font); }}.getLayoutBounds().getWidth(), 0.5);
            var uno = new Cifra("1", 44);
            var ocho = new Cifra("8", 44);
            var once = new Cifra("11", 44);
            var ochenta = new Cifra("88", 44);
            var root = new HBox(uno, ocho, once, ochenta);
            Theme.apply(new Scene(root));
            root.applyCss();
            root.layout();
            uno.setText("8");
            uno.setText("1"); // cambiar el número no cambia el ancho
            root.applyCss();
            root.layout();
            return List.of(uno.getWidth(), ocho.getWidth(), once.getWidth(), ochenta.getWidth(), uno.getText());
        });
        assertTrue((double) anchos.get(0) > 0, anchos.toString());
        assertEquals((double) anchos.get(0), (double) anchos.get(1), 0.01, "«1» y «8» miden lo mismo");
        assertEquals((double) anchos.get(2), (double) anchos.get(3), 0.01, "«11» y «88» miden lo mismo");
        assertEquals("1", anchos.get(4));
    }
}
