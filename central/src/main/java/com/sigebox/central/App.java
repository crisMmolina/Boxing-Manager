package com.sigebox.central;

import com.sigebox.central.db.Database;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.Pelea;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.Respaldo;
import com.sigebox.central.db.RecoveryService;
import com.sigebox.central.export.ExportService;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeServer;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.ElegirPelea;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.help.HelpPanel;
import com.sigebox.central.ui.inicio.InicioQuery;
import com.sigebox.central.ui.inicio.InicioScreen;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.inicio.RespaldoAccion;
import com.sigebox.central.ui.log.LogQuery;
import com.sigebox.central.ui.log.LogScreen;
import com.sigebox.central.ui.result.ReporteDelEvento;
import com.sigebox.central.ui.result.ResultStepScreen;
import com.sigebox.central.ui.rounds.RoundShortcuts;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.setup.SetupScreen;
import com.sigebox.central.ui.splash.Splash;
import com.sigebox.central.ui.torneo.ConcentradoScreen;
import com.sigebox.central.ui.torneo.LlaveScreen;
import com.sigebox.central.ui.torneo.SesionesScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.terms.TermsGate;
import com.sigebox.central.ui.terms.TermsScreen;
import com.sigebox.central.ui.theme.Logo;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.theme.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Punto de entrada de la central. {@code App} no extiende {@link Application} a propósito: con
 * JavaFX en el classpath (jpackage, installDist) el lanzador de Java exige que la clase main no
 * sea una {@code Application}; por eso la ventana vive en {@link Window}.
 */
public final class App {

    public static final String TITLE = "Box Central";

    /** El paso "Jueces" muestra la misma pantalla de preparar la pelea (DESIGN v4 §7). */
    static final String JUECES = Nav.JUECES;

    private App() {
    }

    public static void main(String[] args) {
        Application.launch(Window.class, args);
    }

    /**
     * Candado de «Restaurar respaldo» (DSK-134). Orden vigente (DSK-132, {@code CombateService.cambiarPelea}):
     * combates → hub (la puerta de {@link FightService}) → FightService → TorneoService → base. Después de reemplazar, las
     * peleas de la base anterior se sueltan aquí, con el hub tomado: ningún teléfono queda aprobado contra una pelea que
     * ya no existe. Se sueltan teléfonos y códigos solo si la base cambió (la restauración salió bien) o si la vuelta atrás
     * no se pudo comprobar, porque entonces no se sabe qué base quedó. Un rechazo antes de copiar (pelea abierta, base
     * ocupada, copia previa fallida) o una vuelta atrás comprobada no toca teléfonos ni códigos.
     */
    static Respaldo.Candado candadoRestauracion(Database db, JudgeHub hub, CombateService combates,
            FightService fights, TorneoService torneo, SeatTokens tokens) {
        return trabajo -> {
            synchronized (combates) {
                hub.exclusivo(() -> {
                    synchronized (fights) {
                        synchronized (torneo) {
                            var anteriores = idsDePeleas(db);
                            RuntimeException error = null;
                            boolean soltar;
                            try {
                                trabajo.run();
                                soltar = true;
                            } catch (RuntimeException e) {
                                error = e;
                                soltar = Respaldo.esVueltaSinComprobar(e);
                            }
                            if (soltar) {
                                try {
                                    try {
                                        soltarPeleas(anteriores, tokens, hub);
                                    } finally {
                                        hub.soltarTodo(); // también los que no tienen lugar (DSK-151)
                                    }
                                } catch (RuntimeException e) {
                                    if (error == null) {
                                        error = e;
                                    } else {
                                        error.addSuppressed(e);
                                    }
                                }
                            }
                            if (error != null) {
                                throw error;
                            }
                        }
                    }
                    return null;
                });
            }
        };
    }

    /** Suelta cada pelea por separado: si una falla, las demás se sueltan igual y el primer error se relanza. */
    static void soltarPeleas(List<String> ids, SeatTokens tokens, JudgeHub hub) {
        RuntimeException error = null;
        for (var id : ids) {
            try {
                tokens.forget(id);
            } catch (RuntimeException e) {
                error = error == null ? e : error;
            }
            try {
                hub.peleaCambiada(id, 0, false);
            } catch (RuntimeException e) {
                if (error == null) {
                    error = e;
                } else {
                    error.addSuppressed(e);
                }
            }
        }
        if (error != null) {
            throw error;
        }
    }

