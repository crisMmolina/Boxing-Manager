package com.sigebox.central.export;

import com.sigebox.core.model.Descuento;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Resultado;
import com.sigebox.core.model.Terminacion;
import com.sigebox.core.scoring.Desempate;
import java.util.Comparator;
import java.util.List;

/**
 * Todo lo que muestra la pantalla de resultado y lo que se exporta: la frase del resultado, la
 * tarjeta de cada juez por round y sus totales, ya con los descuentos (calculados por {@code core}).
 *
 * @param terminacion null si la pelea llegó al último round
 * @param desempate veredicto del desempate calculado por {@code core} (spec 010); {@code null} si no se conoce
 * @param sinContar descuentos vigentes que no restaron en ninguna tarjeta, por ejemplo los del round en que se
 *     detuvo la pelea (DSK-125)
 */
public record ResultSheet(Pelea pelea, Resultado resultado, String headline, List<JudgeRow> rows,
        Terminacion terminacion, Desempate.Veredicto desempate, List<Descuento> sinContar) {

    /**
     * Un round de la tarjeta de un juez, ya con sus descuentos; {@code null} en los valores si no cuenta o no llegó.
     * Lo que se muestra es {@link #puesto}: con la columna de descuentos al lado, estos puntos no sumarían a la vista.
     */
    public record Cell(int round, Integer red, Integer blue, String status) {}

    public record JudgeRow(int seat, String name, List<Cell> cells, int totalRed, int totalBlue, String winner) {}

    public ResultSheet {
        rows = List.copyOf(rows);
        sinContar = List.copyOf(sinContar);
    }

    /** Sin descuentos que no contaron. */
    public ResultSheet(Pelea pelea, Resultado resultado, String headline, List<JudgeRow> rows,
            Terminacion terminacion, Desempate.Veredicto desempate) {
        this(pelea, resultado, headline, rows, terminacion, desempate, List.of());
    }

    /** Sin veredicto del desempate: la hoja de siempre. */
    public ResultSheet(Pelea pelea, Resultado resultado, String headline, List<JudgeRow> rows,
            Terminacion terminacion) {
        this(pelea, resultado, headline, rows, terminacion, null, List.of());
    }

    /** La pelea se decidió por desempate y ya tiene ganador (spec 010): el acta lo dice y lista las elecciones. */
    public boolean porDesempate() {
        return desempate != null && desempate.requerido() && desempate.listo();
    }

    /** Descuentos que sí restaron en la tarjeta de ese juez. */
    public List<Descuento> descuentos(int seat) {
        return resultado.totales().stream().filter(t -> t.juez() == seat)
                .flatMap(t -> t.descuentos().stream()).toList();
    }

    /** Puntos que se le restaron a {@code esquina} en toda la tarjeta de ese juez. */
    public int restado(int seat, Esquina esquina) {
        return descuentos(seat).stream().filter(d -> d.esquina() == esquina).mapToInt(Descuento::puntos).sum();
    }

    /**
     * Los puntos que el juez puso a {@code esquina} en ese round, antes de los descuentos; {@code null} si no cuenta.
     * La suma de los rounds menos {@link #restado} da el total del juez (DSK-125).
     */
    public Integer puesto(int seat, Cell celda, Esquina esquina) {
        var puntos = esquina == Esquina.ROJA ? celda.red() : celda.blue();
        if (puntos == null) {
            return null;
        }
        return puntos + descuentos(seat).stream().filter(d -> d.round() == celda.round() && d.esquina() == esquina)
                .mapToInt(Descuento::puntos).sum();
    }

    /** Descuentos que restaron en alguna tarjeta, por round. */
    public List<Descuento> descuentos() {
        return resultado.totales().stream().flatMap(t -> t.descuentos().stream()).distinct()
                .sorted(Comparator.comparingInt(Descuento::round).thenComparingLong(Descuento::id)).toList();
    }
}
