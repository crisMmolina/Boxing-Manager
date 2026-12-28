package com.sigebox.central.ui.inicio;

import com.sigebox.central.service.FuncionService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.help.HelpButton;
import com.sigebox.central.ui.terms.TermsScreen;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Logo;
import com.sigebox.central.ui.theme.Skeleton;
import com.sigebox.central.ui.theme.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Inicio (docs/design/v7.md §8.2 · 9): el evento en curso en una tarjeta con sus cifras y los anteriores en una lista,
 * del más reciente al más antiguo, con "Nuevo evento" como acción principal. La tarjeta y cada fila son botones: se
 * abren con clic, Tab/flechas y Enter o Espacio.
 */
public final class InicioScreen {

    public static final String ID = "inicio";

    /** Por qué no se puede abrir otro evento (ADR 0011): la central lleva una sola pelea a la vez. */
    static final String PELEA_SIN_CERRAR = "Hay una pelea sin cerrar. Ciérrala para abrir otro evento.";

    /** Rutas de Inicio: abrir un evento, el que sea, o crear uno. */
    public static final class Routes {
        private final InicioQuery query;
        private final FuncionService funciones;
        private final Consumer<String> go;

        Routes(InicioQuery query, FuncionService funciones, Consumer<String> go) {
            this.query = query;
            this.funciones = funciones;
            this.go = go;
        }

        /**
         * Abre el evento y lo continúa: en su pelea activa o en el paso Evento. Otro evento pasa a ser el abierto y toda la
         * central lo sigue. Si una pelea empezó después de pintar la lista, no cambia: Inicio se pinta otra vez y dice
         * por qué.
         */
        public void open(String id) {
            if (query.destino(id) == InicioQuery.Destino.CARTELERA) {
                try {
                    funciones.abrir(id);
                } catch (IllegalStateException e) {
                    go.accept(ID);
                    return;
                }
            }
            go.accept(query.destino(id) == InicioQuery.Destino.EN_VIVO ? RoundsScreen.ID : FuncionScreen.ID);
        }

        public void nuevo() {
            go.accept(NuevoEventoScreen.ID);
        }

        /** Los términos y el aviso de privacidad, desde la barra superior. */
        public void terminos() {
            go.accept(TermsScreen.ID);
        }

        /** El evento abierto, el que muestra {@link CarteleraScreen}; {@code null} sin eventos. */
        String abierto() {
            return query.eventos().stream().filter(InicioQuery.Evento::ultimo).map(InicioQuery.Evento::id).findFirst()
                    .orElse(null);
        }
    }

    private final InicioQuery query;
    private final Consumer<String> onOpen;
    private final Runnable onNuevo;
    private final Executor reads;
    private Runnable onTerminos = () -> { };
    private FuncionService funciones;
    private BooleanSupplier peleaSinCerrar = () -> false;
    private RespaldoAccion respaldo;
    /** El motivo de estar apagado «+ Nuevo evento» y «Abrir»; lo fija {@link #build}. */
    private Label motivo;

    /** Un evento de la lista con su avance («1 de 3 peleas») y su estado, y si se puede abrir. */
    private record Fila(InicioQuery.Evento evento, String avance, String estado) {}

    /** Lo que Inicio lee: los eventos y si una pelea sin cerrar impide cambiar de evento. */
    private record Lista(List<Fila> filas, boolean bloqueada) {}

    public InicioScreen(InicioQuery query, Consumer<String> onOpen, Runnable onNuevo) {
        this(query, onOpen, onNuevo, LiveRefresh.DIRECT);
    }

    /** Con las lecturas en {@code reads}: mientras no llegan, la lista muestra su skeleton. */
    public InicioScreen(InicioQuery query, Consumer<String> onOpen, Runnable onNuevo, Executor reads) {
        this.query = query;
        this.onOpen = onOpen;
        this.onNuevo = onNuevo;
        this.reads = reads;
    }

    /** Como {@link #register(Screens, InicioQuery, FuncionService, Consumer, BooleanSupplier)}, con las peleas de los eventos. */
    public static Routes register(Screens<Node> screens, InicioQuery query, FuncionService funciones,
            Consumer<String> go) {
        return register(screens, query, funciones, go, null);
    }

    /**
     * Registra Inicio, Nuevo evento y la cartelera. {@code go} muestra una pantalla por id; al crear un evento lleva a su
     * cartelera (paso Evento). {@code peleaSinCerrar} dice si hay una pelea activa en la central, también una suelta;
     * con {@code null}, solo se miran las de los eventos.
     */
    public static Routes register(Screens<Node> screens, InicioQuery query, FuncionService funciones,
            Consumer<String> go, BooleanSupplier peleaSinCerrar) {
        return register(screens, query, funciones, go, peleaSinCerrar, null);
    }

