package com.sigebox.central.ui.inicio;

import com.sigebox.central.db.DbException;
import com.sigebox.central.db.Respaldo;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.Ui;
import java.io.File;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/**
 * «Guardar respaldo» de Inicio (DSK-133, spec 014 §D). Primero dice qué contiene el archivo, luego deja elegir el
 * destino y escribe la copia en segundo plano: el botón queda deshabilitado mientras corre. El resultado va en
 * {@link #estado()}: éxito con ✓ en verde, fallo con ⚠ en ámbar, para que no dependa solo del color.
 */
public final class RespaldoAccion {

    static final String TITULO = "Guardar respaldo";

    /** Lo que dice el diálogo antes de elegir destino: qué incluye, que no va cifrado y dónde no guardarlo. */
    static final String AVISO = "El respaldo incluye todos los eventos: los datos de los peleadores (nombre, club, "
            + "categoría, peso y resultados, también de menores) y de los jueces (nombre, tarjetas y firmas). "
            + "No va cifrado: guárdalo en un USB o en una carpeta local, nunca en una que se sincronice "
            + "(OneDrive, Drive).";

    static final String TITULO_RESTAURAR = "Restaurar respaldo";

    static final String PELEA_ABIERTA = "Hay una pelea sin cerrar. Termínala antes de restaurar.";

    /** La copia que está corriendo, si hay una; al cerrar la central se espera a esta. */
    private static final AtomicReference<CompletableFuture<Void>> EN_CURSO = new AtomicReference<>();

    /** Diálogos de la acción; la app usa {@link #DIALOGOS} y las pruebas pasan respuestas fijas. */
    public interface Dialogos {

        /** {@code true} si la mesa confirma; {@code texto} es lo que dice antes de guardar. */
        boolean confirmar(String titulo, String texto, String accion);

        /** Dónde guardar, con el nombre sugerido; vacío si se cancela. */
        Optional<Path> destino(Window owner, String nombre);

        /** Como {@link #confirmar}, para reemplazar toda la base: Enter no acepta y el foco empieza en «Cancelar». */
        default boolean confirmarReemplazo(String titulo, String texto, String accion) {
            return confirmar(titulo, texto, accion);
        }

        /** Qué respaldo restaurar (DSK-134); vacío si se cancela. */
        default Optional<Path> respaldo(Window owner) {
            return Optional.empty();
        }
    }

    /** Los diálogos de la app: el modal de la central y el de archivo del sistema. */
    public static final Dialogos DIALOGOS = new Dialogos() {
        @Override
        public boolean confirmar(String titulo, String texto, String accion) {
            return new Modal(titulo, Ui.body(texto), accion).mostrar();
        }

        @Override
        public Optional<Path> destino(Window owner, String nombre) {
            var chooser = new FileChooser();
            chooser.setTitle(TITULO);
            chooser.setInitialFileName(nombre);
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Base de datos", "*.db"));
            return Optional.ofNullable(chooser.showSaveDialog(owner)).map(File::toPath);
        }

        @Override
        public boolean confirmarReemplazo(String titulo, String texto, String accion) {
            return new Modal(titulo, Ui.body(texto), accion).seguro("Cancelar").mostrar();
        }

        @Override
        public Optional<Path> respaldo(Window owner) {
            var chooser = new FileChooser();
            chooser.setTitle(TITULO_RESTAURAR);
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Base de datos", "*.db"));
            return Optional.ofNullable(chooser.showOpenDialog(owner)).map(File::toPath);
        }
    };

    /** Un solo hilo de fondo para las copias: no bloquea JavaFX ni a los jueces. */
    private static final Executor FONDO = Executors.newSingleThreadExecutor(r -> {
        var hilo = new Thread(r, "respaldo");
        hilo.setDaemon(true);
        return hilo;
    });

    private final Path origen;
    private final Dialogos dialogos;
    private final Executor trabajo;
    private final Supplier<LocalDateTime> ahora;
    /** Compartido por todas las construcciones de Inicio: una copia en curso deshabilita el botón en cada una. */
    private final BooleanProperty ocupado = new SimpleBooleanProperty(false);
    private Label estado;
    private BooleanSupplier peleaSinCerrar = () -> false;
    private Consumer<Path> restaurar;

