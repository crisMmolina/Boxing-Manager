package com.sigebox.central.db;

import com.sigebox.core.model.EleccionDesempate;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoTarjeta;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Tablas {@code desempate_pedido} y {@code desempate} (V4, spec 010, ADR 0006): si la central pidió el desempate de
 * una pelea, la elección de cada juez (una sola) y la decisión de la central cuando quedan divididas a la mitad.
 */
public final class DesempateRepository {

    private final Database db;

    public DesempateRepository(Database db) {
        this.db = db;
    }

    /** Anota que la central pidió el desempate; pedirlo de nuevo no cambia nada. */
    public void pedir(String peleaId, long ms) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement(
                    "INSERT OR IGNORE INTO desempate_pedido (fight_id, pedido_ms) VALUES (?, ?)")) {
                ps.setString(1, peleaId);
                ps.setLong(2, ms);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public boolean pedido(String peleaId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT 1 FROM desempate_pedido WHERE fight_id = ?")) {
                ps.setString(1, peleaId);
                try (var rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    /**
     * Guarda la elección del juez: del teléfono con su firma sobre {@code DeviceProof.tiebreakText}, o capturada por
     * el supervisor (sin firma).
     *
     * @throws DbException si el juez ya eligió (una sola elección por juez)
     */
    public void guardar(String peleaId, int juez, Esquina esquina, boolean capturada, String firma, long ms) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    INSERT INTO desempate (fight_id, judge, esquina, estado, signature, time_ms)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """)) {
                ps.setString(1, peleaId);
                ps.setInt(2, juez);
                ps.setString(3, esquina.name());
                ps.setString(4, (capturada ? EstadoTarjeta.CAPTURADA : EstadoTarjeta.ENVIADA).name());
                ps.setString(5, firma);
                ps.setLong(6, ms);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public Optional<EleccionDesempate> find(String peleaId, int juez) {
        return byPelea(peleaId).stream().filter(e -> e.juez() == juez).findFirst();
    }

    /** Elecciones de la pelea, por número de juez. */
    public List<EleccionDesempate> byPelea(String peleaId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT * FROM desempate WHERE fight_id = ? ORDER BY judge")) {
                ps.setString(1, peleaId);
                try (var rs = ps.executeQuery()) {
                    var out = new ArrayList<EleccionDesempate>();
                    while (rs.next()) {
                        out.add(new EleccionDesempate(rs.getInt("judge"), Esquina.valueOf(rs.getString("esquina")),
                                EstadoTarjeta.CAPTURADA.name().equals(rs.getString("estado"))));
                    }
                    return out;
                }
            }
        });
    }

    /** Firma del juez sobre su elección (no repudio); vacía si no eligió o fue capturada. */
    public Optional<String> firma(String peleaId, int juez) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT signature FROM desempate WHERE fight_id = ? AND judge = ?")) {
                ps.setString(1, peleaId);
                ps.setInt(2, juez);
                try (var rs = ps.executeQuery()) {
                    return rs.next() ? Optional.ofNullable(rs.getString(1)) : Optional.<String>empty();
                }
            }
        });
    }

    /** Anota la esquina que decide la central; solo si ya se pidió el desempate. */
    public void decidir(String peleaId, Esquina esquina, long ms) {
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement(
                    "UPDATE desempate_pedido SET esquina_central = ?, decidido_ms = ? WHERE fight_id = ?")) {
                ps.setString(1, esquina.name());
                ps.setLong(2, ms);
                ps.setString(3, peleaId);
                if (ps.executeUpdate() != 1) {
                    throw new DbException("desempate no pedido en " + peleaId, null);
                }
            }
            return null;
        });
    }

    public Optional<Esquina> decisionCentral(String peleaId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT esquina_central FROM desempate_pedido WHERE fight_id = ?")) {
                ps.setString(1, peleaId);
                try (var rs = ps.executeQuery()) {
                    var v = rs.next() ? rs.getString(1) : null;
                    return Optional.ofNullable(v).map(Esquina::valueOf);
                }
            }
        });
    }
}
