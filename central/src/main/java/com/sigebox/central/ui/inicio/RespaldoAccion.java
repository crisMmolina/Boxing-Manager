package com.sigebox.central.ui.inicio;

import com.sigebox.central.db.Database;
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
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.control.Label;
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

    /** La copia que está corriendo, si hay una; al cerrar la central se espera a esta. */
    private static final AtomicReference<CompletableFuture<?>> EN_CURSO = new AtomicReference<>();

    /** Diálogos de la acción; la app usa {@link #DIALOGOS} y las pruebas pasan respuestas fijas. */
    public interface Dialogos {

        /** {@code true} si la mesa confirma; {@code texto} es lo que dice antes de guardar. */
        boolean confirmar(String titulo, String texto, String accion);

        /** Dónde guardar, con el nombre sugerido; vacío si se cancela. */
        Optional<Path> destino(Window owner, String nombre);

        /** Qué respaldo restaurar; vacío si se cancela. Sin implementar, no hay restauración. */
        default Optional<Path> origen(Window owner) {
            return Optional.empty();
        }

        /** Como {@link #confirmar}, con la opción segura en {@code cancelar} y el foco en ella. */
        default boolean confirmarPeligroso(String titulo, String texto, String accion, String cancelar) {
            return confirmar(titulo, texto, accion);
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
        public Optional<Path> origen(Window owner) {
            var chooser = new FileChooser();
            chooser.setTitle(TITULO_RESTAURAR);
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Respaldo de SIGEBOX", "*.db"));
            return Optional.ofNullable(chooser.showOpenDialog(owner)).map(File::toPath);
        }

        @Override
        public boolean confirmarPeligroso(String titulo, String texto, String accion, String cancelar) {
            return new Modal(titulo, Ui.body(texto), accion).seguro(cancelar).mostrar();
        }
    };

    static final String TITULO_RESTAURAR = "Restaurar respaldo";

    /** Título del diálogo de confirmación (recibo 28). */
    static final String TITULO_DIALOGO = "¿Restaurar este respaldo?";

    /** La acción roja del diálogo de confirmación (recibo 28). */
    static final String ACCION_DIALOGO = "Restaurar respaldo";

    /**
     * Lo que dice el diálogo antes de restaurar, en párrafos cortos: qué reemplaza, lo que la mesa debe saber de este
     * respaldo ({@link Respaldo.Restauracion#avisos()}, si hay), qué se guarda antes y qué datos personales trae.
     */
    public static String avisoRestaurar(Respaldo.Restauracion respaldo) {
        var avisos = respaldo.avisos().stream().map(a -> a + "\n\n").collect(Collectors.joining());
        return "Reemplaza todo lo que hay ahora en la central (eventos, peleas y resultados) por este respaldo, "
                + "que trae " + Respaldo.cuantosEventos(respaldo.eventos()) + ".\n\n"
                + avisos
                + "Antes se guarda una copia de la base actual junto a la base, con la fecha y la hora.\n\n"
                + "El respaldo tiene datos personales de los peleadores (nombre, club, categoría, peso y resultados, "
                + "también de menores) y de los jueces.";
    }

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

    /** Verdadero mientras Inicio ve una pelea sin cerrar: «Restaurar respaldo» se apaga, igual que «Nuevo evento». */
    private final BooleanProperty peleaSinCerrar = new SimpleBooleanProperty(false);

    /**
     * Lo fija Inicio con el mismo dato que apaga «Nuevo evento». Solo es el apagado de la pantalla: el servicio sigue
     * rechazando la restauración si hay una pelea abierta.
     */
    public void peleaSinCerrar(boolean hay) {
        peleaSinCerrar.set(hay);
    }

    /** Verdadero mientras se revisa, confirma o restaura un respaldo: Inicio apaga con él «Nuevo evento». */
    public BooleanProperty ocupadoProperty() {
        return ocupado;
    }
    private Label estado;
    /** Base viva, candado de la sección crítica y aviso al terminar; los pone {@link #restaurando}. */
    private Database db;
    private Respaldo.Candado candado;
    private Runnable alRestaurar = () -> { };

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
        boton.setMinWidth(Region.USE_PREF_SIZE);
        boton.disableProperty().bind(ocupado);
        boton.setOnAction(e -> iniciar(boton));
        return boton;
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

    /**
     * Activa «Restaurar respaldo» contra la base viva. {@code candado} corre la restauración con los candados de servicios
     * y hub; {@code alRestaurar} lleva la app a la base restaurada (en el hilo de JavaFX); también corre si la vuelta atrás no
     * se pudo comprobar, porque entonces no se sabe qué base quedó.
     */
    public RespaldoAccion restaurando(Database db, Respaldo.Candado candado, Runnable alRestaurar) {
        this.db = db;
        this.candado = candado;
        this.alRestaurar = alRestaurar;
        return this;
    }

    /** El botón «Restaurar respaldo», junto a «Guardar respaldo». Sin {@link #restaurando} no hace nada. */
    public Button restaurarBoton() {
        var boton = Ui.secondary("Restaurar respaldo");
        boton.setId("inicio-restaurar");
        boton.setGraphic(Icons.icon("arrow-up", 16));
        boton.setAccessibleText("Restaurar un respaldo: reemplaza toda la base");
        boton.setMinWidth(Region.USE_PREF_SIZE);
        boton.disableProperty().bind(ocupado.or(peleaSinCerrar));
        boton.setOnAction(e -> iniciarRestauracion(boton));
        return boton;
    }

    /** Elige el respaldo, lo revisa en segundo plano y pide confirmación con la opción segura enfocada. */
    private void iniciarRestauracion(Button boton) {
        if (ocupado.get() || db == null) {
            return;
        }
        var owner = boton.getScene() == null ? null : boton.getScene().getWindow();
        var elegido = dialogos.origen(owner);
        if (elegido.isEmpty()) {
            return;
        }
        var archivo = elegido.get();
        ocupado.set(true);
        mostrar("respaldo-curso", "Revisando el respaldo…", Icons.icon("clock", 16));
        CompletableFuture.supplyAsync(() -> Respaldo.preparar(archivo, origen), trabajo)
                .whenComplete((copia, error) -> Platform.runLater(() -> revisado(copia, error)));
    }

    private void revisado(Respaldo.Restauracion copia, Throwable error) {
        if (error != null) {
            ocupado.set(false);
            mostrarFallo("No se restauró nada. ", error);
            return;
        }
        boolean confirmada = dialogos.confirmarPeligroso(TITULO_DIALOGO, avisoRestaurar(copia),
                ACCION_DIALOGO, "Cancelar");
        if (!confirmada) {
            copia.close();
            ocupado.set(false);
            mostrar("respaldo-curso", "No se restauró nada.", Icons.icon("circle-alert", 16));
            return;
        }
        mostrar("respaldo-curso", "Restaurando el respaldo…", Icons.icon("clock", 16));
        var hecho = CompletableFuture.supplyAsync(() -> {
            try (var r = copia) {
                return Respaldo.restaurar(r, db, candado);
            }
        }, trabajo);
        EN_CURSO.set(hecho);
        hecho.whenComplete((resultado, fallo) -> Platform.runLater(() -> restaurado(resultado, fallo)));
    }

    private void restaurado(Respaldo.Resultado resultado, Throwable error) {
        ocupado.set(false);
        if (error != null) {
            var causa = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            if (Respaldo.esVueltaSinComprobar(causa)) {
                // No se sabe qué base quedó: la app olvida lo de la anterior, igual que al restaurar (DSK-151).
                try {
                    alRestaurar.run();
                } catch (RuntimeException e) {
                    causa.addSuppressed(e);
                }
            }
            mostrarFallo("", error);
            return;
        }
        var texto = "Base restaurada: " + Respaldo.cuantosEventos(resultado.eventos()) + ". La base anterior quedó en "
                + "«" + resultado.copiaPrevia().getFileName() + "», junto a la base.";
        try {
            alRestaurar.run();
        } catch (RuntimeException e) {
            // La base ya cambió: la mesa tiene que saberlo aunque la pantalla no se haya redibujado.
            mostrar("respaldo-fallo", texto + " La pantalla no se actualizó: cierra y abre la central antes de seguir.",
                    Icons.icon("circle-alert", 16));
            return;
        }
        mostrar("respaldo-exito", texto, Icons.icon("check", 16));
    }

    /**
     * Los mensajes de {@link DbException} dicen por sí mismos qué quedó («No se restauró nada», o dónde está la base
     * anterior); por eso no se añade ningún prefijo fijo a una restauración que ya falló.
     */
    private void mostrarFallo(String inicio, Throwable error) {
        var causa = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        var motivo = causa instanceof DbException ? causa.getMessage()
                : "No se pudo terminar. Revisa la base y el respaldo antes de seguir.";
        var texto = motivo.contains("No se restauró") ? motivo : inicio + motivo; // no repetir «No se restauró nada»
        mostrar("respaldo-fallo", texto, Icons.icon("circle-alert", 16));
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
        mostrarFallo("No se guardó el respaldo. ", error);
    }

    private void mostrar(String clase, String texto, Node icono) {
        var etiqueta = estado();
        etiqueta.getStyleClass().setAll("respaldo-estado", clase);
        etiqueta.setText(texto);
        etiqueta.setGraphic(icono);
    }
}
