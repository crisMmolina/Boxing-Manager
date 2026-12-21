package com.sigebox.central.ui.funcion;

import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Fila;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.PeleasDelEvento.PeleaDelEvento;
import com.sigebox.core.model.Pelea;
import java.util.List;
import java.util.Optional;

/** El evento en curso y su siguiente pelea; lo comparten la pantalla Evento y el paso Resultado. */
public final class FuncionFlow {

    private final FuncionService service;
    private final FuncionQuery query;
    private PeleasDelEvento peleas;
    private CombateService combates;

    public FuncionFlow(FuncionService service, FuncionQuery query) {
        this.service = service;
        this.query = query;
    }

    public FuncionService service() {
        return service;
    }

    public Optional<String> funcionId() {
        return query.latest();
    }

    /** La siguiente pelea programada de la función en curso, si hay. */
    public Optional<Fila> peek() {
        return funcionId().flatMap(id -> FuncionView.siguiente(service.cartelera(id)));
    }

    /**
     * Inicia la siguiente pelea. En un evento con torneo es la siguiente pelea del evento, por el único camino para
     * pelear en vivo ({@link CombateService#pelearEnVivo}); en un evento anterior, la siguiente de su cartelera. En
     * los dos casos crea la pelea, copia los lugares aprobados y avisa a los teléfonos (el aviso lo conecta
     * {@code App}).
     */
    public Pelea start() {
        var id = funcionId().orElseThrow(() -> new IllegalStateException("no hay un evento"));
        if (esTorneo()) {
            var siguiente = peleas.siguiente(id)
                    .orElseThrow(() -> new IllegalStateException("el evento no tiene una siguiente pelea"));
            return combates.pelearEnVivo(id, siguiente.combateId());
        }
        return service.siguiente(id);
    }

    // ------------------------------------------------------------------ las peleas del evento (spec 012 §D)

    /**
     * Da al flujo las peleas del evento y el camino para pelearlas en vivo. Sin esto, todo sigue con la cartelera a
     * mano.
     */
    public FuncionFlow conTorneo(PeleasDelEvento peleas, CombateService combates) {
        this.peleas = peleas;
        this.combates = combates;
        return this;
    }

    /** {@code true} si el evento en curso es un torneo: sus peleas salen de las llaves de sus divisiones. */
    public boolean esTorneo() {
        return peleas != null && funcionId().map(id -> peleas.peleas(id).stream().anyMatch(p -> p.combateId() != null))
                .orElse(false);
    }

    /** El número de pelea del evento de una pelea en vivo; vacío si no es de un combate del torneo. */
    public Optional<Integer> numero(String peleaId) {
        if (peleas == null || peleaId == null) {
            return Optional.empty();
        }
        return funcionId().flatMap(id -> peleas.numero(id, peleaId));
    }

    /** La siguiente pelea del evento (ver {@link PeleasDelEvento#siguiente}); vacía si no hay o no es torneo. */
    public Optional<PeleaDelEvento> siguientePelea() {
        return esTorneo() ? funcionId().flatMap(peleas::siguiente) : Optional.empty();
    }

    /**
     * Las peleas del evento en curso, en el orden de las sesiones (ver {@link PeleasDelEvento#peleas}); vacía sin
     * evento o sin las peleas del evento.
     */
    public List<PeleaDelEvento> peleasDelEvento() {
        return peleas == null ? List.of() : funcionId().map(peleas::peleas).orElse(List.of());
    }

    /** {@code true} si el torneo tiene peleas y todas ya tienen resultado. */
    public boolean resueltas() {
        return esTorneo() && funcionId().map(peleas::resueltas).orElse(false);
    }

    /** Cuántas peleas del evento aún no tienen resultado. */
    public int faltan() {
        return funcionId().map(id -> (int) peleas.peleas(id).stream().filter(p -> !p.resuelta()).count()).orElse(0);
    }
}

