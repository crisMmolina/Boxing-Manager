package com.sigebox.central.ui.result;

import com.sigebox.central.export.ExportService;
import com.sigebox.central.export.ReporteEvento;
import com.sigebox.central.export.ReporteEvento.Entrada;
import com.sigebox.central.export.ResultSheet;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Estado;
import com.sigebox.central.service.FuncionService.Fila;
import com.sigebox.central.service.FuncionService.Funcion;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Ui;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/**
 * «Reporte del evento» (DSK-070): la exportación principal en Resultado y Evento. Se arma de lo guardado
 * ({@link FuncionService#cartelera} y la {@link ResultSheet} de cada pelea cerrada, que calcula {@code core}); la
 * pantalla no calcula nada. Solo se puede generar con todas las peleas cerradas o saltadas; antes, el botón se ve
 * deshabilitado con su motivo. Se puede volver a generar cuantas veces haga falta.
 */
public final class ReporteDelEvento {

    /** Texto del botón. */
    public static final String TEXTO = "Reporte del evento";

    private final FuncionService funciones;
    private final Function<String, ResultSheet> hoja;
    private final ExportService export;
    private final Supplier<Optional<String>> funcionId;
    private final Exportar.Guardar guardar;

    /**
     * @param hoja la hoja de una pelea cerrada ({@code ResultService::sheet})
     * @param funcionId el evento en curso, si hay
     */
    public ReporteDelEvento(FuncionService funciones, Function<String, ResultSheet> hoja, ExportService export,
            Supplier<Optional<String>> funcionId, Exportar.Guardar guardar) {
        this.funciones = funciones;
        this.hoja = hoja;
        this.export = export;
        this.funcionId = funcionId;
        this.guardar = guardar;
    }

    /** Con el diálogo de archivo de la app. */
    public ReporteDelEvento(FuncionService funciones, Function<String, ResultSheet> hoja, ExportService export,
            Supplier<Optional<String>> funcionId) {
        this(funciones, hoja, export, funcionId, Exportar.DIALOGO);
    }

    /** El evento en curso, si hay. */
    public Optional<String> funcionId() {
        return funcionId.get();
    }

    /** La cartelera del evento en curso; vacía si no hay evento. */
    public List<Fila> cartelera() {
        return funcionId().map(funciones::cartelera).orElse(List.of());
    }

    /** Vacío si el reporte se puede generar; si no, por qué: «Faltan 2 peleas por cerrar». */
    public static String motivo(List<Fila> rows) {
        if (rows.isEmpty()) {
            return "El evento no tiene peleas";
        }
        long faltan = rows.stream().filter(r -> r.estado() != Estado.CERRADA && r.estado() != Estado.SALTADA).count();
        if (faltan == 0) {
            return "";
        }
        return faltan == 1 ? "Falta 1 pelea por cerrar" : "Faltan " + faltan + " peleas por cerrar";
    }

    /** El reporte con cada pelea de la cartelera en su estado; solo las cerradas llevan su hoja. */
    static ReporteEvento reporte(Funcion f, List<Fila> rows, Function<String, ResultSheet> hoja) {
        var peleas = rows.stream().map(r -> switch (r.estado()) {
            case CERRADA -> Entrada.cerrada(r.orden(), hoja.apply(r.peleaId()));
            case SALTADA -> Entrada.saltada(r.orden(), r.roja(), r.azul());
            default -> Entrada.sinCerrar(r.orden(), r.roja(), r.azul());
        }).toList();
        return new ReporteEvento(f.nombre(), f.fecha(), peleas);
    }

    /** Nombre sugerido sin extensión: «reporte-velada-de-mayo-2026-11-09»; sin nombre, «reporte-evento-<fecha>». */
    public static String archivo(Funcion f) {
        var nombre = f.nombre() == null || f.nombre().isBlank() ? "evento" : f.nombre();
        var slug = Normalizer.normalize(nombre, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return "reporte-" + (slug.isEmpty() ? "evento" : slug) + "-" + f.fecha();
    }

    /**
     * El botón «Reporte del evento» de {@code funcionId} con su menú PDF, CSV y Excel. Listo: principal. Si no:
     * secundario, deshabilitado y con su motivo (que se ve en {@link Accion#motivo()}).
     */
    public Accion accion(String funcionId, Label status) {
        var rows = funciones.cartelera(funcionId);
        var motivo = motivo(rows);
        boolean listo = motivo.isEmpty();
        var boton = listo ? Ui.primary(TEXTO) : Ui.secondary(TEXTO);
        boton.setId("reporte-evento");
        if (listo) {
            var icon = Icons.icon("file-text", 16);
            icon.getStyleClass().add("on-primary");
            boton.setGraphic(icon);
        }
        Exportar.menu(boton, () -> archivo(funciones.funcion(funcionId)),
                () -> export.pdf(armar(funcionId)), () -> export.csvBytes(armar(funcionId)),
                () -> export.xlsx(armar(funcionId)), status, guardar);
        boton.setDisable(!listo);
        return new Accion(boton, Ui.why(motivo, boton), listo);
    }

    private ReporteEvento armar(String funcionId) {
        return reporte(funciones.funcion(funcionId), funciones.cartelera(funcionId), hoja);
    }

    /**
     * El botón, su motivo (visible solo mientras está deshabilitado) y si está listo.
     */
    public record Accion(Button boton, Label motivo, boolean listo) {

        /** El botón y su motivo en una línea, para ponerlos debajo del contenido mientras no está listo. */
        public HBox fila() {
            var row = new HBox(12, boton, motivo);
            row.setAlignment(Pos.CENTER_LEFT);
            return row;
        }
    }
}
