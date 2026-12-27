package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.elegir;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.SesionService.PeleaSesion;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.ModalTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-145: un solo diálogo de resultado de papel y destinos que sí admiten a alguien. Datos inventados. */
class DetallesTorneoTest {

    private static final String EVENTO = "ev-detalles";
    private static final String TITULO = "Femenil · Sub 15 · 54 kg";
    private static final String LARGO = "Valentina Inventada del Norte y Montes";

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private CombateService combates;
    private SesionService sesiones;
    private long division;
    private Stage ventana;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
        query = new TorneoQuery(db, () -> Optional.of(EVENTO));
        torneo = query.torneo();
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        combates = new CombateService(db, torneo, fights, new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        }));
        query.conCombates(combates);
        sesiones = new SesionService(db, torneo, combates);
        division = torneo.crearDivision(EVENTO, "Femenil", "SUB 15", "54");
        torneo.agregarInscrito(EVENTO, division, LARGO, "Club Ficticio 1");
        torneo.agregarInscrito(EVENTO, division, "Mariana Supuesta del Sur", "Club Ficticio 2");
        torneo.sortear(EVENTO, division);
        ventana = FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            var root = new StackPane();
            root.getStyleClass().add("app-root");
            var scene = new Scene(root, 1100, 700);
            Theme.apply(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            return stage;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            ventana.close();
            Theme.setReducedMotion(null);
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
        db.close();
    }

    private Node raiz() {
        var raiz = ventana.getScene().getRoot();
        raiz.applyCss();
        raiz.layout();
        return raiz;
    }

    private PeleaSesion pelea() {
        return sesiones.sesiones(EVENTO).get(0).peleas().get(0);
    }

    @SuppressWarnings("unchecked")
    private static ComboBox<Ganador> ganador(Node raiz) {
        return (ComboBox<Ganador>) all(raiz).stream()
                .filter(n -> n instanceof ComboBox<?> c && c.getItems().contains(Ganador.ROJA)).findFirst()
                .orElseThrow(() -> new AssertionError("el ganador se elige en una lista"));
    }

    private LlaveScreen llave() {
        var vista = query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division).findFirst().orElseThrow();
        return new LlaveScreen(query, db, vista, id -> { }, new DivisionesScreenTest.Dialogos(), d -> Optional.empty(),
                LlaveScreen.Acciones.de(combates));
    }

    @Test
    void elResultadoDePapelDiceQuePeleaEs() throws Exception {
        var pelea = pelea();
        ModalTest.abrirYActuar(() -> SesionesScreen.dialogoPapel(pelea),
                () -> assertTrue(textos(raiz()).contains("Pelea " + pelea.numero() + " · " + TITULO),
                        textos(raiz()).toString()));
        FxTest.onFx(() -> {
            ((StackPane) ventana.getScene().getRoot()).getChildren().setAll(llave().build());
            return null;
        });
        ModalTest.abrirYActuar(() -> {
            boton(raiz(), "Capturar resultado de papel").orElseThrow().fire();
            return null;
        }, () -> assertTrue(textos(raiz()).contains("Final · " + TITULO), textos(raiz()).toString()));
    }

    @Test
    void sesionesUsaElMismoDialogoConElNombreCompleto() throws Exception {
        var pelea = pelea();
        boolean largaEnRoja = pelea.roja().nombre().equalsIgnoreCase(LARGO);
        ModalTest.abrirYActuar(() -> SesionesScreen.dialogoPapel(pelea), () -> {
            var combo = ganador(raiz());
            combo.setValue(largaEnRoja ? Ganador.ROJA : Ganador.AZUL);
            raiz();
            var celda = combo.getButtonCell();
            assertEquals((largaEnRoja ? "Roja · " : "Azul · ") + TorneoQuery.bonito(LARGO), celda.getText());
            assertEquals(celda.getText(), ((Text) celda.lookup(".text")).getText(), "el nombre completo, sin «…»");
            assertTrue(boton(raiz(), "Guardar resultado").orElseThrow().isDisable(), "falta el método");
        });
    }

    @Test
    void unNocautEnUnRoundTardioSeCapturaDesdeSesiones() throws Exception {
        var pelea = pelea();
        ModalTest.abrirYActuar(() -> SesionesScreen.dialogoPapel(pelea), () -> {
            ganador(raiz()).setValue(Ganador.ROJA);
            elegirMetodo(Metodo.KO);
            var rounds = all(raiz()).stream().filter(n -> n instanceof ComboBox<?> c && c.getItems().contains(1))
                    .map(n -> (ComboBox<?>) n).findFirst().orElseThrow();
            assertEquals(12, rounds.getItems().size(), "un evento admite hasta 12 rounds");
            rounds.getSelectionModel().selectLast();
            assertTrue(!boton(raiz(), "Guardar resultado").orElseThrow().isDisable());
        });
    }

    @Test
    void sesionesGuardaLoQueSeCapturo() throws Exception {
        var pelea = pelea();
        var papel = SesionesScreen.papel(new ResultadoCombate(Ganador.AZUL, Metodo.WP, null,
                new ResultadoCombate.Votos(3, 2), ResultadoCombate.Origen.PAPEL));
        sesiones.capturarPapel(EVENTO, pelea.combateId(), papel.ganador(), papel.metodo(), papel.round(), papel.votos());
        var r = pelea().resultado();
        assertEquals(Ganador.AZUL, r.ganador());
        assertEquals(new ResultadoCombate.Votos(3, 2), r.votos());
        assertNull(r.round());
    }

    @Test
    void laListaDeGanadorNoTieneUnaOpcionVacia() throws Exception {
        FxTest.onFx(() -> {
            var contenido = new ResultadoPapelDialog("Ana Ficticia", "Bea Ficticia", 3).contenido();
            ((StackPane) ventana.getScene().getRoot()).getChildren().setAll(contenido);
            var combo = ganador(raiz());
            ListCell<Ganador> celda = combo.getCellFactory().call(new ListView<>());
            celda.updateIndex(-1);
            assertTrue(celda.getText() == null || celda.getText().isEmpty(), "una celda sin opción no dice nada: "
                    + celda.getText());
            assertEquals("Elige el ganador", combo.getButtonCell().getText());
            return null;
        });
    }

    @Test
    void editarNoOfreceUnaDivisionSinLugar() throws Exception {
        long llena = torneo.crearDivision(EVENTO, "Femenil", "SUB 17", "57");
        for (int i = 1; i <= 2; i++) {
            torneo.agregarInscrito(EVENTO, llena, "Otra Ficticia " + (char) ('A' + i - 1), "Club Ficticio " + i);
        }
        torneo.sortear(EVENTO, llena);
        var final17 = combates.llave(EVENTO, llena).combates().get(0);
        combates.capturarPapel(EVENTO, final17.id(), Ganador.ROJA, Metodo.WP, null, new ResultadoCombate.Votos(5, 0), null,
                null);
        long libre = torneo.crearDivision(EVENTO, "Femenil", "SUB 19", "60");
        var ofrecidas = new java.util.ArrayList<Long>();
        DivisionesScreen.Editor editor = (nombre, club, actual, otras, motivo) -> {
            otras.stream().map(Division::id).forEach(ofrecidas::add);
            return Optional.empty();
        };
        FxTest.onFx(() -> {
            var root = new VBox(new DivisionesScreen(query, id -> { }, new DivisionesScreenTest.Dialogos(),
                    Optional::empty, editor).build());
            new Scene(root, 1100, 700);
            elegir(menu(root, "Más acciones de la división " + TITULO), "Ver inscritos");
            elegir(menu(root, "Más acciones de " + TorneoQuery.bonito(LARGO)), "Editar");
            return null;
        });
        assertEquals(List.of(libre), ofrecidas, "la que ya no admite a nadie no se ofrece");
    }

    // ------------------------------------------------------------ capturas

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturas() throws Exception {
        var out = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        var pelea = pelea();
        for (var modo : Theme.Mode.values()) {
            var t = modo == Theme.Mode.LIGHT ? "-claro.png" : "-oscuro.png";
            FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                ((StackPane) ventana.getScene().getRoot()).getChildren().clear();
                return null;
            });
            ModalTest.abrirYActuar(() -> SesionesScreen.dialogoPapel(pelea), () -> foto(out.resolve("papel-sesiones" + t)));
            ModalTest.abrirYActuar(() -> SesionesScreen.dialogoPapel(pelea), () -> {
                ganador(raiz()).setValue(Ganador.ROJA);
                elegirMetodo(Metodo.WP);
                all(raiz()).stream().filter(n -> n instanceof TextField f && f.isVisible() && "Ej. 3:2".equals(f.getPromptText()))
                        .forEach(n -> ((TextField) n).setText("3:2"));
                foto(out.resolve("papel-sesiones-listo" + t));
            });
            FxTest.onFx(() -> {
                var pantalla = new VBox(llave().build());
                pantalla.getStyleClass().add("content");
                ((StackPane) ventana.getScene().getRoot()).getChildren().setAll(pantalla);
                return null;
            });
            ModalTest.abrirYActuar(() -> {
                boton(raiz(), "Capturar resultado de papel").orElseThrow().fire();
                return null;
            }, () -> foto(out.resolve("papel-llave" + t)));
        }
    }

    @SuppressWarnings("unchecked")
    private void elegirMetodo(Metodo m) {
        all(raiz()).stream().filter(n -> n instanceof ComboBox<?> c && c.getItems().contains(m))
                .forEach(n -> ((ComboBox<Metodo>) n).setValue(m));
    }

    private void foto(Path archivo) {
        raiz();
        ventana.getScene().snapshot(null);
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
