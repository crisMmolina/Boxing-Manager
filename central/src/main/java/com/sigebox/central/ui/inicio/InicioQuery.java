package com.sigebox.central.ui.inicio;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Estado;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.ui.funcion.FuncionView;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Historial de eventos para Inicio, por creación, el más reciente primero. El que usa toda la central es el evento
 * abierto (ADR 0011), que puede ser cualquiera de la lista. El estado de cada pelea sale de
 * {@link FuncionService#cartelera}, el mismo que ve la cartelera.
 */
public final class InicioQuery {

    /**
     * Las tres cifras de la tarjeta «En curso» (DSK-101), de {@link PeleasDelEvento}: las peleas del evento, las que ya
     * tienen resultado (o se saltaron) y la pelea actual (la que está en vivo o la siguiente por pelear).
     */
    public record Cifras(int peleas, int conResultado, int actual) {

        /** Sin peleas: un evento recién creado. */
        public static final Cifras VACIAS = new Cifras(0, 0, 0);
    }

    /**
     * Una fila de Inicio; {@code ultimo} = es el evento abierto (ADR 0011), el que usa toda la central. {@code detalle} es
     * «fecha · rounds · jueces por pelea», la línea de la tarjeta «En curso».
     */
    public record Evento(String id, String nombre, String fecha, String resumen, boolean ultimo, String estado,
            String detalle, Cifras cifras) {

        /** Un evento anterior: sin estado del torneo, se ve como siempre. */
        public Evento(String id, String nombre, String fecha, String resumen, boolean ultimo) {
            this(id, nombre, fecha, resumen, ultimo, null);
        }

        public Evento(String id, String nombre, String fecha, String resumen, boolean ultimo, String estado) {
            this(id, nombre, fecha, resumen, ultimo, estado, "", Cifras.VACIAS);
        }

        /**
         * Lo que dice la fila de un evento anterior: un evento de cartelera a mano ya cerró, así que no cuenta
         * «N cerradas» (decía «Cerrada» y «0 cerradas»); uno de torneo conserva su «N de M peleas · K divisiones».
         */
        public String resumenDeAnterior() {
            return estado == null ? resumen.split(" · ")[0] : resumen;
        }

        /** El evento en curso: el abierto mientras le falte una pelea por resolver. */
        public boolean enCurso() {
            boolean terminado = "Terminado".equals(estado)
                    || (cifras.peleas() > 0 && cifras.conResultado() == cifras.peleas());
            return ultimo && !terminado;
        }
    }

    /** A dónde lleva abrir un evento. */
    public enum Destino {
        /** Tiene una pelea activa: En vivo. */
        EN_VIVO,
        /** Es el evento en curso sin pelea activa: su cartelera editable. */
        EVENTO,
        /** Otro evento, que no es el abierto: su cartelera, para consultar. */
        CARTELERA
    }

    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("es-MX"));

    private final Database db;
    private final FuncionService funciones;
    private final PeleasDelEvento peleas;

    public InicioQuery(Database db, FuncionService funciones) {
        this(db, funciones, null);
    }

    /** Con las peleas del evento: los eventos de torneo dicen su estado y «N de M peleas · K divisiones». */
    public InicioQuery(Database db, FuncionService funciones, PeleasDelEvento peleas) {
        this.db = db;
        this.funciones = funciones;
        this.peleas = peleas;
    }

    /** Ids del más reciente al más antiguo. */
    List<String> ids() {
        return db.inTransaction(c -> {
            var out = new ArrayList<String>();
            try (var ps = c.prepareStatement("SELECT id FROM funcion ORDER BY created_ms DESC, rowid DESC");
                    var rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
            }
            return out;
        });
    }

    public List<Evento> eventos() {
        var ids = ids();
        var abierto = new FuncionRepository(db).abierto().orElse(null);
        var out = new ArrayList<Evento>();
        for (int i = 0; i < ids.size(); i++) {
            var f = funciones.funcion(ids.get(i));
            var torneo = torneo(f.id());
            var resumen = torneo != null ? torneo.resumen() : FuncionView.resumen(funciones.cartelera(f.id()));
            var detalle = fechaLarga(f.fecha()) + " · " + FuncionView.detalle(f.baseRounds(), f.baseJueces())
                    + " por pelea";
            boolean esElAbierto = f.id().equals(abierto);
            // Las cifras solo las usa la tarjeta «En curso», que es la del evento abierto.
            out.add(new Evento(f.id(), nombre(f), fecha(f.fecha()), resumen, esElAbierto,
                    torneo != null ? torneo.estado() : null, detalle, esElAbierto ? cifras(f.id()) : Cifras.VACIAS));
        }
        return out;
    }

    /** Las tres cifras de la tarjeta «En curso», de las peleas del evento (o de su cartelera sin ellas). */
    private Cifras cifras(String evento) {
        if (peleas == null) {
            var cartelera = funciones.cartelera(evento);
            long resueltas = cartelera.stream()
                    .filter(f -> f.estado() == Estado.CERRADA || f.estado() == Estado.SALTADA).count();
            return new Cifras(cartelera.size(), (int) resueltas, Nav.progress(cartelera)[0]);
        }
        var lista = peleas.peleas(evento);
        long resueltas = lista.stream().filter(PeleasDelEvento.PeleaDelEvento::resuelta).count();
        return new Cifras(lista.size(), (int) resueltas, peleas.progreso(evento).actual());
    }

    /** Estado y resumen de un evento de torneo, según su lista de peleas; {@code null} si no es de torneo. */
    private record Avance(String estado, String resumen) {}

    private Avance torneo(String evento) {
        if (peleas == null) {
            return null;
        }
        var lista = peleas.peleas(evento);
        if (lista.stream().noneMatch(p -> p.division() != null)) {
            return null; // sin divisiones: un evento anterior (cartelera a mano)
        }
        long resueltas = lista.stream().filter(PeleasDelEvento.PeleaDelEvento::resuelta).count();
        long divisiones = lista.stream().filter(p -> p.division() != null).map(p -> p.division().id()).distinct().count();
        boolean empezo = resueltas > 0 || lista.stream().anyMatch(p -> p.estado() == PeleasDelEvento.Estado.EN_VIVO);
        var estado = peleas.resueltas(evento) ? "Terminado" : empezo ? "En curso" : "Sin empezar";
        return new Avance(estado, resueltas + " de " + lista.size() + " peleas · " + divisiones
                + (divisiones == 1 ? " división" : " divisiones"));
    }

    public Destino destino(String id) {
        if (new FuncionRepository(db).abierto().filter(id::equals).isEmpty()) {
            return Destino.CARTELERA;
        }
        return funciones.cartelera(id).stream().anyMatch(f -> f.estado() == Estado.EN_CURSO)
                ? Destino.EN_VIVO : Destino.EVENTO;
    }

    /** El nombre guardado o, si no tiene, "Evento 27 oct 2026" (DESIGN v4 §7.1). */
    static String nombre(FuncionService.Funcion f) {
        return f.nombre() == null || f.nombre().isBlank() ? "Evento " + fecha(f.fecha()) : f.nombre();
    }

    /** "Sábado 17 de mayo de 2026": la fecha de la tarjeta «En curso». */
    static String fechaLarga(String iso) {
        try {
            var largo = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-MX"))
                    .format(LocalDate.parse(iso));
            return Character.toUpperCase(largo.charAt(0)) + largo.substring(1);
        } catch (DateTimeParseException e) {
            return iso;
        }
    }

    /** "3 nov 2026" (sin el punto que Java pone a la abreviatura del mes). */
    static String fecha(String iso) {
        try {
            return FECHA.format(LocalDate.parse(iso)).replace(".", "");
        } catch (DateTimeParseException e) {
            return iso;
        }
    }
}
