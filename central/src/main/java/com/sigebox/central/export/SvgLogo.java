package com.sigebox.central.export;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.openpdf.text.pdf.PdfContentByte;
import org.w3c.dom.Element;

/**
 * El logo SIGEBOX v7 (spec 013) como vector para el PDF, sin dependencias: lee su SVG con el DOM de Java y lo
 * dibuja con {@link PdfContentByte}. Solo entiende paths con relleno sólido y comandos M C S L H V Z.
 */
final class SvgLogo {

    /**
     * Copia idéntica de {@code docs/design/logo/sigebox.svg} (DSN-011): el ring con la esquina roja arriba a la
     * izquierda y la azul abajo a la derecha, y la palabra SIGEBOX. Va en el código porque el PDF no lee los
     * recursos de la interfaz; {@code MarcaV7Test} comprueba que siga igual al archivo de diseño.
     */
    static final String SVG = """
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

    /** Marino de la marca: en el logo sobre fondo oscuro pasa a blanco, como {@code sigebox-sobre-marino.svg}. */
    private static final String MARINO = "#0a1f44";
    private static final Pattern FILL = Pattern.compile("(?:^|;)\\s*fill:\\s*(#[0-9A-Fa-f]{6})");
    private static final Pattern TOKEN =
            Pattern.compile("[A-Za-z]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");

    /** Un trazo absoluto: 'M' y 'L' con 2 números, 'C' con 6, 'Z' sin números. */
    private record Op(char type, double[] p) { }

    private record Shape(String fill, List<Op> ops) { }

    private final List<Shape> shapes;
    private final double minX;
    private final double minY;
    private final double width;
    private final double height;

    private SvgLogo(List<Shape> shapes) {
        this.shapes = shapes;
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
        for (var s : shapes) {
            for (var op : s.ops()) {
                for (int i = 0; i + 1 < op.p().length; i += 2) {
                    x0 = Math.min(x0, op.p()[i]);
                    x1 = Math.max(x1, op.p()[i]);
                    y0 = Math.min(y0, op.p()[i + 1]);
                    y1 = Math.max(y1, op.p()[i + 1]);
                }
            }
        }
        minX = x0;
        minY = y0;
        width = x1 - x0;
        height = y1 - y0;
    }

    static SvgLogo load() {
        try (InputStream in = new ByteArrayInputStream(SVG.getBytes(StandardCharsets.UTF_8))) {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setExpandEntityReferences(false);
            var doc = factory.newDocumentBuilder().parse(in);
            var nodes = doc.getElementsByTagName("path");
            var shapes = new ArrayList<Shape>();
            for (int i = 0; i < nodes.getLength(); i++) {
                var el = (Element) nodes.item(i);
                Matcher m = FILL.matcher(el.getAttribute("style"));
                var fill = m.find() ? m.group(1).toLowerCase() : el.getAttribute("fill").toLowerCase();
                if (fill.isEmpty() || fill.equals("none")) {
                    continue;
                }
                shapes.add(new Shape(fill, parse(el.getAttribute("d"))));
            }
            return new SvgLogo(shapes);
        } catch (Exception e) {
            throw new IllegalStateException("no se pudo leer el logo", e);
        }
    }

    /** Los rellenos del dibujo, en minúsculas y sin repetir. */
    List<String> colores() {
        return shapes.stream().map(Shape::fill).distinct().toList();
    }

    /** Ancho que ocupa el logo dibujado con esa altura. */
    double widthFor(double h) {
        return width * h / height;
    }

    /** Alto que ocupa el logo dibujado con ese ancho. */
    double heightFor(double w) {
        return height * w / width;
    }

    /**
     * Dibuja el logo con su esquina inferior izquierda en (x, y) y la altura dada. Sobre fondo oscuro el
     * marino pasa a blanco; las esquinas y «BOX» conservan el Rojo y el Azul de la marca.
     */
    void draw(PdfContentByte cb, double x, double y, double h, boolean onDark) {
        double k = h / height;
        cb.saveState();
        for (var s : shapes) {
            var hex = onDark && s.fill().equals(MARINO) ? "#ffffff" : s.fill();
            cb.setColorFill(Color.decode(hex));
            for (var op : s.ops()) {
                var p = op.p();
                switch (op.type()) {
                    case 'M' -> cb.moveTo(fx(x, k, p[0]), fy(y, h, k, p[1]));
                    case 'L' -> cb.lineTo(fx(x, k, p[0]), fy(y, h, k, p[1]));
                    case 'C' -> cb.curveTo(fx(x, k, p[0]), fy(y, h, k, p[1]), fx(x, k, p[2]), fy(y, h, k, p[3]),
                            fx(x, k, p[4]), fy(y, h, k, p[5]));
                    default -> cb.closePath();
                }
            }
            cb.fill();
        }
        cb.restoreState();
    }

    private float fx(double x, double k, double sx) {
        return (float) (x + (sx - minX) * k);
    }

    /** El SVG crece hacia abajo y el PDF hacia arriba. */
    private float fy(double y, double h, double k, double sy) {
        return (float) (y + h - (sy - minY) * k);
    }

    static List<Op> parse(String d) {
        var tokens = new ArrayList<String>();
        var m = TOKEN.matcher(d);
        while (m.find()) {
            tokens.add(m.group());
        }
        var ops = new ArrayList<Op>();
        double cx = 0, cy = 0, sx = 0, sy = 0;
        double lastCx = 0, lastCy = 0;
        char prev = ' ';
        char cmd = ' ';
        int i = 0;
        while (i < tokens.size()) {
            var t = tokens.get(i);
            if (Character.isLetter(t.charAt(0))) {
                cmd = t.charAt(0);
                i++;
                if (cmd == 'z' || cmd == 'Z') {
                    ops.add(new Op('Z', new double[0]));
                    cx = sx;
                    cy = sy;
                    prev = 'Z';
                    continue;
                }
            }
            boolean rel = Character.isLowerCase(cmd);
            double ox = rel ? cx : 0;
            double oy = rel ? cy : 0;
            switch (Character.toUpperCase(cmd)) {
                case 'M' -> {
                    cx = ox + num(tokens, i++);
                    cy = oy + num(tokens, i++);
                    sx = cx;
                    sy = cy;
                    ops.add(new Op('M', new double[] {cx, cy}));
                    cmd = rel ? 'l' : 'L';
                    prev = 'M';
                }
                case 'L' -> {
                    cx = ox + num(tokens, i++);
                    cy = oy + num(tokens, i++);
                    ops.add(new Op('L', new double[] {cx, cy}));
                    prev = 'L';
                }
                case 'H' -> {
                    cx = (rel ? cx : 0) + num(tokens, i++);
                    ops.add(new Op('L', new double[] {cx, cy}));
                    prev = 'L';
                }
                case 'V' -> {
                    cy = (rel ? cy : 0) + num(tokens, i++);
                    ops.add(new Op('L', new double[] {cx, cy}));
                    prev = 'L';
                }
                case 'C' -> {
                    double x1 = ox + num(tokens, i++), y1 = oy + num(tokens, i++);
                    double x2 = ox + num(tokens, i++), y2 = oy + num(tokens, i++);
                    cx = ox + num(tokens, i++);
                    cy = oy + num(tokens, i++);
                    ops.add(new Op('C', new double[] {x1, y1, x2, y2, cx, cy}));
                    lastCx = x2;
                    lastCy = y2;
                    prev = 'C';
                }
                case 'S' -> {
                    double x1 = prev == 'C' ? 2 * cx - lastCx : cx;
                    double y1 = prev == 'C' ? 2 * cy - lastCy : cy;
                    double x2 = ox + num(tokens, i++), y2 = oy + num(tokens, i++);
                    cx = ox + num(tokens, i++);
                    cy = oy + num(tokens, i++);
                    ops.add(new Op('C', new double[] {x1, y1, x2, y2, cx, cy}));
                    lastCx = x2;
                    lastCy = y2;
                    prev = 'C';
                }
                default -> throw new IllegalArgumentException("comando SVG no soportado: " + cmd);
            }
        }
        return ops;
    }

    private static double num(List<String> tokens, int i) {
        return Double.parseDouble(tokens.get(i));
    }
}
