package com.sigebox.core.torneo;

import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Resultado;
import com.sigebox.core.model.Terminacion;
import com.sigebox.core.scoring.Desempate;
import java.util.Objects;

/**
 * Resultado de un combate de la llave (spec 011 §D, ADR 0007): quién ganó, cómo y de dónde salió.
 *
 * <p>Reglas:
 * <ul>
 *   <li>{@link Metodo#DWO} exige ganador {@link Ganador#NINGUNO}; cualquier otro método exige Roja o Azul.
 *   <li>{@link Metodo#WP} exige votación. Capturada de papel debe ser una del reglamento (5:0, 4:1, 3:2, 3:0, 2:1,
 *       1:0: el ganador tiene más votos y suman 1, 3 o 5 jueces). La de una pelea en vivo ({@link Origen#SISTEMA})
 *       es la que dio {@code core}: puede tener jueces con empate (3:1 con 5 jueces) o, en un desempate decidido por
 *       la central, elecciones iguales (1:1); el ganador nunca tiene menos votos.
 *   <li>{@link Metodo#RSC} y {@link Metodo#KO} exigen round (1 o más). En los demás el round es opcional.
 * </ul>
 *
 * <p>Un resultado de papel es una captura, no un cálculo: se guarda tal como se escribió (ADR 0007 §3).
 *
 * @param round round en que terminó; {@code null} si no aplica o no se capturó
 * @param votos votación de los jueces; {@code null} salvo en WP (en otro método se guarda si se da)
 */
public record ResultadoCombate(Ganador ganador, Metodo metodo, Integer round, Votos votos, Origen origen) {

    /** Esquina que ganó el combate, o ninguna (solo con DWO). */
    public enum Ganador {
        ROJA, AZUL, NINGUNO
    }

    /** {@code SISTEMA}: salió de una pelea en vivo (o del avance, como un WO); {@code PAPEL}: lo capturó la mesa. */
    public enum Origen {
        SISTEMA, PAPEL
    }

    /** Votación de los jueces: cuántos dieron el combate al ganador y cuántos al perdedor. Se escribe «3:2». */
    public record Votos(int ganador, int perdedor) {

        public Votos {
            if (ganador < 0 || perdedor < 0) {
                throw new IllegalArgumentException("votación negativa: " + ganador + ":" + perdedor);
            }
        }

        /**
         * Lee una votación escrita «G:P» (con espacios opcionales).
         *
         * @throws IllegalArgumentException si no tiene esa forma
         */
        public static Votos de(String texto) {
            String[] partes = Objects.requireNonNull(texto, "texto").split(":", -1);
            if (partes.length != 2) {
                throw new IllegalArgumentException("votación con forma G:P: " + texto);
            }
            try {
                return new Votos(Integer.parseInt(partes[0].trim()), Integer.parseInt(partes[1].trim()));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("votación con forma G:P: " + texto, e);
            }
        }

        /** «G:P», p. ej. «3:2». */
        public String texto() {
            return ganador + ":" + perdedor;
        }

        /** Una de 5:0, 4:1, 3:2, 3:0, 2:1 o 1:0. */
        boolean delReglamento() {
            int jueces = ganador + perdedor;
            return ganador > perdedor && (jueces == 1 || jueces == 3 || jueces == 5);
        }
    }

    /**
     * @throws NullPointerException si falta el ganador, el método o el origen
     * @throws IllegalArgumentException si no cumple las reglas de la clase
     */
    public ResultadoCombate {
        Objects.requireNonNull(ganador, "ganador");
        Objects.requireNonNull(metodo, "metodo");
        Objects.requireNonNull(origen, "origen");
        if (metodo == Metodo.DWO ? ganador != Ganador.NINGUNO : ganador == Ganador.NINGUNO) {
            throw new IllegalArgumentException(metodo == Metodo.DWO
                    ? "DWO no tiene ganador" : "el método " + metodo + " exige ganador Roja o Azul");
        }
        if (round != null && round < 1) {
            throw new IllegalArgumentException("round fuera de rango: " + round);
        }
        if ((metodo == Metodo.RSC || metodo == Metodo.KO) && round == null) {
            throw new IllegalArgumentException("el método " + metodo + " exige round");
        }
        if (metodo == Metodo.WP) {
            if (votos == null) {
                throw new IllegalArgumentException("WP exige la votación de los jueces");
            }
            boolean valida = origen == Origen.PAPEL
                    ? votos.delReglamento()
                    : votos.ganador() >= votos.perdedor() && votos.ganador() >= 1;
            if (!valida) {
                throw new IllegalArgumentException("votación no válida para WP: " + votos.texto());
            }
        }
    }

