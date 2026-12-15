package com.sigebox.core.scoring;

import com.sigebox.core.model.EleccionDesempate;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.Ganador;
import com.sigebox.core.model.Resultado;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Desempate por elección de los jueces (CORE-010, spec 010, ADR 0006 y decisiones de cris del 2026-12-14).
 *
 * <ul>
 *   <li>Se requiere solo cuando la pelea se decidió por tarjetas y la suma de los totales de todos los jueces (ya con
 *       descuentos) es igual para Roja y Azul. El empate de un solo juez no basta, y cuenta la suma aunque la mayoría
 *       de jueces dé un ganador.
 *   <li>Gana la esquina que elige más de la mitad de los jueces de la pelea.
 *   <li>Si todos eligieron y quedaron divididos a la mitad (2 o 4 jueces), decide la central.
 *   <li>Una elección capturada por el supervisor cuenta igual que la del teléfono.
 * </ul>
 *
 * <p>No toca {@link Resultado} ni {@code TipoDecision}: el veredicto va aparte, y quien muestra el resultado (central,
 * acta) dice «por desempate» cuando {@link Veredicto#requerido()} y {@link Veredicto#listo()}.
 */
public final class Desempate {

    private Desempate() {}

    /**
     * Lo que sale del desempate.
     *
     * @param requerido la suma total empató y hay que desempatar
     * @param listo hay ganador: sin desempate requerido, o con mayoría, o decidió la central
     * @param ganador el de {@code core} sin desempate; con desempate, la esquina elegida, o {@code EMPATE} si no está listo
     * @param porCentral el ganador lo decidió la central porque las elecciones quedaron divididas a la mitad
     * @param divididas todos eligieron y quedaron a la mitad: falta que decida la central
     */
    public record Veredicto(boolean requerido, boolean listo, Ganador ganador, boolean porCentral, boolean divididas,
            int votosRoja, int votosAzul, int capturadas, List<EleccionDesempate> elecciones) {

        public Veredicto {
            elecciones = Collections.unmodifiableList(new ArrayList<>(elecciones));
        }
    }

    /** {@code true} si la pelea se decidió por tarjetas y la suma de los totales de todos los jueces empata. */
    public static boolean requerido(Resultado resultado) {
        if (resultado.motivo() != null && resultado.tipo() == null || resultado.totales().isEmpty()) {
            return false;
        }
        int rojo = 0;
        int azul = 0;
        for (Resultado.TotalJuez t : resultado.totales()) {
            rojo += t.rojo();
            azul += t.azul();
        }
        return rojo == azul;
    }

    /**
     * @param elecciones una por juez como máximo, de jueces de la pelea
     * @param central la esquina que decide la central; solo cuenta si las elecciones quedaron divididas a la mitad
     * @throws IllegalArgumentException si un juez elige dos veces o no es de la pelea
     */
    public static Veredicto resolver(Resultado resultado, List<EleccionDesempate> elecciones, Esquina central) {
        Set<Integer> jueces = new HashSet<>();
        for (Resultado.TotalJuez t : resultado.totales()) {
            jueces.add(t.juez());
        }
        Set<Integer> vistos = new HashSet<>();
        int roja = 0;
        int azul = 0;
        int capturadas = 0;
        for (EleccionDesempate e : elecciones) {
            if (!jueces.contains(e.juez()) || !vistos.add(e.juez())) {
                throw new IllegalArgumentException("elección del juez " + e.juez() + " repetida o de otra pelea");
            }
            if (e.esquina() == Esquina.ROJA) {
                roja++;
            } else {
                azul++;
            }
            if (e.capturada()) {
                capturadas++;
            }
        }
        if (!requerido(resultado)) {
            return new Veredicto(false, true, resultado.ganador(), false, false, roja, azul, capturadas, elecciones);
        }
        int total = jueces.size();
        if (roja * 2 > total || azul * 2 > total) {
            Ganador g = roja > azul ? Ganador.ROJA : Ganador.AZUL;
            return new Veredicto(true, true, g, false, false, roja, azul, capturadas, elecciones);
        }
        boolean divididas = roja + azul == total && roja == azul;
        if (divididas && central != null) {
            Ganador g = central == Esquina.ROJA ? Ganador.ROJA : Ganador.AZUL;
            return new Veredicto(true, true, g, true, true, roja, azul, capturadas, elecciones);
        }
        return new Veredicto(true, false, Ganador.EMPATE, false, divididas, roja, azul, capturadas, elecciones);
    }
}
