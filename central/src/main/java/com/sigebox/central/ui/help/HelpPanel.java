package com.sigebox.central.ui.help;

import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javafx.event.EventHandler;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Panel lateral de 420 px con «Recuperar la conexión» (receta 19 de docs/design/v7.md §8.4): título con «X», bloque de
 * estado, los pasos numerados (la central primero) y «Listo» fijo al pie. Se abre a la derecha de la ventana, sea cual
 * sea el bloque desde donde se pidió, y nunca se recorta: si no cabe junto al contenido, queda encima de él, que
 * conserva el ancho de la ventana mínima. Lo cierran «Listo», la «X» y Esc, y el foco vuelve al botón que lo abrió.
 */
public final class HelpPanel extends VBox {

    static final double WIDTH = 420;

    /** Lo que mide el contenido en la ventana mínima (1100 px menos la barra): con menos, las pantallas se aplastan. */
    private static final double CONTENIDO_MINIMO = 868;

    /** Lo que el panel dice arriba: la dirección que usan los jueces y cuántos de la pelea están conectados. */
    public record Estado(String direccion, int conectados, int jueces) {}

    private static volatile Supplier<Estado> estado;

    /** Fija de dónde sale el bloque de estado; sin fuente ({@code null}) el panel no lo pinta. */
    public static void estado(Supplier<Estado> fuente) {
        estado = fuente;
    }

    private final Button close;
    private final EventHandler<KeyEvent> escape = e -> {
        if (e.getCode() == KeyCode.ESCAPE) {
            close();
            e.consume();
        }
    };
    private BorderPane host;
    private Node opener;
    private Region center;
    private double centerMinWidth;
    private Insets centerMargin;
    private final InvalidationListener encimar = o -> encimar();

