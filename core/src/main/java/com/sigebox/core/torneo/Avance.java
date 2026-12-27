package com.sigebox.core.torneo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Avance de una llave (spec 011 §D, ADR 0007): quién está en cada combate de cada ronda, a partir del acomodo y de los
 * resultados vigentes. Se recalcula desde cero cada vez: sin estado escondido, misma entrada da la misma salida.
 *
 * <p><b>Cómo se identifica un combate:</b> {@link IdCombate}{@code (ronda, posicion)}.
 * <ul>
 *   <li>{@code ronda} se cuenta desde la primera: 1 = primera ronda (los cruces de {@link Llave#primeraRonda()}),
 *       {@link #rondas()} = la final. Es la misma {@code ronda} de la tabla {@code combate(division, ronda, posicion)}
 *       de la central y la sesión k de la spec. El nombre (Final, Semifinal…) lo da {@link #ronda(int)}.
 *   <li>{@code posicion} va de 1 a {@code tamaño / 2^ronda}, de arriba a abajo. En la ronda 1 es el índice (desde 1)
 *       del cruce en {@link Llave#primeraRonda()}.
 *   <li>El ganador de {@code (r, p)} pasa a {@code (r + 1, (p + 1) / 2)}: a la esquina Roja si {@code p} es impar y a
 *       la Azul si es par. En la ronda 1, el primero del cruce es Roja y el segundo Azul.
 *   <li>Un descanso es la posición de la ronda 1 cuyo cruce no tiene segundo: no se pelea y el primero avanza solo.
 * </ul>
 *
 * <p><b>Reglas:</b>
 * <ul>
 *   <li>Un combate con sus dos esquinas y sin resultado está {@link Estado#LISTO} para pelearse.
 *   <li>Con resultado, el ganador avanza; con DWO nadie avanza y ese lugar de la ronda siguiente queda vacío.
 *   <li>Un combate con una esquina ocupada y la otra vacía lo gana solo, por WO, el que espera ({@link Estado#WO},
 *       con un resultado WO de origen {@code SISTEMA}). Con las dos vacías queda {@link Estado#VACIO}, sin ganador, y
 *       la regla sigue hacia arriba.
 *   <li>Un resultado solo vale para un combate {@code LISTO}: para uno pendiente, un descanso, un WO, uno vacío o
 *       fuera de la llave es un error.
 * </ul>
 *
 * @param <T> el inscrito, como en {@link Acomodo}
 */
public final class Avance<T> {

    /**
     * Identifica un combate en su llave: {@code ronda} desde 1 (la primera) y {@code posicion} desde 1 (arriba).
     *
     * @throws IllegalArgumentException si la ronda o la posición son menores que 1
     */
    public record IdCombate(int ronda, int posicion) {

        public IdCombate {
            if (ronda < 1 || posicion < 1) {
                throw new IllegalArgumentException("combate fuera de la llave: ronda " + ronda + ", posición " + posicion);
            }
        }
    }

    /** En qué va un combate. */
    public enum Estado {
        /** Ronda 1 sin segundo: el primero (Roja) avanza solo. */
        DESCANSO,
        /** Falta saber al menos una esquina: espera el resultado de un combate anterior. */
        PENDIENTE,
        /** Tiene sus dos esquinas y no tiene resultado: se puede pelear. */
        LISTO,
        /** Tiene resultado (con ganador o DWO). */
        DECIDIDO,
        /** Una esquina vacía (por DWO o porque se quitó a su gente): el que espera gana por WO sin pelear. */
        WO,
        /** Las dos esquinas vacías: sin ganador. */
        VACIO
    }

    /**
     * Un combate de la llave.
     *
     * @param roja inscrito en la esquina Roja; {@code null} si aún no se sabe o está vacía
     * @param azul inscrito en la esquina Azul; {@code null} si aún no se sabe, está vacía o es un descanso
     * @param resultado el resultado vigente; en {@link Estado#WO} el WO que da el avance; {@code null} en los demás
     */
    public record Combate<T>(IdCombate id, T roja, T azul, Estado estado, ResultadoCombate resultado) {

        /** Quién avanza: el ganador, el que descansa o el que gana por WO. */
        public Optional<T> ganador() {
            if (estado == Estado.DESCANSO) {
                return Optional.of(roja);
            }
            if (resultado == null) {
                return Optional.empty();
            }
            return switch (resultado.ganador()) {
                case ROJA -> Optional.ofNullable(roja);
                case AZUL -> Optional.ofNullable(azul);
                case NINGUNO -> Optional.empty();
            };
        }

        /** Quién perdió peleando (o por un WO capturado): vacío en descansos, WO del avance y DWO. */
        public Optional<T> perdedor() {
            if (estado != Estado.DECIDIDO) {
                return Optional.empty();
            }
            return switch (resultado.ganador()) {
                case ROJA -> Optional.of(azul);
                case AZUL -> Optional.of(roja);
                case NINGUNO -> Optional.empty();
            };
        }
    }

    /** Qué hay en una esquina mientras se calcula. */
    private enum Lugar {
        OCUPADO, PENDIENTE, VACIO
    }

    private final int tamano;
    private final List<List<Combate<T>>> rondas;
    private final T campeon;

    private Avance(int tamano, List<List<Combate<T>>> rondas, T campeon) {
        this.tamano = tamano;
        this.rondas = rondas;
        this.campeon = campeon;
    }

    /**
     * Calcula el avance.
     *
     * @param llave la llave del acomodo: {@code Llave.para(acomodo.n())}, o {@link Llave#deAsientos} si se le quitó o
     *     agregó gente después del sorteo
     * @param resultados el resultado vigente de cada combate peleado o capturado
     * @throws IllegalArgumentException si la llave no es la del acomodo, o un resultado es de un combate que no está
     *     en la llave o no tiene sus dos esquinas
     */
    public static <T> Avance<T> calcular(Llave llave, Acomodo<T> acomodo, Map<IdCombate, ResultadoCombate> resultados) {
        Objects.requireNonNull(resultados, "resultados");
        if (llave.n() != acomodo.n()) {
            throw new IllegalArgumentException("la llave es de " + llave.n() + " y el acomodo de " + acomodo.n());
        }
        if (llave.tamano() == 1) {
            if (!resultados.isEmpty()) {
                throw new IllegalArgumentException("una llave de 1 no tiene combates");
            }
            return new Avance<>(1, Collections.emptyList(), llave.n() == 0 ? null : acomodo.en(1));
        }
        int numRondas = Integer.numberOfTrailingZeros(llave.tamano());
        int usados = 0;
        List<List<Combate<T>>> todas = new ArrayList<>();
        // Lo que sale de cada combate de la ronda anterior: quién avanza y si se sabe.
        List<T> salen = new ArrayList<>();
        List<Lugar> estadoSalen = new ArrayList<>();
        for (int r = 1; r <= numRondas; r++) {
            List<Combate<T>> ronda = new ArrayList<>();
            List<T> siguen = new ArrayList<>();
            List<Lugar> estadoSiguen = new ArrayList<>();
            int combates = llave.tamano() >> r;
            for (int p = 1; p <= combates; p++) {
                IdCombate id = new IdCombate(r, p);
                T roja;
                T azul;
                Lugar enRoja;
                Lugar enAzul;
                if (r == 1) {
                    Llave.Cruce cruce = llave.primeraRonda().get(p - 1);
                    roja = cruce.vacio() ? null : acomodo.en(cruce.primero());
                    enRoja = cruce.vacio() ? Lugar.VACIO : Lugar.OCUPADO;
                    azul = cruce.segundo() == null ? null : acomodo.en(cruce.segundo());
                    enAzul = cruce.segundo() == null ? Lugar.VACIO : Lugar.OCUPADO;
                } else {
                    roja = salen.get(2 * p - 2);
                    enRoja = estadoSalen.get(2 * p - 2);
                    azul = salen.get(2 * p - 1);
                    enAzul = estadoSalen.get(2 * p - 1);
                }
                ResultadoCombate resultado = resultados.get(id);
                boolean listo = enRoja == Lugar.OCUPADO && enAzul == Lugar.OCUPADO;
                if (resultado != null) {
                    if (!listo) {
                        throw new IllegalArgumentException("el combate " + id + " no tiene sus dos esquinas");
                    }
                    usados++;
                }
                Combate<T> c;
                if (listo) {
                    c = new Combate<>(id, roja, azul, resultado == null ? Estado.LISTO : Estado.DECIDIDO, resultado);
                } else if (enRoja == Lugar.PENDIENTE || enAzul == Lugar.PENDIENTE) {
                    c = new Combate<>(id, roja, azul, Estado.PENDIENTE, null);
                } else if (enRoja == Lugar.VACIO && enAzul == Lugar.VACIO) {
                    c = new Combate<>(id, null, null, Estado.VACIO, null);
                } else if (r == 1) {
                    c = new Combate<>(id, roja, null, Estado.DESCANSO, null);
                } else {
                    ResultadoCombate.Ganador g = enRoja == Lugar.OCUPADO
                            ? ResultadoCombate.Ganador.ROJA : ResultadoCombate.Ganador.AZUL;
                    c = new Combate<>(id, roja, azul, Estado.WO,
                            new ResultadoCombate(g, Metodo.WO, null, null, ResultadoCombate.Origen.SISTEMA));
                }
                ronda.add(c);
                Optional<T> ganador = c.ganador();
                siguen.add(ganador.orElse(null));
                estadoSiguen.add(ganador.isPresent() ? Lugar.OCUPADO
                        : c.estado() == Estado.LISTO || c.estado() == Estado.PENDIENTE ? Lugar.PENDIENTE
                        : Lugar.VACIO);
            }
            todas.add(Collections.unmodifiableList(new ArrayList<>(ronda)));
            salen = siguen;
            estadoSalen = estadoSiguen;
        }
        if (usados != resultados.size()) {
            throw new IllegalArgumentException("hay resultados de combates que no están en la llave");
        }
        return new Avance<>(llave.tamano(), Collections.unmodifiableList(new ArrayList<>(todas)), salen.get(0));
    }

    /** Cuántas rondas tiene la llave; 0 con un solo inscrito. */
    public int rondas() {
        return rondas.size();
    }

    /**
     * La ronda {@code ronda} (1 = primera), para su nombre.
     *
     * @throws IllegalArgumentException si la llave no tiene esa ronda
     */
    public Ronda ronda(int ronda) {
        validarRonda(ronda);
        return new Ronda(tamano >> (ronda - 1));
    }

    /** Todos los combates, por ronda y posición. */
    public List<Combate<T>> combates() {
        List<Combate<T>> todos = new ArrayList<>();
        rondas.forEach(todos::addAll);
        return Collections.unmodifiableList(new ArrayList<>(todos));
    }

    /**
     * El combate {@code (ronda, posicion)}.
     *
     * @throws IllegalArgumentException si no está en la llave
     */
    public Combate<T> combate(int ronda, int posicion) {
        validarRonda(ronda);
        List<Combate<T>> enRonda = rondas.get(ronda - 1);
        if (posicion < 1 || posicion > enRonda.size()) {
            throw new IllegalArgumentException("la ronda " + ronda + " no tiene la posición " + posicion);
        }
        return enRonda.get(posicion - 1);
    }

    private void validarRonda(int ronda) {
        if (ronda < 1 || ronda > rondas.size()) {
            throw new IllegalArgumentException("la llave no tiene la ronda " + ronda);
        }
    }

    /** Los combates listos para pelearse (dos esquinas, sin resultado), por ronda y posición. */
    public List<Combate<T>> listos() {
        return Collections.unmodifiableList(
                combates().stream().filter(c -> c.estado() == Estado.LISTO).collect(Collectors.toList()));
    }

    /** El ganador de la final (o el único inscrito); vacío si la final no tiene ganador todavía o no lo tendrá. */
    public Optional<T> campeon() {
        return Optional.ofNullable(campeon);
    }

    /**
     * Los perdedores de las semifinales que se pelearon, de arriba a abajo (para un tercer lugar futuro). Vacía si la
     * llave no tiene semifinal (N ≤ 2).
     */
    public List<T> perdedoresSemifinal() {
        if (rondas.size() < 2) {
            return Collections.emptyList();
        }
        List<T> perdedores = new ArrayList<>();
        for (Combate<T> c : rondas.get(rondas.size() - 2)) {
            c.perdedor().ifPresent(perdedores::add);
        }
        return Collections.unmodifiableList(new ArrayList<>(perdedores));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Avance<?> otro && tamano == otro.tamano && rondas.equals(otro.rondas)
                && Objects.equals(campeon, otro.campeon);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tamano, rondas, campeon);
    }

    @Override
    public String toString() {
        return "Avance" + rondas;
    }
}
