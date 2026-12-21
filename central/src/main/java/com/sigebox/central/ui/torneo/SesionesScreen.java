package com.sigebox.central.ui.torneo;

import com.sigebox.central.export.ReporteSesion;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.SesionService.Esquina;
import com.sigebox.central.service.SesionService.PeleaSesion;
import com.sigebox.central.service.SesionService.Sesion;
import com.sigebox.central.ui.Labels;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.result.Exportar;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Motion;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Sesiones del evento (spec 011 §E, DESIGN §7.12): una sesión a la vez, con sus combates en el orden de la sesión.
 * Cada fila dice el número de pelea, la división, Roja arriba y Azul abajo, y a la derecha el resultado explícito
 * (§7.6) o el chip de estado. Desde ⋯ se pelea en vivo, se captura el resultado de papel, se sube, se baja o se
 * mueve a otra sesión; Alt+↑/↓ sube y baja la fila con el foco, y arrastrar por la agarradera la suelta en el lugar
 * de otra fila. Todo lo guarda {@link SesionService}.
 */
public final class SesionesScreen {

    public static final String ID = "sesiones";

    static final String VACIO = "Aún no hay sesiones. Aparecen cuando una llave tiene su sorteo.";
    static final String ERROR_ORDEN = "No se guardó el nuevo orden. Quedó como estaba.";
    static final String YA_EN_VIVO = "Ya hay una pelea en vivo.";
    static final String DESCARGAR = "Descargar sesión (PDF / Excel)";

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static final String FOCO = "-fx-border-color: -sg-accent; -fx-border-width: 2px; -fx-border-radius: 16px;"
            + " -fx-padding: 6px 10px 6px 10px;";

    /** Resultado de papel elegido en el diálogo. */
    public record Papel(Ganador ganador, Metodo metodo, Integer round, Votos votos) {}

    /** Lo que abre la pantalla fuera de ella; las pruebas pasan respuestas fijas. */
    public interface Acciones {

        /** Lleva a la pelea en vivo recién creada (en la app, a Jueces). */
        void enVivo(Pelea pelea);

        /** El resultado de papel de la pelea; vacío si se cancela. */
        Optional<Papel> papel(PeleaSesion pelea);

        /** La sesión a la que se mueve la pelea, entre 1 y {@code sesiones} + 1; vacío si se cancela. */
        OptionalInt sesion(PeleaSesion pelea, int sesiones);

        /**
         * Guarda el reporte de la sesión con {@code nombre} sugerido; devuelve el nombre del archivo guardado o
         * {@code null} si se canceló. En la app, el diálogo de archivo ({@link Exportar#DIALOGO}).
         */
        default String guardar(Window owner, String nombre, byte[] datos) throws IOException {
            return Exportar.DIALOGO.guardar(owner, nombre, datos);
        }
    }

    private final TorneoQuery query;
    private final SesionService sesiones;
    private final Consumer<String> go;
    private final Acciones acciones;

    private final VBox raiz = new VBox(16);
    private Integer elegida;
    private String aviso;
    private Runnable reintentar;
    /** La pelea que tenía el foco antes de pintar de nuevo (Alt+↑/↓ la sigue). */
    private Long foco;
    /** La pelea que se arrastra por su agarradera. */
    private PeleaSesion arrastrada;

    public SesionesScreen(TorneoQuery query, SesionService sesiones, Consumer<String> go, Acciones acciones) {
        this.query = query;
        this.sesiones = sesiones;
        this.go = go;
        this.acciones = acciones;
        raiz.getStyleClass().add("torneo-sesiones");
    }

    /** Registra Sesiones; cada vez que se abre lee las sesiones de nuevo. */
    public static void register(Screens<Node> screens, TorneoQuery query, SesionService sesiones, Consumer<String> go,
            Acciones acciones) {
        screens.register(ID, "Sesiones", () -> new SesionesScreen(query, sesiones, go, acciones).build());
    }