    HelpPanel(ConnectionGuide guide) {
        getStyleClass().addAll("help-panel", "ayuda-v7");
        setPrefWidth(WIDTH);
        setMinWidth(WIDTH);
        setMaxWidth(WIDTH);

        var x = new Button();
        x.getStyleClass().setAll("button", "help-close");
        x.setGraphic(Icons.icon("x", 16));
        x.setAccessibleText("Cerrar ayuda");
        x.setOnAction(e -> close());
        var header = new HBox(12, Ui.cardTitle(guide.title()), Ui.grow(), x);
        header.setAlignment(Pos.CENTER_LEFT);

        var content = new VBox(24);
        content.getStyleClass().add("help-content");
        var datos = datos();
        if (datos != null) {
            content.getChildren().add(status(datos));
        }
        boolean first = true;
        for (var section : guide.sections()) {
            if (!first) {
                var line = new Region();
                line.getStyleClass().add("help-separator");
                content.getChildren().add(line);
            }
            first = false;
            content.getChildren().add(section(section));
        }
        var scroll = new ScrollPane(content);
        scroll.getStyleClass().add("help-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setFocusTraversable(true); // con teclado: X → pasos (flechas) → Listo
        VBox.setVgrow(scroll, Priority.ALWAYS);

        close = Ui.primary("Listo");
        close.setMaxWidth(Double.MAX_VALUE);
        close.setOnAction(e -> close());
        var footer = new VBox(close);
        footer.getStyleClass().add("help-footer");

        getChildren().addAll(header, scroll, footer);
        setAccessibleText(guide.title());
    }

    /** Los datos del bloque de estado; {@code null} sin fuente o si la lectura falla (la ayuda se abre igual). */
    private static Estado datos() {
        var fuente = estado;
        try {
            return fuente == null ? null : fuente.get();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Node status(Estado datos) {
        var value = new Label(datos.direccion());
        value.getStyleClass().add("help-status-value");
        value.setMinWidth(Region.USE_PREF_SIZE);
        var address = new VBox(2, Ui.support("Dirección para los jueces"), value);
        var block = new VBox(8, address);
        block.getStyleClass().add("help-status");
        if (datos.jueces() > 0) {
            var dot = Ui.dot(datos.conectados() >= datos.jueces(), "Jueces");
            dot.setAccessibleText(null); // el texto de al lado ya lo dice
            dot.setRadius(4); // v7 §5.6: punto de 8 px; el color dice el estado, como en la tarjeta de §5.2
            if (datos.conectados() == 0) {
                dot.getStyleClass().add("sin-jueces");
            } else if (datos.conectados() < datos.jueces()) {
                dot.getStyleClass().add("faltan-jueces");
            }
            var judges = new HBox(8, dot, Ui.body(datos.conectados() + " de " + datos.jueces()
                    + (datos.jueces() == 1 ? " juez conectado" : " jueces conectados")));
            judges.setAlignment(Pos.CENTER_LEFT);
            block.getChildren().add(judges);
        }
        return block;
    }

    private static Node section(ConnectionGuide.Section section) {
        var name = new Label(section.name());
        name.getStyleClass().add("help-section");
        var steps = new VBox(16);
        int n = 1;
        for (var step : section.steps()) {
            var number = new Label(String.valueOf(n));
            number.getStyleClass().add("help-number");
            number.setMinWidth(28);
            number.setAccessibleText("Paso " + n++);
            var text = new VBox(4);
            if (!step.lead().isEmpty()) {
                var lead = Ui.body(step.lead());
                lead.getStyleClass().add("help-step-title");
                text.getChildren().add(lead);
            }
            var body = Ui.body(step.text());
            body.getStyleClass().add("help-step-body");
            text.getChildren().add(body);
            HBox.setHgrow(text, Priority.ALWAYS);
            var row = new HBox(12, number, text);
            row.setAlignment(Pos.BASELINE_LEFT);
            steps.getChildren().add(row);
        }
        return new VBox(12, name, steps);
    }

    /** Botón principal que cierra el panel. */
    public Button closeButton() {
        return close;
    }

    /**
     * Deja que el contenido siga por debajo del panel (margen derecho negativo) lo que le falte para medir
     * {@link #CONTENIDO_MINIMO}, sin pasar del ancho que tenía. Un ancho mínimo no sirve: {@link BorderPane} se
     * ensancharía entero y sacaría el panel de la ventana.
     */
    private void encimar() {
        double sinPanel = host.getWidth() - (host.getLeft() instanceof Region barra ? barra.getWidth() : 0);
        double tapado = Math.max(0, Math.min(CONTENIDO_MINIMO, sinPanel) - (sinPanel - WIDTH));
        BorderPane.setMargin(center, new Insets(0, -tapado, 0, 0));
    }

    /** Quita el panel de la ventana y devuelve el foco al botón que lo abrió, si sigue en pantalla. */
    public void close() {
        var from = host != null ? host : getParent() instanceof BorderPane b ? b : null;
        if (from == null || from.getRight() != this) {
            return;
        }
        from.setRight(null);
        from.removeEventHandler(KeyEvent.KEY_PRESSED, escape);
        if (center != null) {
            center.setMinWidth(centerMinWidth);
            from.widthProperty().removeListener(encimar);
            BorderPane.setMargin(center, centerMargin);
            center.getStyleClass().remove("help-open");
            center = null;
        }
        if (opener != null && opener.getScene() != null) {
            opener.requestFocus();
        }
    }

    /** Abre el panel en la ventana de {@code from} (o devuelve el que ya está abierto). */
    public static HelpPanel openIn(Node from) {
        var host = host(from);
        if (host == null) {
            return null;
        }
        if (host.getRight() instanceof HelpPanel open) {
            return open;
        }
        var panel = new HelpPanel(ConnectionGuide.load());
        panel.host = host;
        panel.opener = from;
        // En 1100 px no caben la barra, el contenido y el panel: el panel queda encima y el contenido no se aplasta.
        if (host.getCenter() instanceof Region c) {
            panel.center = c;
            panel.centerMinWidth = c.getMinWidth();
            c.setMinWidth(0);
            panel.centerMargin = BorderPane.getMargin(c);
            host.widthProperty().addListener(panel.encimar);
            panel.encimar();
            c.getStyleClass().add("help-open"); // sin su barra de desplazamiento: el panel queda encima, como cajón
        }
        host.setRight(panel);
        host.addEventHandler(KeyEvent.KEY_PRESSED, panel.escape);
        panel.close.requestFocus();
        return panel;
    }

    /** Abre el panel o, si ya está abierto, lo cierra (el ícono de la barra). */
    public static void toggleIn(Node from) {
        var host = host(from);
        if (host != null && host.getRight() instanceof HelpPanel open) {
            open.close();
        } else {
            openIn(from);
        }
    }

    /** El {@link BorderPane} más externo que contiene a {@code from}: la ventana de la central. */
    static BorderPane host(Node from) {
        BorderPane found = null;
        for (Node n = from; n != null; n = n.getParent()) {
            if (n instanceof BorderPane b) {
                found = b;
            }
        }
        return found;
    }

    /** Textos visibles del panel en orden (para pruebas y lectores de pantalla). */
    static List<String> texts(Node root) {
        var out = new ArrayList<String>();
        if (root instanceof Label l) {
            out.add(l.getText());
        }
        if (root instanceof ScrollPane s && s.getContent() != null) {
            out.addAll(texts(s.getContent()));
        }
        if (root instanceof Parent p) {
            for (var child : p.getChildrenUnmodifiable()) {
                out.addAll(texts(child));
            }
        }
        return out;
    }
}
