package com.sigebox.core.torneo;

import java.util.List;
import java.util.Objects;

/**
 * Resultado de un sorteo: qué inscrito ocupa cada lugar de la llave (spec 011 §C, ADR 0007).
 * Los lugares van del 1 al N, en el orden de {@link Llave#para(int)}; los descansos no son lugares.
 * Inmutable; dos acomodos son iguales si tienen la misma semilla y el mismo inscrito en cada lugar.
 *
 * @param <T> el inscrito (la central decide qué guarda: id, fila del concentrado…)
 * @param semilla la semilla del sorteo que dio el acomodo, para reproducirlo
 * @param lugares el inscrito de cada lugar: el índice 0 es el lugar 1
 */
public record Acomodo<T>(long semilla, List<T> lugares) {

    public Acomodo {
        lugares = List.copyOf(Objects.requireNonNull(lugares, "lugares"));
    }

    /** N: cuántos lugares (inscritos) tiene el acomodo. */
    public int n() {
        return lugares.size();
    }

    /** La llave del acomodo, {@code Llave.para(n())}. */
    public Llave llave() {
        return Llave.para(n());
    }

    /**
     * Inscrito del {@code lugar} (1…N).
     *
     * @throws IllegalArgumentException si el lugar no está en la llave
     */
    public T en(int lugar) {
        if (lugar < 1 || lugar > lugares.size()) {
            throw new IllegalArgumentException("El lugar " + lugar + " no está en la llave de " + lugares.size());
        }
        return lugares.get(lugar - 1);
    }
}
