package com.sigebox.central.service;

import com.sigebox.central.db.Database;
import com.sigebox.central.service.SesionService.Esquina;
import com.sigebox.core.torneo.ResultadoCombate;
import java.util.List;
import java.util.Optional;

/** Las peleas del evento (spec 012 §A, ADR 0008 §2): una sola lista, en orden de sesión y con un solo número. */
public final class PeleasDelEvento {

    /** Cómo va una pelea del evento. */
    public enum Estado { POR_PELEAR, POR_DEFINIR, EN_VIVO, RESULTADO_EN_VIVO, RESULTADO_PAPEL, SALTADA }

    /** Una pelea del evento. */
    public record PeleaDelEvento(int numero, int sesion, Long combateId, TorneoService.Division division,
            Esquina roja, Esquina azul, Estado estado, String peleaId, ResultadoCombate resultado) {}

    /** El avance del evento. */
    public record Progreso(int actual, int total) {
        public String texto() {
            return actual + " de " + total;
        }

        public boolean completo() {
            return false;
        }
    }

    public PeleasDelEvento(Database db, TorneoService torneo, CombateService combates, SesionService sesiones,
            FuncionService funciones) {
    }

    public synchronized List<PeleaDelEvento> peleas(String evento) {
        return List.of();
    }

    public synchronized Optional<PeleaDelEvento> siguiente(String evento) {
        return Optional.empty();
    }

    public synchronized Progreso progreso(String evento) {
        return new Progreso(0, 0);
    }

    public synchronized Optional<Integer> numero(String peleaId) {
        return Optional.empty();
    }

    public synchronized Optional<Integer> numero(String evento, String peleaId) {
        return Optional.empty();
    }
}
