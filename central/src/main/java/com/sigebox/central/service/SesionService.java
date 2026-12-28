package com.sigebox.central.service;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.CombateRepository.CombateRow;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.PeleadorRepository;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.torneo.Acomodo;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.ClaveDivision;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import com.sigebox.core.torneo.Sesiones;
import com.sigebox.core.torneo.Sesiones.Fijado;
import com.sigebox.core.torneo.Sesiones.Ref;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Sesiones del evento (spec 011 §E, ADR 0007): la sesión k reúne los combates de la ronda k de todas las divisiones.
 * La propuesta (sesión, orden y número de pelea) la hace {@link Sesiones} de {@code core}; este servicio la guarda en
 * {@code combate} y la vuelve a pedir en cada lectura, así que un combate que se vuelve pelea (sus dos esquinas ya se
 * conocen) entra a su sesión solo.
 *
 * <p><b>Cambios a mano.</b> Subir, bajar o mover un combate dentro de su sesión, o pasarlo a otra sesión, lo deja
 * {@code fijado_a_mano} con su sesión y su lugar; la propuesta lo respeta y los demás llenan los huecos. Cada cambio
 * va a la bitácora ({@code SESION_ORDEN}, {@code SESION_MOVIDA}) con ids, sin nombres.
 *
 * <p><b>Combates ya peleados.</b> Un combate con pelea en vivo o con resultado no se mueve, y guarda su número de
 * pelea: la propuesta lo deja en su lugar (como fijado) y su número no se recalcula aunque entren otros combates
 * antes que él ({@link Sesiones}, «Números estables»).
 */
public final class SesionService {

    /** Una esquina de una pelea: el inscrito, su nombre y su club. */
    public record Esquina(long inscritoId, String nombre, String club) {}

    /**
     * Una pelea de la sesión, lista para mostrarse.
     *
     * @param combateId id del combate en la base
     * @param sesion la sesión (1 = la primera ronda)
     * @param orden el lugar dentro de la sesión, desde 1
     * @param numero el número de pelea en todo el evento
     * @param division la división del combate
     * @param ronda la ronda del combate en su llave
     * @param roja la esquina roja
     * @param azul la esquina azul
     * @param estado {@link Avance.Estado#LISTO} (por pelear o en vivo) o {@link Avance.Estado#DECIDIDO}
     * @param resultado el resultado vigente, o {@code null}
     * @param peleaId la pelea en vivo del combate, o {@code null}
     * @param enVivo {@code true} si su pelea en vivo no ha cerrado
     * @param fijado {@code true} si la mesa lo cambió a mano
     */
    public record PeleaSesion(long combateId, int sesion, int orden, int numero, TorneoService.Division division,
            int ronda, Esquina roja, Esquina azul, Avance.Estado estado, ResultadoCombate resultado, String peleaId,
            boolean enVivo, boolean fijado) {

        /** {@code true} si tiene resultado (de una pelea cerrada o de papel). */
        public boolean conResultado() {
            return resultado != null;
        }

        /** {@code true} si el resultado se capturó desde papel. */
        public boolean papel() {
            return resultado != null && resultado.origen() == Origen.PAPEL;
        }

        /** {@code true} si ya no se mueve: está en vivo, tiene pelea o tiene resultado. */
        public boolean bloqueada() {
            return enVivo || peleaId != null || resultado != null;
        }
    }

    /**
     * Una sesión con sus peleas en orden.
     *
     * @param numero la sesión (1 = la primera ronda)
     * @param peleas sus peleas, por orden
     * @param esperan combates de esa ronda que todavía esperan a sus dos esquinas
     */
    public record Sesion(int numero, List<PeleaSesion> peleas, int esperan) {

        public Sesion {
            peleas = List.copyOf(peleas);
        }

        /** Cuántas peleas ya tienen resultado. */
        public int conResultado() {
            return (int) peleas.stream().filter(PeleaSesion::conResultado).count();
        }

        /** {@code true} si todas sus peleas tienen resultado y no espera a nadie. */
        public boolean resuelta() {
            return !peleas.isEmpty() && conResultado() == peleas.size() && esperan == 0;
        }
    }

    /** Por qué un combate no se mueve (DESIGN §7.12). */
    public static final String CON_RESULTADO = "Ese combate ya tiene resultado.";
    public static final String EN_VIVO = "Ese combate se está peleando.";

