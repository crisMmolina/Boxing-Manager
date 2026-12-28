package com.sigebox.central.db;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.sqlite.SQLiteConfig;

/**
 * Respaldo de toda la base (DSK-133, spec 014 §D, plan «Modelo de amenazas»).
 *
 * <p>La copia la hace SQLite con {@code VACUUM INTO} desde una conexión propia, de solo lectura. Nunca se copia
 * {@code sigebox.db} a mano: con WAL, lo último escrito está en {@code sigebox.db-wal}. La conexión no comparte el
 * candado de {@link Database}, así que una pelea en vivo sigue recibiendo ACK mientras se respalda.
 *
 * <p>Se escribe primero a un temporal en la carpeta del destino y solo se mueve al nombre final, con un movimiento
 * atómico, si todo salió bien. Un fallo borra ese temporal (y su {@code -journal}) y deja intacto cualquier archivo que
 * ya estuviera en el destino. El destino nunca puede ser la base en uso ni sus archivos {@code -wal}, {@code -shm} o
 * {@code -journal}, ni llegar a ellos por un enlace o una unión de carpeta. Los mensajes de error no llevan rutas.
 */
public final class Respaldo {

    /** Prefijo del nombre sugerido: {@code sigebox-respaldo-AAAA-MM-DD-HHmm.db}. */
    public static final String PREFIJO = "sigebox-respaldo-";

    /** Temporal de la copia: empieza con punto y no usa el nombre final hasta que la copia está completa. */
    private static final String TEMPORAL = ".sigebox-respaldo-";

    private static final int SQLITE_FULL = 13;
    private static final int BUSY_TIMEOUT_MS = 5000;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", Locale.ROOT);

    private Respaldo() {
    }

    /** El nombre que se sugiere al guardar, con la fecha y la hora de {@code ahora}. */
    public static String nombreSugerido(LocalDateTime ahora) {
        return PREFIJO + ahora.format(FECHA) + ".db";
    }

    /**
     * Guarda una copia consistente de la base {@code origen} en {@code destino}. Si falla, lanza
     * {@link DbException} con un mensaje en español, no deja un archivo a medias y no toca un destino existente. Un
     * origen inexistente o vacío falla y nunca se crea.
     */
    public static void guardar(Path origen, Path destino) {
        if (!Files.isRegularFile(origen)) {
            throw new DbException("No hay una base que respaldar.", null);
        }
        Path base;
        try {
            base = origen.toRealPath();
            // En WAL, lo último escrito puede estar solo en -wal: vacío es que no hay nada en ninguno de los dos.
            var wal = base.resolveSibling(base.getFileName() + "-wal");
            long tamano = Files.size(base) + (Files.isRegularFile(wal) ? Files.size(wal) : 0);
            if (tamano == 0) {
                throw new DbException("No hay una base que respaldar.", null);
            }
        } catch (IOException e) {
            throw new DbException("No hay una base que respaldar.", e);
        }
        var fin = destino.toAbsolutePath().normalize();
        rechazarBase(base, fin);
        if (Files.isDirectory(fin)) {
            throw new DbException("El destino es una carpeta. Elige un nombre de archivo.", null);
        }
        Path temporal = null;
        try {
            temporal = Files.createTempFile(fin.getParent(), TEMPORAL, ".tmp");
            vacuumInto(base, temporal);
            mover(temporal, fin);
            temporal = null; // ya es el respaldo: no se borra
        } catch (IOException | SQLException e) {
            throw traducir(e);
        } finally {
            if (temporal != null) {
                borrar(temporal);
            }
        }
    }

    /** Copia la base con su propia conexión de solo lectura; {@code VACUUM} no corre dentro de una transacción. */
    private static void vacuumInto(Path base, Path temporal) throws SQLException {
        var config = new SQLiteConfig();
        config.setReadOnly(true);
        config.setBusyTimeout(BUSY_TIMEOUT_MS);
        try (Connection lectura = DriverManager.getConnection("jdbc:sqlite:" + base, config.toProperties());
                var ps = lectura.prepareStatement("VACUUM INTO ?")) {
            ps.setString(1, temporal.toString());
            ps.execute();
        }
    }

