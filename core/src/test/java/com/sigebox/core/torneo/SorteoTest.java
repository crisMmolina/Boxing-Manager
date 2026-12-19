package com.sigebox.core.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.core.torneo.Llave.Cruce;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Sorteo con semilla y movimientos a mano (spec 011 §C, ADR 0007). */
class SorteoTest {

    private static List<String> inscritos(int n) {
        List<String> lista = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            lista.add("I" + i);
        }
        return lista;
    }

    @Test
    void mismaListaYMismaSemillaDanElMismoAcomodo() {
        Acomodo<String> uno = Sorteo.sortear(inscritos(5), 42);
        Acomodo<String> otro = Sorteo.sortear(inscritos(5), 42);
        assertEquals(uno, otro);
        assertEquals(42, uno.semilla());
        assertEquals(5, uno.n());
        assertEquals(new TreeSet<>(inscritos(5)), new TreeSet<>(uno.lugares()));
    }

    /**
     * Fija el algoritmo: si cambia (o cambia el generador), las semillas guardadas ya no reproducen el sorteo.
     * El valor esperado se comprobó con una implementación independiente de SplitMix64 + Fisher–Yates.
     */
    @Test
    void elAcomodoDeUnaSemillaNoCambiaEntreVersiones() {
        assertEquals(List.of("I4", "I3", "I1", "I5", "I2"), Sorteo.sortear(inscritos(5), 42).lugares());
    }

    @Test
    void elSorteoNoCambiaLaListaDeInscritos() {
        List<String> lista = inscritos(8);
        Sorteo.sortear(lista, 7);
        assertEquals(inscritos(8), lista);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 5, 7, 8, 9, 14, 22, 31, 33, 64, 100, 128})
    void cadaInscritoQuedaEnUnLugarDeLaLlaveSinRepetirNiDejarHuecos(int n) {
        Acomodo<String> acomodo = Sorteo.sortear(inscritos(n), 2026);
        assertEquals(n, acomodo.lugares().size());
        assertEquals(new HashSet<>(inscritos(n)), new HashSet<>(acomodo.lugares()));

        Llave llave = acomodo.llave();
        assertEquals(n, llave.n());
        Set<Integer> lugaresDeLaLlave = new TreeSet<>();
        if (n == 1) {
            lugaresDeLaLlave.add(llave.campeon().orElseThrow());
        }
        for (Cruce cruce : llave.primeraRonda()) {
            lugaresDeLaLlave.add(cruce.primero());
            if (cruce.segundo() != null) {
                lugaresDeLaLlave.add(cruce.segundo());
            }
        }
        Set<String> ocupados = new HashSet<>();
        for (int lugar : lugaresDeLaLlave) {
            ocupados.add(acomodo.en(lugar));
        }
        assertEquals(n, lugaresDeLaLlave.size());
        assertEquals(new HashSet<>(inscritos(n)), ocupados);
    }

    @Test
    void semillasDistintasDanAcomodosDistintos() {
        assertNotEquals(Sorteo.sortear(inscritos(8), 1).lugares(), Sorteo.sortear(inscritos(8), 2).lugares());
        Set<List<String>> vistos = new HashSet<>();
        for (long semilla = 0; semilla < 1_000; semilla++) {
            vistos.add(Sorteo.sortear(inscritos(16), semilla).lugares());
        }
        assertEquals(1_000, vistos.size());
    }

    @Test
    void en10000SorteosDe8CadaInscritoCaeEnCadaLugarConFrecuenciaDeUnOctavo() {
        List<String> lista = inscritos(8);
        int[][] veces = new int[8][8];
        for (long semilla = 0; semilla < 10_000; semilla++) {
            Acomodo<String> acomodo = Sorteo.sortear(lista, semilla);
            for (int lugar = 1; lugar <= 8; lugar++) {
                veces[lista.indexOf(acomodo.en(lugar))][lugar - 1]++;
            }
        }
        for (int inscrito = 0; inscrito < 8; inscrito++) {
            for (int lugar = 0; lugar < 8; lugar++) {
                double frecuencia = veces[inscrito][lugar] / 10_000.0;
                assertEquals(1.0 / 8, frecuencia, 0.02, "inscrito " + (inscrito + 1) + ", lugar " + (lugar + 1));
            }
        }
    }

    record Boxeador(String nombre, String club) {
    }

    @Test
    void noSeparaPorClubDosDelMismoClubPuedenQuedarEnElMismoCombate() {
        List<Boxeador> lista = List.of(
                new Boxeador("A1", "Tlalpan"), new Boxeador("A2", "Tlalpan"),
                new Boxeador("B", "Coyoacán"), new Boxeador("C", "Iztapalapa"),
                new Boxeador("D", "Xochimilco"), new Boxeador("E", "Tláhuac"),
                new Boxeador("F", "Benito Juárez"), new Boxeador("G", "Cuauhtémoc"));
        boolean juntos = false;
        for (long semilla = 0; semilla < 500 && !juntos; semilla++) {
            Acomodo<Boxeador> acomodo = Sorteo.sortear(lista, semilla);
            for (Cruce cruce : acomodo.llave().primeraRonda()) {
                String roja = acomodo.en(cruce.primero()).club();
                String azul = acomodo.en(cruce.segundo()).club();
                juntos |= roja.equals("Tlalpan") && azul.equals("Tlalpan");
            }
        }
        assertTrue(juntos, "algún sorteo debe cruzar a los dos de Tlalpan");
    }

    @Test
    void intercambiarCambiaDosLugaresYDejaElRestoIgual() {
        Acomodo<String> antes = Sorteo.sortear(inscritos(8), 42);
        Acomodo<String> despues = Sorteo.intercambiar(antes, 2, 7);
        assertEquals(antes.en(7), despues.en(2));
        assertEquals(antes.en(2), despues.en(7));
        for (int lugar = 1; lugar <= 8; lugar++) {
            if (lugar != 2 && lugar != 7) {
                assertEquals(antes.en(lugar), despues.en(lugar), "lugar " + lugar);
            }
        }
        assertEquals(antes.semilla(), despues.semilla());
        assertNotEquals(antes, despues);
        assertEquals(antes, Sorteo.intercambiar(despues, 7, 2));
        assertEquals(antes, Sorteo.intercambiar(antes, 3, 3));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 9, 16})
    void intercambiarUnLugarFueraDeLaLlaveLanzaIllegalArgumentException(int fuera) {
        Acomodo<String> acomodo = Sorteo.sortear(inscritos(8), 42);
        assertThrows(IllegalArgumentException.class, () -> Sorteo.intercambiar(acomodo, fuera, 1));
        assertThrows(IllegalArgumentException.class, () -> Sorteo.intercambiar(acomodo, 1, fuera));
        assertThrows(IllegalArgumentException.class, () -> acomodo.en(fuera));
    }

    @Test
    void sinInscritosOConInscritosRepetidosNoHaySorteo() {
        assertThrows(IllegalArgumentException.class, () -> Sorteo.sortear(List.of(), 1));
        assertThrows(IllegalArgumentException.class, () -> Sorteo.sortear(List.of("I1", "I2", "I1"), 1));
    }

    @Test
    void unSorteoDe128InscritosTardaALoMas100Ms() {
        List<String> lista = inscritos(128);
        long inicio = System.nanoTime();
        Acomodo<String> acomodo = Sorteo.sortear(lista, 128);
        long ms = (System.nanoTime() - inicio) / 1_000_000;
        assertEquals(128, acomodo.n());
        assertTrue(ms <= 100, "tardó " + ms + " ms");
    }
}
