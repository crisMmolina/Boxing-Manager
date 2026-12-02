package com.sigebox.central.ui.theme;

import java.util.List;
import javafx.geometry.HPos;
import javafx.geometry.Orientation;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.layout.Pane;

/**
 * Rejilla de fichas iguales que llena el ancho (DSK-060): tantas columnas como quepan con {@code minTileWidth},
 * repartidas parejo entre las filas, y cada ficha con el mismo ancho. Las que no caben bajan de línea; una ficha
 * nunca se corta ni obliga a desplazar a los lados.
 */
public final class Tiles extends Pane {

    private double minTileWidth;
    private double gap;
    private int maxColumns = Integer.MAX_VALUE;

    public Tiles(double minTileWidth, double gap) {
        this.minTileWidth = minTileWidth;
        this.gap = gap;
    }

    /** Cambia el reparto: ancho mínimo de cada ficha, separación y tope de columnas (1 = una ficha por renglón). */
    public void acomodar(double minTileWidth, double gap, int maxColumns) {
        this.minTileWidth = minTileWidth;
        this.gap = gap;
        this.maxColumns = Math.max(1, maxColumns);
        requestLayout();
    }

    /** Columnas con que se reparten las fichas a lo ancho de {@code width}. */
    public int columns(double width) {
        int n = getManagedChildren().size();
        if (n == 0) {
            return 1;
        }
        int caben = (int) Math.min(maxColumns, Math.max(1, Math.floor((width + gap) / (minTileWidth + gap))));
        int filas = (int) Math.ceil(n / (double) Math.min(caben, n));
        return (int) Math.ceil(n / (double) filas);
    }

    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computeMinWidth(double height) {
        return snappedLeftInset() + snappedRightInset() + (getManagedChildren().isEmpty() ? 0 : minTileWidth);
    }

    @Override
    protected double computePrefWidth(double height) {
        int n = getManagedChildren().size();
        return snappedLeftInset() + snappedRightInset() + n * minTileWidth + Math.max(0, n - 1) * gap;
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    protected double computePrefHeight(double width) {
        List<Node> tiles = getManagedChildren();
        double insets = snappedTopInset() + snappedBottomInset();
        if (tiles.isEmpty()) {
            return insets;
        }
        double inner = (width < 0 ? computePrefWidth(-1) : width) - snappedLeftInset() - snappedRightInset();
        int cols = columns(inner);
        double tileWidth = tileWidth(inner, cols);
        double total = 0;
        for (int i = 0; i < tiles.size(); i += cols) {
            total += rowHeight(tiles, i, cols, tileWidth) + (i == 0 ? 0 : gap);
        }
        return insets + total;
    }

    @Override
    protected void layoutChildren() {
        List<Node> tiles = getManagedChildren();
        if (tiles.isEmpty()) {
            return;
        }
        double inner = getWidth() - snappedLeftInset() - snappedRightInset();
        int cols = columns(inner);
        double tileWidth = tileWidth(inner, cols);
        double y = snappedTopInset();
        for (int i = 0; i < tiles.size(); i += cols) {
            double h = rowHeight(tiles, i, cols, tileWidth);
            for (int c = 0; c < cols && i + c < tiles.size(); c++) {
                double x = snappedLeftInset() + c * (tileWidth + gap);
                layoutInArea(tiles.get(i + c), x, y, tileWidth, h, 0, HPos.LEFT, VPos.TOP);
            }
            y += h + gap;
        }
    }

    private double tileWidth(double inner, int cols) {
        return Math.max(0, Math.floor((inner - (cols - 1) * gap) / cols));
    }

    private static double rowHeight(List<Node> tiles, int from, int cols, double tileWidth) {
        double h = 0;
        for (int c = 0; c < cols && from + c < tiles.size(); c++) {
            h = Math.max(h, Math.ceil(tiles.get(from + c).prefHeight(tileWidth)));
        }
        return h;
    }
}
