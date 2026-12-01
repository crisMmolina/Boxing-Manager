package com.sigebox.central.ui.rounds;

import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;

/** Atajos del tablero en vivo (DSK-056): abrir y cerrar el round piden gestos distintos. */
public final class RoundShortcuts {

    /** {@code Ctrl+Enter}: abre el round siguiente o lleva al tablero; nunca cierra un round. */
    public static final KeyCombination OPEN = new KeyCodeCombination(KeyCode.ENTER, KeyCombination.CONTROL_DOWN);

    /** {@code Ctrl+Mayús+Enter}: cierra el round abierto. */
    public static final KeyCombination CLOSE = new KeyCodeCombination(KeyCode.ENTER, KeyCombination.CONTROL_DOWN,
            KeyCombination.SHIFT_DOWN);

    /** Tras una pulsación, las siguientes se ignoran hasta que pase este tiempo sin pulsar. */
    static final long QUIET_MS = 1_000;

    private RoundShortcuts() {
    }

    /**
     * Pone los atajos en {@code scene}. {@code board} da el tablero si es la pantalla actual (o null si es otra),
     * {@code toBoard} lleva al tablero y {@code clock} da la hora en milisegundos. Dos pulsaciones seguidas o la
     * tecla mantenida (repetición del sistema) hacen una sola acción.
     */
    public static void install(Scene scene, Supplier<Node> board, Runnable toBoard, LongSupplier clock) {
        var last = new Long[1];
        BooleanSupplier quiet = () -> {
            long now = clock.getAsLong();
            boolean ok = last[0] == null || now - last[0] >= QUIET_MS;
            last[0] = now; // cada repetición reinicia la espera: la tecla mantenida nunca vuelve a actuar
            return ok;
        };
        scene.getAccelerators().put(OPEN, () -> {
            if (!quiet.getAsBoolean()) {
                return;
            }
            var b = board.get();
            if (b == null) {
                toBoard.run();
            } else {
                RoundsScreen.fireOpen(b);
            }
        });
        scene.getAccelerators().put(CLOSE, () -> {
            var b = board.get();
            if (quiet.getAsBoolean() && b != null) {
                RoundsScreen.fireClose(b);
            }
        });
    }
}
