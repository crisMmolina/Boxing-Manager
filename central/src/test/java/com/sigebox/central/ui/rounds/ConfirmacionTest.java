package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.model.Esquina;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** DSK-058: los diálogos de En vivo, Terminación y Descuentos dicen lo que pasa y empiezan en la opción segura. */
class ConfirmacionTest {

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    private static List<String> textos(Dialog<?> d) {
        return d.getDialogPane().getButtonTypes().stream().map(ButtonType::getText).toList();
    }

    private static Button boton(Dialog<?> d, String texto) {
        var type = d.getDialogPane().getButtonTypes().stream().filter(t -> t.getText().equals(texto)).findFirst()
                .orElseThrow(() -> new AssertionError(texto + " no está en " + textos(d)));
        return (Button) d.getDialogPane().lookupButton(type);
    }

    @Test
    void losBotonesDicenLoQuePasaYNingunoEsPredeterminado() throws Exception {
        var alert = FxTest.onFx(() -> Confirmacion.of("Faltan jueces.", "Cerrar round 3 sin el juez 2", "Esperar"));
        assertEquals(List.of("Esperar", "Cerrar round 3 sin el juez 2"), FxTest.onFx(() -> textos(alert)));
        assertFalse(FxTest.onFx(() -> boton(alert, "Cerrar round 3 sin el juez 2").isDefaultButton()),
                "Enter no cierra el round");
        assertFalse(FxTest.onFx(() -> boton(alert, "Esperar").isDefaultButton()));
        assertTrue(FxTest.onFx(() -> boton(alert, "Esperar").isCancelButton()), "Esc es la opción segura");
    }

    @Test
    void alAbrirElFocoQuedaEnLaOpcionSegura() throws Exception {
        var alert = FxTest.onFx(() -> Confirmacion.of("¿Terminar?", "Terminar pelea", "Volver"));
        FxTest.onFx(() -> {
            alert.show(); // sin bloquear: se abre de verdad y JavaFX elige el foco
            return null;
        });
        FxTest.onFx(() -> null); // deja correr el runLater del foco
        try {
            assertEquals(FxTest.onFx(() -> boton(alert, "Volver")),
                    FxTest.onFx(() -> alert.getDialogPane().getScene().getFocusOwner()));
        } finally {
            FxTest.onFx(() -> {
                alert.close();
                return null;
            });
        }
    }

    @Test
    void soloLaAccionCuentaComoAceptar() throws Exception {
        var alert = FxTest.onFx(() -> Confirmacion.of("¿Terminar?", "Terminar pelea", "Volver"));
        var tipos = FxTest.onFx(() -> alert.getButtonTypes());
        assertTrue(Confirmacion.acepta(Optional.of(tipos.get(1))));
        assertFalse(Confirmacion.acepta(Optional.of(tipos.get(0))));
        assertFalse(Confirmacion.acepta(Optional.empty()));
    }

    @Test
    void cerrarSinJuecesNombraElRoundYLosFaltantes() throws Exception {
        assertEquals(List.of("Esperar", "Cerrar round 3 sin el juez 2"),
                FxTest.onFx(() -> textos(RoundsScreen.cierreSinJueces(3, List.of(2)))));
        assertEquals(List.of("Esperar", "Cerrar round 1 sin los jueces 1 y 3"),
                FxTest.onFx(() -> textos(RoundsScreen.cierreSinJueces(1, List.of(1, 3)))));
    }

    @Test
    void laPalabraDeCierreTambienDiceLoQuePasa() throws Exception {
        var dialog = FxTest.onFx(() -> RoundsScreen.palabraCierre(3));
        assertEquals(List.of("Esperar", "Cerrar round 3"), FxTest.onFx(() -> textos(dialog)));
        assertFalse(FxTest.onFx(() -> boton(dialog, "Cerrar round 3").isDefaultButton()));
        assertTrue(FxTest.onFx(() -> boton(dialog, "Esperar").isCancelButton()));
        assertTrue(FxTest.onFx(() -> dialog.getHeaderText().contains("AVANZAR")));
    }

    @Test
    void enLaPalabraElFocoEmpiezaEnElCampoParaEscribirla() throws Exception {
        var dialog = FxTest.onFx(() -> RoundsScreen.palabraCierre(2));
        FxTest.onFx(() -> {
            dialog.show();
            return null;
        });
        FxTest.onFx(() -> null);
        try {
            assertEquals(FxTest.onFx(dialog::getEditor), FxTest.onFx(() -> dialog.getDialogPane().getScene().getFocusOwner()));
        } finally {
            FxTest.onFx(() -> {
                dialog.close();
                return null;
            });
        }
    }

    @Test
    void elDescuentoNombraEsquinaYRoundYCambiaConElRound() throws Exception {
        var dialog = FxTest.onFx(() -> DescuentosPanel.rondaDialog(Esquina.ROJA, "¿En qué round?", List.of(1, 2, 3), 2));
        assertEquals(List.of("No aplicar", "Aplicar −1 a Roja en el round 2"), FxTest.onFx(() -> textos(dialog)));
        FxTest.onFx(() -> {
            dialog.setSelectedItem(3);
            return null;
        });
        assertEquals("Aplicar −1 a Roja en el round 3",
                FxTest.onFx(() -> ((Button) dialog.getDialogPane().lookupButton(dialog.getDialogPane().getButtonTypes().get(1))).getText()));
        assertFalse(FxTest.onFx(() -> boton(dialog, "No aplicar").isDefaultButton()));
    }

    @Test
    void anularUnDescuentoDiceAnular() throws Exception {
        var dialog = FxTest.onFx(() -> DescuentosPanel.motivoDialog("¿Por qué?"));
        assertEquals(List.of("No anular", "Anular descuento"), FxTest.onFx(() -> textos(dialog)));
    }

    @Test
    void ningunDialogoDeEnVivoTerminacionNiDescuentosUsaAceptarOCancelar() throws IOException {
        var ui = Path.of("src", "main", "java", "com", "sigebox", "central", "ui");
        try (Stream<Path> files = Stream.concat(Files.walk(ui.resolve("rounds")), Files.walk(ui.resolve("termination")))) {
            var con = files.filter(p -> p.toString().endsWith(".java")).filter(p -> {
                try {
                    var src = Files.readString(p);
                    return src.contains("ButtonType.OK") || src.contains("ButtonType.CANCEL");
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }).map(p -> p.getFileName().toString()).toList();
            assertEquals(List.of(), con);
        }
    }
}
