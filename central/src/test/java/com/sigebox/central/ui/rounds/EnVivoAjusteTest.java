package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.CombateRepository.CombateRow;
import com.sigebox.central.db.DivisionRepository;
import com.sigebox.central.db.DivisionRepository.DivisionRow;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.PeleadorRepository;
import com.sigebox.central.db.PeleadorRepository.PeleadorRow;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.ui.theme.Cifra;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-121: En vivo en la ventana mínima (1100 × 700) con cinco jueces, un juez caído, un descuento y un club largo:
 * todo a la vista, el estado de cada juez en una línea, la cifra del round lo más grande que quepa y los detalles de
 * v7 (§5.15, §3.2): «Terminar pelea» sin rojo, «Aplicar −1» sin franja, la tecla «Shift» y «CERRAR ROUND N».
 */
class EnVivoAjusteTest {

    /** Club de 60 caracteres: no cabe en la tarjeta de su esquina. */
    static final String CLUB_LARGO = "Club Deportivo Renacimiento Boxístico Colonia Santa Cruz Sur";
    /** Nombre de esquina que baja a dos líneas en la tarjeta. */
    static final String NOMBRE_LARGO = "María Fernanda Villaseñor Castañeda";
    /** Tamaño de la cifra del round en la ventana de referencia (v7 §3, «Cifra grande», 44 px). */
    static final double CIFRA_V7 = 44;
    /** Tamaño de la cifra del round a 1100 × 700 con cinco jueces: el mayor con el que todo sigue a la vista. */
    static final double CIFRA_MINIMA = 44;

    @TempDir
    Path dir;