    /**
     * Como {@link #desde(Resultado, Terminacion, Desempate.Veredicto)} sin desempate.
     *
     * @throws IllegalArgumentException si la pelea requiere desempate
     */
    public static ResultadoCombate desde(Resultado resultado, Terminacion terminacion) {
        return desde(resultado, terminacion, null);
    }

    /**
     * Traduce el resultado de una pelea en vivo, ya calculado por {@code ResultCalculator}, a un resultado de combate
     * ({@link Origen#SISTEMA}). No calcula nada: los números salen de {@code core} (principio 2).
     *
     * <ul>
     *   <li>Por tarjetas ({@code terminacion == null}): WP con la votación de las tarjetas, jueces con la esquina
     *       ganadora contra jueces con la otra (los empates de un juez no cuentan).
     *   <li>Si la pelea requiere desempate (ADR 0006): gana la esquina del veredicto, que debe estar listo, y la
     *       votación son las elecciones de los jueces.
     *   <li>KO y KOT → KO; MEDICO y DECISION_TECNICA → RSC; DESCALIFICACION → DSQ; ABANDONO → ABD; todos con el round
     *       de la terminación. En DECISION_TECNICA el ganador sale de las tarjetas (o del desempate).
     * </ul>
     *
     * @param terminacion {@code null} si la pelea se decidió por tarjetas al final
     * @param veredicto el desempate de la pelea; solo cuenta si {@link Desempate.Veredicto#requerido()}
     * @throws IllegalArgumentException si la terminación no corresponde al resultado, si el motivo no da ganador
     *     (SIN_DECISION, OTRO) o si hay un empate sin desempate listo
     */
    public static ResultadoCombate desde(Resultado resultado, Terminacion terminacion, Desempate.Veredicto veredicto) {
        Objects.requireNonNull(resultado, "resultado");
        MotivoTerminacion motivo = terminacion == null ? null : terminacion.motivo();
        if (motivo != resultado.motivo()) {
            throw new IllegalArgumentException("la terminación no corresponde al resultado");
        }
        if (motivo == null) {
            return porTarjetas(resultado, veredicto, Metodo.WP, null);
        }
        Integer round = terminacion.round();
        switch (motivo) {
            case DECISION_TECNICA:
                return porTarjetas(resultado, veredicto, Metodo.RSC, round);
            case KO:
            case KOT:
                return porMotivo(resultado, Metodo.KO, round);
            case MEDICO:
                return porMotivo(resultado, Metodo.RSC, round);
            case DESCALIFICACION:
                return porMotivo(resultado, Metodo.DSQ, round);
            case ABANDONO:
                return porMotivo(resultado, Metodo.ABD, round);
            default:
                throw new IllegalArgumentException("el motivo " + motivo + " no da ganador en la llave");
        }
    }

    private static ResultadoCombate porTarjetas(Resultado resultado, Desempate.Veredicto veredicto, Metodo metodo,
            Integer round) {
        if (Desempate.requerido(resultado)) {
            if (veredicto == null || !veredicto.requerido() || !veredicto.listo()) {
                throw new IllegalArgumentException("la pelea requiere un desempate listo");
            }
            Ganador g = esquina(veredicto.ganador());
            Votos votos = g == Ganador.ROJA
                    ? new Votos(veredicto.votosRoja(), veredicto.votosAzul())
                    : new Votos(veredicto.votosAzul(), veredicto.votosRoja());
            return new ResultadoCombate(g, metodo, round, metodo == Metodo.WP ? votos : null, Origen.SISTEMA);
        }
        Ganador g = esquina(resultado.ganador());
        int roja = 0;
        int azul = 0;
        for (Resultado.TotalJuez t : resultado.totales()) {
            if (t.ganador() == com.sigebox.core.model.Ganador.ROJA) {
                roja++;
            } else if (t.ganador() == com.sigebox.core.model.Ganador.AZUL) {
                azul++;
            }
        }
        Votos votos = g == Ganador.ROJA ? new Votos(roja, azul) : new Votos(azul, roja);
        return new ResultadoCombate(g, metodo, round, metodo == Metodo.WP ? votos : null, Origen.SISTEMA);
    }

    private static ResultadoCombate porMotivo(Resultado resultado, Metodo metodo, Integer round) {
        return new ResultadoCombate(esquina(resultado.ganador()), metodo, round, null, Origen.SISTEMA);
    }

    private static Ganador esquina(com.sigebox.core.model.Ganador ganador) {
        if (ganador == com.sigebox.core.model.Ganador.ROJA) {
            return Ganador.ROJA;
        }
        if (ganador == com.sigebox.core.model.Ganador.AZUL) {
            return Ganador.AZUL;
        }
        throw new IllegalArgumentException("la pelea no tiene ganador: " + ganador);
    }
}
