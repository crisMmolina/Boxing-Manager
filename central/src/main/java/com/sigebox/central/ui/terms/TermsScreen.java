package com.sigebox.central.ui.terms;

import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.theme.Ui;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Términos de uso, aviso de privacidad y prohibición de apuestas. Sin aceptar no se continúa. DSK-136: receta 18 de
 * docs/design/v7.md §8.4; el texto completo y los botones caben sin desplazarse en la ventana mínima.
 */
public final class TermsScreen {

    public static final String ID = "terminos";

    /** Texto vigente ({@link TermsGate#VERSION}). */
    public static final String TEXT = """
            Términos de uso

            SIGEBOX registra las calificaciones de los jueces de una pelea y calcula el resultado. La \
            decisión oficial es responsabilidad del organizador del evento; ante cualquier diferencia con \
            las tarjetas de papel, vale el papel.

            Aviso de privacidad

            Se guardan el nombre de cada juez, la huella de su teléfono, sus calificaciones con la hora y \
            una bitácora de lo que pasa en la central. Los datos se quedan en esta computadora y en la red \
            local del evento: no se envían a internet. El organizador puede borrar la carpeta de datos \
            cuando ya no la necesite.

            Prohibición de apuestas

            Está prohibido usar SIGEBOX, sus resultados parciales o sus datos para apuestas de cualquier \
            tipo. Los totales no se muestran durante la pelea.
            """;

    /** Título, aviso y tarjeta en una misma columna, para que las líneas no queden largas de leer. */
    private static final double COLUMNA = 800;

    private TermsScreen() {
    }

    /** Registra la pantalla; {@code onAccepted} lleva a la pantalla siguiente. */
    public static void register(Screens<Node> screens, TermsGate gate, Runnable onAccepted) {
        screens.register(ID, "Términos", () -> build(gate, onAccepted, Platform::exit));
    }

    static Node build(TermsGate gate, Runnable onAccepted, Runnable onDeclined) {
        var secciones = new VBox(16);
        var parrafos = TEXT.strip().split("\n\n");
        for (int i = 0; i + 1 < parrafos.length; i += 2) { // cada título con su párrafo
            var titulo = Ui.cardTitle(parrafos[i]);
            titulo.getStyleClass().add("terminos-seccion");
            secciones.getChildren().add(new VBox(4, titulo, Ui.body(parrafos[i + 1])));
        }

        var agree = new CheckBox("Leí y acepto los términos, el aviso de privacidad y la prohibición de apuestas");
        var accept = Ui.primary("Aceptar y continuar");
        accept.setDefaultButton(true);
        accept.disableProperty().bind(agree.selectedProperty().not());
        accept.setOnAction(e -> {
            gate.accept();
            onAccepted.run();
        });
        var decline = Ui.secondary("No acepto (salir)");
        decline.setOnAction(e -> {
            gate.decline();
            onDeclined.run();
        });

        var botones = new HBox(12, accept, decline);
        var card = Ui.card(secciones, agree, botones, Ui.why("Marca la casilla para continuar.", accept));
        card.getStyleClass().add("terminos-tarjeta");
        card.setMaxWidth(COLUMNA);
        // v7 §5.3 sin eyebrow: esta pantalla no pertenece a un evento (receta 18).
        var titulo = Ui.screenTitle("ANTES DE EMPEZAR");
        titulo.getStyleClass().add("page-title-v7");
        var encabezado = new HBox(titulo);
        encabezado.setMaxWidth(COLUMNA);
        var sigue = Ui.next("Lee los términos y marca la casilla para continuar.");
        sigue.setMaxWidth(COLUMNA);
        var root = new VBox(16, encabezado, sigue, card);
        root.getStyleClass().add("terminos-v7");
        return root;
    }
}