    /** Los ids de todas las peleas de la base: las que hay que soltar en los teléfonos y tokens tras restaurar. */
    static List<String> idsDePeleas(Database db) {
        return db.inTransaction(c -> {
            var ids = new ArrayList<String>();
            try (var st = c.createStatement(); var rs = st.executeQuery("SELECT id FROM fight")) {
                while (rs.next()) {
                    ids.add(rs.getString(1));
                }
            }
            return ids;
        });
    }

    /**
     * Funciones con cartelera. Al iniciar la siguiente pelea, el servicio copia los lugares aprobados y
     * después {@link JudgeHub#nextFight} avisa a cada teléfono (ADR 0002); sin este enlace los teléfonos
     * se quedarían en la pelea cerrada. Bajar los jueces de la pelea en Jueces pasa por el candado del hub, para que
     * ningún {@code JOIN} caiga en un lugar que se está quitando (DSK-040).
     */
    public static FuncionService funciones(Database db, FightService fights, JudgeHub hub) {
        fights.puerta(hub);
        var funciones = new FuncionService(db, fights);
        funciones.alSiguiente(hub::nextFight);
        return funciones;
    }

    /**
     * En vivo tal como lo usa el operador: rounds, «Terminar pelea», el estado de cada teléfono y la tarjeta
     * Descuentos (ADR 0005). La ventana registra la pantalla solo por aquí: de DSK-031 a DSK-065 la tarjeta existió
     * con sus pruebas, pero la app nunca la mostró porque este registro no pasaba el servicio de descuentos.
     */
    public static void enVivo(Screens<Node> screens, Database db, JudgeHub hub, RoundService rounds,
            Supplier<String> fightId, Runnable onFinish, TerminarEnVivo terminar) {
        enVivo(screens, db, hub, rounds, fightId, onFinish, terminar, id -> Optional.empty());
    }

    /** DSK-131: con «Iniciar pelea N» y «Escoger otra pelea» cuando no hay pelea activa (ver {@link RoundsScreen.Proxima}). */
    public static void enVivo(Screens<Node> screens, Database db, JudgeHub hub, RoundService rounds,
            Supplier<String> fightId, Runnable onFinish, TerminarEnVivo terminar,
            Function<String, Optional<Integer>> numeroDePelea, RoundsScreen.Proxima proxima) {
        var descuentos = new DescuentoService(db, LiveRefresh.EVENTS, System::currentTimeMillis);
        RoundsScreen.register(screens, rounds, descuentos, fightId, onFinish, terminar, hub.presencias(),
                numeroDePelea, proxima);
    }

    /** DSK-104: con {@code numeroDePelea} (PELEA N de Sesiones, como en Jueces) el encabezado dice «En vivo · Pelea N». */
    public static void enVivo(Screens<Node> screens, Database db, JudgeHub hub, RoundService rounds,
            Supplier<String> fightId, Runnable onFinish, TerminarEnVivo terminar,
            Function<String, Optional<Integer>> numeroDePelea) {
        var descuentos = new DescuentoService(db, LiveRefresh.EVENTS, System::currentTimeMillis);
        RoundsScreen.register(screens, rounds, descuentos, fightId, onFinish, terminar, hub.presencias(),
                numeroDePelea);
    }

    /**
     * Lo que la barra lateral dice del evento al cambiar de pantalla: su nombre, «N de M» de las peleas del evento y
     * los ✓. La ventana lo pone solo por aquí; sin evento no hay avance.
     */
    public static void barra(SideNav bar, String id, Optional<String> evento, FuncionService service,
            PeleasDelEvento peleas) {
        if (evento.isPresent()) {
            Nav.showProgress(bar, peleas, evento.get(), service.funcion(evento.get()).nombre());
        } else {
            bar.showProgress(null, 0, 0);
        }
        Nav.markDone(bar, id);
    }

    /**
     * El chip de conexión de la barra (DSK-100, v7 §5.2): la pelea activa, cuántos jueces se esperan y la dirección que se
     * da a los jueces. Los conectados salen del hub en memoria; esto solo se lee al cambiar de pantalla.
     */
    public static void conexion(SideNav bar, Optional<Pelea> activa, String direccion) {
        bar.showConexion(activa.map(Pelea::id).orElse(null), activa.map(Pelea::jueces).orElse(0), direccion);
    }

    /**
     * El reporte del evento tal como lo usa la ventana (spec 012 §F): con las peleas del torneo. Sin este enlace lee
     * solo la cartelera a mano y un torneo sale como «El evento no tiene peleas» (DSK-111).
     */
    public static ReporteDelEvento reporteDelEvento(ReporteDelEvento reporte, PeleasDelEvento peleas,
            CombateService combates, TorneoService torneo) {
        return reporte.conTorneo(peleas, combates, torneo);
    }

