package com.sigebox.central.ui.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DescuentoRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.export.ResultSheet;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Fila;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.ResultServiceTest;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.TarjetaFinal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** El paso Resultado: puntos y descuentos sin ganador, se actualiza solo y cierra con las tarjetas finales. */
class ResultStepScreenTest {

    private static final Pattern WINNER = Pattern.compile("(?i)\\bgana|unánime|dividida|mayoría|\\bsin decisión");

    @TempDir
    Path dir;

    private Database db;
    private ResultServiceTest.Reference ref;
    private String fight;
    private ResultService service;
    private final List<ResultSheet> shown = new ArrayList<>();
    private final List<ResultStepScreen.Sellado> pedidos = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        ref = ResultServiceTest.Reference.load();
        fight = ref.pelea().id();
        service = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    private Node screen() {
        return ResultStepScreen.build(service, () -> fight, Optional::empty, () -> { },
                (node, sheet) -> shown.add(sheet));
    }

    private Node screen(ResultStepScreen.Ask ask) {
        return ResultStepScreen.build(service, () -> fight, Optional::empty, () -> { },
                (node, sheet) -> shown.add(sheet), f -> 3, ask);
    }

    /** Responde a la confirmación pulsando el botón {@code texto} del diálogo; anota lo que se pidió sellar. */
    private ResultStepScreen.Ask pulsa(String texto) {
        return (owner, sellado) -> {
            pedidos.add(sellado);
            boolean[] cerrar = new boolean[1];
            boton(ResultStepScreen.confirmacion(sellado, () -> cerrar[0] = true, () -> { }), texto).fire();
            return cerrar[0];
        };
    }

