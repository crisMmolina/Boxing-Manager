package com.sigebox.core.torneo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Sesiones del evento (spec 011 §E, ADR 0007): la sesión k reúne los combates de la ronda k de todas las divisiones,
 * ordenados por rama, categoría y peso, con el número de pelea corrido en todo el evento.
 *
 * <p><b>Qué entra en una sesión:</b> solo los combates con sus dos esquinas conocidas, sin importar si ya se pelearon:
 * {@link Avance.Estado#LISTO} y {@link Avance.Estado#DECIDIDO} (con resultado de pelea, WP, KO, DWO…). Un combate cuyo
 * rival viene de un descanso entra en cuanto sus dos esquinas se conocen. Quedan fuera los descansos, los combates
 * pendientes, los vacíos y los WO del sistema (una esquina vacía por DWO): no son peleas.
 *
 * <p><b>Cambios a mano:</b> un {@link Fijado} pone un combate en otra sesión y/o en un orden fijo dentro de ella. El
 * orden fijado ocupa su lugar y los demás llenan los huecos en el orden propuesto. Los números de pelea se recalculan
 * siempre, así que un combate que se mueve hace que los demás se recorran. Un cambio sobre un combate que todavía no es
 * pelea no se aplica hasta que lo sea.
 *
 * <p><b>Números estables:</b> el número de pelea depende de todos los combates listos. Si un combate de una división
 * anterior en el orden pasa a estar listo, los números de la sesión se recorren. El consumidor debe guardar el número
 * en cuanto el combate se pelea.
 */
public final class Sesiones {

    /** Un combate del evento: la división y el combate dentro de su llave. */
    public record Ref(ClaveDivision division, Avance.IdCombate combate) {

        public Ref {
            Objects.requireNonNull(division, "division");
            Objects.requireNonNull(combate, "combate");
        }
    }

    /**
     * Un cambio a mano: la sesión y/o el orden dentro de la sesión. {@code null} = no fijado. Debe fijar al menos una
     * de las dos cosas.
     *
     * @throws IllegalArgumentException si no fija nada o si la sesión o el orden son menores que 1
     */
    public record Fijado(Integer sesion, Integer orden) {

        public Fijado {
            if (sesion == null && orden == null) {
                throw new IllegalArgumentException("un cambio a mano fija la sesión, el orden o ambos");
            }
            if (sesion != null && sesion < 1) {
                throw new IllegalArgumentException("sesión fuera de rango: " + sesion);
            }
            if (orden != null && orden < 1) {
                throw new IllegalArgumentException("orden fuera de rango: " + orden);
            }
        }
    }

    /**
     * Una pelea de una sesión.
     *
     * @param sesion la sesión (1 = la primera ronda)
     * @param orden el lugar dentro de la sesión, desde 1
     * @param numero el número de pelea en todo el evento, desde 1
     * @param ref el combate
     * @param combate el combate, con sus esquinas y su estado vigente
     */
    public record Pelea<T>(int sesion, int orden, int numero, Ref ref, Avance.Combate<T> combate) {
    }

    /** Un combate que entra a una sesión, con su cambio a mano si lo tiene. */
    private record Candidato<T>(Ref ref, Avance.Combate<T> combate, Fijado fijado) {
    }

    private Sesiones() {
    }

    /**
     * Propone las sesiones sin cambios a mano.
     *
     * @see #proponer(SortedMap, Map)
     */
    public static <T> List<List<Pelea<T>>> proponer(SortedMap<ClaveDivision, Avance<T>> divisiones) {
        return proponer(divisiones, Collections.<Ref, Fijado>emptyMap());
    }

    /**
     * Propone las sesiones del evento. La sesión {@code k} está en el índice {@code k - 1} de la lista devuelta: las
     * sesiones van de 1 a la mayor que tenga peleas, y una sesión sin peleas aparece como lista vacía. Sin peleas, la
     * lista está vacía.
     *
     * @param divisiones cada división (ordenada por {@link ClaveDivision}) y su llave con los resultados vigentes
     * @param fijados los cambios a mano, por combate; los de combates que no son pelea todavía no se aplican
     * @throws IllegalArgumentException si un cambio pide un combate que no está en la llave de su división, si un orden
     *     fijado no cabe en su sesión o si dos peleas quedan con el mismo orden
     */
    public static <T> List<List<Pelea<T>>> proponer(SortedMap<ClaveDivision, Avance<T>> divisiones,
            Map<Ref, Fijado> fijados) {
        Objects.requireNonNull(divisiones, "divisiones");
        Objects.requireNonNull(fijados, "fijados");

        // Orden natural: por división (ClaveDivision), y dentro de cada llave por ronda y posición.
        List<Candidato<T>> candidatos = new ArrayList<>();
        Set<Ref> enLaLlave = new HashSet<>();
        for (Map.Entry<ClaveDivision, Avance<T>> division : divisiones.entrySet()) {
            for (Avance.Combate<T> combate : division.getValue().combates()) {
                Ref ref = new Ref(division.getKey(), combate.id());
                enLaLlave.add(ref);
                if (combate.estado() == Avance.Estado.LISTO || combate.estado() == Avance.Estado.DECIDIDO) {
                    candidatos.add(new Candidato<>(ref, combate, fijados.get(ref)));
                }
            }
        }
        for (Ref ref : fijados.keySet()) {
            if (!enLaLlave.contains(ref)) {
                throw new IllegalArgumentException("el combate " + ref + " no está en la llave de su división");
            }
        }

        // La sesión de cada combate: la que fijó la persona, o su ronda.
        TreeMap<Integer, List<Candidato<T>>> porSesion = new TreeMap<>();
        for (Candidato<T> c : candidatos) {
            int sesion = c.fijado() != null && c.fijado().sesion() != null
                    ? c.fijado().sesion() : c.ref().combate().ronda();
            List<Candidato<T>> grupo = porSesion.get(sesion);
            if (grupo == null) {
                grupo = new ArrayList<>();
                porSesion.put(sesion, grupo);
            }
            grupo.add(c);
        }

        List<List<Pelea<T>>> sesiones = new ArrayList<>();
        if (porSesion.isEmpty()) {
            return Collections.unmodifiableList(sesiones);
        }
        int numero = 1;
        for (int sesion = 1; sesion <= porSesion.lastKey(); sesion++) {
            List<Candidato<T>> grupo = porSesion.get(sesion);
            if (grupo == null) {
                sesiones.add(Collections.<Pelea<T>>emptyList());
                continue;
            }
            List<Candidato<T>> ordenados = ordenar(sesion, grupo);
            List<Pelea<T>> peleas = new ArrayList<>();
            for (int i = 0; i < ordenados.size(); i++) {
                Candidato<T> c = ordenados.get(i);
                peleas.add(new Pelea<>(sesion, i + 1, numero, c.ref(), c.combate()));
                numero++;
            }
            sesiones.add(Collections.unmodifiableList(peleas));
        }
        return Collections.unmodifiableList(sesiones);
    }

    /**
     * Coloca los combates de una sesión: el orden fijado ocupa su lugar y los demás llenan los huecos en el orden
     * natural.
     */
    private static <T> List<Candidato<T>> ordenar(int sesion, List<Candidato<T>> grupo) {
        int tamano = grupo.size();
        List<Candidato<T>> lugares = new ArrayList<>();
        for (int i = 0; i < tamano; i++) {
            lugares.add(null);
        }
        List<Candidato<T>> libres = new ArrayList<>();
        for (Candidato<T> c : grupo) {
            Integer orden = c.fijado() == null ? null : c.fijado().orden();
            if (orden == null) {
                libres.add(c);
                continue;
            }
            if (orden > tamano) {
                throw new IllegalArgumentException("el orden " + orden + " no cabe en la sesión " + sesion
                        + ", que tiene " + tamano + " peleas");
            }
            if (lugares.get(orden - 1) != null) {
                throw new IllegalArgumentException("dos peleas de la sesión " + sesion + " tienen el orden " + orden);
            }
            lugares.set(orden - 1, c);
        }
        Iterator<Candidato<T>> siguientes = libres.iterator();
        for (int i = 0; i < tamano; i++) {
            if (lugares.get(i) == null) {
                lugares.set(i, siguientes.next());
            }
        }
        return lugares;
    }
}
