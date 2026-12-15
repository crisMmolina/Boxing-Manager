package com.sigebox.central.db;

import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import java.nio.file.Path;

/**
 * Proceso hijo de {@link DesempateRecuperacionTest}: pide el desempate, guarda una elección del teléfono, una
 * capturada y la decisión de la central, y muere con {@link Runtime#halt} sin cerrar la conexión.
 */
public final class KillDesempate {

    private KillDesempate() {
    }

    public static void main(String[] args) {
        var db = Database.open(Path.of(args[0]));
        new PeleaRepository(db).save(new Pelea("p-kill", "Rojo", "Azul", 1, 2, EstadoPelea.TERMINADA, "2026-12-14"));
        var desempates = new DesempateRepository(db);
        desempates.pedir("p-kill", 1_000L);
        db.inTransaction(c -> {
            new ProcessedMessages(db).markIfNew("p-kill", 1, "msg-desempate");
            desempates.guardar("p-kill", 1, Esquina.ROJA, false, "firma-1", 2_000L);
            return null;
        });
        desempates.guardar("p-kill", 2, Esquina.AZUL, true, null, 3_000L);
        desempates.decidir("p-kill", Esquina.AZUL, 4_000L);
        System.out.println("WROTE");
        System.out.flush();
        Runtime.getRuntime().halt(137);
    }
}