    /** Las acciones de la app: la pelea en vivo lleva a {@code alPelear}; papel y sesión con diálogos sencillos. */
    public static Acciones acciones(Runnable alPelear) {
        return new Acciones() {
            @Override
            public void enVivo(Pelea pelea) {
                alPelear.run();
            }

            @Override
            public Optional<Papel> papel(PeleaSesion pelea) {
                return dialogoPapel(pelea);
            }

            @Override
            public OptionalInt sesion(PeleaSesion pelea, int cuantas) {
                var opciones = new ArrayList<String>();
                for (int k = 1; k <= cuantas + 1; k++) {
                    if (k != pelea.sesion()) {
                        opciones.add("Sesión " + k);
                    }
                }
                var d = new ChoiceDialog<>(opciones.get(0), opciones);
                d.setTitle("Mover a otra sesión");
                d.setHeaderText("Pelea " + pelea.numero() + " · " + TorneoQuery.titulo(pelea.division()));
                d.setContentText("Sesión");
                return d.showAndWait().map(s -> OptionalInt.of(Integer.parseInt(s.substring(7))))
                        .orElse(OptionalInt.empty());
            }
        };
    }

    public Node build() {
        pintar();
        return raiz;
    }

    // ------------------------------------------------------------------ pintar

    private void pintar() {
        var header = new PageHeader("Sesiones");
        var next = Ui.next("");
        var evento = query.evento().orElse(null);
        if (evento == null) {
            Ui.next(next, "Crea el evento en Evento.");
            raiz.getChildren().setAll(header, next, Ui.card(Ui.cardTitle("Aún no hay evento."),
                    Ui.support("Las sesiones salen de las llaves de un evento.")));
            return;
        }
        header.context(query.nombreEvento(evento) + " · Sesiones");
        List<Sesion> todas;
        try {
            todas = sesiones.sesiones(evento);
        } catch (RuntimeException ex) {
            Ui.next(next, "Vuelve a intentarlo.");
            aviso = "No se pudieron leer las sesiones. Nada cambió.";
            reintentar = this::pintar;
            raiz.getChildren().setAll(header, next, aviso());
            return;
        }
        if (todas.isEmpty()) {
            Ui.next(next, "Sortea una llave en Divisiones.");
            var ir = Ui.primary("Ir a Divisiones");
            ir.setOnAction(e -> go.accept(DivisionesScreen.ID));
            header.action(ir);
            var vacio = Ui.card(Ui.cardTitle(VACIO),
                    Ui.support("La sesión 1 reúne la primera ronda de todas las divisiones; la 2, la segunda."));
            raiz.getChildren().setAll(header, next, vacio);
            return;
        }
        if (elegida == null || elegida > todas.size()) {
            elegida = todas.stream().filter(s -> !s.resuelta() && !s.peleas().isEmpty()).map(Sesion::numero)
                    .findFirst().orElse(1);
        }
        var sesion = todas.get(elegida - 1);
        boolean hayEnVivo = sesiones.hayPeleaEnVivo();
        Ui.next(next, siguiente(sesion, todas));

        var hijos = new ArrayList<Node>();
        hijos.add(header);
        hijos.add(next);
        if (aviso != null) {
            hijos.add(aviso());
        }
        hijos.add(selector(todas));
        var titulo = Ui.screenTitle("Sesión " + sesion.numero());
        titulo.getStyleClass().add("sesion-titulo");
        var avance = Ui.support(combates(sesion.peleas().size()) + " · " + sesion.conResultado() + " con resultado");
        var guardado = Ui.support("");
        var nombre = new HBox(16, titulo, avance);
        nombre.setAlignment(Pos.BASELINE_LEFT);
        var cabeza = new HBox(16, nombre, Ui.grow(), guardado, descargar(evento, sesion, guardado));
        cabeza.setAlignment(Pos.CENTER_LEFT);
        hijos.add(cabeza);

        var lista = new VBox(8);
        if (sesion.peleas().isEmpty()) {
            lista.getChildren().add(Ui.body("Esta sesión todavía no tiene peleas."));
        }
        Node conFoco = null;
        for (var p : sesion.peleas()) {
            var fila = fila(evento, p, sesion, todas.size(), hayEnVivo);
            if (foco != null && foco == p.combateId()) {
                conFoco = fila;
            }
            lista.getChildren().add(fila);
        }
        hijos.add(lista);
        if (sesion.esperan() > 0) {
            hijos.add(Ui.support(sesion.esperan() == 1 ? "1 combate espera a sus dos esquinas."
                    : sesion.esperan() + " combates esperan a sus dos esquinas."));
        }
        raiz.getChildren().setAll(hijos);
        if (conFoco != null) {
            conFoco.requestFocus();
        }
        foco = null;
    }

