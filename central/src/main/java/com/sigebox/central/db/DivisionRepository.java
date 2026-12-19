package com.sigebox.central.db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Tabla {@code division} (V5, spec 011 §B): una por rama + categoría + peso del evento. */
public final class DivisionRepository {

    /** División; {@code id} se ignora al guardar. */
    public record DivisionRow(long id, String funcionId, String rama, String categoria, String peso, String nombre,
            int orden) {}

    private final Database db;

    public DivisionRepository(Database db) {
        this.db = db;
    }

    /** Guarda una división nueva y devuelve su id. */
    public long save(DivisionRow d) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    INSERT INTO division (funcion_id, rama, categoria, peso, nombre, orden) VALUES (?, ?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, d.funcionId());
                ps.setString(2, d.rama());
                ps.setString(3, d.categoria());
                ps.setString(4, d.peso());
                ps.setString(5, d.nombre());
                ps.setInt(6, d.orden());
                ps.executeUpdate();
                try (var keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return keys.getLong(1);
                }
            }
        });
    }

    /** Edita la división {@code d.id()} (renombrar, reordenar); el evento no cambia. */
    public void update(DivisionRow d) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    UPDATE division SET rama = ?, categoria = ?, peso = ?, nombre = ?, orden = ? WHERE id = ?
                    """)) {
                ps.setString(1, d.rama());
                ps.setString(2, d.categoria());
                ps.setString(3, d.peso());
                ps.setString(4, d.nombre());
                ps.setInt(5, d.orden());
                ps.setLong(6, d.id());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public Optional<DivisionRow> find(long id) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT * FROM division WHERE id = ?")) {
                ps.setLong(1, id);
                try (var rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(read(rs)) : Optional.<DivisionRow>empty();
                }
            }
        });
    }

    /** Las divisiones del evento por {@code orden}. */
    public List<DivisionRow> byFuncion(String funcionId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT * FROM division WHERE funcion_id = ? ORDER BY orden, id")) {
                ps.setString(1, funcionId);
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<DivisionRow>();
                    while (rs.next()) {
                        out.add(read(rs));
                    }
                    return List.copyOf(out);
                }
            }
        });
    }

    private static DivisionRow read(ResultSet rs) throws SQLException {
        return new DivisionRow(rs.getLong("id"), rs.getString("funcion_id"), rs.getString("rama"),
                rs.getString("categoria"), rs.getString("peso"), rs.getString("nombre"), rs.getInt("orden"));
    }
}
