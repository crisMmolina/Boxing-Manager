package com.sigebox.central.export;

import com.sigebox.central.service.SesionService;
import com.sigebox.central.ui.Labels;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Resultados de una sesión (spec 011 §F.1, DSK-083): una fila por combate con orden, pelea, división, Roja y Azul
 * (nombre y club), ganador, método y decisión (votación o round), y la marca «papel» en los resultados capturados.
 * En PDF va en la hoja membretada, en carta apaisada y compacto (16 combates caben en una o dos hojas), con la
 * leyenda de las siglas; en Excel, los mismos datos en una sola hoja con encabezados.
 *
 * <p>No calcula nada: cada fila trae el resultado tal como lo guardó la central ({@code core} para las peleas en
 * vivo, la captura de la mesa para el papel). Los totales de los jueces se omiten a propósito.
 *
 * @param evento    nombre del evento
 * @param sesion    número de la sesión (1 = la primera ronda)
 * @param fechaHora fecha y hora del reporte, ya escrita (p. ej. «20/12/2026 16:15»)
 * @param filas     los combates de la sesión, en su orden
 */
public record ReporteSesion(String evento, int sesion, String fechaHora, List<Fila> filas) {

    /** Lo que le falta a un combate sin resultado. */
    public enum Pendiente {
        POR_PELEAR("Por pelear"), EN_VIVO("En vivo"), POR_DEFINIR("Por definir");

        private final String texto;

        Pendiente(String texto) {
            this.texto = texto;
        }

        public String texto() {
            return texto;
        }
    }

    /**
     * Un combate de la sesión.
     *
     * @param orden     su lugar en la sesión, desde 1
     * @param pelea     su número de pelea en el evento
     * @param pendiente qué le falta; solo cuenta (y es obligatorio) si no tiene resultado
     * @param resultado el resultado vigente, o {@code null}
     */
    public record Fila(int orden, int pelea, String division, String roja, String clubRoja, String azul,
            String clubAzul, Pendiente pendiente, ResultadoCombate resultado) {

        public Fila {
            division = nn(division);
            roja = nn(roja);
            clubRoja = nn(clubRoja);
            azul = nn(azul);
            clubAzul = nn(clubAzul);
            if (resultado == null) {
                Objects.requireNonNull(pendiente, "un combate sin resultado dice qué le falta");
            } else {
                pendiente = null;
            }
        }

        boolean papel() {
            return resultado != null && resultado.origen() == Origen.PAPEL;
        }
    }

    public ReporteSesion {
        evento = nn(evento);
        fechaHora = nn(fechaHora);
        filas = List.copyOf(filas);
    }

    /** Siglas de los métodos y de la decisión, en el orden de la leyenda. */
    static final List<String[]> LEYENDA = List.of(
            new String[] {"WP", Labels.of(Metodo.WP)},
            new String[] {"RSC", "el réferi detuvo el combate"},
            new String[] {"KO", "nocaut"},
            new String[] {"WO", "se presentó uno solo"},
            new String[] {"DWO", "no se presentó ninguno"},
            new String[] {"DSQ", Labels.of(Metodo.DSQ)},
            new String[] {"ABD", Labels.of(Metodo.ABD)},
            new String[] {"Rn", "round en que terminó"},
            new String[] {"3:2", "votación de los jueces"},
            new String[] {"papel", "resultado capturado por la mesa"});

    private static final String POR_DEFINIR = "Por definir";
    private static final String NADIE = "nadie avanza";

    /** El reporte de una sesión de {@link SesionService}; la división se escribe como en la pantalla. */
    public static ReporteSesion de(String evento, String fechaHora, SesionService.Sesion sesion) {
        var filas = new ArrayList<Fila>();
        for (var p : sesion.peleas()) {
            Pendiente pendiente = p.enVivo() ? Pendiente.EN_VIVO
                    : p.estado() == Avance.Estado.LISTO ? Pendiente.POR_PELEAR : Pendiente.POR_DEFINIR;
            filas.add(new Fila(p.orden(), p.numero(), p.division() == null ? "" : TorneoQuery.titulo(p.division()),
                    p.roja() == null ? POR_DEFINIR : p.roja().nombre(), p.roja() == null ? "" : p.roja().club(),
                    p.azul() == null ? POR_DEFINIR : p.azul().nombre(), p.azul() == null ? "" : p.azul().club(),
                    pendiente, p.resultado()));
        }
        return new ReporteSesion(evento, sesion.numero(), fechaHora, filas);
    }

