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

/** DSK-084: el avance de una división (combates por ronda) y el avance del evento (una fila por división). */
class ReporteAvanceTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-20T22:15:00Z"),
            ZoneId.of("America/Mexico_City"));

    private static ReporteAvance.Division conCampeon() {
        return new ReporteAvance.Division("Juvenil · 54 kg", "Final", "Inscrita 1", 5, 0, 1, 1, 0);
    }

    /** Un combate jugado y uno pendiente: el avance los lista en su ronda, con el resultado de cada uno. */
    private static ReporteAvance avanceConCampeon() {
        var combates = List.of(
                new ReporteLlave.Renglon(1, 1, "Inscrita 1", "Inscrita 2", "Gana Roja · WP 3:2"),
                new ReporteLlave.Renglon(1, 2, "Inscrita 3", "Inscrita 4", "Gana Azul · WO"),
                new ReporteLlave.Renglon(2, 1, "Inscrita 1", "Inscrita 3", "Gana Roja · DWO"));
        return new ReporteAvance("Evento de prueba", "Juvenil · 54 kg", "20/12/2026", combates, "Inscrita 1");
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

    private static List<List<String>> filas(byte[] xlsx) throws Exception {
        var out = new ArrayList<List<String>>();
        try (var wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            for (var fila : wb.getFirstSheet().read()) {
                var celdas = new ArrayList<String>();
                for (int c = 0; c < fila.getCellCount(); c++) {
                    celdas.add(fila.getCellText(c));
                }
                out.add(celdas);
            }
        }
        return out;
    }

    @Test
    void elAvanceDeUnaDivisionListaSusCombatesConSuResultado() throws Exception {
        var t = texto(avanceConCampeon().pdf(RELOJ));
        assertTrue(t.contains("Gana Roja"), "el ganador explícito sale: " + t);
        assertTrue(t.contains("WP 3:2"), "el método y la decisión salen: " + t);
        assertTrue(t.contains("Gana Azul"), "el WO sale: " + t);
        assertTrue(t.contains("DWO"), "el DWO sale: " + t);
    }

    @Test
    void elAvanceDeUnaDivisionSaleEnExcelConSuResultadoYSuCampeon() throws Exception {
        var todo = filas(avanceConCampeon().xlsx()).toString();
        assertTrue(todo.contains("Gana Roja · WP 3:2"), "el resultado sale en el Excel: " + todo);
        assertTrue(todo.contains("Inscrita 1"), "el campeón sale en el Excel: " + todo);
    }

    @Test
    void elAvanceDeUnaDivisionConCampeonLoDice() throws Exception {
        var t = texto(avanceConCampeon().pdf(RELOJ));
        assertTrue(t.contains("Campeón: Inscrita 1"), "el campeón sale: " + t);
        assertTrue(!t.contains("En curso"), "con campeón no dice «En curso»: " + t);
    }

    @Test
    void elAvanceDeUnaDivisionSinCampeonDiceEnCurso() throws Exception {
        var sinCampeon = new ReporteAvance("Evento de prueba", "Juvenil · 54 kg", "20/12/2026",
                avanceConCampeon().combates(), null);
        var t = texto(sinCampeon.pdf(RELOJ));
        assertTrue(t.contains("En curso"), "sin campeón dice «En curso»: " + t);
    }

    @Test
    void elAvanceDelEventoDaDosFilasConSuRonda() throws Exception {
        var evento = new ReporteAvance.Evento("Evento de prueba", "20/12/2026", List.of(
                conCampeon(),
                new ReporteAvance.Division("Femenil · 60 kg", "Cuartos", null, 2, 0, 0, 0, 0)));
        var rows = filas(evento.xlsx());
        var juvenil = rows.stream().filter(r -> !r.isEmpty() && r.get(0).equals("Juvenil · 54 kg")).findFirst();
        var femenil = rows.stream().filter(r -> !r.isEmpty() && r.get(0).equals("Femenil · 60 kg")).findFirst();
        assertTrue(juvenil.isPresent(), "una fila para la división juvenil: " + rows);
        assertTrue(femenil.isPresent(), "una fila para la división femenil: " + rows);
        assertEquals("Final", juvenil.get().get(1), "la ronda de la juvenil");
        assertEquals("Inscrita 1", juvenil.get().get(2), "el campeón de la juvenil");
        assertEquals("Cuartos", femenil.get().get(1), "la ronda de la femenil");
        assertEquals("En curso", femenil.get().get(2), "sin campeón dice «En curso»");
    }

    @Test
    void elAvanceDelEventoSumaLosTotales() throws Exception {
        var evento = new ReporteAvance.Evento("Evento de prueba", "20/12/2026", List.of(
                conCampeon(),
                new ReporteAvance.Division("Femenil · 60 kg", "Cuartos", null, 2, 1, 0, 0, 1)));
        var total = filas(evento.xlsx()).stream()
                .filter(r -> !r.isEmpty() && r.get(0).equals("Total")).findFirst().orElseThrow();
        assertEquals("7", total.get(3), "combates jugados: 5 + 2");
        assertEquals("1", total.get(4), "en vivo");
        assertEquals("1", total.get(5), "en papel");
        assertEquals("1", total.get(6), "WO");
        assertEquals("1", total.get(7), "DWO");
    }
}
