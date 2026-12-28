package com.sigebox.central.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DescuentoRepository;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.log.LogQuery;
import com.sigebox.central.ui.log.LogScreen;
import com.sigebox.central.ui.result.ReporteDelEvento;
import com.sigebox.central.ui.result.ResultStepScreen;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.ModalTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.central.ui.torneo.ConcentradoScreen;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.LlaveScreen;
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
import com.sigebox.core.model.TarjetaFinal;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.torneo.FilaConcentrado;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Shape;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-150 · Los detalles que dejó el barrido final (docs/specs/014-correcciones-uso/barrido.md, D1 a D10) y el diálogo
 * largo de DSK-151. Se mide en la columna de la app, a 1280 × 800 y 1100 × 700. Datos inventados.
 */
class DetallesBarridoV7Test {

    private static final String EVENTO = "ev-detalles";
    private static final String PELEA = "pelea-detalles";
    private static final double BARRA = 240;
    private static final Color SOBRE_OSCURO = Color.web("#F3F5F9");
    private static final Color FONDO_OSCURO = Color.web("#0A1F44");

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private FuncionService funciones;
    private final Screens<Node> screens = new Screens<>();
    private final List<Scene> escenas = new ArrayList<>();
    private String peleaActiva;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
    }

    @BeforeEach
    void abrir() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        funciones = new FuncionService(db, fights);
        var flow = new FuncionFlow(funciones, new FuncionQuery(db));
        var query = new TorneoQuery(db, flow::funcionId);
        torneo = query.torneo();
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        var combates = new CombateService(db, torneo, fights, resultados);
        query.conCombates(combates);
        var export = new ExportService();
        var reporte = new ReporteDelEvento(funciones, resultados::sheet, export, flow::funcionId);
        FuncionScreen.register(screens, flow, () -> { }, reporte);
        ConcentradoScreen.register(screens, query, id -> { }, TorneoQuery.DIALOGOS, LiveRefresh.DIRECT);
        LlaveScreen.register(screens, query, db, id -> { }, TorneoQuery.DIALOGOS, combates);
        LogScreen.register(screens, new LogQuery(db), LiveRefresh.DIRECT);
        ResultStepScreen.register(screens, resultados, export, () -> peleaActiva, Optional::empty, () -> { },
                id -> null, reporte);
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        FxTest.onFx(() -> {
            escenas.forEach(s -> s.setRoot(new StackPane()));
            tema(Theme.Mode.LIGHT);
            Theme.setReducedMotion(null);
            return null;
        });
        db.close();
    }

    // ------------------------------------------------------------------ D2 y D3: oscuro

    @Test
    void losIconosSeLeenSobreElMarinoEnOscuro() throws Exception {
        long division = division();
        oscuro();
        var sinSortear = abrir(LlaveScreen.ID, 1280, 800);
        trazoClaro(sinSortear, "Sortear");
        torneo.sortear(EVENTO, division);
        var sorteada = abrir(LlaveScreen.ID, 1280, 800);
        trazoClaro(sorteada, "Bloquear sorteo");
        torneo.bloquear(EVENTO, division);

        // El botón ⋯ con el cursor encima o con su menú abierto: el fondo de v7, no el casi negro anterior.
        var bloqueada = abrir(LlaveScreen.ID, 1280, 800);
        FxTest.onFx(() -> {
            var menu = (Region) conClase(bloqueada, "action-menu").get(0);
            for (var estado : List.of("hover", "showing")) {
                menu.pseudoClassStateChanged(PseudoClass.getPseudoClass(estado), true);
                menu.applyCss();
                assertEquals(FONDO_OSCURO, menu.getBackground().getFills().get(0).getFill(), "⋯ en " + estado);
                menu.pseudoClassStateChanged(PseudoClass.getPseudoClass(estado), false);
            }
            return null;
        });
    }

    @Test
    void elReporteDelEventoTieneSuIconoClaroEnOscuro() throws Exception {
        var f = funciones.crear("Copa inventada", LocalDate.of(2026, 12, 20), 3, 3,
                List.of(new Esquinas("Roja Ficticia", "Azul Ficticia")));
        new PeleaRepository(db).updateEstado(funciones.siguiente(f.id()).id(), EstadoPelea.CERRADA);
        oscuro();
        trazoClaro(abrir(FuncionScreen.ID, 1280, 800), "Reporte del evento");
    }

    // ------------------------------------------------------------------ D1: contadores de la base

    @Test
    void losContadoresDeLaBaseSonV7() throws Exception {
        funciones.crear("Copa inventada", LocalDate.of(2026, 12, 20), 3, 3,
                List.of(new Esquinas("Roja Ficticia", "Azul Ficticia")));
        for (var modo : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                tema(modo);
                return null;
            });
            var raiz = abrir(FuncionScreen.ID, 1100, 700);
            FxTest.onFx(() -> {
                var contadores = conClase(raiz, "stepper");
                assertEquals(2, contadores.size(), "rounds y jueces");
                for (var c : contadores) {
                    var fondo = ((Region) c).getBackground();
                    assertTrue(fondo == null || fondo.getFills().stream().allMatch(x -> Color.TRANSPARENT.equals(x.getFill())),
                            "el contador ya no va en una caja gris (" + modo + "): " + fondo);
                    for (var b : conClase(c, "stepper-button")) {
                        var boton = (Region) b;
                        assertEquals(44, boton.getMinHeight(), 0.01, "botón de 44 px, como en Nuevo evento");
                        assertEquals(1.5, boton.getBorder().getStrokes().get(0).getWidths().getTop(), 0.01, "con contorno");
                    }
                }
                return null;
            });
        }
    }

    // ------------------------------------------------------------------ D4, D5, D9 y D10: la llave

    @Test
    void laLlaveDeCuatroSeVeCompleta() throws Exception {
        long division = division();
        for (var medida : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
            var sinSortear = abrir(LlaveScreen.ID, medida[0], medida[1]);
            FxTest.onFx(() -> {
                assertTrue(conClase(sinSortear, "llave-barra").stream().noneMatch(Node::isManaged),
                        "sin combate elegido no queda una franja vacía");
                llaveCompleta(sinSortear, medida[0] + " sin sortear");
                return null;
            });
        }
        torneo.sortear(EVENTO, division);
        for (var medida : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
            var sorteada = abrir(LlaveScreen.ID, medida[0], medida[1]);
            FxTest.onFx(() -> {
                assertTrue(conClase(sorteada, "llave-barra").get(0).isManaged(), "con combate elegido, la barra se ve");
                llaveCompleta(sorteada, medida[0] + " sorteada");
                return null;
            });
        }
    }

    /** A 1100 una llave de ocho no cabe a lo ancho: su barra horizontal no puede taparle el último lugar. */
    @Test
    void laLlaveDeOchoNoPierdeSuUltimoLugar() throws Exception {
        long division = division("Ana F", "Bea F", "Carla F", "Dora F", "Elena F", "Fany F", "Gina F", "Hilda F");
        for (int vez = 0; vez < 2; vez++) { // sin sortear y sorteada
            for (var medida : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
                var raiz = abrir(LlaveScreen.ID, medida[0], medida[1]);
                var caso = "llave de 8 a " + medida[0] + (vez == 0 ? " sin sortear" : " sorteada");
                FxTest.onFx(() -> {
                    sinBarraVertical(deTipo(conClase(raiz, "llave-lienzo").get(0), ScrollPane.class).get(0), caso);
                    return null;
                });
            }
            if (vez == 0) {
                torneo.sortear(EVENTO, division);
            }
        }
    }

    @Test
    void laBarraDelCombateMuestraLosDosNombres() throws Exception {
        long division = division();
        torneo.sortear(EVENTO, division);
        var sorteada = abrir(LlaveScreen.ID, 1100, 700);
        FxTest.onFx(() -> {
            seLeeCompleto((Labeled) conClase(sorteada, "llave-barra-nombres").get(0));
            conClase(sorteada, "llave-contexto").forEach(n -> seLeeCompleto((Labeled) n)); // la semilla
            return null;
        });
        torneo.bloquear(EVENTO, division);
        var bloqueada = abrir(LlaveScreen.ID, 1100, 700);
        FxTest.onFx(() -> {
            seLeeCompleto((Labeled) conClase(bloqueada, "llave-barra-nombres").get(0));
            var linea = conClase(bloqueada, "llave-contexto").stream().map(Labeled.class::cast).toList();
            assertTrue(linea.stream().anyMatch(l -> l.getText().contains("«Bloquear sorteo»")), "la línea del bloqueo");
            linea.forEach(DetallesBarridoV7Test::seLeeCompleto);
            return null;
        });
    }

    @Test
    void elBuscadorDeDivisionesDiceTodoSuTexto() throws Exception {
        division();
        var raiz = abrir(DivisionesScreen.ID, 1100, 700);
        FxTest.onFx(() -> {
            buscadorCompleto(raiz, "cerrada");
            boton(raiz, "Más filtros").fire();
            medir(raiz);
            buscadorCompleto(raiz, "abierta");
            return null;
        });
    }

    // ------------------------------------------------------------------ D6 y D7: tablas

    @Test
    void losNombresNoSeCortanSiHayEspacio() throws Exception {
        resultado();
        for (var medida : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
            // En una ventana de verdad: el recorte solo salía al redondear los anchos en pantallas de escala 2.
            var ventana = FxTest.onFx(() -> {
                var s = new Stage(StageStyle.UNDECORATED);
                s.setScene(escena(ResultStepScreen.ID, medida[0], medida[1]));
                s.show();
                return s;
            });
            try {
                FxTest.onFx(() -> {
                    medir(ventana.getScene().getRoot());
                    var jueces = conClase(ventana.getScene().getRoot(), "resultado-juez");
                    assertEquals(3, jueces.size());
                    jueces.forEach(n -> seLeeCompleto((Labeled) n));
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

    @Test
    void laCategoriaYElDetalleSeLeenCompletos() throws Exception {
        division();
        torneo.revisar(EVENTO, List.of(
                FilaConcentrado.cruda(2, "Gina Ficticia", "Club Norte", "Femenil", "SUB 17", "54"),
                FilaConcentrado.cruda(3, "Hilda Ficticia", "Club Sur", "Femenil", "SUB 17", "54")));
        var concentrado = abrir(ConcentradoScreen.ID, 1100, 700);
        FxTest.onFx(() -> {
            var encabezado = conClase(concentrado, "concentrado-columnas").get(0);
            var textos = deTipo(encabezado, Labeled.class);
            assertTrue(textos.stream().anyMatch(l -> l.getText().equalsIgnoreCase("Categoría")), "falta la columna");
            textos.forEach(DetallesBarridoV7Test::seLeeCompleto);
            return null;
        });

        var aMano = funciones.crear("Copa a mano", LocalDate.of(2026, 12, 21), 3, 3, List.of(
                new Esquinas("Maximiliana Ficticia Inventada", "Bernardina Ficticia Imaginaria")));
        funciones.siguiente(aMano.id()); // «Siguiente pelea» deja los dos nombres en la bitácora
        var bitacora = abrir(LogScreen.ID, 1100, 700);
        FxTest.onFx(() -> {
            var celdas = deTipo(bitacora, javafx.scene.control.TableCell.class).stream()
                    .filter(c -> c.getText() != null && !c.getText().isBlank())
                    .filter(c -> !"PELEA".equals(c.getTableColumn().getText())).toList(); // cede con «…» y tooltip
            assertTrue(celdas.stream().anyMatch(c -> c.getText().contains("Bernardina")), "falta el detalle largo");
            celdas.forEach(DetallesBarridoV7Test::seLeeCompleto);
            return null;
        });
    }

    // ------------------------------------------------------------------ D8: el aviso

    @Test
    void elAvisoDiceDelJuez() throws Exception {
        var metodo = RoundsScreen.class.getDeclaredMethod("cierreSinJueces", int.class, List.class);
        metodo.setAccessible(true);
        var uno = FxTest.onFx(() -> aviso((Alert) metodo.invoke(null, 1, List.of(3))));
        assertTrue(uno.contains("Falta la tarjeta del juez 3."), uno);
        var dos = FxTest.onFx(() -> aviso((Alert) metodo.invoke(null, 1, List.of(1, 3))));
        assertTrue(dos.contains("Faltan las tarjetas de los jueces 1 y 3."), dos);
    }

    // ------------------------------------------------------------------ el diálogo largo (DSK-151)

    @Test
    void elDialogoLargoSeVeSinBarraSiCabe() throws Exception {
        var ventana = FxTest.onFx(() -> {
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            var s = new Stage();
            s.setScene(new Scene(raiz, 1100, 700));
            Theme.apply(s.getScene());
            s.show();
            return s;
        });
        try {
            var texto = "Reemplaza todo lo que hay ahora en la central (eventos, peleas y resultados) por este respaldo, "
                    + "que trae 2 eventos.\n\n"
                    + "Antes se guarda una copia de la base actual junto a la base, con la fecha y la hora.\n\n"
                    + "El respaldo tiene datos personales de los peleadores (nombre, club, categoría, peso y resultados, "
                    + "también de menores) y de los jueces.";
            ModalTest.abrirYActuar(() -> new Modal("¿Restaurar este respaldo?", Ui.body(texto), "Restaurar respaldo")
                    .seguro("Cancelar").mostrar(), () -> {
                        var raiz = ventana.getScene().getRoot();
                        medir(raiz);
                        var cuerpo = (ScrollPane) conClase(raiz, "modal-cuerpo").get(0);
                        sinBarraVertical(cuerpo, "el aviso de restaurar");
                    });
        } finally {
            FxTest.onFx(() -> {
                ventana.close();
                return null;
            });
        }
    }

    // ------------------------------------------------------------------ datos

    /** Una división de cuatro con nombres largos, sin sortear. */
    private long division() throws Exception {
        return division("Carla Ficticia", "Elena Ficticia", "Dora Ficticia", "Berta Ficticia");
    }

    private long division(String... inscritas) throws Exception {
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        long id = torneo.crearDivision(EVENTO, "femenil", "SUB 15", "54");
        for (var nombre : inscritas) {
            torneo.agregarInscrito(EVENTO, id, nombre, "Club Ficticio");
        }
        // La Llave se abre desde el menú ⋯ de su división, como en la app.
        var divisiones = abrir(DivisionesScreen.ID, 1280, 800);
        FxTest.onFx(() -> {
            deTipo(divisiones, MenuButton.class).stream().flatMap(m -> m.getItems().stream())
                    .filter(x -> "Ver llave".equals(x.getText())).findFirst().orElseThrow().fire();
            return null;
        });
        return id;
    }

    /** Una pelea terminada con tres jueces con nombre. */
    private void resultado() {
        peleaActiva = PELEA;
        new PeleaRepository(db).save(new Pelea(PELEA, "Roja Ficticia", "Azul Ficticia", 3, 3, EstadoPelea.TERMINADA,
                "2026-12-20"));
        for (int r = 1; r <= 3; r++) {
            new RoundRepository(db).save(new Round(PELEA, r, EstadoRound.CERRADO, 1L, 2L, false));
            for (int j = 1; j <= 3; j++) {
                new TarjetaRoundRepository(db).save(new TarjetaRound(PELEA, j, r, 10, 9, EstadoTarjeta.ENVIADA,
                        OrigenTarjeta.JUEZ, 1L));
            }
        }
        new DescuentoRepository(db).save(PELEA, 1, Esquina.ROJA, 3L); // con descuentos, la tabla lleva su nota abajo
        for (int j = 1; j <= 3; j++) {
            new LugarJuezRepository(db).save(new LugarJuez(PELEA, j, "Juez " + j, "A", "fp", EstadoConexion.CONECTADO,
                    "central", 1L));
            new TarjetaFinalRepository(db).save(new TarjetaFinal(PELEA, j, "ab".repeat(32), 1L), "firma");
        }
    }

    // ------------------------------------------------------------------ comprobaciones

    private static void trazoClaro(Parent raiz, String texto) throws Exception {
        FxTest.onFx(() -> {
            var trazos = conClase(boton(raiz, texto).getGraphic(), "icon-shape");
            assertFalse(trazos.isEmpty(), "«" + texto + "» lleva ícono");
            trazos.forEach(t -> assertEquals(SOBRE_OSCURO, ((Shape) t).getStroke(), "el ícono de «" + texto + "»"));
            return null;
        });
    }

    private static void llaveCompleta(Parent raiz, String caso) {
        var lienzo = (Region) conClase(raiz, "llave-lienzo").get(0);
        var area = deTipo(lienzo, ScrollPane.class).get(0);
        sinBarraVertical(area, caso);
        double sobra = area.getViewportBounds().getHeight() - area.getContent().getLayoutBounds().getHeight();
        assertTrue(sobra <= 40, "sobran " + sobra + " px vacíos bajo la llave (" + caso + ")");
    }

    private static void sinBarraVertical(ScrollPane area, String caso) {
        double contenido = area.getContent().getLayoutBounds().getHeight();
        double ventana = area.getViewportBounds().getHeight();
        assertTrue(contenido <= ventana + 0.5, caso + ": el contenido mide " + contenido + " y se ven " + ventana);
        assertTrue(area.lookupAll(".scroll-bar").stream().map(ScrollBar.class::cast)
                .filter(b -> b.getOrientation() == javafx.geometry.Orientation.VERTICAL)
                .noneMatch(Node::isVisible), caso + ": sale la barra de desplazamiento");
    }

    private static void buscadorCompleto(Parent raiz, String estado) {
        var buscar = (TextField) conClase(raiz, "divisiones-buscar").get(0);
        var texto = deTipo(buscar, Text.class).stream().filter(t -> buscar.getPromptText().equals(t.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("no se pinta el texto de ayuda"));
        double hueco = buscar.getWidth() - buscar.getInsets().getLeft() - buscar.getInsets().getRight();
        assertTrue(texto.getLayoutBounds().getWidth() <= hueco,
                "barra " + estado + ": el texto mide " + texto.getLayoutBounds().getWidth() + " y caben " + hueco);
    }

    /** Lo que se pinta es el texto entero: JavaFX lo cambia por uno con «…» cuando no cabe. */
    private static void seLeeCompleto(Labeled l) {
        var pintado = deTipo(l, Text.class).stream().filter(t -> t.getStyleClass().contains("text")).findFirst()
                .orElseThrow(() -> new AssertionError("no se pinta «" + l.getText() + "»"));
        assertEquals(l.getText(), pintado.getText(), "se corta a " + l.getWidth() + " px");
        assertTrue(pintado.getLayoutBounds().getHeight() <= l.getHeight() + 0.5, "«" + l.getText() + "» no cabe a lo alto");
    }

    // ------------------------------------------------------------------ ayudas

    private static String aviso(Alert a) {
        return a.getHeaderText() + " " + a.getContentText() + " " + deTipo(a.getDialogPane(), Labeled.class).stream()
                .map(Labeled::getText).toList();
    }

    private static void tema(Theme.Mode modo) {
        if (Theme.mode() != modo) {
            Theme.toggle();
        }
    }

    private static void oscuro() throws Exception {
        FxTest.onFx(() -> {
            tema(Theme.Mode.DARK);
            return null;
        });
    }

    /** La pantalla en la ventana de la app: la barra a la izquierda y la página en su columna con desplazamiento. */
    private Parent abrir(String id, int ancho, int alto) throws Exception {
        return FxTest.onFx(() -> {
            var raiz = escena(id, ancho, alto).getRoot();
            medir(raiz);
            return raiz;
        });
    }

    private Scene escena(String id, int ancho, int alto) {
        var barra = new Region();
        barra.setMinWidth(BARRA);
        barra.setPrefWidth(BARRA);
        var pagina = new VBox(screens.show(id));
        pagina.getStyleClass().add("content");
        var scroll = new ScrollPane(pagina);
        scroll.setFitToWidth(true);
        var raiz = new BorderPane(new StackPane(scroll));
        raiz.getStyleClass().add("app-root");
        raiz.setLeft(barra);
        var escena = new Scene(raiz, ancho, alto);
        Theme.apply(escena);
        escenas.add(escena);
        return escena;
    }

    private static void medir(Parent raiz) {
        for (int i = 0; i < 4; i++) {
            raiz.applyCss();
            raiz.layout();
        }
    }

    private static Button boton(Parent raiz, String texto) {
        return deTipo(raiz, Button.class).stream().filter(b -> texto.equals(b.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("falta el botón «" + texto + "»"));
    }

    private static List<Node> conClase(Node raiz, String clase) {
        return todos(raiz).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
    }

    private static <T extends Node> List<T> deTipo(Node raiz, Class<T> tipo) {
        return todos(raiz).stream().filter(tipo::isInstance).map(tipo::cast).toList();
    }

    private static List<Node> todos(Node nodo) {
        var out = new ArrayList<Node>();
        out.add(nodo);
        if (nodo instanceof ScrollPane s && s.getContent() != null && s.getSkin() == null) {
            out.addAll(todos(s.getContent()));
        } else if (nodo instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(todos(c)));
        }
        return out;
    }
}
