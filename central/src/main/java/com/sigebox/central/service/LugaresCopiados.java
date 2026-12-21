package com.sigebox.central.service;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.Pelea;
import java.util.ArrayList;
import java.util.List;

/**
 * Copia de lugares entre peleas seguidas (ADR 0002, spec 012 §B). Cuando los jueces siguen en la misma cartelera o
 * en la misma división, la pelea nueva hereda los lugares aprobados de la anterior (nombre, dispositivo, huella y
 * llave pública) para que cada teléfono pase solo con {@code NEXT_FIGHT}. No guarda nada que no sea de la pelea
 * nueva ni decide quién avisa: eso es de quien la llama, después de guardar la copia.
 */
public final class LugaresCopiados {

    private final LugarJuezRepository lugares;

    public LugaresCopiados(Database db) {
        this.lugares = new LugarJuezRepository(db);
    }

    /**
     * Copia a la pelea nueva los lugares aprobados 1..N de la anterior (nombre, dispositivo, huella y llave
     * pública), desconectados. Los lugares sobrantes, los no aprobados y los rechazados no se copian, y los nuevos
     * quedan para el QR.
     *
     * @return los lugares de la pelea anterior que se copiaron, en su orden
     */
    public List<LugarJuez> copiar(String anterior, Pelea nueva) {
        var copiados = new ArrayList<LugarJuez>();
        for (var l : lugares.byPelea(anterior)) {
            if (l.numero() > nueva.jueces() || l.aprobadoEnMs() == null || l.conexion() == EstadoConexion.RECHAZADO) {
                continue;
            }
            var key = lugares.publicKey(anterior, l.numero()).orElse(null);
            if (key == null) {
                continue;
            }
            lugares.save(new LugarJuez(nueva.id(), l.numero(), l.nombre(), l.dispositivo(), l.huellaCredencial(),
                    EstadoConexion.DESCONECTADO, l.aprobadoPor(), l.aprobadoEnMs()));
            lugares.savePublicKey(nueva.id(), l.numero(), key);
            copiados.add(l);
        }
        return copiados;
    }

    /** Los lugares copiados para la bitácora: {@code 1=huella; 2=huella}. */
    public static String describir(List<LugarJuez> copiados) {
        var sb = new StringBuilder();
        for (var l : copiados) {
            sb.append(sb.length() == 0 ? "" : "; ").append(l.numero()).append('=')
                    .append(FightService.shortFingerprint(l.huellaCredencial()));
        }
        return sb.toString();
    }
}
