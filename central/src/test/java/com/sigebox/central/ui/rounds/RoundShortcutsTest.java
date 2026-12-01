package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.TarjetaRound;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-056: Ctrl+Enter solo abre el round; cerrarlo pide otro gesto y el atajo repetido se ignora ~1 s. */
class RoundShortcutsTest {

    private static final String F = "pelea-1";

    @TempDir
    Path dir;

    private Database db;
    private RoundService service;
    /** Reloj falso de los atajos, en milisegundos. */
    private final AtomicLong now = new AtomicLong(10_000);
    private final AtomicInteger alTablero = new AtomicInteger();
    /** El tablero si es la pantalla actual; null si la central está en otra. */
    private Node tablero;
    private Scene scene;

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        new PeleaRepository(db).save(new Pelea(F, "Rojo", "Azul", 3, 2, EstadoPelea.EN_CURSO, "2026-11-04"));
        var seats = new LugarJuezRepository(db);
        seats.save(new LugarJuez(F, 1, "Ana", "A", "fp", EstadoConexion.CONECTADO, "central", 1L));
        seats.save(new LugarJuez(F, 2, "María López", "B", "fp", EstadoConexion.CONECTADO, "central", 1L));
        service = new RoundService(db, new RoundService.Broadcaster() {
            @Override
            public void roundOpened(String fightId, int round) {
            }

            @Override
            public void roundClosed(String fightId, int round, boolean forced) {
            }
        }, () -> 5_000L);
        // Round 1 cerrado y round 2 abierto con todas las tarjetas.
        service.openRound(F, 1);
        card(1, 1, 10, 9);
        card(2, 1, 9, 10);
        service.closeRound(F, 1, null);
        service.openRound(F, 2);
        card(1, 2, 10, 8);
        card(2, 2, 10, 9);
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    private void card(int seat, int round, int red, int blue) {
        new TarjetaRoundRepository(db).save(new TarjetaRound(F, seat, round, red, blue, EstadoTarjeta.ENVIADA,
                OrigenTarjeta.JUEZ, 1L));
    }

    /** Arma la escena con los atajos; {@code enTablero} dice si el tablero es la pantalla actual. */
    private void escena(boolean enTablero) throws Exception {
        FxTest.onFx(() -> {
            var content = new StackPane(RoundsScreen.build(service, () -> F));
            scene = new Scene(content);
            tablero = enTablero ? content : null;
            RoundShortcuts.install(scene, () -> tablero, () -> {
                alTablero.incrementAndGet();
                tablero = content;
            }, now::get);
            return null;
        });
    }

    /** Pulsa el atajo {@code ms} milisegundos después de la pulsación anterior. */
    private void pulsa(KeyCombination atajo, long ms) throws Exception {
        now.addAndGet(ms);
        FxTest.onFx(() -> {
            var accion = scene.getAccelerators().get(atajo);
            assertNotNull(accion, "no hay atajo " + atajo.getName());
            accion.run();
            return null;
        });
    }

    private EstadoRound estado(int round) {
        return service.board(F, round).estado();
    }

    private String tooltip() throws Exception {
        return FxTest.onFx(() -> {
            var tip = ((Button) scene.lookup("#" + RoundsScreen.PRIMARY_ID)).getTooltip();
            return tip == null ? null : tip.getText();
        });
    }

    @Test
    void ctrlEnterDosVecesConElRoundAbiertoYTodasLasTarjetasNoLoCierra() throws Exception {
        escena(true);

        pulsa(RoundShortcuts.OPEN, 0);
        pulsa(RoundShortcuts.OPEN, 5_000);

        assertEquals(EstadoRound.ABIERTO, estado(2));
        assertEquals(EstadoRound.PENDIENTE, estado(3));
    }

    @Test
    void ctrlEnterAbreElRoundSiguiente() throws Exception {
        service.closeRound(F, 2, null);
        escena(true);

        pulsa(RoundShortcuts.OPEN, 0);

        assertEquals(EstadoRound.ABIERTO, estado(3));
        assertEquals(0, alTablero.get());
    }

    @Test
    void ctrlEnterEnOtraPantallaLlevaAlTablero() throws Exception {
        escena(false);

        pulsa(RoundShortcuts.OPEN, 0);

        assertEquals(1, alTablero.get());
        assertEquals(EstadoRound.ABIERTO, estado(2));
    }

