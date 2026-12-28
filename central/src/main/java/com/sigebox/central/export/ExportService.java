package com.sigebox.central.export;

import com.sigebox.central.ui.Labels;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.Pelea;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Rectangle;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPCellEvent;
import org.openpdf.text.pdf.PdfPTable;

/**
 * Exporta el resultado de una pelea a CSV (UTF-8 con BOM, para Excel) y a PDF (OpenPDF). Estados y
 * decisiones salen con {@link Labels}, nunca como código.
 */
public final class ExportService {

    private static final String BOM = "﻿";

    private final Clock clock;

    public ExportService() {
        this(Clock.systemDefaultZone());
    }

    /** Con el reloj de la fecha de emisión del PDF (las pruebas lo fijan). */
    public ExportService(Clock clock) {
        this.clock = clock;
    }

    /** CSV: datos de la pelea, una fila por juez con cada round y sus totales. */
    public String csv(ResultSheet sheet) {
        var p = sheet.pelea();
        var out = new StringBuilder(BOM);
        line(out, "evento", "Box Central");
        line(out, "pelea", p.id());
        line(out, "fecha", p.fecha());
        line(out, "esquina roja", p.esquinaRoja());
        line(out, "esquina azul", p.esquinaAzul());
        line(out, "resultado", sheet.headline());
        if (sheet.porDesempate()) {
            line(out, "decision", DESEMPATE);
        } else if (sheet.resultado().tipo() != null) {
            line(out, "decision", Labels.of(sheet.resultado().tipo()));
        }
        if (sheet.terminacion() != null) {
            var t = sheet.terminacion();
            line(out, "terminacion", Labels.of(t.motivo()), "round " + t.round(), t.tiempo(),
                    t.textoOtro() == null ? "" : t.textoOtro());
        }
        for (var d : sheet.descuentos()) {
            line(out, "descuento", "round " + d.round(), Labels.of(d.esquina()), String.valueOf(d.puntos()));
        }
        for (var d : sheet.sinContar()) {
            line(out, "descuento que no conto", "round " + d.round(), Labels.of(d.esquina()),
                    String.valueOf(d.puntos()));
        }
        for (var f : desempate(sheet)) {
            line(out, f[0].toLowerCase(java.util.Locale.ROOT).replace("elección", "eleccion"), f[1]);
        }
        out.append("\r\n");

        var header = new java.util.ArrayList<String>();
        header.add("juez");
        header.add("nombre");
        for (int r = 1; r <= p.rounds(); r++) {
            header.add("R" + r + " rojo");
            header.add("R" + r + " azul");
        }
        boolean conDescuentos = !sheet.descuentos().isEmpty();
        if (conDescuentos) {
            header.add("descuento rojo");
            header.add("descuento azul");
        }
        header.add("total rojo");
        header.add("total azul");
        header.add("ganador");
        line(out, header.toArray(String[]::new));
        for (var row : sheet.rows()) {
            var cells = new java.util.ArrayList<String>();
            cells.add(String.valueOf(row.seat()));
            cells.add(row.name() == null ? "" : row.name());
            for (var c : row.cells()) {
                cells.add(texto(sheet.puesto(row.seat(), c, Esquina.ROJA)));
                cells.add(texto(sheet.puesto(row.seat(), c, Esquina.AZUL)));
            }
            if (conDescuentos) {
                cells.add(String.valueOf(sheet.restado(row.seat(), Esquina.ROJA)));
                cells.add(String.valueOf(sheet.restado(row.seat(), Esquina.AZUL)));
            }
            cells.add(String.valueOf(row.totalRed()));
            cells.add(String.valueOf(row.totalBlue()));
            cells.add(row.winner());
            line(out, cells.toArray(String[]::new));
        }
        return out.toString();
    }

    private static String texto(Integer puntos) {
        return puntos == null ? "" : String.valueOf(puntos);
    }

