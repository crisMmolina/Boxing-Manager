package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.PeleasDelEvento.Estado;
import com.sigebox.central.service.PeleasDelEvento.PeleaDelEvento;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-088: las peleas del evento (spec 012 §A, ADR 0008 §2): una sola lista en el orden de las sesiones y con el
 * número de {@link SesionService}. Datos inventados.
 */
class PeleasDelEventoTest {

    private static final String EVENTO = "ev-peleas";

    /** Tres divisiones: dos de cuatro (A y B) y una de dos (C). Sesión 1: peleas 1 a 5; sesión 2: las dos finales. */
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Elio Ficticio Cinco", "Club Norte", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(8, "Gael Ficticio Siete", "Club Este", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(9, "Hugo Ficticio Ocho", "Club Oeste", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(10, "Ivo Ficticio Nueve", "Club Norte", "Varonil", "SUB 15", "66"),
            FilaConcentrado.cruda(11, "Joel Ficticio Diez", "Club Sur", "Varonil", "SUB 15", "66"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private ResultService resultados;
    private CombateService combates;
    private SesionService sesiones;
    private FuncionService funciones;
    private PeleasDelEvento peleas;

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        torneo = new TorneoService(db, () -> 11L);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        for (var d : torneo.divisiones(EVENTO)) {
            torneo.sortear(EVENTO, d.id());
        }
        armar();
    }

    private void armar() {
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        combates = new CombateService(db, torneo, fights, resultados);
        sesiones = new SesionService(db, torneo, combates);
        funciones = new FuncionService(db, fights);
        peleas = new PeleasDelEvento(db, torneo, combates, sesiones, funciones);
    }

    @AfterEach
    void close() {
        db.close();
    }

    // ------------------------------------------------------------------ la lista

    @Test
    void unEventoDeTresDivisionesYDosSesionesDaSusPeleasEnElOrdenDeLasSesionesConElNumeroDeSesiones() {
        var lista = peleas.peleas(EVENTO);

        // Las cinco peleas listas llevan el número y el orden de SesionService; las dos finales, por definir.
        var deSesiones = sesiones.sesiones(EVENTO).get(0).peleas();
        assertEquals(7, lista.size());
        assertEquals(List.of(1, 2, 3, 4, 5, 0, 0), lista.stream().map(PeleaDelEvento::numero).toList());
        assertEquals(List.of(1, 1, 1, 1, 1, 2, 2), lista.stream().map(PeleaDelEvento::sesion).toList());
        assertEquals(deSesiones.stream().map(SesionService.PeleaSesion::combateId).toList(),
                lista.subList(0, 5).stream().map(PeleaDelEvento::combateId).toList());
        assertEquals(deSesiones.stream().map(p -> p.division().id()).toList(),
                lista.subList(0, 5).stream().map(p -> p.division().id()).toList());
        assertEquals(List.of(Estado.POR_PELEAR, Estado.POR_PELEAR, Estado.POR_PELEAR, Estado.POR_PELEAR,
                Estado.POR_PELEAR, Estado.POR_DEFINIR, Estado.POR_DEFINIR),
                lista.stream().map(PeleaDelEvento::estado).toList());
        assertTrue(lista.subList(0, 5).stream().allMatch(p -> p.roja() != null && p.azul() != null));
        assertTrue(lista.stream().noneMatch(p -> p.peleaId() != null || p.resultado() != null));
        // Las finales todavía no saben quién pelea.
        assertNull(lista.get(5).roja());
        assertNull(lista.get(6).azul());
        assertFalse(lista.get(5).division().id() == lista.get(6).division().id());
    }

    @Test
    void laPeleaTresEsLaPrimeraDeLaDivisionBEnLaSesionUno() {
        var lista = peleas.peleas(EVENTO);
        var divisiones = torneo.divisiones(EVENTO);
        var a = divisiones.get(0);
        var b = divisiones.get(1);

        assertEquals(List.of(a.id(), a.id(), b.id(), b.id()),
                lista.subList(0, 4).stream().map(p -> p.division().id()).toList());
        var tres = lista.get(2);
        assertEquals(3, tres.numero());
        assertEquals(1, tres.sesion());
        assertEquals(b.id(), tres.division().id());
        // Sus esquinas son dos inscritos de la división B (el sorteo decide cuáles).
        var deB = List.of("ELIO FICTICIO CINCO", "FITO FICTICIO SEIS", "GAEL FICTICIO SIETE", "HUGO FICTICIO OCHO");
        assertTrue(deB.containsAll(nombresDe(tres).stream().map(String::toUpperCase).toList()), nombresDe(tres).toString());
        assertFalse(nombresDe(tres).get(0).equalsIgnoreCase(nombresDe(tres).get(1)));
    }

