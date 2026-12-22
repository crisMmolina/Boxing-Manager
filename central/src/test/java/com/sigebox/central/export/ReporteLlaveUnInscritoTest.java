package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.core.model.MotivoTerminacion;
import java.time.LocalDate;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/** DSK-118: el PDF y el Excel de la llave de una división con un solo inscrito dicen quién es el campeón. */
class ReporteLlaveUnInscritoTest {

    private static final String EVENTO = "ev-uno";
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-22T18:00:00Z"), ZoneId.of("UTC"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private long sola;
    private long cuatro;

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-22", 3, 3));
        query = new TorneoQuery(db, () -> Optional.of(EVENTO));
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 22));
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        query.conCombates(new CombateService(db, query.torneo(), fights, resultados));
        var torneo = query.torneo();
        sola = torneo.crearDivision(EVENTO, "femenil", "SUB 17", "75");
        torneo.agregarInscrito(EVENTO, sola, "Paola Ficticia Única", "Club Ficticio Norte");
        cuatro = torneo.crearDivision(EVENTO, "varonil", "SUB 15", "48");
        for (int i = 1; i <= 4; i++) {
            torneo.agregarInscrito(EVENTO, cuatro, "Inscrito Ficticio " + i, "Club Ficticio " + i);
        }
    }

    @AfterEach
    void close() {
        db.close();
    }

    /** El reporte de la llave tal como lo arma Divisiones al descargar. */
    private ReporteLlave reporte(long division) {
        var v = query.divisiones(EVENTO).stream().filter(x -> x.division().id() == division).findFirst().orElseThrow();
        var lv = query.combates().orElseThrow().llave(EVENTO, division);
        return DivisionesScreen.llaveDe("Copa Inventada", "22/12/2026", v, lv);
    }

    private static String texto(byte[] pdf) throws Exception {
        var reader = new PdfReader(pdf);
        var sb = new StringBuilder();
        var ext = new PdfTextExtractor(reader);
        for (int p = 1; p <= reader.getNumberOfPages(); p++) {
            sb.append(ext.getTextFromPage(p)).append('\n');
        }
        return sb.toString();
    }

    private static List<String> celdas(byte[] xlsx) throws Exception {
        var out = new ArrayList<String>();
        try (var wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            try (var rows = wb.getFirstSheet().openStream()) {
                rows.forEach(r -> r.stream().forEach(c -> {
                    if (c != null && c.getRawValue() != null) {
                        out.add(c.getRawValue());
                    }
                }));
            }
        }
        return out;
    }

    @Test
    void conUnSoloInscritoElPdfDiceQuienEsElCampeon() throws Exception {
        var t = texto(reporte(sola).pdf(RELOJ));
        assertTrue(t.contains("Campeón: PAOLA FICTICIA ÚNICA"), t);
        assertTrue(t.contains("CLUB FICTICIO NORTE"), "con su club (la app guarda en mayúsculas): " + t);
        assertTrue(t.contains("único inscrito"), "explica por qué: " + t);
        assertTrue(t.contains("sin combates"), "explica que no hubo combates: " + t);
        assertFalse(t.contains("En curso"), "no está en curso: " + t);
    }

    @Test
    void conUnSoloInscritoNoHayTablaVacia() throws Exception {
        var t = texto(reporte(sola).pdf(RELOJ));
        assertFalse(t.contains("Resultado"), "sin la cabecera de una tabla de combates vacía: " + t);
        assertFalse(t.contains("Ronda"), "sin la cabecera de una tabla de combates vacía: " + t);
    }

    @Test
    void conUnSoloInscritoElExcelDiceElCampeon() throws Exception {
        var c = celdas(reporte(sola).xlsx());
        assertTrue(c.contains("PAOLA FICTICIA ÚNICA"), c.toString());
        assertTrue(c.contains("CLUB FICTICIO NORTE"), c.toString());
        assertFalse(c.contains("En curso"), c.toString());
        assertTrue(c.stream().anyMatch(x -> x.contains("único inscrito")), c.toString());
    }

    @Test
    void conDosOMasInscritosElReporteNoCambia() throws Exception {
        var r = reporte(cuatro);
        var t = texto(r.pdf(RELOJ));
        assertTrue(t.contains("En curso"), "sin sortear, la llave de 4 sigue en curso: " + t);
        assertFalse(t.contains("único inscrito"), t);
        assertEquals(4, r.inscritos());
        assertTrue(celdas(r.xlsx()).contains("En curso"));
    }
}
