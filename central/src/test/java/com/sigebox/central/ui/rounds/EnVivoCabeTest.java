package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.Esquina;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-060: En vivo cabe en 1280 × 720 (y en 1280 × 680, por la barra de tareas) sin desplazar las acciones. La
 * pantalla se mide dentro de la ventana de la app: barra lateral, columna centrada y desplazamiento vertical.
 */
class EnVivoCabeTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
    }

    /** Lo que se ve de En vivo en una ventana: qué acciones caben enteras, cuánto desborda y cómo van los jueces. */
    private record Medida(boolean abrirCerrar, boolean terminar, boolean roja, boolean azul, double desborde,
            int tarjetas, int filas, boolean jueces, String titulo, List<List<String>> textos) {

        boolean acciones() {
            return abrirCerrar && terminar && roja && azul;
        }
    }

    private static Medida medir(EnVivoRig rig, double width, double height) throws Exception {
        return FxTest.onFx(() -> {
            var screen = rig.pantalla();
            var escena = EnVivoEscena.montar(screen, width, height);
            try {
                var jueces = all(screen).stream().filter(n -> n.getStyleClass().contains("judge-card")).toList();
                int filas = (int) jueces.stream().filter(n -> n.getStyleClass().contains(RoundsScreen.JUDGE_ROW))
                        .count();
                return new Medida(escena.seVeEntero(screen.lookup("#" + RoundsScreen.PRIMARY_ID)),
                        escena.seVeEntero(screen.lookup("#" + RoundsScreen.END_ID)),
                        escena.seVeEntero(screen.lookup("#" + DescuentosPanel.ROJA_ID)),
                        escena.seVeEntero(screen.lookup("#" + DescuentosPanel.AZUL_ID)), escena.desborde(),
                        jueces.size() - filas, filas, jueces.stream().allMatch(escena::cabeALoAncho),
                        screen.lookup(".stat-big").lookup(".text") instanceof Text t ? t.getText() : null,
                        jueces.stream().map(EnVivoCabeTest::texts).toList());
            } finally {
                escena.desmontar();
            }
        });
    }

    private EnVivoRig rig(int jueces) {
        var rig = new EnVivoRig(dir, jueces);
        rig.descuentos.poner(EnVivoRig.F, 1, Esquina.AZUL);
        return rig;
    }

    @Test
    void a1280x720LasAccionesSeVenEnterasSinDesplazar() throws Exception {
        try (var rig = rig(3)) {
            var m = medir(rig, 1280, 720);
            assertTrue(m.acciones(), "una acción queda fuera de la vista a 1280 × 720: " + m);
            assertTrue(m.desborde() <= 0, "En vivo desplaza a 1280 × 720: sobran " + m.desborde() + " px");
        }
    }

    @Test
    void a1280x680PorLaBarraDeTareasTambien() throws Exception {
        try (var rig = rig(3)) {
            var m = medir(rig, 1280, 680);
            assertTrue(m.acciones(), "una acción queda fuera de la vista a 1280 × 680: " + m);
        }
    }

    @Test
    void conUnJuezCaidoYElAvisoFijoLasAccionesSiguenALaVista() throws Exception {
        try (var rig = rig(3)) {
            rig.caido(2);
            var m = medir(rig, 1280, 680);
            assertTrue(m.acciones(), "una acción queda fuera de la vista con el aviso fijo: " + m);
        }
    }

    @Test
    void conCincoJuecesLasAccionesSiguenALaVista() throws Exception {
        try (var rig = rig(5)) {
            var m = medir(rig, 1280, 680);
            assertTrue(m.acciones(), "una acción queda fuera de la vista con cinco jueces: " + m);
        }
    }

    @Test
    void enLaVentanaDeReferenciaLosJuecesVanEnTarjetas() throws Exception {
        try (var rig = rig(3)) {
            var m = medir(rig, 1280, 800);
            assertEquals(3, m.tarjetas(), m.toString());
            assertEquals(0, m.filas(), m.toString());
            assertTrue(m.desborde() <= 0, "En vivo desplaza a 1280 × 800: sobran " + m.desborde() + " px");
        }
    }

    @Test
    void lasTarjetasPasanAFilasCompactasAntesDeQueHayaQueDesplazar() throws Exception {
        try (var rig = rig(3)) {
            var m = medir(rig, 1280, 680);
            assertEquals(3, m.filas(), "con 680 px de alto los jueces van en filas compactas: " + m);
            assertEquals(0, m.tarjetas(), m.toString());
            assertTrue(m.desborde() <= 0, "con filas compactas no hay que desplazar: sobran " + m.desborde() + " px");
        }
    }

    @Test
    void lasFilasCompactasDicenLoMismoQueLasTarjetas() throws Exception {
        try (var rig = rig(3)) {
            rig.caido(2);
            var m = medir(rig, 1280, 680);
            assertEquals(3, m.filas(), m.toString());
            var ana = m.textos().get(0);
            assertTrue(ana.containsAll(List.of("Ana Torres", "Juez 1", "Conectado · visto hace 2 s", "Calificando…")),
                    ana.toString());
            var maria = m.textos().get(1);
            assertTrue(maria.containsAll(List.of("María López", "Juez 2", "Sin conexión", "visto hace 25 s",
                    "Cómo reconectar")), maria.toString());
            assertEquals(1L, maria.stream().filter(t -> t.toLowerCase().contains("sin conexión")).count(),
                    "la fila dice «Sin conexión» una sola vez: " + maria);
        }
    }

    @Test
    void enLaVentanaMinimaNadaSeSaleALosLados() throws Exception {
        try (var rig = rig(5)) {
            rig.caido(4);
            var m = medir(rig, 1100, 700);
            assertTrue(m.jueces(), "un juez se sale de la vista a lo ancho a 1100 × 700: " + m);
            assertTrue(m.acciones(), "una acción queda fuera de la vista a 1100 × 700: " + m);
            assertEquals("Round 2 de 3", m.titulo(), "el round se lee entero, sin puntos suspensivos");
        }
    }

    @Test
    void elControlQueRecibeElFocoQuedaALaVistaAunqueHayaQueDesplazar() throws Exception {
        try (var rig = rig(5)) {
            for (int i = 0; i < 15; i++) {
                rig.descuentos.poner(EnVivoRig.F, 2, Esquina.ROJA);
            }
            var visto = FxTest.onFx(() -> {
                var screen = rig.pantalla();
                var escena = EnVivoEscena.montar(screen, 1280, 560);
                try {
                    var anular = all(screen).stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(b -> "Anular".equals(b.getText())).toList().get(14); // el 15.º, de la lista Roja (la Azul va arriba)
                    boolean antes = escena.seVeEntero(anular);
                    anular.requestFocus();
                    escena.layout();
                    return List.of(antes, escena.scene.getFocusOwner() == anular, escena.seVeEntero(anular));
                } finally {
                    escena.desmontar();
                }
            });
            assertFalse(visto.get(0), "la prueba necesita un «Anular» fuera de la vista");
            assertTrue(visto.get(1), "el botón recibió el foco");
            assertTrue(visto.get(2), "el botón con foco quedó fuera de la vista");
        }
    }

    @Test
    void maximizadaEnUnaPantallaDe1280x720QuedanUnos650DeAltoYLasAccionesSeVen() throws Exception {
        // 720 de la pantalla menos la barra de tareas (40) y la barra de título de la ventana (unos 30).
        try (var rig = rig(5)) {
            rig.caido(2);
            var m = medir(rig, 1280, 650);
            assertTrue(m.acciones(), "una acción queda fuera de la vista a 1280 × 650: " + m);
        }
    }

    @Test
    void enLaVentanaMinimaContandoSuMarcoLasAccionesSeVen() throws Exception {
        // La ventana mínima es de 1100 × 700 con su marco: al contenido le quedan unos 1084 × 660.
        try (var rig = rig(5)) {
            rig.caido(4);
            var m = medir(rig, 1084, 660);
            assertTrue(m.acciones(), "una acción queda fuera de la vista a 1084 × 660: " + m);
            assertTrue(m.jueces(), "un juez se sale de la vista a lo ancho a 1084 × 660: " + m);
        }
    }

    @Test
    void unClicEnUnControlNoMueveLaPantallaBajoElCursor() throws Exception {
        try (var rig = rig(5)) {
            for (int i = 0; i < 15; i++) {
                rig.descuentos.poner(EnVivoRig.F, 2, Esquina.ROJA);
            }
            var visto = FxTest.onFx(() -> {
                var screen = rig.pantalla();
                var escena = EnVivoEscena.montar(screen, 1280, 560);
                try {
                    var anular = all(screen).stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(b -> "Anular".equals(b.getText())).toList().get(14); // el 15.º, de la lista Roja (la Azul va arriba)
                    escena.asomar(anular); // medio botón queda bajo el borde de la vista
                    boolean entero = escena.seVeEntero(anular);
                    double antes = escena.scroll.getVvalue();
                    Event.fireEvent(anular, new MouseEvent(MouseEvent.MOUSE_PRESSED, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
                            false, false, false, false, true, false, false, false, false, false, null));
                    escena.layout();
                    return List.of(!entero, escena.scene.getFocusOwner() == anular,
                            antes == escena.scroll.getVvalue());
                } finally {
                    escena.desmontar();
                }
            });
            assertTrue(visto.get(0), "la prueba necesita un «Anular» a medias en el borde de la vista");
            assertTrue(visto.get(1), "el clic le dio el foco al botón");
            assertTrue(visto.get(2), "la pantalla se movió bajo el cursor");
        }
    }

    @Test
    void lasFilasCuyoTextoCabeEnUnRenglonMidenLoMismo() throws Exception {
        try (var rig = rig(5)) {
            var altos = FxTest.onFx(() -> {
                var screen = rig.pantalla();
                var escena = EnVivoEscena.montar(screen, 1280, 680);
                try {
                    return all(screen).stream().filter(n -> n.getStyleClass().contains(RoundsScreen.JUDGE_ROW))
                            .map(n -> (int) n.getLayoutBounds().getHeight()).toList();
                } finally {
                    escena.desmontar();
                }
            });
            assertEquals(5, altos.size(), altos.toString());
            assertEquals(1L, altos.stream().distinct().count(), "una fila quedó más alta que las demás: " + altos);
        }
    }

    @Test
    void menosUnoRojaYMenosUnoAzulLlevanLaFranjaDeSuEsquina() throws Exception {
        try (var rig = rig(3)) {
            var franjas = FxTest.onFx(() -> {
                var screen = rig.pantalla();
                return List.of(franja(screen, DescuentosPanel.ROJA_ID), franja(screen, DescuentosPanel.AZUL_ID));
            });
            // DSK-121: cris eligió quitar la barra (22/12); el contorno del botón ya dice la esquina.
            assertEquals(List.of("sin franja", "sin franja"), franjas);
        }
    }

    /** Ancho y clase de color del gráfico del botón {@code id}; "sin franja" si no trae. */
    private static String franja(Node screen, String id) {
        return screen.lookup("#" + id) instanceof Button b && b.getGraphic() instanceof Rectangle r
                ? (int) r.getWidth() + " " + String.join(" ", r.getStyleClass()) : "sin franja";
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

    private static List<String> texts(Node root) {
        return all(root).stream().filter(n -> n instanceof Labeled && n.isVisible())
                .map(n -> ((Labeled) n).getText()).filter(t -> t != null && !t.isBlank()).toList();
    }
}
