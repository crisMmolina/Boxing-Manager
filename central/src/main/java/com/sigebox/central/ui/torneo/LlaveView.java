package com.sigebox.central.ui.torneo;

import com.sigebox.central.ui.theme.Icons;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.Llave;
import com.sigebox.core.torneo.Ronda;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

/**
 * La gráfica de una llave (v7 §5.12 y recipe 15, DSK-108): una columna por ronda con su nombre; una tarjeta por
 * combate con su título («CUARTOS 1»), su insignia de método o de estado, y dos renglones (Roja arriba, Azul abajo)
 * con franja de esquina, el club bajo el nombre y ✓ en el ganador; los descansos marcados, las líneas a la ronda
 * siguiente y, al final, la tarjeta del campeón con el trofeo. Antes del sorteo los lugares dicen «Lugar n»;
 * {@code nombres[i]} es el inscrito del lugar i + 1 cuando ya hay sorteo (o, con N = 1, el único inscrito).
 *
 * <p>Una tarjeta se elige con un clic (o Enter): queda con borde marino y avisa a {@link #alSeleccionar}. Cada columna
 * se ensancha para que ningún nombre quede cortado con «…». Los colores salen de {@code v7-llave.css}.
 */
public final class LlaveView extends Pane {

    /** Alto de la cabecera de una tarjeta (título e insignia). */
    static final double HEAD_H = 26;
    /** Alto de un renglón (nombre y club). */
    static final double ROW_H = 42;
    /** Relleno de la tarjeta: deja ver el borde de 1 o 2 px sin mover nada. */
    private static final double RELLENO = 2;
    /** Alto de una tarjeta de combate. */
    static final double BOX_H = HEAD_H + 2 * ROW_H + 2 * RELLENO;
    /** Ancho mínimo de una columna. */
    static final double BOX_MIN_W = 216;
    static final double COL_GAP = 44;
    /** Distancia vertical entre los centros de dos combates de la primera ronda. */
    static final double PITCH = 124;
    /** Espacio arriba de la primera ronda para su nombre. */
    static final double TOP = 40;
    static final double CHAMP_W = 200;
    /** Alto del área de una llave sin combates (N = 1): cabe la tarjeta del campeón con su contenido. */
    static final double ALTO_SIN_COMBATE = 220;
    /** Espacio horizontal que una tarjeta necesita además del texto: franja, márgenes, palomita y aire. */
    private static final double PAD_TEXTO = 76;
    private static final double FACTOR_TEXTO = 1.15;

    /** NOMBRE: un inscrito con su nombre. LUGAR: «Lugar n», antes del sorteo. */
    private enum Tipo { NOMBRE, LUGAR, POR_DEFINIR, DESCANSO }

    /** En qué va un combate: lo que dice su insignia. */
    public enum Estado { POR_DEFINIR, POR_PELEAR, EN_VIVO, DECIDIDO }

    /** Un renglón de una tarjeta: su texto, su club, su tipo y, si es un lugar, cuál. */
    private record Renglon(String texto, String club, Tipo tipo, int lugar) {

        Renglon(String texto, Tipo tipo) {
            this(texto, null, tipo, 0);
        }
    }

    /** Un combate: su ronda (desde 1), su nombre de ronda, su número dentro de la ronda (desde 1) y sus dos renglones. */
    private record Combate(int k, String ronda, int numero, int enRonda, Renglon arriba, Renglon abajo) {
        boolean descanso() {
            return abajo.tipo() == Tipo.DESCANSO;
        }

        IdCombate id() {
            return new IdCombate(k, numero);
        }

        /** «CUARTOS 1»; la final, que es una sola, va sin número. */
        String titulo() {
            return (enRonda == 1 ? ronda : ronda + " " + numero).toUpperCase(Locale.ROOT);
        }
    }

