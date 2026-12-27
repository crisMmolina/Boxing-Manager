package com.sigebox.central.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sigebox.central.App;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.help.HelpPanel;
import com.sigebox.central.ui.inicio.CarteleraScreen;
import com.sigebox.central.ui.inicio.InicioQuery;
import com.sigebox.central.ui.inicio.InicioScreen;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.inicio.NuevoEventoScreen;
import com.sigebox.central.ui.log.LogQuery;
import com.sigebox.central.ui.log.LogScreen;
import com.sigebox.central.ui.result.ReporteDelEvento;
import com.sigebox.central.ui.result.ResultStepScreen;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.setup.SetupScreen;
import com.sigebox.central.ui.splash.Splash;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.terms.TermsGate;
import com.sigebox.central.ui.terms.TermsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.ConcentradoScreen;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.LlaveScreen;
import com.sigebox.central.ui.torneo.SesionesScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * QA-016: captura las pantallas, diálogos, menús y paneles de la central que un operador puede abrir, en claro y
 * oscuro, a 1280 × 800 y 1100 × 700. Solo corre con {@code SIGEBOX_SCREENSHOTS}; usa una base nueva en una carpeta
 * temporal y datos ficticios. Cada diálogo se abre con su botón o su menú real, nunca armado aparte.
 */
class SondeoPantallas {

