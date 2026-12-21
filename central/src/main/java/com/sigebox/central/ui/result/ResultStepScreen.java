package com.sigebox.central.ui.result;

import com.sigebox.central.export.ExportService;
import com.sigebox.central.export.ResultSheet;
import com.sigebox.central.service.FuncionService.Fila;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.ui.Labels;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionView;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.Descuento;
import com.sigebox.core.model.Pelea;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Paso "Resultado": los puntos de cada juez con sus descuentos, sin ganador ni decisión, y "Cerrar
 * pelea" en cuanto llegan las tarjetas finales; el ganador se ve al cerrar, en PDF y CSV (DESIGN v3
 * §7.4). Se actualiza sola mientras está en pantalla.
 */
public final class ResultStepScreen {

    public static final String ID = "resultado";

    /** Cada cuánto se relee: un {@code ACK} o un descuento se ve en menos de 1 s. */
    private static final Duration REFRESH = Duration.millis(500);

    private ResultStepScreen() {
    }

    public static void register(Screens<Node> screens, ResultService service, ExportService export,
            Supplier<String> fightId) {
        register(screens, service, export, fightId, Optional::empty, () -> { });
    }

    /**
     * Con una función en curso: tras cerrar la pelea ofrece "Siguiente pelea: Roja vs Azul" ({@code next} la
     * da, {@code startNext} la inicia y lleva a emparejar jueces).
     */
    public static void register(Screens<Node> screens, ResultService service, ExportService export,
            Supplier<String> fightId, Supplier<Optional<Fila>> next, Runnable startNext) {
        register(screens, service, export, fightId, next, startNext, f -> null);
    }

    /** {@code numero} da el número de la pelea en su evento (null si no tiene): "Cerrar pelea 3" al confirmar. */
    public static void register(Screens<Node> screens, ResultService service, ExportService export,
            Supplier<String> fightId, Supplier<Optional<Fila>> next, Runnable startNext,
            Function<String, Integer> numero) {
        register(screens, service, export, fightId, next, startNext, numero, null);
    }

    /**
     * Con {@code reporte}: «Reporte del evento» como acción principal cuando todas las peleas del evento están
     * cerradas o saltadas; antes, deshabilitado con su motivo (DSK-070). Null: sin reporte.
     */
    public static void register(Screens<Node> screens, ResultService service, ExportService export,
            Supplier<String> fightId, Supplier<Optional<Fila>> next, Runnable startNext,
            Function<String, Integer> numero, ReporteDelEvento reporte) {
        screens.register(ID, "Resultado", () -> build(service, fightId, next, startNext,
                (node, sheet) -> ResultScreen.show(node.getScene().getWindow(), sheet, export), numero, DIALOGS,
                reporte));
    }

    /**
     * Resultado de la app con las peleas del evento (DSK-091, spec 012 §D): «Cerrar pelea N» y el encabezado usan el
     * número de pelea del evento; tras cerrar ofrece «Iniciar pelea N» ({@code startNext}, que crea la pelea por el
     * camino de {@link FuncionFlow#start}) o «Capturar en papel» ({@code alPapel}, a Sesiones); con todas resueltas,
     * «Reporte del evento» ({@code alEvento}). Un evento anterior sigue con su cartelera a mano.
     */
    public static void register(Screens<Node> screens, ResultService service, ExportService export,
            Supplier<String> fightId, FuncionFlow flow, Runnable startNext, Runnable alPapel, Runnable alEvento,
            ReporteDelEvento reporte) {
        screens.register(ID, "Resultado", () -> build(service, fightId, flow::peek, startNext,
                (node, sheet) -> ResultScreen.show(node.getScene().getWindow(), sheet, export),
                numero(() -> flow.funcionId().map(flow.service()::cartelera).orElse(List.of())), DIALOGS, reporte,
                DesempatePanel.DIALOGO, new Torneo(flow, alPapel, alEvento)));
    }

