package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.elegir;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.ResultadoPapelRepository;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.EstadoLlave;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.MoverLugarDialog.Movimiento;
import com.sigebox.central.ui.torneo.TorneoQuery.VistaDivision;
import com.sigebox.core.torneo.Llave;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-079: el sorteo se ve (spec 011 §C, DESIGN §7.9–§7.10): animación, volver a sortear, bloquear y mover. */
class LlaveScreenTest {

    private static final String EVENTO = "ev-llave";

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private long division;
    private final DivisionesScreenTest.Dialogos dialogos = new DivisionesScreenTest.Dialogos();
    private final List<MoverLugarDialog> abiertos = new ArrayList<>();
    private Movimiento respuesta;
    private final List<Scene> scenes = new ArrayList<>();

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
        query = new TorneoQuery(db, () -> Optional.of(EVENTO));
        torneo = query.torneo();
        division = torneo.crearDivision(EVENTO, "femenil", "SUB 15", "54");
        for (int i = 1; i <= 6; i++) {
            torneo.agregarInscrito(EVENTO, division, "Inscrita Ficticia " + i, "Club Ficticio");
        }
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            scenes.forEach(s -> s.setRoot(new StackPane()));
            Theme.setReducedMotion(null);
            return null;
        });
        db.close();
    }

    // ------------------------------------------------------------------ sortear y animación

    @Test
    void conMovimientoReducidoElSorteoApareceDeUnaVezSinSaltar() throws Exception {
        var root = open();
        FxTest.onFx(() -> {
            boton(root, "Sortear").orElseThrow(() -> new AssertionError("falta «Sortear»")).fire();
            var llave = torneo.llave(EVENTO, division).orElseThrow();
            assertEquals(1, llave.numeroSorteo());
            var enLaLlave = textosDeLaLlave(root);
            for (var inscrita : vista().inscritos()) {
                assertTrue(enLaLlave.contains(inscrita.nombre()), "falta " + inscrita.nombre() + " en " + enLaLlave);
            }
            assertFalse(enLaLlave.contains("Lugar 1"), "la llave sorteada no dice «Lugar n»: " + enLaLlave);
            assertTrue(boton(root, "Saltar").isEmpty(), "con movimiento reducido no hay «Saltar»");
            assertTrue(textos(root).contains("Qué sigue: Sorteo 1 listo. 2 combates y 2 descansos."), textos(root).toString());
            assertTrue(boton(root, "Bloquear sorteo").isPresent(), "tras sortear, la principal es «Bloquear sorteo»");
            return null;
        });
    }

    @Test
    void conAnimacionSortearSeCambiaPorSaltarYSaltarDejaLaLlaveFinal() throws Exception {
        FxTest.onFx(() -> {
            Theme.setReducedMotion(false);
            return null;
        });
        var root = open();
        FxTest.onFx(() -> {
            boton(root, "Sortear").orElseThrow().fire();
            var saltar = boton(root, "Saltar").orElseThrow(() -> new AssertionError("falta «Saltar» durante el sorteo"));
            assertTrue(boton(root, "Bloquear sorteo").isEmpty(), "durante la animación no hay otra acción");
            assertTrue(boton(root, "Volver a Divisiones").map(b -> b.isDisabled()).orElse(true),
                    "durante la animación no hay otra acción habilitada");
            saltar.fire();
            root.applyCss();
            root.layout();
            assertTrue(boton(root, "Saltar").isEmpty(), "«Saltar» se va al terminar");
            assertTrue(boton(root, "Bloquear sorteo").isPresent());
            for (var n : all(root)) {
                if (n.getStyleClass().contains("llave-nombre")) {
                    assertEquals(1.0, n.getOpacity(), 1e-9, "un nombre no quedó en su lugar");
                    assertEquals(0.0, n.getTranslateX(), 1e-9, "un nombre no quedó en su lugar");
                }
            }
            return null;
        });
    }

    @Test
    void sinBloquearVolverASortearRepiteConOtraSemilla() throws Exception {
        var root = open();
        FxTest.onFx(() -> {
            boton(root, "Sortear").orElseThrow().fire();
            long semilla1 = torneo.llave(EVENTO, division).orElseThrow().semilla();
            boton(root, "Volver a sortear").orElseThrow(() -> new AssertionError("falta «Volver a sortear»")).fire();
            var llave = torneo.llave(EVENTO, division).orElseThrow();
            assertEquals(2, llave.numeroSorteo());
            assertTrue(llave.semilla() != semilla1);
            assertTrue(textos(root).contains("Sorteo 2 · semilla " + Long.toHexString(llave.semilla()).toUpperCase()),
                    textos(root).toString());
            return null;
        });
    }

    // ------------------------------------------------------------------ bloqueo

    @Test
    void bloquearPideConfirmacionYBloqueaLaLlave() throws Exception {
        torneo.sortear(EVENTO, division);
        var root = open();
        FxTest.onFx(() -> {
            dialogos.confirma = false;
            boton(root, "Bloquear sorteo").orElseThrow().fire();
            assertEquals(List.of("Bloquear sorteo"), dialogos.confirmaciones);
            assertFalse(torneo.llave(EVENTO, division).orElseThrow().bloqueada(), "sin confirmar no se bloquea");
            dialogos.confirma = true;
            boton(root, "Bloquear sorteo").orElseThrow().fire();
            var llave = torneo.llave(EVENTO, division).orElseThrow();
            assertTrue(llave.bloqueada());
            assertEquals(TorneoService.MOTIVO_BOTON, llave.motivoBloqueo());
            assertTrue(textos(root).contains("Bloqueada"), "falta el chip «Bloqueada»: " + textos(root));
            return null;
        });
    }

    @Test
    void conLaLlaveBloqueadaNoHaySortearYSeVeElCandadoConHoraYMotivo() throws Exception {
        torneo.sortear(EVENTO, division);
        torneo.bloquearPorPrimerCombate(EVENTO, division);
        var root = open();
        FxTest.onFx(() -> {
            assertTrue(boton(root, "Sortear").isEmpty(), "una llave bloqueada no muestra «Sortear»");
            assertTrue(boton(root, "Volver a sortear").isEmpty(), "una llave bloqueada no muestra «Volver a sortear»");
            assertTrue(boton(root, "Bloquear sorteo").isEmpty());
            assertEquals(1, all(root).stream().filter(n -> n.getStyleClass().contains("llave-candado")).count(),
                    "falta el candado");
            var bloqueo = textos(root).stream().filter(t -> t.startsWith("Bloqueada el ")).findFirst()
                    .orElseThrow(() -> new AssertionError("falta la hora del bloqueo: " + textos(root)));
            assertTrue(bloqueo.matches("Bloqueada el \\d{1,2} [a-z]{3}, \\d{2}:\\d{2} · sorteo 1 · .+"), bloqueo);
            assertTrue(bloqueo.endsWith("empezó el primer combate"), "falta el motivo: " + bloqueo);
            return null;
        });
    }

    // ------------------------------------------------------------------ mover de lugar

    @Test
    void moverAbreElDialogoYLlamaAMover() throws Exception {
        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);
        var antes = lugares();
        respuesta = new Movimiento(1, 2, "error de captura");
        var root = open();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la llave"), "Mover de lugar");
            assertEquals(1, abiertos.size(), "«Mover de lugar» abre MoverLugarDialog");
            return null;
        });
        var despues = lugares();
        assertEquals(antes.get(0), despues.get(1));
        assertEquals(antes.get(1), despues.get(0));
    }

    @Test
    void elRechazoPorResultadoExistenteSeExplicaEnPantalla() throws Exception {
        torneo.sortear(EVENTO, division);
        torneo.bloquear(EVENTO, division);
        var combate = new CombateRepository(db).save(
                new CombateRepository.CombateRow(0, division, 1, 1, null, null, null, null, false));
        new ResultadoPapelRepository(db).save(new ResultadoPapelRepository.ResultadoPapelRow(0, combate, "ROJA", "WO",
                null, null, null, null, 3L, false, null, null));
        int lugar = Llave.para(6).primeraRonda().get(0).primero();
        int otro = Llave.para(6).primeraRonda().get(2).primero();
        var antes = lugares();
        respuesta = new Movimiento(lugar, otro, "cambio de esquina");
        var root = open();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la llave"), "Mover de lugar");
            assertTrue(textos(root).stream().anyMatch(t -> t.startsWith("Ese combate ya tiene resultado")),
                    "el rechazo no se explica: " + textos(root));
            return null;
        });
        assertEquals(antes, lugares(), "con resultado no se mueve nada");
    }

    @Test
    void elDialogoDeMoverPideDosLugaresDistintosYMotivo() throws Exception {
        FxTest.onFx(() -> {
            var d = new MoverLugarDialog(List.of("Lugar 1 · Ana Ficticia", "Lugar 2 · Berta Ficticia",
                    "Lugar 3 · Carla Ficticia"));
            assertFalse(d.listo());
            d.elegir(1, 1);
            d.motivo("error de captura");
            assertFalse(d.listo(), "dos lugares iguales no se intercambian");
            d.elegir(1, 3);
            d.motivo("   ");
            assertFalse(d.listo(), "el motivo es obligatorio");
            assertEquals("Escribe el motivo.", d.falta());
            d.motivo("error de captura");
            assertTrue(d.listo());
            assertEquals(Optional.of(new Movimiento(1, 3, "error de captura")), d.movimiento());
            return null;
        });
    }

    // ------------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaAntesDuranteYDespuesDelSorteoYBloqueada() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            var nuevo = torneo.crearDivision(EVENTO, "femenil", "SUB 17", mode == Theme.Mode.LIGHT ? "48" : "50");
            for (int i = 1; i <= 6; i++) {
                torneo.agregarInscrito(EVENTO, nuevo, "Inscrita Ficticia " + i, "Club Ficticio " + i);
            }
            division = nuevo;
            var pantalla = FxTest.onFx(() -> pantalla());
            write(out.resolve("llave-antes-" + sufijo + ".png"), FxTest.onFx(() -> captura(pantalla)));
            FxTest.onFx(() -> {
                Theme.setReducedMotion(false);
                boton(pantalla, "Sortear").orElseThrow().fire();
                return null;
            });
            Thread.sleep(900);
            write(out.resolve("llave-durante-" + sufijo + ".png"), FxTest.onFx(() -> captura(pantalla)));
            FxTest.onFx(() -> {
                boton(pantalla, "Saltar").ifPresent(b -> b.fire());
                Theme.setReducedMotion(true);
                return null;
            });
            write(out.resolve("llave-despues-" + sufijo + ".png"), FxTest.onFx(() -> captura(pantalla)));
            FxTest.onFx(() -> {
                boton(pantalla, "Bloquear sorteo").orElseThrow().fire();
                return null;
            });
            write(out.resolve("llave-bloqueada-" + sufijo + ".png"), FxTest.onFx(() -> captura(pantalla)));
            var conAviso = FxTest.onFx(() -> {
                respuesta = new Movimiento(1, 2, "error de captura");
                return pantalla;
            });
            var combate = new CombateRepository(db).save(
                    new CombateRepository.CombateRow(0, nuevo, 1, 1, null, null, null, null, false));
            new ResultadoPapelRepository(db).save(new ResultadoPapelRepository.ResultadoPapelRow(0, combate, "ROJA",
                    "WO", null, null, null, null, 3L, false, null, null));
            FxTest.onFx(() -> {
                elegir(menu(conAviso, "Más acciones de la llave"), "Mover de lugar");
                return null;
            });
            write(out.resolve("llave-mover-rechazado-" + sufijo + ".png"), FxTest.onFx(() -> captura(conAviso)));
        }
    }

    // ------------------------------------------------------------------ auxiliares

    private Function<MoverLugarDialog, Optional<Movimiento>> abrir() {
        return d -> {
            abiertos.add(d);
            return Optional.ofNullable(respuesta);
        };
    }

    private VistaDivision vista() {
        return query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division).findFirst().orElseThrow();
    }

    private Node pantalla() {
        var page = new VBox(new LlaveScreen(query, db, vista(), x -> { }, dialogos, abrir()).build());
        page.getStyleClass().add("content");
        return page;
    }

    private Parent open() throws Exception {
        return FxTest.onFx(() -> {
            var root = new StackPane(new LlaveScreen(query, db, vista(), x -> { }, dialogos, abrir()).build());
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, 1280, 800);
            Theme.apply(scene);
            scenes.add(scene);
            root.applyCss();
            root.layout();
            return root;
        });
    }

    private List<Long> lugares() {
        EstadoLlave llave = torneo.llave(EVENTO, division).orElseThrow();
        return llave.lugares().stream().sorted((a, b) -> Integer.compare(a.lugar(), b.lugar()))
                .map(TorneoService.Lugar::inscritoId).toList();
    }

    private static List<String> textosDeLaLlave(Parent root) {
        // El contenido del desplazamiento aparece con su piel: tras pintar de nuevo hace falta un pase de CSS.
        root.applyCss();
        root.layout();
        var view = all(root).stream().filter(n -> n instanceof LlaveView).findFirst()
                .orElseThrow(() -> new AssertionError("falta la llave"));
        return all(view).stream().filter(n -> n instanceof Labeled).map(n -> ((Labeled) n).getText()).toList();
    }

    private WritableImage captura(Node pantalla) {
        Parent root;
        if (pantalla.getScene() == null) {
            var scroll = new javafx.scene.control.ScrollPane(pantalla);
            scroll.setFitToWidth(true);
            root = new BorderPane(scroll);
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, 1280, 800);
            scenes.add(scene);
        } else {
            root = pantalla.getScene().getRoot();
        }
        Theme.apply(root.getScene());
        root.applyCss();
        root.layout();
        return root.getScene().snapshot(null);
    }

    private static void write(Path file, WritableImage img) throws Exception {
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
