package com.sigebox.central.ui.result;

import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Ui;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.HBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/**
 * Un botón de exportar que abre un menú con PDF, CSV y Excel (DSK-070, DESIGN §7.4). Lo usan la ventana de una
 * pelea («Exportar esta pelea») y el reporte del evento. Guardar pasa por {@link Guardar}: en la app, el
 * diálogo de archivo con el nombre sugerido; en las pruebas, una respuesta fija.
 */
public final class Exportar {

    private Exportar() {
    }

    /** Guarda {@code datos} con {@code nombre} sugerido; devuelve el nombre del archivo guardado o null si se canceló. */
    @FunctionalInterface
    public interface Guardar {
        String guardar(Window owner, String nombre, byte[] datos) throws IOException;
    }

    /** El diálogo de archivo de la app, con el nombre sugerido y el filtro de su extensión. */
    public static final Guardar DIALOGO = (owner, nombre, datos) -> {
        var ext = nombre.substring(nombre.lastIndexOf('.') + 1);
        var chooser = new FileChooser();
        chooser.setInitialFileName(nombre);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(ext.toUpperCase(), "*." + ext));
        var file = chooser.showSaveDialog(owner);
        if (file == null) {
            return null;
        }
        Files.write(file.toPath(), datos);
        return file.getName();
    };

    /**
     * Le pone a {@code boton} el menú PDF, CSV y Excel; cada opción guarda con {@code nombre} (sin extensión) y deja
     * en {@code status} qué se guardó o por qué no. Devuelve el mismo botón.
     */
    public static Button menu(Button boton, Supplier<String> nombre, Supplier<byte[]> pdf, Supplier<byte[]> csv,
            Supplier<byte[]> xlsx, Label status, Guardar guardar) {
        var menu = new ContextMenu(
                item("PDF", "pdf", boton, nombre, pdf, status, guardar),
                item("CSV", "csv", boton, nombre, csv, status, guardar),
                item("Excel", "xlsx", boton, nombre, xlsx, status, guardar));
        boton.setContextMenu(menu);
        // Receta 30: la lista de exportar es una lista de acciones, con la misma hoja que el menú ⋯.
        menu.showingProperty().addListener((o, antes, abierto) -> {
            if (abierto) {
                Platform.runLater(ActionMenu::vestirListasDeMenu);
            }
        });
        boton.setOnAction(e -> {
            if (boton.getScene() != null && boton.getScene().getWindow() != null) {
                menu.show(boton, Side.BOTTOM, 0, 4);
            }
        });
        return boton;
    }

    /**
     * El grupo de exportar de la pantalla Resultado (docs/design/v7.md §8.2, referencia p.5): un botón de descarga que
     * abre el menú PDF, CSV y Excel, y los tres formatos a la vista, en un solo grupo. Cada uno guarda como
     * {@link #menu}: {@code nombre} sin extensión, y el resultado en {@code status}.
     */
    public static HBox grupo(Supplier<String> nombre, Supplier<byte[]> pdf, Supplier<byte[]> csv,
            Supplier<byte[]> xlsx, Label status, Guardar guardar) {
        var descarga = new Button();
        descarga.setGraphic(Icons.icon("arrow-down", 16));
        descarga.setAccessibleText("Descargar la pelea");
        descarga.setId("exportar-descarga");
        descarga.getStyleClass().add("exportar-descarga");
        menu(descarga, nombre, pdf, csv, xlsx, status, guardar);
        var pdfBoton = segmento("PDF", "exportar-pdf", "pdf", nombre, pdf, status, guardar);
        var csvBoton = segmento("CSV", "exportar-csv", "csv", nombre, csv, status, guardar);
        var xlsxBoton = segmento("Excel", "exportar-xlsx", "xlsx", nombre, xlsx, status, guardar);
        for (var b : List.of(descarga, pdfBoton, csvBoton, xlsxBoton)) {
            b.getStyleClass().add("exportar-segmento");
        }
        var grupo = new HBox(descarga, pdfBoton, csvBoton, xlsxBoton);
        grupo.getStyleClass().add("exportar-grupo");
        grupo.setAlignment(Pos.CENTER);
        return grupo;
    }

    private static Button segmento(String texto, String id, String ext, Supplier<String> nombre,
            Supplier<byte[]> datos, Label status, Guardar guardar) {
        var boton = new Button(texto); // sin «secondary»: el grupo pone su propio contorno (§8.2)
        boton.setId(id);
        boton.setOnAction(e -> guardar(boton, ext, nombre, datos, status, guardar));
        return boton;
    }

    private static MenuItem item(String texto, String ext, Button boton, Supplier<String> nombre,
            Supplier<byte[]> datos, Label status, Guardar guardar) {
        var item = new MenuItem(texto);
        item.setOnAction(e -> guardar(boton, ext, nombre, datos, status, guardar));
        return item;
    }

    private static void guardar(Button boton, String ext, Supplier<String> nombre, Supplier<byte[]> datos,
            Label status, Guardar guardar) {
        try {
            var owner = boton.getScene() == null ? null : boton.getScene().getWindow();
            var guardado = guardar.guardar(owner, nombre.get() + "." + ext, datos.get());
            if (guardado != null) {
                status.setText("Guardado: " + guardado);
            }
        } catch (IOException | RuntimeException ex) {
            status.setText("No se pudo guardar: " + ex.getMessage());
        }
    }
}
