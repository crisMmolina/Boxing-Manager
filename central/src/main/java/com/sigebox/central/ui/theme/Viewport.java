package com.sigebox.central.ui.theme;

import javafx.beans.value.ChangeListener;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;

/**
 * La vista del {@link ScrollPane} que contiene una pantalla (la ventana pone cada pantalla en uno). Con ella una
 * pantalla sabe cuánto alto se ve sin desplazar y deja a la vista el control que recibe el foco (DSK-060).
 */
public final class Viewport {

    /** Clave, en las propiedades de la pantalla, del ScrollPane que se está observando. */
    private static final String SCROLL = "sigebox.viewport";

    /** Aire entre el control con foco y el borde de la vista al revelarlo. */
    private static final double MARGIN = 8;

    private Viewport() {
    }

    /**
     * Llama a {@code alCambiar} cuando {@code screen} entra o sale de una escena y cada vez que cambia el tamaño de
     * la vista que la contiene. Además, el control de la pantalla que recibe el foco se desplaza a la vista: nunca
     * queda fuera de ella ni tapado. Fuera de un ScrollPane solo avisa del cambio de escena.
     */
    public static void observar(Region screen, Runnable alCambiar) {
        ChangeListener<Bounds> alCambiarLaVista = (o, antes, ahora) -> alCambiar.run();
        ChangeListener<Node> alFoco = (o, antes, ahora) -> {
            // Con el ratón no se desplaza: el control ya está bajo el cursor y moverlo haría fallar el clic.
            if (ahora != null && !ahora.isPressed() && dentro(ahora, screen)) {
                revelar(ahora);
            }
        };
        ChangeListener<Scene> alCambiarDeEscena = (o, antes, ahora) -> {
            if (screen.getProperties().remove(SCROLL) instanceof ScrollPane viejo) {
                viejo.viewportBoundsProperty().removeListener(alCambiarLaVista);
            }
            if (antes != null) {
                antes.focusOwnerProperty().removeListener(alFoco);
            }
            var scroll = ahora == null ? null : contenedor(screen);
            if (scroll != null) {
                screen.getProperties().put(SCROLL, scroll);
                scroll.viewportBoundsProperty().addListener(alCambiarLaVista);
                ahora.focusOwnerProperty().addListener(alFoco);
            }
            alCambiar.run();
        };
        screen.sceneProperty().addListener(alCambiarDeEscena);
        if (screen.getScene() != null) {
            alCambiarDeEscena.changed(screen.sceneProperty(), null, screen.getScene());
        }
    }

    /**
     * El alto que {@code screen} puede ocupar sin que aparezca la barra de desplazamiento: el de la vista menos el
     * margen que el contenido del ScrollPane deja arriba y abajo. {@code -1} si no está en un ScrollPane con tamaño.
     */
    public static double alto(Region screen) {
        var scroll = screen.getScene() == null ? null : contenedor(screen);
        if (scroll == null) {
            return -1;
        }
        double vista = scroll.getViewportBounds().getHeight();
        double marco = scroll.getContent() instanceof Region r && r != screen
                ? r.snappedTopInset() + r.snappedBottomInset() : 0;
        return vista - marco > 0 ? Math.floor(vista - marco) : -1;
    }

    /** El ancho que {@code screen} ocupa en su vista: el de la vista menos el margen del contenido, hasta su máximo. */
    public static double ancho(Region screen) {
        var scroll = screen.getScene() == null ? null : contenedor(screen);
        if (scroll == null) {
            return -1;
        }
        double ancho = scroll.getViewportBounds().getWidth();
        if (scroll.getContent() instanceof Region r && r != screen) {
            ancho -= r.snappedLeftInset() + r.snappedRightInset();
        }
        return screen.getMaxWidth() > 0 ? Math.min(ancho, screen.getMaxWidth()) : ancho;
    }

    /** Desplaza lo justo para que {@code node} quede entero dentro de la vista que lo contiene, con un poco de aire. */
    public static void revelar(Node node) {
        var scroll = contenedor(node);
        if (scroll == null || scroll.getContent() == null) {
            return;
        }
        var content = scroll.getContent();
        double alto = content.getLayoutBounds().getHeight();
        double vista = scroll.getViewportBounds().getHeight();
        if (alto <= vista) {
            return;
        }
        var b = content.sceneToLocal(node.localToScene(node.getBoundsInLocal()));
        double rango = scroll.getVmax() - scroll.getVmin();
        double y = (scroll.getVvalue() - scroll.getVmin()) / rango * (alto - vista);
        if (b.getMinY() - MARGIN < y) {
            y = b.getMinY() - MARGIN;
        } else if (b.getMaxY() + MARGIN > y + vista) {
            y = b.getMaxY() + MARGIN - vista;
        } else {
            return;
        }
        double v = Math.max(0, Math.min(1, y / (alto - vista)));
        scroll.setVvalue(scroll.getVmin() + v * rango);
    }

    /** El ScrollPane más cercano que contiene a {@code node}, o {@code null}. */
    static ScrollPane contenedor(Node node) {
        for (Parent p = node.getParent(); p != null; p = p.getParent()) {
            if (p instanceof ScrollPane s) {
                return s;
            }
        }
        return null;
    }

    private static boolean dentro(Node node, Node screen) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == screen) {
                return true;
            }
        }
        return false;
    }
}
