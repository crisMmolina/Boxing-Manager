package com.sigebox.central.ui.setup;

import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.service.FightService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.ElegirPelea;
import com.sigebox.central.ui.help.HelpButton;
import com.sigebox.central.ui.rounds.EnlaceVista;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Skeleton;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.Pelea;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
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
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Emparejar a los jueces de la pelea que sigue (spec 005; v7 en DSK-103, docs/design/v7.md §5.17 y §8.2 · 11): el
 * encabezado «PASO 2 DE 4», la dirección «IP:puerto» en grande, una tarjeta por lugar (estado con ícono, QR y código,
 * huella para aprobar, «Visto hace N s») y el pie con «Falta…» y «Iniciar pelea →».
 *
 * <p>Las invitaciones se guardan entre vistas: volver a la pantalla no invalida un QR ya mostrado.
 * Solo "Nuevo código" emite uno nuevo.
 */
public final class SetupScreen {

    public static final String ID = "pelea";

    /** Marca la etiqueta de enlace que solo dice «visto hace N s» (la tarjeta sin conexión, DSK-064). */
    private static final String SOLO_VISTO = "solo-visto";
    /** Propiedad de la etiqueta con lo que sigue al tiempo, p. ej. « · huella 3B91·A0F2» (DSK-103). */
    private static final String SUFIJO = "sufijo";
    /** Tarjetas por fila en la rejilla de jueces (v7 §8.2 · 11): con 4 o 5 jueces, la segunda fila. */
    private static final int COLUMNAS = 3;

    private final FightService fights;
    private final JudgeHub hub;
    private final int port;
    private final Runnable onStart;
    private final Executor reads;
    /** Se escriben en el hilo de JavaFX y se leen en la lectura de fondo. */
    private final Map<String, FightService.Invitation> invitations = new ConcurrentHashMap<>();
    /** Códigos de vuelta (DSK-055) por lugar; se emiten solo al pulsar «Nuevo código». */
    private final Map<String, FightService.Invitation> rejoins = new ConcurrentHashMap<>();
    /** La red preferida: la que eligió la mesa o, si no eligió, la primera que se dio. */
    private volatile String host;
    /** La IP que llevan los QR dibujados; se escribe en el hilo de JavaFX. */
    private volatile String dibujada;
    /** Lo que da {@link FightService#localAddresses} cuando la laptop no tiene ninguna red. */
    private static final String SIN_RED = "127.0.0.1";
    /** Lleva a Evento (spec 005 §Jueces); sin él, la pantalla sin pelea no tiene botón. */
    private volatile Runnable toEvento;
    /** Número de pelea del evento (spec 012); por defecto, ninguno. Ver {@link #alNumeroDePelea}. */
    private volatile Function<String, Optional<Integer>> numeroDePelea = id -> Optional.empty();
    private volatile ElegirPelea.Cambio cambio;
    /** Las IP de la laptop, la más probable primero; las pruebas ponen las suyas. */
    private volatile Supplier<List<String>> redes = FightService::localAddresses;
    /** Avisa que la dirección para los jueces cambió (DSK-154); corre en el hilo de JavaFX. */
    private volatile Runnable alCambiarDireccion = () -> { };

