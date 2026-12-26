package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.inicio.InicioQuery;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.LugarJuez;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-127 (spec 014 §D, ADR 0011): el evento abierto se guarda y toda la central sigue a ese, no al más nuevo. Datos
 * inventados.
 */
class EventoAbiertoTest {

    @TempDir
    Path dir;

    private Path archivo;
    private Database db;
    private FuncionService funciones;
    private String primero;
    private String segundo;

    @BeforeEach
    void dosEventos() {
        archivo = dir.resolve("sigebox.db");
        abrirBase();
        primero = crear("Copa Uno", "Ana Ficticia", "Berta Ficticia");
        segundo = crear("Copa Dos", "Carla Ficticia", "Dora Ficticia");
    }

    @AfterEach
    void cerrar() {
        db.close();
    }

    private void abrirBase() {
        db = Database.open(archivo);
        funciones = new FuncionService(db, new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20)));
    }

    private String crear(String nombre, String roja, String azul) {
        return funciones.crear(nombre, LocalDate.of(2026, 12, 20), 3, 3,
                List.of(new Esquinas(roja, azul), new Esquinas(roja + " Dos", azul + " Dos"))).id();
    }

    private Optional<String> abierto() {
        return new FuncionQuery(db).latest();
    }

    /** El evento que Inicio marca como el de trabajo. */
    private List<String> marcadosEnInicio() {
        return new InicioQuery(db, funciones).eventos().stream().filter(InicioQuery.Evento::ultimo)
                .map(InicioQuery.Evento::id).toList();
    }

    @Test
    void alAbrirUnEventoAnteriorTodoSigueAEse() {
        assertEquals(Optional.of(segundo), abierto(), "crear un evento lo deja abierto");

        funciones.abrir(primero);

        assertEquals(Optional.of(primero), abierto());
        var flow = new FuncionFlow(funciones, new FuncionQuery(db));
        assertEquals(Optional.of(primero), flow.funcionId(), "Evento, Sesiones, Resultado y el reporte leen este flujo");
        assertEquals("Ana Ficticia", flow.peek().orElseThrow().roja(), "la siguiente pelea es la suya");
        assertEquals(List.of(primero), marcadosEnInicio());
        var inicio = new InicioQuery(db, funciones);
        assertEquals(InicioQuery.Destino.EVENTO, inicio.destino(primero));
        assertEquals(InicioQuery.Destino.CARTELERA, inicio.destino(segundo));
        assertEquals(2, inicio.eventos().stream().filter(e -> e.id().equals(primero)).findFirst().orElseThrow()
                .cifras().peleas(), "la tarjeta «En curso» lleva sus cifras");

        var tercero = crear("Copa Tres", "Elsa Ficticia", "Flor Ficticia");
        assertEquals(Optional.of(tercero), abierto(), "uno nuevo vuelve a quedar abierto");
    }

    @Test
    void elEventoAbiertoSeConservaAlReiniciar() {
        funciones.abrir(primero);
        db.close();
        abrirBase();

        assertEquals(Optional.of(primero), abierto());
        assertEquals(List.of(primero), marcadosEnInicio());
    }

    @Test
    void conUnaPeleaSinCerrarNoSeCambiaDeEvento() {
        var pelea = funciones.siguiente(segundo);

        var error = assertThrows(IllegalStateException.class, () -> funciones.abrir(primero));
        assertEquals("hay una pelea sin cerrar: ciérrala antes de abrir otro evento", error.getMessage());
        assertEquals(Optional.of(segundo), abierto(), "nada cambia");
        funciones.abrir(segundo); // el que ya está abierto: no es un cambio

        new PeleaRepository(db).updateEstado(pelea.id(), EstadoPelea.CERRADA);
        funciones.abrir(primero);
        assertEquals(Optional.of(primero), abierto());
    }

    @Test
    void unEventoQueNoExisteNoSeAbre() {
        assertThrows(IllegalArgumentException.class, () -> funciones.abrir("no-existe"));
        assertEquals(Optional.of(segundo), abierto());
    }

    /** Una base de la versión anterior (esquema 5) se migra sin elegir evento: sigue en el más nuevo, como hasta hoy. */
    @Test
    void unaBaseSinEventoAbiertoUsaElMasNuevo() throws Exception {
        assertEquals(6, db.schemaVersion());
        db.close();
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + archivo); var st = c.createStatement()) {
            st.executeUpdate("DROP TABLE evento_abierto");
            st.executeUpdate("DELETE FROM schema_version WHERE version = 6");
        }
        abrirBase();

        assertEquals(6, db.schemaVersion());
        assertEquals(Optional.of(segundo), abierto());
        assertEquals(List.of(segundo), marcadosEnInicio());
        assertEquals(2, funciones.cartelera(primero).size(), "los eventos siguen intactos");
        funciones.abrir(primero);
        assertEquals(Optional.of(primero), abierto());
    }

    /** Volver a un evento sigue con sus jueces; los de otro evento nunca se copian. */
    @Test
    void losJuecesNoPasanDeUnEventoAOtro() {
        var delSegundo = funciones.siguiente(segundo);
        var lugares = new LugarJuezRepository(db);
        lugares.save(new LugarJuez(delSegundo.id(), 1, "Juez Ficticio", "A", "fp", EstadoConexion.CONECTADO,
                "central", 1L));
        new PeleaRepository(db).updateEstado(delSegundo.id(), EstadoPelea.CERRADA);

        funciones.abrir(primero);
        var delPrimero = funciones.siguiente(primero);

        assertTrue(lugares.byPelea(delPrimero.id()).stream().noneMatch(l -> "fp".equals(l.huellaCredencial())),
                lugares.byPelea(delPrimero.id()).toString());
    }
}