    /** El número de una pelea es su orden en la cartelera del evento; null si no está en ella. */
    public static Function<String, Integer> numero(Supplier<List<Fila>> cartelera) {
        return f -> cartelera.get().stream().filter(r -> f.equals(r.peleaId())).map(Fila::orden).findFirst()
                .orElse(null);
    }

    /** Lo que se sella al cerrar; {@code numero} es null si la pelea no va en un evento. */
    record Sellado(Integer numero, Pelea pelea, List<Integer> firmadas, List<Descuento> descuentos) {}

    /** Confirma el cierre; las pruebas pasan una respuesta fija. */
    @FunctionalInterface
    interface Ask {
        boolean confirma(Window owner, Sellado sellado);
    }

    /** El diálogo de la app: una ventana modal con {@link #confirmacion}; cerrarla es "Seguir revisando". */
    static final Ask DIALOGS = (owner, sellado) -> {
        var stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Cerrar pelea");
        boolean[] cerrar = new boolean[1];
        var content = confirmacion(sellado, () -> {
            cerrar[0] = true;
            stage.close();
        }, stage::close);
        content.setPadding(new Insets(24));
        var scene = new Scene(content);
        Theme.apply(scene);
        stage.setScene(scene);
        stage.showAndWait();
        return cerrar[0];
    };

    /**
     * Lo que muestra la confirmación: pelea, esquinas, tarjetas finales firmadas y descuentos vigentes, sin ganador,
     * decisión ni totales. Ningún botón es el predeterminado y el foco empieza en "Seguir revisando".
     */
    static VBox confirmacion(Sellado sellado, Runnable cerrar, Runnable seguir) {
        var numero = sellado.numero() == null ? "" : " " + sellado.numero();
        var red = new HBox(8, Ui.cornerDot(true), Ui.body(sellado.pelea().esquinaRoja()));
        red.setAlignment(Pos.CENTER_LEFT);
        var blue = new HBox(8, Ui.cornerDot(false), Ui.body(sellado.pelea().esquinaAzul()));
        blue.setAlignment(Pos.CENTER_LEFT);
        var descuentos = sellado.descuentos().stream()
                .map(d -> "R" + d.round() + " " + Labels.of(d.esquina()) + " −" + d.puntos())
                .collect(Collectors.joining(", "));
        var stay = Ui.secondary("Seguir revisando");
        stay.setId("seguir-revisando");
        stay.setCancelButton(true);
        stay.setOnAction(e -> seguir.run());
        stay.sceneProperty().addListener((obs, old, scene) -> {
            if (scene != null) {
                stay.requestFocus();
            }
        });
        var close = Ui.primary("Cerrar pelea" + numero);
        close.setId("confirmar-cierre");
        close.setOnAction(e -> cerrar.run());
        var actions = new HBox(12, stay, close);
        actions.setAlignment(Pos.CENTER_RIGHT);
        VBox.setMargin(actions, new Insets(12, 0, 0, 0));
        var content = new VBox(12, Ui.cardTitle("¿Cerrar la pelea" + numero + "?"), red, blue,
                Ui.support("Tarjetas finales firmadas: "
                        + (sellado.firmadas().isEmpty() ? "ninguna" : seats(sellado.firmadas())) + "."),
                Ui.support("Descuentos vigentes: " + (descuentos.isEmpty() ? "ninguno" : descuentos) + "."),
                Ui.body("Se sella tal como está. Después no se puede cambiar."), actions);
        content.setStyle("-fx-background-color: -sg-surface-2;"); // confirmaciones sobre surface_2 (DESIGN §5.10)
        return content;
    }