    private final Database db;
    private final TorneoService torneo;
    private final CombateService combates;
    private final CombateRepository filas;
    private final PeleadorRepository peleadores;
    private final PeleaRepository peleas;
    private final FuncionRepository funciones;

    public SesionService(Database db, TorneoService torneo, CombateService combates) {
        this.db = db;
        this.torneo = torneo;
        this.combates = combates;
        this.filas = new CombateRepository(db);
        this.peleadores = new PeleadorRepository(db);
        this.peleas = new PeleaRepository(db);
        this.funciones = new FuncionRepository(db);
    }

    /**
     * Las sesiones del evento, de la 1 a la última con peleas. Guarda la propuesta de {@code core} en cada combate
     * (sesión, orden y número) sin tocar los fijados a mano ni el número de los ya peleados, y saca de su sesión a
     * los combates que dejaron de ser pelea (por ejemplo, tras anular un resultado).
     */
    public synchronized List<Sesion> sesiones(String evento) {
        var estado = leer(evento);
        var propuesta = proponer(estado);
        guardar(estado, propuesta);
        return vistas(evento, leer(evento), propuesta);
    }

    /**
     * Lo que no se ve en las sesiones y las explica (spec 014, punto 8). Solo lee: no cambia el orden ni los números.
     *
     * @param sinSortear divisiones con dos inscritos o más y sin sorteo: sus peleas todavía no están en ninguna sesión
     * @param descansos quienes pasan directo a la segunda ronda por descanso
     */
    public record Panorama(List<TorneoService.Division> sinSortear, List<TorneoService.Inscrito> descansos) {

        public Panorama {
            sinSortear = List.copyOf(sinSortear);
            descansos = List.copyOf(descansos);
        }
    }

    /** Qué falta por sortear y quién pasa por descanso. Una división de un solo inscrito no falta: es campeón. */
    public synchronized Panorama panorama(String evento) {
        var estado = leer(evento);
        var sorteadas = new HashSet<>(estado.divisionDe().values());
        var sinSortear = torneo.divisiones(evento).stream()
                .filter(d -> d.inscritos() >= 2 && !sorteadas.contains(d.id())).toList();
        var inscritos = new HashMap<Long, TorneoService.Inscrito>();
        torneo.inscritos(evento).forEach(i -> inscritos.put(i.id(), i));
        var descansos = estado.avances().values().stream().flatMap(a -> a.combates().stream())
                .filter(c -> c.estado() == Avance.Estado.DESCANSO).map(c -> inscritos.get(c.roja()))
                .filter(java.util.Objects::nonNull).toList();
        return new Panorama(sinSortear, descansos);
    }

    /** {@code true} si hay una pelea en vivo sin cerrar en la central (no se puede crear otra). */
    public boolean hayPeleaEnVivo() {
        return peleas.findActive().isPresent();
    }

    /**
     * Pone el combate en el lugar {@code lugar} de su sesión (Subir, Bajar o arrastrar). Lo deja fijado a mano y
     * los demás se recorren. No hace nada si ya está en ese lugar.
     *
     * @throws IllegalArgumentException si el combate no es del evento, no está en una sesión o el lugar no cabe
     * @throws IllegalStateException si el combate se está peleando o ya tiene resultado
     */
    public synchronized void mover(String evento, long combateId, int lugar) {
        var estado = leer(evento);
        var propuesta = proponer(estado);
        guardar(estado, propuesta);
        var pelea = pelea(propuesta, combateId, estado);
        movible(estado, pelea);
        var sesion = propuesta.get(pelea.sesion() - 1);
        if (lugar < 1 || lugar > sesion.size()) {
            throw new IllegalArgumentException("el lugar " + lugar + " no cabe en la sesión " + pelea.sesion()
                    + ", que tiene " + sesion.size() + " peleas");
        }
        if (lugar == pelea.orden()) {
            return;
        }
        var orden = new ArrayList<>(sesion);
        orden.remove(pelea);
        orden.add(lugar - 1, pelea);
        int desde = pelea.orden();
        db.inTransaction(c -> {
            fijar(estado, orden, pelea.sesion(), combateId);
            funciones.log(evento, "SESION_ORDEN", "combate " + combateId + " · sesión " + pelea.sesion()
                    + " · lugar " + desde + " → lugar " + lugar);
            return null;
        });
        var nuevo = leer(evento);
        guardar(nuevo, proponer(nuevo));
    }

