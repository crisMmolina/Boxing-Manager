package com.sigebox.central.ui.rounds;

import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * La ventana de la app alrededor de una pantalla, para medir si cabe (DSK-060): barra lateral, columna centrada de
 * hasta 1100 px y desplazamiento vertical, igual que {@code App.show}. Todo se usa en el hilo de JavaFX.
 */
final class EnVivoEscena {

    final Scene scene;
    final ScrollPane scroll;
    final VBox page;

    private EnVivoEscena(Scene scene, ScrollPane scroll, VBox page) {
        this.scene = scene;
        this.scroll = scroll;
        this.page = page;
    }

    static EnVivoEscena montar(Node screen, double width, double height) {
        screen.getStyleClass().add("screen");
        if (screen instanceof Region r) {
            r.setMaxWidth(1100);
        }
        var page = new VBox(screen);
        page.getStyleClass().add("content");
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        var root = new BorderPane(new StackPane(scroll));
        root.getStyleClass().add("app-root");
        root.setLeft(new SideNav(Nav.STEPS, Nav.LINKS, RoundsScreen.ID, id -> { }));
        var scene = new Scene(root, width, height);
        Theme.apply(scene);
        var escena = new EnVivoEscena(scene, scroll, page);
        escena.layout();
        return escena;
    }

    /** Varias pasadas: la primera da su tamaño a la vista y la pantalla puede reacomodarse con él. */
    void layout() {
        for (int i = 0; i < 3; i++) {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
    }

    /** Saca la pantalla de la escena: su refresco de 500 ms se detiene. */
    void desmontar() {
        scene.setRoot(new StackPane());
    }

    private static Bounds en(Node n) {
        return n.localToScene(n.getBoundsInLocal());
    }

    /** {@code true} si {@code n} es visible y cabe entero en el área donde se ve la pantalla, sin desplazar. */
    boolean seVeEntero(Node n) {
        for (Node p = n; p != null; p = p.getParent()) {
            if (!p.isVisible()) {
                return false;
            }
        }
        var b = en(n);
        var v = en(scroll);
        return b.getHeight() > 0 && b.getMinY() >= v.getMinY() && b.getMaxY() <= v.getMaxY()
                && b.getMinX() >= v.getMinX() && b.getMaxX() <= v.getMaxX();
    }

    /** {@code true} si {@code n} no se sale de la vista por la izquierda ni por la derecha. */
    boolean cabeALoAncho(Node n) {
        var b = en(n);
        var v = en(scroll);
        return b.getWidth() > 0 && b.getMinX() >= v.getMinX() && b.getMaxX() <= v.getMaxX();
    }

    /** Desplaza hasta que la mitad de {@code n} asome por el borde inferior de la vista. */
    void asomar(Node n) {
        var b = page.sceneToLocal(en(n));
        double vista = scroll.getViewportBounds().getHeight();
        double y = b.getMinY() + b.getHeight() / 2 - vista;
        scroll.setVvalue(Math.max(0, Math.min(1, y / (page.getHeight() - vista))));
        layout();
    }

    /** Alto que le falta a la vista para no desplazar; cero o menos si la pantalla cabe entera. */
    double desborde() {
        return page.getHeight() - scroll.getViewportBounds().getHeight();
    }
}
