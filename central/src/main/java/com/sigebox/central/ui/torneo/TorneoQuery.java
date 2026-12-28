package com.sigebox.central.ui.torneo;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.service.TorneoService.EstadoFila;
import com.sigebox.central.service.TorneoService.Fila;
import com.sigebox.central.service.TorneoService.Inscrito;
import com.sigebox.central.ui.theme.Modal;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Concentrado;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Llave;
import com.sigebox.core.torneo.Observacion;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/**
 * Lo que leen las pantallas del torneo (spec 011 §A, DESIGN §7.6–§7.8): el evento en curso, su concentrado y sus
 * divisiones con el estado de cada una. Los cambios van por {@link TorneoService}; aquí solo se lee y se arma el texto
 * que se muestra. El estado de una división sale de su llave y de sus combates; nada calcula resultados.
 */
public final class TorneoQuery {

    /** Estado de una división en la lista (DESIGN §7.8). */
    public enum EstadoDivision {
        /** Sin llave o sin sorteo. */
        SIN_SORTEAR,
        /** Con sorteo, todavía sin bloquear. */
        SORTEADA,
        /** Con el sorteo bloqueado y ningún combate empezado. */
        BLOQUEADA,
        /** Algún combate tiene pelea en vivo o resultado. */
        EN_CURSO,
        /** Ya tiene campeón; hoy solo una división de un inscrito (sin combates): el campeón de una final lo dará la llave. */
        CON_CAMPEON
    }

    /** Una división con su estado y sus inscritos activos (sin bajas), en el orden en que se guardaron. */
    public record VistaDivision(Division division, EstadoDivision estado, List<Inscrito> inscritos) {

        public VistaDivision {
            inscritos = List.copyOf(inscritos);
        }

        /** Nombre que se muestra: «Femenil · Sub 15 · 54 kg», o el que le puso la mesa. */
        public String titulo() {
            return TorneoQuery.titulo(division);
        }

        /** Grupo de la lista: rama y categoría («Femenil · Sub 15»). */
        public String grupo() {
            return bonito(division.rama()) + " · " + bonito(division.categoria());
        }

        /** {@code true} si la rama es femenil (el chip dice «Campeona»). */
        public boolean femenil() {
            return "femenil".equalsIgnoreCase(division.rama());
        }
    }

    /** En qué va una división en la lista v7 (DSK-107): la etapa que se rotula y se pinta con su punto. */
    public enum Etapa {
        SIN_SORTEAR, SORTEADA, BLOQUEADA, EN_CURSO,
        /** Ya tiene campeón: la llave terminó, o es una división de un solo inscrito. */
        TERMINADA
    }

    /**
     * El avance de una división para su fila (DSK-107). {@code tamano} es el de su llave (2, 4, 8…; 0 con menos de dos
     * inscritos); {@code decididos} de {@code total} son sus combates con resultado (0 y 0 si no se pudo leer la llave);
     * {@code ronda} es la ronda en la que va; {@code campeon}, el nombre del campeón o {@code null}.
     */
    public record AvanceDivision(Etapa etapa, int tamano, int decididos, int total, String ronda, String campeon,
            boolean conResultado, boolean enVivo) {}

    /** Las cuatro cifras del torneo (DSK-107): divisiones, inscritos, llaves bloqueadas y campeones. */
    public record Cifras(int divisiones, int inscritos, int bloqueadas, int campeones) {}

