package com.sigebox.central.ui.torneo;

import com.sigebox.central.ui.theme.Motion;
import com.sigebox.central.ui.theme.Theme;
import java.util.ArrayList;
import java.util.List;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.ParallelTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.Pane;
import javafx.util.Duration;

/**
 * La animación del sorteo (spec 011 §C, DESIGN §7.10). El acomodo ya está guardado: la animación solo lo muestra.
 *
 * <ol>
 *   <li>Cada nombre viaja del panel de inscritos a su lugar, en el orden de los lugares, en 400 ms con la curva de
 *       §3.7. Los nombres arrancan escalonados cada min(60 ms, 2 000 ms ÷ (N − 1)). Sin origen a la vista (llaves
 *       grandes, lugar fuera del desplazamiento), el nombre aparece en su lugar con un fundido de {@code motion_base}.
 *   <li>Una pausa de 200 ms.
 *   <li>Los cruces de la primera ronda se forman uno por uno de arriba abajo en {@code motion_fast}, escalonados cada
 *       min(40 ms, 1 080 ms ÷ (cruces − 1)); el inscrito con descanso se desliza a la ronda siguiente en
 *       {@code motion_enter}.
 * </ol>
 *
 * <p>Dura 4 s o menos para cualquier N. {@link #saltar()} deja el estado final al momento. Con movimiento reducido no
 * hay animación: el estado final aparece de una vez y el final se avisa en {@link #play()}.
 */
final class SorteoAnimacion {

    static final double VIAJE_MS = 400;
    static final double PAUSA_MS = 200;
    static final double CRUCE_MS = Motion.FAST.toMillis();
    static final double PASA_MS = Motion.ENTER.toMillis();
    /** Opacidad de una caja de la primera ronda antes de formarse su cruce. */
    static final double CRUCE_ANTES = 0.3;
    /** Distancia que recorre el inscrito con descanso al pasar a la ronda siguiente. */
    private static final double PASA_DX = -24;

    private final List<Node> nombres;
    private final List<Node> cruces;
    private final List<Node> pasan;
    private final Runnable alTerminar;
    private List<Node> origenes = List.of();
    private Pane capa;
    private Node vista;

    private final List<Animation> enCurso = new ArrayList<>();
    private final List<Node> fantasmas = new ArrayList<>();
    private Timeline guion;
    private boolean corriendo;
    private boolean terminada;
    private double duracion;

    /**
     * @param nombres los nombres de la llave, en el orden de los lugares (lugar 1 primero)
     * @param cruces las cajas de la primera ronda, de arriba abajo
     * @param pasan por cada cruce, el renglón de la ronda siguiente al que pasa su inscrito con descanso, o {@code null}
     * @param alTerminar se llama una vez, al terminar o al saltar
     */
    SorteoAnimacion(List<? extends Node> nombres, List<? extends Node> cruces, List<? extends Node> pasan,
            Runnable alTerminar) {
        this.nombres = List.copyOf(nombres);
        this.cruces = List.copyOf(cruces);
        this.pasan = new ArrayList<>(pasan);
        this.alTerminar = alTerminar;
    }

    /**
     * De dónde sale cada nombre: {@code origenes.get(i)} es el renglón del panel de inscritos del nombre
     * {@code nombres.get(i)} (o {@code null}). Los viajes se dibujan en {@code capa}, encima de la pantalla, y solo
     * para los lugares que se ven dentro de {@code vista}.
     */
    SorteoAnimacion desde(List<? extends Node> origenes, Pane capa, Node vista) {
        this.origenes = new ArrayList<>(origenes);
        this.capa = capa;
        this.vista = vista;
        return this;
    }

    /** Escalón entre dos nombres: min(60 ms, 2 000 ms ÷ (N − 1)). */
    static double escalonNombres(int n) {
        return n <= 1 ? 0 : Math.min(60, 2000.0 / (n - 1));
    }

    /** Escalón entre dos cruces: min(40 ms, 1 080 ms ÷ (cruces − 1)). */
    static double escalonCruces(int cruces) {
        return cruces <= 1 ? 0 : Math.min(40, 1080.0 / (cruces - 1));
    }

    /** Duración completa (sin movimiento reducido) para {@code nombres} nombres y {@code cruces} cajas. */
    static double duracionMs(int nombres, int cruces) {
        double fase1 = nombres <= 0 ? 0 : (nombres - 1) * escalonNombres(nombres) + VIAJE_MS;
        double fase3 = cruces <= 0 ? 0 : (cruces - 1) * escalonCruces(cruces) + Math.max(CRUCE_MS, PASA_MS);
        return fase1 + PAUSA_MS + fase3;
    }

