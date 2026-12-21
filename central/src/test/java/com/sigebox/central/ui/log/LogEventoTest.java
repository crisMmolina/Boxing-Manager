package com.sigebox.central.ui.log;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.EventLog;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.Labels;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.log.LogQuery.Filtro;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.EventoBitacora;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.awt.image.BufferedImage;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import com.sigebox.central.ui.theme.Theme;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-095 (spec 012 §F): la Bitácora es la del evento abierto: lo de sus peleas ({@code event_log}) y lo del torneo
 * ({@code funcion_log}) juntos por hora, cada pelea con su número del evento, y filtros por pelea, división y tipo.
 * Datos inventados: tres divisiones (A y B de cuatro, C de dos); la sesión 1 trae las peleas 1 y 2 de A, 3 y 4 de B.
 */
class LogEventoTest {

    private static final String EVENTO = "ev-bitacora";

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Elio Ficticio Cinco", "Club Norte", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(8, "Gael Ficticio Siete", "Club Este", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(9, "Hugo Ficticio Ocho", "Club Oeste", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(10, "Ivo Ficticio Nueve", "Club Norte", "Varonil", "SUB 15", "66"),
            FilaConcentrado.cruda(11, "Joel Ficticio Diez", "Club Sur", "Varonil", "SUB 15", "66"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private SesionService sesiones;
    private CombateService combates;
    private PeleasDelEvento peleas;
    private ResultService resultados;
    private String abierta;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrir() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-21", 3, 3));
        torneo = new TorneoService(db, () -> 11L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        for (var d : torneo.divisiones(EVENTO)) {
            torneo.sortear(EVENTO, d.id());
        }
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 21));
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
        peleas = new PeleasDelEvento(db, torneo, combates, sesiones, new FuncionService(db, fights));
    }

    @AfterEach
    void cerrar() {
        db.close();
    }

    private LogQuery consulta() {
        return new LogQuery(db, () -> Optional.of(EVENTO), peleas);
    }

    /** Pone en vivo la pelea número {@code numero} del evento y devuelve el id de su pelea. */
    private String enVivo(int numero) {
        // La mesa solo tiene una pelea abierta a la vez: la anterior se cierra por KO, como en la operación real.
        if (abierta != null) {
            cerrarConKo(abierta);
        }
        var combate = peleas.peleas(EVENTO).stream().filter(p -> p.numero() == numero).findFirst().orElseThrow();
        abierta = sesiones.pelearEnVivo(EVENTO, combate.combateId()).id();
        return abierta;
    }

    /** Lleva una pelea en vivo a su cierre por KO de la esquina roja (copia la operación real). */
    private void cerrarConKo(String peleaId) {
        var repo = new PeleaRepository(db);
        int jueces = repo.find(peleaId).orElseThrow().jueces();
        repo.updateEstado(peleaId, EstadoPelea.EN_CURSO);
        var rounds = new RoundRepository(db);
        rounds.save(new Round(peleaId, 1, EstadoRound.CERRADO, 1L, 2L, false));
        rounds.save(new Round(peleaId, 2, EstadoRound.ABIERTO, 3L, null, false));
        var tarjetas = new TarjetaRoundRepository(db);
        for (int juez = 1; juez <= jueces; juez++) {
            for (int round = 1; round <= 2; round++) {
                tarjetas.save(new TarjetaRound(peleaId, juez, round, 10, 9, EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ,
                        2L));
            }
        }
        new TerminationService(db, (f, m) -> {
        }, () -> 9L).terminate(peleaId,
                new TerminationService.Input(MotivoTerminacion.KO, null, Esquina.ROJA, 2, "1:42", null),
                TerminationService.CONFIRM_WORD);
        resultados.close(peleaId);
        abierta = null;
    }

    private void escribir(String tabla, String dueno, String tipo, String detalle, long horaMs) {
        var sql = tabla.equals("event_log")
                ? "INSERT INTO event_log (fight_id, type, detail, time_ms) VALUES (?, ?, ?, ?)"
                : "INSERT INTO funcion_log (funcion_id, type, detail, time_ms) VALUES (?, ?, ?, ?)";
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement(sql)) {
                ps.setString(1, dueno);
                ps.setString(2, tipo);
                ps.setString(3, detalle);
                ps.setLong(4, horaMs);
                ps.executeUpdate();
            }
            return null;
        });
    }

    private static List<String> tipos(List<EventoBitacora> filas) {
        return filas.stream().map(EventoBitacora::tipo).toList();
    }

    // ------------------------------------------------------------------ solo el evento abierto

    @Test
    void muestraSoloElEventoAbierto() {
        var vieja = enVivo(1);
        new EventLog(db).append(vieja, "ROUND_OPENED", "round 1 del viejo");
        new EventLog(db).append(null, "APP_START", "arranque");

        // Un evento nuevo, con su propia bitácora, pasa a ser el abierto (el más reciente).
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow("ev-nuevo", "Copa nueva", "2026-12-22", 3, 3));
        new FuncionRepository(db).log("ev-nuevo", "CONCENTRADO_REVISADO", "del nuevo");

        var filas = new LogQuery(db).find(new Filtro(null, null, null), 100);

        assertEquals(List.of("CONCENTRADO_REVISADO"), tipos(filas), filas.toString());
        assertEquals(List.of(), new LogQuery(db).fights().stream().filter(f -> !LogQuery.GLOBAL.equals(f)).toList());
    }

    @Test
    void lasPeleasYElTorneoVanJuntosPorHoraLoMasRecientePrimero() {
        var pelea = enVivo(1);
        escribir("event_log", pelea, "ROUND_OPENED", "t1", 1_000);
        escribir("funcion_log", EVENTO, "LUGAR_MOVIDO", "t2", 2_000);
        escribir("event_log", pelea, "SUBMIT_ROUND", "t3", 3_000);
        escribir("funcion_log", EVENTO, "SESION_MOVIDA", "t4", 4_000);

        var detalles = consulta().find(new Filtro(null, null, null), 500).stream()
                .map(EventoBitacora::detalle).filter(d -> d != null && d.matches("t\\d")).toList();

        assertEquals(List.of("t4", "t3", "t2", "t1"), detalles);
    }

    // ------------------------------------------------------------------ el número del evento

    @Test
    void cadaPeleaSaleConElNumeroDelEventoYSusEsquinas() {
        var dos = enVivo(2);
        var tres = enVivo(3);

        for (var q : List.of(consulta(), new LogQuery(db))) { // inyectada y la que arma App
            var nombres = q.nombres();
            assertEquals(nombreEsperado(2), nombres.get(dos));
            assertEquals(nombreEsperado(3), nombres.get(tres));
            assertTrue(nombres.get(dos).startsWith("Pelea 2 · "), nombres.get(dos));
            assertTrue(nombres.get(dos).contains(" vs "), nombres.get(dos));
        }
    }

    private String nombreEsperado(int numero) {
        var p = peleas.peleas(EVENTO).stream().filter(x -> x.numero() == numero).findFirst().orElseThrow();
        return "Pelea " + numero + " · " + p.roja().nombre() + " vs " + p.azul().nombre();
    }

    // ------------------------------------------------------------------ papel (DSK-111)

    private PeleasDelEvento.PeleaDelEvento pelea(int numero) {
        return peleas.peleas(EVENTO).stream().filter(p -> p.numero() == numero).findFirst().orElseThrow();
    }

    private void capturarPapel(int numero) {
        sesiones.capturarPapel(EVENTO, pelea(numero).combateId(), Ganador.ROJA, Metodo.RSC, 1, null);
    }

    /** Captura en orden hasta la primera pelea cuyo id de combate no es su número, y devuelve ese número. */
    private int papelHastaQueElIdNoSeaElNumero() {
        int numero = 0;
        long combate;
        do {
            numero++;
            combate = pelea(numero).combateId();
            capturarPapel(numero);
        } while (combate == numero);
        return numero;
    }

    @Test
    void unResultadoDePapelSaleConElNumeroDelEventoYSusEsquinas() {
        int numero = papelHastaQueElIdNoSeaElNumero();
        var esperados = new ArrayList<String>();
        for (int n = numero; n >= 1; n--) {
            esperados.add(nombreEsperado(n)); // lo más reciente primero
        }

        for (var q : List.of(consulta(), new LogQuery(db))) { // inyectada y la que arma App
            var nombres = q.nombres();
            var filas = q.find(new Filtro(null, null, "RESULTADO_PAPEL"), 500);
            assertEquals(esperados, filas.stream().map(e -> LogQuery.nombre(nombres, e.peleaId())).toList());
        }
    }

    @Test
    void elFiltroPorPeleaIncluyeElPapelYNoLoCuentaComoSinPelea() {
        int numero = papelHastaQueElIdNoSeaElNumero();
        long combate = pelea(numero).combateId();
        var q = consulta();
        var clave = q.find(new Filtro(null, null, "RESULTADO_PAPEL"), 500).get(0).peleaId();

        assertEquals(List.of("RESULTADO_PAPEL"), tipos(q.find(new Filtro(clave, null, null), 500)));
        assertTrue(q.find(new Filtro(LogQuery.GLOBAL, null, null), 500).stream()
                .noneMatch(e -> e.tipo().equals("RESULTADO_PAPEL")));
        var opciones = q.fights().stream().map(id -> LogQuery.nombre(q.nombres(), id)).toList();
        var esperadas = new ArrayList<>(List.of(LogQuery.GLOBAL));
        for (int n = 1; n <= numero; n++) {
            esperadas.add(nombreEsperado(n));
        }
        assertEquals(esperadas, opciones, "las peleas del filtro, en el orden del evento");

        // Anulado el papel, su anulación se nombra igual; y si luego va en vivo, todo queda en la misma pelea.
        combates.anular(EVENTO, combate, "se capturó la pelea equivocada");
        assertEquals(nombreEsperado(numero), LogQuery.nombre(q.nombres(),
                q.find(new Filtro(null, null, "RESULTADO_ANULADO"), 500).get(0).peleaId()));
        var viva = enVivo(numero);
        var deLaPelea = tipos(q.find(new Filtro(viva, null, null), 500));
        assertTrue(deLaPelea.containsAll(List.of("RESULTADO_PAPEL", "RESULTADO_ANULADO")), deLaPelea.toString());
    }

    /** Spec 012: un solo número en pantalla. El id del combate («combate 4») queda en la base, no en la vista. */
    @Test
    void enLasFilasQueNombranLaPeleaElDetalleNoRepiteElNumeroDelCombate() throws Exception {
        int numero = papelHastaQueElIdNoSeaElNumero();
        long combate = pelea(numero).combateId();
        long division = pelea(numero).division().id();
        combates.anular(EVENTO, combate, "se capturó la pelea equivocada");
        enVivo(numero);

        // Lo que la pantalla escribe: columna Tipo (código), Pelea y Detalle.
        var filas = FxTest.onFx(() -> {
            var root = new StackPane(LogScreen.build(consulta(), LiveRefresh.DIRECT));
            new Scene(root, 1280, 800);
            root.applyCss();
            root.layout();
            var out = new ArrayList<List<String>>();
            for (var n : todos(root)) {
                if (n instanceof TableView<?> t) {
                    for (int r = 0; r < t.getItems().size(); r++) {
                        out.add(List.of(String.valueOf(t.getColumns().get(2).getCellData(r)),
                                String.valueOf(t.getColumns().get(1).getCellData(r)),
                                String.valueOf(t.getColumns().get(3).getCellData(r))));
                    }
                }
            }
            root.getScene().setRoot(new StackPane());
            return out;
        });

        var nombran = filas.stream().filter(f -> (f.get(1) + f.get(2)).contains("Pelea " + numero + " · ")).toList();
        assertTrue(nombran.stream().map(f -> f.get(0)).toList().containsAll(
                List.of("RESULTADO_PAPEL", "RESULTADO_ANULADO", "COMBATE_EN_VIVO")), filas.toString());
        for (var f : filas) {
            if ((f.get(1) + f.get(2)).contains("Pelea ")) {
                assertFalse(f.get(2).matches(".*combate \\d+.*"), f.toString());
            }
        }
        // Ni el filtro por división ni lo guardado cambian.
        assertTrue(tipos(consulta().find(new Filtro(null, division, null), 500)).containsAll(
                List.of("RESULTADO_PAPEL", "RESULTADO_ANULADO", "COMBATE_EN_VIVO")));
        var guardados = db.inTransaction(c -> {
            try (var st = c.createStatement(); var rs = st.executeQuery(
                    "SELECT detail FROM funcion_log WHERE type = 'RESULTADO_PAPEL'")) {
                var out = new ArrayList<String>();
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
                return out;
            }
        });
        assertTrue(!guardados.isEmpty() && guardados.stream().allMatch(d -> d.startsWith("combate ")),
                guardados.toString());
    }

    // ------------------------------------------------------------------ filtros

    @Test
    void filtraPorPeleaPorDivisionYPorTipo() {
        var uno = enVivo(1); // división A
        var tres = enVivo(3); // división B
        new EventLog(db).append(uno, "ROUND_OPENED", "round 1");
        new EventLog(db).append(tres, "ROUND_OPENED", "round 1");
        new EventLog(db).append(tres, "SUBMIT_ROUND", "lugar 1 round 1 ENVIADA");
        var lista = peleas.peleas(EVENTO);
        long a = lista.get(0).division().id();
        long b = lista.get(2).division().id();
        var q = consulta();

        // Por pelea: solo sus eventos de pelea.
        var dePelea = q.find(new Filtro(tres, null, null), 500);
        assertTrue(dePelea.stream().allMatch(e -> tres.equals(e.peleaId())), dePelea.toString());
        assertTrue(tipos(dePelea).contains("SUBMIT_ROUND"));
        // «(sin pelea)»: lo del torneo, sin pelea.
        var globales = q.find(new Filtro(LogQuery.GLOBAL, null, null), 500);
        assertTrue(globales.stream().allMatch(e -> e.peleaId() == null));
        assertTrue(tipos(globales).contains("SORTEO"));

        // Por división: sus peleas y lo del torneo que la nombra (sorteo, combate), nada de la otra.
        var deA = q.find(new Filtro(null, a, null), 500);
        assertTrue(tipos(deA).contains("ROUND_OPENED") && tipos(deA).contains("SORTEO"), tipos(deA).toString());
        assertTrue(deA.stream().noneMatch(e -> tres.equals(e.peleaId())), deA.toString());
        assertEquals(1, deA.stream().filter(e -> e.tipo().equals("SORTEO")).count());
        assertTrue(deA.stream().filter(e -> e.tipo().equals("SORTEO")).allMatch(e -> e.detalle().contains("división " + a)));
        var deB = q.find(new Filtro(null, b, null), 500);
        assertTrue(deB.stream().anyMatch(e -> tres.equals(e.peleaId())));
        assertTrue(deB.stream().noneMatch(e -> uno.equals(e.peleaId())));

        // Por tipo, y los tres juntos.
        assertEquals(3, q.find(new Filtro(null, null, "SORTEO"), 500).size());
        assertEquals(1, q.find(new Filtro(null, a, "SORTEO"), 500).size());
        assertEquals(0, q.find(new Filtro(tres, a, "ROUND_OPENED"), 500).size());
        assertEquals(1, q.find(new Filtro(tres, b, "ROUND_OPENED"), 500).size());

        // Las opciones de los filtros: las peleas en el orden del evento, las tres divisiones y los tipos que hay.
        assertEquals(List.of(LogQuery.GLOBAL, uno, tres), q.fights());
        assertEquals(3, q.divisiones().size());
        assertEquals(a, q.divisiones().get(0).id());
        assertEquals("Femenil · Sub 15 · 54 kg", q.divisiones().get(0).titulo());
        assertTrue(q.types().containsAll(List.of("SORTEO", "ROUND_OPENED", "SUBMIT_ROUND", "COMBATE_EN_VIVO")),
                q.types().toString());
    }

    // ------------------------------------------------------------------ la pantalla

    @Test
    void trasSortearYBloquearUnaLlaveLaBitacoraMuestraSorteoYSorteoBloqueado() throws Exception {
        torneo.bloquear(EVENTO, torneo.divisiones(EVENTO).get(0).id());

        var etiquetas = FxTest.onFx(() -> {
            var root = new StackPane(LogScreen.build(consulta(), LiveRefresh.DIRECT));
            new Scene(root, 1280, 800);
            root.applyCss();
            root.layout();
            var out = new ArrayList<String>();
            for (var n : todos(root)) {
                if (n instanceof TableView<?> t) {
                    for (var fila : t.getItems()) {
                        out.add(Labels.evento(((EventoBitacora) fila).tipo()));
                    }
                }
            }
            root.getScene().setRoot(new StackPane());
            return out;
        });

        assertTrue(etiquetas.contains("Sorteo"), etiquetas.toString());
        assertTrue(etiquetas.contains("Sorteo bloqueado"), etiquetas.toString());
    }

    @Test
    void laPantallaTraeLosTresFiltrosYNombraLasPeleasPorSuNumero() throws Exception {
        var dos = enVivo(2);
        new EventLog(db).append(dos, "ROUND_OPENED", "round 1");

        var textos = FxTest.onFx(() -> {
            var root = new StackPane(LogScreen.build(consulta(), LiveRefresh.DIRECT));
            new Scene(root, 1280, 800);
            root.applyCss();
            root.layout();
            var out = new ArrayList<String>();
            int combos = 0;
            for (var n : todos(root)) {
                if (n instanceof javafx.scene.control.Label l && l.getStyleClass().contains("field-label")) {
                    out.add("campo:" + l.getText());
                }
                if (n instanceof ComboBox<?> c) {
                    combos++;
                }
                if (n instanceof TableView<?> t) {
                    for (var col : t.getColumns()) {
                        for (int r = 0; r < t.getItems().size(); r++) {
                            out.add(String.valueOf(col.getCellData(r)));
                        }
                    }
                }
            }
            out.add("combos:" + combos);
            root.getScene().setRoot(new StackPane());
            return out;
        });

        assertTrue(textos.containsAll(List.of("campo:Pelea", "campo:División", "campo:Tipo", "combos:3")),
                textos.toString());
        assertTrue(textos.contains(nombreEsperado(2)), textos.toString());
        assertFalse(textos.stream().anyMatch(t -> t.contains(dos)), "el id interno no se muestra: " + textos);
    }

    @Test
    void elegirUnaDivisionEnLaPantallaDejaSoloLoDeEsaDivision() throws Exception {
        var uno = enVivo(1); // división A
        var tres = enVivo(3); // división B
        new EventLog(db).append(uno, "ROUND_OPENED", "round 1");
        new EventLog(db).append(tres, "ROUND_OPENED", "round 1");
        long a = peleas.peleas(EVENTO).get(0).division().id();

        var peleasMostradas = FxTest.onFx(() -> {
            var root = new StackPane(LogScreen.build(consulta(), LiveRefresh.DIRECT));
            new Scene(root, 1280, 800);
            root.applyCss();
            root.layout();
            @SuppressWarnings("unchecked")
            var division = (ComboBox<String>) todos(root).stream().filter(n -> n instanceof ComboBox<?>).skip(1)
                    .findFirst().orElseThrow();
            division.setValue(String.valueOf(a));
            @SuppressWarnings("unchecked")
            var tabla = (TableView<EventoBitacora>) todos(root).stream().filter(n -> n instanceof TableView<?>)
                    .findFirst().orElseThrow();
            return new Object[] {root, tabla};
        });
        Thread.sleep(500);
        var ids = FxTest.onFx(() -> {
            @SuppressWarnings("unchecked")
            var tabla = (TableView<EventoBitacora>) peleasMostradas[1];
            var out = tabla.getItems().stream().map(EventoBitacora::peleaId).filter(id -> id != null).distinct().toList();
            ((StackPane) peleasMostradas[0]).getScene().setRoot(new StackPane());
            return out;
        });

        assertEquals(List.of(uno), ids);
    }

    // ------------------------------------------------------------------ los tipos de los servicios

    @Test
    void cadaTipoQueEscribenTorneoCombateYSesionTieneSuNombreEnEspanol() throws IOException {
        var literal = Pattern.compile("\\.log\\(\\s*[A-Za-z_.()]+,\\s*\"([A-Z][A-Z_]+)\"");
        var tipos = new TreeSet<String>();
        for (var servicio : List.of("TorneoService", "CombateService", "SesionService")) {
            var fuente = Path.of("src/main/java/com/sigebox/central/service", servicio + ".java");
            var m = literal.matcher(Files.readString(fuente));
            while (m.find()) {
                tipos.add(m.group(1));
            }
        }

        assertTrue(tipos.containsAll(List.of("SORTEO", "SORTEO_BLOQUEADO", "COMBATE_EN_VIVO", "SESION_MOVIDA")),
                tipos.toString());
        for (var tipo : tipos) {
            var etiqueta = Labels.evento(tipo);
            assertTrue(Labels.EVENTOS.containsKey(tipo), tipo + " sin nombre en Labels");
            assertFalse(etiqueta.isBlank() || etiqueta.equals(tipo) || etiqueta.matches(".*[A-Z]_[A-Z].*"),
                    tipo + " → " + etiqueta);
        }
    }

    // ------------------------------------------------------------------ capturas (no corren en CI)

    /** Evidencia de diseño: la Bitácora de un torneo, sin filtro y con la división A, en claro y en oscuro. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLaBitacoraDelEventoEnClaroYOscuro() throws Exception {
        var salida = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(salida);
        torneo.bloquear(EVENTO, torneo.divisiones(EVENTO).get(0).id());
        var uno = enVivo(1);
        new EventLog(db).append(uno, "ROUND_OPENED", "round 1");
        new EventLog(db).append(uno, "SUBMIT_ROUND", "lugar 1 round 1 ENVIADA");
        var tres = enVivo(3);
        new EventLog(db).append(tres, "JOIN_APPROVED", "lugar 1");
        new EventLog(db).append(tres, "ROUND_OPENED", "round 1");
        capturarPapel(4);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        for (var modo : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                return null;
            });
            var sufijo = modo == Theme.Mode.LIGHT ? "claro" : "oscuro";
            for (var vista : List.of("todo", "division")) {
                var raiz = new BorderPane();
                var escena = FxTest.onFx(() -> {
                    var pantalla = LogScreen.build(consulta(), LiveRefresh.DIRECT);
                    raiz.getStyleClass().add("app-root");
                    pantalla.getStyleClass().add("screen");
                    var pagina = new VBox(pantalla);
                    pagina.getStyleClass().add("content");
                    pagina.setAlignment(Pos.TOP_CENTER);
                    raiz.setCenter(pagina);
                    var e = new Scene(raiz, 1280, 800);
                    Theme.apply(e);
                    return e;
                });
                if (vista.equals("division")) {
                    FxTest.onFx(() -> {
                        @SuppressWarnings("unchecked")
                        var division = (ComboBox<String>) todos(raiz).stream()
                                .filter(n -> n instanceof ComboBox<?>).skip(1).findFirst().orElseThrow();
                        division.setValue(division.getItems().get(1));
                        division.getOnAction().handle(new javafx.event.ActionEvent()); // como cuando se elige en la lista
                        return null;
                    });
                }
                Thread.sleep(1600); // las lecturas de la pantalla llegan solas, una por segundo
                var imagen = FxTest.onFx(() -> {
                    raiz.applyCss();
                    raiz.layout();
                    var img = escena.snapshot(null);
                    escena.setRoot(new StackPane());
                    return img;
                });
                escribir(salida.resolve("bitacora-evento-" + vista + "-" + sufijo + ".png"), imagen);
            }
        }
    }

    private static void escribir(Path archivo, WritableImage img) throws IOException {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", archivo.toFile());
    }

    private static List<Node> todos(Node node) {
        var out = new ArrayList<Node>();
        out.add(node);
        if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(todos(c)));
        }
        return out;
    }
}
