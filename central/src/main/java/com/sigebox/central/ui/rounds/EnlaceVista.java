package com.sigebox.central.ui.rounds;

import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.server.JudgeHub.Presencia;
import com.sigebox.central.service.RoundService;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.shape.Circle;

/**
 * DSK-059 (E-04): el estado de un teléfono con forma y texto, y desde cuándo es cierto. La forma no depende del
 * color: punto lleno (Conectado), anillo a trazos (Reconectando…) y anillo (Sin conexión).
 */
public final class EnlaceVista {

    private EnlaceVista() {
    }

    public static String texto(Enlace e) {
        return switch (e) {
            case CONECTADO -> "Conectado";
            case RECONECTANDO -> "Reconectando…";
            case SIN_CONEXION -> "Sin conexión";
        };
    }

    /**
     * El punto del estado. Usa la clase {@code dot} del tema (anillo, y lleno con {@code connected}); el trazo
     * discontinuo de Reconectando… va en el nodo, porque el tema no define uno.
     */
    public static Circle indicador(Enlace e, String who) {
        var c = new Circle(5);
        c.getStyleClass().add("dot");
        if (e == Enlace.CONECTADO) {
            c.getStyleClass().add("connected");
        }
        if (e == Enlace.RECONECTANDO) {
            c.getStrokeDashArray().setAll(3.0, 3.5); // cuatro trazos con huecos que se ven a 10 px
            c.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.BUTT);
        }
        c.setAccessibleText(who + ", " + texto(e).replace("…", "").toLowerCase(java.util.Locale.ROOT));
        return c;
    }

    /** "visto hace 2 s", "visto hace 3 min"; vacío si nunca llegó un mensaje. */
    public static String visto(long vistoMs, long ahora) {
        return vistoMs < 0 ? "" : "visto hace " + hace(ahora - vistoMs);
    }

    /** El estado y la antigüedad juntos: "Conectado · visto hace 2 s". */
    public static String estado(Enlace e, long vistoMs, long ahora) {
        var visto = visto(vistoMs, ahora);
        return visto.isEmpty() ? texto(e) : texto(e) + " · " + visto;
    }

    /**
     * El aviso fijo de En vivo con el round abierto: cada juez sin conexión, o callado más de
     * {@link JudgeHub#RECONECTANDO_MS}, y desde hace cuánto; {@code null} si ninguno.
     */
    public static String aviso(List<RoundService.Judge> judges, List<Presencia> presencias, long ahora) {
        var partes = new ArrayList<String>();
        for (var j : judges) {
            var p = presencias.stream().filter(x -> x.seat() == j.seat()).findFirst().orElse(null);
            if (p == null || p.vistoMs() < 0) {
                // Sin mensajes desde que abrió la central: no hay hora que decir, pero sí que falta.
                if (p == null ? !j.connected() : p.enlace() == Enlace.SIN_CONEXION) {
                    partes.add("Juez " + j.seat() + " sin conexión");
                }
                continue;
            }
            long silencio = ahora - p.vistoMs();
            if (p.enlace() == Enlace.SIN_CONEXION) {
                partes.add("Juez " + j.seat() + " sin conexión desde hace " + hace(silencio));
            } else if (p.enlace() == Enlace.RECONECTANDO && silencio >= JudgeHub.RECONECTANDO_MS) {
                partes.add("Juez " + j.seat() + " sin señal desde hace " + hace(silencio));
            }
        }
        return partes.isEmpty() ? null : String.join(" · ", partes);
    }

    private static String hace(long ms) {
        long s = Math.max(0, ms) / 1000;
        return s < 60 ? s + " s" : s / 60 + " min";
    }
}
