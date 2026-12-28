package com.sigebox.central.ui.funcion;

import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Fila;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.PeleasDelEvento.PeleaDelEvento;
import com.sigebox.central.service.TorneoService;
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
            var siguiente = peleas.porPelear(id).stream().findFirst()
                    .orElseThrow(() -> new IllegalStateException("el evento no tiene una siguiente pelea"));
            return combates.pelearEnVivo(id, siguiente.combateId());
        }
        return service.siguiente(id);
    }

    /**
     * Los combates por pelear del evento en curso, en el orden de las sesiones (DSK-131, ver
     * {@link PeleasDelEvento#porPelear}); vacía sin torneo.
     */
    public List<PeleaDelEvento> porPelear() {
        return peleas == null ? List.of() : funcionId().map(peleas::porPelear).orElse(List.of());
    }

    /**
     * La división de la pelea en vivo anterior, si {@code escogida} es de otra: los jueces de esa división se tienen que
     * volver a unir (spec 012 §B). Vacía si no cambia de división, si es la primera pelea en vivo del evento o si no
     * hay torneo.
     */
    public Optional<TorneoService.Division> divisionQueSeDeja(PeleaDelEvento escogida) {
        if (peleas == null || escogida.division() == null) {
            return Optional.empty();
        }
        return funcionId().flatMap(peleas::divisionDeLaPeleaEnVivoAnterior)
                .filter(anterior -> anterior.id() != escogida.division().id());
    }

    /** {@code true} si escoger {@code escogida} cambia de división (ver {@link #divisionQueSeDeja}). */
    public boolean cambiaDeDivision(PeleaDelEvento escogida) {
        return divisionQueSeDeja(escogida).isPresent();
    }

    /**
     * Pone en vivo la pelea {@code escogida} del evento (DSK-131): un combate por pelear, cualquiera de la lista, sin
     * cambiar el sorteo ni las llaves. Antes de crearla vuelve a leer la lista, porque pudo cambiar desde que se
     * mostró (un cierre, un nuevo sorteo, otra pelea), y el servicio del combate lo comprueba de nuevo al crear la
     * pelea, en la misma transacción.
     *
     * @throws IllegalStateException si ya hay una pelea sin cerrar, o si la pelea ya no está por pelear
     */
    public Pelea start(PeleaDelEvento escogida) {
        var id = funcionId().orElseThrow(() -> new IllegalStateException("no hay un evento"));
        if (peleas == null || combates == null) {
            throw new IllegalStateException("el evento no tiene peleas del torneo");
        }
        if (peleas.hayPeleaSinCerrar()) {
            throw new IllegalStateException("Hay una pelea sin cerrar: ciérrala antes de escoger otra");
        }
        return combates.pelearEnVivo(id, vigente(id, escogida).combateId());
    }

    /** {@code true} si la pelea en vivo {@code peleaId} se puede cambiar por otra: sin rounds abiertos (DSK-132). */
    public boolean puedeCambiar(String peleaId) {
        return combates != null && combates.sePuedeCambiar(peleaId);
    }

    /**
     * Cambia la pelea en vivo {@code peleaId} por {@code escogida} antes de su primer round (DSK-132, ver
     * {@link CombateService#cambiarPelea}).
     *
     * @throws IllegalStateException si la pelea ya empezó o si la escogida ya no está por pelear; no cambia nada
     */
    public Pelea cambiar(String peleaId, PeleaDelEvento escogida) {
        var id = funcionId().orElseThrow(() -> new IllegalStateException("no hay un evento"));
        if (peleas == null || combates == null) {
            throw new IllegalStateException("el evento no tiene peleas del torneo");
        }
        return combates.cambiarPelea(id, peleaId, vigente(id, escogida).combateId());
    }

    /** La pelea escogida, leída otra vez: pudo cambiar desde que se mostró. */
    private PeleaDelEvento vigente(String id, PeleaDelEvento escogida) {
        return peleas.porPelear(id).stream()
                .filter(p -> p.combateId().equals(escogida.combateId()) && mismaEleccion(p, escogida))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("esa pelea ya no está por pelear: escoge otra"));
    }

    /** Las mismas esquinas y la misma división: lo que la mesa vio es lo que se pelea. */
    private static boolean mismaEleccion(PeleaDelEvento a, PeleaDelEvento b) {
        return a.roja().inscritoId() == b.roja().inscritoId() && a.azul().inscritoId() == b.azul().inscritoId()
                && a.division().id() == b.division().id();
    }

    /** {@code true} si hay una pelea sin cerrar: no se escoge otra. */
    public boolean hayPeleaSinCerrar() {
        return peleas != null && peleas.hayPeleaSinCerrar();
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
        // La elección de Evento (DSK-131) usa la misma regla que porPelear: solo combates del torneo.
        return esTorneo() ? funcionId().flatMap(id -> peleas.porPelear(id).stream().findFirst()) : Optional.empty();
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

