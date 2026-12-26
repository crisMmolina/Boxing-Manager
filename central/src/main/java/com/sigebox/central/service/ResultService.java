package com.sigebox.central.service;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DescuentoRepository;
import com.sigebox.central.db.DesempateRepository;
import com.sigebox.central.db.EventLog;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.ResultadoRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.db.TerminacionRepository;
import com.sigebox.central.export.ResultSheet;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.Ganador;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Resultado;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.model.Terminacion;
import com.sigebox.core.model.TipoDecision;
import com.sigebox.core.scoring.Desempate;
import com.sigebox.core.scoring.ResultCalculator;
import com.sigebox.core.torneo.ResultadoCombate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Fin de la pelea: cerrar cuando están todas las tarjetas finales (o hay terminación) y calcular el
 * resultado con {@link ResultCalculator} de {@code core}, con los descuentos vigentes.
 */
public final class ResultService {

    /** Lo que se difunde a los jueces; en la app es {@link JudgeHub}. */
    public interface Broadcaster {
        void fightEnded(String fightId, MotivoTerminacion reason);

        void fightClosed(String fightId);

        /** La central pidió el desempate: {@code TIEBREAK_REQUEST} a los jueces aprobados. */
        default void tiebreakRequested(String fightId) {
        }
    }

    private final Database db;
    private final Broadcaster broadcaster;
    private final PeleaRepository peleas;
    private final LugarJuezRepository lugares;
    private final RoundRepository rounds;
    private final TarjetaRoundRepository tarjetas;
    private final TarjetaFinalRepository finales;
    private final TerminacionRepository terminaciones;
    private final ResultadoRepository resultados;
    private final DescuentoRepository descuentos;
    private final DesempateRepository desempates;
    private final EventLog log;

    public ResultService(Database db, Broadcaster broadcaster) {
        this.db = db;
        this.broadcaster = broadcaster;
        this.peleas = new PeleaRepository(db);
        this.lugares = new LugarJuezRepository(db);
        this.rounds = new RoundRepository(db);
        this.tarjetas = new TarjetaRoundRepository(db);
        this.finales = new TarjetaFinalRepository(db);
        this.terminaciones = new TerminacionRepository(db);
        this.resultados = new ResultadoRepository(db);
        this.descuentos = new DescuentoRepository(db);
        this.desempates = new DesempateRepository(db);
        this.log = new EventLog(db);
    }

