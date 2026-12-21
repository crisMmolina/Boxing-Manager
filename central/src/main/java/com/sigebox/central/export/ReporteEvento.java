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
 * <p>Un evento de torneo (spec 012 §F, DSK-096) no usa la cartelera: trae {@link #torneo} (cada pelea del evento,
 * con su número, división, esquinas con club, ganador, método y decisión, tal como las guardó la central) y
 * {@link #campeones} (el de cada división). Un evento anterior deja {@code torneo} en {@code null} y sale como
 * siempre.
 *
 * @param nombre el que le dieron al evento; {@code null} si no tiene (se muestra «Evento <fecha>»)
 * @param torneo las peleas del torneo en el orden del evento; {@code null} si el evento es anterior (cartelera)
 * @param campeones el campeón de cada división, en el orden de las divisiones; vacío fuera de un torneo
 */
public record ReporteEvento(String nombre, String fecha, List<Entrada> peleas, List<ReporteSesion.Fila> torneo,
        List<Campeon> campeones) {

    /**
     * El campeón de una división; {@code nombre} nulo si la llave no tiene (una final sin ganador).
     *
     * @param division la división, escrita como en la pantalla
     */
    public record Campeon(String division, String nombre, String club) {

        public Campeon {
            division = division == null ? "" : division;
            club = club == null ? "" : club;
        }

        /** El nombre, o «Sin campeón» si la llave no lo tiene. */
        public String texto() {
            return nombre == null ? SIN_CAMPEON : nombre;
        }
    }

    /** Lo que dice la fila de una división sin campeón. */
    public static final String SIN_CAMPEON = "Sin campeón";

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
        torneo = torneo == null ? null : List.copyOf(torneo);
        campeones = campeones == null ? List.of() : List.copyOf(campeones);
    }

    /** El reporte de un evento anterior: su cartelera, sin torneo. */
    public ReporteEvento(String nombre, String fecha, List<Entrada> peleas) {
        this(nombre, fecha, peleas, null, List.of());
    }

    /** El reporte de un evento de torneo: sus peleas en el orden del evento y el campeón de cada división. */
    public static ReporteEvento deTorneo(String nombre, String fecha, List<ReporteSesion.Fila> peleas,
            List<Campeon> campeones) {
        return new ReporteEvento(nombre, fecha, List.of(), Objects.requireNonNull(peleas, "peleas"), campeones);
    }

    /** {@code true} si trae las peleas de un torneo (no la cartelera de un evento anterior). */
    public boolean esTorneo() {
        return torneo != null;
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

    /** Cuántas peleas faltan por cerrar (en un torneo, las que todavía no tienen resultado). */
    public long faltan() {
        if (esTorneo()) {
            return torneo.stream().filter(f -> f.resultado() == null).count();
        }
        return cuantas(Estado.SIN_CERRAR);
    }
}