    /** El nombre de quien ganó; vacío sin resultado o con DWO. */
    public static String ganador(Fila f) {
        var r = f.resultado();
        if (r == null || r.ganador() == Ganador.NINGUNO) {
            return "";
        }
        return r.ganador() == Ganador.ROJA ? f.roja() : f.azul();
    }

    /** La esquina que ganó («Roja», «Azul» o «Ninguno»); vacía sin resultado. */
    static String esquina(Fila f) {
        return f.resultado() == null ? "" : Labels.of(f.resultado().ganador());
    }

    /** La sigla del método; vacía sin resultado. */
    static String metodo(Fila f) {
        return f.resultado() == null ? "" : f.resultado().metodo().name();
    }

    /** La decisión: votación y round («4:1», «R2»), «nadie avanza» con DWO; sin la marca de papel. */
    static String decisionSola(Fila f) {
        var r = f.resultado();
        if (r == null) {
            return "";
        }
        if (r.metodo() == Metodo.DWO) {
            return NADIE;
        }
        var partes = new ArrayList<String>();
        if (r.votos() != null) {
            partes.add(r.votos().texto());
        }
        if (r.round() != null) {
            partes.add("R" + r.round());
        }
        return String.join(" ", partes);
    }

    /** La decisión con la marca «papel» si se capturó de papel: «R2 · papel». */
    public static String decision(Fila f) {
        var d = decisionSola(f);
        if (!f.papel()) {
            return d;
        }
        return d.isEmpty() ? "papel" : d + " · papel";
    }

