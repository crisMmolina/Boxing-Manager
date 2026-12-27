package com.sigebox.central.ui.inicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.funcion.FuncionFlow;
import com.sigebox.central.ui.funcion.FuncionQuery;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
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
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-128: desde Inicio se abre y se continúa cualquier evento (spec 014 §D). Datos inventados. */
class CambiarDeEventoTest {

    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private SesionService sesiones;
    private PeleasDelEvento peleas;
    private FuncionService funciones;
    private InicioQuery query;
    private FuncionFlow flow;
    private InicioScreen.Routes routes;
    private final List<String> fue = new ArrayList<>();

    @BeforeEach
    void abrir() throws Exception {
        FxTest.start();
        FxTest.onFx(Theme::loadFonts);
        db = Database.open(dir.resolve("sigebox.db"));
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
        torneo = new TorneoService(db);
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        var combates = new CombateService(db, torneo, fights, resultados);
        sesiones = new SesionService(db, torneo, combates);
        funciones = new FuncionService(db, fights);
        peleas = new PeleasDelEvento(db, torneo, combates, sesiones, funciones);
        query = new InicioQuery(db, funciones, peleas);
        flow = new FuncionFlow(funciones, new FuncionQuery(db)).conTorneo(peleas, combates);
        routes = InicioScreen.register(new Screens<Node>(), query, funciones, fue::add);
    }

    @AfterEach
    void cerrar() {
        db.close();
    }

    private String torneoDe(String nombre) {
        var id = funciones.crear(nombre, LocalDate.of(2026, 11, 8), 3, 3, List.of()).id();
        torneo.revisar(id, FILAS);
        torneo.confirmar(id);
        torneo.divisiones(id).forEach(d -> torneo.sortear(id, d.id()));
        return id;
    }

    private String aMano(String nombre, int cuantas) {
        var lista = new ArrayList<Esquinas>();
        for (int i = 1; i <= cuantas; i++) {
            lista.add(new Esquinas(nombre + " roja " + i, nombre + " azul " + i));
        }
        return funciones.crear(nombre, LocalDate.of(2026, 5, 17), 3, 3, lista).id();
    }

    private void enPapel(String evento) {
        var siguiente = peleas.siguiente(evento).orElseThrow();
        sesiones.capturarPapel(evento, siguiente.combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
    }

    private void cerrarPelea(String id) {
        new PeleaRepository(db).updateEstado(id, EstadoPelea.CERRADA);
    }

    /** La pantalla de la app, con sus lecturas en el mismo hilo. */
    private InicioScreen pantalla() {
        return new InicioScreen(query, routes::open, routes::nuevo).conEventos(funciones);
    }

    /** La fila de {@code nombre} en la lista. */
    private static Button fila(Node raiz, String nombre) {
        return conClase(raiz, "inicio-fila").stream().filter(f -> texts(f).contains(nombre)).map(Button.class::cast)
                .findFirst().orElseThrow(() -> new AssertionError("sin fila de " + nombre + ": " + texts(raiz)));
    }

    private String barra() throws Exception {
        return FxTest.onFx(() -> {
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, id -> { });
            var id = flow.funcionId().orElseThrow();
            Nav.showProgress(bar, peleas, id, funciones.funcion(id).nombre());
            return String.join(" | ", texts(bar));
        });
    }

    @Test
    void abrirUnEventoAnteriorPermiteSeguirPeleandolo() throws Exception {
        var copa = torneoDe("Copa Inventada");
        enPapel(copa);
        var velada = aMano("Velada", 2);
        cerrarPelea(funciones.siguiente(velada).id());
        aMano("Función nueva", 1);

        // Uno de cartelera a mano se continúa: su segunda pelea.
        FxTest.onFx(() -> {
            var f = fila(pantalla().build(), "Velada");
            assertTrue(texts(f).contains("Abrir"), texts(f).toString());
            f.fire();
            return null;
        });
        assertEquals(List.of(FuncionScreen.ID), fue, "abrirlo lleva a Evento");
        assertEquals(Optional.of(velada), flow.funcionId(), "Evento, Sesiones, Resultado y Bitácora leen este evento");
        assertTrue(barra().contains("Velada"), barra());
        var segunda = flow.start();
        assertEquals("Velada roja 2", segunda.esquinaRoja());
        cerrarPelea(segunda.id());

        // Y uno de torneo: se captura en papel una pelea y se pelea en vivo la siguiente.
        FxTest.onFx(() -> {
            fila(pantalla().build(), "Copa Inventada").fire();
            return null;
        });
        assertEquals(Optional.of(copa), flow.funcionId());
        assertTrue(barra().contains("Copa Inventada"), barra());
        enPapel(copa);
        flow.start();
        assertEquals(PeleasDelEvento.Estado.EN_VIVO, peleas.peleas(copa).get(2).estado(), "sigue su final");
    }