    /** Excel (.xlsx): hoja Resumen y hoja Tarjetas, con los mismos números que el CSV y el PDF. */
    public byte[] xlsx(ResultSheet sheet) {
        var out = new ByteArrayOutputStream();
        try {
            var wb = new Workbook(out, "Box Central", "1.0");
            summarySheet(wb.newWorksheet("Resumen"), sheet);
            cardsSheet(wb.newWorksheet("Tarjetas"), sheet, 0);
            wb.finish();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** ARGB de las esquinas para la plantilla de Excel: Rojo y Azul de la marca v7, encabezado en Niebla. */
    static final String XLSX_RED = "FFB22234";
    static final String XLSX_BLUE = "FF1F4FA8";
    static final String XLSX_HEAD = "FFF3F5F9";

    /** El logo y, debajo, los datos de la pelea; devuelve cuántas filas ocupó. */
    private static int summarySheet(Worksheet ws, ResultSheet sheet) {
        var p = sheet.pelea();
        var r = sheet.resultado();
        var rows = new java.util.ArrayList<String[]>();
        rows.add(new String[] {"Evento", "Box Central"});
        rows.add(new String[] {"Pelea", p.id()});
        rows.add(new String[] {"Fecha", p.fecha()});
        rows.add(new String[] {"Esquina roja", p.esquinaRoja()});
        rows.add(new String[] {"Esquina azul", p.esquinaAzul()});
        rows.add(new String[] {"Ganador", ganador(sheet)});
        rows.add(new String[] {"Método", sheet.porDesempate() ? DESEMPATE : r.tipo() == null ? "" : Labels.of(r.tipo())});
        rows.add(new String[] {"Resultado", sheet.headline()});
        if (sheet.terminacion() != null) {
            var t = sheet.terminacion();
            rows.add(new String[] {"Terminación", Labels.of(t.motivo()) + " · round " + t.round()
                    + (t.tiempo() == null ? "" : " · " + t.tiempo())
                    + (t.textoOtro() == null ? "" : " · " + t.textoOtro())});
        }
        for (var d : sheet.descuentos()) {
            rows.add(new String[] {"Descuento", "round " + d.round() + " · " + Labels.of(d.esquina())
                    + " -" + d.puntos()});
        }
        for (var d : sheet.sinContar()) {
            rows.add(new String[] {"No contó", "round " + d.round() + " · " + Labels.of(d.esquina())
                    + " -" + d.puntos()});
        }
        rows.addAll(desempate(sheet));
        int desde = SvgLogo.enExcel(ws);
        for (int i = 0; i < rows.size(); i++) {
            ws.value(desde + i, 0, rows.get(i)[0]);
            ws.value(desde + i, 1, rows.get(i)[1] == null ? "" : rows.get(i)[1]);
            ws.style(desde + i, 0).bold().set();
        }
        ws.width(0, 16);
        ws.width(1, 48);
        return desde + rows.size();
    }

    /** La tabla de tarjetas con sus títulos en la fila {@code top}; en la fila 0 quedan congelados. */
    private static void cardsSheet(Worksheet ws, ResultSheet sheet, int top) {
        int rounds = sheet.pelea().rounds();
        int col = 0;
        head(ws, top, col++, "Juez", XLSX_HEAD, 8);
        head(ws, top, col++, "Nombre", XLSX_HEAD, 24);
        for (int n = 1; n <= rounds; n++) {
            head(ws, top, col++, "R" + n + " Roja", XLSX_RED, 9);
            head(ws, top, col++, "R" + n + " Azul", XLSX_BLUE, 9);
        }
        boolean conDescuentos = !sheet.descuentos().isEmpty();
        int desc = col;
        if (conDescuentos) {
            head(ws, top, col++, "Desc. Roja", XLSX_RED, 11);
            head(ws, top, col++, "Desc. Azul", XLSX_BLUE, 11);
        }
        int totalRed = col;
        head(ws, top, col++, "Total Roja", XLSX_RED, 11);
        head(ws, top, col++, "Total Azul", XLSX_BLUE, 11);
        head(ws, top, col, "Ganador", XLSX_HEAD, 11);
        if (top == 0) {
            ws.freezePane(0, 1);
        }

        int r = top + 1;
        for (var row : sheet.rows()) {
            ws.value(r, 0, row.seat());
            ws.value(r, 1, row.name() == null ? "" : row.name());
            for (var c : row.cells()) {
                int at = 2 + (c.round() - 1) * 2;
                if (c.red() != null) {
                    ws.value(r, at, sheet.puesto(row.seat(), c, Esquina.ROJA));
                }
                if (c.blue() != null) {
                    ws.value(r, at + 1, sheet.puesto(row.seat(), c, Esquina.AZUL));
                }
            }
            if (conDescuentos) {
                ws.value(r, desc, -sheet.restado(row.seat(), Esquina.ROJA));
                ws.value(r, desc + 1, -sheet.restado(row.seat(), Esquina.AZUL));
            }
            ws.value(r, totalRed, row.totalRed());
            ws.value(r, totalRed + 1, row.totalBlue());
            ws.value(r, totalRed + 2, row.winner());
            ws.range(r, totalRed, r, totalRed + 2).style().bold().set();
            r++;
        }
        if (r > top + 1) {
            ws.range(top + 1, 0, r - 1, totalRed + 1).style().horizontalAlignment("center").set();
        }
    }

    private static void head(Worksheet ws, int row, int col, String text, String fill, double width) {
        ws.value(row, col, text);
        var style = ws.style(row, col).bold().fillColor(fill).horizontalAlignment("center");
        if (!XLSX_HEAD.equals(fill)) {
            style.fontColor(org.dhatim.fastexcel.Color.WHITE);
        }
        style.set();
        ws.width(col, width);
    }

    public byte[] csvBytes(ResultSheet sheet) {
        return csv(sheet).getBytes(StandardCharsets.UTF_8);
    }

    /** Rojo y Azul esquina de la marca v7 (docs/design/v7.md §2.1); siempre con su etiqueta escrita. */
    private static final Color RED = HojaMembretada.ROJO;
    private static final Color BLUE = HojaMembretada.AZUL;
    private static final Color MUTED = HojaMembretada.MUTED;
    /** Rojo suave y Azul suave v7 para sombrear cada esquina sin tapar el texto. */
    private static final Color RED_TINT = HojaMembretada.ROJO_SUAVE;
    private static final Color BLUE_TINT = HojaMembretada.AZUL_SUAVE;
    /** Lo que ocupan las firmas en el pie, encima de la fecha de emisión y la página. */
    private static final float PIE_FIRMAS = 72;
    private static final DateTimeFormatter GENERADO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /**
     * PDF con membrete Box Central: logo SIGEBOX (vector), pelea y fecha arriba; resultado con las
     * esquinas; la tarjeta de cada juez; y al pie las firmas, la fecha de generación y la página. Todos
     * los números salen de {@link ResultSheet}; la plantilla no calcula nada.
     */
    public byte[] pdf(ResultSheet sheet) {
        var p = sheet.pelea();
        var bytes = new ByteArrayOutputStream();
        var doc = new Membrete(sheet, LocalDateTime.now(clock).format(GENERADO))
                .abrir(bytes, PIE_FIRMAS, "Resultado " + p.esquinaRoja() + " vs " + p.esquinaAzul());
        detalle(doc, sheet);
        doc.close();
        return bytes.toByteArray();
    }

    /**
     * El cuerpo de la hoja de resultado de una pelea en un documento ya abierto: esquinas, resultado,
     * tarjetas, descuentos y conteo. Lo usan el PDF de la pelea y el detalle del reporte del evento.
     */
    private static void detalle(Document doc, ResultSheet sheet) {
        var p = sheet.pelea();
        var big = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 22);
        var normal = FontFactory.getFont(FontFactory.HELVETICA, 11);
        var bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);

        doc.add(esquinas(p));
        var headline = para(sheet.headline(), big);
        headline.setAlignment(Element.ALIGN_CENTER);
        headline.setSpacingBefore(10);
        headline.setSpacingAfter(4);
        doc.add(headline);
        var meta = para(p.rounds() + " rounds · " + p.jueces() + " jueces"
                + (sheet.porDesempate() ? " · " + DESEMPATE
                        : sheet.resultado().tipo() == null ? "" : " · " + Labels.of(sheet.resultado().tipo())),
                FontFactory.getFont(FontFactory.HELVETICA, 11, MUTED));
        meta.setAlignment(Element.ALIGN_CENTER);
        meta.setSpacingAfter(8);
        doc.add(meta);
        if (sheet.terminacion() != null) {
            var t = sheet.terminacion();
            doc.add(para("Terminación: " + Labels.of(t.motivo()) + " en el round " + t.round() + " (" + t.tiempo() + ")"
                    + (t.textoOtro() == null ? "" : " · " + t.textoOtro())
                    + (t.observaciones() == null ? "" : " · " + t.observaciones()), normal));
        }

        boolean conDescuentos = !sheet.descuentos().isEmpty();
        var table = new PdfPTable(2 + p.rounds() + (conDescuentos ? 3 : 2));
        table.setWidthPercentage(100);
        table.setWidths(anchos(p.rounds(), conDescuentos));
        table.setSpacingBefore(12);
        cell(table, "Juez", bold);
        cell(table, "Nombre", bold);
        for (int r = 1; r <= p.rounds(); r++) {
            cell(table, "R" + r, bold);
        }
        if (conDescuentos) {
            cell(table, "Desc.", bold);
        }
        cell(table, "Total", bold);
        cell(table, "Ganador", bold);
        for (var row : sheet.rows()) {
            cell(table, String.valueOf(row.seat()), normal);
            cell(table, row.name() == null ? "" : row.name(), normal);
            for (var c : row.cells()) {
                score(table, sheet.puesto(row.seat(), c, Esquina.ROJA), sheet.puesto(row.seat(), c, Esquina.AZUL),
                        normal.getSize(), false);
            }
            if (conDescuentos) {
                cell(table, resta(sheet.restado(row.seat(), Esquina.ROJA)) + " / "
                        + resta(sheet.restado(row.seat(), Esquina.AZUL)), normal);
            }
            score(table, row.totalRed(), row.totalBlue(), bold.getSize(), true);
            var winner = cell(table, row.winner(), normal);
            var t = tint(row.winner());
            if (t != null) {
                winner.setBackgroundColor(t);
            }
        }
        doc.add(table);
        if (sheet.porDesempate()) {
            desempate(doc, sheet, normal, bold);
        }
        if (!sheet.descuentos().isEmpty()) {
            doc.add(para("Descuentos: " + sheet.descuentos().stream()
                    .map(d -> "round " + d.round() + " " + Labels.of(d.esquina()) + " -" + d.puntos())
                    .collect(java.util.stream.Collectors.joining(", ")), normal));
        }
        if (!sheet.sinContar().isEmpty()) {
            doc.add(para("No contó en el total: " + sheet.sinContar().stream()
                    .map(d -> "round " + d.round() + " " + Labels.of(d.esquina()) + " -" + d.puntos())
                    .collect(java.util.stream.Collectors.joining(", ")), normal));
        }
        var c = sheet.resultado().conteo();
        if (c != null) {
            doc.add(para("Tarjetas: " + c.enviadas() + " enviadas, " + c.tardias() + " tardías, "
                    + c.capturadas() + " capturadas desde papel, " + c.corregidas() + " corregidas", normal));
        }
    }

