package com.sigebox.central.ui.funcion;

import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.FuncionService.Fila;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.result.ReporteDelEvento;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.Cifra;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.Motion;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Stepper;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.ui.torneo.ConcentradoScreen;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.SesionesScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.time.LocalDate;
import java.util.List;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/**
 * Evento (spec 002): la configuración base y la cartelera ordenada con el estado de cada pelea. Antes
 * de que empiece una pelea se puede agregar, quitar, mover, saltar, renombrar y cambiar sus rounds o
 * jueces. Cada cambio se guarda con {@link FuncionService} y la lista se vuelve a leer de lo guardado.
 */
public final class FuncionScreen {

    public static final String ID = "funcion";

    private final FuncionFlow flow;
    private final Runnable onStarted;
    private final Ask ask;
    private final ReporteDelEvento reporte;
    private TorneoQuery torneo;
    private Consumer<String> ir = id -> { };
    /** DSK-131: «Escoger otra pelea» junto a la siguiente (abre el diálogo y lleva a Jueces); nulo, sin el botón. */
    private Consumer<Consumer<String>> escoger;
    /** «Cambiar» de la base del evento: los steppers se ven mientras sea {@code true} (se conserva al redibujar). */
    private boolean baseAbierta;

    /** @param onStarted se llama al iniciar la siguiente pelea (lleva a emparejar jueces) */
    public FuncionScreen(FuncionFlow flow, Runnable onStarted) {
        this(flow, onStarted, DIALOGS);
    }

    /** Con {@code ask} para "Cambiar rounds y jueces" (las pruebas pasan una respuesta fija). */
    public FuncionScreen(FuncionFlow flow, Runnable onStarted, Ask ask) {
        this(flow, onStarted, ask, null);
    }

    /**
     * Con {@code reporte}: «Reporte del evento» es la acción principal cuando todas las peleas están cerradas o
     * saltadas, y se puede volver a generar cuando haga falta; antes, deshabilitado con su motivo (DSK-070).
     */
    public FuncionScreen(FuncionFlow flow, Runnable onStarted, Ask ask, ReporteDelEvento reporte) {
        this.flow = flow;
        this.onStarted = onStarted;
        this.ask = ask;
        this.reporte = reporte;
    }

    public static void register(Screens<Node> screens, FuncionFlow flow, Runnable onStarted) {
        register(screens, flow, onStarted, null);
    }

    /** Con el reporte del evento (null: sin reporte). */
    public static void register(Screens<Node> screens, FuncionFlow flow, Runnable onStarted,
            ReporteDelEvento reporte) {
        var screen = new FuncionScreen(flow, onStarted, DIALOGS, reporte);
        screens.register(ID, "Evento", screen::build);
    }

    /**
     * Con el torneo (spec 012 §E): Evento es su puerta. {@code ir} abre otra pantalla por su id (Concentrado,
     * Divisiones, Sesiones).
     */
    public static void register(Screens<Node> screens, FuncionFlow flow, Runnable onStarted,
            ReporteDelEvento reporte, TorneoQuery torneo, Consumer<String> ir) {
        register(screens, flow, onStarted, reporte, torneo, ir, null);
    }

    /**
     * DSK-131: como el anterior, con «Escoger otra pelea» ({@code escoger} abre el diálogo y lleva a Jueces; cada
     * error va a la barra de estado de la pantalla). Nulo: sin el botón.
     */
    public static void register(Screens<Node> screens, FuncionFlow flow, Runnable onStarted,
            ReporteDelEvento reporte, TorneoQuery torneo, Consumer<String> ir, Consumer<Consumer<String>> escoger) {
        var screen = new FuncionScreen(flow, onStarted, DIALOGS, reporte);
        screen.torneo = torneo;
        screen.ir = ir;
        screen.escoger = escoger;
        screens.register(ID, "Evento", screen::build);
    }

