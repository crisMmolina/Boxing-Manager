package com.sigebox.central.db;

import java.nio.file.Path;

/**
 * Proceso hijo de {@code RestaurarTest}: restaura {@code respaldo} sobre {@code base} con el camino real de la app. La
 * prueba lo mata a mitad de la copia; no es una prueba por sí misma (sin {@code @Test}).
 */
public final class RestaurarHijo {

    private RestaurarHijo() {
    }

    public static void main(String[] args) {
        try (var db = Database.open(Path.of(args[0]))) {
            try (var r = Respaldo.preparar(Path.of(args[1]), db.file())) {
                Respaldo.restaurar(r, db, trabajo -> trabajo.run());
            }
        }
        System.exit(0);
    }
}
