package com.sigebox.central.ui.rounds;

import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import java.util.Optional;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextInputDialog;

/**
 * DSK-058: confirmación con botones que dicen lo que pasa («Terminar pelea» / «Volver») en lugar de Aceptar y
 * Cancelar, que enseñan a aceptar sin leer. Ningún botón es predeterminado (Enter no confirma) y el foco empieza en
 * la opción segura, que también es la de Esc.
 */
public final class Confirmacion {

    private Confirmacion() {
    }

    /** Aviso con la acción {@code hacer} y la opción segura {@code quedarse}. */
    public static Alert of(String texto, String hacer, String quedarse) {
        var alert = Theme.dialog(new Alert(Alert.AlertType.CONFIRMATION, texto,
                new ButtonType(quedarse, ButtonBar.ButtonData.CANCEL_CLOSE),
                new ButtonType(hacer, ButtonBar.ButtonData.OK_DONE)));
        seguro(alert);
        return alert;
    }

    /** Pedir que escriba la palabra de confirmación: la acción {@code hacer} y la opción segura {@code quedarse}. */
    public static TextInputDialog palabra(String encabezado, String hacer, String quedarse) {
        var dialog = Theme.dialog(new TextInputDialog());
        dialog.setHeaderText(encabezado);
        dialog.getDialogPane().getButtonTypes().setAll(new ButtonType(quedarse, ButtonBar.ButtonData.CANCEL_CLOSE),
                new ButtonType(hacer, ButtonBar.ButtonData.OK_DONE));
        seguro(dialog);
        // Aquí escribir la palabra ya es la protección: el foco va al campo (Enter no confirma: sin predeterminado).
        var campo = dialog.getEditor();
        dialog.setOnShown(e -> {
            campo.requestFocus();
            Platform.runLater(campo::requestFocus);
        });
        return dialog;
    }

    /**
     * Muestra {@code dialog} como un {@link Modal} de la misma ventana (DSK-116), sin abrir otra, y devuelve lo mismo
     * que {@code showAndWait()}: el resultado de la acción si se aceptó, y el de la opción segura (o nada) si no. El
     * encabezado es el del diálogo (o el texto de la acción) y el cuerpo, su contenido o su texto. Un aviso sin campo
     * que escribir ({@link Alert}) usa el modo seguro: Enter no acepta y el foco empieza en la opción segura, con su
     * texto.
     */
    public static <R> Optional<R> mostrar(Dialog<R> dialog) {
        var pane = dialog.getDialogPane();
        ButtonType hacer = null;
        ButtonType quedarse = null;
        for (var t : pane.getButtonTypes()) {
            if (t.getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE) {
                quedarse = t;
            } else if (hacer == null) {
                hacer = t;
            }
        }
        if (hacer == null) {
            throw new IllegalArgumentException("El diálogo no tiene acción");
        }
        var encabezado = dialog.getHeaderText();
        var titulo = encabezado == null || encabezado.isBlank() ? hacer.getText() : encabezado;
        javafx.scene.Node cuerpo = pane.getContent();
        if (cuerpo != null) {
            pane.setContent(null); // el nodo pasa al modal: un nodo solo puede estar en un lugar
        } else {
            var texto = Ui.body(pane.getContentText() == null ? "" : pane.getContentText());
            texto.setWrapText(true);
            cuerpo = texto;
        }
        var modal = new Modal(titulo, cuerpo, hacer.getText());
        if (pane.lookupButton(hacer) instanceof Button accion) {
            modal.aceptable(accion.disableProperty().not());
        }
        if (dialog instanceof Alert) {
            modal.seguro(quedarse == null ? "Cancelar" : quedarse.getText());
        }
        boolean aceptado = modal.mostrar();
        return resultado(dialog, aceptado ? hacer : quedarse);
    }

    @SuppressWarnings("unchecked")
    private static <R> Optional<R> resultado(Dialog<R> dialog, ButtonType tipo) {
        if (tipo == null) {
            return Optional.empty();
        }
        var conversor = dialog.getResultConverter();
        return Optional.ofNullable(conversor == null ? (R) tipo : conversor.call(tipo));
    }

    /** Verdadero solo si se eligió la acción, no la opción segura ni cerrar la ventana. */
    public static boolean acepta(Optional<ButtonType> resultado) {
        return resultado.map(t -> t.getButtonData() == ButtonBar.ButtonData.OK_DONE).orElse(false);
    }

    /**
     * Pone los botones de {@code dialog} sin predeterminado y el foco inicial en el de {@code CANCEL_CLOSE}. Sirve
     * también para los diálogos de JavaFX que piden un dato (round, motivo).
     */
    static void seguro(Dialog<?> dialog) {
        Button safe = null;
        for (var type : dialog.getDialogPane().getButtonTypes()) {
            if (dialog.getDialogPane().lookupButton(type) instanceof Button b) {
                b.setDefaultButton(false);
                if (type.getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE) {
                    b.setCancelButton(true);
                    safe = b;
                }
            }
        }
        var focus = safe;
        if (focus != null) {
            dialog.setOnShown(e -> {
                focus.requestFocus();
                Platform.runLater(focus::requestFocus); // JavaFX vuelve a enfocar el primero al mostrarse
            });
        }
    }
}