    /**
     * Anchos de la tabla de tarjetas: con doce rounds y descuentos, «10-10» y «116-113» caben en una línea y los
     * nombres parten entre palabras. Con menos rounds, todo crece en proporción.
     */
    private static float[] anchos(int rounds, boolean conDescuentos) {
        var anchos = new ArrayList<Float>(List.of(36f, 88f));
        for (int r = 1; r <= rounds; r++) {
            anchos.add(35f);
        }
        if (conDescuentos) {
            anchos.add(46f);
        }
        anchos.addAll(List.of(50f, 88f));
        var out = new float[anchos.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = anchos.get(i);
        }
        return out;
    }

    /** «-2» o «0»: lo que se restó a una esquina. */
    private static String resta(int puntos) {
        return puntos == 0 ? "0" : "-" + puntos;
    }

    // ---- DSK-073: desempate (spec 010) ----

    private static final String DESEMPATE = "Desempate";
    private static final String CAPTURADA = " · capturada por el supervisor";
    private static final String POR_CENTRAL = "Desempate decidido por la central";

    /** El ganador de la pelea: con desempate, el del veredicto de {@code core}. */
    private static String ganador(ResultSheet sheet) {
        var g = sheet.porDesempate() ? sheet.desempate().ganador() : sheet.resultado().ganador();
        return g == null ? "" : Labels.of(g);
    }

    /** «Roja 2 · Azul 1»: los votos del desempate que contó {@code core}. */
    private static String votos(ResultSheet sheet) {
        return "Roja " + sheet.desempate().votosRoja() + " · Azul " + sheet.desempate().votosAzul();
    }

    /** La elección de un juez («Roja», «Azul · capturada por el supervisor») o «Sin elección». */
    private static String eleccion(ResultSheet sheet, int seat) {
        return sheet.desempate().elecciones().stream().filter(e -> e.juez() == seat).findFirst()
                .map(e -> Labels.of(e.esquina()) + (e.capturada() ? CAPTURADA : "")).orElse("Sin elección");
    }

    /**
     * Las filas del desempate para el CSV y el Excel, iguales en los dos: votos, la elección de cada juez y, si
     * quedaron divididas, quién decidió la central. Vacío sin desempate.
     */
    private static List<String[]> desempate(ResultSheet sheet) {
        var out = new ArrayList<String[]>();
        if (!sheet.porDesempate()) {
            return out;
        }
        out.add(new String[] {DESEMPATE, votos(sheet)});
        for (var row : sheet.rows()) {
            out.add(new String[] {"Elección juez " + row.seat(), eleccion(sheet, row.seat())});
        }
        if (sheet.desempate().porCentral()) {
            out.add(new String[] {POR_CENTRAL, Labels.of(sheet.desempate().ganador())});
        }
        return out;
    }