    /** Lo que la pantalla dibuja; con otro valor se redibuja, con el mismo no se pierde el foco. */
    private record Snapshot(Pelea pelea, List<Integer> connected, List<FightService.Seat> seats,
            List<FightService.Invitation> invitations, String host, List<FightService.Invitation> rejoins,
            Map<Integer, String> replacements, Map<Integer, Enlace> enlaces, Map<Integer, String> huellas,
            boolean cambiable) {
        static final Snapshot NO_FIGHT = new Snapshot(null, List.of(), List.of(), List.of(), null, List.of(), Map.of(),
                Map.of(), Map.of(), false);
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

    /**
     * DSK-103: el número de pelea del evento para «PASO 2 DE 4 · PELEA N» (spec 012). App lo cablea con
     * {@code PeleasDelEvento::numero}; sin él, el eyebrow dice solo «PASO 2 DE 4».
     */
    public void alNumeroDePelea(Function<String, Optional<Integer>> numero) {
        this.numeroDePelea = numero;
    }

    /** DSK-154: corre {@code aviso} cuando la laptop cambia de red y la dirección para los jueces es otra. */
    public void alCambiarDireccion(Runnable aviso) {
        this.alCambiarDireccion = aviso;
    }

    void redes(Supplier<List<String>> redes) {
        this.redes = redes;
    }

    /** DSK-132: «Cambiar pelea» junto a «Iniciar pelea →» mientras no se abra el primer round. */
    public void alCambiarPelea(ElegirPelea.Cambio cambio) {
        this.cambio = cambio;
    }

    /**
     * DSK-151: olvida los QR y códigos ya emitidos. Tras restaurar un respaldo la central no los reconoce, y la pelea
     * abierta puede ser la misma: sin esto, su lugar seguiría mostrando un código muerto. Se emiten otros al dibujar.
     */
    public void olvidarCodigos() {
        invitations.clear();
        rejoins.clear();
    }

    /** Registra la pantalla bajo {@code id} (los pasos "Pelea" y "Jueces" pueden compartirla). */
    public void register(Screens<Node> screens, String id, String title) {
        screens.register(id, title, this::build);
    }

    Node build() {
        var status = Ui.support("");
        // DSK-103: encabezado v7 «PASO 2 DE 4 · CONECTA A LOS JUECES»; el número de pelea llega con la lectura.
        var header = new PageHeader("Conecta a los jueces").paso(2, null);
        // DSK-103: las tarjetas en filas que llenan el ancho; con 4 o 5 jueces bajan a otra fila en vez de salirse de la
        // ventana (la central no tiene barra horizontal). Las columnas las pone enRejilla según cuántos jueces hay.
        var seats = new GridPane();
        seats.setHgap(16);
        seats.setVgap(16);
        seats.getChildren().add(Skeleton.block(240, 200));
        var direccion = new VBox(12);
        var footer = new HBox(16);
        footer.setAlignment(Pos.CENTER_LEFT);
        var next = Ui.next("Espera a que se lea la pelea.");
        var root = new VBox(16, header, next, direccion, seats, footer, status);
        root.getStyleClass().add("jueces");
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
                header.context(null);
                header.action(null);
                LiveRefresh.swap(direccion, List.of(card));
                var sinLugares = Ui.support("Crea la pelea en Evento para ver el código de cada lugar.");
                enRejilla(seats, List.of(sinLugares));
                LiveRefresh.swap(seats, List.of(sinLugares));
                footer.getChildren().clear();
                estados.clear();
                fight[0] = null;
                return;
            }
            var id = s.pelea().id();
            adoptar(host()); // la de ahora: la mesa pudo elegir otra desde la lectura
            Ui.next(next, nextStep(s));
            header.paso(2, numeroDePelea.apply(id).orElse(null)).context(contexto(s.pelea()));
            estados.clear();
            fight[0] = id;
            LiveRefresh.swap(direccion, List.of(tarjetaDireccion()));
            var tarjetas = s.seats().stream()
                    .map(seat -> seatCard(id, seat, status, s.enlaces().get(seat.seat()),
                            s.huellas().get(seat.seat()), estados)).toList();
            enRejilla(seats, tarjetas);
            LiveRefresh.swap(seats, tarjetas);
            vistos(id, estados);
            var aviso = aviso(s.seats());
            footer.getChildren().setAll(aviso);
            var iniciar = iniciar(id, s.connected(), aviso);
            if (s.cambiable()) {
                var acciones = new HBox(8, cambio.boton(id, status::setText), iniciar);
                acciones.setAlignment(Pos.CENTER_RIGHT);
                header.action(acciones);
            } else {
                header.action(iniciar);
            }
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
        // DSK-103: la huella completa de cada juez aprobado (la pantalla la corta o la parte en grupos).
        var huellas = new java.util.TreeMap<Integer, String>();
        for (var seat : seats) {
            hub.huellaDelLugar(id, seat.seat()).ifPresent(h -> huellas.put(seat.seat(), h));
        }
        var cambioActual = cambio;
        return new Snapshot(active.get(), connected, seats, List.copyOf(invitations.values()), host(),
                List.copyOf(rejoins.values()), Map.copyOf(replacements), Map.copyOf(enlaces), Map.copyOf(huellas),
                cambioActual != null && cambioActual.sePuede().test(id));
    }

