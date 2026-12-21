package com.sigebox.central.ui.funcion;

import com.sigebox.central.service.FuncionService.Estado;
import com.sigebox.central.service.FuncionService.Fila;
import com.sigebox.central.service.FuncionService.Funcion;
import com.sigebox.central.service.PeleasDelEvento;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Textos y reglas de la cartelera, sin JavaFX (DESIGN v3 §8: frase corta, sin signos de exclamación). */
public final class FuncionView {

    private FuncionView() {
    }

    public static String estado(Estado estado) {
        return switch (estado) {
            case PROGRAMADA -> "Programada";
            case EN_CURSO -> "En curso";
            case CERRADA -> "Cerrada";
            case SALTADA -> "Saltada";
        };
    }

    /** "10 rounds · 3 jueces". */
    public static String detalle(int rounds, int jueces) {
        return rounds + (rounds == 1 ? " round" : " rounds") + " · " + jueces + (jueces == 1 ? " juez" : " jueces");
    }

    /** Solo una pelea programada se puede mover, saltar, quitar o cambiar. */
    public static boolean editable(Fila fila) {
        return fila.estado() == Estado.PROGRAMADA;
    }

    /** El nombre guardado del evento o, si no tiene, "Evento 2026-05-01". */
    public static String nombre(Funcion f) {
        return f.nombre() == null || f.nombre().isBlank() ? "Evento " + f.fecha() : f.nombre();
    }

    /** La siguiente pelea que inicia el evento: la primera programada. */
    public static Optional<Fila> siguiente(List<Fila> cartelera) {
        return cartelera.stream().filter(FuncionView::editable).findFirst();
    }

    /** Etiqueta del botón que inicia la siguiente pelea. */
    public static String siguienteTexto(Fila fila) {
        return "Siguiente pelea: " + fila.roja() + " vs " + fila.azul();
    }

    // ------------------------------------------------------------------ v7 (DSK-102): la tabla «Peleas del evento»

    /** Texto del estado de una pelea del evento (v7 §5.6); {@code Papel} es un resultado capturado en papel. */
    public static String estadoDelEvento(PeleasDelEvento.Estado estado) {
        return switch (estado) {
            case POR_PELEAR -> "Por pelear";
            case POR_DEFINIR -> "Por definir";
            case EN_VIVO -> "En vivo";
            case RESULTADO_EN_VIVO -> "Con resultado";
            case RESULTADO_PAPEL -> "Papel";
            case SALTADA -> "Saltada";
        };
    }

    /** Estado de una fila de la cartelera a mano, con las palabras de la tabla v7. */
    public static String estadoDeFila(Estado estado) {
        return switch (estado) {
            case PROGRAMADA -> "Por pelear";
            case EN_CURSO -> "En vivo";
            case CERRADA -> "Con resultado";
            case SALTADA -> "Saltada";
        };
    }

    /** «Siguiente pelea · 8 de 12»: el número de la siguiente pelea y el total (la pantalla lo pinta en mayúsculas). */
    public static String siguienteDeM(int numero, int total) {
        return "Siguiente pelea · " + numero + " de " + total;
    }

    /** «9 por pelear · 1 en vivo · 2 papel»: cuántas peleas hay en cada estado, sin los estados vacíos. */
    public static String conteo(List<PeleasDelEvento.PeleaDelEvento> peleas) {
        var partes = new ArrayList<String>();
        for (var estado : PeleasDelEvento.Estado.values()) {
            long n = peleas.stream().filter(p -> p.estado() == estado).count();
            if (n > 0) {
                partes.add(n + " " + estadoDelEvento(estado).toLowerCase(Locale.ROOT));
            }
        }
        return partes.isEmpty() ? "Sin peleas" : String.join(" · ", partes);
    }

    /** "3 peleas · 1 cerrada" para el encabezado de la cartelera. */
    public static String resumen(List<Fila> cartelera) {
        long cerradas = cartelera.stream().filter(f -> f.estado() == Estado.CERRADA).count();
        return cartelera.size() + (cartelera.size() == 1 ? " pelea" : " peleas") + " · " + cerradas
                + (cerradas == 1 ? " cerrada" : " cerradas");
    }
}
