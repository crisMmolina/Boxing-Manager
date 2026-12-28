package com.sigebox.central.export;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;
import org.dhatim.fastexcel.PictureAnchor;
import org.dhatim.fastexcel.Worksheet;
import org.openpdf.text.pdf.PdfContentByte;
import org.w3c.dom.Element;

/**
 * El logo SIGEBOX v7 (spec 013) como vector para el PDF, sin dependencias: lee su SVG con el DOM de Java y lo
 * dibuja con {@link PdfContentByte}. Solo entiende paths con relleno sólido y comandos M C S L H V Z.
 */
final class SvgLogo {

    /**
     * Copia idéntica de {@code docs/design/logo/sigebox.svg} (DSN-012): la careta con el pómulo rojo y el azul, y la
     * palabra SIGEBOX. Va en el código porque el PDF no lee los
     * recursos de la interfaz; {@code MarcaV7Test} comprueba que siga igual al archivo de diseño.
     */
    static final String SVG = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 250 64" width="250" height="64">
              <title>SIGEBOX</title>
              <g id="careta">
                <path id="casco" fill="#0A1F44" d="M32 5C21.5 5 14 10.2 12.2 18.4L51.8 18.4C50 10.2 42.5 5 32 5Z"/>
                <path id="frente" fill="#0A1F44" d="M13.4 21.2L50.6 21.2C52.8 21.2 54.4 22.8 54.4 25L54.4 29.7L9.6 29.7L9.6 25C9.6 22.8 11.2 21.2 13.4 21.2Z"/>
                <path id="pomulo-rojo" fill="#B22234" d="M7.4 32.5L17 32.5C17 35 18 36.7 19.5 37.8L24 41.1C25.9 42.5 27 44.6 27 47L27 55.6C27 57.9 25 59.4 22.8 58.6C17.5 56.6 13.5 52 11.6 46C8 45 6 42 6 37.5C6 35.6 6.5 33.8 7.4 32.5Z"/>
                <path id="pomulo-azul" fill="#1F4FA8" d="M 56.6 32.5 L 47 32.5 C 47 35 46 36.7 44.5 37.8 L 40 41.1 C 38.1 42.5 37 44.6 37 47 L 37 55.6 C 37 57.9 39 59.4 41.2 58.6 C 46.5 56.6 50.5 52 52.4 46 C 56 45 58 42 58 37.5 C 58 35.6 57.5 33.8 56.6 32.5 Z"/>
              </g>
              <g id="palabra">
                <path id="sige" fill="#0A1F44" d="M102.99 25.96L99.98 32.12C97.91 30.95 95.46 30.34 92.83 30.34C90.85 30.34 89.63 30.9 89.63 31.94C89.63 33.02 91.09 33.49 94.38 34.19C98.85 35.18 101.25 36.92 101.25 40.26C101.25 45.91 94.85 49.77 87.09 49.77C83.56 49.77 80.12 48.97 77.91 47.23L80.88 40.97C82.95 42.29 86.05 43.28 89.21 43.28C91.56 43.28 92.74 42.71 92.74 41.82C92.74 41.02 91.32 40.41 88.41 39.79C83.79 38.76 80.97 37.11 80.97 33.3C80.97 27.79 86.38 23.79 94.05 23.79C97.44 23.79 100.5 24.5 102.99 25.96ZM106.62 24.26L115.09 24.26L110.24 49.21L101.72 49.21ZM142.34 28.64L136.17 33.49C134.76 31.75 132.92 30.76 130.62 30.76C126.52 30.76 123.7 34.15 123.7 37.91C123.7 40.97 125.68 42.85 128.97 42.85C129.91 42.85 130.76 42.71 131.32 42.52L132.5 36.08L140.03 36.08L138.01 46.85C135.46 48.78 131.89 49.77 128.03 49.77C120.5 49.77 115.09 45.11 115.09 38.62C115.09 30.19 122.15 23.79 130.85 23.79C135.79 23.79 139.79 25.58 142.34 28.64ZM145.35 24.26L165.68 24.26L164.45 30.81L152.59 30.81L152.08 33.44L162.38 33.44L161.21 39.65L150.85 39.65L150.24 42.71L162.48 42.71L161.21 49.21L140.55 49.21Z"/>
                <path id="box" fill="#B22234" d="M168.69 24.26L182.62 24.26C187.89 24.26 190.9 26.48 190.9 30.15C190.9 33.16 189.3 35.46 186.62 36.36C188.74 37.21 189.82 38.9 189.82 41.44C189.82 46.24 185.58 49.21 179.32 49.21L163.89 49.21ZM175.89 30.38L175.28 33.82L179.32 33.82C180.97 33.82 181.96 33.02 181.96 31.84C181.96 30.95 181.25 30.38 180.03 30.38ZM174.19 39.42L173.49 43.18L178.62 43.18C180.26 43.18 181.25 42.34 181.25 41.02C181.25 40.03 180.45 39.42 179.09 39.42ZM207.56 23.79C215.09 23.79 220.36 28.41 220.36 35.09C220.36 43.46 213.58 49.77 204.97 49.77C197.44 49.77 192.17 45.11 192.17 38.24C192.17 30.01 199.09 23.79 207.56 23.79ZM207.09 30.76C203.56 30.76 200.74 33.96 200.74 38.01C200.74 40.92 202.85 42.9 205.91 42.9C209.25 42.9 211.79 39.65 211.79 35.46C211.79 32.64 209.91 30.76 207.09 30.76ZM222.57 24.26L231.65 24.26L234.57 30.15L239.75 24.26L249.25 24.26L238.19 36.78L244.74 49.21L235.65 49.21L232.36 43.04L227.23 49.21L217.21 49.21L228.64 36.26Z"/>
              </g>
            </svg>
            """;

    /** Los tonos sobre fondo oscuro, como {@code sigebox-sobre-marino.svg} (DSN-012). */
    private static final Map<String, String> SOBRE_OSCURO =
            Map.of("#0a1f44", "#ffffff", "#b22234", "#ff7a8a", "#1f4fa8", "#8db4f0");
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
     * Dibuja el logo con su esquina inferior izquierda en (x, y) y la altura dada. Sobre fondo oscuro
     * usa sus tonos claros.
     */
    void draw(PdfContentByte cb, double x, double y, double h, boolean onDark) {
        double k = h / height;
        cb.saveState();
        for (var s : shapes) {
            var hex = onDark ? SOBRE_OSCURO.getOrDefault(s.fill(), s.fill()) : s.fill();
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

    /** Alto del logo en los Excel, en px. La imagen se guarda al cuádruple para que se imprima nítida. */
    static final int EXCEL_ALTO = 32;

    /** El mismo dibujo como PNG de {@code alto} px, con fondo transparente (los Excel no admiten trazos). */
    byte[] png(int alto) {
        int ancho = (int) Math.ceil(widthFor(alto));
        var img = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_ARGB);
        var g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(alto / height, alto / height);
        g.translate(-minX, -minY);
        for (var s : shapes) {
            var trazo = new Path2D.Double(Path2D.WIND_NON_ZERO);
            for (var op : s.ops()) {
                var p = op.p();
                switch (op.type()) {
                    case 'M' -> trazo.moveTo(p[0], p[1]);
                    case 'L' -> trazo.lineTo(p[0], p[1]);
                    case 'C' -> trazo.curveTo(p[0], p[1], p[2], p[3], p[4], p[5]);
                    default -> trazo.closePath();
                }
            }
            g.setColor(Color.decode(s.fill()));
            g.fill(trazo);
        }
        g.dispose();
        var out = new ByteArrayOutputStream();
        try {
            ImageIO.write(img, "png", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /**
     * Pone el logo solo en la primera fila de {@code ws}, sobre la columna A, y devuelve la fila donde empiezan los
     * datos. La fila mide más que la imagen, así que no tapa ninguna celda ni mueve columnas (DSK-141).
     */
    static int enExcel(Worksheet ws) {
        var logo = load();
        ws.rowHeight(0, (EXCEL_ALTO + 12) * 0.75); // de px a puntos, con 6 px de aire arriba y abajo
        ws.value(0, 0, ""); // sin una celda, la fila no se guarda y pierde su alto
        ws.addImage(PictureAnchor.oneCellAnchor(0, 0, 4, 6, (int) Math.round(logo.widthFor(EXCEL_ALTO)), EXCEL_ALTO),
                logo.png(EXCEL_ALTO * 4), "SIGEBOX", false);
        return 1;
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
