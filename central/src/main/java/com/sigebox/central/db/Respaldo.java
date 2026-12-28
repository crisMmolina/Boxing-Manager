package com.sigebox.central.db;

import com.sigebox.core.model.EstadoPelea;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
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

    /** Prefijo de la copia que se guarda antes de restaurar: {@code sigebox-antes-de-restaurar-AAAA-MM-DD-HHmmss.db}. */
    public static final String PREFIJO_PREVIA = "sigebox-antes-de-restaurar-";

    private static final DateTimeFormatter FECHA_SEGUNDOS = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.ROOT);
    private static final byte[] ENCABEZADO = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
    private static final String AJENO = "Ese archivo no es un respaldo de SIGEBOX.";
    private static final String DANADO = "El respaldo está dañado. Usa otro.";
    private static final String EN_USO = "La base está en uso. Cierra otras ventanas de la central y vuelve a intentarlo.";

    private static final int SQLITE_FULL = 13;
    private static final int SQLITE_BUSY = 5;
    private static final int INTENTOS = 10;
    private static final long ESPERA_MS = 300;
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

    /**
     * Lo que trae un respaldo ya revisado, para decirlo antes de reemplazar.
     *
     * @param peleaSinCerrar se guardó a media pelea: lo que llegó después de la copia no está
     * @param jueces lugares con un teléfono ya aprobado, que entra sin volver a aprobarse
     * @param aMano no parece hecho con «Guardar respaldo»: puede ser una copia de {@code sigebox.db} sin su {@code -wal}
     */
    public record Contenido(int eventos, boolean peleaSinCerrar, int jueces, boolean aMano) { }

    /** Una restauración hecha: cuántos eventos quedaron y dónde está la copia de la base que había. */
    public record Restaurado(int eventos, Path previa) { }

    /**
     * Revisa {@code archivo} sin tocar nada: dice cuántos eventos trae o lanza {@link DbException} si está dañado, no es
     * de SIGEBOX o lo guardó una central más nueva. {@code base} es la base en uso.
     */
    public static Contenido revisar(Path base, Path archivo) {
        Path candidata = null;
        try {
            candidata = copiarJuntoA(base, archivo);
            boolean aMano = enWal(candidata);
            return preparar(candidata, null, aMano);
        } catch (IOException | SQLException e) {
            throw traducir(e);
        } finally {
            borrarBase(candidata);
        }
    }

    /**
     * Reemplaza {@code base} por el respaldo {@code archivo} (DSK-134). Quien llama ya cerró su conexión: si alguien más
     * la tiene abierta, se rechaza. Todo se prepara y se revisa en una copia; la base solo cambia en el último paso, con
     * un movimiento atómico. Si algo falla antes, la base queda como estaba.
     */
    public static Restaurado restaurar(Path base, Path archivo, LocalDateTime ahora) {
        Path candidata = null;
        Path previa = null;
        boolean hecho = false;
        try {
            candidata = copiarJuntoA(base, archivo);
            preparar(candidata, null, false); // se rechaza antes de copiar la base actual
            sinPeleaAbierta(base);
            var destino = nombrePrevia(base, ahora);
            guardar(base, destino);
            previa = destino;
            int eventos = preparar(candidata, previa.getFileName().toString(), false).eventos();
            sacarDeWal(base);
            instalar(candidata, base.toRealPath());
            hecho = true;
            return new Restaurado(eventos, previa);
        } catch (IOException | SQLException e) {
            throw traducir(e);
        } finally {
            borrarBase(candidata);
            if (!hecho && previa != null) {
                borrar(previa); // la base no cambió: su copia sobra
            }
        }
    }

    /**
     * Copia {@code archivo} a un temporal en la carpeta de {@code base}. Desde aquí solo se usa esa copia: el archivo
     * elegido nunca se abre como base, y lo que se revisa es exactamente lo que se instala.
     */
    private static Path copiarJuntoA(Path base, Path archivo) throws IOException {
        if (!Files.isRegularFile(archivo)) {
            throw new DbException("No se encontró el respaldo.", null);
        }
        var real = base.toRealPath();
        try {
            rechazarBase(real, archivo.toAbsolutePath().normalize());
        } catch (DbException e) {
            throw new DbException("Ese archivo es la base en uso. Elige un respaldo.", e);
        }
        var wal = archivo.resolveSibling(archivo.getFileName() + "-wal");
        if (Files.isRegularFile(wal) && Files.size(wal) > 0) {
            throw new DbException("Ese archivo se copió a mano y puede estar incompleto. Usa uno hecho con "
                    + "«Guardar respaldo».", null);
        }
        var temporal = Files.createTempFile(real.getParent(), TEMPORAL, ".tmp");
        boolean listo = false;
        try (var in = Files.newInputStream(archivo); var out = Files.newOutputStream(temporal)) {
            var inicio = in.readNBytes(ENCABEZADO.length);
            if (!Arrays.equals(inicio, ENCABEZADO)) {
                throw new DbException(AJENO, null);
            }
            out.write(inicio);
            in.transferTo(out);
            listo = true;
        } finally {
            if (!listo) {
                borrar(temporal);
            }
        }
        return temporal;
    }

    /**
     * Revisa la copia, la lleva al esquema actual y cuenta sus eventos. Con {@code previa} anota además la restauración
     * en su bitácora. La deja cerrada y sin {@code -wal}, lista para moverse.
     */
    private static Contenido preparar(Path candidata, String previa, boolean aMano) throws SQLException {
        revisarAntesDeAbrir(candidata);
        Contenido contenido;
        try (var db = Database.open(candidata)) { // aplica las migraciones que le falten
            if (!esquema(db).equals(esquemaEsperado())) {
                throw new DbException(AJENO, null);
            }
            boolean peleaSinCerrar = new RecoveryService(db).load().isPresent(); // como hará la central al abrirla
            leerTodo(db);
            contenido = db.inTransaction(c -> {
                if (previa != null) {
                    try (var ps = c.prepareStatement("INSERT INTO event_log (fight_id, type, detail, time_ms) "
                            + "VALUES (NULL, 'BASE_RESTAURADA', ?, ?)")) {
                        ps.setString(1, "La base anterior quedó en " + previa);
                        ps.setLong(2, System.currentTimeMillis());
                        ps.executeUpdate();
                    }
                }
                return new Contenido(Integer.parseInt(valor(c, "SELECT COUNT(*) FROM funcion")), peleaSinCerrar,
                        Integer.parseInt(valor(c, "SELECT COUNT(*) FROM judge_seat WHERE public_key IS NOT NULL "
                                + "AND approved_ms IS NOT NULL")), aMano);
            });
        } catch (DbException e) {
            throw AJENO.equals(e.getMessage()) ? e : new DbException(DANADO, e);
        } catch (RuntimeException e) { // un dato que la central no sabe leer
            throw new DbException(DANADO, e);
        }
        sacarDeWal(candidata);
        return contenido;
    }

    /** Lee cada pelea con sus rounds, lugares y tarjetas: un estado desconocido se descubre aquí y no en una pantalla. */
    private static void leerTodo(Database db) {
        var ids = db.inTransaction(c -> {
            var out = new ArrayList<String>();
            try (var st = c.createStatement(); var rs = st.executeQuery("SELECT id FROM fight")) {
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
            }
            return out;
        });
        var peleas = new PeleaRepository(db);
        var rounds = new RoundRepository(db);
        var lugares = new LugarJuezRepository(db);
        var tarjetas = new TarjetaRoundRepository(db);
        for (var id : ids) {
            peleas.find(id);
            rounds.byPelea(id);
            lugares.byPelea(id);
            tarjetas.byPelea(id);
        }
    }

    /** Los bytes 18 y 19 del encabezado valen 2 en una base en WAL y 1 en un respaldo de {@code VACUUM INTO}. */
    private static boolean enWal(Path archivo) throws IOException {
        try (var in = Files.newInputStream(archivo)) {
            var inicio = in.readNBytes(20);
            return inicio.length == 20 && (inicio[18] == 2 || inicio[19] == 2);
        }
    }

    /** De solo lectura y antes de migrar: así un archivo vacío o ajeno no se convierte en una base válida. */
    private static void revisarAntesDeAbrir(Path candidata) {
        var config = new SQLiteConfig();
        config.setReadOnly(true);
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + candidata, config.toProperties())) {
            try (var st = c.createStatement()) {
                st.execute("PRAGMA trusted_schema=OFF");
            }
            if (!"ok".equals(valor(c, "PRAGMA integrity_check(1)"))) {
                throw new DbException(DANADO, null);
            }
            if (valor(c, "SELECT 1 FROM sqlite_master WHERE type NOT IN ('table', 'index') OR sql LIKE 'CREATE VIRTUAL%'") != null
                    || valor(c, "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'schema_version'") == null) {
                throw new DbException(AJENO, null);
            }
            var versiones = new ArrayList<String>();
            try (var st = c.createStatement();
                    var rs = st.executeQuery("SELECT version, name FROM schema_version ORDER BY version")) {
                while (rs.next()) {
                    if (rs.getInt(1) > Database.MIGRATIONS.size()) {
                        throw new DbException("El respaldo es de una versión más nueva de Box Central. "
                                + "Actualiza la central para usarlo.", null);
                    }
                    versiones.add(rs.getString(2));
                }
            }
            if (versiones.isEmpty() || !versiones.equals(Database.MIGRATIONS.subList(0, versiones.size()))) {
                throw new DbException(AJENO, null);
            }
            // Un contador al tope impediría guardar la siguiente tarjeta o línea de la bitácora.
            boolean contadores = valor(c, "SELECT 1 FROM sqlite_master WHERE name = 'sqlite_sequence'") != null;
            if (valor(c, "PRAGMA foreign_key_check") != null || contadores && valor(c,
                    "SELECT 1 FROM sqlite_sequence WHERE typeof(seq) <> 'integer' OR seq NOT BETWEEN 0 AND " + (1L << 53)) != null) {
                throw new DbException(DANADO, null);
            }
        } catch (SQLException e) {
            throw new DbException(DANADO, e);
        }
    }

    /**
     * Todo {@code sqlite_master} con su definición, sin espacios de más. Incluye lo que se llama {@code sqlite_…}: ahí
     * se puede esconder un trigger o un índice que cambie o frene las tarjetas.
     */
    private static Map<String, String> esquema(Database db) {
        return db.inTransaction(c -> {
            var out = new TreeMap<String, String>();
            try (var st = c.createStatement(); var rs = st.executeQuery(
                    "SELECT type || ' ' || name || ' ' || tbl_name, sql FROM sqlite_master")) {
                while (rs.next()) {
                    out.put(rs.getString(1), String.valueOf(rs.getString(2)).replaceAll("\\s+", " "));
                }
            }
            return out;
        });
    }

    /** El esquema de una base recién creada por esta central. */
    private static Map<String, String> esquemaEsperado() {
        try {
            var carpeta = Files.createTempDirectory("sigebox-esquema");
            var nueva = carpeta.resolve("nueva.db");
            try (var db = Database.open(nueva)) {
                return esquema(db);
            } finally {
                borrarBase(nueva);
                Files.deleteIfExists(carpeta);
            }
        } catch (IOException e) {
            throw traducir(e);
        }
    }

    /**
     * Pone la base restaurada en su lugar. En Windows un antivirus o el indexador puede tener abierto el archivo un
     * momento: se reintenta unos segundos y, si sigue ocupado, la base queda como estaba.
     */
    private static void instalar(Path candidata, Path base) throws IOException {
        for (int intento = 1; ; intento++) {
            try {
                mover(candidata, base);
                return;
            } catch (AtomicMoveNotSupportedException e) {
                throw e;
            } catch (FileSystemException e) {
                if (intento == INTENTOS) {
                    throw new DbException(EN_USO, e);
                }
            }
            try {
                Thread.sleep(ESPERA_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new DbException(EN_USO, e);
            }
        }
    }

    /**
     * Al arrancar, antes de abrir la base: borra de su carpeta los temporales de una restauración que un apagón dejó a
     * medias. Llevan toda la base y nadie más los borra. Solo los propios, y de más de un día.
     */
    public static void limpiarTemporales(Path base, Instant ahora) {
        var carpeta = base.toAbsolutePath().getParent();
        if (carpeta == null || !Files.isDirectory(carpeta)) {
            return;
        }
        try (var viejos = Files.newDirectoryStream(carpeta, TEMPORAL + "*.tmp*")) {
            for (var p : viejos) {
                if (Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)
                        && Files.getLastModifiedTime(p).toInstant().isBefore(ahora.minus(Duration.ofDays(1)))) {
                    borrar(p);
                }
            }
        } catch (IOException | DirectoryIteratorException e) {
            // No impide abrir la central; se vuelve a intentar en el siguiente arranque.
        }
    }

    private static void sinPeleaAbierta(Path base) throws SQLException {
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + base);
                var ps = c.prepareStatement("SELECT 1 FROM fight WHERE state <> ? LIMIT 1")) {
            ps.setString(1, EstadoPelea.CERRADA.name());
            try (var rs = ps.executeQuery()) {
                if (rs.next()) {
                    throw new DbException("Hay una pelea sin cerrar. Termínala antes de restaurar.", null);
                }
            }
        }
    }

    /**
     * Pasa todo a un solo archivo y quita {@code -wal} y {@code -shm}: junto a otra base la dañarían. SQLite solo lo
     * permite si nadie más la tiene abierta; si no, se rechaza. {@link Database#open} la regresa a WAL.
     */
    private static void sacarDeWal(Path base) throws SQLException {
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + base)) {
            if (!"delete".equalsIgnoreCase(valor(c, "PRAGMA journal_mode=DELETE"))) {
                throw new DbException(EN_USO, null);
            }
        } catch (SQLException e) {
            if (e.getErrorCode() == SQLITE_BUSY) {
                throw new DbException(EN_USO, e);
            }
            throw e;
        }
        if (Files.exists(base.resolveSibling(base.getFileName() + "-wal"))) {
            throw new DbException(EN_USO, null);
        }
    }

    /** Un nombre libre junto a la base: dos restauraciones seguidas no se pisan la copia. */
    private static Path nombrePrevia(Path base, LocalDateTime ahora) throws IOException {
        var carpeta = base.toRealPath().getParent();
        var nombre = PREFIJO_PREVIA + ahora.format(FECHA_SEGUNDOS);
        var libre = carpeta.resolve(nombre + ".db");
        for (int i = 2; Files.exists(libre); i++) {
            libre = carpeta.resolve(nombre + "-" + i + ".db");
        }
        return libre;
    }

    /** El primer valor de la consulta, o {@code null} si no da filas. */
    private static String valor(Connection c, String sql) throws SQLException {
        try (var st = c.createStatement(); var rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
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
        var nombreBase = base.getFileName().toString().toLowerCase(Locale.ROOT);
        var carpetaFin = fin.getParent();
        // isSameFile reconoce la carpeta de la base aunque se llegue por un enlace, una unión o una ruta de red.
        boolean hermana = carpetaFin != null && mismoArchivo(base.getParent(), carpetaFin)
                && fin.getFileName().toString().toLowerCase(Locale.ROOT).startsWith(nombreBase);
        boolean igualAUno = List.of("", "-wal", "-shm", "-journal").stream()
                .anyMatch(sufijo -> mismoArchivo(base.resolveSibling(base.getFileName() + sufijo), fin));
        if (hermana || igualAUno) {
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

    /** Borra una base temporal propia con sus {@code -wal}, {@code -shm} y {@code -journal}. */
    private static void borrarBase(Path temporal) {
        if (temporal == null) {
            return;
        }
        borrar(temporal);
        for (var sufijo : List.of("-wal", "-shm")) {
            borrar(temporal.resolveSibling(temporal.getFileName() + sufijo));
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