    /** Como {@link #register(Screens, InicioQuery, FuncionService, Consumer, BooleanSupplier)}, con «Guardar respaldo». */
    public static Routes register(Screens<Node> screens, InicioQuery query, FuncionService funciones,
            Consumer<String> go, BooleanSupplier peleaSinCerrar, RespaldoAccion respaldo) {
        var routes = new Routes(query, funciones, go);
        var inicio = new InicioScreen(query, routes::open, routes::nuevo, LiveRefresh.BACKGROUND)
                .conTerminos(routes::terminos).conEventos(funciones).conRespaldo(respaldo);
        if (peleaSinCerrar != null) {
            inicio.peleaSinCerrar = peleaSinCerrar;
        }
        screens.register(ID, "Inicio", inicio::build);
        var nuevo = new NuevoEventoScreen(funciones, id -> go.accept(FuncionScreen.ID));
        screens.register(NuevoEventoScreen.ID, "Nuevo evento", nuevo::build);
        var cartelera = new CarteleraScreen(funciones, routes::abierto, LiveRefresh.BACKGROUND);
        screens.register(CarteleraScreen.ID, "Cartelera", cartelera::build);
        return routes;
    }

    /** «Guardar respaldo» de Inicio (DSK-133); con {@code null}, Inicio no lo muestra. */
    public InicioScreen conRespaldo(RespaldoAccion respaldo) {
        this.respaldo = respaldo;
        return this;
    }

    /** Qué hace «Términos» de la barra superior; sin llamarlo, no hace nada. */
    public InicioScreen conTerminos(Runnable onTerminos) {
        this.onTerminos = onTerminos;
        return this;
    }

    /** Las carteleras a mano dicen su avance real y «Abrir» se desactiva con una pelea sin cerrar. */
    InicioScreen conEventos(FuncionService funciones) {
        this.funciones = funciones;
        this.peleaSinCerrar = () -> query.ids().stream().anyMatch(id -> funciones.cartelera(id).stream()
                .anyMatch(f -> f.estado() == FuncionService.Estado.EN_CURSO));
        return this;
    }

    private Lista leer() {
        return new Lista(query.eventos().stream().map(this::avance).toList(), peleaSinCerrar.getAsBoolean());
    }

    /** El avance de un evento: el de su torneo o, en una cartelera a mano, «1 de 3 peleas» y su estado. */
    private Fila avance(InicioQuery.Evento ev) {
        if (ev.estado() != null || funciones == null) {
            return new Fila(ev, ev.resumenDeAnterior(), ev.estado() == null ? "Cerrada" : ev.estado());
        }
        var cartelera = funciones.cartelera(ev.id());
        long resueltas = cartelera.stream().filter(f -> f.estado() == FuncionService.Estado.CERRADA
                || f.estado() == FuncionService.Estado.SALTADA).count();
        boolean empezo = cartelera.stream().anyMatch(f -> f.estado() != FuncionService.Estado.PROGRAMADA);
        int total = cartelera.size();
        return new Fila(ev, total == 0 ? "Sin peleas"
                : resueltas + " de " + total + (total == 1 ? " pelea" : " peleas"),
                total > 0 && resueltas == total ? "Cerrada" : empezo ? "En curso" : "Sin empezar");
    }

