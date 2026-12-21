package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.ResultServiceTest;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PRStream;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfReader;
import org.w3c.dom.Element;

/**
 * DSK-106 (spec 013): los PDF, el CSV y el Excel con la marca v7. La hoja membretada lleva el logo SIGEBOX (el ring
 * con la esquina roja y la azul) en el encabezado y desvanecido de fondo, el encabezado en marino, y las esquinas de
 * las tablas en el Rojo y el Azul de la marca. Datos inventados.
 */
class MarcaV7Test {

    private static final int MARINO = 0x0A1F44;
    private static final int ROJO = 0xB22234;
    private static final int AZUL = 0x1F4FA8;
    private static final int TEXTO_2 = 0x2E3D5F;
    /** El rojo de los guantes (logo anterior) y las esquinas v4/v5 que la v7 retira. */
    private static final int[] VIEJOS = {0xFF1800, 0x9F2241, 0x266CB4, 0x5C5A55};
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-01T16:30:00Z"),
            ZoneId.of("America/Mexico_City"));

    @TempDir
    Path dir;

    private Database db;
    private ResultSheet sheet;

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        var ref = ResultServiceTest.Reference.load();
        ref.into(db, EstadoPelea.TERMINADA);
        sheet = servicio(db).sheet(ref.pelea().id());
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    private static ResultService servicio(Database db) {
        return new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
    }

    private static byte[] hojaSola() {
        var out = new ByteArrayOutputStream();
        var doc = new HojaMembretada("Reporte", "Evento", "01/12/2026", "01/12/2026 10:30").abrir(out, 0, "Prueba");
        for (int i = 1; i <= 60; i++) {
            doc.add(new Paragraph("Renglón " + i, FontFactory.getFont(FontFactory.HELVETICA, 11)));
        }
        doc.close();
        return out.toByteArray();
    }

    /** Las rutas (relleno y d) de un SVG, en orden. */
    private static List<String> rutas(byte[] svg) throws Exception {
        var f = DocumentBuilderFactory.newInstance();
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var nodes = f.newDocumentBuilder().parse(new ByteArrayInputStream(svg)).getElementsByTagName("path");
        var out = new ArrayList<String>();
        for (int i = 0; i < nodes.getLength(); i++) {
            var el = (Element) nodes.item(i);
            out.add(el.getAttribute("fill").toLowerCase() + " " + el.getAttribute("d"));
        }
        return out;
    }

    private static String pagina(PdfReader reader, int p) throws Exception {
        return new String(reader.getPageContent(p), StandardCharsets.ISO_8859_1);
    }

    /** El contenido de los XObject de la página: ahí va el logo de fondo. */
    private static String xobjects(PdfReader reader, int p) throws Exception {
        var res = reader.getPageN(p).getAsDict(PdfName.RESOURCES);
        var xo = res == null ? null : res.getAsDict(PdfName.XOBJECT);
        var out = new StringBuilder();
        if (xo != null) {
            for (var key : xo.getKeys()) {
                var s = (PRStream) PdfReader.getPdfObject(xo.get(key));
                out.append(new String(PdfReader.getStreamBytes(s), StandardCharsets.ISO_8859_1)).append('\n');
            }
        }
        return out.toString();
    }

    private static final Pattern RG = Pattern.compile("([0-9.]+) ([0-9.]+) ([0-9.]+) rg");

    private static boolean mismo(java.util.regex.Matcher m, int rgb) {
        int[] want = {(rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(Math.round(Float.parseFloat(m.group(i + 1)) * 255) - want[i]) > 1) {
                return false;
            }
        }
        return true;
    }

    /** Cuántas veces se rellena con el color {@code rgb} (±1 por redondeo). */
    private static long fills(String content, int rgb) {
        var m = RG.matcher(content);
        long n = 0;
        while (m.find()) {
            if (mismo(m, rgb)) {
                n++;
            }
        }
        return n;
    }

    /** El último color de relleno puesto antes de mostrar {@code texto}. */
    private static int colorDe(String content, String texto) {
        int at = content.indexOf("(" + texto);
        assertTrue(at >= 0, "no se pinta «" + texto + "»");
        var m = RG.matcher(content.substring(0, at));
        int rgb = -1;
        while (m.find()) {
            rgb = 0;
            for (int i = 0; i < 3; i++) {
                rgb = rgb << 8 | Math.round(Float.parseFloat(m.group(i + 1)) * 255);
            }
        }
        return rgb;
    }

    private static void sinColoresViejos(String content, String donde) {
        for (int viejo : VIEJOS) {
            assertEquals(0, fills(content, viejo), donde + ": usa el color retirado " + Integer.toHexString(viejo));
        }
    }

    @Test
    void laHojaMembretadaLlevaElLogoV7() throws Exception {
        var docs = Files.readAllBytes(Path.of("..", "docs", "design", "logo", "sigebox.svg"));
        assertEquals(rutas(docs), rutas(SvgLogo.SVG.getBytes(StandardCharsets.UTF_8)),
                "SvgLogo lleva el dibujo de docs/design/logo/sigebox.svg tal cual");
        var colores = SvgLogo.load().colores();
        assertEquals(java.util.Set.of("#0a1f44", "#b22234", "#1f4fa8"), java.util.Set.copyOf(colores),
                "el ring marino, la esquina roja y la azul, «BOX» en rojo");

        for (var pdf : new byte[][] {hojaSola(), new ExportService(RELOJ).pdf(sheet)}) {
            var reader = new PdfReader(pdf);
            for (int p = 1; p <= reader.getNumberOfPages(); p++) {
                var encabezado = pagina(reader, p);
                var fondo = xobjects(reader, p);
                for (var c : new String[] {encabezado, fondo}) {
                    assertTrue(fills(c, ROJO) >= 2, "p" + p + ": la esquina roja y «BOX» en Rojo esquina");
                    assertTrue(fills(c, AZUL) >= 1, "p" + p + ": la esquina azul en Azul esquina");
                    assertTrue(fills(c, MARINO) >= 1, "p" + p + ": el ring en marino");
                    assertEquals(0, fills(c, 0xFF1800), "p" + p + ": sin el rojo de los guantes");
                }
            }
            reader.close();
        }
    }

    @Test
    void losPdfUsanMarinoYLosColoresDeEsquina() throws Exception {
        var export = new ExportService(RELOJ);
        var pelea = new PdfReader(export.pdf(sheet));
        var c = pagina(pelea, 1);
        pelea.close();
        assertEquals(MARINO, colorDe(c, "Box Central"), "el título del encabezado en marino");
        assertEquals(MARINO, colorDe(c, "Pelea " + sheet.pelea().id()), "el dato del encabezado en marino");
        assertEquals(TEXTO_2, colorDe(c, "Generado"), "el pie en texto secundario");
        long celdas = (long) sheet.rows().size() * (sheet.pelea().rounds() + 1);
        assertTrue(fills(c, ROJO) >= celdas, "puntos de la Roja en Rojo esquina");
        assertTrue(fills(c, AZUL) >= celdas, "puntos de la Azul en Azul esquina");
        assertTrue(fills(c, 0xF7E9EA) >= celdas, "sombreado en Rojo suave");
        assertTrue(fills(c, 0xE7EDF7) >= celdas, "sombreado en Azul suave");
        sinColoresViejos(c, "hoja de resultado");

        var sesion = new PdfReader(ReporteSesionTest.dieciseis().pdf(RELOJ));
        for (int p = 1; p <= sesion.getNumberOfPages(); p++) {
            var s = pagina(sesion, p);
            assertEquals(MARINO, colorDe(s, "Box Central"), "sesión p" + p + ": encabezado en marino");
            assertTrue(fills(s, ROJO) >= 2 && fills(s, AZUL) >= 1, "sesión p" + p + ": esquinas de la marca");
            sinColoresViejos(s, "sesión p" + p);
        }
        sesion.close();

        var estilos = partes(export.xlsx(sheet)).get("xl/styles.xml");
        assertTrue(estilos.contains("FFB22234") && estilos.contains("FF1F4FA8"), "Excel: esquinas de la marca");
        assertTrue(!estilos.contains("FF9F2241") && !estilos.contains("FF266CB4"), "Excel: sin las esquinas v4");
    }

    private Map<String, String> partes(byte[] xlsx) throws Exception {
        var file = Files.write(dir.resolve("partes.xlsx"), xlsx);
        var out = new HashMap<String, String>();
        try (var zip = new ZipFile(file.toFile())) {
            for (var e : java.util.Collections.list(zip.entries())) {
                try (var in = zip.getInputStream(e)) {
                    out.put(e.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
        }
        return out;
    }

    /**
     * Capturas para design-critic: escribe en {@code SIGEBOX_SCREENSHOTS} la hoja de una pelea, el reporte del
     * evento y el de una sesión, y la primera página de cada uno como PNG (qlmanage, solo macOS). No corre en CI.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeLosPdfV7() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var export = new ExportService(RELOJ);
        var p = sheet.pelea();
        var segunda = new ResultSheet(new com.sigebox.core.model.Pelea("pelea-ref-002", "Carlos Peña", "Diego Ruiz",
                p.rounds(), p.jueces(), p.estado(), p.fecha()), sheet.resultado(), sheet.headline(), sheet.rows(),
                null);
        var evento = new ReporteEvento("Función de prueba", p.fecha(), List.of(
                ReporteEvento.Entrada.cerrada(1, sheet),
                ReporteEvento.Entrada.cerrada(2, segunda),
                ReporteEvento.Entrada.saltada(3, "Raúl Soto", "Iván Cruz")));
        var pdfs = Map.of(
                "pelea.pdf", export.pdf(sheet),
                "reporte-evento.pdf", export.pdf(evento),
                "reporte-sesion.pdf", ReporteSesionTest.dieciseis().pdf(RELOJ));
        for (var e : pdfs.entrySet()) {
            var pdf = Files.write(out.resolve(e.getKey()), e.getValue());
            if (System.getProperty("os.name").startsWith("Mac")) {
                var proc = new ProcessBuilder("qlmanage", "-t", "-s", "1600", "-o", out.toString(), pdf.toString())
                        .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                proc.waitFor(60, TimeUnit.SECONDS);
            }
        }
    }
}