    private final Llave llave;
    private final List<String> nombres;
    private final List<String> clubes;
    private final boolean femenil;
    /** Los combates con resultado o con sus esquinas ya sabidas, por id (ronda y número desde 1). */
    private final Map<IdCombate, Caja> cajas;
    /** El nombre del campeón, o {@code null} si aún no hay. */
    private final String campeon;
    /** Para la animación del sorteo: el texto de cada lugar de la primera ronda, por lugar (índice = lugar − 1). */
    private final List<Node> porLugar = new ArrayList<>();
    /** Las cajas de la primera ronda, de arriba abajo. */
    private final List<Node> cruces = new ArrayList<>();
    /** Por cada caja de la primera ronda, el renglón de la segunda al que pasa su descanso, o {@code null}. */
    private final List<Node> pasan = new ArrayList<>();
    /** Las tarjetas de los combates (sin los descansos), por id. */
    private final Map<IdCombate, VBox> tarjetas = new HashMap<>();
    private Consumer<IdCombate> alSeleccionar = id -> { };

    /**
     * La llave de {@code llave}; {@code nombres} puede ir vacío (antes del sorteo) o traer el inscrito de cada lugar.
     *
     * @param femenil si la rama es femenil: la tarjeta dice «Campeona»
     */
    public LlaveView(Llave llave, List<String> nombres, boolean femenil) {
        this(llave, nombres, femenil, Map.of(), null);
    }

    /**
     * Lo que se sabe de un combate (DSK-081, DSK-108): quién ocupa cada esquina y de qué club, quién ganó y cómo, y en
     * qué va.
     *
     * @param roja nombre en la esquina roja, o {@code null} si todavía no se sabe
     * @param azul nombre en la esquina azul, o {@code null} si todavía no se sabe
     * @param ganadora esquina que ganó, o {@code null} (sin resultado o DWO)
     * @param detalle el método y la decisión: «WO», «5:0», «RSC R3», «DWO»; {@code null} sin resultado
     * @param papel si el resultado se capturó en papel
     * @param estado lo que dice la insignia
     * @param rojaClub club de la esquina roja, o {@code null}
     * @param azulClub club de la esquina azul, o {@code null}
     */
    public record Caja(String roja, String azul, Esquina ganadora, String detalle, boolean papel, Estado estado,
            String rojaClub, String azulClub) {

        /** Un combate con resultado en vivo (no de papel): como el siguiente con {@code papel} falso. */
        public Caja(String roja, String azul, Esquina ganadora, String detalle) {
            this(roja, azul, ganadora, detalle, false);
        }

        /** Sin clubes; el estado sale de lo que se sabe: con detalle, decidido; con las dos esquinas, por pelear. */
        public Caja(String roja, String azul, Esquina ganadora, String detalle, boolean papel) {
            this(roja, azul, ganadora, detalle, papel,
                    detalle != null ? Estado.DECIDIDO : roja != null && azul != null ? Estado.POR_PELEAR
                            : Estado.POR_DEFINIR, null, null);
        }
    }

    /**
     * Como el anterior, con los combates que ya tienen resultado ({@code cajas}, por su id) y el nombre del campeón
     * ({@code null} si aún no hay).
     */
    public LlaveView(Llave llave, List<String> nombres, boolean femenil, Map<IdCombate, Caja> cajas, String campeon) {
        this(llave, nombres, femenil, cajas, campeon, List.of());
    }

    /** Como el anterior, con el club de cada lugar ({@code clubes[i]} es el del lugar i + 1; puede ir vacío). */
    public LlaveView(Llave llave, List<String> nombres, boolean femenil, Map<IdCombate, Caja> cajas, String campeon,
            List<String> clubes) {
        this.llave = llave;
        this.nombres = nombres == null ? List.of() : List.copyOf(nombres);
        this.clubes = clubes == null ? List.of() : new ArrayList<>(clubes);
        this.femenil = femenil;
        this.cajas = cajas == null ? Map.of() : Map.copyOf(cajas);
        this.campeon = campeon;
        getStyleClass().add("llave-view");
        construir();
    }

    /** Los textos de los lugares de la primera ronda, en el orden de los lugares (lugar 1 primero). */
    List<Node> nombresPorLugar() {
        return porLugar.stream().filter(java.util.Objects::nonNull).toList();
    }