    /**
     * Eventos v7 (docs/design/v7.md §8.2 · 9): la barra superior con la marca, el título con «+ Nuevo evento» como
     * única acción roja, la tarjeta «En curso» con sus tres cifras y la lista «ANTERIORES».
     */
    public Node build() {
        var nuevo = Ui.primary("Nuevo evento");
        nuevo.setId("inicio-nuevo"); // DSK-143: su apagado tiene reglas propias en v7-inicio.css
        nuevo.getStyleClass().add("accion-principal"); // v7 §5.3: la única acción roja de la pantalla
        nuevo.setGraphic(Icons.icon("plus", 16));
        nuevo.setOnAction(e -> onNuevo.run());
        // «Nuevo evento» también se apaga mientras se restaura un respaldo: crear un evento en medio cambiaría la base.
        var bloqueoNuevo = new SimpleBooleanProperty(false);
        nuevo.disableProperty().bind(bloqueoNuevo.or(respaldo == null
                ? new SimpleBooleanProperty(false) : respaldo.ocupadoProperty()));
        var titulo = Ui.screenTitle(mayusculas("Eventos"));
        titulo.getStyleClass().add("inicio-titulo");
        var subtitulo = new Label("Abre un evento o crea uno nuevo.");
        subtitulo.getStyleClass().add("inicio-subtitulo");
        subtitulo.setWrapText(true); // DSK-134: con tres botones, el subtítulo baja de línea en vez de cortarse
        var textos = new VBox(2, titulo, subtitulo);
        // DSK-133: «Guardar respaldo» va junto a «Nuevo evento»; su resultado aparece bajo el encabezado.
        // DSK-134: «Restaurar respaldo» va al lado; visible también con la lista vacía (la laptop nueva lo necesita).
        Node acciones = nuevo;
        Label resultado = null;
        if (respaldo != null) {
            var grupo = new HBox(12, respaldo.boton(), respaldo.restaurarBoton(), nuevo);
            grupo.setAlignment(Pos.CENTER_LEFT);
            // Los tres botones conservan su texto completo; lo que se comprime es el título, no las etiquetas.
            grupo.setMinWidth(Region.USE_PREF_SIZE);
            nuevo.setMinWidth(Region.USE_PREF_SIZE);
            acciones = grupo;
            resultado = respaldo.estado();
            resultado.managedProperty().bind(resultado.visibleProperty());
            resultado.visibleProperty().bind(resultado.textProperty().isNotEmpty());
        }
        var head = new HBox(16, textos, Ui.grow(), acciones);
        head.setAlignment(Pos.CENTER_LEFT);
        var lista = new VBox(24, Skeleton.lines(3));
        lista.getStyleClass().add("inicio-lista");
        // DSK-143: el motivo va a la vista, bajo el encabezado, mientras «Nuevo evento» está apagado (Ui.why: el
        // mismo texto que «Abrir», que lo guarda también en sus filas apagadas).
        motivo = Ui.why(PELEA_SIN_CERRAR, nuevo);
        motivo.getStyleClass().add("inicio-motivo");
        motivo.setWrapText(true);
        motivo.setGraphic(Icons.icon("circle-alert", 18));
        motivo.setGraphicTextGap(10);
        motivo.setMaxWidth(Double.MAX_VALUE);
        var aviso = new VBox();
        var root = new VBox(24, barra(), head, aviso);
        if (resultado != null) {
            root.getChildren().add(resultado);
        }
        root.getChildren().add(lista);
        root.getStyleClass().add("inicio");
        root.setMaxWidth(900);
        LiveRefresh.watch(root, reads, this::leer, leido -> {
            subtitulo.setText(leido.filas().isEmpty() ? "Crea tu primer evento con Nuevo evento."
                    : "Abre un evento o crea uno nuevo.");
            List<Node> motivoAhora = leido.bloqueada() ? List.of(motivo) : List.of();
            LiveRefresh.swap(aviso, motivoAhora);
            pintarNuevo(nuevo, bloqueoNuevo, leido.bloqueada());
            if (respaldo != null) {
                respaldo.peleaSinCerrar(leido.bloqueada()); // mismo dato que apaga «Nuevo evento»
            }
            LiveRefresh.swap(lista, secciones(leido));
        });
        return root;
    }

    /**
     * «+ Nuevo evento» se apaga con una pelea sin cerrar (DSK-143, la misma regla que «Abrir»). Apagado no es rojo: se
     * quita la clase de la acción roja, así no queda un rojo pálido (v7 §5.15).
     */
    private static void pintarNuevo(Button nuevo, BooleanProperty bloqueoNuevo, boolean bloqueada) {
        bloqueoNuevo.set(bloqueada); // el apagado lo combina con «restaurando» (ver build)
        if (bloqueada) {
            nuevo.getStyleClass().remove("accion-principal");
        } else if (!nuevo.getStyleClass().contains("accion-principal")) {
            nuevo.getStyleClass().add("accion-principal");
        }
    }

