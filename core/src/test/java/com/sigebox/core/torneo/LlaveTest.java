package com.sigebox.core.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.sigebox.core.torneo.Llave.Cruce;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Llave antes del sorteo (spec 011 §B, ADR 0007). */
class LlaveTest {

    /** Hojas de GRAFICA BOX 2.2 (solo números de lugar). */
    static final class Doc {
        List<Hoja> hojas;
    }

    static final class Hoja {
        int n;
        int tamano;
        List<List<Integer>> cruces;
        List<Integer> descansos;
        String nota;
    }

    /**
     * Hojas cuyo acomodo de la primera ronda no sigue la regla general: lo muestra la prueba y está
     * avisado a cris (uak msg human) antes de elegir. 14 tiene 2 descansos abajo y ninguno arriba;
     * 22 tiene 4 arriba y 6 abajo.
     */
    static final Set<Integer> HOJAS_QUE_CONTRADICEN = Set.of(14, 22);

    private static Doc hojas() throws IOException {
        try (Reader r = new InputStreamReader(
                LlaveTest.class.getResourceAsStream("/torneo/grafica-box-lugares.json"),
                StandardCharsets.UTF_8)) {
            return new Gson().fromJson(r, Doc.class);
        }
    }

    private static List<Cruce> cruces(List<List<Integer>> filas) {
        List<Cruce> salida = new ArrayList<>();
        for (List<Integer> fila : filas) {
            salida.add(fila.size() == 2 ? new Cruce(fila.get(0), fila.get(1)) : new Cruce(fila.get(0), null));
        }
        return salida;
    }

    private static List<Integer> descansosDe(List<Cruce> cruces) {
        List<Integer> salida = new ArrayList<>();
        for (Cruce c : cruces) {
            if (c.segundo() == null) {
                salida.add(c.primero());
            }
        }
        return salida;
    }

    @ParameterizedTest
    @CsvSource({"1,1", "2,2", "3,4", "5,8", "6,8", "7,8", "8,8", "9,16", "16,16", "17,32",
        "23,32", "31,32", "33,64", "64,64", "100,128", "128,128"})
    void tamanoEsLaPotenciaQueSigueYDescansosSonLaDiferencia(int n, int tamano) {
        Llave llave = Llave.para(n);
        assertEquals(tamano, llave.tamano());
        assertEquals(tamano - n, llave.descansos());
    }

    @Test
    void conSeisLosDescansosSonLosLugaresTresYSeis() {
        Llave llave = Llave.para(6);
        assertEquals(
                List.of(new Cruce(1, 2), new Cruce(3, null), new Cruce(4, 5), new Cruce(6, null)),
                llave.primeraRonda());
    }

    @Test
    void conCincoLaPrimeraRondaEsUnSoloCombateYTresDescansos() {
        Llave llave = Llave.para(5);
        assertEquals(
                List.of(new Cruce(1, 2), new Cruce(3, null), new Cruce(4, null), new Cruce(5, null)),
                llave.primeraRonda());
    }

    @Test
    void coincideConTodasLasHojasDeGraficaBoxMenosLasQueContradicen() throws IOException {
        for (Hoja h : hojas().hojas) {
            if (HOJAS_QUE_CONTRADICEN.contains(h.n)) {
                continue;
            }
            Llave llave = Llave.para(h.n);
            assertEquals(cruces(h.cruces), llave.primeraRonda(), "primera ronda de N=" + h.n);
            assertEquals(h.descansos, descansosDe(llave.primeraRonda()), "descansos de N=" + h.n);
        }
    }

    @Test
    void lasHojasQueContradicenLaReglaSonExactamenteLaCatorceYLaVeintidos() throws IOException {
        Set<Integer> contradicen = new TreeSet<>();
        for (Hoja h : hojas().hojas) {
            if (!cruces(h.cruces).equals(Llave.para(h.n).primeraRonda())) {
                contradicen.add(h.n);
            }
        }
        assertEquals(HOJAS_QUE_CONTRADICEN, contradicen);
    }

    @Test
    void conNUnoNoHayCombatesYElUnicoLugarEsCampeon() {
        Llave llave = Llave.para(1);
        assertTrue(llave.primeraRonda().isEmpty());
        assertEquals(0, llave.descansos());
        assertEquals(Optional.of(1), llave.campeon());
    }

    @Test
    void conDosLaUnicaRondaEsLaFinal() {
        Llave llave = Llave.para(2);
        assertEquals(List.of(new Cruce(1, 2)), llave.primeraRonda());
        assertEquals("Final", new Ronda(2).nombre());
    }

