package com.sigebox.central.ui.theme;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Modal de la central (DSK-115, DESIGN §5.10): el contenido se abre encima de la pantalla actual, en la misma ventana,
 * con un velo oscuro debajo. No crea ventana nueva. {@link #mostrar()} espera la respuesta con un bucle de eventos
 * anidado, así que quien llama sigue recibiendo lo elegido o nada, como con un diálogo.
 *
 * <p>Esc o un clic en el velo cancelan. Enter acepta la acción principal, si está habilitada. El foco empieza en el
 * primer campo, Tab y Mayús+Tab dan la vuelta dentro del modal y los atajos de la pantalla de atrás no llegan mientras
 * está abierto. Mide como mucho 560 px de ancho y el 80 % del alto de la ventana; si el contenido no cabe, se desplaza
 * por dentro. Con «reducir movimiento» aparece sin animación.
 *
 * <p>{@link #seguro(String)} es el modo de las confirmaciones que no piden escribir nada (cerrar round, terminar,
 * cerrar pelea; DSK-116, decisión de cris): Enter no acepta, el foco empieza en la opción segura y esta conserva su
 * texto («Esperar», «Volver», «Seguir revisando»).
 */
public final class Modal {

    /** Ancho máximo del cuadro (DESIGN §5.10). */
    public static final double ANCHO = 560;
    /** Alto máximo del cuadro, como fracción del alto de la ventana. */
    public static final double ALTO = 0.8;
    /** Margen mínimo a cada lado del cuadro cuando la ventana es estrecha. */
    private static final double MARGEN = 24;
    /** Relleno interior del cuadro (lado izquierdo y derecho). */
    private static final double RELLENO = 24;

    /** Los modales abiertos; el de arriba es el que tiene el foco. */
    private static final Deque<Modal> ABIERTOS = new ArrayDeque<>();

    private final String titulo;
    private final Node contenido;
    private final String aceptar;
    private final BooleanProperty listo = new SimpleBooleanProperty(true);
    private final Object clave = new Object();
    /** Modo seguro: Enter no acepta y el foco empieza en la opción segura. */
    private boolean seguro;
    /** El texto de la opción que cancela. */
    private String cancelar = "Cancelar";
    private Button botonCancelar;
    /** Lo que va antes del título, o {@code null}. */
    private Node marca;

    private Scene escena;
    private Pane raiz;
    private StackPane capa;
    private VBox cuadro;
    private Button botonAceptar;
    private Node foco;
    private boolean aceptado;
    private boolean cerrado;
    private boolean bucleActivo;
    private ChangeListener<Node> trampa;
    private ChangeListener<Boolean> ventanaCerrada;
    private Window ventana;

    /**
     * @param titulo el encabezado del modal, en oraciones (no en mayúsculas)
     * @param contenido el formulario; se desplaza si no cabe
     * @param aceptar el texto del botón que acepta (la acción principal)
     */
    public Modal(String titulo, Node contenido, String aceptar) {
        this.titulo = titulo;
        this.contenido = contenido;
        this.aceptar = aceptar;
    }

    /** Solo se puede aceptar mientras {@code v} sea {@code true}; Enter y el botón quedan deshabilitados. */
    public Modal aceptable(ObservableValue<Boolean> v) {
        listo.bind(v);
        return this;
    }

    /**
     * Modo seguro para confirmaciones sin campo que escribir: Enter no acepta, el foco empieza en la opción segura y
     * esta dice {@code opcionSegura} en lugar de «Cancelar».
     */
    public Modal seguro(String opcionSegura) {
        this.seguro = true;
        this.cancelar = opcionSegura;
        return this;
    }

    /**
     * Abre el modal encima de la ventana de la app y espera a que se cierre. Devuelve {@code true} si se aceptó y
     * {@code false} si se canceló (Esc, clic en el velo o «Cancelar»).
     */
    public boolean mostrar() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("El modal se muestra en el hilo de JavaFX");
        }
        var destino = escenaPorDefecto()
                .orElseThrow(() -> new IllegalStateException("No hay ventana donde abrir el modal"));
        abrir(destino);
        try {
            if (!cerrado) {
                bucleActivo = true;
                Platform.enterNestedEventLoop(clave);
            }
        } finally {
            bucleActivo = false;
            cerrar();
        }
        return aceptado;
    }

    /**
     * La ventana de la app: la que tiene la clase {@code app-root} y el foco, o la primera visible. Solo cuentan las
     * escenas cuya raíz es un {@link Pane}, donde el velo puede colgar como hijo.
     */
    static Optional<Scene> escenaPorDefecto() {
        List<Stage> visibles = new ArrayList<>();
        for (Window w : Window.getWindows()) {
            if (w instanceof Stage s && s.isShowing() && s.getScene() != null
                    && s.getScene().getRoot() instanceof Pane) {
                visibles.add(s);
            }
        }
        var principales = visibles.stream()
                .filter(s -> s.getScene().getRoot().getStyleClass().contains("app-root")).toList();
        var candidatas = principales.isEmpty() ? visibles : principales;
        return candidatas.stream().min(Comparator.comparing((Stage s) -> !s.isFocused()))
                .map(Stage::getScene);
    }

    /** Un nodo antes del título, p. ej. el {@link #cuadroEsquina} de quien recibe un descuento (v7.md §8.4, receta 28). */
    public Modal marca(Node nodo) {
        marca = nodo;
        return this;
    }

    /** El cuadro de color de una esquina (v7.md §5.8): acompaña a un texto que ya dice cuál es. */
    public static Region cuadroEsquina(boolean roja) {
        var c = new Region();
        c.getStyleClass().addAll("cuadro-esquina", roja ? "red" : "blue");
        return c;
    }

    private void abrir(Scene destino) {
        escena = destino;
        raiz = (Pane) destino.getRoot();
        foco = destino.getFocusOwner();

        var encabezado = new Label(titulo);
        encabezado.getStyleClass().add("modal-titulo");
        encabezado.setWrapText(true);
        encabezado.setGraphic(marca);
        encabezado.setGraphicTextGap(10);

        // Un texto que se ajusta al ancho mide más alto a ese ancho que sin él: el cuerpo pide su altura a 512 px
        // (el ancho del cuadro menos el relleno), no a -1, para que el cuadro crezca con todo su contenido.
        var cuerpo = new ScrollPane(contenido) {
            @Override
            protected double computePrefHeight(double ancho) {
                double w = ancho > 0 ? ancho : ANCHO - 2 * RELLENO;
                var in = getInsets();
                return contenido.prefHeight(w - in.getLeft() - in.getRight()) + in.getTop() + in.getBottom();
            }
        };
        cuerpo.getStyleClass().add("modal-cuerpo");
        cuerpo.setFitToWidth(true);
        cuerpo.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        cuerpo.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        cuerpo.setMinHeight(0);
        VBox.setVgrow(cuerpo, Priority.ALWAYS);

        // La acción principal es la única roja de la pantalla (v7.css .accion-principal); Cancelar, de contorno v7.
        botonAceptar = new Button(aceptar);
        botonAceptar.getStyleClass().add("accion-principal");
        botonAceptar.setMinWidth(Region.USE_PREF_SIZE);
        botonAceptar.disableProperty().bind(listo.not());
        botonAceptar.setOnAction(e -> aceptar());
        botonCancelar = Ui.secondary(cancelar);
        botonCancelar.setOnAction(e -> cancelar());
        var relleno = new Region();
        HBox.setHgrow(relleno, Priority.ALWAYS);
        var botones = new HBox(12, relleno, botonCancelar, botonAceptar);
        botones.setAlignment(Pos.CENTER_RIGHT);

        cuadro = new VBox(16, encabezado, cuerpo, botones);
        cuadro.getStyleClass().add("modal");
        cuadro.setPadding(new Insets(RELLENO));
        cuadro.setPrefWidth(ANCHO);
        cuadro.maxWidthProperty().bind(Bindings.min(ANCHO, escena.widthProperty().subtract(2 * MARGEN)));
        cuadro.maxHeightProperty().bind(escena.heightProperty().multiply(ALTO));

        var velo = new Region();
        velo.getStyleClass().add("modal-velo");
        velo.setOnMousePressed(e -> {
            if (e.getTarget() == velo) {
                cancelar();
            }
            e.consume();
        });
        velo.setOnMouseClicked(MouseEvent::consume);

        // El cuadro va en una columna centrada: directamente en el StackPane lo estiraría hasta su tope de alto.
        var columna = new VBox(cuadro);
        columna.setAlignment(Pos.CENTER);
        columna.maxWidthProperty().bind(Bindings.min(ANCHO, escena.widthProperty().subtract(2 * MARGEN)));
        capa = new StackPane(velo, columna);
        capa.getStyleClass().add("modal-capa");
        // Fuera del diseño de la raíz: el velo cubre toda la ventana sin cambiar la raíz de la escena.
        capa.setManaged(false);
        ajustarAEscena();
        escena.widthProperty().addListener((o, a, b) -> ajustarAEscena());
        escena.heightProperty().addListener((o, a, b) -> ajustarAEscena());
        capa.addEventHandler(KeyEvent.KEY_PRESSED, this::teclas);

        boolean animar = !Theme.reducedMotion();
        if (animar) {
            cuadro.setOpacity(0);
        }
        raiz.getChildren().add(capa);
        capa.toFront();
        ABIERTOS.push(this);

        trampa = (o, antes, ahora) -> {
            if (ABIERTOS.peek() == this && (ahora == null || !esDeEsteModal(ahora))) {
                primerCampo().requestFocus();
            }
        };
        escena.focusOwnerProperty().addListener(trampa);

        ventana = escena.getWindow();
        if (ventana != null) {
            ventanaCerrada = (o, antes, visible) -> {
                if (!visible) {
                    cancelar();
                }
            };
            ventana.showingProperty().addListener(ventanaCerrada);
        }

        capa.applyCss();
        capa.layout();
        if (animar) {
            var fundido = new FadeTransition(Motion.ENTER, cuadro);
            fundido.setFromValue(0);
            fundido.setToValue(1);
            fundido.setInterpolator(Motion.EASE);
            fundido.play();
        }
        primerCampo().requestFocus();
    }

    private void ajustarAEscena() {
        capa.resizeRelocate(0, 0, escena.getWidth(), escena.getHeight());
        capa.requestLayout();
    }

    private void teclas(KeyEvent e) {
        if (cerrado) {
            return;
        }
        var code = e.getCode();
        if (code == KeyCode.ESCAPE) {
            cancelar();
            e.consume();
        } else if (code == KeyCode.ENTER) {
            // Un botón con el foco se pulsa solo; en los demás campos, Enter acepta (salvo en modo seguro).
            if (!seguro && !(escena.getFocusOwner() instanceof Button)) {
                aceptar();
                e.consume();
            }
        } else if (code == KeyCode.TAB) {
            ciclar(e.isShiftDown());
            e.consume();
        } else if (e.isShortcutDown() || e.isControlDown() || e.isAltDown() || e.isMetaDown()) {
            // Los atajos de la pantalla de atrás (p. ej. Ctrl+Enter) no deben llegar mientras el modal está abierto.
            e.consume();
        }
    }

    private void ciclar(boolean atras) {
        var campos = enfocables();
        if (campos.isEmpty()) {
            return;
        }
        int i = campos.indexOf(escena.getFocusOwner());
        int n = campos.size();
        int siguiente = i < 0 ? 0 : atras ? (i - 1 + n) % n : (i + 1) % n;
        campos.get(siguiente).requestFocus();
    }

    private List<Node> enfocables() {
        var out = new ArrayList<Node>();
        recorrer(cuadro, out);
        return out;
    }

    private static void recorrer(Node nodo, List<Node> out) {
        if (nodo.isVisible() && !nodo.isDisabled() && nodo.isFocusTraversable() && !(nodo instanceof ScrollPane)) {
            out.add(nodo);
        }
        if (nodo instanceof Parent p) {
            for (var hijo : p.getChildrenUnmodifiable()) {
                recorrer(hijo, out);
            }
        }
    }

    /** El primer campo del formulario; si no hay, el botón que acepta. */
    private Node primerCampo() {
        if (seguro) {
            return botonCancelar;
        }
        for (var n : enfocables()) {
            if (!(n instanceof Button)) {
                return n;
            }
        }
        return botonAceptar;
    }

    private boolean esDeEsteModal(Node nodo) {
        for (Node n = nodo; n != null; n = n.getParent()) {
            if (n == cuadro) {
                return true;
            }
        }
        return false;
    }

    private void aceptar() {
        if (cerrado || !listo.get()) {
            return;
        }
        aceptado = true;
        cerrar();
    }

    private void cancelar() {
        if (cerrado) {
            return;
        }
        aceptado = false;
        cerrar();
    }

    private void cerrar() {
        if (cerrado) {
            return;
        }
        cerrado = true;
        if (trampa != null) {
            escena.focusOwnerProperty().removeListener(trampa);
        }
        if (ventana != null && ventanaCerrada != null) {
            ventana.showingProperty().removeListener(ventanaCerrada);
        }
        if (capa != null && raiz != null) {
            raiz.getChildren().remove(capa);
        }
        ABIERTOS.remove(this);
        if (foco != null && foco.getScene() == escena) {
            foco.requestFocus();
        }
        if (bucleActivo) {
            Platform.exitNestedEventLoop(clave, null);
        }
    }
}
