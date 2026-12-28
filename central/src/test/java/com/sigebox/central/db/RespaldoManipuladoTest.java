package com.sigebox.central.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.FuncionRepository.FuncionRow;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.ui.inicio.RespaldoAccion;
import com.sigebox.core.model.EstadoPelea;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-151: un respaldo cuyos datos dejarían a la central sin guardar tarjetas, o sin poder leer un resultado, se rechaza
 * antes de tocar la base; y lo que la mesa debe saber del respaldo se dice antes de confirmar.
 */
class RespaldoManipuladoTest {

    private static final String TOPE = "9223372036854775807";

    @TempDir
    Path dir;

    private Path base;
    private int numero;

    @BeforeEach
    void baseEnUso() throws Exception {
        base = conPelea("sigebox.db", EstadoPelea.CERRADA);
    }

    /** Una base cerrada con un evento y una pelea en {@code estado}; después corre {@code sentencias}. */
    private Path conPelea(String nombre, EstadoPelea estado, String... sentencias) throws Exception {
        var archivo = dir.resolve(nombre);
        try (var db = Database.open(archivo)) {
            new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada uno", "2026-05-01", 6, 3));
            var pelea = new FightService(db, new SeatTokens()).create("Rojo de prueba", "Azul de prueba", 3, 3);
            new PeleaRepository(db).updateEstado(pelea.id(), estado);
            db.inTransaction(c -> {
                try (var st = c.createStatement()) {
                    for (var sql : sentencias) {
                        assertTrue(st.executeUpdate(sql) > 0, "la sentencia toca una fila: " + sql);
                    }
                }
                return null;
            });
        }
        return archivo;
    }

    private String rechazo(String... sentencias) throws Exception {
        var respaldo = conPelea("respaldo-" + ++numero + ".db", EstadoPelea.CERRADA, sentencias);
        var error = assertThrows(DbException.class, () -> Respaldo.preparar(respaldo, base).close(),
                String.join("; ", sentencias));
        assertTrue(error.getMessage().contains("No se restauró nada"), error.getMessage());
        assertFalse(error.getMessage().contains("espacio"), error.getMessage());
        return error.getMessage();
    }

    private static String resultado(String tipo, String totales, String conteo) {
        return "INSERT INTO result (fight_id, winner, decision_type, reason, totals_json, count_json, computed_ms) "
                + "SELECT id, 'ROJA', " + tipo + ", NULL, " + totales + ", " + conteo + ", 1 FROM fight";
    }

    private static final String CONTEO = "'{\"enviadas\":3,\"tardias\":0,\"capturadas\":0,\"corregidas\":0}'";

    @Test
    void unContadorAlTopeSeRechaza() throws Exception {
        var version = "INSERT INTO card_version (id, fight_id, judge, round, red_after, blue_after, who, time_ms) "
                + "SELECT " + TOPE + ", id, 1, 1, 10, 9, 'JUEZ', 1 FROM fight";
        var evento = "INSERT INTO event_log (id, type, time_ms) VALUES (" + TOPE + ", 'X', 1)";
        var funcion = "INSERT INTO funcion_log (id, funcion_id, type, detail, time_ms) VALUES (" + TOPE
                + ", 'ev-1', 'X', 'x', 1)";
        for (var sql : List.of(version, evento, funcion)) {
            var tabla = sql.split(" ")[2];
            assertTrue(rechazo(sql).contains("contador"), tabla);
            // El contador bajado a mano y el id al tope: el siguiente INSERT también falla.
            rechazo(sql, "UPDATE sqlite_sequence SET seq = 1 WHERE name = '" + tabla + "'");
            // Solo el contador al tope, con ids normales.
            rechazo(sql.replace(TOPE, "1000"),
                    "UPDATE sqlite_sequence SET seq = " + TOPE + " WHERE name = '" + tabla + "'");
        }
        rechazo("INSERT INTO sqlite_sequence (name, seq) VALUES ('card_version', 'texto')");
    }

    @Test
    void unResultadoIlegibleSeRechaza() throws Exception {
        rechazo(resultado("'BASURA'", "'[]'", CONTEO));
        rechazo(resultado("NULL", "'no json'", CONTEO));
        rechazo(resultado("NULL", "'null'", CONTEO));
        rechazo(resultado("NULL", "'[null]'", CONTEO));
        rechazo(resultado("NULL", "'[]'", "'null'"));
    }

