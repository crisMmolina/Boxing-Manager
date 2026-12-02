package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.ResultServiceTest;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PdfDictionary;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfNumber;
import org.openpdf.text.pdf.PRStream;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/** DSK-068: todo PDF de la central va en hoja membretada, con el logo de fondo desvanecido. */
class HojaMembretadaTest {

    private static final ZoneId MX = ZoneId.of("America/Mexico_City");
    /** 1 de diciembre de 2026, 10:30 en la Ciudad de México. */
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-01T16:30:00Z"), MX);
    private static final String EMITIDO = "01/12/2026 10:30";

    @TempDir
    Path dir;

    private Database db;
    private ResultSheet sheet;

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        var ref = ResultServiceTest.Reference.load();
        ref.into(db, EstadoPelea.TERMINADA);
        var service = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        sheet = service.sheet(ref.pelea().id());
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    /** Un PDF de varias páginas con la hoja membretada sola, como lo usará cualquier otro reporte. */
    private static byte[] variasPaginas() {
        var out = new ByteArrayOutputStream();
        var doc = new HojaMembretada("Reporte", "Evento", "01/12/2026", EMITIDO).abrir(out, 0, "Prueba");
        var font = FontFactory.getFont(FontFactory.HELVETICA, 11);
        for (int i = 1; i <= 120; i++) {
            doc.add(new Paragraph("Renglón " + i, font));
        }
        doc.close();
        return out.toByteArray();
    }

    private static String content(PdfReader reader, int page) throws Exception {
        return new String(reader.getPageContent(page), StandardCharsets.ISO_8859_1);
    }

    /** Nombre del ExtGState de la página con opacidad de relleno ≤ 10 %, o null. */
    private static String gsDesvanecido(PdfReader reader, int page) {
        var res = reader.getPageN(page).getAsDict(PdfName.RESOURCES);
        var states = res == null ? null : res.getAsDict(PdfName.EXTGSTATE);
        if (states == null) {
            return null;
        }
        for (var key : states.getKeys()) {
            PdfDictionary gs = states.getAsDict(key);
            PdfNumber ca = gs == null ? null : gs.getAsNumber(new PdfName("ca"));
            if (ca != null && ca.floatValue() > 0 && ca.floatValue() <= 0.1f) {
                return key.toString();
            }
        }
        return null;
    }

    /** La marca: el XObject que se pinta con el gs desvanecido, su lugar (cm) y su caja. */
    private record Marca(float x, float y, float w, float h, boolean grupo, long curvas) { }

    private static final Pattern DO = Pattern.compile(
            "1 0 0 1 ([-0-9.]+) ([-0-9.]+) cm\\s*(/\\S+) Do");

    private static Marca marca(PdfReader reader, int page, String content, String gs) throws Exception {
        int at = content.indexOf(gs + " gs");
        var m = DO.matcher(content.substring(at, content.indexOf("\nQ", at)));
        assertTrue(m.find(), "página " + page + ": el gs desvanecido no pinta el logo");
        var res = reader.getPageN(page).getAsDict(PdfName.RESOURCES);
        var xo = (PRStream) PdfReader.getPdfObject(res.getAsDict(PdfName.XOBJECT).get(new PdfName(m.group(3).substring(1))));
        var box = xo.getAsArray(PdfName.BBOX);
        var body = new String(PdfReader.getStreamBytes(xo), StandardCharsets.ISO_8859_1);
        return new Marca(Float.parseFloat(m.group(1)), Float.parseFloat(m.group(2)),
                box.getAsNumber(2).floatValue() - box.getAsNumber(0).floatValue(),
                box.getAsNumber(3).floatValue() - box.getAsNumber(1).floatValue(),
                xo.get(PdfName.GROUP) != null, body.lines().filter(l -> l.endsWith(" c")).count());
    }