    private EnVivoRig rig;
    /** Nombre de la esquina Roja de la pelea; su club se busca por este nombre. */
    private String nombreRoja = "Marco Reyes";
    private boolean preparada;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
    }

    @BeforeEach
    void montar() {
        rig = new EnVivoRig(dir, 5);
        rig.caido(4);
        rig.descuentos.poner(EnVivoRig.F, 1, Esquina.AZUL);
    }

    @AfterEach
    void cerrar() {
        rig.close();
    }

    /** La pelea del rig entra a una división con un club para cada esquina, como en un torneo. */
    private void clubes(String clubRoja, String clubAzul) {
        // El rig ya trae la pelea abierta; se cierra mientras se crea el evento (DSK-143) y se abre después.
        guardarPelea(EstadoPelea.CERRADA);
        var funciones = new FuncionService(rig.db, new FightService(rig.db, new SeatTokens(),
                () -> LocalDate.of(2026, 12, 1)));
        var f = funciones.crear(3, 2, List.of(new FuncionService.Esquinas(nombreRoja, "Luis Vega")));
        guardarPelea(EstadoPelea.EN_CURSO);
        long division = new DivisionRepository(rig.db).save(new DivisionRow(0, f.id(), "Varonil", "Juvenil", "60 kg",
                "Varonil · Juvenil · 60 kg", 1));
        var peleadores = new PeleadorRepository(rig.db);
        peleadores.save(new PeleadorRow(0, f.id(), nombreRoja, clubRoja, "Varonil", "Juvenil", "60 kg", false));
        peleadores.save(new PeleadorRow(0, f.id(), "Luis Vega", clubAzul, "Varonil", "Juvenil", "60 kg", false));
        var combates = new CombateRepository(rig.db);
        long combate = combates.save(new CombateRow(0, division, 1, 1, null, null, null, null, false));
        combates.asignarPelea(combate, EnVivoRig.F);
    }

    private void guardarPelea(EstadoPelea estado) {
        new PeleaRepository(rig.db).save(new Pelea(EnVivoRig.F, nombreRoja, "Luis Vega", 3, 5, estado, "2026-12-01"));
    }

    /** Monta En vivo en una ventana de {@code ancho} × {@code alto}, mide con {@code medir} y la desmonta. */
    private <T> T medir(double ancho, double alto, Function<Medida, T> medir) throws Exception {
        if (!preparada) {
            clubes(CLUB_LARGO, "Club Norte");
            preparada = true;
        }
        return FxTest.onFx(() -> {
            var screen = rig.pantalla();
            var escena = EnVivoEscena.montar(screen, ancho, alto);
            try {
                return medir.apply(new Medida(screen, escena));
            } finally {
                escena.desmontar();
            }
        });
    }

    private record Medida(Node screen, EnVivoEscena escena) {

        List<Node> filas() {
            return all(screen).stream().filter(n -> n.getStyleClass().contains("judge-card")).toList();
        }

        Node id(String id) {
            return screen.lookup("#" + id);
        }

        double abajoDeLaVista() {
            return en(escena.scroll).getMaxY();
        }
    }

    @Test
    void aMil100x700SeVenLosCincoJuecesYCerrarRound() throws Exception {
        var faltas = medir(1100, 700, m -> {
            var out = new ArrayList<String>();
            var filas = m.filas();
            if (filas.size() != 5) {
                out.add("hay " + filas.size() + " filas de juez, no 5");
            }
            for (int i = 0; i < filas.size(); i++) {
                if (!m.escena().seVeEntero(filas.get(i))) {
                    out.add(String.format("la fila del juez %d acaba en %.0f y la vista en %.0f", i + 1,
                            en(filas.get(i)).getMaxY(), m.abajoDeLaVista()));
                }
            }
            if (!m.escena().seVeEntero(m.id(RoundsScreen.PRIMARY_ID))) {
                out.add("«Cerrar round» no se ve entero");
            }
            var conteo = m.screen().lookup(".envivo-cuenta");
            if (!(conteo instanceof Label l) || !"0/5".equals(l.getText()) || !m.escena().seVeEntero(conteo)) {
                out.add("el conteo «0/5» no se ve");
            }
            // La leyenda de la matriz puede quedar bajo el pliegue: el criterio pide los jueces, la acción y el conteo.
            return out;
        });
        assertTrue(faltas.isEmpty(), "a 1100 × 700 con cinco jueces: " + faltas);
    }

    @Test
    void elEstadoDeCadaJuezVaEnUnaLinea() throws Exception {
        for (var tam : List.of(new double[] {1100, 700}, new double[] {1280, 800})) {
            var partidas = medir(tam[0], tam[1], m -> {
                var out = new ArrayList<String>();
                for (var estado : all(m.screen()).stream()
                        .filter(n -> n.getStyleClass().contains("judge-link") && n.isVisible()).toList()) {
                    var linea = estado.getParent();
                    var piezas = ((Parent) linea).getChildrenUnmodifiable().stream()
                            .filter(n -> n.isVisible() && n.isManaged()).toList();
                    double arriba = piezas.stream().mapToDouble(n -> en(n).getMinY()).max().orElse(0);
                    double abajo = piezas.stream().mapToDouble(n -> en(n).getMaxY()).min().orElse(0);
                    if (arriba >= abajo) {
                        out.add(((Label) estado).getText() + " en " + piezas.size() + " piezas que no comparten línea");
                    }
                }
                // El juez caído: su punto, «Sin conexión» y la ayuda también van juntos.
                for (var fila : m.filas()) {
                    var chip = all(fila).stream().filter(n -> n.getStyleClass().contains("chip")).findFirst();
                    if (chip.isPresent()) {
                        var linea = chip.get().getParent();
                        var piezas = ((Parent) linea).getChildrenUnmodifiable().stream()
                                .filter(n -> n.isVisible() && n.isManaged()).toList();
                        double arriba = piezas.stream().mapToDouble(n -> en(n).getMinY()).max().orElse(0);
                        double abajo = piezas.stream().mapToDouble(n -> en(n).getMaxY()).min().orElse(0);
                        if (arriba >= abajo) {
                            out.add("el estado de una fila se parte en " + piezas.size() + " piezas");
                        }
                    }
                }
                return out;
            });
            assertTrue(partidas.isEmpty(), "a " + (int) tam[0] + " × " + (int) tam[1] + ": " + partidas);
        }
    }

    @Test
    void laCifraDelRoundMide44SiCabeYSiNoLaMayorQueCabe() throws Exception {
        assertEquals(CIFRA_V7, medir(1280, 800, EnVivoAjusteTest::cifra), "cifra del round a 1280 × 800");
        assertEquals(CIFRA_MINIMA, medir(1100, 700, EnVivoAjusteTest::cifra), "cifra del round a 1100 × 700");
    }

    @Test
    void terminarPeleaNoVaEnRojo() throws Exception {
        for (var oscuro : List.of(false, true)) {
            var colores = medir(1280, 800, m -> {
                m.escena().scene.getStylesheets().setAll(Theme.stylesheets(oscuro ? Theme.Mode.DARK : Theme.Mode.LIGHT));
                m.escena().layout();
                var end = (Button) m.id(RoundsScreen.END_ID);
                var borde = end.getBorder() == null || end.getBorder().getStrokes().isEmpty() ? null
                        : end.getBorder().getStrokes().get(0).getTopStroke();
                return List.of(String.join(" ", end.getStyleClass()), String.valueOf(end.getTextFill()),
                        String.valueOf(borde));
            });
            assertFalse(colores.get(0).contains("terminar-red"), "clases de «Terminar pelea»: " + colores.get(0));
            assertFalse(rojo(colores.get(1)), "texto de «Terminar pelea» en rojo (oscuro=" + oscuro + "): " + colores);
            assertFalse(rojo(colores.get(2)), "contorno de «Terminar pelea» en rojo (oscuro=" + oscuro + "): " + colores);
        }
    }

    @Test
    void aplicarMenosUnoVaSinFranjaYElAtajoDiceShift() throws Exception {
        var vista = medir(1280, 800, m -> {
            var roja = (Button) m.id(DescuentosPanel.ROJA_ID);
            var azul = (Button) m.id(DescuentosPanel.AZUL_ID);
            var teclas = (HBox) m.screen().lookup(".envivo-teclas");
            var textos = teclas.getChildren().stream().map(n -> n instanceof Labeled l ? l.getText() : "icono").toList();
            return new Object[] {roja.getGraphic(), azul.getGraphic(), textos};
        });
        assertNull(vista[0], "«Aplicar −1 a Roja» sin barra delante del texto");
        assertNull(vista[1], "«Aplicar −1 a Azul» sin barra delante del texto");
        assertEquals(List.of("Ctrl", "Shift", "Enter"), vista[2], "el atajo de cerrar el round");
    }

    @Test
    void cerrarRoundVaEnMayusculasYSuTooltipDiceElAtajo() throws Exception {
        var textos = medir(1280, 800, m -> {
            var b = (Button) m.id(RoundsScreen.PRIMARY_ID);
            return List.of(b.getText(), b.getTooltip() == null ? "" : b.getTooltip().getText());
        });
        assertEquals(List.of("CERRAR ROUND 2", "Cerrar round 2 · Ctrl+Mayús+Enter"), textos);
    }

    @Test
    void elClubLargoTieneTooltipYLasTarjetasQuedanAlineadas() throws Exception {
        nombreRoja = NOMBRE_LARGO;
        for (var tam : List.of(new double[] {1100, 700}, new double[] {1280, 800})) {
            var v = medir(tam[0], tam[1], m -> {
                var clubRoja = (Label) m.id(DescuentosPanel.CLUB_ROJA_ID);
                var clubAzul = (Label) m.id(DescuentosPanel.CLUB_AZUL_ID);
                var muestra = new Label("x");
                muestra.setStyle("-fx-text-fill: -sg7-texto-2;");
                ((javafx.scene.layout.Pane) m.screen()).getChildren().add(muestra);
                muestra.applyCss();
                var token = muestra.getTextFill();
                ((javafx.scene.layout.Pane) m.screen()).getChildren().remove(muestra);
                return new Object[] {
                    clubRoja.getTooltip() == null ? null : clubRoja.getTooltip().getText(),
                    String.valueOf(clubRoja.getTextFill()), String.valueOf(token),
                    en(clubRoja).getMinY(), en(clubAzul).getMinY(),
                    en(m.id(DescuentosPanel.ROJA_ID)).getMinY(), en(m.id(DescuentosPanel.AZUL_ID)).getMinY(),
                    nombreEnDosLineas(m.screen()), clubRoja.getText()};
            });
            String donde = " a " + (int) tam[0] + " × " + (int) tam[1];
            assertEquals(CLUB_LARGO, v[0], "el club largo («" + v[8] + "») muestra su nombre completo en un tooltip" + donde);
            assertEquals(v[2], v[1], "el club usa -sg7-texto-2" + donde);
            assertEquals((double) v[3], (double) v[4], 0.5, "el club de Roja y el de Azul a la misma altura" + donde);
            assertEquals((double) v[5], (double) v[6], 0.5, "«Aplicar −1» de Roja y de Azul a la misma altura" + donde);
            assertTrue((boolean) v[7], "el nombre largo de Roja baja a dos líneas" + donde);
        }
    }

    /**
     * Capturas para el crítico: 1100 × 700 y 1280 × 800, en claro y oscuro, con cinco jueces (uno caído), un descuento,
     * un club largo y un nombre de dos líneas. Solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}; no corre en CI.
     */
    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeEnVivoEnLaVentanaMinimaYLaDeReferencia() throws Exception {
        var out = java.nio.file.Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        nombreRoja = NOMBRE_LARGO;
        try {
            for (var tam : List.of(new int[] {1100, 700}, new int[] {1280, 800})) {
                for (var modo : Theme.Mode.values()) {
                    FxTest.onFx(() -> {
                        if (Theme.mode() != modo) {
                            Theme.toggle();
                        }
                        return null;
                    });
                    var img = medir(tam[0], tam[1], m -> m.escena().scene.snapshot(null));
                    var nombre = String.format("envivo-%dx%d-%s.png", tam[0], tam[1],
                            modo == Theme.Mode.LIGHT ? "claro" : "oscuro");
                    escribir(out.resolve(nombre), img);
                }
            }
        } finally {
            FxTest.onFx(() -> {
                if (Theme.mode() != Theme.Mode.LIGHT) {
                    Theme.toggle();
                }
                return null;
            });
        }
    }

    private static void escribir(Path file, javafx.scene.image.WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        javax.imageio.ImageIO.write(buf, "png", file.toFile());
    }

    /** {@code true} si el nombre de la esquina Roja ocupa más de una línea. */
    private static boolean nombreEnDosLineas(Node screen) {
        var nombre = (Label) screen.lookup(".envivo-esquina-red").lookup(".envivo-nombre");
        return nombre.getHeight() > nombre.getFont().getSize() * 2;
    }

    private static double cifra(Medida m) {
        return all(m.screen().lookup(".envivo-round")).stream().filter(Cifra.class::isInstance).map(Cifra.class::cast)
                .findFirst().orElseThrow().size();
    }

    /** {@code true} si {@code color} (texto de {@link Color#toString()}) es un rojo: domina el canal rojo. */
    private static boolean rojo(String color) {
        if (color == null || !color.startsWith("0x")) {
            return false;
        }
        var c = Color.web(color);
        return c.getRed() > c.getGreen() + 0.25 && c.getRed() > c.getBlue() + 0.25;
    }

    private static Bounds en(Node n) {
        return n.localToScene(n.getBoundsInLocal());
    }

    private static List<Node> all(Node root) {
        var out = new ArrayList<Node>();
        assertNotNull(root);
        out.add(root);
        if (root instanceof Parent p) {
            for (var c : p.getChildrenUnmodifiable()) {
                out.addAll(all(c));
            }
        }
        return out;
    }
}