    /**
     * Pasa el combate a otra sesión, al final de ella. Lo deja fijado a mano.
     *
     * @throws IllegalArgumentException si el combate no es del evento o la sesión es menor que 1
     * @throws IllegalStateException si el combate se está peleando o ya tiene resultado
     */
    public synchronized void cambiarSesion(String evento, long combateId, int sesion) {
        if (sesion < 1) {
            throw new IllegalArgumentException("sesión fuera de rango: " + sesion);
        }
        var estado = leer(evento);
        var propuesta = proponer(estado);
        guardar(estado, propuesta);
        var pelea = pelea(propuesta, combateId, estado);
        movible(estado, pelea);
        if (sesion == pelea.sesion()) {
            return;
        }
        var origen = new ArrayList<>(propuesta.get(pelea.sesion() - 1));
        origen.remove(pelea);
        var destino = new ArrayList<Sesiones.Pelea<Long>>(
                sesion <= propuesta.size() ? propuesta.get(sesion - 1) : List.of());
        destino.add(pelea);
        int desde = pelea.sesion();
        db.inTransaction(c -> {
            fijar(estado, origen, desde, -1);
            fijar(estado, destino, sesion, combateId);
            funciones.log(evento, "SESION_MOVIDA", "combate " + combateId + " · sesión " + desde + " → sesión "
                    + sesion);
            return null;
        });
        var nuevo = leer(evento);
        guardar(nuevo, proponer(nuevo));
    }

    /** Pelea en vivo el combate ({@link CombateService#pelearEnVivo}); desde ahí su número ya no cambia. */
    public synchronized Pelea pelearEnVivo(String evento, long combateId) {
        sesiones(evento);
        var pelea = combates.pelearEnVivo(evento, combateId);
        sesiones(evento);
        return pelea;
    }

    /** Captura desde papel el resultado del combate ({@link CombateService#capturarPapel}). */
    public synchronized long capturarPapel(String evento, long combateId, Ganador ganador, Metodo metodo,
            Integer round, Votos votos) {
        sesiones(evento);
        long id = combates.capturarPapel(evento, combateId, ganador, metodo, round, votos, null, null);
        sesiones(evento);
        return id;
    }

    // ---------------------------------------------------------------- estado del evento

    /** Lo que se lee de la base para proponer: cada división con su avance y sus filas de combate. */
    private record Estado(Map<Long, TorneoService.Division> divisiones, TreeMap<ClaveDivision, Avance<Long>> avances,
            Map<ClaveDivision, Long> divisionDe, Map<Ref, CombateRow> filas, Map<Long, Ref> refs,
            Map<Ref, CombateService.Vista> vistas) {

        /** {@code true} si el combate tiene pelea o resultado: ya no se mueve y su número no cambia. */
        boolean peleado(Ref ref) {
            var v = vistas.get(ref);
            return v != null && (v.peleaId() != null || v.combate().resultado() != null);
        }
    }

    private Estado leer(String evento) {
        var divisiones = new HashMap<Long, TorneoService.Division>();
        var avances = new TreeMap<ClaveDivision, Avance<Long>>();
        var divisionDe = new HashMap<ClaveDivision, Long>();
        var porRef = new HashMap<Ref, CombateRow>();
        var refs = new HashMap<Long, Ref>();
        var vistas = new HashMap<Ref, CombateService.Vista>();
        for (var d : torneo.divisiones(evento)) {
            divisiones.put(d.id(), d);
            var llave = combates.llave(evento, d.id());
            var e = torneo.llave(evento, d.id()).orElse(null);
            if (e == null || e.semilla() == null || e.lugares().isEmpty()) {
                continue;
            }
            var clave = new ClaveDivision(d.rama(), d.categoria(), d.peso());
            if (avances.containsKey(clave)) {
                throw new IllegalStateException("dos divisiones del evento son " + clave);
            }
            // El mismo avance que la llave: el acomodo guardado y los resultados vigentes (los calcula core).
            var inscritos = e.lugares().stream().sorted(Comparator.comparingInt(TorneoService.Lugar::lugar))
                    .map(TorneoService.Lugar::inscritoId).toList();
            var acomodo = new Acomodo<Long>(e.semilla(), inscritos);
            // Solo los resultados guardados (papel o pelea cerrada), como CombateService.llave: un combate DECIDIDO
            // es el que tiene resultado guardado; el WO del avance (estado WO) lo calcula core, no se vuelve a leer.
            var resultados = new HashMap<IdCombate, ResultadoCombate>();
            for (var v : llave.combates()) {
                if (v.combate().estado() == Avance.Estado.DECIDIDO) {
                    resultados.put(v.combate().id(), v.combate().resultado());
                }
            }
            avances.put(clave, Avance.calcular(e.forma(), acomodo, resultados));
            divisionDe.put(clave, d.id());
            var filasDivision = new HashMap<IdCombate, CombateRow>();
            for (var f : filas.byDivision(d.id())) {
                filasDivision.put(new IdCombate(f.ronda(), f.posicion()), f);
            }
            for (var v : llave.combates()) {
                var ref = new Ref(clave, v.combate().id());
                var fila = filasDivision.get(v.combate().id());
                if (fila != null) {
                    porRef.put(ref, fila);
                    refs.put(fila.id(), ref);
                }
                vistas.put(ref, v);
            }
        }
        return new Estado(divisiones, avances, divisionDe, porRef, refs, vistas);
    }