    /** {@code show} recibe la hoja de la pelea recién cerrada. */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> show) {
        return build(service, fightId, next, startNext, show, f -> null, DIALOGS);
    }

    /** {@code numero} da el número de la pelea en su evento (null si no tiene) y {@code ask} confirma el cierre. */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> show, Function<String, Integer> numero, Ask ask) {
        return build(service, fightId, next, startNext, show, numero, ask, null);
    }

    /**
     * Con {@code reporte} (null: sin reporte). El reporte aparece solo si hay evento y la pelea activa es de su
     * cartelera (o no hay pelea activa): una pelea suelta no lo muestra.
     */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> show, Function<String, Integer> numero, Ask ask,
            ReporteDelEvento reporte) {
        return build(service, fightId, next, startNext, show, numero, ask, reporte, DesempatePanel.DIALOGO);
    }

    /** Con {@code confirma} para las acciones del desempate (DSK-072); las pruebas pasan una respuesta fija. */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> show, Function<String, Integer> numero, Ask ask,
            ReporteDelEvento reporte, DesempatePanel.Confirma confirma) {
        return build(service, fightId, next, startNext, show, numero, ask, reporte, confirma, null);
    }

    /**
     * Las peleas del torneo (DSK-091, spec 012 §D): el flujo del evento y a dónde van «Capturar en papel» (Sesiones)
     * y «Reporte del evento» (Evento). Con un evento anterior ({@code flow.esTorneo()} falso) todo sigue con la
     * cartelera a mano.
     */
    record Torneo(FuncionFlow flow, Runnable alPapel, Runnable alEvento) {}

    /** Con {@code torneo} (null: solo la cartelera a mano). */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> show, Function<String, Integer> numero, Ask ask,
            ReporteDelEvento reporte, DesempatePanel.Confirma confirma, Torneo torneo) {
        var status = Ui.support("");
        var flow = torneo == null ? null : torneo.flow();
        var card = Ui.card();
        card.setMaxWidth(860);
        var nextLine = Ui.next("Ve a Evento para ver cómo va.");
        var header = new com.sigebox.central.ui.theme.PageHeader("Resultado"); // DESIGN v5 §5.12
        var reportSlot = new VBox(); // «Reporte del evento» deshabilitado con su motivo, debajo de la tarjeta
        reportSlot.setMaxWidth(860); // alineado con la tarjeta
        var root = new VBox(16, header, nextLine, card, reportSlot, status);

        // Solo se reconstruye si cambió lo que se ve: así el botón sigue pulsable entre lecturas.
        String[] shown = new String[1];
        Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            var f = fightId.get();
            boolean deTorneo = flow != null && flow.esTorneo();
            var evento = deTorneo ? eventoDelTorneo(flow, f) : evento(reporte, f);
            boolean listo = evento.isPresent() && evento.get().motivo().isEmpty();
            Function<String, Integer> numeroDe = id -> deTorneo ? flow.numero(id).orElse(null) : numero.apply(id);
            Runnable drawReport = () -> {
                header.action(null);
                reportSlot.getChildren().clear();
                evento.ifPresent(e -> {
                    if (deTorneo) {
                        var accion = reporteDelTorneo(e, torneo.alEvento());
                        if (accion.listo()) {
                            header.action(accion.boton());
                        } else {
                            reportSlot.getChildren().setAll(accion.fila());
                        }
                        return;
                    }
                    var accion = reporte.accion(e.funcionId(), status);
                    if (accion.listo()) {
                        header.action(accion.boton());
                    } else {
                        reportSlot.getChildren().setAll(accion.fila());
                    }
                });
            };
            if (f == null) {
                var siguientePelea = deTorneo ? flow.siguientePelea() : Optional.<PeleasDelEvento.PeleaDelEvento>empty();
                if (deTorneo) {
                    // Spec 012 §D: la siguiente pelea es la del evento (en el orden de las sesiones), no la cartelera.
                    if (!changed(shown, "torneo " + siguientePelea.map(p -> p.numero() + "/" + p.combateId())
                            + " " + evento)) {
                        return;
                    }
                    drawReport.run();
                    card.getChildren().clear();
                    if (siguientePelea.isPresent()) {
                        Ui.next(nextLine, "Inicia la siguiente pelea o captúrala en papel.");
                        card.getChildren().addAll(
                                siguienteDelEvento(flow, siguientePelea.get(), startNext, torneo.alPapel(), status));
                        return;
                    }
                    Ui.next(nextLine, listo ? "Genera el reporte del evento." : "Ve a Evento para ver cómo va.");
                    card.getChildren().addAll(Ui.cardTitle("Sin pelea activa"),
                            Ui.support("El resultado de cada pelea se abre al cerrarla."));
                    return;
                }
                var following = next.get();
                if (!changed(shown, "sin pelea " + following + " " + evento)) {
                    return;
                }
                drawReport.run();
                card.getChildren().clear();
                if (following.isPresent()) {
                    Ui.next(nextLine, "Inicia la siguiente pelea.");
                    card.getChildren().addAll(nextFight(following.get(), startNext, status));
                    return;
                }
                Ui.next(nextLine, listo ? "Genera el reporte del evento." : "Ve a Evento para ver cómo va.");
                card.getChildren().addAll(Ui.cardTitle("Sin pelea activa"),
                        Ui.support("El resultado de cada pelea se abre al cerrarla."));
                return;
            }
            boolean ended = service.ended(f);
            boolean closed = service.stored(f).isPresent();
            boolean canClose = service.canClose(f);
            var missing = service.missingFinalCards(f);
            var sheet = service.scoreSheet(f);
            var numeroPelea = numeroDe.apply(f);
            sheet.ifPresent(s -> {
                header.fight(s.pelea().esquinaRoja(), s.pelea().esquinaAzul());
                if (deTorneo && numeroPelea != null) { // spec 012 §D: el encabezado dice la pelea del evento
                    header.context("Pelea " + numeroPelea + " · " + s.pelea().esquinaRoja() + " vs "
                            + s.pelea().esquinaAzul());
                }
            });
            boolean desempate = !closed && DesempatePanel.pendiente(service, f);
            if (!changed(shown, String.join("|", f, String.valueOf(ended), String.valueOf(closed),
                    String.valueOf(canClose), missing.toString(), sheet.map(ResultStepScreen::scores).orElse(""),
                    evento.toString(), String.valueOf(numeroPelea),
                    desempate ? DesempatePanel.estado(service, f) : ""))) {
                return;
            }
            drawReport.run();
            card.getChildren().clear();
            Ui.next(nextLine, !ended ? "Termina la pelea en En vivo."
                    : closed ? (listo ? "Genera el reporte del evento." : "Sigue con la siguiente pelea en Evento.")
                    : canClose ? "Cierra la pelea."
                    : missing.isEmpty() ? "Falta el desempate: los jueces deben elegir ganador."
                    : "Espera las tarjetas finales de los jueces.");
            if (!ended) {
                card.getChildren().addAll(Ui.cardTitle("Pelea en curso"),
                        Ui.support("Los puntos aparecen cuando termine la pelea."));
                return;
            }
            card.getChildren().add(Ui.cardTitle(closed ? "Pelea cerrada"
                    : canClose ? "Listo para cerrar" : missing.isEmpty() ? "Falta el desempate"
                    : "Esperando tarjetas finales"));
            card.getChildren().add(sheet.<Node>map(ResultTable::of)
                    .orElseGet(() -> Ui.support("Falta la tarjeta de algún round: los puntos aparecen al llegar.")));
            if (closed) {
                // DSK-053: el resultado cerrado se vuelve a abrir para exportarlo cuando haga falta.
                // Con el evento completo, lo principal es el reporte del evento (DSK-070).
                var view = listo ? Ui.secondary("Ver resultado") : Ui.primary("Ver resultado");
                view.setId("ver-resultado");
                view.setOnAction(e -> {
                    try {
                        show.accept(root, service.sheet(f));
                    } catch (RuntimeException ex) {
                        status.setText(ex.getMessage());
                    }
                });
                card.getChildren().add(view);
                return;
            }
            if (desempate) {
                // DSK-072: con la suma empatada va el desempate en lugar de «Cerrar pelea» hasta que haya ganador.
                card.getChildren().add(DesempatePanel.of(service, f, sheet.map(s -> s.pelea().jueces()).orElse(0),
                        confirma, status, refresh[0]));
                return;
            }
            var close = Ui.primary(deTorneo && numeroPelea != null ? "Cerrar pelea " + numeroPelea : "Cerrar pelea");
            close.setId("cerrar-pelea");
            close.setDisable(!canClose);
            close.setOnAction(e -> {
                try {
                    var hoja = service.sheet(f);
                    var faltan = service.missingFinalCards(f);
                    var firmadas = IntStream.rangeClosed(1, hoja.pelea().jueces()).boxed()
                            .filter(seat -> !faltan.contains(seat)).toList();
                    var owner = root.getScene() == null ? null : root.getScene().getWindow();
                    if (!ask.confirma(owner, new Sellado(numeroDe.apply(f), hoja.pelea(), firmadas, hoja.descuentos()))) {
                        return;
                    }
                    service.close(f);
                    show.accept(root, service.sheet(f));
                    status.setText("Pelea cerrada.");
                } catch (RuntimeException ex) {
                    status.setText(ex.getMessage());
                }
                refresh[0].run();
            });
            card.getChildren().addAll(close, Ui.why(motivoSinCerrar(canClose, missing), close));
        };
        refresh[0].run();

        var timer = new Timeline(new KeyFrame(REFRESH, e -> {
            try {
                refresh[0].run();
            } catch (RuntimeException ex) {
                status.setText(ex.getMessage());
            }
        }));
        timer.setCycleCount(Animation.INDEFINITE);
        root.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                timer.stop();
            } else {
                timer.play();
            }
        });
        return root;
    }

    /** El evento del reporte y su motivo (vacío si está listo). */
    private record Evento(String funcionId, String motivo) {}

    /** El evento cuyo reporte se ofrece: ninguno sin reporte, sin evento o si la pelea activa no es de su cartelera. */
    private static Optional<Evento> evento(ReporteDelEvento reporte, String fightId) {
        if (reporte == null) {
            return Optional.empty();
        }
        var id = reporte.funcionId();
        if (id.isEmpty()) {
            return Optional.empty();
        }
        var rows = reporte.cartelera();
        if (fightId != null && rows.stream().noneMatch(r -> fightId.equals(r.peleaId()))) {
            return Optional.empty();
        }
        return Optional.of(new Evento(id.get(), ReporteDelEvento.motivo(rows)));
    }

    /**
     * El evento del torneo para el reporte: sin pelea activa o con una pelea de sus combates (una pelea suelta no
     * lo muestra). El motivo cuenta las peleas del evento sin resultado.
     */
    private static Optional<Evento> eventoDelTorneo(FuncionFlow flow, String fightId) {
        var id = flow.funcionId();
        if (id.isEmpty() || fightId != null && flow.numero(fightId).isEmpty()) {
            return Optional.empty();
        }
        int faltan = flow.faltan();
        return Optional.of(new Evento(id.get(), faltan == 0 ? "" : faltan == 1 ? "Falta 1 pelea por cerrar"
                : "Faltan " + faltan + " peleas por cerrar"));
    }

    /**
     * «Reporte del evento» de un torneo: principal con todas las peleas resueltas; si no, deshabilitado con su
     * motivo. Se abre en Evento, donde está el reporte con sus formatos.
     */
    private static ReporteDelEvento.Accion reporteDelTorneo(Evento evento, Runnable alEvento) {
        boolean listo = evento.motivo().isEmpty();
        var boton = listo ? Ui.primary(ReporteDelEvento.TEXTO) : Ui.secondary(ReporteDelEvento.TEXTO);
        boton.setId("reporte-evento");
        if (listo) {
            var icon = Icons.icon("file-text", 16);
            icon.getStyleClass().add("on-primary");
            boton.setGraphic(icon);
        }
        boton.setDisable(!listo);
        boton.setOnAction(e -> alEvento.run());
        return new ReporteDelEvento.Accion(boton, Ui.why(evento.motivo(), boton), listo);
    }

    private static boolean changed(String[] shown, String key) {
        if (key.equals(shown[0])) {
            return false;
        }
        shown[0] = key;
        return true;
    }

    private static String scores(ResultSheet sheet) {
        return sheet.rows() + " " + sheet.descuentos();
    }

    /** Tarjeta de la siguiente pelea del evento: esquinas, rounds, jueces y el botón que la inicia. */
    static List<Node> nextFight(Fila fila, Runnable startNext, Label status) {
        var red = new HBox(8, Ui.cornerDot(true), Ui.body(fila.roja()));
        red.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        var blue = new HBox(8, Ui.cornerDot(false), Ui.body(fila.azul()));
        blue.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        var start = Ui.primary(FuncionView.siguienteTexto(fila));
        start.setOnAction(e -> {
            try {
                startNext.run();
            } catch (RuntimeException ex) {
                status.setText(ex.getMessage());
            }
        });
        return List.of(Ui.cardTitle("Pelea " + fila.orden() + " del evento"), red, blue,
                Ui.support(FuncionView.detalle(fila.rounds(), fila.jueces())
                        + ". Los jueces conectados pasan solos; solo los lugares nuevos usan QR."), start);
    }

    /**
     * Tarjeta de la siguiente pelea del evento (spec 012 §D): su número, división, esquinas, rounds y jueces, y las dos
     * maneras de resolverla: «Iniciar pelea N» (en vivo) o «Capturar en papel» (Sesiones).
     */
    static List<Node> siguienteDelEvento(FuncionFlow flow, PeleasDelEvento.PeleaDelEvento pelea, Runnable startNext,
            Runnable alPapel, Label status) {
        var red = new HBox(8, Ui.cornerDot(true), Ui.body(pelea.roja().nombre()));
        red.setAlignment(Pos.CENTER_LEFT);
        var blue = new HBox(8, Ui.cornerDot(false), Ui.body(pelea.azul().nombre()));
        blue.setAlignment(Pos.CENTER_LEFT);
        var base = flow.funcionId().map(flow.service()::funcion);
        var detalle = base.map(b -> FuncionView.detalle(b.baseRounds(), b.baseJueces()) + ". ").orElse("");
        var start = Ui.primary("Iniciar pelea " + pelea.numero());
        start.setId("iniciar-pelea");
        start.setOnAction(e -> {
            try {
                startNext.run();
            } catch (RuntimeException ex) {
                status.setText(ex.getMessage());
            }
        });
        var papel = Ui.secondary("Capturar en papel");
        papel.setId("capturar-en-papel");
        papel.setOnAction(e -> alPapel.run());
        var actions = new HBox(12, start, papel);
        actions.setAlignment(Pos.CENTER_LEFT);
        return List.of(Ui.cardTitle("Pelea " + pelea.numero() + " del evento"), red, blue,
                Ui.support(pelea.division().nombre() + ". " + detalle
                        + "Los jueces de la misma división pasan solos; al cambiar de división, se unen de nuevo."),
                actions);
    }

    /**
     * Por qué «Cerrar pelea» está deshabilitado. Con todas las tarjetas finales y sin poder cerrar falta el ganador
     * del desempate (spec 010; el flujo para pedirlo es de DSK-072).
     */
    static String motivoSinCerrar(boolean canClose, List<Integer> missing) {
        if (canClose) {
            return "";
        }
        return missing.isEmpty() ? "Falta el desempate." : "Aún sin tarjeta final: " + seats(missing) + ".";
    }

    /** "Juez 1, 2 y 3". */
    static String seats(List<Integer> seats) {
        var names = seats.stream().map(String::valueOf).toList();
        var joined = names.size() == 1 ? names.get(0)
                : String.join(", ", names.subList(0, names.size() - 1)) + " y " + names.get(names.size() - 1);
        return (seats.size() == 1 ? "juez " : "jueces ") + joined;
    }
}