    private static String combates(int n) {
        return n == 1 ? "1 combate" : n + " combates";
    }

    /** «Pelea o captura la pelea 37.»: la primera de la sesión sin resultado. */
    private static String siguiente(Sesion sesion, List<Sesion> todas) {
        var enVivo = sesion.peleas().stream().filter(PeleaSesion::enVivo).findFirst();
        if (enVivo.isPresent()) {
            return "Termina la pelea " + enVivo.get().numero() + " en En vivo.";
        }
        var pendiente = sesion.peleas().stream().filter(p -> !p.conResultado()).findFirst();
        if (pendiente.isPresent()) {
            return "Pelea o captura la pelea " + pendiente.get().numero() + ".";
        }
        if (sesion.esperan() > 0) {
            return "Espera los resultados que definen las esquinas que faltan.";
        }
        if (sesion.numero() < todas.size()) {
            return "Sesión " + sesion.numero() + " resuelta. Sigue con la sesión " + (sesion.numero() + 1) + ".";
        }
        return "Todas las sesiones tienen resultado.";
    }

    private Node selector(List<Sesion> todas) {
        var box = new HBox(8);
        box.setAlignment(Pos.CENTER_LEFT);
        for (var s : todas) {
            var b = new Button("Sesión " + s.numero());
            boolean esta = s.numero() == elegida;
            b.getStyleClass().setAll("chip", esta ? "pending" : "neutral");
            if (esta) {
                // La elegida se distingue también por su borde: en claro, el relleno se parece al neutro.
                b.setStyle("-fx-border-color: -sg-accent; -fx-border-width: 1.5px; -fx-border-radius: 999px;");
            }
            if (s.resuelta()) {
                b.setGraphic(Icons.icon("check", 14));
                b.setGraphicTextGap(6);
                b.setContentDisplay(ContentDisplay.RIGHT);
            }
            b.setAccessibleText("Sesión " + s.numero() + (s.resuelta() ? ", resuelta" : ""));
            b.setOnAction(e -> {
                elegida = s.numero();
                aviso = null;
                pintar();
            });
            box.getChildren().add(b);
        }
        return box;
    }

    // ------------------------------------------------------------------ descargar

    /**
     * «Descargar sesión (PDF / Excel)»: un menú con PDF y Excel del reporte de la sesión elegida (spec 011 §F.1),
     * armado al momento con lo que dice {@link SesionService}. En {@code status} queda qué se guardó o por qué no.
     */
    private Button descargar(String evento, Sesion sesion, Label status) {
        var boton = Ui.secondary(DESCARGAR);
        boton.setGraphic(Icons.icon("file-text", 16));
        boton.setAccessibleText("Descargar la sesión " + sesion.numero() + " en PDF o en Excel");
        var menu = new ContextMenu(
                item("PDF", "pdf", boton, evento, sesion, status),
                item("Excel", "xlsx", boton, evento, sesion, status));
        boton.setContextMenu(menu);
        boton.setOnAction(e -> {
            if (boton.getScene() != null && boton.getScene().getWindow() != null) {
                menu.show(boton, Side.BOTTOM, 0, 4);
            }
        });
        return boton;
    }

