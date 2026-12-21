package com.sigebox.central.ui.result;

import com.sigebox.central.export.ExportService;
import com.sigebox.central.export.ReporteEvento;
import com.sigebox.central.export.ReporteEvento.Campeon;
import com.sigebox.central.export.ReporteEvento.Entrada;
import com.sigebox.central.export.ReporteSesion;
import com.sigebox.central.export.ResultSheet;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Estado;
import com.sigebox.central.service.FuncionService.Fila;
import com.sigebox.central.service.FuncionService.Funcion;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.PeleasDelEvento.PeleaDelEvento;
import com.sigebox.central.service.SesionService.Esquina;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Ui;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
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
 *
 * <p>DSK-096 (spec 012 §F): con {@link #conTorneo} y un evento de torneo, el reporte sale de
 * {@link PeleasDelEvento} (todas las peleas del evento con su número, división, esquinas, ganador, método y marca
 * «papel») y trae el campeón de cada división; se genera cuando todas tienen resultado. Un evento anterior (sin
 * divisiones) sigue saliendo de su cartelera, como antes.
 */
public final class ReporteDelEvento {

    /** Texto del botón. */
    public static final String TEXTO = "Reporte del evento";

    private final FuncionService funciones;
    private final Function<String, ResultSheet> hoja;
    private final ExportService export;
    private final Supplier<Optional<String>> funcionId;
    private final Exportar.Guardar guardar;
    private PeleasDelEvento peleas;
    private CombateService combates;
    private TorneoService torneo;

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
        var delTorneo = delTorneo(funcionId);
        var motivo = delTorneo.isEmpty() ? motivo(funciones.cartelera(funcionId)) : motivoTorneo(delTorneo);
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

    /**
     * Da al reporte las peleas del evento y los servicios del torneo (como {@code FuncionFlow#conTorneo}). Sin esto,
     * todo sigue con la cartelera a mano.
     */
    public ReporteDelEvento conTorneo(PeleasDelEvento peleas, CombateService combates, TorneoService torneo) {
        this.peleas = peleas;
        this.combates = combates;
        this.torneo = torneo;
        return this;
    }

    /** Las peleas del torneo de {@code funcionId}; vacías si el evento es anterior (sin combates) o no hay torneo. */
    private List<PeleaDelEvento> delTorneo(String funcionId) {
        if (peleas == null) {
            return List.of();
        }
        var lista = peleas.peleas(funcionId);
        return lista.stream().anyMatch(p -> p.combateId() != null) ? lista : List.of();
    }

    /** Vacío si el reporte del torneo se puede generar; si no, por qué: «Faltan 2 peleas por cerrar». */
    static String motivoTorneo(List<PeleaDelEvento> lista) {
        long faltan = lista.stream().filter(p -> !p.resuelta()).count();
        if (faltan == 0) {
            return "";
        }
        return faltan == 1 ? "Falta 1 pelea por cerrar" : "Faltan " + faltan + " peleas por cerrar";
    }

    /** El reporte de un torneo: sus peleas tal como las guardó la central y el campeón de cada división. */
    private ReporteEvento reporteTorneo(String funcionId, Funcion f, List<PeleaDelEvento> lista) {
        var filas = new ArrayList<ReporteSesion.Fila>();
        for (var p : lista) {
            var pendiente = switch (p.estado()) {
                case EN_VIVO -> ReporteSesion.Pendiente.EN_VIVO;
                case POR_DEFINIR -> ReporteSesion.Pendiente.POR_DEFINIR;
                default -> ReporteSesion.Pendiente.POR_PELEAR;
            };
            filas.add(new ReporteSesion.Fila(p.numero(), p.numero(),
                    p.division() == null ? "" : TorneoQuery.titulo(p.division()), nombre(p.roja()), club(p.roja()),
                    nombre(p.azul()), club(p.azul()), pendiente, p.resultado()));
        }
        var inscritos = new HashMap<Long, Esquina>();
        torneo.inscritos(funcionId).forEach(i -> inscritos.put(i.id(), new Esquina(i.id(), i.nombre(), i.club())));
        var campeones = new ArrayList<Campeon>();
        for (var d : torneo.divisiones(funcionId)) {
            var campeon = combates.llave(funcionId, d.id()).campeon().map(inscritos::get);
            campeones.add(new Campeon(TorneoQuery.titulo(d), campeon.map(Esquina::nombre).orElse(null),
                    campeon.map(Esquina::club).orElse("")));
        }
        return ReporteEvento.deTorneo(f.nombre(), f.fecha(), filas, campeones);
    }

    private static String nombre(Esquina e) {
        return e == null ? "Por definir" : e.nombre();
    }

    private static String club(Esquina e) {
        return e == null || e.club() == null ? "" : e.club();
    }

    ReporteEvento armar(String funcionId) {
        var lista = delTorneo(funcionId);
        if (!lista.isEmpty()) {
            return reporteTorneo(funcionId, funciones.funcion(funcionId), lista);
        }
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
