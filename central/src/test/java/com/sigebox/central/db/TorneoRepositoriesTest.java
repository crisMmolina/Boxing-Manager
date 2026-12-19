package com.sigebox.central.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.CombateRepository.CombateRow;
import com.sigebox.central.db.ConcentradoRepository.FilaRow;
import com.sigebox.central.db.DivisionRepository.DivisionRow;
import com.sigebox.central.db.LlaveRepository.LlaveRow;
import com.sigebox.central.db.LlaveRepository.LugarRow;
import com.sigebox.central.db.LlaveRepository.SorteoRow;
import com.sigebox.central.db.PeleadorRepository.PeleadorRow;
import com.sigebox.central.db.ResultadoPapelRepository.ResultadoPapelRow;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-074: la migración V5 (solo agrega las tablas del torneo) y un repositorio por tabla. Datos inventados. */
class TorneoRepositoriesTest {

    private static final List<String> TABLAS = List.of("concentrado_fila", "peleador", "division", "llave",
            "llave_lugar", "sorteo_log", "combate", "resultado_papel");

    @TempDir
    Path dir;

    @Test
    void unaBaseV4ConCarteleraPlanaMigraAV5SinPerderNada() throws Exception {
        var file = dir.resolve("v4.db");
        baseV4(file);

        try (var db = Database.open(file)) {
            assertEquals("V5__torneos.sql", Database.MIGRATIONS.get(4));
            assertEquals(Database.MIGRATIONS.size(), db.schemaVersion());
            assertEquals(TABLAS, tablasDelTorneo(db));

            var funciones = new FuncionRepository(db);
            var f = funciones.find("F1").orElseThrow();
            assertEquals("Evento de prueba", f.nombre());
            assertEquals("2026-05-01", f.fecha());
            var card = funciones.card("F1");
            assertEquals(2, card.size());
            assertEquals("Ana", card.get(0).roja());
            assertEquals("P1", card.get(0).peleaId());
            assertEquals("Carla", card.get(1).roja());
            assertEquals(List.of("CARTELERA"), funciones.bitacora("F1"));
            var pelea = new PeleaRepository(db).find("P1").orElseThrow();
            assertEquals("Ana", pelea.esquinaRoja());
            assertEquals(EstadoPelea.TERMINADA, pelea.estado());
            assertEquals(1, new DescuentoRepository(db).byPelea("P1").size());
            assertEquals(1, new DesempateRepository(db).byPelea("P1").size());
        }
    }

