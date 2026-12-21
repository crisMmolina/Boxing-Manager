package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.service.RoundService;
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
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.image.WritableImage;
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
        new PeleaRepository(db).save(new Pelea(F, "Rojo", "Azul", 3, 3, EstadoPelea.EN_CURSO, "2026-11-04"));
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
        assertTrue(m.get(1).contains("Round 2 de 3") && m.get(1).contains("Cerrar round 2"), m.toString());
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
        assertEquals("Cerrar round 2", m);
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
        }
        Files.copy(out.resolve("en-vivo-claro.png"), out.resolve("1280.png"), StandardCopyOption.REPLACE_EXISTING);
    }

    private static void captura(Path out, String nombre, Supplier<Node> pantalla) throws Exception {
        for (var mode : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            var sufijo = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            WritableImage img = FxTest.onFx(() -> {
                var escena = EnVivoEscena.montar(pantalla.get(), 1280, 800);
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
}
