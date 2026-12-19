package com.sigebox.core.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import com.sigebox.core.torneo.Sesiones.Fijado;
import com.sigebox.core.torneo.Sesiones.Pelea;
import com.sigebox.core.torneo.Sesiones.Ref;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** Sesiones (spec 011 §E, ADR 0007). Los inscritos se llaman «Ln» y las divisiones son inventadas. */
class SesionesTest {

    private static final ClaveDivision FEM_15_48 = new ClaveDivision("FEMENIL", "SUB 15", "48");
    private static final ClaveDivision VAR_15_48 = new ClaveDivision("VARONIL", "SUB 15", "48");
    private static final ClaveDivision VAR_15_54 = new ClaveDivision("VARONIL", "SUB 15", "54");
    private static final ClaveDivision VAR_15_100 = new ClaveDivision("VARONIL", "SUB 15", "100");

    private static final ResultadoCombate ROJA = wp(Ganador.ROJA);
    private static final ResultadoCombate AZUL = wp(Ganador.AZUL);
    private static final ResultadoCombate DWO = new ResultadoCombate(Ganador.NINGUNO, Metodo.DWO,
            null, null, Origen.PAPEL);

    private static ResultadoCombate wp(Ganador g) {
        return new ResultadoCombate(g, Metodo.WP, null, new Votos(3, 2), Origen.PAPEL);
    }

