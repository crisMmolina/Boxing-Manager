package com.sigebox.central.ui.result;

import com.sigebox.central.export.ExportService;
import com.sigebox.central.export.ResultSheet;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Resultado a pantalla completa, solo en la laptop del operador: los puntos de cada juez con sus
 * descuentos y su suma, y «Exportar esta pelea» (PDF, CSV o Excel) (DESIGN v3 §7.4, sin logotipos). El ganador y la
 * decisión solo van en el PDF y el CSV. Esc la cierra.
 */
public final class ResultScreen {

    private ResultScreen() {
    }

    /** Cómo se abre la ventana de resultado. */
    public enum Mode { PANTALLA_COMPLETA, MAXIMIZADA }

    /** El modo para el sistema {@code osName} ({@code os.name}). */
    static Mode modeFor(String osName) {
        // macOS no deja poner a pantalla completa una ventana con dueño: JavaFX se queda en
        // MacView._enterFullscreen y la interfaz se congela (spec 008, DSK-053).
        return osName != null && osName.toLowerCase(java.util.Locale.ROOT).startsWith("mac")
                ? Mode.MAXIMIZADA : Mode.PANTALLA_COMPLETA;
    }

    public static Stage show(Window owner, ResultSheet sheet, ExportService export) {
        var stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle("Resultado · " + sheet.pelea().esquinaRoja() + " vs " + sheet.pelea().esquinaAzul());
        var scene = new Scene(content(stage, sheet, export), 1280, 800);
        Theme.apply(scene);
        stage.setScene(scene);
        if (modeFor(System.getProperty("os.name")) == Mode.MAXIMIZADA) {
            stage.setMaximized(true);
        } else {
            stage.setFullScreenExitHint("Esc para salir de pantalla completa");
            stage.setFullScreen(true);
        }
        stage.show();
        return stage;
    }

    /** Lo que muestra la ventana {@code stage}, que no hace falta que esté abierta. */
    public static BorderPane content(Stage stage, ResultSheet sheet, ExportService export) {
        return content(stage, sheet, export, Exportar.DIALOGO);
    }

    /**
     * Con {@code guardar} para los archivos (las pruebas no abren diálogos). Exportar la pelea es secundario: lo
     * principal es el reporte del evento (DSK-070); PDF, CSV y Excel van en el menú de «Exportar esta pelea».
     */
    public static BorderPane content(Stage stage, ResultSheet sheet, ExportService export, Exportar.Guardar guardar) {
        var status = Ui.support("");
        var exportar = Exportar.menu(Ui.secondary("Exportar esta pelea"), () -> "resultado-" + sheet.pelea().id(),
                () -> export.pdf(sheet), () -> export.csvBytes(sheet), () -> export.xlsx(sheet), status, guardar);
        exportar.setId("exportar-pelea");
        var close = Ui.secondary("Cerrar ventana"); // "Cerrar pelea" y "Cerrar round" son otra cosa
        close.setOnAction(e -> stage.close());
        var actions = new HBox(12, exportar, close, status);
        actions.setAlignment(Pos.CENTER_LEFT);

        var body = body(sheet);
        var root = new BorderPane(body);
        root.getStyleClass().add("app-root");
        // DESIGN v5 §5.12: el encabezado de la sección con la pelea como contexto; los totales entran contando.
        var header = new com.sigebox.central.ui.theme.PageHeader("Resultado")
                .fight(sheet.pelea().esquinaRoja(), sheet.pelea().esquinaAzul());
        root.setTop(new VBox(16, Ui.brand(false), header, Ui.next("Exporta el resultado o cierra esta ventana.")));
        CountUp.playAll(body);
        root.setBottom(actions);
        BorderPane.setMargin(body, new Insets(24, 0, 24, 0));
        root.setPadding(new Insets(40));
        return root;
    }

    /** La tabla de puntos y, al lado, la suma de cada juez en grande. */
    static HBox body(ResultSheet sheet) {
        var p = sheet.pelea();
        var main = Ui.card(Ui.support("Resultado final"),
                Ui.support(p.esquinaRoja() + " (roja) vs " + p.esquinaAzul() + " (azul) · " + p.rounds() + " rounds"),
                ResultTable.of(sheet));
        HBox.setHgrow(main, Priority.ALWAYS);

        var judges = new VBox(16);
        judges.setPrefWidth(440);
        judges.setMinWidth(440);
        for (var row : sheet.rows()) {
            var red = Ui.numeral(String.valueOf(row.totalRed()), "red");
            var blue = Ui.numeral(String.valueOf(row.totalBlue()), "blue");
            red.getStyleClass().add("judge-total");
            blue.getStyleClass().add("judge-total");
            var total = new HBox(8, red, Ui.numeral("–", "neutral"), blue);
            total.getChildren().forEach(n -> n.getStyleClass().add("big"));
            total.setAlignment(Pos.CENTER_LEFT);
            var card = Ui.card(Ui.cardTitle("Juez " + row.seat() + (row.name() == null ? "" : " · " + row.name())),
                    total);
            card.getStyleClass().add("compact");
            judges.getChildren().add(card);
        }
        return new HBox(24, main, judges);
    }
}
