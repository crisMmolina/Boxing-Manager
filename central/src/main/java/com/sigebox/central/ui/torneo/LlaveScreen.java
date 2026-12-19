package com.sigebox.central.ui.torneo;

import com.sigebox.central.service.TorneoService.Inscrito;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.central.ui.torneo.TorneoQuery.VistaDivision;
import com.sigebox.core.torneo.Llave;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Llave de una división (spec 011 §B, DESIGN §7.9): el lienzo de la llave a la derecha, con desplazamiento y zoom, y
 * el panel de inscritos a la izquierda, sin acomodar. Antes del sorteo la llave dice «Lugar n»; con N = 1, el único
 * inscrito es el campeón. Desde aquí no se sortea: el sorteo llega con DSK-078 y DSK-079.
 */
public final class LlaveScreen {

    public static final String ID = "llave";

    static final double ANCHO_PANEL = 280;
    /** Alto del área donde se ve la llave; la llave se desplaza dentro de ella. */
    static final double ALTO_LLAVE = 520;
    static final double[] ZOOM = {0.5, 0.75, 1.0, 1.25, 1.5};
    /** Lo mínimo al ajustar a lo ancho: más chico, el texto de las cajas no se lee; lo demás se desplaza. */
    static final double ZOOM_AJUSTE_MIN = 0.85;

    private final VistaDivision vista;
    private final Consumer<String> go;
    /** Ancho que se resta al ajustar: la barra vertical del desplazamiento. */
    static final double MARGEN_BARRA = 16;
    private int zoom = 2;
    /** Verdadero hasta que la mesa toca el zoom: entonces la llave se ajusta al ancho de la pantalla. */
    private boolean ajuste = true;

    public LlaveScreen(VistaDivision vista, Consumer<String> go) {
        this.vista = vista;
        this.go = go;
    }

    public Node build() {
        var header = new PageHeader("Llave");
        header.context("Divisiones › " + vista.titulo());
        var volver = Ui.secondary("Volver a Divisiones");
        volver.setOnAction(e -> go.accept(DivisionesScreen.ID));
        var chip = Ui.chip("Sin sortear", "neutral", "clock");
        var acciones = new HBox(8, chip, volver);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        header.action(acciones);

        var next = Ui.next("Revisa los inscritos antes de sortear.");
        var cuerpo = new HBox(16, panelInscritos(), lienzo());
        cuerpo.setAlignment(Pos.TOP_LEFT);
        return new VBox(16, header, next, cuerpo);
    }

    private VBox panelInscritos() {
        var lista = new VBox(10);
        if (vista.inscritos().isEmpty()) {
            lista.getChildren().add(Ui.support("Esta división no tiene inscritos."));
        }
        for (Inscrito i : vista.inscritos()) {
            var nombre = new Label(i.nombre());
            nombre.setStyle("-fx-font-size: 14px; -fx-text-fill: -sg-ink;");
            nombre.setWrapText(true);
            nombre.setMaxWidth(Double.MAX_VALUE);
            nombre.setMinHeight(Region.USE_PREF_SIZE);
            var club = new Label(i.club() == null ? "" : i.club());
            club.setStyle("-fx-font-size: 13px; -fx-text-fill: -sg-ink-2;");
            club.setMinHeight(Region.USE_PREF_SIZE);
            club.setVisible(i.club() != null && !i.club().isBlank());
            lista.getChildren().add(new VBox(0, nombre, club));
        }
        var panel = new VBox(12, Ui.cardTitle("Inscritos (" + vista.inscritos().size() + ")"), lista);
        panel.getStyleClass().add("card");
        panel.getStyleClass().add("compact");
        panel.setPrefWidth(ANCHO_PANEL);
        panel.setMinWidth(ANCHO_PANEL);
        panel.setMaxWidth(ANCHO_PANEL);
        return panel;
    }

    private VBox lienzo() {
        if (vista.inscritos().isEmpty()) {
            return new VBox();
        }
        int n = vista.inscritos().size();
        var nombres = n == 1 ? List.of(vista.inscritos().get(0).nombre()) : List.<String>of();
        var llave = new LlaveView(Llave.para(n), nombres, vista.femenil());

        var zoomLabel = new Label();
        var alejar = Ui.secondary("Alejar");
        alejar.setGraphic(Icons.icon("minus", 16));
        alejar.setAccessibleText("Alejar la llave");
        var acercar = Ui.secondary("Acercar");
        acercar.setGraphic(Icons.icon("plus", 16));
        acercar.setAccessibleText("Acercar la llave");
        alejar.setOnAction(e -> cambiarZoom(llave, zoomLabel, -1));
        acercar.setOnAction(e -> cambiarZoom(llave, zoomLabel, 1));
        var barra = new HBox(8, alejar, zoomLabel, acercar);
        barra.setAlignment(Pos.CENTER_LEFT);
        aplicarZoom(llave, zoomLabel);

        var desplazable = new ScrollPane(new Group(llave));
        desplazable.setFitToWidth(false);
        desplazable.setFitToHeight(false);
        desplazable.setPannable(true);
        desplazable.setPrefViewportHeight(ALTO_LLAVE);
        HBox.setHgrow(desplazable, Priority.ALWAYS);
        // Mientras no se toque el zoom, la llave cabe a lo ancho (entre 85 % y 100 %; lo demás se desplaza).
        desplazable.widthProperty().addListener((o, viejo, nuevo) -> {
            if (ajuste) {
                ajustar(llave, zoomLabel, nuevo.doubleValue() - MARGEN_BARRA);
            }
        });

        var box = new VBox(8, barra, desplazable);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private void cambiarZoom(LlaveView llave, Label etiqueta, int paso) {
        ajuste = false;
        zoom = Math.max(0, Math.min(ZOOM.length - 1, zoom + paso));
        aplicarZoom(llave, etiqueta);
    }

    private void aplicarZoom(LlaveView llave, Label etiqueta) {
        poner(llave, etiqueta, ZOOM[zoom]);
    }

    private static void ajustar(LlaveView llave, Label etiqueta, double ancho) {
        double z = Math.max(ZOOM_AJUSTE_MIN, Math.min(ZOOM[2], ancho / llave.getPrefWidth()));
        poner(llave, etiqueta, z);
    }

    private static void poner(LlaveView llave, Label etiqueta, double z) {
        llave.setScaleX(z);
        llave.setScaleY(z);
        etiqueta.setText(Math.round(z * 100) + " %");
    }
}
