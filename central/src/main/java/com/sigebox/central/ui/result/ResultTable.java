package com.sigebox.central.ui.result;

import com.sigebox.central.export.ResultSheet;
import com.sigebox.central.ui.Labels;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.Descuento;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.Ganador;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Tabla de puntos de una pelea: una columna por juez con cada round, sus descuentos y la suma de cada
 * esquina. Todo viene ya calculado por {@code core}; aquí no se decide nada ni se nombra ganador.
 */
final class ResultTable {

    private ResultTable() {
    }

    static GridPane of(ResultSheet sheet) {
        var grid = new GridPane();
        grid.setHgap(20);
        grid.setVgap(8);
        int rounds = sheet.pelea().rounds();
        grid.add(Ui.support("Round"), 0, 0);
        for (int r = 1; r <= rounds; r++) {
            grid.add(Ui.body("R" + r), 0, r);
        }
        grid.add(Ui.body("Descuentos"), 0, rounds + 1);
        grid.add(Ui.body("Suma"), 0, rounds + 2);

        int x = 1;
        for (var row : sheet.rows()) {
            grid.add(Ui.support("Juez " + row.seat() + (row.name() == null ? "" : " · " + row.name())), x, 0);
            for (var c : row.cells()) {
                grid.add(c.red() == null ? Ui.support("—") : score(sheet.puesto(row.seat(), c, Esquina.ROJA),
                        sheet.puesto(row.seat(), c, Esquina.AZUL)), x, c.round());
            }
            grid.add(Ui.support(descuentos(sheet, row.seat())), x, rounds + 1);
            grid.add(score(row.totalRed(), row.totalBlue()), x, rounds + 2);
            x++;
        }
        return grid;
    }

    /**
     * Tabla v7 (docs/design/v7.md §5.5, referencia p.5): por round, R y A de cada juez; después DESC. (descuentos de
     * cada esquina), TOTAL R y A, y GANADOR con su punto de color. Todo viene de {@code core} y el ganador de cada juez es
     * el de su tarjeta. Los rounds van como los puso el juez, así que rounds − DESC. = TOTAL a la vista (DSK-125); abajo,
     * en qué round fue cada descuento y los que no contaron.
     */
    static GridPane v7(ResultSheet sheet) {
        var grid = new GridPane();
        grid.getStyleClass().add("resultado-tabla");
        // Sin separación entre celdas: la línea de cada fila y las franjas de TOTAL son continuas (v7 §5.5, p.5).
        grid.setHgap(0);
        grid.setVgap(0);
        int rounds = sheet.pelea().rounds();
        int desc = 1 + 2 * rounds; // columna del DESC. R; DESC. A le sigue
        int total = desc + 2; // TOTAL R; TOTAL A le sigue
        int ganador = total + 2;

        grid.add(encabezado("juez"), 0, 0, 1, 2);
        for (int r = 1; r <= rounds; r++) {
            int x = 1 + 2 * (r - 1);
            grid.add(encabezado("r" + r), x, 0, 2, 1); // «R10» cabe en su par de columnas; «ROUND 10» no
            subencabezado(grid, x);
        }
        grid.add(encabezado("desc."), desc, 0, 2, 1);
        subencabezado(grid, desc);
        grid.add(encabezado("total"), total, 0, 2, 1);
        subencabezado(grid, total);
        grid.add(encabezado("ganador"), ganador, 0, 1, 2);

        var ganadores = new HashMap<Integer, Ganador>();
        sheet.resultado().totales().forEach(t -> ganadores.put(t.juez(), t.ganador()));
        int fila = 2;
        for (var row : sheet.rows()) {
            var texto = "Juez " + row.seat() + (row.name() == null ? "" : " · " + row.name());
            // Un píxel de más: en pantallas de escala 2 la tabla redondea hacia abajo y el nombre salía con «…» (DSK-150).
            var nombre = new Label(texto) {
                @Override
                protected double computePrefWidth(double alto) {
                    return Math.ceil(super.computePrefWidth(alto)) + 1;
                }
            };
            nombre.getStyleClass().addAll("body", "resultado-juez");
            nombre.setWrapText(false); // el nombre va en una línea; si no cabe, se recorta con «…»
            nombre.setMaxWidth(ANCHO_JUEZ);
            nombre.setMaxHeight(Double.MAX_VALUE); // llena la altura de la fila: su línea queda con las demás
            nombre.setAlignment(Pos.CENTER_LEFT);
            nombre.setTooltip(new Tooltip(texto)); // el nombre completo, por si se recorta
            grid.add(nombre, 0, fila);
            for (var c : row.cells()) {
                int x = 1 + 2 * (c.round() - 1);
                if (c.red() == null) {
                    grid.add(celda("—", "resultado-vacio"), x, fila, 2, 1);
                } else {
                    grid.add(puntos(sheet.puesto(row.seat(), c, Esquina.ROJA), "red", false), x, fila);
                    grid.add(puntos(sheet.puesto(row.seat(), c, Esquina.AZUL), "blue", false), x + 1, fila);
                }
            }
            grid.add(descuento(sheet.restado(row.seat(), Esquina.ROJA), "red"), desc, fila);
            grid.add(descuento(sheet.restado(row.seat(), Esquina.AZUL), "blue"), desc + 1, fila);
            grid.add(puntos(row.totalRed(), "red", true), total, fila);
            grid.add(puntos(row.totalBlue(), "blue", true), total + 1, fila);
            grid.add(ganador(ganadores.get(row.seat())), ganador, fila);
            fila++;
        }
        grid.getChildren().stream().filter(n -> GridPane.getRowIndex(n) >= 2)
                .forEach(n -> n.getStyleClass().add("resultado-fila")); // filas separadas por línea (§5.5)
        var nota = nota(sheet);
        if (!nota.isEmpty()) {
            var l = Ui.support(nota);
            l.getStyleClass().add("resultado-nota");
            l.setWrapText(true);
            l.setMinWidth(0);
            l.setPrefWidth(0); // no ensancha las columnas: toma el ancho de la tabla y baja de línea
            l.setMaxWidth(Double.MAX_VALUE);
            grid.add(l, 0, fila, ganador + 1, 1);
        }
        // Cada columna mide lo que necesita su contenido (nunca menos: un número o un nombre no se recorta). Las de
        // rounds, descuentos y totales crecen a la vez para llenar la tarjeta; el juez y el ganador no crecen.
        grid.setMaxWidth(Double.MAX_VALUE);
        for (int c = 0; c <= ganador; c++) {
            var columna = new ColumnConstraints();
            columna.setHgrow(c == 0 || c == ganador ? Priority.NEVER : Priority.ALWAYS);
            columna.setFillWidth(true);
            grid.getColumnConstraints().add(columna);
        }
        return grid;
    }