    /** Empieza; con movimiento reducido deja el estado final y avisa en el acto. */
    void play() {
        if (Theme.reducedMotion()) {
            duracion = 0;
            terminar();
            return;
        }
        for (var n : nombres) {
            n.setOpacity(0);
        }
        for (var c : cruces) {
            c.setOpacity(CRUCE_ANTES);
        }
        for (var p : pasan) {
            if (p != null) {
                p.setOpacity(0);
            }
        }
        duracion = duracionMs(nombres.size(), cruces.size());
        guion = new Timeline();
        double paso = escalonNombres(nombres.size());
        for (int i = 0; i < nombres.size(); i++) {
            int k = i;
            guion.getKeyFrames().add(new KeyFrame(Duration.millis(i * paso), e -> llegaNombre(k)));
        }
        double inicioCruces = (nombres.isEmpty() ? 0 : (nombres.size() - 1) * paso + VIAJE_MS) + PAUSA_MS;
        double pasoCruce = escalonCruces(cruces.size());
        for (int j = 0; j < cruces.size(); j++) {
            int k = j;
            guion.getKeyFrames().add(new KeyFrame(Duration.millis(inicioCruces + j * pasoCruce), e -> formaCruce(k)));
        }
        guion.getKeyFrames().add(new KeyFrame(Duration.millis(duracion), e -> terminar()));
        corriendo = true;
        guion.play();
    }

    /** Salta al estado final (Esc o «Saltar»). */
    void saltar() {
        if (terminada) {
            return;
        }
        terminar();
    }

    boolean corriendo() {
        return corriendo;
    }

    /** Lo que dura esta animación: 0 con movimiento reducido. */
    double duracionMs() {
        return duracion;
    }

    // ------------------------------------------------------------------ piezas

    private void llegaNombre(int i) {
        var destino = nombres.get(i);
        var origen = i < origenes.size() ? origenes.get(i) : null;
        var viaje = viaje(origen, destino);
        if (viaje != null) {
            correr(viaje);
            return;
        }
        var f = new FadeTransition(Motion.BASE, destino);
        f.setFromValue(0);
        f.setToValue(1);
        f.setInterpolator(Motion.EASE);
        correr(f);
    }

    /** Un nombre que vuela del panel a su lugar en la capa de encima; {@code null} si no se puede dibujar. */
    private Animation viaje(Node origen, Node destino) {
        if (origen == null || capa == null || vista == null || capa.getScene() == null
                || destino.getScene() == null || origen.getScene() == null) {
            return null;
        }
        Bounds de = capa.sceneToLocal(origen.localToScene(origen.getLayoutBounds()));
        Bounds a = capa.sceneToLocal(destino.localToScene(destino.getLayoutBounds()));
        Bounds visible = capa.sceneToLocal(vista.localToScene(vista.getLayoutBounds()));
        if (de == null || a == null || visible == null || !visible.contains(a.getCenterX(), a.getCenterY())) {
            return null;
        }
        var fantasma = new Label(destino instanceof Labeled l ? l.getText() : "");
        if (destino instanceof Labeled l) {
            fantasma.setStyle(l.getStyle());
        }
        fantasma.getStyleClass().add("llave-fantasma");
        fantasma.setManaged(false);
        fantasma.setMouseTransparent(true);
        fantasma.relocate(de.getMinX(), de.getMinY());
        fantasma.resize(Math.max(de.getWidth(), fantasma.prefWidth(-1)), de.getHeight());
        capa.getChildren().add(fantasma);
        fantasmas.add(fantasma);
        var t = new TranslateTransition(Duration.millis(VIAJE_MS), fantasma);
        t.setToX(a.getMinX() - de.getMinX());
        t.setToY(a.getMinY() - de.getMinY());
        t.setInterpolator(Motion.EASE);
        t.setOnFinished(e -> {
            capa.getChildren().remove(fantasma);
            fantasmas.remove(fantasma);
            destino.setOpacity(1);
        });
        return t;
    }

    private void formaCruce(int j) {
        var f = new FadeTransition(Motion.FAST, cruces.get(j));
        f.setFromValue(CRUCE_ANTES);
        f.setToValue(1);
        f.setInterpolator(Motion.EASE);
        var pasa = pasan.get(j);
        if (pasa == null) {
            correr(f);
            return;
        }
        pasa.setTranslateX(PASA_DX);
        var fp = new FadeTransition(Motion.ENTER, pasa);
        fp.setFromValue(0);
        fp.setToValue(1);
        var tp = new TranslateTransition(Motion.ENTER, pasa);
        tp.setToX(0);
        tp.setInterpolator(Motion.EASE);
        correr(new ParallelTransition(f, fp, tp));
    }

    private void correr(Animation a) {
        enCurso.add(a);
        a.play();
    }

    /** Estado final: todo visible y en su lugar; avisa una sola vez. */
    private void terminar() {
        if (guion != null) {
            guion.stop();
        }
        for (var a : enCurso) {
            a.stop();
        }
        enCurso.clear();
        if (capa != null) {
            capa.getChildren().removeAll(fantasmas);
        }
        fantasmas.clear();
        for (var lista : List.of(nombres, cruces, pasan)) {
            for (var n : lista) {
                if (n != null) {
                    n.setOpacity(1);
                    n.setTranslateX(0);
                    n.setTranslateY(0);
                }
            }
        }
        corriendo = false;
        if (!terminada) {
            terminada = true;
            alTerminar.run();
        }
    }
}
