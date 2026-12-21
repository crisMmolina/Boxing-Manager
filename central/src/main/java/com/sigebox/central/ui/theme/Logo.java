package com.sigebox.central.ui.theme;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/**
 * Logo de guantes rojos colgando (DESIGN v4 §3.6, CC0, créditos en {@code docs/design/CREDITOS.md}). JavaFX no
 * carga SVG, así que se leen las rutas del archivo empaquetado y se dibujan como {@link SVGPath} con sus propios
 * colores. En el tema oscuro el trazo negro pasa a marfil para que se vea sobre el fondo (DSK-050).
 */
public final class Logo {

    /** Copia idéntica de {@code docs/design/logo/guantes-colgando.svg}; nada se descarga en ejecución. */
    public static final String RESOURCE = "/com/sigebox/central/ui/theme/guantes-colgando.svg";

    /** Brillos de los guantes: se quitan en la versión chica (≤ 32 px). */
    static final String HIGHLIGHT = "#fff7f9";

    /** Contorno negro del SVG y su color en el tema oscuro (≥ 3:1 sobre el fondo, DSK-050). */
    static final String OUTLINE = "#000000";
    static final String OUTLINE_DARK = "#E8E4DC";

    private static final Pattern FILL = Pattern.compile("(?:^|;)\\s*fill:\\s*(#[0-9A-Fa-f]{6})");

    /** Una ruta del SVG con su relleno. */
    public record Shape(String d, String fill) {}