    /** Las cajas de la primera ronda, de arriba abajo. */
    List<Node> cruces() {
        return List.copyOf(cruces);
    }

    /** Por cada caja de {@link #cruces()}, el renglón al que pasa su inscrito con descanso, o {@code null}. */
    List<Node> pasan() {
        return java.util.Collections.unmodifiableList(new ArrayList<>(pasan));
    }

    /** La llave que se dibuja. */
    public Llave llave() {
        return llave;
    }

    /** Quién recibe el combate que la mesa elige con un clic o con Enter en su tarjeta. */
    public void alSeleccionar(Consumer<IdCombate> destino) {
        this.alSeleccionar = destino == null ? id -> { } : destino;
    }

    /** Marca la tarjeta de {@code id} como elegida (borde marino) y desmarca las demás; {@code null} las desmarca. */
    public void seleccionar(IdCombate id) {
        tarjetas.forEach((k, t) -> {
            boolean on = k.equals(id);
            t.getStyleClass().remove("llave-seleccionada");
            if (on) {
                t.getStyleClass().add("llave-seleccionada");
            }
        });
    }

    // ------------------------------------------------------------------ modelo

    private boolean tieneNombre(int lugar) {
        return lugar - 1 < nombres.size() && nombres.get(lugar - 1) != null && !nombres.get(lugar - 1).isBlank();
    }

    private String nombreDe(int lugar) {
        return tieneNombre(lugar) ? nombres.get(lugar - 1) : "Lugar " + lugar;
    }

    private String clubDe(int lugar) {
        if (!tieneNombre(lugar) || lugar - 1 >= clubes.size()) {
            return null;
        }
        var club = clubes.get(lugar - 1);
        return club == null || club.isBlank() ? null : club;
    }

    /** Un cruce al que se le quitó a su gente después del sorteo (spec 011 §C). */
    static final String LIBRE = "Lugar libre";
    /** La esquina a la que no llegará nadie, porque su cruce quedó libre. */
    static final String SIN_RIVAL = "Sin rival";

    private static boolean sinNadie(Renglon r) {
        return LIBRE.equals(r.texto()) || SIN_RIVAL.equals(r.texto());
    }

    private Renglon lugar(int lugar) {
        if (lugar == 0) {
            return new Renglon(LIBRE, Tipo.DESCANSO);
        }
        return new Renglon(nombreDe(lugar), clubDe(lugar), tieneNombre(lugar) ? Tipo.NOMBRE : Tipo.LUGAR, lugar);
    }

    /** Las rondas de la llave, de la primera a la final, con sus combates de arriba abajo. */
    private List<List<Combate>> rondas() {
        int tamano = llave.tamano();
        int rondas = Integer.numberOfTrailingZeros(tamano);
        var salida = new ArrayList<List<Combate>>();
        for (int k = 0; k < rondas; k++) {
            int jugadores = tamano >> k;
            String nombre = new Ronda(jugadores).nombre();
            var ronda = new ArrayList<Combate>();
            for (int j = 0; j < jugadores / 2; j++) {
                Combate c;
                if (k == 0) {
                    var cruce = llave.primeraRonda().get(j);
                    var abajo = cruce.segundo() == null
                            ? new Renglon(cruce.vacio() ? LIBRE : "Descanso", Tipo.DESCANSO)
                            : lugar(cruce.segundo());
                    c = new Combate(k + 1, nombre, j + 1, jugadores / 2, lugar(cruce.primero()), abajo);
                } else {
                    var previa = salida.get(k - 1);
                    c = new Combate(k + 1, nombre, j + 1, jugadores / 2, pasa(previa.get(2 * j)),
                            pasa(previa.get(2 * j + 1)));
                }
                ronda.add(conCaja(c));
            }
            salida.add(ronda);
        }
        return salida;
    }

    /** Quién ocupa un lado de la ronda siguiente: el inscrito de un descanso pasa solo; el resto, por definir. */
    private static Renglon pasa(Combate previo) {
        if (sinNadie(previo.arriba()) && sinNadie(previo.abajo())) {
            return new Renglon(SIN_RIVAL, Tipo.POR_DEFINIR);
        }
        return previo.descanso() ? previo.arriba() : new Renglon("Por definir", Tipo.POR_DEFINIR);
    }

