package com.sigebox.central.ui.rounds;

import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.ElegirPelea;
import com.sigebox.central.ui.help.HelpButton;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.theme.Cifra;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.central.ui.theme.Viewport;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.Esquina;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/**
 * Tablero en vivo del operador (v7, docs/design/v7.md §8.2, DSK-104): arriba la esquina Roja, el round con sus
 * acciones y la esquina Azul; abajo, «Tarjetas recibidas» con una fila por juez y una columna por round. Sin
 * puntos, totales ni ganador antes del cierre (PROJECT.md principio 3; spec 004 quitó "Ver resumen parcial" y
 * Corrección). Se refresca cada 500 ms, así un envío se ve en ≤ 1 s.
 */
public final class RoundsScreen {

    public static final String ID = "rounds";

    /** Id del botón principal (abrir, cerrar o "Cerrar pelea"), para {@link #firePrimary}. */
    public static final String PRIMARY_ID = "round-primary";

    /** Id de "Terminar pelea" (spec 005: la terminación se hace en En vivo). */
    public static final String END_ID = "fight-end";

    /** Clase que lleva, además de {@code judge-card}, el juez dibujado como fila compacta (DSK-060). */
    static final String JUDGE_ROW = "judge-row";

    /** Id del aviso fijo de juez sin conexión bajo el encabezado (DSK-059). */
    public static final String AVISO_ID = "judge-down";
    private static final String NO_FIGHT = "Inicia una pelea desde Evento.";

    private static final Duration REFRESH = Duration.millis(500);

    /** Propiedad del botón principal: {@code true} mientras su acción es cerrar el round. */
    private static final String CLOSES_ROUND = "sigebox.closes-round";

    private RoundsScreen() {
    }

    /**
     * Registra la pantalla; {@code fightId} da la pelea activa (o null si no hay) y {@code onFinish} lleva a
     * cerrar la pelea tras el último round.
     */
    public static void register(Screens<Node> screens, RoundService service, Supplier<String> fightId,
            Runnable onFinish) {
        screens.register(ID, "En vivo", () -> build(service, fightId, onFinish));
    }

    /** Igual, con la tarjeta de descuentos. */
    public static void register(Screens<Node> screens, RoundService service, DescuentoService descuentos,
            Supplier<String> fightId, Runnable onFinish) {
        screens.register(ID, "En vivo", () -> build(service, descuentos, DescuentosPanel.DIALOGS, fightId, onFinish));
    }

    /** Con "Terminar pelea" (spec 005): termina y cierra desde aquí; {@code onFinish} sigue llevando a Resultado. */
    public static void register(Screens<Node> screens, RoundService service, Supplier<String> fightId,
            Runnable onFinish, TerminarEnVivo terminar) {
        screens.register(ID, "En vivo", () -> build(service, null, null, fightId, onFinish, terminar));
    }

    /** DSK-059: además, cada juez dice su enlace y desde cuándo, y un juez caído con el round abierto se avisa fijo. */
    public static void register(Screens<Node> screens, RoundService service, Supplier<String> fightId,
            Runnable onFinish, TerminarEnVivo terminar, JudgeHub.Presencias presencias) {
        screens.register(ID, "En vivo", () -> build(service, null, null, fightId, onFinish, terminar, presencias));
    }

    /**
     * DSK-065: la pantalla de la app, con todo lo anterior a la vez: la tarjeta de descuentos, «Terminar pelea» y el
     * enlace de cada juez. Los otros registros dejan fuera alguna de las tres cosas.
     */
    public static void register(Screens<Node> screens, RoundService service, DescuentoService descuentos,
            Supplier<String> fightId, Runnable onFinish, TerminarEnVivo terminar, JudgeHub.Presencias presencias) {
        screens.register(ID, "En vivo", () -> build(service, descuentos, DescuentosPanel.DIALOGS, fightId, onFinish,
                terminar, presencias));
    }

    /** DSK-104: como el anterior, con el número de la pelea para el encabezado («En vivo · Pelea N»). */
    public static void register(Screens<Node> screens, RoundService service, DescuentoService descuentos,
            Supplier<String> fightId, Runnable onFinish, TerminarEnVivo terminar, JudgeHub.Presencias presencias,
            Function<String, Optional<Integer>> numeroDePelea) {
        screens.register(ID, "En vivo", () -> build(service, descuentos, DescuentosPanel.DIALOGS, fightId, onFinish,
                terminar, presencias, numeroDePelea));
    }

    /**
     * DSK-131: En vivo sin pelea activa ofrece la siguiente en orden («Iniciar pelea N») junto a «Escoger otra pelea»
     * (spec 014 §C). {@code iniciar} y {@code escoger} reciben dónde escribir un error. Con {@code cambio} (DSK-132), la
     * pelea activa que no ha abierto ningún round ofrece «Cambiar pelea»; {@code null} si no.
     */
    public record Proxima(Supplier<Optional<PeleasDelEvento.PeleaDelEvento>> siguiente,
            Consumer<Consumer<String>> iniciar, Consumer<Consumer<String>> escoger, ElegirPelea.Cambio cambio) {

        public Proxima(Supplier<Optional<PeleasDelEvento.PeleaDelEvento>> siguiente,
                Consumer<Consumer<String>> iniciar, Consumer<Consumer<String>> escoger) {
            this(siguiente, iniciar, escoger, null);
        }
    }

    /** DSK-131: En vivo con «Iniciar pelea N» y «Escoger otra pelea» cuando no hay pelea activa. */
    public static void register(Screens<Node> screens, RoundService service, Supplier<String> fightId,
            Runnable onFinish, Supplier<Optional<PeleasDelEvento.PeleaDelEvento>> siguiente,
            Consumer<Consumer<String>> iniciar, Consumer<Consumer<String>> escoger) {
        var proxima = new Proxima(siguiente, iniciar, escoger);
        screens.register(ID, "En vivo", () -> build(service, null, null, fightId, onFinish, null, null,
                id -> Optional.empty(), proxima));
    }

    /** DSK-131: la pantalla de la app, con «Iniciar pelea N» y «Escoger otra pelea» cuando no hay pelea activa. */
    public static void register(Screens<Node> screens, RoundService service, DescuentoService descuentos,
            Supplier<String> fightId, Runnable onFinish, TerminarEnVivo terminar, JudgeHub.Presencias presencias,
            Function<String, Optional<Integer>> numeroDePelea, Proxima proxima) {
        screens.register(ID, "En vivo", () -> build(service, descuentos, DescuentosPanel.DIALOGS, fightId, onFinish,
                terminar, presencias, numeroDePelea, proxima));
    }