    @Test
    void cadaPeleaSigueSuVidaPorPelearEnVivoResultadoEnVivoYResultadoDePapel() {
        var lista = peleas.peleas(EVENTO);
        var uno = lista.get(0);
        var dos = lista.get(1);
        var tres = lista.get(2);

        // La 1 se pelea en vivo y cierra por KO; la 2 va en papel; la 3 queda en vivo.
        var peleaUno = sesiones.pelearEnVivo(EVENTO, uno.combateId());
        assertEquals(Estado.EN_VIVO, estadoDe(1));
        assertEquals(peleaUno.id(), peleas.peleas(EVENTO).get(0).peleaId());
        assertNull(peleas.peleas(EVENTO).get(0).resultado(), "mientras está en vivo, ningún resultado");
        cerrarConKo(peleaUno.id(), Esquina.ROJA);
        assertEquals(Estado.RESULTADO_EN_VIVO, estadoDe(1));
        assertEquals(Origen.SISTEMA, peleas.peleas(EVENTO).get(0).resultado().origen());

        sesiones.capturarPapel(EVENTO, dos.combateId(), Ganador.AZUL, Metodo.WP, null, new Votos(3, 2));
        assertEquals(Estado.RESULTADO_PAPEL, estadoDe(2));
        assertEquals(Origen.PAPEL, peleas.peleas(EVENTO).get(1).resultado().origen());

        sesiones.pelearEnVivo(EVENTO, tres.combateId());
        assertEquals(Estado.EN_VIVO, estadoDe(3));

        // La final de la división A ya tiene sus dos esquinas: entra a la sesión 2 con número.
        var despues = peleas.peleas(EVENTO);
        assertEquals(7, despues.size());
        var final_a = despues.stream().filter(p -> p.sesion() == 2 && p.numero() > 0).findFirst().orElseThrow();
        assertEquals(6, final_a.numero());
        assertEquals(Estado.POR_PELEAR, final_a.estado());
        assertEquals(1, despues.stream().filter(p -> p.estado() == Estado.POR_DEFINIR).count());
    }

    // ------------------------------------------------------------------ siguiente y progreso

    @Test
    void siguienteEsLaPrimeraSinResultadoSinPeleaEnVivoYConSusDosEsquinas() {
        var lista = peleas.peleas(EVENTO);
        assertEquals(1, peleas.siguiente(EVENTO).orElseThrow().numero());

        // La 1 va en vivo: la siguiente es la 2, aunque la 1 todavía no tenga resultado.
        sesiones.pelearEnVivo(EVENTO, lista.get(0).combateId());
        assertEquals(2, peleas.siguiente(EVENTO).orElseThrow().numero());

        // La 2 va en papel: la siguiente es la 3.
        sesiones.capturarPapel(EVENTO, lista.get(1).combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(5, 0));
        var siguiente = peleas.siguiente(EVENTO).orElseThrow();
        assertEquals(3, siguiente.numero());
        assertEquals(Estado.POR_PELEAR, siguiente.estado());
        assertTrue(siguiente.roja() != null && siguiente.azul() != null);

        // Resuelve la 3, la 4 y la 5 en papel.
        for (int n = 3; n <= 5; n++) {
            sesiones.capturarPapel(EVENTO, peleas.siguiente(EVENTO).orElseThrow().combateId(), Ganador.ROJA,
                    Metodo.WP, null, new Votos(5, 0));
        }
        // La final de la división B ya tiene sus dos esquinas (la 6); la de A espera la 1, que sigue en vivo.
        assertEquals(6, peleas.siguiente(EVENTO).orElseThrow().numero());
    }

