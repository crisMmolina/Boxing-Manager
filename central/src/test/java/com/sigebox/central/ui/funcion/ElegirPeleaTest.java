package com.sigebox.central.ui.funcion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.PeleasDelEvento.Estado;
import com.sigebox.central.service.PeleasDelEvento.PeleaDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.result.ReporteDelEvento;
import com.sigebox.central.ui.result.ResultStepScreen;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.ModalTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.TorneoQuery;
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
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.torneo.FilaConcentrado;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-131: escoger qué pelea pasa a en vivo desde Evento, En vivo y Resultado (spec 014 §C, spec 012 §B y §D).
 * Datos inventados. Femenil (4 inscritas: dos combates y la final), Varonil (2: un combate) y Juvenil (3: un combate
 * y un descanso). Al sortear quedan cuatro combates por pelear.
 */
class ElegirPeleaTest {

    private static final String EVENTO = "ev-elegir";
    private static final Executor DIRECTO = Runnable::run;

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia de la Gran Montaña Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Deportivo Ficticio de la Región Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Ezra Ficticio Cinco", "Club Norte", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Sésar", "Club Sur", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(8, "Gil Ficticio Tomás", "Club Este", "Juvenil", "SUB 13", "48"),
            FilaConcentrado.cruda(9, "Hugo Ficticio Sáez", "Club Oeste", "Juvenil", "SUB 13", "48"),
            FilaConcentrado.cruda(10, "Ivo Ficticio Núñez", "Club Norte", "Juvenil", "SUB 13", "48"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private CombateService combates;
    private SesionService sesiones;
    private PeleasDelEvento peleas;
    private FuncionFlow flow;
    private FuncionService funciones;
    private ResultService resultados;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 4, 5));
        torneo = new TorneoService(db, () -> 7L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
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
        combates.alSiguiente((anterior, nueva) -> {
        });
        combates.alTerminarDivision((anterior, division) -> {
        });
        sesiones = new SesionService(db, torneo, combates);
        funciones = new FuncionService(db, fights);
        peleas = new PeleasDelEvento(db, torneo, combates, sesiones, funciones);
        flow = new FuncionFlow(funciones, new FuncionQuery(db));
        flow.conTorneo(peleas, combates);
    }

    @AfterEach
    void close() {
        db.close();
    }

    /** Sortea todas las divisiones del evento: de aquí salen la llave y las peleas por pelear. */
    private void sortear() {
        for (var d : torneo.divisiones(EVENTO)) {
            torneo.sortear(EVENTO, d.id());
        }
    }

    private int peleasCreadas() {
        return db.inTransaction(c -> {
            try (var st = c.createStatement(); var rs = st.executeQuery("SELECT COUNT(*) FROM fight")) {
                rs.next();
                return rs.getInt(1);
            }
        });
    }

    /** El primer combate por pelear de una rama (Femenil, Varonil o Juvenil). */
    private PeleaDelEvento de(String rama) {
        return flow.porPelear().stream().filter(p -> p.division().rama().equalsIgnoreCase(rama)).findFirst().orElseThrow();
    }

    /** Cierra la pelea por KO, como en la operación real: otra pelea solo se escoge cuando no hay una sin cerrar. */
    private void cerrar(Pelea pelea) {
        var lugares = new LugarJuezRepository(db);
        for (int n = 1; n <= 3; n++) {
            lugares.save(new LugarJuez(pelea.id(), n, "Juez " + n, "Tel " + n, "huella-" + n,
                    EstadoConexion.CONECTADO, "mesa", 1_000L + n));
            lugares.savePublicKey(pelea.id(), n, "llave-" + n);
        }
        new PeleaRepository(db).updateEstado(pelea.id(), EstadoPelea.EN_CURSO);
        var rounds = new RoundRepository(db);
        rounds.save(new Round(pelea.id(), 1, EstadoRound.CERRADO, 1L, 2L, false));
        rounds.save(new Round(pelea.id(), 2, EstadoRound.ABIERTO, 3L, null, false));
        var tarjetas = new TarjetaRoundRepository(db);
        for (int juez = 1; juez <= 5; juez++) {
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

    private List<String> bitacoraDeCombates() {
        return db.inTransaction(c -> {
            var out = new ArrayList<String>();
            try (var ps = c.prepareStatement(
                    "SELECT detail FROM funcion_log WHERE funcion_id = ? AND type = 'COMBATE_EN_VIVO' ORDER BY id")) {
                ps.setString(1, EVENTO);
                try (var rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(rs.getString(1));
                    }
                }
            }
            return out;
        });
    }

    // ------------------------------------------------------------------ las pruebas de DSK-131

    @Test
    void desdeEventoSeIniciaUnCombateQueNoEsElSiguiente() {
        sortear();
        var siguiente = flow.siguientePelea().orElseThrow();
        var tercero = flow.porPelear().get(2);
        assertNotEquals(siguiente.combateId(), tercero.combateId());

        var pelea = flow.start(tercero);

        // La pelea creada lleva las esquinas del combate escogido, no las de la siguiente en orden.
        assertEquals(tercero.roja().nombre(), pelea.esquinaRoja());
        assertEquals(tercero.azul().nombre(), pelea.esquinaAzul());
        assertEquals(tercero.numero(), peleas.numero(EVENTO, pelea.id()).orElseThrow());
    }

    @Test
    void enVivoSinPeleaOfreceEscoger() throws Exception {
        sortear();
        var siguiente = flow.siguientePelea().orElseThrow();
        var rondas = rondas();
        var screens = new Screens<Node>();
        var acciones = new ArrayList<String>();
        RoundsScreen.register(screens, rondas, () -> null, () -> {
        }, () -> Optional.of(siguiente), aviso -> acciones.add("iniciar"), aviso -> acciones.add("escoger"));

        var botones = FxTest.onFx(() -> botones(screens.show(RoundsScreen.ID)));
        // La siguiente pelea llega en segundo plano y se pinta en FX: se espera a que aparezca.
        esperarEnFx(() -> botones.stream().anyMatch(b -> ("Iniciar pelea " + siguiente.numero()).equals(b.getText())
                && b.isVisible()));

        var escoger = botones.stream().filter(b -> b.getText().equals("Escoger otra pelea")).findFirst();
        assertTrue(escoger.isPresent(), "En vivo sin pelea debe ofrecer «Escoger otra pelea»");
        assertFalse(FxTest.onFx(() -> escoger.get().isDisable()));
        assertTrue(botones.stream().anyMatch(b -> b.getText().equals("Iniciar pelea " + siguiente.numero())),
                "junto a la siguiente en orden");
        var abrirRound = FxTest.onFx(() -> botones.stream()
                .anyMatch(b -> "Abrir round".equals(b.getText()) && b.isVisible()));
        assertFalse(abrirRound, "sin pelea no se ofrece abrir un round");
        assertEquals(List.of(), acciones, "pintar no escoge ni inicia nada");
    }

    @Test
    void laListaSoloTraeCombatesPorPelear() {
        assertEquals(List.of(), flow.porPelear(), "sin sorteo no hay combates por pelear");
        sortear();
        var lista = flow.porPelear();
        // Dos combates de Femenil, uno de Varonil y uno de Juvenil: la final y el descanso no salen.
        assertEquals(4, lista.size());
        assertTrue(lista.stream().allMatch(p -> p.estado() == Estado.POR_PELEAR));
        assertTrue(lista.stream().allMatch(p -> p.roja() != null && p.azul() != null && p.peleaId() == null));
        assertTrue(lista.stream().allMatch(p -> p.combateId() != null && p.division() != null));

        var escogida = lista.get(0);
        flow.start(escogida);

        var despues = flow.porPelear();
        assertEquals(3, despues.size(), "la pelea creada ya no está por pelear");
        assertTrue(despues.stream().noneMatch(p -> p.combateId().equals(escogida.combateId())));
    }

    @Test
    void cambiarDeDivisionAvisaAntes() {
        sortear();
        var femenil = de("Femenil");
        var varonil = de("Varonil");

        // Sin pelea anterior no hay aviso.
        assertFalse(flow.cambiaDeDivision(femenil));

        cerrar(flow.start(femenil));
        var otraFemenil = flow.porPelear().stream()
                .filter(p -> p.division().id() == femenil.division().id()).findFirst().orElseThrow();
        assertFalse(flow.cambiaDeDivision(otraFemenil), "misma división: no hay aviso");
        assertTrue(flow.cambiaDeDivision(varonil), "otra división: hay que avisar antes");

        // El aviso coincide con lo que la bitácora escribe al crear la pelea.
        flow.start(varonil);
        var bitacora = bitacoraDeCombates();
        assertEquals(2, bitacora.size());
        assertTrue(bitacora.get(0).contains("primera pelea en vivo del evento"), bitacora.get(0));
        assertTrue(bitacora.get(1).contains("cambio de división"), bitacora.get(1));
    }

    // ------------------------------------------------------------------ lo que la lista vieja y el doble clic no pueden romper

    @Test
    void conUnaPeleaSinCerrarNoSeEscogeOtra() {
        sortear();
        var lista = flow.porPelear();
        flow.start(lista.get(0));
        var viejo = lista.get(1); // la lista se quedó vieja: ese combate sigue en ella

        assertThrows(IllegalStateException.class, () -> flow.start(viejo));

        assertEquals(1, peleasCreadas(), "no se crea una segunda pelea");
        assertEquals(3, flow.porPelear().size(), "nada queda a medias: la lista no cambia");
    }

    @Test
    void escogerDosVecesElMismoCombateNoCreaDosPeleas() {
        sortear();
        var escogida = flow.porPelear().get(0);
        flow.start(escogida);

        assertThrows(IllegalStateException.class, () -> flow.start(escogida));
        assertEquals(1, peleasCreadas());
    }

    @Test
    void elFiltroIgnoraAcentosYMayusculas() {
        sortear();
        var lista = flow.porPelear();
        assertEquals(List.of(), ElegirPelea.filtrar(lista, "no existe"), "sin resultados");
        assertEquals(lista, ElegirPelea.filtrar(lista, "   "), "sin texto, todo");
        assertEquals(1, ElegirPelea.filtrar(lista, "SESAR").size(), "sin acentos y en mayúsculas");
        assertEquals(1, ElegirPelea.filtrar(lista, "fito ficticio sésar").size());
        assertEquals(2, ElegirPelea.filtrar(lista, "FEMENIL").size(), "por división");
        assertEquals(1, ElegirPelea.filtrar(lista, "varonil").size());
    }

    @Test
    void cancelarElAvisoNoCambiaNada() {
        sortear();
        flow.start(de("Femenil"));
        var varonil = de("Varonil");
        var iniciadas = new int[] {0};
        var dialogos = new ElegirPelea.Dialogos() {
            @Override
            public Optional<PeleaDelEvento> elegir(List<PeleaDelEvento> lista) {
                return Optional.of(varonil);
            }

            @Override
            public boolean confirmarCambioDeDivision(String anterior, String nueva) {
                return false;
            }
        };

        new ElegirPelea(flow, DIRECTO, DIRECTO, dialogos).abrir(aviso -> {
        }, () -> iniciadas[0]++);

        assertEquals(0, iniciadas[0]);
        assertEquals(1, peleasCreadas());
        assertTrue(flow.porPelear().stream().anyMatch(p -> p.combateId().equals(varonil.combateId())));
    }

    @Test
    void dobleClicNoCreaDosPeleas() {
        sortear();
        var primera = de("Femenil");
        var iniciadas = new int[] {0};
        var pantalla = new ElegirPelea[1];
        var dialogos = new ElegirPelea.Dialogos() {
            @Override
            public Optional<PeleaDelEvento> elegir(List<PeleaDelEvento> lista) {
                // El segundo clic llega mientras el primero todavía tiene el diálogo abierto.
                pantalla[0].abrir(aviso -> {
                }, () -> iniciadas[0]++);
                return Optional.of(primera);
            }

            @Override
            public boolean confirmarCambioDeDivision(String anterior, String nueva) {
                return true;
            }
        };
        pantalla[0] = new ElegirPelea(flow, DIRECTO, DIRECTO, dialogos);
        pantalla[0].abrir(aviso -> {
        }, () -> iniciadas[0]++);

        assertEquals(1, peleasCreadas(), "una sola pelea aunque se pidió dos veces");
        assertEquals(1, iniciadas[0]);
    }

    /**
     * DSK-131 (1100 × 700): al sumar «Escoger otra pelea», la acción principal «Iniciar pelea 1» queda en la primera
     * línea de la fila de Evento; si baja de línea, bajan las secundarias.
     */
    @Test
    void enEventoA1100LaPrincipalQuedaEnLaPrimeraLinea() throws Exception {
        sortear();
        var torneo = new TorneoQuery(db, flow::funcionId);
        torneo.conCombates(combates);
        var pantallas = new Screens<Node>();
        FuncionScreen.register(pantallas, flow, () -> { }, null, torneo, id -> { }, aviso -> { });
        Map<String, Double> alturas = FxTest.onFx(() -> {
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            // Como la captura de Evento: con la barra lateral, que le quita ancho a la fila.
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, id -> { });
            Nav.apply(bar, FuncionScreen.ID);
            bar.showProgress("Copa inventada", 0, 0);
            raiz.setLeft(bar);
            var pagina = pantallas.show(FuncionScreen.ID);
            pagina.getStyleClass().add("screen");
            var page = new VBox(pagina);
            page.getStyleClass().add("content");
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            raiz.setCenter(scroll);
            var escena = new Scene(raiz, 1100, 700);
            Theme.apply(escena);
            raiz.applyCss();
            raiz.layout();
            var medidas = new HashMap<String, Double>();
            for (var b : botones(pagina)) {
                if (List.of("Iniciar pelea 1", "Escoger otra pelea", "Capturar en papel").contains(b.getText())) {
                    medidas.put(b.getText(), b.localToScene(b.getBoundsInLocal()).getMinY());
                }
            }
            return medidas;
        });
        assertEquals(3, alturas.size(), alturas.toString());
        double primera = alturas.values().stream().min(Double::compare).orElseThrow();
        assertEquals(primera, alturas.get("Iniciar pelea 1"), 0.5,
                "la principal debe quedar en la primera línea: " + alturas);
    }

    // ------------------------------------------------------------------ la lista pinta todas (DSK-131, crítica)

    @Test
    void laListaPintaLasCuatroPeleasSinHuecoA1100() throws Exception {
        sortear();
        var lista = flow.porPelear();
        assertEquals(4, lista.size());
        medirEnModal(lista, lv -> asertarSinHueco(lv, "cuatro peleas"));
    }

    @Test
    void laListaConTreintaPeleasNoDejaHuecoYSeAlcanzanTodas() throws Exception {
        var lista = peleasSinteticas(30, "Ana Ficticia", "Club Norte", "Berta Ficticia", "Club Sur");
        medirEnModal(lista, lv -> {
            asertarSinHueco(lv, "treinta peleas, nombres cortos");
            lv.scrollTo(29);
            pintar(lv);
            assertTrue(filasPintadas(lv).containsKey(29), "la pelea 30 se alcanza bajando la lista");
        });
    }

    @Test
    void conNombresLargosTreintaPeleasNoDejanHueco() throws Exception {
        var lista = peleasSinteticas(30,
                "Carla Ficticia de la Gran Montaña Dos Tercera Parte", "Club Deportivo Ficticio de la Región Norte",
                "Dora Ficticia Cuatro de la Costa Alta Oeste", "Club Oeste Metropolitano Regional Ficticio");
        medirEnModal(lista, lv -> asertarSinHueco(lv, "treinta peleas, nombres largos"));
    }

    @Test
    void despuesDeFiltrarYBorrarElFiltroLaListaSigueSinHueco() throws Exception {
        sortear();
        var lista = flow.porPelear();
        medirEnModal(lista, lv -> {
            var buscar = (TextField) lv.getScene().lookup(".elegir-pelea-buscar");
            asertarSinHueco(lv, "antes de filtrar");
            buscar.setText("sésar");
            pintar(lv);
            asertarSinHueco(lv, "filtrada");
            buscar.setText("");
            pintar(lv);
            asertarSinHueco(lv, "al borrar el filtro");
        });
    }

    @Test
    void laFilaElegidaTieneBordeDeTresAUnoContraLaSuperficieEnAmbosTemas() throws Exception {
        var lista = peleasSinteticas(4, "Ana Ficticia", "Club Norte", "Berta Ficticia", "Club Sur");
        for (var modo : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                return null;
            });
            var medida = medirFilaElegida(lista);
            assertTrue(medida[0] >= 3.0, modo + ": el borde de la fila elegida sale a "
                    + String.format("%.2f", medida[0]) + ":1 contra la superficie (se pide 3:1)");
            assertEquals(medida[2], medida[1], 0.5, modo + ": la fila elegida mueve su texto en horizontal");
            assertEquals(medida[4], medida[3], 0.5, modo + ": la fila elegida mueve su texto en vertical");
            assertTrue(medida[5] < 0.3, modo + ": el relleno de la fila elegida sigue siendo marino");
        }
    }

    @Test
    void escogerOtraEnEnVivoTieneContornoYAnilloDeFocoEnAmbosTemas() throws Exception {
        for (var modo : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                return null;
            });
            var ventana = ventana(1100, 700);
            try {
                FxTest.onFx(() -> {
                    var escoger = new Button("Escoger otra pelea");
                    escoger.setId("en-vivo-escoger-otra");
                    var otro = new Button("Otro");
                    for (var b : List.of(escoger, otro)) {
                        b.getStyleClass().add("secondary");
                    }
                    ventana.getScene().setRoot(new javafx.scene.layout.HBox(otro, escoger));
                    for (var b : List.of(escoger, otro)) {
                        b.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("focused"), false);
                    }
                    ventana.getScene().getRoot().applyCss();
                    var fondo = (javafx.scene.paint.Color) escoger.getBackground().getFills().getLast().getFill();
                    assertTrue(contraste(borde(escoger), fondo) >= 3.0, modo + ": el contorno sale a "
                            + String.format("%.2f", contraste(borde(escoger), fondo)) + ":1 (se pide 3:1)");
                    for (var b : List.of(escoger, otro)) {
                        b.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("focused"), true);
                    }
                    ventana.getScene().getRoot().applyCss();
                    assertEquals(borde(otro), borde(escoger), modo + ": con foco lleva el anillo de los demás botones");
                    return null;
                });
            } finally {
                FxTest.onFx(() -> {
                    ventana.close();
                    return null;
                });
            }
        }
    }

    private static javafx.scene.paint.Color borde(Button b) {
        return (javafx.scene.paint.Color) b.getBorder().getStrokes().getFirst().getTopStroke();
    }

    /**
     * Pinta la vista de la lista en una ventana mostrada y mide la fila 0 (elegida) y la 1, en el hilo de JavaFX. Se usa
     * la misma vista que {@link ElegirPelea#DIALOGS}; el marco del diálogo no cambia el color de la fila.
     */
    private static double[] medirFilaElegida(List<PeleaDelEvento> lista) throws Exception {
        var ventana = ventana(1100, 700);
        try {
            return FxTest.onFx(() -> {
                var vista = ElegirPelea.vista(lista);
                ventana.getScene().setRoot(vista.nodo());
                ventana.getScene().getRoot().applyCss();
                ventana.getScene().getRoot().layout();
                var lv = vista.lista();
                var elegida = celda(lv, 0);
                var otra = celda(lv, 1);
                var foto = lv.snapshot(new javafx.scene.SnapshotParameters(), null).getPixelReader();
                var fx = posicionEnLista(lv, elegida, true);
                var fy = posicionEnLista(lv, elegida, false);
                var ox = posicionEnLista(lv, otra, true);
                var oy = posicionEnLista(lv, otra, false);
                var borde = foto.getColor((int) fx + 1, (int) (fy + elegida.getHeight() / 2));
                var superficie = foto.getColor((int) ox + 1, (int) (oy + otra.getHeight() / 2));
                var txtElegida = etiquetaPelea(elegida).localToScene(etiquetaPelea(elegida).getBoundsInLocal());
                var txtOtra = etiquetaPelea(otra).localToScene(etiquetaPelea(otra).getBoundsInLocal());
                return new double[] {
                        contraste(borde, superficie),
                        txtElegida.getMinX() - fx,
                        txtOtra.getMinX() - ox,
                        txtElegida.getMinY() - fy,
                        txtOtra.getMinY() - oy,
                        foto.getColor((int) fx + 8, (int) fy + 4).getRed() };
            });
        } finally {
            FxTest.onFx(() -> {
                ventana.close();
                return null;
            });
        }
    }

    private static javafx.scene.control.ListCell<?> celda(ListView<?> lv, int indice) {
        for (var n : lv.lookupAll(".list-cell")) {
            var c = (javafx.scene.control.ListCell<?>) n;
            if (c.getIndex() == indice && !c.isEmpty()) {
                return c;
            }
        }
        throw new AssertionError("la lista no pinta la fila " + indice);
    }

    /** La etiqueta «Pelea N» de una fila (la primera línea del texto). */
    private static javafx.scene.control.Label etiquetaPelea(javafx.scene.control.ListCell<?> c) {
        for (var n : c.lookupAll(".label")) {
            if (n instanceof javafx.scene.control.Label l && l.getText() != null && l.getText().startsWith("Pelea ")) {
                return l;
            }
        }
        throw new AssertionError("la fila no tiene su etiqueta «Pelea»");
    }

    /** Posición izquierda (horizontal) o superior de {@code nodo} dentro de {@code lv}. */
    private static double posicionEnLista(ListView<?> lv, javafx.scene.Node nodo, boolean horizontal) {
        var en = nodo.localToScene(nodo.getBoundsInLocal());
        var lista = lv.localToScene(lv.getBoundsInLocal());
        return horizontal ? en.getMinX() - lista.getMinX() : en.getMinY() - lista.getMinY();
    }

    /** Contraste WCAG entre dos colores opacos (1:1 a 21:1). */
    private static double contraste(javafx.scene.paint.Color a, javafx.scene.paint.Color b) {
        double la = luminancia(a);
        double lb = luminancia(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminancia(javafx.scene.paint.Color c) {
        return 0.2126 * lineal(c.getRed()) + 0.7152 * lineal(c.getGreen()) + 0.0722 * lineal(c.getBlue());
    }

    private static double lineal(double v) {
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    /** Abre el diálogo real a 1100 × 700 con {@code lista} y corre {@code medir} con la lista ya pintada. */
    private static void medirEnModal(List<PeleaDelEvento> lista, java.util.function.Consumer<ListView<?>> medir)
            throws Exception {
        var ventana = ventana(1100, 700);
        try {
            ModalTest.abrirYActuar(() -> ElegirPelea.DIALOGS.elegir(lista), () -> {
                var lv = (ListView<?>) ventana.getScene().lookup("#elegir-pelea-lista");
                pintar(lv);
                medir.accept(lv);
            });
        } finally {
            FxTest.onFx(() -> {
                ventana.close();
                return null;
            });
        }
    }

    /** Aplica el estilo y el diseño de la escena: la lista vuelve a repartir sus filas. */
    private static void pintar(ListView<?> lv) {
        var raiz = lv.getScene().getRoot();
        raiz.applyCss();
        raiz.layout();
    }

    /** Filas con contenido que la lista pinta ahora: índice y borde inferior, medido dentro de la lista. */
    private static java.util.Map<Integer, Double> filasPintadas(ListView<?> lv) {
        var out = new java.util.TreeMap<Integer, Double>();
        var arriba = lv.localToScene(lv.getBoundsInLocal()).getMinY();
        for (var n : lv.lookupAll(".list-cell")) {
            var c = (javafx.scene.control.ListCell<?>) n;
            if (!c.isEmpty() && c.getItem() != null && c.isVisible() && c.getIndex() >= 0) {
                out.put(c.getIndex(), c.localToScene(c.getBoundsInLocal()).getMaxY() - arriba);
            }
        }
        return out;
    }

    /**
     * Sin hueco: si quedan peleas sin pintar después de la última pintada, esa última llega al borde de la lista (con
     * 40 px de margen). Las pintadas son contiguas desde la primera.
     */
    private static void asertarSinHueco(ListView<?> lv, String caso) {
        var pintadas = filasPintadas(lv);
        int total = lv.getItems().size();
        assertFalse(pintadas.isEmpty(), caso + ": la lista no pinta ninguna pelea");
        int ultima = java.util.Collections.max(pintadas.keySet());
        assertEquals(pintadas.size(), ultima + 1, caso + ": filas pintadas no contiguas " + pintadas.keySet());
        if (ultima < total - 1) {
            double borde = pintadas.get(ultima);
            assertTrue(borde >= lv.getHeight() - 40,
                    caso + ": hueco de " + Math.round(lv.getHeight() - borde) + " px bajo la fila " + (ultima + 1)
                            + " de " + total + " (alto de la lista " + Math.round(lv.getHeight()) + ")");
        }
    }

    /** {@code n} peleas por pelear con el mismo nombre base, numeradas desde la 1. */
    private static List<PeleaDelEvento> peleasSinteticas(int n, String roja, String clubRoja, String azul,
            String clubAzul) {
        var out = new ArrayList<PeleaDelEvento>();
        var division = new TorneoService.Division(1L, "FEMENIL", "SUB 15", "54", "", 1, 4, false);
        for (int i = 1; i <= n; i++) {
            out.add(new PeleaDelEvento(i, 1, (long) i, division,
                    new SesionService.Esquina(i, roja + " " + i, clubRoja),
                    new SesionService.Esquina(1000L + i, azul + " " + i, clubAzul),
                    Estado.POR_PELEAR, null, null));
        }
        return out;
    }

    // ------------------------------------------------------------------ teclado y diálogo real

    @Test
    void elegirConFlechasYEnter() throws Exception {
        sortear();
        var lista = flow.porPelear();
        var escogida = escogerEn(lista, escena -> {
            enfocar(escena, "#elegir-pelea-lista");
            tecla(escena.getFocusOwner(), KeyCode.DOWN);
            tecla(escena.getFocusOwner(), KeyCode.ENTER);
        });
        assertEquals(Optional.of(lista.get(1)), escogida, "la flecha abajo mueve la selección y Enter la escoge");
    }

    @Test
    void escCancelaElDialogoYNoCreaNada() throws Exception {
        sortear();
        var lista = flow.porPelear();
        var escogida = escogerEn(lista, escena -> tecla(masFoco(escena), KeyCode.ESCAPE));
        assertEquals(Optional.empty(), escogida);
        assertEquals(0, peleasCreadas());
    }

    @Test
    void flechaAbajoDesdeElBuscadorPasaALaLista() throws Exception {
        sortear();
        var lista = flow.porPelear();
        var foco = new AtomicReference<Node>();
        var escogida = escogerEn(lista, escena -> {
            enfocar(escena, ".elegir-pelea-buscar");
            tecla(escena.getFocusOwner(), KeyCode.DOWN);
            foco.set(escena.getFocusOwner());
            tecla(escena.getFocusOwner(), KeyCode.ENTER);
        });
        assertEquals("elegir-pelea-lista", foco.get().getId(), "la flecha abajo lleva el foco a la lista");
        assertEquals(Optional.of(lista.get(0)), escogida);
    }

    @Test
    void enterEnElBuscadorEscogeLaDelFiltro() throws Exception {
        sortear();
        var lista = flow.porPelear();
        var escogida = escogerEn(lista, escena -> {
            enfocar(escena, ".elegir-pelea-buscar");
            ((TextField) escena.getFocusOwner()).setText("sésar");
            tecla(escena.getFocusOwner(), KeyCode.ENTER);
        });
        assertEquals(Optional.of(lista.stream()
                .filter(p -> ElegirPelea.normal(p.roja().nombre()).contains("sesar")).findFirst().orElseThrow()),
                escogida);
    }

    /** Abre el diálogo real de escoger en una ventana de la app, lo maneja con {@code teclas} y devuelve lo escogido. */
    private static Optional<PeleaDelEvento> escogerEn(List<PeleaDelEvento> lista, Consumer<Scene> teclas)
            throws Exception {
        var ventana = ventana(1280, 800);
        try {
            return ModalTest.abrirYActuar(() -> ElegirPelea.DIALOGS.elegir(lista),
                    () -> teclas.accept(ventana.getScene()));
        } finally {
            FxTest.onFx(() -> {
                ventana.close();
                return null;
            });
        }
    }

    /** Una ventana de la app con el tema actual; cierra antes las que hubiera abiertas, para que el modal caiga aquí. */
    private static Stage ventana(double ancho, double alto) throws Exception {
        return FxTest.onFx(() -> {
            for (var w : List.copyOf(Window.getWindows())) {
                if (w instanceof Stage s && s.isShowing()) {
                    s.close();
                }
            }
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            raiz.setCenter(new Label("Pantalla de fondo"));
            var escena = new Scene(raiz, ancho, alto);
            Theme.apply(escena);
            var st = new Stage();
            st.setScene(escena);
            st.show();
            return st;
        });
    }

    private static void enfocar(Scene escena, String selector) {
        var nodo = escena.lookup(selector);
        assertNotNull(nodo, selector);
        nodo.requestFocus();
        assertSame(nodo, escena.getFocusOwner(), selector);
    }

    private static Node masFoco(Scene escena) {
        return escena.getFocusOwner() != null ? escena.getFocusOwner() : escena.getRoot();
    }

    private static void tecla(Node destino, KeyCode codigo) {
        Event.fireEvent(destino, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", codigo, false, false, false, false));
    }

    /** Espera a que {@code cumple} sea cierto en el hilo de JavaFX: las lecturas de la pantalla van en segundo plano. */
    private static void esperarEnFx(Callable<Boolean> cumple) throws Exception {
        var limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!Boolean.TRUE.equals(FxTest.onFx(cumple))) {
            if (System.nanoTime() > limite) {
                fail("la pantalla no llegó a su estado en 10 s");
            }
            Thread.sleep(20);
        }
    }

    // ------------------------------------------------------------------ capturas (SIGEBOX_SCREENSHOTS)

    /**
     * Capturas de DSK-131 en claro y oscuro, a 1280 × 800 y 1100 × 700: Evento, En vivo sin pelea y Resultado con
     * «Escoger otra pelea»; y el contenido del diálogo con la lista, filtrada, sin resultados, vacía, con foco, y el
     * aviso de cambio de división. Solo corre con {@code SIGEBOX_SCREENSHOTS=<carpeta>}.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeEscogerOtraPelea() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        sortear();
        var torneo = new TorneoQuery(db, flow::funcionId);
        torneo.conCombates(combates);
        var lista = flow.porPelear();
        // Las divisiones reales del sorteo, con el texto que muestra la app (no uno escrito a mano).
        var anterior = TorneoQuery.titulo(lista.get(0).division());
        var nueva = TorneoQuery.titulo(lista.stream().filter(p -> TorneoQuery.titulo(p.division()).contains("Varonil"))
                .findFirst().orElseThrow().division());
        var reporte = new ReporteDelEvento(funciones, resultados::sheet, new ExportService(), flow::funcionId);

        for (var modo : Theme.Mode.values()) {
            var sufijo = modo == Theme.Mode.LIGHT ? "claro" : "oscuro";
            FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                return null;
            });
            for (var tamano : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
                var sufijoTamano = tamano[0] + "x" + tamano[1] + "-" + sufijo;
                var pantallas = new Screens<Node>();
                FuncionScreen.register(pantallas, flow, () -> { }, null, torneo, id -> { },
                        aviso -> { });
                RoundsScreen.register(pantallas, rondas(), () -> null, () -> { }, () -> flow.siguientePelea(),
                        aviso -> { }, aviso -> { });
                ResultStepScreen.register(pantallas, resultados, new ExportService(), () -> null, flow, () -> { },
                        () -> { }, () -> { }, new ResultStepScreen.UltimaCerrada(flow::funcionId), aviso -> { },
                        reporte);
                escribir(out.resolve("evento-escoger-" + sufijoTamano + ".png"), tamano,
                        () -> pantallas.show(FuncionScreen.ID), true, esc -> { });
                escribirCuando(out.resolve("en-vivo-sin-pelea-" + sufijoTamano + ".png"), tamano,
                        () -> pantallas.show(RoundsScreen.ID), true, esc -> { }, esc -> {
                            var otra = esc.lookup("#en-vivo-escoger-otra");
                            return otra != null && otra.isVisible();
                        });
                escribir(out.resolve("resultado-escoger-" + sufijoTamano + ".png"), tamano,
                        () -> pantallas.show(ResultStepScreen.ID), true, esc -> { });
                escribir(out.resolve("lista-datos-" + sufijoTamano + ".png"), tamano,
                        () -> ElegirPelea.vista(lista).nodo(), false, esc -> { });
                escribir(out.resolve("lista-filtrada-" + sufijoTamano + ".png"), tamano, () -> {
                    var v = ElegirPelea.vista(lista);
                    v.buscar().setText("sésar");
                    return v.nodo();
                }, false, esc -> { });
                escribir(out.resolve("lista-sin-resultados-" + sufijoTamano + ".png"), tamano, () -> {
                    var v = ElegirPelea.vista(lista);
                    v.buscar().setText("zzz");
                    return v.nodo();
                }, false, esc -> { });
                escribir(out.resolve("lista-vacia-" + sufijoTamano + ".png"), tamano,
                        () -> ElegirPelea.vista(List.of()).nodo(), false, esc -> { });
                // El anillo de foco se fuerza con su pseudo-clase: una captura sin ventana activa no lo muestra.
                var enfocado = PseudoClass.getPseudoClass("focused");
                escribir(out.resolve("lista-foco-" + sufijoTamano + ".png"), tamano, () -> {
                    var v = ElegirPelea.vista(lista);
                    v.lista().getSelectionModel().select(1);
                    v.lista().pseudoClassStateChanged(enfocado, true);
                    return v.nodo();
                }, false, esc -> { });
                escribir(out.resolve("lista-foco-buscar-" + sufijoTamano + ".png"), tamano, () -> {
                    var v = ElegirPelea.vista(lista);
                    v.buscar().pseudoClassStateChanged(enfocado, true);
                    return v.nodo();
                }, false, esc -> { });
                capturarDialogo(out.resolve("dialogo-escoger-" + sufijoTamano + ".png"), tamano,
                        () -> ElegirPelea.DIALOGS.elegir(lista));
                capturarDialogo(out.resolve("dialogo-aviso-" + sufijoTamano + ".png"), tamano,
                        () -> ElegirPelea.DIALOGS.confirmarCambioDeDivision(anterior, nueva));
            }
        }
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
    }

    /** Un servicio de rondas de prueba, para la pantalla En vivo (sin jueces conectados). */
    private RoundService rondas() {
        return new RoundService(db, new RoundService.Broadcaster() {
            @Override
            public void roundOpened(String fightId, int round) {
            }

            @Override
            public void roundClosed(String fightId, int round, boolean forced) {
            }
        }, () -> 9L);
    }

    /**
     * Guarda una captura: la pantalla con su barra lateral (si {@code conBarra}) o solo el contenido, en una escena
     * del tamaño dado y con el tema actual. {@code alMostrar} corre con la escena ya armada (por ejemplo, para el foco).
     */
    private static void escribir(Path archivo, int[] tamano, Supplier<Node> contenido, boolean conBarra,
            Consumer<Scene> alMostrar) throws Exception {
        escribirCuando(archivo, tamano, contenido, conBarra, alMostrar, null);
    }

    /**
     * Como {@link #escribir}, pero espera a que {@code listo} sea cierto antes de la foto: la pantalla En vivo pinta
     * la siguiente pelea cuando llega su lectura en segundo plano.
     */
    private static void escribirCuando(Path archivo, int[] tamano, Supplier<Node> contenido, boolean conBarra,
            Consumer<Scene> alMostrar, Predicate<Scene> listo) throws Exception {
        var escena = FxTest.onFx(() -> {
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            if (conBarra) {
                var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, id -> { });
                Nav.apply(bar, FuncionScreen.ID);
                bar.showProgress("Copa inventada", 0, 0);
                root.setLeft(bar);
            }
            var node = contenido.get();
            node.getStyleClass().add("screen");
            var page = new VBox(node);
            page.getStyleClass().add("content");
            page.setAlignment(javafx.geometry.Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            root.setCenter(scroll);
            var scene = new Scene(root, tamano[0], tamano[1]);
            Theme.apply(scene);
            root.applyCss();
            root.layout();
            alMostrar.accept(scene);
            root.applyCss();
            root.layout();
            return scene;
        });
        if (listo != null) {
            esperarEnFx(() -> listo.test(escena));
        }
        var img = FxTest.onFx(() -> {
            var raiz = escena.getRoot();
            raiz.applyCss();
            raiz.layout();
            var foto = escena.snapshot(null);
            // Sacar la pantalla de la escena detiene sus refrescos periódicos antes de cerrar la base.
            escena.setRoot(new StackPane());
            return foto;
        });
        guardarPng(img, archivo);
    }

    /**
     * Captura el diálogo real ({@link ElegirPelea.Dialogos}) encima de una ventana de la app: {@code abrir} lo abre y la
     * foto se toma con el modal ya visible.
     */
    private static <T> void capturarDialogo(Path archivo, int[] tamano, Supplier<T> abrir) throws Exception {
        var ventana = ventana(tamano[0], tamano[1]);
        try {
            ModalTest.abrirYActuar(abrir, () -> guardarPng(ventana.getScene().snapshot(null), archivo));
        } finally {
            FxTest.onFx(() -> {
                ventana.close();
                return null;
            });
        }
    }

    private static void guardarPng(WritableImage img, Path archivo) {
        var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < buf.getHeight(); y++) {
            for (int x = 0; x < buf.getWidth(); x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        try {
            ImageIO.write(buf, "png", archivo.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ ayudas

    private static List<Button> botones(Node nodo) {
        var out = new ArrayList<Button>();
        if (nodo instanceof Button b) {
            out.add(b);
        }
        if (nodo instanceof Parent p) {
            for (var hijo : p.getChildrenUnmodifiable()) {
                out.addAll(botones(hijo));
            }
        }
        return out;
    }
}