    private static final int[][] MEDIDAS = {{1280, 800}, {1100, 700}};
    private static final double COLUMNA = 1100;
    private static final long LECTURA_MS = 900;
    private static final long LIMITE_MS = 6000;

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLasPantallasYDialogosDeLaCentral() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        var tmp = Files.createTempDirectory("sondeo-central");
        var faltan = new ArrayList<String>();
        try (var rig = new JudgeSimRig(tmp.resolve("central.db"))) {
            var s = new Sondeo(rig, out, faltan);
            try {
                s.correr();
            } finally {
                s.cerrar();
            }
        } finally {
            try (var todo = Files.walk(tmp)) {
                todo.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
        assertEquals(List.of(), faltan, "pantallas o diálogos que no se pudieron abrir");
    }

    private static final class Sondeo {

        private final JudgeSimRig rig;
        private final Path out;
        private final List<String> faltan;
        private final Screens<Node> screens = new Screens<>();
        private final PeleaRepository peleas;
        private final FuncionFlow flow;
        private final TorneoQuery torneo;
        private final CombateService combates;
        private final SesionService sesiones;
        private final PeleasDelEvento delEvento;
        private final SetupScreen setup;
        private final InicioScreen.Routes rutas;
        private Stage ventana;
        private StackPane contenido;
        private SideNav barra;

        Sondeo(JudgeSimRig rig, Path out, List<String> faltan) throws Exception {
            this.rig = rig;
            this.out = out;
            this.faltan = faltan;
            peleas = new PeleaRepository(rig.db);
            flow = new FuncionFlow(rig.funciones, new FuncionQuery(rig.db));
            torneo = new TorneoQuery(rig.db, flow::funcionId);
            combates = new CombateService(rig.db, torneo.torneo(), rig.fights, rig.results);
            torneo.conCombates(combates);
            sesiones = new SesionService(rig.db, torneo.torneo(), combates);
            delEvento = new PeleasDelEvento(rig.db, torneo.torneo(), combates, sesiones, rig.funciones);
            flow.conTorneo(delEvento, combates);
            setup = new SetupScreen(rig.fights, rig.hub, rig.server.port(), () -> { });
            setup.alNumeroDePelea(delEvento::numero);
            var export = new ExportService();
            var reporte = App.reporteDelEvento(new ReporteDelEvento(rig.funciones, rig.results::sheet, export,
                    flow::funcionId), delEvento, combates, torneo.torneo());
            var terminar = new TerminarEnVivo(TerminationService.forHub(rig.db, rig.hub), rig.results,
                    TerminarEnVivo.DIALOGS, id -> { });
            Runnable nada = () -> { };
            Consumer<String> ir = this::mostrar;

            // Las pantallas como las registra App.Window, con las mismas dependencias.
            TermsScreen.register(screens, new TermsGate(rig.db), nada);
            rutas = InicioScreen.register(screens, new InicioQuery(rig.db, rig.funciones, delEvento), rig.funciones, ir);
            FuncionScreen.register(screens, flow, nada, reporte, torneo, ir);
            setup.register(screens, Nav.JUECES, "Jueces");
            App.enVivo(screens, rig.db, rig.hub, rig.rounds, this::activa, nada, terminar, delEvento::numero);
            ResultStepScreen.register(screens, rig.results, export, this::activa, flow, nada, nada, nada, reporte);
            LogScreen.register(screens, new LogQuery(rig.db));
            ConcentradoScreen.register(screens, torneo, ir);
            LlaveScreen.register(screens, torneo, rig.db, ir, TorneoQuery.DIALOGOS, combates);
            SesionesScreen.register(screens, torneo, sesiones, ir, SesionesScreen.acciones(nada));
            HelpPanel.estado(() -> peleas.findActive()
                    .map(p -> new HelpPanel.Estado(setup.direccion(), rig.hub.connectedSeats(p.id()).size(), p.jueces()))
                    .orElseGet(() -> new HelpPanel.Estado(setup.direccion(), 0, 0)));

            FxTest.onFx(() -> {
                contenido = new StackPane();
                barra = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, this::mostrar);
                barra.conexion(rig.hub.presencias());
                var raiz = new BorderPane();
                raiz.getStyleClass().add("app-root");
                raiz.setLeft(barra);
                raiz.setCenter(contenido);
                ventana = new Stage(StageStyle.UNDECORATED); // sin marco: la escena mide justo lo pedido
                ventana.setOpacity(0); // la captura no depende de lo que se ve en el escritorio
                ventana.setScene(new Scene(raiz, 1280, 800));
                Theme.apply(ventana.getScene());
                ventana.show();
                return null;
            });
        }

        void cerrar() throws Exception {
            FxTest.onFx(() -> {
                HelpPanel.estado(null);
                Theme.setReducedMotion(null);
                if (Theme.mode() != Theme.Mode.LIGHT) {
                    Theme.toggle();
                }
                ventana.close();
                return null;
            });
        }

        void correr() throws Exception {
            carga();

            // Sin eventos.
            pantalla("terminos", TermsScreen.ID);
            pantalla("eventos-vacio", InicioScreen.ID);
            pantalla("nuevo-evento", NuevoEventoScreen.ID);

            // Un evento anterior, para su cartelera de consulta (se captura al final, cuando hay otro en curso).
            var anterior = rig.funciones.crear("Velada ficticia de mayo", LocalDate.of(2026, 5, 1), 3, 3,
                    List.of(new Esquinas("Ana Ficticia", "Bea Ficticia")));
            peleas.updateEstado(rig.funciones.siguiente(anterior.id()).id(), EstadoPelea.CERRADA);

            // Evento con cartelera a mano: los diálogos de Evento.
            rig.funciones.crear("Copa Ficticia a mano", LocalDate.of(2026, 11, 2), 3, 3,
                    List.of(new Esquinas("Carla Ficticia", "Dora Ficticia"), new Esquinas("Elena Ficticia", "Fany Ficticia")));
            pantalla("evento-a-mano", FuncionScreen.ID);
            menu("evento-menu-pelea", FuncionScreen.ID, "Editar esquinas");
            dialogo("evento-editar-esquinas", FuncionScreen.ID, () -> opcion("Editar esquinas"));
            dialogo("evento-rounds-jueces", FuncionScreen.ID, () -> opcion("Cambiar rounds y jueces"));
            panel("evento-cambiar-base", FuncionScreen.ID, () -> boton("Cambiar"));
            pulsar(() -> boton("Listo")); // la base queda abierta entre pantallas: se cierra para las demás capturas
            dialogo("evento-agregar-pelea", FuncionScreen.ID, () -> boton("Agregar pelea"));
            for (int i = 0; i < 2; i++) { // con las dos saltadas, el evento anterior ofrece su reporte
                abrir(FuncionScreen.ID);
                pulsar(() -> opcion("Saltar pelea"));
            }
            pantalla("evento-a-mano-terminado", FuncionScreen.ID);
            menuDeBoton("evento-menu-reporte", FuncionScreen.ID, "Reporte del evento");

            torneo();
            pantalla("eventos", InicioScreen.ID);
            FxTest.onFx(() -> {
                rutas.open(anterior.id());
                return null;
            });
            pantalla("cartelera", CarteleraScreen.ID);
            pantalla("bitacora", LogScreen.ID);
        }

        /** Carga y su error, en la escena de {@link Splash} que App pone antes de la ventana principal. */
        private void carga() throws Exception {
            var raiz = ventana.getScene().getRoot();
            FxTest.onFx(() -> {
                var splash = new Splash<Object>(() -> {
                    Thread.sleep(60_000);
                    return null;
                }, x -> { });
                ventana.getScene().setRoot(splash);
                splash.start();
                return null;
            });
            fotos("carga");
            FxTest.onFx(() -> {
                var splash = new Splash<Object>(() -> {
                    throw new IllegalStateException("base ficticia dañada");
                }, x -> { });
                ventana.getScene().setRoot(splash);
                splash.start();
                return null;
            });
            esperar(() -> boton("Reintentar").isPresent());
            fotos("carga-error");
            FxTest.onFx(() -> {
                ventana.getScene().setRoot(raiz);
                return null;
            });
        }

        private void torneo() throws Exception {
            var id = rig.funciones.crear("Copa Ficticia", LocalDate.of(2026, 11, 3), 3, 3, List.of()).id();
            pantalla("evento-sin-concentrado", FuncionScreen.ID);
            pantalla("concentrado-vacio", ConcentradoScreen.ID);
            torneo.torneo().revisar(id, filas());
            pantalla("concentrado", ConcentradoScreen.ID);
            menu("concentrado-menu-fila", ConcentradoScreen.ID, "Quitar fila");
            dialogo("concentrado-quitar-fila", ConcentradoScreen.ID, () -> opcion("Quitar fila"));
            panel("concentrado-fila-nueva", ConcentradoScreen.ID, () -> boton("Agregar fila"));
            panel("concentrado-corregir-fila", ConcentradoScreen.ID, () -> opcion("Editar"));

            var divisiones = torneo.torneo().confirmar(id);
            var varonil = divisiones.stream().filter(d -> d.peso().contains("60")).findFirst().orElseThrow();
            var femenil = divisiones.stream().filter(d -> d.peso().contains("54")).findFirst().orElseThrow();
            dialogo("concentrado-crear-divisiones", ConcentradoScreen.ID, () -> boton(t -> t.startsWith("Crear")));
            pantalla("divisiones", DivisionesScreen.ID);
            panel("divisiones-mas-filtros", DivisionesScreen.ID, () -> boton("Más filtros"));
            menu("divisiones-menu-division", DivisionesScreen.ID, "Renombrar");
            dialogo("divisiones-nueva", DivisionesScreen.ID, () -> boton("Nueva división"));
            dialogo("divisiones-renombrar", DivisionesScreen.ID, () -> opcion("Renombrar"));
            dialogo("divisiones-agregar-inscrito", DivisionesScreen.ID, () -> opcion("Agregar inscrito"));
            dialogo("divisiones-unir", DivisionesScreen.ID, () -> opcion("Unir con otra división"));
            panel("divisiones-inscritos", DivisionesScreen.ID, () -> opcion("Ver inscritos"));
            // Los inscritos siguen abiertos: sus menús salen de la misma pantalla.
            menu("divisiones-menu-inscrito", null, "Dar de baja");
            dialogo("divisiones-editar-inscrito", null, () -> opcion("Editar"));
            dialogo("divisiones-mover-inscrito", null, () -> opcion("Mover a otra división"));
            dialogo("divisiones-dar-de-baja", null, () -> opcion("Dar de baja"));

            // «Ver llave» abre la primera división de la lista: Femenil.
            abrir(DivisionesScreen.ID);
            accionar("llave-sin-sortear", () -> opcion("Ver llave"));
            pantalla("llave-sin-sortear", LlaveScreen.ID);
            sorteo();
            pantalla("llave-sorteada", LlaveScreen.ID);
            dialogo("llave-bloquear", LlaveScreen.ID, () -> boton("Bloquear sorteo"));
            torneo.torneo().bloquear(id, femenil.id());
            pantalla("llave-bloqueada", LlaveScreen.ID);
            menu("llave-menu", LlaveScreen.ID, "Desbloquear sorteo");
            dialogo("llave-mover-lugar", LlaveScreen.ID, () -> boton("Mover de lugar"));
            dialogo("llave-desbloquear", LlaveScreen.ID, () -> opcion("Desbloquear sorteo"));
            dialogo("llave-resultado-papel", LlaveScreen.ID, () -> boton("Capturar resultado de papel"));

            torneo.torneo().sortear(id, varonil.id());
            torneo.torneo().bloquear(id, varonil.id());
            combates.llave(id, femenil.id());
            combates.llave(id, varonil.id());
            pantalla("sesiones", SesionesScreen.ID);
            menu("sesiones-menu-pelea", SesionesScreen.ID, "Pelear en vivo");
            dialogo("sesiones-resultado-papel", SesionesScreen.ID, () -> opcion("Capturar resultado de papel"));
            dialogo("sesiones-mover", SesionesScreen.ID, () -> opcion("Mover a otra sesión"));
            sesiones.capturarPapel(id, sesiones.sesiones(id).get(0).peleas().get(0).combateId(), Ganador.ROJA, Metodo.WP,
                    null, new Votos(3, 0));
            pantalla("llave-con-resultado", LlaveScreen.ID);
            elegirCombateConResultado();
            dialogo("llave-anular-resultado", null, () -> boton("Anular resultado"));
            dialogo("llave-editar-inscrito", LlaveScreen.ID, () -> boton("Editar roja"));
            pantalla("evento-torneo", FuncionScreen.ID);
            enVivo(id);
        }

        /** La animación del sorteo, a media vuelta: es la única captura con movimiento. */
        private void sorteo() throws Exception {
            for (var medida : MEDIDAS) {
                for (var modo : Theme.Mode.values()) {
                    FxTest.onFx(() -> {
                        Theme.setReducedMotion(false);
                        preparar(medida, modo);
                        mostrar(LlaveScreen.ID);
                        return null;
                    });
                    Predicate<String> sortear = t -> t.equals("Sortear") || t.equals("Volver a sortear");
                    Thread.sleep(LECTURA_MS);
                    FxTest.onFx(() -> {
                        boton(sortear).orElseThrow().run();
                        return null;
                    });
                    Thread.sleep(2600);
                    escribir("llave-sorteo-animacion" + sufijo(medida, modo), FxTest.onFx(this::instantanea));
                    FxTest.onFx(() -> {
                        boton("Saltar").ifPresent(Runnable::run);
                        return null;
                    });
                    Thread.sleep(300);
                }
            }
            FxTest.onFx(() -> {
                Theme.setReducedMotion(true);
                return null;
            });
        }

        /** Clic en las tarjetas de la llave hasta llegar a la que ya tiene resultado de papel. */
        private void elegirCombateConResultado() throws Exception {
            FxTest.onFx(() -> {
                for (var tarjeta : nodos(contenido, Node.class)) {
                    if (tarjeta.getOnMouseClicked() != null && boton("Anular resultado").isEmpty()) {
                        tarjeta.getOnMouseClicked().handle(null);
                    }
                }
                return null;
            });
            Thread.sleep(300);
        }

        private void enVivo(String evento) throws Exception {
            var pelea = FxTest.onFx(() -> flow.start().id());
            pantalla("jueces", Nav.JUECES);
            rig.join(pelea, 1, 3);
            rig.join(pelea, 2, 3);
            JudgeSimRig.await(() -> rig.hub.connectedSeats(pelea).size() == 2, 10_000, "jueces 1 y 2");
            pantalla("en-vivo-por-abrir", RoundsScreen.ID);
            rig.rounds.openRound(pelea, 1);
            JudgeSimRig.await(() -> rig.rounds.board(pelea, 1).missing().size() == 1, 10_000, "tarjetas del round 1");
            pantalla("en-vivo", RoundsScreen.ID);

            // El panel de ayuda es el mismo en todas las pantallas.
            panel("ayuda", RoundsScreen.ID, () -> boton("Ayuda de conexión"));
            FxTest.onFx(() -> {
                boton("Listo").ifPresent(Runnable::run);
                return null;
            });

            dialogo("en-vivo-cerrar-sin-juez", RoundsScreen.ID, () -> boton(t -> t.toLowerCase().startsWith("cerrar round 1")));
            segundo("en-vivo-cerrar-palabra", RoundsScreen.ID, () -> boton(t -> t.toLowerCase().startsWith("cerrar round 1")), raiz -> { });
            dialogo("en-vivo-descuento", RoundsScreen.ID, () -> boton("Aplicar −1 a Roja"));
            accionar("en-vivo-aplicar-descuento", () -> boton("Aplicar −1 a Roja"));
            aceptarModal();
            dialogo("en-vivo-anular-descuento", RoundsScreen.ID, () -> boton("Anular"));
            dialogo("en-vivo-terminar", RoundsScreen.ID, () -> boton("Terminar pelea"));
            segundo("en-vivo-terminar-confirmar", RoundsScreen.ID, () -> boton("Terminar pelea"), Sondeo::elegirTodo);

            rig.join(pelea, 3, 3);
            JudgeSimRig.await(() -> rig.rounds.board(pelea, 1).missing().isEmpty(), 10_000, "juez 3 y su tarjeta");
            rig.rounds.closeRound(pelea, 1, null);
            for (int n = 2; n <= 3; n++) {
                int round = n;
                rig.rounds.openRound(pelea, n);
                JudgeSimRig.await(() -> rig.rounds.board(pelea, round).missing().isEmpty(), 10_000, "round " + n);
                rig.rounds.closeRound(pelea, n, null);
            }
            pantalla("en-vivo-rounds-completos", RoundsScreen.ID);
            rig.results.endFight(pelea);
            // El −1 a Roja deja 28 a 28 en las tres tarjetas: la pelea pide desempate.
            JudgeSimRig.await(() -> rig.results.requiereDesempate(pelea), 10_000, "tarjetas finales empatadas");
            pantalla("resultado-empate", ResultStepScreen.ID);
            dialogo("resultado-pedir-desempate", ResultStepScreen.ID, () -> boton("Pedir desempate a los jueces"));
            rig.results.pedirDesempate(pelea);
            pantalla("resultado-desempate-pedido", ResultStepScreen.ID);
            menuDeBoton("resultado-menu-eleccion", ResultStepScreen.ID, "Capturar su elección");
            dialogo("resultado-capturar-eleccion", ResultStepScreen.ID, () -> conMenu("Capturar su elección")
                    .map(b -> b.getContextMenu().getItems().get(0)::fire));
            var elecciones = rig.results.desempate(pelea).elecciones();
            for (int juez = 1; juez <= 3; juez++) {
                int lugar = juez;
                if (elecciones.stream().noneMatch(e -> e.juez() == lugar)) {
                    rig.results.capturarDesempate(pelea, juez, Esquina.ROJA);
                }
            }
            JudgeSimRig.await(() -> rig.results.canClose(pelea), 10_000, "desempate resuelto");
            pantalla("resultado-por-cerrar", ResultStepScreen.ID);
            menuDeBoton("resultado-menu-exportar", ResultStepScreen.ID, "Descargar la pelea");
            dialogo("resultado-cerrar-pelea", ResultStepScreen.ID, () -> boton(t -> t.toLowerCase().startsWith("cerrar pelea")));
            pulsar(() -> boton(t -> t.toLowerCase().startsWith("cerrar pelea")));
            aceptarModal();
            pantalla("resultado-cerrada", ResultStepScreen.ID);

            // El resto del evento, en papel: Evento y Resultado con todo resuelto.
            for (boolean avanza = true; avanza;) {
                avanza = false;
                for (var sesion : sesiones.sesiones(evento)) {
                    for (var p : sesion.peleas()) {
                        if (p.roja() != null && p.azul() != null && p.resultado() == null) {
                            sesiones.capturarPapel(evento, p.combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
                            avanza = true;
                        }
                    }
                }
            }
            pantalla("evento-torneo-terminado", FuncionScreen.ID);
            pantalla("resultado-evento-terminado", ResultStepScreen.ID);
        }

        // ------------------------------------------------------------------ pasos

        private void pantalla(String base, String id) throws Exception {
            abrir(id);
            fotos(base);
        }

        /** Abre {@code id} y espera sus lecturas; con {@code null} sigue en la pantalla que ya está. */
        private void abrir(String id) throws Exception {
            if (id == null) {
                return;
            }
            FxTest.onFx(() -> {
                mostrar(id);
                return null;
            });
            Thread.sleep(LECTURA_MS);
        }

        /** Un panel o una parte de la pantalla que se abre sin velo. */
        private void panel(String base, String id, java.util.function.Supplier<Optional<Runnable>> como) throws Exception {
            abrir(id);
            if (accionar(base, como)) {
                Thread.sleep(LECTURA_MS);
                fotos(base);
            }
        }

        private void dialogo(String base, String id, java.util.function.Supplier<Optional<Runnable>> como)
                throws Exception {
            abrir(id);
            if (accionar(base, como)) {
                if (esperar(() -> modal() != null)) {
                    fotos(base);
                } else {
                    faltan.add(base + " (no abrió)");
                }
                cerrarModales();
            }
        }

        /** El segundo diálogo de una acción: llena y acepta el primero. */
        private void segundo(String base, String id, java.util.function.Supplier<Optional<Runnable>> como,
                Consumer<Parent> llenar) throws Exception {
            abrir(id);
            if (!accionar(base, como) || !esperar(() -> modal() != null)) {
                faltan.add(base + " (no abrió el primero)");
                return;
            }
            var primero = FxTest.onFx(this::modal);
            FxTest.onFx(() -> {
                llenar.accept(primero);
                var aceptar = (ButtonBase) primero.lookup(".accion-principal");
                Platform.runLater(aceptar::fire);
                return null;
            });
            if (esperar(() -> modal() != null && modal() != primero)) {
                fotos(base);
            } else {
                faltan.add(base + " (no abrió el segundo)");
            }
            cerrarModales();
        }

        /** Un menú ⋯ abierto sobre la pantalla: la ventana del menú se pega en su lugar. */
        private void menu(String base, String id, String conOpcion) throws Exception {
            abrir(id);
            var boton = FxTest.onFx(() -> nodos(ventana.getScene().getRoot(), MenuButton.class).stream()
                    .filter(m -> visible(m) && m.getItems().stream().anyMatch(i -> conOpcion.equals(i.getText())))
                    .findFirst().orElse(null));
            if (boton == null) {
                faltan.add(base);
                return;
            }
            fotosDeMenu(base, boton, boton::show, boton::hide);
        }

        private void fotosDeMenu(String base, Node boton, Runnable abrir, Runnable cerrar) throws Exception {
            for (var medida : MEDIDAS) {
                for (var modo : Theme.Mode.values()) {
                    FxTest.onFx(() -> {
                        preparar(medida, modo);
                        abrir.run();
                        return null;
                    });
                    Thread.sleep(400);
                    var fondo = FxTest.onFx(this::instantanea);
                    var img = FxTest.onFx(() -> {
                        for (var w : Window.getWindows()) {
                            if (w instanceof ContextMenu c && c.isShowing()) {
                                var fondoVacio = new SnapshotParameters();
                                fondoVacio.setFill(Color.TRANSPARENT);
                                var hoja = c.getScene().getRoot().snapshot(fondoVacio, null);
                                var b = boton.localToScene(boton.getBoundsInLocal());
                                pegar(fondo, hoja, (int) Math.max(0, b.getMaxX() - hoja.getWidth()), (int) Math.min(b.getMaxY(), fondo.getHeight() - hoja.getHeight()));
                            }
                        }
                        cerrar.run();
                        return fondo;
                    });
                    escribir(base + sufijo(medida, modo), img);
                }
            }
        }

        /** Un menú que sale de un botón normal (exportar, reporte, capturar elección). */
        private void menuDeBoton(String base, String id, String texto) throws Exception {
            abrir(id);
            var boton = FxTest.onFx(() -> conMenu(texto).orElse(null));
            if (boton == null) {
                faltan.add(base);
                return;
            }
            fotosDeMenu(base, boton, boton::fire, () -> boton.getContextMenu().hide());
        }

        private Optional<Button> conMenu(String texto) {
            return nodos(ventana.getScene().getRoot(), Button.class).stream()
                    .filter(b -> visible(b) && !b.isDisabled() && b.getContextMenu() != null)
                    .filter(b -> texto.equals(b.getText()) || texto.equals(b.getAccessibleText())).findFirst();
        }

        private void pulsar(java.util.function.Supplier<Optional<Runnable>> como) throws Exception {
            FxTest.onFx(como::get).ifPresent(Platform::runLater);
            Thread.sleep(LECTURA_MS);
        }

        private void aceptarModal() throws Exception {
            esperar(() -> modal() != null);
            FxTest.onFx(() -> {
                Platform.runLater(((ButtonBase) modal().lookup(".accion-principal"))::fire);
                return null;
            });
            Thread.sleep(LECTURA_MS);
        }

        private boolean accionar(String base, java.util.function.Supplier<Optional<Runnable>> como) throws Exception {
            var accion = FxTest.onFx(como::get);
            if (accion.isEmpty()) {
                faltan.add(base);
                return false;
            }
            Platform.runLater(accion.get()); // un modal no regresa hasta cerrarse: no se espera
            return true;
        }

        private void cerrarModales() throws Exception {
            for (int i = 0; i < 3; i++) {
                boolean abierto = FxTest.onFx(() -> {
                    var m = modal();
                    if (m != null) {
                        Platform.runLater(() -> Event.fireEvent(m, new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                                KeyCode.ESCAPE, false, false, false, false)));
                    }
                    return m != null;
                });
                if (!abierto) {
                    return;
                }
                Thread.sleep(300);
            }
        }

        // ------------------------------------------------------------------ ventana

        private void mostrar(String id) {
            var node = screens.show(id);
            Nav.apply(barra, id);
            App.barra(barra, id, flow.funcionId(), rig.funciones, delEvento);
            App.conexion(barra, peleas.findActive(), setup.direccion());
            node.getStyleClass().add("screen");
            if (node instanceof Region r) {
                r.setMaxWidth(COLUMNA);
            }
            var pagina = new VBox(node);
            pagina.getStyleClass().add("content");
            pagina.setAlignment(javafx.geometry.Pos.TOP_CENTER);
            var scroll = new ScrollPane(pagina);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            contenido.getChildren().setAll(scroll);
        }

        private String activa() {
            return peleas.findActive().map(p -> p.id()).orElse(null);
        }

        private Parent modal() {
            return nodos(ventana.getScene().getRoot(), Parent.class).stream()
                    .filter(n -> n.getStyleClass().contains("modal")).reduce((a, b) -> b).orElse(null);
        }

        private Optional<Runnable> boton(String texto) {
            return boton(texto::equals);
        }

        private Optional<Runnable> boton(Predicate<String> texto) {
            return nodos(ventana.getScene().getRoot(), ButtonBase.class).stream()
                    .filter(b -> !(b instanceof MenuButton) && !b.isDisabled() && visible(b))
                    .filter(b -> b.getText() != null && texto.test(b.getText().strip())
                            || b.getAccessibleText() != null && texto.test(b.getAccessibleText()))
                    .findFirst().map(b -> b::fire);
        }

        /** La primera opción habilitada con ese texto en los menús ⋯ de la pantalla. */
        private Optional<Runnable> opcion(String texto) {
            return nodos(ventana.getScene().getRoot(), MenuButton.class).stream().filter(Sondeo::visible)
                    .flatMap(m -> m.getItems().stream())
                    .filter(i -> texto.equals(i.getText()) && !i.isDisable())
                    .findFirst().map((MenuItem i) -> i::fire);
        }

        private static boolean visible(Node n) {
            for (Node p = n; p != null; p = p.getParent()) {
                if (!p.isVisible()) {
                    return false;
                }
            }
            return true;
        }

        private static <N> List<N> nodos(Node raiz, Class<N> tipo) {
            var lista = new ArrayList<N>();
            if (tipo.isInstance(raiz)) {
                lista.add(tipo.cast(raiz));
            }
            if (raiz instanceof ScrollPane s && s.getContent() != null && s.getChildrenUnmodifiable().isEmpty()) {
                lista.addAll(nodos(s.getContent(), tipo)); // todavía sin skin
            } else if (raiz instanceof Parent p) {
                p.getChildrenUnmodifiable().forEach(h -> lista.addAll(nodos(h, tipo)));
            }
            return lista;
        }

        /** Llena un formulario con lo primero que ofrece cada campo habilitado. */
        private static void elegirTodo(Parent raiz) {
            for (var combo : nodos(raiz, ComboBox.class)) {
                if (!combo.isDisabled()) {
                    combo.getSelectionModel().selectFirst();
                }
            }
            for (var campo : nodos(raiz, TextInputControl.class)) {
                if (!campo.isDisabled() && campo.isEditable()) {
                    campo.setText("Motivo ficticio");
                }
            }
        }

        private static boolean esperar(java.util.concurrent.Callable<Boolean> listo) throws Exception {
            long fin = System.currentTimeMillis() + LIMITE_MS;
            while (System.currentTimeMillis() < fin) {
                if (FxTest.onFx(listo)) {
                    return true;
                }
                Thread.sleep(60);
            }
            return false;
        }

        // ------------------------------------------------------------------ fotos

        private void preparar(int[] medida, Theme.Mode modo) {
            if (Theme.mode() != modo) {
                Theme.toggle();
            }
            ventana.setWidth(medida[0]);
            ventana.setHeight(medida[1]);
        }

        private static String sufijo(int[] medida, Theme.Mode modo) {
            return "-" + medida[0] + (modo == Theme.Mode.LIGHT ? "-claro.png" : "-oscuro.png");
        }

        private void fotos(String base) throws Exception {
            for (var medida : MEDIDAS) {
                for (var modo : Theme.Mode.values()) {
                    FxTest.onFx(() -> {
                        preparar(medida, modo);
                        return null;
                    });
                    Thread.sleep(300);
                    escribir(base + sufijo(medida, modo), FxTest.onFx(this::instantanea));
                }
            }
        }

        private WritableImage instantanea() {
            var escena = ventana.getScene();
            escena.getRoot().applyCss();
            escena.getRoot().layout();
            escena.snapshot(null); // el primer dibujo tras cambiar de tema sale a medias
            return escena.snapshot(null);
        }

        private static void pegar(WritableImage fondo, WritableImage hoja, int x0, int y0) {
            for (int y = 0; y < hoja.getHeight(); y++) {
                for (int x = 0; x < hoja.getWidth(); x++) {
                    int px = x0 + x;
                    int py = y0 + y;
                    if (px >= 0 && py >= 0 && px < fondo.getWidth() && py < fondo.getHeight()) {
                        var c = hoja.getPixelReader().getColor(x, y);
                        var debajo = fondo.getPixelReader().getColor(px, py);
                        fondo.getPixelWriter().setColor(px, py, debajo.interpolate(
                                Color.color(c.getRed(), c.getGreen(), c.getBlue()), c.getOpacity()));
                    }
                }
            }
        }

        private void escribir(String nombre, WritableImage img) throws IOException {
            int w = (int) img.getWidth();
            int h = (int) img.getHeight();
            var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                }
            }
            ImageIO.write(buf, "png", out.resolve(nombre).toFile());
        }

        /** Catorce filas inventadas: ocho en Varonil SUB 17 60 kg, cuatro en Femenil SUB 15 54 kg y dos sueltas. */
        private static List<FilaConcentrado> filas() {
            var clubes = List.of("Club Norte", "Club Sur", "Club Este", "Club Oeste");
            var filas = new ArrayList<FilaConcentrado>();
            var varones = List.of("Luis", "Mario", "Nico", "Oscar", "Pablo", "Raúl", "Sergio", "Tomás");
            for (int i = 0; i < varones.size(); i++) {
                filas.add(FilaConcentrado.cruda(3 + i, varones.get(i) + " Ficticio", clubes.get(i % 4), "Varonil",
                        "SUB 17", "60"));
            }
            var mujeres = List.of("Berta", "Elena", "Carla", "Dora");
            for (int i = 0; i < mujeres.size(); i++) {
                filas.add(FilaConcentrado.cruda(11 + i, mujeres.get(i) + " Ficticia", clubes.get(i), "Femenil",
                        "SUB 15", "54"));
            }
            filas.add(FilaConcentrado.cruda(15, "Hugo Ficticio", "Club Norte", "Varonil", "SUB 17", "64"));
            filas.add(FilaConcentrado.cruda(16, "Iván Ficticio", "Club Sur", "Varonil", "SUB 17", "ochenta"));
            return filas;
        }
    }
}