    /** {@code Ctrl+Enter}: pulsa el botón principal del tablero dentro de {@code scope}, si está. */
    public static boolean firePrimary(Node scope) {
        if (scope.lookup("#" + PRIMARY_ID) instanceof Button b && !b.isDisabled()) {
            b.fire();
            return true;
        }
        return false;
    }

    /** {@code Ctrl+Enter}: pulsa el botón principal solo si no cierra un round (DSK-056). */
    public static boolean fireOpen(Node scope) {
        return fire(scope, false);
    }

    /** {@code Ctrl+Mayús+Enter}: pulsa el botón principal solo si cierra el round (DSK-056). */
    public static boolean fireClose(Node scope) {
        return fire(scope, true);
    }

    private static boolean fire(Node scope, boolean closesRound) {
        return scope.lookup("#" + PRIMARY_ID) instanceof Button b
                && Boolean.valueOf(closesRound).equals(b.getProperties().get(CLOSES_ROUND)) && firePrimary(scope);
    }

    static Node build(RoundService service, Supplier<String> fightId) {
        return build(service, fightId, () -> { });
    }

    static Node build(RoundService service, Supplier<String> fightId, Runnable onFinish) {
        return build(service, null, null, fightId, onFinish);
    }

    static Node build(RoundService service, DescuentoService descuentos, DescuentosPanel.Ask ask,
            Supplier<String> fightId, Runnable onFinish) {
        return build(service, descuentos, ask, fightId, onFinish, null);
    }

    static Node build(RoundService service, DescuentoService descuentos, DescuentosPanel.Ask ask,
            Supplier<String> fightId, Runnable onFinish, TerminarEnVivo terminar) {
        return build(service, descuentos, ask, fightId, onFinish, terminar, null);
    }

    /** DSK-059: con {@code presencias}, cada juez dice su enlace y desde cuándo; sin ellas, lo que guarda la base. */
    static Node build(RoundService service, DescuentoService descuentos, DescuentosPanel.Ask ask,
            Supplier<String> fightId, Runnable onFinish, TerminarEnVivo terminar, JudgeHub.Presencias presencias) {
        return build(service, descuentos, ask, fightId, onFinish, terminar, presencias, id -> Optional.empty());
    }

    /**
     * DSK-104: {@code numeroDePelea} da el número de la pelea («PELEA N» de Sesiones); el eyebrow dice «En vivo · Pelea
     * N», y sin número, solo «En vivo».
     */
    static Node build(RoundService service, DescuentoService descuentos, DescuentosPanel.Ask ask,
            Supplier<String> fightId, Runnable onFinish, TerminarEnVivo terminar, JudgeHub.Presencias presencias,
            Function<String, Optional<Integer>> numeroDePelea) {
        return build(service, descuentos, ask, fightId, onFinish, terminar, presencias, numeroDePelea, null);
    }