    /** Escribe en cada etiqueta de estado su texto y hace cuánto se vio al juez (DSK-059, DSK-103). */
    private void vistos(String fightId, Map<Integer, Label> estados) {
        if (fightId == null || estados.isEmpty()) {
            return;
        }
        long ahora = hub.ahora();
        for (var p : hub.presencia(fightId)) {
            var label = estados.get(p.seat());
            if (label == null) {
                continue;
            }
            if (label.getStyleClass().contains(SOLO_VISTO)) {
                // DSK-064: en la tarjeta sin conexión el chip ya lo dice; la fila solo lleva hace cuánto se le vio.
                label.setText(EnlaceVista.visto(p.vistoMs(), ahora));
            } else if (p.enlace() == Enlace.CONECTADO) {
                // DSK-103: «Visto hace N s», con la hora del último mensaje del lugar (JudgeHub.ultimoMensajeMs).
                long visto = hub.ultimoMensajeMs(fightId, p.seat());
                var sufijo = label.getProperties().get(SUFIJO);
                label.setText(visto < 0 ? EnlaceVista.texto(Enlace.CONECTADO)
                        : "Visto hace " + hace(ahora - visto) + (sufijo instanceof String s ? s : ""));
            } else {
                label.setText(EnlaceVista.estado(p.enlace(), p.vistoMs(), ahora));
            }
        }
    }

    /** «2 s» o «3 min», como en el resto de la central. */
    static String hace(long ms) {
        long segundos = Math.max(0, ms / 1000);
        return segundos < 60 ? segundos + " s" : segundos / 60 + " min";
    }

    /** DSK-103: el texto del estado con su antigüedad, que corre cada segundo sin redibujar la tarjeta. */
    private static Label estado(int seat, Enlace enlace, Map<Integer, Label> estados) {
        var label = Ui.support(EnlaceVista.texto(enlace));
        label.getStyleClass().add("judge-link");
        // En una tarjeta angosta la línea («Visto hace 3 s · huella 3B91·A0F2») puede partirse, pero no recortarse.
        label.setWrapText(true);
        estados.put(seat, label);
        return label;
    }

    /**
     * DSK-103 (§5.7): el estado sin texto, un círculo suave de 28 px con su ícono. El nombre del estado va en la
     * etiqueta de accesibilidad: el estado no depende solo del color.
     */
    static Node estadoIcono(FightService.SeatState st, Enlace enlace) {
        String nombre;
        String icono;
        String variante;
        if (st == FightService.SeatState.CONECTADO && enlace == Enlace.RECONECTANDO) {
            nombre = "Reconectando…";
            icono = "clock";
            variante = "juez-ambar";
        } else if (st == FightService.SeatState.CONECTADO) {
            nombre = "Conectado";
            icono = "wifi";
            variante = "juez-verde";
        } else if (st == FightService.SeatState.ESPERANDO_APROBACION) {
            nombre = "Esperando aprobación";
            icono = "clock";
            variante = "juez-ambar";
        } else {
            nombre = switch (st) {
                case SIN_CONECTAR -> "Sin conectar";
                case RECHAZADO -> "Rechazado";
                default -> "Sin conexión";
            };
            icono = "wifi-off";
            variante = "juez-gris";
        }
        var glifo = Icons.icon(icono, 16);
        glifo.getStyleClass().add(variante);
        var box = new StackPane(glifo);
        box.getStyleClass().addAll("juez-estado", variante);
        box.setMinSize(28, 28);
        box.setPrefSize(28, 28);
        box.setMaxSize(28, 28);
        box.setAccessibleText(nombre);
        return box;
    }

    /** DSK-103: «Falta conectar al Juez 3 y aprobar al Juez 2 para iniciar la pelea.», o el aviso de que está todo. */
    static String falta(List<FightService.Seat> seats) {
        var conectar = seats.stream()
                .filter(s -> s.state() == FightService.SeatState.SIN_CONECTAR
                        || s.state() == FightService.SeatState.RECHAZADO
                        || s.state() == FightService.SeatState.SIN_CONEXION)
                .map(FightService.Seat::seat).toList();
        var aprobar = seats.stream().filter(s -> s.state() == FightService.SeatState.ESPERANDO_APROBACION)
                .map(FightService.Seat::seat).toList();
        var partes = new ArrayList<String>();
        if (!conectar.isEmpty()) {
            partes.add("conectar " + jueces(conectar));
        }
        if (!aprobar.isEmpty()) {
            partes.add("aprobar " + jueces(aprobar));
        }
        return partes.isEmpty() ? "Todos los jueces están conectados y aprobados. Puedes iniciar la pelea."
                : "Falta " + String.join(" y ", partes) + " para iniciar la pelea.";
    }

    /** «al Juez 3», «a los Jueces 1, 2 y 3». */
    private static String jueces(List<Integer> lugares) {
        if (lugares.size() == 1) {
            return "al Juez " + lugares.get(0);
        }
        var nums = lugares.stream().map(String::valueOf).toList();
        return "a los Jueces " + String.join(", ", nums.subList(0, nums.size() - 1)) + " y " + nums.get(nums.size() - 1);
    }

