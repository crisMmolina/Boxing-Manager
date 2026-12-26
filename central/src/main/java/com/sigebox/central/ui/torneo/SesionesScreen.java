package com.sigebox.central.ui.torneo;

import com.sigebox.central.export.ReporteSesion;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.SesionService.Esquina;
import com.sigebox.central.service.SesionService.PeleaSesion;
import com.sigebox.central.service.SesionService.Sesion;
import com.sigebox.central.ui.Labels;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.result.Exportar;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Modal;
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.text.TextAlignment;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Sesiones del evento (spec 011 §E, spec 013, docs/design/v7.md §8.2 receta 16, DSK-109): una tarjeta por sesión, con
 * su número, qué ronda reúne, «N de M con resultado», quién pasa por descanso, la descarga en PDF y Excel y la tabla de sus combates. Cada fila dice el
 * número de pelea, la división abreviada, la esquina Roja y la Azul con su franja y su club, y a la derecha el
 * resultado (en el color del ganador, con la insignia «papel» si vino de papel) o el estado con punto. Desde ⋯ se pelea
 * en vivo, se captura el resultado de papel, se sube, se baja o se mueve a otra sesión; Alt+↑/↓ sube y baja la fila con
 * el foco, y arrastrar por la agarradera la suelta en el lugar de otra fila. Todo lo guarda {@link SesionService}.
 */
public final class SesionesScreen {

    public static final String ID = "sesiones";

    static final String VACIO = "Aún no hay sesiones. Aparecen cuando una llave tiene su sorteo.";
    static final String ERROR_ORDEN = "No se guardó el nuevo orden. Quedó como estaba.";
    static final String YA_EN_VIVO = "Ya hay una pelea en vivo.";
    static final String AYUDA = "La sesión 1 reúne la primera ronda de todas las divisiones; la 2, la segunda."
            + " Reordena con Alt + flecha.";
    /** Qué es la sesión 1, junto a su título (spec 014, punto 8). */
    static final String PRIMERAS = "primeras peleas de cada división";
    /** Lo que se dice bajo el nombre de una esquina que todavía no sale del combate anterior (referencia torneo p.3). */
    static final String DEFINE = "Espera el resultado que define esta esquina";

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /** Anchos de las columnas: el encabezado y cada fila usan los mismos, para que queden alineados (§5.5). */
    private static final double ANCHO_MANIJA = 20;
    private static final double ANCHO_NUMERO = 44;
    // Mínimos (a 1100 px, el ancho mínimo de la app, la fila entera debe caber) y preferidos (con espacio, los nombres
    // van en una línea). Encabezado y filas usan los mismos, para que las columnas queden alineadas.
    private static final double ANCHO_DIVISION = 110;
    private static final double PREF_DIVISION = 150;
    private static final double ANCHO_ESQUINA = 120;
    private static final double PREF_ESQUINA = 200;
    private static final double ANCHO_RESULTADO = 170;
    private static final double ANCHO_MENU = 44;
    private static final double SEPARACION = 10;

    private static final Map<String, String> ABREVIADAS = Map.of("Femenil", "Fem", "Varonil", "Var", "Juvenil", "Juv");