    private MenuItem item(String texto, String ext, Button boton, String evento, Sesion sesion, Label status) {
        var item = new MenuItem(texto);
        item.setOnAction(e -> {
            try {
                var reporte = ReporteSesion.de(query.nombreEvento(evento), LocalDateTime.now().format(FECHA_HORA),
                        sesion);
                byte[] datos = "pdf".equals(ext) ? reporte.pdf(java.time.Clock.systemDefaultZone()) : reporte.xlsx();
                var owner = boton.getScene() == null ? null : boton.getScene().getWindow();
                var nombre = acciones.guardar(owner, reporte.nombreArchivo() + "." + ext, datos);
                if (nombre != null) {
                    status.setText("Guardado: " + nombre);
                }
            } catch (IOException | RuntimeException ex) {
                status.setText("No se pudo guardar: " + ex.getMessage());
            }
        });
        return item;
    }

    // ------------------------------------------------------------------ fila

    private Node fila(String evento, PeleaSesion p, Sesion sesion, int cuantas, boolean hayEnVivo) {
        var agarradera = Icons.icon("grip-vertical", 18);
        agarradera.setOpacity(p.bloqueada() ? 0.3 : 1);
        var numero = Ui.numeral(String.valueOf(p.numero()), "neutral");
        numero.setStyle("-fx-font-size: 24px;");
        numero.setMinWidth(44);
        var division = Ui.body(TorneoQuery.titulo(p.division()));
        division.setWrapText(false);
        division.setMinWidth(220);
        division.setPrefWidth(220);
        var esquinas = new VBox(4, esquina(p, true), esquina(p, false));
        HBox.setHgrow(esquinas, Priority.ALWAYS);
        var estado = estado(p);
        var menu = menu(evento, p, sesion, cuantas, hayEnVivo);
        var linea = new HBox(16, agarradera, numero, division, esquinas, estado, menu);
        linea.setAlignment(Pos.CENTER_LEFT);
        linea.setMinHeight(56);
        linea.getStyleClass().addAll("cartelera-row", "sesion-fila");
        linea.setPadding(new Insets(8, 12, 8, 12));
        linea.setAccessibleText("Pelea " + p.numero() + ", " + TorneoQuery.titulo(p.division()) + ", "
                + accesible(p));
        linea.setAccessibleHelp(p.bloqueada() ? null : "Alt más flecha arriba o abajo cambia su lugar.");
        linea.setFocusTraversable(true);
        ChangeListener<Node> anillo = (o, a, dueno) -> linea.setStyle(dueno == linea ? FOCO : "");
        linea.sceneProperty().addListener((o, antes, ahora) -> {
            if (antes != null) {
                antes.focusOwnerProperty().removeListener(anillo);
            }
            if (ahora != null) {
                ahora.focusOwnerProperty().addListener(anillo);
            }
        });
        // Arrastrar por la agarradera: se suelta sobre otra fila y toma su lugar.
        if (!p.bloqueada()) {
            agarradera.setCursor(javafx.scene.Cursor.OPEN_HAND);
            agarradera.setOnDragDetected(e -> {
                arrastrada = p;
                agarradera.startFullDrag();
                e.consume();
            });
        }
        linea.setOnMouseDragReleased(e -> {
            var origen = arrastrada;
            arrastrada = null;
            if (origen != null && origen.combateId() != p.combateId() && origen.sesion() == p.sesion()) {
                mover(evento, origen, p.orden());
            }
        });
        linea.setOnKeyPressed(e -> {
            if (!e.isAltDown() || p.bloqueada()) {
                return;
            }
            if (e.getCode() == KeyCode.UP && p.orden() > 1) {
                e.consume();
                mover(evento, p, p.orden() - 1);
            } else if (e.getCode() == KeyCode.DOWN && p.orden() < sesion.peleas().size()) {
                e.consume();
                mover(evento, p, p.orden() + 1);
            }
        });
        return linea;
    }

