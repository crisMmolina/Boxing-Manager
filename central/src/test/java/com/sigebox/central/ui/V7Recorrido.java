package com.sigebox.central.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.App;
import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LlaveRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.ResultadoPapelRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.inicio.InicioQuery;
import com.sigebox.central.ui.inicio.InicioScreen;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.result.ReporteDelEvento;
import com.sigebox.central.ui.result.ResultStepScreen;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.setup.SetupScreen;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.ConcentradoScreen;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.LlaveScreen;
import com.sigebox.central.ui.torneo.SesionesScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.torneo.FilaConcentrado;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * QA-015: recorrido v7 de la central. Con {@code SIGEBOX_SCREENSHOTS=<carpeta>} guarda una captura por pantalla de
 * {@code referencias/box-central-laptop.pdf} (Eventos, Evento, Jueces, En vivo, Resultado) y de {@code torneo.pdf}
 * (Divisiones, Llave, Sesiones), más la marca de la barra, en claro y oscuro. Resultado también a 1100 × 700.
 * Sin la variable, el recorrido se salta sin fallar. Datos inventados.
 */
class V7Recorrido {

    static final String VARIABLE = "SIGEBOX_SCREENSHOTS";

    /** Carpeta que usa la variable cuando no está puesta: el recorrido no debe escribir nada en ella. */
    static final Path SIN_VARIABLE = Path.of("..", ".uak-shots", "QA-015");

    /** Una captura por página de referencia, en claro y oscuro; la marca y Resultado a 1100 × 700 van aparte. */
    static final List<String> ESPERADAS = Stream.of(
                    "central-p1-eventos", "central-p2-evento", "central-p3-jueces", "central-p4-en-vivo",
                    "central-p5-resultado", "torneo-p1-divisiones", "torneo-p2-llave", "torneo-p3-sesiones",
                    "marca-barra", "central-p5-resultado-1100x700")
            .flatMap(base -> Stream.of(base + "-claro.png", base + "-oscuro.png"))
            .toList();

    @Test
    @EnabledIfEnvironmentVariable(named = VARIABLE, matches = ".+")
    void elRecorridoDeLaCentralGuardaOchoPantallas() throws Exception {
        var out = carpetaDesde(System.getenv(VARIABLE));
        var escritas = recorrer(out);
        assertEquals(ESPERADAS.stream().sorted().toList(), escritas.stream().sorted().toList(), "capturas escritas");
        for (var nombre : escritas) {
            assertTrue(Files.size(out.resolve(nombre)) > 0, nombre);
        }
    }

    @Test
    void sinLaVariableSeSalta() throws Exception {
        var antes = listado(SIN_VARIABLE);
        assertNull(carpetaDesde(null));
        assertEquals(List.of(), recorrer(carpetaDesde(null)));
        assertEquals(antes, listado(SIN_VARIABLE));
    }

    /** La carpeta de la variable, o {@code null} si no está puesta o está vacía. */
    static Path carpetaDesde(String valor) {
        return valor == null || valor.isBlank() ? null : Path.of(valor);
    }

    /**
     * Corre el recorrido completo y escribe cada captura en {@code out}. Devuelve los nombres escritos; vacío si
     * {@code out} es {@code null} (sin la variable).
     */
    static List<String> recorrer(Path out) throws Exception {
        if (out == null) {
            return List.of();
        }
        Files.createDirectories(out);
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        var tmp = Files.createTempDirectory("v7-recorrido");
        var escritas = new ArrayList<String>();
        try (var rig = new JudgeSimRig(tmp.resolve("central.db"))) {
            new Recorrido(rig, out, escritas).correr();
        } finally {
            borrar(tmp);
        }
        return escritas;
    }

    /** Un recorrido sobre una base nueva: un evento anterior, el evento en curso y el torneo de ese evento. */
    private static final class Recorrido {

        private static final int ANCHO = 1280;
        private static final int ALTO = 800;
        /** Ancho de la columna centrada de {@code App} (la misma medida, porque {@code App} la guarda privada). */
        private static final double COLUMNA = 1100;
        /** Espera a que las lecturas de cada pantalla terminen (la carga muestra esqueletos antes). */
        private static final long ESPERA_MS = 1500;

        private final JudgeSimRig rig;
        private final Path out;
        private final List<String> escritas;
        private final Database db;
        private final Screens<Node> screens = new Screens<>();
        private final FuncionFlow flow;
        private final TorneoQuery torneo;
        private final CombateService combates;
        private final SesionService sesiones;
        private final PeleasDelEvento delEvento;
        private final TerminarEnVivo terminar;
        private final ReporteDelEvento reporte;
        private final ExportService export = new ExportService();
        private final SetupScreen setup;
        private final ResultService results;
        private final PeleaRepository peleas;

