package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.elegir;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.SesionService.PeleaSesion;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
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

/** DSK-082: la pantalla Sesiones (spec 011 §E, DESIGN §7.12). Datos inventados. */
class SesionesScreenTest {

    private static final String EVENTO = "ev-sesiones-ui";

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Elio Ficticio Cinco", "Club Norte", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(8, "Gael Ficticio Siete", "Club Este", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(9, "Hugo Ficticio Ocho", "Club Oeste", "Varonil", "SUB 15", "60"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private SesionService sesiones;
    private final List<String> fueA = new ArrayList<>();
    private final List<Pelea> enVivo = new ArrayList<>();
    private SesionesScreen.Papel papel;
    private Integer destino;
    /** Lo que la pantalla mandó a guardar: nombre sugerido y bytes. */
    private final java.util.Map<String, byte[]> guardados = new java.util.LinkedHashMap<>();
    private final List<Scene> scenes = new ArrayList<>();

    private final SesionesScreen.Acciones acciones = new SesionesScreen.Acciones() {
        @Override
        public void enVivo(Pelea pelea) {
            enVivo.add(pelea);
        }

        @Override
        public Optional<SesionesScreen.Papel> papel(PeleaSesion pelea) {
            return Optional.ofNullable(papel);
        }

        @Override
        public OptionalInt sesion(PeleaSesion pelea, int cuantas) {
            return destino == null ? OptionalInt.empty() : OptionalInt.of(destino);
        }

        @Override
        public String guardar(javafx.stage.Window owner, String nombre, byte[] datos) {
            guardados.put(nombre, datos);
            return nombre;
        }
    };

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
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        var combates = new CombateService(db, torneo, fights, resultados);
        query.conCombates(combates);
        sesiones = new SesionService(db, torneo, combates);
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

    private void sortear() {
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        torneo.divisiones(EVENTO).forEach(d -> torneo.sortear(EVENTO, d.id()));
    }

    private List<PeleaSesion> peleas(int sesion) {
        return sesiones.sesiones(EVENTO).get(sesion - 1).peleas();
    }

    // ------------------------------------------------------------------ lista

    @Test
    void muestraCadaSesionConSusCombatesEnOrden() throws Exception {
        sortear();
        var root = open();
        FxTest.onFx(() -> {
            var t = textos(root);
            // V7 (DSK-109): una tarjeta por sesión, todas a la vista, en vez de un selector.
            assertTrue(t.contains("SESIÓN 1"), "falta la tarjeta de la sesión 1: " + t);
            assertTrue(t.contains("SESIÓN 2"), "falta la tarjeta de la sesión 2: " + t);
            assertTrue(t.contains("Primera ronda · 0 de 4 con resultado"), t.toString());
            assertTrue(t.contains("Qué sigue: Pelea o captura la pelea 1."), t.toString());
            var tarjetas = cartas(root);
            var filas = filas(tarjetas.get(0));
            assertEquals(4, filas.size());
            var p = peleas(1);
            for (int i = 0; i < 4; i++) {
                var fila = textos(filas.get(i));
                assertEquals(String.valueOf(i + 1), fila.get(0), "el número de pelea va primero: " + fila);
                assertTrue(fila.contains(p.get(i).roja().nombre()), fila.toString());
                assertTrue(fila.contains(p.get(i).azul().nombre()), fila.toString());
                assertTrue(fila.contains("Por pelear"), fila.toString());
                // Roja arriba, Azul abajo.
                assertTrue(fila.indexOf(p.get(i).roja().nombre()) < fila.indexOf(p.get(i).azul().nombre()));
            }
            assertTrue(textos(filas.get(0)).contains("Fem · Sub 15 · 54 kg"), textos(filas.get(0)).toString());
            assertTrue(textos(filas.get(3)).contains("Var · Sub 15 · 60 kg"), textos(filas.get(3)).toString());
            // La sesión 2 todavía no tiene peleas: sus dos finales esperan.
            assertTrue(textos(tarjetas.get(1)).contains("2 combates esperan a sus dos esquinas."),
                    textos(tarjetas.get(1)).toString());
            assertTrue(filas(tarjetas.get(1)).isEmpty(), "la tarjeta de la sesión 2 no tiene filas");
            return null;
        });
    }

