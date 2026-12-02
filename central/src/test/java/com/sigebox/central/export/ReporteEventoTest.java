package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DescuentoRepository;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.ResultServiceTest;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Terminacion;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/**
 * DSK-069: el reporte del evento junta las hojas de sus peleas cerradas, en el orden de la cartelera,
 * en PDF, CSV y Excel. No calcula nada: cada número sale del {@link ResultSheet} de su pelea.
 */
class ReporteEventoTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-01T16:30:00Z"),
            ZoneId.of("America/Mexico_City"));

    @TempDir
    Path dir;

    private Database db;
    private final ExportService export = new ExportService(RELOJ);
    /** La pelea de referencia, tal cual. */
    private ResultSheet ref;
    /** Variante: la de referencia con otros peleadores y un descuento de 1 a la roja en el round 2. */
    private ResultSheet segunda;

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        var r = ResultServiceTest.Reference.load();
        r.into(db, EstadoPelea.TERMINADA);
        var service = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        var id = r.pelea().id();
        ref = service.sheet(id);
        new DescuentoRepository(db).save(id, 2, Esquina.ROJA, 1L);
        var conDescuento = service.sheet(id);
        var p = ref.pelea();
        segunda = new ResultSheet(new Pelea("pelea-ref-002", "Carlos Peña", "Diego Ruiz", p.rounds(), p.jueces(),
                p.estado(), p.fecha()), conDescuento.resultado(), conDescuento.headline(), conDescuento.rows(), null);
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    /** 3 peleas, a propósito en desorden: 2 cerradas y la 3 saltada. */
    private ReporteEvento evento() {
        return new ReporteEvento("Función de prueba", "2026-10-24", List.of(
                ReporteEvento.Entrada.saltada(3, "Raúl Soto", "Iván Cruz"),
                ReporteEvento.Entrada.cerrada(2, segunda),
                ReporteEvento.Entrada.cerrada(1, ref)));
    }

    private static List<String> pages(byte[] pdf) throws Exception {
        assertTrue(pdf.length > 4 && new String(pdf, 0, 4, StandardCharsets.US_ASCII).equals("%PDF"), "es un PDF");
        var reader = new PdfReader(pdf);
        var out = new ArrayList<String>();
        var extractor = new PdfTextExtractor(reader);
        for (int i = 1; i <= reader.getNumberOfPages(); i++) {
            out.add(extractor.getTextFromPage(i));
        }
        reader.close();
        return out;
    }

    @Test
    void pdfTraeResumenDeTresPeleasYDosDetalles() throws Exception {
        var pages = pages(export.pdf(evento()));
        assertEquals(3, pages.size(), "resumen + 2 detalles");

        var resumen = pages.get(0);
        assertTrue(resumen.contains("Box Central") && resumen.contains("Reporte del evento"), resumen);
        assertTrue(resumen.contains("Función de prueba") && resumen.contains("2026-10-24"), resumen);
        assertTrue(resumen.contains("Resumen"), resumen);
        assertFalse(resumen.contains("Esquina Roja"), "el resumen no es un detalle");
        // las 3 filas, en el orden de la cartelera
        int carlos = resumen.indexOf("Carlos Peña");
        int raul = resumen.indexOf("Raúl Soto");
        assertTrue(carlos > 0 && raul > carlos, resumen);
        assertTrue(resumen.contains("Iván Cruz") && resumen.contains("Diego Ruiz"), resumen);
        assertTrue(resumen.contains("Saltada"), resumen);
        // ganador, decisión y descuentos salen de cada hoja
        assertTrue(resumen.contains(ExportService.pdfText(ref.headline())), resumen);
        assertTrue(resumen.contains(ExportService.pdfText(segunda.headline())), resumen);
        assertTrue(resumen.contains("Dividida"), resumen);
        assertTrue(resumen.contains("R2 Roja -1"), resumen);

        assertTrue(pages.get(1).contains("Esquina Roja") && pages.get(1).contains("39-37"), pages.get(1));
        assertTrue(pages.get(2).contains("Carlos Peña") && pages.get(2).contains("38-37"), pages.get(2));
        assertTrue(pages.get(2).contains("Descuentos: round 2 Roja -1"), pages.get(2));
    }

    @Test
    void elDetalleEsIgualAlPdfDeLaPelea() throws Exception {
        var pages = pages(export.pdf(evento()));
        var sola = pages(export.pdf(ref)).get(0);
        assertEquals(sola, pages.get(1).replace("Página 2", "Página 1"));
        var otra = pages(export.pdf(segunda)).get(0);
        assertEquals(otra, pages.get(2).replace("Página 3", "Página 1"));
    }

    @Test
    void unaPeleaSinCerrarNoEntraYElReporteDiceCuantasFaltan() throws Exception {
        var evento = new ReporteEvento("Función de prueba", "2026-10-24", List.of(
                ReporteEvento.Entrada.cerrada(1, ref),
                ReporteEvento.Entrada.sinCerrar(2, "Carlos Peña", "Diego Ruiz"),
                ReporteEvento.Entrada.saltada(3, "Raúl Soto", "Iván Cruz")));
        var pages = pages(export.pdf(evento));
        assertEquals(2, pages.size(), "solo la cerrada lleva detalle");
        var resumen = pages.get(0);
        assertTrue(resumen.contains("Sin cerrar"), resumen);
        assertTrue(resumen.contains("Falta 1 pelea por cerrar"), resumen);
        assertFalse(pages.get(1).contains("Carlos Peña"), pages.get(1));

        var completo = pages(export.pdf(evento())).get(0);
        assertFalse(completo.contains("Sin cerrar") || completo.contains("por cerrar"), completo);
        assertTrue(completo.contains("Todas las peleas están cerradas o saltadas"), completo);
        assertEquals(1, evento.faltan());
    }

    @Test
    void elResumenMuestraLaTerminacionYUnEventoSinNombre() throws Exception {
        var ko = new ResultSheet(ref.pelea(), ref.resultado(), ref.headline(), ref.rows(),
                new Terminacion(ref.pelea().id(), MotivoTerminacion.KOT, null, Esquina.ROJA, 3, "1:42", null));
        var evento = new ReporteEvento(null, "2026-10-24", List.of(ReporteEvento.Entrada.cerrada(1, ko)));
        var resumen = pages(export.pdf(evento)).get(0);
        assertTrue(resumen.contains("Evento 2026-10-24"), resumen);
        assertTrue(resumen.contains("KO técnico · R3 1:42"), resumen);
    }

    @Test
    void csvTraeElResumenYLuegoCadaPeleaComoSuCsv() {
        var csv = export.csv(evento());
        assertTrue(csv.startsWith("\uFEFF"), "BOM para Excel");
        assertEquals(1, csv.chars().filter(c -> c == '\uFEFF').count(), "un solo BOM");
        assertTrue(csv.contains("evento,Función de prueba\r\n"), csv);
        assertTrue(csv.contains("fecha,2026-10-24\r\n"), csv);
        assertTrue(csv.contains("peleas,3\r\ncerradas,2\r\nsaltadas,1\r\nsin cerrar,0\r\n"), csv);
        assertTrue(csv.contains("orden,esquina roja,esquina azul,estado,ganador,resultado,decision o terminacion,"
                + "descuentos\r\n"), csv);
        assertTrue(csv.contains("1,Roja,Azul,Cerrada,Roja," + ref.headline() + ",Dividida,\r\n"), csv);
        assertTrue(csv.contains("2,Carlos Peña,Diego Ruiz,Cerrada,"), csv);
        assertTrue(csv.contains("R2 Roja -1\r\n"), csv);
        assertTrue(csv.contains("3,Raúl Soto,Iván Cruz,Saltada,,,,\r\n"), csv);
        int primera = csv.indexOf(export.csv(ref).substring(1));
        int otra = csv.indexOf(export.csv(segunda).substring(1));
        assertTrue(primera > csv.indexOf("3,Raúl Soto"), "las peleas van después del resumen");
        assertTrue(otra > primera, "cada pelea con su CSV, en orden");
        assertTrue(new String(export.csvBytes(evento()), StandardCharsets.UTF_8).equals(csv));
    }

    @Test
    void csvMarcaLasPeleasSinCerrar() {
        var csv = export.csv(new ReporteEvento("F", "2026-10-24", List.of(
                ReporteEvento.Entrada.cerrada(1, ref),
                ReporteEvento.Entrada.sinCerrar(2, "Carlos Peña", "Diego Ruiz"))));
        assertTrue(csv.contains("sin cerrar,1\r\n"), csv);
        assertTrue(csv.contains("2,Carlos Peña,Diego Ruiz,Sin cerrar,,,,\r\n"), csv);
        assertFalse(csv.contains("pelea,pelea-ref-002"), csv);
    }

    private static List<String> sheetNames(byte[] xlsx) throws Exception {
        assertTrue(xlsx.length > 0, "es un .xlsx");
        try (var wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            return wb.getSheets().map(s -> s.getName()).toList();
        }
    }

    private static List<List<String>> rows(byte[] xlsx, String name) throws Exception {
        try (var wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            var found = wb.findSheet(name);
            assertTrue(found.isPresent(), "falta la hoja " + name);
            var out = new ArrayList<List<String>>();
            try (var stream = found.get().openStream()) {
                stream.forEach(r -> out.add(text(r)));
            }
            return out;
        }
    }

    private static List<String> text(Row r) {
        var cells = new ArrayList<String>();
        for (int i = 0; i < r.getCellCount(); i++) {
            cells.add(r.getCellText(i));
        }
        return cells;
    }

    private static int indexOf(List<List<String>> rows, String first) {
        for (int i = 0; i < rows.size(); i++) {
            if (!rows.get(i).isEmpty() && rows.get(i).get(0).equals(first)) {
                return i;
            }
        }
        throw new AssertionError("falta la fila " + first + " en " + rows);
    }

    @Test
    void xlsxTraeHojaResumenYUnaPorPelea() throws Exception {
        byte[] xlsx = export.xlsx(evento());
        var names = sheetNames(xlsx);
        assertEquals(3, names.size(), names.toString());
        assertEquals("Resumen", names.get(0));
        assertEquals(ExportService.nombreHoja(1, "Roja", "Azul"), names.get(1));
        assertEquals(ExportService.nombreHoja(2, "Carlos Peña", "Diego Ruiz"), names.get(2));

        var resumen = rows(xlsx, "Resumen");
        assertEquals("Función de prueba", resumen.get(indexOf(resumen, "Evento")).get(1));
        assertEquals("0", resumen.get(indexOf(resumen, "Sin cerrar")).get(1));
        int head = indexOf(resumen, "Orden");
        assertEquals(List.of("Orden", "Esquina roja", "Esquina azul", "Estado", "Ganador", "Resultado",
                "Decisión o terminación", "Descuentos"), resumen.get(head));
        assertEquals(List.of("1", "Roja", "Azul", "Cerrada", "Roja", ref.headline(), "Dividida", ""),
                pad(resumen.get(head + 1), 8));
        assertEquals("Carlos Peña", resumen.get(head + 2).get(1));
        assertEquals("R2 Roja -1", resumen.get(head + 2).get(7));
        assertEquals(List.of("3", "Raúl Soto", "Iván Cruz", "Saltada", "", "", "", ""),
                pad(resumen.get(head + 3), 8));
        assertEquals(head + 4, resumen.size(), "3 filas");

        var pelea = rows(xlsx, names.get(2));
        assertEquals("pelea-ref-002", pelea.get(indexOf(pelea, "Pelea")).get(1));
        int juez = indexOf(pelea, "Juez");
        var header = pelea.get(juez);
        assertEquals("R1 Roja", header.get(2));
        for (int i = 0; i < segunda.rows().size(); i++) {
            var expected = segunda.rows().get(i);
            var actual = pelea.get(juez + 1 + i);
            assertEquals(String.valueOf(expected.totalRed()), actual.get(header.indexOf("Total Roja")));
            assertEquals(String.valueOf(expected.totalBlue()), actual.get(header.indexOf("Total Azul")));
            assertEquals(expected.winner(), actual.get(header.indexOf("Ganador")));
        }
        assertEquals("38", pelea.get(juez + 1).get(header.indexOf("Total Roja")), "con el descuento");
    }

    @Test
    void xlsxSinCerrarNoLlevaHojaYLoDice() throws Exception {
        byte[] xlsx = export.xlsx(new ReporteEvento("F", "2026-10-24", List.of(
                ReporteEvento.Entrada.cerrada(1, ref),
                ReporteEvento.Entrada.sinCerrar(2, "Carlos Peña", "Diego Ruiz"))));
        assertEquals(2, sheetNames(xlsx).size());
        var resumen = rows(xlsx, "Resumen");
        assertEquals("1", resumen.get(indexOf(resumen, "Sin cerrar")).get(1));
        assertEquals("Sin cerrar", resumen.get(indexOf(resumen, "2")).get(3));
    }

    @Test
    void nombreDeHojaCortoYValido() {
        var largo = ExportService.nombreHoja(12, "José Alberto Hernández Gutiérrez", "Diego [El Rayo]: ¿Ruiz?/*\\");
        assertTrue(largo.length() <= 31, largo);
        assertTrue(largo.startsWith("12 "), largo);
        for (char c : "[]:*?/\\".toCharArray()) {
            assertFalse(largo.indexOf(c) >= 0, largo);
        }
        assertFalse(largo.startsWith("'") || largo.endsWith("'") || largo.endsWith(" "), largo);
        assertEquals("1 Roja vs Azul", ExportService.nombreHoja(1, "Roja", "Azul"));
    }

    private static List<String> pad(List<String> row, int n) {
        var out = new ArrayList<>(row);
        while (out.size() < n) {
            out.add("");
        }
        return out;
    }
}