    /** Nombre de archivo sin extensión: «sesion-5-copa-inventada». */
    public String nombreArchivo() {
        var slug = Normalizer.normalize(evento, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return "sesion-" + sesion + (slug.isEmpty() ? "" : "-" + slug);
    }

    /** Cuántos combates tienen resultado y cuántos de ellos se capturaron de papel (solo se cuentan filas). */
    private String conteo() {
        long con = filas.stream().filter(f -> f.resultado() != null).count();
        long papel = filas.stream().filter(Fila::papel).count();
        var t = (filas.size() == 1 ? "1 combate" : filas.size() + " combates") + " · " + con + " con resultado";
        return papel == 0 ? t : t + " (" + papel + " capturados por la mesa)";
    }

    // ------------------------------------------------------------------ PDF

    /** Colores de la marca v7 (docs/design/v7.md §2.1), los mismos de la hoja membretada. */
    private static final Color RED = HojaMembretada.ROJO;
    private static final Color BLUE = HojaMembretada.AZUL;
    private static final Color RED_TINT = HojaMembretada.ROJO_SUAVE;
    private static final Color BLUE_TINT = HojaMembretada.AZUL_SUAVE;
    private static final Color HEAD = HojaMembretada.NIEBLA;
    private static final Color MUTED = HojaMembretada.MUTED;
    private static final DateTimeFormatter GENERADO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final float CUERPO = 8f;

    /** El PDF de la sesión en carta apaisada; {@code reloj} da la fecha de emisión del pie. */
    public byte[] pdf(Clock reloj) {
        var bytes = new ByteArrayOutputStream();
        var hoja = new HojaMembretada("Resultados de la sesión", "Sesión " + sesion, fechaHora,
                LocalDateTime.now(reloj).format(GENERADO));
        float m = HojaMembretada.MARGIN;
        var doc = new Document(PageSize.LETTER.rotate(), m, m, m + HojaMembretada.HEADER_H,
                m + HojaMembretada.FOOTER_H);
        var writer = PdfWriter.getInstance(doc, bytes);
        writer.setPageEvent(hoja);
        doc.addTitle("Resultados de la sesión " + sesion + " · " + evento);
        doc.addCreator("Box Central");
        doc.open();
        cuerpo(doc);
        doc.close();
        return bytes.toByteArray();
    }

    private void cuerpo(Document doc) {
        var titulo = new Paragraph(ExportService.pdfText(evento), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14));
        doc.add(titulo);
        var meta = new Paragraph(ExportService.pdfText("Sesión " + sesion + " · " + fechaHora + " · " + conteo()),
                FontFactory.getFont(FontFactory.HELVETICA, 9, MUTED));
        meta.setSpacingAfter(6);
        doc.add(meta);

        var table = new PdfPTable(new float[] {32, 31, 98, 156, 156, 150, 35, 62});
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        var bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, CUERPO);
        var white = FontFactory.getFont(FontFactory.HELVETICA_BOLD, CUERPO, Color.WHITE);
        add(table, frase("Orden", bold), HEAD, Element.ALIGN_CENTER, 1);
        add(table, frase("Pelea", bold), HEAD, Element.ALIGN_CENTER, 1);
        add(table, frase("División", bold), HEAD, Element.ALIGN_LEFT, 1);
        add(table, frase("Roja", white), RED, Element.ALIGN_LEFT, 1);
        add(table, frase("Azul", white), BLUE, Element.ALIGN_LEFT, 1);
        add(table, frase("Ganador", bold), HEAD, Element.ALIGN_LEFT, 1);
        add(table, frase("Método", bold), HEAD, Element.ALIGN_CENTER, 1);
        add(table, frase("Decisión", bold), HEAD, Element.ALIGN_CENTER, 1);
        for (var f : filas) {
            fila(table, f);
        }
        doc.add(table);
        leyenda(doc);
    }

    private static void fila(PdfPTable table, Fila f) {
        var normal = FontFactory.getFont(FontFactory.HELVETICA, CUERPO);
        var bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, CUERPO);
        var r = f.resultado();
        add(table, frase(String.valueOf(f.orden()), normal), null, Element.ALIGN_CENTER, 1);
        add(table, frase(String.valueOf(f.pelea()), bold), null, Element.ALIGN_CENTER, 1);
        add(table, frase(f.division(), normal), null, Element.ALIGN_LEFT, 1);
        add(table, esquina(f.roja(), f.clubRoja(), r != null && r.ganador() == Ganador.ROJA), null,
                Element.ALIGN_LEFT, 1);
        add(table, esquina(f.azul(), f.clubAzul(), r != null && r.ganador() == Ganador.AZUL), null,
                Element.ALIGN_LEFT, 1);
        if (r == null) {
            var muted = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, CUERPO, MUTED);
            add(table, frase(f.pendiente().texto(), muted), null, Element.ALIGN_LEFT, 3);
            return;
        }
        add(table, ganadorCelda(f), tinte(r.ganador()), Element.ALIGN_LEFT, 1);
        add(table, frase(metodo(f), bold), null, Element.ALIGN_CENTER, 1);
        var decision = new Phrase();
        var sola = decisionSola(f);
        if (!sola.isEmpty()) {
            decision.add(new Chunk(ExportService.pdfText(sola), normal));
        }
        if (f.papel()) {
            if (!sola.isEmpty()) {
                decision.add(new Chunk("\n"));
            }
            decision.add(new Chunk("papel", FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 7, MUTED)));
        }
        add(table, decision, null, Element.ALIGN_CENTER, 1);
    }

    /** Nombre (en negrita si ganó) y debajo el club, pequeño y apagado. */
    private static Phrase esquina(String nombre, String club, boolean gano) {
        var p = new Phrase();
        p.add(new Chunk(ExportService.pdfText(nombre), FontFactory.getFont(
                gano ? FontFactory.HELVETICA_BOLD : FontFactory.HELVETICA, CUERPO)));
        if (!club.isBlank()) {
            p.add(new Chunk("\n" + ExportService.pdfText(club), FontFactory.getFont(FontFactory.HELVETICA, 7, MUTED)));
        }
        return p;
    }

    /** Quién ganó: la esquina en su color y su nombre; con DWO, «Ninguno». */
    private static Phrase ganadorCelda(Fila f) {
        var r = f.resultado();
        var p = new Phrase();
        if (r.ganador() == Ganador.NINGUNO) {
            p.add(new Chunk("Ninguno", FontFactory.getFont(FontFactory.HELVETICA_BOLD, CUERPO, MUTED)));
            return p;
        }
        var color = r.ganador() == Ganador.ROJA ? RED : BLUE;
        p.add(new Chunk(esquina(f), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7, color)));
        p.add(new Chunk("\n" + ExportService.pdfText(ganador(f)), FontFactory.getFont(FontFactory.HELVETICA, CUERPO)));
        return p;
    }

    private static Color tinte(Ganador g) {
        return g == Ganador.ROJA ? RED_TINT : g == Ganador.AZUL ? BLUE_TINT : null;
    }

    private static Phrase frase(String texto, Font font) {
        return new Phrase(ExportService.pdfText(texto), font);
    }

    private static void add(PdfPTable table, Phrase frase, Color fondo, int align, int colspan) {
        var cell = new PdfPCell(frase);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPaddingTop(2.5f);
        cell.setPaddingBottom(4);
        cell.setPaddingLeft(3);
        cell.setPaddingRight(3);
        cell.setBorderWidth(0.4f);
        cell.setBorderColor(HojaMembretada.LINEA);
        cell.setColspan(colspan);
        if (fondo != null) {
            cell.setBackgroundColor(fondo);
        }
        table.addCell(cell);
    }

    /** La leyenda de las siglas en una rejilla sin bordes de 5 columnas: cada sigla con su significado. */
    private static void leyenda(Document doc) {
        var titulo = new Paragraph("Siglas", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f));
        titulo.setSpacingBefore(6);
        doc.add(titulo);
        var table = new PdfPTable(5);
        table.setWidthPercentage(100);
        var bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f);
        var normal = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, MUTED);
        for (var s : LEYENDA) {
            var p = new Phrase();
            p.add(new Chunk(s[0] + " ", bold));
            p.add(new Chunk(ExportService.pdfText(s[1]), normal));
            var cell = new PdfPCell(p);
            cell.setBorder(PdfPCell.NO_BORDER);
            cell.setNoWrap(true);
            cell.setPadding(1.5f);
            table.addCell(cell);
        }
        doc.add(table);
    }

    // ------------------------------------------------------------------ Excel

    private static final List<String> COLUMNAS = List.of("Orden", "Pelea", "División", "Roja", "Club roja", "Azul",
            "Club azul", "Ganador", "Esquina ganadora", "Método", "Decisión", "Papel");
    private static final double[] ANCHOS = {16, 8, 28, 30, 28, 30, 28, 30, 16, 9, 14, 8};

    /** Excel: una hoja «Sesión N» con el evento, la sesión y la fecha arriba, y una fila por combate. */
    public byte[] xlsx() {
        var out = new ByteArrayOutputStream();
        try {
            var wb = new Workbook(out, "Box Central", "1.0");
            hoja(wb.newWorksheet("Sesión " + sesion));
            wb.finish();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private void hoja(Worksheet ws) {
        String[][] arriba = {{"Evento", evento}, {"Sesión", String.valueOf(sesion)}, {"Fecha y hora", fechaHora},
            {"Combates", conteo()}};
        int desde = SvgLogo.enExcel(ws);
        for (int i = 0; i < arriba.length; i++) {
            ws.value(desde + i, 0, arriba[i][0]);
            if (i == 1) {
                ws.value(desde + i, 1, sesion);
            } else {
                ws.value(desde + i, 1, arriba[i][1]);
            }
            ws.style(desde + i, 0).bold().set();
        }
        int head = desde + arriba.length + 1;
        for (int c = 0; c < COLUMNAS.size(); c++) {
            ws.value(head, c, COLUMNAS.get(c));
            var style = ws.style(head, c).bold().horizontalAlignment("center");
            if (c == 3 || c == 4) {
                style.fillColor(ExportService.XLSX_RED).fontColor(org.dhatim.fastexcel.Color.WHITE);
            } else if (c == 5 || c == 6) {
                style.fillColor(ExportService.XLSX_BLUE).fontColor(org.dhatim.fastexcel.Color.WHITE);
            } else {
                style.fillColor(ExportService.XLSX_HEAD);
            }
            style.set();
            ws.width(c, ANCHOS[c]);
        }
        int r = head + 1;
        for (var f : filas) {
            ws.value(r, 0, f.orden());
            ws.value(r, 1, f.pelea());
            ws.value(r, 2, f.division());
            ws.value(r, 3, f.roja());
            ws.value(r, 4, f.clubRoja());
            ws.value(r, 5, f.azul());
            ws.value(r, 6, f.clubAzul());
            if (f.resultado() == null) {
                ws.value(r, 7, f.pendiente().texto());
            } else {
                ws.value(r, 7, ganador(f));
                ws.value(r, 8, esquina(f));
                ws.value(r, 9, metodo(f));
                ws.value(r, 10, decisionSola(f));
                ws.value(r, 11, f.papel() ? "papel" : "");
            }
            ws.range(r, 0, r, 1).style().horizontalAlignment("center").set();
            r++;
        }
        r++;
        ws.value(r, 0, "Siglas");
        ws.style(r, 0).bold().set();
        for (var s : LEYENDA) {
            r++;
            ws.value(r, 0, s[0]);
            ws.value(r, 1, s[1]);
        }
    }

    private static String nn(String s) {
        return s == null ? "" : s;
    }
}
