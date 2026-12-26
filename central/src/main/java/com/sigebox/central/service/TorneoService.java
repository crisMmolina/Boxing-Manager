package com.sigebox.central.service;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.ConcentradoRepository;
import com.sigebox.central.db.ConcentradoRepository.FilaRow;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.DivisionRepository;
import com.sigebox.central.db.DivisionRepository.DivisionRow;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LlaveRepository;
import com.sigebox.central.db.LlaveRepository.LugarRow;
import com.sigebox.central.db.PeleadorRepository;
import com.sigebox.central.db.PeleadorRepository.PeleadorRow;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.ResultadoPapelRepository;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.torneo.ClaveDivision;
import com.sigebox.core.torneo.Concentrado;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Llave;
import com.sigebox.core.torneo.Observacion;
import com.sigebox.core.torneo.Sorteo;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

/**
 * Torneos del evento (spec 011 §A): el concentrado de inscritos, su revisión y las divisiones. Orquesta y guarda;
 * normalizar, marcar y agrupar lo decide {@code core} ({@link Concentrado}). Cada cambio queda en la bitácora del
 * evento ({@code funcion_log}); los detalles llevan números de fila, de inscrito y de división, nunca nombres.
 *
 * <p>Un evento tiene un solo concentrado. Volver a subirlo (y volver a confirmarlo) reemplaza el anterior solo
 * mientras ninguna división esté bloqueada; después, los cambios son a mano.
 */
public final class TorneoService {

    /**
     * Estado de una fila del concentrado. {@code OK}: entra en su división al confirmar (aunque esté repetida o no
     * reconocida). {@code APARTADA}: incompleta, visible pero fuera de las divisiones. {@code DESCARTADA}: la mesa la
     * quitó a mano.
     */
    public enum EstadoFila { OK, APARTADA, DESCARTADA }