    /** El avance de {@code v}: sale de su llave y de sus combates ({@link CombateService}), si hay servicio. */
    public AvanceDivision avance(String id, VistaDivision v) {
        int n = v.inscritos().size();
        // Sorteada, el tamaño es el de su llave: quitar a alguien no la encoge.
        int tamano = n < 2 ? 0 : torneo.llave(id, v.division().id()).filter(l -> l.semilla() != null)
                .map(TorneoService.EstadoLlave::tamano).orElseGet(() -> Llave.para(n).tamano());
        if (v.estado() == EstadoDivision.CON_CAMPEON) {
            return new AvanceDivision(Etapa.TERMINADA, tamano, 0, 0, null, nombreDe(v, v.inscritos().get(0).id()), false,
                    false);
        }
        var etapa = switch (v.estado()) {
            case SIN_SORTEAR -> Etapa.SIN_SORTEAR;
            case SORTEADA -> Etapa.SORTEADA;
            case BLOQUEADA -> Etapa.BLOQUEADA;
            default -> Etapa.EN_CURSO;
        };
        if (combates == null || etapa == Etapa.SIN_SORTEAR || etapa == Etapa.SORTEADA) {
            return new AvanceDivision(etapa, tamano, 0, 0, null, null, false, false);
        }
        try {
            var lv = combates.llave(id, v.division().id());
            int decididos = (int) lv.combates().stream()
                    .filter(c -> c.combate().estado() == Avance.Estado.DECIDIDO).count();
            boolean conResultado = lv.combates().stream()
                    .anyMatch(c -> c.papel() || c.combate().estado() == Avance.Estado.DECIDIDO);
            boolean enVivo = lv.combates().stream().anyMatch(c -> c.peleaId() != null);
            var campeon = lv.campeon().map(ganador -> nombreDe(v, ganador)).orElse(null);
            var ronda = campeon == null && !lv.combates().isEmpty() ? DivisionesScreen.rondaDe(lv) : null;
            return new AvanceDivision(campeon == null ? etapa : Etapa.TERMINADA, tamano, decididos,
                    lv.combates().size(), ronda, campeon, conResultado, enVivo);
        } catch (RuntimeException ex) {
            return new AvanceDivision(etapa, tamano, 0, 0, null, null, false, false);
        }
    }

    private static String nombreDe(VistaDivision v, long inscritoId) {
        return v.inscritos().stream().filter(i -> i.id() == inscritoId).map(i -> bonito(i.nombre())).findFirst()
                .orElse("—");
    }

    /** Las cifras de la lista: lo bloqueado cuenta la llave, y un campeón es una división {@link Etapa#TERMINADA}. */
    public static Cifras cifras(List<VistaDivision> vistas, java.util.Map<Long, AvanceDivision> avances) {
        int inscritos = vistas.stream().mapToInt(v -> v.inscritos().size()).sum();
        int bloqueadas = (int) vistas.stream().filter(v -> v.division().bloqueada()).count();
        int campeones = (int) vistas.stream().filter(v -> {
            var a = avances.get(v.division().id());
            return a != null && a.etapa() == Etapa.TERMINADA;
        }).count();
        return new Cifras(vistas.size(), inscritos, bloqueadas, campeones);
    }

    /**
     * Por qué no se puede desbloquear la llave de {@code v}; vacío si sí se puede. Los motivos de un combate con
     * resultado o con pelea en vivo dicen lo mismo que la Llave (DSK-097).
     */
    public static Optional<String> motivoSinDesbloqueo(VistaDivision v, AvanceDivision a) {
        if (!v.division().bloqueada()) {
            return Optional.of("La llave no está bloqueada.");
        }
        if (a != null && a.conResultado()) {
            return Optional.of("No se puede desbloquear la llave: ya hay un combate con resultado.");
        }
        if (a != null && a.enVivo()) {
            return Optional.of("No se puede desbloquear la llave: hay una pelea en vivo de esta división.");
        }
        if (v.estado() == EstadoDivision.EN_CURSO) {
            return Optional.of("No se puede desbloquear la llave: ya hay un combate con resultado o una pelea en vivo.");
        }
        return Optional.empty();
    }

    /** Diálogos del torneo; las pruebas pasan respuestas fijas. */
    public interface Dialogos {

        /** El {@code .xlsx} del concentrado; vacío si se cancela. */
        Optional<Path> archivo(Window owner);

        /** {@code true} si la mesa confirma {@code accion} (el texto del botón que confirma). */
        boolean confirmar(String titulo, String texto, String accion);

        /** Nombre y club de un inscrito (los actuales, o vacíos para uno nuevo); vacío si se cancela. */
        Optional<String[]> inscrito(String titulo, String nombre, String club);

        /** Rama, categoría y peso de una división nueva; vacío si se cancela. */
        Optional<String[]> division();

        /**
         * El motivo (obligatorio) de un cambio con la llave bloqueada, después de decir qué pasa ({@code texto});
         * {@code accion} es el botón que lo hace. Vacío si se cancela; por omisión no hay diálogo.
         */
        default Optional<String> motivo(String titulo, String texto, String accion) {
            return Optional.empty();
        }