    /** DSK-131: con {@code proxima}, sin pelea activa En vivo ofrece la siguiente y «Escoger otra pelea». */
    static Node build(RoundService service, DescuentoService descuentos, DescuentosPanel.Ask ask,
            Supplier<String> fightId, Runnable onFinish, TerminarEnVivo terminar, JudgeHub.Presencias presencias,
            Function<String, Optional<Integer>> numeroDePelea, Proxima proxima) {
        // Encabezado v7 (docs/design/v7.md §5.3): el estado de la pelea arriba y «Terminar pelea» a la derecha.
        var header = new PageHeader("Pelea en curso"); // título v7 (docs/design/v7.md); el eyebrow dice la sección y el número
        // La pantalla existe antes que su contenido: acomodar a los jueces mide cuánto ocupa entera.
        var root = new VBox(12);

        // Tarjeta del round (centro): estado, cifra N/M, barra de rounds y la acción principal con su atajo.
        var estadoRonda = new Label();
        estadoRonda.getStyleClass().add("envivo-eyebrow");
        var cifra = new Cifra("–", CIFRA); // v7 §3: cifra grande de 44 px
        var caption = Ui.statBig("");
        caption.getStyleClass().add("envivo-caption");
        caption.setWrapText(false); // «Round 10 de 12» en una línea: la cifra va encima, no al lado (DSK-104, P2)
        var segments = new HBox(6);
        segments.getStyleClass().add("round-segments");
        var sent = Ui.body("");
        sent.getStyleClass().add("envivo-nota");
        sent.setWrapText(false);
        // Sin texto no ocupa lugar: no deja un hueco bajo la barra.
        sent.managedProperty().bind(sent.textProperty().isNotEmpty());
        sent.visibleProperty().bind(sent.textProperty().isNotEmpty());
        var accionesTitulo = Ui.cardTitle("Acciones");
        accionesTitulo.getStyleClass().add("envivo-seccion");
        var action = Ui.primary("");
        action.setId(PRIMARY_ID);
        action.getStyleClass().add("accion-principal");
        action.setMaxWidth(Double.MAX_VALUE);
        var why = Ui.why("Inicia una pelea desde Evento para abrir rounds.", action);
        // DSK-131: sin pelea activa, «Iniciar pelea N» (rojo, sin el id del atajo de «Abrir round») y «Escoger otra
        // pelea» (contorno), junto a la siguiente en orden. Se ven solo sin pelea y con una siguiente.
        var iniciarSiguiente = Ui.primary("Iniciar pelea");
        iniciarSiguiente.getStyleClass().add("accion-principal");
        iniciarSiguiente.setId("en-vivo-iniciar-siguiente");
        var escogerOtra = Ui.secondary("Escoger otra pelea");
        escogerOtra.setId("en-vivo-escoger-otra"); // el color de contorno va en v7-evento.css (la tarjeta lo pinta gris)
        var siguienteBox = new HBox(12, iniciarSiguiente, escogerOtra);
        siguienteBox.setAlignment(Pos.CENTER_LEFT);
        siguienteBox.setVisible(false);
        siguienteBox.setManaged(false);
        var keys = new HBox(6);
        keys.getStyleClass().add("envivo-teclas");
        keys.setAlignment(Pos.CENTER_LEFT);
        var end = Ui.secondary("Terminar pelea");
        end.setId(END_ID);
        end.getStyleClass().add("terminar"); // §5.15: contorno `campo`, sin rojo
        end.setDisable(true);
        // DSK-132: «Cambiar pelea» se agrega aquí, antes de «Terminar pelea», mientras no se abra el primer round.
        var cambiarPelea = proxima == null ? null : proxima.cambio();
        var acciones = new HBox(8);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        if (terminar != null) {
            if (cambiarPelea == null) {
                header.action(end);
            } else {
                acciones.getChildren().add(end);
                header.action(acciones);
            }
        }
        var cambiable = new String[1];
        var panel = descuentos == null ? null : new DescuentosPanel(descuentos, fightId, ask);
        // El error de las acciones y el de los descuentos comparten un aviso: va en la tarjeta de acciones.
        var status = panel == null ? Ui.support("") : panel.estado();
        if (panel == null) {
            status.managedProperty().bind(status.textProperty().isNotEmpty());
            status.visibleProperty().bind(status.textProperty().isNotEmpty());
        }
        if (proxima != null) {
            iniciarSiguiente.setOnAction(e -> proxima.iniciar().accept(status::setText));
            escogerOtra.setOnAction(e -> proxima.escoger().accept(status::setText));
        }
        // Sin ancho mínimo, el texto no empuja la tarjeta: la cifra cambia de sitio según el ancho (DSK-104, P2).
        caption.setMaxWidth(Double.MAX_VALUE);
        caption.setMinWidth(0);
        sent.setMaxWidth(Double.MAX_VALUE);
        sent.setMinWidth(0);
        // La cifra va al lado del round y del enviado si hay ancho; si no, encima, sin que ninguno se parta (DSK-104).
        var textos = new VBox(2, caption, sent);
        var cifraRonda = new HBox(14, cifra, textos);
        cifraRonda.setAlignment(Pos.CENTER_LEFT);
        var ronda = Ui.card(estadoRonda, cifraRonda, segments, accionesTitulo, action, why, keys, status);
        ronda.getStyleClass().addAll("envivo-round", "envivo-card");
        if (proxima != null) {
            ronda.getChildren().add(ronda.getChildren().indexOf(action), siguienteBox);
        }
        ronda.setMaxWidth(Double.MAX_VALUE);

        // Tarjetas recibidas: una fila por juez y una columna por round (v7 §5.7). Sin puntos hasta el cierre.
        var conteo = new Label();
        conteo.getStyleClass().add("envivo-cuenta");
        var recibidas = new HBox(6, conteo, new Label("tarjetas"));
        recibidas.getStyleClass().add("cards-ring");
        recibidas.setAlignment(Pos.CENTER_LEFT);
        var tituloMatriz = Ui.cardTitle("TARJETAS RECIBIDAS");
        tituloMatriz.getStyleClass().add("envivo-titulo");
        var cabecera = new HBox(12, tituloMatriz, Ui.grow(), recibidas,
                Ui.support("Los puntos aparecen cuando termine la pelea."));
        cabecera.setAlignment(Pos.CENTER_LEFT);
        var columnas = new HBox(12);
        columnas.setAlignment(Pos.CENTER_LEFT);
        var judges = new VBox(0);
        var pie = new HBox(16, leyenda(), Ui.grow(),
                Ui.support("Si cierras sin una tarjeta, se pide escribir " + RoundService.CONFIRM_WORD + "."));
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.getStyleClass().add("envivo-pie");
        var matriz = Ui.card(cabecera, columnas, judges, pie);
        matriz.getStyleClass().addAll("envivo-card", "envivo-matriz");
        matriz.setMaxWidth(Double.MAX_VALUE);

        var aviso = aviso();
        var next = Ui.next(NO_FIGHT);
        // DSK-131: la siguiente pelea la lee LiveRefresh fuera del hilo de JavaFX; el refresco solo la pinta.
        var siguienteLeida = new AtomicReference<Optional<PeleasDelEvento.PeleaDelEvento>>(Optional.empty());
        // La antigüedad de cada juez cambia cada segundo: se escribe en su etiqueta, sin redibujar la tarjeta.
        var estados = new HashMap<Integer, Label>();
        // Solo se redibuja con otro dato: el refresco no debe quitar el botón de ayuda bajo el cursor.
        var drawn = new Dibujo[1];
        // Renglones de descuentos que ya se contaron al acomodar: cada uno le quita alto a la pantalla.
        var contados = new int[1];
        // Lo último que dijo el enlace de cada juez: una fila recién dibujada lo trae desde el primer momento.
        var ultimos = new HashMap<Integer, String>();
        // El tablero que muestran las filas de los jueces y si van compactas.
        var pintado = new Dibujo[1];
        var compacto = new boolean[1];
        // Si la cifra va al lado o encima del texto, según el ancho de su tarjeta (DSK-104, P2).
        var cifraAlLado = new boolean[] {true};
        // Ancho de la matriz con el que se pintó: si cambia, las celdas se recalculan (DSK-104, P1).
        var anchoPintado = new double[1];
        // DSK-060: si la pantalla no cabe en el alto que se ve, las filas pasan a compactas antes de que haya que
        // desplazar. Sin vista que la contenga (pruebas sueltas), van con su alto normal.
        Runnable acomodar = () -> {
            // Con el peor texto de esta pelea («Round 12 de 12», «Enviaron 5 de 5 jueces»), ¿cabe la cifra al lado?
            int rondas = drawn[0] == null ? 0 : drawn[0].live().rounds();
            int jueces = drawn[0] == null ? 0 : drawn[0].live().judges().size();
            double texto = Math.max(anchoDelTexto("Round " + rondas + " de " + rondas, caption.getFont()),
                    anchoDelTexto("Enviaron " + jueces + " de " + jueces + " jueces", sent.getFont()));
            boolean lado = ronda.getWidth() <= 0 || ronda.getWidth() - 40 >= cifra.prefWidth(-1) + 14 + texto;
            if (lado != cifraAlLado[0]) {
                cifraAlLado[0] = lado;
                cifraRonda.getChildren().setAll(lado ? List.<Node>of(cifra, textos)
                        : List.<Node>of(new VBox(2, cifra, textos)));
            }
            var d = drawn[0];
            if (d == null) {
                pintado[0] = null;
                return;
            }
            // Con filas a la vista del mismo tablero basta medir: no se redibuja lo que hay bajo el cursor.
            double anchoMatriz = anchoDeLaMatriz(root);
            if (compacto[0] || pintado[0] != d || anchoPintado[0] != anchoMatriz) {
                fillJudges(d.live(), d.enlaces(), estados, ultimos, judges, columnas, false, anchoMatriz);
                compacto[0] = false;
                mostrar(accionesTitulo, true);
                pintado[0] = d;
                anchoPintado[0] = anchoMatriz;
            }
            double alto = Viewport.alto(root);
            if (alto > 0) {
                root.applyCss();
                if (Math.ceil(root.prefHeight(Viewport.ancho(root))) > alto) {
                    fillJudges(d.live(), d.enlaces(), estados, ultimos, judges, columnas, true, anchoMatriz);
                    compacto[0] = true;
                    // DSK-121: compacta, la tarjeta del round no rotula «Acciones»: el botón rojo ya lo dice.
                    mostrar(accionesTitulo, false);
                }
            }
        };

        Runnable refresh = () -> {
            var f = fightId.get();
            if (f == null) {
                header.eyebrow("Sin pelea activa"); // el eyebrow pone el encabezado en v7 aunque no haya pelea
                drawn[0] = null;
                Ui.next(next, siguienteLeida.get().isPresent() ? "Inicia la siguiente pelea o escoge otra."
                        : NO_FIGHT);
                action.setText("Abrir round");
                action.setTooltip(null);
                action.getProperties().remove(CLOSES_ROUND);
                keys.getChildren().clear();
                judges.getChildren().clear();
                columnas.getChildren().clear();
                estados.clear();
                ultimos.clear();
                pintado[0] = null;
                aviso.setText("");
                acciones.getChildren().removeIf(n -> "cambiar-pelea".equals(n.getId()));
                cambiable[0] = null;
                segments.getChildren().clear();
                recibidas.setVisible(false);
                action.setDisable(true);
                why.setText("Inicia una pelea desde Evento para abrir rounds.");
                end.setDisable(true);
                if (proxima != null) {
                    // DSK-131: «Abrir round» no aplica sin pelea: lo sustituyen la siguiente y «Escoger otra pelea».
                    action.setVisible(false);
                    action.setManaged(false);
                    var sig = siguienteLeida.get();
                    iniciarSiguiente.setText(sig.map(p -> "Iniciar pelea " + p.numero()).orElse("Iniciar pelea"));
                    siguienteBox.setVisible(sig.isPresent());
                    siguienteBox.setManaged(sig.isPresent());
                    why.setText(sig.isPresent() ? "Inicia la siguiente pelea o escoge otra."
                            : "Inicia una pelea desde Evento para abrir rounds.");
                }
                if (panel != null) {
                    panel.clear();
                }
                return;
            }
            if (cambiarPelea != null) {
                var deEsta = cambiarPelea.sePuede().test(f) ? f : null;
                if (!java.util.Objects.equals(deEsta, cambiable[0])) { // solo al cambiar: redibujarlo le quitaría el foco
                    cambiable[0] = deEsta;
                    acciones.getChildren().removeIf(n -> "cambiar-pelea".equals(n.getId()));
                    if (deEsta != null) {
                        var boton = cambiarPelea.boton(f, status::setText);
                        boton.getStyleClass().add("terminar"); // mismo contorno que «Terminar pelea»
                        acciones.getChildren().add(0, boton);
                    }
                    if (terminar == null) {
                        header.action(acciones);
                    }
                }
            }
            if (proxima != null) {
                action.setVisible(true);
                action.setManaged(true);
                siguienteBox.setVisible(false);
                siguienteBox.setManaged(false);
            }
            var numero = numeroDePelea.apply(f).orElse(null);
            header.eyebrow(numero == null ? "En vivo" : "En vivo · Pelea " + numero);
            var live = service.live(f);
            if (panel != null) {
                var esquinas = service.esquinas(f); // nombres de solo lectura para las tarjetas de esquina
                panel.esquinas(esquinas.roja(), esquinas.azul(), esquinas.clubRoja(), esquinas.clubAzul());
            }
            var pres = presencias == null ? List.<JudgeHub.Presencia>of() : presencias.presencia(f);
            long ahora = presencias == null ? 0 : presencias.ahora();
            var enlaces = new TreeMap<Integer, Enlace>();
            for (var j : live.judges()) {
                enlaces.put(j.seat(), enlace(j, pres));
            }
            var dibujo = new Dibujo(live, enlaces);
            boolean cambio = !dibujo.equals(drawn[0]);
            if (cambio) {
                drawn[0] = dibujo;
                fillLive(live, segments, conteo, recibidas);
                fillControl(live, estadoRonda, cifra, caption, sent, action, next, why, keys);
            }
            var abierto = live.current() > 0 && live.row(live.current()).estado() == EstadoRound.ABIERTO;
            var texto = abierto ? EnlaceVista.aviso(live.judges(), pres, ahora) : null;
            cambio |= aviso.getText().isEmpty() != (texto == null);
            aviso.setText(texto == null ? "" : texto);
            end.setDisable(terminar == null || !terminar.disponible(f));
            if (panel != null) {
                panel.refresh(live.rounds(), live.current());
                cambio |= panel.filas() != contados[0];
                contados[0] = panel.filas();
            }
            if (cambio) {
                acomodar.run();
            }
            for (var e : estados.entrySet()) {
                long visto = presencias == null ? -1 : pres.stream().filter(p -> p.seat() == e.getKey())
                        .mapToLong(JudgeHub.Presencia::vistoMs).findFirst().orElse(-1);
                // DSK-064: sin conexión, el chip ya lo dice; aquí solo va hace cuánto se le vio.
                var enlace = enlaces.get(e.getKey());
                var dice = enlace == Enlace.SIN_CONEXION ? EnlaceVista.visto(visto, ahora)
                        : EnlaceVista.estado(enlace, visto, ahora);
                ultimos.put(e.getKey(), dice);
                e.getValue().setText(dice);
            }
        };

        action.setOnAction(e -> {
            var f = fightId.get();
            if (f == null) {
                return;
            }
            int n = service.currentRound(f);
            if (n == 0) {
                onFinish.run(); // "Cerrar pelea": el resultado se cierra en su pantalla
                return;
            }
            var board = service.board(f, n);
            if (board.estado() == EstadoRound.PENDIENTE) {
                run(status, () -> service.openRound(f, n), refresh);
                return;
            }
            var missing = board.missing();
            if (missing.isEmpty()) {
                run(status, () -> service.closeRound(f, n, null), refresh);
                return;
            }
            // Doble confirmación: aviso + escribir la palabra.
            confirmarCierre(n, missing).ifPresent(text -> run(status, () -> service.closeRound(f, n, text), refresh));
        });

        end.setOnAction(e -> {
            var f = fightId.get();
            if (f != null && terminar != null) {
                var window = end.getScene() == null ? null : end.getScene().getWindow();
                run(status, () -> terminar.terminar(window, f), refresh);
            }
        });

        var timer = new Timeline(new KeyFrame(REFRESH, e -> refresh.run()));
        timer.setCycleCount(Animation.INDEFINITE);
        timer.play();
        refresh.run();
        if (proxima != null) {
            LiveRefresh.watch(root, LiveRefresh.BACKGROUND, proxima.siguiente(), sig -> {
                siguienteLeida.set(sig);
                refresh.run();
            });
        }

        // Arriba, lo que se pulsa y se mira en una fila: la esquina Roja, el round y la esquina Azul (v7 §8.2).
        Node arriba = panel == null ? ronda : tres(panel.esquina(Esquina.ROJA), ronda, panel.esquina(Esquina.AZUL));
        root.getChildren().addAll(header, aviso, next, new VBox(12, arriba, matriz));
        root.getStyleClass().add("screen");
        root.setPadding(new Insets(20));
        // Detener el refresco cuando la pantalla deja de estar en la escena.
        root.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                timer.stop();
            }
        });
        // Al entrar a la ventana y cada vez que cambia su tamaño se decide otra vez entre filas y compactas.
        Viewport.observar(root, acomodar);
        ronda.widthProperty().addListener((o, antes, ahora) -> acomodar.run());
        return root;
    }

    /** Muestra u oculta {@code n} sin que ocupe lugar al ocultarse. */
    private static void mostrar(Node n, boolean visible) {
        n.setVisible(visible);
        n.setManaged(visible);
    }

    /** Lo que decide si se redibuja: el tablero y el enlace de cada juez (no su antigüedad, que corre sola). */
    private record Dibujo(RoundService.Live live, Map<Integer, Enlace> enlaces) {}

    /** El enlace de un juez: el del hub si lo conoce; si no, el que guarda la base. */
    private static Enlace enlace(RoundService.Judge j, List<JudgeHub.Presencia> pres) {
        return pres.stream().filter(p -> p.seat() == j.seat()).map(JudgeHub.Presencia::enlace).findFirst()
                .orElse(j.connected() ? Enlace.CONECTADO : Enlace.SIN_CONEXION);
    }

    /** Tamaño de la cifra del round (v7 §3, «Cifra grande»: 44 px, tabular). */
    static final double CIFRA = 44;

    /** Ancho de una columna de round en la matriz (v7 §5.5): cabe «ROUND 3» y la marca de 28 px. */
    static final double CELDA = 96;
    /**
     * Columna de juez: igual en el encabezado y en cada fila. Mide entre {@link #JUECES_MIN} y {@link #JUECES_MAX};
     * con sitio, toma lo que sobra de la matriz y el enlace va en una línea. El nombre largo se corta con «…».
     */
    static final double JUECES_MIN = 340;
    static final double JUECES_MAX = 520;
    /** Ancho del nombre del juez dentro de su columna; lo que queda a su derecha es para el enlace y el estado. */
    static final double NOMBRE_ANCHO = 150;
    /** Ancho máximo de la pantalla En vivo: la matriz no se mide con más que esto (v7). */
    static final double PANTALLA_MAXIMA = 1100;
    /** Márgenes de la pantalla y de la tarjeta de la matriz, a cada lado: lo que la matriz no ocupa. */
    static final double MARGENES_MATRIZ = 100;
    /** Hueco entre la columna de juez y las marcas, y entre las marcas. */
    static final double HUECO = 12;
    /** Desde este ancho de columna cabe «ROUND n» entero; por debajo, el encabezado es solo el número. */
    static final double ANCHO_ROTULO_COMPLETO = 80;
    /**
     * DSK-121: desde este ancho de la columna de juez caben, en una línea, el nombre, el enlace y el chip del round.
     * Por debajo (la ventana mínima) la fila no repite el estado del round, que ya marca la columna del round abierto;
     * el juez sin conexión conserva su chip y su ayuda va como ícono.
     */
    static final double ESTADO_COMPLETO = 460;

    /**
     * Ancho que tendrá la matriz, medido desde la vista del desplazamiento y no desde su contenido: el contenido
     * (las celdas) no puede agrandar la pantalla y tapar rounds (DSK-104, P1). 0 si aún no hay vista.
     */
    static double anchoDeLaMatriz(Region root) {
        double vista = Viewport.ancho(root);
        return vista <= 0 ? 0 : Math.min(vista, PANTALLA_MAXIMA) - MARGENES_MATRIZ;
    }

    /** Ancho que ocupa {@code texto} en la fuente {@code font}: sin cortarlo ni ajustarlo. */
    static double anchoDelTexto(String texto, javafx.scene.text.Font font) {
        var medida = new javafx.scene.text.Text(texto);
        medida.setFont(font);
        return medida.getLayoutBounds().getWidth();
    }

    /** Anchos de la columna de juez y de cada columna de round dentro de una matriz de {@code anchoMatriz}. */
    record Medidas(double juez, double celda) {}

    /**
     * Con sitio, cada round mide {@link #CELDA} y la columna de juez toma lo que sobra (hasta {@link #JUECES_MAX}).
     * Sin sitio, la columna de juez se queda en {@link #JUECES_MIN} y las celdas se estrechan para que todos los
     * rounds quepan en la vista (DSK-104, P1). Sin ancho medido, van a su ancho normal.
     */
    static Medidas medidas(int rounds, double anchoMatriz) {
        if (anchoMatriz <= 0) {
            return new Medidas(JUECES_MIN, CELDA);
        }
        double libre = anchoMatriz - HUECO;
        double marcas = rounds * CELDA;
        if (libre - marcas >= JUECES_MIN) {
            if (libre - marcas < ESTADO_COMPLETO) {
                // DSK-121: antes de apretar la fila del juez, las columnas de round ceden hasta donde cabe «ROUND n».
                double celda = Math.min(CELDA, Math.max(ANCHO_ROTULO_COMPLETO,
                        Math.floor((libre - ESTADO_COMPLETO) / Math.max(1, rounds))));
                return new Medidas(libre - rounds * celda, celda);
            }
            return new Medidas(Math.min(JUECES_MAX, libre - marcas), CELDA);
        }
        return new Medidas(JUECES_MIN, Math.max(24, Math.floor((libre - JUECES_MIN) / Math.max(1, rounds))));
    }

    /**
     * DSK-059: aviso fijo bajo el encabezado mientras un juez está caído con el round abierto. No tiene botón para
     * cerrarlo: se va solo cuando el juez vuelve. Sin texto no ocupa lugar.
     */
    private static Label aviso() {
        var aviso = new Label();
        aviso.setId(AVISO_ID);
        aviso.getStyleClass().add("judge-down"); // no es «Qué sigue»: dice un estado, sin punto final
        var icon = Icons.icon("wifi-off", 18);
        icon.getStyleClass().add("accent");
        aviso.setGraphic(icon);
        aviso.setGraphicTextGap(10);
        aviso.setWrapText(true);
        aviso.setMaxWidth(Double.MAX_VALUE);
        // La caja del aviso del tema (§5.13) con borde completo en color de aviso y texto en negrita: se distingue de
        // «Qué sigue» sin franja lateral (Superficies). Va en el nodo porque el tema no tiene una regla para este aviso.
        aviso.setStyle("-fx-background-color: -sg-callout-bg; -fx-background-radius: 12px; -fx-border-radius: 12px;"
                + " -fx-border-color: -sg-pending-ink; -fx-border-width: 1px; -fx-padding: 12px 16px;"
                + " -fx-text-fill: -sg-callout-ink; -fx-font-size: 14px; -fx-font-weight: bold;");
        aviso.managedProperty().bind(aviso.textProperty().isNotEmpty());
        aviso.visibleProperty().bind(aviso.textProperty().isNotEmpty());
        return aviso;
    }

    /** Tres columnas iguales en una fila: esquina Roja, round y esquina Azul (v7 §8.2). */
    static GridPane tres(Node roja, Node centro, Node azul) {
        var grid = new GridPane();
        grid.getStyleClass().add("envivo-tres");
        grid.setHgap(16);
        for (int i = 0; i < 3; i++) {
            var columna = new ColumnConstraints();
            columna.setPercentWidth(100.0 / 3);
            columna.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(columna);
        }
        for (var n : new Node[] {roja, centro, azul}) {
            GridPane.setFillWidth(n, true);
            GridPane.setFillHeight(n, true);
        }
        grid.add(roja, 0, 0);
        grid.add(centro, 1, 0);
        grid.add(azul, 2, 0);
        grid.setMaxWidth(Double.MAX_VALUE);
        return grid;
    }

    private static void fillLive(RoundService.Live live, HBox segments, Label conteo, HBox recibidas) {
        recibidas.setVisible(true);
        int n = live.judges().size();
        var current = live.rows().stream().filter(r -> r.round() == live.current()).findFirst().orElse(null);
        int sent = 0;
        if (current != null) {
            for (var c : current.cells()) {
                if (isSent(c)) {
                    sent++;
                }
            }
        }
        conteo.setText(sent + "/" + n);

        segments.getChildren().clear();
        for (var row : live.rows()) {
            var seg = new Region();
            seg.getStyleClass().addAll("round-segment", row.round() == live.current() ? "current"
                    : row.estado() == EstadoRound.PENDIENTE ? "future" : "done");
            // Segmentos iguales que llenan la barra (v7 §5.10): cada uno toma su parte del ancho.
            seg.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(seg, Priority.ALWAYS);
            segments.getChildren().add(seg);
        }
    }

    /**
     * Una fila por juez y una columna por round (v7 §5.7). {@code compacto} la deja en una línea por juez, para
     * que la pantalla quepa sin desplazar. {@code ultimos} trae lo último que dijo el enlace de cada juez.
     */
    private static void fillJudges(RoundService.Live live, Map<Integer, Enlace> enlaces, Map<Integer, Label> estados,
            Map<Integer, String> ultimos, VBox judges, HBox columnas, boolean compact, double anchoMatriz) {
        int n = live.judges().size();
        var current = live.rows().stream().filter(r -> r.round() == live.current()).findFirst().orElse(null);
        var medidas = medidas(live.rows().size(), anchoMatriz);
        double ancheCelda = medidas.celda();
        double ancho = live.rows().size() * ancheCelda;
        encabezado(columnas, live.rows().size(), ancheCelda, medidas.juez());
        judges.getChildren().clear();
        estados.clear();
        for (int i = 0; i < n; i++) {
            var j = live.judges().get(i);
            var enlace = enlaces.get(j.seat());
            var who = "Juez " + j.seat();
            var name = new Label(j.name() == null ? who : j.name());
            name.getStyleClass().add("judge-name");
            boolean cellSent = current != null && i < current.cells().size() && isSent(current.cells().get(i));
            Node chip;
            if (enlace == Enlace.SIN_CONEXION) {
                chip = Ui.chip("Sin conexión", "neutral", "wifi-off");
            } else if (cellSent) {
                chip = Ui.chip("Enviada", "success", "check");
            } else if (current != null && current.estado() == EstadoRound.ABIERTO) {
                chip = Ui.chip("Calificando…", "pending", "clock");
            } else {
                chip = Ui.chip("En espera", "neutral", null);
            }
            if (chip instanceof Region r) {
                r.setMinWidth(Region.USE_PREF_SIZE); // el estado nunca se corta
            }
            var estado = Ui.support(ultimos.getOrDefault(j.seat(),
                    enlace == Enlace.SIN_CONEXION ? "" : EnlaceVista.texto(enlace)));
            estado.getStyleClass().add("judge-link");
            estados.put(j.seat(), estado);
            var celdas = new ArrayList<Node>();
            for (var row : live.rows()) {
                celdas.add(celda(i < row.cells().size() ? row.cells().get(i).casilla() : null, row.estado(), ancheCelda));
            }
            boolean estrecho = anchoMatriz > 0 && medidas.juez() < ESTADO_COMPLETO; // sin medir, la fila completa
            if (estrecho && enlace != Enlace.SIN_CONEXION) {
                chip = null; // el estado del round ya lo marca su columna en la matriz
            }
            judges.getChildren().add(fila(name, who, enlace, estado, chip, celdas, ancho, medidas.juez(), compact,
                    estrecho));
        }
    }

    /** Encabezado de la matriz: «JUEZ» y una columna por round, a la misma anchura que sus celdas. */
    private static void encabezado(HBox columnas, int rounds, double ancheCelda, double ancheJuez) {
        var juez = new Label("juez".toUpperCase(Locale.ROOT)); // en minúsculas en el código; se pinta en mayúsculas
        juez.getStyleClass().add("envivo-columna");
        juez.setMinWidth(ancheJuez);
        juez.setPrefWidth(ancheJuez);
        juez.setMaxWidth(ancheJuez);
        var cabeceras = new HBox();
        cabeceras.setMinWidth(rounds * ancheCelda);
        cabeceras.setPrefWidth(rounds * ancheCelda);
        for (int r = 1; r <= rounds; r++) {
            // «ROUND 3» si cabe; con muchos rounds, solo el número («10», «12»): nunca «…» (DSK-105).
            var round = new Label(ancheCelda >= ANCHO_ROTULO_COMPLETO ? "ROUND " + r : String.valueOf(r));
            round.getStyleClass().add("envivo-columna");
            round.setMinWidth(ancheCelda);
            round.setPrefWidth(ancheCelda);
            round.setAlignment(Pos.CENTER);
            cabeceras.getChildren().add(round);
        }
        columnas.setSpacing(HUECO);
        columnas.getChildren().setAll(juez, cabeceras);
    }

    /**
     * Una fila del juez: nombre, enlace y estado del round a la izquierda; sus marcas por round a la derecha. El enlace
     * y el estado van en una sola línea, el punto junto a su texto (DSK-121); si falta ancho, se acorta el nombre (con
     * «…» y su nombre completo en el tooltip), nunca el estado. Compacta, sin avatar y con el nombre y el lugar en un
     * renglón, para que quepan cinco jueces en la ventana mínima.
     */
    private static Region fila(Label name, String who, Enlace enlace, Label estado, Node chip, List<Node> celdas,
            double ancho, double ancheJuez, boolean compact, boolean estrecho) {
        // El nombre y el lugar no se parten: el espacio que sobra es para el enlace y el estado (DSK-060).
        var quien = Ui.support(who);
        quien.setWrapText(false);
        quien.setMinWidth(Region.USE_PREF_SIZE);
        // El nombre largo se corta con «…» y su nombre completo sale al pasar el ratón (DSK-104, P1).
        name.setMaxWidth(NOMBRE_ANCHO);
        name.setMinWidth(0);
        name.setTooltip(new Tooltip(name.getText()));
        Region quienes = compact ? new HBox(6, name, quien) : new VBox(2, name, quien);
        if (quienes instanceof HBox h) {
            h.setAlignment(Pos.CENTER_LEFT);
        }
        quienes.setMinWidth(0);
        var head = compact ? new HBox(quienes) : new HBox(10, Ui.avatar(name.getText()), quienes);
        head.setAlignment(Pos.CENTER_LEFT);
        head.setMinWidth(0);
        HBox.setHgrow(head, Priority.ALWAYS);
        // Sin texto (sin conexión y nunca visto) el enlace no ocupa lugar.
        estado.visibleProperty().bind(estado.textProperty().isNotEmpty());
        estado.managedProperty().bind(estado.visibleProperty());
        estado.setWrapText(false);
        estado.setMinWidth(Region.USE_PREF_SIZE);
        var linea = new HBox(8, EnlaceVista.indicador(enlace, who), estado);
        linea.setAlignment(Pos.CENTER_LEFT);
        if (enlace == Enlace.SIN_CONEXION) {
            var ayuda = HelpButton.reconnect(who); // el chip ya dice «Sin conexión»
            if (estrecho) {
                // Solo el ícono: el texto sigue para los lectores de pantalla y sale en el tooltip.
                if (ayuda.getGraphic() instanceof Parent g) {
                    g.getChildrenUnmodifiable().stream().filter(t -> t.getStyleClass().contains("reconnect-text"))
                            .forEach(t -> mostrar(t, false));
                }
                ayuda.setTooltip(new Tooltip(ayuda.getAccessibleText()));
            }
            linea.getChildren().add(ayuda);
        }
        if (chip != null) {
            linea.getChildren().add(chip);
        }
        linea.setMinWidth(Region.USE_PREF_SIZE); // el estado no se parte ni se corta: cede el nombre
        // La columna de juez mide lo mismo que su encabezado: la fila no se estira ni se encoge según su nombre.
        var info = new HBox(12, head, linea);
        info.setAlignment(Pos.CENTER_LEFT);
        info.setMinWidth(ancheJuez);
        info.setPrefWidth(ancheJuez);
        info.setMaxWidth(ancheJuez);
        var marcas = new HBox(celdas.toArray(Node[]::new));
        marcas.setMinWidth(ancho);
        marcas.setPrefWidth(ancho);
        var row = new HBox(HUECO, info, marcas);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("judge-card", "envivo-fila");
        if (compact) {
            row.getStyleClass().add(JUDGE_ROW);
        }
        row.setMinWidth(0);
        row.setPrefWidth(Region.USE_COMPUTED_SIZE); // la fila mide lo que trae; no el ancho de tarjeta de v5
        row.setMaxWidth(Double.MAX_VALUE);
        return row;
    }

    /** La marca de una casilla del round, o un guion si no hay tarjeta que marcar (pendiente o sin tarjeta). */
    private static Node celda(RoundService.Casilla c, EstadoRound estado, double ancheCelda) {
        if (estado == EstadoRound.PENDIENTE) {
            return guion("Pendiente", ancheCelda);
        }
        if (c == null) {
            return guion("Sin tarjeta", ancheCelda);
        }
        var marca = switch (c) {
            case ENVIADO -> marca("Enviado");
            case CORREGIDO -> marca("Corregido");
            case TARDIO -> marca("Tardío");
            case PENDIENTE -> marca("Calificando");
        };
        var caja = new StackPane(marca);
        caja.setMinWidth(ancheCelda);
        caja.setPrefWidth(ancheCelda);
        caja.setAlignment(Pos.CENTER);
        return caja;
    }

    private static Node guion(String nombre, double ancheCelda) {
        var guion = new Label("–");
        guion.getStyleClass().add("envivo-guion");
        guion.setAccessibleText(nombre);
        var caja = new StackPane(guion);
        caja.setMinWidth(ancheCelda);
        caja.setPrefWidth(ancheCelda);
        caja.setAlignment(Pos.CENTER);
        return caja;
    }

    /** Leyenda de la matriz: cada estado con su marca y su nombre (§5.7: el nombre va siempre al lado). */
    private static HBox leyenda() {
        var leyenda = new HBox(16);
        leyenda.setAlignment(Pos.CENTER_LEFT);
        for (var estado : List.of("Enviado", "Corregido", "Tardío", "Calificando")) {
            var nombre = Ui.support(estado);
            nombre.setMinWidth(Region.USE_PREF_SIZE); // a 1100 px se dobla el aviso de la derecha, no la palabra
            var item = new HBox(6, marca(estado), nombre);
            item.setAlignment(Pos.CENTER_LEFT);
            leyenda.getChildren().add(item);
        }
        return leyenda;
    }

    /**
     * La marca de un estado (§5.7): ícono y color juntos, nunca solo color. Enviado y Corregido van en verde, Tardío y
     * Calificando en ámbar; Calificando lleva un círculo punteado, no un ícono.
     */
    private static StackPane marca(String estado) {
        var clase = switch (estado) {
            case "Enviado", "Corregido" -> "ok";
            default -> "aviso";
        };
        Node glifo = switch (estado) {
            case "Enviado" -> Icons.icon("check", 16);
            case "Corregido" -> Icons.icon("pencil", 16);
            case "Tardío" -> Icons.icon("clock", 16);
            default -> punteado();
        };
        var marca = new StackPane(glifo);
        marca.getStyleClass().addAll("envivo-marca", clase);
        marca.setMinSize(28, 28);
        marca.setPrefSize(28, 28);
        marca.setMaxSize(28, 28);
        marca.setAccessibleText(estado);
        return marca;
    }

    private static Node punteado() {
        var circulo = new Circle(6);
        circulo.setFill(null);
        circulo.getStrokeDashArray().setAll(3d, 3d);
        circulo.getStyleClass().add("envivo-punteado");
        return new StackPane(circulo); // centrado en su marca, como el ícono de los demás estados
    }

    private static boolean isSent(RoundService.Cell c) {
        return c.casilla() == RoundService.Casilla.ENVIADO || c.casilla() == RoundService.Casilla.TARDIO
                || c.casilla() == RoundService.Casilla.CORREGIDO;
    }

    /**
     * Spec 005: con un juez sin conectar no se abre el round. Un lugar vacío (sin juez) se resuelve en Jueces o
     * bajando los jueces en Evento; un juez aprobado que se cayó se reconecta solo al abrir SIGEBOX.
     */
    static String missingJudge(RoundService.Live live) {
        for (var j : live.judges()) {
            if (j.connected()) {
                continue;
            }
            return j.name() == null
                    ? "Falta conectar al Juez " + j.seat() + ". Conéctalo en Jueces o baja los jueces en Evento si no"
                            + " va a llegar."
                    : "Falta conectar al Juez " + j.seat() + " · " + j.name() + ". Pídele que abra SIGEBOX en su"
                            + " teléfono: se reconecta solo.";
        }
        return null;
    }

    private static void fillControl(RoundService.Live live, Label estadoRonda, Cifra cifra, Label caption, Label sent,
            Button action, Label next, Label why, HBox keys) {
        int n = live.current();
        if (n == 0) {
            estadoRonda.setText("ROUNDS TERMINADOS");
            cifra.setText(live.rounds() + "/" + live.rounds());
            caption.setText("Todos cerrados");
            sent.setText("");
            action.setText("Cerrar pelea");
            shortcut(action, action.getText(), false, keys);
            Ui.next(next, "Cierra la pelea para ver el resultado.");
            action.setDisable(false);
            return;
        }
        cifra.setText(n + "/" + live.rounds());
        caption.setText("Round " + n + " de " + live.rounds());
        var row = live.row(n);
        if (row.estado() == EstadoRound.ABIERTO) {
            estadoRonda.setText("ROUND ABIERTO");
            sent.setText("Enviaron " + live.sent(n) + " de " + live.judges().size() + " jueces");
            // v7 §3.2: la acción principal en mayúsculas; el tooltip la dice en minúsculas con su atajo.
            action.setText(("Cerrar round " + n).toUpperCase(Locale.ROOT));
            shortcut(action, "Cerrar round " + n, true, keys);
            Ui.next(next, "Espera las tarjetas y cierra el round " + n + ".");
        } else {
            estadoRonda.setText("ROUND POR ABRIR");
            sent.setText("");
            action.setText("Abrir round " + n);
            shortcut(action, action.getText(), false, keys);
            var missing = missingJudge(live);
            if (missing != null) {
                why.setText(missing);
                Ui.next(next, "Conecta a todos los jueces para abrir el round " + n + ".");
                action.setDisable(true);
                return;
            }
            Ui.next(next, "Abre el round " + n + ".");
        }
        action.setDisable(false);
    }

    /**
     * Deja en el botón qué atajo lo pulsa y lo muestra en su tooltip («Abrir round 4 · Ctrl+Enter») y dibuja las
     * teclas debajo del botón, como en v7: Ctrl Shift Enter para cerrar, Ctrl Enter para abrir.
     */
    private static void shortcut(Button action, String nombre, boolean closesRound, HBox keys) {
        action.getProperties().put(CLOSES_ROUND, closesRound);
        var text = nombre + " · " + (closesRound ? "Ctrl+Mayús+Enter" : "Ctrl+Enter");
        if (action.getTooltip() == null || !text.equals(action.getTooltip().getText())) {
            action.setTooltip(new Tooltip(text)); // el mismo tooltip mientras diga lo mismo: no parpadea bajo el cursor
        }
        var teclas = new ArrayList<Node>();
        teclas.add(tecla("Ctrl"));
        if (closesRound) {
            teclas.add(tecla("Shift")); // la tecla se nombra (v7: Ctrl Shift Enter), no se dibuja una flecha
        }
        teclas.add(tecla("Enter"));
        keys.getChildren().setAll(teclas);
    }

    private static Label tecla(String texto) {
        var tecla = new Label(texto);
        tecla.getStyleClass().add("envivo-tecla");
        return tecla;
    }

    static String texto(RoundService.Casilla c) {
        return switch (c) {
            case PENDIENTE -> "Pendiente";
            case ENVIADO -> "Enviado";
            case TARDIO -> "Tardío";
            case CORREGIDO -> "Corregido";
        };
    }

    private static void run(Label status, Runnable action, Runnable refresh) {
        try {
            action.run();
            status.setText("");
        } catch (RuntimeException ex) {
            status.setText(ex.getMessage());
        }
        refresh.run();
    }

    /** DSK-058: aviso de cerrar el round {@code n} sin los jueces {@code missing}. */
    /**
     * Cerrar un round al que le faltan tarjetas: el aviso y luego la palabra, en modales de la misma ventana
     * (DSK-116). Devuelve la palabra escrita, o nada si se eligió esperar.
     */
    static java.util.Optional<String> confirmarCierre(int n, java.util.List<Integer> missing) {
        if (!Confirmacion.acepta(Confirmacion.mostrar(cierreSinJueces(n, missing)))) {
            return java.util.Optional.empty();
        }
        return Confirmacion.mostrar(palabraCierre(n));
    }

    static Alert cierreSinJueces(int n, java.util.List<Integer> missing) {
        var names = missing.stream().map(String::valueOf).toList();
        var who = names.size() == 1 ? "el juez " + names.get(0)
                : "los jueces " + String.join(", ", names.subList(0, names.size() - 1)) + " y " + names.getLast();
        var falta = names.size() == 1 ? "Falta la tarjeta d" + who + ". Si cierras, se le pedirá tardía."
                : "Faltan las tarjetas de " + who + ". Si cierras, se les pedirán tardías.";
        return Confirmacion.of(falta,
                "Cerrar round " + n + " sin " + who, "Esperar");
    }

    /** DSK-058: escribir la palabra para cerrar el round {@code n} con jueces faltantes. */
    static TextInputDialog palabraCierre(int n) {
        return Confirmacion.palabra("Escribe " + RoundService.CONFIRM_WORD + " para cerrar el round " + n,
                "Cerrar round " + n, "Esperar");
    }
}