    @Test
    void cadaRepositorioGuardaYLeeSusFilasYTodoSeLeeIgualAlReabrir() {
        var file = dir.resolve("torneo.db");
        Leido antes;
        try (var db = Database.open(file)) {
            new FuncionRepository(db).save(new FuncionRepository.FuncionRow("F1", "Copa", "2026-06-01", 3, 3));
            new PeleaRepository(db).save(new Pelea("P1", "Ana", "Bea", 3, 3, EstadoPelea.CREADA, "2026-06-01"));

            var concentrado = new ConcentradoRepository(db);
            var filas = List.of(
                    new FilaRow("F1", 2, "Ana", "Club Norte", "F", "Juvenil", "48", "OK", null),
                    new FilaRow("F1", 3, "Bea", "Club Sur", "F", "Juvenil", "48", "OK", null),
                    new FilaRow("F1", 4, "Ana", "Club Norte", "F", "Juvenil", "48", "APARTADA", "repetida"),
                    new FilaRow("F1", 5, null, null, "F", null, "999", "DESCARTADA", "incompleta"));
            concentrado.reemplazar("F1", filas);
            assertEquals(filas, concentrado.filas("F1"));
            concentrado.cambiarEstado("F1", 4, "DESCARTADA", "repetida; descartada a mano");
            assertEquals("DESCARTADA", concentrado.filas("F1").get(2).estado());

            var peleadores = new PeleadorRepository(db);
            long ana = peleadores.save(new PeleadorRow(0, "F1", "Ana", "Club Norte", "F", "Juvenil", "48", false));
            long bea = peleadores.save(new PeleadorRow(0, "F1", "Bea", "Club Sur", "F", "Juvenil", "48", false));
            long eva = peleadores.save(new PeleadorRow(0, "F1", "Eva", null, "F", "Juvenil", "48", false));
            peleadores.update(new PeleadorRow(eva, "F1", "Eva", "Club Este", "F", "Juvenil", "48", false));
            peleadores.darDeBaja(eva);
            assertEquals(Optional.of(new PeleadorRow(eva, "F1", "Eva", "Club Este", "F", "Juvenil", "48", true)),
                    peleadores.find(eva));
            assertEquals(3, peleadores.byFuncion("F1").size());

            var divisiones = new DivisionRepository(db);
            long d1 = divisiones.save(new DivisionRow(0, "F1", "F", "Juvenil", "48", "Juvenil femenil 48 kg", 1));
            long d2 = divisiones.save(new DivisionRow(0, "F1", "F", "Juvenil", "52", "Juvenil femenil 52", 2));
            divisiones.update(new DivisionRow(d2, "F1", "F", "Juvenil", "52", "Juvenil femenil 52 kg", 2));
            assertEquals(List.of("Juvenil femenil 48 kg", "Juvenil femenil 52 kg"),
                    divisiones.byFuncion("F1").stream().map(DivisionRow::nombre).toList());

            var llaves = new LlaveRepository(db);
            llaves.guardar(d1, 2);
            assertEquals(Optional.of(new LlaveRow(d1, 2, null, 0, false, null, null)), llaves.find(d1));
            assertEquals(1, llaves.registrarSorteo(d1, 11L, List.of(new LugarRow(1, bea), new LugarRow(2, ana)), 100));
            assertEquals(2, llaves.registrarSorteo(d1, 22L, List.of(new LugarRow(1, ana), new LugarRow(2, bea)), 200));
            assertEquals(List.of(new SorteoRow(1, 11L, 100), new SorteoRow(2, 22L, 200)), llaves.sorteos(d1));
            llaves.bloquear(d1, 300, "botón Bloquear sorteo");
            llaves.intercambiar(d1, 1, 2);
            assertEquals(List.of(new LugarRow(1, bea), new LugarRow(2, ana)), llaves.lugares(d1));

            var combates = new CombateRepository(db);
            long c1 = combates.save(new CombateRow(0, d1, 1, 1, null, null, null, null, false));
            combates.programar(c1, 1, 3, 7, true);
            combates.asignarPelea(c1, "P1");
            long c2 = combates.save(new CombateRow(0, d1, 2, 1, null, null, null, null, false));
            assertEquals(Optional.of(new CombateRow(c1, d1, 1, 1, 1, 3, 7, "P1", true)), combates.find(c1));
            assertEquals(Optional.of(c1), combates.findByPelea("P1").map(CombateRow::id));
            assertEquals(List.of(c1), combates.bySesion("F1", 1).stream().map(CombateRow::id).toList());

            var papel = new ResultadoPapelRepository(db);
            long r1 = papel.save(new ResultadoPapelRow(0, c2, "AZUL", "WP", null, "3:2", "{\"roja\":[28]}",
                    "[\"Juez A\"]", 400, false, null, null));
            assertEquals("AZUL", papel.vigente(c2).orElseThrow().ganador());

            antes = leer(db, d1, c1, c2, r1);
            assertEquals(4, antes.filas().size());
        }
        try (var db = Database.open(file)) {
            assertEquals(Database.MIGRATIONS.size(), db.schemaVersion());
            var despues = leer(db, antes.divisiones().get(0).id(), antes.combates().get(0).id(),
                    antes.combates().get(1).id(), antes.resultados().get(0).id());
            assertEquals(antes, despues);
            assertEquals(new LlaveRow(despues.divisiones().get(0).id(), 2, 22L, 2, true, 300L,
                    "botón Bloquear sorteo"), despues.llave());
        }
    }

    @Test
    void elCombateApuntaAUnaPeleaQueExisteYNoSeRepite() {
        try (var db = Database.open(dir.resolve("combate.db"))) {
            new FuncionRepository(db).save(new FuncionRepository.FuncionRow("F1", null, "2026-06-01", 3, 3));
            new PeleaRepository(db).save(new Pelea("P1", "Ana", "Bea", 3, 3, EstadoPelea.CREADA, "2026-06-01"));
            long d = new DivisionRepository(db).save(new DivisionRow(0, "F1", "M", "Elite", "60", "Elite 60", 1));
            var combates = new CombateRepository(db);
            long c1 = combates.save(new CombateRow(0, d, 1, 1, null, null, null, null, false));
            long c2 = combates.save(new CombateRow(0, d, 1, 2, null, null, null, null, false));

            assertThrows(DbException.class, () -> combates.asignarPelea(c1, "NO-EXISTE"));
            assertEquals(Optional.of(new CombateRow(c1, d, 1, 1, null, null, null, null, false)), combates.find(c1));
            combates.asignarPelea(c1, "P1");
            assertThrows(DbException.class, () -> combates.asignarPelea(c2, "P1"));
            assertThrows(DbException.class,
                    () -> combates.save(new CombateRow(0, d, 1, 1, null, null, null, null, false)));
            assertThrows(DbException.class,
                    () -> combates.save(new CombateRow(0, 999, 1, 1, null, null, null, null, false)));
            assertEquals(List.of(c1, c2), combates.byDivision(d).stream().map(CombateRow::id).toList());
        }
    }

