package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.theme.ModalTest.abrirYActuar;
import static com.sigebox.central.ui.theme.ModalTest.modalAbierto;
import static com.sigebox.central.ui.theme.ModalTest.ventanas;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** DSK-115: mover de lugar y el resultado en papel se abren como modal en la misma ventana. */
class ModalesTorneoTest {

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
    }

    private static Stage ventana() throws Exception {
        return FxTest.onFx(() -> {
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            raiz.setCenter(new Label("Llave de la división"));
            var st = new Stage();
            var escena = new Scene(raiz, 1100, 700);
            Theme.apply(escena); // con las hojas de la app, los controles miden como en la central
            st.setScene(escena);
            st.show();
            return st;
        });
    }

    @Test
    void moverLugarAbreUnModalEnLaMismaVentana() throws Exception {
        var st = ventana();
        try {
            int antes = FxTest.onFx(() -> ventanas());
            var d = new MoverLugarDialog(List.of("Lugar 1 · Ana Ficticia", "Lugar 2 · Berta Ficticia"));
            Optional<MoverLugarDialog.Movimiento> r = abrirYActuar(() -> MoverLugarDialog.mostrar(d), () -> {
                assertEquals(antes, ventanas(), "mover de lugar no debe abrir una ventana aparte");
                assertTrue(modalAbierto(st.getScene()), "mover de lugar debe abrir un modal");
            });
            assertEquals(Optional.empty(), r, "al cancelar no hay movimiento");
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void alCancelarMoverLugarNoHayMovimientoAunqueYaEstenElegidos() throws Exception {
        var st = ventana();
        try {
            var d = new MoverLugarDialog(List.of("Lugar 1 · Ana Ficticia", "Lugar 2 · Berta Ficticia"));
            d.elegir(1, 2);
            d.motivo("Error de captura ficticio");
            Optional<MoverLugarDialog.Movimiento> r = abrirYActuar(() -> MoverLugarDialog.mostrar(d), () -> {
                assertTrue(modalAbierto(st.getScene()), "mover de lugar debe abrir un modal");
            });
            assertEquals(Optional.empty(), r, "cancelar no mueve, aunque los lugares y el motivo estén escritos");
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void alCancelarElResultadoEnPapelNoSeGuardaAunqueEstaCompleto() throws Exception {
        var st = ventana();
        try {
            var d = new ResultadoPapelDialog("Ana Ficticia", "Bea Ficticia", 3);
            d.ganador(com.sigebox.core.torneo.ResultadoCombate.Ganador.ROJA);
            d.metodo(com.sigebox.core.torneo.Metodo.WP);
            d.votos("3:2");
            var r = abrirYActuar(() -> ResultadoPapelDialog.capturar(d), () -> {
                assertTrue(modalAbierto(st.getScene()), "el resultado en papel debe abrir un modal");
            });
            assertEquals(Optional.empty(), r, "cancelar no guarda, aunque el resultado esté completo");
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void elResultadoEnPapelCabeSinDesplazarseA1100x700() throws Exception {
        var st = ventana();
        try {
            var d = new ResultadoPapelDialog("Ana Ficticia", "Bea Ficticia", 3);
            d.votos("3:2");
            d.ganador(com.sigebox.core.torneo.ResultadoCombate.Ganador.ROJA);
            d.metodo(com.sigebox.core.torneo.Metodo.WP);
            abrirYActuar(() -> ResultadoPapelDialog.capturar(d), () -> {
                var escena = st.getScene();
                escena.snapshot(null); // fuerza el layout completo, como en las capturas
                escena.snapshot(null);
                var cuerpo = (javafx.scene.control.ScrollPane) escena.getRoot().lookup(".modal .scroll-pane");
                assertTrue(cuerpo != null, "debe haber un modal con cuerpo");
                // La causa: el cuerpo debe pedir la altura del texto a su ancho real (512 px), no sin ancho.
                double pedido = cuerpo.prefHeight(512);
                double real = cuerpo.getContent().prefHeight(512);
                assertTrue(pedido >= real - 1, "el cuerpo pide " + pedido + " px a 512 px y el texto mide " + real);
                double visible = cuerpo.getViewportBounds().getHeight();
                double necesario = cuerpo.getContent().getLayoutBounds().getHeight();
                assertTrue(visible >= necesario - 1,
                        "el contenido no cabe sin desplazarse: se ven " + visible + " px de " + necesario + " px");
            });
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    @Test
    void resultadoEnPapelAbreUnModalEnLaMismaVentana() throws Exception {
        var st = ventana();
        try {
            int antes = FxTest.onFx(() -> ventanas());
            var r = abrirYActuar(() -> ResultadoPapelDialog.mostrar("Ana Ficticia", "Bea Ficticia", 3), () -> {
                assertEquals(antes, ventanas(), "el resultado en papel no debe abrir una ventana aparte");
                assertTrue(modalAbierto(st.getScene()), "el resultado en papel debe abrir un modal");
            });
            assertEquals(Optional.empty(), r, "al cancelar no hay resultado");
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    // ------------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    /** Un modal de DSK-115 y la pantalla real de la que sale; la foto es modal sobre esa pantalla. */
    private record Caso(String nombre, String pantalla, Runnable preparar, Supplier<?> modal) {}

    /**
     * Los siete modales de DSK-115 sobre la pantalla real de la que salen, en claro y oscuro y a 1280 × 800 y
     * 1100 × 700, con datos ficticios y servicios reales (base de datos de prueba).
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeLosModales() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var tmp = Files.createTempDirectory("modales-v7");
        try (var datos = new Datos(tmp.resolve("sigebox.db"))) {
            var pelea = datos.sesiones.sesiones(Datos.EVENTO).get(0).peleas().get(0);
            var fila = datos.funciones.cartelera(Datos.EVENTO).get(0);
            var moverLugar = new MoverLugarDialog(List.of("Lugar 1 · Ana Ficticia Uno", "Lugar 2 · Berta Ficticia Dos",
                    "Lugar 3 · Carla Ficticia Tres", "Lugar 4 · Dora Ficticia Cuatro"));
            moverLugar.elegir(1, 3);
            var papel = new ResultadoPapelDialog("Ana Ficticia", "Bea Ficticia", 3);
            papel.ganador(Ganador.ROJA);
            papel.metodo(Metodo.WP);
            papel.votos("3:2");
            int sesiones = Math.max(2, datos.sesiones.sesiones(Datos.EVENTO).size());
            Runnable nada = () -> { };
            var casos = List.of(
                    new Caso("mover-de-lugar", LlaveScreen.ID, nada, () -> MoverLugarDialog.mostrar(moverLugar)),
                    new Caso("resultado-en-papel", LlaveScreen.ID, nada,
                            () -> ResultadoPapelDialog.capturar(papel)),
                    new Caso("papel-sesiones", SesionesScreen.ID, nada, () -> SesionesScreen.dialogoPapel(pelea)),
                    new Caso("mover-a-otra-sesion", SesionesScreen.ID, nada,
                            () -> SesionesScreen.acciones(nada).sesion(pelea, sesiones)),
                    new Caso("agregar-pelea", FuncionScreen.ID, nada, () -> FuncionScreen.DIALOGS.nuevaPelea()),
                    new Caso("editar-pelea", FuncionScreen.ID, nada, () -> FuncionScreen.DIALOGS.esquinas(fila)),
                    // La llave sorteada pero no bloqueada: la pregunta del botón «Bloquear sorteo» (LlaveScreen).
                    new Caso("pregunta-torneo", LlaveScreen.ID,
                            () -> LlaveScreen.abrir(datos.query, datos.sorteada, id -> { }),
                            () -> TorneoQuery.DIALOGOS.confirmar("Bloquear sorteo",
                                    "Ya no se podrá volver a sortear " + datos.titulo(datos.sorteada)
                                            + ". Para cambiar a alguien de lugar quedará «Mover de lugar», con motivo.",
                                    "Bloquear sorteo")));
            try {
                for (var caso : casos) {
                    caso.preparar().run();
                    for (var tema : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
                        String sufijo = tema == Theme.Mode.LIGHT ? "claro" : "oscuro";
                        for (var medida : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
                            String archivo = caso.nombre() + "-" + sufijo + "-" + medida[0] + "x" + medida[1] + ".png";
                            captura(out.resolve(archivo), datos, caso.pantalla(), caso.modal(), tema, medida[0], medida[1]);
                        }
                    }
                }
                Files.copy(out.resolve("mover-de-lugar-claro-1280x800.png"), out.resolve("1280.png"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally {
                FxTest.onFx(() -> {
                    Theme.setReducedMotion(null);
                    if (Theme.mode() != Theme.Mode.LIGHT) {
                        Theme.toggle();
                    }
                    return null;
                });
            }
        } finally {
            deleteTree(tmp);
        }
    }

    private static void deleteTree(Path raiz) throws java.io.IOException {
        try (var rutas = Files.walk(raiz)) {
            for (var r : rutas.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(r);
            }
        }
    }

    /** Una ventana de la app con la pantalla real y el modal encima: la foto se toma dentro del bucle, sin animación. */
    private static void captura(Path archivo, Datos datos, String pantalla, Supplier<?> modal, Theme.Mode tema,
            int ancho, int alto) throws Exception {
        Stage st = FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            if (Theme.mode() != tema) {
                Theme.toggle();
            }
            var st2 = new Stage();
            st2.setScene(escena(datos.screens, pantalla, ancho, alto));
            st2.show();
            return st2;
        });
        try {
            WritableImage[] foto = new WritableImage[1];
            abrirYActuar(modal, () -> {
                var escena = st.getScene();
                escena.getRoot().applyCss();
                escena.getRoot().layout();
                escena.snapshot(null); // el primer dibujo sale a medias: se descarta
                foto[0] = escena.snapshot(null);
            });
            var buf = new BufferedImage((int) foto[0].getWidth(), (int) foto[0].getHeight(),
                    BufferedImage.TYPE_INT_ARGB);
            var px = foto[0].getPixelReader();
            for (int y = 0; y < buf.getHeight(); y++) {
                for (int x = 0; x < buf.getWidth(); x++) {
                    buf.setRGB(x, y, px.getArgb(x, y));
                }
            }
            ImageIO.write(buf, "png", archivo.toFile());
        } finally {
            FxTest.onFx(() -> {
                st.close();
                return null;
            });
        }
    }

    /** La pantalla real dentro de la cáscara de la central (barra lateral y contenido), como en LlaveV7Test. */
    private static Scene escena(Screens<Node> screens, String pantalla, int ancho, int alto) {
        var node = screens.show(pantalla);
        if (node instanceof Region r) {
            r.setMaxWidth(1100);
        }
        var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
        Nav.apply(bar, pantalla);
        bar.showProgress("Copa Inventada", 0, 0);
        var page = new VBox(node);
        page.getStyleClass().add("content");
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        var root = new BorderPane();
        root.getStyleClass().add("app-root");
        root.setLeft(bar);
        root.setCenter(new StackPane(scroll));
        var escena = new Scene(root, ancho, alto);
        Theme.apply(escena);
        return escena;
    }

    /** Base de datos real con un evento, una división sorteada y bloqueada, una pelea de función y las pantallas. */
    private static final class Datos implements AutoCloseable {

        static final String EVENTO = "ev-modales-v7";

        final Database db;
        final TorneoQuery query;
        final TorneoService torneo;
        /** Una división sorteada y sin bloquear (la de la pregunta de bloqueo). */
        final long sorteada;
        final CombateService combates;
        final SesionService sesiones;
        final FuncionService funciones;
        final Screens<Node> screens = new Screens<>();

        Datos(Path archivo) throws Exception {
            db = Database.open(archivo);
            new FuncionRepository(db).save(
                    new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
            query = new TorneoQuery(db, () -> Optional.of(EVENTO));
            torneo = query.torneo();
            var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
            var resultados = new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            combates = new CombateService(db, torneo, fights, resultados);
            sesiones = new SesionService(db, torneo, combates);
            funciones = new FuncionService(db, fights);
            var flow = new FuncionFlow(funciones, new FuncionQuery(db));
            long division = torneo.crearDivision(EVENTO, "femenil", "SUB 15", "54");
            var nombres = List.of("Ana Ficticia", "Bea Ficticia", "Carla Ficticia", "Dora Ficticia");
            for (int i = 0; i < nombres.size(); i++) {
                torneo.agregarInscrito(EVENTO, division, nombres.get(i), "Club Ficticio " + (i + 1));
            }
            torneo.sortear(EVENTO, division);
            torneo.bloquear(EVENTO, division);
            sorteada = torneo.crearDivision(EVENTO, "masculino", "SUB 13", "60");
            for (int i = 0; i < nombres.size(); i++) {
                torneo.agregarInscrito(EVENTO, sorteada, "Inscrito Ficticio " + (i + 1), "Club Ficticio " + (i + 5));
            }
            torneo.sortear(EVENTO, sorteada);
            funciones.agregar(EVENTO, new FuncionService.Esquinas("Ana Ficticia", "Bea Ficticia"));
            LlaveScreen.abrir(query, division, id -> { });
            registrar(query, flow);
        }

        private void registrar(TorneoQuery query, FuncionFlow flow) {
            Runnable nada = () -> { };
            Consumer<String> ir = id -> { };
            LlaveScreen.register(screens, query, db, ir, TorneoQuery.DIALOGOS, combates);
            SesionesScreen.register(screens, query, sesiones, ir, SesionesScreen.acciones(nada));
            FuncionScreen.register(screens, flow, nada, null, query, ir);
        }

        /** El título de la división como lo escribe la llave («FEMENIL · SUB 15 · 54 KG»). */
        String titulo(long divisionId) {
            return torneo.divisiones(EVENTO).stream().filter(d -> d.id() == divisionId)
                    .map(TorneoQuery::titulo).findFirst().orElseThrow();
        }

        @Override
        public void close() {
            db.close();
        }
    }
}
