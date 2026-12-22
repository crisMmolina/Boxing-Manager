package com.sigebox.core.torneo;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.Function;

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
     * Sorteo que separa a los de la misma alcaldía o club (ADR 0010, DSK-117): se cruzan lo más tarde posible y
     * solo se enfrentan pronto cuando no hay otra opción. Misma lista, mismos clubes y misma semilla dan el mismo
     * acomodo. El club se compara sin mayúsculas, acentos ni espacios de más; {@code null} o en blanco es «sin club»
     * y no se separa. Si ningún club se repite, el acomodo es exactamente el de {@link #sortear(List, long)}.
     *
     * <p>Algoritmo, fijo: (1) el acomodo de {@link #sortear(List, long)} con la misma semilla da el orden al azar;
     * (2) se reparte por mitades como {@link Llave}: en cada mitad se ponen primero los clubes más grandes, cada
     * inscrito en la mitad donde su club tiene menos, y los demás llenan los huecos en el orden del azar;
     * (3) se mejora con intercambios de dos lugares mientras bajen, en este orden de importancia, los cruces del
     * mismo club en la ronda 1, luego en la 2, … y al final las parejas del mismo club con pase directo.
     *
     * @throws IllegalArgumentException si no hay inscritos o hay uno repetido
     * @throws NullPointerException si la lista, la función de club o algún inscrito es {@code null}
     */
    public static <T> Acomodo<T> sortear(List<T> inscritos, Function<? super T, String> club, long semilla) {
        Objects.requireNonNull(club, "club");
        Acomodo<T> alAzar = sortear(inscritos, semilla);
        List<T> base = alAzar.lugares();
        int n = base.size();
        Map<String, Integer> claves = new HashMap<>();
        int[] clubDe = new int[n];
        List<Integer> tamanos = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String clave = normalizarClub(club.apply(base.get(i)));
            if (clave == null) {
                clubDe[i] = -1;
                continue;
            }
            Integer id = claves.get(clave);
            if (id == null) {
                id = claves.size();
                claves.put(clave, id);
                tamanos.add(0);
            }
            clubDe[i] = id;
            tamanos.set(id, tamanos.get(id) + 1);
        }
        boolean repetido = false;
        for (int t : tamanos) {
            repetido |= t >= 2;
        }
        if (!repetido) {
            return alAzar;
        }
        Llave llave = Llave.para(n);
        int[] orden = new int[n];
        List<Integer> todos = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            todos.add(i);
        }
        repartir(todos, 0, n, llave.tamano(), clubDe, orden);
        mejorar(orden, clubDe, llave);
        List<T> lugares = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            lugares.add(base.get(orden[i]));
        }
        return new Acomodo<>(semilla, lugares);
    }

    /** El club para comparar: sin acentos, sin mayúsculas y con un solo espacio; {@code null} si queda vacío. */
    static String normalizarClub(String club) {
        if (club == null) {
            return null;
        }
        String s = Normalizer.normalize(club, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        s = s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return s.isEmpty() ? null : s;
    }

    /**
     * Reparte los {@code miembros} (índices del orden al azar, ascendentes) en los lugares {@code primero}…
     * {@code primero + cuantos − 1} (base 0) de un bloque de {@code casillas} casillas, por mitades como
     * {@link Llave}: la de arriba recibe ⌈cuantos/2⌉.
     */
    private static void repartir(List<Integer> miembros, int primero, int cuantos, int casillas, int[] clubDe,
            int[] orden) {
        if (cuantos <= 2 || casillas <= 2) {
            for (int k = 0; k < cuantos; k++) {
                orden[primero + k] = miembros.get(k);
            }
            return;
        }
        int arriba = (cuantos + 1) / 2;
        int[] cupo = {arriba, cuantos - arriba};
        // Clubes con dos o más en este bloque, del más grande al más chico (empate: el que sale antes al azar).
        Map<Integer, List<Integer>> porClub = new LinkedHashMap<>();
        List<Integer> sueltos = new ArrayList<>();
        for (int m : miembros) {
            if (clubDe[m] >= 0) {
                List<Integer> l = porClub.get(clubDe[m]);
                if (l == null) {
                    l = new ArrayList<>();
                    porClub.put(clubDe[m], l);
                }
                l.add(m);
            }
        }
        List<List<Integer>> grupos = new ArrayList<>();
        for (List<Integer> l : porClub.values()) {
            if (l.size() >= 2) {
                grupos.add(l);
            }
        }
        grupos.sort((x, y) -> x.size() != y.size() ? y.size() - x.size() : x.get(0) - y.get(0));
        Set<Integer> puestos = new HashSet<>();
        List<List<Integer>> mitad = new ArrayList<>();
        mitad.add(new ArrayList<>());
        mitad.add(new ArrayList<>());
        for (List<Integer> g : grupos) {
            int[] delClub = {0, 0};
            for (int m : g) {
                int h;
                if (delClub[0] != delClub[1]) {
                    h = delClub[0] < delClub[1] ? 0 : 1;
                } else {
                    h = cupo[0] >= cupo[1] ? 0 : 1;
                }
                if (cupo[h] == 0) {
                    h = 1 - h;
                }
                mitad.get(h).add(m);
                cupo[h]--;
                delClub[h]++;
                puestos.add(m);
            }
        }
        for (int m : miembros) {
            if (!puestos.contains(m)) {
                sueltos.add(m);
            }
        }
        for (int m : sueltos) {
            int h = cupo[0] > 0 ? 0 : 1;
            mitad.get(h).add(m);
            cupo[h]--;
        }
        for (List<Integer> l : mitad) {
            Collections.sort(l);
        }
        repartir(mitad.get(0), primero, arriba, casillas / 2, clubDe, orden);
        repartir(mitad.get(1), primero + arriba, cuantos - arriba, casillas / 2, clubDe, orden);
    }

    /**
     * Intercambia dos lugares mientras baje el costo: cruces del mismo club por ronda (la 1 pesa más que cualquier
     * número de cruces en la 2, y así) y, al final, parejas del mismo club que tienen pase directo. Recorre los
     * intercambios siempre en el mismo orden, así que el resultado no depende de nada más que de la entrada.
     */
    private static void mejorar(int[] orden, int[] clubDe, Llave llave) {
        int n = orden.length;
        int rondas = Integer.numberOfTrailingZeros(llave.tamano());
        int[] casilla = new int[n];
        boolean[] pase = new boolean[n];
        List<Llave.Cruce> cruces = llave.primeraRonda();
        for (int k = 0; k < cruces.size(); k++) {
            Llave.Cruce c = cruces.get(k);
            casilla[c.primero() - 1] = 2 * k;
            if (c.segundo() == null) {
                pase[c.primero() - 1] = true;
            } else {
                casilla[c.segundo() - 1] = 2 * k + 1;
            }
        }
        int[] delta = new int[rondas + 1];
        for (int vuelta = 0; vuelta < 100; vuelta++) {
            boolean mejoro = false;
            for (int a = 0; a < n; a++) {
                for (int b = a + 1; b < n; b++) {
                    int ca = clubDe[orden[a]];
                    int cb = clubDe[orden[b]];
                    if (ca == cb) {
                        continue;
                    }
                    java.util.Arrays.fill(delta, 0);
                    for (int p = 0; p < n; p++) {
                        if (p == a || p == b) {
                            continue;
                        }
                        int cp = clubDe[orden[p]];
                        if (cp < 0) {
                            continue;
                        }
                        if (cp == ca) {
                            sumar(delta, casilla, pase, rondas, a, p, -1);
                            sumar(delta, casilla, pase, rondas, b, p, +1);
                        }
                        if (cp == cb) {
                            sumar(delta, casilla, pase, rondas, b, p, -1);
                            sumar(delta, casilla, pase, rondas, a, p, +1);
                        }
                    }
                    if (baja(delta)) {
                        int t = orden[a];
                        orden[a] = orden[b];
                        orden[b] = t;
                        mejoro = true;
                    }
                }
            }
            if (!mejoro) {
                return;
            }
        }
    }

    /** Suma {@code signo} al costo de la pareja del mismo club en los lugares {@code x} y {@code p} (base 0). */
    private static void sumar(int[] costo, int[] casilla, boolean[] pase, int rondas, int x, int p, int signo) {
        int ronda = 32 - Integer.numberOfLeadingZeros(casilla[x] ^ casilla[p]);
        costo[ronda - 1] += signo;
        if (pase[x] && pase[p]) {
            costo[rondas] += signo;
        }
    }

    /** Si el cambio de costo es negativo en orden de importancia (la ronda 1 primero). */
    private static boolean baja(int[] delta) {
        for (int d : delta) {
            if (d != 0) {
                return d < 0;
            }
        }
        return false;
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
