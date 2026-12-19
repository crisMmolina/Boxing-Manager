package com.sigebox.core.torneo;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sigebox.core.model.EleccionDesempate;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Resultado;
import com.sigebox.core.model.Terminacion;
import com.sigebox.core.model.TipoDecision;
import com.sigebox.core.scoring.Desempate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Resultado de un combate de la llave (spec 011 §D, ADR 0007). */
class ResultadoCombateTest {

    private static final Resultado.Conteo CONTEO = new Resultado.Conteo(9, 0, 0, 0);

    private static Resultado.TotalJuez total(int juez, int rojo, int azul) {
        com.sigebox.core.model.Ganador g = rojo > azul ? com.sigebox.core.model.Ganador.ROJA
                : azul > rojo ? com.sigebox.core.model.Ganador.AZUL : com.sigebox.core.model.Ganador.EMPATE;
        return new Resultado.TotalJuez(juez, "J" + juez, rojo, azul, g);
    }

    private static Terminacion terminacion(MotivoTerminacion motivo, Esquina ganadora, int round) {
        return new Terminacion("p1", motivo, null, ganadora, round, "1:30", null);
    }

    // --- criterio 1: validación ---

    @ParameterizedTest
    @ValueSource(strings = {"5:0", "4:1", "3:2", "3:0", "2:1", "1:0"})
    void wpDePapelAceptaLasVotacionesDelReglamento(String votos) {
        ResultadoCombate r = new ResultadoCombate(Ganador.AZUL, Metodo.WP, null, Votos.de(votos), Origen.PAPEL);
        assertEquals(votos, r.votos().texto());
    }