    Node build() {
        var status = Ui.support("");
        var body = new VBox(16);
        var next = Ui.next("Crea el evento.");
        // DESIGN v5 §5.12: encabezado con el evento como contexto y la siguiente pelea como acción principal.
        // v7 §5.3: «PASO 1 DE 4» de eyebrow y EVENTO de título (en mayúsculas, como en la referencia).
        var header = new PageHeader("Evento").paso(1, null);
        var root = new VBox(16, header, next, body, status);
        root.getStyleClass().addAll("evento-v5", "evento-v7");

        String[] signature = {null};
        Runnable[] draw = new Runnable[1];
        // Las acciones redibujan siempre (un spinner rechazado debe volver a su valor guardado).
        Runnable refresh = () -> {
            signature[0] = null;
            draw[0].run();
        };
        // Un nombre guardado ya está en pantalla: se anota para que el temporizador no redibuje por él.
        Runnable synced = () -> flow.funcionId()
                .ifPresent(id -> signature[0] = id + "|" + flow.service().cartelera(id));
        draw[0] = () -> {
            var id = flow.funcionId().orElse(null);
            var rows = id == null ? List.<Fila>of() : flow.service().cartelera(id);
            // Spec 012 §E: un evento sin cartelera a mano es un torneo; Evento es su puerta.
            boolean puerta = id != null && torneo != null && rows.isEmpty();
            var sig = id + "|" + rows + (puerta ? "|" + torneo.torneo().divisiones(id) + "|" + flow.peleasDelEvento()
                    + "|" + flow.hayPeleaSinCerrar() : "");
            if (sig.equals(signature[0])) {
                return; // sin cambios: no se redibuja (no se pierde el foco)
            }
            signature[0] = sig;
            if (id == null) {
                header.context(null).action(null);
            }
            if (puerta) {
                body.getChildren().setAll(puerta(id, next, status, refresh, header));
                return;
            }
            Ui.next(next, nextStep(id, rows, reporte != null));
            body.getChildren().setAll(id == null ? create(status, refresh)
                    : show(id, rows, status, refresh, synced, header));
        };

        var timer = new Timeline(new KeyFrame(Duration.seconds(1), e -> draw[0].run()));
        timer.setCycleCount(Animation.INDEFINITE);
        timer.play();
        root.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                timer.stop();
            }
        });
        draw[0].run();
        return root;
    }

    private Node create(Label status, Runnable refresh) {
        var name = new TextField();
        name.setPromptText("Ej. Velada de mayo");
        var date = new DatePicker(LocalDate.now());
        date.setPromptText("Ej. 01/05/2026");
        var rounds = stepper(1, 12, 10, "Rounds");
        var judges = stepper(1, 5, 3, "Jueces");
        var create = Ui.primary("Crear evento");
        // Spec 012 §E: sin número de peleas ni cartelera; las peleas salen de las llaves.
        create.setOnAction(e -> act(status, refresh, () -> {
            flow.service().crear(name.getText(), date.getValue(), rounds.getValue(), judges.getValue(), List.of());
            return "Evento creado. Sube el concentrado.";
        }));
        return Ui.card(Ui.cardTitle("Nuevo evento"),
                Ui.support("Rounds y jueces sirven para todas las peleas del evento. Las peleas salen de las llaves, "
                        + "después de subir el concentrado."),
                new HBox(12, Ui.field("Nombre del evento", name), Ui.field("Fecha", date)),
                new HBox(12, limited("Rounds", rounds, 1, 12), limited("Jueces", judges, 1, 5)),
                create);
    }

    private Node show(String id, List<Fila> rows, Label status, Runnable refresh, Runnable synced, PageHeader header) {
        var f = contexto(id, header);
        // El botón de iniciar muestra los nombres: se actualiza sin rehacerlo, por si lo están presionando.
        var nextText = new SimpleStringProperty("");
        Runnable renamed = () -> {
            synced.run();
            FuncionView.siguiente(flow.service().cartelera(id)).map(FuncionView::siguienteTexto)
                    .ifPresent(nextText::set);
        };
        var base = base(id, f, status, refresh);
        var startNext = FuncionView.siguiente(rows).map(n -> startButton(n, status, refresh, nextText)).orElse(null);
        header.action(startNext);
        // DSK-070: con todas cerradas o saltadas el reporte es la acción principal; antes, deshabilitado con su motivo.
        var accion = reporte == null || rows.isEmpty() ? null : reporte.accion(id, status);
        if (accion != null && accion.listo()) {
            header.action(accion.boton());
        }

        // v7 §8.2: un evento anterior se ve con la misma tabla que un torneo; su siguiente pelea es la de la cartelera.
        var list = new VBox(0);
        int siguiente = FuncionView.siguiente(rows).map(Fila::orden).orElse(-1);
        for (var r : rows) {
            list.getChildren().add(filaCartelera(id, r, r.orden() == siguiente, status, refresh, renamed));
        }
        if (rows.isEmpty()) {
            list.getChildren().add(Ui.support("Todavía no hay peleas. Agrega la primera abajo."));
        }
        var title = new HBox(12, Ui.cardTitle("Cartelera"), Ui.grow(), Ui.support(FuncionView.resumen(rows)));
        title.setAlignment(Pos.CENTER_LEFT);
        if (accion != null && !accion.listo()) {
            // Arriba de la cartelera, junto a cuántas van cerradas: se ve sin desplazar.
            title.getChildren().addAll(accion.motivo(), accion.boton());
        }
        var cartelera = tarjeta(title, cabeceraTabla(false), list, add(id, status, refresh));
        cartelera.setSpacing(12);
        return new VBox(16, base, cartelera);
    }

    /** El evento como contexto del encabezado: «Copa · 2026-12-20» (sin nombre ya es "Evento <fecha>"). */
    private FuncionService.Funcion contexto(String id, PageHeader header) {
        var f = flow.service().funcion(id);
        var nombre = FuncionView.nombre(f);
        header.context(nombre.contains(f.fecha()) ? nombre : nombre + " · " + f.fecha());
        return f;
    }

    /** Tarjeta «Base del evento»: rounds y jueces, que cambian las peleas que no han empezado (spec 005). */
    private VBox base(String id, FuncionService.Funcion f, Label status, Runnable refresh) {
        // Spec 005: rounds y jueces del evento se pueden cambiar después de crearlo; aplica a las peleas sin empezar.
        var baseRounds = stepper(1, 12, f.baseRounds(), "Rounds del evento");
        var baseJudges = stepper(1, 5, f.baseJueces(), "Jueces del evento");
        baseRounds.valueProperty().addListener((o, a, b) -> act(status, refresh, () -> {
            flow.service().cambiarEvento(id, b.intValue(), null);
            return "Rounds del evento: " + b + ". Cambian las peleas que no han empezado.";
        }));
        baseJudges.valueProperty().addListener((o, a, b) -> act(status, refresh, () -> {
            flow.service().cambiarEvento(id, null, b.intValue());
            return "Jueces del evento: " + b + ". Cambian las peleas que no han empezado.";
        }));
        // v7 §8.2: las cifras de la base; «Cambiar» muestra los steppers (siguen en el árbol, para las pruebas).
        var editor = new HBox(24, limited("Rounds por pelea", baseRounds, 1, 12),
                limited("Jueces por pelea", baseJudges, 1, 5));
        editor.setVisible(baseAbierta);
        editor.setManaged(baseAbierta);
        var cambiar = new Hyperlink(baseAbierta ? "Listo" : "Cambiar");
        cambiar.getStyleClass().add("enlace-v7");
        cambiar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); // no se corta en la ventana mínima
        cambiar.setOnAction(e -> {
            baseAbierta = !baseAbierta;
            refresh.run();
        });
        var titulo = new HBox(12, Ui.cardTitle("Base del evento".toUpperCase(Locale.ROOT)), Ui.grow(), cambiar);
        titulo.setAlignment(Pos.CENTER_LEFT);
        var cifras = new HBox(40, cifra(f.baseRounds(), "rounds", true), cifra(f.baseJueces(), "jueces", true));
        cifras.setAlignment(Pos.BOTTOM_LEFT);
        return tarjeta(titulo, cifras, Ui.support("Cambiarla solo afecta las peleas que no han empezado."), editor);
    }

    /** Una tarjeta v7 (superficie blanca, borde de línea) con sus bloques en columna. */
    private static VBox tarjeta(Node... partes) {
        var card = Ui.card(partes);
        card.getStyleClass().add("tarjeta-v7");
        card.setSpacing(12);
        return card;
    }

    // ------------------------------------------------------------------ la puerta del torneo (spec 012 §E)

    /**
     * Evento de un torneo: sin divisiones, «Subir concentrado» (o «Revisar concentrado» si ya se subió) es la acción
     * principal; con divisiones, la siguiente pelea con «Iniciar pelea N» o «Capturar en papel», la sesión en curso
     * con su avance y el resumen de las divisiones. Todo sale de {@link FuncionFlow#peleasDelEvento} y de
     * {@link TorneoQuery}; la pantalla no calcula resultados.
     */
    private Node puerta(String id, Label next, Label status, Runnable refresh, PageHeader header) {
        var f = contexto(id, header);
        var base = base(id, f, status, refresh);
        var divisiones = torneo.divisiones(id);
        if (divisiones.isEmpty()) {
            boolean subido = !torneo.torneo().filas(id).isEmpty();
            var subir = Ui.primary(subido ? "Revisar concentrado" : "Subir concentrado");
            subir.getStyleClass().add("accion-principal"); // v7 §8.2: «Subir concentrado», la única acción roja
            var icono = Icons.icon("arrow-up", 16);
            icono.getStyleClass().add("on-primary");
            subir.setGraphic(icono);
            subir.setOnAction(e -> ir.accept(ConcentradoScreen.ID));
            subir.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); // en ventana angosta no se corta
            header.action(subir);
            Ui.next(next, subido ? "Revisa el concentrado y crea las divisiones."
                    : "Sube el concentrado: las peleas salen de sus llaves.");
            var vacio = tarjeta(Ui.cardTitle("Torneo"),
                    Ui.body(subido ? "El concentrado ya está subido; faltan las divisiones." : "Aún no hay concentrado."),
                    Ui.support(subido ? "Revisa las filas marcadas y crea las divisiones."
                            : "Un .xlsx con NOMBRE COMPLETO, ALCALDIA/CLUB, RAMA, CATEGORIA y DIVISION, de hasta "
                                    + "5 MB y 5 000 filas."));
            vacio.setSpacing(8);
            return new VBox(16, vacio, base);
        }
        header.action(null);
        var peleas = flow.peleasDelEvento();
        // Spec 012 §D: con todas las peleas resueltas, el reporte del evento es la acción principal.
        if (reporte != null && flow.resueltas()) {
            var accion = reporte.accion(id, status);
            if (accion.listo()) {
                accion.boton().setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); // no se corta
                accion.boton().getStyleClass().add("accion-principal"); // v7 §10: la única acción roja de la pantalla
                header.action(accion.boton());
            }
        }
        var siguiente = flow.siguientePelea();
        var enVivo = peleas.stream().filter(p -> p.estado() == PeleasDelEvento.Estado.EN_VIVO && p.conNumero())
                .findFirst();
        Ui.next(next, siguiente.isPresent() ? "Inicia la siguiente pelea o captúrala en papel."
                : enVivo.isPresent() ? "La pelea " + enVivo.get().numero() + " está en vivo."
                : !peleas.isEmpty() && flow.resueltas() ? "Todas las peleas tienen resultado."
                : peleas.isEmpty() ? "Sortea las divisiones en Divisiones." : "Faltan resultados para seguir.");
        // v7 §8.2: arriba la siguiente pelea y la base; en medio la sesión y el resumen; abajo las peleas del evento.
        var arriba = new HBox(16);
        siguiente.ifPresent(p -> arriba.getChildren().add(siguienteCard(p, peleas.size(), f, status, refresh)));
        arriba.getChildren().add(base);
        var medio = new HBox(16);
        medio.setFillHeight(false); // cada tarjeta de su alto: sin el vacío de la más alta en la más corta
        sesionCard(peleas, enVivo, siguiente).ifPresent(medio.getChildren()::add);
        medio.getChildren().add(resumenCard(id, divisiones));
        // La siguiente pelea crece; la base tiene su ancho (con «Cambiar» y el título sin cortarse).
        for (var hijo : arriba.getChildren()) {
            HBox.setHgrow(hijo, Priority.ALWAYS);
        }
        // Sin pelea siguiente (todas resueltas) la base ocupa la fila; con ella, tiene su ancho.
        HBox.setHgrow(base, siguiente.isPresent() ? Priority.NEVER : Priority.ALWAYS);
        base.setMinWidth(320);
        base.setPrefWidth(340);
        for (var hijo : medio.getChildren()) {
            HBox.setHgrow(hijo, Priority.ALWAYS);
        }
        var cards = new VBox(16, arriba, medio, tablaDelEvento(peleas, siguiente, status, refresh));
        return cards;
    }

    /** «PELEAS DEL EVENTO»: el conteo por estado y la tabla con una fila por pelea del evento (v7 §5.5, §5.6). */
    private Node tablaDelEvento(List<PeleasDelEvento.PeleaDelEvento> peleas,
            Optional<PeleasDelEvento.PeleaDelEvento> siguiente, Label status, Runnable refresh) {
        var titulo = new HBox(12, Ui.cardTitle("Peleas del evento".toUpperCase(Locale.ROOT)), Ui.grow(),
                Ui.support(FuncionView.conteo(peleas)));
        titulo.setAlignment(Pos.CENTER_LEFT);
        var lista = new VBox(0);
        if (peleas.isEmpty()) {
            lista.getChildren().add(Ui.support("Sortea las divisiones en Divisiones."));
        }
        for (var p : peleas) {
            boolean sig = siguiente.isPresent() && p.conNumero() && p.numero() == siguiente.get().numero();
            lista.getChildren().add(filaDelEvento(p, sig, status, refresh));
        }
        var tabla = tarjeta(titulo, cabeceraTabla(true), lista);
        tabla.setSpacing(4); // el encabezado va pegado a sus filas
        return tabla;
    }

    /** Una fila de «Peleas del evento»: número, división, esquinas con su franja, estado con punto y ⋯. */
    private Node filaDelEvento(PeleasDelEvento.PeleaDelEvento p, boolean siguiente, Label status, Runnable refresh) {
        var division = p.division() == null ? "" : TorneoQuery.titulo(p.division());
        var menu = new ActionMenu("Más acciones de la pelea " + (p.conNumero() ? p.numero() : "por definir"));
        menu.add("Ver en Sesiones", () -> ir.accept(SesionesScreen.ID));
        return filaTabla(siguiente, new Label(p.conNumero() ? String.valueOf(p.numero()) : "—"),
                Ui.support(division),
                esquina(p.roja() == null ? null : p.roja().nombre(), true),
                esquina(p.azul() == null ? null : p.azul().nombre(), false),
                estadoConPunto(FuncionView.estadoDelEvento(p.estado()), colorEstado(p.estado())), menu);
    }

    /** El color del punto de un estado (v7 §5.6): Roja y En vivo en rojo, Por pelear en azul, Saltada en ámbar. */
    private static String colorEstado(PeleasDelEvento.Estado estado) {
        return switch (estado) {
            case POR_PELEAR -> "blue";
            case EN_VIVO -> "red";
            case SALTADA -> "ambar";
            case POR_DEFINIR, RESULTADO_EN_VIVO, RESULTADO_PAPEL -> "gris";
        };
    }

    /** El encabezado de la tabla, en eyebrow: las mismas columnas que sus filas (v7 §5.5). */
    private static HBox cabeceraTabla(boolean conDivision) {
        var cabecera = filaTabla(false, eyebrow("#"), eyebrow(conDivision ? "división" : "rounds · jueces"),
                eyebrow("roja"), eyebrow("azul"), eyebrow("estado"), new Region());
        cabecera.getStyleClass().remove("fila-evento"); // el encabezado no es una pelea
        cabecera.getStyleClass().add("cabecera-tabla-v7");
        return cabecera;
    }

    /** Un eyebrow de la tabla: el texto va en minúsculas en el código y se pinta en mayúsculas (v7 §3.2). */
    private static Label eyebrow(String texto) {
        var l = new Label(texto.toUpperCase(Locale.ROOT));
        l.getStyleClass().add("eyebrow-tabla-v7");
        return l;
    }

    /**
     * Una fila de la tabla v7: sus celdas tienen los mismos anchos que el encabezado, así que cada dato cae bajo su
     * columna. La fila siguiente va con el rojo suave de la esquina Roja ({@code siguiente} y {@code red}).
     */
    private static HBox filaTabla(boolean siguiente, Node numero, Node division, Node roja, Node azul, Node estado,
            Node menu) {
        if (numero instanceof Label l) {
            l.getStyleClass().add("numero-evento");
        }
        // Anchos fijos que dejan a las esquinas (roja y azul, de 120 mínimo) el ancho de la ventana mínima (1100 × 700).
        var fila = new HBox(0, celda(56, numero), celda(160, division), celda(0, roja), celda(0, azul),
                celda(160, estado), celda(44, menu));
        fila.getStyleClass().add("fila-evento");
        if (siguiente) {
            fila.getStyleClass().addAll("siguiente", "red");
        }
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setMinHeight(48);
        return fila;
    }

    /** Una celda de ancho fijo, o (con 0) una que crece con las demás celdas de crecimiento. */
    private static HBox celda(double ancho, Node contenido) {
        var c = new HBox(contenido);
        c.setAlignment(Pos.CENTER_LEFT);
        if (ancho > 0) {
            c.setMinWidth(ancho);
            c.setPrefWidth(ancho);
            c.setMaxWidth(ancho);
        } else {
            c.setMinWidth(120);
            c.setPrefWidth(120);
            c.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(c, Priority.ALWAYS);
        }
        return c;
    }

    /** Una esquina: la franja de su color y el nombre (sin nombre, «Por definir»). Los nombres van como se escribieron. */
    private static HBox esquina(String nombre, boolean roja) {
        var franja = new Region();
        franja.getStyleClass().addAll("franja", roja ? "red" : "blue");
        franja.setMinWidth(4);
        franja.setPrefWidth(4);
        franja.setMaxWidth(4);
        franja.setMinHeight(28);
        var texto = nombre == null || nombre.isBlank() ? Ui.support("Por definir") : Ui.body(nombre);
        var box = new HBox(10, franja, texto);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** Estado con punto de 8 px y su texto (v7 §5.6): el punto va en el color del estado, y el texto siempre. */
    private static HBox estadoConPunto(String texto, String color) {
        var punto = new Circle(4);
        punto.getStyleClass().addAll("punto-estado", color);
        var box = new HBox(8, punto, Ui.body(texto));
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** «Pelea N del evento»: esquinas, división, rounds y jueces, y «Iniciar pelea N» o «Capturar en papel». */
    private Node siguienteCard(PeleasDelEvento.PeleaDelEvento pelea, int total, FuncionService.Funcion f,
            Label status, Runnable refresh) {
        // Solo el nombre: el club no está en la referencia y en una línea hacía bajar los nombres.
        var red = esquinaConNombre(pelea.roja().nombre(), true);
        red.setAccessibleText("Esquina roja, " + pelea.roja().nombre());
        var blue = esquinaConNombre(pelea.azul().nombre(), false);
        blue.setAccessibleText("Esquina azul, " + pelea.azul().nombre());
        // La etiqueta exacta «Iniciar pelea N» (la prueba la busca); la flecha va como gráfico, a la derecha.
        var start = Ui.primary("Iniciar pelea " + pelea.numero());
        start.getStyleClass().add("accion-principal"); // v7 §5.3: la única acción roja de la pantalla
        var flecha = Icons.icon("arrow-right", 16);
        flecha.getStyleClass().add("on-primary");
        start.setGraphic(flecha);
        start.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        start.setOnAction(e -> act(status, refresh, () -> {
            flow.start();
            onStarted.run();
            return "";
        }));
        var papel = Ui.secondary("Capturar en papel");
        papel.setOnAction(e -> ir.accept(SesionesScreen.ID));
        start.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        papel.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        // DSK-131: «Escoger otra pelea» junto a la siguiente; con una pelea sin cerrar, apagado y con su motivo.
        // La principal va primero: si la fila baja de línea, lo que baja son las secundarias (v7 §5.3).
        var botones = new java.util.ArrayList<Node>(List.of(start));
        Node motivo = new Region();
        motivo.setManaged(false);
        motivo.setVisible(false);
        if (escoger != null) {
            var otra = Ui.secondary("Escoger otra pelea");
            otra.setId("evento-escoger-otra");
            otra.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            otra.setDisable(flow.hayPeleaSinCerrar());
            otra.setOnAction(e -> escoger.accept(aviso -> status.setText(aviso)));
            botones.add(otra);
            motivo = Ui.why("Cierra la pelea en vivo antes de escoger otra.", otra);
        }
        botones.add(papel);
        // En una ventana angosta los botones bajan de línea en vez de cortarse.
        var actions = new javafx.scene.layout.FlowPane(12, 12, botones.toArray(Node[]::new));
        actions.setAlignment(Pos.CENTER_LEFT);
        // Nombres arriba y botones debajo: así la tarjeta cabe en la ventana mínima (1100 × 700) junto a la base.
        var nombres = new VBox(8, red, blue);
        nombres.setMinWidth(250); // un nombre de una línea; el texto largo baja de línea sin cortarse
        var cuerpo = new VBox(16, nombres, actions, motivo);
        cuerpo.setAlignment(Pos.CENTER_LEFT);
        var division = pelea.division() == null ? "" : TorneoQuery.titulo(pelea.division()) + " · ";
        var card = tarjeta(Ui.cardTitle(FuncionView.siguienteDeM(pelea.numero(), total).toUpperCase(Locale.ROOT)),
                cuerpo, Ui.body("Pelea " + pelea.numero() + " del evento"),
                Ui.support(division + FuncionView.detalle(f.baseRounds(), f.baseJueces())
                        + ". Los jueces de la misma división pasan solos; al cambiar de división, se unen de nuevo."));
        return card;
    }

    /**
     * La sesión en curso (la de la pelea en vivo o, si no hay, la de la siguiente) con cuántas de sus peleas ya
     * tienen resultado. Vacía si el evento no tiene peleas por resolver.
     */
    private Optional<Node> sesionCard(List<PeleasDelEvento.PeleaDelEvento> peleas,
            Optional<PeleasDelEvento.PeleaDelEvento> enVivo, Optional<PeleasDelEvento.PeleaDelEvento> siguiente) {
        var actual = enVivo.or(() -> siguiente)
                .or(() -> peleas.stream().filter(p -> !p.resuelta()).findFirst());
        if (actual.isEmpty() || actual.get().sesion() <= 0) {
            return Optional.empty();
        }
        int numero = actual.get().sesion();
        var suyas = peleas.stream().filter(p -> p.sesion() == numero).toList();
        long conResultado = suyas.stream().filter(PeleasDelEvento.PeleaDelEvento::resuelta).count();
        var avance = new javafx.scene.control.ProgressBar(suyas.isEmpty() ? 0 : (double) conResultado / suyas.size());
        avance.setMaxWidth(Double.MAX_VALUE);
        avance.setFocusTraversable(false);
        var texto = conResultado + " de " + suyas.size() + (suyas.size() == 1 ? " pelea" : " peleas") + " con resultado";
        avance.setAccessibleText(texto);
        var ver = Ui.secondary("Ver sesiones");
        ver.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); // no se corta en la ventana mínima
        ver.setOnAction(e -> ir.accept(SesionesScreen.ID));
        var title = new HBox(12, Ui.cardTitle("Sesión " + numero), Ui.grow(), ver);
        title.setAlignment(Pos.CENTER_LEFT);
        var lineas = new VBox(4, Ui.body(texto));
        enVivo.ifPresent(p -> lineas.getChildren().add(Ui.support("Pelea " + p.numero() + " en vivo.")));
        return Optional.of(tarjeta(title, lineas, avance));
    }

    /** Un nombre de esquina con su cuadro de color (v7 §5.5: cuadro de 12 px, no punto). */
    private static HBox esquinaConNombre(String nombre, boolean roja) {
        var etiqueta = Ui.body(nombre);
        etiqueta.getStyleClass().add("nombre-esquina-v7");
        var fila = new HBox(10, cuadroEsquina(roja), etiqueta);
        fila.setAlignment(Pos.CENTER_LEFT);
        return fila;
    }

    private static javafx.scene.layout.Region cuadroEsquina(boolean roja) {
        var c = new javafx.scene.layout.Region();
        c.setMinSize(12, 12);
        c.setPrefSize(12, 12);
        c.setMaxSize(12, 12);
        c.getStyleClass().addAll("cuadro-esquina", roja ? "red" : "blue");
        return c;
    }

    /** Resumen de las divisiones: cuántas, sorteadas, bloqueadas y con campeón; «Ver divisiones» lleva a la lista. */
    private Node resumenCard(String id, List<TorneoQuery.VistaDivision> divisiones) {
        int total = divisiones.size();
        int sorteadas = 0;
        int bloqueadas = 0;
        int campeon = 0;
        var combates = torneo.combates().orElse(null);
        for (var v : divisiones) {
            var d = v.division();
            if (torneo.torneo().llave(id, d.id()).map(l -> l.semilla() != null).orElse(false)) {
                sorteadas++;
            }
            if (d.bloqueada()) {
                bloqueadas++;
            }
            if (v.estado() == TorneoQuery.EstadoDivision.CON_CAMPEON
                    || combates != null && combates.llave(id, d.id()).campeon().isPresent()) {
                campeon++;
            }
        }
        // Las cuatro cifras en un renglón (cuatro cifras miden unos 420 px, y la tarjeta mide más en la columna de 1100).
        // Un FlowPane aquí partía en dos renglones por su ancho preferido de 400 px: su alto preferido contaba un
        // renglón que no se pinta, y la fila de arriba de la tabla reservaba ese alto como hueco.
        var cifras = new HBox(48, cifra(total, total == 1 ? "división" : "divisiones", true),
                cifra(sorteadas, sorteadas == 1 ? "sorteada" : "sorteadas", false),
                cifra(bloqueadas, bloqueadas == 1 ? "bloqueada" : "bloqueadas", false),
                cifra(campeon, "con campeón", false));
        cifras.setAlignment(Pos.BOTTOM_LEFT);
        cifras.setId("resumen-divisiones");
        cifras.setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
        cifras.setAccessibleText(total + " " + (total == 1 ? "división" : "divisiones") + ", " + sorteadas + " "
                + (sorteadas == 1 ? "sorteada" : "sorteadas") + ", " + bloqueadas + " "
                + (bloqueadas == 1 ? "bloqueada" : "bloqueadas") + ", " + campeon + " con campeón");
        var ver = Ui.secondary("Ver divisiones");
        ver.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); // no se corta en la ventana mínima
        ver.setOnAction(e -> ir.accept(DivisionesScreen.ID));
        var title = new HBox(12, Ui.cardTitle("Divisiones".toUpperCase(Locale.ROOT)), Ui.grow(), ver);
        title.setAlignment(Pos.CENTER_LEFT);
        return tarjeta(title, cifras);
    }

    /** Una cifra del resumen con su texto debajo: número de ancho fijo (v7 §5.4, DSK-099). */
    private static VBox cifra(long n, String texto, boolean grande) {
        var box = new VBox(2, new Cifra(String.valueOf(n), grande ? 44 : 32), Ui.support(texto));
        box.setAlignment(Pos.BOTTOM_LEFT);
        return box;
    }

    /**
     * Una fila de la cartelera a mano (evento anterior), con la misma tabla que un torneo: sus acciones van en el ⋯
     * (solo mientras la pelea está programada) y su detalle, en la columna de rounds y jueces.
     */
    private Node filaCartelera(String id, Fila r, boolean siguiente, Label status, Runnable refresh,
            Runnable renamed) {
        var service = flow.service();
        var meta = FuncionView.detalle(r.rounds(), r.jueces())
                + (r.preparada() ? " · en Jueces: sigue la base hasta el round 1 (sus jueces solo bajan)"
                        : r.cambiada() ? " · propia" : "");
        Node menu = new Region(); // el lugar del ⋯: las filas quedan alineadas
        if (FuncionView.editable(r)) {
            var acciones = new ActionMenu("Más acciones de la pelea " + r.orden());
            acciones.add("Editar esquinas", () -> ask.esquinas(r).ifPresent(v -> act(status, refresh, () -> {
                service.renombrar(id, r.orden(), v[0], v[1]);
                return "Pelea " + r.orden() + ": " + v[0].strip() + " vs " + v[1].strip() + ".";
            })));
            acciones.add("Cambiar rounds y jueces", () -> ask.roundsJueces(r).ifPresent(v -> act(status, refresh, () -> {
                service.cambiar(id, r.orden(), v[0], v[1]);
                return "Pelea " + r.orden() + ": " + FuncionView.detalle(v[0], v[1]) + ".";
            })));
            var up = acciones.add("Subir", () -> act(status, refresh, () -> {
                service.mover(id, r.orden(), r.orden() - 1);
                return "";
            }));
            up.setDisable(r.orden() == 1); // la primera no puede subir
            acciones.add("Bajar", () -> act(status, refresh, () -> {
                service.mover(id, r.orden(), r.orden() + 1);
                return "";
            }));
            acciones.add("Saltar pelea", () -> act(status, refresh, () -> {
                service.saltar(id, r.orden());
                return "Pelea " + r.orden() + " saltada. Queda en la cartelera.";
            }));
            acciones.separator();
            acciones.add("Quitar de la cartelera", () -> act(status, refresh, () -> {
                service.quitar(id, r.orden());
                return "Pelea " + r.orden() + " quitada.";
            }));
            menu = acciones;
        }
        var fila = filaTabla(siguiente, new Label(String.valueOf(r.orden())), Ui.support(meta),
                esquina(r.roja(), true), esquina(r.azul(), false),
                estadoConPunto(FuncionView.estadoDeFila(r.estado()), colorDeFila(r.estado())), menu);
        Motion.lift(fila);
        return fila;
    }

    /** El color del punto de una fila de la cartelera a mano (v7 §5.6). */
    private static String colorDeFila(FuncionService.Estado estado) {
        return switch (estado) {
            case PROGRAMADA -> "blue";
            case EN_CURSO -> "red";
            case SALTADA -> "ambar";
            case CERRADA -> "gris";
        };
    }


    private Node add(String id, Label status, Runnable refresh) {
        var add = Ui.secondary("Agregar pelea");
        add.setOnAction(e -> ask.nuevaPelea().ifPresent(esquinas -> act(status, refresh, () -> {
            flow.service().agregar(id, new Esquinas(esquinas[0], esquinas[1]));
            return "Pelea agregada al final de la cartelera.";
        })));
        add.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        var box = new HBox(12, add);
        box.setAlignment(Pos.BOTTOM_LEFT);
        return box;
    }

    private static String nextStep(String id, List<Fila> rows, boolean conReporte) {
        if (id == null) {
            return "Crea el evento.";
        }
        if (rows.isEmpty()) {
            return "Agrega la primera pelea.";
        }
        if (FuncionView.siguiente(rows).isPresent()) {
            return "Revisa las esquinas e inicia la siguiente pelea.";
        }
        return conReporte && ReporteDelEvento.motivo(rows).isEmpty() ? "Genera el reporte del evento."
                : "No quedan peleas por iniciar.";
    }


    /** "Siguiente pelea: Roja vs Azul", la acción principal del encabezado; sigue los nombres sin rehacerse. */
    private Button startButton(Fila next, Label status, Runnable refresh, StringProperty nextText) {
        nextText.set(FuncionView.siguienteTexto(next));
        var start = Ui.primary(nextText.get());
        start.getStyleClass().add("accion-principal"); // v7 §5.3: la única acción roja de la pantalla
        start.textProperty().bind(nextText);
        // Con nombres largos el texto baja de línea y no empuja al encabezado (el «PASO» y el título se cortarían).
        start.setWrapText(true);
        start.setMaxWidth(360);
        var play = Icons.icon("play", 16);
        play.getStyleClass().add("on-primary");
        start.setGraphic(play);
        start.setOnAction(e -> act(status, refresh, () -> {
            flow.start();
            onStarted.run();
            return "";
        }));
        return start;
    }

    /** Stepper v5 (DESIGN v5 §5.14) con el nombre que dice el lector de pantalla. */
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

    /** Pide los cambios de una pelea desde el menú ⋯. Las pruebas pasan respuestas fijas. */
    public interface Ask {
        /** Rounds y jueces nuevos de {@code fila}; vacío si se cancela. */
        java.util.Optional<int[]> roundsJueces(Fila fila);

        /** Esquinas nuevas de {@code fila} (roja, azul); vacío si se cancela. */
        java.util.Optional<String[]> esquinas(Fila fila);

        /** Esquinas (roja, azul) de una pelea nueva al final de la cartelera; vacío si se cancela. */
        default java.util.Optional<String[]> nuevaPelea() {
            return java.util.Optional.empty();
        }
    }

    /** Los diálogos de la app: esquinas con campos con etiqueta, y rounds y jueces con steppers. */
    public static final Ask DIALOGS = new Ask() {
        @Override
        public java.util.Optional<int[]> roundsJueces(Fila fila) {
            var rounds = stepper(1, 12, fila.rounds(), "Rounds de la pelea " + fila.orden());
            var judges = stepper(1, 5, fila.jueces(), "Jueces de la pelea " + fila.orden());
            var aceptado = new Modal("Cambiar rounds y jueces", contenido(fila,
                    new HBox(24, Ui.field("Rounds", rounds), Ui.field("Jueces", judges))), "Guardar").mostrar();
            return aceptado ? java.util.Optional.of(new int[] {rounds.getValue(), judges.getValue()})
                    : java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<String[]> esquinas(Fila fila) {
            var red = new TextField(fila.roja());
            var blue = new TextField(fila.azul());
            var aceptado = new Modal("Editar esquinas", contenido(fila, new VBox(12,
                    Ui.field("Esquina roja", "Ej. Ana Pérez", red), Ui.field("Esquina azul", "Ej. Bea Ruiz", blue))),
                    "Guardar").mostrar();
            return aceptado ? java.util.Optional.of(new String[] {red.getText(), blue.getText()})
                    : java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<String[]> nuevaPelea() {
            var red = new TextField();
            var blue = new TextField();
            var aceptado = new Modal("Agregar pelea", new VBox(12,
                    Ui.field("Esquina roja", "Ej. Ana Pérez", red), Ui.field("Esquina azul", "Ej. Bea Ruiz", blue)),
                    "Agregar").mostrar();
            return aceptado ? java.util.Optional.of(new String[] {red.getText(), blue.getText()})
                    : java.util.Optional.empty();
        }

        /** El encabezado de la pelea y el formulario, en un modal (DESIGN §5.10). */
        private Node contenido(Fila fila, Node formulario) {
            return new VBox(16, Ui.body("Pelea " + fila.orden() + ": " + fila.roja() + " vs " + fila.azul()),
                    formulario);
        }
    };

    /** Ejecuta un cambio; muestra el mensaje o el error y vuelve a leer la cartelera guardada. */
    private static void act(Label status, Runnable refresh, java.util.function.Supplier<String> change) {
        try {
            status.setText(change.get());
        } catch (RuntimeException ex) {
            status.setText(ex.getMessage());
        }
        refresh.run();
    }
}
