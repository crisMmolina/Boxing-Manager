package com.sigebox.central.ui.torneo;

import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import com.sigebox.core.torneo.ResultadoCombate;
import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * «Capturar resultado de papel» (spec 011 §D, ADR 0007): el ganador, el método y lo que el método exige. «Guardar»
 * queda deshabilitado mientras falte algo, con lo que falta escrito junto al formulario. Los totales y los árbitros
 * son opcionales y no se piden aquí.
 */
public final class ResultadoPapelDialog {

    static final ButtonType GUARDAR = new ButtonType("Guardar resultado", ButtonBar.ButtonData.OK_DONE);

    private final String pelea;
    private final String roja;
    private final String azul;
    private final int maxRound;
    private Ganador ganador;
    private Metodo metodo;
    private Integer round;
    private String votos = "";
    private Button guardar;
    /** Si «Guardar» está habilitado; el modal lo lee para Enter y para el botón. */
    private final BooleanProperty aceptable = new SimpleBooleanProperty(false);

    /** @param maxRound el round máximo que se puede capturar (el de los rounds del evento) */
    public ResultadoPapelDialog(String roja, String azul, int maxRound) {
        this("", roja, azul, maxRound);
    }

    /** @param pelea qué pelea es, «Pelea 7 · Femenil · Sub 15 · 54 kg»; {@code ""} si quien abre no lo dice */
    ResultadoPapelDialog(String pelea, String roja, String azul, int maxRound) {
        this.pelea = pelea;
        this.roja = roja;
        this.azul = azul;
        this.maxRound = maxRound;
    }

    void ganador(Ganador g) {
        this.ganador = g;
        actualizar();
    }

    void metodo(Metodo m) {
        this.metodo = m;
        actualizar();
    }

    void round(Integer r) {
        this.round = r;
        actualizar();
    }

    void votos(String texto) {
        this.votos = texto == null ? "" : texto.strip();
        actualizar();
    }

