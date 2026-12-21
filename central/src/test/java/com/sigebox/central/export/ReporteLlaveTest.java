package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/** DSK-084: la llave de una división sale en PDF (una hoja horizontal hasta 32, dos para 64) y en Excel. */
class ReporteLlaveTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-20T22:15:00Z"),
            ZoneId.of("America/Mexico_City"));

    /** Una llave de {@code n} inscritos con todos sus combates por pelear, en el orden de la ronda. */
    private static ReporteLlave sinSortear(int n) {
        return new ReporteLlave("Evento de prueba", "Femenil · Sub 15 · 54 kg", "20/12/2026", n,
                combates(n, null), null);
    }

    /** Los combates de {@code n} inscritos: ronda r tiene {@code tamano / 2^r} combates. */
    private static List<ReporteLlave.Renglon> combates(int n, String resultadoPrimero) {
        int tamano = ReporteLlave.tamanoDe(n);
        var out = new ArrayList<ReporteLlave.Renglon>();
        int ronda = 1;
        for (int cuantos = tamano / 2; cuantos >= 1; cuantos /= 2, ronda++) {
            for (int p = 1; p <= cuantos; p++) {
                boolean primero = out.isEmpty();
                out.add(new ReporteLlave.Renglon(ronda, p, "Inscrita " + (out.size() * 2 + 1),
                        "Inscrita " + (out.size() * 2 + 2), primero && resultadoPrimero != null
                                ? resultadoPrimero : "Por pelear"));
            }
        }
        return out;
    }

    private static String texto(byte[] pdf) throws Exception {
        var reader = new PdfReader(pdf);
        var sb = new StringBuilder();
        var ext = new PdfTextExtractor(reader);
        for (int p = 1; p <= reader.getNumberOfPages(); p++) {
            sb.append(ext.getTextFromPage(p)).append('\n');
        }
        return sb.toString();
    }

    @Test
    void unaLlaveSinSortearSaleEnUnaHojaHorizontal() throws Exception {
        var pdf = sinSortear(4).pdf(RELOJ);
        var reader = new PdfReader(pdf);
        assertEquals(1, reader.getNumberOfPages(), "una hoja para 4 inscritos");
        var caja = reader.getPageSizeWithRotation(1);
        assertTrue(caja.getWidth() > caja.getHeight(), "hoja horizontal");
    }

    @Test
    void unaLlaveDe32CabeEnUnaHoja() throws Exception {
        var reader = new PdfReader(sinSortear(32).pdf(RELOJ));
        assertEquals(1, reader.getNumberOfPages(), "32 inscritos caben en una hoja");
    }

    @Test
    void unaLlaveDe64SaleEnDosHojas() throws Exception {
        var reader = new PdfReader(sinSortear(64).pdf(RELOJ));
        assertEquals(2, reader.getNumberOfPages(), "64 inscritos salen en dos hojas");
    }

    @Test
    void laLlaveConResultadosYCampeonSaleEnElPdf() throws Exception {
        var r = new ReporteLlave("Evento de prueba", "Femenil · Sub 15 · 54 kg", "20/12/2026", 4,
                combates(4, "Gana Roja · WP 3:2"), "Inscrita 1");
        var t = texto(r.pdf(RELOJ));
        assertTrue(t.contains("Gana Roja"), "el ganador del combate sale: " + t);
        assertTrue(t.contains("WP 3:2"), "el método y la decisión salen: " + t);
        assertTrue(t.contains("Campeón: Inscrita 1"), "el campeón sale: " + t);
    }

    @Test
    void laLlaveSinCampeonDiceEnCurso() throws Exception {
        var t = texto(sinSortear(4).pdf(RELOJ));
        assertTrue(t.contains("En curso"), "sin campeón la llave dice «En curso»: " + t);
    }

    @Test
    void elExcelTraeLaLlaveConSusResultadosYElCampeon() throws Exception {
        var r = new ReporteLlave("Evento de prueba", "Femenil · Sub 15 · 54 kg", "20/12/2026", 4,
                combates(4, "Gana Roja · WP 3:2"), "Inscrita 1");
        try (var wb = new ReadableWorkbook(new ByteArrayInputStream(r.xlsx()))) {
            var ws = wb.getFirstSheet();
            var todo = new StringBuilder();
            for (var fila : ws.read()) {
                for (int c = 0; c < fila.getCellCount(); c++) {
                    todo.append(fila.getCellText(c)).append(" | ");
                }
                todo.append('\n');
            }
            assertTrue(todo.toString().contains("Gana Roja · WP 3:2"), "el resultado sale en el Excel: " + todo);
            assertTrue(todo.toString().contains("Inscrita 1"), "el campeón sale en el Excel: " + todo);
        }
    }
}