    /** @param origen la base en uso ({@code Database.file()}); nunca se abre para escribir aquí. */
    public RespaldoAccion(Path origen, Dialogos dialogos) {
        this(origen, dialogos, FONDO, LocalDateTime::now);
    }

    RespaldoAccion(Path origen, Dialogos dialogos, Executor trabajo, Supplier<LocalDateTime> ahora) {
        this.origen = origen;
        this.dialogos = dialogos;
        this.trabajo = trabajo;
        this.ahora = ahora;
    }

    /** El botón «Guardar respaldo» (secundario, v7 §5.15). Cada construcción de Inicio pide uno nuevo. */
    public Button boton() {
        var boton = Ui.secondary("Guardar respaldo");
        boton.setId("inicio-respaldo");
        boton.setGraphic(Icons.icon("arrow-down", 16));
        boton.setAccessibleText("Guardar respaldo de la base");
        boton.disableProperty().bind(ocupado);
        boton.setOnAction(e -> iniciar(boton));
        return boton;
    }

    /**
     * Activa «Restaurar respaldo» (DSK-134). {@code restaurar} recibe el archivo ya revisado y confirmado; la app cierra
     * la base, la reemplaza y vuelve a armar la ventana.
     */
    public RespaldoAccion conRestaurar(BooleanSupplier peleaSinCerrar, Consumer<Path> restaurar) {
        this.peleaSinCerrar = peleaSinCerrar;
        this.restaurar = restaurar;
        return this;
    }

    /**
     * «Restaurar respaldo» como enlace de la barra de Inicio, igual que «Términos»; vacío si la app no lo activó. Se
     * apaga mientras corre una copia, y al revés.
     */
    public Optional<Button> enlaceRestaurar() {
        if (restaurar == null) {
            return Optional.empty();
        }
        var boton = new Button(TITULO_RESTAURAR);
        boton.setId("inicio-restaurar");
        boton.getStyleClass().setAll("button", "inicio-terminos");
        boton.setMinWidth(Region.USE_PREF_SIZE);
        boton.setAccessibleText("Restaurar la base desde un respaldo");
        boton.disableProperty().bind(ocupado);
        boton.setOnAction(e -> elegir(boton));
        return Optional.of(boton);
    }

    /** Lo que pasó al restaurar, a la vista en Inicio cuando la ventana vuelve a armarse. */
    public void avisar(boolean exito, String texto) {
        mostrar(exito ? "respaldo-exito" : "respaldo-fallo", texto, Icons.icon(exito ? "check" : "circle-alert", 16));
    }

    /**
     * Lo que dice la confirmación: qué trae el archivo, que reemplaza todo y que antes se guarda lo actual; y si aplica,
     * lo que puede faltarle y que sus jueces ya entran aprobados.
     */
    static String confirmacion(String nombre, Respaldo.Contenido c) {
        var texto = new StringBuilder("«" + nombre + "» trae " + (c.eventos() == 1 ? "1 evento" : c.eventos() + " eventos")
                + ". Reemplaza todo lo que hay ahora en esta central: eventos, peleadores, peleas y resultados.\n\n"
                + "Antes se guarda una copia de la base actual, y al terminar se dice dónde quedó. "
                + "Los teléfonos de los jueces se desconectan un momento.");
        if (c.peleaSinCerrar()) {
            texto.append("\n\nSe guardó con una pelea sin cerrar: lo que los jueces enviaron después de la copia no está.");
        }
        if (c.jueces() > 0) {
            texto.append("\n\nTrae teléfonos de jueces ya aprobados, que entran sin pedir permiso. "
                    + "Compara la huella de cada uno en Jueces.");
        }
        if (c.aMano()) {
            texto.append("\n\nNo parece hecho con «Guardar respaldo». Si se copió con la central abierta, puede faltarle "
                    + "lo último.");
        }
        return texto.toString();
    }

