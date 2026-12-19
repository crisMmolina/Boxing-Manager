package com.sigebox.central.db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Tabla {@code peleador} (V5, spec 011 §A): los inscritos del evento. Dar de baja marca, nunca borra. */
public final class PeleadorRepository {

    /** Inscrito; su división sale de ({@code rama}, {@code categoria}, {@code peso}). {@code id} se ignora al guardar. */
    public record PeleadorRow(long id, String funcionId, String nombre, String club, String rama, String categoria,
            String peso, boolean baja) {}

    private final Database db;

    public PeleadorRepository(Database db) {
        this.db = db;
    }

    /** Guarda un inscrito nuevo y devuelve su id. */
    public long save(PeleadorRow p) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    INSERT INTO peleador (funcion_id, nombre, club, rama, categoria, peso, baja)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, p.funcionId());
                ps.setString(2, p.nombre());
                ps.setString(3, p.club());
                ps.setString(4, p.rama());
                ps.setString(5, p.categoria());
                ps.setString(6, p.peso());
                ps.setInt(7, p.baja() ? 1 : 0);
                ps.executeUpdate();
                try (var keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return keys.getLong(1);
                }
            }
        });
    }

    /** Edita los datos del inscrito {@code p.id()} (también moverlo de división); el evento no cambia. */
    public void update(PeleadorRow p) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    UPDATE peleador SET nombre = ?, club = ?, rama = ?, categoria = ?, peso = ?, baja = ? WHERE id = ?
                    """)) {
                ps.setString(1, p.nombre());
                ps.setString(2, p.club());
                ps.setString(3, p.rama());
                ps.setString(4, p.categoria());
                ps.setString(5, p.peso());
                ps.setInt(6, p.baja() ? 1 : 0);
                ps.setLong(7, p.id());
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Marca al inscrito como dado de baja; la fila se queda. */
    public void darDeBaja(long id) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("UPDATE peleador SET baja = 1 WHERE id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public Optional<PeleadorRow> find(long id) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT * FROM peleador WHERE id = ?")) {
                ps.setLong(1, id);
                try (var rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(read(rs)) : Optional.<PeleadorRow>empty();
                }
            }
        });
    }

    /** Los inscritos del evento, bajas incluidas, en el orden en que se guardaron. */
    public List<PeleadorRow> byFuncion(String funcionId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT * FROM peleador WHERE funcion_id = ? ORDER BY id")) {
                ps.setString(1, funcionId);
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<PeleadorRow>();
                    while (rs.next()) {
                        out.add(read(rs));
                    }
                    return List.copyOf(out);
                }
            }
        });
    }

    private static PeleadorRow read(ResultSet rs) throws SQLException {
        return new PeleadorRow(rs.getLong("id"), rs.getString("funcion_id"), rs.getString("nombre"),
                rs.getString("club"), rs.getString("rama"), rs.getString("categoria"), rs.getString("peso"),
                rs.getInt("baja") != 0);
    }
}
