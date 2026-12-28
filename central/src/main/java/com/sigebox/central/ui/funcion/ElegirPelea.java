package com.sigebox.central.ui.funcion;

import com.sigebox.central.service.PeleasDelEvento.PeleaDelEvento;
import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.central.ui.torneo.TorneoQuery;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * «Escoger otra pelea» (spec 014 §C, DSK-131): cualquier combate por pelear del torneo puede pasar a en vivo, no solo
 * el siguiente en orden. Lo ofrecen Evento, En vivo sin pelea y Resultado; la pelea se crea por el mismo camino que la
 * siguiente ({@link FuncionFlow#start(long)}) y la siguiente en orden sigue siendo la opción por defecto.
 */
public final class ElegirPelea {

    static final String ESCOGER = "Escoger otra pelea";
    static final String CON_PELEA_ABIERTA = "Hay una pelea sin cerrar. Ciérrala para escoger otra.";

    private ElegirPelea() {
    }

    /**
     * El botón «Escoger otra pelea». Con una pelea sin cerrar queda apagado y dice por qué.
     *
     * @param error dónde se dice por qué no se pudo iniciar
     */
    public static Button boton(FuncionFlow flow, Consumer<String> error) {
        var b = Ui.secondary(ESCOGER);
        b.setId("escoger-otra-pelea");
        b.setMinWidth(Region.USE_PREF_SIZE);
        if (flow.conPeleaSinCerrar()) {
            b.setDisable(true);
            b.setTooltip(new Tooltip(CON_PELEA_ABIERTA));
            b.setAccessibleHelp(CON_PELEA_ABIERTA);
        }
        b.setOnAction(e -> {
            var f = new Formulario(flow.porPelear(), flow.divisionDeLosJueces().orElse(null));
            if (new Modal(ESCOGER, f.nodo(), "Iniciar esta pelea").aceptable(f.elegida().isNotNull()).mostrar()) {
                iniciar(() -> flow.start(f.elegida().get().combateId()), flow, error);
            }
        });
        return b;
    }

    /**
     * Lo que ofrece En vivo cuando no hay pelea: la siguiente en orden con «Iniciar pelea N» y «Escoger otra pelea».
     * Vacío si el evento no es un torneo o ya no queda ninguna por pelear.
     */
    public static Optional<Node> tarjeta(FuncionFlow flow) {
        return flow.siguientePelea().map(p -> {
            var error = Ui.support("");
            error.managedProperty().bind(error.textProperty().isNotEmpty());
            var iniciar = Ui.primary("Iniciar pelea " + p.numero());
            iniciar.setMinWidth(Region.USE_PREF_SIZE);
            iniciar.getStyleClass().add("accion-principal");
            iniciar.setOnAction(e -> iniciar(flow::start, flow, error::setText));
            var acciones = new FlowPane(12, 12, iniciar, boton(flow, error::setText));
            var titulo = new Label(("Sigue: pelea " + p.numero()).toUpperCase(Locale.ROOT));
            titulo.getStyleClass().add("elegir-titulo");
            var card = Ui.card(titulo, esquina(p.roja().nombre(), true), esquina(p.azul().nombre(), false),
                    Ui.support(TorneoQuery.titulo(p.division())), acciones, error);
            card.getStyleClass().add("elegir-siguiente");
            return card;
        });
    }

    private static void iniciar(Runnable crear, FuncionFlow flow, Consumer<String> error) {
        try {
            crear.run();
            flow.empezada();
        } catch (RuntimeException ex) {
            error.accept(ex.getMessage());
        }
    }

    private static HBox esquina(String nombre, boolean roja) {
        var l = new Label(TorneoQuery.bonito(nombre));
        l.setWrapText(true);
        l.getStyleClass().add("elegir-esquina");
        var h = new HBox(8, Ui.cornerDot(roja), l);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    /** La lista de combates por pelear, con su buscador y el aviso de cambio de división. */
    private static final class Formulario {

        private final TextField buscar = new TextField();
        private final FilteredList<PeleaDelEvento> visibles;
        private final ListView<PeleaDelEvento> lista;
        private final Label aviso = new Label();
        private final Long divisionDeLosJueces;
        private final VBox nodo;

        /** @param divisionDeLosJueces la división de la última pelea en vivo; {@code null} si es la primera del evento */
        Formulario(List<PeleaDelEvento> opciones, Long divisionDeLosJueces) {
            this.divisionDeLosJueces = divisionDeLosJueces;
            visibles = new FilteredList<>(FXCollections.observableArrayList(opciones));
            lista = new ListView<>(visibles);
            lista.setCellFactory(v -> new Celda());
            lista.setPrefHeight(248); // con el aviso debajo cabe a 1100 × 700 sin una segunda barra
            lista.setAccessibleText("Peleas por pelear");
            lista.setPlaceholder(Ui.support("Ninguna pelea por pelear con ese nombre o división."));
            lista.getStyleClass().add("elegir-lista");
            buscar.setPromptText("Buscar por nombre o división");
            buscar.setAccessibleText("Buscar por nombre o división");
            buscar.textProperty().addListener((o, antes, texto) -> {
                var q = llano(texto);
                visibles.setPredicate(p -> llano(p.roja().nombre() + " " + p.azul().nombre() + " "
                        + TorneoQuery.titulo(p.division())).contains(q));
                // Lo elegido no puede quedar escondido por el filtro.
                if (elegida().get() != null && !visibles.contains(elegida().get())) {
                    lista.getSelectionModel().clearSelection();
                }
            });
            aviso.getStyleClass().add("elegir-aviso");
            aviso.setWrapText(true);
            aviso.setMinHeight(Region.USE_PREF_SIZE);
            aviso.setVisible(false);
            aviso.managedProperty().bind(aviso.visibleProperty());
            elegida().addListener((o, antes, p) -> avisar(p));
            nodo = new VBox(12, buscar, lista, aviso);
        }

        /** Avisa antes de iniciar: al cambiar de división, los jueces se vuelven a unir. */
        private void avisar(PeleaDelEvento p) {
            boolean cambia = p != null && divisionDeLosJueces != null && p.division().id() != divisionDeLosJueces;
            aviso.setText(cambia ? "Cambia de división a " + TorneoQuery.titulo(p.division())
                    + ": los jueces se vuelven a unir con su código." : "");
            aviso.setVisible(cambia);
        }

        Node nodo() {
            return nodo;
        }

        ReadOnlyObjectProperty<PeleaDelEvento> elegida() {
            return lista.getSelectionModel().selectedItemProperty();
        }
    }

    /** Sin acentos ni mayúsculas, para buscar. */
    private static String llano(String s) {
        return s == null ? "" : Normalizer.normalize(s.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    /** «12 · Varonil · Sub 15 · 60 kg» y, debajo, cada esquina con su club. */
    private static final class Celda extends ListCell<PeleaDelEvento> {

        @Override
        protected void updateItem(PeleaDelEvento p, boolean vacia) {
            super.updateItem(p, vacia);
            setText(null);
            if (vacia || p == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            var numero = new Label(String.valueOf(p.numero()));
            numero.getStyleClass().add("elegir-numero");
            numero.setMinWidth(36);
            var division = new Label(TorneoQuery.titulo(p.division()));
            division.getStyleClass().add("elegir-division");
            var datos = new VBox(4, division, conClub(p.roja().nombre(), p.roja().club(), true),
                    conClub(p.azul().nombre(), p.azul().club(), false));
            datos.setMinWidth(0);
            HBox.setHgrow(datos, Priority.ALWAYS);
            var fila = new HBox(12, numero, datos);
            fila.setAlignment(Pos.CENTER_LEFT);
            setGraphic(fila);
            setPrefWidth(0); // el nombre se ajusta al ancho de la lista en vez de sacar una barra horizontal
            setAccessibleText("Pelea " + p.numero() + ", " + p.roja().nombre() + " contra " + p.azul().nombre());
        }

        private static HBox conClub(String nombre, String club, boolean roja) {
            var n = new Label(TorneoQuery.bonito(nombre));
            n.getStyleClass().add("elegir-nombre");
            var c = new Label(club == null || club.isBlank() ? "" : TorneoQuery.bonito(club));
            c.getStyleClass().add("elegir-club");
            var h = new HBox(8, Ui.cornerDot(roja), n, c);
            h.setAlignment(Pos.CENTER_LEFT);
            return h;
        }
    }
}
