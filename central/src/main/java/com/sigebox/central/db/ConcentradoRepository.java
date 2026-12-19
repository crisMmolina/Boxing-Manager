package com.sigebox.central.db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Tabla {@code concentrado_fila} (V5, spec 011 §A): las filas del concentrado del evento y su revisión. */
public final class ConcentradoRepository {

    /**
     * Fila tal como se leyó; {@code fila} es el renglón del archivo. {@code estado}: {@code OK}, {@code APARTADA} o
     * {@code DESCARTADA}. Los campos de texto pueden ser nulos si la fila venía incompleta.
     */
    public record FilaRow(String funcionId, int fila, String nombre, String club, String rama, String categoria,
            String peso, String estado, String observaciones) {}

    private final Database db;

    public ConcentradoRepository(Database db) {
        this.db = db;
    }

    /** Reemplaza todas las filas del concentrado del evento en una transacción (volver a subir el archivo). */
    public void reemplazar(String funcionId, List<FilaRow> filas) {
        db.inTransaction(c -> {
            try (var del = c.prepareStatement("DELETE FROM concentrado_fila WHERE funcion_id = ?")) {
                del.setString(1, funcionId);
                del.executeUpdate();
            }
            try (var ps = c.prepareStatement("""
                    INSERT INTO concentrado_fila
                        (funcion_id, fila, nombre, club, rama, categoria, peso, estado, observaciones)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """)) {
                for (var f : filas) {
                    ps.setString(1, funcionId);
                    ps.setInt(2, f.fila());
                    ps.setString(3, f.nombre());
                    ps.setString(4, f.club());
                    ps.setString(5, f.rama());
                    ps.setString(6, f.categoria());
                    ps.setString(7, f.peso());
                    ps.setString(8, f.estado());
                    ps.setString(9, f.observaciones());
                    ps.executeUpdate();
                }
            }
            return null;
        });
    }

    /** Las filas del evento en el orden del archivo. */
    public List<FilaRow> filas(String funcionId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT * FROM concentrado_fila WHERE funcion_id = ? ORDER BY fila")) {
                ps.setString(1, funcionId);
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<FilaRow>();
                    while (rs.next()) {
                        out.add(read(rs));
                    }
                    return List.copyOf(out);
                }
            }
        });
    }

    /** Cambia el estado de revisión de una fila (apartar, descartar o aceptar a mano). */
    public void cambiarEstado(String funcionId, int fila, String estado, String observaciones) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    UPDATE concentrado_fila SET estado = ?, observaciones = ? WHERE funcion_id = ? AND fila = ?
                    """)) {
                ps.setString(1, estado);
                ps.setString(2, observaciones);
                ps.setString(3, funcionId);
                ps.setInt(4, fila);
                ps.executeUpdate();
            }
            return null;
        });
    }

    private static FilaRow read(ResultSet rs) throws SQLException {
        return new FilaRow(rs.getString("funcion_id"), rs.getInt("fila"), rs.getString("nombre"),
                rs.getString("club"), rs.getString("rama"), rs.getString("categoria"), rs.getString("peso"),
                rs.getString("estado"), rs.getString("observaciones"));
    }
}