    /** Una esquina: punto, nombre y club; el ganador en negrita con ✓, el perdedor en {@code ink_2}. */
    private static Node esquina(PeleaSesion p, boolean roja) {
        Esquina e = roja ? p.roja() : p.azul();
        var nombre = new Label(e == null ? "Por definir" : e.nombre());
        nombre.setMinWidth(Region.USE_PREF_SIZE);
        var r = p.resultado();
        boolean gano = r != null && r.ganador() == (roja ? Ganador.ROJA : Ganador.AZUL);
        boolean perdio = r != null && !gano;
        if (gano) {
            nombre.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: -sg-ink;");
            nombre.setGraphic(Icons.icon("check", 16));
            nombre.setContentDisplay(ContentDisplay.RIGHT);
            nombre.setGraphicTextGap(6);
        } else {
            nombre.setStyle("-fx-font-size: 15px; -fx-text-fill: " + (perdio ? "-sg-ink-2" : "-sg-ink") + ";");
        }
        var fila = new HBox(8, Ui.cornerDot(roja), nombre);
        if (e != null && e.club() != null && !e.club().isBlank()) {
            var club = new Label(e.club());
            club.setStyle("-fx-font-size: 13px; -fx-text-fill: -sg-ink-2;");
            fila.getChildren().add(club);
        }
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setAccessibleText("Esquina " + (roja ? "roja" : "azul") + ", " + nombre.getText()
                + (gano ? ", ganó" : ""));
        return fila;
    }

    /** A la derecha: el resultado explícito (con «Papel») o el chip de estado. */
    private static Node estado(PeleaSesion p) {
        Node out;
        if (p.enVivo()) {
            // §7.6: chip «En vivo» con un punto que late (quieto con movimiento reducido).
            var chip = Ui.chip("En vivo", "pending", null);
            var punto = new Circle(3.5);
            punto.setStyle("-fx-fill: -sg-pending-ink;");
            var latido = new Circle(3.5);
            latido.setStyle("-fx-fill: -sg-pending-ink; -fx-opacity: 0;");
            var graf = new StackPane(latido, punto);
            graf.setMinSize(10, 10);
            graf.setMaxSize(10, 10);
            Motion.pulse(latido);
            chip.setGraphic(graf);
            chip.setGraphicTextGap(6);
            out = chip;
        } else if (p.resultado() != null) {
            var linea = new Label(Labels.resultado(p.resultado()));
            linea.setStyle("-fx-font-size: 13px; -fx-font-weight: 500; -fx-text-fill: -sg-ink-2;");
            linea.setMinWidth(Region.USE_PREF_SIZE);
            var box = new HBox(8, linea);
            box.setAlignment(Pos.CENTER_RIGHT);
            if (p.papel()) {
                box.getChildren().add(Ui.chip("Papel", "neutral", null));
            }
            out = box;
        } else if (p.estado() == Avance.Estado.LISTO) {
            out = Ui.chip("Por pelear", "neutral", null);
        } else {
            out = Ui.chip("Por definir", "neutral", null);
        }
        if (out instanceof Region r) {
            r.setMinWidth(Region.USE_PREF_SIZE);
        }
        return out;
    }

    private static String accesible(PeleaSesion p) {
        String roja = p.roja() == null ? "por definir" : p.roja().nombre();
        String azul = p.azul() == null ? "por definir" : p.azul().nombre();
        var t = "esquina roja " + roja + ", esquina azul " + azul;
        if (p.enVivo()) {
            return t + ", en vivo";
        }
        if (p.resultado() != null) {
            return t + ", " + Labels.resultado(p.resultado()) + (p.papel() ? ", papel" : "");
        }
        return t + ", por pelear";
    }

