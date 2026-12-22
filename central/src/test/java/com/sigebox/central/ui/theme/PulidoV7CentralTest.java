package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.FilaConcentrado;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-123 · Pulido v7 de la central (docs/design/v7.md §2.1, §3.1, §4.1, §5.15, §5.16; spec 013 recorrido QA-015):
 * fondo Niebla/Marino, Montserrat en los textos, un solo estilo para «Qué sigue», la marca «BOX» en rojo esquina,
 * «Aprobar» distinguible de su tarjeta en oscuro y las cifras de los rounds en el color de texto. Los colores se leen
 * de los tokens de la guía, no se repiten a mano. Datos inventados.
 */
class PulidoV7CentralTest {

    private static final Color SUPERFICIE_CLARO = Color.web("#FFFFFF");
    private static final Color SUPERFICIE_OSCURO = Color.web("#132B52");
    private static final Color LINEA_CLARO = Color.web("#E5E9EE");
    private static final Color LINEA_OSCURO = Color.web("#2A4470");
    private static final Color TEXTO_2_CLARO = Color.web("#2E3D5F");
    private static final Color TEXTO_2_OSCURO = Color.web("#B9C6DE");
    private static final Color TEXTO_CLARO = Color.web("#0A1F44");
    private static final Color TEXTO_OSCURO = Color.web("#F3F5F9");
    private static final Color ROJO_ESQUINA_CLARO = Color.web("#B22234");
    private static final Color ROJO_ESQUINA_OSCURO = Color.web("#FF7A8A");

    @TempDir
    Path dir;

