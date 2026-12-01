package com.sigebox.central.ui.setup;

import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.service.FightService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.help.HelpButton;
import com.sigebox.central.ui.rounds.EnlaceVista;
import com.sigebox.central.ui.theme.Skeleton;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.Pelea;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Emparejar a los jueces de la pelea que sigue (DESIGN v3 §7.1, spec 005): la pelea a la
 * izquierda, una tarjeta por lugar a la derecha (QR + código, aprobar con la huella corta, estado de
 * conexión) y el pie con la dirección para los jueces e "Iniciar pelea".
 *
 * <p>Las invitaciones se guardan entre vistas: volver a la pantalla no invalida un QR ya mostrado.
 * Solo "Nuevo código" emite uno nuevo.
 */
public final class SetupScreen {

    public static final String ID = "pelea";

    /** Marca la etiqueta de enlace que solo dice «visto hace N s» (la tarjeta sin conexión, DSK-064). */
    private static final String SOLO_VISTO = "solo-visto";

    private final FightService fights;
    private final JudgeHub hub;
    private final int port;
    private final Runnable onStart;
    private final Executor reads;
    /** Se escriben en el hilo de JavaFX y se leen en la lectura de fondo. */
    private final Map<String, FightService.Invitation> invitations = new ConcurrentHashMap<>();
    /** Códigos de vuelta (DSK-055) por lugar; se emiten solo al pulsar «Nuevo código». */
    private final Map<String, FightService.Invitation> rejoins = new ConcurrentHashMap<>();
    private volatile String host;
    /** Lleva a Evento (spec 005 §Jueces); sin él, la pantalla sin pelea no tiene botón. */
    private volatile Runnable toEvento;

    /** Lo que la pantalla dibuja; con otro valor se redibuja, con el mismo no se pierde el foco. */
    private record Snapshot(Pelea pelea, List<Integer> connected, List<FightService.Seat> seats,
            List<FightService.Invitation> invitations, String host, List<FightService.Invitation> rejoins,
            Map<Integer, String> replacements, Map<Integer, Enlace> enlaces) {
        static final Snapshot NO_FIGHT = new Snapshot(null, List.of(), List.of(), List.of(), null, List.of(), Map.of(),
                Map.of());
    }

    public SetupScreen(FightService fights, JudgeHub hub, int port, Runnable onStart) {
        this(fights, hub, port, onStart, LiveRefresh.BACKGROUND);
    }

    /** Con las lecturas en {@code reads}: mientras no llegan, la pantalla muestra su skeleton. */
    public SetupScreen(FightService fights, JudgeHub hub, int port, Runnable onStart, Executor reads) {
        this.fights = fights;
        this.hub = hub;
        this.port = port;
        this.onStart = onStart;
        this.reads = reads;
    }

    /** Sin pelea, la pantalla ofrece "Ir a Evento", que corre {@code go}. */
    public void alEvento(Runnable go) {
        this.toEvento = go;
    }

    /** Registra la pantalla bajo {@code id} (los pasos "Pelea" y "Jueces" pueden compartirla). */
    public void register(Screens<Node> screens, String id, String title) {
        screens.register(id, title, this::build);
    }