        /** Nuevo nombre de una división; vacío si se cancela. */
        Optional<String> nombre(String actual);

        /** Id de una de {@code opciones}; vacío si se cancela. */
        Optional<Long> elegirDivision(String titulo, List<Division> opciones);

        /**
         * Dónde guardar una descarga (DSK-084): PDF o Excel según la extensión que elija la mesa; vacío si se cancela.
         * Por omisión no hay diálogo (las pruebas que no descargan no lo implementan).
         */
        default Optional<Path> guardar(Window owner, String nombre) {
            return Optional.empty();
        }
    }

    private final Database db;
    private final Supplier<Optional<String>> evento;
    private final TorneoService torneo;
    private final FuncionRepository funciones;
    /** El servicio de combates para las descargas de la llave y el avance (DSK-084); null sin él. */
    private CombateService combates;

    /** @param evento el evento en curso (en la app, {@code FuncionFlow::funcionId}) */
    public TorneoQuery(Database db, Supplier<Optional<String>> evento) {
        this.db = db;
        this.evento = evento;
        this.torneo = new TorneoService(db);
        this.funciones = new FuncionRepository(db);
    }

    public TorneoService torneo() {
        return torneo;
    }

    /** El evento en curso, si hay. */
    public Optional<String> evento() {
        return evento.get();
    }

    /** Nombre del evento para la línea de contexto («Copa Inventada»), o «Evento» si no tiene. */
    /** DSK-084: el servicio de combates para las descargas de la llave y el avance; lo pasa la app al armar. */
    public TorneoQuery conCombates(CombateService servicio) {
        this.combates = servicio;
        return this;
    }

    /** El servicio de combates, vacío si no se pasó (las pruebas que no descargan). */
    public Optional<CombateService> combates() {
        return Optional.ofNullable(combates);
    }

    /** La fecha del evento tal como se guarda («2026-12-20»); vacía si no existe. */
    public String fechaEvento(String id) {
        return funciones.find(id).map(FuncionRepository.FuncionRow::fecha).orElse("");
    }

    public String nombreEvento(String id) {
        return funciones.find(id).map(FuncionRepository.FuncionRow::nombre).filter(n -> n != null && !n.isBlank())
                .orElse("Evento");
    }

    /** {@code true} si el evento ya tiene divisiones (la entrada «Torneo» lleva a Divisiones). */
    public boolean conDivisiones(String id) {
        return !torneo.divisiones(id).isEmpty();
    }

    /** {@code true} si alguna división del evento tiene la llave bloqueada (el concentrado ya no se reemplaza). */
    public boolean hayBloqueadas(String id) {
        return torneo.divisiones(id).stream().anyMatch(Division::bloqueada);
    }

    /** Las divisiones del evento, por orden, con su estado y sus inscritos activos. */
    public List<VistaDivision> divisiones(String id) {
        var inscritos = torneo.inscritos(id);
        var conPelea = divisionesEmpezadas(id);
        var out = new ArrayList<VistaDivision>();
        for (var d : torneo.divisiones(id)) {
            var suyos = inscritos.stream().filter(i -> i.divisionId() == d.id() && !i.baja()).toList();
            out.add(new VistaDivision(d, estado(d, suyos.size(), conPelea.contains(d.id())), suyos));
        }
        return out;
    }

    private EstadoDivision estado(Division d, int inscritos, boolean empezada) {
        if (inscritos == 1) {
            return EstadoDivision.CON_CAMPEON; // spec 011 §B: con N = 1 el único inscrito es campeón sin combates
        }
        if (empezada) {
            return EstadoDivision.EN_CURSO;
        }
        if (d.bloqueada()) {
            return EstadoDivision.BLOQUEADA;
        }
        return sorteada(d.id()) ? EstadoDivision.SORTEADA : EstadoDivision.SIN_SORTEAR;
    }

