package com.sigebox.central.ui.log;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DivisionRepository;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.EventoBitacora;
import com.sigebox.core.model.MotivoTerminacion;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Consultas de la vista de bitácora (spec 012 §F): <b>la bitácora del evento abierto</b>, el más reciente. Junta lo
 * de sus peleas ({@code event_log}) y lo del torneo ({@code funcion_log}) por hora, lo más reciente primero, y nombra
 * cada pelea con el número del evento que da {@link PeleasDelEvento}. Se filtra por pelea, por división y por tipo;
 * un filtro {@code null} no filtra y {@link #GLOBAL} pide lo que no es de ninguna pelea (el torneo). El resultado
 * de papel y su anulación se escriben en {@code funcion_log}, pero son de una pelea y salen como tal (DSK-111). En las
 * filas que ya nombran la pelea, el detalle no repite el id del combate: en pantalla hay un solo número.
 *
 * <p>Sin un evento abierto (nada creado todavía) se ve la bitácora completa, como antes: arranque, términos y
 * peleas sueltas.
 */
public final class LogQuery {

    /** Filtro de pelea para los eventos globales. */
    public static final String GLOBAL = "(sin pelea)";

    public static final int DEFAULT_LIMIT = 500;

    private static final Pattern DIVISION = Pattern.compile("divisi[oó]n (\\d+)");
    private static final Pattern COMBATE = Pattern.compile("combate (\\d+)");
    private static final Set<String> DE_PAPEL = Set.of("RESULTADO_PAPEL", "RESULTADO_ANULADO");
    private static final Pattern COMBATE_AL_INICIO = Pattern.compile("^combate \\d+ · ");

    private final Database db;
    private final Supplier<Optional<String>> evento;
    private PeleasDelEvento peleas;

    /** La bitácora del evento más reciente; las peleas del evento se arman al primer uso. */
    public LogQuery(Database db) {
        this(db, new FuncionQuery(db)::latest, null);
    }

    /**
     * @param evento cuál es el evento abierto (vacío: sin evento, se ve todo)
     * @param peleas las peleas del evento; {@code null} arma las propias
     */
    public LogQuery(Database db, Supplier<Optional<String>> evento, PeleasDelEvento peleas) {
        this.db = db;
        this.evento = evento;
        this.peleas = peleas;
    }

    /** Lo que se pide a la bitácora; cada campo {@code null} no filtra. {@code pelea} puede ser {@link #GLOBAL}. */
    public record Filtro(String pelea, Long division, String tipo) {
    }

    /** Una división del evento para el filtro: su id y su título («Femenil · Sub 15 · 54 kg»). */
    public record Division(long id, String titulo) {
    }

    /** Como {@link #find(Filtro, int)} sin filtrar por división. */
    public List<EventoBitacora> find(String fightId, String type, int limit) {
        return find(new Filtro(fightId, null, type), limit);
    }

    /** El evento abierto, si hay uno: el más reciente. */
    public Optional<String> evento() {
        return evento.get();
    }

    /**
     * Lo del evento abierto que cumple {@code filtro}, lo más reciente primero. Sin evento abierto, todo el
     * {@code event_log} (la división no filtra nada: no hay divisiones).
     */
    public List<EventoBitacora> find(Filtro filtro, int limit) {
        var abierto = evento();
        if (abierto.isEmpty()) {
            return todo(filtro.pelea(), filtro.tipo(), limit);
        }
        return filas(abierto.get()).stream()
                .filter(f -> filtro.pelea() == null
                        || (GLOBAL.equals(filtro.pelea()) ? f.evento().peleaId() == null
                                : filtro.pelea().equals(f.evento().peleaId())))
                .filter(f -> filtro.division() == null || f.divisiones().contains(filtro.division()))
                .filter(f -> filtro.tipo() == null || filtro.tipo().equals(f.evento().tipo()))
                .limit(Math.max(1, limit))
                .map(Fila::evento)
                .toList();
    }

    /** Sin evento abierto: el {@code event_log} completo. */
    private List<EventoBitacora> todo(String fightId, String type, int limit) {
        var sql = new StringBuilder("SELECT fight_id, type, detail, time_ms FROM event_log WHERE 1 = 1");
        var params = new ArrayList<String>();
        if (GLOBAL.equals(fightId)) {
            sql.append(" AND fight_id IS NULL");
        } else if (fightId != null) {
            sql.append(" AND fight_id = ?");
            params.add(fightId);
        }
        if (type != null) {
            sql.append(" AND type = ?");
            params.add(type);
        }
        sql.append(" ORDER BY id DESC LIMIT ?");
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement(sql.toString())) {
                int i = 1;
                for (var p : params) {
                    ps.setString(i++, p);
                }
                ps.setInt(i, Math.max(1, limit));
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<EventoBitacora>();
                    while (rs.next()) {
                        out.add(new EventoBitacora(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4)));
                    }
                    return out;
                }
            }
        });
    }

    /**
     * Nombre visible de cada pelea (spec 005: el id interno no se muestra): «Pelea N · Roja vs Azul» con el número
     * del evento abierto, que sale de {@link PeleasDelEvento}.
     */
    public Map<String, String> nombres() {
        var out = nombresBase();
        var abierto = evento();
        if (abierto.isPresent()) {
            for (var p : peleasDelEvento().peleas(abierto.get())) {
                if (clave(p) != null && p.conNumero() && p.roja() != null && p.azul() != null) {
                    out.put(clave(p), "Pelea " + p.numero() + SEP + p.roja().nombre() + " vs " + p.azul().nombre());
                }
            }
        }
        return out;
    }

    /** Las esquinas de cada pelea y, si está en una cartelera, su posición: lo único que sabe la base sin el evento. */
    private Map<String, String> nombresBase() {
        return db.inTransaction(c -> {
            var out = new java.util.HashMap<String, String>();
            try (var st = c.createStatement();
                    var rs = st.executeQuery("""
                            SELECT f.id, c.position, f.red_corner, f.blue_corner
                            FROM fight f LEFT JOIN funcion_card c ON c.fight_id = f.id""")) {
                while (rs.next()) {
                    var esquinas = rs.getString(3) + " vs " + rs.getString(4);
                    int position = rs.getInt(2);
                    out.put(rs.getString(1), rs.wasNull() ? esquinas : "Pelea " + position + " · " + esquinas);
                }
            }
            return out;
        });
    }

    /** El nombre visible de {@code fightId} (o {@link #GLOBAL}); nunca el id interno. */
    public static String nombre(java.util.Map<String, String> nombres, String fightId) {
        if (fightId == null || GLOBAL.equals(fightId)) {
            return GLOBAL;
        }
        return nombres.getOrDefault(fightId, "Pelea sin nombre");
    }

    /**
     * Peleas con eventos, más {@link #GLOBAL} si hay eventos sin pelea. Las del evento abierto van en el orden del
     * evento (por su número); sin evento abierto, por id.
     */
    public List<String> fights() {
        var abierto = evento();
        if (abierto.isEmpty()) {
            return todasLasPeleas();
        }
        var filas = filas(abierto.get());
        var numeros = numeros(abierto.get());
        var ids = new LinkedHashSet<String>();
        filas.stream().map(f -> f.evento().peleaId()).filter(id -> id != null).forEach(ids::add);
        var out = new ArrayList<String>();
        if (filas.stream().anyMatch(f -> f.evento().peleaId() == null)) {
            out.add(GLOBAL);
        }
        ids.stream().sorted(Comparator.<String>comparingInt(id -> numeros.getOrDefault(id, Integer.MAX_VALUE))
                .thenComparing(Comparator.naturalOrder())).forEach(out::add);
        return out;
    }

    private List<String> todasLasPeleas() {
        return db.inTransaction(c -> {
            var out = new ArrayList<String>();
            try (var st = c.createStatement();
                    var rs = st.executeQuery("SELECT DISTINCT fight_id FROM event_log ORDER BY fight_id")) {
                while (rs.next()) {
                    var f = rs.getString(1);
                    out.add(f == null ? GLOBAL : f);
                }
            }
            return out;
        });
    }

    /** Los tipos que hay en la bitácora del evento abierto (o en toda, sin evento), por código. */
    public List<String> types() {
        var abierto = evento();
        if (abierto.isEmpty()) {
            return todosLosTipos();
        }
        return filas(abierto.get()).stream().map(f -> f.evento().tipo()).distinct().sorted().toList();
    }

    private List<String> todosLosTipos() {
        return db.inTransaction(c -> {
            var out = new ArrayList<String>();
            try (var st = c.createStatement();
                    var rs = st.executeQuery("SELECT DISTINCT type FROM event_log ORDER BY type")) {
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
            }
            return out;
        });
    }

    // ---------------------------------------------------------------- el evento abierto

    private static final String SEP = " · ";

    /** Una fila de la bitácora del evento, con las divisiones a las que toca (para filtrar). */
    private record Fila(EventoBitacora evento, Set<Long> divisiones) {
    }

    /** Las divisiones del evento abierto, en su orden; vacío sin evento abierto. */
    public List<Division> divisiones() {
        var abierto = evento();
        if (abierto.isEmpty()) {
            return List.of();
        }
        var out = new ArrayList<Division>();
        for (var d : new DivisionRepository(db).byFuncion(abierto.get())) {
            out.add(new Division(d.id(), TorneoQuery.titulo(new TorneoService.Division(d.id(), d.rama(),
                    d.categoria(), d.peso(), d.nombre(), d.orden(), 0, false))));
        }
        return out;
    }

    /** El número de pelea del evento de cada pelea con número. */
    private Map<String, Integer> numeros(String evento) {
        var out = new HashMap<String, Integer>();
        for (var p : peleasDelEvento().peleas(evento)) {
            if (clave(p) != null && p.conNumero()) {
                out.put(clave(p), p.numero());
            }
        }
        return out;
    }

    /**
     * Con qué nombra la bitácora una pelea: el id de su pelea en vivo o, si el combate no tiene, una clave propia
     * (cerrada con «:» para que no aparezca dentro de un detalle). {@code null} si no es ni pelea ni combate.
     */
    private static String clave(PeleasDelEvento.PeleaDelEvento p) {
        if (p.peleaId() != null) {
            return p.peleaId();
        }
        return p.combateId() == null ? null : "combate:" + p.combateId() + ":";
    }

    /** La pelea del combate que nombra un detalle («combate 12 · …»), o {@code null} si todavía no tiene número. */
    private static String peleaDelCombate(String detalle, Map<Long, String> claves) {
        if (detalle == null) {
            return null;
        }
        var c = COMBATE.matcher(detalle);
        return c.find() ? claves.get(Long.parseLong(c.group(1))) : null;
    }

    /**
     * Las peleas del evento. Se arman una sola vez, con los mismos servicios de la central; {@link PeleasDelEvento}
     * recuerda su lista mientras la base no cambie. Si quien creó esta consulta pasó las suyas, se usan esas.
     */
    private synchronized PeleasDelEvento peleasDelEvento() {
        if (peleas == null) {
            var torneo = new TorneoService(db);
            var fights = new FightService(db, new SeatTokens(), () -> LocalDate.now());
            var resultados = new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            var combates = new CombateService(db, torneo, fights, resultados);
            peleas = new PeleasDelEvento(db, torneo, combates, new SesionService(db, torneo, combates),
                    new FuncionService(db, fights));
        }
        return peleas;
    }

    /** Todo lo del evento: {@code event_log} de sus peleas y {@code funcion_log}, lo más reciente primero. */
    private List<Fila> filas(String evento) {
        // Antes de abrir la transacción: armar la lista toma sus propios cerrojos.
        var claves = new HashMap<Long, String>();
        for (var p : peleasDelEvento().peleas(evento)) {
            if (p.combateId() != null && p.conNumero()) {
                claves.put(p.combateId(), clave(p));
            }
        }
        return db.inTransaction(c -> {
            var divisionDePelea = new HashMap<String, Long>();
            var divisionDeCombate = new HashMap<Long, Long>();
            try (var ps = c.prepareStatement("""
                    SELECT c.id, c.fight_id, c.division_id
                    FROM combate c JOIN division d ON d.id = c.division_id WHERE d.funcion_id = ?""")) {
                ps.setString(1, evento);
                try (var rs = ps.executeQuery()) {
                    while (rs.next()) {
                        divisionDeCombate.put(rs.getLong(1), rs.getLong(3));
                        if (rs.getString(2) != null) {
                            divisionDePelea.put(rs.getString(2), rs.getLong(3));
                        }
                    }
                }
            }
            // Cada fila lleva su hora y de qué tabla viene, para ordenar: a la misma hora, lo último escrito primero.
            record Cruda(EventoBitacora evento, Set<Long> divisiones, long id, int tabla) {
            }
            var crudas = new ArrayList<Cruda>();
            try (var ps = c.prepareStatement("""
                    SELECT id, fight_id, type, detail, time_ms FROM event_log
                    WHERE fight_id IN (
                        SELECT fight_id FROM funcion_card WHERE funcion_id = ? AND fight_id IS NOT NULL
                        UNION
                        SELECT c.fight_id FROM combate c JOIN division d ON d.id = c.division_id
                        WHERE d.funcion_id = ? AND c.fight_id IS NOT NULL)""")) {
                ps.setString(1, evento);
                ps.setString(2, evento);
                try (var rs = ps.executeQuery()) {
                    while (rs.next()) {
                        var pelea = rs.getString(2);
                        var division = divisionDePelea.get(pelea);
                        crudas.add(new Cruda(new EventoBitacora(pelea, rs.getString(3), rs.getString(4),
                                rs.getLong(5)), division == null ? Set.of() : Set.of(division), rs.getLong(1), 0));
                    }
                }
            }
            try (var ps = c.prepareStatement(
                    "SELECT id, type, detail, time_ms FROM funcion_log WHERE funcion_id = ?")) {
                ps.setString(1, evento);
                try (var rs = ps.executeQuery()) {
                    while (rs.next()) {
                        var tipo = rs.getString(2);
                        var detalle = rs.getString(3);
                        var clave = peleaDelCombate(detalle, claves);
                        var pelea = DE_PAPEL.contains(tipo) ? clave : null;
                        // Solo lo que se muestra; la división se sigue sacando del detalle guardado. «En vivo» nombra
                        // la pelea en su propio detalle.
                        var visible = clave != null && (pelea != null || "COMBATE_EN_VIVO".equals(tipo))
                                ? COMBATE_AL_INICIO.matcher(detalle).replaceFirst("") : detalle;
                        crudas.add(new Cruda(new EventoBitacora(pelea, tipo, visible, rs.getLong(4)),
                                divisionesDe(detalle, divisionDeCombate), rs.getLong(1), 1));
                    }
                }
            }
            crudas.sort(Comparator.<Cruda>comparingLong(f -> f.evento().horaMs()).reversed()
                    .thenComparing(Comparator.<Cruda>comparingInt(Cruda::tabla).reversed())
                    .thenComparing(Comparator.<Cruda>comparingLong(Cruda::id).reversed()));
            var out = new ArrayList<Fila>(crudas.size());
            crudas.forEach(f -> out.add(new Fila(f.evento(), f.divisiones())));
            return out;
        });
    }

    /** Las divisiones que nombra un detalle del torneo: «división 3» o «combate 12» (de la división de ese combate). */
    private static Set<Long> divisionesDe(String detalle, Map<Long, Long> divisionDeCombate) {
        var out = new HashSet<Long>();
        if (detalle == null) {
            return out;
        }
        var d = DIVISION.matcher(detalle);
        while (d.find()) {
            out.add(Long.parseLong(d.group(1)));
        }
        var c = COMBATE.matcher(detalle);
        while (c.find()) {
            var division = divisionDeCombate.get(Long.parseLong(c.group(1)));
            if (division != null) {
                out.add(division);
            }
        }
        return out;
    }
}
