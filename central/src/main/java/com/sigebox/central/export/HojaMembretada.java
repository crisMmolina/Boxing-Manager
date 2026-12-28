package com.sigebox.central.export;

import java.awt.Color;
import java.io.OutputStream;
import java.util.List;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfGState;
import org.openpdf.text.pdf.PdfTemplate;
import org.openpdf.text.pdf.PdfTransparencyGroup;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Hoja membretada de Box Central para cualquier PDF que exporte la central, con la marca v7 (spec 013): en
 * cada página el logo SIGEBOX grande y desvanecido detrás del contenido, el encabezado en marino (logo, «Box
 * Central» en Montserrat, subtítulo y dos datos a la derecha, filete marino con la esquina roja y la azul) y el
 * pie con la fecha de emisión y el número de página. Quien
 * necesite algo más en el pie (las firmas de la hoja de resultado) extiende {@link #pie}.
 */
class HojaMembretada extends PdfPageEventHelper {

    static final float MARGIN = 36;
    static final float HEADER_H = 64;
    /** Alto del pie sin nada extra: la fecha de emisión y la página. */
    static final float FOOTER_H = 20;

    /** Opacidad del logo de fondo: se adivina, no compite con el texto ni con la tabla. */
    static final float MARCA_OPACIDAD = 0.06f;
    /** Ancho del logo de fondo respecto al ancho útil de la página. */
    static final float MARCA_ANCHO = 0.6f;

    /** Colores de la marca v7 (docs/design/v7.md §2.1, tema claro: el papel es blanco). */
    static final Color MARINO = new Color(0x0A, 0x1F, 0x44);
    static final Color ROJO = new Color(0xB2, 0x22, 0x34);
    static final Color AZUL = new Color(0x1F, 0x4F, 0xA8);
    static final Color ROJO_SUAVE = new Color(0xF7, 0xE9, 0xEA);
    static final Color AZUL_SUAVE = new Color(0xE7, 0xED, 0xF7);
    static final Color NIEBLA = new Color(0xF3, 0xF5, 0xF9);
    static final Color LINEA = new Color(0xE5, 0xE9, 0xEE);
    /** Texto secundario v7 ({@code texto-2}): subtítulos, pie y notas. */
    static final Color MUTED = new Color(0x2E, 0x3D, 0x5F);

    /** Montserrat de la central (DSK-099), incrustada: ExtraBold para títulos, Medium para el texto. */
    static final BaseFont MONTSERRAT_EXTRABOLD = fuente("Montserrat-ExtraBold.ttf");
    static final BaseFont MONTSERRAT_MEDIUM = fuente("Montserrat-Medium.ttf");

    private String subtitulo;
    private String derechaArriba;
    private String derechaAbajo;
    private final String emitido;
    private final SvgLogo logo = SvgLogo.load();
    /** El logo de fondo, dibujado una vez y reutilizado en cada página. */
    private PdfTemplate marca;

    /**
     * @param subtitulo     bajo «Box Central» (p. ej. «Hoja de resultado»)
     * @param derechaArriba dato principal a la derecha del encabezado (p. ej. «Pelea 12»)
     * @param derechaAbajo  segundo dato a la derecha (p. ej. la fecha de la pelea); puede ser null
     * @param emitido       fecha y hora de emisión ya formateada, la misma en todas las páginas
     */
    HojaMembretada(String subtitulo, String derechaArriba, String derechaAbajo, String emitido) {
        this.subtitulo = subtitulo;
        this.derechaArriba = derechaArriba;
        this.derechaAbajo = derechaAbajo;
        this.emitido = emitido;
    }

    /**
     * Cambia el encabezado a partir de la página que sigue (llamar justo después de {@code newPage()}):
     * el reporte del evento pasa del resumen a la hoja de cada pelea en un mismo documento.
     */
    void encabezado(String subtitulo, String derechaArriba, String derechaAbajo) {
        this.subtitulo = subtitulo;
        this.derechaArriba = derechaArriba;
        this.derechaAbajo = derechaAbajo;
    }

    /**
     * Abre un A4 apaisado con los márgenes del membrete y esta hoja en cada página.
     *
     * @param pieExtra alto que el pie necesita además de la fecha y la página (0 si nada)
     */
    Document abrir(OutputStream out, float pieExtra, String titulo) {
        var doc = new Document(PageSize.A4.rotate(), MARGIN, MARGIN, MARGIN + HEADER_H,
                MARGIN + FOOTER_H + pieExtra);
        var writer = PdfWriter.getInstance(doc, out);
        writer.setPageEvent(this);
        doc.addTitle(titulo);
        doc.addCreator("Box Central");
        doc.open();
        return doc;
    }

    @Override
    public void onEndPage(PdfWriter writer, Document doc) {
        var page = doc.getPageSize();
        float left = MARGIN;
        float right = page.getWidth() - MARGIN;
        float top = page.getHeight() - MARGIN;
        marcaDeAgua(writer, page.getWidth(), page.getHeight(), right - left);

        var cb = writer.getDirectContent();

        // Logo SIGEBOX a la izquierda, un filete marino y el nombre de la app: la marca y Box Central.
        float logoH = 30;
        float logoY = top - 40;
        logo.draw(cb, left, logoY, logoH, false);
        float sepX = left + (float) logo.widthFor(logoH) + 12;
        cb.saveState();
        cb.setLineWidth(0.75f);
        cb.setColorStroke(LINEA);
        cb.moveTo(sepX, logoY - 2);
        cb.lineTo(sepX, logoY + logoH + 2);
        cb.stroke();
        cb.restoreState();
        float textX = sepX + 12;
        text(cb, "Box Central", new Font(MONTSERRAT_EXTRABOLD, 18, Font.NORMAL, MARINO), textX, top - 22,
                Element.ALIGN_LEFT);
        text(cb, subtitulo, new Font(MONTSERRAT_MEDIUM, 10, Font.NORMAL, MUTED), textX, top - 38, Element.ALIGN_LEFT);
        float izquierda = textX + Math.max(MONTSERRAT_EXTRABOLD.getWidthPoint("Box Central", 18),
                MONTSERRAT_MEDIUM.getWidthPoint(ExportService.pdfText(subtitulo), 10));
        var titulo = ajustar(derechaArriba, right - izquierda - 20);
        var fuenteTitulo = new Font(MONTSERRAT_EXTRABOLD, titulo.cuerpo(), Font.NORMAL, MARINO);
        for (int i = 0; i < titulo.renglones().size(); i++) {
            // El último renglón queda en la línea de siempre; si hay dos, el primero sube.
            float sube = (titulo.renglones().size() - 1 - i) * (titulo.cuerpo() + 2);
            text(cb, titulo.renglones().get(i), fuenteTitulo, right, top - 22 + sube, Element.ALIGN_RIGHT);
        }
        if (derechaAbajo != null) {
            text(cb, derechaAbajo, new Font(MONTSERRAT_MEDIUM, 10, Font.NORMAL, MUTED), right, top - 38,
                    Element.ALIGN_RIGHT);
        }
        // Filete marino bajo el encabezado, con la esquina roja y la azul en sus extremos.
        float y = top - HEADER_H + 8;
        cb.saveState();
        cb.setLineWidth(0.75f);
        cb.setColorStroke(MARINO);
        cb.moveTo(left, y);
        cb.lineTo(right, y);
        cb.stroke();
        cb.setColorFill(ROJO);
        cb.rectangle(left, y - 1, 28, 2.5f);
        cb.fill();
        cb.setColorFill(AZUL);
        cb.rectangle(right - 28, y - 1, 28, 2.5f);
        cb.fill();
        cb.restoreState();

        pie(cb, left, right, MARGIN + FOOTER_H);
        var small = new Font(MONTSERRAT_MEDIUM, 8, Font.NORMAL, MUTED);
        text(cb, "Generado " + emitido + " · Box Central", small, left, MARGIN, Element.ALIGN_LEFT);
        text(cb, "Página " + writer.getPageNumber(), small, right, MARGIN, Element.ALIGN_RIGHT);
    }

    /**
     * El logo grande, centrado en el cuerpo de la página y desvanecido, en la capa de debajo: todo el
     * contenido (texto, tablas, sombreados) se pinta encima y conserva su contraste. Va en un grupo de
     * transparencia para que las piezas del logo que se enciman no se oscurezcan entre sí. Mide el
     * {@link #MARCA_ANCHO} del ancho útil, salvo que así no quepa entre el membrete y el pie.
     */
    private void marcaDeAgua(PdfWriter writer, float pageW, float pageH, float util) {
        float arriba = pageH - MARGIN - HEADER_H + 8;
        float abajo = MARGIN + FOOTER_H;
        double alto = arriba - abajo - 12;
        double w = Math.min(util * MARCA_ANCHO, alto * logo.widthFor(1));
        double h = logo.heightFor(w);
        if (marca == null) {
            marca = writer.getDirectContent().createTemplate((float) w, (float) h);
            marca.setGroup(new PdfTransparencyGroup());
            logo.draw(marca, 0, 0, h, false);
        }
        var gs = new PdfGState();
        gs.setFillOpacity(MARCA_OPACIDAD);
        gs.setStrokeOpacity(MARCA_OPACIDAD);
        var under = writer.getDirectContentUnder();
        under.saveState();
        under.setGState(gs);
        under.addTemplate(marca, (float) (pageW - w) / 2, (float) (abajo + (arriba - abajo - h) / 2));
        under.restoreState();
    }

    /** Lo que va en el pie por encima de la fecha y la página; {@code base} es su borde inferior. */
    protected void pie(PdfContentByte cb, float left, float right, float base) {
    }

    private static BaseFont fuente(String archivo) {
        var ruta = "/com/sigebox/central/fonts/" + archivo;
        try (var in = HojaMembretada.class.getResourceAsStream(ruta)) {
            if (in == null) {
                throw new IllegalStateException("falta " + ruta);
            }
            return BaseFont.createFont(archivo, BaseFont.CP1252, BaseFont.EMBEDDED, false, in.readAllBytes(), null);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("no se pudo leer " + ruta, e);
        }
    }

    /** Un título ya medido: sus renglones (uno o dos) y su cuerpo en puntos. */
    record Ajustado(List<String> renglones, float cuerpo) { }

    /** Cuerpo del dato de la derecha y el mínimo que se lee impreso. */
    private static final float DERECHA = 16;
    private static final float DERECHA_MIN = 10;

    /**
     * Achica {@code s} hasta que quepa en {@code ancho}. Si ni en el cuerpo mínimo cabe, lo parte en dos renglones por
     * una palabra; lo que sobre del segundo se corta con «...» (DSK-141).
     */
    static Ajustado ajustar(String s, float ancho) {
        var texto = ExportService.pdfText(s);
        for (float c = DERECHA; c >= DERECHA_MIN; c--) {
            if (cabe(texto, c, ancho)) {
                return new Ajustado(List.of(texto), c);
            }
        }
        int corte = -1;
        for (int i = texto.indexOf(' '); i > 0 && cabe(texto.substring(0, i), DERECHA_MIN, ancho); i = texto.indexOf(' ', i + 1)) {
            corte = i;
        }
        if (corte < 0) {
            return new Ajustado(List.of(cortado(texto, ancho)), DERECHA_MIN);
        }
        return new Ajustado(List.of(texto.substring(0, corte), cortado(texto.substring(corte + 1), ancho)), DERECHA_MIN);
    }

    private static boolean cabe(String s, float cuerpo, float ancho) {
        return MONTSERRAT_EXTRABOLD.getWidthPoint(s, cuerpo) <= ancho;
    }

    /** {@code s} entero si cabe en el cuerpo mínimo; si no, lo que quepa y «...». */
    private static String cortado(String s, float ancho) {
        if (cabe(s, DERECHA_MIN, ancho)) {
            return s;
        }
        int fin = s.length();
        while (fin > 0 && !cabe(s.substring(0, fin).strip() + "...", DERECHA_MIN, ancho)) {
            fin--;
        }
        return s.substring(0, fin).strip() + "...";
    }

    static void text(PdfContentByte cb, String s, Font font, float x, float y, int align) {
        ColumnText.showTextAligned(cb, align, new Phrase(ExportService.pdfText(s), font), x, y, 0);
    }
}
