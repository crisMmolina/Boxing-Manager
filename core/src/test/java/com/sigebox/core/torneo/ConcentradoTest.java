package com.sigebox.core.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Concentrado de inscritos: normalización, observaciones y divisiones (spec 011 §A). Todos los nombres son inventados. */
class ConcentradoTest {

    private static final String NBSP = "\u00A0";

    private static FilaConcentrado fila(int n, String nombre, String rama, String categoria, String peso) {
        return FilaConcentrado.cruda(n, nombre, "CLUB INVENTADO", rama, categoria, peso);
    }

    // ---- normalizar -------------------------------------------------------------------------------------------

    @Test
    void normalizarQuitaEspaciosDurosDoblesYDeLosBordes() {
        assertEquals("ZOILA PÉREZ ÑANDÚ",
                Concentrado.normalizar(NBSP + " zoila" + NBSP + NBSP + "pérez   ñandú " + NBSP));
        assertEquals("ÁÉÍÓÚ ÜÑ", Concentrado.normalizar("áéíóú\tüñ"));
        assertEquals("", Concentrado.normalizar(null));
        assertEquals("", Concentrado.normalizar(NBSP + "  "));
    }

    @Test
    void lasVariantesDeUnaCategoriaSeUnen() {
        assertEquals("SUB 15 (2012-2013)", Concentrado.normalizarCategoria("SUB 15 (2012-2013)"));
        assertEquals("SUB 15 (2012-2013)", Concentrado.normalizarCategoria(" SUB 15 (2012 - 2013)"));
        assertEquals("SUB 15 (2012-2013)", Concentrado.normalizarCategoria("sub" + NBSP + "15 ( 2012 -2013 )"));
    }

    @ParameterizedTest
    @CsvSource({
        "MAS 80 KG, +80",
        "mas 81 kg, +81",
        "mas de 90 kg, +90",
        "Más de 75 Kg., +75",
        "'+ 92', +92",
        "50, 50",
        "' 54 ', 54",
        "48.5, 48.5",
        "60 kg, 60",
        "pluma, PLUMA",
    })
    void elPesoQuedaEnUnaFormaUnica(String crudo, String esperado) {
        assertEquals(esperado, Concentrado.normalizarPeso(crudo));
    }

    // ---- observaciones ----------------------------------------------------------------------------------------

    @Test
    void unaFilaCompletaYReconocidaNoTieneObservaciones() {
        List<FilaConcentrado> revisadas = Concentrado.revisar(List.of(
                FilaConcentrado.cruda(7, " ana" + NBSP + "luz  fénix ", " club  norte ", "femenil", " SUB 15 (2012 - 2013)",
                        "mas de 90 kg")));
        assertEquals(new FilaConcentrado(7, "ANA LUZ FÉNIX", "CLUB NORTE", "FEMENIL", "SUB 15 (2012-2013)", "+90",
                Set.of()), revisadas.get(0));
        assertFalse(revisadas.get(0).apartada());
        assertEquals(new ClaveDivision("FEMENIL", "SUB 15 (2012-2013)", "+90"), revisadas.get(0).clave());
    }

    @Test
    void unaFilaSinNombreRamaCategoriaOPesoEsIncompletaYNoEntraEnDivisiones() {
        List<FilaConcentrado> filas = List.of(
                fila(1, "", "VARONIL", "SUB 17", "60"),
                fila(2, "BRUNO SOL", " ", "SUB 17", "60"),
                fila(3, "CIRO LUNA", "VARONIL", null, "60"),
                fila(4, "DARIO MAR", "VARONIL", "SUB 17", NBSP),
                fila(5, "ELIO RÍO", "VARONIL", "SUB 17", "60"));
        List<FilaConcentrado> revisadas = Concentrado.revisar(filas);
        for (int i = 0; i < 4; i++) {
            assertTrue(revisadas.get(i).observaciones().contains(Observacion.INCOMPLETA), "fila " + (i + 1));
            assertTrue(revisadas.get(i).apartada());
        }
        assertEquals(Set.of(), revisadas.get(4).observaciones());

        Map<ClaveDivision, List<FilaConcentrado>> divisiones = Concentrado.agrupar(filas);
        assertEquals(1, divisiones.size());
        List<FilaConcentrado> inscritos = divisiones.get(new ClaveDivision("VARONIL", "SUB 17", "60"));
        assertEquals(1, inscritos.size());
        assertEquals(5, inscritos.get(0).fila());
    }