    @Test
    void unResultadoNormalSeAceptaSinAvisos() throws Exception {
        var respaldo = conPelea("normal.db", EstadoPelea.CERRADA, resultado("NULL",
                "'[{\"juez\":1,\"nombre\":\"Juez inventado\",\"rojo\":30,\"azul\":27,\"ganador\":\"ROJA\"}]'", CONTEO));
        var guardado = dir.resolve("guardado.db");
        Respaldo.guardar(respaldo, guardado);

        try (var r = Respaldo.preparar(guardado, base)) {
            assertEquals(List.of(), r.avisos());
        }
    }

    @Test
    void seAvisaSiTraeUnaPeleaSinCerrar() throws Exception {
        var abierta = dir.resolve("abierta-guardada.db");
        Respaldo.guardar(conPelea("abierta.db", EstadoPelea.EN_CURSO), abierta);

        try (var r = Respaldo.preparar(abierta, base)) {
            assertEquals(1, r.avisos().size(), r.avisos().toString());
            var texto = RespaldoAccion.avisoRestaurar(r);
            assertTrue(texto.contains("pelea sin cerrar"), texto);
            assertTrue(texto.contains("1 evento"), texto);
        }
    }

    @Test
    void seAvisaSiUnaCopiaAManoPudoPerderLoUltimo() throws Exception {
        var aMano = dir.resolve("a-mano.db");
        try (var db = Database.open(base)) {
            new FuncionRepository(db).save(new FuncionRow("ev-2", "Velada dos", "2026-05-02", 6, 3));
            Files.copy(base, aMano); // sin su -wal: la velada dos no va
        }
        try (var r = Respaldo.preparar(aMano, base)) {
            assertEquals(1, r.eventos());
            var texto = RespaldoAccion.avisoRestaurar(r);
            assertTrue(texto.contains("copia hecha a mano"), texto);
        }
    }

    @Test
    void ningunMensajeDiceLaRutaTemporal() throws Exception {
        var malo = Files.writeString(dir.resolve("no-es-una-base.db"), "x".repeat(5000));

        var error = assertThrows(DbException.class, () -> Respaldo.comprobarContenido(malo));

        assertFalse(error.getMessage().contains("no-es-una-base"), error.getMessage());
        assertTrue(error.getMessage().contains("No se restauró nada"), error.getMessage());
    }

    @Test
    void alArrancarSeBorraElRespaldoAMediasJuntoALaBase() throws Exception {
        var ahora = Instant.now();
        var viejo = FileTime.from(ahora.minus(Duration.ofHours(25)));
        var carpeta = Files.createDirectory(dir.resolve("datos"));
        var medias = Files.writeString(carpeta.resolve(".sigebox-respaldo-123456789.tmp"), "x");
        var diario = Files.writeString(carpeta.resolve(".sigebox-respaldo-123456789.tmp-journal"), "x");
        var reciente = Files.writeString(carpeta.resolve(".sigebox-respaldo-987654321.tmp"), "x");
        var quedan = List.of(Files.writeString(carpeta.resolve("sigebox.db"), "x"),
                Files.writeString(carpeta.resolve("sigebox-respaldo-antes-de-restaurar-2026-05-01-1200.db"), "x"),
                Files.writeString(carpeta.resolve(".sigebox-respaldo-notas.tmp"), "x"),
                Files.writeString(carpeta.resolve(".sigebox-respaldo-123.tmp.txt"), "x"),
                Files.createDirectory(carpeta.resolve(".sigebox-respaldo-555.tmp")));
        for (var p : List.of(medias, diario)) {
            Files.setLastModifiedTime(p, viejo);
        }
        for (var p : quedan) {
            Files.setLastModifiedTime(p, viejo);
        }

        assertEquals(2, Respaldo.barrerRespaldosAMedias(carpeta, ahora));

        assertFalse(Files.exists(medias));
        assertFalse(Files.exists(diario));
        assertTrue(Files.exists(reciente), "otra central podría estar guardando");
        for (var p : quedan) {
            assertTrue(Files.exists(p), p.getFileName().toString());
        }
        assertEquals(0, Respaldo.barrerRespaldosAMedias(dir.resolve("no-existe"), ahora));
    }
}
