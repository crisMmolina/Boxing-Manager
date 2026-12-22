package com.sigebox.central.ui.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Optional;
import java.util.List;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.scene.image.WritableImage;
import javax.imageio.ImageIO;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-114: el sorteo acomoda las peleas una por una, con zoom, hasta 5 s cada una. Nombres inventados. */
class SorteoUnoPorUnoTest {

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @AfterEach
    void movimiento() throws Exception {
        FxTest.onFx(() -> {
            Theme.setReducedMotion(null);
            return null;
        });
    }

    /** Llave de 8: cuatro cruces sin descansos; las cajas en una cámara de 800 × 600, en lugares distintos. */
    private record Piezas(List<Node> nombres, List<Node> cruces, List<Node> pasan, Pane camara) {
    }

    private static Piezas ocho() {
        var nombres = new ArrayList<Node>();
        for (int i = 1; i <= 8; i++) {
            nombres.add(new Label("Inscrito Ficticio " + i));
        }
        var camara = new Pane();
        camara.resize(800, 600);
        var cruces = new ArrayList<Node>();
        var pasan = new ArrayList<Node>();
        for (int j = 0; j < 4; j++) {
            var caja = new Region();
            caja.resizeRelocate(40 + 180 * j, 60 + 120 * j, 160, 80);
            camara.getChildren().add(caja);
            cruces.add(caja);
            pasan.add(null);
        }
        return new Piezas(nombres, cruces, pasan, camara);
    }

    private static SorteoAnimacion animacion(Piezas p, int[] fin) {
        return new SorteoAnimacion(p.nombres, p.cruces, p.pasan, () -> fin[0]++).camara(p.camara);
    }

    @Test
    void lasPeleasSeAcomodanDeUnaEnUna() throws Exception {
        FxTest.onFx(() -> {
            Theme.setReducedMotion(false);
            var p = ocho();
            var a = animacion(p, new int[1]);
            a.play();
            double pelea = a.duracionMs() / 4;
            // A mitad de la segunda pelea: la primera ya está completa y la tercera y la cuarta, sin nombres.
            a.mostrar(pelea * 1.6);
            assertEquals(1.0, p.nombres.get(0).getOpacity(), 1e-9, "la pelea 1 ya tiene su primer nombre");
            assertEquals(1.0, p.nombres.get(1).getOpacity(), 1e-9, "la pelea 1 ya tiene su segundo nombre");
            assertEquals(1.0, p.cruces.get(0).getOpacity(), 1e-9, "el cruce 1 ya se formó");
            for (int i = 4; i < 8; i++) {
                assertEquals(0.0, p.nombres.get(i).getOpacity(), 1e-9, "el nombre " + (i + 1) + " todavía no llega");
            }
            assertTrue(p.cruces.get(2).getOpacity() < 1, "el cruce 3 todavía no se forma");
            assertTrue(p.cruces.get(3).getOpacity() < 1, "el cruce 4 todavía no se forma");
            // Al empezar la segunda pelea, su segundo nombre todavía no llega.
            a.mostrar(pelea * 1.05);
            assertEquals(0.0, p.nombres.get(3).getOpacity(), 1e-9, "uno por uno: el nombre 4 llega después");
            // Ya formada, una pelea no se apaga mientras se acomodan las siguientes.
            a.mostrar(pelea * 3.5);
            for (int i = 0; i < 6; i++) {
                assertEquals(1.0, p.nombres.get(i).getOpacity(), 1e-9, "el nombre " + (i + 1) + " sigue a la vista");
            }
            for (int j = 0; j < 3; j++) {
                assertEquals(1.0, p.cruces.get(j).getOpacity(), 1e-9, "el cruce " + (j + 1) + " sigue formado");
            }
            a.saltar();
            return null;
        });
    }

    @Test
    void cadaPeleaTardaEntre3y5Segundos() {
        for (int cruces : new int[] {1, 2, 4, 8, 16, 32, 64}) {
            double total = SorteoAnimacion.duracionMs(cruces);
            double porPelea = total / cruces;
            // DSK-120: 10 s por pelea (antes entre 3 y 5 s; allow --tests de cris).
            assertTrue(porPelea >= 3000 && porPelea <= 10_000, cruces + " cruces: " + porPelea + " ms por pelea");
        }
        assertEquals(16 * SorteoAnimacion.duracionMs(1), SorteoAnimacion.duracionMs(16), 1e-6,
                "la duración total es la suma por pelea, sin tope");
        assertTrue(SorteoAnimacion.duracionMs(16) > 4000, "ya no hay tope de 4 s");
        assertEquals(0.0, SorteoAnimacion.duracionMs(0), 1e-9, "sin cruces (un solo inscrito) no hay animación");
    }

    @Test
    void laCamaraSeAcercaALaPeleaQueSeAcomodaYVuelveAlFinal() throws Exception {
        FxTest.onFx(() -> {
            Theme.setReducedMotion(false);
            var p = ocho();
            var a = animacion(p, new int[1]);
            a.play();
            double pelea = a.duracionMs() / 4;
            for (int j = 0; j < 4; j++) {
                a.mostrar(pelea * (j + 0.5));
                assertTrue(p.camara.getScaleX() > 1.2, "pelea " + (j + 1) + ": la cámara se acerca");
                assertEquals(p.camara.getScaleX(), p.camara.getScaleY(), 1e-9, "acerca parejo");
                var caja = p.cruces.get(j);
                var b = caja.getBoundsInLocal();
                Point2D centro = p.camara.localToParent(
                        caja.localToParent(b.getMinX() + b.getWidth() / 2, b.getMinY() + b.getHeight() / 2));
                assertEquals(400, centro.getX(), 2, "pelea " + (j + 1) + ": la caja queda al centro (x)");
                assertEquals(300, centro.getY(), 2, "pelea " + (j + 1) + ": la caja queda al centro (y)");
            }
            a.mostrar(a.duracionMs());
            assertEquals(1.0, p.camara.getScaleX(), 1e-9, "al terminar, la llave en su escala");
            assertEquals(0.0, p.camara.getTranslateX(), 1e-9, "al terminar, la llave en su lugar");
            assertEquals(0.0, p.camara.getTranslateY(), 1e-9, "al terminar, la llave en su lugar");
            a.saltar();
            return null;
        });
    }

