package com.sigebox.central.ui.inicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import com.sigebox.central.ui.theme.Theme;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import javax.imageio.ImageIO;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-094 (spec 012 §F): Inicio dice el avance de cada evento con las peleas del torneo. Datos inventados. */
class InicioTorneoTest {

    private static final String EVENTO = "ev-inicio";

    /** Cinco inscritos en una división: 4 combates (un bye en la primera ronda). */
    private static final List<FilaConcentrado> UNA_DIVISION = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Elia Ficticia Cinco", "Club Centro", "Femenil", "SUB 15", "54"));

    /** Más una segunda división de dos inscritos: 1 combate más. */
    private static final List<FilaConcentrado> DOS_DIVISIONES = concat(UNA_DIVISION, List.of(
            FilaConcentrado.cruda(7, "Hugo Ficticio Seis", "Club Norte", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(8, "Ivan Ficticio Siete", "Club Sur", "Varonil", "SUB 15", "60")));

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private SesionService sesiones;
    private PeleasDelEvento peleas;
    private FuncionService funciones;
    private InicioQuery query;

    @BeforeEach
    void abrir() {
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
    }

    @AfterEach
    void cerrar() {
        db.close();
    }

    private static List<FilaConcentrado> concat(List<FilaConcentrado> a, List<FilaConcentrado> b) {
        var out = new ArrayList<>(a);
        out.addAll(b);
        return List.copyOf(out);
    }

    /** Crea un evento de torneo con su concentrado, sus divisiones y su sorteo. */
    private String torneoDe(String nombre, List<FilaConcentrado> filas) {
        var f = funciones.crear(nombre, LocalDate.of(2026, 12, 20), 3, 3, List.of());
        torneo.revisar(f.id(), filas);
        torneo.confirmar(f.id());
        torneo.divisiones(f.id()).forEach(d -> torneo.sortear(f.id(), d.id()));
        return f.id();
    }

    private void resolverUna(String evento) {
        var siguiente = peleas.siguiente(evento).orElseThrow(() -> new AssertionError("sin siguiente pelea"));
        sesiones.capturarPapel(evento, siguiente.combateId(), Ganador.ROJA, Metodo.WP, null, new Votos(3, 0));
    }

    private InicioQuery.Evento fila(String id) {
        return query.eventos().stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void cadaEventoDiceSinEmpezarEnCursoOTerminadoSegunSusPeleas() {
        var id = torneoDe("Copa Inventada", UNA_DIVISION);
        assertEquals("Sin empezar", fila(id).estado());
        resolverUna(id);
        assertEquals("En curso", fila(id).estado());
        while (!peleas.resueltas(id)) {
            assertEquals("En curso", fila(id).estado());
            resolverUna(id);
        }
        assertEquals("Terminado", fila(id).estado());
    }

    @Test
    void elResumenDiceLasPeleasResueltasDeLasDelEventoYSusDivisiones() {
        var uno = torneoDe("Copa de una división", UNA_DIVISION);
        assertEquals("0 de 4 peleas · 1 división", fila(uno).resumen());
        resolverUna(uno);
        assertEquals("1 de 4 peleas · 1 división", fila(uno).resumen());
        assertEquals("En curso", fila(uno).estado(), "1 combate en papel y 3 por pelear: En curso · 1 de 4 peleas");

        var dos = torneoDe("Copa de dos divisiones", DOS_DIVISIONES);
        assertEquals("0 de 5 peleas · 2 divisiones", fila(dos).resumen());
        resolverUna(dos);
        assertEquals("1 de 5 peleas · 2 divisiones", fila(dos).resumen());
    }

    @Test
    void unEventoAnteriorSeVeComoHoy() {
        var viejo = funciones.crear("Velada vieja", LocalDate.of(2026, 5, 1), 4, 3,
                List.of(new Esquinas("Ana", "Bea"), new Esquinas("Caro", "Dani"), new Esquinas("Eli", "Fer")));
        var fila = fila(viejo.id());
        assertEquals("3 peleas · 0 cerradas", fila.resumen());
        assertNull(fila.estado(), "sin estado: un evento anterior no es del torneo");
        // Y sin las peleas del evento a la mano, un evento de torneo tampoco cambia.
        var sinPeleas = new InicioQuery(db, funciones);
        assertNull(sinPeleas.eventos().get(0).estado());
    }

    @Test
    void laPantallaMuestraElEstadoYElAvanceDeCadaEvento() throws Exception {
        var id = torneoDe("Copa Inventada", UNA_DIVISION);
        resolverUna(id);
        funciones.crear("Velada vieja", LocalDate.of(2026, 5, 1), 4, 3, List.of(new Esquinas("Ana", "Bea")));
        var pantalla = new InicioScreen(query, x -> { }, () -> { });
        FxTest.onFx(() -> {
            var textos = textos(pantalla.build());
            assertTrue(textos.contains("En curso"), textos.toString());
            assertTrue(textos.contains("1 de 4 peleas · 1 división"), textos.toString());
            assertTrue(textos.contains("1 pelea · 0 cerradas"), "el evento anterior se ve como hoy: " + textos);
            assertTrue(textos.stream().noneMatch(t -> t.equals("Sin empezar") || t.equals("Terminado")), textos.toString());
            return null;
        });
    }

    /** Capturas de Inicio a 1280×800 en los dos temas (solo con SIGEBOX_SCREENSHOTS). */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaInicioConLosTresEstados() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var viejo = funciones.crear("Velada de mayo", LocalDate.of(2026, 5, 1), 6, 3,
                List.of(new Esquinas("Ana Torres", "Bea Ruiz"), new Esquinas("Caro Díaz", "Dani Gil")));
        var terminado = torneoDe("Copa Terminada", UNA_DIVISION);
        while (!peleas.resueltas(terminado)) {
            resolverUna(terminado);
        }
        var enCurso = torneoDe("Copa en curso", DOS_DIVISIONES);
        resolverUna(enCurso);
        torneoDe("Copa por empezar", UNA_DIVISION);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        for (var mode : Theme.Mode.values()) {
            if (Theme.mode() != mode) {
                Theme.toggle();
            }
            var img = FxTest.onFx(() -> {
                var root = new StackPane();
                root.getStyleClass().add("app-root");
                var pantalla = new InicioScreen(query, x -> { }, () -> { }).build();
                pantalla.getStyleClass().add("screen");
                var col = new VBox(pantalla);
                col.getStyleClass().add("content");
                root.getChildren().add(col);
                var scene = new Scene(root, 1280, 800);
                Theme.apply(scene);
                root.applyCss();
                root.layout();
                root.applyCss();
                root.layout();
                return scene.snapshot(null);
            });
            var buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < buf.getHeight(); y++) {
                for (int x = 0; x < buf.getWidth(); x++) {
                    buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                }
            }
            ImageIO.write(buf, "png", out.resolve("inicio-torneo-1280-"
                    + (mode == Theme.Mode.LIGHT ? "claro" : "oscuro") + ".png").toFile());
        }
        Theme.setReducedMotion(null);
        assertTrue(viejo.id() != null);
    }

    private static List<String> textos(Node raiz) {
        var out = new ArrayList<String>();
        recorrer(raiz, out);
        return out;
    }

    private static void recorrer(Node n, List<String> out) {
        if (n instanceof Label l && l.getText() != null) {
            out.add(l.getText());
        }
        if (n instanceof javafx.scene.control.Labeled l && l.getGraphic() != null) {
            recorrer(l.getGraphic(), out); // sin escena el botón aún no tiene skin con su gráfico
        }
        if (n instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> recorrer(c, out));
        }
    }
}
