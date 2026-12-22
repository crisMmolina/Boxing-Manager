package com.sigebox.core.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.core.torneo.Llave.Cruce;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * DSK-117: el sorteo separa a los de la misma alcaldía o club y solo los cruza pronto si no hay otra opción
 * (ADR 0010). Nombres y clubes inventados, salvo la alcaldía del pedido de cris.
 */
class SorteoSeparaClubTest {

    private static final String VC = "Venustiano Carranza";

    /** Inscritos {@code P1…Pn}; el club de cada uno sale de {@code clubes} (null = sin club). */
    private static List<String> inscritos(int n) {
        List<String> lista = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            lista.add("P" + i);
        }
        return lista;
    }

    private static Function<String, String> clubes(String... club) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < club.length; i++) {
            m.put("P" + (i + 1), club[i]);
        }
        return m::get;
    }

    /** Casilla (0…tamaño−1) de cada lugar en la llave completa: el cruce k ocupa las casillas 2k y 2k+1. */
    private static int[] casillas(Llave llave) {
        int[] casilla = new int[llave.n() + 1];
        List<Cruce> cruces = llave.primeraRonda();
        for (int k = 0; k < cruces.size(); k++) {
            casilla[cruces.get(k).primero()] = 2 * k;
            if (cruces.get(k).segundo() != null) {
                casilla[cruces.get(k).segundo()] = 2 * k + 1;
            }
        }
        return casilla;
    }

    /** Ronda en la que se cruzarían los lugares a y b si los dos ganan: 1 = primera ronda. */
    private static int rondaDeCruce(Llave llave, int a, int b) {
        int[] c = casillas(llave);
        return 32 - Integer.numberOfLeadingZeros(c[a] ^ c[b]);
    }

    private static int rondas(Llave llave) {
        return Integer.numberOfTrailingZeros(llave.tamano());
    }

    /** Lugares (1…N) de los inscritos del club {@code club} en el acomodo. */
    private static List<Integer> lugaresDe(Acomodo<String> a, Function<String, String> club, String nombre) {
        List<Integer> out = new ArrayList<>();
        for (int l = 1; l <= a.n(); l++) {
            if (nombre.equals(club.apply(a.en(l)))) {
                out.add(l);
            }
        }
        return out;
    }

    /** Combates de primera ronda entre dos del mismo club (sin contar a los que no tienen club). */
    private static int crucesMismoClubEnPrimeraRonda(List<String> lugares, Function<String, String> club) {
        Llave llave = Llave.para(lugares.size());
        int n = 0;
        for (Cruce c : llave.primeraRonda()) {
            if (c.segundo() == null) {
                continue;
            }
            String a = club.apply(lugares.get(c.primero() - 1));
            String b = club.apply(lugares.get(c.segundo() - 1));
            if (a != null && a.equals(b)) {
                n++;
            }
        }
        return n;
    }

    /** El mínimo de cruces del mismo club en primera ronda entre todos los acomodos posibles. */
    private static int minimoPosible(List<String> inscritos, Function<String, String> club) {
        int[] mejor = {Integer.MAX_VALUE};
        permutar(new ArrayList<>(inscritos), 0, club, mejor);
        return mejor[0];
    }

    private static void permutar(List<String> l, int k, Function<String, String> club, int[] mejor) {
        if (k == l.size()) {
            mejor[0] = Math.min(mejor[0], crucesMismoClubEnPrimeraRonda(l, club));
            return;
        }
        for (int i = k; i < l.size(); i++) {
            java.util.Collections.swap(l, k, i);
            permutar(l, k + 1, club, mejor);
            java.util.Collections.swap(l, k, i);
        }
    }

    @Test
    void dosDelMismoClubQuedanEnMitadesOpuestas() {
        Function<String, String> club = clubes(VC, "Club Norte", VC, "Club Sur", "Club Este", "Club Oeste",
                "Club Centro", "Club Lago");
        for (int n : new int[] {3, 4, 5, 6, 7, 8}) {
            for (long semilla = 1; semilla <= 60; semilla++) {
                Acomodo<String> a = Sorteo.sortear(inscritos(n), club, semilla);
                List<Integer> vc = lugaresDe(a, club, VC);
                assertEquals(2, vc.size());
                assertEquals(rondas(a.llave()), rondaDeCruce(a.llave(), vc.get(0), vc.get(1)),
                        "n=" + n + " semilla=" + semilla + ": los de " + VC + " solo se cruzan en la final " + vc);
            }
        }
    }

    @Test
    void hastaCuatroDelMismoClubQuedanEnCuartosDistintos() {
        Function<String, String> club = clubes(VC, "Club Norte", VC, "Club Sur", VC, "Club Este", VC,
                "Club Oeste", "Club Centro", "Club Lago", "Club Rio", "Club Monte", "Club Valle", "Club Mar",
                "Club Sol", "Club Luna");
        for (int n : new int[] {8, 11, 16}) {
            for (long semilla = 1; semilla <= 40; semilla++) {
                Acomodo<String> a = Sorteo.sortear(inscritos(n), club, semilla);
                List<Integer> vc = lugaresDe(a, club, VC);
                assertEquals(4, vc.size());
                int r = rondas(a.llave());
                for (int i = 0; i < vc.size(); i++) {
                    for (int j = i + 1; j < vc.size(); j++) {
                        assertTrue(rondaDeCruce(a.llave(), vc.get(i), vc.get(j)) >= r - 1,
                                "n=" + n + " semilla=" + semilla + ": cuartos distintos " + vc);
                    }
                }
            }
        }
    }

    @Test
    void siNoSePuedenSepararSeCruzanLoMenosPosible() {
        String[][] casos = {
            {VC, VC, VC, VC, VC, "Club Norte", "Club Sur", "Club Este"},
            {VC, VC, VC, "Club Norte", "Club Norte", "Club Norte", "Club Sur", "Club Este"},
            {VC, VC, VC, VC, "Club Norte", "Club Norte", "Club Norte", "Club Norte"},
            {VC, VC, VC, VC, VC, VC, "Club Norte", "Club Norte"},
            {VC, VC, VC, "Club Norte", "Club Norte", "Club Norte"},
            {VC, VC, VC, "Club Norte", "Club Norte"},
            {VC, VC, VC, VC, "Club Norte", "Club Norte", "Club Sur"},
            {VC, VC, VC, VC, VC, null, null},
        };
        for (String[] caso : casos) {
            Function<String, String> club = clubes(caso);
            List<String> lista = inscritos(caso.length);
            int minimo = minimoPosible(lista, club);
            for (long semilla = 1; semilla <= 25; semilla++) {
                Acomodo<String> a = Sorteo.sortear(lista, club, semilla);
                assertEquals(new HashSet<>(lista), new HashSet<>(a.lugares()), "todos quedan en la llave");
                assertEquals(minimo, crucesMismoClubEnPrimeraRonda(a.lugares(), club),
                        java.util.Arrays.toString(caso) + " semilla=" + semilla + ": " + a.lugares());
            }
        }
    }

    @Test
    void losDescansosNoLesTocanATodosLosDeUnClub() {
        // 6 inscritos: llave de 8 con dos descansos, uno en cada mitad. Los dos de VC van en mitades opuestas,
        // pero no deben quedarse con los dos pases directos.
        Function<String, String> club = clubes(VC, "Club Norte", "Club Sur", VC, "Club Este", "Club Oeste");
        for (long semilla = 1; semilla <= 60; semilla++) {
            Acomodo<String> a = Sorteo.sortear(inscritos(6), club, semilla);
            int conDescanso = 0;
            for (Cruce c : a.llave().primeraRonda()) {
                if (c.segundo() == null && VC.equals(club.apply(a.en(c.primero())))) {
                    conDescanso++;
                }
            }
            assertTrue(conDescanso < 2, "semilla=" + semilla + ": los dos descansos son de " + VC);
        }
    }

    @Test
    void elClubSeComparaSinMayusculasNiAcentos() {
        Function<String, String> club = clubes("Venustiano Carranza", "Club Norte", "  VENUSTIANO   CARRANZA ",
                "Club Sur", "venustiano carránza", "Club Este", "Club Oeste", "Club Centro");
        for (long semilla = 1; semilla <= 40; semilla++) {
            Acomodo<String> a = Sorteo.sortear(inscritos(8), club, semilla);
            List<Integer> vc = new ArrayList<>();
            for (int l = 1; l <= 8; l++) {
                if (club.apply(a.en(l)).toLowerCase().contains("venustiano")) {
                    vc.add(l);
                }
            }
            for (int i = 0; i < vc.size(); i++) {
                for (int j = i + 1; j < vc.size(); j++) {
                    assertTrue(rondaDeCruce(a.llave(), vc.get(i), vc.get(j)) >= 2,
                            "semilla=" + semilla + ": las tres escrituras de VC son el mismo club " + vc);
                }
            }
        }
    }

    @Test
    void mismaSemillaYMismosClubesDanElMismoAcomodo() {
        Function<String, String> club = clubes(VC, VC, VC, "Club Norte", "Club Norte", null, "Club Sur", null,
                "Club Sur", VC, "Club Este");
        assertEquals(Sorteo.sortear(inscritos(11), club, 77), Sorteo.sortear(inscritos(11), club, 77));
        assertEquals(77, Sorteo.sortear(inscritos(11), club, 77).semilla());
        boolean cambia = false;
        for (long semilla = 1; semilla <= 10 && !cambia; semilla++) {
            cambia = !Sorteo.sortear(inscritos(11), club, semilla).equals(Sorteo.sortear(inscritos(11), club, 77));
        }
        assertTrue(cambia, "otra semilla da otro acomodo: el sorteo sigue siendo al azar");
    }

    @Test
    void sinClubesRepetidosDaElMismoAcomodoQueAntes() {
        Function<String, String> distintos = clubes("A", "B", "C", "D", "E", "F", "G", "H", "I");
        Function<String, String> sinClub = p -> null;
        for (long semilla = 1; semilla <= 20; semilla++) {
            assertEquals(Sorteo.sortear(inscritos(9), semilla), Sorteo.sortear(inscritos(9), distintos, semilla));
            assertEquals(Sorteo.sortear(inscritos(9), semilla), Sorteo.sortear(inscritos(9), sinClub, semilla));
        }
    }

    @Test
    void losQueNoTienenClubNoSeSeparanEntreSi() {
        // Dos sin club y dos en blanco no cuentan como un club: el acomodo es el de siempre.
        Function<String, String> club = clubes(null, "", null, "  ", "Club Norte");
        for (long semilla = 1; semilla <= 20; semilla++) {
            assertEquals(Sorteo.sortear(inscritos(5), semilla), Sorteo.sortear(inscritos(5), club, semilla));
        }
        assertFalse(Sorteo.sortear(inscritos(5), club, 1).lugares().isEmpty());
    }
}