    /** Pantalla después de la carga: los términos si no están aceptados; si no, Inicio. */
    static String firstScreen(TermsGate gate) {
        return gate.firstScreen(InicioScreen.ID);
    }

    /** Ancho máximo de la columna centrada (DESIGN v3 §7). */
    static final double COLUMN_WIDTH = 1100;

    /** Ventana principal: barra de pasos arriba y la pantalla activa al centro. */
    public static final class Window extends Application {

        private volatile Database db;
        private volatile JudgeHub hub;
        private volatile JudgeServer server;

        /** Lo que deja la carga; {@code serverError} si la conexión local no arrancó (la app sigue). */
        private record Loaded(SeatTokens tokens, String serverError) {}

        @Override
        public void start(Stage stage) {
            // Restos de restauraciones que no terminaron (traen datos de menores): se quitan al arrancar, sin impedirlo.
            Respaldo.barrerRestosTemporales(java.nio.file.Path.of(System.getProperty("java.io.tmpdir")),
                    java.time.Instant.now());
            Respaldo.barrerRespaldosAMedias(Database.defaultDir(), java.time.Instant.now());
            Theme.loadFonts();
            Theme.followSystem();
            var scene = new Scene(new StackPane(), 1280, 800);
            Theme.apply(scene);
            stage.setTitle(TITLE);
            stage.getIcons().setAll(Logo.iconos());
            stage.setMinWidth(1100);
            stage.setMinHeight(700);
            stage.setScene(scene);
            // Pantalla de carga (DESIGN v4 §5.1) mientras la base migra y se reconstruye la pelea activa.
            var splash = new Splash<Loaded>(this::load, loaded -> main(scene, loaded));
            scene.setRoot(splash);
            stage.show();
            splash.start();
        }

        /** Fuera del hilo de JavaFX: abre y migra la base, reconstruye la pelea activa y arranca el servidor. */
        private Loaded load() {
            stop(); // un reintento empieza limpio
            db = Database.openDefault();
            new RecoveryService(db).load();
            var tokens = new SeatTokens(); // uno solo: lo emite la pantalla de pelea y lo valida el servidor
            hub = new JudgeHub(db, tokens, LiveRefresh.EVENTS);
            String serverError = null;
            try {
                server = JudgeServer.start(hub, JudgeServer.DEFAULT_PORT);
            } catch (RuntimeException e) {
                serverError = "No se pudo iniciar la conexión local. Revisa que la computadora esté en la red "
                        + "del evento.";
            }
            return new Loaded(tokens, serverError);
        }

        /** Arma la ventana principal en la misma escena (el tema y los atajos viven en ella). */
        private void main(Scene scene, Loaded loaded) {
            var peleas = new PeleaRepository(db);
            Supplier<String> fightId = () -> peleas.findActive().map(p -> p.id()).orElse(null);
            var gate = new TermsGate(db);

            var content = new StackPane();
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            var screens = new Screens<Node>();
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, id -> show(screens, root, content, id));
            bar.conexion(hub.presencias()); // DSK-100: el chip de conexión lee el hub, nunca la base de datos
            root.setLeft(bar);
            root.setCenter(content);

