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
 * La llave de una división para PDF y Excel (DSK-084, spec 011 §F.2). Sale aunque no esté sorteada. El PDF es
 * la llave dibujada ({@link DibujoLlave}, DSK-124); el Excel, un renglón por combate: la ronda, el combate, quién
 * peleó, quién ganó y cómo, con el campeón o «En curso».
 *
 * @param inscritos cuántos peleadores tiene la llave
 * @param combates  los combates de la llave, de la ronda 1 a la final
 * @param campeon   el nombre del campeón, o {@code null} si todavía no lo hay
 * @param campeonClub el club del campeón, o {@code null}; con un solo inscrito y sin combates se imprime (DSK-118)
 */
public record ReporteLlave(String evento, String division, String fecha, int inscritos, List<Renglon> combates,
        String campeon, String campeonClub) {

    /** Sin el club del campeón (llaves con combates). */
    public ReporteLlave(String evento, String division, String fecha, int inscritos, List<Renglon> combates,
            String campeon) {
        this(evento, division, fecha, inscritos, combates, campeon, null);
    }

    /** Lo que dice el reporte de una división de un solo inscrito: campeón sin combatir. */
    static final String SIN_COMBATES = "Fue el único inscrito de la división: campeón sin combates.";

    /** Una división de un solo inscrito: ya tiene campeón y no hay combates que listar (DSK-118). */
    boolean soloCampeon() {
        return combates.isEmpty() && campeon != null;
    }

    static final Color HEAD = HojaMembretada.NIEBLA;
    static final float CUERPO = 8f;
    private static final DateTimeFormatter GENERADO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    static final String[] COLUMNAS = {"Ronda", "Combate", "Roja", "Azul", "Resultado"};
    static final float[] ANCHOS = {40, 60, 200, 200, 240};

    /**
     * Un combate de la llave.
     *
     * @param resultado «Gana Roja · WP 3:2», «Por pelear», «En vivo», «Sin ganador · DWO»
     * @param rojaClub  el club de la esquina roja, o {@code null}
     * @param azulClub  el club de la esquina azul, o {@code null}
     */
    public record Renglon(int ronda, int posicion, String roja, String azul, String resultado, String rojaClub,
            String azulClub) {

        /** Sin clubes. */
        public Renglon(int ronda, int posicion, String roja, String azul, String resultado) {
            this(ronda, posicion, roja, azul, resultado, null, null);
        }

        boolean ganaRoja() {
            return resultado.startsWith("Gana Roja");
        }

        boolean ganaAzul() {
            return resultado.startsWith("Gana Azul");
        }
    }

    /** El tamaño de la llave de {@code n} inscritos: la siguiente potencia de dos (spec 011 §A). */
    public static int tamanoDe(int n) {
        return Llave.para(n).tamano();
    }

    /** La llave dibujada: una hoja horizontal hasta 32 lugares, dos con 64, cinco con 128 (spec 011 §F.2, DSK-124). */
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
        if (soloCampeon() || inscritos < 2 && combates.isEmpty()) {
            sinLlave(doc);
        } else {
            new DibujoLlave(this).dibujar(doc, writer);
        }
        doc.close();
        return bytes.toByteArray();
    }

    /** Sin combates que dibujar: el campeón de una división de un solo inscrito, o que no hay nadie. */
    private void sinLlave(Document doc) {
        doc.add(new Paragraph(ExportService.pdfText(evento), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14)));
        var meta = new Paragraph(ExportService.pdfText(division + " · " + inscritos + " inscritos"),
                FontFactory.getFont(FontFactory.HELVETICA, 9, HojaMembretada.MUTED));
        meta.setSpacingAfter(6);
        doc.add(meta);

        if (soloCampeon()) {
            // Sin tabla de combates vacía: el renglón del campeón, su club y por qué no hubo combates.
            doc.add(new Paragraph(ExportService.pdfText("Campeón: " + campeon),
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, HojaMembretada.MARINO)));
            if (campeonClub != null && !campeonClub.isBlank()) {
                doc.add(new Paragraph(ExportService.pdfText(campeonClub),
                        FontFactory.getFont(FontFactory.HELVETICA, 11, HojaMembretada.MUTED)));
            }
            var nota = new Paragraph(ExportService.pdfText(SIN_COMBATES), FontFactory.getFont(FontFactory.HELVETICA, 10));
            nota.setSpacingBefore(6);
            doc.add(nota);
            return;
        }

        doc.add(new Paragraph("Sin inscritos: todavía no hay llave.", FontFactory.getFont(FontFactory.HELVETICA, 10)));
    }

    /** La tabla de combates que lleva el avance ({@link ReporteAvance}). */
    static PdfPTable tabla(List<Renglon> filas) {
        var table = new PdfPTable(ANCHOS);
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        var bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, CUERPO);
        var boldBlanca = FontFactory.getFont(FontFactory.HELVETICA_BOLD, CUERPO, Color.WHITE);
        for (int i = 0; i < COLUMNAS.length; i++) {
            // DSK-119: las cabeceras de las esquinas van en el rojo y el azul de la marca, con texto blanco.
            Color fondo = i == COL_ROJA ? HojaMembretada.ROJO : i == COL_AZUL ? HojaMembretada.AZUL : HEAD;
            celda(table, new Phrase(COLUMNAS[i], i == COL_ROJA || i == COL_AZUL ? boldBlanca : bold), fondo);
        }
        var normal = FontFactory.getFont(FontFactory.HELVETICA, CUERPO);
        // Texto marino sobre el fondo claro de cada esquina: se lee también impreso en blanco y negro.
        var esquina = FontFactory.getFont(FontFactory.HELVETICA, CUERPO, HojaMembretada.MARINO);
        for (var f : filas) {
            celda(table, new Phrase(String.valueOf(f.ronda()), normal), null);
            celda(table, new Phrase(String.valueOf(f.posicion()), normal), null);
            celda(table, new Phrase(ExportService.pdfText(f.roja()), esquina), HojaMembretada.ROJO_SUAVE);
            celda(table, new Phrase(ExportService.pdfText(f.azul()), esquina), HojaMembretada.AZUL_SUAVE);
            celda(table, new Phrase(ExportService.pdfText(f.resultado()), normal), null);
        }
        return table;
    }

    /** Columnas de las esquinas en {@link #COLUMNAS}. */
    static final int COL_ROJA = 2;
    static final int COL_AZUL = 3;

    static void celda(PdfPTable table, Phrase frase, boolean cabeza) {
        celda(table, frase, cabeza ? HEAD : null);
    }

    /** Una celda de la tabla con {@code fondo} (o sin fondo si es {@code null}). */
    static void celda(PdfPTable table, Phrase frase, Color fondo) {
        var c = new PdfPCell(frase);
        c.setPadding(1.5f);
        c.setBorderColor(HojaMembretada.MUTED);
        c.setHorizontalAlignment(Element.ALIGN_LEFT);
        if (fondo != null) {
            c.setBackgroundColor(fondo);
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
        int desde = SvgLogo.enExcel(ws);
        ws.width(0, 16);
        ws.width(1, 16); // un evento de nombre largo se extiende sobre las celdas vacías, no estira la columna
        if (soloCampeon()) {
            String[][] filas = {{"Evento", evento}, {"División", division}, {"Fecha", fecha},
                {"Inscritos", String.valueOf(inscritos)}, {"Campeón", campeon},
                {"Club", campeonClub == null ? "" : campeonClub}, {"Nota", SIN_COMBATES}};
            for (int i = 0; i < filas.length; i++) {
                ws.value(desde + i, 0, filas[i][0]);
                ws.value(desde + i, 1, filas[i][1]);
            }
            return;
        }
        String[][] arriba = {{"Evento", evento}, {"División", division}, {"Fecha", fecha},
            {"Inscritos", String.valueOf(inscritos)}, {"Campeón", campeon == null ? "En curso" : campeon}};
        for (int i = 0; i < arriba.length; i++) {
            ws.value(desde + i, 0, arriba[i][0]);
            ws.value(desde + i, 1, arriba[i][1]);
        }
        int head = desde + arriba.length + 1;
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
