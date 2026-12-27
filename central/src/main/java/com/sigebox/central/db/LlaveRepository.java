package com.sigebox.central.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Tablas {@code llave}, {@code llave_lugar} y {@code sorteo_log} (V5, spec 011 §C): la llave de una división, su
 * acomodo vigente y cada sorteo con su semilla. La forma de la llave y el sorteo los decide {@code core}; aquí solo
 * se guardan. El avance no se guarda (ADR 0007).
 */
public final class LlaveRepository {

    /** Llave de la división; {@code semilla} nula = sin sortear todavía. */
    public record LlaveRow(long divisionId, int tamano, Long semilla, int numeroSorteo, boolean bloqueada,
            Long bloqueadaMs, String motivoBloqueo) {}

    /**
     * Qué inscrito ocupa un lugar de la llave. Como sale del sorteo, {@code lugar} va de 1 a N seguidos y la forma es
     * la de {@code Llave.para(N)}. Si después se quitó o agregó a alguien (spec 011 §C), todas las filas de la división
     * guardan su asiento como {@code tamano + asiento} ({@link #guardarAsientos}): así nadie cambia de cruce.
     */
    public record LugarRow(int lugar, long peleadorId) {}

    /** Un sorteo hecho: su número (1, 2, ...) y su semilla. */
    public record SorteoRow(int numero, long semilla, long timeMs) {}

    private final Database db;

    public LlaveRepository(Database db) {
        this.db = db;
    }