    /**
     * En el PDF: los votos y, para que quepa en la misma hoja, una tabla horizontal con la elección de cada juez
     * (una columna por juez); si quedaron divididas, la decisión de la central.
     */
    private static void desempate(Document doc, ResultSheet sheet, Font normal, Font bold) {
        var titulo = para(DESEMPATE + ": " + votos(sheet), bold);
        titulo.setSpacingBefore(8);
        doc.add(titulo);
        var table = new PdfPTable(sheet.rows().size());
        table.setWidthPercentage(100);
        table.setSpacingBefore(4);
        for (var row : sheet.rows()) {
            cell(table, "Juez " + row.seat() + (row.name() == null ? "" : " · " + row.name()), bold);
        }
        for (var row : sheet.rows()) {
            var e = eleccion(sheet, row.seat());
            var c = new PdfPCell(new Phrase(pdfText(e), normal));
            c.setHorizontalAlignment(Element.ALIGN_CENTER);
            c.setPadding(5);
            var t = tint(e.startsWith("Roja") ? "Roja" : e.startsWith("Azul") ? "Azul" : "");
            if (t != null) {
                c.setBackgroundColor(t);
            }
            table.addCell(c);
        }
        doc.add(table);
        if (sheet.desempate().porCentral()) {
            doc.add(para(POR_CENTRAL + ": " + Labels.of(sheet.desempate().ganador()), bold));
        }
    }

