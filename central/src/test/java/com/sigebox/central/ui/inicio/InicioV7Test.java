package com.sigebox.central.ui.inicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.terms.TermsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.MotivoTerminacion;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-101 (spec 013, docs/design/v7.md §8.2 · 9): Eventos (Inicio) v7. La barra superior con la marca, el título
 * «EVENTOS» con «+ Nuevo evento» como acción principal, la tarjeta «En curso» con sus tres cifras de
 * {@link PeleasDelEvento} y la lista «ANTERIORES». Datos inventados.
 */
class InicioV7Test {

    @TempDir
    Path dir;

    private Database db;
    private FuncionService funciones;
    private InicioQuery query;

    @BeforeEach
    void abrir() throws Exception {
        FxTest.start();
        FxTest.onFx(Theme::loadFonts); // la Cifra mide sus celdas con Montserrat: sin la fuente, la medida queda corta
        db = Database.open(dir.resolve("sigebox.db"));
        var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 5, 17));
        var torneo = new TorneoService(db);
        var resultados = new ResultService(db, new ResultService.Broadcaster() {
            @Override
            public void fightEnded(String fightId, MotivoTerminacion reason) {
            }

            @Override
            public void fightClosed(String fightId) {
            }
        });
        var combates = new CombateService(db, torneo, fights, resultados);
        var sesiones = new SesionService(db, torneo, combates);
        funciones = new FuncionService(db, fights);
        query = new InicioQuery(db, funciones, new PeleasDelEvento(db, torneo, combates, sesiones, funciones));
    }

    @AfterEach
    void cerrar() {
        db.close();
    }

    private static List<Esquinas> peleas(int n) {
        var out = new ArrayList<Esquinas>();
        for (int i = 0; i < n; i++) {
            out.add(new Esquinas("Roja " + (i + 1), "Azul " + (i + 1)));
        }
        return out;
    }

    /** Cierra las primeras {@code n} peleas de la cartelera y deja abierta la siguiente. */
    private void cerrar(String evento, int n) {
        var repo = new PeleaRepository(db);
        for (int i = 0; i < n; i++) {
            repo.updateEstado(funciones.siguiente(evento).id(), EstadoPelea.CERRADA);
        }
        funciones.siguiente(evento);
    }

    private static List<Node> all(Node root) {
        var out = new ArrayList<Node>();
        out.add(root);
        if (root instanceof Labeled l && l.getGraphic() != null) {
            out.addAll(all(l.getGraphic())); // sin escena el botón aún no tiene skin con su gráfico
        }
        if (root instanceof Parent p) {
            for (var c : p.getChildrenUnmodifiable()) {
                out.addAll(all(c));
            }
        }
        return out;
    }

    private static List<String> texts(Node root) {
        return all(root).stream().filter(n -> n instanceof Label).map(n -> ((Label) n).getText()).toList();
    }

    private static List<Node> conClase(Node root, String clase) {
        return all(root).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
    }

    private static Button boton(Node root, String texto) {
        return all(root).stream().filter(n -> n instanceof Button b && texto.equals(b.getText()))
                .map(n -> (Button) n).findFirst().orElseThrow(() -> new AssertionError("sin botón " + texto));
    }

    private InicioScreen pantalla(List<String> abiertos) {
        return new InicioScreen(query, abiertos::add, () -> abiertos.add("nuevo"));
    }

    @Test
    void laBarraSuperiorYElEncabezadoSonLosDeLaV7() throws Exception {
        funciones.crear("Velada de mayo", LocalDate.of(2026, 5, 17), 3, 3, peleas(2));
        var abiertos = new ArrayList<String>();
        var pantalla = pantalla(abiertos).conTerminos(() -> abiertos.add("terminos"));
        FxTest.onFx(() -> {
            var raiz = pantalla.build();
            var t = texts(raiz);
            var barra = conClase(raiz, "inicio-barra");
            assertEquals(1, barra.size(), "una barra superior");
            var enBarra = texts(barra.get(0));
            assertTrue(enBarra.contains("Box Central"), enBarra.toString());
            assertEquals("Términos", boton(barra.get(0), "Términos").getText(), "el enlace «Términos»");
            assertTrue(all(barra.get(0)).stream().anyMatch(n -> n instanceof Button b
                    && "Ayuda de conexión".equals(b.getAccessibleText())), "el «?» de la ayuda");
            assertTrue(all(barra.get(0)).stream().anyMatch(n -> n instanceof javafx.scene.Group), "el logo es un dibujo");
            assertTrue(t.contains("EVENTOS"), "el título va en mayúsculas: " + t);
            assertTrue(t.contains("Abre un evento o crea uno nuevo."), t.toString());
            var primarios = all(raiz).stream().filter(n -> n.getStyleClass().contains("accion-principal"))
                    .map(n -> (Button) n).toList();
            assertEquals(1, primarios.size(), "una sola acción roja");
            assertEquals("Nuevo evento", primarios.get(0).getText());
            assertNotNull(primarios.get(0).getGraphic(), "con su «+»");
            primarios.get(0).fire();
            boton(raiz, "Términos").fire();
            return null;
        });
        assertEquals(List.of("nuevo", "terminos"), abiertos);
    }

    @Test
    void conLaBarraLateralLaMarcaNoSeRepiteEnLaBarraSuperior() throws Exception {
        funciones.crear("Velada de mayo", LocalDate.of(2026, 5, 17), 3, 3, peleas(2));
        FxTest.onFx(() -> {
            var sola = new BorderPane(pantalla(new ArrayList<>()).build());
            new Scene(sola, 1280, 800);
            var logo = conClase(sola, "inicio-logo").get(0);
            assertTrue(logo.isVisible() && logo.isManaged(), "sin barra lateral, la barra superior lleva la marca");
            var conLateral = new BorderPane(pantalla(new ArrayList<>()).build());
            conLateral.setLeft(new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, id -> { }));
            new Scene(conLateral, 1280, 800);
            var otro = conClase(conLateral, "inicio-logo").get(0);
            assertFalse(otro.isVisible() || otro.isManaged(), "con barra lateral, la marca queda una sola vez");
            assertTrue(texts(conClase(conLateral, "inicio-barra").get(0)).contains("Box Central"));
            return null;
        });
    }

    @Test
    void elEventoEnCursoMuestraPeleasCerradasYPeleaActual() throws Exception {
        var ev = funciones.crear("Velada de mayo", LocalDate.of(2026, 5, 17), 3, 3, peleas(12));
        cerrar(ev.id(), 7);
        var fila = query.eventos().get(0);
        assertEquals(new InicioQuery.Cifras(12, 7, 8), fila.cifras());
        assertTrue(fila.enCurso());
        var abiertos = new ArrayList<String>();
        var pantalla = pantalla(abiertos);
        FxTest.onFx(() -> {
            var raiz = pantalla.build();
            var tarjeta = conClase(raiz, "inicio-curso");
            assertEquals(1, tarjeta.size(), "una tarjeta «En curso»");
            var t = texts(tarjeta.get(0));
            assertTrue(t.contains("En curso"), t.toString());
            assertTrue(t.contains("Velada de mayo"), t.toString());
            assertTrue(t.contains("Domingo 17 de mayo de 2026 · 3 rounds · 3 jueces por pelea"), t.toString());
            var cifras = conClase(tarjeta.get(0), "inicio-cifra-valor").stream().map(n -> ((Label) n).getText())
                    .toList();
            assertEquals(List.of("12", "7", "8"), cifras, "cada cifra es un solo texto, con los dígitos pegados");
            assertTrue(t.containsAll(List.of("peleas", "con resultado", "pelea actual")), t.toString());
            assertEquals(1, conClase(tarjeta.get(0), "inicio-franja-red").size(), "la franja roja");
            var actual = conClase(tarjeta.get(0), "inicio-cifra-red");
            assertEquals(1, actual.size(), "solo la pelea actual va en rojo");
            assertEquals("8", ((Label) conClase(actual.get(0), "inicio-cifra-valor").get(0)).getText());
            assertTrue(conClase(raiz, "inicio-anteriores").isEmpty(), "sin eventos anteriores no hay lista");
            ((Button) tarjeta.get(0)).fire();
            return null;
        });
        assertEquals(List.of(ev.id()), abiertos, "abrirla lleva al evento");
    }

    @Test
    void losAnterioresListanFechaEstadoYAbrir() throws Exception {
        var coyoacan = funciones.crear("Copa Coyoacán 2026", LocalDate.of(2026, 4, 12), 3, 3, peleas(2));
        var juvenil = funciones.crear("Torneo Juvenil CDMX", LocalDate.of(2026, 3, 8), 3, 3, peleas(1));
        var actual = funciones.crear("Velada de mayo", LocalDate.of(2026, 5, 17), 3, 3, peleas(3));
        var pantalla = pantalla(new ArrayList<>());
        FxTest.onFx(() -> {
            var raiz = pantalla.build();
            var t = texts(raiz);
            assertTrue(t.contains("ANTERIORES"), t.toString());
            var lista = conClase(raiz, "inicio-anteriores");
            assertEquals(1, lista.size());
            var filas = conClase(lista.get(0), "inicio-fila");
            assertEquals(2, filas.size(), "una fila por evento anterior, sin el que está en curso");
            var primera = texts(filas.get(0));
            assertTrue(primera.contains("Torneo Juvenil CDMX"), primera.toString()); // creado después: va primero
            assertTrue(primera.contains("8 mar 2026"), primera.toString());
            assertTrue(primera.contains("Cerrada"), "sin torneo, el estado de siempre: " + primera);
            assertTrue(primera.contains("1 pelea"), primera.toString());
            assertTrue(primera.stream().noneMatch(x -> x.contains("cerrada ") || x.endsWith("cerradas")),
                    "un evento «Cerrada» no dice «0 cerradas»: " + primera);
            assertTrue(primera.contains("Abrir"), primera.toString());
            var segunda = texts(filas.get(1));
            assertTrue(segunda.contains("Copa Coyoacán 2026"), segunda.toString());
            assertTrue(segunda.contains("12 abr 2026"), segunda.toString());
            assertEquals(1, conClase(filas.get(0), "inicio-punto").size(), "el estado lleva su punto");
            assertFalse(t.contains("Ver cartelera"), "un evento anterior se abre, no solo se consulta");
            return null;
        });
        assertNotNull(coyoacan);
        assertNotNull(juvenil);
        assertNotNull(actual);
    }

    @Test
    void abrirUnoAnteriorLoDejaComoElEventoAbierto() throws Exception {
        var viejo = funciones.crear("Copa Coyoacán 2026", LocalDate.of(2026, 4, 12), 3, 3, peleas(2));
        var nuevo = funciones.crear("Velada de mayo", LocalDate.of(2026, 5, 17), 3, 3, peleas(3));
        var screens = new Screens<Node>();
        var fue = new ArrayList<String>();
        var routes = InicioScreen.register(screens, query, funciones, fue::add);
        var inicio = new InicioScreen(query, routes::open, routes::nuevo); // lee directo, sin hilo de fondo
        FxTest.onFx(() -> {
            var raiz = inicio.build();
            var filas = conClase(raiz, "inicio-fila");
            assertEquals(1, filas.size());
            ((Button) filas.get(0)).fire();
            assertEquals(List.of(FuncionScreen.ID), fue, "«Abrir» lleva a Evento");
            assertEquals(viejo.id(), routes.abierto(), "el de la fila");
            routes.open(nuevo.id()); // de vuelta al otro
            ((Button) conClase(raiz, "inicio-curso").get(0)).fire();
            return null;
        });
        assertEquals(List.of(FuncionScreen.ID, FuncionScreen.ID, FuncionScreen.ID), fue, "la tarjeta abre el evento");
        funciones.siguiente(nuevo.id());
        routes.open(nuevo.id());
        routes.terminos();
        assertEquals(List.of(FuncionScreen.ID, FuncionScreen.ID, FuncionScreen.ID, RoundsScreen.ID, TermsScreen.ID),
                fue);
    }

    @Test
    void sinEventoEnCursoNoHayTarjeta() throws Exception {
        // El más reciente ya cerró todas sus peleas: no hay evento en curso, todos son anteriores.
        var viejo = funciones.crear("Copa Coyoacán 2026", LocalDate.of(2026, 4, 12), 3, 3, peleas(1));
        var ultimo = funciones.crear("Velada de mayo", LocalDate.of(2026, 5, 17), 3, 3, peleas(2));
        var repo = new PeleaRepository(db);
        for (int i = 0; i < 2; i++) {
            repo.updateEstado(funciones.siguiente(ultimo.id()).id(), EstadoPelea.CERRADA);
        }
        assertFalse(query.eventos().get(0).enCurso());
        var pantalla = pantalla(new ArrayList<>());
        FxTest.onFx(() -> {
            var raiz = pantalla.build();
            assertTrue(conClase(raiz, "inicio-curso").isEmpty(), "sin evento en curso no hay tarjeta");
            var filas = conClase(raiz, "inicio-fila");
            assertEquals(2, filas.size(), "los dos eventos van en ANTERIORES");
            assertTrue(texts(filas.get(0)).contains("Velada de mayo"));
            assertTrue(texts(filas.get(0)).contains("Abrir"), "el reciente se abre en su evento");
            assertTrue(texts(filas.get(1)).contains("Abrir"));
            return null;
        });
        assertNotNull(viejo);
    }

    @Test
    void sinEventosMuestraElEstadoVacioYSigueOfreciendoNuevoEvento() throws Exception {
        var pantalla = pantalla(new ArrayList<>());
        FxTest.onFx(() -> {
            var raiz = pantalla.build();
            var t = texts(raiz);
            assertTrue(t.contains("Aún no hay eventos."), t.toString());
            assertTrue(t.contains("Crea tu primer evento con Nuevo evento."), t.toString());
            assertTrue(conClase(raiz, "inicio-curso").isEmpty());
            assertTrue(conClase(raiz, "inicio-anteriores").isEmpty());
            assertTrue(conClase(raiz, "empty-state").size() == 1, "el estado vacío de siempre");
            assertEquals("Nuevo evento", boton(raiz, "Nuevo evento").getText());
            return null;
        });
    }

    /** Capturas de Eventos a 1280×800 en claro y oscuro (solo con SIGEBOX_SCREENSHOTS): con y sin la barra lateral. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasEnLosDosTemas() throws Exception {
        // La maqueta (central p.1): Velada de mayo con 12 peleas, 7 cerradas y la 8 abierta, y tres anteriores.
        funciones.crear("Función de enero", LocalDate.of(2026, 1, 25), 3, 3, peleas(2));
        funciones.crear("Torneo Juvenil CDMX", LocalDate.of(2026, 3, 8), 3, 3, peleas(1));
        funciones.crear("Copa Coyoacán 2026", LocalDate.of(2026, 4, 12), 3, 3, peleas(2));
        var mayo = funciones.crear("Velada de mayo", LocalDate.of(2026, 5, 17), 3, 3, peleas(12));
        cerrar(mayo.id(), 7);
        capturarEnLosDosTemas("inicio-v7-1280", true);
    }

    /** «Sin evento en curso»: el más reciente ya cerró todas sus peleas y no hay tarjeta. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasSinEventoEnCurso() throws Exception {
        funciones.crear("Función de enero", LocalDate.of(2026, 1, 25), 3, 3, peleas(2));
        funciones.crear("Copa Coyoacán 2026", LocalDate.of(2026, 4, 12), 3, 3, peleas(2));
        var mayo = funciones.crear("Velada de mayo", LocalDate.of(2026, 5, 17), 3, 3, peleas(2));
        var repo = new PeleaRepository(db);
        for (int i = 0; i < 2; i++) {
            repo.updateEstado(funciones.siguiente(mayo.id()).id(), EstadoPelea.CERRADA);
        }
        capturarEnLosDosTemas("inicio-v7-1280-sin-evento-en-curso", false);
    }

    /** «Sin eventos»: el estado vacío de siempre, con «+ Nuevo evento». */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasSinEventos() throws Exception {
        capturarEnLosDosTemas("inicio-v7-1280-sin-eventos", false);
    }

    private void capturarEnLosDosTemas(String base, boolean tambienConBarraLateral) throws Exception {
        var salida = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(salida);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        for (var modo : Theme.Mode.values()) {
            if (Theme.mode() != modo) {
                Theme.toggle();
            }
            var tema = modo == Theme.Mode.LIGHT ? "claro" : "oscuro";
            capturar(salida.resolve(base + "-" + tema + ".png"), false);
            if (tambienConBarraLateral) {
                capturar(salida.resolve(base + "-" + tema + "-con-barra-lateral.png"), true);
            }
        }
        Theme.setReducedMotion(null);
    }

    private void capturar(Path archivo, boolean conBarra) throws Exception {
        var img = FxTest.onFx(() -> {
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            var pantalla = new InicioScreen(query, x -> { }, () -> { }).build();
            pantalla.getStyleClass().add("screen");
            var columna = new VBox(pantalla);
            columna.getStyleClass().add("content");
            columna.setAlignment(Pos.TOP_CENTER);
            raiz.setCenter(columna);
            if (conBarra) {
                var barra = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, id -> { });
                Nav.apply(barra, InicioScreen.ID);
                raiz.setLeft(barra);
            }
            var escena = new Scene(raiz, 1280, 800);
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
        ImageIO.write(buf, "png", archivo.toFile());
    }
}