    private boolean sorteada(long divisionId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT 1 FROM llave WHERE division_id = ? AND semilla IS NOT NULL")) {
                ps.setLong(1, divisionId);
                try (var rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    /** Divisiones con algún combate en vivo o con resultado de papel vigente. */
    private Set<Long> divisionesEmpezadas(String id) {
        return db.inTransaction(c -> {
            var out = new HashSet<Long>();
            try (var ps = c.prepareStatement("""
                    SELECT DISTINCT cb.division_id FROM combate cb JOIN division d ON d.id = cb.division_id
                    WHERE d.funcion_id = ? AND (cb.fight_id IS NOT NULL OR EXISTS (
                        SELECT 1 FROM resultado_papel r WHERE r.combate_id = cb.id AND r.anulado = 0))
                    """)) {
                ps.setString(1, id);
                try (var rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(rs.getLong(1));
                    }
                }
            }
            return out;
        });
    }

    // ---------------------------------------------------------------- textos

    /** «Femenil · Sub 15 · 54 kg», o el nombre que la mesa le puso a la división. */
    public static String titulo(Division d) {
        var porDefecto = d.rama() + " · " + d.categoria() + " · " + d.peso() + " kg";
        return d.nombre() == null || d.nombre().equals(porDefecto)
                ? bonito(d.rama()) + " · " + bonito(d.categoria()) + " · " + d.peso() + " kg"
                : d.nombre();
    }

    /** Un texto normalizado (en mayúsculas) con mayúscula inicial en cada palabra: «SUB 15» → «Sub 15». */
    public static String bonito(String texto) {
        if (texto == null || texto.isEmpty()) {
            return "";
        }
        var sb = new StringBuilder(texto.length());
        boolean inicio = true;
        for (var ch : texto.toLowerCase(Locale.ROOT).toCharArray()) {
            sb.append(inicio ? Character.toUpperCase(ch) : ch);
            inicio = !Character.isLetterOrDigit(ch);
        }
        return sb.toString();
    }

    /** «1 inscrito» o «N inscritos». */
    public static String inscritos(int n) {
        return n == 1 ? "1 inscrito" : n + " inscritos";
    }

    /**
     * Las observaciones de una fila en palabras (DESIGN §7.7): «Falta el peso.», «Nombre repetido (fila 4).», «Rama no
     * reconocida: «MIXTO».», «Peso no reconocido: «OCHENTA».».
     */
    public static List<String> observaciones(Fila f, List<Fila> todas) {
        var out = new ArrayList<String>();
        if (f.observaciones().contains(Observacion.INCOMPLETA)) {
            var faltan = new ArrayList<String>();
            if (f.nombre().isEmpty()) {
                faltan.add("el nombre");
            }
            if (f.rama().isEmpty()) {
                faltan.add("la rama");
            }
            if (f.categoria().isEmpty()) {
                faltan.add("la categoría");
            }
            if (f.peso().isEmpty()) {
                faltan.add("el peso");
            }
            out.add("Falta " + String.join(", ", faltan.subList(0, Math.max(0, faltan.size() - 1)))
                    + (faltan.size() > 1 ? " y " : "") + faltan.get(faltan.size() - 1) + ".");
        }
        if (f.observaciones().contains(Observacion.REPETIDA)) {
            var otra = todas.stream().filter(o -> o.fila() != f.fila() && o.nombre().equals(f.nombre())
                    && o.estado() != EstadoFila.DESCARTADA).map(Fila::fila).findFirst();
            out.add(otra.map(n -> "Nombre repetido (fila " + n + ").").orElse("Nombre repetido."));
        }
        if (f.observaciones().contains(Observacion.NO_RECONOCIDA)) {
            if (!f.rama().isEmpty() && !Concentrado.RAMAS.contains(f.rama())) {
                out.add("Rama no reconocida: «" + f.rama() + "».");
            } else {
                out.add("Peso no reconocido: «" + f.peso() + "».");
            }
        }
        return out;
    }

    /** {@code true} si la fila está lista pero tiene algo que revisar (repetida o no reconocida). */
    public static boolean porRevisar(Fila f) {
        return f.estado() == EstadoFila.OK && !f.observaciones().isEmpty();
    }

    /** Cuántas divisiones saldrían de las filas listas (las agrupa {@code core}, como al confirmar). */
    public static int divisionesACrear(List<Fila> filas) {
        var ok = filas.stream().filter(f -> f.estado() == EstadoFila.OK)
                .map(f -> FilaConcentrado.cruda(f.fila(), f.nombre(), f.club(), f.rama(), f.categoria(), f.peso()))
                .toList();
        return Concentrado.agrupar(ok).size();
    }

    // ---------------------------------------------------------------- diálogos de la app

    /** Los diálogos de la app: el de archivo y diálogos con campos con etiqueta (DESIGN §5.4). */
    public static final Dialogos DIALOGOS = new Dialogos() {
        @Override
        public Optional<Path> guardar(Window owner, String nombre) {
            var chooser = new FileChooser();
            chooser.setTitle("Guardar descarga");
            chooser.setInitialFileName(nombre);
            chooser.getExtensionFilters().addAll(new FileChooser.ExtensionFilter("PDF", "*.pdf"),
                    new FileChooser.ExtensionFilter("Excel", "*.xlsx"));
            var file = chooser.showSaveDialog(owner);
            return Optional.ofNullable(file).map(java.io.File::toPath);
        }

        @Override
        public Optional<Path> archivo(Window owner) {
            var chooser = new FileChooser();
            chooser.setTitle("Subir concentrado");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel", "*.xlsx"));
            var file = chooser.showOpenDialog(owner);
            return Optional.ofNullable(file).map(java.io.File::toPath);
        }

        @Override
        public boolean confirmar(String titulo, String texto, String accion) {
            return new Modal(titulo, Ui.body(texto), accion).mostrar();
        }

        @Override
        public Optional<String> motivo(String titulo, String texto, String accion) {
            var motivo = new TextField();
            var conMotivo = javafx.beans.binding.Bindings.createBooleanBinding(
                    () -> motivo.getText() != null && !motivo.getText().isBlank(), motivo.textProperty());
            return new Modal(titulo, new VBox(16, Ui.body(texto), Ui.field("Motivo", "Ej. no dio el peso", motivo)),
                    accion).aceptable(conMotivo).mostrar() ? Optional.of(motivo.getText().strip()) : Optional.empty();
        }

        @Override
        public Optional<String[]> inscrito(String titulo, String nombre, String club) {
            var n = new TextField(nombre == null ? "" : nombre);
            var c = new TextField(club == null ? "" : club);
            var aceptado = new Modal(titulo, new VBox(12, Ui.field("Nombre", "Ej. Ana Pérez", n),
                    Ui.field("Alcaldía o club", "Ej. Club Norte", c)), "Guardar").mostrar();
            return aceptado ? Optional.of(new String[] {n.getText(), c.getText()}) : Optional.empty();
        }

        @Override
        public Optional<String[]> division() {
            var rama = new ComboBox<String>();
            Concentrado.RAMAS.stream().sorted().map(TorneoQuery::bonito).forEach(rama.getItems()::add);
            rama.getSelectionModel().selectFirst();
            var categoria = new TextField();
            var peso = new TextField();
            var aceptado = new Modal("Nueva división", new VBox(12, Ui.field("Rama", rama),
                    Ui.field("Categoría", "Ej. Sub 15", categoria), Ui.field("Peso", "Ej. +80", peso)),
                    "Crear división").mostrar();
            return aceptado ? Optional.of(new String[] {rama.getValue(), categoria.getText(), peso.getText()})
                    : Optional.empty();
        }

        @Override
        public Optional<String> nombre(String actual) {
            var n = new TextField(actual);
            var aceptado = new Modal("Renombrar división",
                    Ui.field("Nombre de la división", "Ej. Femenil Sub 15 ligeras", n), "Renombrar").mostrar();
            return aceptado ? Optional.of(n.getText()) : Optional.empty();
        }

        @Override
        public Optional<Long> elegirDivision(String titulo, List<Division> opciones) {
            var lista = new ComboBox<String>();
            opciones.forEach(o -> lista.getItems().add(titulo(o)));
            lista.getSelectionModel().selectFirst();
            var aceptado = new Modal(titulo, Ui.field("División", lista), "Elegir").mostrar();
            return aceptado && lista.getSelectionModel().getSelectedIndex() >= 0
                    ? Optional.of(opciones.get(lista.getSelectionModel().getSelectedIndex()).id())
                    : Optional.empty();
        }
    };
}