    @Test
    void unCombateConResultadoDiceQuienGanoConMetodoYPapel() throws Exception {
        sortear();
        var p = peleas(1).get(0);
        sesiones.capturarPapel(EVENTO, p.combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        var root = open();
        FxTest.onFx(() -> {
            var fila = filas(root).get(0);
            var t = textos(fila);
            assertTrue(t.contains("Gana Roja · WP 3:0"), t.toString());
            assertTrue(t.contains("PAPEL"), t.toString());
            assertFalse(t.contains("Por pelear"), t.toString());
            var ganador = etiqueta(fila, p.roja().nombre());
            assertTrue(ganador.getStyle().contains("bold") || ganador.getStyle().contains("700"), ganador.getStyle());
            assertNotNull(ganador.getGraphic(), "el ganador lleva su ✓");
            var perdedor = etiqueta(fila, p.azul().nombre());
            assertFalse(perdedor.getStyle().contains("bold"), perdedor.getStyle());
            assertTrue(textos(root).contains("Primera ronda · 1 de 4 con resultado"), textos(root).toString());
            assertTrue(textos(root).contains("Qué sigue: Pelea o captura la pelea 2."), textos(root).toString());
            return null;
        });
    }

    // ------------------------------------------------------------------ descargar (DSK-083)

    @Test
    void descargarSesionDaElReporteEnPdfYEnExcel() throws Exception {
        sortear();
        var p = peleas(1).get(0);
        sesiones.capturarPapel(EVENTO, p.combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        var root = open();
        FxTest.onFx(() -> {
            // V7 (DSK-109): PDF y Excel son dos botones de la tarjeta, como en la referencia (torneo p.3).
            var pdf = boton(root, "PDF").orElseThrow(() -> new AssertionError("falta el botón PDF: " + textos(root)));
            var excel = boton(root, "Excel").orElseThrow(
                    () -> new AssertionError("falta el botón Excel: " + textos(root)));
            pdf.fire();
            excel.fire();
            assertTrue(textos(root).contains("Guardado: sesion-1-copa-inventada.xlsx"), textos(root).toString());
            return null;
        });
        assertEquals(List.of("sesion-1-copa-inventada.pdf", "sesion-1-copa-inventada.xlsx"),
                List.copyOf(guardados.keySet()));
        var pdf = guardados.get("sesion-1-copa-inventada.pdf");
        var reader = new org.openpdf.text.pdf.PdfReader(pdf);
        var texto = new org.openpdf.text.pdf.parser.PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();
        assertTrue(texto.contains("Copa Inventada") && texto.contains("Sesión 1"), texto);
        assertTrue(texto.contains(p.roja().nombre()) && texto.contains("3:0") && texto.contains("papel"), texto);
        var xlsx = guardados.get("sesion-1-copa-inventada.xlsx");
        assertEquals("PK", new String(xlsx, 0, 2, java.nio.charset.StandardCharsets.US_ASCII));
    }

    // ------------------------------------------------------------------ en vivo y papel desde la fila

    @Test
    void desdeLaFilaSePeleaEnVivoYLasDemasNoPuedenEmpezarOtra() throws Exception {
        sortear();
        var root = open();
        long segundo = peleas(1).get(1).combateId();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la pelea 2"), "Pelear en vivo");
            assertEquals(1, enVivo.size(), "abre la pelea en vivo creada");
            var fila = filas(root).get(1);
            assertTrue(textos(fila).contains("En vivo"), textos(fila).toString());
            assertTrue(item(menu(root, "Más acciones de la pelea 1"), "Pelear en vivo").isDisable(),
                    "con una pelea en vivo, las demás no empiezan otra");
            assertTrue(item(menu(root, "Más acciones de la pelea 1"), "Ya hay una pelea en vivo.").isDisable());
            assertTrue(item(menu(root, "Más acciones de la pelea 2"), "Subir").isDisable());
            assertTrue(item(menu(root, "Más acciones de la pelea 2"), "Ese combate se está peleando.").isDisable());
            return null;
        });
        assertEquals(enVivo.get(0).id(), new CombateRepository(db).find(segundo).orElseThrow().peleaId());
    }