    /** Una fila del concentrado ya revisada, con su estado y sus observaciones de {@code core}. */
    public record Fila(int fila, String nombre, String club, String rama, String categoria, String peso,
            EstadoFila estado, Set<Observacion> observaciones) {

        public Fila {
            observaciones = observaciones.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(observaciones));
        }
    }

    /** Una división del evento; {@code inscritos} cuenta solo a los que no están dados de baja. */
    public record Division(long id, String rama, String categoria, String peso, String nombre, int orden,
            int inscritos, boolean bloqueada) {}

    /** Un inscrito; {@code divisionId} es 0 si su rama + categoría + peso ya no tiene división. */
    public record Inscrito(long id, long divisionId, String nombre, String club, boolean baja) {}

    private final Database db;
    private final ConcentradoRepository concentrado;
    private final PeleadorRepository peleadores;
    private final DivisionRepository divisiones;
    private final LlaveRepository llaves;
    private final FuncionRepository funciones;
    private final CombateRepository combates;
    private final ResultadoPapelRepository resultados;
    private final PeleaRepository peleas;
    private final LongSupplier semillas;

    public TorneoService(Database db) {
        this(db, new SecureRandom()::nextLong);
    }

    /** {@code semillas}: la fuente de semillas del sorteo (en las pruebas, una fija). */
    public TorneoService(Database db, LongSupplier semillas) {
        this.db = db;
        this.semillas = semillas;
        this.combates = new CombateRepository(db);
        this.resultados = new ResultadoPapelRepository(db);
        this.peleas = new PeleaRepository(db);
        this.concentrado = new ConcentradoRepository(db);
        this.peleadores = new PeleadorRepository(db);
        this.divisiones = new DivisionRepository(db);
        this.llaves = new LlaveRepository(db);
        this.funciones = new FuncionRepository(db);
    }

    // ---------------------------------------------------------------- concentrado

    /**
     * Lee el {@code .xlsx} con {@link ConcentradoImport} y lo revisa. Si el archivo se rechaza no cambia nada.
     *
     * @throws ConcentradoImport.Rechazo si el archivo no sirve
     * @throws IllegalStateException si alguna división del evento ya está bloqueada
     */
    public synchronized List<Fila> subir(String evento, Path archivo) {
        evento(evento);
        sinBloqueadas(evento);
        return revisar(evento, ConcentradoImport.leer(archivo));
    }

    /**
     * Revisa las filas con {@code core} y las guarda con sus observaciones, en lugar del concentrado anterior. No
     * crea divisiones: eso lo hace {@link #confirmar}.
     *
     * @throws IllegalStateException si alguna división del evento ya está bloqueada
     */
    public synchronized List<Fila> revisar(String evento, List<FilaConcentrado> filas) {
        evento(evento);
        var revisadas = revisadas(filas, Set.of());
        db.inTransaction(c -> {
            sinBloqueadas(evento);
            concentrado.reemplazar(evento, revisadas.stream().map(f -> row(evento, f)).toList());
            funciones.log(evento, "CONCENTRADO_REVISADO", resumen(revisadas));
            return null;
        });
        return filas(evento);
    }

    /** Las filas del concentrado en el orden del archivo, apartadas y descartadas incluidas. */
    public synchronized List<Fila> filas(String evento) {
        return concentrado.filas(evento).stream().map(TorneoService::fila).toList();
    }

    /**
     * Corrige a mano una fila (la que tiene el mismo número) y vuelve a revisar todo el concentrado, porque las
     * repeticiones dependen de las demás filas. Una fila descartada se queda descartada.
     */
    public synchronized Fila corregir(String evento, FilaConcentrado corregida) {
        var actuales = filas(evento);
        existe(actuales, corregida.fila());
        var crudas = crudas(actuales).stream().map(f -> f.fila() == corregida.fila() ? corregida : f).toList();
        var descartadas = descartadas(actuales);
        var revisadas = revisadas(crudas, descartadas);
        db.inTransaction(c -> {
            concentrado.reemplazar(evento, revisadas.stream().map(f -> row(evento, f)).toList());
            funciones.log(evento, "CONCENTRADO_FILA_CORREGIDA", "fila " + corregida.fila());
            return null;
        });
        return revisadas.stream().filter(f -> f.fila() == corregida.fila()).findFirst().orElseThrow();
    }

    /** Descarta a mano una fila: sigue visible, pero no entra en ninguna división. */
    public synchronized void descartar(String evento, int fila) {
        var f = filas(evento).stream().filter(x -> x.fila() == fila).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("el concentrado no tiene la fila " + fila));
        db.inTransaction(c -> {
            concentrado.cambiarEstado(evento, fila, EstadoFila.DESCARTADA.name(), observaciones(f.observaciones()));
            funciones.log(evento, "CONCENTRADO_FILA_DESCARTADA", "fila " + fila);
            return null;
        });
    }

    /**
     * Agrega a mano una fila al final del concentrado, con el número que sigue, y vuelve a revisar todo (puede
     * repetirse con otra). Devuelve la fila ya revisada.
     *
     * @throws IllegalArgumentException si falta el nombre
     * @throws IllegalStateException si alguna división del evento ya está bloqueada
     */
    public synchronized Fila agregarFila(String evento, String nombre, String club, String rama, String categoria,
            String peso) {
        evento(evento);
        obligatorio(nombre, "el nombre");
        var actuales = filas(evento);
        int numero = actuales.stream().mapToInt(Fila::fila).max().orElse(0) + 1;
        var crudas = new ArrayList<>(crudas(actuales));
        crudas.add(FilaConcentrado.cruda(numero, nombre, club, rama, categoria, peso));
        return guardarRevisadas(evento, crudas, descartadas(actuales), "CONCENTRADO_FILA_CORREGIDA",
                "fila " + numero + " agregada").stream().filter(f -> f.fila() == numero).findFirst().orElseThrow();
    }

    /**
     * Quita a mano una fila del concentrado (a diferencia de {@link #descartar}, deja de verse) y vuelve a revisar las
     * demás, que conservan su número.
     *
     * @throws IllegalArgumentException si el concentrado no tiene esa fila
     * @throws IllegalStateException si alguna división del evento ya está bloqueada
     */
    public synchronized void quitarFila(String evento, int fila) {
        var actuales = filas(evento);
        existe(actuales, fila);
        var quedan = actuales.stream().filter(f -> f.fila() != fila).toList();
        guardarRevisadas(evento, crudas(quedan), descartadas(quedan), "CONCENTRADO_FILA_DESCARTADA",
                "fila " + fila + " quitada");
    }

    /** Revisa {@code crudas}, las guarda en lugar del concentrado y lo anota; las llaves bloqueadas lo impiden. */
    private List<Fila> guardarRevisadas(String evento, List<FilaConcentrado> crudas, Set<Integer> descartadas,
            String tipo, String detalle) {
        var revisadas = revisadas(crudas, descartadas);
        db.inTransaction(c -> {
            sinBloqueadas(evento);
            concentrado.reemplazar(evento, revisadas.stream().map(f -> row(evento, f)).toList());
            funciones.log(evento, tipo, detalle);
            return null;
        });
        return revisadas;
    }

    private static List<FilaConcentrado> crudas(List<Fila> filas) {
        return filas.stream().map(f -> FilaConcentrado.cruda(f.fila(), f.nombre(), f.club(), f.rama(), f.categoria(),
                f.peso())).toList();
    }

    private static Set<Integer> descartadas(List<Fila> filas) {
        return filas.stream().filter(f -> f.estado() == EstadoFila.DESCARTADA).map(Fila::fila)
                .collect(Collectors.toSet());
    }

    private static void existe(List<Fila> filas, int fila) {
        if (filas.stream().noneMatch(f -> f.fila() == fila)) {
            throw new IllegalArgumentException("el concentrado no tiene la fila " + fila);
        }
    }

    /**
     * Crea una división por cada rama + categoría + peso con las filas {@code OK} (agrupadas por {@code core}), y sus
     * inscritos en el orden del archivo. Reemplaza las divisiones e inscritos que hubiera.
     *
     * @throws IllegalStateException si alguna división del evento ya está bloqueada
     */
    public synchronized List<Division> confirmar(String evento) {
        evento(evento);
        var ok = filas(evento).stream().filter(f -> f.estado() == EstadoFila.OK)
                .map(f -> FilaConcentrado.cruda(f.fila(), f.nombre(), f.club(), f.rama(), f.categoria(), f.peso()))
                .toList();
        var grupos = Concentrado.agrupar(ok);
        db.inTransaction(c -> {
            sinBloqueadas(evento);
            borrarDivisiones(c, evento);
            int orden = 0;
            int inscritos = 0;
            for (var e : grupos.entrySet()) {
                var k = e.getKey();
                divisiones.save(new DivisionRow(0, evento, k.rama(), k.categoria(), k.peso(), nombreDe(k), ++orden));
                for (var f : e.getValue()) {
                    peleadores.save(new PeleadorRow(0, evento, f.nombre(), vacioANulo(f.club()), k.rama(),
                            k.categoria(), k.peso(), false));
                    inscritos++;
                }
            }
            funciones.log(evento, "CONCENTRADO_CONFIRMADO", orden + " divisiones, " + inscritos + " inscritos");
            return null;
        });
        return divisiones(evento);
    }

    // ---------------------------------------------------------------- divisiones e inscritos

    /** Las divisiones del evento por orden, con cuántos inscritos activos tienen y si su llave está bloqueada. */
    public synchronized List<Division> divisiones(String evento) {
        var activos = new HashMap<ClaveDivision, Integer>();
        for (var p : peleadores.byFuncion(evento)) {
            if (!p.baja()) {
                activos.merge(clave(p), 1, Integer::sum);
            }
        }
        return divisiones.byFuncion(evento).stream()
                .map(d -> new Division(d.id(), d.rama(), d.categoria(), d.peso(), d.nombre(), d.orden(),
                        activos.getOrDefault(clave(d), 0), bloqueada(d.id())))
                .toList();
    }

    /** Los inscritos del evento en el orden en que se guardaron, bajas incluidas. */
    public synchronized List<Inscrito> inscritos(String evento) {
        Map<ClaveDivision, Long> ids = divisiones.byFuncion(evento).stream()
                .collect(Collectors.toMap(TorneoService::clave, DivisionRow::id, (a, b) -> a));
        return peleadores.byFuncion(evento).stream()
                .map(p -> new Inscrito(p.id(), ids.getOrDefault(clave(p), 0L), p.nombre(), p.club(), p.baja()))
                .toList();
    }

    /** Agrega a mano un inscrito a una división no bloqueada; devuelve su id. */
    public synchronized long agregarInscrito(String evento, long divisionId, String nombre, String club) {
        var d = division(evento, divisionId);
        noBloqueada(d);
        var n = obligatorio(nombre, "el nombre");
        return db.inTransaction(c -> {
            long id = peleadores.save(new PeleadorRow(0, evento, n, vacioANulo(Concentrado.normalizar(club)),
                    d.rama(), d.categoria(), d.peso(), false));
            funciones.log(evento, "INSCRITO_AGREGADO", "inscrito " + id + " · división " + d.id());
            return id;
        });
    }

    /**
     * Corrige a mano el nombre y el club de un inscrito (su división no cambia), también con la llave bloqueada. Si ya
     * tiene una pelea creada sin rounds abiertos, su esquina toma el nombre nuevo; una pelea empezada o cerrada
     * conserva el que tenía (spec 014 §B).
     *
     * @throws IllegalArgumentException si falta el nombre o no cabe en una pelea
     */
    public synchronized void editarInscrito(String evento, long id, String nombre, String club) {
        var p = peleador(evento, id);
        var n = obligatorio(nombre, "el nombre");
        if (n.length() > FightService.MAX_NAME) {
            throw new IllegalArgumentException("el nombre admite hasta " + FightService.MAX_NAME + " caracteres");
        }
        db.inTransaction(c -> {
            peleadores.update(new PeleadorRow(p.id(), evento, n, vacioANulo(Concentrado.normalizar(club)), p.rama(),
                    p.categoria(), p.peso(), p.baja()));
            var corregida = corregirPeleaSinEmpezar(evento, p, n);
            funciones.log(evento, "INSCRITO_EDITADO", "inscrito " + id
                    + (corregida == null ? "" : " · pelea " + corregida));
            return null;
        });
    }

    /**
     * Como {@link #editarInscrito(String, long, String, String)} y además lo pasa a {@code divisionId} si no es la
     * suya, con las reglas de {@link #moverInscrito}. Todo o nada.
     */
    public synchronized void editarInscrito(String evento, long id, String nombre, String club, long divisionId) {
        var origen = divisionDe(evento, clave(peleador(evento, id)));
        db.inTransaction(c -> {
            editarInscrito(evento, id, nombre, club);
            if (origen == null || origen.id() != divisionId) {
                moverInscrito(evento, id, divisionId);
            }
            return null;
        });
    }

    /**
     * Pasa el nombre corregido de {@code p} a su pelea sin empezar, si tiene. La esquina sale de su lugar en la llave
     * (no solo del nombre: puede haber dos inscritos que se llamen igual) y tiene que llevar todavía su nombre anterior.
     * Devuelve el id de la pelea que cambió, o {@code null}.
     */
    private String corregirPeleaSinEmpezar(String evento, PeleadorRow p, String nombre) {
        var d = divisionDe(evento, clave(p));
        if (d == null) {
            return null;
        }
        var lugares = llaves.lugares(d.id());
        var suyo = lugares.stream().filter(l -> l.peleadorId() == p.id()).findFirst().orElse(null);
        if (suyo == null) {
            return null;
        }
        var llave = Llave.para(lugares.stream().mapToInt(LugarRow::lugar).max().orElse(1));
        int inicial = posicionInicial(llave, suyo.lugar());
        for (var c : combates.byDivision(d.id())) {
            int ronda = c.ronda();
            if (c.peleaId() == null || c.posicion() != (inicial - 1) / (1 << (ronda - 1)) + 1) {
                continue;
            }
            boolean roja = ronda == 1 ? llave.primeraRonda().get(inicial - 1).primero() == suyo.lugar()
                    : (inicial - 1) / (1 << (ronda - 2)) % 2 == 0;
            var pelea = peleas.find(c.peleaId()).orElse(null);
            if (pelea != null && p.nombre().equals(roja ? pelea.esquinaRoja() : pelea.esquinaAzul())
                    && peleas.corregirEsquina(pelea.id(), roja, nombre)) {
                return pelea.id();
            }
        }
        return null;
    }

    /** Mueve a mano un inscrito a otra división; ni la de origen ni la de destino pueden estar bloqueadas. */
    public synchronized void moverInscrito(String evento, long id, long divisionId) {
        var p = peleador(evento, id);
        var destino = division(evento, divisionId);
        noBloqueada(destino);
        var origen = divisionDe(evento, clave(p));
        if (origen != null) {
            noBloqueada(origen);
        }
        db.inTransaction(c -> {
            peleadores.update(new PeleadorRow(p.id(), evento, p.nombre(), p.club(), destino.rama(),
                    destino.categoria(), destino.peso(), p.baja()));
            funciones.log(evento, "INSCRITO_MOVIDO", "inscrito " + id + " · división "
                    + (origen == null ? "ninguna" : origen.id()) + " → división " + destino.id());
            return null;
        });
    }

    /** Da de baja a mano a un inscrito: se marca, nunca se borra. */
    public synchronized void darDeBaja(String evento, long id) {
        peleador(evento, id);
        db.inTransaction(c -> {
            peleadores.darDeBaja(id);
            funciones.log(evento, "INSCRITO_BAJA", "inscrito " + id);
            return null;
        });
    }

    /** Crea a mano una división vacía (normalizada como el concentrado), al final del orden; devuelve su id. */
    public synchronized long crearDivision(String evento, String rama, String categoria, String peso) {
        evento(evento);
        var k = new ClaveDivision(obligatorio(rama, "la rama"),
                obligatorio(Concentrado.normalizarCategoria(categoria), "la categoría"),
                obligatorio(Concentrado.normalizarPeso(peso), "el peso"));
        if (divisionDe(evento, k) != null) {
            throw new IllegalArgumentException("esa división ya existe en el evento");
        }
        int orden = divisiones.byFuncion(evento).stream().mapToInt(DivisionRow::orden).max().orElse(0) + 1;
        return db.inTransaction(c -> {
            long id = divisiones.save(new DivisionRow(0, evento, k.rama(), k.categoria(), k.peso(), nombreDe(k),
                    orden));
            funciones.log(evento, "DIVISION_CREADA", "división " + id);
            return id;
        });
    }

    /** Cambia a mano el nombre que se muestra de una división (su rama, categoría y peso no cambian). */
    public synchronized void renombrarDivision(String evento, long id, String nombre) {
        var d = division(evento, id);
        var n = nombre == null ? "" : nombre.strip();
        if (n.isEmpty()) {
            throw new IllegalArgumentException("falta el nombre de la división");
        }
        db.inTransaction(c -> {
            divisiones.update(new DivisionRow(d.id(), evento, d.rama(), d.categoria(), d.peso(), n, d.orden()));
            funciones.log(evento, "DIVISION_RENOMBRADA", "división " + id + " · " + n);
            return null;
        });
    }

    /**
     * Une a mano la división {@code origenId} con {@code destinoId}: sus inscritos (bajas incluidas) pasan al destino y
     * la división de origen desaparece. Ninguna de las dos puede estar bloqueada.
     */
    public synchronized void unirDivisiones(String evento, long destinoId, long origenId) {
        if (destinoId == origenId) {
            throw new IllegalArgumentException("una división no se une consigo misma");
        }
        var destino = division(evento, destinoId);
        var origen = division(evento, origenId);
        noBloqueada(destino);
        noBloqueada(origen);
        var claveOrigen = clave(origen);
        db.inTransaction(c -> {
            for (var p : peleadores.byFuncion(evento)) {
                if (clave(p).equals(claveOrigen)) {
                    peleadores.update(new PeleadorRow(p.id(), evento, p.nombre(), p.club(), destino.rama(),
                            destino.categoria(), destino.peso(), p.baja()));
                }
            }
            borrarDivision(c, origen.id());
            funciones.log(evento, "DIVISIONES_UNIDAS", "división " + origen.id() + " → división " + destino.id());
            return null;
        });
    }

    // ---------------------------------------------------------------- sorteo, bloqueo y movimientos (§C)

    /** Motivo de bloqueo cuando la mesa pulsa «Bloquear sorteo». */
    public static final String MOTIVO_BOTON = "Bloquear sorteo";

    /** Motivo de bloqueo cuando se crea la pelea del primer combate de la división. */
    public static final String MOTIVO_PRIMER_COMBATE = "primer combate";

    /** Qué inscrito ocupa un lugar de la llave (lugar 1 = el primero de la llave de {@code core}). */
    public record Lugar(int lugar, long inscritoId) {}

    /** Un sorteo hecho: su número (1, 2, ...), su semilla y cuándo. */
    public record SorteoHecho(int numero, long semilla, long timeMs) {}

    /**
     * La llave de una división: {@code tamano} es la potencia de 2 de {@code core} ({@link Llave#tamano()}),
     * {@code semilla} la del último sorteo (nula sin sorteo) y {@code lugares} el acomodo vigente, por lugar.
     */
    public record EstadoLlave(long divisionId, int tamano, Long semilla, int numeroSorteo, boolean bloqueada,
            String motivoBloqueo, List<Lugar> lugares) {

        public EstadoLlave {
            lugares = List.copyOf(lugares);
        }
    }

    /**
     * Sortea la división con {@code core} ({@link Sorteo#sortear(java.util.List, java.util.function.Function, long)})
     * y una semilla nueva, separando a los de la misma alcaldía o club (ADR 0010): los inscritos activos van en su
     * orden guardado (por id), así que la semilla guardada, con los mismos clubes, reproduce el acomodo. Guarda el acomodo, la semilla y
     * el número de sorteo en {@code sorteo_log} y deja {@code SORTEO} en la bitácora. Se repite mientras no esté
     * bloqueada.
     *
     * @throws IllegalStateException si la llave está bloqueada o la división no tiene inscritos
     */
    public synchronized EstadoLlave sortear(String evento, long divisionId) {
        var d = division(evento, divisionId);
        noBloqueada(d);
        var ids = idsActivos(evento, d);
        if (ids.isEmpty()) {
            throw new IllegalStateException("la división " + d.id() + " no tiene inscritos que sortear");
        }
        var usadas = llaves.sorteos(d.id()).stream().map(LlaveRepository.SorteoRow::semilla)
                .collect(Collectors.toSet());
        long semilla = semillas.getAsLong();
        for (int i = 0; usadas.contains(semilla); i++) {
            if (i >= 100) {
                throw new IllegalStateException("la fuente de semillas no da una semilla nueva");
            }
            semilla = semillas.getAsLong();
        }
        var clubes = new java.util.HashMap<Long, String>();
        for (var p : peleadores.byFuncion(evento)) {
            clubes.put(p.id(), p.club());
        }
        var acomodo = Sorteo.sortear(ids, clubes::get, semilla);
        var lugares = new ArrayList<LugarRow>(acomodo.n());
        for (int i = 0; i < acomodo.n(); i++) {
            lugares.add(new LugarRow(i + 1, acomodo.lugares().get(i)));
        }
        long s = semilla;
        db.inTransaction(c -> {
            noBloqueada(d);
            llaves.guardar(d.id(), acomodo.llave().tamano());
            int numero = llaves.registrarSorteo(d.id(), s, lugares, System.currentTimeMillis());
            funciones.log(evento, "SORTEO", "división " + d.id() + " · sorteo " + numero + " · semilla " + s
                    + " · " + ids.size() + " inscritos");
            return null;
        });
        return llave(evento, d.id()).orElseThrow();
    }

    /** La llave de la división, o vacío si todavía no se ha sorteado nunca. */
    public synchronized Optional<EstadoLlave> llave(String evento, long divisionId) {
        var d = division(evento, divisionId);
        return llaves.find(d.id()).map(l -> new EstadoLlave(l.divisionId(), l.tamano(), l.semilla(),
                l.numeroSorteo(), l.bloqueada(), l.motivoBloqueo(),
                llaves.lugares(d.id()).stream().map(x -> new Lugar(x.lugar(), x.peleadorId())).toList()));
    }

    /** Los sorteos de la división en orden, con su semilla. */
    public synchronized List<SorteoHecho> sorteos(String evento, long divisionId) {
        var d = division(evento, divisionId);
        return llaves.sorteos(d.id()).stream().map(x -> new SorteoHecho(x.numero(), x.semilla(), x.timeMs())).toList();
    }

    /**
     * La mesa pulsa «Bloquear sorteo»: la división ya no se sortea de nuevo. Deja {@code SORTEO_BLOQUEADO} en la
     * bitácora.
     *
     * @throws IllegalStateException si no se ha sorteado o ya está bloqueada
     */
    public synchronized void bloquear(String evento, long divisionId) {
        var d = division(evento, divisionId);
        noBloqueada(d);
        bloquearSorteada(evento, d, MOTIVO_BOTON);
    }

    /**
     * Gancho para DSK-080: llamarlo al crear la pelea de un combate de la división. La primera vez bloquea el sorteo
     * con el motivo {@link #MOTIVO_PRIMER_COMBATE} y devuelve {@code true}; si ya estaba bloqueada no hace nada y
     * devuelve {@code false}. Puede llamarse dentro de la transacción de quien crea la pelea.
     *
     * @throws IllegalStateException si la división no se ha sorteado
     */
    public synchronized boolean bloquearPorPrimerCombate(String evento, long divisionId) {
        var d = division(evento, divisionId);
        if (bloqueada(d.id())) {
            return false;
        }
        bloquearSorteada(evento, d, MOTIVO_PRIMER_COMBATE);
        return true;
    }

    /**
     * Intercambia a mano dos lugares de una llave bloqueada (spec 011 §C), con motivo obligatorio, solo si ninguno de
     * los combates por los que pasan los dos lugares tiene un resultado vigente. Deja {@code LUGAR_MOVIDO} en la
     * bitácora con el motivo. El combate {@code posicion} de la ronda 1 es el cruce {@code posicion} de
     * {@link Llave#primeraRonda()}; en la ronda r, el lugar pasa por la posición ⌈p / 2^(r−1)⌉.
     *
     * @throws IllegalArgumentException sin motivo, con lugares iguales o fuera de la llave
     * @throws IllegalStateException si la llave no está bloqueada o un combate afectado tiene resultado
     */
    public synchronized void mover(String evento, long divisionId, int a, int b, String motivo) {
        var d = division(evento, divisionId);
        var m = motivo(motivo);
        if (!bloqueada(d.id())) {
            throw new IllegalStateException("la llave de la división " + d.id() + " no está bloqueada: se vuelve a sortear");
        }
        int n = llaves.lugares(d.id()).stream().mapToInt(LugarRow::lugar).max().orElse(0);
        if (a == b || a < 1 || b < 1 || a > n || b > n) {
            throw new IllegalArgumentException("lugares inválidos: " + a + " y " + b);
        }
        var llave = Llave.para(n);
        var todos = combates.byDivision(d.id());
        for (int lugar : List.of(a, b)) {
            int p = posicionInicial(llave, lugar);
            for (var c : todos) {
                if (c.posicion() != (p - 1) / (1 << (c.ronda() - 1)) + 1) {
                    continue;
                }
                if (conResultado(c)) {
                    throw new IllegalStateException("el lugar " + lugar + " ya peleó un combate con resultado");
                }
                if (c.peleaId() != null) {
                    throw new IllegalStateException("el lugar " + lugar + " está en un combate con su pelea en vivo sin cerrar");
                }
            }
        }
        db.inTransaction(c -> {
            llaves.intercambiar(d.id(), a, b);
            funciones.log(evento, "LUGAR_MOVIDO", "división " + d.id() + " · lugar " + a + " ↔ lugar " + b
                    + " · motivo: " + m);
            return null;
        });
    }

    /**
     * Quita el bloqueo con motivo obligatorio, solo si ningún combate de la división tiene resultado vigente. Deja
     * {@code SORTEO_DESBLOQUEADO} en la bitácora con el motivo.
     *
     * @throws IllegalArgumentException sin motivo
     * @throws IllegalStateException si no está bloqueada o algún combate tiene resultado
     */
    public synchronized void desbloquear(String evento, long divisionId, String motivo) {
        var d = division(evento, divisionId);
        var m = motivo(motivo);
        if (!bloqueada(d.id())) {
            throw new IllegalStateException("la llave de la división " + d.id() + " no está bloqueada");
        }
        var todos = combates.byDivision(d.id());
        if (todos.stream().anyMatch(this::conResultado)) {
            throw new IllegalStateException("la división " + d.id() + " ya tiene combates con resultado");
        }
        if (todos.stream().anyMatch(c -> c.peleaId() != null)) {
            throw new IllegalStateException("la división " + d.id() + " ya tiene peleas en vivo creadas");
        }
        db.inTransaction(c -> {
            llaves.desbloquear(d.id());
            funciones.log(evento, "SORTEO_DESBLOQUEADO", "división " + d.id() + " · motivo: " + m);
            return null;
        });
    }

    private void bloquearSorteada(String evento, DivisionRow d, String motivo) {
        var l = llaves.find(d.id()).filter(x -> x.semilla() != null)
                .orElseThrow(() -> new IllegalStateException("la división " + d.id() + " no se ha sorteado"));
        db.inTransaction(c -> {
            llaves.bloquear(d.id(), System.currentTimeMillis(), motivo);
            funciones.log(evento, "SORTEO_BLOQUEADO", "división " + d.id() + " · sorteo " + l.numeroSorteo()
                    + " · " + motivo);
            return null;
        });
    }

    /** Ids de los inscritos activos de la división, en su orden guardado. */
    private List<Long> idsActivos(String evento, DivisionRow d) {
        var k = clave(d);
        return peleadores.byFuncion(evento).stream().filter(p -> !p.baja() && clave(p).equals(k))
                .map(PeleadorRow::id).sorted().toList();
    }

    /**
     * Un combate tiene resultado si tiene uno de papel vigente o si su pelea en vivo ya cerró (con o sin ganador: el
     * combate ya se peleó). Una pelea en vivo sin cerrar no es resultado.
     */
    private boolean conResultado(CombateRepository.CombateRow c) {
        if (resultados.vigente(c.id()).isPresent()) {
            return true;
        }
        return c.peleaId() != null
                && peleas.find(c.peleaId()).map(p -> p.estado() == EstadoPelea.CERRADA).orElse(false);
    }

    /** Posición (1, 2, ...) del cruce de la primera ronda donde está el lugar. */
    private static int posicionInicial(Llave llave, int lugar) {
        var cruces = llave.primeraRonda();
        for (int i = 0; i < cruces.size(); i++) {
            var x = cruces.get(i);
            if (x.primero() == lugar || (x.segundo() != null && x.segundo() == lugar)) {
                return i + 1;
            }
        }
        return 1;
    }

    private static String motivo(String motivo) {
        var m = motivo == null ? "" : motivo.strip();
        if (m.isEmpty()) {
            throw new IllegalArgumentException("falta el motivo");
        }
        return m;
    }

    // ---------------------------------------------------------------- apoyo

    private static List<Fila> revisadas(List<FilaConcentrado> crudas, Set<Integer> descartadas) {
        var vivas = crudas.stream().filter(f -> !descartadas.contains(f.fila())).toList();
        Map<Integer, FilaConcentrado> porFila = new HashMap<>();
        for (var f : Concentrado.revisar(vivas)) {
            porFila.put(f.fila(), f);
        }
        var out = new ArrayList<Fila>(crudas.size());
        var vistas = new HashSet<Integer>();
        for (var cruda : crudas) {
            if (!vistas.add(cruda.fila())) {
                throw new IllegalArgumentException("la fila " + cruda.fila() + " viene dos veces");
            }
            if (cruda.fila() < 1) {
                throw new IllegalArgumentException("número de fila inválido: " + cruda.fila());
            }
            var r = porFila.get(cruda.fila());
            if (r == null) {
                var n = Concentrado.revisar(List.of(cruda)).get(0);
                out.add(new Fila(n.fila(), n.nombre(), n.club(), n.rama(), n.categoria(), n.peso(),
                        EstadoFila.DESCARTADA, Set.of()));
            } else {
                out.add(new Fila(r.fila(), r.nombre(), r.club(), r.rama(), r.categoria(), r.peso(),
                        r.apartada() ? EstadoFila.APARTADA : EstadoFila.OK, r.observaciones()));
            }
        }
        return out;
    }

    private static String resumen(List<Fila> filas) {
        long ok = filas.stream().filter(f -> f.estado() == EstadoFila.OK).count();
        long apartadas = filas.stream().filter(f -> f.estado() == EstadoFila.APARTADA).count();
        return filas.size() + " filas, " + ok + " bien, " + apartadas + " apartadas";
    }

    private static FilaRow row(String evento, Fila f) {
        return new FilaRow(evento, f.fila(), vacioANulo(f.nombre()), vacioANulo(f.club()), vacioANulo(f.rama()),
                vacioANulo(f.categoria()), vacioANulo(f.peso()), f.estado().name(), observaciones(f.observaciones()));
    }

    private static Fila fila(FilaRow r) {
        var obs = EnumSet.noneOf(Observacion.class);
        if (r.observaciones() != null && !r.observaciones().isBlank()) {
            for (var o : r.observaciones().split(",")) {
                obs.add(Observacion.valueOf(o.strip()));
            }
        }
        return new Fila(r.fila(), nuloAVacio(r.nombre()), nuloAVacio(r.club()), nuloAVacio(r.rama()),
                nuloAVacio(r.categoria()), nuloAVacio(r.peso()), EstadoFila.valueOf(r.estado()), obs);
    }

    private static String observaciones(Set<Observacion> obs) {
        return obs.isEmpty() ? null
                : EnumSet.copyOf(obs).stream().map(Enum::name).collect(Collectors.joining(","));
    }

    private static String nombreDe(ClaveDivision k) {
        return k.rama() + " · " + k.categoria() + " · " + k.peso() + " kg";
    }

    private static ClaveDivision clave(PeleadorRow p) {
        return new ClaveDivision(p.rama(), p.categoria(), p.peso());
    }

    private static ClaveDivision clave(DivisionRow d) {
        return new ClaveDivision(d.rama(), d.categoria(), d.peso());
    }

    private void evento(String evento) {
        if (evento == null || funciones.find(evento).isEmpty()) {
            throw new IllegalArgumentException("evento desconocido");
        }
    }

    private DivisionRow division(String evento, long id) {
        return divisiones.find(id).filter(d -> d.funcionId().equals(evento))
                .orElseThrow(() -> new IllegalArgumentException("división desconocida"));
    }

    private DivisionRow divisionDe(String evento, ClaveDivision k) {
        return divisiones.byFuncion(evento).stream().filter(d -> clave(d).equals(k)).findFirst().orElse(null);
    }

    private PeleadorRow peleador(String evento, long id) {
        return peleadores.find(id).filter(p -> p.funcionId().equals(evento))
                .orElseThrow(() -> new IllegalArgumentException("inscrito desconocido"));
    }

    private boolean bloqueada(long divisionId) {
        return llaves.find(divisionId).map(LlaveRepository.LlaveRow::bloqueada).orElse(false);
    }

    private void noBloqueada(DivisionRow d) {
        if (bloqueada(d.id())) {
            throw new IllegalStateException("la división " + d.id() + " tiene la llave bloqueada");
        }
    }

    private void sinBloqueadas(String evento) {
        for (var d : divisiones.byFuncion(evento)) {
            if (bloqueada(d.id())) {
                throw new IllegalStateException(
                        "hay divisiones con la llave bloqueada: el concentrado ya no se reemplaza, los cambios son a mano");
            }
        }
    }

    /** Borra las divisiones e inscritos del evento (ninguna bloqueada) para volver a crearlos. */
    private void borrarDivisiones(Connection c, String evento) throws SQLException {
        for (var d : divisiones.byFuncion(evento)) {
            borrarDivision(c, d.id());
        }
        try (var ps = c.prepareStatement("DELETE FROM peleador WHERE funcion_id = ?")) {
            ps.setString(1, evento);
            ps.executeUpdate();
        }
    }

    /** Borra una división sin bloquear con su llave sin sortear o sorteada (sin combates con resultado). */
    private static void borrarDivision(Connection c, long divisionId) throws SQLException {
        for (var sql : List.of("DELETE FROM combate WHERE division_id = ?", "DELETE FROM llave_lugar WHERE division_id = ?",
                "DELETE FROM sorteo_log WHERE division_id = ?", "DELETE FROM llave WHERE division_id = ?",
                "DELETE FROM division WHERE id = ?")) {
            try (var ps = c.prepareStatement(sql)) {
                ps.setLong(1, divisionId);
                ps.executeUpdate();
            }
        }
    }

    private static String obligatorio(String texto, String que) {
        var n = Concentrado.normalizar(texto);
        if (n.isEmpty()) {
            throw new IllegalArgumentException("falta " + que);
        }
        return n;
    }

    private static String vacioANulo(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    private static String nuloAVacio(String s) {
        return s == null ? "" : s;
    }
}
