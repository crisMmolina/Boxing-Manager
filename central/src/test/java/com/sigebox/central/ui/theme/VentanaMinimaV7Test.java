package com.sigebox.central.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.setup.SetupScreen;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.Pelea;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-147: en la ventana mínima (1100 × 700) nada importante se corta: la dirección que teclean los jueces, la leyenda
 * de En vivo y el encabezado de Divisiones. Datos inventados.
 */
class VentanaMinimaV7Test {

    /** Lo que queda para la pantalla en una ventana de 1100 px, sin la barra lateral ni los márgenes. */
    private static final double ANCHO = 782;

    @TempDir
    Path dir;

    private Database db;
    private JudgeHub hub;
    private final List<Scene> escenas = new ArrayList<>();

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrir() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        FxTest.onFx(() -> {
            escenas.forEach(s -> s.setRoot(new StackPane()));
            Theme.setReducedMotion(null);
            return null;
        });
        if (hub != null) {
            hub.close();
        }
        db.close();
    }

    private Parent montar(Node pantalla) {
        var lista = new ScrollPane(pantalla); // como en la app: lo que no cabe de alto se desplaza, no se aplasta
        lista.setFitToWidth(true);
        lista.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        var raiz = new StackPane(lista);
        raiz.getStyleClass().add("app-root");
        var scene = new Scene(raiz, ANCHO, 700);
        Theme.apply(scene);
        escenas.add(scene);
        medir(raiz);
        return raiz;
    }

    private static void medir(Parent raiz) {
        for (int i = 0; i < 3; i++) {
            raiz.applyCss();
            raiz.layout();
        }
    }

    private static List<Label> etiquetas(Node n) {
        var out = new ArrayList<Label>();
        if (n instanceof Label l) {
            out.add(l);
        } else if (n instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(h -> out.addAll(etiquetas(h)));
        }
        return out;
    }

    /** Se pinta el texto entero, en uno o más renglones: si no cabe, JavaFX lo cambia por uno que termina en «...». */
    private static void entero(Label l) {
        assertEquals(l.getText(), ((Text) l.lookup(".text")).getText());
    }

    @Test
    void laDireccionDeLosJuecesSeLeeCompleta() throws Exception {
        FxTest.onFx(() -> {
            var tokens = new SeatTokens();
            var fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 1));
            hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), () -> 100_000L);
            fights.create("Roja Inventada", "Azul Inventado", 3, 3);
            var screens = new Screens<Node>();
            new SetupScreen(fights, hub, 53079, () -> { }, Runnable::run).register(screens, "jueces", "Jueces");
            var raiz = montar(screens.show("jueces"));
            var direccion = (Label) raiz.lookup(".direccion-ip");
            direccion.setText("192.168.100.138 : 53079"); // la más larga: la IP de esta máquina puede ser corta
            medir(raiz);
            entero(direccion);
            var nota = etiquetas(raiz).stream().filter(l -> l.getText().startsWith("Los teléfonos")).findFirst()
                    .orElseThrow();
            entero(nota);
            return null;
        });
    }

    @Test
    void laLeyendaDeEnVivoNoParteSusPalabras() throws Exception {
        FxTest.onFx(() -> {
            var f = "pelea-1";
            new PeleaRepository(db).save(new Pelea(f, "Roja Inventada", "Azul Inventado", 3, 3, EstadoPelea.EN_CURSO,
                    "2026-12-01"));
            var lugares = new LugarJuezRepository(db);
            for (int n = 1; n <= 3; n++) {
                lugares.save(new LugarJuez(f, n, "Juez Inventado " + n, "D-" + n, "fp", EstadoConexion.CONECTADO,
                        "central", 1L));
            }
            var rounds = new RoundService(db, new RoundService.Broadcaster() {
                @Override
                public void roundOpened(String fightId, int round) {
                }

                @Override
                public void roundClosed(String fightId, int round, boolean forced) {
                }
            }, () -> 5_000L);
            rounds.openRound(f, 1);
            var screens = new Screens<Node>();
            RoundsScreen.register(screens, rounds, new DescuentoService(db, ServerEvents.NONE, () -> 5_000L), () -> f,
                    () -> { });
            var pie = montar(screens.show(RoundsScreen.ID)).lookup(".envivo-pie");
            for (var palabra : List.of("Enviado", "Corregido", "Tardío", "Calificando")) {
                var l = etiquetas(pie).stream().filter(e -> e.getText().equals(palabra)).findFirst().orElseThrow();
                assertTrue(l.getWidth() >= l.prefWidth(-1) - 0.5,
                        palabra + " mide " + l.getWidth() + " y necesita " + l.prefWidth(-1));
            }
            var aviso = etiquetas(pie).stream().filter(e -> e.getText().startsWith("Si cierras")).findFirst()
                    .orElseThrow();
            entero(aviso);
            return null;
        });
    }

    @Test
    void elEncabezadoDeDivisionesNoSeCorta() throws Exception {
        FxTest.onFx(() -> {
            var evento = "ev-minima";
            new FuncionRepository(db).save(
                    new FuncionRepository.FuncionRow(evento, "Copa Inventada del Norte", "2026-12-20", 3, 3));
            var query = new TorneoQuery(db, () -> Optional.of(evento));
            var sub15 = query.torneo().crearDivision(evento, "Femenil", "SUB 15", "54");
            query.torneo().crearDivision(evento, "Varonil", "SUB 17", "60");
            query.torneo().agregarInscrito(evento, sub15, "Roja Inventada", "Club Ficticio 1");
            query.torneo().agregarInscrito(evento, sub15, "Azul Inventada", "Club Ficticio 2");
            var screens = new Screens<Node>();
            DivisionesScreen.register(screens, query, id -> { }, null);
            var raiz = montar(screens.show(DivisionesScreen.ID));
            for (var clase : List.of(".page-eyebrow", ".page-context")) {
                var l = (Label) raiz.lookup(".page-header " + clase);
                assertTrue(l.isVisible() && !l.getText().isBlank(), clase);
                entero(l);
            }
            assertTrue(((Label) raiz.lookup(".page-context")).getText().endsWith("2 inscritos"));
            return null;
        });
    }
}