    Node build() {
        var status = Ui.support("");
        var left = new VBox(16, Skeleton.lines(3));
        // 260 + 24 + 3 × 240 + 2 × 16 = 1036: los 3 lugares caben en una fila dentro de 1100 px.
        left.setPrefWidth(260);
        left.setMinWidth(260);
        // Las tarjetas se reparten todo el ancho de la fila, alineadas arriba.
        var seats = new HBox(16, Skeleton.block(240, 200));
        seats.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(seats, Priority.ALWAYS);
        var footer = new HBox(16);
        footer.setAlignment(Pos.CENTER_LEFT);
        var next = Ui.next("Espera a que se lea la pelea.");
        var root = new VBox(16, Ui.screenTitle("Jueces"), next, new HBox(24, left, seats), footer, status);
        // DSK-059: «visto hace N s» corre cada segundo en su etiqueta; la tarjeta no se redibuja (no pierde el foco).
        var estados = new ConcurrentHashMap<Integer, Label>();
        var fight = new String[1];
        var tick = new Timeline(new KeyFrame(Duration.seconds(1), e -> vistos(fight[0], estados)));
        tick.setCycleCount(Animation.INDEFINITE);
        tick.play();
        root.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                tick.stop();
            } else {
                tick.play();
            }
        });

        LiveRefresh.watch(root, reads, this::read, s -> {
            if (s.pelea() == null) {
                // Spec 005: las peleas se crean en Evento; aquí solo se empareja la que sigue.
                Ui.next(next, "Crea la pelea en Evento para emparejar a los jueces.");
                var card = Ui.card(Ui.cardTitle("Pelea"),
                        Ui.support("Las peleas del evento se agregan en Evento. Al iniciar la siguiente, aparece aquí."));
                var go = toEvento;
                if (go != null) {
                    var toEventoButton = Ui.primary("Ir a Evento");
                    toEventoButton.setOnAction(e -> go.run());
                    card.getChildren().add(toEventoButton);
                }
                LiveRefresh.swap(left, List.of(card));
                LiveRefresh.swap(seats, List.of(Ui.support("Crea la pelea en Evento para ver el código de cada lugar.")));
                footer.getChildren().clear();
                estados.clear();
                fight[0] = null;
                return;
            }
            var id = s.pelea().id();
            Ui.next(next, nextStep(s));
            LiveRefresh.swap(left, List.of(summary(s.pelea())));
            estados.clear();
            fight[0] = id;
            LiveRefresh.swap(seats, s.seats().stream()
                    .map(seat -> seatCard(id, seat, status, s.enlaces().get(seat.seat()), estados)).toList());
            vistos(id, estados);
            footer.getChildren().setAll(footer(id, s.connected()));
        });
        return root;
    }

    private String nextStep(Snapshot s) {
        if (s.seats().stream().anyMatch(seat -> seat.state() == FightService.SeatState.SIN_CONEXION)) {
            return "Ayuda al juez sin conexión a reconectarse.";
        }
        return fights.pendingSeats(s.pelea().id(), s.connected()) > 0
                ? "Pide a cada juez que escanee su QR y aprueba su huella."
                : "Inicia la pelea.";
    }

    private Snapshot read() {
        var active = fights.active();
        if (active.isEmpty()) {
            return Snapshot.NO_FIGHT;
        }
        var id = active.get().id();
        var connected = hub.connectedSeats(id);
        var seats = fights.seats(id, connected);
        var replacements = new java.util.TreeMap<Integer, String>();
        for (var seat : seats) {
            if (seat.state() != FightService.SeatState.SIN_CONEXION) {
                rejoins.remove(key(id, seat.seat())); // ya volvió o cambió: ese código no se vuelve a mostrar
            }
            hub.replacementFingerprint(id, seat.seat()).ifPresent(fp -> replacements.put(seat.seat(), fp));
        }
        var enlaces = new java.util.TreeMap<Integer, Enlace>();
        for (var p : hub.presencia(id)) {
            enlaces.put(p.seat(), p.enlace());
        }
        return new Snapshot(active.get(), connected, seats, List.copyOf(invitations.values()), host,
                List.copyOf(rejoins.values()), Map.copyOf(replacements), Map.copyOf(enlaces));
    }

    /** Escribe en cada etiqueta de estado su enlace y hace cuánto se vio al juez. */
    private void vistos(String fightId, Map<Integer, Label> estados) {
        if (fightId == null || estados.isEmpty()) {
            return;
        }
        long ahora = hub.ahora();
        for (var p : hub.presencia(fightId)) {
            var label = estados.get(p.seat());
            if (label != null) {
                // DSK-064: en la tarjeta sin conexión el chip ya lo dice; la fila solo lleva hace cuánto se le vio.
                label.setText(label.getStyleClass().contains(SOLO_VISTO) ? EnlaceVista.visto(p.vistoMs(), ahora)
                        : EnlaceVista.estado(p.enlace(), p.vistoMs(), ahora));
            }
        }
    }

    /** DSK-059: el punto con su forma y la etiqueta «Conectado · visto hace 2 s», que corre cada segundo. */
    private static Node estado(int seat, String who, Enlace enlace, Map<Integer, Label> estados) {
        var label = Ui.support(EnlaceVista.texto(enlace));
        label.getStyleClass().add("judge-link");
        label.setWrapText(false); // «visto hace 12 s» no deja la unidad sola en otra línea
        label.setMinWidth(Region.USE_PREF_SIZE);
        estados.put(seat, label);
        var row = new HBox(6, EnlaceVista.indicador(enlace, who), label);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /** La pelea que se empareja; los jueces solo usan el código de 6 números de su lugar (spec 005). */
    private Node summary(com.sigebox.core.model.Pelea p) {
        var red = new HBox(8, Ui.cornerDot(true), Ui.body(p.esquinaRoja()));
        red.setAlignment(Pos.CENTER_LEFT);
        var blue = new HBox(8, Ui.cornerDot(false), Ui.body(p.esquinaAzul()));
        blue.setAlignment(Pos.CENTER_LEFT);
        return Ui.card(Ui.cardTitle("Pelea"), red, blue,
                Ui.support(p.rounds() + " rounds · " + p.jueces() + (p.jueces() == 1 ? " juez" : " jueces")));
    }

    private Node seatCard(String fightId, FightService.Seat s, Label status, Enlace enlace,
            Map<Integer, Label> estados) {
        var who = "Juez " + s.seat();
        var chip = switch (s.state()) {
            case SIN_CONECTAR -> Ui.chip("Sin conectar", "neutral", "wifi-off");
            case RECHAZADO -> Ui.chip("Rechazado", "neutral", null);
            case ESPERANDO_APROBACION -> Ui.chip("Esperando aprobación", "pending", "clock");
            case CONECTADO -> enlace == Enlace.RECONECTANDO ? Ui.chip("Reconectando…", "pending", "clock")
                    : Ui.chip("Conectado", "success", "check");
            case SIN_CONEXION -> Ui.chip("Sin conexión", "neutral", "wifi-off");
        };
        // El chip va debajo del título: en 240 px no caben juntos sin cortarse.
        var head = new VBox(6, Ui.cardTitle("Lugar " + s.seat()), chip);
        head.setAlignment(Pos.TOP_LEFT);
        var card = Ui.card(head, Ui.support(who));
        card.getStyleClass().add("seat-card");
        card.setPrefWidth(240);
        card.setMinWidth(220);
        card.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(card, Priority.ALWAYS); // llena el ancho de la fila
        switch (s.state()) {
            case SIN_CONECTAR, RECHAZADO -> {
                var inv = invitations.computeIfAbsent(key(fightId, s.seat()),
                        k -> fights.invite(fightId, s.seat(), host(), port));
                var code = new Label(spaced(inv.code()));
                code.getStyleClass().add("seat-code");
                code.setAccessibleText("Código " + String.join(" ", inv.code().split("")));
                var again = Ui.secondary("Nuevo código");
                again.setOnAction(e -> {
                    invitations.put(key(fightId, s.seat()), fights.invite(fightId, s.seat(), host(), port));
                    status.setText("Nuevo código para el juez " + s.seat() + ". El anterior ya no sirve.");
                });
                var qr = qr(inv.qrUri());
                qr.getStyleClass().add("seat-qr");
                var qrBox = new StackPane(qr);
                qrBox.getStyleClass().add("seat-qr-box");
                qrBox.setMaxWidth(Region.USE_PREF_SIZE);
                card.getChildren().addAll(qrBox, code, again);
            }
            case ESPERANDO_APROBACION -> {
                var approve = Ui.primary("Aprobar");
                approve.setOnAction(e -> {
                    if (!hub.approve(fightId, s.seat())) {
                        status.setText("No hay solicitud pendiente para el juez " + s.seat() + ".");
                    }
                });
                var reject = Ui.secondary("Rechazar");
                reject.setOnAction(e -> hub.reject(fightId, s.seat()));
                approve.setMaxWidth(Double.MAX_VALUE);
                reject.setMaxWidth(Double.MAX_VALUE);
                var print = Ui.numeral(s.shortFingerprint() == null ? "—" : s.shortFingerprint(), "neutral");
                card.getChildren().addAll(Ui.body(s.judgeName() == null ? "Sin nombre" : s.judgeName()),
                        Ui.field("Huella del teléfono", print),
                        Ui.support("Compárala con la que muestra el teléfono del juez."), new VBox(8, approve, reject));
            }
            case CONECTADO -> card.getChildren().addAll(Ui.body(s.judgeName()),
                    estado(s.seat(), who, enlace == null ? Enlace.CONECTADO : enlace, estados));
            case SIN_CONEXION -> {
                card.getChildren().add(Ui.body(s.judgeName()));
                if (enlace != null) {
                    // El chip ya dice «Sin conexión»: la fila solo lleva el anillo y «visto hace».
                    var row = estado(s.seat(), who, Enlace.SIN_CONEXION, estados);
                    var label = estados.get(s.seat());
                    label.setText("");
                    label.getStyleClass().add(SOLO_VISTO);
                    row.visibleProperty().bind(label.textProperty().isNotEmpty());
                    row.managedProperty().bind(row.visibleProperty());
                    card.getChildren().add(row);
                }
                card.getChildren().add(HelpButton.reconnect(who));
                var replacement = hub.replacementFingerprint(fightId, s.seat());
                if (replacement.isPresent()) {
                    // DSK-055: otro teléfono pide este lugar con el código de vuelta; el operador compara huellas.
                    var change = Ui.primary("Cambiar teléfono");
                    change.setOnAction(e -> {
                        if (hub.approveReplacement(fightId, s.seat())) {
                            status.setText("Teléfono cambiado para el juez " + s.seat() + ". El anterior ya no entra.");
                        }
                    });
                    var keep = Ui.secondary("Rechazar");
                    keep.setOnAction(e -> hub.rejectReplacement(fightId, s.seat()));
                    change.setMaxWidth(Double.MAX_VALUE);
                    keep.setMaxWidth(Double.MAX_VALUE);
                    card.getChildren().addAll(
                            Ui.field("Huella anterior", Ui.numeral(s.shortFingerprint() == null ? "—" : s.shortFingerprint(),
                                    "neutral")),
                            Ui.field("Huella nueva", Ui.numeral(replacement.get(), "neutral")),
                            Ui.support("Otro teléfono pide este lugar. Compara la huella nueva con la del teléfono."),
                            new VBox(8, change, keep));
                    return card;
                }
                var inv = rejoins.get(key(fightId, s.seat()));
                if (inv != null) {
                    var code = new Label(spaced(inv.code()));
                    code.getStyleClass().add("seat-code");
                    code.setAccessibleText("Código " + String.join(" ", inv.code().split("")));
                    var qr = qr(inv.qrUri());
                    qr.getStyleClass().add("seat-qr");
                    var qrBox = new StackPane(qr);
                    qrBox.getStyleClass().add("seat-qr-box");
                    qrBox.setMaxWidth(Region.USE_PREF_SIZE);
                    card.getChildren().addAll(qrBox, code, Ui.support("El juez lo escribe para volver a su lugar."));
                }
                var again = Ui.secondary("Nuevo código");
                again.setOnAction(e -> {
                    rejoins.put(key(fightId, s.seat()), fights.reinvite(fightId, s.seat(), host(), port));
                    status.setText("Código para que el juez " + s.seat() + " vuelva. El anterior ya no sirve.");
                });
                card.getChildren().add(again);
            }
        }
        return card;
    }

    private Node footer(String fightId, List<Integer> connected) {
        var addresses = FightService.localAddresses();
        var choose = new ComboBox<>(FXCollections.observableArrayList(addresses));
        choose.setValue(host());
        choose.setOnAction(e -> {
            if (choose.getValue() != null && !choose.getValue().equals(host)) {
                host = choose.getValue();
                invitations.clear(); // el QR lleva la IP: se emiten de nuevo
            }
        });
        int pending = fights.pendingSeats(fightId, connected);
        var start = Ui.primary("Iniciar pelea");
        start.setDisable(pending > 0);
        start.setOnAction(e -> onStart.run());
        var why = Ui.why("Falta que se conecte" + (pending == 1 ? " 1 juez." : "n " + pending + " jueces."), start);
        var address = new HBox(8, Ui.field("Dirección para los jueces", choose), Ui.support(":" + port));
        address.setAlignment(Pos.BOTTOM_LEFT);
        var sides = new HBox(16, address, Ui.grow(), start);
        sides.setAlignment(Pos.BOTTOM_LEFT); // campo y botón sobre la misma línea de abajo
        sides.setPickOnBounds(false);
        // El aviso va al centro de la fila, sin importar el ancho del campo o del botón.
        var row = new StackPane(sides, why);
        StackPane.setAlignment(why, Pos.BOTTOM_CENTER);
        HBox.setHgrow(row, Priority.ALWAYS); // el botón va al borde derecho
        return row;
    }

    /** La dirección que se da a los jueces, con su puerto: "192.168.43.1:8765" (ayuda de conexión, DSK-064). */
    public String direccion() {
        return host() + ":" + port;
    }

    private String host() {
        if (host == null) {
            host = FightService.localAddresses().getFirst();
        }
        return host;
    }

    private static String key(String fightId, int seat) {
        return fightId + "/" + seat;
    }

    /** "482913" → "482 913". */
    static String spaced(String code) {
        return code.length() == 6 ? code.substring(0, 3) + " " + code.substring(3) : code;
    }

    /** QR de 168 px con margen blanco. */
    static ImageView qr(String text) {
        var matrix = QrCode.matrix(text, QrCode.SIZE);
        var img = new WritableImage(matrix.getWidth(), matrix.getHeight());
        var w = img.getPixelWriter();
        for (int y = 0; y < matrix.getHeight(); y++) {
            for (int x = 0; x < matrix.getWidth(); x++) {
                w.setArgb(x, y, matrix.get(x, y) ? QrCode.INK : QrCode.PAPER);
            }
        }
        var view = new ImageView(img);
        view.setAccessibleText("Código QR para unirse");
        return view;
    }
}
