package com.sigebox.central.db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Tabla {@code resultado_papel} (V5, ADR 0007): un resultado capturado desde papel, guardado tal como se escribió.
 * Corregir = anular con motivo y capturar otro; nunca se borra. A lo más uno vigente por combate.
 */
public final class ResultadoPapelRepository {

    /**
     * Resultado de papel. {@code ganador}: {@code ROJA}, {@code AZUL} o {@code NINGUNO} (solo con {@code DWO});
     * {@code metodo}: {@code WP}, {@code RSC}, {@code KO}, {@code WO}, {@code DWO}, {@code DSQ} o {@code ABD}.
     * {@code votos} como se escribió (p. ej. «3:2»); los JSON son opcionales. Al guardar se ignoran {@code id} y la
     * anulación.
     */
    public record ResultadoPapelRow(long id, long combateId, String ganador, String metodo, Integer round,
            String votos, String totalesJson, String arbitrosJson, long capturadoMs, boolean anulado,
            String motivoAnulacion, Long anuladoMs) {}

    private final Database db;

    public ResultadoPapelRepository(Database db) {
        this.db = db;
    }

    /** Guarda un resultado vigente y devuelve su id; falla si el combate ya tiene uno vigente. */
    public long save(ResultadoPapelRow r) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    INSERT INTO resultado_papel
                        (combate_id, ganador, metodo, round, votos, totales_json, arbitros_json, capturado_ms)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, r.combateId());
                ps.setString(2, r.ganador());
                ps.setString(3, r.metodo());
                Sql.setInt(ps, 4, r.round());
                ps.setString(5, r.votos());
                ps.setString(6, r.totalesJson());
                ps.setString(7, r.arbitrosJson());
                ps.setLong(8, r.capturadoMs());
                ps.executeUpdate();
                try (var keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return keys.getLong(1);
                }
            }
        });
    }

    public Optional<ResultadoPapelRow> find(long id) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT * FROM resultado_papel WHERE id = ?")) {
                ps.setLong(1, id);
                try (var rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(read(rs)) : Optional.<ResultadoPapelRow>empty();
                }
            }
        });
    }

    /** Los resultados del combate, anulados incluidos, en el orden en que se capturaron. */
    public List<ResultadoPapelRow> byCombate(long combateId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT * FROM resultado_papel WHERE combate_id = ? ORDER BY id")) {
                ps.setLong(1, combateId);
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<ResultadoPapelRow>();
                    while (rs.next()) {
                        out.add(read(rs));
                    }
                    return List.copyOf(out);
                }
            }
        });
    }

    /** El resultado vigente (no anulado) del combate, si hay. */
    public Optional<ResultadoPapelRow> vigente(long combateId) {
        return byCombate(combateId).stream().filter(r -> !r.anulado()).findFirst();
    }

    /** Marca anulado el resultado con su motivo (obligatorio); la fila se queda. */
    public void anular(long id, String motivo, long anuladoMs) {
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("anular un resultado pide un motivo");
        }
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    UPDATE resultado_papel SET anulado = 1, motivo_anulacion = ?, anulado_ms = ?
                    WHERE id = ? AND anulado = 0
                    """)) {
                ps.setString(1, motivo);
                ps.setLong(2, anuladoMs);
                ps.setLong(3, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    private static ResultadoPapelRow read(ResultSet rs) throws SQLException {
        return new ResultadoPapelRow(rs.getLong("id"), rs.getLong("combate_id"), rs.getString("ganador"),
                rs.getString("metodo"), Sql.getInt(rs, "round"), rs.getString("votos"), rs.getString("totales_json"),
                rs.getString("arbitros_json"), rs.getLong("capturado_ms"), rs.getInt("anulado") != 0,
                rs.getString("motivo_anulacion"), Sql.getLong(rs, "anulado_ms"));
    }
}
