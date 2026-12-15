package com.sigebox.central.export;

import java.awt.Color;
import java.io.OutputStream;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfGState;
import org.openpdf.text.pdf.PdfTemplate;
import org.openpdf.text.pdf.PdfTransparencyGroup;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Hoja membretada de Box Central para cualquier PDF que exporte la central: en cada página el logo
 * grande y desvanecido detrás del contenido, el encabezado (logo pequeño, «Box Central», subtítulo y
 * dos datos a la derecha, línea fina) y el pie con la fecha de emisión y el número de página. Quien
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

    static final Color MUTED = new Color(0x5C, 0x5A, 0x55);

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

        float logoH = 46;
        logo.draw(cb, left, top - logoH, logoH, false);
        float textX = left + (float) logo.widthFor(logoH) + 10;
        text(cb, "Box Central", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 22), textX, top - 24, Element.ALIGN_LEFT);
        text(cb, subtitulo, FontFactory.getFont(FontFactory.HELVETICA, 10, MUTED), textX, top - 40, Element.ALIGN_LEFT);
        text(cb, derechaArriba, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16), right, top - 22, Element.ALIGN_RIGHT);
        if (derechaAbajo != null) {
            text(cb, derechaAbajo, FontFactory.getFont(FontFactory.HELVETICA, 11), right, top - 40, Element.ALIGN_RIGHT);
        }
        cb.saveState();
        cb.setLineWidth(0.5f);
        cb.setColorStroke(MUTED);
        cb.moveTo(left, top - HEADER_H + 8);
        cb.lineTo(right, top - HEADER_H + 8);
        cb.stroke();
        cb.restoreState();

        pie(cb, left, right, MARGIN + FOOTER_H);
        var small = FontFactory.getFont(FontFactory.HELVETICA, 9, MUTED);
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

    static void text(PdfContentByte cb, String s, Font font, float x, float y, int align) {
        ColumnText.showTextAligned(cb, align, new Phrase(ExportService.pdfText(s), font), x, y, 0);
    }
}
