package com.sigebox.central.ui.torneo;

import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.torneo.Llave;
import com.sigebox.core.torneo.Ronda;
import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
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
    /** Distancia vertical entre los centros de dos combates de la primera ronda. */
    static final double PITCH = 80;
    /** Espacio arriba de la primera ronda para su nombre. */
    static final double TOP = 40;
    static final double CHAMP_W = 232;
    static final double CHAMP_H = 112;
    /** Espacio horizontal que una caja necesita además del texto: márgenes, punto de esquina y aire. */
    private static final double PAD_TEXTO = 56;
    private static final double FACTOR_TEXTO = 1.15;

    private static final String ESTILO_NOMBRE = "-fx-font-size: 14px; -fx-text-fill: -sg-ink;";
    private static final String ESTILO_APOYO = "-fx-font-size: 14px; -fx-text-fill: -sg-ink-2;";
    private static final String ESTILO_RONDA = "-fx-font-size: 13px; -fx-font-weight: 600; -fx-text-fill: -sg-ink-2;";
    private static final String ESTILO_LINEA = "-fx-stroke: -sg-line; -fx-stroke-width: 1px;";
    private static final String ESTILO_CAJA = "-fx-background-color: -sg-surface; -fx-background-radius: 12px;"
            + " -fx-border-color: -sg-line; -fx-border-radius: 12px; -fx-border-width: 1px;";

    /** NOMBRE: un inscrito con su nombre. LUGAR: «Lugar n», antes del sorteo. */
    private enum Tipo { NOMBRE, LUGAR, POR_DEFINIR, DESCANSO }

    /** Un renglón de una caja: su texto, su tipo y, si es un lugar, cuál. */
    private record Renglon(String texto, Tipo tipo) {
    }

    /** Un combate: su ronda, su número dentro de la ronda (desde 1) y sus dos renglones. */
    private record Combate(String ronda, int numero, Renglon arriba, Renglon abajo) {
        boolean descanso() {
            return abajo.tipo() == Tipo.DESCANSO;
        }
    }

    private final Llave llave;
    private final List<String> nombres;
    private final boolean femenil;

    /**
     * La llave de {@code llave}; {@code nombres} puede ir vacío (antes del sorteo) o traer el inscrito de cada lugar.
     *
     * @param femenil si la rama es femenil: la tarjeta dice «Campeona»
     */
    public LlaveView(Llave llave, List<String> nombres, boolean femenil) {
        this.llave = llave;
        this.nombres = nombres == null ? List.of() : List.copyOf(nombres);
        this.femenil = femenil;
        construir();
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
        return new Renglon(nombreDe(lugar), tieneNombre(lugar) ? Tipo.NOMBRE : Tipo.LUGAR);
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
                if (k == 0) {
                    var cruce = llave.primeraRonda().get(j);
                    var abajo = cruce.segundo() == null
                            ? new Renglon("Descanso", Tipo.DESCANSO)
                            : lugar(cruce.segundo());
                    ronda.add(new Combate(nombre, j + 1, lugar(cruce.primero()), abajo));
                } else {
                    var previa = salida.get(k - 1);
                    ronda.add(new Combate(nombre, j + 1, pasa(previa.get(2 * j)), pasa(previa.get(2 * j + 1))));
                }
            }
            salida.add(ronda);
        }
        return salida;
    }

    /** Quién ocupa un lado de la ronda siguiente: el inscrito de un descanso pasa solo; el resto, por definir. */
    private static Renglon pasa(Combate previo) {
        return previo.descanso() ? previo.arriba() : new Renglon("Por definir", Tipo.POR_DEFINIR);
    }

    // ------------------------------------------------------------------ dibujo

    private void construir() {
        var rondas = rondas();
        int r = rondas.size();
        var anchos = new double[r + 1];
        for (int k = 0; k < r; k++) {
            double ancho = BOX_MIN_W;
            for (var c : rondas.get(k)) {
                ancho = Math.max(ancho, anchoDe(c.arriba().texto(), 14, false) + PAD_TEXTO);
                ancho = Math.max(ancho, anchoDe(c.abajo().texto(), 14, false) + PAD_TEXTO);
            }
            anchos[k] = ancho;
        }
        anchos[r] = llave.n() == 1 ? Math.max(CHAMP_W, anchoDe(nombreDe(1), 18, true) + 48) : CHAMP_W;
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
                piezas.add(caja(c, x[k], centro(k, c.numero() - 1) - BOX_H / 2, anchos[k]));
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
        double cyCampeon = TOP + CHAMP_H / 2;
        if (r > 0) {
            double yFinal = centro(r - 1, 0);
            lineas.add(linea(x[r - 1] + anchos[r - 1], yFinal, x[r], yFinal));
            cyCampeon = yFinal;
        }
        piezas.add(campeon(x[r], anchos[r], cyCampeon));

        getChildren().addAll(lineas);
        getChildren().addAll(piezas);
        double ancho = x[r] + anchos[r];
        double alto = r == 0 ? TOP + CHAMP_H : TOP + PITCH * (llave.tamano() / 2);
        setPrefSize(ancho, alto);
        setMinSize(ancho, alto);
        setMaxSize(ancho, alto);
    }

    /** Centro vertical del combate {@code j} (desde 0) de la ronda {@code k} (desde 0). */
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
        box.setAccessibleText(c.ronda() + ", combate " + c.numero() + ". Esquina roja, " + c.arriba().texto()
                + ". Esquina azul, " + c.abajo().texto() + ".");
        return box;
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
        texto.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(texto, Priority.ALWAYS);
        fila.getChildren().add(texto);
        return fila;
    }

    private VBox campeon(double x, double ancho, double cy) {
        var tarjeta = new VBox(4);
        tarjeta.getStyleClass().add("llave-campeon");
        tarjeta.setStyle("-fx-background-color: -sg-surface-2; -fx-background-radius: 24px; -fx-padding: 16px;");
        var titulo = new Label(femenil ? "Campeona" : "Campeón");
        titulo.setStyle(ESTILO_RONDA);
        titulo.setGraphic(icono("trophy"));
        titulo.setGraphicTextGap(6);
        tarjeta.getChildren().add(titulo);
        if (llave.n() == 1) {
            var nombre = new Label(nombreDe(1));
            nombre.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: -sg-ink;");
            var apoyo = new Label("Único inscrito: campeón sin combates.");
            apoyo.setStyle(ESTILO_APOYO);
            tarjeta.getChildren().addAll(nombre, apoyo);
        } else {
            var espera = new Label("En curso");
            espera.setStyle(ESTILO_APOYO);
            tarjeta.getChildren().add(espera);
        }
        tarjeta.setLayoutX(x);
        tarjeta.setLayoutY(cy - CHAMP_H / 2);
        tarjeta.setPrefSize(ancho, CHAMP_H);
        tarjeta.setMinSize(ancho, CHAMP_H);
        tarjeta.setMaxSize(ancho, CHAMP_H);
        return tarjeta;
    }

    private static javafx.scene.Node icono(String nombre) {
        var icono = Icons.icon(nombre, 16);
        icono.getStyleClass().add("accent");
        return icono;
    }

    /** Ancho de {@code texto} en la fuente dada, con margen para que el texto no se corte al pintarlo. */
    private static double anchoDe(String texto, double tamano, boolean negrita) {
        var t = new Text(texto);
        t.setFont(Font.font("Inter", negrita ? FontWeight.EXTRA_BOLD : FontWeight.NORMAL, tamano));
        return t.getLayoutBounds().getWidth() * FACTOR_TEXTO;
    }
}
