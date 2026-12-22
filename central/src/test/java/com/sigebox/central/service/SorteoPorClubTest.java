package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Sorteo;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-117: la central sortea con el club de cada inscrito (ADR 0010). Nombres inventados. */
class SorteoPorClubTest {

    private static final String EVENTO = "ev-club";

    /** Cuatro en una división (llave de 4): dos de Venustiano Carranza, escrito de dos formas. */
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Venustiano Carranza", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "VENUSTIANO  CARRANZA", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Sur", "Femenil", "SUB 15", "54"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private final ArrayDeque<Long> semillas = new ArrayDeque<>();
    private long otra = 5_000L;

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-22", 3, 3));
        torneo = new TorneoService(db, () -> semillas.isEmpty() ? ++otra : semillas.poll());
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
    }

    @AfterEach
    void close() {
        db.close();
    }

    private long division() {
        return torneo.divisiones(EVENTO).stream().filter(d -> d.inscritos() == 4).findFirst().orElseThrow().id();
    }

    private List<Long> acomodo(long d) {
        var out = new ArrayList<Long>();
        for (var l : torneo.llave(EVENTO, d).orElseThrow().lugares()) {
            out.add(l.inscritoId());
        }
        return out;
    }

    private Map<Long, String> clubes() {
        Map<Long, String> m = new HashMap<>();
        for (var i : torneo.inscritos(EVENTO)) {
            m.put(i.id(), i.club());
        }
        return m;
    }

    private static boolean esVc(String club) {
        return club.toLowerCase().contains("venustiano");
    }

    @Test
    void elServicioSorteaConElClubDeCadaInscrito() {
        long d = division();
        Map<Long, String> club = clubes();
        List<Long> ids = torneo.inscritos(EVENTO).stream().filter(i -> i.divisionId() == d && !i.baja())
                .map(TorneoService.Inscrito::id).sorted().toList();
        for (long semilla = 1; semilla <= 30; semilla++) {
            semillas.add(semilla);
            torneo.sortear(EVENTO, d);
            List<Long> lugares = acomodo(d);
            assertEquals(Sorteo.sortear(ids, club::get, semilla).lugares(), lugares, "semilla=" + semilla);
            // Llave de 4: lugares 1-2 y 3-4 son los dos combates; los de VC van uno en cada uno.
            boolean arriba = esVc(club.get(lugares.get(0))) || esVc(club.get(lugares.get(1)));
            boolean abajo = esVc(club.get(lugares.get(2))) || esVc(club.get(lugares.get(3)));
            assertTrue(arriba && abajo, "semilla=" + semilla + ": los de VC no se cruzan en primera ronda");
        }
    }

    @Test
    void moverAManoNoAplicaLaRegla() {
        long d = division();
        Map<Long, String> club = clubes();
        semillas.add(9L);
        torneo.sortear(EVENTO, d);
        torneo.bloquear(EVENTO, d); // mover a mano solo se puede con la llave bloqueada
        List<Long> antes = acomodo(d);
        int vcAbajo = esVc(club.get(antes.get(2))) ? 3 : 4;
        int otroArriba = esVc(club.get(antes.get(0))) ? 2 : 1;
        torneo.mover(EVENTO, d, otroArriba, vcAbajo, "lo pide la mesa (inventado)");
        List<Long> despues = acomodo(d);
        assertTrue(esVc(club.get(despues.get(0))) && esVc(club.get(despues.get(1))),
                "a mano sí pueden quedar juntos: " + despues);
        assertNotEquals(antes, despues);
    }
}