    /** La pelea que se empareja, en el encabezado: «Rojo vs Azul · 3 rounds · 3 jueces». */
    private static String contexto(Pelea p) {
        return p.esquinaRoja() + " vs " + p.esquinaAzul() + " · " + p.rounds() + " rounds · " + p.jueces()
                + (p.jueces() == 1 ? " juez" : " jueces");
    }

    /** {@code huella} es la huella completa del juez aprobado del lugar, o {@code null} si no hay. */
    private Node seatCard(String fightId, FightService.Seat s, Label status, Enlace enlace, String huella,
            Map<Integer, Label> estados) {
        var who = "Juez " + s.seat();
        // §5.17: «JUEZ N» a la izquierda y el estado con ícono a la derecha; sin chip con texto dentro.
        var head = new HBox(8, Ui.cardTitle("JUEZ " + s.seat()), Ui.grow(), estadoIcono(s.state(), enlace));
        head.setAlignment(Pos.CENTER_LEFT);
        var card = new VBox(12, head);
        card.getStyleClass().addAll("seat-card", "juez-tarjeta");
        if (s.state() == FightService.SeatState.ESPERANDO_APROBACION) {
            card.getStyleClass().add("juez-pendiente"); // borde ámbar de 2 px
        }
        card.setMaxWidth(Double.MAX_VALUE); // llena su celda de la rejilla
        switch (s.state()) {
            case SIN_CONECTAR, RECHAZADO -> {
                var inv = invitations.computeIfAbsent(key(fightId, s.seat()),
                        k -> fights.invite(fightId, s.seat(), host(), port));
                var again = Ui.secondary("Nuevo código");
                again.setOnAction(e -> {
                    invitations.put(key(fightId, s.seat()), fights.invite(fightId, s.seat(), host(), port));
                    status.setText("Nuevo código para el juez " + s.seat() + ". El anterior ya no sirve.");
                });
                again.setMaxWidth(Double.MAX_VALUE);
                card.getChildren().addAll(qrBox(inv.qrUri()), eyebrow("CÓDIGO"), codigo(inv.code()), again);
            }
            case ESPERANDO_APROBACION -> {
                var approve = Ui.primary("Aprobar");
                approve.getStyleClass().add("aprobar"); // marino en los dos temas (v7 §5.15 y §5.17)
                approve.setOnAction(e -> {
                    if (!hub.approve(fightId, s.seat())) {
                        status.setText("No hay solicitud pendiente para el juez " + s.seat() + ".");
                    }
                });
                var reject = Ui.secondary("Rechazar");
                reject.setOnAction(e -> hub.reject(fightId, s.seat()));
                // Cada botón con su ancho natural: en una tarjeta angosta el segundo baja de fila, sin cortar el texto.
                approve.setMinWidth(Region.USE_PREF_SIZE);
                reject.setMinWidth(Region.USE_PREF_SIZE);
                card.getChildren().addAll(Ui.body(s.judgeName() == null ? "Sin nombre" : s.judgeName()),
                        Ui.support("Compara la huella con la de su teléfono:"),
                        huellaGrupos(huella == null ? null : huellaEnGrupos(huella)),
                        new FlowPane(8, 8, approve, reject));
            }
            case CONECTADO -> {
                // Iniciales, nombre y «Visto hace N s» (se actualiza cada segundo, sin redibujar la tarjeta).
                var nombre = s.judgeName() == null ? "Sin nombre" : s.judgeName();
                var visto = estado(s.seat(), enlace == null ? Enlace.CONECTADO : enlace, estados);
                if (huella != null) {
                    // §5.17: «Visto hace N s · huella XXXX·XXXX»; la parte de la huella no cambia, solo el tiempo.
                    visto.getProperties().put(SUFIJO, " · huella " + huellaCorta(huella));
                }
                var texto = new VBox(2, Ui.body(nombre), visto);
                var fila = new HBox(12, Ui.avatar(nombre), texto);
                fila.setAlignment(Pos.CENTER_LEFT);
                card.getChildren().add(fila);
            }
            case SIN_CONEXION -> {
                card.getChildren().add(Ui.body(s.judgeName()));
                if (enlace != null) {
                    // El ícono ya dice «Sin conexión»: la línea solo lleva «visto hace», si lo hay.
                    var label = estado(s.seat(), Enlace.SIN_CONEXION, estados);
                    label.setText("");
                    label.getStyleClass().add(SOLO_VISTO);
                    label.visibleProperty().bind(label.textProperty().isNotEmpty());
                    label.managedProperty().bind(label.visibleProperty());
                    card.getChildren().add(label);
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
                            Ui.field("Huella nueva", huellaGrupos(hub.replacementHuella(fightId, s.seat())
                                    .map(SetupScreen::huellaEnGrupos).orElse(null))),
                            Ui.support("Otro teléfono pide este lugar. Compara la huella nueva con la del teléfono."),
                            new VBox(8, change, keep));
                    return card;
                }
                var inv = rejoins.get(key(fightId, s.seat()));
                if (inv != null) {
                    card.getChildren().addAll(qrBox(inv.qrUri()), eyebrow("CÓDIGO"), codigo(inv.code()),
                            Ui.support("El juez lo escribe para volver a su lugar."));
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

    /**
     * DSK-103: «DIRECCIÓN PARA LOS JUECES» con «IP:puerto» en 32 px, la red que se elige y la nota del Wi-Fi. El QR
     * lleva la IP: al cambiarla se emiten las invitaciones de nuevo.
     */
    private Node tarjetaDireccion() {
        var grande = new Label(direccion().replace(":", " : "));
        grande.getStyleClass().add("direccion-ip");
        grande.setMinWidth(Region.USE_PREF_SIZE); // es lo que el juez teclea: nunca se corta; cede la nota (DSK-147)
        var izquierda = new VBox(8, eyebrow("DIRECCIÓN PARA LOS JUECES"), grande);
        var addresses = redes.get();
        if (addresses.size() > 1) {
            // Con varias redes, la laptop elige cuál da a los jueces; el QR lleva esa IP.
            var choose = new ComboBox<>(FXCollections.observableArrayList(addresses));
            choose.setValue(host());
            choose.setOnAction(e -> {
                if (choose.getValue() != null && !choose.getValue().equals(host)) {
                    host = choose.getValue();
                    invitations.clear(); // el QR lleva la IP: se emiten de nuevo
                    grande.setText(direccion().replace(":", " : "));
                }
            });
            izquierda.getChildren().add(Ui.field("Red de esta laptop", choose));
        }
        var nota = Ui.support("Los teléfonos deben estar en el mismo Wi\u2011Fi que esta laptop.");
        nota.setWrapText(true);
        var card = new HBox(16, izquierda, Ui.grow(), nota);
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().add("direccion-card");
        return card;
    }

    /** «Falta conectar al Juez 3 y aprobar al Juez 2 para iniciar la pelea.»: siempre visible, en contorno. */
    private static Label aviso(List<FightService.Seat> seats) {
        var aviso = Ui.support(falta(seats));
        aviso.getStyleClass().add("jueces-aviso");
        aviso.setWrapText(true);
        aviso.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(aviso, Priority.ALWAYS); // ocupa la fila, como en la referencia
        return aviso;
    }

    /**
     * «Iniciar pelea →» en el encabezado (gris mientras falte un juez, rojo cuando esté listo). El aviso queda enlazado
     * al botón deshabilitado, como cualquier «por qué» de la central ({@link Ui#WHY}).
     */
    private Node iniciar(String fightId, List<Integer> connected, Label aviso) {
        int pending = fights.pendingSeats(fightId, connected);
        var start = Ui.primary("Iniciar pelea →");
        start.getStyleClass().add("accion-principal");
        start.setMinWidth(Region.USE_PREF_SIZE); // junto a «Cambiar pelea» no se corta en la ventana mínima
        start.setDisable(pending > 0);
        start.setOnAction(e -> onStart.run());
        start.getProperties().put(Ui.WHY, aviso);
        return start;
    }

    /** La dirección que se da a los jueces, con su puerto: "192.168.43.1:8765" (ayuda de conexión, DSK-064). */
    public String direccion() {
        return host() + ":" + port;
    }

    /**
     * La IP que se da ahora: la preferida mientras la laptop la tenga; si no, la más probable (DSK-154). Así regresa
     * sola cuando el hotspot vuelve, aunque haya otro adaptador. Sin ninguna red se queda la última dibujada: un corte
     * breve no cambia los QR.
     */
    private String host() {
        var preferida = host;
        var activas = redes.get();
        var ultima = dibujada;
        if (SIN_RED.equals(activas.getFirst())) {
            return ultima == null ? SIN_RED : ultima;
        }
        return preferida != null && activas.contains(preferida) ? preferida : activas.getFirst();
    }

    /** Al dibujar: si la IP cambió, olvida los QR (la llevan dentro) y avisa. En el hilo de JavaFX. */
    private void adoptar(String actual) {
        if (host == null && !SIN_RED.equals(actual)) {
            host = actual;
        }
        boolean otra = dibujada != null && !dibujada.equals(actual);
        dibujada = actual;
        if (otra) {
            olvidarCodigos();
            alCambiarDireccion.run();
        }
    }

    private static String key(String fightId, int seat) {
        return fightId + "/" + seat;
    }

    /**
     * DSK-103: la huella que compara el operador, igual que la del teléfono (WaitingText.grupos): las primeras 16 hex
     * de {@code DeviceProof.fingerprint} en mayúsculas, en 4 grupos de 4 («7F3A C21E 09B4 D85A»).
     */
    static String huellaEnGrupos(String fingerprint) {
        var hex = fingerprint.substring(0, 16).toUpperCase(java.util.Locale.ROOT);
        return hex.substring(0, 4) + " " + hex.substring(4, 8) + " " + hex.substring(8, 12) + " " + hex.substring(12);
    }

    /** DSK-103 (§5.17): los 8 primeros hex en mayúsculas, «3B91·A0F2», para la tarjeta conectada. */
    static String huellaCorta(String fingerprint) {
        var hex = fingerprint.substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        return hex.substring(0, 4) + "·" + hex.substring(4);
    }

    /** QR de 96 px (§5.17) sobre su caja blanca, con las clases de la central. */
    private static StackPane qrBox(String uri) {
        var qr = qr(uri);
        qr.getStyleClass().add("seat-qr");
        qr.setFitWidth(96);
        qr.setFitHeight(96);
        qr.setSmooth(false); // el QR se ve nítido en 96 px: sin suavizar los módulos
        var box = new StackPane(qr);
        box.getStyleClass().add("seat-qr-box");
        box.setMaxWidth(Region.USE_PREF_SIZE);
        return box;
    }

    /** El código de 6 números en dos grupos, grande y de solo lectura (§5.8). */
    private static Label codigo(String code) {
        var label = new Label(spaced(code));
        label.getStyleClass().add("seat-code");
        label.setAccessibleText("Código " + String.join(" ", code.split("")));
        return label;
    }

    /**
     * Reparte las tarjetas en filas de hasta {@link #COLUMNAS} lugares y, dentro de cada fila, en columnas que llenan el
     * ancho: 2 jueces son dos mitades; 4, dos filas de dos; 5, una fila de tres y otra de dos.
     */
    private static void enRejilla(GridPane rejilla, List<? extends Node> nodos) {
        int filas = Math.max(1, (int) Math.ceil(nodos.size() / (double) COLUMNAS));
        int columnas = Math.max(1, (int) Math.ceil(nodos.size() / (double) filas));
        rejilla.getColumnConstraints().clear();
        for (int i = 0; i < columnas; i++) {
            var columna = new ColumnConstraints();
            columna.setPercentWidth(100.0 / columnas);
            columna.setHgrow(Priority.ALWAYS);
            rejilla.getColumnConstraints().add(columna);
        }
        for (int i = 0; i < nodos.size(); i++) {
            GridPane.setColumnIndex(nodos.get(i), i % columnas);
            GridPane.setRowIndex(nodos.get(i), i / columnas);
        }
    }

    /**
     * DSK-103 (§5.9): la huella en sus grupos, cada uno en su celda. En una tarjeta angosta las celdas bajan a otra fila
     * (2 × 2) en vez de recortarse: es lo que se compara para aprobar. «—» mientras no se conoce.
     */
    private static FlowPane huellaGrupos(String grupos) {
        var celdas = new FlowPane(6, 6);
        celdas.setAlignment(Pos.CENTER_LEFT);
        if (grupos == null) {
            celdas.getChildren().add(new Label("—"));
            return celdas;
        }
        for (var grupo : grupos.split(" ")) {
            var celda = new Label(grupo);
            celda.getStyleClass().add("huella-grupo");
            celdas.getChildren().add(celda);
        }
        return celdas;
    }

    /** Eyebrow de la tarjeta de juez («CÓDIGO», «DIRECCIÓN…»): 12 px, mayúsculas, espaciado. */
    private static Label eyebrow(String text) {
        var label = new Label(text);
        label.getStyleClass().add("jueces-eyebrow");
        return label;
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
