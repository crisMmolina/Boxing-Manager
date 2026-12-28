package com.sigebox.central.service;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.DivisionRepository;
import com.sigebox.central.service.SesionService.Esquina;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.ResultadoCombate;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Las peleas del evento (spec 012 §A, ADR 0008 §2): <b>la única lista</b> de «la pelea N», «la siguiente pelea» y
 * «N de M» para toda pantalla, reporte y bitácora. Es una lectura, no una tabla: junta los combates de todas las
 * divisiones en el orden de las sesiones y con el número que ya les da {@link SesionService}; no calcula resultados
 * (eso es de {@code core}) ni guarda nada propio.
 *
 * <p>Lista, en este orden: las peleas de cada sesión (las que ya tienen sus dos esquinas, con su número) y, al final
 * de la misma sesión, los combates que todavía esperan a una esquina ({@link Estado#POR_DEFINIR}, sin número: un
 * combate recibe su número cuando se vuelve pelea). Contarlos en el total evita que «N de M» crezca a media velada
 * y que el Reporte se ofrezca con finales sin pelear.
 *
 * <p><b>Rapidez.</b> La barra lateral la lee en cada cambio de pantalla (< 50 ms con 300 divisiones, spec 012
 * §Non-functional). Armarla desde cero cuesta más (recorre cada llave), así que se recuerda la última lista de cada
 * evento junto con la {@link Huella} de la base, que cambia con lo que escribe la conexión de la central y con lo que
 * escribe otra (una restauración): mientras nadie escriba, la lectura es la misma lista; al primer cambio (de
 * cualquiera, incluidos los de la propia lectura, que son idempotentes) se rehace. La huella se toma <i>antes</i> de armar, así que una escritura
 * que se cuele a medias solo fuerza una lectura de más, nunca una lista vieja.
 *
 * <p><b>Evento anterior</b> (sin divisiones): devuelve su cartelera a mano, con su orden como número.
 */
public final class PeleasDelEvento {

    /** Cómo va una pelea del evento. {@code SALTADA} solo sale en un evento anterior (cartelera a mano). */
    public enum Estado { POR_PELEAR, POR_DEFINIR, EN_VIVO, RESULTADO_EN_VIVO, RESULTADO_PAPEL, SALTADA }

    /**
     * Una pelea del evento.
     *
     * @param numero el número de pelea del evento (el de Sesiones); 0 mientras está {@link Estado#POR_DEFINIR}
     * @param sesion la sesión; 0 en un evento anterior
     * @param combateId el id del combate; {@code null} en un evento anterior
     * @param division su división; {@code null} en un evento anterior
     * @param roja la esquina roja, o {@code null} si todavía no se sabe (en un evento anterior, sin inscrito: id 0)
     * @param azul la esquina azul, o {@code null} si todavía no se sabe
     * @param peleaId la pelea de SIGEBOX, si la tiene
     * @param resultado el resultado vigente de un combate (nunca mientras la pelea está en vivo), o {@code null}
     */
    public record PeleaDelEvento(int numero, int sesion, Long combateId, TorneoService.Division division,
            Esquina roja, Esquina azul, Estado estado, String peleaId, ResultadoCombate resultado) {

        /** {@code true} si ya es pelea y tiene número. */
        public boolean conNumero() {
            return numero > 0;
        }

        /** {@code true} si ya no falta nada por hacer en ella: tiene resultado o se saltó. */
        public boolean resuelta() {
            return estado == Estado.RESULTADO_EN_VIVO || estado == Estado.RESULTADO_PAPEL || estado == Estado.SALTADA;
        }
    }

    /**
     * El avance «N de M»: la pelea en curso o la siguiente por pelear, y el total de peleas del evento. Con todas
     * resueltas, {@code [total, total]}; sin peleas, {@code [0, 0]}.
     */
    public record Progreso(int actual, int total) {

        /** «N de M». */
        public String texto() {
            return actual + " de " + total;
        }
    }

    private final Database db;
    private final TorneoService torneo;
    private final CombateService combates;
    private final SesionService sesiones;
    private final FuncionService funciones;
    private final CombateRepository filas;
    private final Map<String, Recuerdo> recuerdos = new HashMap<>();

    /** La lista armada de un evento y la huella de la base antes de armarla. */
    private record Recuerdo(Huella huella, List<PeleaDelEvento> peleas) {}

    public PeleasDelEvento(Database db, TorneoService torneo, CombateService combates, SesionService sesiones,
            FuncionService funciones) {
        this.db = db;
        this.torneo = torneo;
        this.combates = combates;
        this.sesiones = sesiones;
        this.funciones = funciones;
        this.filas = new CombateRepository(db);
    }

    /**
     * Las peleas del evento en el orden de las sesiones. Pide las sesiones a {@link SesionService}, que guarda su
     * propuesta, así que un combate que se volvió pelea ya entra con su número.
     *
     * @throws IllegalArgumentException si el evento no existe
     */
    public synchronized List<PeleaDelEvento> peleas(String evento) {
        var huella = huella();
        var recuerdo = recuerdos.get(evento);
        if (recuerdo != null && recuerdo.huella().equals(huella)) {
            return recuerdo.peleas();
        }
        var armada = armar(evento);
        recuerdos.put(evento, new Recuerdo(huella, armada));
        return armada;
    }

    /**
     * Cambia con cualquier escritura en la base: {@code total_changes()} cuenta lo de la conexión de la central y
     * {@code data_version} cambia cuando escribe otra, que es como entra «Restaurar respaldo» (DSK-151).
     */
    private record Huella(long propias, long ajenas) {}

    private Huella huella() {
        return db.inTransaction(c -> new Huella(numero(c, "SELECT total_changes()"), numero(c, "PRAGMA data_version")));
    }

    private static long numero(Connection c, String sql) throws SQLException {
        try (var st = c.createStatement(); var rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getLong(1) : -1L;
        }
    }

    private List<PeleaDelEvento> armar(String evento) {
        var divisiones = torneo.divisiones(evento);
        if (divisiones.isEmpty()) {
            return cartelera(evento);
        }
        var porDefinir = porDefinir(evento, divisiones);
        var out = new ArrayList<PeleaDelEvento>();
        for (var sesion : sesiones.sesiones(evento)) {
            for (var p : sesion.peleas()) {
                out.add(new PeleaDelEvento(p.numero(), p.sesion(), p.combateId(), p.division(), p.roja(), p.azul(),
                        estado(p), p.peleaId(), p.resultado()));
            }
            var esperan = porDefinir.remove(sesion.numero());
            if (esperan != null) {
                out.addAll(esperan);
            }
        }
        porDefinir.values().forEach(out::addAll); // una ronda sin sesión todavía: al final, en orden
        return List.copyOf(out);
    }

    /**
     * La siguiente pelea: la primera, en el orden del evento, sin resultado, sin pelea en vivo y con sus dos
     * esquinas.
     */
    public synchronized Optional<PeleaDelEvento> siguiente(String evento) {
        return peleas(evento).stream()
                .filter(p -> p.estado() == Estado.POR_PELEAR && p.peleaId() == null && p.roja() != null
                        && p.azul() != null)
                .findFirst();
    }

    /**
     * Los combates por pelear del evento, en el orden de las sesiones (DSK-131): solo los del torneo, sin cerrar, sin
     * pelea y con sus dos esquinas. Ni la final que espera a un ganador, ni un descanso, ni un combate ya peleado.
     */
    public synchronized List<PeleaDelEvento> porPelear(String evento) {
        return peleas(evento).stream().filter(PeleasDelEvento::porPelearAhora).toList();
    }

    /** La regla de {@link #porPelear}: un combate del torneo que todavía puede pelearse. */
    private static boolean porPelearAhora(PeleaDelEvento p) {
        return p.combateId() != null && p.estado() == Estado.POR_PELEAR && p.peleaId() == null && p.roja() != null
                && p.azul() != null;
    }

    /**
     * La división de la pelea en vivo más reciente del evento, la que los jueces siguen (DSK-131: si la nueva es de
     * otra, hay que avisar antes). Vacía si el evento todavía no ha peleado en vivo. Mismo orden que
     * {@code CombateService}: la pelea más nueva por {@code created_ms} y luego por {@code rowid}.
     */
    public synchronized Optional<TorneoService.Division> divisionDeLaPeleaEnVivoAnterior(String evento) {
        var id = db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    SELECT d.id
                    FROM combate c
                    JOIN division d ON d.id = c.division_id
                    JOIN fight f ON f.id = c.fight_id
                    WHERE d.funcion_id = ? AND c.fight_id IS NOT NULL
                    ORDER BY f.created_ms DESC, f.rowid DESC
                    LIMIT 1
                    """)) {
                ps.setString(1, evento);
                try (var rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(rs.getLong(1)) : Optional.<Long>empty();
                }
            }
        });
        return id.flatMap(d -> torneo.divisiones(evento).stream().filter(x -> x.id() == d).findFirst());
    }

    /** {@code true} si hay una pelea sin cerrar en la central. */
    public boolean hayPeleaSinCerrar() {
        return sesiones.hayPeleaEnVivo();
    }

    /** El avance «N de M» del evento (ver {@link Progreso}). */
    public synchronized Progreso progreso(String evento) {
        var lista = peleas(evento);
        int total = lista.size();
        if (total == 0) {
            return new Progreso(0, 0);
        }
        for (var estado : List.of(Estado.EN_VIVO, Estado.POR_PELEAR)) {
            for (int i = 0; i < total; i++) {
                if (lista.get(i).estado() == estado) {
                    return new Progreso(posicion(lista.get(i), i), total);
                }
            }
        }
        long resueltas = lista.stream().filter(PeleaDelEvento::resuelta).count();
        return new Progreso((int) Math.min(total, resueltas + 1), total); // solo faltan finales por definir
    }

    /** {@code true} si el evento tiene peleas y todas ya tienen resultado (o se saltaron): ya hay Reporte. */
    public synchronized boolean resueltas(String evento) {
        var lista = peleas(evento);
        return !lista.isEmpty() && lista.stream().allMatch(PeleaDelEvento::resuelta);
    }

    /**
     * El número de pelea del evento de una pelea en vivo ligada a un combate. Vacío si la pelea no es de ningún
     * combate (una pelea suelta, de la cartelera de un evento anterior o que no existe).
     */
    public synchronized Optional<Integer> numero(String peleaId) {
        if (peleaId == null) {
            return Optional.empty();
        }
        var fila = filas.findByPelea(peleaId).orElse(null);
        if (fila == null) {
            return Optional.empty();
        }
        if (fila.numero() != null) {
            return Optional.of(fila.numero());
        }
        // Aún sin número guardado: lo pide a la lista, que lo calcula.
        return new DivisionRepository(db).find(fila.divisionId()).flatMap(d -> numero(d.funcionId(), peleaId));
    }

    /**
     * El número de pelea de {@code peleaId} dentro de las peleas del evento: sirve también para un evento anterior
     * (su orden en la cartelera). Vacío si la pelea no es del evento.
     */
    public synchronized Optional<Integer> numero(String evento, String peleaId) {
        if (peleaId == null) {
            return Optional.empty();
        }
        return peleas(evento).stream().filter(p -> peleaId.equals(p.peleaId())).findFirst()
                .filter(PeleaDelEvento::conNumero).map(PeleaDelEvento::numero);
    }

    // ---------------------------------------------------------------- partes

    private static int posicion(PeleaDelEvento p, int indice) {
        return p.conNumero() ? p.numero() : indice + 1;
    }

    private static Estado estado(SesionService.PeleaSesion p) {
        if (p.enVivo()) {
            return Estado.EN_VIVO;
        }
        if (p.conResultado()) {
            return p.papel() ? Estado.RESULTADO_PAPEL : Estado.RESULTADO_EN_VIVO;
        }
        // Una pelea ya creada sin resultado (cerró sin ganador que avance, o se anuló): no se vuelve a pelear.
        return p.peleaId() != null ? Estado.EN_VIVO : Estado.POR_PELEAR;
    }

    /** Los combates que esperan a una esquina, por sesión (la ronda), en el orden de las divisiones. */
    private Map<Integer, List<PeleaDelEvento>> porDefinir(String evento, List<TorneoService.Division> divisiones) {
        var out = new TreeMap<Integer, List<PeleaDelEvento>>();
        Map<Long, Esquina> nombres = null;
        for (var d : divisiones) {
            for (var v : combates.llave(evento, d.id()).combates()) {
                var c = v.combate();
                if (c.estado() != Avance.Estado.PENDIENTE) {
                    continue;
                }
                if (nombres == null) {
                    nombres = new HashMap<>();
                    for (var i : torneo.inscritos(evento)) {
                        nombres.put(i.id(), new Esquina(i.id(), i.nombre(), i.club()));
                    }
                }
                out.computeIfAbsent(c.id().ronda(), k -> new ArrayList<>()).add(new PeleaDelEvento(0,
                        c.id().ronda(), v.id(), d, c.roja() == null ? null : nombres.get(c.roja()),
                        c.azul() == null ? null : nombres.get(c.azul()), Estado.POR_DEFINIR, null, null));
            }
        }
        return out;
    }

    private List<PeleaDelEvento> cartelera(String evento) {
        var out = new ArrayList<PeleaDelEvento>();
        for (var f : funciones.cartelera(evento)) {
            var estado = switch (f.estado()) {
                case PROGRAMADA -> Estado.POR_PELEAR;
                case EN_CURSO -> Estado.EN_VIVO;
                case CERRADA -> Estado.RESULTADO_EN_VIVO;
                case SALTADA -> Estado.SALTADA;
            };
            out.add(new PeleaDelEvento(f.orden(), 0, null, null, new Esquina(0, f.roja(), null),
                    new Esquina(0, f.azul(), null), estado, f.peleaId(), null));
        }
        return List.copyOf(out);
    }
}
