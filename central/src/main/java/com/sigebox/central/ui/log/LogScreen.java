package com.sigebox.central.ui.log;

import com.sigebox.central.ui.Labels;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Skeleton;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.EventoBitacora;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * Vista de la bitácora del evento abierto (spec 012 §F): sus peleas y su torneo juntos por hora, filtrable por pelea,
 * por división y por tipo; los eventos nuevos aparecen solos. DSK-136: con la receta 17 de docs/design/v7.md §8.4.
 */
public final class LogScreen {

    public static final String ID = "bitacora";

    private static final String ALL = "Todos";
    /** Lo que ocupan encabezado, aviso y filtros: la tabla toma el resto de la ventana, sin bajar de su mínimo. */
    private static final double FUERA_DE_LA_TABLA = 344;
    private static final double ALTO_MINIMO = 340;
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    /** Filtros elegidos; {@code null} es "Todos". La división es su id. */
    private record Filter(String fight, String division, String type) {
    }

    private record Snapshot(Filter filter, List<EventoBitacora> rows, List<String> fights, List<String> divisions,
            List<String> types, java.util.Map<String, String> nombres, java.util.Map<String, String> divisiones) {
    }

    private LogScreen() {
    }

    public static void register(Screens<Node> screens, LogQuery query) {
        register(screens, query, LiveRefresh.BACKGROUND);
    }

    /** Como {@link #register(Screens, LogQuery)}, con las lecturas en {@code reads}. */
    public static void register(Screens<Node> screens, LogQuery query, Executor reads) {
        screens.register(ID, "Bitácora", () -> build(query, reads));
    }

    static Node build(LogQuery query) {
        return build(query, LiveRefresh.DIRECT);
    }

    static Node build(LogQuery query, Executor reads) {
        var fight = new ComboBox<String>();
        var division = new ComboBox<String>();
        var type = new ComboBox<String>();
        fight.getItems().add(ALL);
        division.getItems().add(ALL);
        type.getItems().add(ALL);
        fight.setValue(ALL);
        division.setValue(ALL);
        type.setValue(ALL);
        type.setConverter(new StringConverter<>() { // muestra la etiqueta; el valor sigue siendo el código
            @Override
            public String toString(String code) {
                return typeLabel(code);
            }

            @Override
            public String fromString(String text) {
                return text;
            }
        });
        var titulos = new AtomicReference<java.util.Map<String, String>>(java.util.Map.of());
        division.setConverter(new StringConverter<>() { // muestra el título; el valor sigue siendo el id
            @Override
            public String toString(String id) {
                return id == null || ALL.equals(id) ? ALL : titulos.get().getOrDefault(id, "División");
            }

            @Override
            public String fromString(String text) {
                return text;
            }
        });
        var table = new TableView<EventoBitacora>();
        table.getStyleClass().add("bitacora-tabla");
        var vacia = new javafx.scene.control.Label();
        vacia.getStyleClass().add("bitacora-vacia");
        table.setPlaceholder(vacia);
        table.getColumns().add(column("Hora", e -> TIME.format(Instant.ofEpochMilli(e.horaMs()))));
        // Spec 005: la pelea se nombra por su lugar y sus esquinas; el id interno no se muestra.
        var nombres = new AtomicReference<java.util.Map<String, String>>(java.util.Map.of());
        table.getColumns().add(conTooltip(column("Pelea", e -> LogQuery.nombre(nombres.get(), e.peleaId())), false));
        // Hora y Tipo siempre completas; Pelea y Detalle se reparten el resto (receta 17):
        // el detalle baja de renglón y se lee completo; la pelea cede con «…», para que la fila siga en 48 px (§5.5).
        fija(table.getColumns().get(0), 152);
        table.getColumns().get(1).setMinWidth(130);
        table.getColumns().get(1).setPrefWidth(200);
        fight.setConverter(new StringConverter<>() { // muestra el nombre; el valor sigue siendo el id
            @Override
            public String toString(String id) {
                return ALL.equals(id) ? ALL : LogQuery.nombre(nombres.get(), id);
            }

            @Override
            public String fromString(String text) {
                return text;
            }
        });
        var tipo = column("Tipo", e -> e.tipo());
        tipo.setCellFactory(c -> new javafx.scene.control.TableCell<>() { // v7 §5.6: punto y texto
            @Override
            protected void updateItem(String code, boolean empty) {
                super.updateItem(code, empty);
                setText(null);
                setGraphic(empty || code == null ? null : typeChip(code));
            }
        });
        fija(tipo, 300); // completo: el más largo, "Divisiones creadas del concentrado", y "Resultado capturado desde papel"
        table.getColumns().add(tipo);
        var detalle = conTooltip(column("Detalle", e -> sinIds(
                Labels.mensaje(e.tipo(), e.detalle()).replace("función ", "evento "), nombres.get())), true);
        detalle.setMinWidth(130);
        detalle.setPrefWidth(400);
        table.getColumns().add(detalle);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        VBox.setVgrow(table, Priority.ALWAYS);
        var slot = new VBox(Skeleton.lines(3));
        VBox.setVgrow(slot, Priority.ALWAYS);
        var count = Ui.support("");
        count.getStyleClass().add("bitacora-cuenta");
        count.setWrapText(false);
        count.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); // en una línea; ceden los filtros

