package com.sigebox.central.ui.theme;

import javafx.application.Platform;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.paint.Color;
import javafx.stage.PopupWindow;
import javafx.stage.Window;

/**
 * Menú ⋯ de una fila (DESIGN v5 §5.15): reúne sus acciones en lugar de varios botones sueltos. Su lista (v7 receta
 * 30) lleva {@code v7-dialogos.css}: ver {@link #vestirListasDeMenu()}.
 */
public final class ActionMenu extends MenuButton {

    /** Hoja de la lista de acciones (receta 30), la misma que las hojas de la ventana. */
    static final String HOJA_LISTAS = "/com/sigebox/central/v7-dialogos.css";

    /** {@code accessibleText}: qué fila es ("Más acciones de la pelea 3"). */
    public ActionMenu(String accessibleText) {
        getStyleClass().add("action-menu");
        setGraphic(Icons.icon("ellipsis", 20));
        setAccessibleText(accessibleText);
        showingProperty().addListener((o, antes, abierto) -> {
            if (abierto) {
                Platform.runLater(ActionMenu::vestirListasDeMenu);
            }
        });
    }

    /**
     * La ventana emergente de un menú no recibe las hojas que app.css importa con {@code @import}: sin esto, la
     * lista sale con los colores v5. Se le añade {@code v7-dialogos.css} a cada lista de menú que esté abierta.
     */
    public static void vestirListasDeMenu() {
        var hoja = ActionMenu.class.getResource(HOJA_LISTAS).toExternalForm();
        for (Window w : Window.getWindows()) {
            // Menús, listas desplegables y calendarios son ventanas emergentes; las ayudas (Tooltip) no se tocan.
            if (w instanceof PopupWindow p && !(w instanceof javafx.scene.control.Tooltip) && p.getScene() != null
                    && p.getScene().getRoot() instanceof javafx.scene.Parent raiz) {
                // La raíz del popup toma el fondo de «.root» (app.css): sin esto, las esquinas de radio 12 se ven
                // cuadradas, con el color de fondo. El fondo lo pone la lista, no la raíz ni la escena.
                raiz.setStyle("-fx-background-color: transparent;");
                p.getScene().setFill(Color.TRANSPARENT);
                if (!p.getScene().getStylesheets().contains(hoja)) {
                    p.getScene().getStylesheets().add(hoja);
                }
            }
        }
    }

    /**
     * Vista una lista desplegable (un {@link javafx.scene.control.ComboBox}) cada vez que se abre, como los menús ⋯
     * (receta 30).
     */
    public static void vestirAlAbrir(javafx.scene.control.ComboBox<?> combo) {
        combo.showingProperty().addListener((o, antes, abierto) -> {
            if (abierto) {
                Platform.runLater(ActionMenu::vestirListasDeMenu);
            }
        });
    }

    /** Agrega una acción al final. */
    public MenuItem add(String text, Runnable action) {
        var item = new MenuItem(text);
        item.setOnAction(e -> action.run());
        getItems().add(item);
        return item;
    }

    /** Línea que separa las acciones que borran de las demás. */
    public void separator() {
        getItems().add(new SeparatorMenuItem());
    }
}
