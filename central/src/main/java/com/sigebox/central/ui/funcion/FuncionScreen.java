package com.sigebox.central.ui.funcion;

import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.FuncionService.Fila;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.result.ReporteDelEvento;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Motion;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Stepper;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.ui.torneo.ConcentradoScreen;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.SesionesScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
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
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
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
        var screen = new FuncionScreen(flow, onStarted, DIALOGS, reporte);
        screen.torneo = torneo;
        screen.ir = ir;
        screens.register(ID, "Evento", screen::build);
    }

    Node build() {
        var status = Ui.support("");
        var body = new VBox(16);
        var next = Ui.next("Crea el evento.");
        // DESIGN v5 §5.12: encabezado con el evento como contexto y la siguiente pelea como acción principal.
        var header = new PageHeader("Evento");
        var root = new VBox(16, header, next, body, status);
        root.getStyleClass().add("evento-v5");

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
                    : "");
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

        var list = new VBox(8);
        for (var r : rows) {
            list.getChildren().add(row(id, r, status, refresh, renamed));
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
        var cartelera = Ui.card(title, list, add(id, status, refresh));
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
        var base = Ui.card(Ui.cardTitle("Base del evento"),
                new HBox(24, limited("Rounds por pelea", baseRounds, 1, 12), limited("Jueces por pelea", baseJudges, 1, 5)),
                Ui.support("Cambiar la base cambia todas las peleas que no han empezado; las demás quedan igual."));
        base.setSpacing(8);
        return base;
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
            var icono = Icons.icon("arrow-up", 16);
            icono.getStyleClass().add("on-primary");
            subir.setGraphic(icono);
            subir.setOnAction(e -> ir.accept(ConcentradoScreen.ID));
            subir.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); // en ventana angosta no se corta
            header.action(subir);
            Ui.next(next, subido ? "Revisa el concentrado y crea las divisiones."
                    : "Sube el concentrado: las peleas salen de sus llaves.");
            var vacio = Ui.card(Ui.cardTitle("Torneo"),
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
        var cards = new VBox(16);
        siguiente.ifPresent(p -> cards.getChildren().add(siguienteCard(p, f, status, refresh)));
        sesionCard(peleas, enVivo, siguiente).ifPresent(cards.getChildren()::add);
        cards.getChildren().addAll(resumenCard(id, divisiones), base);
        return cards;
    }

    /** «Pelea N del evento»: esquinas, división, rounds y jueces, y «Iniciar pelea N» o «Capturar en papel». */
    private Node siguienteCard(PeleasDelEvento.PeleaDelEvento pelea, FuncionService.Funcion f, Label status,
            Runnable refresh) {
        var red = new HBox(8, Ui.cornerDot(true), Ui.body(pelea.roja().nombre()), club(pelea.roja()));
        red.setAlignment(Pos.CENTER_LEFT);
        red.setAccessibleText("Esquina roja, " + pelea.roja().nombre());
        var blue = new HBox(8, Ui.cornerDot(false), Ui.body(pelea.azul().nombre()), club(pelea.azul()));
        blue.setAlignment(Pos.CENTER_LEFT);
        blue.setAccessibleText("Esquina azul, " + pelea.azul().nombre());
        var start = Ui.primary("Iniciar pelea " + pelea.numero());
        var play = Icons.icon("play", 16);
        play.getStyleClass().add("on-primary");
        start.setGraphic(play);
        start.setOnAction(e -> act(status, refresh, () -> {
            flow.start();
            onStarted.run();
            return "";
        }));
        var papel = Ui.secondary("Capturar en papel");
        papel.setOnAction(e -> ir.accept(SesionesScreen.ID));
        start.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        papel.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        // En una ventana angosta los botones bajan de línea en vez de cortarse.
        var actions = new javafx.scene.layout.FlowPane(12, 12, start, papel);
        actions.setAlignment(Pos.CENTER_LEFT);
        var division = pelea.division() == null ? "" : TorneoQuery.titulo(pelea.division()) + " · ";
        var card = Ui.card(Ui.cardTitle("Pelea " + pelea.numero() + " del evento"), red, blue,
                Ui.support(division + FuncionView.detalle(f.baseRounds(), f.baseJueces())
                        + ". Los jueces de la misma división pasan solos; al cambiar de división, se unen de nuevo."),
                actions);
        card.setSpacing(8);
        return card;
    }

    private static Label club(SesionService.Esquina e) {
        var l = Ui.support(e.club() == null || e.club().isBlank() ? "" : e.club());
        l.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        return l;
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
        ver.setOnAction(e -> ir.accept(SesionesScreen.ID));
        var title = new HBox(12, Ui.cardTitle("Sesión " + numero), Ui.grow(), ver);
        title.setAlignment(Pos.CENTER_LEFT);
        var lineas = new VBox(4, Ui.body(texto));
        enVivo.ifPresent(p -> lineas.getChildren().add(Ui.support("Pelea " + p.numero() + " en vivo.")));
        var card = Ui.card(title, lineas, avance);
        card.setSpacing(8);
        return Optional.of(card);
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
        var cifras = new javafx.scene.layout.FlowPane(48, 12, cifra(total, total == 1 ? "división" : "divisiones", true),
                cifra(sorteadas, sorteadas == 1 ? "sorteada" : "sorteadas", false),
                cifra(bloqueadas, bloqueadas == 1 ? "bloqueada" : "bloqueadas", false),
                cifra(campeon, "con campeón", false));
        cifras.setAlignment(Pos.BOTTOM_LEFT);
        cifras.setRowValignment(javafx.geometry.VPos.BOTTOM);
        cifras.setId("resumen-divisiones");
        cifras.setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
        cifras.setAccessibleText(total + " " + (total == 1 ? "división" : "divisiones") + ", " + sorteadas + " "
                + (sorteadas == 1 ? "sorteada" : "sorteadas") + ", " + bloqueadas + " "
                + (bloqueadas == 1 ? "bloqueada" : "bloqueadas") + ", " + campeon + " con campeón");
        var ver = Ui.secondary("Ver divisiones");
        ver.setOnAction(e -> ir.accept(DivisionesScreen.ID));
        var title = new HBox(12, Ui.cardTitle("Divisiones"), Ui.grow(), ver);
        title.setAlignment(Pos.CENTER_LEFT);
        var card = Ui.card(title, cifras);
        card.setSpacing(12);
        return card;
    }

    /** Una cifra del resumen con su texto debajo (como las de Concentrado, DESIGN §7.7). */
    private static VBox cifra(long n, String texto, boolean grande) {
        var num = grande ? Ui.statBig(String.valueOf(n)) : Ui.numeral(String.valueOf(n), "neutral");
        if (!grande) {
            num.setStyle("-fx-font-size: 32px;");
        }
        var box = new VBox(0, num, Ui.support(texto));
        box.setAlignment(Pos.BOTTOM_LEFT);
        return box;
    }

    private Node row(String id, Fila r, Label status, Runnable refresh, Runnable renamed) {
        var service = flow.service();
        var number = Ui.numeral(String.valueOf(r.orden()), "neutral");
        number.setMinWidth(36);
        HBox names = fixedNames(r); // DESIGN v5 §5.15: una línea; los nombres se editan desde el menú ⋯
        names.setMinWidth(380);
        names.setPrefWidth(380);

        // DESIGN v5 §5.15: una línea por pelea; el estado como chip y las acciones en el menú ⋯.
        var chip = Ui.chip(FuncionView.estado(r.estado()), chipVariant(r), null);
        chip.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        var meta = Ui.support(FuncionView.detalle(r.rounds(), r.jueces())
                + (r.preparada() ? " · en Jueces: sigue la base hasta el round 1 (sus jueces solo bajan)"
                        : r.cambiada() ? " · propia" : ""));
        meta.setMinWidth(150);
        meta.setWrapText(true);

        var row = new HBox(16, number, names, meta, Ui.grow(), chip);
        row.setMinHeight(56);
        row.getStyleClass().add("cartelera-row");
        row.setAlignment(Pos.CENTER_LEFT);
        if (FuncionView.editable(r)) {
            var menu = new ActionMenu("Más acciones de la pelea " + r.orden());
            menu.add("Editar esquinas", () -> ask.esquinas(r).ifPresent(v -> act(status, refresh, () -> {
                service.renombrar(id, r.orden(), v[0], v[1]);
                return "Pelea " + r.orden() + ": " + v[0].strip() + " vs " + v[1].strip() + ".";
            })));
            menu.add("Cambiar rounds y jueces", () -> ask.roundsJueces(r).ifPresent(v -> act(status, refresh, () -> {
                service.cambiar(id, r.orden(), v[0], v[1]);
                return "Pelea " + r.orden() + ": " + FuncionView.detalle(v[0], v[1]) + ".";
            })));
            var up = menu.add("Subir", () -> act(status, refresh, () -> {
                service.mover(id, r.orden(), r.orden() - 1);
                return "";
            }));
            up.setDisable(r.orden() == 1); // la primera no puede subir
            menu.add("Bajar", () -> act(status, refresh, () -> {
                service.mover(id, r.orden(), r.orden() + 1);
                return "";
            }));
            menu.add("Saltar pelea", () -> act(status, refresh, () -> {
                service.saltar(id, r.orden());
                return "Pelea " + r.orden() + " saltada. Queda en la cartelera.";
            }));
            menu.separator();
            menu.add("Quitar de la cartelera", () -> act(status, refresh, () -> {
                service.quitar(id, r.orden());
                return "Pelea " + r.orden() + " quitada.";
            }));
            row.getChildren().add(menu);
        } else {
            var slot = new javafx.scene.layout.Region(); // el lugar del ⋯: los chips quedan alineados
            slot.setMinWidth(36);
            row.getChildren().add(slot);
        }
        Motion.lift(row);
        return row;
    }

    /** Chip del estado de una fila: cerrada en verde, en curso en dorado, las demás neutras. */
    private static String chipVariant(Fila r) {
        return switch (r.estado()) {
            case CERRADA -> "success";
            case EN_CURSO -> "pending";
            default -> "neutral";
        };
    }

    private static HBox fixedNames(Fila r) {
        var box = new HBox(8, Ui.cornerDot(true), Ui.body(r.roja()), Ui.support("vs"), Ui.cornerDot(false),
                Ui.body(r.azul()));
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }


    private Node add(String id, Label status, Runnable refresh) {
        var red = new TextField();
        var blue = new TextField();
        var add = Ui.secondary("Agregar pelea");
        Runnable go = () -> act(status, refresh, () -> {
            flow.service().agregar(id, new Esquinas(red.getText(), blue.getText()));
            return "Pelea agregada al final de la cartelera.";
        });
        add.setOnAction(e -> go.run());
        blue.setOnAction(e -> go.run());
        var redField = cornerField(true, "Esquina roja", "Ej. Ana Pérez", red);
        var blueField = cornerField(false, "Esquina azul", "Ej. Bea Ruiz", blue);
        HBox.setHgrow(redField, Priority.ALWAYS);
        HBox.setHgrow(blueField, Priority.ALWAYS);
        // Spec 005: el botón va primero, para que se lea "Agregar pelea: roja, azul".
        add.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        var box = new HBox(12, add, redField, blueField);
        box.setAlignment(Pos.BOTTOM_LEFT);
        return box;
    }

    /** Campo de una esquina con el punto de su color a la izquierda; la etiqueta queda en el campo mismo. */
    private static HBox cornerField(boolean isRed, String label, String example, TextField input) {
        var field = Ui.field(label, example, input);
        HBox.setHgrow(field, Priority.ALWAYS);
        var dot = Ui.cornerDot(isRed);
        var box = new HBox(8, dot, field);
        box.setAlignment(Pos.BOTTOM_LEFT);
        HBox.setMargin(dot, new javafx.geometry.Insets(0, 0, 17, 0)); // a media altura del campo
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
        start.textProperty().bind(nextText);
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
    }

    /** Los diálogos de la app: esquinas con campos con etiqueta, y rounds y jueces con steppers. */
    public static final Ask DIALOGS = new Ask() {
        @Override
        public java.util.Optional<int[]> roundsJueces(Fila fila) {
            var rounds = stepper(1, 12, fila.rounds(), "Rounds de la pelea " + fila.orden());
            var judges = stepper(1, 5, fila.jueces(), "Jueces de la pelea " + fila.orden());
            var save = new javafx.scene.control.ButtonType("Guardar",
                    javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
            var dialog = dialog("Cambiar rounds y jueces", fila, save,
                    new HBox(24, Ui.field("Rounds", rounds), Ui.field("Jueces", judges)));
            return dialog.showAndWait().filter(save::equals)
                    .map(b -> new int[] {rounds.getValue(), judges.getValue()});
        }

        @Override
        public java.util.Optional<String[]> esquinas(Fila fila) {
            var red = new TextField(fila.roja());
            var blue = new TextField(fila.azul());
            var save = new javafx.scene.control.ButtonType("Guardar",
                    javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
            var dialog = dialog("Editar esquinas", fila, save, new VBox(12,
                    Ui.field("Esquina roja", "Ej. Ana Pérez", red), Ui.field("Esquina azul", "Ej. Bea Ruiz", blue)));
            return dialog.showAndWait().filter(save::equals).map(b -> new String[] {red.getText(), blue.getText()});
        }

        private javafx.scene.control.Dialog<javafx.scene.control.ButtonType> dialog(String title, Fila fila,
                javafx.scene.control.ButtonType save, Node content) {
            var dialog = Theme.dialog(new javafx.scene.control.Dialog<javafx.scene.control.ButtonType>());
            dialog.setTitle(title);
            dialog.setHeaderText("Pelea " + fila.orden() + ": " + fila.roja() + " vs " + fila.azul());
            dialog.getDialogPane().getButtonTypes().addAll(javafx.scene.control.ButtonType.CANCEL, save);
            dialog.getDialogPane().setContent(content);
            return dialog;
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
