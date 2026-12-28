package com.sigebox.central.ui.funcion;

import com.sigebox.central.service.PeleasDelEvento.PeleaDelEvento;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.central.ui.torneo.TorneoQuery;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Escoger otra pelea del evento (DSK-131, spec 014 §C, spec 012 §B y §D): un diálogo con los combates por pelear
 * (con buscador por nombre o división) y, al confirmar, la misma pelea que se pone en vivo con
 * {@link FuncionFlow#start(PeleaDelEvento)}. Si cambia de división, antes avisa que los jueces se vuelven a unir;
 * cancelar no cambia nada.
 *
 * <p>Las lecturas van al ejecutor de lecturas y el diálogo se abre y se confirma en el hilo de JavaFX ({@code enFx}).
 * Un segundo {@link #abrir} mientras hay uno en curso no hace nada, así que un doble clic no crea dos peleas.
 */
public final class ElegirPelea {

    /** Lo que muestra el diálogo; las pruebas pasan respuestas fijas, la app usa {@link #DIALOGS}. */
    public interface Dialogos {
        /** La pelea escogida de {@code peleas}; vacío si se cancela. */
        Optional<PeleaDelEvento> elegir(List<PeleaDelEvento> peleas);

        /** {@code true} si se acepta que los jueces se vuelvan a unir al pasar de {@code anterior} a {@code nueva}. */
        boolean confirmarCambioDeDivision(String anterior, String nueva);

        /**
         * {@code true} si se acepta dejar la pelea en vivo por {@code nueva} (DSK-132). {@code divisionQueSeDeja} viene
         * solo si cambia de división: sus jueces se vuelven a unir.
         */
        default boolean confirmarCambioDePelea(PeleaDelEvento nueva, Optional<String> divisionQueSeDeja) {
            return false;
        }
    }

    /**
     * «Cambiar pelea» en Jueces y En vivo (DSK-132): si la pelea activa se puede cambiar, y qué corre el botón (recibe la
     * pelea que se ve en pantalla y dónde escribir un error).
     */
    public record Cambio(Predicate<String> sePuede, BiConsumer<String, Consumer<String>> pedir) {

        /** El botón de contorno para la pelea {@code peleaId}. */
        public Button boton(String peleaId, Consumer<String> aviso) {
            var b = Ui.secondary("Cambiar pelea");
            b.setId("cambiar-pelea");
            b.setMinWidth(Region.USE_PREF_SIZE);
            b.setOnAction(e -> pedir.accept(peleaId, aviso));
            return b;
        }
    }

    private final FuncionFlow flow;
    private final Executor lecturas;
    private final Executor enFx;
    private final Dialogos dialogos;
    private final AtomicBoolean enCurso = new AtomicBoolean();

    /**
     * @param lecturas donde se leen las peleas y el cambio de división (en la app, {@code LiveRefresh.BACKGROUND})
     * @param enFx donde se muestra el diálogo y se pone la pelea en vivo (en la app, {@code Platform::runLater})
     */
    public ElegirPelea(FuncionFlow flow, Executor lecturas, Executor enFx, Dialogos dialogos) {
        this.flow = flow;
        this.lecturas = lecturas;
        this.enFx = enFx;
        this.dialogos = dialogos;
    }

    /**
     * Abre el diálogo con los combates por pelear y, si se escoge uno, lo pone en vivo y llama a {@code alIniciar}
     * (lleva a Jueces). Los errores van a {@code aviso}. No hace nada si ya hay un diálogo abierto.
     */
    public void abrir(Consumer<String> aviso, Runnable alIniciar) {
        abrir(null, aviso, alIniciar);
    }

    /**
     * Igual que {@link #abrir}, para dejar la pelea en vivo {@code actual} por la escogida antes de su primer round
     * (DSK-132). Siempre pide confirmación y dice qué pasa con los jueces; cancelar no cambia nada.
     */
    public void cambiar(String actual, Consumer<String> aviso, Runnable alIniciar) {
        abrir(actual, aviso, alIniciar);
    }

    /** {@code actual} es la pelea que se deja, o {@code null} si no hay ninguna en vivo. */
    private void abrir(String actual, Consumer<String> aviso, Runnable alIniciar) {
        if (!enCurso.compareAndSet(false, true)) {
            return;
        }
        lecturas.execute(() -> {
            List<PeleaDelEvento> lista;
            try {
                lista = flow.porPelear();
            } catch (RuntimeException ex) {
                enFx.execute(() -> fallo(ex, aviso));
                return;
            }
            enFx.execute(() -> elegir(actual, lista, aviso, alIniciar));
        });
    }

    private void elegir(String actual, List<PeleaDelEvento> lista, Consumer<String> aviso, Runnable alIniciar) {
        Optional<PeleaDelEvento> escogida;
        try {
            escogida = dialogos.elegir(lista);
        } catch (RuntimeException ex) {
            fallo(ex, aviso);
            return;
        }
        if (escogida.isEmpty()) {
            enCurso.set(false);
            return;
        }
        var pelea = escogida.get();
        lecturas.execute(() -> {
            Optional<TorneoService.Division> anterior;
            try {
                anterior = flow.divisionQueSeDeja(pelea);
            } catch (RuntimeException ex) {
                enFx.execute(() -> fallo(ex, aviso));
                return;
            }
            enFx.execute(() -> iniciar(actual, pelea, anterior, aviso, alIniciar));
        });
    }

    private void iniciar(String actual, PeleaDelEvento pelea, Optional<TorneoService.Division> anterior,
            Consumer<String> aviso, Runnable alIniciar) {
        try {
            if (actual != null) {
                if (dialogos.confirmarCambioDePelea(pelea, anterior.map(TorneoQuery::titulo))) {
                    flow.cambiar(actual, pelea);
                    alIniciar.run();
                }
                return;
            }
            if (anterior.isPresent() && !dialogos.confirmarCambioDeDivision(TorneoQuery.titulo(anterior.get()),
                    TorneoQuery.titulo(pelea.division()))) {
                return; // cancelar el aviso no cambia nada
            }
            flow.start(pelea);
            alIniciar.run();
        } catch (RuntimeException ex) {
            aviso.accept(mensaje(ex));
        } finally {
            enCurso.set(false);
        }
    }

    private void fallo(RuntimeException ex, Consumer<String> aviso) {
        enCurso.set(false);
        aviso.accept(mensaje(ex));
    }

    private static String mensaje(RuntimeException ex) {
        return ex.getMessage() == null || ex.getMessage().isBlank() ? "No se pudo escoger la pelea" : ex.getMessage();
    }

    /**
     * Las peleas cuyo nombre de esquina o división contienen el texto, sin acentos ni mayúsculas. Un texto vacío trae
     * todas.
     */
    public static List<PeleaDelEvento> filtrar(List<PeleaDelEvento> peleas, String texto) {
        var buscado = normal(texto);
        if (buscado.isEmpty()) {
            return List.copyOf(peleas);
        }
        return peleas.stream().filter(p -> normal(textoDe(p)).contains(buscado)).toList();
    }

    /** Lo que el buscador compara: la división y los dos nombres. */
    private static String textoDe(PeleaDelEvento p) {
        return TorneoQuery.titulo(p.division()) + " " + p.roja().nombre() + " " + p.azul().nombre();
    }

    /** Minúsculas, sin acentos y con un solo espacio entre palabras. */
    static String normal(String texto) {
        var sinAcentos = Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return sinAcentos.toLowerCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }

    /** El contenido del diálogo de elegir: buscador, lista y estado, sin el marco del modal. */
    record Vista(VBox nodo, TextField buscar, ListView<PeleaDelEvento> lista, Label estado) {}

    /** Arma el contenido con {@code lista}; el buscador filtra sin acentos ni mayúsculas. */
    static Vista vista(List<PeleaDelEvento> lista) {
        var buscar = new TextField();
        buscar.setPromptText("Ej. Ana o Femenil");
        buscar.setAccessibleText("Buscar pelea por nombre o división");
        buscar.getStyleClass().add("elegir-pelea-buscar");
        var vista = new ListView<PeleaDelEvento>();
        vista.setId("elegir-pelea-lista");
        vista.getStyleClass().add("elegir-pelea-lista");
        vista.setCellFactory(l -> new Fila(vista));
        vista.setPrefHeight(320);
        // Desde el buscador, la flecha abajo lleva el foco a la lista; Enter y Esc los atiende el diálogo.
        buscar.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN && !vista.getItems().isEmpty()) {
                vista.requestFocus();
                e.consume();
            }
        });
        // El mensaje de lista vacía o sin resultados va dentro de la lista, como su placeholder.
        var estado = Ui.support(lista.isEmpty() ? "No hay combates por pelear en las divisiones sorteadas." : "");
        estado.getStyleClass().add("elegir-vacio");
        vista.setPlaceholder(estado);
        vista.getItems().setAll(lista);
        if (!lista.isEmpty()) {
            vista.getSelectionModel().selectFirst();
        }
        buscar.textProperty().addListener((obs, viejo, nuevo) -> {
            var filtradas = filtrar(lista, nuevo);
            vista.getItems().setAll(filtradas);
            if (!filtradas.isEmpty()) {
                vista.getSelectionModel().selectFirst();
            }
            estado.setText(filtradas.isEmpty() && !lista.isEmpty()
                    ? "Sin resultados para «" + nuevo.strip() + "»." : "");
        });
        return new Vista(new VBox(12, buscar, vista), buscar, vista, estado);
    }

    /**
     * Enter sobre la lista acepta el diálogo. La lista consume Enter antes que el modal, así que el filtro pulsa el
     * botón de aceptar del modal (que respeta si está habilitado). Sin modal en la escena, no hace nada.
     */
    static void enterAcepta(ListView<?> lista, String aceptar) {
        lista.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != KeyCode.ENTER || lista.getScene() == null) {
                return;
            }
            lista.getScene().getRoot().lookupAll(".button").stream()
                    .filter(n -> n instanceof Button b && aceptar.equals(b.getText()))
                    .findFirst()
                    .ifPresent(n -> {
                        ((Button) n).fire();
                        e.consume();
                    });
        });
    }

    /** El aviso de cambio de división: qué pasa con los jueces, antes de confirmar. */
    static VBox avisoDeDivision(String anterior, String nueva) {
        return new VBox(12,
                Ui.body("Pasas de «" + anterior + "» a «" + nueva + "»."),
                Ui.support("Los jueces de «" + anterior + "» vuelven a Unirse: cada teléfono recibe «Terminó tu "
                        + "división» y la mesa aprueba a los jueces de «" + nueva + "» en la pelea nueva."));
    }

    /** Lo que se confirma al cambiar la pelea en vivo: cuál entra, qué pasa con la que se deja y con los jueces. */
    static VBox avisoDeCambio(PeleaDelEvento nueva, Optional<String> divisionQueSeDeja) {
        return new VBox(12,
                Ui.body("Pasas a la pelea " + nueva.numero() + ": " + nueva.roja().nombre() + " vs "
                        + nueva.azul().nombre() + " · " + TorneoQuery.titulo(nueva.division()) + "."),
                Ui.support("La pelea que dejas vuelve a estar por pelear."),
                Ui.support(divisionQueSeDeja
                        .map(d -> "Los jueces de «" + d + "» vuelven a Unirse con los códigos de la pelea nueva.")
                        .orElse("Los jueces aprobados pasan solos a la pelea nueva. Quien espera aprobación se une otra vez "
                                + "con el código nuevo.")));
    }

    /** Los diálogos de la app (JavaFX): el buscador con la lista y el aviso de cambio de división. */
    public static final Dialogos DIALOGS = new Dialogos() {
        @Override
        public Optional<PeleaDelEvento> elegir(List<PeleaDelEvento> lista) {
            var v = vista(lista);
            enterAcepta(v.lista(), "Pelear en vivo");
            var modal = new Modal("Escoger otra pelea", v.nodo(), "Pelear en vivo")
                    .aceptable(v.lista().getSelectionModel().selectedItemProperty().isNotNull());
            var aceptado = modal.mostrar();
            return aceptado ? Optional.ofNullable(v.lista().getSelectionModel().getSelectedItem()) : Optional.empty();
        }

        @Override
        public boolean confirmarCambioDeDivision(String anterior, String nueva) {
            return new Modal("Cambiar de división", avisoDeDivision(anterior, nueva), "Cambiar de división")
                    .seguro("Cancelar").mostrar();
        }

        @Override
        public boolean confirmarCambioDePelea(PeleaDelEvento nueva, Optional<String> divisionQueSeDeja) {
            return new Modal("Cambiar pelea", avisoDeCambio(nueva, divisionQueSeDeja), "Cambiar pelea")
                    .seguro("Cancelar").mostrar();
        }
    };

    /** Una pelea de la lista: número, división y las dos esquinas con su club (el texto dice cuál es cada una). */
    private static final class Fila extends ListCell<PeleaDelEvento> {
        /** La lista de la que es fila: su ancho, no el de la celda, marca lo que cabe. */
        private final ListView<PeleaDelEvento> lista;

        Fila(ListView<PeleaDelEvento> lista) {
            this.lista = lista;
        }

        /**
         * Lo que cabe en la fila quitándole {@code resta} px (márgenes, punto, relleno). Un texto con ajuste de línea
         * pide su ancho sin cortar y empujaría la lista a un desplazamiento horizontal, así que cada texto se limita a
         * este ancho. Nunca negativo: una celda recién creada mide 0, y con un ancho negativo la altura de la fila sale
         * mal y la lista deja de llenarse (DSK-131, crítica: «hueco» bajo la segunda pelea).
         */
        private DoubleBinding anchoMenos(double resta) {
            return Bindings.createDoubleBinding(() -> Math.max(0, lista.getWidth() - resta), lista.widthProperty());
        }

        @Override
        protected void updateItem(PeleaDelEvento p, boolean vacia) {
            super.updateItem(p, vacia);
            if (vacia || p == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            var numero = Ui.cardTitle("Pelea " + p.numero());
            numero.getStyleClass().add("elegir-numero");
            var division = Ui.support(TorneoQuery.titulo(p.division()));
            division.maxWidthProperty().bind(anchoMenos(164));
            var cabecera = new HBox(12, numero, division);
            cabecera.setAlignment(Pos.CENTER_LEFT);
            setGraphic(new VBox(4, cabecera, esquina(p.roja().nombre(), p.roja().club(), true),
                    esquina(p.azul().nombre(), p.azul().club(), false)));
            setText(null);
            setAccessibleText("Pelea " + p.numero() + ", " + TorneoQuery.titulo(p.division()) + ", esquina roja "
                    + p.roja().nombre() + ", esquina azul " + p.azul().nombre());
        }

        private HBox esquina(String nombre, String club, boolean roja) {
            var texto = (roja ? "Roja: " : "Azul: ") + nombre + (club == null || club.isBlank() ? "" : " · " + club);
            var etiqueta = Ui.body(texto);
            etiqueta.maxWidthProperty().bind(anchoMenos(68));
            var fila = new HBox(8, Ui.cornerDot(roja), etiqueta);
            fila.setAlignment(Pos.CENTER_LEFT);
            return fila;
        }
    }
}
