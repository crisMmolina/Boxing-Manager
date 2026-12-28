package com.sigebox.central.ui.inicio;

import com.sigebox.central.service.FuncionService;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Stepper;
import com.sigebox.central.ui.theme.Ui;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * "Nuevo evento" desde Inicio (DESIGN v4 §7.1, spec 012 §E): nombre, fecha, rounds y jueces del evento, con
 * etiqueta arriba, y "Crear evento". No pide número de peleas ni crea cartelera: las peleas salen de las llaves de
 * sus divisiones, después de subir el concentrado en Evento.
 */
public final class NuevoEventoScreen {

    public static final String ID = "nuevo-evento";

    private final FuncionService funciones;
    private final Consumer<String> onCreated;

    /** @param onCreated recibe el id del evento creado */
    public NuevoEventoScreen(FuncionService funciones, Consumer<String> onCreated) {
        this.funciones = funciones;
        this.onCreated = onCreated;
    }

    /** Encabezado, aviso y formulario en una misma columna. */
    private static final double COLUMNA = 720;

    public Node build() {
        var name = new TextField();
        var date = new DatePicker(LocalDate.now());
        // DESIGN v5 §5.14: steppers en lugar de Spinner.
        var rounds = stepper(1, 12, 10, "Rounds por pelea");
        var judges = stepper(1, 5, 3, "Jueces");
        var status = aviso();
        var create = Ui.primary("Crear evento");
        create.getStyleClass().add("accion-principal"); // la única acción roja de la pantalla (v7 §10)
        create.setOnAction(e -> {
            status.setText("");
            try {
                var f = funciones.crear(name.getText(), date.getValue(), rounds.getValue(), judges.getValue(),
                        List.of());
                onCreated.accept(f.id());
            } catch (FuncionService.PeleaSinCerrarException ex) {
                status.setText(InicioScreen.PELEA_SIN_CERRAR); // DSK-143: el mismo motivo que Inicio; lo escrito sigue
            } catch (IllegalArgumentException | IllegalStateException ex) {
                status.setText("No se pudo crear el evento. Revisa la fecha, los rounds y los jueces.");
            }
        });
        var card = Ui.card(Ui.cardTitle("DATOS DEL EVENTO"),
                Ui.field("Nombre (opcional)", name),
                Ui.field("Fecha", date),
                new HBox(24, limited("Rounds por pelea", rounds, 1, 12), limited("Jueces", judges, 1, 5)),
                Ui.support("Las peleas salen de las llaves: después de crear el evento, sube el concentrado."),
                status, create);
        var sigue = Ui.next("Escribe los datos y pulsa Crear evento.");
        var header = new PageHeader("Nuevo evento").eyebrow("Inicio");
        for (var bloque : List.of(header, sigue, card)) {
            bloque.setMaxWidth(COLUMNA);
        }
        var root = new VBox(16, header, sigue, card);
        root.getStyleClass().add("evento-nuevo-v7");
        return root;
    }

    /** Por qué no se creó (v7 §5.14, atención); sin nada que decir no ocupa lugar. */
    private static Label aviso() {
        var l = Ui.support("");
        l.getStyleClass().add("evento-nuevo-error");
        var icono = Icons.icon("info", 18);
        l.setGraphic(icono);
        l.setGraphicTextGap(10);
        l.setMaxWidth(Double.MAX_VALUE);
        l.visibleProperty().bind(l.textProperty().isNotEmpty());
        l.managedProperty().bind(l.visibleProperty());
        return l;
    }

    /** El stepper con su etiqueta y, en cada límite, por qué su botón está apagado (spec 003). */
    private static javafx.scene.layout.VBox limited(String label, Stepper s, int min, int max) {
        var low = Ui.why("Mínimo " + min + ".", s.minusButton());
        var high = Ui.why("Máximo " + max + ".", s.plusButton());
        return new javafx.scene.layout.VBox(4, Ui.field(label, s), low, high);
    }

    private static Stepper stepper(int min, int max, int value, String name) {
        var s = new Stepper(min, max, value);
        s.setName(name);
        return s;
    }
}