    private Database db;
    private FuncionService funciones;
    private final List<Database> abiertas = new ArrayList<>();

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(Theme::loadFonts); // sin Montserrat cargada, la familia que lee la prueba sería «System»
    }

    @BeforeEach
    void abrir() {
        db = Database.open(dir.resolve("sigebox.db"));
        funciones = new FuncionService(db, new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 11, 9)));
    }

    @AfterEach
    void cerrar() throws Exception {
        db.close();
        abiertas.forEach(Database::close);
        abiertas.clear();
        if (Theme.mode() != Theme.Mode.LIGHT) {
            FxTest.onFx(() -> Theme.toggle()); // Theme es global: cada prueba empieza en claro
        }
        Theme.setReducedMotion(null);
    }

    // ---- Fixtures ----

    /** Pone el tema pedido (global) y devuelve el nodo raíz de Evento con la hoja del tema ya aplicada. */
    private Region evento(Theme.Mode modo) throws Exception {
        return FxTest.onFx(() -> {
            if (Theme.mode() != modo) {
                Theme.toggle();
            }
            var pantallas = new Screens<Node>();
            FuncionScreen.register(pantallas, new FuncionFlow(funciones, new FuncionQuery(db)), () -> { });
            var node = (Region) pantallas.all().get(0).factory().get();
            var scene = new Scene(new StackPane(node), 1280, 800);
            Theme.apply(scene);
            node.applyCss();
            node.layout();
            return node;
        });
    }

    private static List<Node> todos(Node raiz) {
        var out = new ArrayList<Node>();
        out.add(raiz);
        if (raiz instanceof javafx.scene.Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(todos(c)));
        }
        return out;
    }

    // ---- Lectura de colores y fuentes ----

    private static Color fondo(Region n) {
        var fills = n.getBackground() == null ? List.<javafx.scene.layout.BackgroundFill>of()
                : n.getBackground().getFills();
        return fills.isEmpty() ? null : (Color) fills.get(0).getFill();
    }

    private static Color borde(Region n) {
        var strokes = n.getBorder() == null ? List.<javafx.scene.layout.BorderStroke>of()
                : n.getBorder().getStrokes();
        return strokes.isEmpty() ? null : (Color) strokes.get(0).getTopStroke();
    }

    private static double luminancia(Color c) {
        return 0.2126 * lineal(c.getRed()) + 0.7152 * lineal(c.getGreen()) + 0.0722 * lineal(c.getBlue());
    }

    private static double lineal(double v) {
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    private static double contraste(Color a, Color b) {
        double l1 = luminancia(a);
        double l2 = luminancia(b);
        return (Math.max(l1, l2) + 0.05) / (Math.min(l1, l2) + 0.05);
    }

    private static String sinMayusculas(Color c) {
        return String.format("#%02X%02X%02X", Math.round(c.getRed() * 255), Math.round(c.getGreen() * 255),
                Math.round(c.getBlue() * 255));
    }

    // ---- Pruebas ----

    @Test
    void elFondoDeLaAppEsNieblaOMarino() throws Exception {
        // La raíz de la pantalla (no un hijo: una tarjeta gris no cuenta como fondo de la app).
        var claro = evento(Theme.Mode.LIGHT);
        assertNotNull(fondo(claro), "la raíz de Evento no pinta fondo: debe ir en Niebla (§2.1)");
        assertEquals("#F3F5F9", sinMayusculas(fondo(claro)), "en claro el fondo debe ser Niebla (§2.1)");
        var oscuro = evento(Theme.Mode.DARK);
        assertNotNull(fondo(oscuro), "la raíz de Evento no pinta fondo: debe ir en Marino (§2.1)");
        assertEquals("#0A1F44", sinMayusculas(fondo(oscuro)), "en oscuro el fondo debe ser Marino (§2.1)");
    }

    @Test
    void losTextosDeLaCentralVanEnMontserrat() throws Exception {
        for (var modo : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
            var raiz = evento(modo);
            var fuera = new ArrayList<String>();
            var contados = new int[] {0};
            FxTest.onFx(() -> {
                for (var n : todos(raiz)) {
                    if (!n.isVisible() || !n.isManaged()) {
                        continue;
                    }
                    String texto = n instanceof Labeled l ? l.getText() : n instanceof Text t ? t.getText() : null;
                    if (texto == null || texto.isBlank()) {
                        continue;
                    }
                    contados[0]++;
                    var familia = n instanceof Labeled l ? l.getFont().getFamily() : ((Text) n).getFont().getFamily();
                    if (!familia.startsWith("Montserrat")) {
                        fuera.add(texto + " → " + familia);
                    }
                }
                return null;
            });
            assertTrue(contados[0] > 0, "Evento no muestra textos que medir");
            assertTrue(fuera.isEmpty(), "textos fuera de Montserrat en " + modo + ": " + fuera);
        }
    }

    @Test
    void elQueSigueTieneUnSoloEstiloV7() throws Exception {
        for (var modo : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
            var raiz = evento(modo);
            var superficie = modo == Theme.Mode.LIGHT ? SUPERFICIE_CLARO : SUPERFICIE_OSCURO;
            var linea = modo == Theme.Mode.LIGHT ? LINEA_CLARO : LINEA_OSCURO;
            var texto2 = modo == Theme.Mode.LIGHT ? TEXTO_2_CLARO : TEXTO_2_OSCURO;
            var avisos = FxTest.onFx(() -> todos(raiz).stream()
                    .filter(n -> n instanceof Labeled && n.getStyleClass().contains("next-step"))
                    .map(n -> (Labeled) n).toList());
            assertFalse(avisos.isEmpty(), "Evento no muestra el «Qué sigue»");
            for (var aviso : avisos) {
                assertEquals(superficie, fondo(aviso), "«Qué sigue» debe ir en superficie (" + modo + "): " + aviso.getText());
                assertEquals(linea, borde(aviso), "«Qué sigue» debe llevar borde línea (" + modo + ")");
                assertEquals(texto2, FxTest.onFx(() -> (Color) aviso.getTextFill()),
                        "«Qué sigue» debe ir en texto-2 (" + modo + ")");
            }
        }
    }

    @Test
    void laMarcaEnOscuroUsaRojoEsquina() throws Exception {
        for (var modo : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
            var esperado = modo == Theme.Mode.LIGHT ? ROJO_ESQUINA_CLARO : ROJO_ESQUINA_OSCURO;
            var color = FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                var nav = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, "rounds", id -> { });
                var scene = new Scene(new StackPane(nav), 240, 800);
                Theme.apply(scene);
                nav.applyCss();
                nav.layout();
                // «BOX» es la palabra roja: la ruta roja más a la derecha (la esquina roja del ring va a la izquierda).
                // Logo guarda en userData el relleno original (#B22234) de cada ruta, sea cual sea el tema.
                return todos(nav).stream().filter(n -> n instanceof SVGPath p
                                && "#B22234".equalsIgnoreCase(String.valueOf(p.getUserData())))
                        .map(n -> (SVGPath) n)
                        .max(java.util.Comparator.comparingDouble(p -> p.getBoundsInParent().getMinX()))
                        .map(SVGPath::getFill)
                        .map(c -> (Color) c)
                        .orElse(null);
            });
            assertNotNull(color, "la barra no dibuja la marca BOX en " + modo);
            assertEquals(sinMayusculas(esperado), sinMayusculas(color),
                    "«BOX» en " + modo + " debe ir en rojo-esquina (§4.1)");
        }
    }

    @Test
    void aprobarEnOscuroSeDistingueDeSuTarjeta() throws Exception {
        for (var modo : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
            var resultado = FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                var aprobar = new Button("Aprobar");
                aprobar.getStyleClass().addAll("primary", "aprobar");
                var tarjeta = new VBox(aprobar);
                tarjeta.getStyleClass().add("juez-tarjeta");
                var pantalla = new VBox(tarjeta);
                pantalla.getStyleClass().add("jueces");
                var scene = new Scene(new StackPane(pantalla), 400, 300);
                Theme.apply(scene);
                pantalla.applyCss();
                pantalla.layout();
                var tarjetaColor = fondo(tarjeta);
                var fondoBoton = fondo(aprobar);
                var bordeBoton = borde(aprobar);
                double c1 = fondoBoton == null ? 1 : contraste(fondoBoton, tarjetaColor);
                double c2 = bordeBoton == null ? 1 : contraste(bordeBoton, tarjetaColor);
                return Math.max(c1, c2);
            });
            assertTrue(resultado >= 3.0,
                    "«Aprobar» (" + modo + ") tiene " + String.format("%.2f", resultado) + ":1 contra su tarjeta; pide 3:1");
        }
    }

    /**
     * Evento en curso con su torneo, como la captura p2 de QA-015: sorteado, con la pelea 1 empezada. El hueco entre la
     * fila de arriba (sesión y divisiones) y «PELEAS DEL EVENTO» debe ser el espacio de la columna (16 px), no más.
     */
    @Test
    void laTablaDePeleasVaA16PxDeLaFilaDeArriba() throws Exception {
        for (var modo : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
            for (var medida : List.of(new double[] {1280, 800}, new double[] {1100, 700})) {
                var raiz = eventoEnCurso(modo, medida[0], medida[1]);
                var tabla = FxTest.onFx(() -> tablaDePeleas(raiz));
                var padre = tabla.getParent();
                var hijos = padre.getChildrenUnmodifiable();
                var fila = hijos.get(hijos.indexOf(tabla) - 1);
                // Lo que se ve: el borde inferior de la tarjeta más baja de la fila (no el alto reservado por la fila).
                double hueco = FxTest.onFx(() -> {
                    double tope = tabla.localToScene(tabla.getLayoutBounds()).getMinY();
                    double fondo = ((javafx.scene.Parent) fila).getChildrenUnmodifiable().stream()
                            .mapToDouble(c -> c.localToScene(c.getLayoutBounds()).getMaxY()).max().orElseThrow();
                    return tope - fondo;
                });
                String donde = modo + " " + medida[0] + "x" + medida[1];
                // El hueco no puede mudarse dentro de la tarjeta más alta: bajo su último contenido queda solo el relleno.
                double[] vacio = FxTest.onFx(() -> {
                    var mas = ((javafx.scene.Parent) fila).getChildrenUnmodifiable().stream()
                            .map(c -> (Region) c)
                            .max(java.util.Comparator.comparingDouble(c -> c.localToScene(c.getLayoutBounds()).getMaxY()
                                    - c.localToScene(c.getLayoutBounds()).getMinY()))
                            .orElseThrow();
                    var fondo = mas.localToScene(mas.getLayoutBounds()).getMaxY();
                    var contenido = mas.getChildrenUnmodifiable().stream()
                            .mapToDouble(c -> c.localToScene(c.getLayoutBounds()).getMaxY()).max().orElseThrow();
                    return new double[] {fondo - contenido, mas.getPadding().getBottom()};
                });
                assertEquals(vacio[1], vacio[0], 1.0,
                        "hueco bajo el último contenido de la tarjeta más alta (" + donde + ")");
                assertTrue(hueco >= 0, "la tabla se pisa con la fila de arriba (" + donde + "): " + hueco);
                assertEquals(16.0, hueco, 0.5, "hueco entre la fila de arriba y «PELEAS DEL EVENTO» (" + donde + ")");
            }
        }
    }

    /** La tarjeta «PELEAS DEL EVENTO» dentro de la pantalla. */
    private static Region tablaDePeleas(Region raiz) {
        return todos(raiz).stream()
                .filter(n -> n instanceof Region r && r.getStyleClass().contains("tarjeta-v7")
                        && todos(r).stream().anyMatch(h -> h instanceof Labeled l
                                && "PELEAS DEL EVENTO".equals(l.getText())))
                .map(n -> (Region) n)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Evento no muestra «PELEAS DEL EVENTO»"));
    }

    /** Un evento en curso con torneo y la pelea 1 empezada, con la pantalla de Evento a {@code ancho} × {@code alto}. */
    private Region eventoEnCurso(Theme.Mode modo, double ancho, double alto) throws Exception {
        // Una base nueva por medida: cada evento empieza sin peleas abiertas.
        var base = Database.open(Files.createTempDirectory(dir, "evento").resolve("sigebox.db"));
        abiertas.add(base);
        var fights = new FightService(base, new SeatTokens(), () -> LocalDate.of(2026, 11, 3));
        var fun = new FuncionService(base, fights);
        var torneo = new TorneoService(base);
        var resultados = new ResultService(base, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        var combates = new CombateService(base, torneo, fights, resultados);
        var sesiones = new SesionService(base, torneo, combates);
        var delEvento = new PeleasDelEvento(base, torneo, combates, sesiones, fun);
        var flow = new FuncionFlow(fun, new FuncionQuery(base)).conTorneo(delEvento, combates);
        var consulta = new TorneoQuery(base, flow::funcionId).conCombates(combates);
        var id = fun.crear("Noche de box Iztapalapa", LocalDate.of(2026, 11, 3), 3, 5, List.of()).id();
        torneo.revisar(id, filasDelConcentrado());
        torneo.descartar(id, 18);
        var divisiones = torneo.confirmar(id);
        var varonil60 = divisiones.stream().filter(d -> d.peso().contains("60")).findFirst().orElseThrow();
        var femenil54 = divisiones.stream().filter(d -> d.peso().contains("54")).findFirst().orElseThrow();
        torneo.sortear(id, varonil60.id());
        torneo.sortear(id, femenil54.id());
        combates.llave(id, varonil60.id());
        combates.llave(id, femenil54.id());
        torneo.bloquear(id, varonil60.id());
        flow.start();
        return FxTest.onFx(() -> {
            if (Theme.mode() != modo) {
                Theme.toggle();
            }
            var pantallas = new Screens<Node>();
            FuncionScreen.register(pantallas, flow, () -> { }, null, consulta, pelea -> { });
            var node = (Region) pantallas.all().get(0).factory().get();
            node.setMaxWidth(1100); // la columna de la central, como en el recorrido
            var marco = new BorderPane(node);
            var lateral = new Region();
            lateral.setPrefWidth(240); // la barra lateral de la central
            marco.setLeft(lateral);
            var escena = new Scene(marco, ancho, alto);
            Theme.apply(escena);
            marco.applyCss(); // el marco da el ancho de la columna; sin él, la pantalla mide su preferido
            marco.layout();
            return node;
        });
    }

    /** Las filas del concentrado del recorrido: ocho varoniles de 60, cuatro femeniles de 54 y tres de otras divisiones. */
    private static List<FilaConcentrado> filasDelConcentrado() {
        var clubes = List.of("Club Norte", "Club Sur", "Club Este", "Club Oeste");
        var filas = new ArrayList<FilaConcentrado>();
        var nombres = List.of("Luis Ficticio Uno", "Mario Ficticio Dos", "Nico Ficticio Tres", "Oscar Ficticio Cuatro",
                "Pablo Ficticio Cinco", "Raúl Ficticio Seis", "Sergio Ficticio Siete", "Tomás Ficticio Ocho");
        for (int i = 0; i < nombres.size(); i++) {
            filas.add(FilaConcentrado.cruda(3 + i, nombres.get(i), clubes.get(i % clubes.size()), "Varonil", "SUB 17", "60"));
        }
        var femeninas = List.of("Berta Ficticia", "Elena Ficticia", "Carla Ficticia", "Dora Ficticia");
        for (int i = 0; i < femeninas.size(); i++) {
            filas.add(FilaConcentrado.cruda(11 + i, femeninas.get(i), clubes.get(i), "Femenil", "SUB 15", "54"));
        }
        filas.add(FilaConcentrado.cruda(15, "Gael Ficticio Nueve", "Club Centro", "Varonil", "SUB 19", "75"));
        filas.add(FilaConcentrado.cruda(16, "Hugo Ficticio Diez", "Club Norte", "Varonil", "SUB 19", "75"));
        filas.add(FilaConcentrado.cruda(18, "Iván Ficticio Doce", "Club Norte", "Varonil", "SUB 19", "ochenta"));
        return filas;
    }

    /** Capturas de Evento y de la barra en claro y oscuro (evidencia de DSK-123). Solo con SIGEBOX_SCREENSHOTS. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeEventoYBarraEnClaroYOscuro() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        for (var modo : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
            var sufijo = modo == Theme.Mode.LIGHT ? "claro" : "oscuro";
            var raiz = evento(modo);
            escribir(out.resolve("evento-" + sufijo + ".png"), FxTest.onFx(() -> instantanea(raiz)));
            var barra = FxTest.onFx(() -> {
                var nav = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, "rounds", id -> { });
                nav.showEvent(true, "Evento de prueba");
                nav.showProgress("Evento de prueba", 8, 12);
                var pantalla = new BorderPane(null, null, null, null, null);
                pantalla.setLeft(nav);
                return pantalla;
            });
            escribir(out.resolve("barra-" + sufijo + ".png"), FxTest.onFx(() -> instantanea(barra)));
        }
    }

    private static WritableImage instantanea(Region raiz) {
        var escena = new Scene(new StackPane(raiz), 1280, 800);
        Theme.apply(escena);
        raiz.applyCss();
        raiz.layout();
        return escena.snapshot(null);
    }

    private static void escribir(Path archivo, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", archivo.toFile());
    }

    @Test
    void lasCifrasDeLosRoundsVanEnMarino() throws Exception {
        for (var modo : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
            var esperado = modo == Theme.Mode.LIGHT ? TEXTO_CLARO : TEXTO_OSCURO;
            var cifras = FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                var rojo = new Label("9");
                rojo.getStyleClass().addAll("numeral", "red");
                var azul = new Label("8");
                azul.getStyleClass().addAll("numeral", "blue");
                var tabla = new javafx.scene.layout.HBox(rojo, azul);
                tabla.getStyleClass().add("resultado-v7");
                var scene = new Scene(new StackPane(tabla), 300, 100);
                Theme.apply(scene);
                tabla.applyCss();
                tabla.layout();
                return List.of((Color) rojo.getTextFill(), (Color) azul.getTextFill());
            });
            assertEquals(sinMayusculas(esperado), sinMayusculas(cifras.get(0)),
                    "la cifra roja del round debe ir en -sg7-texto (" + modo + ")");
            assertEquals(sinMayusculas(esperado), sinMayusculas(cifras.get(1)),
                    "la cifra azul del round debe ir en -sg7-texto (" + modo + ")");
        }
    }
}