        Recorrido(JudgeSimRig rig, Path out, List<String> escritas) {
            this.rig = rig;
            this.out = out;
            this.escritas = escritas;
            this.db = rig.db;
            this.results = rig.results;
            this.peleas = new PeleaRepository(db);
            flow = new FuncionFlow(rig.funciones, new FuncionQuery(db));
            torneo = new TorneoQuery(db, flow::funcionId);
            combates = new CombateService(db, torneo.torneo(), rig.fights, results);
            torneo.conCombates(combates);
            combates.alSiguiente(rig.hub::nextFight);
            combates.alTerminarDivision(rig.hub::divisionTerminada);
            sesiones = new SesionService(db, torneo.torneo(), combates);
            delEvento = new PeleasDelEvento(db, torneo.torneo(), combates, sesiones, rig.funciones);
            flow.conTorneo(delEvento, combates);
            setup = new SetupScreen(rig.fights, rig.hub, rig.server.port(), () -> { });
            setup.alEvento(() -> { });
            setup.alNumeroDePelea(delEvento::numero);
            terminar = new TerminarEnVivo(TerminationService.forHub(db, rig.hub), results, TerminarEnVivo.DIALOGS,
                    closed -> { });
            reporte = App.reporteDelEvento(new ReporteDelEvento(rig.funciones, results::sheet, export, flow::funcionId),
                    delEvento, combates, torneo.torneo());
            registrar();
        }

        /** Las pantallas como las registra {@code App}, con las mismas dependencias. */
        private void registrar() {
            Runnable nada = () -> { };
            java.util.function.Consumer<String> ir = id -> { };
            var inicio = new InicioQuery(db, rig.funciones, delEvento);
            InicioScreen.register(screens, inicio, rig.funciones, ir);
            FuncionScreen.register(screens, flow, nada, reporte, torneo, ir);
            setup.register(screens, SetupScreen.ID, "Pelea");
            setup.register(screens, Nav.JUECES, "Jueces");
            App.enVivo(screens, db, rig.hub, rig.rounds, () -> peleas.findActive().map(p -> p.id()).orElse(null),
                    nada, terminar, delEvento::numero);
            ResultStepScreen.register(screens, results, export, () -> activa(), flow, nada, nada, nada, reporte);
            LlaveScreen.register(screens, torneo, db, ir, TorneoQuery.DIALOGOS, combates);
            SesionesScreen.register(screens, torneo, sesiones, ir, SesionesScreen.acciones(nada));
            ConcentradoScreen.register(screens, torneo, ir);
        }

        private String activa() {
            return peleas.findActive().map(p -> p.id()).orElse(null);
        }

