package com.sigebox.core.torneo;

import java.util.Comparator;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Una división del evento: rama + categoría + peso, ya normalizados (spec 011 §A). Cada división es un torneo con su
 * propia llave.
 *
 * <p>Se ordena por rama, categoría y peso. El peso se compara como número (48 antes de 100); los «+N» van después de
 * todos los numéricos, y un peso no reconocido va al final.
 */
public record ClaveDivision(String rama, String categoria, String peso) implements Comparable<ClaveDivision> {

    private static final Pattern NUMERO = Pattern.compile("\\d+(\\.\\d+)?");
    private static final Pattern MAS = Pattern.compile("\\+\\d+(\\.\\d+)?");

    private static final Comparator<ClaveDivision> ORDEN = Comparator.comparing(ClaveDivision::rama)
            .thenComparing(ClaveDivision::categoria)
            .thenComparingInt(c -> grupoPeso(c.peso()))
            .thenComparingDouble(c -> valorPeso(c.peso()))
            .thenComparing(ClaveDivision::peso);

    public ClaveDivision {
        Objects.requireNonNull(rama, "rama");
        Objects.requireNonNull(categoria, "categoria");
        Objects.requireNonNull(peso, "peso");
    }

    @Override
    public int compareTo(ClaveDivision otra) {
        return ORDEN.compare(this, otra);
    }

    /** {@code true} si el peso es un número («54», «48.5») o «+N» («+90»). */
    static boolean pesoReconocido(String peso) {
        return grupoPeso(peso) < 2;
    }

    /** 0 = número, 1 = «+N», 2 = no reconocido. */
    private static int grupoPeso(String peso) {
        if (NUMERO.matcher(peso).matches()) {
            return 0;
        }
        return MAS.matcher(peso).matches() ? 1 : 2;
    }

    private static double valorPeso(String peso) {
        return switch (grupoPeso(peso)) {
            case 0 -> Double.parseDouble(peso);
            case 1 -> Double.parseDouble(peso.substring(1));
            default -> 0;
        };
    }
}