    private ActionMenu menu(String evento, PeleaSesion p, Sesion sesion, int cuantas, boolean hayEnVivo) {
        var menu = new ActionMenu("Más acciones de la pelea " + p.numero());
        boolean lista = p.estado() == Avance.Estado.LISTO && p.peleaId() == null && !p.conResultado();
        // ⋯ explica lo bloqueado (DESIGN §7.12).
        String porQue = p.enVivo() ? SesionService.EN_VIVO : p.bloqueada() ? SesionService.CON_RESULTADO
                : lista && hayEnVivo ? YA_EN_VIVO : null;
        if (porQue != null) {
            menu.add(porQue, () -> { }).setDisable(true);
            menu.separator();
        }
        menu.add("Pelear en vivo", () -> act(() -> acciones.enVivo(sesiones.pelearEnVivo(evento, p.combateId())),
                "No se creó la pelea en vivo. Nada cambió.")).setDisable(!lista || hayEnVivo);
        menu.add("Capturar resultado de papel", () -> acciones.papel(p).ifPresent(r -> act(() ->
                sesiones.capturarPapel(evento, p.combateId(), r.ganador(), r.metodo(), r.round(), r.votos()),
                "No se guardó el resultado. Nada cambió."))).setDisable(!lista);
        menu.separator();
        menu.add("Subir", () -> mover(evento, p, p.orden() - 1)).setDisable(p.bloqueada() || p.orden() == 1);
        menu.add("Bajar", () -> mover(evento, p, p.orden() + 1))
                .setDisable(p.bloqueada() || p.orden() == sesion.peleas().size());
        menu.add("Mover a otra sesión", () -> acciones.sesion(p, cuantas).ifPresent(k -> {
            Runnable cambio = () -> sesiones.cambiarSesion(evento, p.combateId(), k);
            ordenar(cambio);
        })).setDisable(p.bloqueada());
        return menu;
    }

    // ------------------------------------------------------------------ acciones

    private void mover(String evento, PeleaSesion p, int lugar) {
        foco = p.combateId();
        ordenar(() -> sesiones.mover(evento, p.combateId(), lugar));
    }

    /** Un cambio de orden: si no se guarda, el aviso de §7.12 con «Reintentar». */
    private void ordenar(Runnable cambio) {
        try {
            cambio.run();
            aviso = null;
            reintentar = null;
        } catch (IllegalStateException ex) {
            aviso = ex.getMessage();
            reintentar = null;
        } catch (RuntimeException ex) {
            aviso = ERROR_ORDEN;
            reintentar = () -> ordenar(cambio);
        }
        pintar();
    }

    private void act(Runnable cambio, String error) {
        try {
            cambio.run();
            aviso = null;
        } catch (IllegalStateException | IllegalArgumentException ex) {
            aviso = ex.getMessage() == null ? error : primeraMayuscula(ex.getMessage());
        } catch (RuntimeException ex) {
            aviso = error;
        }
        reintentar = null;
        pintar();
    }

    private static String primeraMayuscula(String s) {
        var t = s.substring(0, 1).toUpperCase() + s.substring(1);
        return t.endsWith(".") ? t : t + ".";
    }

    private Node aviso() {
        var texto = new Label(aviso);
        texto.setWrapText(true);
        texto.setStyle("-fx-font-size: 14px; -fx-text-fill: -sg-ink;");
        var icono = Icons.icon("circle-alert", 18);
        icono.getStyleClass().add("pending");
        var fila = new HBox(10, icono, texto);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("sesiones-aviso");
        fila.setStyle("-fx-background-color: -sg-surface-2; -fx-background-radius: 12px; -fx-padding: 12px 16px;");
        if (reintentar != null) {
            var b = Ui.secondary("Reintentar");
            var r = reintentar;
            b.setOnAction(e -> r.run());
            fila.getChildren().addAll(Ui.grow(), b);
        }
        return fila;
    }