    /** Crea la llave de la división o le cambia el tamaño (sin tocar sorteo ni bloqueo). */
    public void guardar(long divisionId, int tamano) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    INSERT INTO llave (division_id, tamano) VALUES (?, ?)
                    ON CONFLICT (division_id) DO UPDATE SET tamano = excluded.tamano
                    """)) {
                ps.setLong(1, divisionId);
                ps.setInt(2, tamano);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public Optional<LlaveRow> find(long divisionId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT * FROM llave WHERE division_id = ?")) {
                ps.setLong(1, divisionId);
                try (var rs = ps.executeQuery()) {
                    return rs.next()
                            ? Optional.of(new LlaveRow(rs.getLong("division_id"), rs.getInt("tamano"),
                                    Sql.getLong(rs, "semilla"), rs.getInt("numero_sorteo"), rs.getInt("bloqueada") != 0,
                                    Sql.getLong(rs, "bloqueada_ms"), rs.getString("motivo_bloqueo")))
                            : Optional.<LlaveRow>empty();
                }
            }
        });
    }

    /**
     * Guarda un sorteo en una transacción: sube el número de sorteo, deja la semilla, reemplaza el acomodo y lo
     * anota en {@code sorteo_log}. Devuelve el número del sorteo (1 el primero).
     */
    public int registrarSorteo(long divisionId, long semilla, List<LugarRow> acomodo, long timeMs) {
        return db.inTransaction(c -> {
            int numero;
            try (var ps = c.prepareStatement("""
                    UPDATE llave SET numero_sorteo = numero_sorteo + 1, semilla = ? WHERE division_id = ?
                    RETURNING numero_sorteo
                    """)) {
                ps.setLong(1, semilla);
                ps.setLong(2, divisionId);
                try (var rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new SQLException("no hay llave para la división " + divisionId);
                    }
                    numero = rs.getInt(1);
                }
            }
            try (var ps = c.prepareStatement(
                    "INSERT INTO sorteo_log (division_id, numero, semilla, time_ms) VALUES (?, ?, ?, ?)")) {
                ps.setLong(1, divisionId);
                ps.setInt(2, numero);
                ps.setLong(3, semilla);
                ps.setLong(4, timeMs);
                ps.executeUpdate();
            }
            reemplazarLugares(c, divisionId, acomodo);
            return numero;
        });
    }

    /** Guarda quién está en cada asiento (1…tamaño) de una llave a la que se le quitó o agregó gente. */
    public void guardarAsientos(long divisionId, int tamano, Map<Integer, Long> asientos) {
        db.inTransaction(c -> {
            reemplazarLugares(c, divisionId, asientos.entrySet().stream()
                    .map(e -> new LugarRow(tamano + e.getKey(), e.getValue())).toList());
            return null;
        });
    }

    /** Deja la división sin sortear: sin semilla ni acomodo. Los sorteos hechos siguen en {@code sorteo_log}. */
    public void descartarSorteo(long divisionId) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("UPDATE llave SET semilla = NULL WHERE division_id = ?")) {
                ps.setLong(1, divisionId);
                ps.executeUpdate();
            }
            reemplazarLugares(c, divisionId, List.of());
            return null;
        });
    }

    /** Los sorteos de la división en orden. */
    public List<SorteoRow> sorteos(long divisionId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT * FROM sorteo_log WHERE division_id = ? ORDER BY numero")) {
                ps.setLong(1, divisionId);
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<SorteoRow>();
                    while (rs.next()) {
                        out.add(new SorteoRow(rs.getInt("numero"), rs.getLong("semilla"), rs.getLong("time_ms")));
                    }
                    return List.copyOf(out);
                }
            }
        });
    }

    /** Bloquea el sorteo ({@code motivo}: botón o primer combate creado). */
    public void bloquear(long divisionId, long ms, String motivo) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    UPDATE llave SET bloqueada = 1, bloqueada_ms = ?, motivo_bloqueo = ? WHERE division_id = ?
                    """)) {
                ps.setLong(1, ms);
                ps.setString(2, motivo);
                ps.setLong(3, divisionId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Quita el bloqueo; el motivo del desbloqueo va a la bitácora del evento. */
    public void desbloquear(long divisionId) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    UPDATE llave SET bloqueada = 0, bloqueada_ms = NULL, motivo_bloqueo = NULL WHERE division_id = ?
                    """)) {
                ps.setLong(1, divisionId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** El acomodo vigente por lugar. */
    public List<LugarRow> lugares(long divisionId) {
        return db.inTransaction(c -> lugares(c, divisionId));
    }

    /** Intercambia lo que hay en los lugares {@code a} y {@code b} (uno puede estar vacío) en una transacción. */
    public void intercambiar(long divisionId, int a, int b) {
        db.inTransaction(c -> {
            Long enA = null;
            Long enB = null;
            for (var l : lugares(c, divisionId)) {
                if (l.lugar() == a) {
                    enA = l.peleadorId();
                } else if (l.lugar() == b) {
                    enB = l.peleadorId();
                }
            }
            try (var del = c.prepareStatement("DELETE FROM llave_lugar WHERE division_id = ? AND lugar IN (?, ?)")) {
                del.setLong(1, divisionId);
                del.setInt(2, a);
                del.setInt(3, b);
                del.executeUpdate();
            }
            if (enA != null) {
                insertLugar(c, divisionId, b, enA);
            }
            if (enB != null) {
                insertLugar(c, divisionId, a, enB);
            }
            return null;
        });
    }

    private static List<LugarRow> lugares(Connection c, long divisionId) throws SQLException {
        try (var ps = c.prepareStatement("SELECT lugar, peleador_id FROM llave_lugar WHERE division_id = ? ORDER BY lugar")) {
            ps.setLong(1, divisionId);
            try (var rs = ps.executeQuery()) {
                var out = new ArrayList<LugarRow>();
                while (rs.next()) {
                    out.add(new LugarRow(rs.getInt("lugar"), rs.getLong("peleador_id")));
                }
                return List.copyOf(out);
            }
        }
    }

    private static void reemplazarLugares(Connection c, long divisionId, List<LugarRow> acomodo) throws SQLException {
        try (var del = c.prepareStatement("DELETE FROM llave_lugar WHERE division_id = ?")) {
            del.setLong(1, divisionId);
            del.executeUpdate();
        }
        for (var l : acomodo) {
            insertLugar(c, divisionId, l.lugar(), l.peleadorId());
        }
    }

    private static void insertLugar(Connection c, long divisionId, int lugar, long peleadorId) throws SQLException {
        try (var ps = c.prepareStatement("INSERT INTO llave_lugar (division_id, lugar, peleador_id) VALUES (?, ?, ?)")) {
            ps.setLong(1, divisionId);
            ps.setInt(2, lugar);
            ps.setLong(3, peleadorId);
            ps.executeUpdate();
        }
    }
}
