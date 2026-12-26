package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DescuentoRepository;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.db.TerminacionRepository;
import com.sigebox.central.service.ResultService;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaFinal;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.model.Terminacion;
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

/** DSK-125 (spec 014 §A): en los archivos, los rounds como los puso el juez menos el descuento dan el total. */
public class DescuentoExportadoTest {

    @TempDir
    Path dir;

    private Database db;
    private final ExportService export = new ExportService();

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    private static String pdf(byte[] bytes) throws Exception {
        var reader = new PdfReader(bytes);
        try {
            return new PdfTextExtractor(reader).getTextFromPage(1);
        } finally {
            reader.close();
        }
    }

    private static List<List<String>> hoja(byte[] xlsx, String nombre) throws Exception {
        try (var wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx));
                var filas = wb.findSheet(nombre).orElseThrow().openStream()) {
            var out = new ArrayList<List<String>>();
            filas.forEach(r -> {
                var celdas = new ArrayList<String>();
                for (int i = 0; i < r.getCellCount(); i++) {
                    celdas.add(r.getCellText(i));
                }
                out.add(celdas);
            });
            return out;
        }
    }

    @Test
    void pdfCsvYExcelSumanIgualQueLaPantalla() throws Exception {
        var sheet = PeleaConDescuentos.delReporte(db);

        var csv = export.csv(sheet);
        assertTrue(csv.contains("R3 rojo,R3 azul,descuento rojo,descuento azul,total rojo,total azul,ganador\r\n"), csv);
        assertTrue(csv.contains("1,Juez Ficticio,10,10,10,10,10,9,2,0,28,29,Azul Ficticia\r\n"), csv);

        var tarjetas = hoja(export.xlsx(sheet), "Tarjetas");
        assertEquals(List.of("Juez", "Nombre", "R1 Roja", "R1 Azul", "R2 Roja", "R2 Azul", "R3 Roja", "R3 Azul",
                "Desc. Roja", "Desc. Azul", "Total Roja", "Total Azul", "Ganador"), tarjetas.get(0));
        assertEquals(List.of("1", "Juez Ficticio", "10", "10", "10", "10", "10", "9", "-2", "0", "28", "29",
                "Azul Ficticia"), tarjetas.get(1));

        var texto = pdf(export.pdf(sheet));
        assertTrue(texto.contains("Desc."), texto);
        assertTrue(texto.replaceAll("\\s+", "").contains("10-1010-1010-9-2/028-29"), texto);
    }

    @Test
    void elPdfDeDoceRoundsNoParteTotalesNiNombres() throws Exception {
        var texto = pdf(export.pdf(PeleaConDescuentos.densa(db)));

        assertTrue(texto.contains("116-113"), texto);
        assertTrue(texto.contains("Maximiliano\n") || texto.contains("Maximiliano "), texto);
        assertTrue(texto.contains("Ganador"), texto);
    }

    @Test
    void sinDescuentosLosArchivosNoLlevanColumnaDeMas() throws Exception {
        PeleaConDescuentos.delReporte(db);
        var descuentos = new DescuentoRepository(db);
        descuentos.byPelea(PeleaConDescuentos.ID).forEach(d -> descuentos.anular(d.id(), "error de la mesa", 5L));
        var sheet = PeleaConDescuentos.servicio(db).sheet(PeleaConDescuentos.ID);

        assertFalse(export.csv(sheet).contains("descuento"));
        assertFalse(hoja(export.xlsx(sheet), "Tarjetas").get(0).contains("Desc. Roja"));
        assertFalse(pdf(export.pdf(sheet)).contains("Desc"));
    }

    @Test
    void losArchivosAvisanElDescuentoQueNoConto() throws Exception {
        var sheet = PeleaConDescuentos.conDescuentoSinContar(db);

        var csv = export.csv(sheet);
        assertTrue(csv.contains("descuento,round 1,Roja,1\r\n"), csv);
        assertTrue(csv.contains("descuento que no conto,round 3,Azul,1\r\n"), csv);
        assertFalse(csv.contains("round 3,Roja"), "un descuento anulado no sale: " + csv);
        assertTrue(hoja(export.xlsx(sheet), "Resumen").contains(List.of("No contó", "round 3 · Azul -1")));
        var texto = pdf(export.pdf(sheet));
        assertTrue(texto.contains("No contó en el total: round 3 Azul -1"), texto);
    }

    /**
     * DSK-125: la pelea del reporte (25/12), con nombres inventados. Un juez, tres rounds 10–10, 10–10 y 10–9, y dos
     * descuentos a la Roja en el round 1: 30 − 2 = 28 contra 29.
     */
    public static final class PeleaConDescuentos {

        public static final String ID = "DESC01";

        private PeleaConDescuentos() {
        }

        /** La pelea del reporte, terminada. */
        public static ResultSheet delReporte(Database db) {
            guardar(db, 3);
            var descuentos = new DescuentoRepository(db);
            descuentos.save(ID, 1, Esquina.ROJA, 1L);
            descuentos.save(ID, 1, Esquina.ROJA, 2L);
            return hoja(db);
        }

        /** Terminada por decisión técnica a medio round 3, con un −1 a la Azul en ese round, que no cuenta. */
        public static ResultSheet conDescuentoSinContar(Database db) {
            guardar(db, 2);
            new TerminacionRepository(db).save(new Terminacion(ID, MotivoTerminacion.DECISION_TECNICA, null, null, 3,
                    "1:10", null));
            var descuentos = new DescuentoRepository(db);
            descuentos.save(ID, 1, Esquina.ROJA, 1L);
            descuentos.save(ID, 3, Esquina.AZUL, 2L);
            long anulado = descuentos.save(ID, 3, Esquina.ROJA, 3L);
            descuentos.anular(anulado, "error de la mesa", 4L);
            return hoja(db);
        }

        /** Lo más ancho: doce rounds, cinco jueces con nombre largo y descuentos a las dos esquinas. */
        public static ResultSheet densa(Database db) {
            new PeleaRepository(db).save(new Pelea(ID, "Maximiliano Ficticio Villaseñor", "Azul Ficticia", 12, 5,
                    EstadoPelea.TERMINADA, "2026-12-25"));
            for (int j = 1; j <= 5; j++) {
                new LugarJuezRepository(db).save(new LugarJuez(ID, j, "Nombre Ficticio Largo " + j, "A", "fp",
                        EstadoConexion.CONECTADO, "central", 1L));
                new TarjetaFinalRepository(db).save(new TarjetaFinal(ID, j, "ab".repeat(32), 1L), "firma");
            }
            for (int r = 1; r <= 12; r++) {
                new RoundRepository(db).save(new Round(ID, r, EstadoRound.CERRADO, 1L, 2L, false));
                for (int j = 1; j <= 5; j++) {
                    new TarjetaRoundRepository(db).save(new TarjetaRound(ID, j, r, 10, 9 + (r * j) % 2,
                            EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 1L));
                }
            }
            var descuentos = new DescuentoRepository(db);
            for (int r : new int[] {2, 2, 7, 11}) {
                descuentos.save(ID, r, Esquina.ROJA, r);
            }
            descuentos.save(ID, 5, Esquina.AZUL, 9L);
            return hoja(db);
        }

        public static ResultService servicio(Database db) {
            return new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
        }

        private static ResultSheet hoja(Database db) {
            return servicio(db).sheet(ID);
        }

        private static void guardar(Database db, int cerrados) {
            new PeleaRepository(db).save(new Pelea(ID, "Roja Ficticia", "Azul Ficticia", 3, 1, EstadoPelea.TERMINADA,
                    "2026-12-25"));
            new LugarJuezRepository(db).save(new LugarJuez(ID, 1, "Juez Ficticio", "A", "fp", EstadoConexion.CONECTADO,
                    "central", 1L));
            int[] azul = {10, 10, 9};
            for (int r = 1; r <= cerrados; r++) {
                new RoundRepository(db).save(new Round(ID, r, EstadoRound.CERRADO, 1L, 2L, false));
                new TarjetaRoundRepository(db).save(new TarjetaRound(ID, 1, r, 10, azul[r - 1], EstadoTarjeta.ENVIADA,
                        OrigenTarjeta.JUEZ, 1L));
            }
        }
    }
}