    /** Los cambios a mano y los combates ya peleados, como {@link Fijado} de {@code core}. */
    private static Map<Ref, Fijado> fijados(Estado e, boolean conOrden) {
        var out = new HashMap<Ref, Fijado>();
        e.filas().forEach((ref, f) -> {
            if (f.sesion() == null || !(f.fijadoAMano() || e.peleado(ref))) {
                return;
            }
            out.put(ref, new Fijado(f.sesion(), conOrden ? f.orden() : null));
        });
        return out;
    }

    /**
     * La propuesta de {@code core} con los fijados. Si un orden fijado ya no cabe (una sesión se achicó al anular un
     * resultado), se respeta solo la sesión de cada fijado.
     */
    private static List<List<Sesiones.Pelea<Long>>> proponer(Estado e) {
        try {
            return Sesiones.proponer(e.avances(), fijados(e, true));
        } catch (IllegalArgumentException ex) {
            return Sesiones.proponer(e.avances(), fijados(e, false));
        }
    }

    /**
     * El número de cada pelea en el evento, sin repetir. Una ya peleada conserva el suyo; las demás llevan el de su
     * lugar y, si ese ya es de una peleada (se quitó a alguien antes que ella), el menor que quede libre.
     */
    private static Map<Ref, Integer> numeros(Estado e, List<List<Sesiones.Pelea<Long>>> propuesta) {
        var out = new HashMap<Ref, Integer>();
        var usados = new HashSet<Integer>();
        var todas = propuesta.stream().flatMap(List::stream).toList();
        for (var p : todas) {
            var f = e.filas().get(p.ref());
            if (f != null && f.numero() != null && e.peleado(p.ref())) {
                out.put(p.ref(), f.numero());
                usados.add(f.numero());
            }
        }
        var sinLugar = new ArrayList<Ref>();
        for (var p : todas) {
            if (!out.containsKey(p.ref())) {
                if (usados.add(p.numero())) {
                    out.put(p.ref(), p.numero());
                } else {
                    sinLugar.add(p.ref());
                }
            }
        }
        int libre = 1;
        for (var ref : sinLugar) {
            while (!usados.add(libre)) {
                libre++;
            }
            out.put(ref, libre);
        }
        return out;
    }

    /** Guarda sesión, orden y número de cada pelea; los peleados guardan su número; los que salieron, sin sesión. */
    private void guardar(Estado e, List<List<Sesiones.Pelea<Long>>> propuesta) {
        var numeros = numeros(e, propuesta);
        db.inTransaction(c -> {
            Set<Ref> vistas = new HashSet<>();
            for (var sesion : propuesta) {
                for (var p : sesion) {
                    vistas.add(p.ref());
                    var f = e.filas().get(p.ref());
                    if (f == null) {
                        continue;
                    }
                    Integer numero = numeros.get(p.ref());
                    if (!Integer.valueOf(p.sesion()).equals(f.sesion()) || !Integer.valueOf(p.orden()).equals(f.orden())
                            || !numero.equals(f.numero())) {
                        filas.programar(f.id(), p.sesion(), p.orden(), numero, f.fijadoAMano());
                    }
                }
            }
            e.filas().forEach((ref, f) -> {
                if (!vistas.contains(ref) && f.sesion() != null && !f.fijadoAMano() && !e.peleado(ref)) {
                    filas.programar(f.id(), null, null, null, false);
                }
            });
            return null;
        });
    }

