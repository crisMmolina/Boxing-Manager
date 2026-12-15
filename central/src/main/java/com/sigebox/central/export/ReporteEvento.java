package com.sigebox.central.export;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Lo que entra al reporte del evento (DSK-069): el evento y su cartelera, cada pelea con su estado y, si
 * está cerrada, su {@link ResultSheet} ya calculada por {@code core}. Quien lo arma (la pantalla, desde
 * los servicios) no calcula nada; el reporte tampoco: solo acomoda lo que trae cada hoja. Las peleas
 * quedan en el orden de la cartelera.
 *
 * @param nombre el que le dieron al evento; {@code null} si no tiene (se muestra «Evento <fecha>»)
 */
public record ReporteEvento(String nombre, String fecha, List<Entrada> peleas) {

    /** Cómo quedó cada pelea de la cartelera para el reporte. */
    public enum Estado { CERRADA, SALTADA, SIN_CERRAR }

    /**
     * Una pelea de la cartelera. {@code hoja} viene solo si está {@link Estado#CERRADA}.
     *
     * @param orden su lugar en la cartelera (1, 2, …)
     */
    public record Entrada(int orden, String roja, String azul, Estado estado, ResultSheet hoja) {

        public Entrada {
            Objects.requireNonNull(estado, "estado");
            if ((estado == Estado.CERRADA) != (hoja != null)) {
                throw new IllegalArgumentException("solo una pelea cerrada trae su hoja de resultado");
            }
        }

        /** Pelea cerrada: las esquinas salen de su hoja. */
        public static Entrada cerrada(int orden, ResultSheet hoja) {
            return new Entrada(orden, hoja.pelea().esquinaRoja(), hoja.pelea().esquinaAzul(), Estado.CERRADA, hoja);
        }

        public static Entrada saltada(int orden, String roja, String azul) {
            return new Entrada(orden, roja, azul, Estado.SALTADA, null);
        }

        /** Programada o en curso: todavía no tiene resultado. */
        public static Entrada sinCerrar(int orden, String roja, String azul) {
            return new Entrada(orden, roja, azul, Estado.SIN_CERRAR, null);
        }
    }

    public ReporteEvento {
        peleas = peleas.stream().sorted(Comparator.comparingInt(Entrada::orden)).toList();
    }

    /** El nombre del evento o, si no tiene, «Evento <fecha>». */
    public String titulo() {
        return nombre == null || nombre.isBlank() ? "Evento " + fecha : nombre;
    }

    /** Las peleas cerradas, en orden: las que llevan detalle. */
    public List<ResultSheet> cerradas() {
        return peleas.stream().filter(e -> e.estado() == Estado.CERRADA).map(Entrada::hoja).toList();
    }

    public long cuantas(Estado estado) {
        return peleas.stream().filter(e -> e.estado() == estado).count();
    }

    /** Cuántas peleas faltan por cerrar. */
    public long faltan() {
        return cuantas(Estado.SIN_CERRAR);
    }
}