    /**
     * Mueve el temporal al nombre final solo con un movimiento atómico. Si el sistema no lo ofrece, falla y el
     * respaldo anterior queda como estaba.
     */
    private static void mover(Path temporal, Path fin) throws IOException {
        // La copia va a disco antes de tener su nombre final: si se saca el USB al ver «Respaldo guardado», el archivo
        // ya está completo.
        try (FileChannel canal = FileChannel.open(temporal, StandardOpenOption.WRITE)) {
            canal.force(true);
        }
        Files.move(temporal, fin, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /**
     * La base y sus archivos de SQLite no son destinos: sobrescribirlos la dañaría. Las carpetas se comparan por su
     * ruta real, así que un enlace o una unión de carpeta no evade el rechazo.
     */
    private static void rechazarBase(Path base, Path fin) {
        var carpetaBase = base.getParent();
        var nombreBase = base.getFileName().toString().toLowerCase(Locale.ROOT);
        var carpetaFin = realOrNull(fin.getParent());
        var finEfectivo = carpetaFin == null ? fin : carpetaFin.resolve(fin.getFileName());
        boolean hermana = carpetaFin != null && carpetaFin.equals(carpetaBase)
                && fin.getFileName().toString().toLowerCase(Locale.ROOT).startsWith(nombreBase);
        var archivos = List.of(base, carpetaBase.resolve(nombreBase + "-wal"), carpetaBase.resolve(nombreBase + "-shm"),
                carpetaBase.resolve(nombreBase + "-journal"));
        boolean igualAUno = archivos.stream().anyMatch(p -> p.equals(finEfectivo) || mismoArchivo(p, fin));
        if (hermana || igualAUno) {
            throw new DbException("El destino es la base de datos en uso. Elige otro archivo.", null);
        }
    }

    private static Path realOrNull(Path carpeta) {
        if (carpeta == null) {
            return null;
        }
        try {
            return carpeta.toRealPath();
        } catch (IOException e) {
            return null;
        }
    }

    private static boolean mismoArchivo(Path a, Path b) {
        try {
            return Files.exists(a) && Files.exists(b) && Files.isSameFile(a, b);
        } catch (IOException e) {
            return false;
        }
    }

    /** Borra el temporal que esta copia creó, y su {@code -journal} si lo hubiera. Nada más. */
    private static void borrar(Path temporal) {
        for (var p : List.of(temporal, temporal.resolveSibling(temporal.getFileName() + "-journal"))) {
            try {
                Files.deleteIfExists(p);
            } catch (IOException e) {
                // Sin a quién avisar: el temporal lleva el prefijo de respaldo y no es el archivo del destino.
            }
        }
    }

    /** El mensaje que ve la mesa para un fallo de escritura; sin rutas. Visible en el paquete para sus pruebas. */
    static DbException traducir(Exception e) {
        var texto = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
        boolean lleno = e instanceof SQLException se && se.getErrorCode() == SQLITE_FULL
                || texto.contains("no space left") || texto.contains("not enough space")
                || texto.contains("database or disk is full");
        if (lleno) {
            return new DbException("No hay espacio suficiente en el disco.", e);
        }
        if (e instanceof AccessDeniedException || texto.contains("access is denied")
                || texto.contains("permission denied") || texto.contains("read-only")
                || texto.contains("readonly")) {
            return new DbException("No hay permiso para escribir en esa carpeta.", e);
        }
        if (e instanceof AtomicMoveNotSupportedException) {
            return new DbException("Este disco no puede reemplazar el respaldo anterior de forma segura. "
                    + "Elige otro nombre.", e);
        }
        if (e instanceof NoSuchFileException) {
            return new DbException("No existe la carpeta del destino.", e);
        }
        return new DbException("No se pudo escribir el archivo.", e);
    }
}