    @Test
    void unResultadoDePapelSeAnulaConMotivoYNuncaSeBorra() {
        var file = dir.resolve("papel.db");
        long c;
        long r1;
        long r2;
        try (var db = Database.open(file)) {
            new FuncionRepository(db).save(new FuncionRepository.FuncionRow("F1", null, "2026-06-01", 3, 3));
            long d = new DivisionRepository(db).save(new DivisionRow(0, "F1", "M", "Elite", "60", "Elite 60", 1));
            c = new CombateRepository(db).save(new CombateRow(0, d, 1, 1, null, null, null, null, false));
            var papel = new ResultadoPapelRepository(db);
            r1 = papel.save(new ResultadoPapelRow(0, c, "ROJA", "RSC", 2, null, null, null, 10, false, null, null));
            // Solo un resultado vigente por combate.
            assertThrows(DbException.class, () -> papel.save(
                    new ResultadoPapelRow(0, c, "AZUL", "WO", null, null, null, null, 11, false, null, null)));
            assertThrows(IllegalArgumentException.class, () -> papel.anular(r1, " ", 12));
            papel.anular(r1, "el round era el 3", 13);
            assertEquals(Optional.empty(), papel.vigente(c));
            r2 = papel.save(new ResultadoPapelRow(0, c, "ROJA", "RSC", 3, null, null, null, 14, false, null, null));
        }
        try (var db = Database.open(file)) {
            var papel = new ResultadoPapelRepository(db);
            assertEquals(List.of(
                    new ResultadoPapelRow(r1, c, "ROJA", "RSC", 2, null, null, null, 10, true, "el round era el 3", 13L),
                    new ResultadoPapelRow(r2, c, "ROJA", "RSC", 3, null, null, null, 14, false, null, null)),
                    papel.byCombate(c));
            assertEquals(r2, papel.vigente(c).orElseThrow().id());
        }
    }

    @Test
    void lasTablasDelTorneoRechazanValoresInvalidos() {
        try (var db = Database.open(dir.resolve("checks.db"))) {
            new FuncionRepository(db).save(new FuncionRepository.FuncionRow("F1", null, "2026-06-01", 3, 3));
            long d = new DivisionRepository(db).save(new DivisionRow(0, "F1", "M", "Elite", "60", "Elite 60", 1));
            long c = new CombateRepository(db).save(new CombateRow(0, d, 1, 1, null, null, null, null, false));
            var papel = new ResultadoPapelRepository(db);
            assertThrows(DbException.class, () -> new ConcentradoRepository(db).reemplazar("F1",
                    List.of(new FilaRow("F1", 1, "Ana", "X", "F", "J", "48", "QUIZA", null))));
            assertThrows(DbException.class, () -> new PeleadorRepository(db).save(
                    new PeleadorRow(0, "NO-EXISTE", "Ana", null, "F", "J", "48", false)));
            assertThrows(DbException.class, () -> papel.save(
                    new ResultadoPapelRow(0, c, "ROJA", "NOCAUT", null, null, null, null, 1, false, null, null)));
            assertThrows(DbException.class, () -> papel.save(
                    new ResultadoPapelRow(0, c, "VERDE", "WP", null, null, null, null, 1, false, null, null)));
            // DWO: no gana nadie; cualquier otro método tiene ganador.
            assertThrows(DbException.class, () -> papel.save(
                    new ResultadoPapelRow(0, c, "ROJA", "DWO", null, null, null, null, 1, false, null, null)));
            assertThrows(DbException.class, () -> papel.save(
                    new ResultadoPapelRow(0, c, "NINGUNO", "WO", null, null, null, null, 1, false, null, null)));
            assertThrows(DbException.class, () -> papel.save(
                    new ResultadoPapelRow(0, c, "ROJA", "RSC", 13, null, null, null, 1, false, null, null)));
            assertTrue(papel.byCombate(c).isEmpty());
            long dwo = papel.save(new ResultadoPapelRow(0, c, "NINGUNO", "DWO", null, null, null, null, 1, false,
                    null, null));
            assertEquals(Optional.of(dwo), papel.vigente(c).map(ResultadoPapelRow::id));
        }
    }