    @Test
    void unaFilaIncompletaNoDaClave() {
        FilaConcentrado incompleta = Concentrado.revisar(List.of(fila(1, "", "VARONIL", "SUB 17", "60"))).get(0);
        assertThrows(IllegalStateException.class, incompleta::clave);
    }

    @Test
    void unNombreRepetidoEnElEventoSeMarcaEnTodasSusFilasYSigueEnSuDivision() {
        List<FilaConcentrado> filas = List.of(
                fila(1, "Fausto Nube", "VARONIL", "SUB 17", "60"),
                fila(2, "GINA ROCA", "FEMENIL", "SUB 15", "50"),
                fila(3, "fausto" + NBSP + "nube ", "VARONIL", "SUB 19", "64"));
        List<FilaConcentrado> revisadas = Concentrado.revisar(filas);
        assertEquals(Set.of(Observacion.REPETIDA), revisadas.get(0).observaciones());
        assertEquals(Set.of(), revisadas.get(1).observaciones());
        assertEquals(Set.of(Observacion.REPETIDA), revisadas.get(2).observaciones());
        assertFalse(revisadas.get(0).apartada());
        assertEquals(3, Concentrado.agrupar(filas).size());
    }

    @Test
    void unaRamaOPesoQueNoSeReconoceSeMarca() {
        List<FilaConcentrado> revisadas = Concentrado.revisar(List.of(
                fila(1, "HUGO PAZ", "MIXTO", "SUB 17", "60"),
                fila(2, "IRMA VID", "FEMENIL", "SUB 17", "pluma"),
                fila(3, "JUAN OLA", "Varonil", "SUB 17", "MAS 80 KG"),
                fila(4, "", "MIXTO", "SUB 17", "pluma")));
        assertEquals(Set.of(Observacion.NO_RECONOCIDA), revisadas.get(0).observaciones());
        assertEquals(Set.of(Observacion.NO_RECONOCIDA), revisadas.get(1).observaciones());
        assertEquals(Set.of(), revisadas.get(2).observaciones());
        assertEquals(EnumSet.of(Observacion.INCOMPLETA, Observacion.NO_RECONOCIDA), revisadas.get(3).observaciones());
    }

    @Test
    void revisarDosVecesDaLoMismo() {
        List<FilaConcentrado> una = Concentrado.revisar(List.of(
                fila(1, " kira  sal", "femenil", " SUB 15 (2012 - 2013)", "mas 81 kg"),
                fila(2, "KIRA SAL", "FEMENIL", "SUB 15", "48")));
        assertEquals(una, Concentrado.revisar(una));
    }

    // ---- agrupar ----------------------------------------------------------------------------------------------

    @Test
    void tresFilasConEspaciosDurosYVariantesDeCategoriaDanUnaSolaDivision() {
        List<FilaConcentrado> filas = List.of(
                fila(1, "LUIS" + NBSP + "MORA", "Varonil", "SUB 15 (2012-2013)", "54"),
                fila(2, "MARIO NIEVE", "VARONIL" + NBSP, " SUB 15 (2012 - 2013)", " 54"),
                fila(3, " NOE OCASO", "varonil", "SUB  15 (2012 -2013)", "54 kg"));
        Map<ClaveDivision, List<FilaConcentrado>> divisiones = Concentrado.agrupar(filas);
        assertEquals(List.of(new ClaveDivision("VARONIL", "SUB 15 (2012-2013)", "54")),
                new ArrayList<>(divisiones.keySet()));
        List<FilaConcentrado> inscritos = divisiones.values().iterator().next();
        assertEquals(List.of("LUIS MORA", "MARIO NIEVE", "NOE OCASO"), inscritos.stream().map(FilaConcentrado::nombre).toList());
    }

    @Test
    void ceroFilasDanCeroDivisiones() {
        assertTrue(Concentrado.agrupar(List.of()).isEmpty());
        assertTrue(Concentrado.revisar(List.of()).isEmpty());
    }

    @Test
    void unaFilaDaUnaDivisionDeUnSoloInscrito() {
        Map<ClaveDivision, List<FilaConcentrado>> divisiones =
                Concentrado.agrupar(List.of(fila(1, "OSCAR PINO", "VARONIL", "SUB 19", "+90")));
        assertEquals(1, divisiones.size());
        assertEquals(1, divisiones.get(new ClaveDivision("VARONIL", "SUB 19", "+90")).size());
    }