    /** La barra superior: el logo, «Box Central», «Términos» y el «?» de la ayuda de conexión. */
    private Node barra() {
        var logo = new HBox(Logo.sigebox(24));
        logo.getStyleClass().add("inicio-logo");
        logo.setAlignment(Pos.CENTER_LEFT);
        var sep = new Region();
        sep.getStyleClass().add("inicio-barra-sep");
        sep.setMinSize(1, 20);
        sep.setPrefSize(1, 20);
        sep.setMaxSize(1, 20);
        var marca = new Label("Box Central");
        marca.getStyleClass().add("inicio-barra-marca");
        var terminos = new Button("Términos");
        terminos.getStyleClass().setAll("button", "inicio-terminos");
        terminos.setOnAction(e -> onTerminos.run());
        var barra = new HBox(14, logo, sep, marca, Ui.grow(), terminos, HelpButton.bar());
        barra.getStyleClass().add("inicio-barra");
        barra.setAlignment(Pos.CENTER_LEFT);
        // Con la barra lateral en la ventana, la marca ya está arriba a la izquierda: aquí no se repite.
        barra.sceneProperty().addListener((o, antes, escena) -> {
            boolean lateral = escena != null && escena.getRoot().lookup(".side-nav") != null;
            for (var n : List.of(logo, sep)) {
                n.setVisible(!lateral);
                n.setManaged(!lateral);
            }
        });
        return barra;
    }

    private List<Node> secciones(Lista leido) {
        var eventos = leido.filas().stream().map(Fila::evento).toList();
        var out = new ArrayList<Node>();
        if (eventos.isEmpty()) {
            // DESIGN v5: estado vacío dibujado, con el ícono del evento en una insignia.
            var badge = new StackPane(Icons.icon("calendar", 48));
            badge.getStyleClass().add("empty-badge");
            badge.setMinSize(96, 96);
            badge.setMaxSize(96, 96);
            var empty = Ui.card(badge, Ui.body("Aún no hay eventos.")); // el subtítulo ya dice cómo empezar
            empty.setAlignment(Pos.CENTER);
            empty.getStyleClass().add("empty-state");
            out.add(empty);
            return out;
        }
        var enCurso = eventos.stream().filter(InicioQuery.Evento::enCurso).findFirst();
        enCurso.ifPresent(ev -> out.add(tarjeta(ev)));
        var anteriores = leido.filas().stream().filter(f -> enCurso.isEmpty() || f.evento() != enCurso.get()).toList();
        if (!anteriores.isEmpty()) {
            out.add(anteriores(anteriores, leido.bloqueada()));
        }
        return out;
    }

    /** La tarjeta «En curso»: franja roja, nombre, fecha · rounds · jueces por pelea y tres cifras (v7 §5.4). */
    private Button tarjeta(InicioQuery.Evento ev) {
        var franja = new Region();
        franja.getStyleClass().addAll("inicio-franja", "inicio-franja-red");
        franja.setMinWidth(6);
        franja.setPrefWidth(6);
        franja.setMaxWidth(6);
        var estado = new HBox(6, punto("red"), texto("En curso", "inicio-curso-estado"));
        estado.setAlignment(Pos.CENTER_LEFT);
        var nombre = texto(ev.nombre(), "inicio-curso-nombre");
        nombre.setWrapText(true);
        var detalle = texto(ev.detalle(), "inicio-curso-detalle");
        detalle.setWrapText(true);
        // El botón mide su contenido sin ancho: sin este mínimo, un texto largo se cortaría en vez de bajar de renglón.
        for (var l : List.of(nombre, detalle)) {
            l.widthProperty().addListener((o, antes, ancho) -> l.setMinHeight(l.prefHeight(ancho.doubleValue())));
        }
        var info = new VBox(6, estado, nombre, detalle,
                texto(ev.resumen(), "inicio-curso-resumen"));
        info.getStyleClass().add("inicio-curso-info");
        info.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(info, Priority.ALWAYS);
        var c = ev.cifras();
        var cifras = new HBox(36, cifra(c.peleas(), "peleas", false), cifra(c.conResultado(), "con resultado", false),
                cifra(c.actual(), "pelea actual", true));
        cifras.getStyleClass().add("inicio-cifras");
        cifras.setAlignment(Pos.CENTER_LEFT);
        var contenido = new HBox(franja, info, cifras);
        contenido.getStyleClass().add("inicio-curso-card");
        var b = new Button();
        b.getStyleClass().setAll("event-row", "inicio-curso");
        b.setGraphic(contenido);
        b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setFocusTraversable(true);
        b.setStyle("-fx-background-color: transparent; -fx-padding: 0; -fx-cursor: hand;");
        contenido.prefWidthProperty().bind(b.widthProperty());
        b.setAccessibleText("Abrir " + ev.nombre() + ", en curso, " + ev.detalle() + ", " + c.peleas() + " peleas, "
                + c.conResultado() + " con resultado, pelea actual " + c.actual());
        b.setOnAction(e -> onOpen.accept(ev.id()));
        return b;
    }

