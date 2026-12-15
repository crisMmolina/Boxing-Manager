package com.sigebox.core.scoring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.core.model.EleccionDesempate;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.Ganador;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Resultado;
import com.sigebox.core.model.TipoDecision;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * CORE-010 (spec 010, ADR 0006, decisiones de cris del 2026-12-14): el desempate se pide solo cuando la suma de los
 * totales de todos los jueces empata; gana la mayoría de las elecciones; con elecciones divididas a la mitad decide la
 * central. Casos calculados a mano.
 */
class DesempateTest {

    private static final Resultado.Conteo CONTEO = new Resultado.Conteo(9, 0, 0, 0);

    private static Resultado.TotalJuez juez(int n, int rojo, int azul) {
        Ganador g = rojo > azul ? Ganador.ROJA : azul > rojo ? Ganador.AZUL : Ganador.EMPATE;
        return new Resultado.TotalJuez(n, "Juez " + n, rojo, azul, g);
    }

    private static Resultado porTarjetas(Ganador ganador, TipoDecision tipo, Resultado.TotalJuez... totales) {
        return new Resultado("P1", Arrays.asList(totales), ganador, tipo, null, CONTEO);
    }

    /** 3 jueces: 30–27, 27–30 y 28–28. Suma Roja 85, Azul 85: la suma empata. Fallo de core: empate dividido. */
    private static Resultado sumaEmpatada3() {
        return porTarjetas(Ganador.EMPATE, TipoDecision.DIVIDIDA, juez(1, 30, 27), juez(2, 27, 30), juez(3, 28, 28));
    }

    /** 4 jueces: 30–27, 27–30, 29–28 y 28–29. Suma 114–114. */
    private static Resultado sumaEmpatada4() {
        return porTarjetas(Ganador.EMPATE, TipoDecision.DIVIDIDA, juez(1, 30, 27), juez(2, 27, 30), juez(3, 29, 28),
                juez(4, 28, 29));
    }

    private static EleccionDesempate elige(int juez, Esquina e) {
        return new EleccionDesempate(juez, e, false);
    }

    @Test
    void seRequiereCuandoLaSumaTotalEmpata() {
        assertTrue(Desempate.requerido(sumaEmpatada3()));
    }

    @Test
    void laSumaEmpataAunqueLaMayoriaDeJuecesDeGanador() {
        // 29–28, 29–28 y 26–30: dos jueces dan Roja, pero la suma es 84–86. Y 30–28, 30–28, 26–30: suma 86–86.
        assertFalse(Desempate.requerido(porTarjetas(Ganador.ROJA, TipoDecision.DIVIDIDA, juez(1, 29, 28),
                juez(2, 29, 28), juez(3, 26, 30))));
        assertTrue(Desempate.requerido(porTarjetas(Ganador.ROJA, TipoDecision.DIVIDIDA, juez(1, 30, 28),
                juez(2, 30, 28), juez(3, 26, 30))), "decisión 3 de cris: cuenta la suma, no el fallo por juez");
    }

    @Test
    void elEmpateDeUnSoloJuezNoBasta() {
        // 28–28, 30–27, 29–28: un juez empata, la suma es 87–83.
        assertFalse(Desempate.requerido(porTarjetas(Ganador.ROJA, TipoDecision.MAYORITARIA, juez(1, 28, 28),
                juez(2, 30, 27), juez(3, 29, 28))));
    }

    @Test
    void unaPeleaTerminadaPorMotivoNoSeDesempata() {
        var ko = new Resultado("P1", Arrays.asList(juez(1, 10, 10)), Ganador.ROJA, null, MotivoTerminacion.KO, CONTEO);
        assertFalse(Desempate.requerido(ko));
        var sinDecision = new Resultado("P1", Collections.emptyList(), Ganador.SIN_DECISION, null,
                MotivoTerminacion.SIN_DECISION, CONTEO);
        assertFalse(Desempate.requerido(sinDecision));
    }

