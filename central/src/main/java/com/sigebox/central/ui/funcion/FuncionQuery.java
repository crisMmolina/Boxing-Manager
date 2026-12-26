package com.sigebox.central.ui.funcion;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import java.util.Optional;

/**
 * Cuál es el evento abierto (ADR 0011): el que la mesa creó o abrió por última vez. Se guarda en la base, así que
 * sobrevive a un reinicio de la central. Las pantallas lo leen aquí.
 */
public final class FuncionQuery {

    private final FuncionRepository eventos;

    public FuncionQuery(Database db) {
        this.eventos = new FuncionRepository(db);
    }

    /** Id del evento abierto, si hay alguno. */
    public Optional<String> latest() {
        return eventos.abierto();
    }
}
