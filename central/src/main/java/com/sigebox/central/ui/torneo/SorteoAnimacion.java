package com.sigebox.central.ui.torneo;

import com.sigebox.central.ui.theme.Motion;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.torneo.Llave;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Pane;
import javafx.util.Duration;

/**
 * La animación del sorteo (spec 011 §C, DSK-114). El acomodo ya está guardado: la animación solo lo muestra, pelea por
 * pelea, en el orden de la llave (de arriba abajo). Cada pelea dura {@link #PELEA_MS}:
 *
 * <ol>
 *   <li>La cámara se acerca a la caja de la pelea ({@link #ACERCAR_MS}) hasta {@link #ZOOM}, centrada en ella.
 *   <li>Llega el primer nombre y luego el segundo ({@link #VIAJE_MS} cada uno): vuela del panel de inscritos a su
 *       lugar si el origen está a la vista; si no, aparece con un fundido.
 *   <li>Se forma el cruce; el inscrito con descanso se desliza a la ronda siguiente.
 *   <li>Una pausa para leerlo y la cámara se aleja a la escala normal antes de la pelea siguiente.
 * </ol>
 *
 * <p>Todo el estado sale del tiempo ({@link #mostrar(double)}), así que la animación se puede ver en cualquier instante.
 * La duración es la suma de las peleas, sin tope: con llaves grandes «Saltar» o Esc ({@link #saltar()}) deja el estado
 * final al momento. Con movimiento reducido no hay animación ni zoom: el estado final aparece de una vez.
 */
final class SorteoAnimacion {

    /**
     * Cuánto se estira el ritmo de DSK-114 (una pelea de 4 s): cada fase conserva su proporción y el acomodo se ve
     * igual, solo más lento (DSK-120).
     */
    private static final double RITMO = 2.5;
    /** Lo que tarda cada pelea en acomodarse: 10 s (pedido de cris del 22/12, DSK-120). */
    static final double PELEA_MS = 4000 * RITMO;
    /** Lo que tarda la cámara en acercarse o alejarse. */
    static final double ACERCAR_MS = 800 * RITMO;
    /** Lo que tarda un nombre en llegar a su lugar. */
    static final double VIAJE_MS = 600 * RITMO;
    /** Cuándo arranca cada nombre dentro de su pelea. */
    static final double PRIMER_NOMBRE = ACERCAR_MS;
    static final double SEGUNDO_NOMBRE = PRIMER_NOMBRE + VIAJE_MS;
    /** Cuándo se forma el cruce dentro de su pelea, y lo que tarda. */
    static final double CRUCE_INICIO = SEGUNDO_NOMBRE + VIAJE_MS + 200 * RITMO;
    static final double CRUCE_MS = 400 * RITMO;
    /** Cuánto se acerca la cámara como máximo; si la caja no cabe, menos (la caja se ve completa). */
    static final double ZOOM = 1.8;
    /** Qué parte del cuadro puede ocupar la caja al acercarse. */
    static final double ENCUADRE = 0.85;
    /** Opacidad de una caja de la primera ronda antes de formarse su cruce. */
    static final double CRUCE_ANTES = 0.45;
    /** Distancia que recorre el inscrito con descanso al pasar a la ronda siguiente. */
    private static final double PASA_DX = -24;

    private final List<Node> nombres;
    private final List<Node> cruces;
    private final List<Node> pasan;
    private final Runnable alTerminar;
    /** Por cruce, los índices de sus nombres en {@link #nombres} (−1 si no hay segundo: descanso). */
    private final int[][] nombresDe;
    private List<Node> origenes = List.of();
    private Pane capa;
    private Node vista;
    private Node camara;

