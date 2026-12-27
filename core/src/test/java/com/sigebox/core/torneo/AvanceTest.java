package com.sigebox.core.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sigebox.core.torneo.Avance.Combate;
import com.sigebox.core.torneo.Avance.Estado;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Avance de la llave (spec 011 §D, ADR 0007). Los inscritos se llaman «Ln» por su lugar en el acomodo. */
class AvanceTest {

    private static final ResultadoCombate ROJA = wp(Ganador.ROJA);
    private static final ResultadoCombate AZUL = wp(Ganador.AZUL);
    private static final ResultadoCombate DWO = new ResultadoCombate(Ganador.NINGUNO, Metodo.DWO, null, null,
            Origen.PAPEL);

    private static ResultadoCombate wp(Ganador g) {
        return new ResultadoCombate(g, Metodo.WP, null, new Votos(3, 2), Origen.PAPEL);
    }

    private static ResultadoCombate woSistema(Ganador g) {
        return new ResultadoCombate(g, Metodo.WO, null, null, Origen.SISTEMA);
    }

    private static Acomodo<String> acomodo(int n) {
        List<String> lugares = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            lugares.add("L" + i);
        }
        return new Acomodo<>(7L, lugares);
    }

    private static IdCombate id(int ronda, int posicion) {
        return new IdCombate(ronda, posicion);
    }

    private static Avance<String> calcular(int n, Map<IdCombate, ResultadoCombate> resultados) {
        return Avance.calcular(Llave.para(n), acomodo(n), resultados);
    }

    // --- llave de 3 ---

    @Test
    void llaveDe3SinResultados() {
        Avance<String> a = calcular(3, Map.of());
        assertEquals(2, a.rondas());
        assertEquals("Semifinal", a.ronda(1).nombre());
        assertEquals("Final", a.ronda(2).nombre());
        assertEquals(new Combate<>(id(1, 1), "L1", "L2", Estado.LISTO, null), a.combate(1, 1));
        assertEquals(new Combate<>(id(1, 2), "L3", null, Estado.DESCANSO, null), a.combate(1, 2));
        assertEquals(Optional.of("L3"), a.combate(1, 2).ganador());
        assertEquals(Optional.empty(), a.combate(1, 2).perdedor());
        assertEquals(new Combate<>(id(2, 1), null, "L3", Estado.PENDIENTE, null), a.combate(2, 1));
        assertEquals(List.of(a.combate(1, 1)), a.listos());
        assertEquals(Optional.empty(), a.campeon());
        assertEquals(3, a.combates().size());
    }

    @Test
    void llaveDe3ElGanadorPasaAlLugarDeArribaYSaleElCampeon() {
        Avance<String> a = calcular(3, Map.of(id(1, 1), AZUL));
        assertEquals(new Combate<>(id(2, 1), "L2", "L3", Estado.LISTO, null), a.combate(2, 1));
        assertEquals(Optional.of("L2"), a.combate(1, 1).ganador());
        assertEquals(Optional.of("L1"), a.combate(1, 1).perdedor());
        assertEquals(List.of(a.combate(2, 1)), a.listos());

        ResultadoCombate ko = new ResultadoCombate(Ganador.AZUL, Metodo.KO, 2, null, Origen.SISTEMA);
        Avance<String> fin = calcular(3, Map.of(id(1, 1), AZUL, id(2, 1), ko));
        assertEquals(Estado.DECIDIDO, fin.combate(2, 1).estado());
        assertEquals(ko, fin.combate(2, 1).resultado());
        assertEquals(Optional.of("L3"), fin.campeon());
        assertEquals(List.of("L1"), fin.perdedoresSemifinal());
        assertEquals(List.of(), fin.listos());
    }

    @Test
    void llaveDe3ConDwoElQueEsperaGanaPorWo() {
        Avance<String> a = calcular(3, Map.of(id(1, 1), DWO));
        assertEquals(Estado.DECIDIDO, a.combate(1, 1).estado());
        assertEquals(Optional.empty(), a.combate(1, 1).ganador());
        assertEquals(Optional.empty(), a.combate(1, 1).perdedor());
        assertEquals(new Combate<>(id(2, 1), null, "L3", Estado.WO, woSistema(Ganador.AZUL)), a.combate(2, 1));
        assertEquals(Optional.of("L3"), a.campeon());
        assertEquals(List.of(), a.perdedoresSemifinal());
    }

    // --- llave de 5 ---

    @Test
    void llaveDe5WpEnElPreliminarYDwoEnUnaSemifinalDanLaFinalConWo() {
        Avance<String> inicio = calcular(5, Map.of());
        assertEquals(List.of(id(1, 1), id(2, 2)), inicio.listos().stream().map(Combate::id).toList());
        assertEquals(new Combate<>(id(2, 1), null, "L3", Estado.PENDIENTE, null), inicio.combate(2, 1));

        Map<IdCombate, ResultadoCombate> r = new HashMap<>();
        r.put(id(1, 1), ROJA);
        r.put(id(2, 2), DWO);
        Avance<String> a = calcular(5, r);
        assertEquals(new Combate<>(id(2, 1), "L1", "L3", Estado.LISTO, null), a.combate(2, 1));
        assertEquals(new Combate<>(id(3, 1), null, null, Estado.PENDIENTE, null), a.combate(3, 1));
        assertEquals(Optional.empty(), a.campeon());

        r.put(id(2, 1), AZUL);
        Avance<String> fin = calcular(5, r);
        assertEquals(new Combate<>(id(3, 1), "L3", null, Estado.WO, woSistema(Ganador.ROJA)), fin.combate(3, 1));
        assertEquals(Optional.of("L3"), fin.campeon());
        assertEquals(List.of("L1"), fin.perdedoresSemifinal());
        assertEquals(List.of(), fin.listos());
    }

    // --- llave de 8 ---

    @Test
    void llaveDe8DosLugaresVaciosDanUnCombateSinGanadorYLaReglaSigue() {
        Map<IdCombate, ResultadoCombate> r = new HashMap<>();
        r.put(id(1, 1), DWO);
        r.put(id(1, 2), DWO);
        r.put(id(1, 3), ROJA);
        r.put(id(1, 4), AZUL);
        Avance<String> a = calcular(8, r);
        assertEquals("Cuartos", a.ronda(1).nombre());
        assertEquals(new Combate<>(id(2, 1), null, null, Estado.VACIO, null), a.combate(2, 1));
        assertEquals(Optional.empty(), a.combate(2, 1).ganador());
        assertEquals(new Combate<>(id(2, 2), "L5", "L8", Estado.LISTO, null), a.combate(2, 2));
        assertEquals(new Combate<>(id(3, 1), null, null, Estado.PENDIENTE, null), a.combate(3, 1));

        r.put(id(2, 2), AZUL);
        Avance<String> fin = calcular(8, r);
        assertEquals(new Combate<>(id(3, 1), null, "L8", Estado.WO, woSistema(Ganador.AZUL)), fin.combate(3, 1));
        assertEquals(Optional.of("L8"), fin.campeon());
        assertEquals(List.of("L5"), fin.perdedoresSemifinal());
    }

    @Test
    void llaveDe8TodosDwoNoDaCampeon() {
        Map<IdCombate, ResultadoCombate> r = new HashMap<>();
        for (int p = 1; p <= 4; p++) {
            r.put(id(1, p), DWO);
        }
        Avance<String> a = calcular(8, r);
        assertEquals(Estado.VACIO, a.combate(2, 1).estado());
        assertEquals(Estado.VACIO, a.combate(2, 2).estado());
        assertEquals(Estado.VACIO, a.combate(3, 1).estado());
        assertEquals(Optional.empty(), a.campeon());
        assertEquals(List.of(), a.listos());
        assertEquals(List.of(), a.perdedoresSemifinal());
    }

    @Test
    void llaveDe8EnLaFinalConDwoNoHayCampeon() {
        Map<IdCombate, ResultadoCombate> r = new HashMap<>();
        for (int p = 1; p <= 4; p++) {
            r.put(id(1, p), ROJA);
        }
        r.put(id(2, 1), ROJA);
        r.put(id(2, 2), ROJA);
        r.put(id(3, 1), DWO);
        Avance<String> a = calcular(8, r);
        assertEquals(new Combate<>(id(3, 1), "L1", "L5", Estado.DECIDIDO, DWO), a.combate(3, 1));
        assertEquals(Optional.empty(), a.campeon());
        assertEquals(List.of("L3", "L7"), a.perdedoresSemifinal());
    }

    // --- llave de 23 ---

    /** Resuelve la llave con Roja en cada combate listo hasta que no quede ninguno. */
    private static Avance<String> todoRoja(int n, Map<IdCombate, ResultadoCombate> r) {
        Avance<String> a = calcular(n, r);
        while (!a.listos().isEmpty()) {
            for (Combate<String> c : a.listos()) {
                r.put(c.id(), ROJA);
            }
            a = calcular(n, r);
        }
        return a;
    }

    @Test
    void llaveDe23DescansosYCampeon() {
        Avance<String> inicio = calcular(23, Map.of());
        assertEquals(5, inicio.rondas());
        assertEquals("Dieciseisavos", inicio.ronda(1).nombre());
        assertEquals(31, inicio.combates().size());
        assertEquals(9, inicio.combates().stream().filter(c -> c.estado() == Estado.DESCANSO).count());
        // 7 cruces de la ronda 1 y, como los lugares 22 y 23 descansan juntos, ya se sabe un combate de la ronda 2.
        assertEquals(8, inicio.listos().size());
        assertEquals(7, inicio.listos().stream().filter(c -> c.id().ronda() == 1).count());
        assertEquals(new Combate<>(id(2, 8), "L22", "L23", Estado.LISTO, null), inicio.combate(2, 8));

        Map<IdCombate, ResultadoCombate> r = new HashMap<>();
        Avance<String> fin = todoRoja(23, r);
        assertEquals(22, r.size());
        assertEquals(Optional.of("L1"), fin.campeon());
        assertEquals(2, fin.perdedoresSemifinal().size());
    }

    @Test
    void llaveDe23ConDwoArribaElDescansoGanaPorWo() {
        Map<IdCombate, ResultadoCombate> r = new HashMap<>();
        r.put(id(1, 1), DWO);
        Avance<String> a = calcular(23, r);
        assertEquals(new Combate<>(id(2, 1), null, "L3", Estado.WO, woSistema(Ganador.AZUL)), a.combate(2, 1));
        Avance<String> fin = todoRoja(23, r);
        assertEquals(Optional.of("L3"), fin.campeon());
    }

    // --- llaves pequeñas ---

    @Test
    void llaveDe1SinCombatesConCampeon() {
        Avance<String> a = calcular(1, Map.of());
        assertEquals(0, a.rondas());
        assertEquals(List.of(), a.combates());
        assertEquals(Optional.of("L1"), a.campeon());
        assertEquals(List.of(), a.perdedoresSemifinal());
    }

    @Test
    void llaveDe2EsUnaFinal() {
        Avance<String> a = calcular(2, Map.of(id(1, 1), AZUL));
        assertEquals("Final", a.ronda(1).nombre());
        assertEquals(Optional.of("L2"), a.campeon());
        assertEquals(List.of(), a.perdedoresSemifinal());
    }

    // --- criterio 5 ---

    @Test
    void unResultadoParaUnCombateSinSusDosEsquinasSeRechaza() {
        assertThrows(IllegalArgumentException.class, () -> calcular(3, Map.of(id(2, 1), ROJA)));
        assertThrows(IllegalArgumentException.class, () -> calcular(3, Map.of(id(1, 2), ROJA)));
        assertThrows(IllegalArgumentException.class, () -> calcular(3, Map.of(id(1, 1), DWO, id(2, 1), ROJA)));
        assertThrows(IllegalArgumentException.class, () -> calcular(3, Map.of(id(3, 1), ROJA)));
        assertThrows(IllegalArgumentException.class, () -> calcular(3, Map.of(id(1, 3), ROJA)));
        assertThrows(IllegalArgumentException.class, () -> calcular(8, Map.of(id(1, 1), DWO, id(1, 2), DWO,
                id(2, 1), ROJA)));
    }

    @Test
    void laLlaveDebeSerLaDelAcomodo() {
        assertThrows(IllegalArgumentException.class, () -> Avance.calcular(Llave.para(4), acomodo(3), Map.of()));
    }

    @Test
    void idDeCombateFueraDeRangoSeRechaza() {
        assertThrows(IllegalArgumentException.class, () -> new IdCombate(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new IdCombate(1, 0));
        Avance<String> a = calcular(3, Map.of());
        assertThrows(IllegalArgumentException.class, () -> a.combate(2, 2));
        assertThrows(IllegalArgumentException.class, () -> a.ronda(3));
    }

    @Test
    void calcularDosVecesConLoMismoDaLoMismo() {
        Map<IdCombate, ResultadoCombate> r = new HashMap<>();
        r.put(id(1, 1), ROJA);
        r.put(id(2, 2), DWO);
        Avance<String> a = calcular(5, r);
        Avance<String> b = calcular(5, new HashMap<>(r));
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertEquals(a.combates(), b.combates());
        assertEquals(a.campeon(), b.campeon());
    }

    // --- llave de asientos (DSK-130) ---

    @Test
    void enUnCruceVacioNadiePasaYSuRivalAvanzaPorWo() {
        Llave llave = Llave.deAsientos(4, List.of(1, 2));
        Avance<String> a = Avance.calcular(llave, new Acomodo<>(1L, List.of("A", "B")), Map.of(id(1, 1), ROJA));
        assertEquals(Estado.VACIO, a.combate(1, 2).estado());
        assertEquals(Estado.WO, a.combate(2, 1).estado());
        assertEquals(Optional.of("A"), a.campeon());
    }

    @Test
    void siSoloQuedaUnoEnLaLlaveEsCampeonSinPelear() {
        Avance<String> a = Avance.calcular(Llave.deAsientos(4, List.of(4)), new Acomodo<>(1L, List.of("D")), Map.of());
        assertEquals(Optional.of("D"), a.campeon());
        assertEquals(List.of(), a.listos());
    }
}
