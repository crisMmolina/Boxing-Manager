package com.sigebox.central.ui.theme;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;

/**
 * El logo SIGEBOX (DSN-012, spec 014 §E): la careta con el pómulo rojo y el azul, sola o con la palabra SIGEBOX. JavaFX
 * no carga SVG, así que sus rutas se dibujan como {@link SVGPath}: nunca texto ni fuente. En oscuro usa sus tonos claros.
 */
public final class Logo {

    /** Una ruta del SVG con su relleno. */
    public record Shape(String d, String fill) {}

    /**
     * Copia idéntica de {@code docs/design/logo/sigebox.svg}: la careta de {@code opciones/elegido.svg} y la palabra
     * trazada. Va en el código para que no haya un recurso más que cargar; {@code ShellV7Test} comprueba que siga igual
     * al archivo de diseño.
     */
    public static final String SIGEBOX_SVG = """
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

    /** Las piezas de la careta: van primero en el dibujo; después, «SIGE» y «BOX». */
    private static final int PIEZAS_CARETA = 4;

    static final String MARINO = "#0A1F44";
    static final String ROJO = "#B22234";
    static final String AZUL = "#1F4FA8";

    /** Los tonos sobre un fondo oscuro, como {@code sigebox-sobre-marino.svg} (DSN-012). */
    static final Map<String, String> SOBRE_OSCURO = Map.of(MARINO, "#FFFFFF", ROJO, "#FF7A8A", AZUL, "#8DB4F0");

    /** Clase del logo que va sobre la barra negra (igual en los dos temas): siempre en sus tonos claros. */
    static final String ON_DARK = "logo-on-dark";

    /** Los tamaños del ícono de la ventana y del instalador. */
    public static final List<Integer> TAMANOS_ICONO = List.of(16, 24, 32, 48, 64, 128, 256);

    private static final Pattern FILL_ATTR =
            Pattern.compile("<path\\b[^>]*\\bfill=\"(#[0-9A-Fa-f]{6})\"[^>]*\\bd=\"([^\"]+)\"");

    private Logo() {
    }

    /** Rutas del logo completo en orden de dibujo, con el relleno de su atributo {@code fill}. */
    public static List<Shape> sigeboxShapes() {
        var out = new ArrayList<Shape>();
        FILL_ATTR.matcher(SIGEBOX_SVG).results().forEach(m -> out.add(new Shape(m.group(2).trim(), m.group(1))));
        return out;
    }

    /** Rutas de la careta sola: las de {@code opciones/elegido.svg}. */
    public static List<Shape> caretaShapes() {
        return sigeboxShapes().subList(0, PIEZAS_CARETA);
    }

    /** El logo completo (careta y palabra) de {@code height} px de alto. Sigue al tema. */
    public static Group sigebox(double height) {
        var logo = dibujo(sigeboxShapes(), height, Theme.mode());
        logo.getStyleClass().add("logo-sigebox");
        return logo;
    }

    /** La careta sola, de {@code height} px de alto; quieta. Sigue al tema. */
    public static Group careta(double height) {
        return careta(height, false);
    }

    /** Como {@link #careta(double)}; con {@code onDark} va en sus tonos claros en los dos temas (barra negra). */
    public static Group careta(double height, boolean onDark) {
        var logo = dibujo(caretaShapes(), height, onDark ? Theme.Mode.DARK : Theme.mode());
        if (onDark) {
            logo.getStyleClass().add(ON_DARK);
        }
        return logo;
    }

    /**
     * El ícono de Box Central (v7 §4.2): la careta sobre un cuadrado blanco de esquinas redondeadas, que se distingue en
     * una barra de tareas clara u oscura. Corre en el hilo de JavaFX.
     */
    public static Image icono(int px) {
        var fondo = new Rectangle(px, px, Color.WHITE);
        fondo.setArcWidth(px * 0.36);
        fondo.setArcHeight(px * 0.36);
        var careta = dibujo(caretaShapes(), px * 0.76, Theme.Mode.LIGHT);
        var caja = careta.getBoundsInParent();
        careta.setTranslateX((px - caja.getWidth()) / 2 - caja.getMinX());
        careta.setTranslateY((px - caja.getHeight()) / 2 - caja.getMinY());
        return new Scene(new Group(fondo, careta), px, px, Color.TRANSPARENT).snapshot(null);
    }

    /** El ícono en todos sus tamaños: la ventana escoge el que necesita. */
    public static List<Image> iconos() {
        return TAMANOS_ICONO.stream().map(Logo::icono).toList();
    }

    private static Group dibujo(List<Shape> shapes, double height, Theme.Mode mode) {
        var art = new Group();
        for (var s : shapes) {
            var p = new SVGPath();
            p.setContent(s.d());
            p.setUserData(s.fill());
            p.setFill(Color.web(fill(s.fill(), mode)));
            art.getChildren().add(p);
        }
        double scale = height / art.getLayoutBounds().getHeight();
        art.setScaleX(scale);
        art.setScaleY(scale);
        // El escalado de JavaFX es desde el centro; Group externo para que el tamaño en el layout sea el escalado.
        var logo = new Group(art);
        logo.getStyleClass().add("logo");
        logo.setMouseTransparent(true);
        logo.setAccessibleText("Logo de SIGEBOX");
        return logo;
    }

    private static String fill(String original, Theme.Mode mode) {
        return mode == Theme.Mode.DARK
                ? SOBRE_OSCURO.getOrDefault(original.toUpperCase(Locale.ROOT), original) : original;
    }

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
}