        var divisionField = Ui.field("División", division);
        for (var combo : List.of(fight, division, type)) {
            combo.setMinWidth(110);
            combo.setPrefWidth(230);
        }
        var filters = new HBox(12, Ui.field("Pelea", fight), divisionField, Ui.field("Tipo", type), Ui.grow(), count);
        filters.getStyleClass().add("bitacora-filtros");
        filters.setAlignment(javafx.geometry.Pos.BOTTOM_LEFT);
        var card = Ui.card(filters, slot);
        VBox.setVgrow(card, Priority.ALWAYS);
        var root = new VBox(16, new com.sigebox.central.ui.theme.PageHeader("Bitácora").eyebrow("Evento"),
                Ui.next("Filtra por pelea, división o tipo para revisar lo ocurrido en el evento."), card);
        root.getStyleClass().add("bitacora-v7");
        table.prefHeightProperty().bind(root.sceneProperty().flatMap(javafx.scene.Scene::heightProperty)
                .map(alto -> Math.max(ALTO_MINIMO, alto.doubleValue() - FUERA_DE_LA_TABLA)).orElse(ALTO_MINIMO));

        var filter = new AtomicReference<>(new Filter(null, null, null));
        // Lectura fallida (§5.14 «Atención»): sin datos, el aviso ocupa la tabla; con datos, queda encima de la tarjeta.
        var conDatos = new AtomicBoolean(false);
        var refresco = new AtomicReference<LiveRefresh<Snapshot>>();
        var reintentar = Ui.secondary("Reintentar");
        reintentar.setOnAction(e -> refresco.get().poke());
        var aviso = avisoDeLectura(reintentar);
        var live = LiveRefresh.watch(root, reads, () -> {
            try {
                var f = filter.get();
                var elegida = f.division() == null ? null : Long.valueOf(f.division());
                var divisiones = query.divisiones();
                var rows = query.find(new LogQuery.Filtro(f.fight(), elegida, f.type()), LogQuery.DEFAULT_LIMIT);
                var porId = new java.util.LinkedHashMap<String, String>();
                divisiones.forEach(d -> porId.put(String.valueOf(d.id()), d.titulo()));
                var leida = new Snapshot(f, rows, query.fights(), List.copyOf(porId.keySet()), query.types(),
                        query.nombres(), porId);
                Platform.runLater(() -> root.getChildren().remove(aviso)); // una lectura buena quita el aviso
                return leida;
            } catch (RuntimeException e) {
                Platform.runLater(() -> avisar(root, slot, aviso, conDatos.get()));
                throw e; // LiveRefresh lo registra en el log
            }
        }, s -> {
            nombres.set(s.nombres());
            titulos.set(s.divisiones());
            sync(fight, s.fights());
            sync(division, s.divisions());
            sync(type, s.types());
            // Un evento anterior, sin divisiones, no muestra un filtro vacío.
            divisionField.setVisible(!s.divisions().isEmpty());
            divisionField.setManaged(!s.divisions().isEmpty());
            vacia.setText(s.filter().equals(new Filter(null, null, null)) ? "Todavía no hay nada en la bitácora."
                    : "Ningún evento con esos filtros.");
            show(table, s.rows());
            count.setText(s.rows().size() + " eventos"
                    + (s.rows().size() == LogQuery.DEFAULT_LIMIT ? " (los más recientes)" : ""));
            LiveRefresh.swap(slot, List.of(table));
            conDatos.set(true);
        });
        refresco.set(live);
        Runnable choose = () -> {
            filter.set(new Filter(chosen(fight), chosen(division), chosen(type)));
            live.poke();
        };
        fight.setOnAction(e -> choose.run());
        division.setOnAction(e -> choose.run());
        type.setOnAction(e -> choose.run());
        return root;
    }

    /** El aviso de una lectura que falló: el motivo, el ícono de alerta de §5.14 y «Reintentar». */
    private static HBox avisoDeLectura(Button reintentar) {
        var texto = Ui.body("No se pudo leer la bitácora.");
        texto.setGraphic(Icons.icon("circle-alert", 16));
        texto.setGraphicTextGap(10);
        var aviso = new HBox(12, texto, Ui.grow(), reintentar);
        aviso.getStyleClass().add("bitacora-aviso");
        aviso.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return aviso;
    }

    /** Muestra el aviso: ocupa la tabla si aún no hay datos; si los hay, queda encima de la tarjeta. */
    private static void avisar(VBox root, VBox slot, Node aviso, boolean conDatos) {
        if (!conDatos) {
            LiveRefresh.swap(slot, List.of(aviso));
        } else if (!root.getChildren().contains(aviso)) {
            root.getChildren().add(root.getChildren().size() - 1, aviso); // antes de la tarjeta
        }
    }

    /** Cambia el id interno de una pelea que aparezca en un detalle por su nombre (spec 005). */
    private static String sinIds(String texto, java.util.Map<String, String> nombres) {
        var out = texto;
        for (var e : nombres.entrySet()) {
            if (out.contains(e.getKey())) {
                out = out.replace("pelea " + e.getKey(), e.getValue()).replace(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    private static String chosen(ComboBox<String> box) {
        var value = box.getValue();
        return value == null || ALL.equals(value) ? null : value;
    }

    /** Actualiza las opciones sin cambiar la lista: un filtro abierto sigue abierto y conserva lo elegido. */
    private static void sync(ComboBox<String> box, List<String> options) {
        var next = new ArrayList<>(List.of(ALL));
        next.addAll(options);
        var items = box.getItems();
        if (items.equals(next)) {
            return;
        }
        var value = box.getValue();
        items.retainAll(next);
        for (int i = 0; i < next.size(); i++) {
            if (!items.contains(next.get(i))) {
                items.add(i, next.get(i));
            }
        }
        if (value == null || !next.contains(value)) {
            box.setValue(ALL);
        }
    }

    /** Cambia las filas solo si son otras y conserva la seleccionada. */
    private static void show(TableView<EventoBitacora> table, List<EventoBitacora> rows) {
        if (table.getItems().equals(rows)) {
            return;
        }
        var selected = table.getSelectionModel().getSelectedItem();
        table.getItems().setAll(rows);
        if (selected != null && rows.contains(selected)) {
            table.getSelectionModel().select(selected);
        }
    }

    /** Etiqueta del filtro de tipo: "Todos" o la etiqueta en español del código guardado. */
    static String typeLabel(String code) {
        return code == null || ALL.equals(code) ? ALL : Labels.evento(code);
    }

    /** El tipo de un evento con su punto (v7 §5.6): verde lo que salió bien, ámbar lo que espera, gris lo demás. */
    static javafx.scene.control.Label typeChip(String code) {
        var chip = Ui.chip(Labels.evento(code), typeVariant(code), null);
        var punto = new javafx.scene.layout.Region();
        punto.getStyleClass().add("bitacora-punto");
        chip.setGraphic(punto);
        chip.setGraphicTextGap(8);
        return chip;
    }

    /** La columna con ese ancho siempre: su texto no se corta y las demás ceden. */
    private static void fija(TableColumn<?, ?> columna, double ancho) {
        columna.setMinWidth(ancho);
        columna.setPrefWidth(ancho);
        columna.setMaxWidth(ancho);
    }

    /** El texto completo en un tooltip. Si no cabe, con {@code baja} sigue en otro renglón; sin él, se corta con «…». */
    private static TableColumn<EventoBitacora, String> conTooltip(TableColumn<EventoBitacora, String> columna,
            boolean baja) {
        columna.setCellFactory(c -> new javafx.scene.control.TableCell<>() {
            {
                setWrapText(baja);
                if (baja) {
                    getStyleClass().add("bitacora-detalle");
                }
            }

            /** La fila pregunta sin ancho: la celda responde con el de su columna, donde el texto se parte. */
            @Override
            protected double computePrefHeight(double ancho) {
                return super.computePrefHeight(!baja || getTableColumn() == null ? ancho : getTableColumn().getWidth());
            }

            @Override
            protected void updateItem(String texto, boolean empty) {
                super.updateItem(texto, empty);
                boolean hay = !empty && texto != null && !texto.isBlank();
                setText(hay ? texto : null);
                setTooltip(hay ? new javafx.scene.control.Tooltip(texto) : null);
            }
        });
        return columna;
    }

    static String typeVariant(String code) {
        var c = code.toLowerCase(java.util.Locale.ROOT); // en minúsculas: no son tipos de evento (LabelsTest)
        if (c.contains("approved") || c.contains("closed") || c.contains("connected") && !c.contains("dis")
                || c.endsWith("_sent") || c.contains("received") || c.contains("accepted")) {
            return "success";
        }
        if (c.contains("requested") || c.contains("pending") || c.contains("opened") || c.contains("wait")) {
            return "pending";
        }
        return "neutral";
    }

    private static TableColumn<EventoBitacora, String> column(String title,
            java.util.function.Function<EventoBitacora, String> value) {
        var col = new TableColumn<EventoBitacora, String>(title.toUpperCase(java.util.Locale.ROOT)); // v7 §5.5
        col.setCellValueFactory(c -> new ReadOnlyStringWrapper(value.apply(c.getValue())));
        return col;
    }
}
