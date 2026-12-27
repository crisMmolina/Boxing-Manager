package com.sigebox.core.torneo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;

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

        /** {@code true} si no hay nadie en el cruce (solo en una llave de {@link Llave#deAsientos}): {@code primero} es 0. */
        public boolean vacio() {
            return primero == 0;
        }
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

    /**
     * Llave de {@code tamano} a la que se le quitó o agregó gente después del sorteo (spec 011 §C): la forma no sale
     * del número de inscritos sino de qué asientos están ocupados, así nadie más cambia de cruce. El cruce p tiene los
     * asientos 2p−1 y 2p. Los lugares se numeran 1…M de arriba a abajo, solo los ocupados; si en un cruce queda uno,
     * va como {@code primero} y descansa; si no queda nadie, el cruce está {@link Cruce#vacio() vacío}.
     *
     * @param tamano una potencia de 2
     * @param ocupados los asientos con inscrito, de 1 a {@code tamano}
     * @throws IllegalArgumentException si {@code tamano} no es potencia de 2 o un asiento no está en la llave
     */
    public static Llave deAsientos(int tamano, Collection<Integer> ocupados) {
        if (tamano < 1 || Integer.bitCount(tamano) != 1) {
            throw new IllegalArgumentException("el tamaño debe ser potencia de 2: " + tamano);
        }
        SortedSet<Integer> asientos = new TreeSet<>(ocupados);
        if (!asientos.isEmpty() && (asientos.first() < 1 || asientos.last() > tamano)) {
            throw new IllegalArgumentException("asientos fuera de la llave de " + tamano + ": " + asientos);
        }
        List<Cruce> cruces = new ArrayList<>();
        int lugar = 0;
        for (int p = 1; tamano > 1 && p <= tamano / 2; p++) {
            int cuantos = (asientos.contains(2 * p - 1) ? 1 : 0) + (asientos.contains(2 * p) ? 1 : 0);
            cruces.add(new Cruce(cuantos == 0 ? 0 : lugar + 1, cuantos == 2 ? Integer.valueOf(lugar + 2) : null));
            lugar += cuantos;
        }
        return new Llave(asientos.size(), tamano, Collections.unmodifiableList(new ArrayList<>(cruces)));
    }

    /**
     * El asiento (1…tamaño) del {@code lugar}: 2p−1 si es el primero del cruce p, 2p si es el segundo.
     *
     * @throws IllegalArgumentException si el lugar no está en la llave
     */
    public int asiento(int lugar) {
        if (tamano == 1 && lugar == 1 && n == 1) {
            return 1;
        }
        for (int i = 0; lugar >= 1 && i < primeraRonda.size(); i++) {
            Cruce c = primeraRonda.get(i);
            if (c.primero() == lugar) {
                return 2 * i + 1;
            }
            if (c.segundo() != null && c.segundo() == lugar) {
                return 2 * i + 2;
            }
        }
        throw new IllegalArgumentException("El lugar " + lugar + " no está en la llave de " + n);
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

    /** El único inscrito cuando la llave es de 1: no hay combates. Vacío para cualquier otra. */
    public Optional<Integer> campeon() {
        return n == 1 && tamano == 1 ? Optional.of(1) : Optional.empty();
    }

    /** Dos llaves son iguales si tienen el mismo tamaño y los mismos cruces. */
    @Override
    public boolean equals(Object o) {
        return o instanceof Llave && ((Llave) o).n == n && ((Llave) o).tamano == tamano
                && ((Llave) o).primeraRonda.equals(primeraRonda);
    }

    @Override
    public int hashCode() {
        return Objects.hash(n, tamano, primeraRonda);
    }

    @Override
    public String toString() {
        return "Llave de " + tamano + " " + primeraRonda;
    }
}
