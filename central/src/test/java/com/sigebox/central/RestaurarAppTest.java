package com.sigebox.central;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DbException;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.Respaldo;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.inicio.InicioQuery;
import com.sigebox.central.ui.inicio.InicioScreen;
import com.sigebox.central.ui.inicio.RespaldoAccion;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.FilaConcentrado;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.geometry.Pos;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-134 en la app: el candado de «Restaurar respaldo» con los servicios y el hub reales. Sigue el orden vigente de
 * DSK-132 (combates → hub → peleas → torneo → base) y no se bloquea con un cambio de pelea ni con un mensaje de
 * teléfono. Datos inventados; carpetas temporales.
 */
class RestaurarAppTest {

    private static final String EVENTO = "ev-restaurar-app";
    private static final int ROUNDS = 2;
    private static final long ESPERA_S = 30;

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Ezra Ficticio Cinco", "Club Norte", "Varonil", "SUB 17", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 17", "60"));

    @TempDir
    Path dir;

    private final SeatTokens tokens = new SeatTokens();
    private Database db;
    private JudgeHub hub;
    private FightService fights;
    private TorneoService torneo;
    private CombateService combates;

    @BeforeEach
    void arrancar() {
        db = Database.open(dir.resolve("sigebox.db"));
        hub = new JudgeHub(db, tokens, new ServerEvents() { });
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", ROUNDS, 3));
        torneo = new TorneoService(db);
        torneo.revisar(EVENTO, FILAS);
        torneo.confirmar(EVENTO);
        torneo.divisiones(EVENTO).forEach(d -> torneo.sortear(EVENTO, d.id()));
        fights = new FightService(db, tokens);
        fights.puerta(hub);
        var results = ResultService.forHub(db, hub);
        combates = new CombateService(db, torneo, fights, results);
        combates.alSiguiente(hub::nextFight);
        combates.alTerminarDivision(hub::divisionTerminada);
    }

    @AfterEach
    void cerrar() {
        hub.close();
        db.close();
    }

    /**
     * Restaurar, un cambio de pelea y un mensaje de teléfono a la vez. Si el orden de candados fuera otro, esta prueba
     * se colgaría: cada espera tiene tope y, con el hub tomado, el mensaje debe poder entrar.
     */
    @Test
    void restaurarConUnCambioDePeleaYUnMensajeNoSeBloquean() throws Exception {
        var vieja = combates.pelearEnVivo(EVENTO, combate(4, 1));
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1");
        var candado = App.candadoRestauracion(db, hub, combates, fights, torneo, tokens);
        var pool = Executors.newFixedThreadPool(3);
        var barrera = new CyclicBarrier(3);
        try (var r = Respaldo.preparar(respaldo, db.file())) {
            var cambio = pool.submit(() -> {
                barrera.await(ESPERA_S, TimeUnit.SECONDS);
                return combates.cambiarPelea(EVENTO, vieja.id(), combate(4, 2));
            });
            var mensaje = pool.submit(() -> {
                barrera.await(ESPERA_S, TimeUnit.SECONDS);
                hub.onMessage("conexion-ajena", "{\"type\":\"HELLO\"}");
                return null;
            });
            var restauracion = pool.submit(() -> {
                barrera.await(ESPERA_S, TimeUnit.SECONDS);
                try {
                    Respaldo.restaurar(r, db, candado);
                    return "restaurada";
                } catch (DbException e) {
                    return e.getMessage();
                }
            });
            cambio.get(ESPERA_S, TimeUnit.SECONDS);
            mensaje.get(ESPERA_S, TimeUnit.SECONDS);
            var resultado = restauracion.get(ESPERA_S, TimeUnit.SECONDS);
            // Con la pelea «vieja» abierta, la restauración se rechaza; lo que se fija aquí es que nadie se bloquea.
            assertTrue(resultado.equals("restaurada") || resultado.contains("pelea sin cerrar"), resultado);
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * Tras restaurar, un código de la base anterior ya no sirve: el candado suelta los tokens de cada pelea de la base
     * anterior, y el hub no conserva conexiones de esas peleas.
     */
    @Test
    void trasRestaurarLosCodigosDeLaBaseAnteriorYaNoSirven() throws Exception {
        var pelea = fights.create("Rojo de prueba", "Azul de prueba", ROUNDS, 3);
        var codigo = tokens.issueInvitation(pelea.id(), 1).code();
        db.inTransaction(c -> {
            try (var ps = c.prepareStatement("UPDATE fight SET state = 'CERRADA' WHERE id = ?")) {
                ps.setString(1, pelea.id());
                ps.executeUpdate();
            }
            return null;
        });
        assertTrue(tokens.lookup(codigo).isPresent(), "antes de restaurar el código sirve");
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2");
        try (var r = Respaldo.preparar(respaldo, db.file())) {
            Respaldo.restaurar(r, db, App.candadoRestauracion(db, hub, combates, fights, torneo, tokens));
        }
        assertTrue(tokens.lookup(codigo).isEmpty(), "el código de la base anterior ya no sirve");
        assertTrue(hub.connectedSeats(pelea.id()).isEmpty(), "ningún teléfono queda conectado a la pelea anterior");
        var funciones = new FuncionRepository(db);
        assertTrue(funciones.find("ev-1").isPresent() && funciones.find("ev-2").isPresent(),
                "la base restaurada trae los eventos del respaldo");
        assertTrue(funciones.find(EVENTO).isEmpty(), "el evento de la base anterior ya no está");
    }

    @BeforeAll
    static void arrancarFx() throws Exception {
        FxTest.start();
    }

    /** Un diálogo de prueba: responde lo que se le diga y guarda los textos que la app le pasa. */
    private static final class Dialogo implements RespaldoAccion.Dialogos {
        private final Path elegido;
        private final boolean confirma;
        final List<String> textos = new ArrayList<>();
        final CountDownLatch preguntado = new CountDownLatch(1);
        final java.util.concurrent.atomic.AtomicInteger preguntas = new java.util.concurrent.atomic.AtomicInteger();

        Dialogo(Path elegido, boolean confirma) {
            this.elegido = elegido;
            this.confirma = confirma;
        }

        @Override
        public boolean confirmar(String titulo, String texto, String accion) {
            return false;
        }

        @Override
        public Optional<Path> destino(Window owner, String nombre) {
            return Optional.empty();
        }

        @Override
        public Optional<Path> origen(Window owner) {
            return Optional.of(elegido);
        }

        @Override
        public boolean confirmarPeligroso(String titulo, String texto, String accion, String cancelar) {
            textos.addAll(List.of(titulo, texto, accion, cancelar));
            preguntas.incrementAndGet();
            preguntado.countDown();
            return confirma;
        }
    }

    /** Ciclo de restauración desde la pantalla: elegir, confirmar o no, y esperar el mensaje final en JavaFX. */
    private Button botonDeRestaurar(RespaldoAccion accion, Runnable alTerminar) throws Exception {
        return FxTest.onFx(() -> {
            var boton = accion.restaurarBoton();
            accion.restaurando(db, trabajo -> trabajo.run(), alTerminar);
            return boton;
        });
    }

    private static String textoDe(Label etiqueta) throws Exception {
        var holder = new AtomicReference<String>();
        FxTest.onFx(() -> {
            holder.set(etiqueta.getText());
            return null;
        });
        return holder.get();
    }

    /** Espera a que la etiqueta muestre el fragmento; un tope de tiempo, sin dormir a ciegas. */
    private static void esperarTexto(Label etiqueta, String fragmento) throws Exception {
        var listo = new CountDownLatch(1);
        FxTest.onFx(() -> {
            if (etiqueta.getText() != null && etiqueta.getText().contains(fragmento)) {
                listo.countDown();
            }
            etiqueta.textProperty().addListener((obs, viejo, nuevo) -> {
                if (nuevo != null && nuevo.contains(fragmento)) {
                    listo.countDown();
                }
            });
            return null;
        });
        assertTrue(listo.await(ESPERA_S, TimeUnit.SECONDS), "esperaba «" + fragmento + "» y quedó: " + textoDe(etiqueta));
    }

    private long eventos(Database base) {
        return base.inTransaction(c -> {
            try (var st = c.createStatement(); var rs = st.executeQuery("SELECT count(*) FROM funcion")) {
                rs.next();
                return rs.getLong(1);
            }
        });
    }

    /** Inicio con «Restaurar respaldo» junto a «Guardar respaldo», aunque no haya ningún evento. */
    @Test
    void elBotonDeRestaurarVaJuntoAGuardarConLaListaVacia() throws Exception {
        try (var vacia = Database.open(dir.resolve("vacia.db"))) {
            var query = new InicioQuery(vacia, new FuncionService(vacia, fights));
            var accion = new RespaldoAccion(vacia.file(), new Dialogo(null, false));
            var inicio = FxTest.onFx(() -> new InicioScreen(query, id -> { }, () -> { }).conRespaldo(accion).build());
            var restaurar = FxTest.onFx(() -> inicio.lookup("#inicio-restaurar"));
            assertTrue(restaurar instanceof Button, "el botón existe aunque no haya eventos");
            assertTrue(FxTest.onFx(restaurar::isVisible), "el botón se ve");
        }
    }

    /** Cancelar en el diálogo no cambia la base ni la lista de eventos; el mensaje lo dice. */
    @Test
    void cancelarNoCambiaNada() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2");
        var dialogo = new Dialogo(respaldo, false);
        var accion = new RespaldoAccion(db.file(), dialogo);
        var alTerminar = new java.util.concurrent.atomic.AtomicInteger();
        var boton = botonDeRestaurar(accion, alTerminar::incrementAndGet);
        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        assertTrue(dialogo.preguntado.await(ESPERA_S, TimeUnit.SECONDS), "el diálogo se pregunta");
        esperarTexto(accion.estado(), "No se restauró nada.");
        assertEquals(1, eventos(db), "cancelar deja la base como estaba");
        assertEquals(0, alTerminar.get(), "cancelar no lleva la app a ninguna base");
        var texto = dialogo.textos.get(1);
        assertTrue(texto.contains("trae 2 eventos"), texto);
        assertTrue(texto.contains("Reemplaza todo"), texto);
        assertTrue(texto.contains("datos de los peleadores"), texto);
        assertEquals("Cancelar", dialogo.textos.get(3), "la opción segura se llama Cancelar");
    }

    /** Confirmar restaura y el mensaje dice dónde quedó la base anterior; un segundo clic no pregunta otra vez. */
    @Test
    void confirmarRestauraYDiceDondeQuedaLaAnterior() throws Exception {
        var respaldo = respaldoCon(dir.resolve("respaldo.db"), "ev-1", "ev-2");
        var dialogo = new Dialogo(respaldo, true);
        var accion = new RespaldoAccion(db.file(), dialogo);
        var alTerminar = new java.util.concurrent.atomic.AtomicInteger();
        var boton = botonDeRestaurar(accion, alTerminar::incrementAndGet);
        FxTest.onFx(() -> {
            boton.fire();
            boton.fire();
            return null;
        });
        assertTrue(dialogo.preguntado.await(ESPERA_S, TimeUnit.SECONDS), "el diálogo se pregunta");
        esperarTexto(accion.estado(), "Base restaurada: 2 eventos");
        assertEquals(1, dialogo.preguntas.get(), "con un doble clic se pregunta una sola vez");
        assertEquals(1, alTerminar.get(), "la app va a la base restaurada una vez");
        var mensaje = textoDe(accion.estado());
        assertTrue(mensaje.contains("antes-de-restaurar"), mensaje);
        assertTrue(mensaje.contains("junto a la base"), mensaje);
        assertEquals(2, eventos(db), "la base trae los eventos del respaldo");
    }

    /** Un respaldo que no sirve se muestra en pantalla con su motivo, y la base no cambia. */
    @Test
    void unRechazoSeMuestraEnPantallaYNoCambiaLaBase() throws Exception {
        var danado = dir.resolve("danado.db");
        Files.writeString(danado, "esto no es una base");
        var dialogo = new Dialogo(danado, true);
        var accion = new RespaldoAccion(db.file(), dialogo);
        var boton = botonDeRestaurar(accion, () -> { });
        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        esperarTexto(accion.estado(), "No se restauró nada.");
        assertEquals(0, dialogo.preguntas.get(), "un respaldo dañado no llega a preguntar");
        assertEquals(1, eventos(db), "la base no cambió");
    }

    /**
     * Captura de Inicio con los tres botones, claro y oscuro, 1100×700 y 1280×800, en {@code SIGEBOX_SCREENSHOTS}.
     * Mira las fotos: la prueba solo las escribe.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeInicioConRestaurar() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var respaldo = respaldoCon(dir.resolve("respaldo-captura.db"), "ev-1", "ev-2");
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        try {
            for (var tema : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
                var sufijoTema = tema == Theme.Mode.LIGHT ? "claro" : "oscuro";
                FxTest.onFx(() -> {
                    if (Theme.mode() != tema) {
                        Theme.toggle();
                    }
                    return null;
                });
                for (var medida : List.of(new int[] {1100, 700}, new int[] {1280, 800})) {
                    var accion = new RespaldoAccion(db.file(), new Dialogo(respaldo, false));
                    accion.restaurando(db, trabajo -> trabajo.run(), () -> { });
                    var query = new InicioQuery(db, new FuncionService(db, fights));
                    var stage = ventana(query, accion, medida);
                    try {
                        write(out.resolve("restaurar-inicio-" + sufijoTema + "-" + medida[0] + "x" + medida[1] + ".png"),
                                foto(stage));
                    } finally {
                        FxTest.onFx(() -> {
                            stage.close();
                            return null;
                        });
                    }
                }
            }
        } finally {
            FxTest.onFx(() -> {
                Theme.setReducedMotion(null);
                if (Theme.mode() != Theme.Mode.LIGHT) {
                    Theme.toggle();
                }
                return null;
            });
        }
    }

    private static Stage ventana(InicioQuery query, RespaldoAccion accion, int[] medida) throws Exception {
        return FxTest.onFx(() -> {
            var inicio = new InicioScreen(query, id -> { }, () -> { }).conRespaldo(accion).build();
            var bar = new SideNav(Nav.STEPS, Nav.LINKS, com.sigebox.central.ui.rounds.RoundsScreen.ID, x -> { });
            Nav.apply(bar, InicioScreen.ID);
            inicio.getStyleClass().add("screen");
            var page = new VBox(inicio);
            page.getStyleClass().add("content");
            page.setAlignment(Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            var root = new BorderPane();
            root.getStyleClass().add("app-root");
            root.setLeft(bar);
            root.setCenter(new StackPane(scroll));
            var st = new Stage();
            var escena = new Scene(root, medida[0], medida[1]);
            Theme.apply(escena);
            st.setScene(escena);
            st.show();
            return st;
        });
    }

    private static WritableImage foto(Stage stage) throws Exception {
        var holder = new AtomicReference<WritableImage>();
        FxTest.onFx(() -> {
            var escena = stage.getScene();
            escena.getRoot().applyCss();
            escena.getRoot().layout();
            escena.snapshot(null);
            holder.set(escena.snapshot(null));
            return null;
        });
        return holder.get();
    }

    private static void write(Path file, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }

    private long combate(int inscritos, int posicion) {
        var division = torneo.divisiones(EVENTO).stream().filter(d -> d.inscritos() == inscritos).findFirst()
                .orElseThrow();
        return combates.llave(EVENTO, division.id()).combates().stream()
                .filter(v -> v.combate().id().equals(new Avance.IdCombate(1, posicion))).findFirst().orElseThrow().id();
    }

    private static Path respaldoCon(Path archivo, String... eventos) throws Exception {
        try (var db = Database.open(archivo)) {
            for (var id : eventos) {
                new FuncionRepository(db).save(new FuncionRepository.FuncionRow(id, "Velada " + id, "2026-05-01", 6, 3));
            }
        }
        return archivo;
    }
}