    private static final Map<Integer, String> RONDAS = Map.of(1, "Primera ronda", 2, "Segunda ronda", 3,
            "Tercera ronda", 4, "Cuarta ronda", 5, "Quinta ronda", 6, "Sexta ronda", 7, "Séptima ronda", 8,
            "Octava ronda");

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
        raiz.getStyleClass().addAll("torneo-sesiones", "sesiones-v7");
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
                var lista = new ComboBox<>(FXCollections.observableArrayList(opciones));
                lista.setValue(opciones.get(0));
                lista.setMaxWidth(Double.MAX_VALUE);
                var contenido = new VBox(12, Ui.body("Pelea " + pelea.numero() + " · "
                        + TorneoQuery.titulo(pelea.division())), Ui.field("Sesión", lista));
                var aceptado = new Modal("Mover a otra sesión", contenido, "Mover").mostrar();
                return aceptado && lista.getValue() != null
                        ? OptionalInt.of(Integer.parseInt(lista.getValue().substring(7)))
                        : OptionalInt.empty();
            }
        };
    }

    public Node build() {
        pintar();
        return raiz;
    }

    // ------------------------------------------------------------------ pintar

    /**
     * La ayuda bajo el título, alineada a la izquierda. La columna es «screen» (.screen = top-center): sin llenar el
     * ancho, la etiqueta se centra en la columna.
     */
    private static Label ayuda() {
        var ayuda = Ui.support(AYUDA);
        ayuda.setMaxWidth(Double.MAX_VALUE);
        ayuda.setAlignment(Pos.CENTER_LEFT);
        ayuda.setTextAlignment(TextAlignment.LEFT);
        return ayuda;
    }

    private void pintar() {
        var header = new PageHeader("Sesiones").eyebrow("Torneo");
        var next = Ui.next("");
        var evento = query.evento().orElse(null);
        if (evento == null) {
            Ui.next(next, "Crea el evento en Evento.");
            raiz.getChildren().setAll(header, next, Ui.card(Ui.cardTitle("Aún no hay evento."),
                    Ui.support("Las sesiones salen de las llaves de un evento.")));
            return;
        }
        List<Sesion> todas;
        SesionService.Panorama panorama;
        try {
            todas = sesiones.sesiones(evento);
            panorama = sesiones.panorama(evento);
        } catch (RuntimeException ex) {
            Ui.next(next, "Vuelve a intentarlo.");
            aviso = "No se pudieron leer las sesiones. Nada cambió.";
            reintentar = this::pintar;
            raiz.getChildren().setAll(header, next, aviso());
            return;
        }
        if (todas.isEmpty()) {
            Ui.next(next, "Sortea una llave en Divisiones.");
            header.action(irADivisiones());
            var vacio = new VBox(8, Ui.cardTitle(VACIO), ayuda());
            if (!panorama.sinSortear().isEmpty()) {
                vacio.getChildren().add(Ui.support(faltan(panorama.sinSortear())));
            }
            vacio.getStyleClass().add("sesion-card");
            raiz.getChildren().setAll(header, next, vacio);
            return;
        }
        boolean hayEnVivo = sesiones.hayPeleaEnVivo();
        Ui.next(next, siguiente(todas));
        var proxima = proxima(todas);

        var hijos = new ArrayList<Node>();
        hijos.add(header);
        hijos.add(ayuda());
        hijos.add(next);
        if (aviso != null) {
            hijos.add(aviso());
        }
        if (!panorama.sinSortear().isEmpty()) {
            hijos.add(porSortear(panorama.sinSortear()));
        }
        var pendientes = pendientes(evento);
        for (var sesion : todas) {
            hijos.add(tarjeta(evento, sesion, todas.size(), hayEnVivo, proxima, pendientes, panorama.descansos()));
        }
        raiz.getChildren().setAll(hijos);
        if (foco != null) {
            // Alt+↑/↓ deja el foco en la fila que se movió, con su nuevo número.
            raiz.lookupAll(".sesion-fila").stream().filter(n -> foco.equals(n.getUserData())).findFirst()
                    .ifPresent(Node::requestFocus);
        }
        foco = null;
    }

    /** Una tarjeta por sesión (receta 16): número en cuadro, «SESIÓN N», la ronda y el avance, y la tabla. */
    private Node tarjeta(String evento, Sesion sesion, int cuantas, boolean hayEnVivo, Long proxima,
            List<Pendiente> pendientes, List<TorneoService.Inscrito> descansos) {
        var numero = new Label(String.valueOf(sesion.numero()));
        numero.getStyleClass().add("sesion-numero");
        var titulo = new Label(("Sesión " + sesion.numero()).toUpperCase(Locale.ROOT));
        titulo.getStyleClass().add("sesion-titulo");
        titulo.setMinWidth(Region.USE_PREF_SIZE);
        var que = new Label("· " + que(sesion.numero()));
        que.getStyleClass().add("sesion-que");
        que.setMinWidth(Region.USE_PREF_SIZE);
        var linea = new FlowPane(8, 0, titulo, que);
        linea.setRowValignment(VPos.BASELINE);
        var avance = new Label(subtitulo(sesion));
        avance.getStyleClass().add("sesion-avance");
        avance.setWrapText(true);
        var textos = new VBox(4, linea, avance);
        textos.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(textos, Priority.ALWAYS);
        var guardado = new Label();
        guardado.getStyleClass().add("sesion-guardado");
        guardado.setWrapText(true);
        mostrar(guardado, "");
        var cabeza = new HBox(16, numero, textos, descarga(evento, sesion, guardado));
        cabeza.setAlignment(Pos.CENTER_LEFT);

        var tabla = new VBox();
        tabla.getStyleClass().add("sesion-tabla");
        tabla.getChildren().add(encabezado());
        for (var p : sesion.peleas()) {
            tabla.getChildren().add(fila(evento, p, sesion, cuantas, hayEnVivo, proxima));
        }
        // Los combates de esta ronda con una esquina definida y la otra por definir (sin número todavía).
        var propios = pendientes.stream().filter(x -> x.sesion() == sesion.numero()).toList();
        for (var x : propios) {
            tabla.getChildren().add(filaPendiente(x));
        }
        if (sesion.peleas().isEmpty() && propios.isEmpty()) {
            tabla.getChildren().add(Ui.body("Esta sesión todavía no tiene peleas."));
        }

        var tarjeta = new VBox(12, cabeza, tabla, guardado);
        if (sesion.numero() == 1 && !descansos.isEmpty()) {
            // Antes de la tabla: con muchas peleas, al final no se vería.
            var descanso = Ui.support(porDescanso(descansos));
            descanso.getStyleClass().add("sesion-descanso");
            tarjeta.getChildren().add(1, descanso);
        }
        tarjeta.getStyleClass().add("sesion-card");
        // Los que esperan a las dos esquinas: los de una esquina ya tienen su fila; aquí, el resto.
        int dosVacias = Math.max(0, sesion.esperan() - propios.size());
        if (dosVacias > 0) {
            tarjeta.getChildren().add(Ui.support(dosVacias == 1 ? "1 combate espera a sus dos esquinas."
                    : dosVacias + " combates esperan a sus dos esquinas."));
        }
        return tarjeta;
    }

    /**
     * Un combate de la ronda con una esquina definida y la otra por definir (referencia torneo p.3). Es de solo lectura:
     * {@code CombateService.llave} da su avance sin tocar el sorteo ni el orden de las peleas.
     */
    record Pendiente(int sesion, TorneoService.Division division, Esquina roja, Esquina azul) {}

    private List<Pendiente> pendientes(String evento) {
        var servicio = query.combates();
        if (servicio.isEmpty()) {
            return List.of();
        }
        var inscritos = new HashMap<Long, TorneoService.Inscrito>();
        for (var i : query.torneo().inscritos(evento)) {
            inscritos.put(i.id(), i);
        }
        var out = new ArrayList<Pendiente>();
        for (var d : query.torneo().divisiones(evento)) {
            for (var v : servicio.get().llave(evento, d.id()).combates()) {
                var c = v.combate();
                if (c.estado() != Avance.Estado.PENDIENTE || (c.roja() == null && c.azul() == null)) {
                    continue;
                }
                out.add(new Pendiente(c.id().ronda(), d, esquina(inscritos, c.roja()), esquina(inscritos, c.azul())));
            }
        }
        return out;
    }

    private static Esquina esquina(Map<Long, TorneoService.Inscrito> inscritos, Long id) {
        if (id == null || !inscritos.containsKey(id)) {
            return null;
        }
        var i = inscritos.get(id);
        return new Esquina(i.id(), i.nombre(), i.club());
    }

    private static Node filaPendiente(Pendiente x) {
        var numero = new Label("—");
        numero.getStyleClass().add("sesion-numero-fila");
        var division = new Label(abreviada(TorneoQuery.titulo(x.division())));
        division.getStyleClass().add("sesion-division");
        division.setWrapText(true);
        var linea = new HBox(SEPARACION, celda(new Region(), ANCHO_MANIJA, false),
                celda(numero, ANCHO_NUMERO, false), celda(division, ANCHO_DIVISION, PREF_DIVISION, false),
                columnaEsquina(esquina(x.roja(), true, false, false)),
                columnaEsquina(esquina(x.azul(), false, false, false)),
                celda(alIzquierda(punto("Por definir", "punto-gris")), ANCHO_RESULTADO, false),
                celda(new Label(""), ANCHO_MENU, false));
        linea.setAlignment(Pos.CENTER_LEFT);
        linea.setMinHeight(56);
        linea.getStyleClass().add("sesion-pendiente");
        linea.setPadding(new Insets(8, 12, 8, 12));
        linea.setAccessibleText("Combate por definir, " + TorneoQuery.titulo(x.division()) + ", esquina roja "
                + (x.roja() == null ? "por definir" : x.roja().nombre()) + ", esquina azul "
                + (x.azul() == null ? "por definir" : x.azul().nombre()));
        return linea;
    }

    /**
     * «Primera ronda · 3 de 5 con resultado»: la ronda de la sesión y cuántos de sus combates ya tienen resultado. Los
     * combates son sus peleas más los que esperan a sus esquinas (no tienen fila de pelea, pero sí aparecen en la tarjeta).
     */
    static String subtitulo(Sesion sesion) {
        var ronda = RONDAS.getOrDefault(sesion.numero(), "Ronda " + sesion.numero());
        int total = sesion.peleas().size() + sesion.esperan();
        if (total == 0) {
            return ronda + " · sin peleas listas todavía";
        }
        return ronda + " · " + sesion.conResultado() + " de " + total + " con resultado";
    }

    /** Qué es la sesión, junto a su título: «primeras peleas de cada división», «segundas peleas»… La ronda va debajo. */
    private static String que(int numero) {
        if (numero == 1) {
            return PRIMERAS;
        }
        var ronda = RONDAS.get(numero);
        return ronda == null ? "peleas de la ronda " + numero
                : ronda.substring(0, ronda.indexOf(' ')).toLowerCase(Locale.ROOT) + "s peleas";
    }

    /** «Faltan 2 divisiones por sortear; sus peleas aún no salen aquí: … y ….» */
    private static String faltan(List<TorneoService.Division> divisiones) {
        int n = divisiones.size();
        return (n == 1 ? "Falta 1 división" : "Faltan " + n + " divisiones")
                + " por sortear; sus peleas aún no salen aquí: "
                // El peso no se parte de su «kg» al cambiar de renglón.
                + lista(divisiones.stream().map(d -> TorneoQuery.titulo(d).replace(" kg", "\u00a0kg")).toList()) + ".";
    }

    /** El aviso de las divisiones sin sorteo, con el camino para sortearlas. */
    private Node porSortear(List<TorneoService.Division> divisiones) {
        var texto = new Label(faltan(divisiones));
        texto.setWrapText(true);
        HBox.setHgrow(texto, Priority.ALWAYS);
        texto.setMaxWidth(Double.MAX_VALUE);
        var fila = new HBox(12, Icons.icon("circle-alert", 18), texto, irADivisiones());
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("sesiones-aviso");
        return fila;
    }

    private Button irADivisiones() {
        var ir = Ui.secondary("Ir a Divisiones");
        ir.setMinWidth(Region.USE_PREF_SIZE);
        ir.setOnAction(e -> go.accept(DivisionesScreen.ID));
        return ir;
    }

    private static String porDescanso(List<TorneoService.Inscrito> descansos) {
        int n = descansos.size();
        return (n == 1 ? "1 inscrito pasa" : n + " inscritos pasan") + " directo a la segunda ronda por descanso: "
                + lista(descansos.stream().map(TorneoService.Inscrito::nombre).toList()) + ".";
    }

    /**
     * La pelea en vivo si la hay (es la que sigue, aunque otra sea la primera sin resultado); si no, la primera sin
     * resultado. Es la fila resaltada (§5.5).
     */
    private static Long proxima(List<Sesion> todas) {
        var peleas = todas.stream().flatMap(s -> s.peleas().stream()).toList();
        return peleas.stream().filter(PeleaSesion::enVivo).findFirst()
                .or(() -> peleas.stream().filter(p -> !p.conResultado()).findFirst())
                .map(PeleaSesion::combateId).orElse(null);
    }

    /** «A, B y C»; con más de cuatro, las tres primeras y cuántas faltan. */
    static String lista(List<String> nombres) {
        if (nombres.size() == 1) {
            return nombres.get(0);
        }
        if (nombres.size() > 4) {
            return String.join(", ", nombres.subList(0, 3)) + " y " + (nombres.size() - 3) + " más";
        }
        int ultimo = nombres.size() - 1;
        return String.join(", ", nombres.subList(0, ultimo)) + " y " + nombres.get(ultimo);
    }

    /** «Pelea o captura la pelea 37.»: la primera pelea sin resultado de cualquier sesión. */
    static String siguiente(List<Sesion> todas) {
        var enVivo = todas.stream().flatMap(s -> s.peleas().stream()).filter(PeleaSesion::enVivo).findFirst();
        if (enVivo.isPresent()) {
            return "Termina la pelea " + enVivo.get().numero() + " en En vivo.";
        }
        var pendiente = todas.stream().flatMap(s -> s.peleas().stream()).filter(p -> !p.conResultado()).findFirst();
        if (pendiente.isPresent()) {
            return "Pelea o captura la pelea " + pendiente.get().numero() + ".";
        }
        if (todas.stream().anyMatch(s -> s.esperan() > 0)) {
            return "Espera los resultados que definen las esquinas que faltan.";
        }
        return "Todas las sesiones tienen resultado.";
    }

    // ------------------------------------------------------------------ descargar

    /**
     * «PDF» y «Excel» de la sesión (spec 011 §F.1; receta 16): el reporte se arma al momento con lo que dice
     * {@link SesionService}. En {@code status} queda qué se guardó o por qué no.
     */
    private Node descarga(String evento, Sesion sesion, Label status) {
        var pdf = Ui.secondary("PDF");
        pdf.setAccessibleText("Descargar la sesión " + sesion.numero() + " en PDF");
        pdf.setOnAction(e -> guardar(evento, sesion, "pdf", pdf, status));
        var excel = Ui.secondary("Excel");
        excel.setAccessibleText("Descargar la sesión " + sesion.numero() + " en Excel");
        excel.setOnAction(e -> guardar(evento, sesion, "xlsx", excel, status));
        // Un grupo sin hueco: el CSS une los dos botones en un solo contorno (.sesion-descarga).
        var grupo = new HBox(0, pdf, excel);
        grupo.setAlignment(Pos.CENTER_RIGHT);
        grupo.getStyleClass().add("sesion-descarga");
        return grupo;
    }

    private void guardar(String evento, Sesion sesion, String ext, Button boton, Label status) {
        try {
            var reporte = ReporteSesion.de(query.nombreEvento(evento), LocalDateTime.now().format(FECHA_HORA), sesion);
            byte[] datos = "pdf".equals(ext) ? reporte.pdf(java.time.Clock.systemDefaultZone()) : reporte.xlsx();
            var owner = boton.getScene() == null ? null : boton.getScene().getWindow();
            var nombre = acciones.guardar(owner, reporte.nombreArchivo() + "." + ext, datos);
            if (nombre != null) {
                mostrar(status, "Guardado: " + nombre);
            }
        } catch (IOException | RuntimeException ex) {
            mostrar(status, "No se pudo guardar: " + ex.getMessage());
        }
    }

    /** Un aviso de una línea bajo la tarjeta; vacío lo oculta. */
    private static void mostrar(Label l, String texto) {
        l.setText(texto);
        l.setVisible(!texto.isEmpty());
        l.setManaged(!texto.isEmpty());
    }

    // ------------------------------------------------------------------ fila

    /** Los encabezados de la tabla, con los mismos anchos que cada fila (§5.5). */
    private static Node encabezado() {
        var manija = celda(new Label(""), ANCHO_MANIJA, false);
        var numero = celda(encabezadoTexto("#"), ANCHO_NUMERO, false);
        var division = celda(encabezadoTexto("división"), ANCHO_DIVISION, PREF_DIVISION, false);
        var roja = columnaEsquina(encabezadoTexto("roja"));
        var azul = columnaEsquina(encabezadoTexto("azul"));
        var resultado = celda(encabezadoTexto("resultado"), ANCHO_RESULTADO, false);
        var menu = celda(new Label(""), ANCHO_MENU, false);
        var fila = new HBox(SEPARACION, manija, numero, division, roja, azul, resultado, menu);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("sesion-encabezado-fila");
        fila.setPadding(new Insets(0, 12, 0, 12));
        return fila;
    }

    /** Pega el nodo a la izquierda de su celda: una pastilla no se estira hasta el ancho de la columna. */
    private static Node alIzquierda(Node n) {
        var caja = new HBox(n);
        caja.setAlignment(Pos.CENTER_LEFT);
        return caja;
    }

    /** Un ancho fijo, o uno que crece (y tiene el mismo mínimo que su pareja, para que la Roja y la Azul queden iguales). */
    private static Node celda(Node n, double ancho, boolean crece) {
        return celda(n, ancho, ancho, crece);
    }

    /**
     * Una columna entre {@code minimo} y {@code preferido}: con espacio ocupa su preferido (y crece si {@code crece}), y
     * sin él se encoge hasta su mínimo.
     */
    private static Node celda(Node n, double minimo, double preferido, boolean crece) {
        if (n instanceof Region r) {
            r.setMinWidth(minimo);
            r.setPrefWidth(preferido);
        }
        if (crece) {
            HBox.setHgrow(n, Priority.ALWAYS);
            if (n instanceof Region r) {
                r.setMaxWidth(Double.MAX_VALUE);
            }
        } else if (n instanceof Region r) {
            r.setMaxWidth(preferido);
        }
        return n;
    }

    /** La columna de una esquina (encabezado o fila). */
    private static Node columnaEsquina(Node n) {
        return celda(n, ANCHO_ESQUINA, PREF_ESQUINA, true);
    }

    private Node fila(String evento, PeleaSesion p, Sesion sesion, int cuantas, boolean hayEnVivo, Long proxima) {
        var agarradera = Icons.icon("grip-vertical", 18);
        agarradera.setOpacity(p.bloqueada() ? 0.3 : 1);
        var numero = new Label(String.valueOf(p.numero()));
        numero.getStyleClass().add("sesion-numero-fila");
        var division = new Label(abreviada(TorneoQuery.titulo(p.division())));
        division.getStyleClass().add("sesion-division");
        division.setWrapText(true);
        var menu = menu(evento, p, sesion, cuantas, hayEnVivo);
        var linea = new HBox(SEPARACION, celda(agarradera, ANCHO_MANIJA, false), celda(numero, ANCHO_NUMERO, false),
                celda(division, ANCHO_DIVISION, PREF_DIVISION, false), columnaEsquina(esquina(p, true)),
                columnaEsquina(esquina(p, false)), celda(alIzquierda(estado(p)), ANCHO_RESULTADO, false),
                celda(menu, ANCHO_MENU, false));
        linea.setAlignment(Pos.CENTER_LEFT);
        linea.setMinHeight(56);
        linea.getStyleClass().add("sesion-fila");
        if (proxima != null && proxima == p.combateId()) {
            // La fila que sigue: fondo rojo suave y número en rojo (§5.5).
            linea.getStyleClass().add("siguiente-red");
        }
        linea.setPadding(new Insets(8, 12, 8, 12));
        linea.setUserData(p.combateId());
        linea.setAccessibleText("Pelea " + p.numero() + ", " + TorneoQuery.titulo(p.division()) + ", "
                + accesible(p));
        linea.setAccessibleHelp(p.bloqueada() ? null : "Alt más flecha arriba o abajo cambia su lugar.");
        linea.setFocusTraversable(true);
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

    /** Encabezado de columna: texto en mayúsculas (el literal va en minúsculas). */
    private static Label encabezadoTexto(String texto) {
        var l = new Label(texto.toUpperCase(Locale.ROOT));
        l.getStyleClass().add("sesion-encabezado");
        return l;
    }

    /** «Femenil · Sub 15 · 54 kg» → «Fem · Sub 15 · 54 kg»: la división abreviada de la tabla (receta 16). */
    static String abreviada(String titulo) {
        return java.util.Arrays.stream(titulo.split(" · ")).map(t -> ABREVIADAS.getOrDefault(t, t))
                .collect(Collectors.joining(" · "));
    }

    /**
     * Una esquina (§5.5): franja de 4 px del color de la esquina, nombre y club. El ganador va en negrita con ✓; el
     * perdedor, en texto secundario. Sin esquina definida dice «Por definir» y por qué (referencia torneo p.3).
     */
    private static Node esquina(PeleaSesion p, boolean roja) {
        var r = p.resultado();
        boolean gano = r != null && r.ganador() == (roja ? Ganador.ROJA : Ganador.AZUL);
        boolean perdio = r != null && !gano;
        return esquina(roja ? p.roja() : p.azul(), roja, gano, perdio);
    }

    /** La esquina de un combate por definir, o de una pelea: el mismo formato (franja, nombre, club o explicación). */
    private static Node esquina(Esquina e, boolean roja, boolean gano, boolean perdio) {
        var franja = new Region();
        franja.getStyleClass().addAll("esquina-franja", roja ? "esquina-red" : "esquina-blue");
        franja.setMinWidth(4);
        franja.setPrefWidth(4);
        franja.setMaxWidth(4);
        franja.setMaxHeight(Double.MAX_VALUE);
        var nombre = new Label(e == null ? "Por definir" : e.nombre());
        nombre.getStyleClass().add(e == null ? "esquina-pendiente" : perdio ? "esquina-perdedor" : "esquina-nombre");
        nombre.setWrapText(true);
        nombre.setMinHeight(Region.USE_PREF_SIZE);
        if (gano) {
            nombre.getStyleClass().add("esquina-ganadora");
            nombre.setStyle("-fx-font-weight: bold;");
            nombre.setGraphic(Icons.icon("check", 16));
            nombre.setContentDisplay(ContentDisplay.RIGHT);
            nombre.setGraphicTextGap(6);
        }
        var textos = new VBox(2, nombre);
        if (e == null) {
            var explica = new Label(DEFINE);
            explica.getStyleClass().add("esquina-explica");
            explica.setWrapText(true);
            textos.getChildren().add(explica);
        } else if (e.club() != null && !e.club().isBlank()) {
            var club = new Label(e.club());
            club.getStyleClass().add("esquina-club");
            club.setWrapText(true);
            textos.getChildren().add(club);
        }
        var fila = new HBox(10, franja, textos);
        HBox.setHgrow(textos, Priority.ALWAYS);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setAccessibleText("Esquina " + (roja ? "roja" : "azul") + ", " + nombre.getText()
                + (gano ? ", ganó" : ""));
        return fila;
    }

    /** A la derecha: el resultado explícito (con «Papel») o el chip de estado. */
    private static Node estado(PeleaSesion p) {
        Node out;
        if (p.enVivo()) {
            // §5.6 y §10: «En vivo» en rojo con un punto que late (quieto con movimiento reducido).
            var chip = new Label("En vivo");
            chip.getStyleClass().add("en-vivo-red");
            var punto = new Circle(4);
            punto.getStyleClass().add("punto-en-vivo-red");
            var latido = new Circle(4);
            latido.getStyleClass().add("punto-en-vivo-red");
            latido.setOpacity(0);
            var graf = new StackPane(latido, punto);
            graf.setMinSize(10, 10);
            graf.setMaxSize(10, 10);
            Motion.pulse(latido);
            chip.setGraphic(graf);
            chip.setGraphicTextGap(6);
            out = chip;
        } else if (p.resultado() != null) {
            // §5.12: el resultado en el color del ganador (Roja o Azul; el empate, en texto).
            var resultado = p.resultado();
            var clase = resultado.ganador() == Ganador.ROJA ? "resultado-red"
                    : resultado.ganador() == Ganador.AZUL ? "resultado-blue" : "resultado-neutro";
            // Sin recorte: el resultado y la insignia toman su ancho natural (no dicen «…»). Si no caben en la columna,
            // la insignia baja a otra línea en vez de encimarse con el menú.
            var linea = new Label(Labels.resultado(resultado));
            linea.getStyleClass().add(clase);
            linea.setMinWidth(Region.USE_PREF_SIZE);
            var box = new FlowPane(8, 4, linea);
            box.setAlignment(Pos.CENTER_LEFT);
            if (p.papel()) {
                // Insignia «papel»: contorno punteado, texto secundario (§5.12).
                var insignia = new Label("papel".toUpperCase(Locale.ROOT));
                insignia.getStyleClass().add("insignia-papel");
                insignia.setMinWidth(Region.USE_PREF_SIZE);
                box.getChildren().add(insignia);
            }
            out = box;
        } else if (p.estado() == Avance.Estado.LISTO) {
            out = punto("Por pelear", "punto-blue");
        } else {
            out = punto("Por definir", "punto-gris");
        }
        return out;
    }

    /** Estado con punto (§5.6): un punto de 8 px del color del estado y su texto. */
    private static Label punto(String texto, String color) {
        var l = new Label(texto);
        l.getStyleClass().add("estado");
        var punto = new Circle(4);
        punto.getStyleClass().add(color);
        l.setGraphic(punto);
        l.setGraphicTextGap(8);
        return l;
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
        var icono = Icons.icon("circle-alert", 18);
        var fila = new HBox(10, icono, texto);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("sesiones-aviso");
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
        var listo = new SimpleBooleanProperty(false);
        var caja = new VBox(12, Ui.body("Pelea " + p.numero() + " · " + TorneoQuery.titulo(p.division())),
                Ui.field("Ganador", new HBox(12, roja, azul, ninguno)), Ui.field("Método", metodo),
                Ui.field("Votación (solo con WP)", votos), Ui.field("Round", round), resumen);
        caja.setPadding(new Insets(8));
        Runnable validar = () -> {
            var r = intento(ganador, metodo, votos, round);
            listo.set(r.isPresent());
            resumen.setText(r.map(x -> Labels.resultado(new ResultadoCombate(x.ganador(), x.metodo(), x.round(),
                    x.votos(), ResultadoCombate.Origen.PAPEL)) + ".").orElse("Elige el ganador y el método."));
        };
        ganador.selectedToggleProperty().addListener((o, a, b) -> validar.run());
        metodo.valueProperty().addListener((o, a, b) -> validar.run());
        votos.valueProperty().addListener((o, a, b) -> validar.run());
        round.valueProperty().addListener((o, a, b) -> validar.run());
        validar.run();
        var guardado = new Modal("Resultado de papel", caja, "Guardar resultado").aceptable(listo).mostrar();
        return guardado ? intento(ganador, metodo, votos, round) : Optional.empty();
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
