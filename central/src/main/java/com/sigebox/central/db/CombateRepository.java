package com.sigebox.central.db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Tabla {@code combate} (V5, spec 011 §D–E): un cruce de la llave (ronda 1 = primera ronda) con su lugar en la
 * sesión. {@code fight_id} apunta a la pelea en vivo ({@code fight}); una pelea es de a lo más un combate.
 */
public final class CombateRepository {

    /** Combate; {@code id} se ignora al guardar. {@code sesion}/{@code orden}/{@code numero} nulos = sin programar. */
    public record CombateRow(long id, long divisionId, int ronda, int posicion, Integer sesion, Integer orden,
            Integer numero, String peleaId, boolean fijadoAMano) {}

    private final Database db;

    public CombateRepository(Database db) {
        this.db = db;
    }

    /** Guarda un combate nuevo y devuelve su id. */
    public long save(CombateRow r) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    INSERT INTO combate (division_id, ronda, posicion, sesion, orden, numero, fight_id, fijado_a_mano)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, r.divisionId());
                ps.setInt(2, r.ronda());
                ps.setInt(3, r.posicion());
                Sql.setInt(ps, 4, r.sesion());
                Sql.setInt(ps, 5, r.orden());
                Sql.setInt(ps, 6, r.numero());
                ps.setString(7, r.peleaId());
                ps.setInt(8, r.fijadoAMano() ? 1 : 0);
                ps.executeUpdate();
                try (var keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return keys.getLong(1);
                }
            }
        });
    }

    /** Pone el combate en una sesión, con orden y número de pelea; {@code fijadoAMano} = lo cambió la mesa. */
    public void programar(long id, Integer sesion, Integer orden, Integer numero, boolean fijadoAMano) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    UPDATE combate SET sesion = ?, orden = ?, numero = ?, fijado_a_mano = ? WHERE id = ?
                    """)) {
                Sql.setInt(ps, 1, sesion);
                Sql.setInt(ps, 2, orden);
                Sql.setInt(ps, 3, numero);
                ps.setInt(4, fijadoAMano ? 1 : 0);
                ps.setLong(5, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Liga el combate con la pelea en vivo creada para él; la pelea debe existir. */
    public void asignarPelea(long id, String fightId) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("UPDATE combate SET fight_id = ? WHERE id = ?")) {
                ps.setString(1, fightId);
                ps.setLong(2, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public Optional<CombateRow> find(long id) {
        return one("SELECT * FROM combate WHERE id = ?", id);
    }

    /** El combate de una pelea en vivo (para alimentar la llave cuando la pelea cierra). */
    public Optional<CombateRow> findByPelea(String fightId) {
        return one("SELECT * FROM combate WHERE fight_id = ?", fightId);
    }

    /** Los combates de la división por ronda y posición. */
    public List<CombateRow> byDivision(long divisionId) {
        return many("SELECT * FROM combate WHERE division_id = ? ORDER BY ronda, posicion", divisionId);
    }

    /** Los combates de la sesión en todo el evento, por orden (los que no tienen orden al final). */
    public List<CombateRow> bySesion(String funcionId, int sesion) {
        return many("""
                SELECT c.* FROM combate c JOIN division d ON d.id = c.division_id
                WHERE d.funcion_id = ? AND c.sesion = ?
                ORDER BY c.orden IS NULL, c.orden, c.id
                """, funcionId, sesion);
    }

    private Optional<CombateRow> one(String sql, Object... args) {
        var all = many(sql, args);
        return all.isEmpty() ? Optional.empty() : Optional.of(all.get(0));
    }

    private List<CombateRow> many(String sql, Object... args) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement(sql)) {
                for (int i = 0; i < args.length; i++) {
                    ps.setObject(i + 1, args[i]);
                }
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<CombateRow>();
                    while (rs.next()) {
                        out.add(read(rs));
                    }
                    return List.copyOf(out);
                }
            }
        });
    }

    private static CombateRow read(ResultSet rs) throws SQLException {
        return new CombateRow(rs.getLong("id"), rs.getLong("division_id"), rs.getInt("ronda"), rs.getInt("posicion"),
                Sql.getInt(rs, "sesion"), Sql.getInt(rs, "orden"), Sql.getInt(rs, "numero"), rs.getString("fight_id"),
                rs.getInt("fijado_a_mano") != 0);
    }
}
