package com.sigebox.central.ui.result;

import com.sigebox.central.service.ResultService;
import com.sigebox.central.ui.rounds.Confirmacion;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** El desempate en Resultado (DSK-072, spec 010). */
final class DesempatePanel {

    private DesempatePanel() {
    }

    /** Confirma una acción del desempate; la app usa {@link Confirmacion#of} y las pruebas una respuesta fija. */
    @FunctionalInterface
    interface Confirma {
        boolean confirma(Window owner, String texto, String hacer, String quedarse);
    }

    static final Confirma DIALOGO = (owner, texto, hacer, quedarse) -> {
        var alert = Confirmacion.of(texto, hacer, quedarse);
        alert.initOwner(owner);
        return Confirmacion.acepta(alert.showAndWait());
    };

    static boolean pendiente(ResultService service, String fightId) {
        return false;
    }

    static String estado(ResultService service, String fightId) {
        return "";
    }

    static Node of(ResultService service, String fightId, int jueces, Confirma confirma, Label status,
            Runnable refresh) {
        return new VBox();
    }
}