    /**
     * Si la caja de este combate ya sabe sus esquinas (DSK-081), pone sus nombres; si una esquina aún no se sabe, dice
     * «Por definir». Sin caja, el combate queda como lo dibuja la llave.
     */
    private Combate conCaja(Combate c) {
        var caja = cajas.get(c.id());
        if (caja == null || c.descanso()) {
            return c;
        }
        return new Combate(c.k(), c.ronda(), c.numero(), c.enRonda(), nombreEn(c.arriba(), caja.roja(), caja.rojaClub()),
                nombreEn(c.abajo(), caja.azul(), caja.azulClub()));
    }

    /** El renglón con el nombre {@code nombre}, conservando el lugar del renglón original; «Por definir» si falta. */
    private static Renglon nombreEn(Renglon original, String nombre, String club) {
        if (nombre == null) {
            // De un cruce libre no llega nadie: no está «por definir».
            return sinNadie(original) ? original : new Renglon("Por definir", Tipo.POR_DEFINIR);
        }
        return new Renglon(nombre, club != null ? club : original.club(), Tipo.NOMBRE, original.lugar());
    }

    /** En qué va un combate: lo que sabe su caja o, sin caja, lo que dicen sus renglones. */
    private static Estado estadoDe(Combate c, Caja caja) {
        if (caja != null) {
            return caja.estado();
        }
        return c.arriba().tipo() == Tipo.NOMBRE && c.abajo().tipo() == Tipo.NOMBRE ? Estado.POR_PELEAR
                : Estado.POR_DEFINIR;
    }

    // ------------------------------------------------------------------ dibujo

    private void construir() {
        var rondas = rondas();
        int r = rondas.size();
        var anchos = new double[r + 1];
        for (int k = 0; k < r; k++) {
            double ancho = BOX_MIN_W;
            for (var c : rondas.get(k)) {
                for (var renglon : List.of(c.arriba(), c.abajo())) {
                    ancho = Math.max(ancho, anchoDe(renglon.texto(), "Montserrat ExtraBold", 14) + PAD_TEXTO);
                    if (renglon.club() != null) {
                        ancho = Math.max(ancho, anchoDe(renglon.club(), "Montserrat Medium", 12) + PAD_TEXTO);
                    }
                }
                var caja = cajas.get(c.id());
                ancho = Math.max(ancho, anchoDe(c.titulo(), "Montserrat ExtraBold", 12)
                        + anchoDe(textoInsignia(estadoDe(c, caja), caja), "Montserrat ExtraBold", 11) + 72);
            }
            anchos[k] = ancho;
        }
        anchos[r] = anchoCampeon();
        var x = new double[r + 1];
        for (int k = 1; k <= r; k++) {
            x[k] = x[k - 1] + anchos[k - 1] + COL_GAP;
        }

        var lineas = new ArrayList<Node>();
        var piezas = new ArrayList<Node>();
        for (int k = 0; k < r; k++) {
            var nombre = new Label(rondas.get(k).get(0).ronda());
            nombre.getStyleClass().add("llave-ronda-nombre");
            nombre.setLayoutX(x[k]);
            nombre.setLayoutY(8);
            piezas.add(nombre);
            for (var c : rondas.get(k)) {
                double yCaja = centro(k, c.numero() - 1) - BOX_H / 2;
                var caja = caja(c, x[k], yCaja, anchos[k]);
                piezas.add(caja);
                if (k == 0) {
                    cruces.add(caja);
                    pasan.add(null);
                    for (int i = 0; i < 2; i++) {
                        var r0 = i == 0 ? c.arriba() : c.abajo();
                        if (r0.lugar() > 0) {
                            while (porLugar.size() < r0.lugar()) {
                                porLugar.add(null);
                            }
                            porLugar.set(r0.lugar() - 1, texto(caja, i));
                        }
                    }
                } else if (k == 1) {
                    var previa = rondas.get(0);
                    for (int i = 0; i < 2; i++) {
                        int origen = 2 * (c.numero() - 1) + i;
                        if (previa.get(origen).descanso()) {
                            pasan.set(origen, ((HBox) caja.getChildren().get(i + 1)));
                        }
                    }
                }
            }
        }
        for (int k = 0; k + 1 < r; k++) {
            double x0 = x[k] + anchos[k];
            double xm = x0 + COL_GAP / 2;
            for (int j = 0; j < rondas.get(k + 1).size(); j++) {
                double y1 = centro(k, 2 * j);
                double y2 = centro(k, 2 * j + 1);
                double yc = centro(k + 1, j);
                lineas.add(linea(x0, y1, xm, y1));
                lineas.add(linea(x0, y2, xm, y2));
                lineas.add(linea(xm, y1, xm, y2));
                lineas.add(linea(xm, yc, x[k + 1], yc));
            }
        }
        double cyCampeon = Double.NaN;
        if (r > 0) {
            double yFinal = centro(r - 1, 0);
            lineas.add(linea(x[r - 1] + anchos[r - 1], yFinal, x[r], yFinal));
            cyCampeon = yFinal;
        }
        var titulo = new Label(femenil ? "Campeona" : "Campeón");
        titulo.getStyleClass().add("llave-campeon-titulo");
        titulo.setLayoutX(x[r]);
        titulo.setLayoutY(8);
        piezas.add(titulo);
        piezas.add(campeon(x[r], anchos[r], cyCampeon));

        getChildren().addAll(lineas);
        getChildren().addAll(piezas);
        double ancho = x[r] + anchos[r];
        double alto = r == 0 ? TOP + ALTO_SIN_COMBATE : TOP + PITCH * (llave.tamano() / 2);
        setPrefSize(ancho, alto);
        setMinSize(ancho, alto);
        setMaxSize(ancho, alto);
    }