        void correr() throws Exception {
            // Evento anterior, ya cerrado: Inicio lo lista en ANTERIORES.
            var anterior = rig.funciones.crear("Velada de mayo", LocalDate.of(2026, 5, 1), 3, 3,
                    List.of(new Esquinas("Ana Torres", "Bea Ruiz")));
            var pelea = rig.funciones.siguiente(anterior.id());
            peleas.updateEstado(pelea.id(), EstadoPelea.CERRADA);

            // Evento en curso: tres peleas, la primera ya iniciada.
            var actual = rig.funciones.crear("Noche de box Iztapalapa", LocalDate.of(2026, 11, 3), 3, 3, List.of(
                    new Esquinas("Ana Ficticia", "Bea Ficticia"),
                    new Esquinas("Carla Ficticia", "Dora Ficticia"),
                    new Esquinas("Eva Ficticia", "Fanny Ficticia")));
            var primera = flow.start().id();

            paso("central-p1-eventos", ANCHO, ALTO, InicioScreen.ID, true);
            paso("central-p2-evento", ANCHO, ALTO, FuncionScreen.ID, false);

            // Jueces: el juez 1 conectado; los otros dos llegan después, para la pantalla en vivo.
            rig.join(primera, 1, 3);
            JudgeSimRig.await(() -> rig.hub.connectedSeats(primera).contains(1), 10_000, "juez 1 conectado");
            paso("central-p3-jueces", ANCHO, ALTO, Nav.JUECES, false);
            rig.join(primera, 2, 3);
            rig.join(primera, 3, 3);
            JudgeSimRig.await(() -> rig.hub.connectedSeats(primera).size() == 3, 10_000, "jueces conectados");

            // En vivo: rounds 1 y 2 cerrados; el 2 abierto con las tarjetas de los tres jueces.
            rig.rounds.openRound(primera, 1);
            JudgeSimRig.await(() -> rig.rounds.board(primera, 1).missing().isEmpty(), 10_000, "tarjetas round 1");
            rig.rounds.closeRound(primera, 1, null);
            rig.rounds.openRound(primera, 2);
            JudgeSimRig.await(() -> rig.rounds.board(primera, 2).missing().isEmpty(), 10_000, "tarjetas round 2");
            paso("central-p4-en-vivo", ANCHO, ALTO, RoundsScreen.ID, false);

            // Resultado: la pelea terminada, lista para cerrar (sin cerrarla).
            rig.rounds.closeRound(primera, 2, null);
            rig.rounds.openRound(primera, 3);
            JudgeSimRig.await(() -> rig.rounds.board(primera, 3).missing().isEmpty(), 10_000, "tarjetas round 3");
            rig.rounds.closeRound(primera, 3, null);
            rig.results.endFight(primera);
            JudgeSimRig.await(() -> rig.results.canClose(primera), 10_000, "tarjeta final");
            paso("central-p5-resultado", ANCHO, ALTO, ResultStepScreen.ID, false);
            paso("central-p5-resultado-1100x700", 1100, 700, ResultStepScreen.ID, false);

            // Torneo del evento en curso: un concentrado revisado, dos divisiones y una llave bloqueada.
            var id = actual.id();
            torneo.torneo().revisar(id, filas());
            torneo.torneo().descartar(id, 14);
            var divisiones = torneo.torneo().confirmar(id);
            estados(id, divisiones);
            paso("torneo-p1-divisiones", ANCHO, ALTO, DivisionesScreen.ID, false);
            abrirLlave();
            paso("torneo-p2-llave", ANCHO, ALTO, LlaveScreen.ID, false);
            paso("torneo-p3-sesiones", ANCHO, ALTO, SesionesScreen.ID, false);
        }

        /** Como un clic en «Ver llave» del ⋯ de la primera división: la llave se abre con esa división. */
        private void abrirLlave() throws Exception {
            FxTest.onFx(() -> {
                var node = screens.show(DivisionesScreen.ID);
                // La división sorteada y bloqueada (la de 75 kg): su llave tiene combates que mostrar.
                var menu = menus(node).stream()
                        .filter(m -> m.getAccessibleText() != null
                                && m.getAccessibleText().startsWith("Más acciones de la división")
                                && m.getAccessibleText().contains("75 kg"))
                        .findFirst().orElseThrow();
                menu.getItems().stream().filter(i -> "Ver llave".equals(i.getText())).findFirst()
                        .orElseThrow().fire();
                return null;
            });
        }

        private static List<ActionMenu> menus(Node raiz) {
            var lista = new ArrayList<ActionMenu>();
            if (raiz instanceof ActionMenu m) {
                lista.add(m);
            }
            if (raiz instanceof Parent p) {
                for (var hijo : p.getChildrenUnmodifiable()) {
                    lista.addAll(menus(hijo));
                }
            }
            return lista;
        }

        /** Una captura por tema de la pantalla {@code id} en la ventana de la central, con su barra. */
        private void paso(String base, int ancho, int alto, String id, boolean conMarca) throws Exception {
            for (var mode : Theme.Mode.values()) {
                FxTest.onFx(() -> {
                    if (Theme.mode() != mode) {
                        Theme.toggle();
                    }
                    return null;
                });
                var tema = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
                var escena = FxTest.onFx(() -> ventana(id, ancho, alto));
                // Las lecturas corren en segundo plano: se espera a que lleguen los datos antes de la captura.
                Thread.sleep(ESPERA_MS);
                var img = FxTest.onFx(() -> instantanea(escena));
                escribir(base + "-" + tema + ".png", img);
                if (conMarca) {
                    escribir("marca-barra-" + tema + ".png", recortar(img, 0, 0, 240, 140));
                }
            }
        }

