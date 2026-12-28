package com.sigebox.central.ui.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.Ganador;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaFinal;
import com.sigebox.core.model.TarjetaRound;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuItem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-072: Resultado avisa el empate, pide el desempate con un clic y deja capturar o decidir desde la central. */
class ResultadoDesempateTest {

    private static final String F = "PELEA1";

    @TempDir
    Path dir;

    private Database db;
    private ResultService service;
    private final List<String> avisos = new ArrayList<>();
    /** Lo que se le preguntó al operador: «hacer / quedarse». */
    private final List<String> preguntas = new ArrayList<>();
    private boolean acepta = true;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        service = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }

            @Override
            public void tiebreakRequested(String fightId) {
                avisos.add("desempate " + fightId);
            }
        });
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    /** Pelea terminada de un round con una tarjeta por juez y todas las tarjetas finales. */
    private void pelea(int[]... tarjetas) {
        new PeleaRepository(db).save(new Pelea(F, "Ana", "Bea", 1, tarjetas.length, EstadoPelea.TERMINADA,
                "2026-12-14"));
        new RoundRepository(db).save(new Round(F, 1, EstadoRound.CERRADO, 1L, 2L, false));
        for (int j = 0; j < tarjetas.length; j++) {
            new TarjetaRoundRepository(db).save(new TarjetaRound(F, j + 1, 1, tarjetas[j][0], tarjetas[j][1],
                    EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ, 1L));
            new TarjetaFinalRepository(db).save(new TarjetaFinal(F, j + 1, "ab".repeat(32), 1L), "firma");
        }
    }

    /** Tres jueces 10–9, 9–10 y 10–10: la suma empata 29–29. */
    private void empateDeTres() {
        pelea(new int[] {10, 9}, new int[] {9, 10}, new int[] {10, 10});
    }

    private Parent screen() {
        return (Parent) ResultStepScreen.build(service, () -> F, Optional::empty, () -> { }, (n, s) -> { },
                f -> null, (owner, sellado) -> true, null, (owner, texto, hacer, quedarse) -> {
                    preguntas.add(hacer + " / " + quedarse);
                    return acepta;
                });
    }

    private static List<String> textos(Node node) {
        var out = new ArrayList<String>();
        if (node instanceof Labeled l && l.getText() != null && !l.getText().isBlank()) {
            out.add(l.getText());
        }
        if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(textos(c)));
        }
        return out;
    }

    private static Button boton(Parent root, String id) {
        return (Button) root.lookup("#" + id);
    }

    @Test
    void conLaSumaEmpatadaResultadoAvisaElEmpateYPideElDesempateSinCerrarPelea() throws Exception {
        empateDeTres();
        var root = FxTest.onFx(this::screen);
        assertTrue(FxTest.onFx(() -> textos(root)).contains("Empate: los jueces deben elegir ganador"));
        var pedir = FxTest.onFx(() -> boton(root, "pedir-desempate"));
        assertNotNull(pedir, "el botón para pedir el desempate");
        assertEquals("Pedir desempate a los jueces", pedir.getText());
        assertNull(FxTest.onFx(() -> root.lookup("#cerrar-pelea")), "sin «Cerrar pelea» mientras falte el ganador");
    }

    @Test
    void elClicPideConfirmacionYLlamaAPedirDesempate() throws Exception {
        empateDeTres();
        acepta = false;
        var root = FxTest.onFx(this::screen);
        FxTest.onFx(() -> {
            boton(root, "pedir-desempate").fire();
            return null;
        });
        assertEquals(List.of("Pedir desempate / Volver"), preguntas);
        assertFalse(service.desempatePedido(F), "con «Volver» no se pide");

        acepta = true;
        FxTest.onFx(() -> {
            boton(root, "pedir-desempate").fire();
            return null;
        });
        assertTrue(service.desempatePedido(F));
        assertEquals(List.of("desempate " + F), avisos);
    }

    @Test
    void mientrasFaltanEleccionesDiceCuantosEligieronYNuncaQueEligioCadaUno() throws Exception {
        empateDeTres();
        service.pedirDesempate(F);
        service.capturarDesempate(F, 1, Esquina.ROJA);
        service.capturarDesempate(F, 2, Esquina.AZUL);
        var root = FxTest.onFx(this::screen);
        var panel = FxTest.onFx(() -> textos(root.lookup("#desempate")));
        assertEquals(List.of("DESEMPATE", "Empate: los jueces deben elegir ganador", "2 de 3 jueces eligieron", "Juez 3",
                "Capturar su elección"), panel);
        assertNull(FxTest.onFx(() -> root.lookup("#cerrar-pelea")));

        service.capturarDesempate(F, 3, Esquina.ROJA); // mayoría: 2 a 1
        var listo = FxTest.onFx(this::screen);
        assertNull(FxTest.onFx(() -> listo.lookup("#desempate")));
        assertFalse(FxTest.onFx(() -> boton(listo, "cerrar-pelea").isDisable()), "con mayoría aparece «Cerrar pelea»");
    }

    @Test
    void juntoACadaJuezQueNoHaElegidoSeCapturaSuEleccionConConfirmacion() throws Exception {
        empateDeTres();
        service.pedirDesempate(F);
        var root = FxTest.onFx(this::screen);
        var capturar = FxTest.onFx(() -> boton(root, "capturar-2"));
        assertEquals("Capturar su elección", capturar.getText());
        var opciones = capturar.getContextMenu().getItems();
        assertEquals(List.of("Roja", "Azul"), opciones.stream().map(MenuItem::getText).toList());

        acepta = false;
        FxTest.onFx(() -> {
            opciones.get(1).fire();
            return null;
        });
        assertEquals(List.of("Capturar / Volver"), preguntas);
        assertTrue(service.desempate(F).elecciones().isEmpty(), "con «Volver» no se guarda");

        acepta = true;
        FxTest.onFx(() -> {
            opciones.get(1).fire();
            return null;
        });
        var eleccion = service.desempate(F).elecciones().get(0);
        assertEquals(2, eleccion.juez());
        assertEquals(Esquina.AZUL, eleccion.esquina());
        assertTrue(eleccion.capturada());
        assertNull(FxTest.onFx(() -> root.lookup("#capturar-2")), "ya eligió: no se vuelve a ofrecer");
    }

    @Test
    void conEleccionesDivididasALaMitadLaCentralDecideConConfirmacion() throws Exception {
        pelea(new int[] {10, 9}, new int[] {9, 10});
        service.pedirDesempate(F);
        service.capturarDesempate(F, 1, Esquina.ROJA);
        service.capturarDesempate(F, 2, Esquina.AZUL);
        var root = FxTest.onFx(this::screen);
        assertTrue(FxTest.onFx(() -> textos(root)).contains("La central decide"));
        assertNull(FxTest.onFx(() -> root.lookup("#cerrar-pelea")));

        FxTest.onFx(() -> {
            boton(root, "decide-azul").fire();
            return null;
        });
        assertEquals(List.of("La central decide / Volver"), preguntas);
        var veredicto = service.desempate(F);
        assertTrue(veredicto.listo() && veredicto.porCentral());
        assertEquals(Ganador.AZUL, veredicto.ganador());
        assertFalse(FxTest.onFx(() -> boton(root, "cerrar-pelea").isDisable()), "ya con ganador se puede cerrar");
    }
}
