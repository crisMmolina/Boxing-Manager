package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.elegir;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.service.TorneoService.Inscrito;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-144: «Editar inscrito» dice que no guardó nada y no ofrece un cambio de división que fallará. Datos inventados. */
class EditarInscritoAvisoTest {

    private static final String EVENTO = "ev-editar-aviso";
    private static final String TITULO = "Varonil · Sub 15 · 54 kg";

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;
    private CombateService combates;
    private long division;
    private long otra;
    /** Lo que recibió el diálogo la última vez y lo que responde la mesa. */
    private List<Division> ofrecidas;
    private String porQue;
    private DivisionesScreen.Edicion respuesta;
    private final DivisionesScreenTest.Dialogos dialogos = new DivisionesScreenTest.Dialogos();

    private final DivisionesScreen.Editor editor = (nombre, club, actual, otras, motivo) -> {
        ofrecidas = otras;
        porQue = motivo;
        return Optional.ofNullable(respuesta);
    };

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
        division = torneo.crearDivision(EVENTO, "Varonil", "SUB 15", "54");
        for (int i = 1; i <= 4; i++) {
            torneo.agregarInscrito(EVENTO, division, "Inscrito Ficticio " + (char) ('A' + i - 1), "Club Ficticio " + i);
        }
        otra = torneo.crearDivision(EVENTO, "Varonil", "SUB 17", "60");
        torneo.sortear(EVENTO, division);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTest.onFx(() -> {
            Theme.setReducedMotion(null);
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
        db.close();
    }

    private Scene divisiones() throws Exception {
        return FxTest.onFx(() -> {
            var root = new VBox(new DivisionesScreen(query, id -> { }, dialogos, Optional::empty, editor).build());
            root.getStyleClass().addAll("app-root", "content");
            var scene = new Scene(root, 1040, 800);
            Theme.apply(scene);
            root.applyCss();
            root.layout();
            elegir(menu(root, "Más acciones de la división " + TITULO), "Ver inscritos");
            return scene;
        });
    }

    private static void editar(Node root, Inscrito quien) throws Exception {
        FxTest.onFx(() -> {
            elegir(menu(root, "Más acciones de " + TorneoQuery.bonito(quien.nombre())), "Editar");
            return null;
        });
    }

    private Inscrito inscrito(long id) {
        return torneo.inscritos(EVENTO).stream().filter(i -> i.id() == id).findFirst().orElseThrow();
    }

    private CombateService.Vista primerCruce() {
        return combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().id().equals(new IdCombate(1, 1))).findFirst().orElseThrow();
    }

    private Inscrito conResultado() {
        var cruce = primerCruce();
        combates.capturarPapel(EVENTO, cruce.id(), ResultadoCombate.Ganador.ROJA, Metodo.WP, null,
                new ResultadoCombate.Votos(5, 0), null, null);
        return inscrito(cruce.combate().roja());
    }

    @Test
    void cancelarElAvisoDiceQueNoSeGuardo() throws Exception {
        var quien = inscrito(primerCruce().combate().roja());
        respuesta = new DivisionesScreen.Edicion("Nombre Corregido", quien.club(), otra);
        dialogos.confirma = false;
        var root = divisiones().getRoot();
        editar(root, quien);
        assertEquals(quien, inscrito(quien.id()), "cancelar no cambia nada");
        var aviso = "No se guardó nada: " + TorneoQuery.bonito(quien.nombre()) + " sigue en " + TITULO + ", sin cambios.";
        var y = FxTest.onFx(() -> {
            root.applyCss();
            ((javafx.scene.Parent) root).layout();
            return all(root).stream().filter(n -> n instanceof Label l && aviso.equals(l.getText()) && l.isVisible())
                    .map(n -> n.localToScene(0, 0).getY()).findFirst().orElse(-1.0);
        });
        assertTrue(y >= 0 && y < 300, "se lee arriba, sin bajar al final de la tabla: " + y);

        dialogos.confirma = true;
        editar(root, quien);
        assertTrue(FxTest.onFx(() -> textos(root)).stream().noneMatch(t -> t.startsWith("No se guardó nada")),
                "al guardar, el aviso se va");
    }

    @Test
    void conResultadoEditarNoOfreceOtraDivision() throws Exception {
        var quien = conResultado();
        respuesta = new DivisionesScreen.Edicion("Nombre Corregido", quien.club(), division);
        editar(divisiones().getRoot(), quien);
        assertEquals(List.of(), ofrecidas);
        assertEquals("No cambia de división: ya tiene un combate con resultado. Aquí se corrigen el nombre y el club.",
                porQue);
        assertEquals("Nombre Corregido", TorneoQuery.bonito(inscrito(quien.id()).nombre()));
        assertEquals(division, inscrito(quien.id()).divisionId());
    }

    @Test
    void sinResultadoSigueOfreciendoLasOtrasOElMenu() throws Exception {
        var quien = inscrito(primerCruce().combate().roja());
        editar(divisiones().getRoot(), quien);
        assertEquals(List.of(otra), ofrecidas.stream().map(Division::id).toList());
        assertNull(porQue);
        torneo.bloquear(EVENTO, division);
        editar(divisiones().getRoot(), quien);
        assertFalse(porQue.isEmpty());
        assertEquals(DivisionesScreen.SIN_CAMBIO_DE_DIVISION, porQue, "con motivo sí se mueve, desde ⋯");
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturas() throws Exception {
        var out = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        var quien = inscrito(primerCruce().combate().roja());
        respuesta = new DivisionesScreen.Edicion("Nombre Corregido", quien.club(), otra);
        dialogos.confirma = false;
        var pantalla = divisiones();
        editar(pantalla.getRoot(), quien);
        var fijo = conResultado();
        respuesta = null;
        editar(divisiones().getRoot(), fijo);
        for (var modo : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                var t = modo == Theme.Mode.LIGHT ? "claro.png" : "oscuro.png";
                Theme.apply(pantalla);
                foto(out.resolve("no-se-guardo-" + t), pantalla);
                var formulario = new DivisionesScreen.Formulario(TorneoQuery.bonito(fijo.nombre()),
                        TorneoQuery.bonito(fijo.club()), torneo.divisiones(EVENTO).get(0), ofrecidas, porQue);
                var modal = new StackPane(formulario.nodo());
                modal.getStyleClass().addAll("app-root", "modal");
                modal.setStyle("-fx-padding: 24px;");
                var scene = new Scene(modal, 560, 360);
                Theme.apply(scene);
                foto(out.resolve("editar-con-resultado-" + t), scene);
                return null;
            });
        }
    }

    private static void foto(Path archivo, Scene scene) throws Exception {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        scene.snapshot(null);
        var img = scene.snapshot(null);
        var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < buf.getHeight(); y++) {
            for (int x = 0; x < buf.getWidth(); x++) {
                buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", archivo.toFile());
    }
}