    private static void marcaDeAguaEnCadaPagina(byte[] pdf, int minPaginas) throws Exception {
        var reader = new PdfReader(pdf);
        int pages = reader.getNumberOfPages();
        assertTrue(pages >= minPaginas, "páginas: " + pages);
        var size = reader.getPageSizeWithRotation(1);
        float util = size.getWidth() - 2 * HojaMembretada.MARGIN;
        float cuerpo = size.getHeight() - 2 * HojaMembretada.MARGIN - HojaMembretada.HEADER_H;
        for (int p = 1; p <= pages; p++) {
            var gs = gsDesvanecido(reader, p);
            assertTrue(gs != null, "página " + p + ": sin ExtGState con opacidad ≤ 0.1");
            var c = content(reader, p);
            assertTrue(c.contains(gs + " gs"), "página " + p + ": el gs desvanecido no se usa");
            var m = marca(reader, p, c, gs);
            assertTrue(m.curvas() > 50, "página " + p + ": la marca es el logo en vector; curvas " + m.curvas());
            assertTrue(m.grupo(), "página " + p + ": la marca va en un grupo de transparencia");
            assertTrue(m.w() <= 0.7f * util && (m.w() >= 0.5f * util || m.h() >= 0.85f * cuerpo),
                    "página " + p + ": la marca mide " + m.w() + "×" + m.h() + " en " + util + "×" + cuerpo);
            assertTrue(Math.abs(m.x() + m.w() / 2 - size.getWidth() / 2) < 1, "página " + p + ": centrada");
            assertTrue(m.y() >= HojaMembretada.MARGIN && m.y() + m.h() <= size.getHeight() - HojaMembretada.MARGIN
                    - HojaMembretada.HEADER_H + 8, "página " + p + ": cabe entre el membrete y el pie");
        }
        reader.close();
    }

    @Test
    void cadaPaginaLlevaElLogoDeFondoDesvanecido() throws Exception {
        marcaDeAguaEnCadaPagina(variasPaginas(), 3);
        marcaDeAguaEnCadaPagina(new ExportService(RELOJ).pdf(sheet), 1);
    }

    @Test
    void laMarcaDeAguaVaDebajoDelTexto() throws Exception {
        for (var pdf : new byte[][] {variasPaginas(), new ExportService(RELOJ).pdf(sheet)}) {
            var reader = new PdfReader(pdf);
            for (int p = 1; p <= reader.getNumberOfPages(); p++) {
                var gs = gsDesvanecido(reader, p);
                var c = content(reader, p);
                int marca = gs == null ? -1 : c.indexOf(gs + " gs");
                int texto = c.indexOf("BT");
                assertTrue(marca >= 0 && marca < texto,
                        "página " + p + ": la marca (" + marca + ") va antes que el primer texto (" + texto + ")");
                assertTrue(c.indexOf("\nQ", marca) < texto, "página " + p + ": la opacidad se cierra antes del texto");
            }
            reader.close();
        }
    }

    @Test
    void cadaPaginaLlevaMembreteYPieConNumeroYFecha() throws Exception {
        for (var pdf : new byte[][] {variasPaginas(), new ExportService(RELOJ).pdf(sheet)}) {
            var reader = new PdfReader(pdf);
            for (int p = 1; p <= reader.getNumberOfPages(); p++) {
                var text = new PdfTextExtractor(reader).getTextFromPage(p);
                assertTrue(text.lines().anyMatch(l -> l.strip().equals("Box Central")), "membrete p" + p + ": " + text);
                assertTrue(text.contains("Página " + p), "pie p" + p + ": " + text);
                assertTrue(text.contains("Generado " + EMITIDO), "fecha de emisión p" + p + ": " + text);
                var c = content(reader, p);
                var linea = Pattern.compile("(?m)^([0-9.]+) w$").matcher(c);
                boolean fina = false;
                while (linea.find()) {
                    fina |= Float.parseFloat(linea.group(1)) <= 0.75f;
                }
                assertTrue(fina, "p" + p + ": el membrete lleva una línea fina");
            }
            reader.close();
        }
    }

    @Test
    void elTextoSigueSiendoExtraibleConLasCifras() throws Exception {
        var reader = new PdfReader(new ExportService(RELOJ).pdf(sheet));
        var text = new PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();
        assertTrue(text.contains("39-37") && text.contains("37-39"), text);
        assertTrue(text.contains(ExportService.pdfText(sheet.headline())), text);
    }
}