    private static Avance<String> llave(int n, Map<IdCombate, ResultadoCombate> resultados) {
        List<String> lugares = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            lugares.add("L" + i);
        }
        return Avance.calcular(Llave.para(n), new Acomodo<>(7L, lugares), resultados);
    }

    private static IdCombate id(int ronda, int posicion) {
        return new IdCombate(ronda, posicion);
    }

    private static Ref ref(ClaveDivision division, int ronda, int posicion) {
        return new Ref(division, id(ronda, posicion));
    }

    private static List<Integer> numeros(List<Pelea<String>> peleas) {
        List<Integer> numeros = new ArrayList<>();
        for (Pelea<String> p : peleas) {
            numeros.add(p.numero());
        }
        return numeros;
    }

    // --- tres divisiones: 3, 8 y 23 inscritos ---

    @Test
    void tresDivisionesDeTresOchoYVeintitresNumeranSeguidoEnCadaSesion() {
        SortedMap<ClaveDivision, Avance<String>> d = new TreeMap<>();
        d.put(FEM_15_48, llave(3, Map.of()));
        d.put(VAR_15_100, llave(8, Map.of()));
        d.put(VAR_15_48, llave(23, Map.of()));

        List<List<Pelea<String>>> sesiones = Sesiones.proponer(d);

        assertEquals(2, sesiones.size());
        // Sesión 1: la primera ronda de cada división: 1 + 7 + 4 = 12 peleas, numeradas de 1 a 12.
        List<Pelea<String>> s1 = sesiones.get(0);
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12), numeros(s1));
        assertEquals(FEM_15_48, s1.get(0).ref().division());
        assertEquals(id(1, 1), s1.get(0).ref().combate());
        // Orden por rama, categoría y peso: VARONIL 48 (23 inscritos) antes que VARONIL 100 (8 inscritos).
        assertEquals(VAR_15_48, s1.get(1).ref().division());
        assertEquals(id(1, 1), s1.get(1).ref().combate());
        assertEquals(id(1, 13), s1.get(7).ref().combate());
        assertEquals(VAR_15_100, s1.get(8).ref().division());
        assertEquals(id(1, 1), s1.get(8).ref().combate());
        for (int i = 0; i < s1.size(); i++) {
            assertEquals(1, s1.get(i).sesion());
            assertEquals(i + 1, s1.get(i).orden());
            assertEquals(1, s1.get(i).ref().combate().ronda());
        }
        // Sesión 2: solo el combate de 23 cuyos dos rivales vienen de descansos (2, 8). Las finales esperan.
        List<Pelea<String>> s2 = sesiones.get(1);
        assertEquals(1, s2.size());
        assertEquals(13, s2.get(0).numero());
        assertEquals(2, s2.get(0).sesion());
        assertEquals(1, s2.get(0).orden());
        assertEquals(VAR_15_48, s2.get(0).ref().division());
        assertEquals(id(2, 8), s2.get(0).ref().combate());
    }

    // --- dos divisiones de 4 ---

    @Test
    void dosDivisionesDeCuatroDanSesionUnoYLasDosFinalesConLasSemisResueltas() {
        Map<IdCombate, ResultadoCombate> semis = Map.of(id(1, 1), ROJA, id(1, 2), AZUL);
        SortedMap<ClaveDivision, Avance<String>> d = new TreeMap<>();
        d.put(VAR_15_48, llave(4, semis));
        d.put(VAR_15_54, llave(4, semis));

        List<List<Pelea<String>>> sesiones = Sesiones.proponer(d);

        assertEquals(2, sesiones.size());
        assertEquals(List.of(1, 2, 3, 4), numeros(sesiones.get(0)));
        assertEquals(ref(VAR_15_48, 1, 1), sesiones.get(0).get(0).ref());
        assertEquals(ref(VAR_15_54, 1, 2), sesiones.get(0).get(3).ref());
        assertEquals(List.of(5, 6), numeros(sesiones.get(1)));
        assertEquals(ref(VAR_15_48, 2, 1), sesiones.get(1).get(0).ref());
        assertEquals(ref(VAR_15_54, 2, 1), sesiones.get(1).get(1).ref());
    }

    @Test
    void sinResultadosLaFinalEsperaYNoHaySesionDos() {
        SortedMap<ClaveDivision, Avance<String>> d = new TreeMap<>();
        d.put(VAR_15_48, llave(4, Map.of()));
        d.put(VAR_15_54, llave(4, Map.of()));

        List<List<Pelea<String>>> sesiones = Sesiones.proponer(d);

        assertEquals(1, sesiones.size());
        assertEquals(List.of(1, 2, 3, 4), numeros(sesiones.get(0)));
    }

    // --- descansos y dos esquinas ---

    @Test
    void combateConRivalDeDescansoEntraEnSuRondaYLosDescansosNoSonPeleas() {
        // 5 inscritos: 1-2 pelean; 3, 4 y 5 descansan. (2,2) es 4 contra 5, los dos vienen de descansos.
        SortedMap<ClaveDivision, Avance<String>> d = new TreeMap<>();
        d.put(VAR_15_48, llave(5, Map.of()));

        List<List<Pelea<String>>> sesiones = Sesiones.proponer(d);

        assertEquals(2, sesiones.size());
        assertEquals(List.of(1), numeros(sesiones.get(0)));
        assertEquals(ref(VAR_15_48, 1, 1), sesiones.get(0).get(0).ref());
        assertEquals(List.of(2), numeros(sesiones.get(1)));
        assertEquals(ref(VAR_15_48, 2, 2), sesiones.get(1).get(0).ref());
    }

    @Test
    void combateSinSusDosEsquinasNoEntraHastaQueSeConozcanLas() {
        SortedMap<ClaveDivision, Avance<String>> d = new TreeMap<>();
        d.put(VAR_15_48, llave(5, Map.of(id(1, 1), ROJA)));

        List<List<Pelea<String>>> sesiones = Sesiones.proponer(d);

        // Con el resultado de 1-2, el combate (2,1) ya tiene sus dos esquinas: L1 y el descanso L3.
        assertEquals(2, sesiones.size());
        assertEquals(List.of(1), numeros(sesiones.get(0)));
        assertEquals(List.of(2, 3), numeros(sesiones.get(1)));
        assertEquals(ref(VAR_15_48, 2, 1), sesiones.get(1).get(0).ref());
        assertEquals(ref(VAR_15_48, 2, 2), sesiones.get(1).get(1).ref());
    }

    @Test
    void dwoCuentaComoPeleaDeSuSesionYLaFinalPorWoNoEntra() {
        Map<IdCombate, ResultadoCombate> semis = Map.of(id(1, 1), DWO, id(1, 2), ROJA);
        SortedMap<ClaveDivision, Avance<String>> d = new TreeMap<>();
        d.put(VAR_15_48, llave(4, semis));
        d.put(VAR_15_54, llave(4, Map.of()));

        List<List<Pelea<String>>> sesiones = Sesiones.proponer(d);

        // Las cuatro semis están en la sesión 1; la final de 48 gana por WO y no es pelea; la de 54 espera.
        assertEquals(1, sesiones.size());
        assertEquals(List.of(1, 2, 3, 4), numeros(sesiones.get(0)));
    }

    // --- cambios a mano ---

    @Test
    void cambiarDeSesionMueveLaPeleaYLosNumerosSeRecorren() {
        SortedMap<ClaveDivision, Avance<String>> d = new TreeMap<>();
        d.put(VAR_15_48, llave(4, Map.of()));
        d.put(VAR_15_54, llave(4, Map.of()));
        Map<Ref, Fijado> fijados = Map.of(ref(VAR_15_54, 1, 2), new Fijado(2, null));

        List<List<Pelea<String>>> sesiones = Sesiones.proponer(d, fijados);

        assertEquals(2, sesiones.size());
        assertEquals(List.of(1, 2, 3), numeros(sesiones.get(0)));
        assertEquals(ref(VAR_15_54, 1, 1), sesiones.get(0).get(2).ref());
        assertEquals(List.of(4), numeros(sesiones.get(1)));
        Pelea<String> movida = sesiones.get(1).get(0);
        assertEquals(ref(VAR_15_54, 1, 2), movida.ref());
        assertEquals(2, movida.sesion());
        assertEquals(1, movida.orden());
    }

    @Test
    void ordenFijadoRespetaSuLugarYLosDemasLlenanLosHuecos() {
        SortedMap<ClaveDivision, Avance<String>> d = new TreeMap<>();
        d.put(VAR_15_48, llave(4, Map.of()));
        d.put(VAR_15_54, llave(4, Map.of()));
        Map<Ref, Fijado> fijados = Map.of(ref(VAR_15_48, 1, 2), new Fijado(null, 4));

        List<Pelea<String>> s1 = Sesiones.proponer(d, fijados).get(0);

        assertEquals(List.of(1, 2, 3, 4), numeros(s1));
        assertEquals(ref(VAR_15_48, 1, 1), s1.get(0).ref());
        assertEquals(ref(VAR_15_54, 1, 1), s1.get(1).ref());
        assertEquals(ref(VAR_15_54, 1, 2), s1.get(2).ref());
        assertEquals(ref(VAR_15_48, 1, 2), s1.get(3).ref());
        assertEquals(4, s1.get(3).orden());
    }

    @Test
    void fijadosInvalidosSeRechazan() {
        assertThrows(IllegalArgumentException.class, () -> new Fijado(null, null));
        assertThrows(IllegalArgumentException.class, () -> new Fijado(0, null));
        assertThrows(IllegalArgumentException.class, () -> new Fijado(null, 0));

        SortedMap<ClaveDivision, Avance<String>> d = new TreeMap<>();
        d.put(VAR_15_48, llave(4, Map.of()));
        d.put(VAR_15_54, llave(4, Map.of()));

        // Orden fuera de la sesión (la sesión 1 tiene 4 peleas).
        assertThrows(IllegalArgumentException.class, () -> Sesiones.proponer(d,
                Map.of(ref(VAR_15_48, 1, 1), new Fijado(null, 5))));
        // Dos peleas con el mismo orden en la misma sesión.
        assertThrows(IllegalArgumentException.class, () -> Sesiones.proponer(d,
                Map.of(ref(VAR_15_48, 1, 1), new Fijado(null, 1), ref(VAR_15_54, 1, 1), new Fijado(null, 1))));
        // Un combate que no está en la llave de su división.
        assertThrows(IllegalArgumentException.class, () -> Sesiones.proponer(d,
                Map.of(ref(VAR_15_48, 5, 1), new Fijado(1, null))));
    }

    @Test
    void cambioDeSesionDeUnCombateSinSusDosEsquinasNoLoMetePorAhora() {
        SortedMap<ClaveDivision, Avance<String>> d = new TreeMap<>();
        d.put(VAR_15_48, llave(3, Map.of()));
        Map<Ref, Fijado> fijados = Map.of(ref(VAR_15_48, 2, 1), new Fijado(1, null));

        List<List<Pelea<String>>> sesiones = Sesiones.proponer(d, fijados);

        assertEquals(1, sesiones.size());
        assertEquals(List.of(1), numeros(sesiones.get(0)));
        assertEquals(ref(VAR_15_48, 1, 1), sesiones.get(0).get(0).ref());
    }
}