            TermsScreen.register(screens, gate, () -> show(screens, root, content, InicioScreen.ID));
            var fights = new FightService(db, loaded.tokens());
            var service = funciones(db, fights, hub);
            var flow = new FuncionFlow(service, new FuncionQuery(db));
            var setup = new SetupScreen(fights, hub, JudgeServer.DEFAULT_PORT,
                    () -> show(screens, root, content, RoundsScreen.ID));
            setup.alEvento(() -> show(screens, root, content, FuncionScreen.ID)); // spec 005: Jueces sin pelea
            setup.register(screens, SetupScreen.ID, "Pelea");
            setup.register(screens, JUECES, "Jueces");
            // DSK-064: el panel de ayuda dice arriba la dirección para los jueces y cuántos están conectados.
            HelpPanel.estado(() -> peleas.findActive()
                    .map(p -> new HelpPanel.Estado(setup.direccion(), hub.connectedSeats(p.id()).size(), p.jueces()))
                    .orElseGet(() -> new HelpPanel.Estado(setup.direccion(), 0, 0)));
            var results = ResultService.forHub(db, hub);
            var export = new ExportService();
            // Spec 005: terminar en En vivo cierra la pelea y lleva a Resultado, que sigue mostrando la recién cerrada
            // aunque ya no sea la activa (DSK-126).
            var ultima = new ResultStepScreen.UltimaCerrada(flow::funcionId);
            var terminar = new TerminarEnVivo(TerminationService.forHub(db, hub), results, TerminarEnVivo.DIALOGS,
                    ultima.alTerminar(() -> show(screens, root, content, ResultStepScreen.ID)));
            var rounds = RoundService.forHub(db, hub);
            var torneo = new TorneoQuery(db, flow::funcionId);
            // DSK-084: las descargas de la llave y el avance usan el mismo servicio de combates que Sesiones.
            var combates = new CombateService(db, torneo.torneo(), fights, results);
            torneo.conCombates(combates);
            // DSK-089: un solo camino para pelear en vivo; los jueces siguen su división (spec 012 §B).
            combates.alSiguiente(hub::nextFight);
            combates.alTerminarDivision(hub::divisionTerminada);
            // DSK-082: Sesiones, la ronda de todo el evento; «Pelear en vivo» lleva a Jueces con la pelea creada.
            var sesiones = new SesionService(db, torneo.torneo(), combates);
            var delEvento = new PeleasDelEvento(db, torneo.torneo(), combates, sesiones, service);
            flow.conTorneo(delEvento, combates);
            // DSK-131: escoger otra pelea desde Evento, En vivo y Resultado; la pelea escogida lleva a Jueces.
            var eleccion = new ElegirPelea(flow, LiveRefresh.BACKGROUND, Platform::runLater, ElegirPelea.DIALOGS);
            Consumer<Consumer<String>> escoger = aviso -> eleccion.abrir(aviso, () -> show(screens, root, content, JUECES));
            Consumer<Consumer<String>> iniciarSiguiente = aviso -> {
                try {
                    flow.start();
                    show(screens, root, content, JUECES);
                } catch (RuntimeException ex) {
                    aviso.accept(ex.getMessage());
                }
            };
            setup.alNumeroDePelea(delEvento::numero); // DSK-103: «PASO 2 DE 4 · PELEA N» con el número de Sesiones
            // DSK-104: En vivo dice «En vivo · Pelea N» con el mismo número (se registra aquí, con delEvento ya creado).
            // DSK-132: antes del primer round, Jueces y En vivo ofrecen «Cambiar pelea»; la nueva también lleva a Jueces.
            var cambio = new ElegirPelea.Cambio(flow::puedeCambiar, (actual, aviso) -> eleccion.cambiar(actual, aviso,
                    () -> show(screens, root, content, JUECES)));
            setup.alCambiarPelea(cambio);
            var proxima = new RoundsScreen.Proxima(flow::siguientePelea, iniciarSiguiente, escoger, cambio);
            enVivo(screens, db, hub, rounds, fightId, () -> show(screens, root, content, ResultStepScreen.ID),
                    terminar, delEvento::numero, proxima);
            // DSK-070: el reporte del evento es la exportación principal, en Evento y en Resultado.
            var reporte = reporteDelEvento(new ReporteDelEvento(service, results::sheet, export, flow::funcionId),
                    delEvento, combates, torneo.torneo());
            // DSK-092: Evento es la puerta del torneo (spec 012 §E): concentrado, divisiones, sesión y siguiente pelea.
            FuncionScreen.register(screens, flow, () -> show(screens, root, content, JUECES), reporte, torneo,
                    id -> show(screens, root, content, id), escoger);
            // DSK-091: Resultado sigue con la siguiente pelea del evento (spec 012 §D); un evento anterior, con su cartelera.
            ResultStepScreen.register(screens, results, export, fightId, flow, () -> {
                        flow.start();
                        show(screens, root, content, JUECES);
                    }, () -> show(screens, root, content, SesionesScreen.ID),
                    () -> show(screens, root, content, FuncionScreen.ID), ultima, escoger, reporte);
            LogScreen.register(screens, new LogQuery(db));
            ConcentradoScreen.register(screens, torneo, id -> show(screens, root, content, id));
            // DSK-086: la Llave de una división se abre desde Divisiones (clic en la fila o ⋯ › «Ver llave»).
            // DSK-098: su «Pelear en vivo» usa el mismo servicio de combates y lleva a Jueces, igual que Sesiones.
            LlaveScreen.register(screens, torneo, db, id -> show(screens, root, content, id), TorneoQuery.DIALOGOS,
                    combates);
            // DSK-094: Inicio dice «N de M peleas» de cada evento con las peleas del evento.
            // DSK-128: abrir otro evento espera a que cierre la pelea activa, sea de un evento o suelta.
            // DSK-133: «Guardar respaldo» copia la base en uso con VACUUM INTO, sin frenar una pelea en vivo.
            // DSK-134: «Restaurar respaldo» con el orden de candados vigente (DSK-132). Lo que hace hub y tokens va dentro
            // del candado; al hilo de JavaFX solo le toca redibujar, sin candados tomados.
            Runnable alRestaurar = () -> {
                setup.olvidarCodigos(); // DSK-151: los de la base anterior ya no sirven
                ultima.olvidar(); // ni la última pelea cerrada, que puede no estar en el respaldo
                show(screens, root, content, InicioScreen.ID);
            };
            InicioScreen.register(screens, new InicioQuery(db, service, delEvento), service,
                    id -> show(screens, root, content, id), () -> peleas.findActive().isPresent(),
                    new RespaldoAccion(db.file(), RespaldoAccion.DIALOGOS).restaurando(db,
                            candadoRestauracion(db, hub, combates, fights, torneo.torneo(), loaded.tokens()),
                            alRestaurar));
            SesionesScreen.register(screens, torneo, sesiones, id -> show(screens, root, content, id),
                    SesionesScreen.acciones(() -> show(screens, root, content, JUECES)));
            var current = new String[1];
            Runnable chip = () -> {
                try {
                    conexion(bar, peleas.findActive(), setup.direccion());
                } catch (RuntimeException e) {
                    bar.showConexion(null, 0, ""); // el chip nunca tumba la navegación
                }
            };
            screens.onChange(s -> {
                current[0] = s.id();
                Nav.apply(bar, s.id()); // spec 005: Inicio sin barra del evento
                bar.setDisable(TermsScreen.ID.equals(s.id()));
                refreshNav(bar, s.id(), flow, service, delEvento, rounds, fightId);
                chip.run();
            });
            setup.alCambiarDireccion(chip); // DSK-154: con Jueces abierta, la barra dice la misma IP