    private void elegir(Button boton) {
        if (ocupado.get()) {
            return;
        }
        if (peleaSinCerrar.getAsBoolean()) {
            avisar(false, PELEA_ABIERTA);
            return;
        }
        var owner = boton.getScene() == null ? null : boton.getScene().getWindow();
        var elegido = dialogos.respaldo(owner);
        if (elegido.isEmpty()) {
            return;
        }
        var archivo = elegido.get();
        ocupado.set(true);
        mostrar("respaldo-curso", "Revisando el respaldo…", Icons.icon("clock", 16));
        CompletableFuture.supplyAsync(() -> Respaldo.revisar(origen, archivo), trabajo)
                .whenComplete((contenido, error) -> Platform.runLater(() -> confirmar(archivo, contenido, error)));
    }

    private void confirmar(Path archivo, Respaldo.Contenido contenido, Throwable error) {
        if (error != null) {
            ocupado.set(false);
            avisar(false, "No se restauró. " + motivo(error, "Revisa el archivo y vuelve a intentarlo."));
            return;
        }
        if (empezoUnaPelea()) { // pudo empezar mientras se revisaba el archivo
            return;
        }
        var texto = confirmacion(archivo.getFileName().toString(), contenido);
        if (!dialogos.confirmarReemplazo(TITULO_RESTAURAR, texto, "Reemplazar todo")) {
            ocupado.set(false);
            estado().setText("");
            return;
        }
        if (empezoUnaPelea()) { // y mientras se leía la pregunta: no se desconecta a los jueces en balde
            return;
        }
        restaurar.accept(archivo); // sigue ocupado: la ventana se vuelve a armar con otra acción
    }

    private boolean empezoUnaPelea() {
        if (!peleaSinCerrar.getAsBoolean()) {
            return false;
        }
        ocupado.set(false);
        avisar(false, PELEA_ABIERTA);
        return true;
    }

    private static String motivo(Throwable error, String siNoSeSabe) {
        var causa = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        return causa instanceof DbException ? causa.getMessage() : siNoSeSabe;
    }

    /** Dónde sale el resultado; el mismo nodo en cada construcción de Inicio. */
    public Label estado() {
        if (estado == null) {
            estado = new Label();
            estado.getStyleClass().add("respaldo-estado");
            estado.setWrapText(true);
            estado.setMaxWidth(Double.MAX_VALUE);
        }
        return estado;
    }

    private void iniciar(Button boton) {
        if (ocupado.get()) {
            return;
        }
        var owner = boton.getScene() == null ? null : boton.getScene().getWindow();
        if (!dialogos.confirmar(TITULO, AVISO, "Elegir destino")) {
            return;
        }
        var nombre = Respaldo.nombreSugerido(ahora.get());
        var destino = dialogos.destino(owner, nombre);
        if (destino.isEmpty()) {
            return;
        }
        var ruta = destino.get();
        ocupado.set(true);
        mostrar("respaldo-curso", "Guardando respaldo…", Icons.icon("clock", 16));
        var copia = CompletableFuture.runAsync(() -> Respaldo.guardar(origen, ruta), trabajo);
        EN_CURSO.set(copia);
        copia.whenComplete((ok, error) -> Platform.runLater(() -> terminar(ruta.getFileName().toString(), error)));
    }

    /**
     * Al cerrar la central: espera a una copia en curso, como mucho {@code limite}. Sin copia, vuelve al momento. Pasado
     * el límite no bloquea más el cierre; el temporal que quede se puede borrar a mano (runbook §7).
     */
    public static void esperarCopiaEnCurso(Duration limite) {
        var copia = EN_CURSO.get();
        if (copia == null || copia.isDone()) {
            return;
        }
        try {
            copia.get(limite.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            // Se corta el cierre a tiempo: la copia queda como temporal, que el runbook dice cómo borrar.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            // El fallo ya lo dice Inicio si la pantalla sigue viva; al cerrar no hay a quién avisar.
        }
    }

    private void terminar(String nombre, Throwable error) {
        ocupado.set(false);
        if (error == null) {
            mostrar("respaldo-exito", "Respaldo guardado: " + nombre, Icons.icon("check", 16));
            return;
        }
        avisar(false, "No se guardó el respaldo. " + motivo(error, "Revisa la carpeta y vuelve a intentarlo."));
    }

    private void mostrar(String clase, String texto, Node icono) {
        var etiqueta = estado();
        etiqueta.getStyleClass().setAll("respaldo-estado", clase);
        etiqueta.setText(texto);
        etiqueta.setGraphic(icono);
    }
}
