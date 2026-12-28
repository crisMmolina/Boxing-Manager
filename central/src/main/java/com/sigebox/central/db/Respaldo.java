package com.sigebox.central.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.Ganador;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.TipoDecision;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteConnection;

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

    /** «1 evento», «2 eventos»: el número y la palabra en singular solo con uno. */
    public static String cuantosEventos(int eventos) {
        return eventos + (eventos == 1 ? " evento" : " eventos");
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

    /** Cuánto espacio libre tiene el disco de una ruta. Las pruebas lo cambian; en la central es el disco real. */
    interface EspacioLibre {
        long de(Path ruta) throws IOException;

        /** Si las dos rutas están en el mismo disco. Por defecto no: así cada disco se comprueba por separado. */
        default boolean mismoDisco(Path a, Path b) throws IOException {
            return false;
        }
    }

    static EspacioLibre espacioLibre = new EspacioLibre() {
        @Override
        public long de(Path ruta) throws IOException {
            return Files.getFileStore(ruta).getUsableSpace();
        }

        @Override
        public boolean mismoDisco(Path a, Path b) throws IOException {
            return Files.getFileStore(a).equals(Files.getFileStore(b));
        }
    };

    /** Prefijo de la carpeta temporal de cada restauración (la crea {@link #preparar}). */
    static final String PREFIJO_TEMPORAL = "sigebox-restaurar-";

    /** Tiempo sin tocarse a partir del cual una carpeta temporal de restauración se da por abandonada. */
    static final java.time.Duration EDAD_RESTO = java.time.Duration.ofHours(3);

    /**
     * Barrido de arranque: borra las carpetas {@code sigebox-restaurar-*} de {@code tmp} que llevan más de
     * {@link #EDAD_RESTO} sin tocarse. Solo nombres que empiezan por el prefijo y carpetas reales: ni enlaces
     * simbólicos ni uniones de carpetas (en Windows, un «other»), que no se siguen. Las recientes se dejan, porque otra
     * central podría estar restaurando. Lo que no se pueda borrar se deja, y nada de esto impide abrir la central.
     * Devuelve cuántas carpetas quitó.
     */
    public static int barrerRestosTemporales(Path tmp, java.time.Instant ahora) {
        int quitadas = 0;
        try (var entradas = Files.newDirectoryStream(tmp)) {
            for (var p : entradas) {
                try {
                    var nombre = p.getFileName().toString();
                    if (!nombre.startsWith(PREFIJO_TEMPORAL) || !esCarpetaReal(p)) {
                        continue;
                    }
                    var modificada = Files.getLastModifiedTime(p, LinkOption.NOFOLLOW_LINKS).toInstant();
                    if (modificada.isAfter(ahora.minus(EDAD_RESTO))) {
                        continue;
                    }
                    borrarCarpeta(p);
                    if (!Files.exists(p, LinkOption.NOFOLLOW_LINKS)) {
                        quitadas++;
                    }
                } catch (IOException | RuntimeException e) {
                    // Esta carpeta se deja; la siguiente se intenta igual.
                }
            }
        } catch (IOException | RuntimeException e) {
            // Sin carpeta temporal legible, no hay nada que barrer.
        }
        return quitadas;
    }

    /** El temporal de {@link #guardar} y su {@code -journal}, con el número que les pone Java: nada más se parece. */
    private static final Pattern A_MEDIAS = Pattern.compile("\\.sigebox-respaldo-\\d+\\.tmp(-journal)?");

    /** Tiempo sin tocarse a partir del cual un respaldo a medio guardar se da por abandonado. */
    static final java.time.Duration EDAD_A_MEDIAS = java.time.Duration.ofDays(1);

    /**
     * Barrido de arranque (DSK-151): borra de {@code carpeta}, la de la base, los respaldos que se quedaron a medio
     * guardar por un corte. Traen todos los datos. Solo archivos con el nombre exacto que pone {@link #guardar} y más de
     * {@link #EDAD_A_MEDIAS}: ni carpetas ni enlaces. Nada de esto impide abrir la central. Devuelve cuántos quitó.
     */
    public static int barrerRespaldosAMedias(Path carpeta, java.time.Instant ahora) {
        int quitados = 0;
        try (var entradas = Files.newDirectoryStream(carpeta)) {
            for (var p : entradas) {
                try {
                    if (A_MEDIAS.matcher(p.getFileName().toString()).matches()
                            && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)
                            && Files.getLastModifiedTime(p, LinkOption.NOFOLLOW_LINKS).toInstant()
                                    .isBefore(ahora.minus(EDAD_A_MEDIAS))
                            && Files.deleteIfExists(p)) {
                        quitados++;
                    }
                } catch (IOException | RuntimeException e) {
                    // Este se deja; el siguiente se intenta igual.
                }
            }
        } catch (IOException | RuntimeException e) {
            // Sin carpeta de la base legible, no hay nada que barrer.
        }
        return quitados;
    }

    /** Margen libre que se pide además de los tamaños del respaldo y de la base: 64 MB. */
    private static final long MARGEN_DISCO = 64L * 1024 * 1024;

    /**
     * Antes de copiar, hace falta sitio: para el respaldo y su copia de trabajo (carpeta temporal), y para la copia previa
     * junto a la base (de su tamaño). Si no hay, se rechaza antes de tocar nada.
     */
    private static void comprobarEspacio(Path respaldo, Path base) throws IOException {
        long tamanoRespaldo = Files.size(respaldo);
        long tamanoBase = Files.isRegularFile(base) ? Files.size(base) : 0;
        // El WAL de la base cuenta: el reemplazo escribe en la base con su journal, y la copia previa es del tamaño de la base.
        var wal = base.resolveSibling(base.getFileName() + "-wal");
        long tamanoWal = Files.isRegularFile(wal) ? Files.size(wal) : 0;
        var temporal = Path.of(System.getProperty("java.io.tmpdir"));
        boolean faltan;
        if (espacioLibre.mismoDisco(temporal, base.getParent())) {
            // Mismo disco: la copia de trabajo, la copia previa y el WAL caben todos juntos en el mismo espacio libre.
            faltan = espacioLibre.de(base.getParent())
                    < tamanoRespaldo + tamanoBase + tamanoWal + MARGEN_DISCO;
        } else {
            faltan = espacioLibre.de(temporal) < tamanoRespaldo + MARGEN_DISCO
                    || espacioLibre.de(base.getParent()) < tamanoBase + tamanoWal + MARGEN_DISCO;
        }
        if (faltan) {
            long hacenFalta = (tamanoRespaldo + tamanoBase + tamanoWal) / (1024 * 1024) + 64;
            throw new DbException("No hay espacio libre en el disco para restaurar: hacen falta unos "
                    + hacenFalta + " MB libres (respaldo, copia de trabajo y copia previa). No se restauró nada.", null);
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

    /** Fallos inyectados por las pruebas de restauración: paso y conexión (o {@code null}). Vacío en la app. */
    static BiConsumer<String, Connection> pruebaDeFallos = (paso, conexion) -> { };

    /** Mismo DDL que {@link Database}: la referencia de esquema de cada versión se construye igual que la base. */
    private static final String DDL_VERSIONES = "CREATE TABLE IF NOT EXISTS schema_version ("
            + "version INTEGER PRIMARY KEY, name TEXT NOT NULL, applied_ms INTEGER NOT NULL)";

    /** Tipo de la entrada de bitácora que deja una restauración en la base restaurada. */
    static final String BITACORA_RESTAURADA = "BASE_RESTAURADA";

    /**
     * Un respaldo leído y validado en una copia temporal, lista para restaurar. El archivo elegido nunca se abre para
     * escribir ni recibe {@code -wal} o {@code -shm}; la copia y su carpeta temporal se borran al cerrar. Se usa una
     * sola vez.
     */
    public static final class Restauracion implements AutoCloseable {

        private final Path carpeta;
        private final Path copia;
        private final int version;
        private final int eventos;
        private final List<String> avisos;
        private boolean usada;

        private Restauracion(Path carpeta, Path copia, int version, int eventos, List<String> avisos) {
            this.carpeta = carpeta;
            this.copia = copia;
            this.version = version;
            this.eventos = eventos;
            this.avisos = List.copyOf(avisos);
        }

        /** Eventos que trae el respaldo. */
        public int eventos() {
            return eventos;
        }

        /** Versión de esquema del respaldo tal como llegó, antes de migrar la copia. */
        public int version() {
            return version;
        }

        /** Lo que la mesa debe saber de este respaldo antes de confirmar, en frases completas; vacío si no hay nada. */
        public List<String> avisos() {
            return avisos;
        }

        private synchronized void reclamar() {
            if (usada) {
                throw new DbException("Esta restauración ya se hizo. Vuelve a elegir el respaldo.", null);
            }
            usada = true;
        }

        @Override
        public void close() {
            borrarCarpeta(carpeta);
        }
    }

    /** Ejecuta la sección crítica con los candados que pide la app (servicios, FightService, TorneoService, hub). */
    public interface Candado {
        void exclusivo(Runnable trabajo);
    }

    /** Lo que deja una restauración: dónde quedó la copia de la base anterior y cuántos eventos trae la nueva. */
    public record Resultado(Path copiaPrevia, int eventos) {}

    private record Chequeo(int version, int eventos) {}

    /**
     * Lee el archivo elegido y lo valida sobre una copia temporal: SQLite de SIGEBOX, estructura de una versión conocida,
     * {@code integrity_check} y {@code foreign_key_check} limpios, y eventos. Un respaldo de versión anterior se migra
     * solo en la copia. Si algo no cuadra lanza {@link DbException} y no toca ni el archivo ni la base.
     */
    public static Restauracion preparar(Path origen, Path baseEnUso) {
        Path carpeta = null;
        try {
            if (!Files.isRegularFile(origen)) {
                throw new DbException("No se encontró el archivo del respaldo.", null);
            }
            var real = origen.toRealPath();
            rechazarMismaBase(baseEnUso.toAbsolutePath().normalize(), real);
            var wal = real.resolveSibling(real.getFileName() + "-wal");
            if (Files.isRegularFile(wal) && Files.size(wal) > 0) {
                throw new DbException("Ese archivo tiene cambios que no están en su parte principal. "
                        + "Elige un respaldo guardado con «Guardar respaldo».", null);
            }
            if (Files.size(real) == 0) {
                throw new DbException("El archivo está vacío. No se restauró nada.", null);
            }
            comprobarEspacio(real, baseEnUso.toAbsolutePath().normalize());
            carpeta = Files.createTempDirectory(PREFIJO_TEMPORAL);
            var copia = carpeta.resolve("respaldo.db");
            Files.copy(real, copia);
            var chequeo = validar(copia, carpeta);
            if (chequeo.version() < Database.MIGRATIONS.size()) {
                migrarCopia(copia); // el archivo elegido no se abre
            }
            var avisos = new ArrayList<String>();
            if (comprobarContenido(copia)) {
                avisos.add(AVISO_PELEA_ABIERTA);
            }
            if (enModoWal(real)) {
                avisos.add(AVISO_COPIA_A_MANO);
            }
            return new Restauracion(carpeta, copia, chequeo.version(), chequeo.eventos(), avisos);
        } catch (IOException e) {
            borrarCarpeta(carpeta);
            throw traducir(e);
        } catch (RuntimeException e) {
            borrarCarpeta(carpeta);
            throw e;
        }
    }

    /**
     * Restaura {@code r} sobre la base en uso. Primero guarda una copia de la base actual con {@link #guardar} y la
     * verifica; si eso falla, no se reemplaza nada. El reemplazo usa la API de respaldo de SQLite, transaccional: queda
     * la base restaurada completa o la anterior completa. Si algo falla después de la copia, se vuelve a reemplazar desde
     * esa copia.
     *
     * @throws DbException con un mensaje en español; {@link Resultado#copiaPrevia()} dice dónde quedó la base anterior
     */
    /**
     * El error de una vuelta atrás que no se pudo comprobar: no se sabe qué base quedó, así que la app suelta teléfonos y
     * códigos de la base anterior. Cualquier otro rechazo de la restauración no toca la base y no suelta nada.
     */
    public static DbException vueltaSinComprobar(String mensaje, Throwable causa) {
        return new DbException(mensaje, new VueltaSinComprobar(causa));
    }

    /** Verdadero si el error es de una vuelta atrás que no se pudo comprobar (ver {@link #vueltaSinComprobar}). */
    public static boolean esVueltaSinComprobar(Throwable error) {
        return error != null && error.getCause() instanceof VueltaSinComprobar;
    }

    /** Marca interna de {@link #vueltaSinComprobar}: solo sirve para reconocer el caso. */
    private static final class VueltaSinComprobar extends RuntimeException {
        VueltaSinComprobar(Throwable causa) {
            super(causa);
        }
    }

    public static Resultado restaurar(Restauracion r, Database db, Candado candado) {
        var resultado = new Resultado[1];
        candado.exclusivo(() -> resultado[0] = restaurarBajoCandado(r, db));
        if (resultado[0] == null) {
            throw new DbException("No se restauró nada.", null);
        }
        return resultado[0];
    }

    private static Resultado restaurarBajoCandado(Restauracion r, Database db) {
        synchronized (db) {
            r.reclamar();
            if (new PeleaRepository(db).findActive().isPresent()) {
                throw new DbException("Hay una pelea sin cerrar. Ciérrala antes de restaurar un respaldo. "
                        + "No se restauró nada.", null);
            }
            var viva = db.file().toAbsolutePath().normalize();
            comprobarLibre(viva);
            var previa = nombreLibre(viva.getParent());
            pruebaDeFallos.accept("previa", null);
            try {
                guardar(viva, previa);
            } catch (DbException e) {
                throw new DbException("No se restauró: no se pudo guardar la copia de la base actual. "
                        + "La base no cambió. " + e.getMessage(), e);
            }
            verificarCopiaPrevia(previa);
            var antes = huella(db);
            var marca = marcarEnCopia(r);
            try {
                reemplazar(r.copia, viva, "reemplazo");
                pruebaDeFallos.accept("verificar", null);
                if (!restaurada(db, r.eventos, marca)) {
                    throw new DbException("La base restaurada no tiene lo que trae el respaldo.", null);
                }
            } catch (RuntimeException e) {
                if (!revertir(previa, viva, db, antes)) {
                    throw vueltaSinComprobar("No se pudo comprobar la vuelta atrás. La base puede haber quedado con el "
                            + "respaldo elegido. No borres «" + previa.getFileName() + "»: es la base anterior.", e);
                }
                throw new DbException("No se restauró: la base anterior sigue igual. La copia previa es «"
                        + previa.getFileName() + "».", e);
            }
            return new Resultado(previa, r.eventos);
        }
    }

    /**
     * Comprueba que ninguna otra conexión escribe en la base, con un {@code BEGIN IMMEDIATE} acotado por el tiempo de
     * espera. Si alguien la tiene, se rinde en {@link #BUSY_TIMEOUT_MS} con un mensaje claro y sin tocar nada. Sin esto,
     * el reemplazo pasaría por alto el bloqueo: la API de respaldo devuelve 0 y no cambia la base.
     */
    private static void comprobarLibre(Path viva) {
        var config = new SQLiteConfig();
        config.setBusyTimeout(BUSY_TIMEOUT_MS);
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + viva, config.toProperties());
                var st = c.createStatement()) {
            st.execute("BEGIN IMMEDIATE");
            st.execute("rollback"); // minúsculas: LabelsTest toma los literales en mayúsculas por tipos de evento
        } catch (SQLException e) {
            throw new DbException("La base está ocupada por otra conexión. No se restauró nada; vuelve a intentarlo.", e);
        }
    }

    /** Un nombre de respaldo que no existe todavía; nunca pisa un archivo. */
    private static Path nombreLibre(Path carpeta) {
        var base = PREFIJO + "antes-de-restaurar-" + LocalDateTime.now().format(FECHA) + ".db";
        var candidato = carpeta.resolve(base);
        for (int n = 2; Files.exists(candidato); n++) {
            candidato = carpeta.resolve(base.substring(0, base.length() - ".db".length()) + "-" + n + ".db");
        }
        return candidato;
    }

    private static void verificarCopiaPrevia(Path previa) {
        var config = new SQLiteConfig();
        config.setReadOnly(true);
        config.setBusyTimeout(BUSY_TIMEOUT_MS);
        String integridad = null;
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + previa, config.toProperties())) {
            integridad = primeraFila(c, "PRAGMA integrity_check");
        } catch (SQLException e) {
            integridad = null;
        }
        if (!"ok".equals(integridad)) {
            borrarArchivo(previa);
            throw new DbException("No se restauró: la copia de la base actual no se pudo verificar. "
                    + "La base no cambió.", null);
        }
    }

    /** Fila de bitácora que escribe una restauración: su id y su hora identifican esa restauración y no otra. */
    private record Marca(long id, long tiempo) {}

    /**
     * Escribe el marcador de bitácora en la copia (antes del reemplazo): queda en la base restaurada. Además, en las
     * peleas que no están cerradas, las llaves y las aprobaciones de la base anterior no valen: el lugar queda rechazado
     * y, para entrar, cada teléfono necesita una invitación nueva. Las tarjetas guardadas no se tocan.
     */
    private static Marca marcarEnCopia(Restauracion r) {
        long tiempo = System.currentTimeMillis();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + r.copia)) {
            try (var st = c.createStatement()) {
                // Un respaldo de versión actual puede venir en modo rollback: la base viva está en WAL y la copia lo
                // tiene que estar también, para que el reemplazo no le cambie el modo de journal.
                st.execute("PRAGMA journal_mode = WAL");
                st.executeUpdate("UPDATE judge_seat SET public_key = NULL, approved_ms = NULL, approved_by = NULL, "
                        + "connection = 'RECHAZADO' WHERE fight_id IN (SELECT id FROM fight WHERE state <> 'CERRADA')");
                // En una pelea cerrada la aprobación tampoco vale: si no, la siguiente pelea copiaría al teléfono
                // aprobado. Su clave pública se conserva, pero ya no entra sin un código nuevo.
                st.executeUpdate("UPDATE judge_seat SET approved_ms = NULL, approved_by = NULL "
                        + "WHERE fight_id IN (SELECT id FROM fight WHERE state = 'CERRADA')");
            }
            long id;
            try (var ps = c.prepareStatement("INSERT INTO funcion_log (funcion_id, type, detail, time_ms) "
                    + "VALUES (COALESCE((SELECT funcion_id FROM evento_abierto), "
                    + "(SELECT id FROM funcion ORDER BY created_ms DESC, id DESC LIMIT 1)), ?, ?, ?)")) {
                ps.setString(1, BITACORA_RESTAURADA);
                ps.setString(2, "Base restaurada desde un respaldo de " + cuantosEventos(r.eventos) + ".");
                ps.setLong(3, tiempo);
                ps.executeUpdate();
            }
            try (var st = c.createStatement();
                    var rs = st.executeQuery("SELECT last_insert_rowid()")) {
                rs.next();
                id = rs.getLong(1);
            }
            return new Marca(id, tiempo);
        } catch (SQLException e) {
            throw traducir(e);
        }
    }

    /**
     * Reemplaza {@code hacia} por {@code desde} con la API de respaldo de SQLite, por una segunda conexión: la conexión
     * de {@link Database} queda inactiva y sigue viendo lo nuevo en su siguiente lectura.
     */
    private static void reemplazar(Path desde, Path hacia, String paso) {
        var config = new SQLiteConfig();
        config.setBusyTimeout(BUSY_TIMEOUT_MS);
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + hacia, config.toProperties())) {
            pruebaDeFallos.accept(paso, c);
            int codigo = c.unwrap(SQLiteConnection.class).getDatabase().restore("main", desde.toString(), null);
            if (codigo != 0) {
                throw new DbException("No se pudo reemplazar la base. Sigue la anterior.", null);
            }
        } catch (SQLException e) {
            throw traducir(e);
        }
    }

    /**
     * Vuelve a poner la copia previa. Devuelve si la base quedó igual que {@code antes}: la API de respaldo puede no
     * copiar nada sin lanzar error (si otra conexión tiene la base), así que se comprueba el contenido, no el código.
     */
    private static boolean revertir(Path previa, Path viva, Database db, String antes) {
        try {
            reemplazar(previa, viva, "revertir");
            return antes.equals(huella(db));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Restauración hecha: la base tiene los eventos del respaldo y la fila de bitácora que escribió esta restauración
     * (mismo id y misma hora). Un {@code BASE_RESTAURADA} de una restauración anterior no sirve como prueba. Además,
     * la central tiene que poder cargar la base.
     */
    private static boolean restaurada(Database db, int eventos, Marca marca) {
        new RecoveryService(db).load();
        Boolean ok = db.inTransaction(c -> entero(c, "SELECT COUNT(*) FROM funcion") == eventos
                && entero(c, "SELECT COUNT(*) FROM funcion_log WHERE id = " + marca.id()
                        + " AND time_ms = " + marca.tiempo() + " AND type = '" + BITACORA_RESTAURADA + "'") == 1);
        return Boolean.TRUE.equals(ok);
    }

    /**
     * Huella del contenido de la base: un resumen SHA-256 de todas las filas de todas las tablas. Dos bases con el mismo
     * conteo pero distinto contenido dan huellas distintas.
     */
    private static String huella(Database db) {
        return db.inTransaction(c -> {
            var md = sha256();
            var tablas = new ArrayList<String>();
            try (var st = c.createStatement();
                    var rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name")) {
                while (rs.next()) {
                    tablas.add(rs.getString(1));
                }
            }
            for (var tabla : tablas) {
                md.update((tabla + "\n").getBytes(StandardCharsets.UTF_8));
                try (var st = c.createStatement();
                        var rs = st.executeQuery("SELECT * FROM \"" + tabla + "\" ORDER BY rowid")) {
                    int columnas = rs.getMetaData().getColumnCount();
                    while (rs.next()) {
                        for (int i = 1; i <= columnas; i++) {
                            md.update((rs.getString(i) + "\u0001").getBytes(StandardCharsets.UTF_8));
                        }
                        md.update((byte) '\n');
                    }
                }
            }
            return HexFormat.of().formatHex(md.digest());
        });
    }

    /** Columnas de texto que guardan un valor de enum: un valor que no esté en la lista hace que la central no arranque. */
    private record ColumnaEnum(String tabla, String columna, Class<? extends Enum<?>> tipo) {}

    private static final List<ColumnaEnum> COLUMNAS_ENUM = List.of(
            new ColumnaEnum("fight", "state", EstadoPelea.class),
            new ColumnaEnum("round", "state", EstadoRound.class),
            new ColumnaEnum("judge_seat", "connection", EstadoConexion.class),
            new ColumnaEnum("round_card", "state", EstadoTarjeta.class),
            new ColumnaEnum("round_card", "origin", OrigenTarjeta.class),
            new ColumnaEnum("termination", "reason", MotivoTerminacion.class),
            new ColumnaEnum("termination", "winner_corner", Esquina.class),
            new ColumnaEnum("result", "winner", Ganador.class),
            new ColumnaEnum("result", "decision_type", TipoDecision.class),
            new ColumnaEnum("result", "reason", MotivoTerminacion.class),
            new ColumnaEnum("card_version", "who", OrigenTarjeta.class));

    /**
     * Revisión de seguridad (B4): sobre la copia ya migrada, cada valor de enum tiene que estar en su lista y la central
     * tiene que poder cargar la pelea activa. DSK-151: además, cada resultado se tiene que poder leer y ningún contador
     * puede estar tan arriba que la base ya no admita tarjetas o líneas de bitácora. Si no, se rechaza antes de tocar la
     * base, con un texto fijo: el error de SQLite puede llevar la ruta del temporal.
     *
     * @return si trae una pelea sin cerrar
     */
    static boolean comprobarContenido(Path copia) {
        try (var db = Database.open(copia)) {
            for (var col : COLUMNAS_ENUM) {
                var validos = Arrays.stream(col.tipo().getEnumConstants())
                        .map(e -> "'" + ((Enum<?>) e).name() + "'")
                        .collect(Collectors.joining(", "));
                int malos = db.inTransaction(c -> entero(c, "SELECT COUNT(*) FROM " + col.tabla() + " WHERE "
                        + col.columna() + " NOT IN (" + validos + ")"));
                if (malos > 0) {
                    throw new DbException("El respaldo tiene un valor que SIGEBOX no reconoce en "
                            + col.tabla() + "." + col.columna() + ". No se restauró nada.", null);
                }
            }
            int fechasMalas = db.inTransaction(c -> fechasNoValidas(c));
            if (fechasMalas > 0) {
                throw new DbException("El respaldo tiene una fecha de evento que no existe. No se restauró nada.", null);
            }
            if (db.inTransaction(Respaldo::contadoresFueraDeRango)) {
                throw new DbException("El respaldo tiene un contador fuera de rango: la central ya no podría guardar "
                        + "tarjetas ni bitácora. No se restauró nada.", null);
            }
            comprobarResultados(db);
            new RecoveryService(db).load();
            return new PeleaRepository(db).findActive().isPresent();
        } catch (DbException e) {
            throw e.getCause() == null ? e : ilegible(e); // sin causa es un rechazo de aquí, con su texto
        } catch (RuntimeException e) {
            throw ilegible(e);
        }
    }

    private static DbException ilegible(Throwable causa) {
        return new DbException("El respaldo tiene datos que SIGEBOX no puede leer. No se restauró nada.", causa);
    }

    private static void migrarCopia(Path copia) {
        try {
            Database.open(copia).close();
        } catch (DbException e) {
            throw ilegible(e);
        }
    }

    /** Tablas con {@code AUTOINCREMENT}: con el contador o un id en el máximo de SQLite, el siguiente INSERT falla. */
    private static final List<String> CON_CONTADOR = List.of("card_version", "event_log", "funcion_log");

    /** Muy por encima de lo que la central puede llegar a escribir y muy por debajo del máximo de SQLite (2^63 − 1). */
    private static final long CONTADOR_MAXIMO = 1L << 53;

    private static boolean contadoresFueraDeRango(Connection c) throws SQLException {
        if (entero(c, "SELECT COUNT(*) FROM sqlite_sequence WHERE typeof(seq) <> 'integer' OR seq > "
                + CONTADOR_MAXIMO) > 0) {
            return true;
        }
        for (var tabla : CON_CONTADOR) {
            if (entero(c, "SELECT COUNT(*) FROM " + tabla + " WHERE id > " + CONTADOR_MAXIMO) > 0) {
                return true;
            }
        }
        return false;
    }

    /** Lee cada resultado como lo leerá la pantalla: totales y conteo van en JSON y pueden venir rotos. */
    private static void comprobarResultados(Database db) {
        var peleas = db.inTransaction(c -> {
            var ids = new ArrayList<String>();
            try (var st = c.createStatement(); var rs = st.executeQuery("SELECT fight_id FROM result")) {
                while (rs.next()) {
                    ids.add(rs.getString(1));
                }
            }
            return ids;
        });
        var resultados = new ResultadoRepository(db);
        for (var id : peleas) {
            var r = resultados.find(id).orElseThrow();
            if (r.totales() == null || r.totales().stream().anyMatch(Objects::isNull) || r.conteo() == null) {
                throw new DbException("El respaldo tiene un resultado incompleto. No se restauró nada.", null);
            }
        }
    }

    /** Lo que se dice antes de confirmar si el respaldo trae una pelea abierta (DSK-151). */
    private static final String AVISO_PELEA_ABIERTA = "Trae una pelea sin cerrar: quedará como estaba al guardar el "
            + "respaldo, sin las tarjetas que llegaron después.";

    /** Lo que se dice si el archivo no salió de «Guardar respaldo» (DSK-151). */
    private static final String AVISO_COPIA_A_MANO = "Parece una copia hecha a mano, no un respaldo guardado con "
            + "«Guardar respaldo»: puede faltarle lo último que se registró.";

    /**
     * Si la cabecera de SQLite dice modo WAL (bytes 18 y 19 en 2). «Guardar respaldo» nunca deja eso; la base viva
     * copiada a mano, sí, y lo último puede haberse quedado en su {@code -wal}.
     */
    private static boolean enModoWal(Path archivo) throws IOException {
        try (var in = Files.newInputStream(archivo)) {
            var cabecera = in.readNBytes(20);
            return cabecera.length == 20 && (cabecera[18] == 2 || cabecera[19] == 2);
        }
    }

    /** Cuántas fechas de evento no son una fecha real (ISO aaaa-mm-dd, con día y mes que existan). */
    private static int fechasNoValidas(Connection c) throws SQLException {
        int malas = 0;
        try (var st = c.createStatement(); var rs = st.executeQuery("SELECT date FROM funcion")) {
            while (rs.next()) {
                try {
                    LocalDate.parse(rs.getString(1));
                } catch (DateTimeParseException e) {
                    malas++;
                }
            }
        }
        return malas;
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Esta Java no tiene SHA-256", e);
        }
    }

    private static void rechazarMismaBase(Path viva, Path origen) {
        boolean igualAUno = List.of("", "-wal", "-shm", "-journal").stream()
                .anyMatch(sufijo -> mismoArchivo(viva.resolveSibling(viva.getFileName() + sufijo), origen));
        if (igualAUno) {
            throw new DbException("Ese archivo es la base de datos en uso. Elige un respaldo guardado con "
                    + "«Guardar respaldo».", null);
        }
    }

    private static Chequeo validar(Path copia, Path carpeta) {
        var config = new SQLiteConfig();
        config.setReadOnly(true);
        config.setBusyTimeout(BUSY_TIMEOUT_MS);
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + copia, config.toProperties())) {
            try (var st = c.createStatement()) {
                st.execute("PRAGMA trusted_schema = OFF");
            }
            // Primero la estructura: el esquema entero (tablas, índices, triggers, vistas) se compara con el de cada versión
            // conocida, sin consultar datos del archivo. Lo que no coincide se rechaza sin ejecutarlo ni leerlo.
            int version = versionPorEstructura(c, carpeta);
            if (version == 0) {
                throw rechazoPorEstructura(c);
            }
            // Solo ahora, con la estructura ya comprobada, se lee la versión registrada: debe coincidir con ella.
            int registrada = entero(c, "SELECT COALESCE(MAX(version), 0) FROM schema_version");
            if (registrada > Database.MIGRATIONS.size()) {
                throw new DbException("Este respaldo es de una versión más nueva de SIGEBOX. "
                        + "Actualiza la central antes de restaurarlo. No se restauró nada.", null);
            }
            if (registrada != version) {
                throw new DbException("No es un respaldo de SIGEBOX: su historial de versiones no cuadra con su "
                        + "estructura. No se restauró nada.", null);
            }
            if (!"ok".equals(primeraFila(c, "PRAGMA integrity_check"))) {
                throw new DbException("El respaldo está dañado y no se puede restaurar. No se restauró nada.", null);
            }
            if (primeraFila(c, "PRAGMA foreign_key_check") != null) {
                throw new DbException("El respaldo tiene datos que no cuadran entre sí. No se restauró nada.", null);
            }
            int eventos = entero(c, "SELECT COUNT(*) FROM funcion");
            if (eventos == 0) {
                throw new DbException("El respaldo no tiene eventos. No se restauró nada.", null);
            }
            return new Chequeo(version, eventos);
        } catch (SQLException e) {
            throw new DbException("No se puede leer el archivo: está dañado o no es un respaldo de SIGEBOX. "
                    + "No se restauró nada.", e);
        }
    }

    /**
     * La versión cuyo esquema es exactamente el de este archivo, o 0. Solo compara la estructura (sqlite_master); no lee
     * ninguna tabla del archivo, ni {@code schema_version}.
     */
    private static int versionPorEstructura(Connection c, Path carpeta) throws SQLException {
        var actual = esquemaDe(c);
        for (int version = 1; version <= Database.MIGRATIONS.size(); version++) {
            if (actual.equals(esquemaDeReferencia(version, carpeta))) {
                return version;
            }
        }
        return 0;
    }

    /**
     * Rechazo de un archivo cuya estructura no es la de ninguna versión conocida. Solo si {@code schema_version} tiene
     * exactamente el DDL de la app se lee su versión, para decir que es de una versión más nueva; cualquier otra
     * definición (generada, virtual, con otro texto) no se lee.
     */
    private static DbException rechazoPorEstructura(Connection c) throws SQLException {
        if (tablaDeVersiones(c)) {
            int version = entero(c, "SELECT COALESCE(MAX(version), 0) FROM schema_version");
            if (version > Database.MIGRATIONS.size()) {
                return new DbException("Este respaldo es de una versión más nueva de SIGEBOX. "
                        + "Actualiza la central antes de restaurarlo. No se restauró nada.", null);
            }
        }
        return new DbException("No es un respaldo de SIGEBOX: su estructura no es la de una versión conocida. "
                + "No se restauró nada.", null);
    }

    /**
     * Verdadero si {@code schema_version} tiene exactamente el SQL que crea {@link #DDL_VERSIONES}. SQLite guarda el texto
     * de la definición tal cual, así que cualquier cambio (una columna generada, otro espacio) da falso.
     */
    private static boolean tablaDeVersiones(Connection c) throws SQLException {
        try (var st = c.createStatement();
                var rs = st.executeQuery("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'schema_version'")) {
            if (!rs.next()) {
                return false;
            }
            return Objects.equals(rs.getString(1), sqlDeVersiones());
        }
    }

    /** El SQL que SQLite guarda para {@link #DDL_VERSIONES}, creado en una base en memoria. */
    private static String sqlDeVersiones() throws SQLException {
        try (Connection m = DriverManager.getConnection("jdbc:sqlite::memory:");
                var st = m.createStatement()) {
            st.execute(DDL_VERSIONES);
            try (var rs = st.executeQuery("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'schema_version'")) {
                rs.next();
                return rs.getString(1);
            }
        }
    }

    private static List<String> esquemaDeReferencia(int version, Path carpeta) throws SQLException {
        // Un archivo por versión: cada una se construye desde cero y ninguna pisa a otra.
        var referencia = carpeta.resolve("referencia-" + version + ".db");
        try (Connection r = DriverManager.getConnection("jdbc:sqlite:" + referencia)) {
            try (var st = r.createStatement()) {
                st.execute(DDL_VERSIONES);
                for (int i = 0; i < version; i++) {
                    for (var sentencia : Database.statements(recurso("/db/" + Database.MIGRATIONS.get(i)))) {
                        st.execute(sentencia);
                    }
                }
            }
            return esquemaDe(r);
        }
    }

    private static List<String> esquemaDe(Connection c) throws SQLException {
        var filas = new ArrayList<String>();
        try (var st = c.createStatement();
                var rs = st.executeQuery("SELECT type, name, tbl_name, COALESCE(sql, '') FROM sqlite_master "
                        + "ORDER BY type, name, tbl_name, sql")) {
            while (rs.next()) {
                filas.add(rs.getString(1) + "\u0001" + rs.getString(2) + "\u0001" + rs.getString(3) + "\u0001"
                        + rs.getString(4));
            }
        }
        return filas;
    }

    private static String recurso(String ruta) {
        try (InputStream in = Respaldo.class.getResourceAsStream(ruta)) {
            if (in == null) {
                throw new DbException("falta la migración " + ruta, null);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DbException("no se pudo leer la migración", e);
        }
    }

    private static int entero(Connection c, String sql) throws SQLException {
        try (var st = c.createStatement(); var rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static String primeraFila(Connection c, String sql) throws SQLException {
        try (var st = c.createStatement(); var rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static void borrarArchivo(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            // Sin a quién avisar: el archivo lleva el prefijo de respaldo y la app no lo usa.
        }
    }

    /** Lo que crea una restauración en su carpeta temporal: la copia de trabajo, la referencia de esquema y sus archivos. */
    private static final Pattern ARCHIVOS_DE_RESTAURACION =
            Pattern.compile("(respaldo|referencia-\\d+)\\.db(-wal|-shm|-journal)?");

    /** Carpeta de verdad: ni un enlace simbólico ni una unión de carpetas (en Windows, un «other»), ni un archivo. */
    private static boolean esCarpetaReal(Path p) {
        try {
            var atributos = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            return atributos.isDirectory() && !atributos.isSymbolicLink() && !atributos.isOther();
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Borra la carpeta temporal de una restauración: solo los archivos que creó la restauración y la carpeta si se queda
     * vacía. No recorre el árbol: una unión o un enlace dentro no se sigue, y lo que haya detrás no se toca. Un archivo
     * ajeno se queda, y la carpeta con él; el barrido de arranque lo vuelve a intentar.
     */
    private static void borrarCarpeta(Path carpeta) {
        if (carpeta == null || !esCarpetaReal(carpeta)) {
            return;
        }
        try (var entradas = Files.newDirectoryStream(carpeta)) {
            for (var p : entradas) {
                if (ARCHIVOS_DE_RESTAURACION.matcher(p.getFileName().toString()).matches() && esArchivoRegular(p)) {
                    borrarArchivo(p);
                }
            }
        } catch (IOException e) {
            return;
        }
        try {
            Files.delete(carpeta); // solo si está vacía; si no, la deja
        } catch (IOException e) {
            // Queda algo que no creó la restauración: se deja.
        }
    }

    private static boolean esArchivoRegular(Path p) {
        try {
            return Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isRegularFile();
        } catch (IOException e) {
            return false;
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
