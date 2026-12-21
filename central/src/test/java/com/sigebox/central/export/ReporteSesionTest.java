package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/**
 * DSK-083: el reporte de una sesión (spec 011 §F.1), compacto, en PDF con la hoja membretada y en Excel. No calcula
 * nada: cada fila trae el resultado tal como lo guardó la central. Datos inventados.
 */
class ReporteSesionTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-20T22:15:00Z"),
            ZoneId.of("America/Mexico_City"));

    private static ResultadoCombate wp(Ganador g, int a, int b, Origen o) {
        return new ResultadoCombate(g, Metodo.WP, null, new Votos(a, b), o);
    }

    private static ResultadoCombate wo(Ganador g) {
        return new ResultadoCombate(g, Metodo.WO, null, null, Origen.SISTEMA);
    }

    private static final ResultadoCombate DWO = new ResultadoCombate(Ganador.NINGUNO, Metodo.DWO, null, null,
            Origen.PAPEL);

    /** Una sesión de 16 combates como la de referencia: 8 WO/DWO, 7 WP y 1 RSC. Nombres y clubes inventados. */
    static ReporteSesion dieciseis() {
        var resultados = List.of(
                wo(Ganador.ROJA), wo(Ganador.AZUL), DWO, wp(Ganador.ROJA, 5, 0, Origen.SISTEMA),
                wp(Ganador.AZUL, 3, 2, Origen.PAPEL), wo(Ganador.ROJA), new ResultadoCombate(Ganador.AZUL, Metodo.RSC,
                        2, null, Origen.PAPEL),
                wp(Ganador.ROJA, 4, 1, Origen.SISTEMA), wo(Ganador.AZUL), DWO, wp(Ganador.AZUL, 5, 0, Origen.SISTEMA),
                wp(Ganador.ROJA, 3, 2, Origen.PAPEL), wo(Ganador.ROJA), wp(Ganador.AZUL, 4, 1, Origen.SISTEMA),
                wo(Ganador.AZUL), wp(Ganador.ROJA, 5, 0, Origen.SISTEMA));
        var divisiones = List.of("Femenil · Sub 15 · 54 kg", "Varonil · Sub 17 · 60 kg",
                "Varonil · Élite · 75 kg", "Femenil · Juvenil · 57 kg");
        var filas = new ArrayList<ReporteSesion.Fila>();
        for (int i = 0; i < 16; i++) {
            filas.add(new ReporteSesion.Fila(i + 1, 41 + i, divisiones.get(i % 4),
                    "Rojo Inventado Apellidolargo " + (i + 1), "Club Ficticio Norte de la Sierra " + (i % 5),
                    "Azul Inventado Segundoapellido " + (i + 1), "Gimnasio Imaginario Sur " + (i % 3),
                    null, resultados.get(i)));
        }
        return new ReporteSesion("Copa Inventada de Invierno", 5, "20/12/2026 16:15", filas);
    }

    private static String texto(byte[] pdf) throws Exception {
        var reader = new PdfReader(pdf);
        var out = new StringBuilder();
        var ext = new PdfTextExtractor(reader);
        for (int p = 1; p <= reader.getNumberOfPages(); p++) {
            out.append(ext.getTextFromPage(p)).append('\n');
        }
        reader.close();
        return out.toString();
    }

    @Test
    void elPdfTraeEncabezadoYUnaFilaPorCombateConGanadorMetodoYDecision() throws Exception {
        var pdf = dieciseis().pdf(RELOJ);
        var t = texto(pdf);
        assertTrue(t.contains("Box Central"), "hoja membretada: " + t);
        assertTrue(t.contains("Copa Inventada de Invierno"), "evento: " + t);
        assertTrue(t.contains("Sesión 5"), "sesión: " + t);
        assertTrue(t.contains("20/12/2026 16:15"), "fecha y hora: " + t);
        for (var h : List.of("Orden", "Pelea", "División", "Roja", "Azul", "Ganador", "Método", "Decisión")) {
            assertTrue(t.contains(h), "falta la columna " + h + ": " + t);
        }
        for (int i = 1; i <= 16; i++) {
            assertTrue(t.contains("Rojo Inventado Apellidolargo " + i), "falta la roja " + i);
            assertTrue(t.contains("Azul Inventado Segundoapellido " + i), "falta la azul " + i);
            assertTrue(t.contains(String.valueOf(40 + i)), "falta la pelea " + (40 + i));
        }
        assertTrue(t.contains("Club Ficticio Norte de la Sierra 0"), "club de la roja: " + t);
        assertTrue(t.contains("Gimnasio Imaginario Sur 2"), "club de la azul: " + t);
        assertTrue(t.contains("Varonil · Élite · 75 kg"), "división: " + t);
        // Decisión: la votación de un WP y el round de un RSC.
        assertTrue(t.contains("5:0") && t.contains("3:2") && t.contains("4:1"), t);
        assertTrue(t.contains("R2"), "round del RSC: " + t);
        assertTrue(t.contains("nadie avanza"), "DWO: " + t);
        // El ganador, con su nombre: la 4 la ganó la roja por WP 5:0.
        var fila4 = ReporteSesion.ganador(dieciseis().filas().get(3));
        assertEquals("Rojo Inventado Apellidolargo 4", fila4);
        // Los totales de los jueces se omiten: no hay puntajes como 30-27.
        assertFalse(t.matches("(?s).*\\b\\d{2}-\\d{2}\\b.*"), "sin totales de jueces: " + t);
    }

    @Test
    void unaSesionDeDieciseisCombatesCabeEnDosHojasCarta() throws Exception {
        var reader = new PdfReader(dieciseis().pdf(RELOJ));
        try {
            assertTrue(reader.getNumberOfPages() <= 2, "páginas: " + reader.getNumberOfPages());
            var hoja = reader.getPageSizeWithRotation(1);
            float corto = Math.min(hoja.getWidth(), hoja.getHeight());
            float largo = Math.max(hoja.getWidth(), hoja.getHeight());
            assertEquals(612f, corto, 1f, "hoja carta (8.5 in)");
            assertEquals(792f, largo, 1f, "hoja carta (11 in)");
        } finally {
            reader.close();
        }
    }

    @Test
    void traeLeyendaDeSiglasYMarcaPapelEnLosCapturados() throws Exception {
        var r = dieciseis();
        var t = texto(r.pdf(RELOJ));
        for (var sigla : List.of("WP", "RSC", "KO", "WO", "DWO", "DSQ", "ABD", "Rn")) {
            assertTrue(t.contains(sigla + " "), "falta la sigla " + sigla + " en la leyenda: " + t);
        }
        assertTrue(t.contains("Decisión por puntos"), t);
        assertTrue(t.contains("Descalificación") && t.contains("Abandono"), t);
        // 5 resultados capturados desde papel (2 DWO, 2 WP y el RSC), cada uno con su marca.
        long papel = r.filas().stream().filter(f -> f.resultado() != null
                && f.resultado().origen() == Origen.PAPEL).count();
        assertEquals(5, papel);
        assertEquals(papel + 1, t.split("papel", -1).length - 1, "una marca por captura y la de la leyenda: " + t);
        assertEquals("R2 · papel", ReporteSesion.decision(r.filas().get(6)));
        assertEquals("5:0", ReporteSesion.decision(r.filas().get(3)));
    }

    @Test
    void elExcelTraeLosMismosDatosEnUnaHojaConEncabezados() throws Exception {
        var r = dieciseis();
        try (var wb = new ReadableWorkbook(new ByteArrayInputStream(r.xlsx()))) {
            var hojas = wb.getSheets().toList();
            assertEquals(1, hojas.size(), "una sola hoja");
            assertEquals("Sesión 5", hojas.get(0).getName());
            List<Row> rows = hojas.get(0).read();
            assertEquals("Copa Inventada de Invierno", celda(rows, "Evento", 1));
            assertEquals("5", celda(rows, "Sesión", 1));
            assertEquals("20/12/2026 16:15", celda(rows, "Fecha y hora", 1));
            int head = fila(rows, "Orden");
            var encabezados = new ArrayList<String>();
            rows.get(head).forEach(c -> encabezados.add(c == null ? "" : c.getText()));
            assertEquals(List.of("Orden", "Pelea", "División", "Roja", "Club roja", "Azul", "Club azul", "Ganador",
                    "Esquina ganadora", "Método", "Decisión", "Papel"), encabezados);
            for (int i = 0; i < 16; i++) {
                var row = rows.get(head + 1 + i);
                var f = r.filas().get(i);
                assertEquals(String.valueOf(i + 1), row.getCellText(0));
                assertEquals(String.valueOf(41 + i), row.getCellText(1));
                assertEquals(f.division(), row.getCellText(2));
                assertEquals(f.roja(), row.getCellText(3));
                assertEquals(f.clubRoja(), row.getCellText(4));
                assertEquals(f.azul(), row.getCellText(5));
                assertEquals(f.clubAzul(), row.getCellText(6));
                assertEquals(ReporteSesion.ganador(f), row.getCellText(7));
                assertEquals(f.resultado().metodo().name(), row.getCellText(9));
                assertEquals(f.resultado().origen() == Origen.PAPEL ? "papel" : "", row.getCellText(11));
            }
            var rsc = rows.get(head + 7);
            assertEquals("Azul", rsc.getCellText(8));
            assertEquals("R2", rsc.getCellText(10));
            var dwo = rows.get(head + 3);
            assertEquals("", dwo.getCellText(7));
            assertEquals("Ninguno", dwo.getCellText(8));
            assertEquals("nadie avanza", dwo.getCellText(10));
        }
    }

    @Test
    void unaPeleaSinResultadoDiceSuEstadoYNoInventaGanador() throws Exception {
        var filas = List.of(
                new ReporteSesion.Fila(1, 7, "Femenil · Sub 15 · 54 kg", "Ana Ficticia", "Club Norte",
                        "Berta Ficticia", "Club Sur", ReporteSesion.Pendiente.EN_VIVO, null),
                new ReporteSesion.Fila(2, 8, "Femenil · Sub 15 · 54 kg", "Carla Ficticia", "Club Este",
                        "Dora Ficticia", "Club Oeste", ReporteSesion.Pendiente.POR_PELEAR, null));
        var r = new ReporteSesion("Copa Inventada", 1, "20/12/2026 16:15", filas);
        var t = texto(r.pdf(RELOJ));
        assertTrue(t.contains("En vivo"), t);
        assertTrue(t.contains("Por pelear"), t);
        assertEquals("", ReporteSesion.ganador(filas.get(0)));
        assertEquals("", ReporteSesion.decision(filas.get(1)));
    }

    @Test
    void seArmaDeLaSesionDelServicioConDivisionNombresYClubes() {
        var division = new TorneoService.Division(3, "VARONIL", "SUB 17", "60", "VARONIL · SUB 17 · 60 kg", 1, 4,
                true);
        var roja = new SesionService.Esquina(10, "Elio Ficticio", "Club Norte");
        var azul = new SesionService.Esquina(11, "Fito Ficticio", null);
        var conResultado = new SesionService.PeleaSesion(1, 2, 1, 12, division, 2, roja, azul,
                Avance.Estado.DECIDIDO, wp(Ganador.AZUL, 3, 2, Origen.PAPEL), null, false, false);
        var enVivo = new SesionService.PeleaSesion(2, 2, 2, 13, division, 2, roja, azul, Avance.Estado.LISTO,
                null, "p-13", true, false);
        var sesion = new SesionService.Sesion(2, List.of(conResultado, enVivo), 1);
        var r = ReporteSesion.de("Copa Inventada", "20/12/2026 16:15", sesion);
        assertEquals(2, r.sesion());
        assertEquals(2, r.filas().size());
        var f = r.filas().get(0);
        assertEquals(1, f.orden());
        assertEquals(12, f.pelea());
        assertEquals("Varonil · Sub 17 · 60 kg", f.division());
        assertEquals("Elio Ficticio", f.roja());
        assertEquals("Club Norte", f.clubRoja());
        assertEquals("", f.clubAzul());
        assertEquals("Fito Ficticio", ReporteSesion.ganador(f));
        assertEquals(ReporteSesion.Pendiente.EN_VIVO, r.filas().get(1).pendiente());
        assertEquals("sesion-2-copa-inventada", r.nombreArchivo());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void escribeElReporteDeEjemploParaRevisarlo() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var r = dieciseis();
        Files.write(out.resolve("reporte-sesion.pdf"), r.pdf(RELOJ));
        Files.write(out.resolve("reporte-sesion.xlsx"), r.xlsx());
    }

    private static int fila(List<Row> rows, String primera) {
        for (int i = 0; i < rows.size(); i++) {
            if (primera.equals(rows.get(i).getCellText(0))) {
                return i;
            }
        }
        throw new AssertionError("sin fila " + primera);
    }

    private static String celda(List<Row> rows, String primera, int col) {
        return rows.get(fila(rows, primera)).getCellText(col);
    }
}
