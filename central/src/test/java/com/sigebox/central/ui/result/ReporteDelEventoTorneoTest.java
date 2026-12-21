package com.sigebox.central.ui.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.export.ReporteEvento;
import com.sigebox.central.export.ReporteSesion;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/**
 * DSK-096 (spec 012 §F): el Reporte del evento trae todas las peleas del torneo, con su número de evento, y el
 * campeón de cada división. Un evento de dos divisiones (A, femenil de cuatro; C, varonil de dos): sesión 1 =
 * peleas 1 a 3, sesión 2 = la final de A (pelea 4). Datos inventados.
 */
class ReporteDelEventoTorneoTest {

    private static final String EVENTO = "ev-reporte";

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Ivo Ficticio Nueve", "Club Norte", "Varonil", "SUB 15", "66"),
            FilaConcentrado.cruda(7, "Joel Ficticio Diez", "Club Sur", "Varonil", "SUB 15", "66"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private ResultService resultados;
    private CombateService combates;
    private SesionService sesiones;
    private FuncionService funciones;
    private PeleasDelEvento peleas;
    private final List<String> guardados = new ArrayList<>();
    private final List<byte[]> datos = new ArrayList<>();

    private final Exportar.Guardar guardar = (owner, nombre, bytes) -> {
        guardados.add(nombre);
        datos.add(bytes);
        return nombre;
    };

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        torneo = new TorneoService(db, () -> 11L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        for (var d : torneo.divisiones(EVENTO)) {
            torneo.sortear(EVENTO, d.id());
        }
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        combates = new CombateService(db, torneo, fights, resultados);
        sesiones = new SesionService(db, torneo, combates);
        funciones = new FuncionService(db, fights);
        peleas = new PeleasDelEvento(db, torneo, combates, sesiones, funciones);
    }

    @AfterEach
    void close() {
        db.close();
    }

    // ------------------------------------------------------------------ ayudas

    private ReporteDelEvento reporte() {
        return new ReporteDelEvento(funciones, resultados::sheet, new ExportService(), () -> Optional.of(EVENTO),
                guardar).conTorneo(peleas, combates, torneo);
    }

    private void papelDeLaSiguiente() {
        sesiones.capturarPapel(EVENTO, peleas.siguiente(EVENTO).orElseThrow().combateId(), Ganador.ROJA, Metodo.WP,
                null, new Votos(5, 0));
    }

    /** La pelea 1 en vivo, terminada por KO y cerrada: su resultado sale del sistema, no de papel. */
    private void primeraEnVivo() {
        var pelea = combates.pelearEnVivo(EVENTO, peleas.siguiente(EVENTO).orElseThrow().combateId());
        new PeleaRepository(db).updateEstado(pelea.id(), EstadoPelea.EN_CURSO);
        var rounds = new RoundRepository(db);
        rounds.save(new Round(pelea.id(), 1, EstadoRound.CERRADO, 1L, 2L, false));
        rounds.save(new Round(pelea.id(), 2, EstadoRound.ABIERTO, 3L, null, false));
        var tarjetas = new TarjetaRoundRepository(db);
        for (int juez = 1; juez <= pelea.jueces(); juez++) {
            for (int round = 1; round <= 2; round++) {
                tarjetas.save(new TarjetaRound(pelea.id(), juez, round, 10, 9, EstadoTarjeta.ENVIADA,
                        OrigenTarjeta.JUEZ, 2L));
            }
        }
        new TerminationService(db, (f, m) -> {
        }, () -> 9L).terminate(pelea.id(),
                new TerminationService.Input(MotivoTerminacion.KO, null, Esquina.ROJA, 2, "1:42", null),
                TerminationService.CONFIRM_WORD);
        resultados.close(pelea.id());
    }

    /** Resuelve las cuatro peleas del evento: la primera en vivo y las demás de papel. */
    private void todasResueltas() {
        primeraEnVivo();
        while (peleas.siguiente(EVENTO).isPresent()) {
            papelDeLaSiguiente();
        }
        assertTrue(peleas.resueltas(EVENTO), "el fixture deja las cuatro peleas con resultado");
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

    // ------------------------------------------------------------------ las peleas y los campeones

    @Test
    void unEventoDeDosDivisionesTerminadasDaDosCampeonesYTodasSusPeleasEnOrden() {
        todasResueltas();

        var ev = reporte().armar(EVENTO);

        assertTrue(ev.esTorneo());
        assertEquals("Copa inventada", ev.nombre());
        var filas = ev.torneo();
        assertEquals(List.of(1, 2, 3, 4), filas.stream().map(ReporteSesion.Fila::pelea).toList(),
                "todas las peleas del evento, con su número, en el orden de las sesiones");
        for (var f : filas) {
            assertFalse(f.division().isBlank(), "cada pelea dice su división");
            assertFalse(f.roja().isBlank() || f.azul().isBlank());
            assertFalse(f.clubRoja().isBlank() || f.clubAzul().isBlank(), "con el club de cada esquina");
            assertTrue(f.resultado() != null, "ya tiene resultado");
        }
        assertEquals(Origen.SISTEMA, filas.get(0).resultado().origen(), "la 1 salió de una pelea en vivo");
        assertEquals(Metodo.KO, filas.get(0).resultado().metodo());
        for (var f : filas.subList(1, 4)) {
            assertEquals(Origen.PAPEL, f.resultado().origen());
            assertTrue(ReporteSesion.decision(f).endsWith("papel"), "la marca papel: " + ReporteSesion.decision(f));
        }
        assertEquals(0, ev.faltan());

        // un campeón por división, en el orden de las divisiones; es quien ganó la última pelea de su división
        var divisiones = torneo.divisiones(EVENTO);
        assertEquals(divisiones.stream().map(TorneoQuery::titulo).toList(),
                ev.campeones().stream().map(ReporteEvento.Campeon::division).toList());
        assertEquals(2, ev.campeones().size());
        for (var c : ev.campeones()) {
            var final_ = filas.stream().filter(f -> f.division().equals(c.division()))
                    .max(Comparator.comparingInt(ReporteSesion.Fila::pelea)).orElseThrow();
            assertEquals(ReporteSesion.ganador(final_), c.nombre(), "campeón de " + c.division());
            assertFalse(c.club().isBlank(), "con su club");
        }
    }

    @Test
    void conPeleasSinResultadoElBotonDiceFaltanNPeleas() throws Exception {
        var reporte = reporte();
        var antes = FxTest.onFx(() -> reporte.accion(EVENTO, new javafx.scene.control.Label()));
        assertFalse(antes.listo());
        assertTrue(antes.boton().isDisabled());
        assertTrue(antes.boton().getStyleClass().contains("secondary"));
        assertEquals("Faltan 4 peleas por cerrar", antes.motivo().getText());

        papelDeLaSiguiente(); // pelea 1; las otras dos de la sesión 1 y la final siguen pendientes
        var despues = FxTest.onFx(() -> reporte.accion(EVENTO, new javafx.scene.control.Label()));
        assertEquals("Faltan 3 peleas por cerrar", despues.motivo().getText(),
                "cuenta también la final que espera a sus esquinas");
        assertFalse(despues.listo());

        papelDeLaSiguiente();
        papelDeLaSiguiente();
        var casi = FxTest.onFx(() -> reporte.accion(EVENTO, new javafx.scene.control.Label()));
        assertEquals("Falta 1 pelea por cerrar", casi.motivo().getText());
        assertTrue(casi.boton().isDisabled());

        assertNull(reporte.armar(EVENTO).torneo().stream().filter(f -> f.resultado() == null).findFirst()
                .map(ReporteSesion.Fila::resultado).orElse(null), "la pelea que falta no inventa resultado");
    }

    @Test
    void conTodasResueltasElBotonQuedaListoYGeneraPdfCsvYExcelConLasMismasPeleas() throws Exception {
        todasResueltas();
        var reporte = reporte();
        var accion = FxTest.onFx(() -> reporte.accion(EVENTO, new javafx.scene.control.Label()));

        assertTrue(accion.listo());
        assertFalse(accion.boton().isDisabled());
        assertTrue(accion.boton().getStyleClass().contains("primary"));
        assertEquals(ReporteDelEvento.TEXTO, accion.boton().getText());

        FxTest.onFx(() -> {
            for (var formato : List.of("PDF", "CSV", "Excel")) {
                accion.boton().getContextMenu().getItems().stream().filter(i -> formato.equals(i.getText()))
                        .findFirst().orElseThrow().fire();
            }
            return null;
        });
        assertEquals(List.of("reporte-copa-inventada-2026-12-20.pdf", "reporte-copa-inventada-2026-12-20.csv",
                "reporte-copa-inventada-2026-12-20.xlsx"), guardados);

        var ev = reporte.armar(EVENTO);
        var pdf = texto(datos.get(0));
        var csv = new String(datos.get(1), StandardCharsets.UTF_8);
        try (var wb = new ReadableWorkbook(new ByteArrayInputStream(datos.get(2)))) {
            var xlsx = new StringBuilder();
            wb.getFirstSheet().read().forEach(r -> r.forEach(c -> xlsx.append(c == null ? "" : c.getText()).append('|')));
            for (var f : ev.torneo()) {
                for (var nombre : List.of(f.roja(), f.azul(), f.clubRoja(), f.clubAzul())) {
                    assertTrue(pdf.contains(nombre), "PDF · " + nombre);
                    assertTrue(csv.contains(nombre), "CSV · " + nombre);
                    assertTrue(xlsx.toString().contains(nombre), "Excel · " + nombre);
                }
            }
            for (var c : ev.campeones()) {
                assertTrue(pdf.contains(c.nombre()) && csv.contains(c.nombre()) && xlsx.toString().contains(c.nombre()),
                        "campeón en los tres formatos: " + c);
            }
        }
        assertTrue(pdf.contains("Campeones"), pdf);
    }

    @Test
    void unEventoAnteriorSaleComoHoy() {
        var viejo = funciones.crear("Velada anterior", LocalDate.of(2026, 11, 9), 3, 3,
                List.of(new Esquinas("Roja 1", "Azul 1"), new Esquinas("Roja 2", "Azul 2"))).id();

        var ev = reporte().armar(viejo);

        assertFalse(ev.esTorneo(), "sin divisiones, el reporte es el de la cartelera");
        assertEquals(List.of(1, 2), ev.peleas().stream().map(ReporteEvento.Entrada::orden).toList());
        assertTrue(ev.campeones().isEmpty());
        assertEquals("Faltan 2 peleas por cerrar", ReporteDelEvento.motivo(funciones.cartelera(viejo)));
        assertEquals(ev.peleas().size(), funciones.cartelera(viejo).size());
    }
}