    private final Map<Integer, Label> fantasmas = new HashMap<>();
    private final Set<Integer> sinViaje = new HashSet<>();
    /** La franja de esquina de cada nombre, si su renglón la tiene. */
    private final Map<Integer, Optional<Node>> franjas = new HashMap<>();
    private final DoubleProperty tiempo = new SimpleDoubleProperty(0);
    private Timeline guion;
    private boolean corriendo;
    private boolean terminada;
    private double duracion;
    private int peleaALaVista = -1;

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
        this.nombresDe = repartir(this.nombres.size(), this.cruces.size());
        tiempo.addListener((o, antes, ahora) -> {
            if (corriendo) {
                mostrar(ahora.doubleValue());
            }
        });
    }

    /** Qué nombres van en cada cruce: los de {@link Llave#primeraRonda()}; si no cuadra, de dos en dos. */
    private static int[][] repartir(int nombres, int cruces) {
        int[][] out = new int[cruces][];
        List<Llave.Cruce> ronda = nombres >= 1 ? Llave.para(nombres).primeraRonda() : List.of();
        boolean cuadra = ronda.size() == cruces;
        for (int j = 0; j < cruces; j++) {
            if (cuadra) {
                var c = ronda.get(j);
                out[j] = new int[] {c.primero() - 1, c.segundo() == null ? -1 : c.segundo() - 1};
            } else {
                out[j] = new int[] {2 * j < nombres ? 2 * j : -1, 2 * j + 1 < nombres ? 2 * j + 1 : -1};
            }
        }
        return out;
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

    /**
     * La cámara: el nodo que se acerca a cada pelea (escala y traslado, sin cambiar su tamaño). Si es un
     * {@link ScrollPane}, antes de cada pelea se desplaza para que su caja quede a la vista.
     */
    SorteoAnimacion camara(Node camara) {
        this.camara = camara;
        return this;
    }

    /** Duración completa (sin movimiento reducido) para {@code cruces} peleas: la suma, sin tope. */
    static double duracionMs(int cruces) {
        return Math.max(0, cruces) * PELEA_MS;
    }

    /** Empieza; con movimiento reducido (o sin peleas) deja el estado final y avisa en el acto. */
    void play() {
        duracion = duracionMs(cruces.size());
        if (Theme.reducedMotion() || duracion == 0) {
            duracion = Theme.reducedMotion() ? 0 : duracion;
            terminar();
            return;
        }
        corriendo = true;
        mostrar(0);
        tiempo.set(0);
        guion = new Timeline(new KeyFrame(Duration.millis(duracion), new KeyValue(tiempo, duracion, Interpolator.LINEAR)));
        guion.setOnFinished(e -> terminar());
        guion.play();
    }

    /** Salta al estado final (Esc o «Saltar»). */
    void saltar() {
        if (terminada) {
            return;
        }
        terminar();
    }

    /** Detiene el reloj sin terminar (capturas: cada instante se pone a mano con {@link #mostrar(double)}). */
    void pausar() {
        if (guion != null) {
            guion.pause();
        }
    }

    boolean corriendo() {
        return corriendo;
    }

    /** Lo que dura esta animación: 0 con movimiento reducido. */
    double duracionMs() {
        return duracion;
    }

    /** Deja todo como se ve en el instante {@code ms} de la animación. */
    void mostrar(double ms) {
        if (terminada) {
            return;
        }
        for (int j = 0; j < cruces.size(); j++) {
            double u = ms - j * PELEA_MS;
            int[] dos = nombresDe[j];
            for (int k = 0; k < dos.length; k++) {
                if (dos[k] >= 0) {
                    nombre(dos[k], progreso(u, k == 0 ? PRIMER_NOMBRE : SEGUNDO_NOMBRE, VIAJE_MS));
                }
            }
            double q = suave(progreso(u, CRUCE_INICIO, CRUCE_MS));
            cruces.get(j).setOpacity(CRUCE_ANTES + (1 - CRUCE_ANTES) * q);
            var pasa = j < pasan.size() ? pasan.get(j) : null;
            if (pasa != null) {
                pasa.setOpacity(q);
                pasa.setTranslateX(PASA_DX * (1 - q));
            }
        }
        enfocar(ms);
    }

    // ------------------------------------------------------------------ piezas

    /** Progreso de 0 a 1 de una fase que empieza en {@code inicio} y dura {@code largo}. */
    private static double progreso(double u, double inicio, double largo) {
        return Math.max(0, Math.min(1, (u - inicio) / largo));
    }

    private static double suave(double p) {
        return Motion.EASE.interpolate(0.0, 1.0, p);
    }

    /** El nombre {@code i} con su llegada al {@code p} (0 a 1). */
    private void nombre(int i, double p) {
        pintarFranja(i, p >= 1); // el color de la esquina llega con el nombre (v7, receta 23)
        if (p <= 0 || p >= 1) {
            quitarFantasma(i);
            opacidad(i, p >= 1 ? 1 : 0);
            return;
        }
        var fantasma = fantasma(i);
        if (fantasma == null) {
            opacidad(i, suave(p));
            return;
        }
        opacidad(i, 0);
        double[] d = (double[]) fantasma.getUserData();
        double e = suave(p);
        fantasma.setTranslateX(d[0] * e);
        fantasma.setTranslateY(d[1] * e);
        fantasma.setScaleX(1 + (d[2] - 1) * e);
        fantasma.setScaleY(1 + (d[2] - 1) * e);
    }

    /**
     * La opacidad del nombre {@code i} y de lo que va con él en su renglón (el club, en {@code .llave-textos}): el club
     * no aparece antes que su nombre.
     */
    private void opacidad(int i, double o) {
        var nombre = nombres.get(i);
        nombre.setOpacity(o);
        if (nombre.getParent() != null && nombre.getParent().getStyleClass().contains("llave-textos")) {
            for (var hermano : nombre.getParent().getChildrenUnmodifiable()) {
                hermano.setOpacity(o);
            }
        }
    }

    private void pintarFranja(int i, boolean pintada) {
        franjas.computeIfAbsent(i, n -> franja(nombres.get(n))).ifPresent(f -> f.setOpacity(pintada ? 1 : 0));
    }

    /** La franja del renglón de {@code nombre} ({@code LlaveView}); un descanso no tiene. */
    private static Optional<Node> franja(Node nombre) {
        for (var p = nombre.getParent(); p != null; p = p.getParent()) {
            if (p.getStyleClass().contains("llave-renglon")) {
                return p.getChildrenUnmodifiable().stream().filter(n -> n.getStyleClass().stream()
                        .anyMatch(c -> c.startsWith("llave-franja-"))).findFirst();
            }
        }
        return Optional.empty();
    }

    /** El nombre que vuela del panel a su lugar en la capa de encima; {@code null} si no se puede dibujar. */
    private Label fantasma(int i) {
        var ya = fantasmas.get(i);
        if (ya != null || sinViaje.contains(i)) {
            return ya;
        }
        var destino = nombres.get(i);
        var origen = i < origenes.size() ? origenes.get(i) : null;
        if (origen == null || capa == null || vista == null || capa.getScene() == null
                || destino.getScene() == null || origen.getScene() == null) {
            sinViaje.add(i);
            return null;
        }
        Bounds de = capa.sceneToLocal(origen.localToScene(origen.getLayoutBounds()));
        Bounds a = capa.sceneToLocal(destino.localToScene(destino.getLayoutBounds()));
        Bounds visible = capa.sceneToLocal(vista.localToScene(vista.getLayoutBounds()));
        if (de == null || a == null || visible == null || !visible.contains(a.getCenterX(), a.getCenterY())) {
            sinViaje.add(i);
            return null;
        }
        var fantasma = new Label(destino instanceof Labeled l ? l.getText() : "");
        if (destino instanceof Labeled l) {
            // El mismo estilo que el nombre al llegar (fuente, peso y color de la llave), no el de la capa.
            fantasma.setStyle(l.getStyle());
            fantasma.setFont(l.getFont());
            fantasma.setTextFill(l.getTextFill());
        }
        fantasma.getStyleClass().add("llave-fantasma");
        fantasma.setManaged(false);
        fantasma.setMouseTransparent(true);
        double ancho = Math.max(de.getWidth(), fantasma.prefWidth(-1));
        fantasma.resize(ancho, de.getHeight());
        fantasma.relocate(de.getCenterX() - ancho / 2, de.getMinY());
        // Vuela de centro a centro y crece hasta el tamaño del nombre en la llave (que puede estar acercada).
        double escala = de.getHeight() > 0 ? a.getHeight() / de.getHeight() : 1;
        fantasma.setUserData(new double[] {a.getCenterX() - de.getCenterX(), a.getCenterY() - de.getCenterY(), escala});
        capa.getChildren().add(fantasma);
        fantasmas.put(i, fantasma);
        return fantasma;
    }

    private void quitarFantasma(int i) {
        var f = fantasmas.remove(i);
        if (f != null && capa != null) {
            capa.getChildren().remove(f);
        }
    }

    /** La cámara en el instante {@code ms}: se acerca a la pelea en curso, se queda y se aleja al final. */
    private void enfocar(double ms) {
        if (camara == null || cruces.isEmpty()) {
            return;
        }
        if (ms >= duracion) {
            reiniciarCamara();
            return;
        }
        int j = (int) Math.max(0, Math.min(cruces.size() - 1, Math.floor(ms / PELEA_MS)));
        double u = ms - j * PELEA_MS;
        double e;
        if (u < ACERCAR_MS) {
            e = suave(u / ACERCAR_MS);
        } else if (u > PELEA_MS - ACERCAR_MS) {
            e = suave((PELEA_MS - u) / ACERCAR_MS);
        } else {
            e = 1;
        }
        if (j != peleaALaVista) {
            peleaALaVista = j;
            asomar(cruces.get(j));
        }
        var caja = cruces.get(j);
        var b = caja.getLayoutBounds();
        Point2D p = camara.sceneToLocal(caja.localToScene(b.getMinX() + b.getWidth() / 2, b.getMinY() + b.getHeight() / 2));
        var marco = camara.getLayoutBounds();
        if (p == null) {
            return;
        }
        double s = 1 + (zoomPara(caja) - 1) * e;
        camara.setScaleX(s);
        camara.setScaleY(s);
        camara.setTranslateX(-(p.getX() - (marco.getMinX() + marco.getWidth() / 2)) * s * e);
        camara.setTranslateY(-(p.getY() - (marco.getMinY() + marco.getHeight() / 2)) * s * e);
    }

    /** Cuánto acercarse a la {@code caja}: hasta {@link #ZOOM}, sin que la caja se salga del cuadro; nunca menos de 1. */
    private double zoomPara(Node caja) {
        Bounds b = camara.sceneToLocal(caja.localToScene(caja.getLayoutBounds()));
        var marco = camara.getLayoutBounds();
        if (b == null || b.getWidth() <= 0 || b.getHeight() <= 0) {
            return ZOOM;
        }
        double cabe = Math.min(ENCUADRE * marco.getWidth() / b.getWidth(), ENCUADRE * marco.getHeight() / b.getHeight());
        return Math.max(1, Math.min(ZOOM, cabe));
    }

    /** Si la cámara es un desplazamiento, lo mueve para que la {@code caja} quede a la vista. */
    private void asomar(Node caja) {
        if (!(camara instanceof ScrollPane sp) || sp.getContent() == null) {
            return;
        }
        var contenido = sp.getContent();
        Bounds b = contenido.sceneToLocal(caja.localToScene(caja.getLayoutBounds()));
        Bounds vp = sp.getViewportBounds();
        Bounds todo = contenido.getLayoutBounds();
        if (b == null || vp == null) {
            return;
        }
        if (todo.getWidth() > vp.getWidth()) {
            double f = (b.getCenterX() - todo.getMinX() - vp.getWidth() / 2) / (todo.getWidth() - vp.getWidth());
            sp.setHvalue(sp.getHmin() + (sp.getHmax() - sp.getHmin()) * Math.max(0, Math.min(1, f)));
        }
        if (todo.getHeight() > vp.getHeight()) {
            double f = (b.getCenterY() - todo.getMinY() - vp.getHeight() / 2) / (todo.getHeight() - vp.getHeight());
            sp.setVvalue(sp.getVmin() + (sp.getVmax() - sp.getVmin()) * Math.max(0, Math.min(1, f)));
        }
    }

    private void reiniciarCamara() {
        if (camara != null) {
            camara.setScaleX(1);
            camara.setScaleY(1);
            camara.setTranslateX(0);
            camara.setTranslateY(0);
        }
    }

    /** Estado final: todo visible y en su lugar, la cámara en su escala; avisa una sola vez. */
    private void terminar() {
        if (guion != null) {
            guion.stop();
        }
        for (int i : new ArrayList<>(fantasmas.keySet())) {
            quitarFantasma(i);
        }
        for (int i = 0; i < nombres.size(); i++) {
            opacidad(i, 1);
            pintarFranja(i, true);
        }
        for (var lista : List.of(nombres, cruces, pasan)) {
            for (var n : lista) {
                if (n != null) {
                    n.setOpacity(1);
                    n.setTranslateX(0);
                    n.setTranslateY(0);
                }
            }
        }
        reiniciarCamara();
        corriendo = false;
        if (!terminada) {
            terminada = true;
            alTerminar.run();
        }
    }
}