    @Test
    void ctrlMayusEnterCierraElRoundConTodasLasTarjetasSinDialogo() throws Exception {
        escena(true);

        pulsa(RoundShortcuts.CLOSE, 0);

        assertEquals(EstadoRound.CERRADO, estado(2));
        assertEquals(EstadoRound.PENDIENTE, estado(3));
    }

    @Test
    void ctrlMayusEnterNoAbreUnRound() throws Exception {
        service.closeRound(F, 2, null);
        escena(true);

        pulsa(RoundShortcuts.CLOSE, 0);

        assertEquals(EstadoRound.PENDIENTE, estado(3));
    }

    @Test
    void dosCtrlEnterSeguidosNoEncadenanIrAlTableroYAbrirElRound() throws Exception {
        service.closeRound(F, 2, null);
        escena(false);

        pulsa(RoundShortcuts.OPEN, 0);
        pulsa(RoundShortcuts.OPEN, 200);

        assertEquals(1, alTablero.get());
        assertEquals(EstadoRound.PENDIENTE, estado(3));

        pulsa(RoundShortcuts.OPEN, 1_000);

        assertEquals(EstadoRound.ABIERTO, estado(3));
    }

    @Test
    void laTeclaMantenidaNoRepiteLaAccion() throws Exception {
        service.closeRound(F, 2, null);
        escena(false);

        // Repetición del sistema: una pulsación cada 100 ms durante 3 s.
        for (int i = 0; i <= 30; i++) {
            pulsa(RoundShortcuts.OPEN, i == 0 ? 0 : 100);
        }

        assertEquals(1, alTablero.get());
        assertEquals(EstadoRound.PENDIENTE, estado(3));
    }

    @Test
    void dosCierresSeguidosNoEncadenanDosAcciones() throws Exception {
        escena(true);

        pulsa(RoundShortcuts.CLOSE, 0);
        service.openRound(F, 3);
        card(1, 3, 10, 9);
        card(2, 3, 9, 10);
        pulsa(RoundShortcuts.CLOSE, 300);

        assertEquals(EstadoRound.CERRADO, estado(2));
        assertEquals(EstadoRound.ABIERTO, estado(3));
    }

    @Test
    void elTooltipDelBotonMuestraElAtajoDeAbrir() throws Exception {
        service.closeRound(F, 2, null);
        escena(true);

        assertEquals("Abrir round 3 · Ctrl+Enter", tooltip());
    }

    @Test
    void elTooltipDelBotonMuestraElAtajoDeCerrar() throws Exception {
        escena(true);

        assertEquals("Cerrar round 2 · Ctrl+Mayús+Enter", tooltip());
    }

    private Tooltip tip() throws Exception {
        return FxTest.onFx(() -> ((Button) scene.lookup("#" + RoundsScreen.PRIMARY_ID)).getTooltip());
    }

    /**
     * DSK-061: el tablero se vuelve a dibujar (aquí, un juez se desconecta) y el botón dice lo mismo: el tooltip es
     * la misma instancia, así no parpadea bajo el cursor.
     */
    @Test
    void elTooltipEsElMismoEntreRefrescosSiElBotonNoCambia() throws Exception {
        escena(true);
        var antes = tip();

        new LugarJuezRepository(db).save(new LugarJuez(F, 2, "María López", "B", "fp", EstadoConexion.DESCONECTADO,
                "central", 1L));
        Thread.sleep(1_300); // al menos dos refrescos del tablero

        assertSame(antes, tip());
        assertEquals("Cerrar round 2 · Ctrl+Mayús+Enter", tooltip());
    }

    /** DSK-061: cuando el botón pasa de cerrar a abrir, el tooltip dice el atajo nuevo. */
    @Test
    void elTooltipCambiaCuandoElBotonCambiaDeCerrarAAbrir() throws Exception {
        escena(true);
        assertEquals("Cerrar round 2 · Ctrl+Mayús+Enter", tooltip());

        pulsa(RoundShortcuts.CLOSE, 5_000);

        assertEquals("Abrir round 3 · Ctrl+Enter", tooltip());
    }
}
