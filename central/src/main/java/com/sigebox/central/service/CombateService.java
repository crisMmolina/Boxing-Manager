package com.sigebox.central.service;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.CombateRepository.CombateRow;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.DivisionRepository;
import com.sigebox.central.db.DivisionRepository.DivisionRow;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.FuncionRepository.FuncionRow;
import com.sigebox.central.db.PeleadorRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.ResultadoPapelRepository;
import com.sigebox.central.db.ResultadoPapelRepository.ResultadoPapelRow;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.torneo.Acomodo;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Combates de la llave (spec 011 §D, ADR 0007): cada combate se pelea en vivo (una pelea de SIGEBOX) o se captura
 * desde papel, y el avance lo calcula {@code core} con el acomodo y los resultados vigentes. Un combate en vivo
 * no guarda nada nuevo al cerrarse: su resultado sale de la pelea ({@link ResultService#resultadoDeCombate}) y
 * el avance se recalcula en cada lectura.
 *
 * <p>Los descansos no son combates: no tienen fila ni vista. Los números del resultado en vivo salen de
 * {@code core}; un resultado de papel se guarda tal como se escribió y lo valida {@link ResultadoCombate}.
 */
public final class CombateService {

    /**
     * Un combate de la llave: su id en la base, su casilla en el avance y, si ya tiene pelea o resultado de papel,
     * su id de pelea ({@code null} sin pelea) y si el resultado es de papel.
     */
    public record Vista(long id, Avance.Combate<Long> combate, String peleaId, boolean papel) {}

    /** La llave de una división: sus combates (sin descansos) y el campeón si ya lo hay. */
    public record LlaveVista(long divisionId, List<Vista> combates, Optional<Long> campeon) {}

    private final Database db;
    private final TorneoService torneo;
    private final FightService fights;
    private final ResultService resultados;
    private final CombateRepository combates;
    private final ResultadoPapelRepository papeles;
    private final DivisionRepository divisiones;
    private final PeleadorRepository peleadores;
    private final FuncionRepository funciones;
    private final PeleaRepository peleas;
    private final LugaresCopiados lugaresCopiados;
    private BiConsumer<String, String> alSiguiente = (anterior, nueva) -> {};
    private BiConsumer<String, String> alTerminarDivision = (anterior, division) -> {};

    public CombateService(Database db, TorneoService torneo, FightService fights, ResultService resultados) {
        this.db = db;
        this.torneo = torneo;
        this.fights = fights;
        this.resultados = resultados;
        this.combates = new CombateRepository(db);
        this.papeles = new ResultadoPapelRepository(db);
        this.divisiones = new DivisionRepository(db);
        this.peleadores = new PeleadorRepository(db);
        this.funciones = new FuncionRepository(db);
        this.peleas = new PeleaRepository(db);
        this.lugaresCopiados = new LugaresCopiados(db);
    }

    /** Quién avisa {@code NEXT_FIGHT} (p. ej. {@code JudgeHub::nextFight}): la pelea anterior y la nueva. */
    public synchronized void alSiguiente(BiConsumer<String, String> aviso) {
        this.alSiguiente = aviso == null ? (anterior, nueva) -> {} : aviso;
    }

    /** Quién avisa {@code DIVISION_ENDED} (p. ej. {@code JudgeHub::divisionTerminada}): la pelea anterior y su división. */
    public synchronized void alTerminarDivision(BiConsumer<String, String> aviso) {
        this.alTerminarDivision = aviso == null ? (anterior, division) -> {} : aviso;
    }

    /**
     * La llave de la división con su avance. Crea las filas de combate que falten (sin descansos). Sin sorteo, vacía.
     *
     * @throws IllegalArgumentException si la división no es del evento
     */
    public synchronized LlaveVista llave(String evento, long divisionId) {
        division(evento, divisionId);
        var estado = torneo.llave(evento, divisionId).orElse(null);
        if (estado == null || estado.semilla() == null || estado.lugares().isEmpty()) {
            return new LlaveVista(divisionId, List.of(), Optional.empty());
        }
        var inscritos = estado.lugares().stream().sorted(Comparator.comparingInt(TorneoService.Lugar::lugar))
                .map(TorneoService.Lugar::inscritoId).toList();
        var acomodo = new Acomodo<Long>(estado.semilla(), inscritos);

        var resultadosPorCombate = new HashMap<IdCombate, ResultadoCombate>();
        for (var f : combates.byDivision(divisionId)) {
            resultadoDe(f).ifPresent(r -> resultadosPorCombate.put(new IdCombate(f.ronda(), f.posicion()), r));
        }
        var avance = Avance.calcular(estado.forma(), acomodo, resultadosPorCombate);

        var existentes = new HashMap<IdCombate, CombateRow>();
        for (var f : combates.byDivision(divisionId)) {
            existentes.put(new IdCombate(f.ronda(), f.posicion()), f);
        }
        var faltan = avance.combates().stream()
                .filter(c -> c.estado() != Avance.Estado.DESCANSO && !existentes.containsKey(c.id())).toList();
        if (!faltan.isEmpty()) {
            db.inTransaction(c -> {
                for (var nuevo : faltan) {
                    combates.save(new CombateRow(0, divisionId, nuevo.id().ronda(), nuevo.id().posicion(),
                            null, null, null, null, false));
                }
                return null;
            });
            for (var f : combates.byDivision(divisionId)) {
                existentes.put(new IdCombate(f.ronda(), f.posicion()), f);
            }
        }

        var vistas = new ArrayList<Vista>();
        for (var c : avance.combates()) {
            if (c.estado() == Avance.Estado.DESCANSO) {
                continue;
            }
            var f = existentes.get(c.id());
            boolean papel = c.resultado() != null && c.resultado().origen() == Origen.PAPEL;
            vistas.add(new Vista(f.id(), c, f.peleaId(), papel));
        }
        return new LlaveVista(divisionId, vistas, avance.campeon());
    }

    /**
     * Crea la pelea de SIGEBOX de un combate listo: las esquinas con los nombres de sus inscritos y los rounds y
     * jueces del evento. Liga la pelea al combate y bloquea el sorteo de la división (si es la primera pelea).
     *
     * <p>Es el único camino para pelear en vivo (spec 012 §B). Si la pelea en vivo anterior del evento es de la
     * misma división, copia sus lugares aprobados ({@link LugaresCopiados}) y avisa {@code NEXT_FIGHT}; si es de otra,
     * no copia nada y avisa {@code DIVISION_ENDED} con el nombre de esa división. Un combate de papel no cuenta. Los
     * avisos salen después de guardar. La bitácora (COMBATE_EN_VIVO) dice «misma división» o «cambio de división».
     *
     * @throws IllegalArgumentException si el combate no es del evento
     * @throws IllegalStateException si el combate no está listo, ya tiene pelea o ya hay otra pelea sin cerrar
     */
    public synchronized Pelea pelearEnVivo(String evento, long combateId) {
        var listo = listo(evento, combateId);
        // La pelea en vivo inmediata anterior del evento (los combates de papel no tienen pelea: no cuentan).
        var previa = peleaEnVivoAnterior(evento);
        Pelea pelea = enOrden(() -> db.inTransaction(c -> ponerEnVivo(evento, listo, previa)));
        avisar(previa, listo.fila(), pelea);
        return pelea;
    }

    /**
     * Cambia la pelea en vivo por la de otro combate mientras no se abra su primer round (DSK-132, spec 014 §C). Es una
     * sola operación: o queda todo cambiado o no cambia nada. El combate que se deja vuelve a estar por pelear; su
     * pelea se conserva cerrada y sin resultado, y la bitácora dice por cuál se cambió. Los jueces siguen como al pasar
     * a la pelea siguiente, contando desde la que se deja: en la misma división se copian sus lugares y en otra se
     * vuelven a unir. La división que se deja sigue bloqueada.
     *
     * @param actualId la pelea que el operador ve en pantalla: si ya no es la que está en vivo, no se cambia
     * @throws IllegalArgumentException si el combate o la pelea no son del evento
     * @throws IllegalStateException si la pelea ya abrió un round o terminó, o si el combate nuevo no se puede pelear
     */
    public synchronized Pelea cambiarPelea(String evento, String actualId, long combateId) {
        var actual = combates.findByPelea(actualId)
                .orElseThrow(() -> new IllegalArgumentException("la pelea no es de un combate del torneo"));
        var division = division(evento, actual.divisionId());
        var listo = listo(evento, combateId);
        // Se lee antes de soltar el combate: después ya nadie sabría de qué división era ni de quién son los lugares.
        var previa = new PeleaAnterior(actualId, division.id(), division.nombre());
        // El cerrojo del hub va primero: con él, ningún teléfono se une a la pelea que se deja.
        return fights.enLaPuerta(() -> {
            Pelea pelea = enOrden(() -> db.inTransaction(c -> {
                fights.descartar(actualId, division.nombre());
                combates.asignarPelea(actual.id(), null);
                var nueva = ponerEnVivo(evento, listo, previa);
                funciones.log(evento, "PELEA_CAMBIADA", "combate " + actual.id() + " vuelve a estar por pelear · pelea "
                        + actualId + " cambiada por " + nueva.id() + " antes del round 1");
                return nueva;
            }));
            try {
                avisar(previa, listo.fila(), pelea);
            } finally { // quien esperaba aprobación en la pelea que se dejó lo sabe aunque falle un aviso
                fights.avisarDescartada(actualId);
            }
            return pelea;
        });
    }

    /**
     * Corre {@code trabajo}, que abre la transacción, con los cerrojos que va a pedir ya tomados: peleas → torneo →
     * base. Las lecturas de {@link TorneoService} toman el suyo y luego la base; pedirlo con la base abierta podría
     * dejar a los dos hilos esperándose (DSK-132).
     */
    private <T> T enOrden(Supplier<T> trabajo) {
        synchronized (fights) {
            synchronized (torneo) {
                return trabajo.get();
            }
        }
    }

    /** {@code true} si la pelea es de un combate del torneo y todavía se puede cambiar por otra (DSK-132). */
    public boolean sePuedeCambiar(String peleaId) {
        return peleaId != null && fights.preparada(peleaId) && combates.findByPelea(peleaId).isPresent();
    }

    /** Un combate que se puede pelear ya, con los nombres de sus esquinas y su evento, leídos antes de la transacción. */
    private record Listo(CombateRow fila, String roja, String azul, FuncionRepository.FuncionRow funcion) {}

    /** El combate, si se puede pelear ya: con sus dos esquinas, sin resultado y sin pelea. */
    private Listo listo(String evento, long combateId) {
        var fila = combate(evento, combateId);
        var vista = vista(evento, fila);
        if (vista.combate().estado() != Avance.Estado.LISTO) {
            throw new IllegalStateException("el combate no está listo para pelearse");
        }
        if (vista.peleaId() != null) {
            throw new IllegalStateException("el combate ya tiene su pelea");
        }
        return new Listo(fila, nombre(vista.combate().roja()), nombre(vista.combate().azul()), funcion(evento));
    }

    /** Crea la pelea del combate, bloquea su división y copia los lugares si sigue en la de {@code previa}. */
    private Pelea ponerEnVivo(String evento, Listo listo, PeleaAnterior previa) {
        var fila = listo.fila();
        boolean misma = mismaDivision(previa, fila);
        var nueva = fights.create(listo.roja(), listo.azul(), listo.funcion().baseRounds(),
                listo.funcion().baseJueces());
        combates.asignarPelea(fila.id(), nueva.id());
        torneo.bloquearPorPrimerCombate(evento, fila.divisionId());
        var copiados = misma ? lugaresCopiados.copiar(previa.peleaId(), nueva) : List.<LugarJuez>of();
        var lugaresTxt = copiados.isEmpty() ? "" : " · lugares copiados: " + LugaresCopiados.describir(copiados);
        funciones.log(evento, "COMBATE_EN_VIVO", "combate " + fila.id() + " · pelea " + nueva.id() + " · "
                + (previa == null ? "primera pelea en vivo del evento" : misma ? "misma división" : "cambio de división")
                + lugaresTxt);
        return nueva;
    }

    private static boolean mismaDivision(PeleaAnterior previa, CombateRow fila) {
        return previa != null && previa.divisionId() == fila.divisionId();
    }

    /**
     * Avisa a los teléfonos de {@code previa}. Va con todo ya guardado (lugares copiados incluidos) y fuera de los
     * cerrojos de la base (orden hub → base de datos).
     */
    private void avisar(PeleaAnterior previa, CombateRow fila, Pelea pelea) {
        if (previa != null) {
            if (mismaDivision(previa, fila)) {
                alSiguiente.accept(previa.peleaId(), pelea.id());
            } else {
                alTerminarDivision.accept(previa.peleaId(), previa.nombreDivision());
            }
        }
    }

    /** La pelea en vivo más reciente del evento y su división; {@code null} si el evento no ha peleado en vivo. */
    private record PeleaAnterior(String peleaId, long divisionId, String nombreDivision) {}

    private PeleaAnterior peleaEnVivoAnterior(String evento) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    SELECT c.fight_id, d.id, d.nombre
                    FROM combate c
                    JOIN division d ON d.id = c.division_id
                    JOIN fight f ON f.id = c.fight_id
                    WHERE d.funcion_id = ? AND c.fight_id IS NOT NULL
                    ORDER BY f.created_ms DESC, f.rowid DESC
                    LIMIT 1
                    """)) {
                ps.setString(1, evento);
                try (var rs = ps.executeQuery()) {
                    return rs.next() ? new PeleaAnterior(rs.getString(1), rs.getLong(2), rs.getString(3)) : null;
                }
            }
        });
    }

    /**
     * Captura desde papel el resultado de un combate listo (ADR 0007): se guarda tal como se escribió, marcado
     * papel. {@link ResultadoCombate} rechaza lo que {@code core} no acepta (WP sin votación, DWO con ganador…).
     * Con DWO, la bitácora dice qué rival gana por WO en la ronda siguiente.
     *
     * @return el id del resultado guardado
     * @throws IllegalArgumentException si el resultado no lo acepta {@code core} o el combate no es del evento
     * @throws IllegalStateException si el combate no está listo o ya tiene pelea
     */
    public synchronized long capturarPapel(String evento, long combateId, Ganador ganador, Metodo metodo,
            Integer round, Votos votos, String totalesJson, String arbitrosJson) {
        var fila = combate(evento, combateId);
        var vista = vista(evento, fila);
        if (vista.combate().estado() != Avance.Estado.LISTO) {
            throw new IllegalStateException("el combate no está listo: solo se captura un combate con sus dos esquinas");
        }
        if (vista.peleaId() != null && peleaAbierta(vista.peleaId())) {
            throw new IllegalStateException("el combate tiene una pelea en vivo sin cerrar: no se captura papel");
        }
        var resultado = new ResultadoCombate(ganador, metodo, round, votos, Origen.PAPEL);
        return db.inTransaction(c -> {
            long id = papeles.save(new ResultadoPapelRow(0, fila.id(), ganador.name(), metodo.name(), round,
                    votos == null ? null : votos.texto(), totalesJson, arbitrosJson, System.currentTimeMillis(),
                    false, null, null));
            funciones.log(evento, "RESULTADO_PAPEL", "combate " + fila.id() + " · " + metodo + " " + ganador);
            if (resultado.metodo() == Metodo.DWO) {
                siguiente(evento, fila).filter(s -> s.combate().estado() == Avance.Estado.WO).ifPresent(s ->
                        funciones.log(evento, "AVANCE_WO", "combate " + s.id() + " · gana por WO"));
            }
            return id;
        });
    }

    /**
     * Anula el resultado de papel vigente de un combate, con motivo. No borra: marca la fila y el avance se rehace al
     * leer. Se rechaza si el ganador ya peleó (la ronda siguiente tiene pelea o resultado) y si el resultado es en vivo.
     *
     * @throws IllegalArgumentException si no hay motivo o el combate no es del evento
     * @throws IllegalStateException si no hay resultado de papel, es en vivo o el ganador ya peleó
     */
    public synchronized void anular(String evento, long combateId, String motivo) {
        var m = motivo == null ? "" : motivo.strip();
        if (m.isEmpty()) {
            throw new IllegalArgumentException("anular un resultado pide un motivo");
        }
        var fila = combate(evento, combateId);
        var vista = vista(evento, fila);
        if (!vista.papel()) {
            throw new IllegalStateException(vista.peleaId() != null
                    ? "el resultado sale de una pelea en vivo: no se anula desde aquí"
                    : "el combate no tiene un resultado de papel vigente");
        }
        var sig = siguientePeleado(evento, fila);
        if (sig.isPresent() && (sig.get().peleaId() != null || sig.get().combate().estado() == Avance.Estado.DECIDIDO)) {
            throw new IllegalStateException("el ganador ya peleó en la ronda siguiente: anula ese resultado primero");
        }
        var vigente = papeles.vigente(fila.id()).orElseThrow();
        db.inTransaction(c -> {
            papeles.anular(vigente.id(), m, System.currentTimeMillis());
            funciones.log(evento, "RESULTADO_ANULADO", "combate " + fila.id() + " · motivo: " + m);
            return null;
        });
    }

    // ---------------------------------------------------------------- privados

    /** El resultado del combate: el de papel vigente, o el de su pelea si ya cerró. */
    private Optional<ResultadoCombate> resultadoDe(CombateRow f) {
        var papel = papeles.vigente(f.id());
        if (papel.isPresent()) {
            return Optional.of(desde(papel.get()));
        }
        if (f.peleaId() != null) {
            return resultados.resultadoDeCombate(f.peleaId());
        }
        return Optional.empty();
    }

    /** Una pelea sin cerrar, o que no existe: en cualquiera de los dos casos el combate sigue en curso. */
    private boolean peleaAbierta(String peleaId) {
        return peleas.find(peleaId).map(p -> p.estado() != EstadoPelea.CERRADA).orElse(true);
    }

    private static ResultadoCombate desde(ResultadoPapelRow r) {
        return new ResultadoCombate(Ganador.valueOf(r.ganador()), Metodo.valueOf(r.metodo()), r.round(),
                r.votos() == null ? null : Votos.de(r.votos()), Origen.PAPEL);
    }

    private Vista vista(String evento, CombateRow fila) {
        return llave(evento, fila.divisionId()).combates().stream().filter(v -> v.id() == fila.id()).findFirst()
                .orElseThrow(() -> new IllegalStateException("el combate " + fila.id() + " no está en la llave"));
    }

    /**
     * El siguiente combate que depende del de {@code fila} y se pelea: salta los que el avance resuelve solo, por WO o
     * por no tener a nadie. Ahí no hay resultado que anular, pero más arriba sí puede haberlo.
     */
    private Optional<Vista> siguientePeleado(String evento, CombateRow fila) {
        var todos = llave(evento, fila.divisionId()).combates();
        var id = new IdCombate(fila.ronda(), fila.posicion());
        while (true) {
            var sigId = new IdCombate(id.ronda() + 1, (id.posicion() + 1) / 2);
            var sig = todos.stream().filter(v -> v.combate().id().equals(sigId)).findFirst();
            var estado = sig.map(v -> v.combate().estado()).orElse(null);
            if (estado != Avance.Estado.WO && estado != Avance.Estado.VACIO) {
                return sig;
            }
            id = sigId;
        }
    }

    /** El combate de la siguiente ronda al que avanza el de {@code fila} (su ganador o el que espera por WO). */
    private Optional<Vista> siguiente(String evento, CombateRow fila) {
        var sigId = new IdCombate(fila.ronda() + 1, (fila.posicion() + 1) / 2);
        return llave(evento, fila.divisionId()).combates().stream()
                .filter(v -> v.combate().id().equals(sigId)).findFirst();
    }

    /** El combate, si es de un evento: lo valida antes de tocar nada. */
    private CombateRow combate(String evento, long combateId) {
        var fila = combates.find(combateId)
                .orElseThrow(() -> new IllegalArgumentException("el combate " + combateId + " no existe"));
        division(evento, fila.divisionId());
        return fila;
    }

    private DivisionRow division(String evento, long divisionId) {
        return divisiones.find(divisionId).filter(d -> d.funcionId().equals(evento))
                .orElseThrow(() -> new IllegalArgumentException("la división " + divisionId + " no es del evento"));
    }

    private FuncionRow funcion(String evento) {
        return funciones.find(evento)
                .orElseThrow(() -> new IllegalArgumentException("el evento " + evento + " no existe"));
    }

    private String nombre(Long inscritoId) {
        return peleadores.find(inscritoId).orElseThrow(() -> new IllegalStateException("inscrito desconocido")).nombre();
    }
}
