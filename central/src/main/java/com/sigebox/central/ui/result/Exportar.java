package com.sigebox.central.ui.result;

import java.io.IOException;
import java.nio.file.Files;
import java.util.function.Supplier;
import javafx.geometry.Side;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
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
        boton.setOnAction(e -> {
            if (boton.getScene() != null && boton.getScene().getWindow() != null) {
                menu.show(boton, Side.BOTTOM, 0, 4);
            }
        });
        return boton;
    }

    private static MenuItem item(String texto, String ext, Button boton, Supplier<String> nombre,
            Supplier<byte[]> datos, Label status, Guardar guardar) {
        var item = new MenuItem(texto);
        item.setOnAction(e -> {
            try {
                var owner = boton.getScene() == null ? null : boton.getScene().getWindow();
                var guardado = guardar.guardar(owner, nombre.get() + "." + ext, datos.get());
                if (guardado != null) {
                    status.setText("Guardado: " + guardado);
                }
            } catch (IOException | RuntimeException ex) {
                status.setText("No se pudo guardar: " + ex.getMessage());
            }
        });
        return item;
    }
}
