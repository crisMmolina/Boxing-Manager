package com.sigebox.central.ui.inicio;

import com.sigebox.central.service.FuncionService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.funcion.FuncionView;
import com.sigebox.central.ui.theme.Skeleton;
import com.sigebox.central.ui.theme.Ui;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Cartelera del evento abierto, solo para consultar: peleas en orden con su estado. Se edita en el paso Evento. Inicio
 * ya no lleva aquí: cualquier evento se abre y se continúa (spec 014 §D).
 */
public final class CarteleraScreen {

    public static final String ID = "cartelera";

    private final FuncionService funciones;
    private final Supplier<String> selected;
    private final Executor reads;

    private record Snapshot(FuncionService.Funcion funcion, List<FuncionService.Fila> rows) {
    }

    public CarteleraScreen(FuncionService funciones, Supplier<String> selected) {
        this(funciones, selected, LiveRefresh.DIRECT);
    }

    /** Con las lecturas en {@code reads}: mientras no llegan, la pantalla muestra su skeleton. */
    public CarteleraScreen(FuncionService funciones, Supplier<String> selected, Executor reads) {
        this.funciones = funciones;
        this.selected = selected;
        this.reads = reads;
    }

    public Node build() {
        var id = selected.get();
        if (id == null) {
            return pantalla(titulo("Cartelera".toUpperCase(Locale.ROOT)), Ui.next("Elige un evento en Inicio."));
        }
        var root = pantalla(titulo("Cartelera".toUpperCase(Locale.ROOT)), Skeleton.lines(3));
        root.setMaxWidth(900); // como en main: la cartelera no se estira más de 900 px
        LiveRefresh.watch(root, reads, () -> new Snapshot(funciones.funcion(id), funciones.cartelera(id)),
                s -> LiveRefresh.swap(root, view(s)));
        return root;
    }

    private static VBox pantalla(Node... nodos) {
        var root = new VBox(16, nodos);
        root.getStyleClass().add("cartelera-v7");
        return root;
    }

    /**
     * Título a la izquierda con el eyebrow «INICIO» (v7 §5.3). No va en mayúsculas: es el nombre del evento como lo
     * escribió la mesa (lo fija InicioTest).
     */
    private static VBox titulo(String texto) {
        var eyebrow = new Label("Inicio".toUpperCase(Locale.ROOT));
        eyebrow.getStyleClass().add("cartelera-eyebrow");
        return new VBox(2, eyebrow, Ui.screenTitle(texto));
    }

    private static List<Node> view(Snapshot s) {
        var f = s.funcion();
        var resumen = new Label(FuncionView.resumen(s.rows()).toUpperCase(Locale.ROOT));
        resumen.getStyleClass().add("cartelera-resumen");
        var tabla = Ui.card(resumen);
        if (s.rows().isEmpty()) {
            var vacia = new Label("Este evento no tiene peleas.");
            vacia.getStyleClass().add("cartelera-sin-peleas");
            tabla.getChildren().add(vacia);
        } else {
            var numero = new Label("N.º");
            numero.getStyleClass().add("cartelera-columna-numero");
            // Las esquinas se leen en el encabezado: la franja roja va antes del nombre y la azul después (§5.5).
            var columnas = new HBox(12, numero, new Label("ROJA vs AZUL"), Ui.grow(),
                    new Label("Estado".toUpperCase(Locale.ROOT)));
            columnas.getStyleClass().add("cartelera-columnas");
            tabla.getChildren().add(columnas);
            for (var fila : s.rows()) {
                tabla.getChildren().add(fila(fila));
            }
        }
        var titulo = titulo(InicioQuery.nombre(f));
        titulo.getChildren().add(Ui.support(InicioQuery.fecha(f.fecha()) + " · "
                + FuncionView.detalle(f.baseRounds(), f.baseJueces()) + ". Esta vista solo se consulta."));
        return List.of(titulo, Ui.next("Vuelve a Inicio para abrir otro evento."), tabla);
    }

    /** Una pelea: su número, las franjas de las dos esquinas junto a los nombres (§5.5) y el estado con punto (§5.6). */
    private static Node fila(FuncionService.Fila fila) {
        var numero = new Label(String.valueOf(fila.orden()));
        numero.getStyleClass().add("cartelera-numero");
        numero.setAccessibleText("Pelea " + fila.orden());
        var nombres = Ui.body(fila.roja() + " vs " + fila.azul());
        nombres.getStyleClass().add("cartelera-nombres");
        nombres.setMinWidth(0);
        HBox.setHgrow(nombres, Priority.SOMETIMES);
        var punto = marca("cartelera-punto");
        var estado = new Label(FuncionView.estado(fila.estado()), punto);
        estado.setGraphicTextGap(8);
        estado.setMinWidth(Region.USE_PREF_SIZE);
        estado.getStyleClass().addAll("cartelera-estado", switch (fila.estado()) {
            case PROGRAMADA -> "blue"; // §5.6: por pelear, azul
            case EN_CURSO -> "red"; // en vivo, rojo
            case SALTADA -> "saltada";
            case CERRADA -> "cerrada";
        });
        // Roja antes del nombre y azul pegada después: el texto de la pelea es «Roja vs Azul» y cada franja dice su esquina.
        var enfrentamiento = new HBox(8, marca("cartelera-franja-red"), nombres, marca("cartelera-franja-blue"));
        enfrentamiento.setAlignment(Pos.CENTER_LEFT);
        var line = new HBox(12, numero, enfrentamiento, Ui.grow(), estado);
        line.getStyleClass().add("cartelera-fila");
        if (fila.estado() == FuncionService.Estado.EN_CURSO) {
            line.getStyleClass().add("activa"); // §5.5: fila activa, fondo rojo-suave y número en rojo-esquina
        }
        line.setAlignment(Pos.CENTER_LEFT);
        return line;
    }

    private static Region marca(String clase) {
        var r = new Region();
        r.getStyleClass().add(clase);
        return r;
    }
}