    /** El texto del renglón {@code i} (0 = Roja) de una caja. */
    private static Node texto(VBox caja, int i) {
        var fila = (HBox) caja.getChildren().get(i + 1);
        for (var hijo : fila.getChildren()) {
            if (hijo instanceof VBox textos && textos.getStyleClass().contains("llave-textos")) {
                return textos.getChildren().get(0);
            }
        }
        throw new IllegalStateException("renglón sin texto");
    }

    /** Centro vertical del combate {@code j} (desde 0) de la ronda {@code k} (desde 0). */
    private static double centro(int k, int j) {
        return TOP + PITCH * Math.pow(2, k) * (j + 0.5);
    }

    private static Line linea(double x1, double y1, double x2, double y2) {
        var l = new Line(x1, y1, x2, y2);
        l.getStyleClass().add("llave-linea");
        return l;
    }

    private VBox caja(Combate c, double x, double y, double ancho) {
        var caja = cajas.get(c.id());
        var estado = estadoDe(c, caja);
        Esquina ganadora = caja == null ? null : caja.ganadora();
        var box = new VBox(cabecera(c, estado, caja),
                renglon(c.arriba(), true, ganadora, Esquina.ROJA),
                renglon(c.abajo(), false, ganadora, Esquina.AZUL));
        box.getStyleClass().add("llave-caja");
        if (c.descanso()) {
            box.getStyleClass().add("llave-descanso");
        }
        box.setLayoutX(x);
        box.setLayoutY(y);
        box.setPrefSize(ancho, BOX_H);
        box.setMinSize(ancho, BOX_H);
        box.setMaxSize(ancho, BOX_H);
        box.setAccessibleText(c.ronda() + ", combate " + c.numero() + ". Esquina roja, " + c.arriba().texto()
                + ". Esquina azul, " + c.abajo().texto() + "."
                + (caja != null && caja.ganadora() != null ? " Gana " + (caja.ganadora() == Esquina.ROJA
                        ? c.arriba().texto() : c.abajo().texto()) + ", " + caja.detalle() + "." : ""));
        if (!c.descanso()) {
            tarjetas.put(c.id(), box);
            box.setFocusTraversable(true);
            box.setOnMouseClicked(e -> alSeleccionar.accept(c.id()));
            box.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                    alSeleccionar.accept(c.id());
                    e.consume();
                }
            });
        }
        return box;
    }

    /** La cabecera de una tarjeta: «SEMIFINAL 1» a la izquierda y su insignia a la derecha. */
    private static HBox cabecera(Combate c, Estado estado, Caja caja) {
        var titulo = new Label(c.titulo());
        titulo.getStyleClass().add("llave-titulo");
        var cab = new HBox(8, titulo, grow());
        cab.getStyleClass().add("llave-cabecera");
        cab.setAlignment(Pos.CENTER_LEFT);
        cab.setPrefHeight(HEAD_H);
        cab.setMinHeight(HEAD_H);
        cab.setMaxHeight(HEAD_H);
        if (!c.descanso()) {
            cab.getChildren().add(insignia(estado, caja));
        }
        return cab;
    }

    /** El texto de la insignia: «WP 3:0», «WP 2:1 · papel», «RSC R2», «WO», «En vivo», «Por pelear» o «Por definir». */
    private static String textoInsignia(Estado estado, Caja caja) {
        return switch (estado) {
            case DECIDIDO -> (caja == null || caja.detalle() == null ? "" : caja.detalle())
                    + (caja != null && caja.papel() ? " · papel" : "");
            case EN_VIVO -> "En vivo";
            case POR_PELEAR -> "Por pelear";
            case POR_DEFINIR -> "Por definir";
        };
    }

    /** La insignia de método o de estado (v7 §5.12). */
    private static Label insignia(Estado estado, Caja caja) {
        var l = new Label(textoInsignia(estado, caja));
        l.getStyleClass().add("llave-insignia");
        switch (estado) {
            case DECIDIDO -> l.getStyleClass().add(caja != null && caja.papel() ? "llave-insignia-papel"
                    : "llave-insignia-metodo");
            case EN_VIVO -> {
                l.getStyleClass().add("llave-insignia-vivo-red");
                var punto = new Circle(3);
                punto.getStyleClass().add("llave-punto-red");
                l.setGraphic(punto);
                l.setGraphicTextGap(5);
            }
            case POR_PELEAR -> l.getStyleClass().add("llave-insignia-pelear");
            case POR_DEFINIR -> l.getStyleClass().add("llave-insignia-definir");
        }
        return l;
    }

    /**
     * Un renglón: la franja de su esquina, el nombre con su club debajo y, si ganó, la palomita. El ganador va en
     * negrita (DSK-081); en un combate con resultado, el que perdió va más claro.
     */
    private static HBox renglon(Renglon r, boolean roja, Esquina ganadora, Esquina esquina) {
        var fila = new HBox(10);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setPrefHeight(ROW_H);
        fila.setMinHeight(ROW_H);
        fila.setMaxHeight(ROW_H);
        fila.getStyleClass().add("llave-renglon");
        if (!roja) {
            fila.getStyleClass().add("llave-renglon-abajo");
        }
        if (r.tipo() != Tipo.DESCANSO) {
            var franja = new Region();
            franja.getStyleClass().add(roja ? "llave-franja-red" : "llave-franja-blue");
            franja.setMinWidth(4);
            franja.setPrefWidth(4);
            franja.setMaxWidth(4);
            fila.getChildren().add(franja);
        }
        var texto = new Label(r.texto());
        if (r.tipo() == Tipo.NOMBRE) {
            texto.getStyleClass().add("llave-nombre");
            // Un nombre cortado en la casilla se lee completo al pasar el puntero (v7 §5.5, torneo p2).
            texto.setTooltip(new Tooltip(r.texto()));
            if (ganadora != null && ganadora == esquina) {
                texto.getStyleClass().add("llave-ganador");
            } else if (ganadora != null) {
                texto.getStyleClass().add("llave-perdedor");
            }
        } else {
            texto.getStyleClass().add("llave-apoyo");
            if (r.tipo() == Tipo.DESCANSO) {
                fila.setPadding(new javafx.geometry.Insets(0, 0, 0, 14));
            }
        }
        var textos = new VBox(0, texto);
        textos.getStyleClass().add("llave-textos");
        textos.setAlignment(Pos.CENTER_LEFT);
        if (r.club() != null && r.tipo() == Tipo.NOMBRE) {
            var club = new Label(r.club());
            club.getStyleClass().add("llave-club");
            textos.getChildren().add(club);
        }
        HBox.setHgrow(textos, Priority.ALWAYS);
        fila.getChildren().add(textos);
        if (ganadora != null && ganadora == esquina && r.tipo() == Tipo.NOMBRE) {
            var palomita = Icons.icon("check", 20);
            palomita.getStyleClass().add("llave-palomita");
            fila.getChildren().add(palomita);
            HBox.setMargin(palomita, new javafx.geometry.Insets(0, 12, 0, 0));
        }
        return fila;
    }

    private static Region grow() {
        var g = new Region();
        HBox.setHgrow(g, Priority.ALWAYS);
        return g;
    }

    /**
     * Tarjeta del campeón (recipe 15): contorno punteado, el trofeo, y «En curso» o el nombre del campeón. Su alto es
     * el de su contenido y queda centrada en la última ronda; el título «Campeón» va como cabecera de la columna.
     */
    private VBox campeon(double x, double ancho, double cy) {
        var tarjeta = new VBox(4);
        tarjeta.getStyleClass().add("llave-campeon");
        tarjeta.setAlignment(Pos.CENTER);
        tarjeta.getChildren().add(trofeo());
        if (llave.n() == 1) {
            var nombre = new Label(nombreDe(1));
            nombre.getStyleClass().add("llave-campeon-nombre");
            var apoyo = new Label("Único inscrito: campeón sin combates.");
            apoyo.getStyleClass().add("llave-apoyo");
            tarjeta.getChildren().addAll(nombre, apoyo);
        } else if (campeon != null) {
            var nombre = new Label(campeon);
            nombre.getStyleClass().add("llave-campeon-nombre");
            tarjeta.getChildren().add(nombre);
        } else {
            var espera = new Label("En curso");
            espera.getStyleClass().add("llave-apoyo");
            tarjeta.getChildren().add(espera);
        }
        tarjeta.setLayoutX(x);
        tarjeta.setPrefWidth(ancho);
        tarjeta.setMinWidth(ancho);
        tarjeta.setMaxWidth(ancho);
        if (Double.isNaN(cy)) {
            // Sin combate (N = 1): arriba de todo.
            tarjeta.setLayoutY(TOP);
        } else {
            tarjeta.setLayoutY(cy - tarjeta.prefHeight(-1) / 2);
            // Al tener su alto real (tras el CSS y el primer diseño), se vuelve a centrar en su combate.
            tarjeta.heightProperty().addListener((o, viejo, nuevo) -> tarjeta.setLayoutY(cy - nuevo.doubleValue() / 2));
        }
        return tarjeta;
    }

    /** El trofeo de 32 px del campeón. */
    private static Pane trofeo() {
        var trofeo = Icons.icon("trophy", 32);
        trofeo.getStyleClass().add("llave-medalla");
        return trofeo;
    }

    /** Ancho del texto {@code texto} en la fuente dada, con margen para que el texto no se corte al pintarlo. */
    private static double anchoDe(String texto, String familia, double tamano) {
        var t = new Text(texto);
        t.setFont(Font.font(familia, FontWeight.NORMAL, tamano));
        return t.getLayoutBounds().getWidth() * FACTOR_TEXTO;
    }

    /** Ancho de la tarjeta del campeón: la línea más ancha de su contenido más el relleno. */
    private double anchoCampeon() {
        double ancho = CHAMP_W;
        if (llave.n() == 1) {
            ancho = Math.max(ancho, anchoDe(nombreDe(1), "Montserrat ExtraBold", 24) + 40);
            ancho = Math.max(ancho, anchoDe("Único inscrito: campeón sin combates.", "Montserrat Medium", 14) + 40);
        } else if (campeon != null) {
            ancho = Math.max(ancho, anchoDe(campeon, "Montserrat ExtraBold", 24) + 40);
        }
        return ancho;
    }
}
