package com.sigebox.central.export;

import com.sigebox.core.torneo.Llave;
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
 * La llave de una división para PDF y Excel (DSK-084, spec 011 §F.2). Sale aunque no esté sorteada: los
 * combates sin resultado dicen «Por pelear». Es una tabla por combate, no el dibujo de la llave: cada fila
 * dice la ronda, el combate, quién peleó, quién ganó y cómo; al final, el campeón o «En curso».
 *
 * @param inscritos cuántos peleadores tiene la llave
 * @param combates  los combates de la llave, de la ronda 1 a la final
 * @param campeon   el nombre del campeón, o {@code null} si todavía no lo hay
 */
public record ReporteLlave(String evento, String division, String fecha, int inscritos, List<Renglon> combates,
        String campeon) {

    /** Con más combates que esto, la llave va a una segunda hoja (spec 011 §F.2: 64 inscritos = dos hojas). */
    static final int COMBATES_POR_HOJA = 32;

    static final Color HEAD = new Color(0xE8, 0xE6, 0xE1);
    static final float CUERPO = 8f;
    private static final DateTimeFormatter GENERADO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    static final String[] COLUMNAS = {"Ronda", "Combate", "Roja", "Azul", "Resultado"};
    static final float[] ANCHOS = {40, 60, 200, 200, 240};

    /**
     * Un combate de la llave.
     *
     * @param resultado «Gana Roja · WP 3:2», «Por pelear», «En vivo», «Sin ganador · DWO»
     */
    public record Renglon(int ronda, int posicion, String roja, String azul, String resultado) {
    }

    /** El tamaño de la llave de {@code n} inscritos: la siguiente potencia de dos (spec 011 §A). */
    public static int tamanoDe(int n) {
        return Llave.para(n).tamano();
    }

    /** Una hoja horizontal hasta 32 combates, dos para más (spec 011 §F.2). */
    public byte[] pdf(Clock reloj) {
        var bytes = new ByteArrayOutputStream();
        var hoja = new HojaMembretada("Llave de la división", division, fecha,
                LocalDateTime.now(reloj).format(GENERADO));
        float m = HojaMembretada.MARGIN;
        var doc = new Document(PageSize.LETTER.rotate(), m, m, m + HojaMembretada.HEADER_H,
                m + HojaMembretada.FOOTER_H);
        var writer = PdfWriter.getInstance(doc, bytes);
        writer.setPageEvent(hoja);
        doc.addTitle("Llave · " + division + " · " + evento);
        doc.addCreator("Box Central");
        doc.open();
        cuerpo(doc);
        doc.close();
        return bytes.toByteArray();
    }

    private void cuerpo(Document doc) {
        doc.add(new Paragraph(ExportService.pdfText(evento), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14)));
        var meta = new Paragraph(ExportService.pdfText(division + " · " + inscritos + " inscritos"),
                FontFactory.getFont(FontFactory.HELVETICA, 9, HojaMembretada.MUTED));
        meta.setSpacingAfter(6);
        doc.add(meta);

        int desde = 0;
        do {
            int hasta = Math.min(combates.size(), desde + COMBATES_POR_HOJA);
            doc.add(tabla(combates.subList(desde, hasta)));
            desde = hasta;
            if (desde < combates.size()) {
                doc.newPage();
            }
        } while (desde < combates.size());

        var pie = new Paragraph(ExportService.pdfText(campeon == null ? "En curso" : "Campeón: " + campeon),
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11));
        pie.setSpacingBefore(8);
        doc.add(pie);
    }

    static PdfPTable tabla(List<Renglon> filas) {
        var table = new PdfPTable(ANCHOS);
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        var bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, CUERPO);
        for (var cabeza : COLUMNAS) {
            celda(table, new Phrase(cabeza, bold), true);
        }
        var normal = FontFactory.getFont(FontFactory.HELVETICA, CUERPO);
        for (var f : filas) {
            celda(table, new Phrase(String.valueOf(f.ronda()), normal), false);
            celda(table, new Phrase(String.valueOf(f.posicion()), normal), false);
            celda(table, new Phrase(ExportService.pdfText(f.roja()), normal), false);
            celda(table, new Phrase(ExportService.pdfText(f.azul()), normal), false);
            celda(table, new Phrase(ExportService.pdfText(f.resultado()), normal), false);
        }
        return table;
    }

    static void celda(PdfPTable table, Phrase frase, boolean cabeza) {
        var c = new PdfPCell(frase);
        c.setPadding(1.5f);
        c.setBorderColor(HojaMembretada.MUTED);
        c.setHorizontalAlignment(Element.ALIGN_LEFT);
        if (cabeza) {
            c.setBackgroundColor(HEAD);
        }
        table.addCell(c);
    }

    /** El Excel de la llave: una hoja con sus datos y, debajo, un renglón por combate. */
    public byte[] xlsx() {
        var out = new ByteArrayOutputStream();
        try {
            var wb = new Workbook(out, "Box Central", "1.0");
            hoja(wb.newWorksheet("Llave"));
            wb.finish();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private void hoja(Worksheet ws) {
        String[][] arriba = {{"Evento", evento}, {"División", division}, {"Fecha", fecha},
            {"Inscritos", String.valueOf(inscritos)}, {"Campeón", campeon == null ? "En curso" : campeon}};
        for (int i = 0; i < arriba.length; i++) {
            ws.value(i, 0, arriba[i][0]);
            ws.value(i, 1, arriba[i][1]);
        }
        int head = arriba.length + 1;
        for (int c = 0; c < COLUMNAS.length; c++) {
            ws.value(head, c, COLUMNAS[c]);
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
    }
}
