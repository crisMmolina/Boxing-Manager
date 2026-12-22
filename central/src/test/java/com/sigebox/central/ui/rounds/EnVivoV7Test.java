package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.TarjetaRound;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.image.WritableImage;
import javafx.scene.text.Text;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-104 · En vivo v7 (docs/specs/013-rediseno-v7, referencia box-central-laptop.pdf p. 4): la esquina Roja, el
 * round en el centro y la esquina Azul en una fila; abajo «Tarjetas recibidas» con una fila por juez y una columna
 * por round. Antes del cierre no se muestran puntos ni ganador.
 */
class EnVivoV7Test {

    private static final String F = "pelea-1";
    /** Nombres de las esquinas: el Azul es largo a propósito, para probar el ajuste de línea (DSK-104). */
    private static final String ROJA = "Carlos Ramírez Ortega";
    private static final String AZUL = "Miguel Ángel Fernández de la Torre";

    /** "10–9", "10 - 9": un marcador. "gana", "total", "ganador": un resultado. */
    private static final Pattern SCORE = Pattern.compile("\\d+\\s*[–-]\\s*\\d+");
    private static final Pattern RESULT = Pattern.compile("(?i)\\bgana|\\btotal|ganador|resumen parcial");

    @TempDir
    Path dir;

    private Database db;
    private RoundService service;
    private DescuentoService descuentos;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
    }

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        new PeleaRepository(db).save(new Pelea(F, ROJA, AZUL, 3, 3, EstadoPelea.EN_CURSO, "2026-11-04"));
        var seats = new LugarJuezRepository(db);
        seats.save(new LugarJuez(F, 1, "Ana", "A", "fp", EstadoConexion.CONECTADO, "central", 1L));
        seats.save(new LugarJuez(F, 2, "María López", "B", "fp", EstadoConexion.CONECTADO, "central", 1L));
        seats.save(new LugarJuez(F, 3, "Tomás Vela", "C", "fp", EstadoConexion.CONECTADO, "central", 1L));
        service = new RoundService(db, new RoundService.Broadcaster() {
            @Override
            public void roundOpened(String fightId, int round) {
            }

            @Override
            public void roundClosed(String fightId, int round, boolean forced) {
            }
        }, () -> 5_000L);
        descuentos = new DescuentoService(db, ServerEvents.NONE, () -> 5_000L);
        // Round 1 cerrado con puntos guardados (10–9) y round 2 abierto: los puntos no deben verse.
        service.openRound(F, 1);
        card(1, 1, 10, 9, EstadoTarjeta.ENVIADA);
        card(2, 1, 9, 10, EstadoTarjeta.CORREGIDA);
        card(3, 1, 10, 9, EstadoTarjeta.TARDIA);
        service.closeRound(F, 1, null);
        service.openRound(F, 2);
        card(1, 2, 10, 8, EstadoTarjeta.ENVIADA);
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    private void card(int seat, int round, int red, int blue, EstadoTarjeta estado) {
        new TarjetaRoundRepository(db).save(new TarjetaRound(F, seat, round, red, blue, estado, OrigenTarjeta.JUEZ,
                1L));
    }

    private static List<Node> all(Node root) {
        var out = new ArrayList<Node>();
        out.add(root);
        if (root instanceof Labeled l && l.getGraphic() != null) {
            out.addAll(all(l.getGraphic()));
        }
        if (root instanceof Parent p) {
            for (var c : p.getChildrenUnmodifiable()) {
                out.addAll(all(c));
            }
        }
        return out;
    }

    private static List<Node> withClass(Node root, String styleClass) {
        return all(root).stream().filter(n -> n.getStyleClass().contains(styleClass)).toList();
    }

    private static List<String> texts(Node root) {
        return all(root).stream().filter(n -> n instanceof Labeled).map(n -> ((Labeled) n).getText())
                .filter(t -> t != null && !t.isBlank()).toList();
    }

    /** Lo que lee un lector de pantalla: el texto de cada nodo y su etiqueta de accesibilidad. */
    private static List<String> leido(Node root) {
        var out = new ArrayList<>(texts(root));
        all(root).forEach(n -> {
            if (n.getAccessibleText() != null && !n.getAccessibleText().isBlank()) {
                out.add(n.getAccessibleText());
            }
        });
        return out;
    }

    /** Coordenada X (o Y) de {@code n} en la escena, con la pantalla ya puesta en una ventana de 1280 × 800. */
    private static double x(Node n) {
        return n.localToScene(n.getBoundsInLocal()).getMinX();
    }

    private static double y(Node n) {
        return n.localToScene(n.getBoundsInLocal()).getMinY();
    }

    private static double yFin(Node n) {
        return n.localToScene(n.getBoundsInLocal()).getMaxY();
    }

    @Test
    void tresTarjetasRojaRoundAzul() throws Exception {
        var m = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, descuentos, DescuentosPanel.DIALOGS, () -> F, () -> { },
                    null, null);
            var escena = EnVivoEscena.montar(screen, 1280, 800);
            try {
                var roja = withClass(screen, "envivo-esquina-red");
                var azul = withClass(screen, "envivo-esquina-blue");
                var ronda = withClass(screen, "envivo-round");
                assertEquals(1, roja.size(), "una tarjeta de la esquina Roja");
                assertEquals(1, azul.size(), "una tarjeta de la esquina Azul");
                assertEquals(1, ronda.size(), "una tarjeta de round al centro");
                assertTrue(x(roja.get(0)) < x(ronda.get(0)) && x(ronda.get(0)) < x(azul.get(0)),
                        "Roja, round y Azul van de izquierda a derecha");
                assertEquals(y(roja.get(0)), y(azul.get(0)), 1.0, "las tres tarjetas van en la misma fila");
                assertEquals(y(roja.get(0)), y(ronda.get(0)), 1.0, "las tres tarjetas van en la misma fila");
                return List.of(texts(roja.get(0)), texts(ronda.get(0)), texts(azul.get(0)));
            } finally {
                escena.desmontar();
            }
        });
        assertTrue(m.get(0).contains("Descuentos") && m.get(0).contains("Aplicar −1 a Roja"), m.toString());
        assertTrue(m.get(1).contains("Round 2 de 3") && m.get(1).contains("CERRAR ROUND 2"), m.toString());
        assertTrue(m.get(2).contains("Descuentos") && m.get(2).contains("Aplicar −1 a Azul"), m.toString());
    }

    @Test
    void elAtajoSeVeBajoCerrarRound() throws Exception {
        var m = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, () -> F);
            var escena = EnVivoEscena.montar(screen, 1280, 800);
            try {
                var boton = (Button) screen.lookup("#" + RoundsScreen.PRIMARY_ID);
                var ronda = withClass(screen, "envivo-round").get(0);
                var teclas = all(ronda).stream().filter(n -> n instanceof Labeled l
                        && ("Ctrl".equals(l.getText()) || "Enter".equals(l.getText()))).toList();
                assertEquals(2, teclas.size(), "el atajo dibuja Ctrl y Enter");
                assertTrue(teclas.stream().allMatch(t -> y(t) >= yFin(boton)),
                        "el atajo va debajo del botón Cerrar round");
                return boton.getText();
            } finally {
                escena.desmontar();
            }
        });
        assertEquals("CERRAR ROUND 2", m); // v7 §3.2: la acción principal en mayúsculas (DSK-121)
    }

    @Test
    void laMatrizMuestraEnviadoCorregidoTardioYCalificando() throws Exception {
        var leido = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, () -> F);
            var escena = EnVivoEscena.montar(screen, 1280, 800);
            try {
                var matriz = withClass(screen, "envivo-matriz");
                assertEquals(1, matriz.size(), "una matriz de tarjetas recibidas");
                return leido(matriz.get(0));
            } finally {
                escena.desmontar();
            }
        });
        for (var estado : List.of("Enviado", "Corregido", "Tardío", "Calificando")) {
            assertTrue(leido.contains(estado), "la matriz muestra «" + estado + "» en sus celdas o su leyenda: "
                    + leido);
        }
        assertTrue(leido.contains("Los puntos aparecen cuando termine la pelea."), leido.toString());
        assertTrue(leido.stream().anyMatch(t -> t.contains("AVANZAR")), leido.toString());
    }

    @Test
    void nuncaMuestraPuntosNiGanadorAntesDelCierre() throws Exception {
        var nodos = FxTest.onFx(() -> leido(RoundsScreen.build(service, () -> F)));
        for (var t : nodos) {
            assertFalse(SCORE.matcher(t).find(), "marcador a la vista: " + t);
            assertFalse(RESULT.matcher(t).find(), "resultado a la vista: " + t);
        }
    }

    // ------------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    /** Los estados de En vivo v7 en los dos temas, a 1280 × 800, con la ventana de la app alrededor. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeEnVivoV7EnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        Files.createDirectories(dir.resolve("captura"));
        try (var rig = new EnVivoRig(dir.resolve("captura"), 3)) {
            rig.descuentos.poner(EnVivoRig.F, 1, Esquina.AZUL);
            captura(out, "en-vivo", rig::pantalla);
            captura(out, "en-vivo-vacio", () -> RoundsScreen.build(rig.rounds, rig.descuentos,
                    DescuentosPanel.DIALOGS, () -> null, () -> { }, rig.terminar, null));
            rig.caido(2);
            captura(out, "en-vivo-aviso", rig::pantalla);
            // DSK-104: el número de Sesiones en el eyebrow («En vivo · Pelea 3»).
            captura(out, "en-vivo-pelea-3", () -> RoundsScreen.build(rig.rounds, rig.descuentos,
                    DescuentosPanel.DIALOGS, () -> EnVivoRig.F, () -> { }, rig.terminar, null, id -> Optional.of(3)));
        }
        Files.copy(out.resolve("en-vivo-claro.png"), out.resolve("1280.png"), StandardCopyOption.REPLACE_EXISTING);
    }

    /** Pelea de 12 rounds y 5 jueces (válida), con el round 1 abierto. */
    private void peleaDeDoceRounds() {
        new PeleaRepository(db).save(new Pelea("pelea-12", ROJA, AZUL, 12, 5, EstadoPelea.EN_CURSO, "2026-11-04"));
        var seats = new LugarJuezRepository(db);
        var nombres = List.of("Ana", "María López", "Tomás Vela", "Lucía Paz", "Diego Cruz");
        for (int i = 0; i < 5; i++) {
            seats.save(new LugarJuez("pelea-12", i + 1, nombres.get(i), "X", "fp", EstadoConexion.CONECTADO,
                    "central", 1L));
        }
        service.openRound("pelea-12", 1);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaDeDoceRoundsYCincoJueces() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        peleaDeDoceRounds();
        captura(out, "en-vivo-doce-rounds", () -> RoundsScreen.build(service, () -> "pelea-12"));
        // Nombres largos a 1100×700 (ventana): 12 rounds y 6 rounds, cinco jueces.
        var nombres = List.of("Fernanda Castillo Ramírez", LARGO, "Ana", "Tomás Vela", "Diego Cruz");
        peleaCon("captura-6", 6, nombres);
        peleaCon("captura-12", 12, nombres);
        capturaVentana(out, "en-vivo-nombres-6", () -> RoundsScreen.build(service, () -> "captura-6"));
        capturaVentana(out, "en-vivo-nombres-12", () -> RoundsScreen.build(service, () -> "captura-12"));
    }

    /** Captura de la pantalla a 1084×660, la vista de una ventana de 1100×700 (DSK-104, P1). */
    private static void capturaVentana(Path out, String nombre, Supplier<Node> pantalla) throws Exception {
        captura(out, nombre, pantalla, 1084, 660);
    }

    private static void captura(Path out, String nombre, Supplier<Node> pantalla) throws Exception {
        captura(out, nombre, pantalla, 1280, 800);
    }

    private static void captura(Path out, String nombre, Supplier<Node> pantalla, int ancho, int alto)
            throws Exception {
        for (var mode : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            var sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            WritableImage img = FxTest.onFx(() -> {
                var escena = EnVivoEscena.montar(pantalla.get(), ancho, alto);
                try {
                    return escena.scene.snapshot(null);
                } finally {
                    escena.desmontar();
                }
            });
            write(out.resolve(nombre + "-" + sufijo + ".png"), img);
        }
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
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

    @Test
    void cadaTarjetaDeEsquinaLlevaElNombreDeSuEsquina() throws Exception {
        var m = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, descuentos, DescuentosPanel.DIALOGS, () -> F, () -> { },
                    null, null);
            var escena = EnVivoEscena.montar(screen, 1280, 720);
            try {
                return List.of(texts(withClass(screen, "envivo-esquina-red").get(0)),
                        texts(withClass(screen, "envivo-esquina-blue").get(0)));
            } finally {
                escena.desmontar();
            }
        });
        assertTrue(m.get(0).contains(ROJA), "la tarjeta Roja dice su esquina: " + m.get(0));
        assertTrue(m.get(1).contains(AZUL), "la tarjeta Azul dice su esquina: " + m.get(1));
        assertFalse(m.get(0).stream().anyMatch(t -> t.contains(AZUL)), "cada tarjeta dice solo su esquina");
    }

    @Test
    void unNombreLargoBajaDeLineaYLaPantallaCabeA1280x720() throws Exception {
        var ok = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, descuentos, DescuentosPanel.DIALOGS, () -> F, () -> { },
                    null, null);
            var escena = EnVivoEscena.montar(screen, 1280, 720);
            try {
                var nombre = all(screen).stream().filter(n -> n instanceof Label l && AZUL.equals(l.getText()))
                        .map(Label.class::cast).findFirst().orElseThrow();
                assertTrue(nombre.isWrapText(), "el nombre largo puede bajar de línea");
                return escena.seVeEntero(nombre) && escena.desborde() <= 0;
            } finally {
                escena.desmontar();
            }
        });
        assertTrue(ok, "a 1280×720 el nombre se ve entero y la pantalla no se desplaza");
    }

    @Test
    void laPeleaNumeradaSeNombraEnElEncabezado() throws Exception {
        var conNumero = FxTest.onFx(() -> texts(RoundsScreen.build(service, descuentos, DescuentosPanel.DIALOGS,
                () -> F, () -> { }, null, null, id -> Optional.of(3))));
        var sinNumero = FxTest.onFx(() -> texts(RoundsScreen.build(service, () -> F)));
        assertTrue(conNumero.stream().anyMatch(t -> t.equalsIgnoreCase("En vivo · Pelea 3")), conNumero.toString());
        assertTrue(conNumero.stream().anyMatch(t -> t.equalsIgnoreCase("Pelea en curso")), "título «Pelea en curso»");
        assertTrue(sinNumero.stream().anyMatch(t -> t.equalsIgnoreCase("En vivo")), sinNumero.toString());
        assertFalse(sinNumero.stream().anyMatch(t -> t.equalsIgnoreCase("En vivo · Pelea 3")),
                "sin número no inventa uno");
    }

    @Test
    void conDoceRoundsYCincoJuecesLaMatrizNoElideYQuedaAlineada() throws Exception {
        peleaDeDoceRounds();
        var m = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, () -> "pelea-12");
            var escena = EnVivoEscena.montar(screen, 1280, 720);
            try {
                var cabeceras = withClass(screen, "envivo-columna").stream().filter(n -> n instanceof Label l
                        && !"JUEZ".equals(l.getText())).map(Label.class::cast).toList();
                var eliden = new ArrayList<String>();
                var fuera = new ArrayList<String>();
                for (var l : cabeceras) {
                    if (l.getWidth() + 0.5 < l.prefWidth(-1) || l.getText().contains("…")) {
                        eliden.add(l.getText());
                    }
                    if (l.localToScene(l.getBoundsInLocal()).getMaxX() > escena.scene.getWidth()) {
                        fuera.add(l.getText());
                    }
                }
                var fila = withClass(screen, "envivo-fila").get(0);
                var marcas = ((HBox) ((HBox) fila).getChildren().get(1)).getChildren();
                var desfase = new ArrayList<String>();
                for (int r = 0; r < cabeceras.size() && r < marcas.size(); r++) {
                    var a = cabeceras.get(r).localToScene(cabeceras.get(r).getBoundsInLocal()).getMinX();
                    var b = marcas.get(r).localToScene(marcas.get(r).getBoundsInLocal()).getMinX();
                    if (Math.abs(a - b) > 1.0) {
                        desfase.add(cabeceras.get(r).getText() + ":" + Math.round(a - b));
                    }
                }
                return List.of(cabeceras.size(), withClass(screen, "envivo-fila").size(), marcas.size(), eliden,
                        fuera, desfase);
            } finally {
                escena.desmontar();
            }
        });
        assertEquals(12, m.get(0), "doce encabezados de round");
        assertEquals(5, m.get(1), "cinco filas de juez");
        assertEquals(12, m.get(2), "doce marcas por juez");
        assertEquals(List.of(), m.get(3), "ningún encabezado sale elidido con «…» a 1280");
        assertEquals(List.of(), m.get(4), "ningún encabezado queda fuera de la ventana a 1280");
        assertEquals(List.of(), m.get(5), "las columnas de encabezado y de marcas van alineadas");
    }

    /** Un nombre largo de juez (de 80 caracteres o más) para la prueba de alineación (DSK-104, P1). */
    private static final String LARGO = "Hermenegildo Maximiliano Alfonso de los Santos Fernández de la Vega Ramírez y Castillo Soto";

    /** Pelea de {@code rounds} rounds con un juez por nombre y el round 1 abierto. */
    private void peleaCon(String id, int rounds, List<String> nombres) {
        new PeleaRepository(db).save(new Pelea(id, ROJA, AZUL, rounds, nombres.size(), EstadoPelea.EN_CURSO,
                "2026-11-04"));
        var seats = new LugarJuezRepository(db);
        for (int i = 0; i < nombres.size(); i++) {
            seats.save(new LugarJuez(id, i + 1, nombres.get(i), "X", "fp", EstadoConexion.CONECTADO, "central", 1L));
        }
        service.openRound(id, 1);
    }

    @Test
    void laMatrizAlineaCadaMarcaBajoSuEncabezadoConNombresLargos() throws Exception {
        assertTrue(LARGO.length() >= 80, "el nombre largo tiene al menos 80 caracteres");
        var nombres = List.of("Fernanda Castillo Ramírez", LARGO, "Ana", "Tomás Vela", "Diego Cruz");
        var fallos = new ArrayList<String>();
        int caso = 0;
        for (int rounds : new int[] {6, 12}) {
            for (var medida : List.of(new int[] {1084, 660}, new int[] {1280, 800})) {
                var id = "pelea-alinea-" + caso++;
                peleaCon(id, rounds, nombres);
                var quien = rounds + " rounds a " + medida[0] + "×" + medida[1];
                FxTest.onFx(() -> alineacion(id, medida[0], medida[1])).stream().limit(4)
                        .forEach(p -> fallos.add(quien + ": " + p));
            }
        }
        assertEquals(List.of(), fallos, "cada marca centrada bajo su encabezado (±2 px) y dentro de la vista");
    }

    /** Problemas de alineación y de vista de la matriz de una pelea a un tamaño dado; vacía si todo va bien. */
    private List<String> alineacion(String id, int ancho, int alto) {
        var screen = RoundsScreen.build(service, () -> id);
        var escena = EnVivoEscena.montar(screen, ancho, alto);
        try {
            var problemas = new ArrayList<String>();
            double tope = maxX(escena.scroll.lookup(".viewport"));
            var encabezados = withClass(screen, "envivo-columna").stream()
                    .filter(n -> n instanceof Label l && !"JUEZ".equals(l.getText())).toList();
            var filas = withClass(screen, "envivo-fila");
            if (filas.size() != 5) {
                problemas.add("cinco filas de juez, hay " + filas.size());
            }
            for (var fila : filas) {
                var hijos = ((HBox) fila).getChildren();
                var marcas = ((HBox) hijos.get(hijos.size() - 1)).getChildren();
                if (marcas.size() != encabezados.size()) {
                    problemas.add("marcas " + marcas.size() + " frente a encabezados " + encabezados.size());
                }
                for (int r = 0; r < Math.min(marcas.size(), encabezados.size()); r++) {
                    double desfase = centro(marcas.get(r)) - centro(encabezados.get(r));
                    if (Math.abs(desfase) > 2.0) {
                        problemas.add("round " + (r + 1) + " desfasado " + Math.round(desfase) + " px");
                    }
                    if (maxX(marcas.get(r)) > tope + 0.5) {
                        problemas.add("marca del round " + (r + 1) + " fuera de la vista");
                    }
                }
            }
            for (var h : encabezados) {
                if (maxX(h) > tope + 0.5) {
                    problemas.add("encabezado «" + ((Labeled) h).getText() + "» fuera de la vista");
                }
            }
            return problemas;
        } finally {
            escena.desmontar();
        }
    }

    private static double maxX(Node n) {
        return n.localToScene(n.getBoundsInLocal()).getMaxX();
    }

    private static double centro(Node n) {
        var b = n.localToScene(n.getBoundsInLocal());
        return (b.getMinX() + b.getMaxX()) / 2;
    }

    @Test
    void elRoundYElEnviadoNoSePartenEnVariasLineasA1100() throws Exception {
        peleaDeDoceRounds(); // 12 rounds y 5 jueces: el peor texto de «Round N de M» y «Enviaron N de M jueces»
        var problemas = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, () -> "pelea-12");
            var escena = EnVivoEscena.montar(screen, 1084, 660);
            try {
                var salida = new ArrayList<String>();
                var caption = (Label) withClass(screen, "envivo-caption").get(0);
                var sent = (Label) withClass(screen, "envivo-nota").stream()
                        .filter(n -> ((Label) n).getText().startsWith("Enviaron")).findFirst().orElseThrow();
                for (var l : List.of(caption, sent)) {
                    if (l.isWrapText()) {
                        salida.add("«" + l.getText() + "» parte en líneas");
                    }
                }
                // Con el texto más largo que puede salir («Round 10 de 12»), la etiqueta cabe en una línea.
                var casos = java.util.Map.of(caption, "Round 10 de 12", sent, "Enviaron 5 de 5 jueces");
                for (var e : casos.entrySet()) {
                    var medida = new Text(e.getValue());
                    medida.setFont(e.getKey().getFont());
                    if (e.getKey().getWidth() + 0.5 < medida.getLayoutBounds().getWidth()) {
                        salida.add("«" + e.getValue() + "» no cabe en " + Math.round(e.getKey().getWidth()) + " px");
                    }
                }
                return salida;
            } finally {
                escena.desmontar();
            }
        });
        assertEquals(List.of(), problemas, "a 1100 el round y el enviado van en una línea");
    }

    // ------------------------------------------- celdas de la matriz, por estado (DSK-104, criterio de la matriz)

    /** La celda del juez {@code juez} (1-based) en el round {@code round} (1-based) de la matriz. */
    private static Node celdaDe(Node screen, int juez, int round) {
        var fila = withClass(screen, "envivo-fila").get(juez - 1);
        var hijos = ((HBox) fila).getChildren();
        var marcas = ((HBox) hijos.get(hijos.size() - 1)).getChildren();
        return marcas.get(round - 1);
    }

    /** Lo que dice la celda: el texto accesible de su marca, o del guion si no hay marca. */
    private static String estadoDe(Node celda) {
        return ((StackPane) celda).getChildren().get(0).getAccessibleText();
    }

    /** Estado, color (ok/aviso) y si lleva el círculo punteado de «Calificando»: lo que se ve en la celda. */
    private static String descripcionDe(Node celda) {
        var marca = ((StackPane) celda).getChildren().get(0);
        var color = marca.getStyleClass().contains("ok") ? "ok" : marca.getStyleClass().contains("aviso") ? "aviso" : "-";
        boolean punteado = !withClass(celda, "envivo-punteado").isEmpty();
        return estadoDe(celda) + " " + color + " " + (punteado ? "punteado" : "-");
    }

    /** Una tarjeta de juez en {@code id}: el juez, el round y su estado. */
    private void tarjeta(String id, int seat, int round, EstadoTarjeta estado) {
        new TarjetaRoundRepository(db).save(new TarjetaRound(id, seat, round, 10, 9, estado, OrigenTarjeta.JUEZ, 1L));
    }

    /** Lo que la matriz pinta en la celda del juez {@code juez} y el round {@code round} de la pelea {@code id}. */
    private String estadoDeCeldaEn(String id, int juez, int round) {
        var screen = RoundsScreen.build(service, () -> id);
        var escena = EnVivoEscena.montar(screen, 1280, 800);
        try {
            return estadoDe(celdaDe(screen, juez, round));
        } finally {
            escena.desmontar();
        }
    }

    @Test
    void cadaCeldaMuestraSuEstadoConSuColorYSuIcono() throws Exception {
        // setUp: round 1 cerrado (Ana Enviada, María Corregida, Tomás Tardía); round 2 abierto (solo Ana).
        var celdas = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, () -> F);
            var escena = EnVivoEscena.montar(screen, 1280, 800);
            try {
                return List.of(descripcionDe(celdaDe(screen, 1, 1)), descripcionDe(celdaDe(screen, 2, 1)),
                        descripcionDe(celdaDe(screen, 3, 1)), descripcionDe(celdaDe(screen, 1, 2)),
                        descripcionDe(celdaDe(screen, 2, 2)), descripcionDe(celdaDe(screen, 3, 2)));
            } finally {
                escena.desmontar();
            }
        });
        assertEquals(List.of("Enviado ok -", "Corregido ok -", "Tardío aviso -", "Enviado ok -",
                "Calificando aviso punteado", "Calificando aviso punteado"), celdas);
    }

    @Test
    void laCeldaTardioEsLaTarjetaQueLlegoDespuesDelCierre() throws Exception {
        var id = "pelea-tarde";
        peleaCon(id, 2, List.of("Ana", "María López", "Tomás Vela"));
        tarjeta(id, 1, 1, EstadoTarjeta.ENVIADA);
        tarjeta(id, 2, 1, EstadoTarjeta.CORREGIDA);
        service.closeRound(id, 1, "AVANZAR"); // cerrado sin la tarjeta del juez 3
        assertEquals("Sin tarjeta", FxTest.onFx(() -> estadoDeCeldaEn(id, 3, 1)), "antes de que llegue");
        tarjeta(id, 3, 1, EstadoTarjeta.TARDIA); // llega después del cierre
        assertEquals("Tardío", FxTest.onFx(() -> estadoDeCeldaEn(id, 3, 1)), "la tarjeta tardía va en Tardío");
    }

    @Test
    void laLeyendaNombraLosCuatroEstadosDeLaMatriz() throws Exception {
        var textos = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, () -> F);
            var escena = EnVivoEscena.montar(screen, 1280, 800);
            try {
                return texts(withClass(screen, "envivo-pie").get(0));
            } finally {
                escena.desmontar();
            }
        });
        for (var estado : List.of("Enviado", "Corregido", "Tardío", "Calificando")) {
            assertTrue(textos.contains(estado), "la leyenda nombra «" + estado + "»: " + textos);
        }
    }

    @Test
    void elRoundAbiertoSeDiceConSuEtiquetaYSusSegmentos() throws Exception {
        var m = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, () -> F);
            var escena = EnVivoEscena.montar(screen, 1280, 800);
            try {
                return List.of(texts(withClass(screen, "envivo-round").get(0)),
                        withClass(screen, "round-segment").size());
            } finally {
                escena.desmontar();
            }
        });
        assertTrue(((List<?>) m.get(0)).contains("ROUND ABIERTO"), m.toString());
        assertEquals(3, m.get(1), "un segmento por round (3 rounds)");
    }

    @Test
    void elTerminarPelaTieneContornoRojo() throws Exception {
        var hub = new JudgeHub(db, new SeatTokens(), ServerEvents.NONE, Duration.ofSeconds(30), () -> 100_000L);
        try {
            var terminar = new TerminarEnVivo(TerminationService.forHub(db, hub), ResultService.forHub(db, hub),
                    TerminarEnVivo.DIALOGS, cerrada -> { });
            var clases = FxTest.onFx(() -> {
                var screen = RoundsScreen.build(service, descuentos, DescuentosPanel.DIALOGS, () -> F, () -> { },
                        terminar, null);
                var escena = EnVivoEscena.montar(screen, 1280, 800);
                try {
                    return List.copyOf(((Button) screen.lookup("#" + RoundsScreen.END_ID)).getStyleClass());
                } finally {
                    escena.desmontar();
                }
            });
            // DSK-121 (§5.15): «Terminar pelea» va en contorno `campo`, sin rojo.
            assertTrue(clases.contains("terminar") && !clases.contains("terminar-red"),
                    "«Terminar pelea» con contorno neutro, sin rojo: " + clases);
        } finally {
            hub.close();
        }
    }

    @Test
    void elPieDiceLaFraseDeAvanzarYVaDebajoDeLaUltimaFila() throws Exception {
        var m = FxTest.onFx(() -> {
            var screen = RoundsScreen.build(service, () -> F);
            var escena = EnVivoEscena.montar(screen, 1280, 800);
            try {
                var pie = withClass(screen, "envivo-pie").get(0);
                var filas = withClass(screen, "envivo-fila");
                return List.of(texts(pie), y(pie), yFin(filas.get(filas.size() - 1)));
            } finally {
                escena.desmontar();
            }
        });
        assertTrue(((List<?>) m.get(0)).contains("Si cierras sin una tarjeta, se pide escribir AVANZAR."), m.toString());
        assertTrue((Double) m.get(1) >= (Double) m.get(2), "la leyenda va debajo de la última fila: " + m);
    }
}