        private Scene ventana(String id, int ancho, int alto) {
            var content = new StackPane();
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
            bar.conexion(rig.hub.presencias());
            root.setLeft(bar);
            root.setCenter(content);
            var node = screens.show(id);
            Nav.apply(bar, id);
            App.barra(bar, id, flow.funcionId(), rig.funciones, delEvento);
            var fight = activa();
            bar.setLive(fight != null && rig.rounds.live(fight).rows().stream()
                    .anyMatch(r -> r.estado() == EstadoRound.ABIERTO));
            App.conexion(bar, peleas.findActive(), setup.direccion());
            node.getStyleClass().add("screen");
            if (node instanceof Region r) {
                r.setMaxWidth(COLUMNA);
            }
            var page = new VBox(node);
            page.getStyleClass().add("content");
            page.setAlignment(javafx.geometry.Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            content.getChildren().setAll(scroll);
            var scene = new Scene(root, ancho, alto);
            Theme.apply(scene);
            root.applyCss();
            root.layout();
            // Medida para la pantalla de 1100 × 700: el contenido más ancho que su ventana muestra sin barra horizontal.
            System.out.println("V7Recorrido " + id + " " + ancho + "x" + alto + ": contenido " + node.minWidth(-1)
                    + " px, ventana " + scroll.getViewportBounds().getWidth() + " px");
            return scene;
        }

        private static WritableImage instantanea(Scene scene) {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            var img = scene.snapshot(null);
            scene.setRoot(new StackPane());
            return img;
        }

        /** Doce filas inventadas: listas, una repetida, una sin peso, una con rama no reconocida y una descartada. */
        private static List<FilaConcentrado> filas() {
            return List.of(
                    FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15 (2012-2013)", "54"),
                    FilaConcentrado.cruda(4, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15 (2012 - 2013)", "54 kg"),
                    FilaConcentrado.cruda(5, "Ana Ficticia Uno", "Club Este", "Femenil", "SUB 17", "60"),
                    FilaConcentrado.cruda(6, "Carla Ficticia Tres", "Club Oeste", "Femenil", "SUB 15 (2012-2013)", null),
                    FilaConcentrado.cruda(7, "Dora Ficticia Cuatro", "Club Norte", "Mixto", "SUB 15 (2012-2013)", "54"),
                    FilaConcentrado.cruda(8, "Elena Ficticia Cinco", "Club Centro", "Femenil", "SUB 15 (2012-2013)", "57"),
                    FilaConcentrado.cruda(9, "Diego Ficticio Seis", "Club Este", "Varonil", "SUB 17", "mas de 90 kg"),
                    FilaConcentrado.cruda(10, "Elias Ficticio Siete", "Club Oeste", "VARONIL", "SUB 17", "MAS 90 KG"),
                    FilaConcentrado.cruda(11, "Fabian Ficticio Ocho", "Club Sur", "Varonil", "SUB 17", "+90"),
                    FilaConcentrado.cruda(12, "Gael Ficticio Nueve", "Club Centro", "Varonil", "SUB 19", "75"),
                    FilaConcentrado.cruda(13, "Hugo Ficticio Diez", "Club Norte", "Varonil", "SUB 19", "75"),
                    FilaConcentrado.cruda(14, "Ivan Ficticio Once", "Club Norte", "Varonil", "SUB 19", "ochenta"));
        }

        /** Una división sorteada y bloqueada, otra con sorteo en curso y la de +90 con un WO en papel. */
        private void estados(String evento, List<Division> ds) {
            var llaves = new LlaveRepository(db);
            for (var d : ds) {
                if (d.peso().equals("+90")) {
                    llaves.guardar(d.id(), 4);
                    llaves.bloquear(d.id(), 1L, "boton");
                    long c = new CombateRepository(db).save(
                            new CombateRepository.CombateRow(0, d.id(), 1, 1, null, null, null, null, false));
                    new ResultadoPapelRepository(db).save(new ResultadoPapelRepository.ResultadoPapelRow(0, c, "ROJA",
                            "WO", null, null, null, null, 1L, false, null, null));
                } else if (d.peso().equals("75")) {
                    llaves.guardar(d.id(), 2);
                    llaves.registrarSorteo(d.id(), 7L, List.of(), 1L);
                    llaves.bloquear(d.id(), 1L, "boton");
                }
            }
        }

        private void escribir(String nombre, WritableImage img) throws IOException {
            int w = (int) img.getWidth();
            int h = (int) img.getHeight();
            var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            var px = img.getPixelReader();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    buf.setRGB(x, y, px.getArgb(x, y));
                }
            }
            ImageIO.write(buf, "png", out.resolve(nombre).toFile());
            escritas.add(nombre);
        }

        private static WritableImage recortar(WritableImage img, int x, int y, int w, int h) {
            return new WritableImage(img.getPixelReader(), x, y, w, h);
        }
    }

    private static List<String> listado(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    private static void borrar(Path raiz) throws IOException {
        try (Stream<Path> todo = Files.walk(raiz)) {
            todo.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }
}