    @Test
    void cincoMilFilasConservanElOrdenDelArchivoYNoPierdenANadie() {
        List<FilaConcentrado> filas = generar(5_000);
        Map<ClaveDivision, List<FilaConcentrado>> divisiones = Concentrado.agrupar(filas);
        assertEquals(2 * 3 * 7 + 1, divisiones.size());
        assertEquals(5_000, divisiones.values().stream().mapToInt(List::size).sum());
        for (List<FilaConcentrado> inscritos : divisiones.values()) {
            for (int i = 1; i < inscritos.size(); i++) {
                assertTrue(inscritos.get(i - 1).fila() < inscritos.get(i).fila());
            }
        }
        assertEquals(1, divisiones.get(new ClaveDivision("FEMENIL", "SUB 13", "+100")).size());
    }

    @Test
    void quinientasFilasSeAgrupanEnMenosDeDosSegundos() {
        List<FilaConcentrado> filas = generar(500);
        long inicio = System.nanoTime();
        Map<ClaveDivision, List<FilaConcentrado>> divisiones = Concentrado.agrupar(filas);
        long ms = (System.nanoTime() - inicio) / 1_000_000;
        assertEquals(500, divisiones.values().stream().mapToInt(List::size).sum());
        assertTrue(ms <= 2_000, "tardó " + ms + " ms");
    }

    @Test
    void lasDivisionesSalenOrdenadasPorRamaCategoriaYPesoComoNumero() {
        List<FilaConcentrado> filas = List.of(
                fila(1, "P1", "VARONIL", "SUB 15", "+90"),
                fila(2, "P2", "VARONIL", "SUB 15", "100"),
                fila(3, "P3", "VARONIL", "SUB 15", "48"),
                fila(4, "P4", "FEMENIL", "SUB 17", "+81"),
                fila(5, "P5", "FEMENIL", "SUB 17", "+75"),
                fila(6, "P6", "FEMENIL", "SUB 15", "57"),
                fila(7, "P7", "VARONIL", "SUB 15", "48.5"),
                fila(8, "P8", "VARONIL", "SUB 15", "PLUMA"),
                fila(9, "P9", "VARONIL", "SUB 15", "9"));
        assertEquals(List.of(
                new ClaveDivision("FEMENIL", "SUB 15", "57"),
                new ClaveDivision("FEMENIL", "SUB 17", "+75"),
                new ClaveDivision("FEMENIL", "SUB 17", "+81"),
                new ClaveDivision("VARONIL", "SUB 15", "9"),
                new ClaveDivision("VARONIL", "SUB 15", "48"),
                new ClaveDivision("VARONIL", "SUB 15", "48.5"),
                new ClaveDivision("VARONIL", "SUB 15", "100"),
                new ClaveDivision("VARONIL", "SUB 15", "+90"),
                new ClaveDivision("VARONIL", "SUB 15", "PLUMA")),
                new ArrayList<>(Concentrado.agrupar(filas).keySet()));
    }

    @Test
    void laClaveNoAceptaNulos() {
        assertThrows(NullPointerException.class, () -> new ClaveDivision(null, "SUB 15", "50"));
        assertThrows(NullPointerException.class, () -> new ClaveDivision("FEMENIL", null, "50"));
        assertThrows(NullPointerException.class, () -> new ClaveDivision("FEMENIL", "SUB 15", null));
    }

    /** n filas inventadas en 2 ramas × 3 categorías × 7 pesos, más una división de un solo inscrito al final. */
    private static List<FilaConcentrado> generar(int n) {
        String[] ramas = {"FEMENIL", "VARONIL"};
        String[] categorias = {"SUB 13", "SUB 15 (2012 - 2013)", "SUB 17"};
        String[] pesos = {"44", "48", "52", "57", "63", "mas 70 kg", "100"};
        List<FilaConcentrado> filas = new ArrayList<>(n);
        for (int i = 0; i < n - 1; i++) {
            filas.add(fila(i + 1, "INSCRITO " + i, ramas[i % 2], categorias[(i / 2) % 3], pesos[(i / 6) % 7]));
        }
        filas.add(fila(n, "UNICO INSCRITO", "FEMENIL", "SUB 13", "mas de 100 kg"));
        return filas;
    }
}
