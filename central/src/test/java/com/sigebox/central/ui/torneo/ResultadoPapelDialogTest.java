package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** DSK-081: «Capturar resultado de papel» pide lo que el método exige y no deja guardar un resultado incompleto. */
class ResultadoPapelDialogTest {

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @Test
    void wpSinVotacionNoHabilitaGuardar() throws Exception {
        FxTest.onFx(() -> {
            var d = new ResultadoPapelDialog("Ana López", "Bea Ruiz", 3);
            d.ganador(Ganador.ROJA);
            d.metodo(Metodo.WP);
            var guardar = d.dialogo().getDialogPane().lookupButton(ResultadoPapelDialog.GUARDAR);
            assertTrue(guardar.isDisable(), "WP sin votación no debe habilitar «Guardar»");
            assertFalse(d.listo());
            assertTrue(d.falta().contains("votación"), d.falta());
            d.votos("3:2");
            assertTrue(d.listo());
            assertEquals(Optional.of(new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(3, 2),
                    Origen.PAPEL)), d.resultado());
            return null;
        });
    }

    @Test
    void votacionFueraDelReglamentoNoSeGuarda() throws Exception {
        FxTest.onFx(() -> {
            var d = new ResultadoPapelDialog("Ana López", "Bea Ruiz", 3);
            d.ganador(Ganador.AZUL);
            d.metodo(Metodo.WP);
            d.votos("2:2");
            assertFalse(d.listo());
            assertEquals(Optional.empty(), d.resultado());
            d.votos("5:0");
            assertTrue(d.listo());
            return null;
        });
    }

    @Test
    void rscExigeRoundYDwoExigeNinguno() throws Exception {
        FxTest.onFx(() -> {
            var d = new ResultadoPapelDialog("Ana López", "Bea Ruiz", 3);
            d.ganador(Ganador.ROJA);
            d.metodo(Metodo.RSC);
            assertFalse(d.listo(), "RSC sin round no se guarda");
            d.round(3);
            assertEquals(Optional.of(new ResultadoCombate(Ganador.ROJA, Metodo.RSC, 3, null, Origen.PAPEL)),
                    d.resultado());

            d.metodo(Metodo.DWO);
            assertFalse(d.listo(), "DWO con ganador no se guarda");
            d.ganador(Ganador.NINGUNO);
            assertEquals(Optional.of(new ResultadoCombate(Ganador.NINGUNO, Metodo.DWO, null, null, Origen.PAPEL)),
                    d.resultado());
            return null;
        });
    }

    @Test
    void elRoundNoPasaDelMaximoDelEvento() throws Exception {
        FxTest.onFx(() -> {
            var d = new ResultadoPapelDialog("Ana López", "Bea Ruiz", 3);
            d.ganador(Ganador.AZUL);
            d.metodo(Metodo.KO);
            d.round(4);
            assertFalse(d.listo(), "el round 4 no existe con 3 rounds");
            d.round(3);
            assertTrue(d.listo());
            return null;
        });
    }

    /** El rótulo «Round» solo se ve con los métodos que lo piden (DSK-081): ni la caja ni su rótulo sobran. */
    @Test
    void elRoundSeVeSoloConLosMetodosQueLoPiden() throws Exception {
        FxTest.onFx(() -> {
            var pane = new ResultadoPapelDialog("Ana López", "Bea Ruiz", 3).dialogo().getDialogPane();
            var comboMetodo = all(pane.getContent()).stream()
                    .filter(n -> n instanceof ComboBox<?> c && c.getItems().contains(Metodo.WP))
                    .map(n -> (ComboBox<?>) n).findFirst().orElseThrow();
            var rotuloRound = all(pane.getContent()).stream()
                    .filter(n -> n instanceof Label l && "Round".equals(l.getText())).findFirst().orElseThrow();
            elegir(comboMetodo, Metodo.WP);
            // El rótulo va dentro de su campo: se oculta el campo entero (rótulo y combo).
            var campoRound = rotuloRound.getParent();
            assertFalse(campoRound.isVisible(), "con WP no se pide round");
            elegir(comboMetodo, Metodo.RSC);
            assertTrue(campoRound.isVisible(), "con RSC sí se pide round");
            return null;
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> void elegir(ComboBox<?> c, T valor) {
        ((ComboBox<T>) c).setValue(valor);
    }

    /**
     * Captura del diálogo con un resultado completo, tal como lo llena la mesa: en los controles, no en el modelo.
     * Escribe {@code SIGEBOX_SCREENSHOTS/resultado-papel.png} (DSK-081).
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaElDialogoConUnResultadoCompleto() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var img = FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            var d = new ResultadoPapelDialog("Ana López", "Bea Ruiz", 3);
            var pane = d.dialogo().getDialogPane();
            for (var n : all(pane.getContent())) {
                if (n instanceof ComboBox<?> c && c.getItems().contains(Ganador.ROJA)) {
                    elegir(c, Ganador.ROJA);
                } else if (n instanceof ComboBox<?> c && c.getItems().contains(Metodo.WP)) {
                    elegir(c, Metodo.WP);
                } else if (n instanceof TextField t && "Ej. 3:2".equals(t.getPromptText())) {
                    t.setText("3:2");
                }
            }
            pane.setPrefWidth(480);
            var root = new BorderPane(pane);
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, 480, 520);
            Theme.apply(scene);
            root.applyCss();
            root.layout();
            return scene.snapshot(null);
        });
        var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < buf.getHeight(); y++) {
            for (int x = 0; x < buf.getWidth(); x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", out.resolve("resultado-papel.png").toFile());
    }
}