    private static Button boton(Node root, String texto) {
        var nodes = new ArrayList<Node>();
        walk(root, nodes);
        return nodes.stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> texto.equals(b.getText())).findFirst().orElseThrow();
    }

    private void finalCards() {
        for (int seat = 1; seat <= ref.pelea().jueces(); seat++) {
            new TarjetaFinalRepository(db).save(new TarjetaFinal(fight, seat, "ab".repeat(32), 1L), "firma");
        }
    }

    private static void walk(Node node, List<Node> out) {
        out.add(node);
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> walk(child, out));
        }
    }

    private static List<String> texts(Node root) {
        var nodes = new ArrayList<Node>();
        walk(root, nodes);
        return nodes.stream().filter(Labeled.class::isInstance).map(n -> ((Labeled) n).getText()).toList();
    }

    private static Optional<Button> closeButton(Node root) {
        return Optional.ofNullable((Button) root.lookup("#cerrar-pelea"));
    }

    private static void assertNoWinner(List<String> texts) {
        texts.forEach(t -> assertFalse(WINNER.matcher(t).find(), t));
    }

    @Test
    void liveFightShowsNoPoints() throws Exception {
        ref.into(db, EstadoPelea.EN_CURSO);
        var texts = FxTest.onFx(() -> texts(screen()));

        assertTrue(texts.contains("Pelea en curso"), texts.toString());
        assertFalse(texts.contains("Suma"), texts.toString());
        assertFalse(texts.contains("39"), texts.toString());
        assertFalse(texts.contains("Cerrar pelea"), texts.toString());
    }

    @Test
    void showsRoundsDiscountsAndSumsPerJudgeWithoutWinner() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        new DescuentoRepository(db).save(fight, 2, Esquina.ROJA, 1L);

        var texts = FxTest.onFx(() -> texts(screen()));

        assertTrue(texts.containsAll(List.of("ROUND 1", "ROUND 4", "DESC.", "TOTAL", "−1", "38", "36")),
                texts.toString());
        assertFalse(texts.contains("Terminar pelea"), texts.toString());
        assertFalse(texts.contains("Actualizar"), texts.toString());
        // «GANADOR» es la cabecera de la columna, no un ganador: se quita antes de buscar uno.
        assertNoWinner(texts.stream().filter(t -> !"GANADOR".equals(t)).toList());
    }

    @Test
    void closeOpensWithTheFinalCardsAndStoresTheResult() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        var root = FxTest.onFx(this::screen);
        assertTrue(FxTest.onFx(() -> closeButton(root).orElseThrow().isDisable()));

        finalCards();
        var ready = FxTest.onFx(() -> screen(pulsa("Cerrar pelea 3")));
        assertFalse(FxTest.onFx(() -> closeButton(ready).orElseThrow().isDisable()));
        FxTest.onFx(() -> {
            closeButton(ready).orElseThrow().fire();
            return null;
        });

        assertEquals(1, pedidos.size());
        assertTrue(service.stored(fight).isPresent());
        assertEquals(1, shown.size());
        var texts = FxTest.onFx(() -> texts(ready));
        assertTrue(texts.contains("Pelea cerrada"), texts.toString());
        assertTrue(FxTest.onFx(() -> closeButton(ready).isEmpty()));
        assertTrue(texts.contains("GANA ROJA"), "el ganador va en el banner al cerrar: " + texts);
    }

    @Test
    void updatesByItselfWithinASecond() throws Exception {
        ref.into(db, EstadoPelea.EN_CURSO);
        var root = FxTest.onFx(this::screen);
        var scene = FxTest.onFx(() -> new Scene(new Group((Parent) root)));

        new PeleaRepository(db).updateEstado(fight, EstadoPelea.TERMINADA);
        assertTrue(appears(root, "TOTAL"));

        new DescuentoRepository(db).save(fight, 2, Esquina.ROJA, 1L);
        assertTrue(appears(root, "−1"));

        finalCards();
        assertTrue(appears(root, "Listo para cerrar"));

        FxTest.onFx(() -> {
            scene.setRoot(new Group());
            ((Group) root.getParent()).getChildren().clear();
            return null;
        });
    }

    private static boolean appears(Node root, String text) throws Exception {
        long deadline = System.nanoTime() + 1_000_000_000L;
        while (System.nanoTime() < deadline) {
            if (FxTest.onFx(() -> texts(root)).contains(text)) {
                return true;
            }
            java.util.concurrent.locks.LockSupport.parkNanos(20_000_000L);
        }
        return false;
    }

    @Test
    void finalScreenHasDiscountedPointsAndNoWinner() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        new DescuentoRepository(db).save(fight, 2, Esquina.ROJA, 1L);
        finalCards();
        service.close(fight);

        var texts = FxTest.onFx(() -> texts(ResultScreen.body(service.sheet(fight))));

        assertTrue(texts.contains("R2 Roja −1"), texts.toString());
        assertTrue(texts.contains("38"), texts.toString());
        assertNoWinner(texts);
    }

    /** DSK-053: una pelea cerrada vuelve a abrir su resultado (Exportar PDF, CSV y Excel). */
    @Test
    void peleaCerradaMuestraVerResultadoQueAbreLaVentana() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        finalCards();
        service.close(fight);

        var root = FxTest.onFx(this::screen);
        var texts = FxTest.onFx(() -> texts(root));
        assertTrue(texts.contains("Ver resultado"), texts.toString());
        FxTest.onFx(() -> {
            ((Button) root.lookup("#ver-resultado")).fire();
            return null;
        });

        assertEquals(1, shown.size());
        assertEquals(fight, shown.get(0).pelea().id());
        assertTrue(texts.contains("GANA ROJA"), "el ganador va en el banner al cerrar: " + texts);
    }

    /** DSK-057: "Cerrar pelea" pide confirmación; mientras no se confirme, la pelea sigue sin cerrar. */
    @Test
    void cerrarPeleaAbreLaConfirmacionYSeguirRevisandoNoCierraNada() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        finalCards();
        var root = FxTest.onFx(() -> screen(pulsa("Seguir revisando")));

        FxTest.onFx(() -> {
            closeButton(root).orElseThrow().fire();
            return null;
        });

        assertEquals(1, pedidos.size());
        assertTrue(service.stored(fight).isEmpty());
        assertTrue(shown.isEmpty());
        var texts = FxTest.onFx(() -> texts(root));
        assertTrue(texts.contains("Listo para cerrar"), texts.toString());
        assertFalse(FxTest.onFx(() -> closeButton(root).orElseThrow().isDisable()));
    }

    /** DSK-057: la confirmación dice qué se sella y nunca el ganador, la decisión ni los totales. */
    @Test
    void laConfirmacionMuestraLoQueSeSellaSinGanadorNiTotales() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        new DescuentoRepository(db).save(fight, 2, Esquina.ROJA, 1L);
        finalCards();
        var root = FxTest.onFx(() -> screen(pulsa("Seguir revisando")));
        FxTest.onFx(() -> {
            closeButton(root).orElseThrow().fire();
            return null;
        });

        var texts = FxTest.onFx(() -> texts(ResultStepScreen.confirmacion(pedidos.get(0), () -> { }, () -> { })));

        var todas = new ArrayList<Integer>();
        for (int seat = 1; seat <= ref.pelea().jueces(); seat++) {
            todas.add(seat);
        }
        assertTrue(texts.containsAll(List.of("Cerrar pelea 3", ref.pelea().esquinaRoja(), ref.pelea().esquinaAzul(),
                "Tarjetas finales firmadas: " + ResultStepScreen.seats(todas) + ".",
                "Descuentos vigentes: R2 Roja −1.")), texts.toString());
        assertTrue(texts.stream().anyMatch(t -> t.contains("Después no se puede cambiar")), texts.toString());
        assertFalse(texts.contains("Suma"), texts.toString());
        assertFalse(texts.contains("38"), texts.toString());
        assertFalse(texts.contains("36"), texts.toString());
        assertNoWinner(texts);
    }

    /** DSK-057: el N de «Cerrar pelea N» es el orden de la pelea en la cartelera del evento. */
    @Test
    void elNumeroDeLaPeleaEsSuOrdenEnLaCartelera() {
        var cartelera = List.of(
                new Fila(1, "A", "B", 4, 3, false, FuncionService.Estado.CERRADA, "otra"),
                new Fila(2, "C", "D", 4, 3, false, FuncionService.Estado.EN_CURSO, fight));
        var numero = ResultStepScreen.numero(() -> cartelera);

        assertEquals(2, numero.apply(fight));
        assertEquals(null, numero.apply("sin-evento"));
        assertEquals(null, ResultStepScreen.numero(List::of).apply(fight));
    }

    /** DSK-057: sin descuentos y sin número de pelea, lo dice sin inventar nada. */
    @Test
    void laConfirmacionSinDescuentosNiNumeroLoDice() throws Exception {
        ref.into(db, EstadoPelea.TERMINADA);
        finalCards();
        var sellado = new ResultStepScreen.Sellado(null, ref.pelea(), List.of(), List.of());

        var texts = FxTest.onFx(() -> texts(ResultStepScreen.confirmacion(sellado, () -> { }, () -> { })));

        assertTrue(texts.containsAll(List.of("Cerrar pelea", "Tarjetas finales firmadas: ninguna.",
                "Descuentos vigentes: ninguno.")), texts.toString());
    }

    /** DSK-057: ningún botón es el predeterminado y el foco empieza en "Seguir revisando". */
    @Test
    void laConfirmacionNoTieneBotonPredeterminadoYEnfocaSeguirRevisando() throws Exception {
        var sellado = new ResultStepScreen.Sellado(3, ref.pelea(), List.of(1, 2, 3), List.of());
        var content = FxTest.onFx(() -> ResultStepScreen.confirmacion(sellado, () -> { }, () -> { }));
        var cerrar = boton(content, "Cerrar pelea 3");
        var seguir = boton(content, "Seguir revisando");

        assertFalse(cerrar.isDefaultButton());
        assertFalse(seguir.isDefaultButton());
        assertEquals(seguir, FxTest.onFx(() -> new Scene(content).getFocusOwner()));
    }

    /** DSK-057: cada botón de la confirmación hace solo lo suyo. */
    @Test
    void losBotonesDeLaConfirmacionAvisanCerrarOSeguir() throws Exception {
        var sellado = new ResultStepScreen.Sellado(3, ref.pelea(), List.of(1, 2, 3), List.of());
        var avisos = new ArrayList<String>();
        var content = FxTest.onFx(() -> ResultStepScreen.confirmacion(sellado, () -> avisos.add("cerrar"),
                () -> avisos.add("seguir")));

        FxTest.onFx(() -> {
            boton(content, "Seguir revisando").fire();
            return null;
        });
        assertEquals(List.of("seguir"), avisos);
        FxTest.onFx(() -> {
            boton(content, "Cerrar pelea 3").fire();
            return null;
        });
        assertEquals(List.of("seguir", "cerrar"), avisos);
    }

    /** DSK-062: la confirmación va sobre surface_2, con aire sobre los botones y una sola frase de cuerpo (§5.10). */
    @Test
    void laConfirmacionUsaSurface2AireSobreLosBotonesYDestacaLaFraseIrreversible() throws Exception {
        var sellado = new ResultStepScreen.Sellado(3, ref.pelea(), List.of(1, 2, 3), List.of());
        var content = FxTest.onFx(() -> ResultStepScreen.confirmacion(sellado, () -> { }, () -> { }));

        assertTrue(content.getStyle().contains("-fx-background-color: -sg-surface-2"), content.getStyle());
        var actions = boton(content, "Seguir revisando").getParent();
        var margin = VBox.getMargin(actions);
        assertEquals(24.0, content.getSpacing() + (margin == null ? 0 : margin.getTop()));
        var nodes = new ArrayList<Node>();
        walk(content, nodes);
        var cuerpo = nodes.stream().filter(Label.class::isInstance).map(Label.class::cast)
                .filter(l -> l.getStyleClass().contains("body")).map(Label::getText).toList();
        assertEquals(List.of(ref.pelea().esquinaRoja(), ref.pelea().esquinaAzul(),
                "Se sella tal como está. Después no se puede cambiar."), cuerpo);
        var apoyo = nodes.stream().filter(Label.class::isInstance).map(Label.class::cast)
                .filter(l -> l.getStyleClass().contains("support")).map(Label::getText).toList();
        assertEquals(List.of("Tarjetas finales firmadas: jueces 1, 2 y 3.", "Descuentos vigentes: ninguno."), apoyo);
    }
}