    @Test
    void progresoDaNDeM() {
        var lista = peleas.peleas(EVENTO);
        // M cuenta también las finales por definir; N es la pelea en curso o la siguiente.
        assertEquals("1 de 7", peleas.progreso(EVENTO).texto());

        sesiones.pelearEnVivo(EVENTO, lista.get(0).combateId());
        assertEquals(new PeleasDelEvento.Progreso(1, 7), peleas.progreso(EVENTO));

        sesiones.capturarPapel(EVENTO, lista.get(1).combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(5, 0));
        assertEquals("1 de 7", peleas.progreso(EVENTO).texto(), "la 1 sigue en vivo");

        cerrarConKo(sesiones.sesion(EVENTO, 1).orElseThrow().peleas().get(0).peleaId(), Esquina.ROJA);
        assertEquals("3 de 7", peleas.progreso(EVENTO).texto());
        assertFalse(peleas.resueltas(EVENTO));
    }

    @Test
    void progresoConTodasLasPeleasConResultadoEsElTotalDeElTotal() {
        // Resuelve las cinco de la sesión 1 y las dos finales, siempre la siguiente.
        for (int i = 0; i < 7; i++) {
            var siguiente = peleas.siguiente(EVENTO).orElseThrow();
            sesiones.capturarPapel(EVENTO, siguiente.combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(5, 0));
        }
        assertTrue(peleas.siguiente(EVENTO).isEmpty());
        assertEquals(new PeleasDelEvento.Progreso(7, 7), peleas.progreso(EVENTO));
        assertTrue(peleas.resueltas(EVENTO));
        assertEquals("7 de 7", peleas.progreso(EVENTO).texto());
    }

    // ------------------------------------------------------------------ numero(peleaId)

    @Test
    void numeroDaElNumeroDelEventoDeLaPeleaEnVivoYVacioSiLaPeleaNoEsDelEvento() {
        var lista = peleas.peleas(EVENTO);
        // Una pelea suelta de otro evento (de cartelera, sin combate) no es del evento: se cierra para dejar la mesa libre.
        var suelta = funciones.crear(3, 3, List.of(new FuncionService.Esquinas("Roja Suelta", "Azul Suelta")));
        var peleaSuelta = funciones.siguiente(suelta.id());
        assertTrue(peleas.numero(peleaSuelta.id()).isEmpty());
        assertTrue(peleas.numero("no-existe").isEmpty());
        assertTrue(peleas.numero(null).isEmpty());
        cerrarConKo(peleaSuelta.id(), Esquina.ROJA);

        var pelea = sesiones.pelearEnVivo(EVENTO, lista.get(2).combateId());
        assertEquals(3, peleas.numero(pelea.id()).orElseThrow());
        assertEquals(3, peleas.numero(EVENTO, pelea.id()).orElseThrow());
        assertTrue(peleas.numero(EVENTO, peleaSuelta.id()).isEmpty());
        assertTrue(peleas.numero(suelta.id(), pelea.id()).isEmpty());
    }

    // ------------------------------------------------------------------ evento anterior

    @Test
    void unEventoAnteriorSinDivisionesDevuelveSuCarteleraConSuOrdenComoNumero() {
        var f = funciones.crear("Velada vieja", LocalDate.of(2026, 5, 1), 3, 3, List.of(
                new FuncionService.Esquinas("Roja Uno", "Azul Uno"),
                new FuncionService.Esquinas("Roja Dos", "Azul Dos"),
                new FuncionService.Esquinas("Roja Tres", "Azul Tres")));
        funciones.saltar(f.id(), 3);

        var lista = peleas.peleas(f.id());
        assertEquals(List.of(1, 2, 3), lista.stream().map(PeleaDelEvento::numero).toList());
        assertEquals(List.of("Roja Uno", "Roja Dos", "Roja Tres"),
                lista.stream().map(p -> p.roja().nombre()).toList());
        assertEquals(List.of("Azul Uno", "Azul Dos", "Azul Tres"),
                lista.stream().map(p -> p.azul().nombre()).toList());
        assertEquals(List.of(Estado.POR_PELEAR, Estado.POR_PELEAR, Estado.SALTADA),
                lista.stream().map(PeleaDelEvento::estado).toList());
        assertTrue(lista.stream().allMatch(p -> p.division() == null && p.combateId() == null));
        assertEquals(1, peleas.siguiente(f.id()).orElseThrow().numero());
        assertEquals("1 de 3", peleas.progreso(f.id()).texto());

        // La 1 se pelea: en vivo, y la siguiente es la 2.
        var viva = funciones.siguiente(f.id());
        var despues = peleas.peleas(f.id());
        assertEquals(Estado.EN_VIVO, despues.get(0).estado());
        assertEquals(viva.id(), despues.get(0).peleaId());
        assertEquals(2, peleas.siguiente(f.id()).orElseThrow().numero());
        assertEquals(1, peleas.numero(f.id(), viva.id()).orElseThrow());
    }

