package com.sigebox.central.ui.torneo;

import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.Llave;
import com.sigebox.core.torneo.Ronda;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

/**
 * La gráfica de una llave (spec 011 §B, DESIGN §7.9): una columna por ronda con su nombre, una caja por combate con
 * dos renglones (Roja arriba, Azul abajo), los descansos marcados, las líneas a la ronda siguiente y, al final, la
 * tarjeta del campeón. Antes del sorteo los lugares dicen «Lugar n»; {@code nombres[i]} es el inscrito del lugar i + 1
 * cuando ya hay sorteo (o, con N = 1, el único inscrito). Las rondas y los descansos salen de {@link Llave}.
 *
 * <p>Cada columna se ensancha para que ningún nombre quede cortado con «…».
 */
public final class LlaveView extends Pane {

    /** Alto de una caja de combate (dos renglones de {@link #ROW_H}). */
    static final double BOX_H = 64;
    static final double ROW_H = 32;
    /** Ancho mínimo de una columna (DESIGN §7.9: 208 px). */
    static final double BOX_MIN_W = 208;
    static final double COL_GAP = 40;
    /** Distancia vertical entre los centros de dos combates de la primera ronda: deja sitio a la línea de resultado y al chip «Papel». */
    static final double PITCH = 96;
    /** Espacio arriba de la primera ronda para su nombre. */
    static final double TOP = 40;
    static final double CHAMP_W = 232;
    /** Alto del área de una llave sin combates (N = 1): cabe la tarjeta del campeón con su contenido. */
    static final double ALTO_SIN_COMBATE = 200;
    /** Espacio horizontal que una caja necesita además del texto: márgenes, punto de esquina y aire. */
    private static final double PAD_TEXTO = 56;
    private static final double FACTOR_TEXTO = 1.15;

    private static final String ESTILO_NOMBRE = "-fx-font-size: 14px; -fx-text-fill: -sg-ink;";
    private static final String ESTILO_APOYO = "-fx-font-size: 14px; -fx-text-fill: -sg-ink-2;";
    /** El nombre del ganador de un combate con resultado: como un nombre, en negrita (DSK-081). */
    private static final String ESTILO_GANADOR = ESTILO_NOMBRE + " -fx-font-weight: 700;";
    private static final String ESTILO_RONDA = "-fx-font-size: 13px; -fx-font-weight: 600; -fx-text-fill: -sg-ink-2;";
    private static final String ESTILO_LINEA = "-fx-stroke: -sg-ink-3; -fx-stroke-width: 2px;";
    /** La línea bajo una caja con resultado: pequeña y en tinta secundaria (DSK-081). */
    private static final String ESTILO_RESULTADO = "-fx-font-size: 11px; -fx-font-weight: 600; -fx-text-fill: -sg-ink-2;";
    private static final String ESTILO_CAMPEON = "-fx-font-family: 'Barlow Condensed'; -fx-font-size: 24px;"
            + " -fx-font-weight: 800; -fx-text-fill: -sg-ink;";
    private static final String ESTILO_CAJA = "-fx-background-color: -sg-surface; -fx-background-radius: 12px;"
            + " -fx-border-color: -sg-line; -fx-border-radius: 12px; -fx-border-width: 1px;";

    /** NOMBRE: un inscrito con su nombre. LUGAR: «Lugar n», antes del sorteo. */
    private enum Tipo { NOMBRE, LUGAR, POR_DEFINIR, DESCANSO }

    /** Un renglón de una caja: su texto, su tipo y, si es un lugar, cuál. */
    private record Renglon(String texto, Tipo tipo, int lugar) {

        Renglon(String texto, Tipo tipo) {
            this(texto, tipo, 0);
        }
    }

    /** Un combate: su ronda (desde 1), su nombre de ronda, su número dentro de la ronda (desde 1) y sus dos renglones. */
    private record Combate(int k, String ronda, int numero, Renglon arriba, Renglon abajo) {
        boolean descanso() {
            return abajo.tipo() == Tipo.DESCANSO;
        }
    }

    private final Llave llave;
    private final List<String> nombres;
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

    /**
     * La llave de {@code llave}; {@code nombres} puede ir vacío (antes del sorteo) o traer el inscrito de cada lugar.
     *
     * @param femenil si la rama es femenil: la tarjeta dice «Campeona»
     */
    public LlaveView(Llave llave, List<String> nombres, boolean femenil) {
        this(llave, nombres, femenil, Map.of(), null);
    }