    public static ResultService forHub(Database db, JudgeHub hub) {
        return new ResultService(db, new Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
                hub.fightEnded(fightId, reason);
            }

            @Override
            public void fightClosed(String fightId) {
                hub.fightClosed(fightId);
            }

            @Override
            public void tiebreakRequested(String fightId) {
                hub.tiebreakRequested(fightId);
            }
        });
    }

    /**
     * Pelea completa: con todos los rounds cerrados pasa a {@code TERMINADA} y pide a los jueces
     * su tarjeta final. Lo normal es que {@link RoundService#closeRound} ya lo haya hecho al cerrar
     * el último round; entonces no hace nada.
     */
    public synchronized void endFight(String fightId) {
        var pelea = pelea(fightId);
        if (pelea.estado() == EstadoPelea.TERMINADA && endedByLastRound(fightId)) {
            return;
        }
        if (pelea.estado() != EstadoPelea.EN_CURSO) {
            throw new IllegalStateException("la pelea no está en curso");
        }
        long closed = rounds.byPelea(fightId).stream().filter(r -> r.estado() == EstadoRound.CERRADO).count();
        if (closed < pelea.rounds()) {
            throw new IllegalStateException("faltan rounds por cerrar (" + closed + " de " + pelea.rounds() + ")");
        }
        db.inTransaction(c -> {
            peleas.updateEstado(fightId, EstadoPelea.TERMINADA);
            log.append(fightId, "FIGHT_ENDED", "todos los rounds");
            return null;
        });
        broadcaster.fightEnded(fightId, null);
    }

    private boolean endedByLastRound(String fightId) {
        return log.byPelea(fightId).stream().anyMatch(e -> "FIGHT_ENDED".equals(e.tipo())
                && RoundService.ENDED_BY_LAST_ROUND.equals(e.detalle()));
    }

    /** Lugares que aún no mandan su tarjeta final (vacío si ya están todas). */
    public synchronized List<Integer> missingFinalCards(String fightId) {
        var pelea = pelea(fightId);
        var sent = finales.byPelea(fightId).stream().map(f -> f.juez()).collect(Collectors.toSet());
        var out = new ArrayList<Integer>();
        for (int seat = 1; seat <= pelea.jueces(); seat++) {
            if (!sent.contains(seat)) {
                out.add(seat);
            }
        }
        return out;
    }

    /**
     * Si ya se puede cerrar: pelea terminada y todas las tarjetas finales, o una terminación; y, si la suma total
     * empata, con ganador del desempate (spec 010).
     */
    public synchronized boolean canClose(String fightId) {
        return cardsReady(fightId) && (!requiereDesempate(fightId) || desempate(fightId).listo());
    }

    /** Pelea terminada y todas las tarjetas finales, o una terminación. */
    private boolean cardsReady(String fightId) {
        var pelea = pelea(fightId);
        return pelea.estado() == EstadoPelea.TERMINADA
                && (terminaciones.find(fightId).isPresent() || missingFinalCards(fightId).isEmpty());
    }

    /** {@code core} dice que la suma total empata; falso si aún no se puede calcular. */
    private boolean tieRequired(String fightId) {
        try {
            return Desempate.requerido(compute(fightId));
        } catch (IllegalArgumentException | IllegalStateException incompleta) {
            return false;
        }
    }

    /** Si la pelea ya terminó (cerrada o no): antes de esto no se muestran puntos (principio 3). */
    public synchronized boolean ended(String fightId) {
        var estado = pelea(fightId).estado();
        return estado == EstadoPelea.TERMINADA || estado == EstadoPelea.CERRADA;
    }

    /** Resultado calculado por {@code core} con lo guardado y los descuentos (no lo persiste). */
    public synchronized Resultado compute(String fightId) {
        var pelea = pelea(fightId);
        return ResultCalculator.calcular(pelea, lugares.byPelea(fightId), rounds.byPelea(fightId),
                tarjetas.byPelea(fightId), terminaciones.find(fightId).orElse(null), descuentos.byPelea(fightId));
    }

    /** Cierra la pelea: guarda el resultado, la pasa a {@code CERRADA} y avisa a los jueces. */
    public synchronized Resultado close(String fightId) {
        if (pelea(fightId).estado() == EstadoPelea.CERRADA) {
            return resultados.find(fightId).orElseThrow();
        }
        if (!cardsReady(fightId)) {
            throw new IllegalStateException("faltan tarjetas finales de los jueces " + missingFinalCards(fightId));
        }
        if (!canClose(fightId)) {
            throw new IllegalStateException("falta el ganador del desempate");
        }
        var resultado = compute(fightId);
        var veredicto = terminaciones.find(fightId).isEmpty() ? desempate(fightId) : null;
        db.inTransaction(c -> {
            resultados.save(resultado);
            peleas.updateEstado(fightId, EstadoPelea.CERRADA);
            log.append(fightId, "FIGHT_CLOSED",
                    headline(pelea(fightId), resultado, terminaciones.find(fightId), veredicto));
            return null;
        });
        broadcaster.fightClosed(fightId);
        return resultado;
    }

    // ---- desempate (spec 010, ADR 0006) ----

    /**
     * Si hay que pedir o resolver el desempate (spec 010): pelea terminada sin terminación, todas las tarjetas finales
     * y la suma de los totales de todos los jueces, con descuentos, empata según {@code core}. Una pelea con
     * terminación (KO, decisión técnica…) no pide desempate: la spec solo lo pide con todas las tarjetas finales.
     */
    public synchronized boolean requiereDesempate(String fightId) {
        return pelea(fightId).estado() == EstadoPelea.TERMINADA && terminaciones.find(fightId).isEmpty()
                && missingFinalCards(fightId).isEmpty() && tieRequired(fightId);
    }

    /** Si la central ya pidió el desempate de la pelea. */
    public synchronized boolean desempatePedido(String fightId) {
        return desempates.pedido(fightId);
    }

    /**
     * Pide el desempate: lo anota, lo deja en la bitácora y manda {@code TIEBREAK_REQUEST} a los jueces aprobados que
     * aún no eligieron (los desconectados lo ven en el {@code STATE} al volver). Pedirlo otra vez lo reenvía.
     *
     * @throws IllegalStateException si la pelea no terminó, faltan tarjetas finales o la suma total no empata
     */
    public synchronized void pedirDesempate(String fightId) {
        if (pelea(fightId).estado() != EstadoPelea.TERMINADA) {
            throw new IllegalStateException("la pelea no está terminada");
        }
        if (terminaciones.find(fightId).isPresent()) {
            throw new IllegalStateException("una pelea con terminación no pide desempate");
        }
        if (!missingFinalCards(fightId).isEmpty()) {
            throw new IllegalStateException("faltan tarjetas finales de los jueces " + missingFinalCards(fightId));
        }
        if (!Desempate.requerido(compute(fightId))) {
            throw new IllegalStateException("la suma total no empata: no hace falta desempate");
        }
        boolean otraVez = desempates.pedido(fightId);
        db.inTransaction(c -> {
            desempates.pedir(fightId, System.currentTimeMillis());
            log.append(fightId, "TIEBREAK_REQUESTED", otraVez ? "reenviado a los jueces" : "a los jueces aprobados");
            return null;
        });
        broadcaster.tiebreakRequested(fightId);
    }

    /**
     * Veredicto del desempate calculado por {@code core} con las elecciones guardadas y, si quedaron divididas, la
     * decisión de la central. Con {@code requerido() && listo()} el ganador de la pelea es {@code ganador()}.
     */
    public synchronized Desempate.Veredicto desempate(String fightId) {
        return Desempate.resolver(compute(fightId), desempates.byPelea(fightId),
                desempates.decisionCentral(fightId).orElse(null));
    }

    /**
     * Captura la elección de un juez que no puede contestar (teléfono perdido o sin batería): queda como
     * {@code CAPTURADA}, igual que una tarjeta desde papel, y en la bitácora.
     *
     * @throws IllegalArgumentException si el juez no es de la pelea
     * @throws IllegalStateException si el desempate no se pidió, la pelea no está terminada o el juez ya eligió
     */
    public synchronized void capturarDesempate(String fightId, int juez, Esquina esquina) {
        var pelea = pendingTiebreak(fightId);
        if (juez < 1 || juez > pelea.jueces()) {
            throw new IllegalArgumentException("el juez " + juez + " no es de la pelea");
        }
        if (esquina == null) {
            throw new IllegalArgumentException("falta la esquina");
        }
        if (desempates.find(fightId, juez).isPresent()) {
            throw new IllegalStateException("el juez " + juez + " ya eligió");
        }
        db.inTransaction(c -> {
            desempates.guardar(fightId, juez, esquina, true, null, System.currentTimeMillis());
            // Sin la esquina: nadie ve qué eligió cada juez mientras falten votos (principio 3).
            log.append(fightId, "TIEBREAK_CAPTURED", "lugar " + juez);
            return null;
        });
    }

    /**
     * La central decide el ganador cuando todos eligieron y quedaron divididos a la mitad (decisión 1 de cris); queda
     * en la bitácora.
     *
     * @throws IllegalStateException si el desempate no se pidió, ya se decidió o las elecciones no están divididas
     */
    public synchronized void decidirDesempate(String fightId, Esquina esquina) {
        var pelea = pendingTiebreak(fightId);
        if (esquina == null) {
            throw new IllegalArgumentException("falta la esquina");
        }
        if (desempates.decisionCentral(fightId).isPresent()) {
            throw new IllegalStateException("la central ya decidió el desempate");
        }
        if (!desempate(fightId).divididas()) {
            throw new IllegalStateException("la central solo decide con las elecciones divididas a la mitad");
        }
        db.inTransaction(c -> {
            desempates.decidir(fightId, esquina, System.currentTimeMillis());
            log.append(fightId, "TIEBREAK_DECIDED", "la central decide "
                    + corner(pelea, esquina == Esquina.ROJA ? Ganador.ROJA : Ganador.AZUL));
            return null;
        });
    }

    private Pelea pendingTiebreak(String fightId) {
        var pelea = pelea(fightId);
        if (!desempates.pedido(fightId)) {
            throw new IllegalStateException("no se ha pedido el desempate");
        }
        if (pelea.estado() != EstadoPelea.TERMINADA) {
            throw new IllegalStateException("la pelea no está terminada");
        }
        return pelea;
    }

    /**
     * Resultado de combate (ADR 0007) de una pelea en vivo ya cerrada: lo traduce {@link ResultadoCombate#desde} con
     * el mismo veredicto que usa {@link #close}. Vacío mientras la pelea no esté cerrada, y también si la pelea cerró
     * sin ganador (sin decisión, otro motivo): el combate queda listo para capturarse en papel.
     */
    public synchronized Optional<ResultadoCombate> resultadoDeCombate(String fightId) {
        if (pelea(fightId).estado() != EstadoPelea.CERRADA) {
            return Optional.empty();
        }
        var resultado = resultados.find(fightId).orElseThrow();
        var terminacion = terminaciones.find(fightId).orElse(null);
        if (sinGanadorParaLaLlave(resultado, terminacion)) {
            return Optional.empty();
        }
        // Con terminación y la suma empatada no hay desempate que resolver (la spec solo lo pide sin terminación):
        // el combate no tiene ganador que avance y queda listo para papel.
        if (terminacion != null && Desempate.requerido(resultado)) {
            return Optional.empty();
        }
        var veredicto = terminacion == null ? desempate(fightId) : null;
        // Un empate sin desempate listo no tiene ganador: queda listo para papel.
        if (resultado.ganador() == Ganador.EMPATE && (veredicto == null || !veredicto.listo())) {
            return Optional.empty();
        }
        return Optional.of(ResultadoCombate.desde(resultado, terminacion, veredicto));
    }

    /**
     * Sin decisión u otro motivo, o un resultado sin decisión: la llave no tiene ganador que avance. Un empate no
     * entra aquí: el desempate (spec 010) lo resuelve en {@link #resultadoDeCombate}.
     */
    private static boolean sinGanadorParaLaLlave(Resultado resultado, Terminacion terminacion) {
        boolean motivoSinGanador = terminacion != null
                && (terminacion.motivo() == MotivoTerminacion.SIN_DECISION
                || terminacion.motivo() == MotivoTerminacion.OTRO);
        return motivoSinGanador || resultado.ganador() == Ganador.SIN_DECISION;
    }

    /** Resultado guardado de una pelea cerrada. */
    public synchronized Optional<Resultado> stored(String fightId) {
        return resultados.find(fightId);
    }

    /**
     * Hoja para el paso Resultado: vacía mientras la pelea siga en curso o si aún falta la tarjeta de
     * algún round que cuenta.
     */
    public synchronized Optional<ResultSheet> scoreSheet(String fightId) {
        if (!ended(fightId)) {
            return Optional.empty();
        }
        try {
            return Optional.of(sheet(fightId));
        } catch (IllegalArgumentException | IllegalStateException incompleta) {
            return Optional.empty();
        }
    }

    /** Hoja para la pantalla de resultado y la exportación: los puntos ya llevan los descuentos. */
    public synchronized ResultSheet sheet(String fightId) {
        var pelea = pelea(fightId);
        var resultado = resultados.find(fightId).orElseGet(() -> compute(fightId));
        var terminacion = terminaciones.find(fightId);
        int lastCounted = terminacion.map(t -> t.round() - 1).orElse(pelea.rounds());
        var closed = rounds.byPelea(fightId).stream().filter(r -> r.estado() == EstadoRound.CERRADO)
                .map(Round::numero).collect(Collectors.toSet());
        Map<String, TarjetaRound> cards = tarjetas.byPelea(fightId).stream()
                .collect(Collectors.toMap(t -> t.juez() + "/" + t.round(), Function.identity()));
        var names = lugares.byPelea(fightId).stream().filter(l -> l.nombre() != null)
                .collect(Collectors.toMap(LugarJuez::numero, LugarJuez::nombre));
        var rows = new ArrayList<ResultSheet.JudgeRow>();
        for (var total : resultado.totales()) {
            var discounted = total.rounds().stream()
                    .collect(Collectors.toMap(Resultado.RoundJuez::round, Function.identity()));
            var cells = new ArrayList<ResultSheet.Cell>();
            for (int r = 1; r <= pelea.rounds(); r++) {
                var t = cards.get(total.juez() + "/" + r);
                boolean counts = r <= lastCounted && closed.contains(r);
                if (t == null || !counts) {
                    cells.add(new ResultSheet.Cell(r, null, null, null));
                    continue;
                }
                // Un resultado guardado antes de los descuentos no trae desglose: vale la tarjeta.
                var d = discounted.get(r);
                cells.add(new ResultSheet.Cell(r, d != null ? d.rojo() : t.rojo(), d != null ? d.azul() : t.azul(),
                        t.estado().name()));
            }
            var name = total.nombre() != null ? total.nombre() : names.get(total.juez());
            rows.add(new ResultSheet.JudgeRow(total.juez(), name, cells, total.rojo(), total.azul(),
                    winnerLabel(pelea, total.ganador())));
        }
        var veredicto = terminacion.isEmpty() ? veredicto(resultado, fightId) : null;
        var aplicados = resultado.totales().stream().flatMap(t -> t.descuentos().stream()).map(d -> d.id())
                .collect(Collectors.toSet());
        var sinContar = descuentos.byPelea(fightId).stream()
                .filter(d -> !d.anulado() && !aplicados.contains(d.id())).toList();
        return new ResultSheet(pelea, resultado, headline(pelea, resultado, terminacion, veredicto), rows,
                terminacion.orElse(null), veredicto, sinContar);
    }

    /** Veredicto del desempate para {@code resultado}; {@code null} si las elecciones no cuadran con él. */
    private Desempate.Veredicto veredicto(Resultado resultado, String fightId) {
        try {
            return Desempate.resolver(resultado, desempates.byPelea(fightId),
                    desempates.decisionCentral(fightId).orElse(null));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Como {@link #headline(Pelea, Resultado, Optional)}, pero con el desempate ya resuelto: "Gana Roja por desempate
     * 2–1" o "Gana Azul por desempate 2–2 · decidido por la central".
     */
    public static String headline(Pelea pelea, Resultado r, Optional<Terminacion> terminacion,
            Desempate.Veredicto desempate) {
        if (desempate == null || !desempate.requerido() || !desempate.listo()) {
            return headline(pelea, r, terminacion);
        }
        int favor = Math.max(desempate.votosRoja(), desempate.votosAzul());
        int contra = Math.min(desempate.votosRoja(), desempate.votosAzul());
        return "Gana " + corner(pelea, desempate.ganador()) + " por desempate " + favor + "–" + contra
                + (desempate.porCentral() ? " · decidido por la central" : "");
    }

    /** "Gana Roja por decisión dividida 2–1", "Empate", "Gana Azul por KO (round 3, 1:42)". */
    public static String headline(Pelea pelea, Resultado r, Optional<Terminacion> terminacion) {
        var t = terminacion.orElse(null);
        if (r.ganador() == Ganador.SIN_DECISION) {
            return "Sin decisión" + (t == null ? "" : " · " + motivo(t.motivo()));
        }
        if (t != null && t.motivo() != MotivoTerminacion.DECISION_TECNICA) {
            return "Gana " + corner(pelea, r.ganador()) + " por " + motivo(t.motivo())
                    + " (round " + t.round() + ", " + t.tiempo() + ")";
        }
        long rojo = r.totales().stream().filter(x -> x.ganador() == Ganador.ROJA).count();
        long azul = r.totales().stream().filter(x -> x.ganador() == Ganador.AZUL).count();
        var prefix = t != null ? "decisión técnica " : "decisión ";
        if (r.ganador() == Ganador.EMPATE) {
            return "Empate" + (r.tipo() == TipoDecision.DIVIDIDA ? " dividido " + rojo + "–" + azul : "");
        }
        long favor = Math.max(rojo, azul);
        long contra = Math.min(rojo, azul);
        return "Gana " + corner(pelea, r.ganador()) + " por " + prefix + tipo(r.tipo()) + " " + favor + "–" + contra;
    }

    private static String motivo(MotivoTerminacion m) {
        return switch (m) {
            case KO -> "KO";
            case KOT -> "KO técnico";
            case MEDICO -> "detención médica";
            case ABANDONO -> "abandono";
            case DESCALIFICACION -> "descalificación";
            case DECISION_TECNICA -> "decisión técnica";
            case SIN_DECISION -> "sin decisión";
            case OTRO -> "otro motivo";
        };
    }

    private static String tipo(TipoDecision t) {
        if (t == null) {
            return "";
        }
        return switch (t) {
            case UNANIME -> "unánime";
            case MAYORITARIA -> "mayoritaria";
            case DIVIDIDA -> "dividida";
        };
    }

    private static String corner(Pelea pelea, Ganador g) {
        return g == Ganador.ROJA ? pelea.esquinaRoja() : pelea.esquinaAzul();
    }

    private static String winnerLabel(Pelea pelea, Ganador g) {
        return switch (g) {
            case ROJA, AZUL -> corner(pelea, g);
            case EMPATE -> "Empate";
            case SIN_DECISION -> "Sin decisión";
        };
    }

    private Pelea pelea(String fightId) {
        return peleas.find(fightId).orElseThrow(() -> new IllegalArgumentException("pelea desconocida"));
    }
}