    /** Una cifra grande con su leyenda; la de la pelea actual va en rojo. */
    private static VBox cifra(int valor, String leyenda, boolean actual) {
        var caja = new VBox(2, texto(String.valueOf(valor), "inicio-cifra-valor"), texto(leyenda, "inicio-cifra-leyenda"));
        caja.getStyleClass().add("inicio-cifra");
        if (actual) {
            caja.getStyleClass().add("inicio-cifra-red");
        }
        caja.setAlignment(Pos.CENTER_LEFT);
        return caja;
    }

    /** «ANTERIORES»: una fila por evento con su fecha, su estado con punto y a dónde lleva. */
    private Node anteriores(List<Fila> eventos, boolean bloqueada) {
        var filas = new VBox();
        filas.getStyleClass().add("inicio-anteriores");
        for (var ev : eventos) {
            if (!filas.getChildren().isEmpty()) {
                var linea = new Region();
                linea.getStyleClass().add("inicio-linea");
                linea.setMinHeight(1);
                linea.setPrefHeight(1);
                linea.setMaxHeight(1);
                filas.getChildren().add(linea);
            }
            // El evento abierto siempre se abre: no es un cambio.
            filas.getChildren().add(fila(ev, bloqueada && !ev.evento().ultimo()));
        }
        var seccion = new VBox(10, texto(mayusculas("Anteriores"), "inicio-seccion"));
        seccion.getChildren().add(filas);
        seccion.getStyleClass().add("inicio-seccion-caja");
        return seccion;
    }

    private Button fila(Fila fila, boolean bloqueada) {
        var ev = fila.evento();
        var nombre = texto(ev.nombre(), "inicio-fila-nombre");
        var textos = new VBox(2, nombre, texto(fila.avance(), "inicio-fila-resumen"));
        textos.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(textos, Priority.ALWAYS);
        var fecha = texto(ev.fecha(), "inicio-fila-fecha");
        fecha.setMinWidth(Region.USE_PREF_SIZE);
        var estado = estado(fila.estado());
        var enlace = texto("Abrir", "inicio-enlace");
        enlace.setMinWidth(Region.USE_PREF_SIZE);
        var contenido = new HBox(24, textos, fecha, estado, enlace);
        contenido.getStyleClass().add("inicio-fila-contenido");
        contenido.setAlignment(Pos.CENTER_LEFT);
        var b = new Button();
        b.getStyleClass().setAll("event-row", "inicio-fila");
        b.setGraphic(contenido);
        b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setFocusTraversable(true);
        b.setStyle("-fx-background-color: transparent; -fx-padding: 0; -fx-cursor: hand;");
        contenido.prefWidthProperty().bind(b.widthProperty());
        b.setDisable(bloqueada);
        if (bloqueada) {
            b.getProperties().put(Ui.WHY, motivo); // la fila apagada también dice por qué (tour: todo apagado lo dice)
        }
        b.setAccessibleText("Abrir " + ev.nombre() + ", " + ev.fecha() + ", " + fila.estado() + ", " + fila.avance()
                + (bloqueada ? ". " + PELEA_SIN_CERRAR : ""));
        b.setOnAction(e -> onOpen.accept(ev.id()));
        return b;
    }

    /**
     * Estado con punto (v7 §5.6): «En curso» en rojo, «Sin empezar» en azul, «Terminado» y «Cerrada» en gris.
     */
    private static HBox estado(String texto) {
        var color = switch (texto) {
            case "En curso" -> "red";
            case "Sin empezar" -> "blue";
            default -> "gris";
        };
        var caja = new HBox(8, punto(color), texto(texto, "inicio-estado"));
        caja.setAlignment(Pos.CENTER_LEFT);
        caja.setMinWidth(110);
        caja.setPrefWidth(110);
        return caja;
    }

    private static Region punto(String color) {
        var p = new Region();
        p.getStyleClass().addAll("inicio-punto", "inicio-punto-" + color);
        p.setMinSize(8, 8);
        p.setPrefSize(8, 8);
        p.setMaxSize(8, 8);
        return p;
    }

    /** Título y sección en mayúsculas (v7 §5.3), como {@code PageHeader}: el texto se escribe normal y se muestra así. */
    private static String mayusculas(String texto) {
        return texto.toUpperCase(Locale.ROOT);
    }

    private static Label texto(String texto, String clase) {
        var l = new Label(texto);
        l.getStyleClass().add(clase);
        return l;
    }
}