    /**
     * Lo que se sabe de un combate con resultado (DSK-081): quién ocupa cada esquina, quién ganó y cómo.
     *
     * @param roja nombre en la esquina roja, o {@code null} si todavía no se sabe
     * @param azul nombre en la esquina azul, o {@code null} si todavía no se sabe
     * @param ganadora esquina que ganó, o {@code null} (sin resultado o DWO)
     * @param detalle el método y la decisión: «WO», «5:0», «RSC R3», «DWO»
     */
    public record Caja(String roja, String azul, Esquina ganadora, String detalle, boolean papel) {

        /** Un combate en vivo (no de papel): como {@link #Caja(String, String, Esquina, String, boolean)} con {@code false}. */
        public Caja(String roja, String azul, Esquina ganadora, String detalle) {
            this(roja, azul, ganadora, detalle, false);
        }
    }

    /**
     * Como el anterior, con los combates que ya tienen resultado ({@code cajas}, por su id) y el nombre del campeón
     * ({@code null} si aún no hay).
     */
    public LlaveView(Llave llave, List<String> nombres, boolean femenil, Map<IdCombate, Caja> cajas, String campeon) {
        this.llave = llave;
        this.nombres = nombres == null ? List.of() : List.copyOf(nombres);
        this.femenil = femenil;
        this.cajas = cajas == null ? Map.of() : Map.copyOf(cajas);
        this.campeon = campeon;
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

    // ------------------------------------------------------------------ modelo

    private boolean tieneNombre(int lugar) {
        return lugar - 1 < nombres.size() && nombres.get(lugar - 1) != null && !nombres.get(lugar - 1).isBlank();
    }

    private String nombreDe(int lugar) {
        return tieneNombre(lugar) ? nombres.get(lugar - 1) : "Lugar " + lugar;
    }

    private Renglon lugar(int lugar) {
        return new Renglon(nombreDe(lugar), tieneNombre(lugar) ? Tipo.NOMBRE : Tipo.LUGAR, lugar);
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
                            ? new Renglon("Descanso", Tipo.DESCANSO)
                            : lugar(cruce.segundo());
                    c = new Combate(k + 1, nombre, j + 1, lugar(cruce.primero()), abajo);
                } else {
                    var previa = salida.get(k - 1);
                    c = new Combate(k + 1, nombre, j + 1, pasa(previa.get(2 * j)), pasa(previa.get(2 * j + 1)));
                }
                ronda.add(conCaja(c));
            }
            salida.add(ronda);
        }
        return salida;
    }

    /** Quién ocupa un lado de la ronda siguiente: el inscrito de un descanso pasa solo; el resto, por definir. */
    private static Renglon pasa(Combate previo) {
        return previo.descanso() ? previo.arriba() : new Renglon("Por definir", Tipo.POR_DEFINIR);
    }

    /**
     * Si la caja de este combate ya sabe sus esquinas (DSK-081), pone sus nombres; si una esquina aún no se sabe, dice
     * «Por definir». Sin caja, el combate queda como lo dibuja la llave.
     */
    private Combate conCaja(Combate c) {
        var caja = cajas.get(new IdCombate(c.k(), c.numero()));
        if (caja == null || c.descanso()) {
            return c;
        }
        return new Combate(c.k(), c.ronda(), c.numero(), nombreEn(c.arriba(), caja.roja()),
                nombreEn(c.abajo(), caja.azul()));
    }

    /** El renglón con el nombre {@code nombre}, conservando el lugar del renglón original; «Por definir» si falta. */
    private static Renglon nombreEn(Renglon original, String nombre) {
        if (nombre == null) {
            return new Renglon("Por definir", Tipo.POR_DEFINIR);
        }
        return new Renglon(nombre, Tipo.NOMBRE, original.lugar());
    }

    // ------------------------------------------------------------------ dibujo

    private void construir() {
        var rondas = rondas();
        int r = rondas.size();
        var anchos = new double[r + 1];
        for (int k = 0; k < r; k++) {
            double ancho = BOX_MIN_W;
            for (var c : rondas.get(k)) {
                ancho = Math.max(ancho, anchoDe(c.arriba().texto(), "Inter", 14, FontWeight.NORMAL) + PAD_TEXTO);
                ancho = Math.max(ancho, anchoDe(c.abajo().texto(), "Inter", 14, FontWeight.NORMAL) + PAD_TEXTO);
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
            nombre.setStyle(ESTILO_RONDA);
            nombre.setLayoutX(x[k]);
            nombre.setLayoutY(TOP / 4);
            piezas.add(nombre);
            for (var c : rondas.get(k)) {
                double yCaja = centro(k, c.numero() - 1) - BOX_H / 2;
                var caja = caja(c, x[k], yCaja, anchos[k]);
                piezas.add(caja);
                var linea = lineaDeResultado(c, x[k], yCaja, anchos[k]);
                if (linea != null) {
                    piezas.add(linea);
                }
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
                            pasan.set(origen, ((HBox) caja.getChildren().get(i)));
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
        piezas.add(campeon(x[r], anchos[r], cyCampeon));

        getChildren().addAll(lineas);
        getChildren().addAll(piezas);
        double ancho = x[r] + anchos[r];
        double alto = r == 0 ? TOP + ALTO_SIN_COMBATE : TOP + PITCH * (llave.tamano() / 2);
        setPrefSize(ancho, alto);
        setMinSize(ancho, alto);
        setMaxSize(ancho, alto);
    }

    /** Centro vertical del combate {@code j} (desde 0) de la ronda {@code k} (desde 0). */
    /** El texto del renglón {@code i} (0 = Roja) de una caja. */
    private static Node texto(VBox caja, int i) {
        var fila = (HBox) caja.getChildren().get(i);
        var hijos = fila.getChildren();
        var ultimo = hijos.get(hijos.size() - 1);
        return ultimo.getStyleClass().contains("llave-detalle") ? hijos.get(hijos.size() - 2) : ultimo;
    }

    private static double centro(int k, int j) {
        return TOP + PITCH * Math.pow(2, k) * (j + 0.5);
    }

    private static Line linea(double x1, double y1, double x2, double y2) {
        var l = new Line(x1, y1, x2, y2);
        l.setStyle(ESTILO_LINEA);
        return l;
    }

    private VBox caja(Combate c, double x, double y, double ancho) {
        var box = new VBox(renglon(c.arriba(), true), renglon(c.abajo(), false));
        box.getStyleClass().add("llave-caja");
        if (c.descanso()) {
            box.getStyleClass().add("llave-descanso");
        }
        box.setStyle(ESTILO_CAJA + (c.descanso() ? " -fx-border-style: dashed;" : ""));
        box.setLayoutX(x);
        box.setLayoutY(y);
        box.setPrefSize(ancho, BOX_H);
        box.setMinSize(ancho, BOX_H);
        box.setMaxSize(ancho, BOX_H);
        var caja = cajas.get(new IdCombate(c.k(), c.numero()));
        if (caja != null && caja.ganadora() != null) {
            marcarGanador(box, caja);
        }
        box.setAccessibleText(c.ronda() + ", combate " + c.numero() + ". Esquina roja, " + c.arriba().texto()
                + ". Esquina azul, " + c.abajo().texto() + "."
                + (caja != null && caja.ganadora() != null ? " Gana " + (caja.ganadora() == Esquina.ROJA
                        ? c.arriba().texto() : c.abajo().texto()) + ", " + caja.detalle() + "." : ""));
        return box;
    }

    /** Pone en negrita el nombre del ganador (DSK-081); el método va en la línea bajo la caja. */
    private static void marcarGanador(VBox box, Caja caja) {
        var nombre = (Label) texto(box, caja.ganadora() == Esquina.ROJA ? 0 : 1);
        nombre.getStyleClass().add("llave-ganador");
        nombre.setStyle(ESTILO_GANADOR);
    }

    /**
     * La línea bajo una caja con resultado (DSK-081): «Papel · ✓ Gana Roja · WP 3:2», o «Sin ganador · DWO» con DWO.
     * Vacía sin resultado. Cabe en el hueco entre cajas: no mueve las cajas ni sus líneas.
     */
    private Node lineaDeResultado(Combate c, double x, double y, double ancho) {
        var caja = cajas.get(new IdCombate(c.k(), c.numero()));
        if (caja == null || caja.detalle() == null) {
            return null;
        }
        String quien = caja.ganadora() == null ? "Sin ganador" : "✓ Gana "
                + (caja.ganadora() == Esquina.ROJA ? "Roja" : "Azul");
        var linea = new Label(quien + " · " + caja.detalle());
        linea.getStyleClass().add("llave-resultado");
        linea.setStyle(ESTILO_RESULTADO);
        // «Papel» es un chip neutro junto al resultado (DESIGN §10, DSK-081), no texto de la línea.
        Node fila = linea;
        if (caja.papel()) {
            var chip = Ui.chip("Papel", "neutral", null);
            var hilera = new HBox(6, chip, linea);
            hilera.setAlignment(Pos.CENTER_LEFT);
            fila = hilera;
        }
        fila.setLayoutX(x);
        fila.setLayoutY(y + BOX_H + 2);
        if (fila instanceof javafx.scene.layout.Region r) {
            r.setPrefWidth(ancho);
            r.setMaxWidth(ancho);
        }
        return fila;
    }

    private static HBox renglon(Renglon r, boolean roja) {
        var fila = new HBox(8);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setPrefHeight(ROW_H);
        fila.setMinHeight(ROW_H);
        fila.setMaxHeight(ROW_H);
        fila.setStyle("-fx-padding: 0 12px 0 12px;");
        if (r.tipo() != Tipo.DESCANSO) {
            fila.getChildren().add(Ui.cornerDot(roja));
        }
        var texto = new Label(r.texto());
        texto.setStyle(r.tipo() == Tipo.NOMBRE ? ESTILO_NOMBRE : ESTILO_APOYO);
        if (r.tipo() == Tipo.NOMBRE) {
            texto.getStyleClass().add("llave-nombre");
        }
        texto.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(texto, Priority.ALWAYS);
        fila.getChildren().add(texto);
        return fila;
    }

    /**
     * Tarjeta del campeón (DESIGN §7.9): medalla de 24 px en acento, «Campeón» o «Campeona» en Inter 600 13, el nombre
     * en Barlow 800 24. Su alto es el de su contenido y queda centrada en la última ronda.
     */
    private VBox campeon(double x, double ancho, double cy) {
        var tarjeta = new VBox(4);
        tarjeta.getStyleClass().add("llave-campeon");
        tarjeta.setStyle("-fx-background-color: -sg-surface-2; -fx-background-radius: 24px; -fx-padding: 16px;");
        var titulo = new Label(femenil ? "Campeona" : "Campeón");
        titulo.setStyle(ESTILO_RONDA);
        tarjeta.getChildren().addAll(medalla(), titulo);
        if (llave.n() == 1) {
            var nombre = new Label(nombreDe(1));
            nombre.setStyle(ESTILO_CAMPEON);
            var apoyo = new Label("Único inscrito: campeón sin combates.");
            apoyo.setStyle(ESTILO_APOYO);
            tarjeta.getChildren().addAll(nombre, apoyo);
        } else if (campeon != null) {
            var nombre = new Label(campeon);
            nombre.setStyle(ESTILO_CAMPEON);
            nombre.getStyleClass().add("llave-campeon-nombre");
            tarjeta.getChildren().add(nombre);
        } else {
            var espera = new Label("En curso");
            espera.setStyle(ESTILO_APOYO);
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

    /** Medalla de 24 px dibujada con formas: un aro, dos cintas y un punto, en el color de acento. */
    private static Pane medalla() {
        var cinta1 = new Line(8, 1, 10, 9);
        var cinta2 = new Line(16, 1, 14, 9);
        cinta1.setStyle("-fx-stroke: -sg-accent; -fx-stroke-width: 2px;");
        cinta2.setStyle("-fx-stroke: -sg-accent; -fx-stroke-width: 2px;");
        var aro = new Circle(12, 16, 7);
        aro.setStyle("-fx-fill: transparent; -fx-stroke: -sg-accent; -fx-stroke-width: 2px;");
        var punto = new Circle(12, 16, 2.5);
        punto.setStyle("-fx-fill: -sg-accent;");
        var medalla = new Pane(cinta1, cinta2, aro, punto);
        medalla.getStyleClass().add("llave-medalla");
        medalla.setPrefSize(24, 24);
        medalla.setMinSize(24, 24);
        medalla.setMaxSize(24, 24);
        return medalla;
    }

    /** Ancho del texto {@code texto} en la fuente dada, con margen para que el texto no se corte al pintarlo. */
    private static double anchoDe(String texto, String familia, double tamano, FontWeight peso) {
        var t = new Text(texto);
        t.setFont(Font.font(familia, peso, tamano));
        return t.getLayoutBounds().getWidth() * FACTOR_TEXTO;
    }

    /** Ancho de la tarjeta del campeón: la línea más ancha de su contenido más el relleno. */
    private double anchoCampeon() {
        double ancho = CHAMP_W;
        if (llave.n() == 1) {
            ancho = Math.max(ancho, anchoDe(nombreDe(1), "Barlow Condensed", 24, FontWeight.EXTRA_BOLD) + 40);
            ancho = Math.max(ancho, anchoDe("Único inscrito: campeón sin combates.", "Inter", 14,
                    FontWeight.NORMAL) + 40);
        }
        return ancho;
    }
}
