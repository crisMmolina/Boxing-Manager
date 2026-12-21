package com.sigebox.core.torneo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Llave de eliminación directa para N lugares, antes del sorteo (spec 011 §B, ADR 0007).
 *
 * <p>Tamaño = la potencia de 2 que sigue a N (o N si ya lo es); descansos = tamaño − N.
 * La regla general reparte los inscritos por mitades: la mitad de arriba recibe
 * ⌈n/2⌉ y la de abajo ⌊n/2⌋, y así recursivamente. Con eso los descansos de arriba y de abajo
 * difieren a lo más en uno, ningún combate queda vacío y los lugares se numeran en orden de la llave.
 * Coincide con las plantillas de {@code GRAFICA BOX 2.2} en 24 de sus 26 hojas; las hojas 14 y 22
 * no siguen la regla y están avisadas a cris (ver {@code LlaveTest}).
 */
public final class Llave {

    /**
     * Un cruce de la primera ronda, por lugar del sorteo. {@code segundo == null} indica un descanso:
     * el primero pasa solo.
     */
    public record Cruce(int primero, Integer segundo) {
    }

    private final int n;
    private final int tamano;
    private final List<Cruce> primeraRonda;

    private Llave(int n, int tamano, List<Cruce> primeraRonda) {
        this.n = n;
        this.tamano = tamano;
        this.primeraRonda = primeraRonda;
    }

    /**
     * Llave para {@code n} inscritos, numerados del 1 al n en el orden de la llave.
     *
     * @throws IllegalArgumentException si {@code n} es menor que 1
     */
    public static Llave para(int n) {
        if (n < 1) {
            throw new IllegalArgumentException("N debe ser al menos 1: " + n);
        }
        int tamano = 1;
        while (tamano < n) {
            tamano *= 2;
        }
        List<Cruce> cruces = new ArrayList<>();
        if (n > 1) {
            repartir(1, n, tamano, cruces);
        }
        return new Llave(n, tamano, Collections.unmodifiableList(new ArrayList<>(cruces)));
    }

    /** Reparte los inscritos {@code primero}…{@code primero + cuantos - 1} en {@code lugares} lugares. */
    private static void repartir(int primero, int cuantos, int lugares, List<Cruce> salida) {
        if (cuantos == 0) {
            return;
        }
        if (lugares == 2) {
            salida.add(cuantos == 2 ? new Cruce(primero, primero + 1) : new Cruce(primero, null));
            return;
        }
        int arriba = (cuantos + 1) / 2;
        repartir(primero, arriba, lugares / 2, salida);
        repartir(primero + arriba, cuantos - arriba, lugares / 2, salida);
    }

    public int n() {
        return n;
    }

    public int tamano() {
        return tamano;
    }

    /** Descansos (byes) = tamaño − N. */
    public int descansos() {
        return tamano - n;
    }

    /** Cruces de la primera ronda, de arriba a abajo. Vacía si N es 1. */
    public List<Cruce> primeraRonda() {
        return primeraRonda;
    }

    /** El único inscrito cuando N es 1: no hay combates. Vacío para cualquier otro N. */
    public Optional<Integer> campeon() {
        return n == 1 ? Optional.of(1) : Optional.empty();
    }
}