    @Test
    void unEventoSinDivisionesNiCarteleraNoTienePeleas() {
        var f = funciones.crear("Vacío", LocalDate.of(2026, 5, 1), 3, 3, List.of());
        assertTrue(peleas.peleas(f.id()).isEmpty());
        assertTrue(peleas.siguiente(f.id()).isEmpty());
        assertEquals(new PeleasDelEvento.Progreso(0, 0), peleas.progreso(f.id()));
    }

    // ------------------------------------------------------------------ rendimiento

    @Test
    void trescientasDivisionesYCincoMilInscritosSeLeenEnMenosDe50Ms() {
        var grande = "ev-grande";
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(grande, "Nacional inventado", "2026-12-20", 3, 3));
        var filas = new ArrayList<FilaConcentrado>();
        int fila = 2;
        int division = 0;
        for (var rama : List.of("Femenil", "Varonil")) {
            for (var categoria : List.of("SUB 15", "SUB 17", "SUB 19")) {
                for (int peso = 40; peso < 90; peso++) {
                    int inscritos = division++ < 200 ? 17 : 16; // 200 × 17 + 100 × 16 = 5 000
                    for (int i = 1; i <= inscritos; i++) {
                        filas.add(FilaConcentrado.cruda(fila++, "Inscrito " + fila, "Club " + (i % 40), rama,
                                categoria, String.valueOf(peso)));
                    }
                }
            }
        }
        assertEquals(5_000, filas.size());
        torneo.revisar(grande, filas);
        torneo.confirmar(grande);
        var divisiones = torneo.divisiones(grande);
        assertEquals(300, divisiones.size());
        for (var d : divisiones) {
            torneo.sortear(grande, d.id());
        }

        // Armarla desde cero recorre cada llave y es más lenta; la barra lee la lista ya armada en cada cambio de
        // pantalla. La primera lectura guarda las sesiones y la segunda las confirma sin escribir.
        var primera = peleas.peleas(grande);
        assertTrue(primera.size() > 2_000);
        assertEquals(primera, peleas.peleas(grande));
        long mejor = Long.MAX_VALUE;
        for (int i = 0; i < 3; i++) {
            long t0 = System.nanoTime();
            var lista = peleas.peleas(grande);
            mejor = Math.min(mejor, (System.nanoTime() - t0) / 1_000_000);
            assertEquals(primera, lista);
        }
        assertTrue(mejor < 50, "leer las peleas tardó " + mejor + " ms");
    }

    // ------------------------------------------------------------------ ayudas

    private Estado estadoDe(int numero) {
        return peleas.peleas(EVENTO).stream().filter(p -> p.numero() == numero).findFirst().orElseThrow().estado();
    }

    private List<String> nombresDe(PeleaDelEvento p) {
        return List.of(p.roja().nombre(), p.azul().nombre());
    }

    /** Pelea en vivo llevada a su cierre por KO (la central la cierra como en la operación real). */
    private void cerrarConKo(String peleaId, Esquina ganadora) {
        var repo = new PeleaRepository(db);
        int jueces = repo.find(peleaId).orElseThrow().jueces();
        repo.updateEstado(peleaId, EstadoPelea.EN_CURSO);
        var rounds = new RoundRepository(db);
        rounds.save(new Round(peleaId, 1, EstadoRound.CERRADO, 1L, 2L, false));
        rounds.save(new Round(peleaId, 2, EstadoRound.ABIERTO, 3L, null, false));
        var tarjetas = new TarjetaRoundRepository(db);
        for (int juez = 1; juez <= jueces; juez++) {
            for (int round = 1; round <= 2; round++) {
                tarjetas.save(new TarjetaRound(peleaId, juez, round, 10, 9, EstadoTarjeta.ENVIADA, OrigenTarjeta.JUEZ,
                        2L));
            }
        }
        new TerminationService(db, (f, m) -> {
        }, () -> 9L).terminate(peleaId,
                new TerminationService.Input(MotivoTerminacion.KO, null, ganadora, 2, "1:42", null),
                TerminationService.CONFIRM_WORD);
        resultados.close(peleaId);
    }
}