    /** Roja a la izquierda, azul a la derecha: color de esquina y la palabra, para leerse también en B/N. */
    private static PdfPTable esquinas(Pelea p) {
        var t = new PdfPTable(new float[] {5, 1, 5});
        t.setWidthPercentage(100);
        t.addCell(esquina("Roja", p.esquinaRoja(), RED, Element.ALIGN_LEFT));
        var vs = new PdfPCell(new Phrase("vs", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, MUTED)));
        vs.setBorder(Rectangle.NO_BORDER);
        vs.setHorizontalAlignment(Element.ALIGN_CENTER);
        vs.setVerticalAlignment(Element.ALIGN_MIDDLE);
        t.addCell(vs);
        t.addCell(esquina("Azul", p.esquinaAzul(), BLUE, Element.ALIGN_RIGHT));
        return t;
    }

    private static PdfPCell esquina(String etiqueta, String nombre, Color color, int align) {
        var label = new Paragraph("Esquina " + etiqueta,
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, color));
        label.setAlignment(align);
        var name = para(nombre, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Color.BLACK));
        name.setAlignment(align);
        var cell = new PdfPCell();
        cell.addElement(label);
        cell.addElement(name);
        cell.setBorder(align == Element.ALIGN_LEFT ? Rectangle.LEFT : Rectangle.RIGHT);
        cell.setBorderWidth(6);
        cell.setBorderColor(color);
        cell.setBackgroundColor(color == RED ? RED_TINT : BLUE_TINT);
        cell.setPaddingLeft(10);
        cell.setPaddingRight(10);
        cell.setPaddingBottom(8);
        return cell;
    }

    /** La hoja membretada de la pelea: pelea y fecha arriba a la derecha; al pie, las firmas. */
    private static final class Membrete extends HojaMembretada {
        private final ResultSheet sheet;

        Membrete(ResultSheet sheet, String generado) {
            super("Hoja de resultado", "Pelea " + sheet.pelea().id(), sheet.pelea().fecha(), generado);
            this.sheet = sheet;
        }

        @Override
        protected void pie(PdfContentByte cb, float left, float right, float base) {
            firmas(cb, left, right, base, firmantes(sheet));
        }
    }

    /** Quienes firman la hoja de una pelea: cada juez y el supervisor. */
    private static java.util.List<String> firmantes(ResultSheet sheet) {
        var firmas = new java.util.ArrayList<String>();
        for (var row : sheet.rows()) {
            firmas.add("Juez " + row.seat());
        }
        firmas.add("Supervisor");
        return firmas;
    }

    /** Una línea de firma por nombre, repartidas a lo ancho entre {@code left} y {@code right}. */
    private static void firmas(PdfContentByte cb, float left, float right, float base, java.util.List<String> firmas) {
        float gap = 18;
        float w = (right - left - gap * (firmas.size() - 1)) / firmas.size();
        float lineY = base + 24;
        cb.saveState();
        cb.setLineWidth(0.6f);
        for (int i = 0; i < firmas.size(); i++) {
            float x = left + i * (w + gap);
            cb.moveTo(x, lineY);
            cb.lineTo(x + w, lineY);
        }
        cb.stroke();
        cb.restoreState();
        for (int i = 0; i < firmas.size(); i++) {
            float x = left + i * (w + gap);
            HojaMembretada.text(cb, firmas.get(i), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), x + w / 2, lineY - 12,
                    Element.ALIGN_CENTER);
        }
    }

    private static Paragraph para(String text, Font font) {
        return new Paragraph(pdfText(text), font);
    }

    /**
     * Las fuentes estándar del PDF (WinAnsi) no traen la raya ni el guion largo: se escriben como
     * guion normal para que "39-37" se lea y se pueda copiar.
     */
    static String pdfText(String text) {
        return text.replace('–', '-').replace('—', '-');
    }

    private static PdfPCell cell(PdfPTable table, String text, Font font) {
        var cell = new PdfPCell(new Phrase(pdfText(text), font));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setPadding(5);
        table.addCell(cell);
        return cell;
    }

    /**
     * Una puntuación "roja-azul": mitad izquierda con el tinte rojo y mitad derecha con el azul, y cada
     * número en el color de su esquina. Se sigue leyendo (y copiando) como "39-37".
     */
    private static void score(PdfPTable table, Integer red, Integer blue, float size, boolean bold) {
        if (red == null) {
            cell(table, "—", FontFactory.getFont(FontFactory.HELVETICA, size, Color.BLACK));
            return;
        }
        var face = bold ? FontFactory.HELVETICA_BOLD : FontFactory.HELVETICA;
        var phrase = new Phrase();
        phrase.add(new Chunk(String.valueOf(red), FontFactory.getFont(face, size, RED)));
        phrase.add(new Chunk("-", FontFactory.getFont(face, size, MUTED)));
        phrase.add(new Chunk(String.valueOf(blue), FontFactory.getFont(face, size, BLUE)));
        var cell = new PdfPCell(phrase);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setPadding(5);
        cell.setPaddingLeft(3);
        cell.setPaddingRight(3);
        cell.setCellEvent(MITADES);
        table.addCell(cell);
    }

    /** Pinta el fondo de la celda en dos mitades, roja y azul, debajo del texto y del borde. */
    private static final PdfPCellEvent MITADES = (cell, pos, canvases) -> {
        var cb = canvases[PdfPTable.BACKGROUNDCANVAS];
        float mid = (pos.getLeft() + pos.getRight()) / 2;
        cb.saveState();
        cb.setColorFill(RED_TINT);
        cb.rectangle(pos.getLeft(), pos.getBottom(), mid - pos.getLeft(), pos.getHeight());
        cb.fill();
        cb.setColorFill(BLUE_TINT);
        cb.rectangle(mid, pos.getBottom(), pos.getRight() - mid, pos.getHeight());
        cb.fill();
        cb.restoreState();
    };

    private static Color tint(String esquina) {
        if ("Roja".equals(esquina)) {
            return RED_TINT;
        }
        return "Azul".equals(esquina) ? BLUE_TINT : null;
    }

    private static void line(StringBuilder out, String... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(escape(values[i]));
        }
        out.append("\r\n");
    }

    /** Comillas si hace falta; un texto que empieza con = + - @ se antepone con ' (inyección de fórmulas). */
    static String escape(String v) {
        if (v == null) {
            return "";
        }
        var s = v;
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0 && !s.matches("-?\\d+")) {
            s = "'" + s;
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    // ---- DSK-069: reporte del evento ----

    /** Cada pelea del evento, como se lee en el resumen: estado y, si cerró, lo que trae su hoja. */
    private record FilaResumen(String orden, String roja, String azul, String estado, String ganador,
            String resultado, String decision, String descuentos) {

        static FilaResumen of(ReporteEvento.Entrada e) {
            var h = e.hoja();
            if (h == null) {
                return new FilaResumen(String.valueOf(e.orden()), e.roja(), e.azul(), ExportService.estado(e.estado()), "", "",
                        "", "");
            }
            return new FilaResumen(String.valueOf(e.orden()), e.roja(), e.azul(), ExportService.estado(e.estado()),
                    ExportService.ganador(h), h.headline(), ExportService.decision(h), ExportService.descuentos(h));
        }

        List<String> valores() {
            return List.of(orden, roja, azul, estado, ganador, resultado, decision, descuentos);
        }
    }

    private static final List<String> RESUMEN_CSV = List.of("orden", "esquina roja", "esquina azul", "estado",
            "ganador", "resultado", "decision o terminacion", "descuentos");
    private static final List<String> RESUMEN_XLSX = List.of("Orden", "Esquina roja", "Esquina azul", "Estado",
            "Ganador", "Resultado", "Decisión o terminación", "Descuentos");

    static String estado(ReporteEvento.Estado e) {
        return switch (e) {
            case CERRADA -> "Cerrada";
            case SALTADA -> "Saltada";
            case SIN_CERRAR -> "Sin cerrar";
        };
    }

    /** La terminación si la hubo (motivo, round y tiempo); si no, el tipo de decisión. */
    private static String decision(ResultSheet h) {
        var t = h.terminacion();
        if (t != null) {
            return Labels.of(t.motivo()) + " · R" + t.round() + (t.tiempo() == null ? "" : " " + t.tiempo());
        }
        var r = h.resultado();
        if (h.porDesempate()) {
            return DESEMPATE;
        }
        if (r.tipo() != null) {
            return Labels.of(r.tipo());
        }
        return r.motivo() == null ? "" : Labels.of(r.motivo());
    }

    private static String descuentos(ResultSheet h) {
        return h.descuentos().stream().map(d -> "R" + d.round() + " " + Labels.of(d.esquina()) + " -" + d.puntos())
                .collect(Collectors.joining(", "));
    }

    /** «3 peleas · 2 cerradas · 1 saltada»: solo lo que hay. */
    private static String conteo(ReporteEvento ev) {
        var parts = new ArrayList<String>();
        int n = ev.peleas().size();
        parts.add(n + (n == 1 ? " pelea" : " peleas"));
        long c = ev.cuantas(ReporteEvento.Estado.CERRADA);
        long s = ev.cuantas(ReporteEvento.Estado.SALTADA);
        parts.add(c + (c == 1 ? " cerrada" : " cerradas"));
        if (s > 0) {
            parts.add(s + (s == 1 ? " saltada" : " saltadas"));
        }
        return String.join(" · ", parts);
    }

    /** Lo que falta, o que ya no falta nada. */
    private static String faltan(ReporteEvento ev) {
        long f = ev.faltan();
        if (f == 0) {
            return "Todas las peleas están cerradas o saltadas.";
        }
        return (f == 1 ? "Falta 1 pelea por cerrar" : "Faltan " + f + " peleas por cerrar")
                + ": su resultado no está en este reporte.";
    }

    /**
     * PDF del evento en hoja membretada: primero el resumen con todas las peleas de la cartelera (orden,
     * esquinas, ganador, decisión o terminación, descuentos) y lo que falta por cerrar; después, en
     * página aparte, la hoja de cada pelea cerrada tal cual su PDF individual.
     */
    public byte[] pdf(ReporteEvento evento) {
        var bytes = new ByteArrayOutputStream();
        var hoja = new MembreteEvento(evento, LocalDateTime.now(clock).format(GENERADO));
        var doc = hoja.abrir(bytes, PIE_FIRMAS, "Reporte " + evento.titulo());
        if (evento.esTorneo()) {
            resumenTorneo(doc, evento);
            doc.close();
            return bytes.toByteArray();
        }
        resumen(doc, evento);
        for (var sheet : evento.cerradas()) {
            doc.newPage();
            hoja.pelea(sheet);
            detalle(doc, sheet);
        }
        doc.close();
        return bytes.toByteArray();
    }

    private static void resumen(Document doc, ReporteEvento ev) {
        var title = para("Resumen del evento", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18));
        title.setSpacingAfter(2);
        doc.add(title);
        var meta = para(conteo(ev), FontFactory.getFont(FontFactory.HELVETICA, 11, MUTED));
        doc.add(meta);
        var falta = para(faltan(ev), ev.faltan() == 0
                ? FontFactory.getFont(FontFactory.HELVETICA, 11, MUTED)
                : FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, RED));
        falta.setSpacingAfter(10);
        doc.add(falta);

        var table = new PdfPTable(new float[] {0.5f, 3, 3, 1.2f, 3.8f, 2.6f, 2.2f});
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        var white = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);
        var bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
        var normal = FontFactory.getFont(FontFactory.HELVETICA, 10);
        var name = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
        var muted = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 10, MUTED);
        add(table, "#", bold, HEAD, 1);
        add(table, "Roja", white, RED, 1);
        add(table, "Azul", white, BLUE, 1);
        for (var h : List.of("Ganador", "Resultado", "Decisión o terminación", "Descuentos")) {
            add(table, h, bold, HEAD, 1);
        }
        for (var e : ev.peleas()) {
            var f = FilaResumen.of(e);
            add(table, f.orden(), bold, null, 1);
            add(table, f.roja(), name, RED_TINT, 1);
            add(table, f.azul(), name, BLUE_TINT, 1);
            if (e.hoja() == null) {
                add(table, f.estado() + (e.estado() == ReporteEvento.Estado.SALTADA
                        ? " · sin resultado" : " · falta su resultado"), muted, null, 4);
                continue;
            }
            add(table, f.ganador(), bold, tint(f.ganador()), 1);
            add(table, f.resultado(), normal, null, 1);
            add(table, f.decision(), normal, null, 1);
            add(table, f.descuentos(), normal, null, 1);
        }
        doc.add(table);
    }

    private static final Color HEAD = HojaMembretada.NIEBLA;

    /** Una celda del resumen ya armada (fondo y columnas que abarca) antes de entrar a la tabla. */
    private static void add(PdfPTable table, String text, Font font, Color fondo, int colspan) {
        var cell = new PdfPCell(new Phrase(pdfText(text), font));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(6);
        cell.setColspan(colspan);
        if (fondo != null) {
            cell.setBackgroundColor(fondo);
        }
        table.addCell(cell);
    }

    /**
     * La hoja del evento: en el resumen, el evento arriba y la firma del supervisor; en cada pelea, el
     * mismo encabezado y las mismas firmas que su PDF individual.
     */
    private static final class MembreteEvento extends HojaMembretada {
        private ResultSheet actual;

        MembreteEvento(ReporteEvento ev, String generado) {
            super("Reporte del evento", ev.titulo(), ev.fecha(), generado);
        }

        /** A partir de esta página, la hoja de esta pelea. */
        void pelea(ResultSheet sheet) {
            actual = sheet;
            encabezado("Hoja de resultado", "Pelea " + sheet.pelea().id(), sheet.pelea().fecha());
        }

        @Override
        protected void pie(PdfContentByte cb, float left, float right, float base) {
            if (actual == null) {
                firmas(cb, right - 220, right, base, List.of("Supervisor"));
            } else {
                firmas(cb, left, right, base, firmantes(actual));
            }
        }
    }

    /**
     * CSV del evento: el evento y su conteo, una fila por pelea de la cartelera y, después, el CSV de
     * cada pelea cerrada tal cual el individual (sin repetir el BOM). Un CSV es solo texto: no puede llevar el logo.
     */
    public String csv(ReporteEvento evento) {
        var out = new StringBuilder(BOM);
        if (evento.esTorneo()) {
            csvTorneo(out, evento);
            return out.toString();
        }
        line(out, "evento", evento.titulo());
        line(out, "fecha", evento.fecha());
        line(out, "peleas", String.valueOf(evento.peleas().size()));
        line(out, "cerradas", String.valueOf(evento.cuantas(ReporteEvento.Estado.CERRADA)));
        line(out, "saltadas", String.valueOf(evento.cuantas(ReporteEvento.Estado.SALTADA)));
        line(out, "sin cerrar", String.valueOf(evento.faltan()));
        out.append("\r\n");
        line(out, RESUMEN_CSV.toArray(String[]::new));
        for (var e : evento.peleas()) {
            line(out, FilaResumen.of(e).valores().toArray(String[]::new));
        }
        for (var sheet : evento.cerradas()) {
            out.append("\r\n");
            out.append(csv(sheet).substring(BOM.length()));
        }
        return out.toString();
    }

    public byte[] csvBytes(ReporteEvento evento) {
        return csv(evento).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Excel del evento: hoja «Resumen» (evento, conteo y una fila por pelea) y una hoja por pelea
     * cerrada con sus datos y sus tarjetas, los mismos que el .xlsx individual.
     */
    public byte[] xlsx(ReporteEvento evento) {
        var out = new ByteArrayOutputStream();
        try {
            var wb = new Workbook(out, "Box Central", "1.0");
            if (evento.esTorneo()) {
                hojaTorneo(wb.newWorksheet("Resumen"), evento);
                wb.finish();
                return out.toByteArray();
            }
            eventSheet(wb.newWorksheet("Resumen"), evento);
            for (var e : evento.peleas()) {
                if (e.hoja() != null) {
                    var ws = wb.newWorksheet(nombreHoja(e.orden(), e.roja(), e.azul()));
                    int used = summarySheet(ws, e.hoja());
                    cardsSheet(ws, e.hoja(), used + 1);
                    ws.width(0, 16);
                    ws.width(1, 48);
                }
            }
            wb.finish();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private static void eventSheet(Worksheet ws, ReporteEvento ev) {
        var top = new Object[][] {
            {"Evento", ev.titulo()},
            {"Fecha", ev.fecha()},
            {"Peleas", ev.peleas().size()},
            {"Cerradas", ev.cuantas(ReporteEvento.Estado.CERRADA)},
            {"Saltadas", ev.cuantas(ReporteEvento.Estado.SALTADA)},
            {"Sin cerrar", ev.faltan()},
        };
        int desde = SvgLogo.enExcel(ws);
        for (int i = 0; i < top.length; i++) {
            ws.value(desde + i, 0, (String) top[i][0]);
            if (top[i][1] instanceof Number n) {
                ws.value(desde + i, 1, n);
            } else {
                ws.value(desde + i, 1, top[i][1] == null ? "" : top[i][1].toString());
            }
            ws.style(desde + i, 0).bold().set();
        }
        int head = desde + top.length + 1;
        double[] widths = {8, 26, 26, 12, 40, 22, 22};
        for (int c = 0; c < RESUMEN_XLSX.size(); c++) {
            var fill = c == 1 ? XLSX_RED : c == 2 ? XLSX_BLUE : XLSX_HEAD;
            head(ws, head, c, RESUMEN_XLSX.get(c), fill, c < widths.length ? widths[c] : 22);
        }
        ws.width(0, 16);
        int r = head + 1;
        for (var e : ev.peleas()) {
            var v = FilaResumen.of(e).valores();
            ws.value(r, 0, e.orden());
            for (int c = 1; c < v.size(); c++) {
                if (!v.get(c).isEmpty()) {
                    ws.value(r, c, v.get(c));
                }
            }
            ws.style(r, 0).horizontalAlignment("center").set();
            r++;
        }
    }

    // ---- DSK-096: reporte del evento de un torneo (spec 012 §F) ----

    /** Las columnas de cada pelea del torneo, iguales en PDF, CSV y Excel (el CSV las escribe en minúsculas). */
    static final List<String> TORNEO_COLUMNAS = List.of("Pelea", "División", "Roja", "Club roja", "Azul", "Club azul",
            "Estado", "Ganador", "Método", "Decisión", "Papel");

    /** Las columnas del campeón de cada división. */
    static final List<String> CAMPEON_COLUMNAS = List.of("División", "Campeón", "Club");

    /**
     * Los valores de una pelea del torneo, en el orden de {@link #TORNEO_COLUMNAS}: la única fuente de las filas
     * de los tres formatos. Todo sale del resultado guardado; sin resultado dice qué le falta y deja vacío ganador,
     * método y decisión. Una pelea por definir todavía no tiene número.
     */
    static List<String> valoresTorneo(ReporteSesion.Fila f) {
        var con = f.resultado() != null;
        return List.of(f.pelea() > 0 ? String.valueOf(f.pelea()) : "", f.division(), f.roja(), f.clubRoja(), f.azul(),
                f.clubAzul(), con ? "Con resultado" : f.pendiente().texto(), ReporteSesion.ganador(f),
                ReporteSesion.metodo(f), ReporteSesion.decisionSola(f), f.papel() ? "papel" : "");
    }

    /** Los valores del campeón de una división, en el orden de {@link #CAMPEON_COLUMNAS}. */
    static List<String> valoresCampeon(ReporteEvento.Campeon c) {
        return List.of(c.division(), c.texto(), c.club());
    }

    /** «4 peleas · 3 con resultado (2 capturadas por la mesa)»: solo lo que hay. */
    private static String conteoTorneo(ReporteEvento ev) {
        int n = ev.torneo().size();
        long con = n - ev.faltan();
        long papel = ev.torneo().stream().filter(ReporteSesion.Fila::papel).count();
        var t = n + (n == 1 ? " pelea" : " peleas") + " · " + con + " con resultado";
        return papel == 0 ? t : t + " (" + papel + (papel == 1 ? " capturada" : " capturadas") + " por la mesa)";
    }

    private static String faltanTorneo(ReporteEvento ev) {
        long f = ev.faltan();
        if (f == 0) {
            return "Todas las peleas tienen resultado.";
        }
        return (f == 1 ? "Falta 1 pelea por cerrar" : "Faltan " + f + " peleas por cerrar")
                + ": su resultado no está en este reporte.";
    }

    /** El resumen del torneo: una fila por pelea del evento y, al final, el campeón de cada división. */
    private static void resumenTorneo(Document doc, ReporteEvento ev) {
        var title = para("Resumen del evento", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18));
        title.setSpacingAfter(2);
        doc.add(title);
        doc.add(para(conteoTorneo(ev), FontFactory.getFont(FontFactory.HELVETICA, 11, MUTED)));
        var falta = para(faltanTorneo(ev), ev.faltan() == 0
                ? FontFactory.getFont(FontFactory.HELVETICA, 11, MUTED)
                : FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, RED));
        falta.setSpacingAfter(8);
        doc.add(falta);

        var table = new PdfPTable(new float[] {0.9f, 2.6f, 3, 3, 2.4f, 1.1f, 1.6f});
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        var white = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
        var bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
        var normal = FontFactory.getFont(FontFactory.HELVETICA, 9);
        var muted = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 9, MUTED);
        var chico = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 7, MUTED);
        add(table, "Pelea", bold, HEAD, 1);
        add(table, "División", bold, HEAD, 1);
        add(table, "Roja", white, RED, 1);
        add(table, "Azul", white, BLUE, 1);
        add(table, "Ganador", bold, HEAD, 1);
        add(table, "Método", bold, HEAD, 1);
        add(table, "Decisión", bold, HEAD, 1);
        for (var f : ev.torneo()) {
            var v = valoresTorneo(f);
            add(table, v.get(0), bold, null, 1);
            add(table, v.get(1), normal, null, 1);
            esquinaTorneo(table, f.roja(), f.clubRoja(), RED_TINT);
            esquinaTorneo(table, f.azul(), f.clubAzul(), BLUE_TINT);
            if (f.resultado() == null) {
                add(table, v.get(6), muted, null, 3);
                continue;
            }
            add(table, v.get(7).isEmpty() ? "Ninguno" : v.get(7), bold, tint(ReporteSesion.esquina(f)), 1);
            add(table, v.get(8), bold, null, 1);
            var decision = new Phrase();
            decision.add(new Chunk(pdfText(v.get(9)), normal));
            if (!v.get(10).isEmpty()) {
                decision.add(new Chunk(v.get(9).isEmpty() ? v.get(10) : "\n" + v.get(10), chico));
            }
            celda(table, decision, null, 1);
        }
        doc.add(table);

        var campeones = para("Campeones", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14));
        campeones.setSpacingBefore(14);
        campeones.setSpacingAfter(4);
        doc.add(campeones);
        var tabla = new PdfPTable(new float[] {4, 4, 3});
        tabla.setWidthPercentage(70);
        tabla.setHorizontalAlignment(Element.ALIGN_LEFT);
        for (var h : CAMPEON_COLUMNAS) {
            add(tabla, h, bold, HEAD, 1);
        }
        for (var c : ev.campeones()) {
            var v = valoresCampeon(c);
            add(tabla, v.get(0), normal, null, 1);
            add(tabla, v.get(1), c.nombre() == null ? muted : bold, null, 1);
            add(tabla, v.get(2), normal, null, 1);
        }
        doc.add(tabla);
    }

    /** Nombre de la esquina y, debajo, su club pequeño. */
    private static void esquinaTorneo(PdfPTable table, String nombre, String club, Color fondo) {
        var p = new Phrase();
        p.add(new Chunk(pdfText(nombre), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9)));
        if (!club.isBlank()) {
            p.add(new Chunk("\n" + pdfText(club), FontFactory.getFont(FontFactory.HELVETICA, 7, MUTED)));
        }
        celda(table, p, fondo, 1);
    }

    private static void celda(PdfPTable table, Phrase frase, Color fondo, int colspan) {
        var cell = new PdfPCell(frase);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(5);
        cell.setColspan(colspan);
        if (fondo != null) {
            cell.setBackgroundColor(fondo);
        }
        table.addCell(cell);
    }

    private static void csvTorneo(StringBuilder out, ReporteEvento ev) {
        line(out, "evento", ev.titulo());
        line(out, "fecha", ev.fecha());
        line(out, "peleas", String.valueOf(ev.torneo().size()));
        line(out, "con resultado", String.valueOf(ev.torneo().size() - ev.faltan()));
        line(out, "sin resultado", String.valueOf(ev.faltan()));
        out.append("\r\n");
        line(out, TORNEO_COLUMNAS.stream().map(String::toLowerCase).toArray(String[]::new));
        for (var f : ev.torneo()) {
            line(out, valoresTorneo(f).toArray(String[]::new));
        }
        out.append("\r\n");
        line(out, "campeones");
        line(out, CAMPEON_COLUMNAS.stream().map(String::toLowerCase).toArray(String[]::new));
        for (var c : ev.campeones()) {
            line(out, valoresCampeon(c).toArray(String[]::new));
        }
    }

    /** Una sola hoja «Resumen»: el evento y su conteo, una fila por pelea y la tabla de campeones. */
    private static void hojaTorneo(Worksheet ws, ReporteEvento ev) {
        var top = new Object[][] {
            {"Evento", ev.titulo()},
            {"Fecha", ev.fecha()},
            {"Peleas", ev.torneo().size()},
            {"Con resultado", ev.torneo().size() - ev.faltan()},
            {"Sin resultado", ev.faltan()},
        };
        int desde = SvgLogo.enExcel(ws);
        for (int i = 0; i < top.length; i++) {
            ws.value(desde + i, 0, (String) top[i][0]);
            if (top[i][1] instanceof Number n) {
                ws.value(desde + i, 1, n);
            } else {
                ws.value(desde + i, 1, top[i][1] == null ? "" : top[i][1].toString());
            }
            ws.style(desde + i, 0).bold().set();
        }
        int head = desde + top.length + 1;
        // La columna A lleva también la división de cada campeón («Varonil · Juvenil · 63.5 kg»).
        double[] widths = {28, 26, 26, 18, 26, 18, 14, 26, 10, 14, 10};
        for (int c = 0; c < TORNEO_COLUMNAS.size(); c++) {
            var fill = c == 2 || c == 3 ? XLSX_RED : c == 4 || c == 5 ? XLSX_BLUE : XLSX_HEAD;
            head(ws, head, c, TORNEO_COLUMNAS.get(c), fill, widths[c]);
        }
        int r = head + 1;
        for (var f : ev.torneo()) {
            var v = valoresTorneo(f);
            for (int c = 0; c < v.size(); c++) {
                if (c == 0 && f.pelea() > 0) {
                    ws.value(r, 0, f.pelea());
                    ws.style(r, 0).horizontalAlignment("center").set();
                } else if (!v.get(c).isEmpty()) {
                    ws.value(r, c, v.get(c));
                }
            }
            r++;
        }
        r += 1;
        ws.value(r, 0, "Campeones");
        ws.style(r, 0).bold().set();
        r++;
        for (int c = 0; c < CAMPEON_COLUMNAS.size(); c++) {
            head(ws, r, c, CAMPEON_COLUMNAS.get(c), XLSX_HEAD, widths[c]);
        }
        r++;
        for (var campeon : ev.campeones()) {
            var v = valoresCampeon(campeon);
            for (int c = 0; c < v.size(); c++) {
                if (!v.get(c).isEmpty()) {
                    ws.value(r, c, v.get(c));
                }
            }
            r++;
        }
    }

    /** Caracteres que Excel no admite en el nombre de una hoja. */
    private static final String PROHIBIDOS = "[]:*?/\\";

    /**
     * Nombre de la hoja de una pelea: «orden roja vs azul», sin los caracteres que Excel prohíbe y de
     * 31 caracteres o menos (si no cabe, con el primer nombre de cada esquina; si aún no, recortado).
     * El orden al inicio lo hace único.
     */
    static String nombreHoja(int orden, String roja, String azul) {
        var r = limpia(roja);
        var a = limpia(azul);
        var name = orden + " " + r + " vs " + a;
        if (name.length() > 31) {
            name = orden + " " + primera(r) + " vs " + primera(a);
        }
        if (name.length() > 31) {
            name = name.substring(0, 31);
        }
        return name.replaceAll("[ ']+$", "");
    }

    private static String limpia(String s) {
        var out = new StringBuilder();
        for (char c : (s == null ? "" : s).toCharArray()) {
            if (PROHIBIDOS.indexOf(c) < 0 && c != '\'' && !Character.isISOControl(c)) {
                out.append(c);
            }
        }
        return out.toString().trim().replaceAll("\\s+", " ");
    }

    private static String primera(String s) {
        int sp = s.indexOf(' ');
        return sp < 0 ? s : s.substring(0, sp);
    }
}
