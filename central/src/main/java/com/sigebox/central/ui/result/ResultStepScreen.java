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
import com.sigebox.central.ui.theme.Cifra;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.Descuento;
import com.sigebox.core.model.Ganador;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Pelea;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Paso "Resultado" (v7, docs/design/v7.md §8.2, referencia p.5): el banner del ganador, la tabla de puntos de cada juez
 * con sus descuentos, el grupo de exportar y «CERRAR PELEA N» en cuanto llegan las tarjetas finales. El ganador se ve
 * cuando las tarjetas están firmadas y el resultado sale de {@code core}; durante la pelea no hay puntos ni ganador
 * (principio 3). Se actualiza sola mientras está en pantalla.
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
        var ultima = new UltimaCerrada(Optional::empty);
        screens.register(ID, "Resultado", () -> build(service, fightId, next, startNext,
                (node, sheet) -> ultima.recuerda(sheet.pelea().id()), numero, DIALOGS,
                reporte, DesempatePanel.DIALOGO, null, export, Exportar.DIALOGO, ultima));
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
        register(screens, service, export, fightId, flow, startNext, alPapel, alEvento,
                new UltimaCerrada(flow::funcionId), reporte);
    }

    /** Con {@code ultima}, que App comparte con «Terminar pelea» de En vivo (DSK-126). */
    public static void register(Screens<Node> screens, ResultService service, ExportService export,
            Supplier<String> fightId, FuncionFlow flow, Runnable startNext, Runnable alPapel, Runnable alEvento,
            UltimaCerrada ultima, ReporteDelEvento reporte) {
        register(screens, service, export, fightId, flow, startNext, alPapel, alEvento, ultima, null, reporte);
    }

    /**
     * DSK-131: como el anterior, con «Escoger otra pelea» junto a la siguiente ({@code escoger} abre el diálogo y lleva a
     * Jueces; los errores van a la barra de la pantalla). Nulo: sin el botón.
     */
    public static void register(Screens<Node> screens, ResultService service, ExportService export,
            Supplier<String> fightId, FuncionFlow flow, Runnable startNext, Runnable alPapel, Runnable alEvento,
            UltimaCerrada ultima, Consumer<Consumer<String>> escoger, ReporteDelEvento reporte) {
        screens.register(ID, "Resultado", () -> build(service, fightId, flow::peek, startNext,
                (node, sheet) -> ultima.recuerda(sheet.pelea().id()),
                numero(() -> flow.funcionId().map(flow.service()::cartelera).orElse(List.of())), DIALOGS, reporte,
                DesempatePanel.DIALOGO, new Torneo(flow, alPapel, alEvento, escoger), export, Exportar.DIALOGO, ultima));
    }

    /**
     * La pelea que se acaba de cerrar (DSK-126). Al cerrarla deja de ser la activa; Resultado la sigue mostrando, con su
     * ganador, hasta que empieza otra. Vive fuera de la pantalla, que se construye de nuevo cada vez que se muestra, y
     * solo vale en el evento en que se cerró.
     */
    public static final class UltimaCerrada {

        private final Supplier<Optional<String>> evento;
        private String pelea;
        private Optional<String> suEvento = Optional.empty();

        /** {@code evento} da el evento en curso (vacío sin evento). */
        public UltimaCerrada(Supplier<Optional<String>> evento) {
            this.evento = evento;
        }

        void recuerda(String peleaId) {
            pelea = peleaId;
            suEvento = evento.get();
        }

        /** La última cerrada en el evento en curso; null si no hay. */
        String pelea() {
            return pelea != null && suEvento.equals(evento.get()) ? pelea : null;
        }

        /** La base se reemplazó por un respaldo (DSK-151): la pelea recordada era de la anterior y puede no existir. */
        public void olvidar() {
            pelea = null;
            suEvento = Optional.empty();
        }

        /** Para «Terminar pelea» de En vivo: recuerda la pelea que cerró y lleva a Resultado con {@code mostrar}. */
        public Consumer<String> alTerminar(Runnable mostrar) {
            return peleaId -> {
                recuerda(peleaId);
                mostrar.run();
            };
        }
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

    /**
     * El diálogo de la app: un {@link Modal} de la misma ventana (DSK-116) en modo seguro, con el resumen de
     * {@link #confirmacion}: Enter no sella, el foco empieza en «Seguir revisando» y cancelar es seguir revisando.
     */
    static final Ask DIALOGS = (owner, sellado) -> {
        var numero = sellado.numero() == null ? "" : " " + sellado.numero();
        return new Modal("¿Cerrar la pelea" + numero + "?", resumen(sellado), "Cerrar pelea" + numero)
                .seguro("Seguir revisando").mostrar();
    };

    /**
     * Lo que muestra la confirmación: pelea, esquinas, tarjetas finales firmadas y descuentos vigentes, sin ganador,
     * decisión ni totales. Ningún botón es el predeterminado y el foco empieza en "Seguir revisando".
     */
    static VBox confirmacion(Sellado sellado, Runnable cerrar, Runnable seguir) {
        var numero = sellado.numero() == null ? "" : " " + sellado.numero();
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
        var content = new VBox(12, Ui.cardTitle("¿Cerrar la pelea" + numero + "?"));
        content.getChildren().addAll(java.util.List.copyOf(resumen(sellado).getChildren()));
        content.getChildren().add(actions);
        content.setStyle("-fx-background-color: -sg-surface-2;"); // confirmaciones sobre surface_2 (DESIGN §5.10)
        return content;
    }

    /** Lo que se sella: esquinas, tarjetas finales firmadas, descuentos vigentes y el aviso de que no se cambia. */
    static VBox resumen(Sellado sellado) {
        var red = new HBox(8, Ui.cornerDot(true), Ui.body(sellado.pelea().esquinaRoja()));
        red.setAlignment(Pos.CENTER_LEFT);
        var blue = new HBox(8, Ui.cornerDot(false), Ui.body(sellado.pelea().esquinaAzul()));
        blue.setAlignment(Pos.CENTER_LEFT);
        var descuentos = sellado.descuentos().stream()
                .map(d -> "R" + d.round() + " " + Labels.of(d.esquina()) + " −" + d.puntos())
                .collect(Collectors.joining(", "));
        return new VBox(12, red, blue,
                Ui.support("Tarjetas finales firmadas: "
                        + (sellado.firmadas().isEmpty() ? "ninguna" : seats(sellado.firmadas())) + "."),
                Ui.support("Descuentos vigentes: " + (descuentos.isEmpty() ? "ninguno" : descuentos) + "."),
                Ui.body("Se sella tal como está. Después no se puede cambiar."));
    }

    /** {@code alCerrar} recibe la hoja de la pelea recién cerrada. */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> alCerrar) {
        return build(service, fightId, next, startNext, alCerrar, f -> null, DIALOGS);
    }

    /** {@code numero} da el número de la pelea en su evento (null si no tiene) y {@code ask} confirma el cierre. */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> alCerrar, Function<String, Integer> numero, Ask ask) {
        return build(service, fightId, next, startNext, alCerrar, numero, ask, null);
    }

    /**
     * Con {@code reporte} (null: sin reporte). El reporte aparece solo si hay evento y la pelea activa es de su
     * cartelera (o no hay pelea activa): una pelea suelta no lo muestra.
     */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> alCerrar, Function<String, Integer> numero, Ask ask,
            ReporteDelEvento reporte) {
        return build(service, fightId, next, startNext, alCerrar, numero, ask, reporte, DesempatePanel.DIALOGO);
    }

    /** Con {@code confirma} para las acciones del desempate (DSK-072); las pruebas pasan una respuesta fija. */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> alCerrar, Function<String, Integer> numero, Ask ask,
            ReporteDelEvento reporte, DesempatePanel.Confirma confirma) {
        return build(service, fightId, next, startNext, alCerrar, numero, ask, reporte, confirma, null);
    }

    /**
     * Las peleas del torneo (DSK-091, spec 012 §D): el flujo del evento y a dónde van «Capturar en papel» (Sesiones)
     * y «Reporte del evento» (Evento). Con un evento anterior ({@code flow.esTorneo()} falso) todo sigue con la
     * cartelera a mano.
     */
    record Torneo(FuncionFlow flow, Runnable alPapel, Runnable alEvento, Consumer<Consumer<String>> escoger) {

        /** Sin «Escoger otra pelea». */
        Torneo(FuncionFlow flow, Runnable alPapel, Runnable alEvento) {
            this(flow, alPapel, alEvento, null);
        }
    }

    /** Con {@code torneo} (null: solo la cartelera a mano) y sin grupo de exportar. */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> alCerrar, Function<String, Integer> numero, Ask ask,
            ReporteDelEvento reporte, DesempatePanel.Confirma confirma, Torneo torneo) {
        return build(service, fightId, next, startNext, alCerrar, numero, ask, reporte, confirma, torneo, null,
                Exportar.DIALOGO);
    }

    /**
     * Con {@code export} (null: sin grupo de exportar) y {@code guardar} para los archivos de ese grupo. El encabezado
     * lleva el grupo y «CERRAR PELEA N» (v7 §5.3); el banner del ganador va encima de la tarjeta de puntos.
     */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> alCerrar, Function<String, Integer> numero, Ask ask,
            ReporteDelEvento reporte, DesempatePanel.Confirma confirma, Torneo torneo, ExportService export,
            Exportar.Guardar guardar) {
        return build(service, fightId, next, startNext, alCerrar, numero, ask, reporte, confirma, torneo, export, guardar,
                new UltimaCerrada(Optional::empty));
    }

    /**
     * Con {@code ultima} (DSK-126): sin pelea activa se ve el resultado de la que se acaba de cerrar y, debajo, la
     * siguiente pelea. Cerrar no abre otra ventana.
     */
    static Node build(ResultService service, Supplier<String> fightId, Supplier<Optional<Fila>> next,
            Runnable startNext, BiConsumer<Node, ResultSheet> alCerrar, Function<String, Integer> numero, Ask ask,
            ReporteDelEvento reporte, DesempatePanel.Confirma confirma, Torneo torneo, ExportService export,
            Exportar.Guardar guardar, UltimaCerrada ultima) {
        var status = Ui.support("");
        var flow = torneo == null ? null : torneo.flow();
        var card = Ui.card(); // ocupa todo el ancho del contenido, como en la referencia p.5
        card.getStyleClass().add("resultado-tarjeta");
        var nextLine = Ui.next("Ve a Evento para ver cómo va.");
        var header = new PageHeader("Resultado"); // v7 §5.3: el eyebrow «PASO 4 DE 4 · PELEA N» arriba
        header.paso(4, null);
        ocultaTitulo(header); // sin título grande: el eyebrow y el punto de estado bastan (referencia p.5)
        var bannerSlot = new VBox(); // el banner del ganador (v7 §8.2), encima de la tarjeta, a todo el ancho
        bannerSlot.managedProperty().bind(Bindings.isNotEmpty(bannerSlot.getChildren()));
        var reportSlot = new VBox(); // «Reporte del evento» deshabilitado con su motivo, debajo de la tarjeta
        var siguienteSlot = new VBox(); // la siguiente pelea, debajo del resultado recién cerrado (DSK-126)
        siguienteSlot.managedProperty().bind(Bindings.isNotEmpty(siguienteSlot.getChildren()));
        var root = new VBox(16, header, nextLine, bannerSlot, card, siguienteSlot, reportSlot, status);
        root.getStyleClass().add("resultado-v7");

        // Solo se reconstruye si cambió lo que se ve: así el botón sigue pulsable entre lecturas.
        String[] shown = new String[1];
        Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            var activa = fightId.get();
            var f = activa != null ? activa : ultima.pelea();
            boolean deTorneo = flow != null && flow.esTorneo();
            var siguiente = activa == null
                    ? siguiente(deTorneo ? torneo : null, next, startNext, status) : Optional.<Siguiente>empty();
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
                header.paso(4, null).context(null); // «PASO 4 DE 4», sin pelea ni estado
                if (!changed(shown, "sin pelea " + siguiente.map(Siguiente::clave) + " " + evento)) {
                    return;
                }
                drawReport.run();
                bannerSlot.getChildren().clear();
                siguienteSlot.getChildren().clear();
                card.getChildren().clear();
                if (siguiente.isPresent()) {
                    Ui.next(nextLine, siguiente.get().queSigue());
                    card.getChildren().addAll(siguiente.get().tarjeta().get());
                    return;
                }
                Ui.next(nextLine, listo ? "Genera el reporte del evento." : "Ve a Evento para ver cómo va.");
                card.getChildren().addAll(Ui.cardTitle("Sin pelea activa"),
                        Ui.support("El resultado de cada pelea se ve aquí al cerrarla."));
                return;
            }
            boolean ended = service.ended(f);
            boolean closed = service.stored(f).isPresent();
            boolean canClose = service.canClose(f);
            var missing = service.missingFinalCards(f);
            var sheet = service.scoreSheet(f);
            var numeroPelea = numeroDe.apply(f);
            boolean desempate = !closed && DesempatePanel.pendiente(service, f);
            if (!changed(shown, String.join("|", f, String.valueOf(ended), String.valueOf(closed),
                    String.valueOf(canClose), missing.toString(), sheet.map(ResultStepScreen::scores).orElse(""),
                    evento.toString(), String.valueOf(numeroPelea), String.valueOf(siguiente.map(Siguiente::clave)),
                    desempate ? DesempatePanel.estado(service, f) : ""))) {
                return;
            }
            drawReport.run();
            var informe = header.actionNode(); // «Reporte del evento», si ya corresponde (DSK-070)
            card.getChildren().clear();
            bannerSlot.getChildren().clear();
            siguienteSlot.getChildren().clear();
            siguiente.ifPresent(n -> {
                var tarjeta = Ui.card();
                tarjeta.getStyleClass().add("resultado-tarjeta");
                tarjeta.getChildren().addAll(n.debajo().get());
                siguienteSlot.getChildren().add(tarjeta);
            });
            var estadoTexto = estado(ended, closed, canClose, missing);
            header.paso(4, numeroPelea).context(estadoTexto); // v7 §5.3
            punto(header, estadoTexto);
            Ui.next(nextLine, !ended ? "Termina la pelea en En vivo."
                    : closed && siguiente.isPresent() ? siguiente.get().queSigue()
                    : closed ? (listo ? "Genera el reporte del evento." : "Sigue con la siguiente pelea en Evento.")
                    : canClose ? "Cierra la pelea."
                    : missing.isEmpty() ? "Falta el desempate: los jueces deben elegir ganador."
                    : "Espera las tarjetas finales de los jueces.");
            // Exportar solo con el resultado completo: sin ganador o con tarjetas pendientes no sale PDF ni CSV.
            var exportar = sheet.isPresent() && (closed || canClose) && export != null
                    ? Exportar.grupo(() -> "resultado-" + f, () -> export.pdf(service.sheet(f)),
                            () -> export.csvBytes(service.sheet(f)), () -> export.xlsx(service.sheet(f)), status, guardar)
                    : null;
            // Las acciones de la siguiente pelea van arriba: debajo de la tabla no se ven a 1100×700 (DSK-126).
            var iniciar = siguiente.map(n -> n.acciones().get()).orElse(null);
            header.action(acciones(exportar, informe, iniciar));
            if (!ended) {
                card.getChildren().addAll(Ui.cardTitle("Pelea en curso"),
                        Ui.support("Los puntos aparecen cuando termine la pelea."));
                return;
            }
            card.getChildren().add(cabeceraTarjetas(sheet, missing));
            card.getChildren().add(sheet.<Node>map(ResultTable::v7)
                    .orElseGet(() -> Ui.support("Falta la tarjeta de algún round: los puntos aparecen al llegar.")));
            if (closed || canClose || missing.isEmpty()) { // el ganador solo con las tarjetas firmadas (o cerrada)
                sheet.ifPresent(s -> bannerSlot.getChildren().add(banner(s)));
            }
            if (closed) {
                return;
            }
            if (desempate) {
                // DSK-072: con la suma empatada va el desempate en lugar de «Cerrar pelea» hasta que haya ganador.
                card.getChildren().add(DesempatePanel.of(service, f, sheet.map(s -> s.pelea().jueces()).orElse(0),
                        confirma, status, refresh[0]));
                return;
            }
            var close = Ui.primary(deTorneo && numeroPelea != null ? "CERRAR PELEA " + numeroPelea : "CERRAR PELEA");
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
                    alCerrar.accept(root, service.sheet(f));
                    status.setText("Pelea cerrada.");
                } catch (RuntimeException ex) {
                    status.setText(ex.getMessage());
                }
                refresh[0].run();
            });
            header.action(acciones(exportar, informe, close));
            card.getChildren().add(Ui.why(motivoSinCerrar(canClose, missing), close));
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

    /** Oculta el título grande del encabezado v7: Resultado muestra su eyebrow y el punto de estado (referencia p.5). */
    private static void ocultaTitulo(Node nodo) {
        if (nodo.getStyleClass().contains("page-title-v7")) {
            nodo.setManaged(false);
            nodo.setVisible(false);
        } else if (nodo instanceof Parent padre) {
            padre.getChildrenUnmodifiable().forEach(ResultStepScreen::ocultaTitulo);
        }
    }

    /** El estado que dice el encabezado (v7 §5.6): en curso, cerrada, lista, desempate o esperando tarjetas. */
    static String estado(boolean ended, boolean closed, boolean canClose, List<Integer> missing) {
        if (!ended) {
            return "Pelea en curso";
        }
        if (closed) {
            return "Pelea cerrada";
        }
        if (canClose) {
            return "Listo para cerrar";
        }
        return missing.isEmpty() ? "Falta el desempate" : "Esperando tarjetas finales";
    }

    /** Acciones del encabezado en una fila a la derecha; nulo si no hay ninguna. */
    private static Node acciones(Node... nodos) {
        var lista = Arrays.stream(nodos).filter(Objects::nonNull).toList();
        if (lista.isEmpty()) {
            return null;
        }
        var fila = new HBox(12, lista.toArray(Node[]::new));
        fila.setAlignment(Pos.CENTER_RIGHT);
        return fila;
    }

    /** «TARJETAS DE LOS JUECES» y, a la derecha, «✓ Tarjetas finales firmadas: N de M» (v7 §8.2). */
    static HBox cabeceraTarjetas(Optional<ResultSheet> sheet, List<Integer> missing) {
        var box = new HBox(Ui.cardTitle("TARJETAS DE LOS JUECES"));
        box.setAlignment(Pos.CENTER_LEFT);
        sheet.ifPresent(s -> {
            var firmadas = s.pelea().jueces() - missing.size();
            boolean todas = missing.isEmpty();
            // El ✓ verde solo cuando firmaron todos; mientras falte alguna firma, el conteo va neutro y sin ✓.
            var conteo = Ui.support((todas ? "✓ " : "") + "Tarjetas finales firmadas: " + firmadas + " de "
                    + s.pelea().jueces());
            conteo.getStyleClass().add(todas ? "resultado-firmadas" : "resultado-firmadas-pendientes");
            box.getChildren().addAll(Ui.grow(), conteo);
        });
        return box;
    }

    /**
     * El punto de 8 px delante del estado del encabezado (v7 §5.6), como gráfico de su texto: el texto no cambia. Verde
     * si la pelea está lista para cerrar, ámbar si espera tarjetas o desempate, neutro en lo demás.
     */
    static void punto(PageHeader header, String estado) {
        header.lookupAll(".page-context").stream().filter(Label.class::isInstance).map(Label.class::cast)
                .findFirst().ifPresent(l -> {
                    var punto = new Region();
                    punto.getStyleClass().add("estado-punto");
                    punto.getStyleClass().add(switch (estado) {
                        case "Listo para cerrar" -> "estado-punto-listo";
                        case "Esperando tarjetas finales", "Falta el desempate" -> "estado-punto-espera";
                        default -> "estado-punto-neutro";
                    });
                    punto.setMinSize(8, 8);
                    punto.setPrefSize(8, 8);
                    punto.setMaxSize(8, 8);
                    l.setGraphic(punto);
                    l.setContentDisplay(ContentDisplay.LEFT);
                    l.setGraphicTextGap(8);
                });
    }

    /**
     * El banner del ganador (v7 §8.2, referencia p.5): «RESULTADO FINAL», «GANA ROJA» o «GANA AZUL» en el color de la
     * esquina ganadora, «X vence a Y por …» y el marcador de jueces. Con empate o sin decisión, marino y sin ganador.
     * El ganador sale de {@code core} (o del desempate ya resuelto); aquí no se suma ningún punto.
     */
    static HBox banner(ResultSheet sheet) {
        var p = sheet.pelea();
        var veredicto = sheet.desempate();
        Ganador g = sheet.porDesempate() ? veredicto.ganador() : sheet.resultado().ganador();
        boolean esquina = g == Ganador.ROJA || g == Ganador.AZUL;
        String titulo = switch (g) {
            case ROJA -> "GANA ROJA";
            case AZUL -> "GANA AZUL";
            case EMPATE -> "empate"; // se pinta en mayúsculas (ver titular)
            case SIN_DECISION -> "SIN DECISIÓN";
        };
        String sub;
        if (esquina) {
            var ganadora = g == Ganador.ROJA ? p.esquinaRoja() : p.esquinaAzul();
            var perdedora = g == Ganador.ROJA ? p.esquinaAzul() : p.esquinaRoja();
            sub = ganadora + " vence a " + perdedora + " " + metodo(sheet);
        } else if (veredicto != null && veredicto.requerido() && !veredicto.listo()) {
            sub = "Falta el desempate: los jueces deben elegir ganador.";
        } else {
            sub = sheet.headline();
        }

        // Con el desempate pendiente todavía no hay resultado final: el banner lo dice.
        boolean pendiente = veredicto != null && veredicto.requerido() && !veredicto.listo();
        var eyebrow = new Label(pendiente ? "RESULTADO PENDIENTE" : "RESULTADO FINAL");
        eyebrow.getStyleClass().add("banner-eyebrow");
        var titular = new Label(titulo.toUpperCase(Locale.ROOT));
        titular.getStyleClass().add("banner-titulo");
        var detalle = new Label(sub);
        detalle.getStyleClass().add("banner-sub");
        detalle.setWrapText(true);
        var texto = new VBox(4, eyebrow, titular, detalle);
        texto.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(texto, Priority.ALWAYS);
        var box = new HBox(24, texto);
        box.setAlignment(Pos.CENTER_LEFT);
        var marcador = marcador(sheet, g);
        if (marcador != null) {
            var cifra = new Cifra(marcador, 72);
            cifra.getStyleClass().add("banner-marcador");
            box.getChildren().add(cifra);
        }
        box.getStyleClass().add("resultado-banner");
        box.getStyleClass().add(!esquina ? "banner-marino" : g == Ganador.ROJA ? "banner-red" : "banner-blue");
        return box;
    }

    /** Cómo gana: por desempate, por KO u otro motivo, o por la decisión de las tarjetas (con su tipo). */
    private static String metodo(ResultSheet sheet) {
        if (sheet.porDesempate()) {
            return "por desempate" + (sheet.desempate().porCentral() ? " · decidido por la central" : "");
        }
        var t = sheet.terminacion();
        if (t != null && t.motivo() != MotivoTerminacion.DECISION_TECNICA) {
            return "por " + motivo(t.motivo()) + " (round " + t.round() + ", " + t.tiempo() + ")";
        }
        var tipo = sheet.resultado().tipo();
        if (t != null || tipo == null) {
            return "por decisión técnica";
        }
        return "por decisión " + Labels.of(tipo).toLowerCase(Locale.ROOT) + " (WP)";
    }

    private static String motivo(MotivoTerminacion m) {
        return switch (m) {
            case KO -> "KO";
            case KOT -> "KO técnico";
            default -> Labels.of(m).toLowerCase(Locale.ROOT);
        };
    }

    /**
     * El marcador de jueces, con el ganador primero: «2:1». Con desempate, los votos del desempate; con tarjetas, cuántos
     * jueces dio cada esquina en su tarjeta final ({@code core}). Null si la pelea no se decidió por tarjetas.
     */
    private static String marcador(ResultSheet sheet, Ganador g) {
        int rojo;
        int azul;
        if (sheet.porDesempate()) {
            rojo = sheet.desempate().votosRoja();
            azul = sheet.desempate().votosAzul();
        } else if (sheet.resultado().tipo() != null) {
            rojo = (int) sheet.resultado().totales().stream().filter(t -> t.ganador() == Ganador.ROJA).count();
            azul = (int) sheet.resultado().totales().stream().filter(t -> t.ganador() == Ganador.AZUL).count();
        } else {
            return null;
        }
        return g == Ganador.AZUL ? azul + ":" + rojo : rojo + ":" + azul;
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

    /**
     * La siguiente pelea: qué la distingue, qué dice «Qué sigue» y cómo se pinta. {@code tarjeta} es la completa, sin
     * otra cosa en pantalla; con un resultado encima van {@code debajo} de él los datos y {@code acciones} en el
     * encabezado (nulo si ya van en la tarjeta).
     */
    private record Siguiente(String clave, String queSigue, Supplier<List<Node>> tarjeta, Supplier<List<Node>> debajo,
            Supplier<Node> acciones) {}

    /**
     * La siguiente del evento (spec 012 §D, en el orden de las sesiones) o, sin {@code torneo}, la de la cartelera a
     * mano; vacía si no queda ninguna.
     */
    private static Optional<Siguiente> siguiente(Torneo torneo, Supplier<Optional<Fila>> next, Runnable startNext,
            Label status) {
        if (torneo == null) {
            return next.get().map(fila -> {
                Supplier<List<Node>> tarjeta = () -> nextFight(fila, startNext, status);
                return new Siguiente(fila.toString(), "Inicia la siguiente pelea.", tarjeta, tarjeta, () -> null);
            });
        }
        return torneo.flow().siguientePelea().map(p -> new Siguiente(p.numero() + "/" + p.combateId(),
                "Inicia la siguiente pelea o captúrala en papel.",
                () -> siguienteDelEvento(torneo.flow(), p, startNext, torneo.alPapel(), status, torneo.escoger()),
                () -> datosDeLaSiguiente(torneo.flow(), p, "Sigue: pelea " + p.numero()),
                () -> accionesDeLaSiguiente(torneo.flow(), p, startNext, torneo.alPapel(), status, torneo.escoger())));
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
        return siguienteDelEvento(flow, pelea, startNext, alPapel, status, null);
    }

    /** DSK-131: con {@code escoger}, la misma tarjeta ofrece «Escoger otra pelea» junto a «Iniciar pelea N». */
    static List<Node> siguienteDelEvento(FuncionFlow flow, PeleasDelEvento.PeleaDelEvento pelea, Runnable startNext,
            Runnable alPapel, Label status, Consumer<Consumer<String>> escoger) {
        var out = new ArrayList<>(datosDeLaSiguiente(flow, pelea, "Pelea " + pelea.numero() + " del evento"));
        out.add(accionesDeLaSiguiente(flow, pelea, startNext, alPapel, status, escoger));
        return out;
    }

    private static List<Node> datosDeLaSiguiente(FuncionFlow flow, PeleasDelEvento.PeleaDelEvento pelea, String titulo) {
        var red = new HBox(8, Ui.cornerDot(true), Ui.body(pelea.roja().nombre()));
        red.setAlignment(Pos.CENTER_LEFT);
        var blue = new HBox(8, Ui.cornerDot(false), Ui.body(pelea.azul().nombre()));
        blue.setAlignment(Pos.CENTER_LEFT);
        var base = flow.funcionId().map(flow.service()::funcion);
        var detalle = base.map(b -> FuncionView.detalle(b.baseRounds(), b.baseJueces()) + ". ").orElse("");
        return List.of(Ui.cardTitle(titulo), red, blue, Ui.support(pelea.division().nombre() + ". " + detalle
                + "Los jueces de la misma división pasan solos; al cambiar de división, se unen de nuevo."));
    }

    private static Node accionesDeLaSiguiente(FuncionFlow flow, PeleasDelEvento.PeleaDelEvento pelea,
            Runnable startNext, Runnable alPapel, Label status, Consumer<Consumer<String>> escoger) {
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
        var actions = new HBox(12, start);
        actions.setAlignment(Pos.CENTER_LEFT);
        if (escoger == null) {
            actions.getChildren().add(papel);
            return actions;
        }
        // DSK-131: el mismo orden que en Evento: Iniciar · Escoger otra pelea · Capturar en papel. Con una pelea sin
        // cerrar, «Escoger otra» queda apagada y con su motivo debajo.
        var otra = Ui.secondary("Escoger otra pelea");
        otra.setId("resultado-escoger-otra");
        otra.setDisable(flow.hayPeleaSinCerrar());
        otra.setOnAction(e -> escoger.accept(aviso -> status.setText(aviso)));
        actions.getChildren().addAll(otra, papel);
        return new VBox(8, actions, Ui.why("Cierra la pelea en vivo antes de escoger otra.", otra));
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
