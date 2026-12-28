package com.sigebox.central.ui.inicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.EstadoPelea;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-143: con una pelea sin cerrar, crear un evento se rechaza y el evento abierto sigue igual; Inicio lo dice
 * con el mismo motivo que «Abrir» y deshabilita «+ Nuevo evento» hasta que la pelea se cierra. Datos inventados.
 */
class EventoNuevoConPeleaTest {

    @TempDir
    Path dir;

    private Database db;
    private FightService fights;
    private FuncionService funciones;
    private InicioQuery query;

    @BeforeEach
    void abrir() throws Exception {
        FxTest.start();
        FxTest.onFx(Theme::loadFonts);
        db = Database.open(dir.resolve("sigebox.db"));
        fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        funciones = new FuncionService(db, fights);
        query = new InicioQuery(db, funciones);
    }

    @AfterEach
    void cerrar() {
        db.close();
    }

    private String crear(String nombre) {
        return funciones.crear(nombre, LocalDate.of(2026, 12, 20), 3, 3,
                List.of(new Esquinas(nombre + " roja 1", nombre + " azul 1"),
                        new Esquinas(nombre + " roja 2", nombre + " azul 2"))).id();
    }

    /** La pantalla de Inicio con «Guardar respaldo», como en la app, con sus lecturas en el mismo hilo. */
    private InicioScreen pantalla() {
        return new InicioScreen(query, id -> { }, () -> { }).conEventos(funciones)
                .conRespaldo(new RespaldoAccion(dir.resolve("origen.db"), RespaldoAccion.DIALOGOS));
    }

    @Test
    void crearConUnaPeleaSinCerrarNoCambiaElEventoAbierto() {
        var primero = crear("Copa Uno");
        var segundo = crear("Copa Dos");
        var pelea = funciones.siguiente(segundo);
        assertEquals(Optional.of(segundo), new FuncionQuery(db).latest());
        int eventos = query.ids().size();

        var error = assertThrows(IllegalStateException.class, () -> crear("Velada Nueva"));
        assertEquals("hay una pelea sin cerrar: ciérrala antes de abrir otro evento", error.getMessage());
        var otra = assertThrows(IllegalStateException.class, () -> funciones.crear(3, 3,
                List.of(new Esquinas("Ana Ficticia", "Berta Ficticia"))));
        assertEquals(error.getMessage(), otra.getMessage(), "los dos «crear» dicen lo mismo");

        assertEquals(Optional.of(segundo), new FuncionQuery(db).latest(), "el evento abierto sigue siendo el mismo");
        assertEquals(eventos, query.ids().size(), "no se guardó ningún evento");
        assertEquals(pelea.id(), fights.active().orElseThrow().id(), "la pelea sin cerrar sigue igual");
        assertTrue(query.ids().contains(primero));

        new PeleaRepository(db).updateEstado(pelea.id(), EstadoPelea.CERRADA);
        var tercero = crear("Copa Tres");
        assertEquals(Optional.of(tercero), new FuncionQuery(db).latest(), "cerrada la pelea, crear vuelve a funcionar");
    }

