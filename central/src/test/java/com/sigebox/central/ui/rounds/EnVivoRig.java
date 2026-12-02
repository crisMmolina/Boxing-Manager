package com.sigebox.central.ui.rounds;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.server.JudgeHub.Presencia;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Pelea;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import javafx.scene.Node;

/**
 * Una pelea en curso para medir En vivo (DSK-060): jueces con nombre, el round 2 abierto y la pantalla completa
 * de la app (descuentos, «Terminar pelea» y el estado de cada teléfono) con un operador falso.
 */
final class EnVivoRig implements AutoCloseable {

    static final String F = "pelea-1";

    private static final List<String> NOMBRES = List.of("Ana Torres", "María López", "Diego Cruz",
            "Fernanda Castillo Ramírez", "Luis Vega");

    final Database db;
    final RoundService rounds;
    final DescuentoService descuentos;
    final TerminarEnVivo terminar;
    final List<Presencia> presencias = new CopyOnWriteArrayList<>();

    /** Lo que contesta el operador cuando el diálogo pregunta el round. */
    Optional<Integer> round = Optional.empty();

    private final DescuentosPanel.Ask ask = new DescuentosPanel.Ask() {
        @Override
        public Optional<Integer> round(String pregunta, List<Integer> opciones, int actual) {
            return round;
        }

        @Override
        public Optional<String> motivo(String pregunta) {
            return Optional.empty();
        }
    };

    EnVivoRig(Path dir, int jueces) {
        db = Database.open(dir.resolve("sigebox.db"));
        new PeleaRepository(db).save(new Pelea(F, "Marco Reyes", "Luis Vega", 3, jueces, EstadoPelea.EN_CURSO,
                "2026-12-01"));
        var seats = new LugarJuezRepository(db);
        for (int seat = 1; seat <= jueces; seat++) {
            seats.save(new LugarJuez(F, seat, NOMBRES.get(seat - 1), "D-" + seat, "fp", EstadoConexion.CONECTADO,
                    "central", 1L));
            presencias.add(new Presencia(seat, Enlace.CONECTADO, 103_000));
        }
        rounds = new RoundService(db, new RoundService.Broadcaster() {
            @Override
            public void roundOpened(String fightId, int round) {
            }

            @Override
            public void roundClosed(String fightId, int round, boolean forced) {
            }
        }, () -> 5_000L);
        rounds.openRound(F, 1);
        rounds.closeRound(F, 1, RoundService.CONFIRM_WORD);
        rounds.openRound(F, 2);
        descuentos = new DescuentoService(db, ServerEvents.NONE, () -> 5_000L);
        terminar = new TerminarEnVivo(new TerminationService(db, (f, m) -> { }, () -> 65_000L),
                new ResultService(db, new ResultService.Broadcaster() {
                    @Override
                    public void fightEnded(String fightId, MotivoTerminacion reason) {
                    }

                    @Override
                    public void fightClosed(String fightId) {
                    }
                }), (owner, punto) -> Optional.empty(), closed -> { });
    }

    /** El lugar {@code seat} se cae: sin conexión desde hace 25 s. */
    void caido(int seat) {
        presencias.removeIf(p -> p.seat() == seat);
        presencias.add(new Presencia(seat, Enlace.SIN_CONEXION, 80_000));
    }

    /** La pantalla con todo lo que registra la app. Se llama en el hilo de JavaFX. */
    Node pantalla() {
        return RoundsScreen.build(rounds, descuentos, ask, () -> F, () -> { }, terminar, new JudgeHub.Presencias() {
            @Override
            public List<Presencia> presencia(String fightId) {
                return new ArrayList<>(presencias);
            }

            @Override
            public long ahora() {
                return 105_000;
            }
        });
    }

    @Override
    public void close() {
        db.close();
    }
}
