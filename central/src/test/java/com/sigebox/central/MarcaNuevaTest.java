package com.sigebox.central;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.splash.Splash;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Logo;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.TextAlignment;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** DSK-140 (spec 014 §E): la careta elegida en DSN-012 en la barra, el arranque, la ventana y el instalador. */
class MarcaNuevaTest {

    private static final Path LOGO = Path.of("..", "docs", "design", "logo");
    private static final Path ICONO = Path.of("packaging", "box-central.ico");

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        Theme.loadFonts();
    }

    /** Las rutas de un SVG del diseño, en orden. */
    private static List<String> rutas(String archivo) throws IOException {
        return Pattern.compile(" d=\"([^\"]+)\"").matcher(Files.readString(LOGO.resolve(archivo))).results()
                .map(m -> m.group(1)).toList();
    }

    private static List<String> trazos(Node raiz) {
        var out = new ArrayList<String>();
        if (raiz instanceof SVGPath p && p.getUserData() instanceof String) { // las rutas del logo guardan su color
            out.add(p.getContent());
        }
        if (raiz instanceof Parent padre) {
            padre.getChildrenUnmodifiable().forEach(h -> out.addAll(trazos(h)));
        }
        return out;
    }

    @Test
    void laBarraYElArranqueUsanElDibujoElegido() throws Exception {
        var elegido = rutas("opciones/elegido.svg");
        assertEquals(4, elegido.size(), "casco, frente y dos pómulos");
        for (var archivo : List.of("sigebox.svg", "sigebox-sobre-marino.svg")) {
            assertEquals(elegido, rutas(archivo).subList(0, 4), archivo + " lleva la careta elegida tal cual");
            assertEquals(6, rutas(archivo).size(), archivo + ": la careta, SIGE y BOX");
        }
        FxTest.onFx(() -> {
            assertEquals(rutas("sigebox.svg"), trazos(new SideNav(List.of(), List.of(), null, id -> { })));
            assertEquals(elegido, trazos(new Splash<>(() -> "x", v -> { })));
            assertEquals(elegido, trazos(Ui.brand()));
            return null;
        });
    }

    @Test
    void sobreFondoOscuroUsaLosTonosClaros() throws Exception {
        var esperados = Pattern.compile("<path[^>]* fill=\"([^\"]+)\"")
                .matcher(Files.readString(LOGO.resolve("sigebox-sobre-marino.svg"))).results()
                .map(m -> javafx.scene.paint.Color.web(m.group(1))).limit(4).toList();
        FxTest.onFx(() -> {
            var careta = Logo.careta(28, true);
            var colores = careta.lookupAll("*").stream().filter(n -> n instanceof SVGPath)
                    .map(n -> ((SVGPath) n).getFill()).toList();
            assertEquals(java.util.Set.copyOf(esperados), java.util.Set.copyOf(colores));
            Logo.recolor(new javafx.scene.Group(careta), Theme.Mode.LIGHT);
            assertTrue(careta.lookupAll("*").stream().filter(n -> n instanceof SVGPath)
                    .allMatch(n -> esperados.contains(((SVGPath) n).getFill())), "la barra negra no sigue al tema");
            return null;
        });
    }

    @Test
    void laVentanaTieneIcono() throws Exception {
        var iconos = FxTest.onFx(Logo::iconos);
        assertEquals(Logo.TAMANOS_ICONO, iconos.stream().map(i -> (int) i.getWidth()).toList());
        for (var i : iconos) {
            assertCareta(imagen(i));
        }
        assertTrue(Files.readString(Path.of("src/main/java/com/sigebox/central/App.java"))
                .contains("stage.getIcons().setAll(Logo.iconos())"), "App lo pone en su ventana");
    }

    @Test
    void elInstaladorLlevaElIcono() throws Exception {
        assertTrue(Files.readString(Path.of("build.gradle.kts"))
                .contains("\"--icon\", layout.projectDirectory.file(\"packaging/box-central.ico\")"), "jpackage --icon");
        var ico = ByteBuffer.wrap(Files.readAllBytes(ICONO)).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(1, ico.getShort(2), "es un .ico");
        int cuantos = ico.getShort(4);
        var tamanos = new ArrayList<Integer>();
        for (int i = 0; i < cuantos; i++) {
            int entrada = 6 + 16 * i;
            int px = ico.get(entrada) == 0 ? 256 : ico.get(entrada) & 0xFF; // un byte: 0 quiere decir 256
            tamanos.add(px);
            var datos = new byte[ico.getInt(entrada + 8)];
            ico.get(ico.getInt(entrada + 12), datos);
            assertCareta(px == 256 ? ImageIO.read(new ByteArrayInputStream(datos)) : bmp(datos, px));
        }
        assertEquals(Logo.TAMANOS_ICONO, tamanos);
    }

    /** v7.md §8.4, receta 31: la carga y su error, con los colores de la guía en los dos temas. */
    @Test
    void laCargaYElErrorSiguenLaGuia() throws Exception {
        for (var modo : Theme.Mode.values()) {
            var espera = new java.util.concurrent.CountDownLatch(1);
            var cargando = enEscena(modo, () -> {
                espera.await();
                return "x";
            });
            FxTest.onFx(() -> {
                assertEquals(token(modo, "texto"), ((Label) cargando.lookup(".brand-name")).getTextFill(), modo + ": SIGEBOX");
                assertEquals(token(modo, "texto-2"), ((Label) cargando.lookup(".support")).getTextFill(), modo + ": mensaje");
                // En oscuro el marino no se distingue de la línea: la barra va en «texto», que en claro es el marino.
                assertEquals(token(modo, "texto"), fondo(cargando.lookup(".bar")), modo + ": avance");
                assertEquals(token(modo, "linea"), fondo(cargando.lookup(".track")), modo + ": línea");
                return null;
            });
            espera.countDown();
            var fallo = enEscena(modo, () -> {
                throw new IllegalStateException("no abre");
            });
            for (int i = 0; i < 100 && FxTest.onFx(fallo::errorText) == null; i++) {
                Thread.sleep(20);
            }
            FxTest.onFx(() -> {
                fallo.applyCss();
                assertEquals(Splash.ERROR, fallo.errorText());
                assertEquals(token(modo, "marino"), fondo(fallo.retryButton()), modo + ": Reintentar");
                assertEquals(token(modo, "sobre"), fallo.retryButton().getTextFill(), modo + ": texto de Reintentar");
                var texto = fallo.lookupAll(".label").stream().map(Label.class::cast)
                        .filter(l -> Splash.ERROR.equals(l.getText())).findFirst().orElseThrow();
                assertEquals(token(modo, "texto"), texto.getTextFill(), modo + ": el motivo");
                assertEquals(TextAlignment.CENTER, texto.getTextAlignment(), "centrado, como el logo y el botón");
                return null;
            });
        }
        tema(Theme.Mode.LIGHT);
    }

    /** Capturas de la carga y del error, con la barra ya en marcha. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeLaCarga() throws Exception {
        var out = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        for (var modo : Theme.Mode.values()) {
            for (boolean falla : new boolean[] {false, true}) {
                var s = enEscena(modo, () -> {
                    if (falla) {
                        throw new IllegalStateException("no abre");
                    }
                    Thread.sleep(3_000);
                    return "x";
                });
                for (int[] m : new int[][] {{1100, 700}, {1280, 800}}) {
                    var ventana = FxTest.onFx(() -> {
                        var v = new javafx.stage.Stage();
                        v.setScene(s.getScene());
                        v.setWidth(m[0]);
                        v.setHeight(m[1] + 28);
                        v.show();
                        return v;
                    });
                    Thread.sleep(900);
                    var foto = FxTest.onFx(() -> {
                        var i = s.getScene().snapshot(null);
                        ventana.close();
                        return i;
                    });
                    ImageIO.write(imagen(foto), "png", out.resolve((falla ? "carga-error-" : "carga-") + m[0]
                            + (modo == Theme.Mode.DARK ? "-oscuro" : "-claro") + ".png").toFile());
                }
            }
        }
        tema(Theme.Mode.LIGHT);
    }

    private static Splash<String> enEscena(Theme.Mode modo, java.util.concurrent.Callable<String> trabajo) throws Exception {
        tema(modo);
        return FxTest.onFx(() -> {
            var s = new Splash<>(trabajo, v -> { });
            var escena = new Scene(s, 1100, 700);
            Theme.apply(escena);
            s.start();
            s.applyCss();
            s.layout();
            return s;
        });
    }

    private static void tema(Theme.Mode modo) throws Exception {
        FxTest.onFx(() -> {
            if (Theme.mode() != modo) {
                Theme.toggle();
            }
            return null;
        });
    }

    private static Paint fondo(Node n) {
        var capas = ((Region) n).getBackground().getFills();
        return capas.get(capas.size() - 1).getFill();
    }

    private static Color token(Theme.Mode modo, String nombre) throws IOException {
        var hoja = Path.of("src/main/resources/com/sigebox/central", modo == Theme.Mode.DARK ? "dark.css" : "light.css");
        var m = Pattern.compile("-sg7-" + nombre + ":\\s*(#[0-9A-Fa-f]{6})").matcher(Files.readString(hoja));
        assertTrue(m.find(), nombre);
        return Color.web(m.group(1));
    }

    @Test
    void noQuedanLosGuantesNiElRing() throws Exception {
        try (var archivos = Files.walk(Path.of("src", "main"))) {
            for (var a : archivos.filter(Files::isRegularFile).filter(f -> f.toString().matches(".*\\.(java|css|svg)")).toList()) {
                var texto = Files.readString(a).toLowerCase(java.util.Locale.ROOT);
                assertFalse(a.getFileName().toString().contains("guantes") || texto.contains("guantes")
                        || texto.contains("cuerda-interior") || texto.contains("ff1800"), a.toString());
            }
        }
    }

    /** Fondo blanco, casco marino, pómulo rojo a la izquierda y azul a la derecha; las esquinas, transparentes. */
    private static void assertCareta(BufferedImage img) {
        int px = img.getWidth();
        var en = px + " px";
        assertTrue(img.getRGB(0, 0) >>> 24 < 64, en + ": la esquina es transparente"); // a 16 px queda el suavizado
        assertColor(0xFFFFFF, img.getRGB(px / 2, px * 6 / 10), en + ": el hueco de la cara");
        assertColor(0x0A1F44, img.getRGB(px / 2, px * 24 / 100), en + ": el casco");
        assertColor(0xB22234, img.getRGB(px * 27 / 100, px * 62 / 100), en + ": el pómulo rojo");
        assertColor(0x1F4FA8, img.getRGB(px * 73 / 100, px * 62 / 100), en + ": el pómulo azul");
    }

    private static void assertColor(int esperado, int argb, String que) {
        for (int bits : new int[] {16, 8, 0}) {
            assertEquals((esperado >> bits) & 0xFF, (argb >> bits) & 0xFF, 40, que + " " + Integer.toHexString(argb));
        }
    }

    private static BufferedImage imagen(Image i) {
        int ancho = (int) i.getWidth();
        int alto = (int) i.getHeight();
        var out = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < alto; y++) {
            for (int x = 0; x < ancho; x++) {
                out.setRGB(x, y, i.getPixelReader().getArgb(x, y));
            }
        }
        return out;
    }

    private static BufferedImage bmp(byte[] datos, int px) {
        var b = ByteBuffer.wrap(datos).order(ByteOrder.LITTLE_ENDIAN);
        var out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < px; y++) {
            for (int x = 0; x < px; x++) {
                out.setRGB(x, px - 1 - y, b.getInt(40 + 4 * (y * px + x)));
            }
        }
        return out;
    }

    /**
     * Rehace {@code packaging/box-central.ico} desde {@link Logo}: con {@code SIGEBOX_ICONO=1}. Los tamaños chicos van en
     * BMP de 32 bits y el de 256 en PNG, que es lo que Windows espera.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_ICONO", matches = ".+")
    void rehaceElIconoDelInstalador() throws Exception {
        var partes = new ArrayList<byte[]>();
        for (var i : FxTest.onFx(Logo::iconos)) {
            var img = imagen(i);
            int px = img.getWidth();
            if (px == 256) {
                var png = new ByteArrayOutputStream();
                ImageIO.write(img, "png", png);
                partes.add(png.toByteArray());
                continue;
            }
            int mascara = (px + 31) / 32 * 4 * px;
            var b = ByteBuffer.allocate(40 + 4 * px * px + mascara).order(ByteOrder.LITTLE_ENDIAN);
            b.putInt(40).putInt(px).putInt(2 * px).putShort((short) 1).putShort((short) 32).putInt(0)
                    .putInt(4 * px * px + mascara).putInt(0).putInt(0).putInt(0).putInt(0);
            for (int y = px - 1; y >= 0; y--) {
                for (int x = 0; x < px; x++) {
                    b.putInt(img.getRGB(x, y));
                }
            }
            partes.add(b.array());
        }
        int total = partes.stream().mapToInt(p -> p.length).sum();
        var ico = ByteBuffer.allocate(6 + 16 * partes.size() + total).order(ByteOrder.LITTLE_ENDIAN);
        ico.putShort((short) 0).putShort((short) 1).putShort((short) partes.size());
        int donde = 6 + 16 * partes.size();
        for (int i = 0; i < partes.size(); i++) {
            byte lado = (byte) (Logo.TAMANOS_ICONO.get(i) & 0xFF); // 256 se escribe 0
            ico.put(lado).put(lado).put((byte) 0).put((byte) 0).putShort((short) 1).putShort((short) 32)
                    .putInt(partes.get(i).length).putInt(donde);
            donde += partes.get(i).length;
        }
        partes.forEach(ico::put);
        Files.createDirectories(ICONO.getParent());
        Files.write(ICONO, ico.array());
    }
}
