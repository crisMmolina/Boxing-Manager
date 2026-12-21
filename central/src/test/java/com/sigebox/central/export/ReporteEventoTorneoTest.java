package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.export.ReporteEvento.Campeon;
import com.sigebox.central.export.ReporteSesion.Fila;
import com.sigebox.central.export.ReporteSesion.Pendiente;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/**
 * DSK-096 (spec 012 §F): el Reporte del evento de un torneo trae todas las peleas con su número, división, esquinas
 * con club, ganador, método, decisión y la marca «papel», y el campeón de cada división, con las mismas filas en PDF,
 * CSV y Excel. No calcula nada: cada fila es el resultado guardado. Datos inventados.
 */
class ReporteEventoTorneoTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-20T22:30:00Z"),
            ZoneId.of("America/Mexico_City"));
    private static final String FEM = "Femenil · Sub 15 · 54 kg";
    private static final String VAR = "Varonil · Sub 15 · 66 kg";

    private final ExportService export = new ExportService(RELOJ);

    private static ResultadoCombate papel(Ganador g, Metodo m, Integer round, Votos votos) {
        return new ResultadoCombate(g, m, round, votos, Origen.PAPEL);
    }

    private static ResultadoCombate sistema(Ganador g, Metodo m, Integer round, Votos votos) {
        return new ResultadoCombate(g, m, round, votos, Origen.SISTEMA);
    }

    /** Cuatro peleas con resultado (papel, sistema, KO y WO) en dos divisiones, y dos campeones. */
    private static ReporteEvento terminado() {
        var filas = List.of(
                new Fila(1, 1, FEM, "Ana Ficticia", "Club Norte", "Berta Ficticia", "Club Sur", null,
                        papel(Ganador.ROJA, Metodo.WP, null, new Votos(3, 0))),
                new Fila(2, 2, FEM, "Carla Ficticia", "Club Este", "Dora Ficticia", "Club Oeste", null,
                        sistema(Ganador.AZUL, Metodo.RSC, 2, null)),
                new Fila(3, 3, VAR, "Ivo Ficticio", "Club Norte", "Joel Ficticio", "Club Sur", null,
                        papel(Ganador.ROJA, Metodo.KO, 1, null)),
                new Fila(1, 4, FEM, "Ana Ficticia", "Club Norte", "Dora Ficticia", "Club Oeste", null,
                        sistema(Ganador.ROJA, Metodo.WP, null, new Votos(2, 1))));
        return ReporteEvento.deTorneo("Copa Inventada", "2026-12-20", filas, List.of(
                new Campeon(FEM, "Ana Ficticia", "Club Norte"), new Campeon(VAR, "Ivo Ficticio", "Club Norte")));
    }

    private static String texto(byte[] pdf) throws Exception {
        var reader = new PdfReader(pdf);
        var extractor = new PdfTextExtractor(reader);
        var out = new StringBuilder();
        for (int i = 1; i <= reader.getNumberOfPages(); i++) {
            out.append(extractor.getTextFromPage(i)).append('\n');
        }
        reader.close();
        return out.toString();
    }

    private static List<List<String>> hoja(byte[] xlsx) throws Exception {
        var out = new ArrayList<List<String>>();
        try (var wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            assertEquals(1, wb.getSheets().count(), "una sola hoja: lo del torneo no lleva detalle por pelea");
            wb.getFirstSheet().read().forEach(r -> {
                var fila = new ArrayList<String>();
                for (int c = 0; c < 11; c++) { // las celdas vacías al final no se escriben: se leen como «»
                    fila.add(c < r.getCellCount() ? r.getCellText(c) : "");
                }
                out.add(fila);
            });
        }
        return out;
    }

    @Test
    void cadaPeleaSaleConNumeroDivisionEsquinasConClubGanadorMetodoYDecision() {
        var ev = terminado();

        var v = ExportService.valoresTorneo(ev.torneo().get(0));
        assertEquals(List.of("1", FEM, "Ana Ficticia", "Club Norte", "Berta Ficticia", "Club Sur", "Con resultado",
                "Ana Ficticia", "WP", "3:0", "papel"), v);
        var rsc = ExportService.valoresTorneo(ev.torneo().get(1));
        assertEquals(List.of("2", FEM, "Carla Ficticia", "Club Este", "Dora Ficticia", "Club Oeste", "Con resultado",
                "Dora Ficticia", "RSC", "R2", ""), rsc, "de una pelea en vivo no lleva la marca papel");
        assertEquals(List.of("Pelea", "División", "Roja", "Club roja", "Azul", "Club azul", "Estado", "Ganador",
                "Método", "Decisión", "Papel"), ExportService.TORNEO_COLUMNAS);
    }

    @Test
    void pdfCsvYExcelTraenLasMismasFilasYLosCampeones() throws Exception {
        var ev = terminado();
        var pdf = texto(export.pdf(ev));
        var csv = export.csv(ev);
        var xlsx = hoja(export.xlsx(ev));

        var lineasCsv = List.of(csv.split("\r\n"));
        int cabecera = lineasCsv.indexOf(String.join(",", ExportService.TORNEO_COLUMNAS.stream()
                .map(String::toLowerCase).toList()));
        assertTrue(cabecera > 0, csv);
        for (int i = 0; i < ev.torneo().size(); i++) {
            var valores = ExportService.valoresTorneo(ev.torneo().get(i));
            var esperado = String.join(",", valores.stream().map(ExportService::escape).toList());
            assertEquals(esperado, lineasCsv.get(cabecera + 1 + i), "CSV fila " + (i + 1));

            var enExcel = xlsx.stream().filter(r -> r.get(0).equals(valores.get(0))
                    && r.get(2).equals(valores.get(2)) && r.get(4).equals(valores.get(4))).toList();
            assertEquals(1, enExcel.size(), "Excel trae la pelea " + valores.get(0));
            for (int c = 0; c < valores.size(); c++) {
                assertEquals(valores.get(c), enExcel.get(0).get(c), "Excel pelea " + valores.get(0) + " col " + c);
            }
            for (var valor : List.of(valores.get(1), valores.get(2), valores.get(3), valores.get(4), valores.get(5))) {
                assertTrue(pdf.contains(valor), "PDF trae «" + valor + "»: " + pdf);
            }
        }
        for (var c : ev.campeones()) {
            assertTrue(lineasCsv.contains(String.join(",", ExportService.valoresCampeon(c).stream()
                    .map(ExportService::escape).toList())), "CSV campeón " + c);
            assertTrue(xlsx.stream().anyMatch(r -> r.get(0).equals(c.division())
                    && r.get(1).equals(c.nombre()) && r.get(2).equals(c.club())), "Excel campeón " + c);
            assertTrue(pdf.contains(c.nombre()) && pdf.contains(c.club()), "PDF campeón " + c);
        }
        assertTrue(pdf.contains("Campeones"), pdf);
        assertTrue(pdf.contains("3:0") && pdf.contains("papel") && pdf.contains("R2"), pdf);
        assertTrue(pdf.contains("Copa Inventada") && pdf.contains("2026-12-20"), pdf);
    }

    @Test
    void unaPeleaSinResultadoDiceSuEstadoYUnaDivisionSinCampeonLoDice() throws Exception {
        var filas = List.of(
                new Fila(1, 1, FEM, "Ana Ficticia", "Club Norte", "Berta Ficticia", "Club Sur", null,
                        papel(Ganador.ROJA, Metodo.WP, null, new Votos(3, 0))),
                new Fila(2, 2, FEM, "Carla Ficticia", "Club Este", "Dora Ficticia", "Club Oeste",
                        Pendiente.POR_PELEAR, null),
                new Fila(1, 0, FEM, "Por definir", "", "Por definir", "", Pendiente.POR_DEFINIR, null));
        var ev = ReporteEvento.deTorneo("Copa Inventada", "2026-12-20", filas,
                List.of(new Campeon(FEM, null, "")));

        assertEquals(2, ev.faltan());
        var sin = ExportService.valoresTorneo(filas.get(1));
        assertEquals("Por pelear", sin.get(6));
        assertEquals(List.of("", "", ""), List.of(sin.get(7), sin.get(8), sin.get(9)));
        assertEquals("", ExportService.valoresTorneo(filas.get(2)).get(0), "una pelea por definir no tiene número");
        assertEquals("Por definir", ExportService.valoresTorneo(filas.get(2)).get(2));
        var csv = export.csv(ev);
        assertTrue(csv.contains("Por pelear") && csv.contains("Sin campeón"), csv);
        var pdf = texto(export.pdf(ev));
        assertTrue(pdf.contains("Faltan 2 peleas") && pdf.contains("Sin campeón"), pdf);
        assertFalse(csv.contains("null") || pdf.contains("null"));
    }

    /** Muestras para revisar a ojo: solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>} (no corre en CI). */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void escribeMuestras() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var ev = terminado();
        Files.write(out.resolve("reporte-evento-torneo.pdf"), export.pdf(ev));
        Files.write(out.resolve("reporte-evento-torneo.csv"), export.csvBytes(ev));
        Files.write(out.resolve("reporte-evento-torneo.xlsx"), export.xlsx(ev));
    }

    @Test
    void unEventoAnteriorSaleComoHoy() throws Exception {
        var ev = new ReporteEvento("Función de prueba", "2026-10-24", List.of(
                ReporteEvento.Entrada.saltada(1, "Raúl Soto", "Iván Cruz"),
                ReporteEvento.Entrada.sinCerrar(2, "Luis Pérez", "Mario Gómez")));

        assertFalse(ev.esTorneo());
        assertTrue(ev.campeones().isEmpty());
        var csv = new String(export.csvBytes(ev), StandardCharsets.UTF_8);
        assertTrue(csv.contains("orden,esquina roja,esquina azul,estado,ganador"), csv);
        assertFalse(csv.contains("campeones") || csv.contains("club roja"), csv);
        var pdf = texto(export.pdf(ev));
        assertTrue(pdf.contains("Resumen del evento") && !pdf.contains("Campeones"), pdf);
    }
}
