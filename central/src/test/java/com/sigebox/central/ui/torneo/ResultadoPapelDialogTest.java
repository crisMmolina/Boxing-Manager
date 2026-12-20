package com.sigebox.central.ui.torneo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** DSK-081: «Capturar resultado de papel» pide lo que el método exige y no deja guardar un resultado incompleto. */
class ResultadoPapelDialogTest {

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @Test
    void wpSinVotacionNoHabilitaGuardar() throws Exception {
        FxTest.onFx(() -> {
            var d = new ResultadoPapelDialog("Ana López", "Bea Ruiz", 3);
            d.ganador(Ganador.ROJA);
            d.metodo(Metodo.WP);
            var guardar = d.dialogo().getDialogPane().lookupButton(ResultadoPapelDialog.GUARDAR);
            assertTrue(guardar.isDisable(), "WP sin votación no debe habilitar «Guardar»");
            assertFalse(d.listo());
            assertTrue(d.falta().contains("votación"), d.falta());
            d.votos("3:2");
            assertTrue(d.listo());
            assertEquals(Optional.of(new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(3, 2),
                    Origen.PAPEL)), d.resultado());
            return null;
        });
    }

    @Test
    void votacionFueraDelReglamentoNoSeGuarda() throws Exception {
        FxTest.onFx(() -> {
            var d = new ResultadoPapelDialog("Ana López", "Bea Ruiz", 3);
            d.ganador(Ganador.AZUL);
            d.metodo(Metodo.WP);
            d.votos("2:2");
            assertFalse(d.listo());
            assertEquals(Optional.empty(), d.resultado());
            d.votos("5:0");
            assertTrue(d.listo());
            return null;
        });
    }

    @Test
    void rscExigeRoundYDwoExigeNinguno() throws Exception {
        FxTest.onFx(() -> {
            var d = new ResultadoPapelDialog("Ana López", "Bea Ruiz", 3);
            d.ganador(Ganador.ROJA);
            d.metodo(Metodo.RSC);
            assertFalse(d.listo(), "RSC sin round no se guarda");
            d.round(3);
            assertEquals(Optional.of(new ResultadoCombate(Ganador.ROJA, Metodo.RSC, 3, null, Origen.PAPEL)),
                    d.resultado());

            d.metodo(Metodo.DWO);
            assertFalse(d.listo(), "DWO con ganador no se guarda");
            d.ganador(Ganador.NINGUNO);
            assertEquals(Optional.of(new ResultadoCombate(Ganador.NINGUNO, Metodo.DWO, null, null, Origen.PAPEL)),
                    d.resultado());
            return null;
        });
    }

    @Test
    void elRoundNoPasaDelMaximoDelEvento() throws Exception {
        FxTest.onFx(() -> {
            var d = new ResultadoPapelDialog("Ana López", "Bea Ruiz", 3);
            d.ganador(Ganador.AZUL);
            d.metodo(Metodo.KO);
            d.round(4);
            assertFalse(d.listo(), "el round 4 no existe con 3 rounds");
            d.round(3);
            assertTrue(d.listo());
            return null;
        });
    }
}