    @Test
    void desdeLaFilaSeCapturaElResultadoDePapel() throws Exception {
        sortear();
        var root = open();
        papel = new SesionesScreen.Papel(Ganador.AZUL, Metodo.RSC, 2, null);
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la pelea 3"), "Capturar resultado de papel");
            var fila = filas(root).get(2);
            assertTrue(textos(fila).contains("Gana Azul · RSC R2"), textos(fila).toString());
            assertTrue(item(menu(root, "Más acciones de la pelea 3"), "Capturar resultado de papel").isDisable());
            assertTrue(item(menu(root, "Más acciones de la pelea 3"), "Ese combate ya tiene resultado.").isDisable());
            assertTrue(item(menu(root, "Más acciones de la pelea 3"), "Mover a otra sesión").isDisable());
            return null;
        });
        assertTrue(peleas(1).get(2).papel());
    }

    // ------------------------------------------------------------------ reacomodar a mano

    @Test
    void subirBajarYAltFlechaCambianElOrdenYLoFijan() throws Exception {
        sortear();
        var antes = peleas(1).stream().map(PeleaSesion::combateId).toList();
        var root = open();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la pelea 3"), "Subir");
            return null;
        });
        assertEquals(List.of(antes.get(0), antes.get(2), antes.get(1), antes.get(3)),
                peleas(1).stream().map(PeleaSesion::combateId).toList());
        assertTrue(peleas(1).get(1).fijado());
        FxTest.onFx(() -> {
            assertEquals("2", textos(filas(root).get(1)).get(0), "la fila se recorre con su nuevo número");
            var primera = filas(root).get(0);
            primera.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, true, false));
            return null;
        });
        assertEquals(List.of(antes.get(2), antes.get(0), antes.get(1), antes.get(3)),
                peleas(1).stream().map(PeleaSesion::combateId).toList());
        FxTest.onFx(() -> {
            assertTrue(item(menu(root, "Más acciones de la pelea 1"), "Subir").isDisable(), "la primera no sube");
            assertTrue(item(menu(root, "Más acciones de la pelea 4"), "Bajar").isDisable(), "la última no baja");
            return null;
        });
    }

    @Test
    void moverAOtraSesionDesdeElMenu() throws Exception {
        sortear();
        long movido = peleas(1).get(0).combateId();
        destino = 2;
        var root = open();
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de la pelea 1"), "Mover a otra sesión");
            var tarjetas = cartas(root);
            assertEquals(3, filas(tarjetas.get(0)).size(), "la sesión 1 se queda con tres");
            assertEquals(1, filas(tarjetas.get(1)).size(), "la sesión 2 recibe la pelea movida");
            // La pelea movida más los dos combates de la ronda que esperan a sus esquinas: el total que la tarjeta muestra.
            assertTrue(textos(root).contains("Segunda ronda · 0 de 3 con resultado"), textos(root).toString());
            return null;
        });
        assertEquals(movido, peleas(2).get(0).combateId());
        assertEquals(List.of("SESION_MOVIDA"), new FuncionRepository(db).bitacora(EVENTO).stream()
                .filter(t -> t.startsWith("SESION_")).toList());
    }

    // ------------------------------------------------------------------ vacío y registro

    @Test
    void sinSorteoInvitaAIrADivisiones() throws Exception {
        var root = open();
        FxTest.onFx(() -> {
            var t = textos(root);
            assertTrue(t.contains("Aún no hay sesiones. Aparecen cuando una llave tiene su sorteo."), t.toString());
            boton(root, "Ir a Divisiones").orElseThrow().fire();
            return null;
        });
        assertEquals(List.of(DivisionesScreen.ID), fueA);
    }

    @Test
    void seRegistraYEstaEnLaBarraLateralDebajoDeTorneo() throws Exception {
        var screens = new Screens<Node>();
        SesionesScreen.register(screens, query, sesiones, fueA::add, acciones);
        assertTrue(screens.all().stream().anyMatch(s -> s.id().equals(SesionesScreen.ID)
                && s.title().equals("Sesiones")));
        var ids = Nav.STEPS_CON_TORNEO.stream().map(i -> i.id()).toList();
        assertEquals(ids.indexOf(ConcentradoScreen.TORNEO) + 1, ids.indexOf(SesionesScreen.ID),
                "«Sesiones» va debajo de «Torneo»");
        assertEquals(List.of("funcion", ConcentradoScreen.TORNEO, SesionesScreen.ID, Nav.JUECES, "rounds", "resultado"),
                ids, "el orden del evento");
        assertTrue(Nav.STEPS_CON_TORNEO.containsAll(Nav.STEPS), "los cuatro pasos de la pelea no cambian");
    }

    // ------------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLasSesionesEnClaroYOscuro() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        var vacia = FxTest.onFx(this::pantalla);
        capturar(out, "sesiones-vacia", vacia);
        sortear();
        var p = peleas(1);
        sesiones.capturarPapel(EVENTO, p.get(0).combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        sesiones.capturarPapel(EVENTO, p.get(1).combateId(), Ganador.AZUL, Metodo.RSC, 2, null);
        sesiones.mover(EVENTO, p.get(3).combateId(), 3);
        sesiones.pelearEnVivo(EVENTO, p.get(2).combateId());
        var llena = FxTest.onFx(this::pantalla);
        capturar(out, "sesiones-1", llena);
    }

    // ------------------------------------------------------------------ auxiliares

    private static MenuItem item(com.sigebox.central.ui.theme.ActionMenu menu, String texto) {
        return menu.getItems().stream().filter(i -> texto.equals(i.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("sin opción " + texto));
    }

    /** Las tarjetas de sesión (una por sesión, DSK-109), en orden. */
    private static List<Node> cartas(Node root) {
        return all(root).stream().filter(n -> n.getStyleClass().contains("sesion-card")).toList();
    }

    private static List<Node> filas(Node root) {
        return all(root).stream().filter(n -> n.getStyleClass().contains("sesion-fila")).toList();
    }

    private static Label etiqueta(Node fila, String texto) {
        return all(fila).stream().filter(n -> n instanceof Label l && texto.equals(l.getText()))
                .map(Label.class::cast).findFirst().orElseThrow(() -> new AssertionError("sin " + texto));
    }

    private Node pantalla() {
        var page = new VBox(new SesionesScreen(query, sesiones, fueA::add, acciones).build());
        page.getStyleClass().add("content");
        return page;
    }

    private Parent open() throws Exception {
        return FxTest.onFx(() -> {
            var root = new StackPane(new SesionesScreen(query, sesiones, fueA::add, acciones).build());
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, 1280, 800);
            Theme.apply(scene);
            scenes.add(scene);
            root.applyCss();
            root.layout();
            return root;
        });
    }

    private void capturar(Path out, String nombre, Node pantalla) throws Exception {
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            var img = FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return captura(pantalla);
            });
            write(out.resolve(nombre + "-" + sufijo + ".png"), img);
        }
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