    @ParameterizedTest
    @ValueSource(strings = {"2:2", "2:3", "4:0", "3:1", "6:0", "0:0", "2:0"})
    void wpDePapelRechazaOtraVotacion(String votos) {
        Votos v = Votos.de(votos);
        assertThrows(IllegalArgumentException.class,
                () -> new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, v, Origen.PAPEL));
    }

    @Test
    void wpExigeVotacionYGanador() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, null, Origen.PAPEL));
        assertThrows(IllegalArgumentException.class,
                () -> new ResultadoCombate(Ganador.NINGUNO, Metodo.WP, null, new Votos(3, 2), Origen.PAPEL));
    }

    @Test
    void wpDelSistemaAceptaLaVotacionDeCoreConEmpatesOConDesempate() {
        assertDoesNotThrow(() -> new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(3, 1), Origen.SISTEMA));
        assertDoesNotThrow(() -> new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(1, 1), Origen.SISTEMA));
        assertThrows(IllegalArgumentException.class,
                () -> new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(1, 2), Origen.SISTEMA));
        assertThrows(IllegalArgumentException.class,
                () -> new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(0, 0), Origen.SISTEMA));
    }

    @ParameterizedTest
    @EnumSource(value = Metodo.class, names = {"RSC", "KO"})
    void rscYKoExigenRound(Metodo metodo) {
        assertThrows(IllegalArgumentException.class,
                () -> new ResultadoCombate(Ganador.ROJA, metodo, null, null, Origen.PAPEL));
        assertThrows(IllegalArgumentException.class,
                () -> new ResultadoCombate(Ganador.ROJA, metodo, 0, null, Origen.PAPEL));
        assertEquals(2, new ResultadoCombate(Ganador.ROJA, metodo, 2, null, Origen.PAPEL).round());
    }

    @Test
    void dwoExigeGanadorNinguno() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResultadoCombate(Ganador.ROJA, Metodo.DWO, null, null, Origen.PAPEL));
        assertEquals(Ganador.NINGUNO,
                new ResultadoCombate(Ganador.NINGUNO, Metodo.DWO, null, null, Origen.PAPEL).ganador());
    }

    @ParameterizedTest
    @EnumSource(value = Metodo.class, names = {"WO", "DSQ", "ABD", "RSC", "KO"})
    void losDemasMetodosExigenGanador(Metodo metodo) {
        assertThrows(IllegalArgumentException.class,
                () -> new ResultadoCombate(Ganador.NINGUNO, metodo, 1, null, Origen.PAPEL));
        assertEquals(Ganador.AZUL, new ResultadoCombate(Ganador.AZUL, metodo, 1, null, Origen.PAPEL).ganador());
    }

    @Test
    void sinGanadorMetodoUOrigenEsNulo() {
        assertThrows(NullPointerException.class,
                () -> new ResultadoCombate(null, Metodo.WO, null, null, Origen.PAPEL));
        assertThrows(NullPointerException.class,
                () -> new ResultadoCombate(Ganador.ROJA, null, null, null, Origen.PAPEL));
        assertThrows(NullPointerException.class,
                () -> new ResultadoCombate(Ganador.ROJA, Metodo.WO, null, null, null));
    }

    @Test
    void roundNegativoONulosEnLosVotosSeRechazan() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResultadoCombate(Ganador.ROJA, Metodo.DSQ, -1, null, Origen.PAPEL));
        assertThrows(IllegalArgumentException.class, () -> new Votos(-1, 0));
    }

    @ParameterizedTest
    @CsvSource({"3:2,3,2", "5:0,5,0", " 4 : 1 ,4,1"})
    void votosSeLeenDeTexto(String texto, int ganador, int perdedor) {
        assertEquals(new Votos(ganador, perdedor), Votos.de(texto));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "3", "3-2", "a:b", "3:2:1"})
    void votosConOtroFormatoSeRechazan(String texto) {
        assertThrows(IllegalArgumentException.class, () -> Votos.de(texto));
    }

    // --- criterio 2: desde una pelea en vivo ---

    @Test
    void porTarjetasEsWpConLaVotacionDeCore() {
        Resultado r = new Resultado("p1", List.of(total(1, 30, 27), total(2, 28, 29), total(3, 29, 28)),
                com.sigebox.core.model.Ganador.ROJA, TipoDecision.DIVIDIDA, null, CONTEO);
        assertEquals(new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(2, 1), Origen.SISTEMA),
                ResultadoCombate.desde(r, null));
    }

    @Test
    void porTarjetasConUnJuezEmpatadoCuentaSoloLosJuecesConFallo() {
        Resultado r = new Resultado("p1",
                List.of(total(1, 27, 30), total(2, 28, 29), total(3, 29, 28), total(4, 28, 28), total(5, 27, 29)),
                com.sigebox.core.model.Ganador.AZUL, TipoDecision.DIVIDIDA, null, CONTEO);
        assertEquals(new ResultadoCombate(Ganador.AZUL, Metodo.WP, null, new Votos(3, 1), Origen.SISTEMA),
                ResultadoCombate.desde(r, null));
    }

    @ParameterizedTest
    @CsvSource({"KO,KO", "KOT,KO", "MEDICO,RSC", "DESCALIFICACION,DSQ", "ABANDONO,ABD"})
    void porMotivo(MotivoTerminacion motivo, Metodo metodo) {
        Resultado r = new Resultado("p1", List.of(total(1, 10, 9)), com.sigebox.core.model.Ganador.AZUL, null,
                motivo, CONTEO);
        assertEquals(new ResultadoCombate(Ganador.AZUL, metodo, 2, null, Origen.SISTEMA),
                ResultadoCombate.desde(r, terminacion(motivo, Esquina.AZUL, 2)));
    }

    @Test
    void decisionTecnicaEsRscConSuRoundYElGanadorDeLasTarjetas() {
        Resultado r = new Resultado("p1", List.of(total(1, 20, 18), total(2, 19, 19), total(3, 20, 19)),
                com.sigebox.core.model.Ganador.ROJA, TipoDecision.MAYORITARIA, MotivoTerminacion.DECISION_TECNICA,
                CONTEO);
        assertEquals(new ResultadoCombate(Ganador.ROJA, Metodo.RSC, 3, null, Origen.SISTEMA),
                ResultadoCombate.desde(r, terminacion(MotivoTerminacion.DECISION_TECNICA, null, 3)));
    }

    private static Resultado empatada() {
        return new Resultado("p1", List.of(total(1, 30, 27), total(2, 27, 30), total(3, 29, 29)),
                com.sigebox.core.model.Ganador.EMPATE, TipoDecision.DIVIDIDA, null, CONTEO);
    }

    @Test
    void elDesempateDaElGanadorDelVeredictoConSusElecciones() {
        Resultado r = empatada();
        Desempate.Veredicto v = Desempate.resolver(r, List.of(new EleccionDesempate(1, Esquina.AZUL, false),
                new EleccionDesempate(2, Esquina.AZUL, false), new EleccionDesempate(3, Esquina.ROJA, true)), null);
        assertEquals(new ResultadoCombate(Ganador.AZUL, Metodo.WP, null, new Votos(2, 1), Origen.SISTEMA),
                ResultadoCombate.desde(r, null, v));
    }

    @Test
    void elDesempateDecididoPorLaCentralLlevaLasEleccionesEmpatadas() {
        Resultado r = new Resultado("p1", List.of(total(1, 30, 28), total(2, 28, 30)),
                com.sigebox.core.model.Ganador.EMPATE, TipoDecision.DIVIDIDA, null, CONTEO);
        Desempate.Veredicto v = Desempate.resolver(r, List.of(new EleccionDesempate(1, Esquina.ROJA, false),
                new EleccionDesempate(2, Esquina.AZUL, false)), Esquina.AZUL);
        assertEquals(new ResultadoCombate(Ganador.AZUL, Metodo.WP, null, new Votos(1, 1), Origen.SISTEMA),
                ResultadoCombate.desde(r, null, v));
    }

    @Test
    void sinVeredictoListoUnEmpateNoTraduce() {
        Resultado r = empatada();
        assertThrows(IllegalArgumentException.class, () -> ResultadoCombate.desde(r, null));
        Desempate.Veredicto incompleto = Desempate.resolver(r,
                List.of(new EleccionDesempate(1, Esquina.AZUL, false)), null);
        assertThrows(IllegalArgumentException.class, () -> ResultadoCombate.desde(r, null, incompleto));
    }

    @Test
    void unVeredictoSinDesempateRequeridoNoCambiaElGanador() {
        Resultado r = new Resultado("p1", List.of(total(1, 30, 27), total(2, 30, 27), total(3, 30, 27)),
                com.sigebox.core.model.Ganador.ROJA, TipoDecision.UNANIME, null, CONTEO);
        Desempate.Veredicto v = Desempate.resolver(r, List.of(), null);
        assertEquals(new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(3, 0), Origen.SISTEMA),
                ResultadoCombate.desde(r, null, v));
    }

    @Test
    void sinDecisionOMotivosQueNoCuadranSeRechazan() {
        Resultado sinDecision = new Resultado("p1", List.of(), com.sigebox.core.model.Ganador.SIN_DECISION, null,
                MotivoTerminacion.SIN_DECISION, CONTEO);
        assertThrows(IllegalArgumentException.class,
                () -> ResultadoCombate.desde(sinDecision, terminacion(MotivoTerminacion.SIN_DECISION, null, 1)));
        Resultado ko = new Resultado("p1", List.of(), com.sigebox.core.model.Ganador.ROJA, null, MotivoTerminacion.KO,
                CONTEO);
        assertThrows(IllegalArgumentException.class, () -> ResultadoCombate.desde(ko, null));
        assertThrows(IllegalArgumentException.class,
                () -> ResultadoCombate.desde(ko, terminacion(MotivoTerminacion.ABANDONO, Esquina.ROJA, 1)));
        Resultado otro = new Resultado("p1", List.of(), com.sigebox.core.model.Ganador.ROJA, null,
                MotivoTerminacion.OTRO, CONTEO);
        assertThrows(IllegalArgumentException.class,
                () -> ResultadoCombate.desde(otro, terminacion(MotivoTerminacion.OTRO, Esquina.ROJA, 1)));
    }
}
