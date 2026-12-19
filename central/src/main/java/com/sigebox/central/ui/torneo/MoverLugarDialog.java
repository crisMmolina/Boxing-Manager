package com.sigebox.central.ui.torneo;

import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * «Mover de lugar» con la llave bloqueada (spec 011 §C, DESIGN §7.9): se eligen dos lugares de la primera ronda y se
 * escribe el motivo, obligatorio. «Intercambiar» queda deshabilitado con su motivo mientras falte algo. Quien llama
 * pasa el {@link Movimiento} a {@code TorneoService.mover}, que es quien decide si se puede.
 */
public final class MoverLugarDialog {

    /** Intercambiar los lugares {@code a} y {@code b} (desde 1) por {@code motivo}. */
    public record Movimiento(int a, int b, String motivo) {
    }

    static final String INTERCAMBIAR = "Intercambiar";

    private final ComboBox<Integer> a = new ComboBox<>();
    private final ComboBox<Integer> b = new ComboBox<>();
    private final TextField motivo = new TextField();
    private final Label falta = Ui.support("");
    private final List<String> lugares;

    /** @param lugares el texto de cada lugar, por lugar: {@code lugares.get(0)} es «Lugar 1 · Ana López» */
    public MoverLugarDialog(List<String> lugares) {
        this.lugares = List.copyOf(lugares);
        for (int i = 1; i <= lugares.size(); i++) {
            a.getItems().add(i);
            b.getItems().add(i);
        }
        for (var combo : List.of(a, b)) {
            combo.setConverter(new javafx.util.StringConverter<>() {
                @Override
                public String toString(Integer lugar) {
                    return lugar == null ? "" : MoverLugarDialog.this.lugares.get(lugar - 1);
                }

                @Override
                public Integer fromString(String texto) {
                    return null;
                }
            });
            combo.setPromptText("Elige un lugar");
            combo.setMaxWidth(Double.MAX_VALUE);
            combo.valueProperty().addListener((o, x, y) -> actualizar());
        }
        motivo.setPromptText("Ej. error de captura en el concentrado");
        motivo.textProperty().addListener((o, x, y) -> actualizar());
        falta.getStyleClass().add("why");
        actualizar();
    }

    /** El formulario: los dos lugares, el motivo y lo que falta. */
    Node contenido() {
        var lugarA = Ui.field("Primer lugar", a);
        var lugarB = Ui.field("Segundo lugar", b);
        HBox.setHgrow(lugarA, Priority.ALWAYS);
        HBox.setHgrow(lugarB, Priority.ALWAYS);
        var box = new VBox(16, Ui.body("Los dos inscritos cambian de lugar. Queda en la bitácora con el motivo."),
                new HBox(16, lugarA, lugarB), Ui.field("Motivo", motivo), falta);
        box.setPrefWidth(512);
        return box;
    }

    void elegir(int primero, int segundo) {
        a.setValue(primero);
        b.setValue(segundo);
    }

    void motivo(String texto) {
        motivo.setText(texto);
    }

    /** {@code true} con dos lugares distintos y motivo. */
    boolean listo() {
        return falta().isEmpty();
    }

    /** Lo que falta para intercambiar, o vacío. */
    String falta() {
        if (a.getValue() == null || b.getValue() == null) {
            return "Elige los dos lugares.";
        }
        if (a.getValue().equals(b.getValue())) {
            return "Elige dos lugares distintos.";
        }
        if (motivo.getText() == null || motivo.getText().isBlank()) {
            return "Escribe el motivo.";
        }
        return "";
    }

    Optional<Movimiento> movimiento() {
        return listo() ? Optional.of(new Movimiento(a.getValue(), b.getValue(), motivo.getText().strip()))
                : Optional.empty();
    }

    private void actualizar() {
        falta.setText(falta());
        falta.setVisible(!listo());
        falta.setManaged(!listo());
    }

    /** Muestra el diálogo (DESIGN §5.10); vacío si se cancela. */
    static Optional<Movimiento> mostrar(MoverLugarDialog d) {
        var ok = new ButtonType(INTERCAMBIAR, ButtonBar.ButtonData.OK_DONE);
        var dialogo = Theme.dialog(new Dialog<ButtonType>());
        dialogo.setTitle("Mover de lugar");
        dialogo.setHeaderText("Mover de lugar");
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ok);
        dialogo.getDialogPane().setContent(d.contenido());
        var boton = dialogo.getDialogPane().lookupButton(ok);
        boton.setDisable(!d.listo());
        d.falta.textProperty().addListener((o, x, y) -> boton.setDisable(!d.listo()));
        return dialogo.showAndWait().filter(ok::equals).flatMap(x -> d.movimiento());
    }
}
