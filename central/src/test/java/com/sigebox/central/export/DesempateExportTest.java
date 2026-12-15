package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DesempateRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.service.ResultService;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/** DSK-073: el acta (PDF, CSV, Excel) y el reporte del evento muestran el desempate (spec 010). */
class DesempateExportTest {

    @TempDir
    Path dir;

    private Database db;
    private ResultService service;
    private final ExportService export = new ExportService();

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        service = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    /** Pelea terminada de un round con las tarjetas {rojo, azul} por juez. */
    private void pelea(String id, int[]... tarjetas) {
        new PeleaRepository(db).save(new Pelea(id, "Rojo Pérez", "Azul Gómez", 1, tarjetas.length,
                EstadoPelea.TERMINADA, "2026-12-14"));
        new RoundRepository(db).save(new Round(id, 1, EstadoRound.CERRADO, 1L, 2L, false));
        var repo = new TarjetaRoundRepository(db);
        for (int j = 0; j < tarjetas.length; j++) {
            repo.save(new TarjetaRound(id, j + 1, 1, tarjetas[j][0], tarjetas[j][1], EstadoTarjeta.ENVIADA,
                    OrigenTarjeta.JUEZ, 1L));
        }
    }

    /** La hoja de la pelea con el veredicto del desempate que calcula {@code core}. */
    private ResultSheet hoja(String id) {
        var base = service.sheet(id);
        return new ResultSheet(base.pelea(), base.resultado(), base.headline(), base.rows(), base.terminacion(),
                service.desempate(id));
    }

    /** Tres jueces, la suma empata 29–29; eligen Roja, Azul (capturada por el supervisor) y Roja: gana Roja 2–1. */
    private ResultSheet porMayoria() {
        pelea("f-may", new int[] {10, 9}, new int[] {9, 10}, new int[] {10, 10});
        var d = new DesempateRepository(db);
        d.guardar("f-may", 1, Esquina.ROJA, false, "firma", 1L);
        d.guardar("f-may", 2, Esquina.AZUL, true, null, 2L);
        d.guardar("f-may", 3, Esquina.ROJA, false, "firma", 3L);
        return hoja("f-may");
    }

    /** Dos jueces divididos 1–1: decide la central por Azul. */
    private ResultSheet porCentral() {
        pelea("f-cen", new int[] {10, 9}, new int[] {9, 10});
        var d = new DesempateRepository(db);
        d.guardar("f-cen", 1, Esquina.ROJA, false, "firma", 1L);
        d.guardar("f-cen", 2, Esquina.AZUL, true, null, 2L);
        d.pedir("f-cen", 0L);
        d.decidir("f-cen", Esquina.AZUL, 3L);
        return hoja("f-cen");
    }

    private static String texto(byte[] pdf) throws Exception {
        var reader = new PdfReader(pdf);
        var out = new StringBuilder();
        var extractor = new PdfTextExtractor(reader);
        for (int i = 1; i <= reader.getNumberOfPages(); i++) {
            out.append(extractor.getTextFromPage(i)).append('\n');
        }
        reader.close();
        return out.toString();
    }

    private static List<List<String>> filas(byte[] xlsx, String hoja) throws Exception {
        try (var wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            var out = new ArrayList<List<String>>();
            try (var stream = wb.findSheet(hoja).orElseThrow().openStream()) {
                stream.forEach(r -> {
                    var cells = new ArrayList<String>();
                    for (int i = 0; i < r.getCellCount(); i++) {
                        cells.add(r.getCellText(i));
                    }
                    out.add(cells);
                });
            }
            return out;
        }
    }

    private static String valor(List<List<String>> filas, String etiqueta) {
        for (var r : filas) {
            if (!r.isEmpty() && r.get(0).equals(etiqueta)) {
                return r.size() > 1 ? r.get(1) : "";
            }
        }
        throw new AssertionError("falta la fila " + etiqueta + " en " + filas);
    }