    @Test
    void saltarDejaElAcomodoFinalConLaEscalaNormal() throws Exception {
        FxTest.onFx(() -> {
            Theme.setReducedMotion(false);
            var p = ocho();
            int[] fin = {0};
            var a = animacion(p, fin);
            a.play();
            a.mostrar(a.duracionMs() * 0.4);
            assertTrue(p.camara.getScaleX() > 1, "en plena pelea la cámara está cerca");
            a.saltar();
            assertFalse(a.corriendo());
            assertEquals(1, fin[0], "avisa una vez");
            assertEquals(1.0, p.camara.getScaleX(), 1e-9);
            assertEquals(1.0, p.camara.getScaleY(), 1e-9);
            assertEquals(0.0, p.camara.getTranslateX(), 1e-9);
            assertEquals(0.0, p.camara.getTranslateY(), 1e-9);
            for (var n : p.nombres) {
                assertEquals(1.0, n.getOpacity(), 1e-9, "todos los nombres a la vista");
            }
            for (var c : p.cruces) {
                assertEquals(1.0, c.getOpacity(), 1e-9, "todos los cruces formados");
            }
            a.saltar();
            assertEquals(1, fin[0], "saltar dos veces no avisa dos veces");
            return null;
        });
    }

    @Test
    void conMovimientoReducidoNoHayZoom() throws Exception {
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            var p = ocho();
            int[] fin = {0};
            var a = animacion(p, fin);
            a.play();
            assertEquals(0.0, a.duracionMs(), 1e-9);
            assertEquals(1, fin[0]);
            assertEquals(1.0, p.camara.getScaleX(), 1e-9, "sin zoom con movimiento reducido");
            return null;
        });
    }

    /** Capturas de la pantalla Llave a media animación (acercándose, nombres llegando, cruce formado) y al final. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaElSorteoPeleaPorPelea(@TempDir Path dir) throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        String evento = "ev-uno-por-uno";
        var db = Database.open(dir.resolve("sigebox.db"));
        try {
            new FuncionRepository(db).save(new FuncionRepository.FuncionRow(evento, "Copa Inventada", "2026-12-22", 3, 3));
            var query = new TorneoQuery(db, () -> Optional.of(evento));
            var torneo = query.torneo();
            long division = torneo.crearDivision(evento, "femenil", "SUB 15", "54");
            String[] clubes = {"Club Norte", "Club Sur", "Club Este", "Club Oeste", "Club Centro", "Club Lago", "Club Rio",
                "Club Monte"};
            for (int i = 1; i <= 8; i++) {
                torneo.agregarInscrito(evento, division, "Inscrita Ficticia " + i, clubes[i - 1]);
            }
            double[] momentos = {SorteoAnimacion.ACERCAR_MS * 0.5, SorteoAnimacion.SEGUNDO_NOMBRE + 300,
                SorteoAnimacion.PELEA_MS + SorteoAnimacion.CRUCE_INICIO + SorteoAnimacion.CRUCE_MS + 200};
            String[] nombres = {"1-acercandose.png", "2-llegan-los-nombres.png", "3-segunda-pelea-formada.png"};
            Object[] montado = FxTest.onFx(() -> {
                Theme.loadFonts();
                Theme.setReducedMotion(false);
                var vista = query.divisiones(evento).stream().filter(v -> v.division().id() == division)
                        .findFirst().orElseThrow();
                var pantalla = new LlaveScreen(query, db, vista, x -> { }, new DivisionesScreenTest.Dialogos(),
                        MoverLugarDialog::mostrar);
                var root = new StackPane(pantalla.build());
                root.getStyleClass().add("app-root");
                var scene = new Scene(root, 1280, 800);
                Theme.apply(scene);
                root.applyCss();
                root.layout();
                ConcentradoScreenTest.boton(root, "Sortear").map(Button.class::cast).orElseThrow().fire();
                root.applyCss();
                root.layout();
                pantalla.animacion().pausar();
                return new Object[] {pantalla.animacion(), root, scene};
            });
            var a = (SorteoAnimacion) montado[0];
            var root = (StackPane) montado[1];
            var scene = (Scene) montado[2];
            for (int k = 0; k < momentos.length; k++) {
                double t = momentos[k];
                // Dos pasos con pulsos de por medio, como en la app: el desplazamiento de la llave se asienta antes de
                // encuadrar la caja.
                FxTest.onFx(() -> {
                    a.mostrar(t);
                    root.layout();
                    return null;
                });
                FxTest.onFx(() -> {
                    a.mostrar(t);
                    root.layout();
                    return null;
                });
                int kk = k;
                FxTest.onFx(() -> {
                    png(out.resolve(nombres[kk]), scene.snapshot(null));
                    return null;
                });
            }
            FxTest.onFx(() -> {
                a.saltar();
                root.applyCss();
                root.layout();
                return null;
            });
            FxTest.onFx(() -> {
                png(out.resolve("1280.png"), scene.snapshot(null));
                return null;
            });
        } finally {
            db.close();
        }
    }

    private static void png(Path file, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }
}
