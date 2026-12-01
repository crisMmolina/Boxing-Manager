package com.sigebox.central.ui.help;

import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Ui;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/** Botones de ayuda de conexión (DESIGN §5.8): el ícono fijo de la barra y «Cómo reconectar». */
public final class HelpButton {

    static final String RECONNECT = "? Cómo reconectar";

    /** Lo que se lee en el botón; el «?» lo pone el ícono. */
    static final String RECONNECT_LABEL = "Cómo reconectar";

    private static final String ICON = "circle-question-mark";

    private HelpButton() {
    }

    /** Ícono de ayuda con zona de 36 px en la barra; abre o cierra el panel de ayuda. */
    public static Button bar() {
        var b = new Button("?");
        b.getStyleClass().setAll("button", "help-button");
        b.setGraphic(Icons.icon(ICON, 20));
        b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        b.setAccessibleText("Ayuda de conexión");
        b.setTooltip(new Tooltip("Ayuda de conexión"));
        b.setOnAction(e -> HelpPanel.toggleIn(b));
        return b;
    }

    /** «Cómo reconectar» de 36 px con el ícono de ayuda; va junto a todo «Sin conexión» y abre el panel. */
    public static Button reconnect() {
        return reconnect(null);
    }

    /** {@link #reconnect()} que dice a los lectores de pantalla de quién es ({@code who}: "Juez 2"). */
    public static Button reconnect(String who) {
        var b = Ui.secondary(RECONNECT);
        b.getStyleClass().add("reconnect");
        var text = new Label(RECONNECT_LABEL);
        text.getStyleClass().add("reconnect-text");
        var graphic = new HBox(6, Icons.icon(ICON, 16), text);
        graphic.setAlignment(Pos.CENTER_LEFT);
        b.setGraphic(graphic);
        b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        b.setAccessibleText(who == null ? RECONNECT_LABEL : RECONNECT_LABEL + ", " + who);
        b.setMinWidth(Region.USE_PREF_SIZE); // nunca partido
        b.setOnAction(e -> HelpPanel.openIn(b));
        return b;
    }

    /**
     * Estado de conexión de un juez: punto lleno o anillo, el texto y, sin conexión, «Cómo reconectar». Si no
     * cabe en la misma línea, el botón baja entero a la siguiente.
     */
    public static FlowPane connection(boolean connected, String who) {
        var row = new FlowPane(8, 6);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("connection");
        row.getChildren().addAll(Ui.dot(connected, who), Ui.support(who + (connected ? " conectado" : " sin conexión")));
        if (!connected) {
            row.getChildren().add(reconnect(who));
        }
        return row;
    }
}