    // ------------------------------------------------------------------ diálogo de papel (sencillo)

    /**
     * Captura de papel mínima: ganador, método, votación y round. {@link ResultadoCombate} decide si el resultado
     * está completo; mientras no, «Guardar resultado» queda deshabilitado.
     */
    static Optional<Papel> dialogoPapel(PeleaSesion p) {
        var d = new Dialog<Papel>();
        d.setTitle("Resultado de papel");
        d.setHeaderText("Pelea " + p.numero() + " · " + TorneoQuery.titulo(p.division()));
        var guardar = new ButtonType("Guardar resultado", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, guardar);
        var ganador = new ToggleGroup();
        var roja = new RadioButton("Roja · " + (p.roja() == null ? "" : p.roja().nombre()));
        roja.setUserData(Ganador.ROJA);
        var azul = new RadioButton("Azul · " + (p.azul() == null ? "" : p.azul().nombre()));
        azul.setUserData(Ganador.AZUL);
        var ninguno = new RadioButton("Ninguno");
        ninguno.setUserData(Ganador.NINGUNO);
        for (var r : List.of(roja, azul, ninguno)) {
            r.setToggleGroup(ganador);
        }
        var metodo = new ComboBox<Metodo>();
        metodo.getItems().addAll(Metodo.values());
        metodo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(Metodo m) {
                return m == null ? "" : Labels.of(m) + (Labels.of(m).equals(m.name()) ? "" : " (" + m.name() + ")");
            }

            @Override
            public Metodo fromString(String s) {
                return null;
            }
        });
        var votos = new ComboBox<String>();
        votos.getItems().addAll("5:0", "4:1", "3:2", "3:0", "2:1");
        var round = new ComboBox<Integer>();
        round.getItems().addAll(1, 2, 3, 4, 5);
        var resumen = new Label("Elige el ganador y el método.");
        resumen.setStyle("-fx-font-weight: bold;");
        var caja = new VBox(12, Ui.field("Ganador", new HBox(12, roja, azul, ninguno)), Ui.field("Método", metodo),
                Ui.field("Votación (solo con WP)", votos), Ui.field("Round", round), resumen);
        caja.setPadding(new Insets(8));
        d.getDialogPane().setContent(caja);
        var boton = d.getDialogPane().lookupButton(guardar);
        Runnable validar = () -> {
            var r = intento(ganador, metodo, votos, round);
            boton.setDisable(r.isEmpty());
            resumen.setText(r.map(x -> Labels.resultado(new ResultadoCombate(x.ganador(), x.metodo(), x.round(),
                    x.votos(), ResultadoCombate.Origen.PAPEL)) + ".").orElse("Elige el ganador y el método."));
        };
        ganador.selectedToggleProperty().addListener((o, a, b) -> validar.run());
        metodo.valueProperty().addListener((o, a, b) -> validar.run());
        votos.valueProperty().addListener((o, a, b) -> validar.run());
        round.valueProperty().addListener((o, a, b) -> validar.run());
        validar.run();
        d.setResultConverter(b -> b == guardar ? intento(ganador, metodo, votos, round).orElse(null) : null);
        return d.showAndWait();
    }

    private static Optional<Papel> intento(ToggleGroup ganador, ComboBox<Metodo> metodo, ComboBox<String> votos,
            ComboBox<Integer> round) {
        if (ganador.getSelectedToggle() == null || metodo.getValue() == null) {
            return Optional.empty();
        }
        var g = (Ganador) ganador.getSelectedToggle().getUserData();
        var v = metodo.getValue() == Metodo.WP && votos.getValue() != null ? Votos.de(votos.getValue()) : null;
        try {
            new ResultadoCombate(g, metodo.getValue(), round.getValue(), v, ResultadoCombate.Origen.PAPEL);
            return Optional.of(new Papel(g, metodo.getValue(), round.getValue(), v));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