    @Test
    void elPdfDiceGanaPorDesempateYListaLaEleccionDeCadaJuez() throws Exception {
        var hoja = porMayoria();
        var text = texto(export.pdf(hoja));
        assertTrue(text.contains("Gana Rojo Pérez por desempate 2-1"), text);
        assertTrue(text.contains("Desempate: Roja 2 · Azul 1"), text);
        assertTrue(text.contains("Juez 3"), text);
        assertFalse(text.contains("Roja · capturada por el supervisor"), text);
        assertTrue(text.contains("Azul · capturada por el supervisor"), text);
        assertFalse(text.contains("Desempate decidido por la central"), text);
    }

    @Test
    void csvYExcelTraenLasMismasFilasDelDesempate() throws Exception {
        var hoja = porMayoria();
        var csv = export.csv(hoja);
        assertTrue(csv.contains("resultado,Gana Rojo Pérez por desempate 2–1\r\n"), csv);
        assertTrue(csv.contains("decision,Desempate\r\n"), csv);
        assertTrue(csv.contains("desempate,Roja 2 · Azul 1\r\n"), csv);
        assertTrue(csv.contains("eleccion juez 1,Roja\r\n"), csv);
        assertTrue(csv.contains("eleccion juez 2,Azul · capturada por el supervisor\r\n"), csv);
        assertTrue(csv.contains("eleccion juez 3,Roja\r\n"), csv);
        assertFalse(csv.contains("decidido por la central"), csv);

        var resumen = filas(export.xlsx(hoja), "Resumen");
        assertEquals("Roja", valor(resumen, "Ganador"));
        assertEquals("Desempate", valor(resumen, "Método"));
        assertEquals("Roja 2 · Azul 1", valor(resumen, "Desempate"));
        assertEquals("Roja", valor(resumen, "Elección juez 1"));
        assertEquals("Azul · capturada por el supervisor", valor(resumen, "Elección juez 2"));
        assertEquals("Roja", valor(resumen, "Elección juez 3"));
    }

    @Test
    void conEleccionesDivididasElActaDiceQueDecidioLaCentral() throws Exception {
        var hoja = porCentral();
        var text = texto(export.pdf(hoja));
        assertTrue(text.contains("Desempate decidido por la central: Azul"), text);
        assertTrue(text.contains("Azul · capturada por el supervisor"), text);

        var csv = export.csv(hoja);
        assertTrue(csv.contains("desempate decidido por la central,Azul\r\n"), csv);
        var resumen = filas(export.xlsx(hoja), "Resumen");
        assertEquals("Azul", valor(resumen, "Desempate decidido por la central"));
        assertEquals("Azul", valor(resumen, "Ganador"));
    }

    @Test
    void elReporteDelEventoDiceDesempateEnLaColumnaDeDecision() throws Exception {
        var hoja = porMayoria();
        var evento = new ReporteEvento("Función", "2026-12-14", List.of(ReporteEvento.Entrada.cerrada(1, hoja)));

        var reader = new PdfReader(export.pdf(evento));
        var resumen = new PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();
        assertTrue(resumen.contains("Desempate"), resumen); // «desempate» en minúscula es la frase del resultado

        var csv = export.csv(evento);
        assertTrue(csv.contains("1,Rojo Pérez,Azul Gómez,Cerrada,Roja,Gana Rojo Pérez por desempate 2–1,Desempate,\r\n"),
                csv);

        var filas = filas(export.xlsx(evento), "Resumen");
        var fila = filas.stream().filter(r -> !r.isEmpty() && r.get(0).equals("1")).findFirst().orElseThrow();
        assertEquals("Roja", fila.get(4));
        assertEquals("Desempate", fila.get(6));
    }

    @Test
    void sinDesempateLaHojaNoTraeVeredictoYNoCambia() {
        pelea("f-sin", new int[] {10, 9}, new int[] {10, 9}, new int[] {9, 10});
        var base = service.sheet("f-sin");
        var conVeredicto = new ResultSheet(base.pelea(), base.resultado(), base.headline(), base.rows(),
                base.terminacion(), service.desempate("f-sin"));
        assertEquals(export.csv(base), export.csv(conVeredicto));
        assertFalse(export.csv(base).contains("desempate"));
    }
}