    @Test
    void conMasDeUnoNoHayCampeonAunSinCombates() {
        assertEquals(Optional.empty(), Llave.para(6).campeon());
    }

    @ParameterizedTest
    @CsvSource({"2,Final", "4,Semifinal", "8,Cuartos", "16,Octavos", "32,Dieciseisavos",
        "64,Ronda de 64", "128,Ronda de 128"})
    void losNombresDeRondaSeCuentanDesdeLaFinal(int jugadores, String nombre) {
        assertEquals(nombre, new Ronda(jugadores).nombre());
    }

    @Test
    void sinInscritosNoHayLlave() {
        assertThrows(IllegalArgumentException.class, () -> Llave.para(0));
    }

    @Test
    void unaRondaSoloTienePotenciasDeDosDeInscritosDesdeDos() {
        assertThrows(IllegalArgumentException.class, () -> new Ronda(1));
        assertThrows(IllegalArgumentException.class, () -> new Ronda(6));
    }

    @Test
    void lasMitadesDeArribaYDeAbajoDifierenALoMasEnUnDescansoYNingunLugarSeRepite() {
        for (int n = 1; n <= 128; n++) {
            Llave llave = Llave.para(n);
            List<Cruce> cruces = llave.primeraRonda();
            int mitad = cruces.size() / 2;
            int arriba = descansosDe(cruces.subList(0, mitad)).size();
            int abajo = descansosDe(cruces.subList(mitad, cruces.size())).size();
            assertTrue(Math.abs(arriba - abajo) <= 1, "mitades de N=" + n + ": " + arriba + " y " + abajo);

            List<Integer> lugares = new ArrayList<>();
            llave.campeon().ifPresent(lugares::add);
            for (Cruce c : cruces) {
                lugares.add(c.primero());
                if (c.segundo() != null) {
                    lugares.add(c.segundo());
                }
            }
            List<Integer> esperados = new ArrayList<>();
            for (int i = 1; i <= n; i++) {
                esperados.add(i);
            }
            assertEquals(esperados, lugares.stream().sorted().toList(), "lugares de N=" + n);
        }
    }

    // --- llave de asientos: se quitó o agregó gente después del sorteo (DSK-130) ---

    @Test
    void conLosAsientosDelSorteoEsLaMismaLlave() {
        for (int n = 1; n <= 33; n++) {
            Llave llave = Llave.para(n);
            List<Integer> asientos = new ArrayList<>();
            for (int lugar = 1; lugar <= n; lugar++) {
                asientos.add(llave.asiento(lugar));
            }
            Llave otra = Llave.deAsientos(llave.tamano(), asientos);
            assertEquals(n, otra.n());
            assertEquals(llave.tamano(), otra.tamano());
            assertEquals(llave.primeraRonda(), otra.primeraRonda());
            assertEquals(llave.campeon(), otra.campeon());
        }
    }

    @Test
    void quitarAUnoNoCambiaElCruceDeNadieMas() {
        // Llave de 5 (1-2, 3, 4, 5) sin el lugar 1: el 2 se queda solo en su cruce y los demás no se mueven.
        Llave llave = Llave.deAsientos(8, List.of(2, 3, 5, 7));
        assertEquals(List.of(new Cruce(1, null), new Cruce(2, null), new Cruce(3, null), new Cruce(4, null)),
                llave.primeraRonda());
        assertEquals(4, llave.descansos());
    }

    @Test
    void unCruceSinNadieQuedaVacio() {
        Llave llave = Llave.deAsientos(4, List.of(1, 2));
        assertEquals(new Cruce(1, 2), llave.primeraRonda().get(0));
        assertTrue(llave.primeraRonda().get(1).vacio());
        assertEquals(Optional.empty(), Llave.deAsientos(4, List.of(3)).campeon());
    }

    @Test
    void asientosOTamanoFueraDeRangoSeRechazan() {
        assertThrows(IllegalArgumentException.class, () -> Llave.deAsientos(3, List.of(1)));
        assertThrows(IllegalArgumentException.class, () -> Llave.deAsientos(4, List.of(5)));
        assertThrows(IllegalArgumentException.class, () -> Llave.deAsientos(4, List.of(0)));
        assertThrows(IllegalArgumentException.class, () -> Llave.para(3).asiento(4));
        assertThrows(IllegalArgumentException.class, () -> Llave.para(3).asiento(0));
    }
}
