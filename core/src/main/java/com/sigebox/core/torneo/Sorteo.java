package com.sigebox.core.torneo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.SplittableRandom;

/**
 * Sorteo de una llave (spec 011 §C, ADR 0007): acomoda a los inscritos al azar en los lugares 1…N de
 * {@link Llave#para(int)}, sin separar por club (como el {@code RAND()} de {@code GRAFICA BOX}).
 *
 * <p>Algoritmo, fijo para que una semilla guardada reproduzca siempre el mismo acomodo: se copia la lista de
 * inscritos en su orden y se baraja con Fisher–Yates de atrás hacia adelante ({@code i = N−1 … 1}: se intercambia
 * la posición {@code i} con {@code j = nextInt(i + 1)}), usando {@code new SplittableRandom(semilla)}. El algoritmo
 * de {@link SplittableRandom} (SplitMix64) y de su {@code nextInt(bound)} están especificados y no dependen de la
 * versión de Java; no se usa {@code Collections.shuffle} ni el orden de un {@code HashMap}.
 * {@code SorteoTest} fija el acomodo de una semilla: si esa prueba cambia, las semillas guardadas dejan de valer.
 */
public final class Sorteo {

    private Sorteo() {
    }

    /**
     * Acomoda a los {@code inscritos} al azar con la {@code semilla}. Misma lista (mismo orden) y misma semilla
     * dan el mismo acomodo. No modifica la lista.
     *
     * @throws IllegalArgumentException si no hay inscritos o hay uno repetido
     * @throws NullPointerException si la lista o algún inscrito es {@code null}
     */
    public static <T> Acomodo<T> sortear(List<T> inscritos, long semilla) {
        Objects.requireNonNull(inscritos, "inscritos");
        List<T> lugares = new ArrayList<>(inscritos.size());
        for (T inscrito : inscritos) {
            // Mismo contrato que List.copyOf: un inscrito null es NPE (API 26 no tiene List.copyOf).
            lugares.add(Objects.requireNonNull(inscrito));
        }
        if (lugares.isEmpty()) {
            throw new IllegalArgumentException("No hay inscritos que sortear");
        }
        if (new HashSet<>(lugares).size() != lugares.size()) {
            throw new IllegalArgumentException("Hay un inscrito repetido");
        }
        SplittableRandom azar = new SplittableRandom(semilla);
        for (int i = lugares.size() - 1; i > 0; i--) {
            int j = azar.nextInt(i + 1);
            T t = lugares.get(i);
            lugares.set(i, lugares.get(j));
            lugares.set(j, t);
        }
        return new Acomodo<>(semilla, lugares);
    }

    /**
     * Movimiento a mano: intercambia los inscritos de los lugares {@code a} y {@code b} (1…N) y deja el resto
     * igual. Conserva la semilla del sorteo original. El motivo y el bloqueo los lleva la central.
     *
     * @throws IllegalArgumentException si {@code a} o {@code b} no es un lugar de la llave
     */
    public static <T> Acomodo<T> intercambiar(Acomodo<T> acomodo, int a, int b) {
        T enA = acomodo.en(a);
        T enB = acomodo.en(b);
        List<T> lugares = new ArrayList<>(acomodo.lugares());
        lugares.set(a - 1, enB);
        lugares.set(b - 1, enA);
        return new Acomodo<>(acomodo.semilla(), lugares);
    }
}
