package com.sigebox.central.ui.rounds;

import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.ui.Labels;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.Descuento;
import com.sigebox.core.model.Esquina;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Tarjeta de descuentos de En vivo (ADR 0005): quitar un punto a una esquina y anular con motivo. Lista cada
 * descuento por separado, sin sumas: En vivo no muestra totales ni ganador (PROJECT.md principio 3).
 */
final class DescuentosPanel {

    static final String ROJA_ID = "descuento-roja";
    static final String AZUL_ID = "descuento-azul";
    static final String CLUB_ROJA_ID = "envivo-club-roja";
    static final String CLUB_AZUL_ID = "envivo-club-azul";

    /** Lo que se le pregunta al operador; las pruebas lo sustituyen para no abrir diálogos. */
    interface Ask {

        /** Round elegido con {@code actual} por defecto; vacío si no confirma. */
        Optional<Integer> round(String pregunta, List<Integer> rounds, int actual);

        /** DSK-058: con la esquina, el botón dice a quién y en qué round se aplica. */
        default Optional<Integer> round(Esquina esquina, String pregunta, List<Integer> rounds, int actual) {
            return round(pregunta, rounds, actual);
        }

        /** Motivo escrito; vacío si cancela. */
        Optional<String> motivo(String pregunta);

        /** Receta 28: con la esquina del descuento, el diálogo de anular lleva su cuadro de color. */
        default Optional<String> motivo(Esquina esquina, String pregunta) {
            return motivo(pregunta);
        }
    }

    /** Diálogos reales de JavaFX. */
    static final Ask DIALOGS = new Ask() {
        @Override
        public Optional<Integer> round(String pregunta, List<Integer> rounds, int actual) {
            return round(null, pregunta, rounds, actual);
        }

        @Override
        public Optional<Integer> round(Esquina esquina, String pregunta, List<Integer> rounds, int actual) {
            return Confirmacion.mostrar(rondaDialog(esquina, pregunta, rounds, actual));
        }

        @Override
        public Optional<String> motivo(String pregunta) {
            return motivo(null, pregunta);
        }

        @Override
        public Optional<String> motivo(Esquina esquina, String pregunta) {
            return Confirmacion.mostrar(motivoDialog(esquina, pregunta));
        }
    };

    private final DescuentoService service;
    private final Supplier<String> fightId;
    private final Ask ask;
    private final Button roja = Ui.secondary("Aplicar −1 a Roja");
    private final Button azul = Ui.secondary("Aplicar −1 a Azul");
    private final Label status = Ui.support("");
    private final VBox listaRoja = new VBox(4);
    private final VBox listaAzul = new VBox(4);
    private final Label nombreRoja = nombreDeEsquina();
    private final Label nombreAzul = nombreDeEsquina();
    private final Label clubRoja = clubDeEsquina(CLUB_ROJA_ID);
    private final Label clubAzul = clubDeEsquina(CLUB_AZUL_ID);
    private final Node tarjetaRoja;
    private final Node tarjetaAzul;

    private String fight;
    private int rounds;
    private int current;
    private boolean open;
    private List<Descuento> shown;