    /** Todo lo que se escribió en la prueba de ida y vuelta, leído con los repositorios. */
    private record Leido(List<FilaRow> filas, List<PeleadorRow> peleadores, List<DivisionRow> divisiones,
            LlaveRow llave, List<LugarRow> lugares, List<SorteoRow> sorteos, List<CombateRow> combates,
            List<ResultadoPapelRow> resultados) {}

    private static Leido leer(Database db, long d1, long c1, long c2, long r1) {
        var combates = new ArrayList<CombateRow>(new CombateRepository(db).byDivision(d1));
        var llaves = new LlaveRepository(db);
        var papel = new ResultadoPapelRepository(db);
        var leido = new Leido(new ConcentradoRepository(db).filas("F1"), new PeleadorRepository(db).byFuncion("F1"),
                new DivisionRepository(db).byFuncion("F1"), llaves.find(d1).orElse(null), llaves.lugares(d1),
                llaves.sorteos(d1), combates, papel.byCombate(c2));
        assertEquals(List.of(c1, c2), combates.stream().map(CombateRow::id).toList());
        assertEquals(r1, leido.resultados().get(0).id());
        return leido;
    }

    private static List<String> tablasDelTorneo(Database db) {
        return db.inTransaction(c -> {
            var out = new ArrayList<String>();
            for (var t : TABLAS) {
                try (var ps = c.prepareStatement("SELECT name FROM sqlite_master WHERE type = 'table' AND name = ?")) {
                    ps.setString(1, t);
                    try (var rs = ps.executeQuery()) {
                        if (rs.next()) {
                            out.add(rs.getString(1));
                        }
                    }
                }
            }
            return out;
        });
    }

    /** Deja en disco una base como la dejaba la versión con V1–V4, con un evento de cartelera plana. */
    private static void baseV4(Path file) throws SQLException, IOException {
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + file); var st = c.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE schema_version (
                        version INTEGER PRIMARY KEY, name TEXT NOT NULL, applied_ms INTEGER NOT NULL)
                    """);
            var nombres = List.of("V1__init.sql", "V2__funcion.sql", "V3__eventos.sql", "V4__desempate.sql");
            for (int i = 0; i < nombres.size(); i++) {
                aplicar(c, nombres.get(i));
                st.executeUpdate("INSERT INTO schema_version VALUES (" + (i + 1) + ", '" + nombres.get(i) + "', 1)");
            }
            st.executeUpdate("""
                    INSERT INTO fight (id, red_corner, blue_corner, rounds, judges, state, date, created_ms)
                    VALUES ('P1', 'Ana', 'Bea', 3, 3, 'TERMINADA', '2026-05-01', 1)
                    """);
            st.executeUpdate("""
                    INSERT INTO funcion (id, nombre, date, base_rounds, base_judges, created_ms)
                    VALUES ('F1', 'Evento de prueba', '2026-05-01', 3, 3, 1)
                    """);
            st.executeUpdate("""
                    INSERT INTO funcion_card (funcion_id, position, red_corner, blue_corner, skipped, fight_id)
                    VALUES ('F1', 1, 'Ana', 'Bea', 0, 'P1'), ('F1', 2, 'Carla', 'Dora', 0, NULL)
                    """);
            st.executeUpdate("""
                    INSERT INTO funcion_log (funcion_id, type, detail, time_ms) VALUES ('F1', 'CARTELERA', '-', 1)
                    """);
            st.executeUpdate("""
                    INSERT INTO descuento (fight_id, round, esquina, created_ms) VALUES ('P1', 2, 'ROJA', 1)
                    """);
            st.executeUpdate("""
                    INSERT INTO desempate (fight_id, judge, esquina, estado, time_ms) VALUES ('P1', 1, 'AZUL', 'CAPTURADA', 1)
                    """);
        }
    }

    private static void aplicar(Connection c, String name) throws SQLException, IOException {
        try (var in = Database.class.getResourceAsStream("/db/" + name); var st = c.createStatement()) {
            for (var sql : Database.statements(new String(in.readAllBytes(), StandardCharsets.UTF_8))) {
                st.executeUpdate(sql);
            }
        }
    }
}