    @Test
    void elNombreLargoDelEventoAbiertoNoSeCorta() throws Exception {
        var nombre = "Torneo Interbarrios de Box Amateur de la Ciudad de México 2026";
        aMano(nombre, 2);
        FxTest.onFx(() -> {
            var nodo = pantalla().build();
            Scene escena = new Scene(new VBox(nodo), 780, 700);
            Theme.apply(escena);
            for (int i = 0; i < 3; i++) {
                escena.getRoot().applyCss();
                escena.getRoot().layout();
            }
            for (var clase : List.of("inicio-curso-nombre", "inicio-curso-detalle")) {
                var l = (Label) conClase(nodo, clase).get(0);
                assertTrue(l.getHeight() >= l.prefHeight(l.getWidth()) - 1,
                        clase + ": alto " + l.getHeight() + " de " + l.prefHeight(l.getWidth()));
            }
            return null;
        });
    }

    @Test
    void conPeleaEnVivoAbrirEstaDesactivadoConMotivo() throws Exception {
        aMano("Velada", 2);
        var actual = aMano("Función nueva", 2);
        FxTest.onFx(() -> {
            var raiz = pantalla().build();
            assertFalse(fila(raiz, "Velada").isDisabled());
            assertFalse(texts(raiz).contains(InicioScreen.PELEA_SIN_CERRAR), "sin pelea en vivo no hay aviso");
            return null;
        });
        var enVivo = funciones.siguiente(actual);
        FxTest.onFx(() -> {
            var raiz = pantalla().build();
            assertTrue(fila(raiz, "Velada").isDisabled());
            assertTrue(texts(raiz).contains(InicioScreen.PELEA_SIN_CERRAR), texts(raiz).toString());
            assertFalse(conClase(raiz, "inicio-curso").get(0).isDisabled(), "el evento abierto sí se abre");
            return null;
        });
        cerrarPelea(enVivo.id());
        FxTest.onFx(() -> {
            assertFalse(fila(pantalla().build(), "Velada").isDisabled());
            return null;
        });
    }

    @Test
    void siLaPeleaEmpezoDespuesDePintarLaListaNoCambiaDeEvento() throws Exception {
        var velada = aMano("Velada", 2);
        var actual = aMano("Función nueva", 2);
        funciones.siguiente(actual);
        routes.open(velada);
        assertEquals(List.of(InicioScreen.ID), fue, "Inicio se pinta de nuevo, con su motivo");
        assertEquals(Optional.of(actual), flow.funcionId());
    }

    @Test
    void laListaMuestraElAvanceDeCadaEvento() throws Exception {
        var copa = torneoDe("Copa Inventada");
        enPapel(copa);
        var velada = aMano("Velada", 3);
        cerrarPelea(funciones.siguiente(velada).id());
        var completa = aMano("Velada completa", 1);
        cerrarPelea(funciones.siguiente(completa).id());
        aMano("Sin peleas todavía", 0);
        aMano("Función nueva", 1);
        FxTest.onFx(() -> {
            var raiz = pantalla().build();
            var t = texts(fila(raiz, "Copa Inventada"));
            assertTrue(t.containsAll(List.of("8 nov 2026", "1 de 3 peleas · 1 división", "En curso", "Abrir")),
                    t.toString());
            t = texts(fila(raiz, "Velada"));
            assertTrue(t.containsAll(List.of("17 may 2026", "1 de 3 peleas", "En curso", "Abrir")), t.toString());
            t = texts(fila(raiz, "Velada completa"));
            assertTrue(t.containsAll(List.of("1 de 1 pelea", "Cerrada", "Abrir")), t.toString());
            t = texts(fila(raiz, "Sin peleas todavía"));
            assertTrue(t.containsAll(List.of("Sin peleas", "Sin empezar", "Abrir")), t.toString());
            return null;
        });
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaInicioConVariosEventos() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var copa = torneoDe("Copa Inventada");
        enPapel(copa);
        var velada = aMano("Velada de mayo", 3);
        cerrarPelea(funciones.siguiente(velada).id());
        var completa = aMano("Función de primavera", 2);
        cerrarPelea(funciones.siguiente(completa).id());
        cerrarPelea(funciones.siguiente(completa).id());
        var actual = aMano("Torneo Interbarrios de Box Amateur 2026", 6);
        cerrarPelea(funciones.siguiente(actual).id());
        capturar(out, "inicio-abrir", 1280, 800);
        funciones.siguiente(actual);
        capturar(out, "inicio-pelea-en-vivo", 1280, 800);
        capturar(out, "inicio-pelea-en-vivo-1100", 1100, 700);
    }

    // ------------------------------------------------------------------ auxiliares

    private InicioQuery.Evento evento(String id) {
        return query.eventos().stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow();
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

    private static List<String> texts(Node root) {
        return all(root).stream().filter(n -> n instanceof Label).map(n -> ((Label) n).getText()).toList();
    }

    private static List<Node> conClase(Node root, String clase) {
        return all(root).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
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
}