    DescuentosPanel(DescuentoService service, Supplier<String> fightId, Ask ask) {
        this.service = service;
        this.fightId = fightId;
        this.ask = ask;
        roja.setId(ROJA_ID);
        azul.setId(AZUL_ID);
        roja.setOnAction(e -> poner(Esquina.ROJA));
        azul.setOnAction(e -> poner(Esquina.AZUL));
        // Sin texto ni renglones no ocupan lugar: la tarjeta mide lo que trae (DSK-060).
        status.managedProperty().bind(status.textProperty().isNotEmpty());
        status.visibleProperty().bind(status.textProperty().isNotEmpty());
        listaRoja.managedProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(listaRoja.getChildren()));
        listaAzul.managedProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(listaAzul.getChildren()));
        tarjetaRoja = tarjetaDeEsquina(Esquina.ROJA, roja, listaRoja, nombreRoja, clubRoja);
        tarjetaAzul = tarjetaDeEsquina(Esquina.AZUL, azul, listaAzul, nombreAzul, clubAzul);
        // DSK-110: si alguna esquina tiene club, las dos reservan la línea (la vacía, sin texto); si ninguna, no ocupa sitio.
        var algunClub = javafx.beans.binding.Bindings.or(clubRoja.textProperty().isNotEmpty(),
                clubAzul.textProperty().isNotEmpty());
        clubRoja.managedProperty().bind(algunClub);
        clubAzul.managedProperty().bind(algunClub);
        // DSK-121: un nombre de dos líneas no desalinea las tarjetas: los dos nombres miden lo que mida el más alto.
        javafx.beans.InvalidationListener igualar = o -> {
            double alto = Math.max(altoDe(nombreRoja), altoDe(nombreAzul));
            nombreRoja.setMinHeight(alto);
            nombreAzul.setMinHeight(alto);
        };
        for (var nombre : List.of(nombreRoja, nombreAzul)) {
            nombre.widthProperty().addListener(igualar);
            nombre.textProperty().addListener(igualar);
            nombre.fontProperty().addListener(igualar);
        }
    }

    /** Alto que pide el nombre con su ancho de ahora (más de una línea si es largo). */
    private static double altoDe(Label nombre) {
        return nombre.getWidth() <= 0 ? Region.USE_COMPUTED_SIZE : nombre.prefHeight(nombre.getWidth());
    }

    /**
     * Las dos tarjetas de esquina juntas, con el aviso de error debajo. En En vivo v7 cada tarjeta va en su columna
     * ({@link #esquina}) y el aviso en la de acciones ({@link #estado}); esto las junta para verlas enteras.
     */
    Node node() {
        var esquinas = new HBox(12, tarjetaRoja, tarjetaAzul);
        HBox.setHgrow(tarjetaRoja, Priority.ALWAYS);
        HBox.setHgrow(tarjetaAzul, Priority.ALWAYS);
        return new VBox(12, esquinas, status);
    }

    /** La tarjeta de descuentos de una esquina: franja, «Descuentos», sus renglones y su botón. */
    Node esquina(Esquina esquina) {
        return esquina == Esquina.ROJA ? tarjetaRoja : tarjetaAzul;
    }

    /** El aviso de error de los descuentos: va en la tarjeta de acciones, bajo los botones. */
    Label estado() {
        return status;
    }

    /** Renglones de las listas: cada uno le suma alto a la pantalla (DSK-060). */
    int filas() {
        return listaRoja.getChildren().size() + listaAzul.getChildren().size();
    }

    /** Sin pelea activa: botones apagados y listas vacías. */
    /**
     * Nombres de las dos esquinas de la pelea en curso (DSK-104) y su club bajo cada nombre (DSK-110). Un club
     * {@code null} o vacío no se ve ni ocupa sitio, y no queda el de una pelea anterior.
     */
    void esquinas(String roja, String azul, String clubRoja, String clubAzul) {
        nombreRoja.setText(roja == null ? "" : roja);
        nombreAzul.setText(azul == null ? "" : azul);
        this.clubRoja.setText(clubRoja == null ? "" : clubRoja);
        this.clubAzul.setText(clubAzul == null ? "" : clubAzul);
    }

    private static Label nombreDeEsquina() {
        var nombre = Ui.body("");
        nombre.setWrapText(true); // un nombre largo baja de línea y no empuja la pantalla
        nombre.getStyleClass().add("envivo-nombre");
        return nombre;
    }

    /**
     * El club bajo el nombre de una esquina (DSK-110, ADR 0009): texto secundario de una sola línea, con elipsis si es
     * largo. Se ve con su texto; si ninguna esquina tiene club, no ocupa sitio (ver el constructor).
     */
    private static Label clubDeEsquina(String id) {
        var club = Ui.support("");
        club.setId(id);
        club.getStyleClass().add("envivo-club"); // -sg7-texto-2 (DSK-121)
        club.setWrapText(false);
        // DSK-121: si el club no cabe se corta con «…»; su nombre completo sale al pasar el ratón, como el del juez.
        club.textProperty().addListener((o, a, texto) -> club.setTooltip(texto == null || texto.isEmpty() ? null
                : new Tooltip(texto)));
        club.visibleProperty().bind(club.managedProperty());
        return club;
    }

    void clear() {
        open = false;
        shown = null;
        fight = null;
        status.setText("");
        nombreRoja.setText("");
        nombreAzul.setText("");
        clubRoja.setText("");
        clubAzul.setText("");
        listaRoja.getChildren().clear();
        listaAzul.getChildren().clear();
        setButtons();
    }

    /** {@code current} es el round en curso, o 0 si ya se cerraron todos. Solo repinta la lista si cambió. */
    void refresh(int rounds, int current) {
        var f = fightId.get();
        if (f == null) {
            clear();
            return;
        }
        if (!f.equals(fight)) {
            fight = f;
            status.setText("");
        }
        this.rounds = rounds;
        this.current = current;
        boolean nowOpen = service.abierta(f);
        var now = service.listar(f);
        if (nowOpen != open || !now.equals(shown)) {
            open = nowOpen;
            shown = now;
            fillList(now);
        }
        setButtons();
    }

    private void setButtons() {
        roja.setDisable(!open);
        azul.setDisable(!open);
    }

    private void poner(Esquina esquina) {
        var f = fightId.get();
        if (f == null) {
            return;
        }
        var pregunta = "Quitar 1 punto a la esquina " + Labels.of(esquina).toLowerCase() + ". ¿En qué round?";
        var opciones = IntStream.rangeClosed(1, rounds).boxed().toList();
        ask.round(esquina, pregunta, opciones, current == 0 ? rounds : current)
                .ifPresent(round -> run(() -> service.poner(f, round, esquina)));
    }

    private void anular(Descuento d) {
        ask.motivo(d.esquina(), "Anular: " + texto(d) + ". ¿Por qué?").ifPresent(motivo -> run(() -> service.anular(d.id(), motivo)));
    }

    private void run(Runnable action) {
        try {
            action.run();
            status.setText("");
        } catch (RuntimeException ex) {
            status.setText(ex.getMessage());
        }
        try {
            refresh(rounds, current);
        } catch (RuntimeException ex) {
            status.setText(ex.getMessage());
        }
    }

    /** Tarjeta de una esquina (v7 §8.2 «En vivo»): franja de su color, «Descuentos», sus renglones y su botón. */
    private static Node tarjetaDeEsquina(Esquina esquina, Button boton, VBox lista, Label nombre, Label club) {
        boolean roja = esquina == Esquina.ROJA;
        var franja = new Region();
        franja.getStyleClass().add("envivo-franja");
        var eyebrow = Ui.support(roja ? "ESQUINA ROJA" : "ESQUINA AZUL");
        eyebrow.getStyleClass().add("envivo-eyebrow");
        var titulo = Ui.cardTitle("Descuentos");
        titulo.getStyleClass().add("envivo-seccion");
        // El nombre de la esquina (DSK-104) baja de línea si es largo; el club no va aquí (DSK-110).
        // «Los descuentos se aplican…» aparece solo mientras el botón está apagado (Ui.why).
        var porque = Ui.why("Los descuentos se aplican con la pelea en curso.", boton);
        boton.getStyleClass().add(roja ? "envivo-red" : "envivo-blue");
        boton.setMaxWidth(Double.MAX_VALUE);
        // DSK-121: el botón va al pie de la tarjeta; con más o menos renglones, Roja y Azul lo tienen a la misma altura.
        var relleno = new Region();
        VBox.setVgrow(relleno, Priority.ALWAYS);
        var card = Ui.card(franja, eyebrow, nombre, club, titulo, lista, relleno, porque, boton);
        card.getStyleClass().addAll("envivo-card", roja ? "envivo-esquina-red" : "envivo-esquina-blue");
        return card;
    }

    private void fillList(List<Descuento> descuentos) {
        listaRoja.getChildren().clear();
        listaAzul.getChildren().clear();
        for (var d : descuentos) {
            (d.esquina() == Esquina.ROJA ? listaRoja : listaAzul).getChildren().add(row(d));
        }
    }

    private Node row(Descuento d) {
        if (d.anulado()) {
            return Ui.support(texto(d) + " · anulado: " + d.motivoAnulacion());
        }
        var line = new HBox(8, Ui.body(texto(d)), Ui.grow());
        line.setAlignment(Pos.CENTER_LEFT);
        if (open) {
            var undo = Ui.secondary("Anular");
            undo.setMinWidth(Region.USE_PREF_SIZE); // nunca «An…»: si no cabe, se parte el texto del renglón
            undo.setOnAction(e -> anular(d));
            line.getChildren().add(undo);
        }
        return line;
    }

    private static String texto(Descuento d) {
        return "Round " + d.round() + " · −" + d.puntos() + " " + Labels.of(d.esquina()).toLowerCase();
    }

    /** DSK-058: elegir el round del descuento. */
    static ChoiceDialog<Integer> rondaDialog(Esquina esquina, String pregunta, List<Integer> rounds, int actual) {
        var dialog = Theme.dialog(new ChoiceDialog<>(actual, rounds));
        dialog.setTitle("Descuento");
        dialog.setHeaderText(pregunta);
        dialog.setContentText("Round");
        var aplicar = new ButtonType(aplicarTexto(esquina, actual), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(new ButtonType("No aplicar", ButtonBar.ButtonData.CANCEL_CLOSE),
                aplicar);
        if (esquina != null) {
            // Receta 28: el descuento lleva el cuadro de color de su esquina y su nombre, encima de la consecuencia.
            dialog.getDialogPane().getProperties().put(Confirmacion.MARCA,
                    Confirmacion.marca(Labels.of(esquina), esquina == Esquina.ROJA ? "corner-red" : "corner-blue"));
        }
        var boton = (Button) dialog.getDialogPane().lookupButton(aplicar);
        dialog.selectedItemProperty().addListener((o, a, round) -> {
            if (round != null) {
                boton.setText(aplicarTexto(esquina, round));
            }
        });
        Confirmacion.seguro(dialog);
        return dialog;
    }

    private static String aplicarTexto(Esquina esquina, int round) {
        return "Aplicar −1" + (esquina == null ? "" : " a " + Labels.of(esquina)) + " en el round " + round;
    }

    /** DSK-058: motivo de anular un descuento. */
    static TextInputDialog motivoDialog(String pregunta) {
        return motivoDialog(null, pregunta);
    }

    /** DSK-058 y receta 28: el motivo de anular, con el cuadro de color de la esquina si la hay. */
    static TextInputDialog motivoDialog(Esquina esquina, String pregunta) {
        var dialog = Theme.dialog(new TextInputDialog());
        dialog.setTitle("Anular descuento");
        dialog.setHeaderText(pregunta);
        dialog.setContentText("Motivo");
        dialog.getDialogPane().getButtonTypes().setAll(new ButtonType("No anular", ButtonBar.ButtonData.CANCEL_CLOSE),
                new ButtonType("Anular descuento", ButtonBar.ButtonData.OK_DONE));
        if (esquina != null) {
            dialog.getDialogPane().getProperties().put(Confirmacion.MARCA,
                    Confirmacion.marca(Labels.of(esquina), esquina == Esquina.ROJA ? "corner-red" : "corner-blue"));
        }
        Confirmacion.seguro(dialog);
        return dialog;
    }
}