            show(screens, root, content, firstScreen(gate));
            scene.setRoot(root);

            // Ctrl+Enter (DESIGN §7): en el tablero abre el round; en otra pantalla lleva al tablero. Cerrar el
            // round pide Ctrl+Mayús+Enter (DSK-056).
            RoundShortcuts.install(scene, () -> RoundsScreen.ID.equals(current[0]) ? content : null,
                    () -> show(screens, root, content, RoundsScreen.ID), () -> System.nanoTime() / 1_000_000);
            if (loaded.serverError() != null) {
                var msg = loaded.serverError();
                Platform.runLater(() -> Ui.toast(content, msg));
            }
        }

        /** Spec 006: avance del evento ("2 de 5"), pasos hechos con ✓ y punto en vivo si hay un round abierto. */
        private static void refreshNav(SideNav bar, String id, FuncionFlow flow, FuncionService service,
                PeleasDelEvento delEvento, RoundService rounds, Supplier<String> fightId) {
            try {
                barra(bar, id, flow.funcionId(), service, delEvento);
                var fight = fightId.get();
                bar.setLive(fight != null
                        && rounds.live(fight).rows().stream().anyMatch(r -> r.estado() == EstadoRound.ABIERTO));
            } catch (RuntimeException e) {
                bar.showProgress(null, 0, 0); // la barra nunca tumba la navegación
            }
        }

        private static void show(Screens<Node> screens, BorderPane root, StackPane content, String id) {
            var node = screens.show(id);
            // Columna centrada de hasta 1100 px, alineada arriba y con desplazamiento si no cabe.
            node.getStyleClass().add("screen");
            if (node instanceof javafx.scene.layout.Region r) {
                r.setMaxWidth(COLUMN_WIDTH);
            }
            var page = new VBox(node);
            page.getStyleClass().add("content");
            page.setAlignment(javafx.geometry.Pos.TOP_CENTER);
            var scroll = new javafx.scene.control.ScrollPane(page);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
            Nav.swap(content, scroll);
        }

        @Override
        public void stop() {
            // DSK-133: una copia en curso termina antes de cerrar la base, con un límite de 30 s; sin copia no espera.
            RespaldoAccion.esperarCopiaEnCurso(java.time.Duration.ofSeconds(30));
            if (server != null) {
                server.close();
                server = null;
            }
            if (hub != null) {
                hub.close();
                hub = null;
            }
            if (db != null) {
                db.close();
                db = null;
            }
        }
    }
}
