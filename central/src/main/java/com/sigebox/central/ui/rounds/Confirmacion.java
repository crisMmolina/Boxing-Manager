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

    /** Clave de {@code DialogPane.getProperties()}: un nodo (el cuadro de color de la esquina) que va antes del cuerpo. */
    public static final String MARCA = "sigebox.marca";

    /**
     * Receta 28: el cuadro de color de una esquina con su nombre, en una fila con los dos centrados en vertical. El
     * cuadro mide 12 px y no se estira; {@code claseCuadro} es {@code corner-red} o {@code corner-blue}.
     */
    public static javafx.scene.layout.HBox marca(String nombre, String claseCuadro) {
        var cuadro = new javafx.scene.layout.Region();
        cuadro.getStyleClass().add(claseCuadro);
        cuadro.setMinSize(12, 12);
        cuadro.setPrefSize(12, 12);
        cuadro.setMaxSize(12, 12);
        var fila = new javafx.scene.layout.HBox(8, cuadro, new javafx.scene.control.Label(nombre));
        // Por la línea de base del texto: el borde inferior del cuadro cae en la base, así el cuadro queda a la altura de
        // las mayúsculas y no por encima del texto, como con CENTER_LEFT.
        fila.setAlignment(javafx.geometry.Pos.BASELINE_LEFT);
        return fila;
    }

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
        // Un aviso nunca pone encabezado propio (el de JavaFX dice «Confirmación»): se pregunta por la acción.
        var encabezado = dialog instanceof Alert ? null : dialog.getHeaderText();
        var titulo = encabezado == null || encabezado.isBlank() ? "¿" + hacer.getText() + "?" : encabezado;
        javafx.scene.Node cuerpo = pane.getContent();
        if (dialog instanceof TextInputDialog t) {
            // Solo el campo, a todo el ancho: la rejilla del diálogo deja una columna vacía y relleno de más.
            var campo = t.getEditor();
            ((javafx.scene.layout.Pane) campo.getParent()).getChildren().remove(campo);
            pane.setContent(null);
            campo.setMaxWidth(Double.MAX_VALUE);
            var texto = pane.getContentText();
            // Sin relleno: el campo empieza donde el título (v7 receta 26); el anillo de foco cae dentro del campo.
            cuerpo = texto == null || texto.isBlank() ? new javafx.scene.layout.VBox(campo)
                    : new javafx.scene.layout.VBox(Ui.field(texto, campo));
        } else if (dialog instanceof javafx.scene.control.ChoiceDialog
                && cuerpo instanceof javafx.scene.layout.Pane p && p.getChildren().stream().anyMatch(n -> n instanceof javafx.scene.control.ComboBox)) {
            // El selector con su etiqueta arriba, como los campos de la app, sin la rejilla del diálogo.
            var combo = (javafx.scene.control.ComboBox<?>) p.getChildren().stream()
                    .filter(n -> n instanceof javafx.scene.control.ComboBox).findFirst().orElseThrow();
            p.getChildren().remove(combo);
            pane.setContent(null);
            combo.setMaxWidth(Double.MAX_VALUE);
            com.sigebox.central.ui.theme.ActionMenu.vestirAlAbrir(combo); // receta 30: la lista desplegable, como el menú ⋯
            var etiqueta = pane.getContentText();
            cuerpo = new javafx.scene.layout.VBox(Ui.field(etiqueta == null ? "" : etiqueta, combo));
        } else if (cuerpo != null) {
            pane.setContent(null); // el nodo pasa al modal: un nodo solo puede estar en un lugar
            // La clase "content" del diálogo (app.css .content: relleno 24/32/32/32 y 24 px de hueco) no es la del modal.
            cuerpo.getStyleClass().remove("content");
        } else {
            var contenido = pane.getContentText() == null ? "" : pane.getContentText();
            // Receta 28: la pregunta es el título y la consecuencia, el cuerpo. Solo se parte en «? »; no cambia palabras.
            if (dialog instanceof Alert && (encabezado == null || encabezado.isBlank()) && contenido.indexOf("? ") > 0) {
                var corte = contenido.indexOf("? ");
                titulo = contenido.substring(0, corte + 1);
                contenido = contenido.substring(corte + 2);
            }
            var texto = Ui.body(contenido);
            texto.setWrapText(true);
            cuerpo = texto;
        }
        // Una marca de esquina (cuadro de color, receta 28) va encima de la consecuencia, si el diálogo la trae.
        if (pane.getProperties().get(MARCA) instanceof javafx.scene.Node marca) {
            cuerpo = new javafx.scene.layout.VBox(12, marca, cuerpo);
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
