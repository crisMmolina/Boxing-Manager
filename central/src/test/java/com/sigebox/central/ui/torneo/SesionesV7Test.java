package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.SesionService.PeleaSesion;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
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
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-109 · Sesiones v7 (docs/design/v7.md §8.2 receta 16, §5.5, §5.6, §5.12; referencia torneo.pdf p.3): una tarjeta
 * por sesión, la tabla con franjas de esquina, el resultado en el color del ganador con su insignia «papel» y la fila
 * «Por definir» con su explicación. Datos inventados.
 */
class SesionesV7Test {

    private static final String EVENTO = "ev-sesiones-v7";
    private static final String DEFINE = "Espera el resultado que define esta esquina";
    private static final Color ROJA = Color.web("#B22234");
    private static final Color AZUL = Color.web("#1F4FA8");

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private SesionService sesiones;
    private final List<Scene> scenes = new ArrayList<>();

    private final SesionesScreen.Acciones acciones = new SesionesScreen.Acciones() {
        @Override
        public void enVivo(com.sigebox.core.model.Pelea pelea) {
        }

        @Override
        public Optional<SesionesScreen.Papel> papel(PeleaSesion pelea) {
            return Optional.empty();
        }

        @Override
        public OptionalInt sesion(PeleaSesion pelea, int cuantas) {
            return OptionalInt.empty();
        }

        @Override
        public String guardar(javafx.stage.Window owner, String nombre, byte[] datos) {
            return null;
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

    // ------------------------------------------------------------------ datos

    private static FilaConcentrado inscrito(int fila, String nombre, String club, String peso) {
        return FilaConcentrado.cruda(fila, nombre, club, "Femenil", "SUB 15", peso);
    }

    /** Cinco divisiones de dos inscritos: cinco combates en la primera ronda, es decir, en la sesión 1. */
    private void cincoCombates() {
        var filas = new ArrayList<FilaConcentrado>();
        var pesos = List.of("54", "57", "60", "63", "66");
        for (int k = 0; k < pesos.size(); k++) {
            filas.add(inscrito(2 + 2 * k, "Ana Ficticia " + k, "Club Norte", pesos.get(k)));
            filas.add(inscrito(3 + 2 * k, "Berta Ficticia " + k, "Club Sur", pesos.get(k)));
        }
        torneo.revisar(EVENTO, filas);
        torneo.confirmar(EVENTO);
        torneo.divisiones(EVENTO).forEach(d -> torneo.sortear(EVENTO, d.id()));
    }

    /** Una división de tres inscritos: la final de la sesión 2 espera a la esquina que define el combate de la 1. */
    private void tresInscritos() {
        torneo.revisar(EVENTO, List.of(
                inscrito(2, "Ana Ficticia Uno", "Club Norte", "54"),
                inscrito(3, "Berta Ficticia Dos", "Club Sur", "54"),
                inscrito(4, "Carla Ficticia Tres", "Club Este", "54")));
        torneo.confirmar(EVENTO);
        torneo.divisiones(EVENTO).forEach(d -> torneo.sortear(EVENTO, d.id()));
    }

    private List<PeleaSesion> peleas(int sesion) {
        return sesiones.sesiones(EVENTO).get(sesion - 1).peleas();
    }

    // ------------------------------------------------------------------ tarjetas

    @Test
    void cadaSesionDiceNDeMConResultado() throws Exception {
        cincoCombates();
        var p = peleas(1);
        for (int i = 0; i < 3; i++) {
            sesiones.capturarPapel(EVENTO, p.get(i).combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        }
        var root = open();
        FxTest.onFx(() -> {
            var t = textos(root);
            assertTrue(t.contains("SESIÓN 1"), t.toString());
            assertTrue(t.contains("Primera ronda · 3 de 5 con resultado"), t.toString());
            return null;
        });
    }

    @Test
    void elResultadoVaEnElColorDelGanadorConMetodo() throws Exception {
        cincoCombates();
        var p = peleas(1);
        sesiones.capturarPapel(EVENTO, p.get(0).combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        sesiones.capturarPapel(EVENTO, p.get(1).combateId(), Ganador.AZUL, Metodo.RSC, 2, null);
        var root = open();
        FxTest.onFx(() -> {
            var roja = etiqueta(root, "Gana Roja · WP 3:0");
            assertTrue(roja.getStyleClass().contains("resultado-red"), roja.getStyleClass().toString());
            assertEquals(ROJA, roja.getTextFill(), "el resultado de la Roja va en su color");
            var azul = etiqueta(root, "Gana Azul · RSC R2");
            assertTrue(azul.getStyleClass().contains("resultado-blue"), azul.getStyleClass().toString());
            assertEquals(AZUL, azul.getTextFill(), "el resultado de la Azul va en su color");
            return null;
        });
    }

    @Test
    void elResultadoDePapelLlevaSuInsignia() throws Exception {
        cincoCombates();
        sesiones.capturarPapel(EVENTO, peleas(1).get(0).combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        var root = open();
        FxTest.onFx(() -> {
            var insignia = etiqueta(root, "PAPEL");
            assertTrue(insignia.getStyleClass().contains("insignia-papel"), insignia.getStyleClass().toString());
            // Sin resultado de papel no hay insignia: la pelea 2 aún no tiene resultado.
            assertEquals(1, all(root).stream().filter(n -> n instanceof Label l && "PAPEL".equals(l.getText()))
                    .count(), "solo el resultado de papel lleva insignia");
            return null;
        });
    }

    @Test
    void unaEsquinaPorDefinirExplicaQueEspera() throws Exception {
        tresInscritos();
        var root = open();
        FxTest.onFx(() -> {
            var t = textos(root);
            assertTrue(t.contains(DEFINE), t.toString());
            assertTrue(t.contains("Por definir"), t.toString());
            return null;
        });
    }

    // ------------------------------------------------------------------ encabezado y descarga

    @Test
    void encabezadoTorneoSesionesConSuAyuda() throws Exception {
        cincoCombates();
        var root = open();
        FxTest.onFx(() -> {
            var encabezado = all(root).stream().filter(n -> n instanceof PageHeader).map(PageHeader.class::cast)
                    .findFirst().orElseThrow();
            assertEquals("TORNEO", encabezado.eyebrowText());
            assertEquals("SESIONES", encabezado.titleShown());
            var t = textos(root);
            assertTrue(t.contains("La sesión 1 reúne la primera ronda de todas las divisiones; la 2, la segunda. "
                    + "Reordena con Alt + flecha."), t.toString());
            return null;
        });
    }

    @Test
    void descargaEnPdfYEnExcelDesdeLaTarjeta() throws Exception {
        cincoCombates();
        var root = open();
        FxTest.onFx(() -> {
            assertTrue(boton(root, "PDF").isPresent(), "falta el botón PDF");
            assertTrue(boton(root, "Excel").isPresent(), "falta el botón Excel");
            return null;
        });
    }

    // ------------------------------------------------------------------ anchos

    /** Una sesión larga (doce combates) con nombres y clubes largos: la prueba de que nada se corta. */
    private void sesionLarga() {
        var filas = new ArrayList<FilaConcentrado>();
        var pesos = List.of("54", "57", "60", "63", "66", "70");
        for (int k = 0; k < pesos.size(); k++) {
            filas.add(inscrito(2 + 2 * k, "Ana Maria Fernanda de la Santisima Trinidad " + k, "Club Deportivo Norte "
                    + "Inventado de la Colonia Centro", pesos.get(k)));
            filas.add(inscrito(3 + 2 * k, "Berta Josefina Rosario del Carmen Ficticia " + k, "Club Sur "
                    + "Inventado Numero Dos", pesos.get(k)));
        }
        torneo.revisar(EVENTO, filas);
        torneo.confirmar(EVENTO);
        torneo.divisiones(EVENTO).forEach(d -> torneo.sortear(EVENTO, d.id()));
    }

    @Test
    void ningunTextoSeCortaConPuntosASuAncho() throws Exception {
        sesionLarga();
        sesiones.capturarPapel(EVENTO, peleas(1).get(0).combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        var root = open();
        FxTest.onFx(() -> {
            var cortados = all(root).stream().filter(n -> n instanceof Text t && t.getText().contains("…"))
                    .map(n -> ((Text) n).getText()).toList();
            assertEquals(List.of(), cortados, "ningún texto se corta a 1280 px");
            return null;
        });
    }

    @Test
    void losEncabezadosQuedanSobreSuColumna() throws Exception {
        cincoCombates();
        var root = open();
        FxTest.onFx(() -> {
            var encabezado = etiqueta(root, "DIVISIÓN");
            var celda = all(root).stream().filter(n -> n instanceof Label l && "Fem · Sub 15 · 54 kg".equals(l.getText()))
                    .findFirst().orElseThrow(() -> new AssertionError("sin la división " + textos(root)));
            // La celda y su encabezado comparten el mismo borde izquierdo (una columna, no dos).
            assertEquals(encabezado.localToScene(0, 0).getX(), celda.localToScene(0, 0).getX(), 2.0);
            return null;
        });
    }

    @Test
    void laFilaQueSigueEsLaPeleaEnVivoSiLaHay() throws Exception {
        cincoCombates();
        var p = peleas(1);
        sesiones.pelearEnVivo(EVENTO, p.get(3).combateId());
        var root = open();
        FxTest.onFx(() -> {
            var resaltadas = all(root).stream().filter(n -> n.getStyleClass().contains("siguiente-red")).toList();
            assertEquals(1, resaltadas.size(), "una sola fila resaltada");
            assertEquals(p.get(3).combateId(), resaltadas.get(0).getUserData(), "la resaltada es la que pelea en vivo");
            return null;
        });
    }

    @Test
    void laSesionSinPeleasDiceCuantosCombatesEsperanConResultado() throws Exception {
        // La final de la sesión 2 tiene una esquina por definir: no hay pelea todavía, pero sí un combate que espera.
        tresInscritos();
        var root = open();
        FxTest.onFx(() -> {
            assertTrue(textos(root).contains("Segunda ronda · 0 de 1 con resultado"), textos(root).toString());
            return null;
        });
    }

    @Test
    void enLaVentanaMinimaPdfExcelYLosMenusQuedanDentro() throws Exception {
        sesionLarga();
        sesiones.capturarPapel(EVENTO, peleas(1).get(0).combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        var v = FxTest.onFx(() -> ventana(1100, 700));
        FxTest.onFx(() -> {
            var root = v.escena().getRoot();
            root.applyCss();
            root.layout();
            // Lo que se ve de la página: lo que queda fuera de su área está cortado (HbarPolicy.NEVER).
            var area = v.pagina().localToScene(v.pagina().getBoundsInLocal());
            var fuera = new ArrayList<String>();
            for (var n : all(root)) {
                String nombre = null;
                if (n instanceof Button b && ("PDF".equals(b.getText()) || "Excel".equals(b.getText()))) {
                    nombre = b.getText();
                } else if (n instanceof ActionMenu m) {
                    nombre = m.getAccessibleText();
                }
                if (nombre == null) {
                    continue;
                }
                var caja = n.localToScene(n.getBoundsInLocal());
                if (caja.getMinX() < area.getMinX() - 0.5 || caja.getMaxX() > area.getMaxX() + 0.5) {
                    fuera.add(nombre + " (hasta x " + Math.round(caja.getMaxX()) + ", la página llega a "
                            + Math.round(area.getMaxX()) + ")");
                }
            }
            assertEquals(List.of(), fuera, "PDF, Excel y cada ⋯ enteros dentro de la ventana de 1100 px");
            // Ninguna insignia «PAPEL» se encima con un ⋯ (la columna de resultado no se desborda hacia el menú).
            var menus = all(root).stream().filter(n -> n instanceof ActionMenu)
                    .map(n -> n.localToScene(n.getBoundsInLocal())).toList();
            var encimadas = all(root).stream().filter(n -> n instanceof Label l && "PAPEL".equals(l.getText()))
                    .map(n -> n.localToScene(n.getBoundsInLocal()))
                    .filter(p -> menus.stream().anyMatch(p::intersects)).count();
            assertEquals(0, encimadas, "ninguna insignia PAPEL se encima con un ⋯ a 1100 px");
            var cortados = all(root).stream().filter(n -> n instanceof Text t && t.getText().contains("…"))
                    .map(n -> ((Text) n).getText()).toList();
            assertEquals(List.of(), cortados, "ningún texto se corta con «…» a 1100 px");
            return null;
        });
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
        capturar(out, "sesiones-vacia");
        cincoCombates();
        // Una división de tres inscritos: su final de la sesión 2 tiene una esquina por definir.
        long tres = torneo.crearDivision(EVENTO, "femenil", "Juvenil", "70");
        for (var nombre : List.of("Rosa Ficticia", "Sara Ficticia", "Tania Ficticia")) {
            torneo.agregarInscrito(EVENTO, tres, nombre, "Club Oeste");
        }
        torneo.sortear(EVENTO, tres);
        var p = peleas(1);
        // p.get(0) es la división de tres (sin resultado: su final queda por definir); los resultados van a Sub 15.
        sesiones.capturarPapel(EVENTO, p.get(1).combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        sesiones.capturarPapel(EVENTO, p.get(2).combateId(), Ganador.AZUL, Metodo.RSC, 2, null);
        sesiones.pelearEnVivo(EVENTO, p.get(3).combateId());
        capturar(out, "sesiones-1");
        capturar(out, "sesiones-2", 1.0);
        // El ancho mínimo de la app (App.java:161): PDF, Excel y los ⋯ tienen que verse completos.
        capturar(out, "sesiones-1100", 0, 1100, 700);
        Files.copy(out.resolve("sesiones-1-claro.png"), out.resolve("1280.png"),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLaSesionLarga() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        sesionLarga();
        sesiones.capturarPapel(EVENTO, peleas(1).get(0).combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
        capturar(out, "sesiones-larga");
    }

    // ------------------------------------------------------------------ auxiliares

    private static Label etiqueta(Node raiz, String texto) {
        return all(raiz).stream().filter(n -> n instanceof Label l && texto.equals(l.getText())).map(Label.class::cast)
                .findFirst().orElseThrow(() -> new AssertionError("sin «" + texto + "» en " + textos(raiz)));
    }

    private Node pantalla() {
        var page = new VBox(new SesionesScreen(query, sesiones, s -> { }, acciones).build());
        page.getStyleClass().add("content");
        page.setAlignment(Pos.TOP_CENTER);
        return page;
    }

    private Parent open() throws Exception {
        return FxTest.onFx(() -> {
            var root = new StackPane(new SesionesScreen(query, sesiones, s -> { }, acciones).build());
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, 1280, 800);
            Theme.apply(scene);
            scenes.add(scene);
            root.applyCss();
            root.layout();
            return root;
        });
    }

    /** Claro y oscuro a 1280×800, dentro de la app: barra lateral v7 y fondo de la app (como DivisionesV7Test). */
    private void capturar(Path out, String nombre) throws Exception {
        capturar(out, nombre, 0);
    }

    /** {@code desplazamiento} de 0 (arriba) a 1 (abajo) de la página, para ver lo que queda debajo del pliegue. */
    private void capturar(Path out, String nombre, double desplazamiento) throws Exception {
        capturar(out, nombre, desplazamiento, 1280, 800);
    }

    /** Lo mismo a otro tamaño de ventana (1100×700 es el mínimo de la app, App.java:161). */
    private void capturar(Path out, String nombre, double desplazamiento, double ancho, double alto) throws Exception {
        for (var mode : Theme.Mode.values()) {
            String sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            var img = FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return captura(desplazamiento, ancho, alto);
            });
            write(out.resolve(nombre + "-" + sufijo + ".png"), img);
        }
    }

    /** La ventana de la app como la arma App.java: barra lateral v7 y la página en su desplazamiento sin barra horizontal. */
    private record Ventana(Scene escena, ScrollPane pagina) {}

    private Ventana ventana(double ancho, double alto) {
        var root = new BorderPane();
        root.getStyleClass().add("app-root");
        var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
        Nav.apply(bar, SesionesScreen.ID);
        bar.showProgress(query.nombreEvento(EVENTO), 0, 0);
        root.setLeft(bar);
        var scroll = new ScrollPane(pantalla());
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        root.setCenter(new StackPane(scroll));
        var scene = new Scene(root, ancho, alto);
        scenes.add(scene);
        Theme.apply(scene);
        return new Ventana(scene, scroll);
    }

    private WritableImage captura(double desplazamiento, double ancho, double alto) {
        var v = ventana(ancho, alto);
        var scene = v.escena();
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        v.pagina().setVvalue(desplazamiento);
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        scene.snapshot(null); // el primer dibujo de una escena nueva sale a medias (ResultadoV7Test)
        return scene.snapshot(null);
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
