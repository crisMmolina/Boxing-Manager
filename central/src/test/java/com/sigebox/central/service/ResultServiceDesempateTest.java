package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DesempateRepository;
import com.sigebox.central.db.EventLog;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.core.model.EleccionDesempate;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-071: la central pide el desempate, guarda y captura elecciones, decide si quedan divididas. */
class ResultServiceDesempateTest {

    private static final String F = "f-empate";

    @TempDir
    Path dir;

    private Database db;
    private ResultService service;
    private DesempateRepository desempates;
    private final List<String> broadcasts = new ArrayList<>();

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        desempates = new DesempateRepository(db);
        service = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
                broadcasts.add("ended");
            }

            @Override
            public void fightClosed(String fightId) {
                broadcasts.add("closed");
            }

            @Override
            public void tiebreakRequested(String fightId) {
                broadcasts.add("tiebreak " + fightId);
            }
        });
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    /** Pelea de un round con las tarjetas dadas como {rojo, azul} por juez, en el estado dado. */
    private void pelea(EstadoPelea estado, int[]... tarjetas) {
        new PeleaRepository(db).save(new Pelea(F, "Rojo", "Azul", 1, tarjetas.length, estado, "2026-12-14"));
        new RoundRepository(db).save(new Round(F, 1, EstadoRound.CERRADO, 1L, 2L, false));
        var repo = new TarjetaRoundRepository(db);
        for (int j = 0; j < tarjetas.length; j++) {
            repo.save(new TarjetaRound(F, j + 1, 1, tarjetas[j][0], tarjetas[j][1], EstadoTarjeta.ENVIADA,
                    OrigenTarjeta.JUEZ, 1L));
        }
    }

    private void finales(int... seats) {
        for (int s : seats) {
            new TarjetaFinalRepository(db).save(new TarjetaFinal(F, s, "ab".repeat(32), 1L), "firma");
        }
    }

    private List<String> bitacora(String tipo) {
        return new EventLog(db).byPelea(F).stream().filter(e -> tipo.equals(e.tipo())).map(e -> e.detalle()).toList();
    }

    /** Tres jueces 10–9, 9–10 y 10–10: la suma empata 29–29 aunque cada juez dé otra cosa. */
    private void empateDeTres(EstadoPelea estado) {
        pelea(estado, new int[] {10, 9}, new int[] {9, 10}, new int[] {10, 10});
    }

    @Test
    void pedirDesempateSoloConLaPeleaTerminadaTodasLasFinalesYLaSumaEmpatada() {
        empateDeTres(EstadoPelea.EN_CURSO);
        finales(1, 2, 3);
        assertThrows(IllegalStateException.class, () -> service.pedirDesempate(F)); // en curso

        new PeleaRepository(db).updateEstado(F, EstadoPelea.TERMINADA);
        new TarjetaRoundRepository(db).save(new TarjetaRound(F, 3, 1, 10, 9, EstadoTarjeta.ENVIADA,
                OrigenTarjeta.JUEZ, 1L)); // 30–28: ya no empata
        assertThrows(IllegalStateException.class, () -> service.pedirDesempate(F));
        assertFalse(service.requiereDesempate(F));
        assertTrue(broadcasts.isEmpty());
        assertFalse(desempates.pedido(F));
    }

    @Test
    void pedirDesempateExigeTodasLasTarjetasFinales() {
        empateDeTres(EstadoPelea.TERMINADA);
        finales(1, 2);
        assertThrows(IllegalStateException.class, () -> service.pedirDesempate(F));
        assertFalse(desempates.pedido(F));
    }

    @Test
    void pedirDesempateAvisaALosJuecesYQuedaEnLaBitacora() {
        empateDeTres(EstadoPelea.TERMINADA);
        finales(1, 2, 3);
        assertTrue(service.requiereDesempate(F));

        service.pedirDesempate(F);

        assertEquals(List.of("tiebreak " + F), broadcasts);
        assertTrue(desempates.pedido(F));
        assertEquals(1, bitacora("TIEBREAK_REQUESTED").size());
    }

    @Test
    void canCloseEsFalsoMientrasFalteElGanadorYLasEleccionesVanACore() {
        empateDeTres(EstadoPelea.TERMINADA);
        finales(1, 2, 3);
        assertFalse(service.canClose(F));
        assertThrows(IllegalStateException.class, () -> service.close(F));

        service.pedirDesempate(F);
        desempates.guardar(F, 1, Esquina.AZUL, false, "firma", 1L);
        assertFalse(service.canClose(F));
        desempates.guardar(F, 3, Esquina.AZUL, false, "firma", 1L);

        var v = service.desempate(F);
        assertTrue(v.requerido());
        assertTrue(v.listo());
        assertEquals(Ganador.AZUL, v.ganador());
        assertEquals(2, v.votosAzul());
        assertTrue(service.canClose(F));
        service.close(F);
        assertTrue(bitacora("FIGHT_CLOSED").get(0).contains("desempate"), bitacora("FIGHT_CLOSED").toString());
    }

    @Test
    void sinEmpateNoHaceFaltaDesempateParaCerrar() {
        pelea(EstadoPelea.TERMINADA, new int[] {10, 9}, new int[] {10, 9});
        finales(1, 2);
        assertFalse(service.requiereDesempate(F));
        assertTrue(service.canClose(F));
    }

    @Test
    void capturarDesempateGuardaLaEleccionComoCapturadaConBitacora() {
        empateDeTres(EstadoPelea.TERMINADA);
        finales(1, 2, 3);
        assertThrows(IllegalStateException.class, () -> service.capturarDesempate(F, 2, Esquina.ROJA)); // sin pedir
        service.pedirDesempate(F);

        service.capturarDesempate(F, 2, Esquina.ROJA);

        assertEquals(new EleccionDesempate(2, Esquina.ROJA, true), desempates.find(F, 2).orElseThrow());
        assertEquals(1, service.desempate(F).capturadas());
        assertEquals(1, bitacora("TIEBREAK_CAPTURED").size());
        assertThrows(IllegalStateException.class, () -> service.capturarDesempate(F, 2, Esquina.AZUL)); // ya eligió
        assertThrows(IllegalArgumentException.class, () -> service.capturarDesempate(F, 4, Esquina.AZUL));
    }

    @Test
    void decidirDesempateSoloConEleccionesDivididasALaMitad() {
        pelea(EstadoPelea.TERMINADA, new int[] {10, 9}, new int[] {9, 10});
        finales(1, 2);
        service.pedirDesempate(F);
        desempates.guardar(F, 1, Esquina.ROJA, false, "firma", 1L);
        assertThrows(IllegalStateException.class, () -> service.decidirDesempate(F, Esquina.ROJA)); // falta uno
        desempates.guardar(F, 2, Esquina.AZUL, false, "firma", 1L);
        assertFalse(service.canClose(F));

        service.decidirDesempate(F, Esquina.AZUL);

        var v = service.desempate(F);
        assertTrue(v.porCentral());
        assertEquals(Ganador.AZUL, v.ganador());
        assertEquals(1, bitacora("TIEBREAK_DECIDED").size());
        assertTrue(service.canClose(F));
        assertThrows(IllegalStateException.class, () -> service.decidirDesempate(F, Esquina.ROJA)); // ya decidió
    }

    @Test
    void decidirDesempateNoSeAdmiteConMayoria() {
        empateDeTres(EstadoPelea.TERMINADA);
        finales(1, 2, 3);
        service.pedirDesempate(F);
        desempates.guardar(F, 1, Esquina.ROJA, false, "firma", 1L);
        desempates.guardar(F, 2, Esquina.ROJA, false, "firma", 1L);
        assertThrows(IllegalStateException.class, () -> service.decidirDesempate(F, Esquina.AZUL));
        assertEquals(Ganador.ROJA, service.desempate(F).ganador());
    }

    /** Lo que lee la pantalla Resultado: todas las finales y sin poder cerrar quiere decir que falta el desempate. */
    @Test
    void conTodasLasFinalesYSinPoderCerrarLoQueFaltaEsElDesempate() {
        empateDeTres(EstadoPelea.TERMINADA);
        finales(1, 2, 3);
        assertTrue(service.missingFinalCards(F).isEmpty());
        assertFalse(service.canClose(F));
        assertTrue(service.requiereDesempate(F));
        assertFalse(service.desempate(F).listo());
        assertTrue(service.scoreSheet(F).isPresent());
    }

    /** DSK-073: la hoja de la pelea trae el veredicto del desempate para el acta y el reporte. */
    @Test
    void laHojaTraeElVeredictoDelDesempate() {
        empateDeTres(EstadoPelea.TERMINADA);
        finales(1, 2, 3);
        assertFalse(service.sheet(F).porDesempate());
        service.pedirDesempate(F);
        service.capturarDesempate(F, 1, Esquina.ROJA);
        service.capturarDesempate(F, 2, Esquina.ROJA);
        service.capturarDesempate(F, 3, Esquina.AZUL);

        var hoja = service.sheet(F);

        assertTrue(hoja.porDesempate());
        assertEquals(Ganador.ROJA, hoja.desempate().ganador());
    }
}