    @Test
    void inicioDicePorQueNoSePuedeCrearOtroEvento() throws Exception {
        crear("Velada");
        var actual = crear("Función nueva");
        funciones.siguiente(actual);

        Node raiz = FxTest.onFx(() -> {
            var r = pantalla().build();
            new Scene(new VBox(r), 1280, 800); // en escena, como en la app: Inicio se vuelve a leer solo
            return r;
        });
        try {
            FxTest.onFx(() -> {
                assertTrue(boton(raiz, "Nuevo evento").isDisabled(), "«+ Nuevo evento» está desactivado");
                var motivo = motivo(raiz);
                assertTrue(motivo.isPresent() && motivo.get().isVisible(), "el motivo se ve en Inicio, no solo en un tooltip");
                assertEquals(InicioScreen.PELEA_SIN_CERRAR, motivo.get().getText());
                assertFalse(boton(raiz, "Guardar respaldo").isDisabled(), "«Guardar respaldo» sigue disponible");
                return null;
            });

            new PeleaRepository(db).updateEstado(fights.active().orElseThrow().id(), EstadoPelea.CERRADA);
            boolean habilitado = false;
            for (int i = 0; i < 60 && !habilitado; i++) {
                Thread.sleep(100);
                habilitado = FxTest.onFx(() -> !boton(raiz, "Nuevo evento").isDisabled());
            }
            assertTrue(habilitado, "al cerrar la pelea «+ Nuevo evento» se habilita sin salir de Inicio");
            FxTest.onFx(() -> {
                assertNull(motivo(raiz).orElse(null), "sin pelea sin cerrar, el motivo ya no está");
                return null;
            });
        } finally {
            FxTest.onFx(() -> {
                ((Pane) raiz.getParent()).getChildren().clear(); // fuera de escena: Inicio deja de leer
                return null;
            });
        }
    }

    /** Capturas (SIGEBOX_SCREENSHOTS): Inicio con la pelea sin cerrar y después de cerrarla, en claro y oscuro. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaInicioConPeleaSinCerrarYDespues() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        crear("Velada de mayo");
        var actual = crear("Torneo Interbarrios de Box Amateur 2026");
        var pelea = funciones.siguiente(actual);
        capturar(out, "inicio-pelea-sin-cerrar", 1280, 800);
        capturar(out, "inicio-pelea-sin-cerrar-1100", 1100, 700);
        new PeleaRepository(db).updateEstado(pelea.id(), EstadoPelea.CERRADA);
        capturar(out, "inicio-pelea-cerrada", 1280, 800);
        capturar(out, "inicio-pelea-cerrada-1100", 1100, 700);
    }

    private void capturar(Path out, String nombre, double ancho, double alto) throws Exception {
        for (var modo : Theme.Mode.values()) {
            var img = FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                var nodo = pantalla().build();
                nodo.getStyleClass().add("screen");
                var columna = new VBox(nodo);
                columna.getStyleClass().add("content");
                columna.setAlignment(Pos.TOP_CENTER);
                var scroll = new ScrollPane(columna);
                scroll.setFitToWidth(true);
                var raiz = new BorderPane(scroll);
                raiz.getStyleClass().add("app-root");
                var barra = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, id -> { });
                Nav.apply(barra, InicioScreen.ID);
                raiz.setLeft(barra);
                var escena = new Scene(raiz, ancho, alto);
                Theme.apply(escena);
                raiz.applyCss();
                raiz.layout();
                raiz.applyCss();
                raiz.layout();
                return escena.snapshot(null);
            });
            var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < buf.getHeight(); y++) {
                for (int x = 0; x < buf.getWidth(); x++) {
                    buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                }
            }
            var archivo = nombre + (modo == Theme.Mode.LIGHT ? "-claro" : "-oscuro") + ".png";
            ImageIO.write(buf, "png", out.resolve(archivo).toFile());
        }
    }

    private static Button boton(Node raiz, String texto) {
        return all(raiz).stream().filter(n -> n instanceof Button b && texto.equals(b.getText())).map(Button.class::cast)
                .findFirst().orElseThrow(() -> new AssertionError("sin botón «" + texto + "»"));
    }

    private static Optional<Label> motivo(Node raiz) {
        return all(raiz).stream().filter(n -> n instanceof Label l && InicioScreen.PELEA_SIN_CERRAR.equals(l.getText()))
                .map(Label.class::cast).findFirst();
    }

    private static List<Node> all(Node root) {
        var out = new ArrayList<Node>();
        out.add(root);
        if (root instanceof Labeled l && l.getGraphic() != null) {
            out.addAll(all(l.getGraphic())); // sin escena el botón aún no tiene skin con su gráfico
        }
        if (root instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(all(c)));
        }
        return out;
    }
}
