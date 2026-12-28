package com.sigebox.central.ui.result;

import com.sigebox.central.service.ResultService;
import com.sigebox.central.ui.rounds.Confirmacion;
import com.sigebox.central.ui.theme.ActionMenu;
import javafx.application.Platform;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.model.Esquina;
import java.util.HashSet;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * El desempate en Resultado (DSK-072, spec 010): con la suma empatada va en lugar de «Cerrar pelea» hasta que haya
 * ganador. Pide el desempate a los jueces, dice cuántos eligieron (nunca qué eligió cada uno, principio 3), deja
 * capturar la elección de un teléfono perdido y, con las elecciones divididas a la mitad, decide la central. La
 * pantalla no calcula nada: todo sale de {@link ResultService}.
 */
public final class DesempatePanel {

    private DesempatePanel() {
    }

    /** Confirma una acción del desempate; la app usa {@link Confirmacion#of} y las pruebas una respuesta fija. */
    @FunctionalInterface
    public interface Confirma {
        boolean confirma(Window owner, String texto, String hacer, String quedarse);
    }

    static final Confirma DIALOGO = (owner, texto, hacer, quedarse) -> {
        var alert = Confirmacion.of(texto, hacer, quedarse);
        alert.initOwner(owner);
        return Confirmacion.acepta(Confirmacion.mostrar(alert));
    };

    /** La suma total empata y aún no hay ganador del desempate. */
    static boolean pendiente(ResultService service, String fightId) {
        return service.requiereDesempate(fightId) && !service.desempate(fightId).listo();
    }

    /** Lo que cambia lo que se ve: si ya se pidió, cuántos eligieron y si quedaron divididos. */
    static String estado(ResultService service, String fightId) {
        var v = service.desempate(fightId);
        return service.desempatePedido(fightId) + "/" + v.elecciones().size() + "/" + v.divididas();
    }

    /** «2 de 3 jueces eligieron». */
    static String progreso(int eligieron, int jueces) {
        return eligieron + " de " + jueces + (eligieron == 1 ? " jueces eligió" : " jueces eligieron");
    }

    public static Node of(ResultService service, String fightId, int jueces, Confirma confirma, Label status,
            Runnable refresh) {
        // Receta 29: el eyebrow DESEMPATE encima del título de la tarjeta.
        var eyebrow = new Label("Desempate".toUpperCase(Locale.ROOT)); // en mayúsculas sin literal en mayúsculas (LabelsTest)
        eyebrow.getStyleClass().add("eyebrow-desempate");
        var box = new VBox(12, new VBox(4, eyebrow, Ui.cardTitle("Empate: los jueces deben elegir ganador")));
        box.setId("desempate");
        if (!service.desempatePedido(fightId)) {
            var pedir = Ui.primary("Pedir desempate a los jueces");
            pedir.setId("pedir-desempate");
            pedir.setOnAction(e -> hacer(pedir, confirma, status, refresh,
                    "El teléfono de cada juez vibrará y le pedirá elegir quién gana.", "Pedir desempate",
                    "Desempate pedido a los jueces.", () -> service.pedirDesempate(fightId)));
            box.getChildren().add(pedir);
            return box;
        }
        var veredicto = service.desempate(fightId);
        if (veredicto.divididas()) {
            box.getChildren().addAll(new Label("La central decide"), new HBox(12,
                    decide(service, fightId, Esquina.ROJA, confirma, status, refresh),
                    decide(service, fightId, Esquina.AZUL, confirma, status, refresh)));
            return box;
        }
        var eligieron = new HashSet<Integer>();
        veredicto.elecciones().forEach(e -> eligieron.add(e.juez()));
        // Receta 29: la cifra de jueces que ya eligieron es lo que se lee primero; su propia clase, la más pesada.
        var progreso = new Label(progreso(eligieron.size(), jueces));
        progreso.getStyleClass().add("desempate-progreso");
        progreso.setId("desempate-progreso");
        box.getChildren().add(progreso);
        for (int juez = 1; juez <= jueces; juez++) {
            if (!eligieron.contains(juez)) {
                var fila = new HBox(12, new Label("Juez " + juez), capturar(service, fightId, juez, confirma, status,
                        refresh));
                fila.setAlignment(Pos.CENTER_LEFT);
                box.getChildren().add(fila);
            }
        }
        return box;
    }

    /** «Capturar su elección» de un juez que no puede contestar: Roja o Azul, con confirmación. */
    private static Button capturar(ResultService service, String fightId, int juez, Confirma confirma, Label status,
            Runnable refresh) {
        var boton = Ui.secondary("Capturar su elección");
        boton.setId("capturar-" + juez);
        var menu = new ContextMenu();
        menu.showingProperty().addListener((o, antes, abierto) -> {
            if (abierto) {
                Platform.runLater(ActionMenu::vestirListasDeMenu); // receta 30: la misma lista que el menú ⋯
            }
        });
        for (var esquina : Esquina.values()) {
            var item = new MenuItem(nombre(esquina));
            item.setOnAction(e -> hacer(boton, confirma, status, refresh,
                    "Se guardará que el Juez " + juez + " eligió " + nombre(esquina) + ", como capturada desde papel.",
                    "Capturar", "Elección del Juez " + juez + " capturada.",
                    () -> service.capturarDesempate(fightId, juez, esquina)));
            menu.getItems().add(item);
        }
        boton.setContextMenu(menu);
        boton.setOnAction(e -> {
            if (boton.getScene() != null && boton.getScene().getWindow() != null) {
                menu.show(boton, Side.BOTTOM, 0, 4);
            }
        });
        return boton;
    }

    private static Button decide(ResultService service, String fightId, Esquina esquina, Confirma confirma,
            Label status, Runnable refresh) {
        var boton = Ui.secondary(nombre(esquina));
        boton.setId("decide-" + nombre(esquina).toLowerCase());
        // v7 receta 29: contorno del color de su esquina (v7-dialogos.css), sin relleno de color.
        boton.getStyleClass().add(esquina == Esquina.ROJA ? "corner-red" : "corner-blue");
        boton.setOnAction(e -> hacer(boton, confirma, status, refresh,
                "Ganará " + nombre(esquina) + " y el acta dirá que el desempate lo decidió la central.",
                "La central decide", "Desempate decidido por la central.",
                () -> service.decidirDesempate(fightId, esquina)));
        return boton;
    }

    private static String nombre(Esquina esquina) {
        return esquina == Esquina.ROJA ? "Roja" : "Azul";
    }

    /** Confirma con «Volver» como opción segura, hace {@code accion} y redibuja; un error se dice en {@code status}. */
    private static void hacer(Node origen, Confirma confirma, Label status, Runnable refresh, String texto,
            String hacer, String hecho, Runnable accion) {
        var owner = origen.getScene() == null ? null : origen.getScene().getWindow();
        if (!confirma.confirma(owner, texto, hacer, "Volver")) {
            return;
        }
        try {
            accion.run();
            status.setText(hecho);
        } catch (RuntimeException ex) {
            status.setText(ex.getMessage());
        }
        refresh.run();
    }
}