    /**
     * Deja {@code orden} como el orden de la sesión: el combate {@code movido} y los que ya estaban fijados (o
     * peleados) quedan fijados en su nuevo lugar; los demás siguen libres y llenan los huecos en el orden propuesto,
     * que es el mismo en que van en {@code orden}.
     */
    private void fijar(Estado e, List<Sesiones.Pelea<Long>> orden, int sesion, long movido) {
        for (int i = 0; i < orden.size(); i++) {
            var p = orden.get(i);
            var f = e.filas().get(p.ref());
            boolean ancla = f.id() == movido || f.fijadoAMano() || e.peleado(p.ref());
            if (ancla) {
                filas.programar(f.id(), sesion, i + 1, f.numero(), f.id() == movido || f.fijadoAMano());
            }
        }
    }

    private static Sesiones.Pelea<Long> pelea(List<List<Sesiones.Pelea<Long>>> propuesta, long combateId,
            Estado e) {
        var ref = e.refs().get(combateId);
        if (ref == null) {
            throw new IllegalArgumentException("el combate " + combateId + " no es del evento");
        }
        return propuesta.stream().flatMap(List::stream).filter(p -> p.ref().equals(ref)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("el combate " + combateId + " no está en una sesión"));
    }

    private void movible(Estado e, Sesiones.Pelea<Long> p) {
        var v = e.vistas().get(p.ref());
        if (v.peleaId() != null && peleaAbierta(v.peleaId())) {
            throw new IllegalStateException(EN_VIVO);
        }
        if (v.peleaId() != null || v.combate().resultado() != null) {
            throw new IllegalStateException(CON_RESULTADO);
        }
    }

    private boolean peleaAbierta(String peleaId) {
        return peleas.find(peleaId).map(p -> p.estado() != EstadoPelea.CERRADA).orElse(true);
    }

    // ---------------------------------------------------------------- vistas

    private List<Sesion> vistas(String evento, Estado e, List<List<Sesiones.Pelea<Long>>> propuesta) {
        var nombres = new HashMap<Long, Esquina>();
        for (var i : peleadores.byFuncion(evento)) {
            nombres.put(i.id(), new Esquina(i.id(), i.nombre(), i.club()));
        }
        // Combates de cada ronda que esperan a sus dos esquinas.
        var esperan = new HashMap<Integer, Integer>();
        for (var avance : e.avances().values()) {
            for (var c : avance.combates()) {
                if (c.estado() == Avance.Estado.PENDIENTE) {
                    esperan.merge(c.id().ronda(), 1, Integer::sum);
                }
            }
        }
        int ultima = Math.max(propuesta.size(), esperan.keySet().stream().mapToInt(x -> x).max().orElse(0));
        var out = new ArrayList<Sesion>();
        for (int k = 1; k <= ultima; k++) {
            var lista = new ArrayList<PeleaSesion>();
            if (k <= propuesta.size()) {
                for (var p : propuesta.get(k - 1)) {
                    var f = e.filas().get(p.ref());
                    var v = e.vistas().get(p.ref());
                    var d = e.divisiones().get(e.divisionDe().get(p.ref().division()));
                    int numero = f != null && f.numero() != null ? f.numero() : p.numero();
                    boolean enVivo = v.peleaId() != null && peleaAbierta(v.peleaId());
                    // Principio 3: mientras la pelea está en vivo, ningún resultado.
                    var resultado = enVivo ? null : p.combate().resultado();
                    lista.add(new PeleaSesion(f == null ? 0 : f.id(), p.sesion(), p.orden(), numero, d,
                            p.ref().combate().ronda(), nombres.get(p.combate().roja()),
                            nombres.get(p.combate().azul()), p.combate().estado(), resultado, v.peleaId(), enVivo,
                            f != null && f.fijadoAMano()));
                }
            }
            out.add(new Sesion(k, lista, esperan.getOrDefault(k, 0)));
        }
        return List.copyOf(out);
    }

    /** La sesión {@code numero} del evento, si existe. */
    public Optional<Sesion> sesion(String evento, int numero) {
        return sesiones(evento).stream().filter(s -> s.numero() == numero).findFirst();
    }
}
