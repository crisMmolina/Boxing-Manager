package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.TorneoService.Paso;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-130: agregar y quitar peleadores con la división ya sorteada o bloqueada (spec 011 §C, spec 014 §B). Nadie más
 * cambia de cruce y los resultados siguen siendo de quien los peleó. Datos inventados.
 */
class CambioDeInscritosTest {

    private static final String EVENTO = "ev-cambios";
    private static final String MOTIVO = "no dio el peso";

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private CombateService combates;
    private SesionService sesiones;
    private int divisiones;

    @BeforeEach
    void abrir() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        var semilla = new AtomicLong(11);
        torneo = new TorneoService(db, semilla::getAndIncrement);
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        combates = new CombateService(db, torneo, fights, resultados);
        sesiones = new SesionService(db, torneo, combates);
    }

    @AfterEach
    void cerrar() {
        db.close();
    }

    // ------------------------------------------------------------------ quitar

    @Test
    void elDadoDeBajaYaNoApareceEnLaLlaveNiEnSesiones() {
        long d = bloqueada(3);
        var cruce = combate(d, 1, 1);
        long baja = cruce.combate().roja();
        long rival = cruce.combate().azul();

        torneo.darDeBaja(EVENTO, baja, MOTIVO);

        assertFalse(enLaLlave(d).contains(baja), "sigue en la llave");
        assertFalse(enSesiones().contains(baja), "sigue en Sesiones");
        assertTrue(torneo.inscritos(EVENTO).stream().anyMatch(i -> i.id() == baja && i.baja()), "la baja no se borra");
        assertTrue(torneo.llave(EVENTO, d).orElseThrow().bloqueada(), "la llave sigue bloqueada");
        // El rival avanza: la final queda lista con quien descansaba.
        var fin = combate(d, 2, 1).combate();
        assertEquals(Avance.Estado.LISTO, fin.estado());
        assertEquals(rival, fin.roja());
        assertTrue(bitacora().contains(MOTIVO), "el motivo queda en la bitácora");
    }

    @Test
    void quitarACualquieraDejaALosDemasEnSuCruce() {
        for (int n = 2; n <= 9; n++) {
            for (int lugar = 1; lugar <= n; lugar++) {
                long d = bloqueada(n);
                var antes = cruces(d);
                long baja = torneo.llave(EVENTO, d).orElseThrow().lugares().get(lugar - 1).inscritoId();
                torneo.darDeBaja(EVENTO, baja, MOTIVO);
                var despues = cruces(d);
                assertEquals(antes.size(), despues.size(), "n=" + n + " lugar=" + lugar);
                for (int p = 0; p < antes.size(); p++) {
                    var esperado = new HashSet<>(antes.get(p));
                    esperado.remove(baja);
                    assertEquals(esperado, despues.get(p), "n=" + n + " lugar=" + lugar + " cruce " + (p + 1));
                }
            }
        }
    }

    @Test
    void quitarALosDosDeUnCruceConservaElResultadoDelOtro() {
        long d = bloqueada(4);
        var uno = combate(d, 1, 1).combate();
        var dos = combate(d, 1, 2);
        combates.capturarPapel(EVENTO, dos.id(), Ganador.AZUL, Metodo.WP, null, new Votos(5, 0), null, null);
        long ganador = dos.combate().azul();

        torneo.darDeBaja(EVENTO, uno.roja(), MOTIVO);
        torneo.darDeBaja(EVENTO, uno.azul(), MOTIVO);

        var queda = combate(d, 1, 2).combate();
        assertEquals(dos.combate().roja(), queda.roja());
        assertEquals(ganador, queda.azul());
        assertEquals(Avance.Estado.DECIDIDO, queda.estado());
        assertEquals(Avance.Estado.WO, combate(d, 2, 1).combate().estado());
        assertEquals(ganador, combates.llave(EVENTO, d).campeon().orElseThrow());
        sesiones.sesiones(EVENTO); // Sesiones se arma con la misma forma
    }

    @Test
    void conResultadoNoSeQuita() {
        long d = bloqueada(4);
        var c = combate(d, 1, 1);
        combates.capturarPapel(EVENTO, c.id(), Ganador.ROJA, Metodo.WP, null, new Votos(5, 0), null, null);
        for (long id : List.of(c.combate().roja(), c.combate().azul())) {
            assertEquals(Paso.NO, torneo.alQuitar(EVENTO, id).paso());
            assertThrows(IllegalStateException.class, () -> torneo.darDeBaja(EVENTO, id, MOTIVO));
        }
        assertEquals(4, enLaLlave(d).size());
        assertTrue(torneo.inscritos(EVENTO).stream().noneMatch(TorneoService.Inscrito::baja), "nada cambió");
    }

    @Test
    void conPeleaSinCerrarNoSeQuita() {
        long d = bloqueada(4);
        var c = combate(d, 1, 1);
        combates.pelearEnVivo(EVENTO, c.id());
        assertEquals(Paso.NO, torneo.alQuitar(EVENTO, c.combate().roja()).paso());
        assertThrows(IllegalStateException.class, () -> torneo.darDeBaja(EVENTO, c.combate().roja(), MOTIVO));
        // Del otro cruce sí se puede.
        assertEquals(Paso.CON_MOTIVO, torneo.alQuitar(EVENTO, combate(d, 1, 2).combate().roja()).paso());
    }

    @Test
    void bloqueadaSinMotivoNoSeQuitaNiSeAgrega() {
        long d = bloqueada(3);
        long uno = enLaLlave(d).get(0);
        assertThrows(IllegalArgumentException.class, () -> torneo.darDeBaja(EVENTO, uno, " "));
        assertThrows(IllegalStateException.class, () -> torneo.darDeBaja(EVENTO, uno));
        assertThrows(IllegalArgumentException.class,
                () -> torneo.agregarInscrito(EVENTO, d, "Nueva Ficticia", "Club Nuevo", null));
        assertEquals(3, enLaLlave(d).size());
    }

    // ------------------------------------------------------------------ agregar

    @Test
    void entraEnUnDescansoSinResultado() {
        long d = bloqueada(5);
        var antes = cruces(d);
        assertEquals(Paso.CON_MOTIVO, torneo.alAgregar(EVENTO, d).paso());

        long nuevo = torneo.agregarInscrito(EVENTO, d, "Nueva Ficticia", "Club Nuevo", "llegó tarde");

        var despues = cruces(d);
        int suyo = -1;
        for (int p = 0; p < antes.size(); p++) {
            if (despues.get(p).contains(nuevo)) {
                suyo = p;
                assertEquals(1, antes.get(p).size(), "entra donde había un descanso");
            }
            var sinNuevo = new HashSet<>(despues.get(p));
            sinNuevo.remove(nuevo);
            assertEquals(antes.get(p), sinNuevo, "los demás no se mueven");
        }
        assertEquals(Avance.Estado.LISTO, combate(d, 1, suyo + 1).combate().estado());
        assertTrue(enSesiones().contains(nuevo), "su combate sale en Sesiones");
        assertTrue(bitacora().contains("llegó tarde"));
    }

    @Test
    void noEntraEnElDescansoDeQuienYaPeleo() {
        long d = bloqueada(3);
        var primero = combate(d, 1, 1);
        combates.capturarPapel(EVENTO, primero.id(), Ganador.ROJA, Metodo.WP, null, new Votos(5, 0), null, null);
        // El de descanso todavía no pelea la final: su cruce sigue libre.
        assertEquals(Paso.CON_MOTIVO, torneo.alAgregar(EVENTO, d).paso());
        combates.capturarPapel(EVENTO, combate(d, 2, 1).id(), Ganador.ROJA, Metodo.WP, null, new Votos(5, 0), null, null);
        assertEquals(Paso.NO, torneo.alAgregar(EVENTO, d).paso());
        assertThrows(IllegalStateException.class,
                () -> torneo.agregarInscrito(EVENTO, d, "Nueva Ficticia", "Club Nuevo", MOTIVO));
    }

    @Test
    void sinLugarLibreNoSeAgregaYDicePorQue() {
        long d = bloqueada(4);
        var regla = torneo.alAgregar(EVENTO, d);
        assertEquals(Paso.NO, regla.paso());
        assertTrue(regla.porQue().contains("no hay lugar libre"), regla.porQue());
        assertTrue(regla.desbloqueable(), "sin resultados se puede desbloquear");
        var ex = assertThrows(IllegalStateException.class,
                () -> torneo.agregarInscrito(EVENTO, d, "Nueva Ficticia", "Club Nuevo", MOTIVO));
        assertEquals(regla.porQue(), ex.getMessage());

        combates.capturarPapel(EVENTO, combate(d, 1, 1).id(), Ganador.ROJA, Metodo.WP, null, new Votos(5, 0), null, null);
        assertFalse(torneo.alAgregar(EVENTO, d).desbloqueable(), "con un resultado ya no");
    }

    @Test
    void elLugarDeQuienSeFueSeVuelveAOcupar() {
        long d = bloqueada(4);
        var c = combate(d, 1, 2).combate();
        torneo.darDeBaja(EVENTO, c.roja(), MOTIVO);
        long nuevo = torneo.agregarInscrito(EVENTO, d, "Nueva Ficticia", "Club Nuevo", MOTIVO);
        assertEquals(Set.of(nuevo, c.azul()), cruces(d).get(1));
        // «Mover de lugar» sigue funcionando con los lugares que se ven.
        long uno = combate(d, 1, 1).combate().roja();
        torneo.mover(EVENTO, d, 1, 3, MOTIVO);
        assertTrue(cruces(d).get(1).contains(uno));
    }

    // ------------------------------------------------------------------ sorteada sin bloquear

    @Test
    void sorteadaSinBloquearPideVolverASortear() {
        long d = sorteada(4);
        long uno = enLaLlave(d).get(0);
        assertEquals(Paso.VOLVER_A_SORTEAR, torneo.alQuitar(EVENTO, uno).paso());
        assertEquals(Paso.VOLVER_A_SORTEAR, torneo.alAgregar(EVENTO, d).paso());

        torneo.darDeBaja(EVENTO, uno);
        assertEquals(List.of(), enLaLlave(d), "la llave vieja no queda con datos falsos");
        assertTrue(combates.llave(EVENTO, d).combates().isEmpty());
        assertFalse(enSesiones().contains(uno));
        assertEquals(1, torneo.sorteos(EVENTO, d).size(), "el sorteo hecho queda en el registro");

        assertEquals(Paso.LIBRE, torneo.alAgregar(EVENTO, d).paso());
        torneo.sortear(EVENTO, d);
        assertEquals(3, enLaLlave(d).size());
        torneo.agregarInscrito(EVENTO, d, "Nueva Ficticia", "Club Nuevo");
        assertEquals(List.of(), enLaLlave(d));
    }

    @Test
    void conResultadosSinBloquearElSorteoNoSeTira() {
        long d = sorteada(4);
        combates.capturarPapel(EVENTO, combate(d, 1, 1).id(), Ganador.ROJA, Metodo.WP, null, new Votos(5, 0), null, null);
        long otro = combate(d, 1, 2).combate().roja();
        assertEquals(Paso.CON_MOTIVO, torneo.alQuitar(EVENTO, otro).paso());
        torneo.darDeBaja(EVENTO, otro, MOTIVO);
        assertEquals(Avance.Estado.DECIDIDO, combate(d, 1, 1).combate().estado());
        assertEquals(3, enLaLlave(d).size());
    }

    @Test
    void conResultadoNoSeVuelveASortear() {
        long d = sorteada(4);
        combates.capturarPapel(EVENTO, combate(d, 1, 1).id(), Ganador.ROJA, Metodo.WP, null, new Votos(5, 0), null, null);
        var antes = enLaLlave(d);
        var ganador = combate(d, 1, 1).combate().ganador();

        var e = assertThrows(IllegalStateException.class, () -> torneo.sortear(EVENTO, d));

        assertTrue(e.getMessage().contains("resultado"), e.getMessage());
        assertEquals(antes, enLaLlave(d));
        assertEquals(ganador, combate(d, 1, 1).combate().ganador(), "el resultado sigue siendo de quien lo ganó");
    }

    @Test
    void anularNoRompeLaLlaveSiElGanadorAvanzoPorWoYYaPeleo() {
        for (boolean dobleDescalificacion : new boolean[] {false, true}) {
            long d = bloqueada(8);
            var primero = combate(d, 1, 1);
            ganaRoja(primero);
            var segundo = combate(d, 1, 2);
            if (dobleDescalificacion) {
                combates.capturarPapel(EVENTO, segundo.id(), Ganador.NINGUNO, Metodo.DWO, null, null, null, null);
            } else {
                torneo.darDeBaja(EVENTO, segundo.combate().roja(), MOTIVO);
                torneo.darDeBaja(EVENTO, segundo.combate().azul(), MOTIVO);
            }
            ganaRoja(combate(d, 1, 3));
            ganaRoja(combate(d, 1, 4));
            ganaRoja(combate(d, 2, 2));
            assertEquals(Avance.Estado.WO, combate(d, 2, 1).combate().estado());
            ganaRoja(combate(d, 3, 1));

            var e = assertThrows(IllegalStateException.class,
                    () -> combates.anular(EVENTO, primero.id(), "se capturó al revés"));
            assertTrue(e.getMessage().contains("anula ese resultado primero"), e.getMessage());
            assertEquals(Avance.Estado.DECIDIDO, combate(d, 3, 1).combate().estado(), "la llave se sigue leyendo");

            // En orden, de la final hacia atrás, sí se anula.
            combates.anular(EVENTO, combate(d, 3, 1).id(), "se capturó al revés");
            combates.anular(EVENTO, primero.id(), "se capturó al revés");
            assertEquals(Avance.Estado.LISTO, combate(d, 1, 1).combate().estado());
        }
    }

    @Test
    void anularTampocoLaRompePorEncimaDeUnCruceVacio() {
        long d = bloqueada(16);
        var primero = combate(d, 1, 1);
        combates.capturarPapel(EVENTO, primero.id(), Ganador.NINGUNO, Metodo.DWO, null, null, null, null);
        var segundo = combate(d, 1, 2).combate();
        torneo.darDeBaja(EVENTO, segundo.roja(), MOTIVO);
        torneo.darDeBaja(EVENTO, segundo.azul(), MOTIVO);
        for (int p = 3; p <= 8; p++) {
            ganaRoja(combate(d, 1, p));
        }
        for (int p = 2; p <= 4; p++) {
            ganaRoja(combate(d, 2, p));
        }
        assertEquals(Avance.Estado.VACIO, combate(d, 2, 1).combate().estado());
        assertEquals(Avance.Estado.WO, combate(d, 3, 1).combate().estado());
        ganaRoja(combate(d, 3, 2));
        ganaRoja(combate(d, 4, 1));

        var e = assertThrows(IllegalStateException.class,
                () -> combates.anular(EVENTO, primero.id(), "se capturó al revés"));
        assertTrue(e.getMessage().contains("anula ese resultado primero"), e.getMessage());
        assertEquals(Avance.Estado.DECIDIDO, combate(d, 4, 1).combate().estado(), "la llave se sigue leyendo");
        assertFalse(sesiones.sesiones(EVENTO).isEmpty(), "y las sesiones también");
    }

    @Test
    void trasUnaBajaNoHayDosPeleasConElMismoNumero() {
        for (int n = 4; n <= 12; n++) {
            long d = bloqueada(n);
            var peleas = numerosDe(d).keySet().stream().toList();
            var peleada = peleas.get(peleas.size() - 1);
            combates.capturarPapel(EVENTO, peleada, Ganador.ROJA, Metodo.WP, null, new Votos(5, 0), null, null);
            int suyo = numerosDe(d).get(peleada);
            var otra = combates.llave(EVENTO, d).combates().stream()
                    .filter(v -> v.combate().estado() == Avance.Estado.LISTO).findFirst().orElseThrow();
            torneo.darDeBaja(EVENTO, otra.combate().azul(), MOTIVO);

            var numeros = sesiones.sesiones(EVENTO).stream().flatMap(s -> s.peleas().stream())
                    .map(SesionService.PeleaSesion::numero).toList();
            assertEquals(numeros.size(), new HashSet<>(numeros).size(), "con " + n + " inscritos: " + numeros);
            assertEquals(suyo, numerosDe(d).get(peleada), "el número de una pelea ya peleada no cambia");
        }
    }

    /** El número de cada pelea de la primera ronda de una división, en el orden de la sesión. */
    private java.util.LinkedHashMap<Long, Integer> numerosDe(long division) {
        var out = new java.util.LinkedHashMap<Long, Integer>();
        sesiones.sesiones(EVENTO).stream().flatMap(s -> s.peleas().stream())
                .filter(p -> p.division().id() == division && p.ronda() == 1)
                .forEach(p -> out.put(p.combateId(), p.numero()));
        return out;
    }

    private void ganaRoja(CombateService.Vista v) {
        combates.capturarPapel(EVENTO, v.id(), Ganador.ROJA, Metodo.WP, null, new Votos(5, 0), null, null);
    }

    // ------------------------------------------------------------------ mover de división

    @Test
    void moverSigueLasReglasDeQuitarYAgregar() {
        long origen = bloqueada(4);
        long destino = bloqueada(3);
        var c = combate(origen, 1, 1).combate();
        assertThrows(IllegalStateException.class, () -> torneo.moverInscrito(EVENTO, c.roja(), destino));

        torneo.moverInscrito(EVENTO, c.roja(), destino, MOTIVO);
        assertFalse(enLaLlave(origen).contains(c.roja()));
        assertTrue(enLaLlave(destino).contains(c.roja()));
        assertEquals(4, enLaLlave(destino).size());

        // Destino lleno: no se mueve a nadie más y el origen queda igual.
        var antes = enLaLlave(origen);
        assertThrows(IllegalStateException.class, () -> torneo.moverInscrito(EVENTO, c.azul(), destino, MOTIVO));
        assertEquals(antes, enLaLlave(origen));
    }

    // ------------------------------------------------------------------ apoyo

    private long sorteada(int n) {
        long d = torneo.crearDivision(EVENTO, "Varonil", "SUB 15", String.valueOf(40 + ++divisiones));
        for (int i = 1; i <= n; i++) {
            torneo.agregarInscrito(EVENTO, d, "Inscrito Ficticio " + divisiones + "-" + i, "Club Ficticio " + i);
        }
        torneo.sortear(EVENTO, d);
        return d;
    }

    private long bloqueada(int n) {
        long d = sorteada(n);
        torneo.bloquear(EVENTO, d);
        return d;
    }

    private CombateService.Vista combate(long division, int ronda, int posicion) {
        return combates.llave(EVENTO, division).combates().stream()
                .filter(v -> v.combate().id().equals(new IdCombate(ronda, posicion))).findFirst().orElseThrow();
    }

    private List<Long> enLaLlave(long division) {
        return torneo.llave(EVENTO, division).orElseThrow().lugares().stream().map(TorneoService.Lugar::inscritoId)
                .toList();
    }

    /** Quiénes están en cada cruce de la primera ronda, de arriba a abajo. */
    private List<Set<Long>> cruces(long division) {
        var e = torneo.llave(EVENTO, division).orElseThrow();
        var out = new ArrayList<Set<Long>>();
        for (var c : e.forma().primeraRonda()) {
            var quienes = new HashSet<Long>();
            if (!c.vacio()) {
                quienes.add(e.lugares().get(c.primero() - 1).inscritoId());
            }
            if (c.segundo() != null) {
                quienes.add(e.lugares().get(c.segundo() - 1).inscritoId());
            }
            out.add(quienes);
        }
        return out;
    }

    private Set<Long> enSesiones() {
        var out = new HashSet<Long>();
        for (var s : sesiones.sesiones(EVENTO)) {
            for (var p : s.peleas()) {
                out.add(p.roja().inscritoId());
                out.add(p.azul().inscritoId());
            }
        }
        return out;
    }

    /** Lo que dice la bitácora del evento. */
    private String bitacora() {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT detail FROM funcion_log ORDER BY id"); var rs = ps.executeQuery()) {
                var out = new StringBuilder();
                while (rs.next()) {
                    out.append(rs.getString(1)).append('\n');
                }
                return out.toString();
            }
        });
    }
}
