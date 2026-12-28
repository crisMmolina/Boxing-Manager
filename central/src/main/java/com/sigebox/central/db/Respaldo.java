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

/**
 * Respaldo de toda la base (DSK-133, spec 014 §D, plan «Modelo de amenazas»).
 *
 * <p>La copia la hace SQLite con {@code VACUUM INTO} desde una conexión propia de lectura. Nunca se copia
 * {@code sigebox.db} a mano: con WAL, lo último escrito está en {@code sigebox.db-wal}. La conexión de lectura no
 * comparte el candado de {@link Database}, así que una pelea en vivo sigue recibiendo ACK mientras se respalda.
 *
 * <p>Se escribe primero a un temporal en la carpeta del destino y solo se mueve al nombre final si todo salió bien.
 * Un fallo borra ese temporal y deja intacto cualquier archivo que ya estuviera en el destino. El destino nunca puede
 * ser la base en uso ni sus archivos {@code -wal} o {@code -shm}. Los mensajes de error no llevan rutas.
 */
public final class Respaldo {

    /** Prefijo del nombre sugerido: {@code sigebox-respaldo-AAAA-MM-DD-HHmm.db}. */
    public static final String PREFIJO = "sigebox-respaldo-";

    /** Temporal de la copia: empieza con punto y no usa el nombre final hasta que la copia está completa. */
    private static final String TEMPORAL = ".sigebox-respaldo-";

    private static final int SQLITE_FULL = 13;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", Locale.ROOT);

    private Respaldo() {
    }

    /** El nombre que se sugiere al guardar, con la fecha y la hora de {@code ahora}. */
    public static String nombreSugerido(LocalDateTime ahora) {
        return PREFIJO + ahora.format(FECHA) + ".db";
    }

    /**
     * Guarda una copia consistente de la base {@code origen} en {@code destino}. Si falla, lanza
     * {@link DbException} con un mensaje en español, no deja un archivo a medias y no toca un destino existente.
     */
    public static void guardar(Path origen, Path destino) {
        var base = origen.toAbsolutePath().normalize();
        var fin = destino.toAbsolutePath().normalize();
        if (!Files.isRegularFile(base)) {
            throw new DbException("No hay una base que respaldar.", null);
        }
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

    /** Copia la base con su propia conexión de lectura; {@code VACUUM} no corre dentro de una transacción. */
    private static void vacuumInto(Path base, Path temporal) throws SQLException {
        try (Connection lectura = DriverManager.getConnection("jdbc:sqlite:" + base)) {
            try (var st = lectura.createStatement()) {
                st.execute("PRAGMA busy_timeout=5000");
            }
            try (var ps = lectura.prepareStatement("VACUUM INTO ?")) {
                ps.setString(1, temporal.toString());
                ps.execute();
            }
        }
    }

    private static void mover(Path temporal, Path fin) throws IOException {
        // La copia va a disco antes de tener su nombre final: si se saca el USB al ver «Respaldo guardado», el archivo
        // ya está completo.
        try (FileChannel canal = FileChannel.open(temporal, StandardOpenOption.WRITE)) {
            canal.force(true);
        }
        try {
            Files.move(temporal, fin, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporal, fin, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** La base y sus archivos de SQLite no son destinos: sobrescribirlos la dañaría. */
    private static void rechazarBase(Path base, Path fin) {
        var nombreBase = base.getFileName().toString().toLowerCase(Locale.ROOT);
        var carpetaFin = fin.getParent();
        boolean hermana = carpetaFin != null && carpetaFin.equals(base.getParent())
                && fin.getFileName().toString().toLowerCase(Locale.ROOT).startsWith(nombreBase);
        var archivos = List.of(base, base.resolveSibling(base.getFileName() + "-wal"),
                base.resolveSibling(base.getFileName() + "-shm"));
        if (hermana || archivos.stream().anyMatch(p -> p.equals(fin) || mismoArchivo(p, fin))) {
            throw new DbException("El destino es la base de datos en uso. Elige otro archivo.", null);
        }
    }

    private static boolean mismoArchivo(Path a, Path b) {
        try {
            return Files.exists(a) && Files.exists(b) && Files.isSameFile(a, b);
        } catch (IOException e) {
            return false;
        }
    }

    private static void borrar(Path temporal) {
        try {
            Files.deleteIfExists(temporal);
        } catch (IOException e) {
            // Sin a quién avisar: el temporal lleva el prefijo de respaldo y no es el archivo del destino.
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
        if (e instanceof NoSuchFileException) {
            return new DbException("No existe la carpeta del destino.", e);
        }
        return new DbException("No se pudo escribir el archivo.", e);
    }
}
