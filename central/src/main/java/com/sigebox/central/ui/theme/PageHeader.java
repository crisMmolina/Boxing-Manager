package com.sigebox.central.ui.theme;

import java.util.List;
import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Encabezado de pantalla v5 (spec 006 §Central): arriba una línea de contexto (evento o pelea "Roja vs Azul"), debajo
 * el título y a la derecha la acción principal. DSK-100 (spec 013): {@link #paso} y {@link #eyebrow} le dan el look v7,
 * con el eyebrow «PASO N DE 4 · PELEA N» y el título en mayúsculas; sin llamarlos, el encabezado sigue como en la v5.
 */
public final class PageHeader extends HBox {

    private final Label eyebrow = new Label();
    private final Label context = new Label();
    private final Label title;
    private final String titleText;
    private final HBox actionBox = new HBox(8);

    public PageHeader(String titleText) {
        getStyleClass().add("page-header");
        setAlignment(Pos.BOTTOM_LEFT);
        setSpacing(16);
        context.getStyleClass().add("page-context");
        eyebrow.getStyleClass().add("page-eyebrow");
        eyebrow(null);
        this.titleText = titleText;
        title = Ui.screenTitle(titleText);
        var left = new VBox(2, eyebrow, context, title);
        actionBox.setAlignment(Pos.CENTER_RIGHT);
        getChildren().addAll(left, Ui.grow(), actionBox);
        context(null);
    }

    /** Línea de contexto; nula o vacía la oculta. */
    public PageHeader context(String text) {
        boolean on = text != null && !text.isBlank();
        context.setText(on ? text : "");
        context.setVisible(on);
        context.setManaged(on);
        return this;
    }

    /** Contexto de pelea: "Roja vs Azul". */
    public PageHeader fight(String roja, String azul) {
        return context(roja + " vs " + azul);
    }

    /** Acción principal a la derecha (reemplaza la anterior; nula la quita). */
    public PageHeader action(Node node) {
        if (node == null) {
            actionBox.getChildren().clear();
        } else {
            actionBox.getChildren().setAll(node);
        }
        return this;
    }

    /** Cantidad de pasos de una pelea en la barra: Evento, Jueces, En vivo y Resultado (v7 §5.3). */
    public static final int PASOS = 4;

    /**
     * Encabezado v7 (docs/design/v7.md §5.3): el eyebrow «PASO N DE 4 · PELEA N» arriba (sin pelea si es {@code null}) y
     * el título en mayúsculas debajo, en Montserrat ExtraBold. {@code pelea} es el número de pelea del evento (spec 012).
     */
    public PageHeader paso(int n, Integer pelea) {
        return eyebrow("Paso " + n + " de " + PASOS + (pelea == null ? "" : " · Pelea " + pelea));
    }

    /** Eyebrow v7 en mayúsculas («TORNEO», «EN VIVO · PELEA 8»); nulo o vacío lo quita. Pone el encabezado en v7. */
    public PageHeader eyebrow(String text) {
        boolean on = text != null && !text.isBlank();
        eyebrow.setText(on ? text.toUpperCase(Locale.ROOT) : "");
        eyebrow.setVisible(on);
        eyebrow.setManaged(on);
        if (on) {
            v7();
        }
        return this;
    }

    /** El look v7: título en mayúsculas (el texto que lee {@link #titleText()} no cambia). */
    private void v7() {
        if (!getStyleClass().contains("v7")) {
            getStyleClass().add("v7");
            title.getStyleClass().add("page-title-v7");
        }
        title.setText(titleText.toUpperCase(Locale.ROOT));
    }

    public String eyebrowText() {
        return eyebrow.isVisible() ? eyebrow.getText() : "";
    }

    /** El título tal como se ve: en mayúsculas con el encabezado v7. */
    public String titleShown() {
        return title.getText();
    }

    public String contextText() {
        return context.isVisible() ? context.getText() : "";
    }

    public String titleText() {
        return titleText;
    }

    public Node actionNode() {
        return actionBox.getChildren().isEmpty() ? null : actionBox.getChildren().get(0);
    }

    /** Navegación de la central: la barra superior ({@link StepsBar}) o la lateral v5 ({@link SideNav}). */
    public interface NavBar {

        /** Marca el paso o enlace de la pantalla visible. */
        void select(String id);

        /** Dentro de un evento muestra sus pasos; fuera, solo los fijos y {@code keepLink}. */
        void showEvent(boolean inEvent, String keepLink);

        /** Id del paso o enlace activo, o {@code null}. */
        String currentId();

        /** Ids de los pasos en orden. */
        List<String> stepIds();
    }
}
