package com.sigebox.central.export;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

/**
 * El avance de una división (spec 011 §F.3): sus combates por ronda, con el resultado explícito de cada uno, y
 * el campeón o «En curso». Usa la misma tabla que la llave ({@link ReporteLlave}): lo que cambia es el título y
 * el pie.
 *
 * @param campeon el nombre del campeón, o {@code null} si todavía no lo hay
 */
public record ReporteAvance(String evento, String division, String fecha, List<ReporteLlave.Renglon> combates,
        String campeon) {

    /**
     * Una división en el avance del evento (spec 011 §F.4).
     *
     * @param ronda   en qué ronda va, p. ej. «Final» o «Cuartos»
     * @param campeon el campeón, o {@code null} si todavía no lo hay («En curso»)
     * @param jugados combates con resultado
     * @param enVivo  combates con resultado de pelea en vivo
     * @param papel   combates con resultado capturado de papel
     * @param wo      combates con WO
     * @param dwo     combates con DWO
     */
    public record Division(String nombre, String ronda, String campeon, int jugados, int enVivo, int papel, int wo,
            int dwo) {
    }

    /** El avance del evento: una fila por división y, al final, los totales (spec 011 §F.4). */
    public record Evento(String evento, String fecha, List<Division> divisiones) {

        static final String[] COLUMNAS = {"División", "Ronda", "Campeón", "Jugados", "En vivo", "En papel", "WO",
            "DWO"};
        static final float[] ANCHOS = {220, 110, 200, 60, 60, 70, 50, 50};

        public byte[] pdf(Clock reloj) {
            var bytes = new ByteArrayOutputStream();
            var hoja = new HojaMembretada("Avance del evento", evento, fecha,
                    LocalDateTime.now(reloj).format(GENERADO));
            float m = HojaMembretada.MARGIN;
            var doc = new Document(PageSize.LETTER.rotate(), m, m, m + HojaMembretada.HEADER_H,
                    m + HojaMembretada.FOOTER_H);
            var writer = PdfWriter.getInstance(doc, bytes);
            writer.setPageEvent(hoja);
            doc.addTitle("Avance del evento · " + evento);
            doc.addCreator("Box Central");
            doc.open();
            var nombre = new Paragraph(ExportService.pdfText(evento), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14));
            nombre.setSpacingAfter(8); // sin aire, la tabla se pega al nombre
            doc.add(nombre);
            var table = new PdfPTable(ANCHOS);
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            var bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, ReporteLlave.CUERPO);
            var normal = FontFactory.getFont(FontFactory.HELVETICA, ReporteLlave.CUERPO);
            for (var cabeza : COLUMNAS) {
                ReporteLlave.celda(table, new Phrase(cabeza, bold), true);
            }
            for (var d : divisiones) {
                for (var celda : cuerpo(d)) {
                    ReporteLlave.celda(table, new Phrase(ExportService.pdfText(celda), normal), false);
                }
            }
            var t = totales();
            for (var celda : t) {
                ReporteLlave.celda(table, new Phrase(ExportService.pdfText(celda), bold), false);
            }
            doc.add(table);
            doc.close();
            return bytes.toByteArray();
        }

        /** Los totales de la columna de combates: jugados, en vivo, en papel, WO y DWO. */
        private String[] totales() {
            return new String[] {"Total", "", "", String.valueOf(suma(Division::jugados)),
                String.valueOf(suma(Division::enVivo)), String.valueOf(suma(Division::papel)),
                String.valueOf(suma(Division::wo)), String.valueOf(suma(Division::dwo))};
        }

        private int suma(java.util.function.ToIntFunction<Division> campo) {
            return divisiones.stream().mapToInt(campo).sum();
        }

        private static String[] cuerpo(Division d) {
            return new String[] {d.nombre(), d.ronda(), d.campeon() == null ? "En curso" : d.campeon(),
                String.valueOf(d.jugados()), String.valueOf(d.enVivo()), String.valueOf(d.papel()),
                String.valueOf(d.wo()), String.valueOf(d.dwo())};
        }

        public byte[] xlsx() {
            var out = new ByteArrayOutputStream();
            try {
                var wb = new Workbook(out, "Box Central", "1.0");
                var ws = wb.newWorksheet("Avance");
                int desde = SvgLogo.enExcel(ws);
                ws.width(1, 24); // el nombre largo del evento no estira la columna «Ronda»
                ws.value(desde, 0, "Evento");
                ws.value(desde, 1, evento);
                ws.value(desde + 1, 0, "Fecha");
                ws.value(desde + 1, 1, fecha);
                int head = desde + 3;
                for (int c = 0; c < COLUMNAS.length; c++) {
                    ws.value(head, c, COLUMNAS[c]);
                }
                int fila = head + 1;
                for (var d : divisiones) {
                    escribir(ws, fila++, cuerpo(d));
                }
                escribir(ws, fila, totales());
                wb.finish();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return out.toByteArray();
        }

        private static void escribir(Worksheet ws, int fila, String[] celdas) {
            for (int c = 0; c < celdas.length; c++) {
                ws.value(fila, c, celdas[c]);
            }
        }

        private static final DateTimeFormatter GENERADO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    }

    /** El avance de la división: su tabla de combates por ronda y el campeón o «En curso» (spec 011 §F.3). */
    /** El Excel del avance de la división: sus datos y, debajo, un renglón por combate con su resultado. */
    public byte[] xlsx() {
        var out = new ByteArrayOutputStream();
        try {
            var wb = new Workbook(out, "Box Central", "1.0");
            var ws = wb.newWorksheet("Avance");
            String[][] arriba = {{"Evento", evento}, {"División", division}, {"Fecha", fecha},
                {"Combates", String.valueOf(combates.size())}, {"Campeón", campeon == null ? "En curso" : campeon}};
            int desde = SvgLogo.enExcel(ws);
            ws.width(0, 16);
            ws.width(1, 16);
            for (int i = 0; i < arriba.length; i++) {
                ws.value(desde + i, 0, arriba[i][0]);
                ws.value(desde + i, 1, arriba[i][1]);
            }
            int head = desde + arriba.length + 1;
            for (int c = 0; c < ReporteLlave.COLUMNAS.length; c++) {
                ws.value(head, c, ReporteLlave.COLUMNAS[c]);
            }
            for (int i = 0; i < combates.size(); i++) {
                var r = combates.get(i);
                int fila = head + 1 + i;
                ws.value(fila, 0, r.ronda());
                ws.value(fila, 1, r.posicion());
                ws.value(fila, 2, r.roja());
                ws.value(fila, 3, r.azul());
                ws.value(fila, 4, r.resultado());
            }
            wb.finish();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    public byte[] pdf(Clock reloj) {
        var bytes = new ByteArrayOutputStream();
        var hoja = new HojaMembretada("Avance de la división", division, fecha,
                LocalDateTime.now(reloj).format(Evento.GENERADO));
        float m = HojaMembretada.MARGIN;
        var doc = new Document(PageSize.LETTER.rotate(), m, m, m + HojaMembretada.HEADER_H,
                m + HojaMembretada.FOOTER_H);
        var writer = PdfWriter.getInstance(doc, bytes);
        writer.setPageEvent(hoja);
        doc.addTitle("Avance · " + division + " · " + evento);
        doc.addCreator("Box Central");
        doc.open();
        doc.add(new Paragraph(ExportService.pdfText(evento), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14)));
        var meta = new Paragraph(ExportService.pdfText(division + " · " + combates.size() + " combates"),
                FontFactory.getFont(FontFactory.HELVETICA, 9, HojaMembretada.MUTED));
        meta.setSpacingAfter(6);
        doc.add(meta);
        doc.add(ReporteLlave.tabla(combates));
        var pie = new Paragraph(ExportService.pdfText(campeon == null ? "En curso" : "Campeón: " + campeon),
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11));
        pie.setSpacingBefore(8);
        doc.add(pie);
        doc.close();
        return bytes.toByteArray();
    }
}
