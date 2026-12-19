package com.sigebox.core.torneo;

/**
 * Método con el que se decidió un combate de la llave (spec 011 §D, ADR 0007).
 *
 * <ul>
 *   <li>{@link #WP}: decisión por puntos, con la votación de los jueces.
 *   <li>{@link #RSC}: el réferi detuvo el combate (incluye detención médica y decisión técnica), con su round.
 *   <li>{@link #KO}: nocaut (KO o KOT de la pelea en vivo), con su round.
 *   <li>{@link #WO}: un solo inscrito se presentó; gana el que se presentó.
 *   <li>{@link #DWO}: no se presentó ninguno; nadie gana ni avanza.
 *   <li>{@link #DSQ}: descalificación.
 *   <li>{@link #ABD}: abandono.
 * </ul>
 */
public enum Metodo {
    WP, RSC, KO, WO, DWO, DSQ, ABD
}