    /** R y A bajo el encabezado de un par de columnas. */
    private static void subencabezado(GridPane grid, int x) {
        grid.add(celda("R", "resultado-red-texto"), x, 1);
        grid.add(celda("A", "resultado-blue-texto"), x + 1, 1);
    }

    /** Encabezado de la tabla: el texto va en minúsculas en el código y se pinta en mayúsculas (v7). */
    private static Label encabezado(String texto) {
        return celda(texto.toUpperCase(Locale.ROOT), "resultado-encabezado");
    }

    /** Texto centrado en su celda, que llena de ancho y de alto (así el fondo y la línea de la fila son continuos). */
    private static Label celda(String texto, String... clases) {
        var l = new Label(texto);
        l.getStyleClass().addAll(clases);
        return centrada(l);
    }

    /** Ancho máximo de la columna JUEZ: un nombre más largo se recorta con «…» y su nombre completo va en un tooltip. */
    private static final double ANCHO_JUEZ = 210;

    private static Label centrada(Label l) {
        l.setAlignment(Pos.CENTER);
        l.setMaxWidth(Double.MAX_VALUE);
        l.setMaxHeight(Double.MAX_VALUE);
        // Una cifra nunca baja de lo que mide: sin esto, JavaFX la recorta a «…» antes que el nombre.
        l.setMinWidth(Region.USE_PREF_SIZE);
        GridPane.setHalignment(l, HPos.CENTER);
        GridPane.setValignment(l, VPos.CENTER);
        return l;
    }

    /** Un número de la tabla en el color de su esquina; {@code total} lo marca para la columna de totales. */
    private static Label puntos(int valor, String esquina, boolean total) {
        var l = Ui.numeral(String.valueOf(valor), esquina);
        if (total) {
            l.getStyleClass().add("total");
        }
        return centrada(l);
    }

    /** Descuento de una esquina: «−1», o «—» si no restó nada. */
    private static Label descuento(int puntos, String esquina) {
        return centrada(puntos == 0 ? celda("—", "resultado-vacio") : Ui.numeral("−" + puntos, esquina));
    }

    /** «Descuentos: R1 Roja −2 · No contó en el total: R3 Azul −1»; vacío si no hubo. */
    private static String nota(ResultSheet sheet) {
        var partes = new ArrayList<String>();
        if (!sheet.descuentos().isEmpty()) {
            partes.add("Descuentos: " + porRound(sheet.descuentos()));
        }
        if (!sheet.sinContar().isEmpty()) {
            partes.add("No contó en el total: " + porRound(sheet.sinContar()));
        }
        return String.join(" · ", partes);
    }

    /** «R1 Roja −2, R3 Azul −1»: los puntos de cada round y esquina, juntos. */
    private static String porRound(List<Descuento> descuentos) {
        var puntos = new LinkedHashMap<String, Integer>();
        descuentos.forEach(d -> puntos.merge("R" + d.round() + " " + Labels.of(d.esquina()), d.puntos(), Integer::sum));
        return puntos.entrySet().stream().map(e -> e.getKey() + " −" + e.getValue())
                .collect(Collectors.joining(", "));
    }

    /** Punto de color de la esquina que gana la tarjeta del juez, con su texto; sin punto si no gana una esquina. */
    private static HBox ganador(Ganador g) {
        var box = new HBox(8);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setMinWidth(Region.USE_PREF_SIZE);
        if (g == Ganador.ROJA || g == Ganador.AZUL) {
            box.getChildren().add(Ui.cornerDot(g == Ganador.ROJA));
        }
        box.getChildren().add(Ui.body(g == null ? "—" : Labels.of(g)));
        return box;
    }

    private static Node score(int red, int blue) {
        return new HBox(4, Ui.numeral(String.valueOf(red), "red"), Ui.numeral("–", "neutral"),
                Ui.numeral(String.valueOf(blue), "blue"));
    }

    /** "R2 Roja −1", uno por línea. */
    private static String descuentos(ResultSheet sheet, int seat) {
        var lines = sheet.descuentos(seat).stream()
                .map(d -> "R" + d.round() + " " + Labels.of(d.esquina()) + " −" + d.puntos())
                .collect(Collectors.joining("\n"));
        return lines.isEmpty() ? "—" : lines;
    }
}
