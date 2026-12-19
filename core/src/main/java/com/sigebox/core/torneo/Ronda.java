package com.sigebox.core.torneo;

/**
 * Ronda de una llave. {@code jugadores} es cuántos inscritos entran a la ronda (2 = final).
 * El nombre se cuenta desde la final: Final, Semifinal, Cuartos, Octavos, Dieciseisavos,
 * «Ronda de 64», «Ronda de 128»…
 */
public record Ronda(int jugadores) {

    /**
     * @throws IllegalArgumentException si {@code jugadores} no es una potencia de 2 mayor o igual que 2
     */
    public Ronda {
        if (jugadores < 2 || Integer.bitCount(jugadores) != 1) {
            throw new IllegalArgumentException("Una ronda tiene una potencia de 2 de inscritos: " + jugadores);
        }
    }

    public String nombre() {
        return switch (jugadores) {
            case 2 -> "Final";
            case 4 -> "Semifinal";
            case 8 -> "Cuartos";
            case 16 -> "Octavos";
            case 32 -> "Dieciseisavos";
            default -> "Ronda de " + jugadores;
        };
    }
}