    @Test
    void ganaLaMayoriaDeLasElecciones() {
        var v = Desempate.resolver(sumaEmpatada3(), Arrays.asList(elige(1, Esquina.ROJA), elige(2, Esquina.ROJA),
                elige(3, Esquina.AZUL)), null);
        assertTrue(v.requerido());
        assertTrue(v.listo());
        assertEquals(Ganador.ROJA, v.ganador());
        assertFalse(v.porCentral());
        assertEquals(2, v.votosRoja());
        assertEquals(1, v.votosAzul());
    }

    @Test
    void conMayoriaYaNoHaceFaltaElUltimoVoto() {
        var v = Desempate.resolver(sumaEmpatada3(), Arrays.asList(elige(1, Esquina.AZUL), elige(3, Esquina.AZUL)),
                null);
        assertTrue(v.listo());
        assertEquals(Ganador.AZUL, v.ganador());
    }

    @Test
    void mientrasFaltanVotosNoHayGanador() {
        var v = Desempate.resolver(sumaEmpatada3(), Arrays.asList(elige(1, Esquina.ROJA), elige(2, Esquina.AZUL)),
                null);
        assertFalse(v.listo());
        assertEquals(Ganador.EMPATE, v.ganador());
    }

    @Test
    void conEleccionesDivididasALaMitadDecideLaCentral() {
        var elecciones = Arrays.asList(elige(1, Esquina.ROJA), elige(2, Esquina.AZUL), elige(3, Esquina.ROJA),
                elige(4, Esquina.AZUL));
        var sinCentral = Desempate.resolver(sumaEmpatada4(), elecciones, null);
        assertFalse(sinCentral.listo(), "decisión 1 de cris: falta que decida la central");
        assertTrue(sinCentral.divididas());

        var conCentral = Desempate.resolver(sumaEmpatada4(), elecciones, Esquina.AZUL);
        assertTrue(conCentral.listo());
        assertEquals(Ganador.AZUL, conCentral.ganador());
        assertTrue(conCentral.porCentral());
    }

    @Test
    void laCentralNoDecideSiLasEleccionesNoEstanDivididas() {
        var v = Desempate.resolver(sumaEmpatada3(), Arrays.asList(elige(1, Esquina.ROJA), elige(2, Esquina.ROJA),
                elige(3, Esquina.AZUL)), Esquina.AZUL);
        assertEquals(Ganador.ROJA, v.ganador());
        assertFalse(v.porCentral());
    }

    @Test
    void unaEleccionCapturadaCuentaIgual() {
        var v = Desempate.resolver(sumaEmpatada3(), Arrays.asList(elige(1, Esquina.AZUL),
                new EleccionDesempate(2, Esquina.AZUL, true)), null);
        assertTrue(v.listo());
        assertEquals(Ganador.AZUL, v.ganador());
        assertEquals(1, v.capturadas());
    }

    @Test
    void sinDesempateRequeridoLasEleccionesNoCambianNada() {
        var base = porTarjetas(Ganador.ROJA, TipoDecision.MAYORITARIA, juez(1, 28, 28), juez(2, 30, 27),
                juez(3, 29, 28));
        var v = Desempate.resolver(base, Arrays.asList(elige(1, Esquina.AZUL), elige(2, Esquina.AZUL)), Esquina.AZUL);
        assertFalse(v.requerido());
        assertTrue(v.listo());
        assertEquals(Ganador.ROJA, v.ganador());
    }

    @Test
    void unJuezNoEligeDosVecesNiEligeQuienNoEsDeLaPelea() {
        assertThrows(IllegalArgumentException.class, () -> Desempate.resolver(sumaEmpatada3(),
                Arrays.asList(elige(1, Esquina.ROJA), elige(1, Esquina.AZUL)), null));
        assertThrows(IllegalArgumentException.class, () -> Desempate.resolver(sumaEmpatada3(),
                Arrays.asList(elige(7, Esquina.ROJA)), null));
        assertThrows(IllegalArgumentException.class, () -> new EleccionDesempate(1, null, false));
    }

    @Test
    void lasEleccionesSeGuardanSinModificarse() {
        List<EleccionDesempate> lista = Arrays.asList(elige(1, Esquina.ROJA), elige(2, Esquina.ROJA));
        var v = Desempate.resolver(sumaEmpatada3(), lista, null);
        assertEquals(lista, v.elecciones());
        assertThrows(UnsupportedOperationException.class, () -> v.elecciones().clear());
    }
}
