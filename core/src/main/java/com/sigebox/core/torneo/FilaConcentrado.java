package com.sigebox.core.torneo;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Una fila del concentrado de inscritos. Sale cruda de la lectura del archivo ({@link #cruda}) y normalizada, con sus
 * observaciones, de {@link Concentrado#revisar}. Los nombres son de personas (muchas menores de edad): no van a logs.
 *
 * @param fila número de fila en el archivo; da el orden de los inscritos dentro de su división
 * @param club alcaldía o club; puede quedar vacío
 * @param peso división de peso: un número («54») o «+N» («+90») una vez normalizado
 * @param observaciones vacío si la fila está bien
 */
public record FilaConcentrado(
        int fila,
        String nombre,
        String club,
        String rama,
        String categoria,
        String peso,
        Set<Observacion> observaciones) {

    public FilaConcentrado {
        Objects.requireNonNull(observaciones, "observaciones");
        EnumSet<Observacion> copia = EnumSet.noneOf(Observacion.class);
        copia.addAll(observaciones);
        observaciones = Collections.unmodifiableSet(copia);
    }

    /** Una fila tal como viene del archivo, sin normalizar ni revisar. Acepta {@code null} en los textos. */
    public static FilaConcentrado cruda(int fila, String nombre, String club, String rama, String categoria, String peso) {
        return new FilaConcentrado(fila, nombre, club, rama, categoria, peso, Collections.emptySet());
    }

    /** {@code true} si la fila está incompleta: queda apartada y no entra en ninguna división. */
    public boolean apartada() {
        return observaciones.contains(Observacion.INCOMPLETA);
    }

    /**
     * La división a la que pertenece esta fila (ya revisada).
     *
     * @throws IllegalStateException si la fila está {@linkplain #apartada() apartada}
     */
    public ClaveDivision clave() {
        if (apartada()) {
            throw new IllegalStateException("la fila " + fila + " está incompleta y no tiene división");
        }
        return new ClaveDivision(rama, categoria, peso);
    }
}
