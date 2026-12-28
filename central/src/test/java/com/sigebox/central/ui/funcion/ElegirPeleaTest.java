package com.sigebox.central.ui.funcion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.PeleasDelEvento.PeleaDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.App;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.result.ResultStepScreen;
import com.sigebox.central.ui.rounds.ModalesEnVivoTest;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Round;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-131 (spec 014 §C): el operador escoge qué combate pasa a en vivo desde Evento, En vivo y Resultado, no solo el
 * siguiente en orden. Datos inventados.
 */
class ElegirPeleaTest {

    private static final String ESCOGER = "Escoger otra pelea";
    private static final String INICIAR = "Iniciar esta pelea";
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Elio Ficticio Cinco", "Club Norte", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(8, "Gael Ficticio Siete", "Club Este", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(9, "Hugo Ficticio Ocho", "Club Oeste", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(10, "Iván Ficticio Nueve", "Club Norte", "Varonil", "SUB 15", "66"),
            FilaConcentrado.cruda(11, "Joel Ficticio Diez", "Club Sur", "Varonil", "SUB 15", "66"));

    @TempDir
    Path dir;

    private Database db;
    private FightService fights;
    private FuncionService funciones;
    private FuncionFlow flow;
    private TorneoQuery query;
    private CombateService combates;
    private ResultService resultados;
    private Screens<Node> screens;
    private Stage ventana;
    private String evento;
    private int aJueces;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void open() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        funciones = new FuncionService(db, fights);
        flow = new FuncionFlow(funciones, new FuncionQuery(db));
        query = new TorneoQuery(db, flow::funcionId);
        combates = new CombateService(db, query.torneo(), fights, resultados);
        query.conCombates(combates);
        var sesiones = new SesionService(db, query.torneo(), combates);
        flow.conTorneo(new PeleasDelEvento(db, query.torneo(), combates, sesiones, funciones), combates)
                .alEmpezar(() -> aJueces++);
        evento = funciones.crear("Copa inventada", LocalDate.of(2026, 12, 20), 3, 3, List.of()).id();
        query.torneo().revisar(evento, FILAS);
        query.torneo().confirmar(evento);
        query.divisiones(evento).forEach(d -> query.torneo().sortear(evento, d.division().id()));
        screens = new Screens<>();
        FuncionScreen.register(screens, flow, () -> { }, null, query, id -> { });
        ResultStepScreen.register(screens, resultados, null, this::activa, flow, flow::start, () -> { }, () -> { },
                null);
        var hub = new JudgeHub(db, new SeatTokens(), null);
        App.enVivo(screens, db, hub, RoundService.forHub(db, hub), this::activa, () -> { },
                new TerminarEnVivo(TerminationService.forHub(db, hub), resultados, TerminarEnVivo.DIALOGS,
                        cerrada -> { }), id -> flow.numero(id), () -> ElegirPelea.tarjeta(flow));
        ventana = ModalesEnVivoTest.ventanaDeLaApp();
        FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void close() throws Exception {
        FxTest.onFx(() -> {
            ((BorderPane) ventana.getScene().getRoot()).setCenter(new Label(""));
            ventana.close();
            Theme.setReducedMotion(null);
            return null;
        });
        db.close();
    }

    // ------------------------------------------------------------------ ayudas

    private String activa() {
        return fights.active().map(p -> p.id()).orElse(null);
    }

    private static List<Node> all(Node node) {
        var out = new ArrayList<Node>();
        out.add(node);
        if (node instanceof ScrollPane s && s.getContent() != null) {
            out.addAll(all(s.getContent()));
        } else if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(all(c)));
        }
        return out;
    }

    /** Lo que se lee en pantalla: sin lo que está oculto. */
    private static List<String> textos(Node root) {
        return all(root).stream().filter(n -> n instanceof Labeled && seVe(n)).map(n -> ((Labeled) n).getText())
                .toList();
    }

    private static boolean seVe(Node n) {
        for (Node x = n; x != null; x = x.getParent()) {
            if (!x.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static Button boton(Node root, String texto) {
        return all(root).stream().filter(n -> n instanceof Button b && texto.equals(b.getText()) && seVe(n))
                .map(Button.class::cast).findFirst()
                .orElseThrow(() -> new AssertionError("sin botón «" + texto + "» en " + textos(root)));
    }

    /** Muestra la pantalla {@code id} en la ventana de la app. */
    private Node mostrar(String id) throws Exception {
        return FxTest.onFx(() -> {
            var n = screens.show(id);
            ((BorderPane) ventana.getScene().getRoot()).setCenter(n);
            return n;
        });
    }

    /** Pulsa «Escoger otra pelea» en {@code id} y hace {@code paso} con el modal abierto. */
    private void escoger(String id, Consumer<Scene> paso) throws Exception {
        var pantalla = mostrar(id);
        ModalesEnVivoTest.encadenar(ventana.getScene(), () -> {
            boton(pantalla, ESCOGER).fire();
            return null;
        }, paso.andThen(ElegirPeleaTest::cancelar));
    }

    /** Cierra con Esc el modal que el paso dejó abierto. */
    private static void cancelar(Scene s) {
        if (ModalesEnVivoTest.modalDeArriba(s) != null) {
            ModalesEnVivoTest.tecla(s, KeyCode.ESCAPE);
        }
    }

    @SuppressWarnings("unchecked")
    private static ListView<PeleaDelEvento> lista(Scene s) {
        return (ListView<PeleaDelEvento>) ModalesEnVivoTest.modalDeArriba(s).lookup(".list-view");
    }

    private static void elegir(Scene s, PeleaDelEvento p) {
        lista(s).getSelectionModel().select(p);
    }

    /** Pelea en vivo {@code p} y la cierra con ganador por KO. */
    private void pelear(PeleaDelEvento p) {
        var pelea = combates.pelearEnVivo(evento, p.combateId());
        new PeleaRepository(db).updateEstado(pelea.id(), EstadoPelea.EN_CURSO);
        new RoundRepository(db).save(new Round(pelea.id(), 1, EstadoRound.ABIERTO, 1L, null, false));
        new TerminationService(db, (f, m) -> { }, () -> 9L).terminate(pelea.id(),
                new TerminationService.Input(MotivoTerminacion.KO, null, Esquina.ROJA, 1, "1:42", null),
                TerminationService.CONFIRM_WORD);
        resultados.close(pelea.id());
    }

    // ------------------------------------------------------------------ criterios

    @Test
    void desdeEventoSeIniciaUnCombateQueNoEsElSiguiente() throws Exception {
        var tercera = flow.porPelear().get(2);

        escoger(FuncionScreen.ID, s -> {
            assertTrue(ModalesEnVivoTest.boton(s, INICIAR).isDisabled(), "sin escoger no se inicia nada");
            elegir(s, tercera);
            ModalesEnVivoTest.boton(s, INICIAR).fire();
        });

        var pelea = fights.active().orElseThrow();
        assertEquals(tercera.roja().nombre(), pelea.esquinaRoja());
        assertEquals(tercera.azul().nombre(), pelea.esquinaAzul());
        assertEquals(1, aJueces, "va a Jueces con la pelea creada");
    }

    @Test
    void cancelarNoIniciaNada() throws Exception {
        escoger(FuncionScreen.ID, s -> {
            elegir(s, flow.porPelear().get(1));
            ModalesEnVivoTest.boton(s, "Cancelar").fire();
        });

        assertTrue(fights.active().isEmpty());
        assertEquals(0, aJueces);
    }

    @Test
    void enVivoSinPeleaOfreceEscoger() throws Exception {
        var pantalla = mostrar(RoundsScreen.ID);
        var siguiente = flow.siguientePelea().orElseThrow();

        FxTest.onFx(() -> {
            boton(pantalla, "Iniciar pelea " + siguiente.numero());
            assertFalse(boton(pantalla, ESCOGER).isDisabled());
            assertFalse(textos(pantalla).contains("Terminar pelea"), "sin pelea no hay nada que terminar");
            return null;
        });

        var ultima = flow.porPelear().getLast();
        escoger(RoundsScreen.ID, s -> {
            elegir(s, ultima);
            ModalesEnVivoTest.boton(s, INICIAR).fire();
        });
        assertEquals(ultima.roja().nombre(), fights.active().orElseThrow().esquinaRoja());
        assertEquals(1, aJueces);

        var conPelea = mostrar(RoundsScreen.ID);
        FxTest.onFx(() -> {
            assertTrue(textos(conPelea).contains("Terminar pelea"), "con pelea vuelve el tablero");
            assertFalse(textos(conPelea).contains(ESCOGER));
            return null;
        });
    }

    @Test
    void resultadoOfreceEscogerJuntoALaSiguiente() throws Exception {
        var ultima = flow.porPelear().getLast();
        escoger(ResultStepScreen.ID, s -> {
            elegir(s, ultima);
            ModalesEnVivoTest.boton(s, INICIAR).fire();
        });

        assertEquals(ultima.azul().nombre(), fights.active().orElseThrow().esquinaAzul());
        assertEquals(1, aJueces);
    }

    @Test
    void laListaSoloTraeCombatesPorPelear() throws Exception {
        var todas = flow.porPelear();
        assertEquals(5, todas.size());
        pelear(todas.get(0));
        combates.capturarPapel(evento, todas.get(1).combateId(), Ganador.ROJA, Metodo.WO, null, null, null, null);

        escoger(FuncionScreen.ID, s -> {
            var ids = lista(s).getItems().stream().map(PeleaDelEvento::combateId).toList();
            assertFalse(ids.contains(todas.get(0).combateId()), "la que ya se peleó");
            assertFalse(ids.contains(todas.get(1).combateId()), "la capturada en papel");
            assertTrue(ids.containsAll(todas.stream().skip(2).map(PeleaDelEvento::combateId).toList()));
            assertTrue(lista(s).getItems().stream().allMatch(p -> p.roja() != null && p.azul() != null));

            var buscar = (TextField) ModalesEnVivoTest.modalDeArriba(s).lookup(".text-field");
            buscar.setText("ivan");
            assertEquals(1, lista(s).getItems().size(), "busca por nombre, sin acentos");
            buscar.setText("sub 15 · 66");
            assertEquals(1, lista(s).getItems().size(), "busca por división");
            elegir(s, lista(s).getItems().get(0));
            buscar.setText("nadie con ese nombre");
            assertTrue(lista(s).getItems().isEmpty());
            assertTrue(ModalesEnVivoTest.boton(s, INICIAR).isDisabled(), "lo escondido no queda escogido");
        });
    }

    @Test
    void cambiarDeDivisionAvisaAntes() throws Exception {
        var primera = flow.porPelear().get(0);
        pelear(primera);
        var misma = flow.porPelear().stream().filter(p -> p.division().id() == primera.division().id()).findFirst()
                .orElseThrow();
        var otra = flow.porPelear().stream().filter(p -> p.division().id() != primera.division().id()).findFirst()
                .orElseThrow();

        escoger(FuncionScreen.ID, s -> {
            elegir(s, misma);
            assertFalse(avisa(s), "misma división: los jueces pasan solos");
            elegir(s, otra);
            assertTrue(avisa(s), "otra división: " + textos(ModalesEnVivoTest.modalDeArriba(s)));
        });

        assertTrue(fights.active().isEmpty(), "avisar no inicia nada");
    }

    private static boolean avisa(Scene s) {
        return textos(ModalesEnVivoTest.modalDeArriba(s)).stream()
                .anyMatch(t -> t != null && t.contains("los jueces se vuelven a unir"));
    }

    @Test
    void laPrimeraPeleaDelEventoNoAvisaDeCambioDeDivision() throws Exception {
        escoger(FuncionScreen.ID, s -> {
            elegir(s, flow.porPelear().getLast());
            assertFalse(avisa(s), "todavía no hay jueces unidos a otra división");
        });
    }

    @Test
    void conUnaPeleaSinCerrarNoSeEscogeOtra() throws Exception {
        combates.pelearEnVivo(evento, flow.porPelear().get(0).combateId());
        var pantalla = mostrar(FuncionScreen.ID);

        FxTest.onFx(() -> {
            var b = boton(pantalla, ESCOGER);
            assertTrue(b.isDisabled());
            assertEquals("Hay una pelea sin cerrar. Ciérrala para escoger otra.", b.getTooltip().getText());
            return null;
        });
        assertEquals(EstadoPelea.CREADA, fights.active().orElseThrow().estado());
    }

    // ------------------------------------------------------------------ capturas

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(Theme::loadFonts);
        pelear(flow.porPelear().get(0));
        for (var id : List.of(FuncionScreen.ID, RoundsScreen.ID, ResultStepScreen.ID)) {
            for (int ancho : new int[] {1100, 1280}) {
                for (var modo : Theme.Mode.values()) {
                    var pantalla = preparar(id, ancho, modo);
                    foto(out.resolve(id + "-" + ancho + "-" + (modo == Theme.Mode.DARK ? "oscuro" : "claro") + ".png"));
                    if (id.equals(FuncionScreen.ID)) {
                        var archivo = out.resolve("escoger-" + ancho + "-" + (modo == Theme.Mode.DARK ? "oscuro" : "claro")
                                + ".png");
                        ModalesEnVivoTest.encadenar(ventana.getScene(), () -> {
                            boton(pantalla, ESCOGER).fire();
                            return null;
                        }, s -> {
                            elegir(s, lista(s).getItems().stream().skip(2).findFirst().orElseThrow());
                            fotoFx(archivo);
                            cancelar(s);
                        });
                    }
                }
            }
        }
    }

    private Node preparar(String id, int ancho, Theme.Mode modo) throws Exception {
        return FxTest.onFx(() -> {
            if (Theme.mode() != modo) {
                Theme.toggle();
            }
            var s = ventana.getScene();
            Theme.apply(s);
            ventana.setWidth(ancho + ventana.getWidth() - s.getWidth());
            ventana.setHeight((ancho == 1100 ? 700 : 800) + ventana.getHeight() - s.getHeight());
            var n = screens.show(id);
            var pagina = new VBox(n);
            pagina.getStyleClass().add("content");
            var scroll = new ScrollPane(pagina);
            scroll.setFitToWidth(true);
            ((BorderPane) s.getRoot()).setCenter(scroll);
            return n;
        });
    }

    private void foto(Path archivo) throws Exception {
        FxTest.onFx(() -> {
            fotoFx(archivo);
            return null;
        });
    }

    private void fotoFx(Path archivo) {
        var raiz = ventana.getScene().getRoot();
        for (int i = 0; i < 3; i++) {
            raiz.applyCss();
            raiz.layout();
        }
        var img = ventana.getScene().snapshot(null);
        var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < buf.getHeight(); y++) {
            for (int x = 0; x < buf.getWidth(); x++) {
                buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
            }
        }
        try {
            ImageIO.write(buf, "png", archivo.toFile());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