    /**
     * El logo SIGEBOX v7 (DSN-011, spec 013): copia idéntica de {@code docs/design/logo/sigebox.svg}, un ring visto desde
     * arriba con la esquina roja y la azul en diagonal y la palabra SIGEBOX trazada, sin fuente. Va en el código para que
     * no haya un recurso más que cargar; {@code ShellV7Test} comprueba que siga igual al archivo de diseño.
     */
    public static final String SIGEBOX_SVG = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 53" width="240" height="53">
              <title>SIGEBOX</title>
              <g id="ring">
                <path id="cuerdas" fill="#0A1F44" d="M5 5L48 5L48 48L5 48ZM8 8L8 45L45 45L45 8Z"/>
                <path id="cuerda-interior" fill="#0A1F44" d="M13.1 11.6L39.9 11.6C40.73 11.6 41.4 12.27 41.4 13.1L41.4 39.9C41.4 40.73 40.73 41.4 39.9 41.4L13.1 41.4C12.27 41.4 11.6 40.73 11.6 39.9L11.6 13.1C11.6 12.27 12.27 11.6 13.1 11.6ZM13.6 13.2C13.38 13.2 13.2 13.38 13.2 13.6L13.2 39.4C13.2 39.62 13.38 39.8 13.6 39.8L39.4 39.8C39.62 39.8 39.8 39.62 39.8 39.4L39.8 13.6C39.8 13.38 39.62 13.2 39.4 13.2Z"/>
                <path id="postes" fill="#0A1F44" d="M46.5 2.5C48.71 2.5 50.5 4.29 50.5 6.5C50.5 8.71 48.71 10.5 46.5 10.5C44.29 10.5 42.5 8.71 42.5 6.5C42.5 4.29 44.29 2.5 46.5 2.5ZM6.5 42.5C8.71 42.5 10.5 44.29 10.5 46.5C10.5 48.71 8.71 50.5 6.5 50.5C4.29 50.5 2.5 48.71 2.5 46.5C2.5 44.29 4.29 42.5 6.5 42.5Z"/>
                <path id="esquina-roja" fill="#B22234" d="M6.5 0C10.09 0 13 2.91 13 6.5C13 10.09 10.09 13 6.5 13C2.91 13 0 10.09 0 6.5C0 2.91 2.91 0 6.5 0Z"/>
                <path id="esquina-azul" fill="#1F4FA8" d="M46.5 40C50.09 40 53 42.91 53 46.5C53 50.09 50.09 53 46.5 53C42.91 53 40 50.09 40 46.5C40 42.91 42.91 40 46.5 40Z"/>
              </g>
              <g id="palabra">
                <path id="sige" fill="#0A1F44" d="M92.99 15.96L89.98 22.12C87.91 20.95 85.46 20.34 82.83 20.34C80.85 20.34 79.63 20.9 79.63 21.94C79.63 23.02 81.09 23.49 84.38 24.19C88.85 25.18 91.25 26.92 91.25 30.26C91.25 35.91 84.85 39.77 77.09 39.77C73.56 39.77 70.12 38.97 67.91 37.23L70.88 30.97C72.95 32.29 76.05 33.28 79.21 33.28C81.56 33.28 82.74 32.71 82.74 31.82C82.74 31.02 81.32 30.41 78.41 29.79C73.79 28.76 70.97 27.11 70.97 23.3C70.97 17.79 76.38 13.79 84.05 13.79C87.44 13.79 90.5 14.5 92.99 15.96ZM96.62 14.26L105.09 14.26L100.24 39.21L91.72 39.21ZM132.34 18.64L126.17 23.49C124.76 21.75 122.92 20.76 120.62 20.76C116.52 20.76 113.7 24.15 113.7 27.91C113.7 30.97 115.68 32.85 118.97 32.85C119.91 32.85 120.76 32.71 121.32 32.52L122.5 26.08L130.03 26.08L128.01 36.85C125.46 38.78 121.89 39.77 118.03 39.77C110.5 39.77 105.09 35.11 105.09 28.62C105.09 20.19 112.15 13.79 120.85 13.79C125.79 13.79 129.79 15.58 132.34 18.64ZM135.35 14.26L155.68 14.26L154.45 20.81L142.59 20.81L142.08 23.44L152.38 23.44L151.21 29.65L140.85 29.65L140.24 32.71L152.48 32.71L151.21 39.21L130.55 39.21Z"/>
                <path id="box" fill="#B22234" d="M158.69 14.26L172.62 14.26C177.89 14.26 180.9 16.48 180.9 20.15C180.9 23.16 179.3 25.46 176.62 26.36C178.74 27.21 179.82 28.9 179.82 31.44C179.82 36.24 175.58 39.21 169.32 39.21L153.89 39.21ZM165.89 20.38L165.28 23.82L169.32 23.82C170.97 23.82 171.96 23.02 171.96 21.84C171.96 20.95 171.25 20.38 170.03 20.38ZM164.19 29.42L163.49 33.18L168.62 33.18C170.26 33.18 171.25 32.34 171.25 31.02C171.25 30.03 170.45 29.42 169.09 29.42ZM197.56 13.79C205.09 13.79 210.36 18.41 210.36 25.09C210.36 33.46 203.58 39.77 194.97 39.77C187.44 39.77 182.17 35.11 182.17 28.24C182.17 20.01 189.09 13.79 197.56 13.79ZM197.09 20.76C193.56 20.76 190.74 23.96 190.74 28.01C190.74 30.92 192.85 32.9 195.91 32.9C199.25 32.9 201.79 29.65 201.79 25.46C201.79 22.64 199.91 20.76 197.09 20.76ZM212.57 14.26L221.65 14.26L224.57 20.15L229.75 14.26L239.25 14.26L228.19 26.78L234.74 39.21L225.65 39.21L222.36 33.04L217.23 39.21L207.21 39.21L218.64 26.26Z"/>
              </g>
            </svg>
            """;

    /** Marino de la marca: sobre un fondo oscuro pasa a blanco, como {@code sigebox-sobre-marino.svg}. */
    static final String MARINO = "#0A1F44";
    static final String BLANCO = "#FFFFFF";

    private static final Pattern FILL_ATTR = Pattern.compile("<path\\b[^>]*\\bfill=\"(#[0-9A-Fa-f]{6})\"[^>]*\\bd=\"([^\"]+)\"");

    /** Rutas del logo SIGEBOX en orden de dibujo, con el relleno de su atributo {@code fill}. */
    public static List<Shape> sigeboxShapes() {
        var out = new ArrayList<Shape>();
        FILL_ATTR.matcher(SIGEBOX_SVG).results().forEach(m -> out.add(new Shape(m.group(2).trim(), m.group(1))));
        return out;
    }

    /**
     * El logo SIGEBOX (ring y palabra) escalado a {@code height} px de alto, dibujado con trazos vectoriales
     * ({@link SVGPath}): nunca texto ni fuente. Sigue al tema: en oscuro el marino pasa a blanco; el rojo y el azul de
     * las esquinas no cambian.
     */
    public static Group sigebox(double height) {
        var mode = Theme.mode();
        var art = new Group();
        for (var s : sigeboxShapes()) {
            var p = new SVGPath();
            p.setContent(s.d());
            p.setUserData(s.fill());
            p.setFill(Color.web(fill(s.fill(), mode)));
            art.getChildren().add(p);
        }
        var bounds = art.getLayoutBounds();
        double scale = height / bounds.getHeight();
        art.setScaleX(scale);
        art.setScaleY(scale);
        var logo = new Group(art);
        logo.getStyleClass().addAll("logo", "logo-sigebox");
        logo.setMouseTransparent(true);
        logo.setAccessibleText("Logo de SIGEBOX");
        return logo;
    }

    private Logo() {
    }

    /** Texto del SVG empaquetado. */
    public static String svg() {
        try (var in = Logo.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("falta " + RESOURCE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Rutas en orden de dibujo, con el relleno de su {@code style}. */
    public static List<Shape> shapes(String svg) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8)));
            var paths = doc.getElementsByTagName("path");
            var out = new ArrayList<Shape>();
            for (int i = 0; i < paths.getLength(); i++) {
                var el = (Element) paths.item(i);
                var m = FILL.matcher(el.getAttribute("style"));
                out.add(new Shape(el.getAttribute("d").trim(), m.find() ? m.group(1) : "#000000"));
            }
            return out;
        } catch (Exception e) {
            throw new IllegalStateException("logo SVG inválido", e);
        }
    }

    /** Versión chica para la barra: la silueta del par sin brillos ni trazos finos. */
    public static List<Shape> small(List<Shape> shapes) {
        return shapes.stream().filter(s -> !s.fill().equalsIgnoreCase(HIGHLIGHT)).toList();
    }

    /** Rutas para un tema: en oscuro el contorno negro pasa a marfil; en claro no cambia nada. */
    public static List<Shape> forMode(List<Shape> shapes, Theme.Mode mode) {
        if (mode != Theme.Mode.DARK) {
            return shapes;
        }
        return shapes.stream().map(s -> new Shape(s.d(), fill(s.fill(), mode))).toList();
    }

    private static String fill(String original, Theme.Mode mode) {
        if (mode == Theme.Mode.DARK && original.equalsIgnoreCase(MARINO)) {
            return BLANCO; // logo SIGEBOX sobre fondo oscuro
        }
        return mode == Theme.Mode.DARK && original.equalsIgnoreCase(OUTLINE) ? OUTLINE_DARK : original;
    }

    /** Clase del logo que va sobre la barra negra (igual en los dos temas): su contorno siempre es marfil. */
    static final String ON_DARK = "logo-on-dark";

    /** Recolorea los logos ya dibujados bajo {@code root} al cambiar de tema (cada ruta guarda su relleno original). */
    public static void recolor(Node root, Theme.Mode mode) {
        for (var logo : root.lookupAll(".logo")) {
            paint(logo, logo.getStyleClass().contains(ON_DARK) ? Theme.Mode.DARK : mode);
        }
    }

    private static void paint(Node n, Theme.Mode mode) {
        if (n instanceof SVGPath p && p.getUserData() instanceof String original) {
            p.setFill(Color.web(fill(original, mode)));
        } else if (n instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(c -> paint(c, mode));
        }
    }

    /** Logo escalado a {@code height} px de alto; quieto (en la barra no se mueve, §3.7). Sigue al tema. */
    public static Group node(double height, boolean small) {
        return node(height, small, false);
    }

    /** Como {@link #node(double, boolean)}; con {@code onDark} el contorno es marfil en los dos temas (barra negra). */
    public static Group node(double height, boolean small, boolean onDark) {
        var mode = onDark ? Theme.Mode.DARK : Theme.mode();
        var all = shapes(svg());
        var art = new Group();
        for (var s : small ? small(all) : all) {
            var p = new SVGPath();
            p.setContent(s.d());
            p.setUserData(s.fill());
            p.setFill(Color.web(fill(s.fill(), mode)));
            art.getChildren().add(p);
        }
        var bounds = art.getLayoutBounds();
        double scale = height / bounds.getHeight();
        art.setScaleX(scale);
        art.setScaleY(scale);
        // El escalado de JavaFX es desde el centro; Group externo para que el tamaño en el layout sea el escalado.
        var logo = new Group(art);
        logo.getStyleClass().add("logo");
        if (onDark) {
            logo.getStyleClass().add(ON_DARK);
        }
        logo.setMouseTransparent(true);
        logo.setAccessibleText("Logo de SIGEBOX: guantes de box");
        return logo;
    }
}