    /** Lo que falta para guardar, o vacío. Nunca deja pasar lo que {@code core} no acepta. */
    String falta() {
        if (ganador == null) {
            return "Elige quién ganó: Roja, Azul o Ninguno.";
        }
        if (metodo == null) {
            return "Elige el método con el que terminó.";
        }
        if (metodo == Metodo.DWO && ganador != Ganador.NINGUNO) {
            return "Con DWO nadie gana: elige Ninguno.";
        }
        if (metodo != Metodo.DWO && ganador == Ganador.NINGUNO) {
            return "Elige Roja o Azul: solo con DWO no hay ganador.";
        }
        if ((metodo == Metodo.RSC || metodo == Metodo.KO) && round == null) {
            return "Elige el round en que terminó.";
        }
        boolean conRound = metodo != Metodo.WP && metodo != Metodo.DWO;
        if (conRound && round != null && (round < 1 || round > maxRound)) {
            return "El round va de 1 a " + maxRound + ".";
        }
        if (metodo == Metodo.WP) {
            if (votos.isEmpty()) {
                return "Escribe la votación de los jueces, por ejemplo 3:2.";
            }
            try {
                Votos.de(votos);
            } catch (IllegalArgumentException e) {
                return "La votación va como 3:2 (ganador:perdedor).";
            }
        }
        try {
            construir();
            return "";
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    boolean listo() {
        return falta().isEmpty();
    }

    /** El resultado de papel con lo capturado, o vacío mientras falte algo. */
    Optional<ResultadoCombate> resultado() {
        return listo() ? Optional.of(construir()) : Optional.empty();
    }

    /** Lo capturado como resultado de papel; {@link ResultadoCombate} valida lo que {@code core} exige. */
    private ResultadoCombate construir() {
        boolean wp = metodo == Metodo.WP;
        Votos v = wp ? Votos.de(votos) : null;
        // Con WP y con DWO no hay round que capturar: un round anterior, de otro método, no se guarda.
        Integer r = wp || metodo == Metodo.DWO ? null : round;
        return new ResultadoCombate(ganador, metodo, r, v, Origen.PAPEL);
    }

    /** El diálogo con «Guardar» deshabilitado mientras no esté listo. */
    Dialog<ButtonType> dialogo() {
        var dialogo = Theme.dialog(new Dialog<ButtonType>());
        dialogo.setTitle("Capturar resultado de papel");
        dialogo.setHeaderText("Capturar resultado de papel");
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, GUARDAR);
        dialogo.getDialogPane().setContent(contenido());
        guardar = (Button) dialogo.getDialogPane().lookupButton(GUARDAR);
        // «Guardar» es el único botón principal del diálogo (DSK-081); «Cancelar» queda secundario.
        guardar.getStyleClass().add("primary");
        actualizar();
        return dialogo;
    }

    /** El formulario: el ganador, el método, lo que el método exige y lo que falta. */
    Node contenido() {
        var esquinas = new ComboBox<Ganador>();
        esquinas.getItems().addAll(Ganador.ROJA, Ganador.AZUL, Ganador.NINGUNO);
        esquinas.setConverter(conversor(g -> g == null ? "" : switch (g) {
            case ROJA -> "Roja · " + roja;
            case AZUL -> "Azul · " + azul;
            case NINGUNO -> "Ninguno";
        }));
        esquinas.setCellFactory(l -> new CeldaEsquina(esquinas, false));
        esquinas.setButtonCell(new CeldaEsquina(esquinas, true));
        esquinas.setPromptText("Elige el ganador");
        esquinas.setMaxWidth(Double.MAX_VALUE);
        esquinas.valueProperty().addListener((o, x, y) -> ganador(y));

        var metodos = new ComboBox<Metodo>();
        metodos.getItems().addAll(Metodo.values());
        metodos.setConverter(conversor(m -> m == null ? "" : nombreMetodo(m)));
        metodos.setPromptText("Elige el método");
        metodos.setMaxWidth(Double.MAX_VALUE);
        metodos.valueProperty().addListener((o, x, y) -> metodo(y));

        var rounds = new ComboBox<Integer>();
        for (int i = 1; i <= maxRound; i++) {
            rounds.getItems().add(i);
        }
        rounds.setPromptText("Round");
        rounds.valueProperty().addListener((o, x, y) -> round(y));

        var votacion = new TextField();
        votacion.setPromptText("Ej. 3:2");
        votacion.textProperty().addListener((o, x, y) -> votos(y));

        // Cada campo entero (con su rótulo) se muestra solo si el método lo usa (DSK-081).
        var roundCampo = Ui.field("Round", rounds);
        var votacionCampo = Ui.field("Votación de los jueces", votacion);
        var falta = Ui.support("");
        falta.getStyleClass().add("why");
        Runnable refrescar = () -> {
            falta.setText(falta());
            falta.setVisible(!listo());
            falta.setManaged(!listo());
            aceptable.set(listo());
            roundCampo.setVisible(metodo == Metodo.RSC || metodo == Metodo.KO || metodo == Metodo.WO
                    || metodo == Metodo.DSQ || metodo == Metodo.ABD);
            roundCampo.setManaged(roundCampo.isVisible());
            votacionCampo.setVisible(metodo == Metodo.WP);
            votacionCampo.setManaged(metodo == Metodo.WP);
        };
        esquinas.valueProperty().addListener((o, x, y) -> refrescar.run());
        metodos.valueProperty().addListener((o, x, y) -> refrescar.run());
        rounds.valueProperty().addListener((o, x, y) -> refrescar.run());
        votacion.textProperty().addListener((o, x, y) -> refrescar.run());
        refrescar.run();

        var ganadorCampo = Ui.field("Ganador", esquinas);
        var metodoCampo = Ui.field("Método", metodos);
        var cual = Ui.body(pelea);
        cual.setManaged(!pelea.isEmpty());
        cual.setVisible(!pelea.isEmpty());
        var box = new VBox(16, cual, Ui.support("Lo que escribió la mesa de papel. Queda marcado como papel, con quién y cuándo."),
                ganadorCampo, metodoCampo, roundCampo, votacionCampo, falta); // el ganador, solo: el nombre va completo
        box.getStyleClass().add("torneo-dialogo");
        box.setPrefWidth(512);
        return box;
    }

    /** Anula el resultado de papel con motivo obligatorio (spec 011 §D); vacío si se cancela. */
    static Optional<String> motivoDeAnular() {
        var motivo = new TextField();
        motivo.setPromptText("Ej. se capturó el combate equivocado");
        var conMotivo = Bindings.createBooleanBinding(
                () -> motivo.getText() != null && !motivo.getText().isBlank(), motivo.textProperty());
        var contenido = new VBox(16,
                Ui.body("El resultado queda anulado, con su motivo, y el avance se rehace. No se borra."),
                Ui.field("Motivo", motivo));
        contenido.getStyleClass().add("torneo-dialogo");
        var aceptado = new Modal("Anular resultado", contenido, "Anular resultado").aceptable(conMotivo).mostrar();
        return aceptado ? Optional.of(motivo.getText().strip()).filter(s -> !s.isEmpty()) : Optional.empty();
    }

    /** Muestra el modal en la misma ventana y devuelve el resultado guardado; vacío si se cancela. */
    static Optional<ResultadoCombate> mostrar(String roja, String azul, int maxRound) {
        return capturar(new ResultadoPapelDialog(roja, azul, maxRound));
    }

    /** Como el anterior, diciendo qué {@code pelea} es (v7, receta 25). */
    static Optional<ResultadoCombate> mostrar(String pelea, String roja, String azul, int maxRound) {
        return capturar(new ResultadoPapelDialog(pelea, roja, azul, maxRound));
    }

    /** El modal con {@code d} (quizá ya capturado en parte); vacío si se cancela. */
    static Optional<ResultadoCombate> capturar(ResultadoPapelDialog d) {
        var guardado = new Modal("Capturar resultado de papel", d.contenido(), "Guardar resultado")
                .aceptable(d.aceptable).mostrar();
        return guardado ? d.resultado() : Optional.empty();
    }

    private void actualizar() {
        if (guardar != null) {
            guardar.setDisable(!listo());
        }
        aceptable.set(listo());
    }

    /** Una opción de «Ganador»: el cuadro del color de su esquina y el nombre completo (v7, receta 25). */
    private static final class CeldaEsquina extends ListCell<Ganador> {

        private final ComboBox<Ganador> combo;

        /** Sin valor, el botón dice qué elegir; una celda vacía de la lista no dice nada. */
        private final boolean boton;

        CeldaEsquina(ComboBox<Ganador> combo, boolean boton) {
            this.combo = combo;
            this.boton = boton;
        }

        @Override
        protected void updateItem(Ganador g, boolean vacia) {
            super.updateItem(g, vacia);
            setText(vacia || g == null ? boton ? combo.getPromptText() : null : combo.getConverter().toString(g));
            Region cuadro = null;
            if (!vacia && g != null && g != Ganador.NINGUNO) {
                cuadro = new Region();
                cuadro.getStyleClass().add(g == Ganador.ROJA ? "torneo-esquina-red" : "torneo-esquina-blue");
            }
            setGraphic(cuadro);
            setGraphicTextGap(10);
        }
    }

    private static <T> StringConverter<T> conversor(java.util.function.Function<T, String> texto) {
        return new StringConverter<>() {
            @Override
            public String toString(T valor) {
                return texto.apply(valor);
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        };
    }

    /** El nombre de cada método tal como se lee en la mesa. */
    static String nombreMetodo(Metodo m) {
        return switch (m) {
            case WP -> "Decisión por puntos (WP)";
            case RSC -> "Parada del réferi (RSC)";
            case KO -> "Nocaut (KO)";
            case WO -> "Se presentó uno solo (WO)";
            case DWO -> "No se presentó ninguno (DWO)";
            case DSQ -> "Descalificación (DSQ)";
            case ABD -> "Abandono (ABD)";
        };
    }
}
