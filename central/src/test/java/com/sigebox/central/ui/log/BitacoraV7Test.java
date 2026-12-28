package com.sigebox.central.ui.log;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.EventLog;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.help.HelpButton;
import com.sigebox.central.ui.help.HelpPanel;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.terms.TermsGate;
import com.sigebox.central.ui.terms.TermsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-136 · Bitácora, Términos y Ayuda v7 (docs/design/v7.md §8.4, recetas 17 a 19). Se mide sobre la ventana mínima
 * (1100 × 700, con la barra de 232 px), en claro y en oscuro. Datos inventados.
 */
class BitacoraV7Test {

    private static final double BARRA = 232;

    @TempDir
    Path dir;

    private Database db;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrir() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        enFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        enFx(() -> {
            HelpPanel.estado(null);
            Theme.setReducedMotion(null);
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
        db.close();
    }

    /** Corre en el hilo de JavaFX y relanza aquí también los {@link AssertionError}, que {@code onFx} perdería. */
    private static <T> T enFx(Callable<T> trabajo) throws Exception {
        var fallo = new AssertionError[1];
        T out = FxTest.onFx(() -> {
            try {
                return trabajo.call();
            } catch (AssertionError e) {
                fallo[0] = e;
                return null;
            }
        });
        if (fallo[0] != null) {
            throw fallo[0];
        }
        return out;
    }

    /** La ventana de la app a su medida mínima: barra a la izquierda y la pantalla en su columna con desplazamiento. */
    private static BorderPane ventana(Node pantalla) {
        var barra = new Region();
        barra.setMinWidth(BARRA);
        barra.setPrefWidth(BARRA);
        var pagina = new VBox(pantalla);
        pagina.getStyleClass().add("content");
        var scroll = new ScrollPane(pagina);
        scroll.setFitToWidth(true);
        var raiz = new BorderPane(new StackPane(scroll));
        raiz.getStyleClass().add("app-root");
        raiz.setLeft(barra);
        Theme.apply(new Scene(raiz, 1100, 700));
        medir(raiz);
        return raiz;
    }

    private static void medir(Parent raiz) {
        for (int i = 0; i < 3; i++) { // la tabla reparte sus columnas en el segundo pase
            raiz.applyCss();
            raiz.layout();
        }
    }

    private static List<Node> todos(Node nodo) {
        var out = new ArrayList<Node>();
        out.add(nodo);
        if (nodo instanceof Labeled l && l.getGraphic() != null && !(l.getChildrenUnmodifiable().contains(l.getGraphic()))) {
            out.addAll(todos(l.getGraphic()));
        }
        if (nodo instanceof ScrollPane s && s.getContent() != null) {
            out.addAll(todos(s.getContent()));
        } else if (nodo instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(todos(c)));
        }
        return out;
    }

    private static <T extends Node> List<T> deTipo(Node raiz, Class<T> tipo) {
        return todos(raiz).stream().filter(tipo::isInstance).map(tipo::cast).toList();
    }

    private static List<Node> conClase(Node raiz, String clase) {
        return todos(raiz).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
    }

    private static Color fondo(Region r) {
        return r.getBackground() == null ? null : (Color) r.getBackground().getFills().get(0).getFill();
    }

    private static Button boton(Node raiz, String texto) {
        return deTipo(raiz, Button.class).stream().filter(b -> texto.equals(b.getText())).findFirst().orElseThrow();
    }

    private static void todoEnMontserrat(Node raiz) {
        for (var l : deTipo(raiz, Labeled.class)) {
            // El título de cada paso de la ayuda sigue en Inter Bold: lo fija HelpRedisenoTest.
            if (l.getText() != null && !l.getText().isBlank() && !l.getStyleClass().contains("help-step-title")) {
                assertTrue(l.getFont().getFamily().startsWith("Montserrat"), l.getText() + ": " + l.getFont());
            }
        }
    }

    /** Datos inventados del torneo de la prueba (como en {@code LogEventoTest}): tres divisiones de 4, 4 y 2 lugares. */
    private static final String EVENTO_TORNEO = "ev-bitacora-v7";
    private static final List<FilaConcentrado> FILAS = List.of(
            FilaConcentrado.cruda(2, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(3, "Berta Ficticia Dos", "Club Sur", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(4, "Carla Ficticia Tres", "Club Este", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(5, "Dora Ficticia Cuatro", "Club Oeste", "Femenil", "SUB 15", "54"),
            FilaConcentrado.cruda(6, "Elio Ficticio Cinco", "Club Norte", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(7, "Fito Ficticio Seis", "Club Sur", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(8, "Gael Ficticio Siete", "Club Este", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(9, "Hugo Ficticio Ocho", "Club Oeste", "Varonil", "SUB 15", "60"),
            FilaConcentrado.cruda(10, "Ivo Ficticio Nueve", "Club Norte", "Varonil", "SUB 15", "66"),
            FilaConcentrado.cruda(11, "Joel Ficticio Diez", "Club Sur", "Varonil", "SUB 15", "66"));

    /** La consulta del torneo, sembrada la primera vez; cada pantalla nueva se arma sobre ella. */
    private LogQuery consultaDelTorneo;

    /** Un torneo con tres divisiones sorteadas y un resultado de papel: el caso más ancho de la bitácora. */
    private Node bitacoraConDivisiones() {
        if (consultaDelTorneo == null) {
            new FuncionRepository(db).save(
                    new FuncionRepository.FuncionRow(EVENTO_TORNEO, "Copa inventada", "2026-12-21", 3, 3));
            var torneo = new TorneoService(db, () -> 11L);
            torneo.revisar(EVENTO_TORNEO, FILAS);
            torneo.confirmar(EVENTO_TORNEO);
            for (var d : torneo.divisiones(EVENTO_TORNEO)) {
                torneo.sortear(EVENTO_TORNEO, d.id());
            }
            var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 21));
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
            var peleas = new PeleasDelEvento(db, torneo, combates, sesiones, new FuncionService(db, fights));
            sesiones.capturarPapel(EVENTO_TORNEO, peleas.peleas(EVENTO_TORNEO).get(0).combateId(), Ganador.ROJA,
                    Metodo.RSC, 1, null);
            consultaDelTorneo = new LogQuery(db, () -> Optional.of(EVENTO_TORNEO), peleas);
        }
        return LogScreen.build(consultaDelTorneo, LiveRefresh.DIRECT);
    }

    /** Siembra la base una sola vez por prueba (la segunda llamada solo vuelve a armar la pantalla). */
    private boolean sembrada;

    private Node bitacora(int eventos) {
        if (!sembrada) {
            sembrada = true;
            var funciones = new FuncionService(db,
                    new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20)));
            var id = funciones.crear(10, 3, List.of(new Esquinas("Valentina Inventada del Norte", "Mariana Supuesta del Sur"))).id();
            var pelea = funciones.siguiente(id);
            for (int i = 0; i < eventos; i++) {
                new EventLog(db).append(pelea.id(), "JOIN_APPROVED", "lugar " + (i + 1));
            }
        }
        return LogScreen.build(new LogQuery(db), LiveRefresh.DIRECT);
    }

    @Test
    void laBitacoraUsaLaTablaV7() throws Exception {
        var pantalla = enFx(() -> bitacora(12));
        enFx(() -> {
            var raiz = ventana(pantalla);
            var header = deTipo(raiz, PageHeader.class).get(0);
            assertEquals("EVENTO", header.eyebrowText());
            assertEquals("Bitácora", header.titleText());

            var tabla = deTipo(raiz, TableView.class).get(0);
            assertTrue(tabla.getStyleClass().contains("bitacora-tabla"), tabla.getStyleClass().toString());
            assertEquals(48, deTipo(tabla, TableRow.class).get(0).getHeight(), 0.5, "filas de 48 px (§5.5)");
            todoEnMontserrat(raiz);
            assertEquals(0, conClase(raiz, "accion-principal").size(), "la pantalla solo consulta: sin acción roja");

            var punto = conClase(tabla, "bitacora-punto");
            assertFalse(punto.isEmpty(), "el tipo lleva punto y texto (§5.6)");
            assertEquals(8, ((Region) punto.get(0)).getWidth(), 0.5);
            return null;
        });
    }

    @Test
    void a1100SeVenLasCuatroColumnasYLaCuentaEnUnaLinea() throws Exception {
        var pantalla = enFx(() -> bitacora(12));
        enFx(() -> {
            var raiz = ventana(pantalla);
            var tabla = deTipo(raiz, TableView.class).get(0);
            double ancho = 0;
            for (var c : tabla.getColumns()) {
                ancho += ((javafx.scene.control.TableColumn<?, ?>) c).getWidth();
            }
            assertTrue(ancho <= tabla.getWidth(), "columnas " + ancho + " en una tabla de " + tabla.getWidth());
            var cuenta = (Label) conClase(raiz, "bitacora-cuenta").get(0);
            assertTrue(cuenta.getText().endsWith(" eventos"), cuenta.getText());
            assertTrue(cuenta.getHeight() < 30, "la cuenta va en una línea: " + cuenta.getHeight());
            assertTrue(cuenta.getWidth() >= cuenta.prefWidth(-1) - 0.5, "la cuenta no se corta");
            var limites = cuenta.localToScene(cuenta.getBoundsInLocal());
            assertTrue(limites.getMaxX() <= 1100, limites.toString());
            return null;
        });
    }

    /** Con divisiones son tres filtros: en 1100 px caben en su fila junto con la cuenta, y el tipo largo no se corta. */
    @Test
    void conDivisionesLosTresFiltrosYLaCuentaCabenEnUnaFila() throws Exception {
        var pantalla = enFx(this::bitacoraConDivisiones);
        enFx(() -> {
            var raiz = ventana(pantalla);
            var fila = (HBox) conClase(raiz, "bitacora-filtros").get(0);
            assertEquals(3, deTipo(fila, ComboBox.class).size(), "Pelea, División y Tipo");
            for (var hijo : fila.getChildren()) {
                assertTrue(hijo.getBoundsInParent().getMaxX() <= fila.getWidth() + 0.5,
                        hijo.getStyleClass() + " se sale de la fila: " + hijo.getBoundsInParent());
            }
            for (var combo : deTipo(fila, ComboBox.class)) {
                assertTrue(combo.getWidth() >= 110 - 0.5, "un filtro no cabe: " + combo.getWidth());
            }
            var cuenta = (Label) conClase(raiz, "bitacora-cuenta").get(0);
            assertTrue(cuenta.getHeight() < 30, "la cuenta va en una línea: " + cuenta.getHeight());
            var tabla = deTipo(raiz, TableView.class).get(0);
            // Cada tipo (con su punto, v7 §5.6) se pinta completo: lo que se ve, con «…» si se corta, contra el texto.
            var tipos = deTipo(tabla, Label.class).stream().filter(l -> l.getStyleClass().contains("chip")).toList();
            assertTrue(tipos.stream().anyMatch(l -> l.getText().contains("papel")), "falta el tipo del papel");
            assertTrue(tipos.stream().anyMatch(l -> l.getText().startsWith("Divisiones creadas")), "falta el tipo más largo");
            for (var tipo : tipos) {
                var pintado = deTipo(tipo, javafx.scene.text.Text.class).get(0).getText();
                assertEquals(tipo.getText(), pintado, "el tipo se corta: " + tipo.getText());
            }
            return null;
        });
    }

    /** Error (§5.14 «Atención»): si la primera lectura falla, la pantalla lo dice y deja reintentar. */
    @Test
    void siLaPrimeraLecturaFallaLoDiceYDejaReintentar() throws Exception {
        var rota = Database.open(dir.resolve("rota.db"));
        var consulta = new LogQuery(rota);
        rota.close();
        var pantalla = enFx(() -> LogScreen.build(consulta, LiveRefresh.DIRECT));
        enFx(() -> null); // deja correr el aviso que la lectura fallida pone en el hilo de JavaFX
        enFx(() -> {
            var raiz = ventana(pantalla);
            var aviso = conClase(raiz, "bitacora-aviso");
            assertEquals(1, aviso.size(), "falta el aviso de la lectura");
            assertEquals("No se pudo leer la bitácora.", deTipo(aviso.get(0), Label.class).get(0).getText());
            assertEquals("Reintentar", boton(raiz, "Reintentar").getText());
            return null;
        });
    }

    /** Cargando (v7 §8.4): el esqueleto usa la línea v7 en los dos temas, no el gris cálido de la v5. */
    @Test
    void elEsqueletoDeCargaUsaLaLineaV7EnLosDosTemas() throws Exception {
        for (var modo : Theme.Mode.values()) {
            var linea = Color.web(modo == Theme.Mode.LIGHT ? "#E5E9EE" : "#2A4470");
            enFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                var raiz = ventana(LogScreen.build(new LogQuery(db), lectura -> { })); // la lectura no llega
                var bloques = conClase(raiz, "skeleton-line");
                assertFalse(bloques.isEmpty(), "falta el esqueleto de carga");
                for (var bloque : bloques) {
                    assertEquals(linea, fondo((Region) bloque), modo + ": el esqueleto");
                }
                return null;
            });
        }
    }

    /** Error (§8.4, §5.15): «Reintentar» es el contorno v7 de Términos, en reposo y con foco, en los dos temas. */
    @Test
    void reintentarEsElContornoV7EnLosDosTemas() throws Exception {
        var rota = Database.open(dir.resolve("rota-boton.db"));
        var consulta = new LogQuery(rota);
        rota.close();
        for (var modo : Theme.Mode.values()) {
            boolean claro = modo == Theme.Mode.LIGHT;
            var superficie = Color.web(claro ? "#FFFFFF" : "#132B52");
            var campo = Color.web(claro ? "#6B7385" : "#8794AD");
            var texto = Color.web(claro ? "#0A1F44" : "#F3F5F9");
            enFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                return null;
            });
            var pantalla = enFx(() -> LogScreen.build(consulta, LiveRefresh.DIRECT));
            enFx(() -> null); // el aviso llega en el hilo de JavaFX
            enFx(() -> {
                var raiz = ventana(pantalla);
                var b = boton(raiz, "Reintentar");
                assertEquals(superficie, fondo(b), modo + ": relleno");
                assertEquals(campo, (Color) b.getBorder().getStrokes().get(0).getTopStroke(), modo + ": borde");
                assertEquals(texto, b.getTextFill(), modo + ": texto");
                assertEquals(1.5, b.getBorder().getStrokes().get(0).getWidths().getTop(), 0.01, "borde de 1,5 px");
                var ventanaReal = new Stage(); // el foco solo se pinta con la escena mostrada
                ventanaReal.setScene(raiz.getScene());
                ventanaReal.show();
                b.requestFocus();
                medir(raiz);
                assertEquals(texto, (Color) b.getBorder().getStrokes().get(0).getTopStroke(), modo + ": foco");
                assertEquals(2, b.getBorder().getStrokes().get(0).getWidths().getTop(), 0.01, "foco de 2 px");
                ventanaReal.close();
                return null;
            });
        }
    }

    /** Error con datos en pantalla: el aviso queda encima y la tabla conserva lo que ya mostraba. */
    @Test
    void conDatosUnFalloNoVaciaLaTabla() throws Exception {
        var caida = Database.open(dir.resolve("caida.db"));
        new EventLog(caida).append(null, "APP_START", "arranque");
        var consulta = new LogQuery(caida);
        var pantalla = enFx(() -> LogScreen.build(consulta, LiveRefresh.DIRECT));
        enFx(() -> null);
        var filas = new int[1];
        enFx(() -> {
            var raiz = ventana(pantalla);
            assertEquals(0, conClase(raiz, "bitacora-aviso").size());
            filas[0] = deTipo(raiz, TableView.class).get(0).getItems().size();
            caida.close();
            deTipo(raiz, ComboBox.class).get(0).getOnAction().handle(new ActionEvent()); // vuelve a leer: falla
            return null;
        });
        enFx(() -> null); // deja correr el aviso
        enFx(() -> {
            var raiz = ventana(pantalla);
            assertEquals(1, conClase(raiz, "bitacora-aviso").size(), "el fallo se avisa");
            assertEquals(filas[0], deTipo(raiz, TableView.class).get(0).getItems().size(), "la tabla conserva sus filas");
            return null;
        });
    }

    @Test
    void sinEventosConEseFiltroLaTablaLoDice() throws Exception {
        var pantalla = enFx(() -> LogScreen.build(new LogQuery(db), LiveRefresh.DIRECT));
        enFx(() -> {
            var raiz = ventana(pantalla);
            var tabla = deTipo(raiz, TableView.class).get(0);
            assertTrue(tabla.getPlaceholder() instanceof Label, "falta el estado vacío");
            assertEquals("Todavía no hay nada en la bitácora.", ((Label) tabla.getPlaceholder()).getText());
            return null;
        });
        var filtrada = enFx(() -> bitacora(2));
        enFx(() -> {
            var raiz = ventana(filtrada);
            @SuppressWarnings("unchecked")
            var combos = (List<ComboBox<String>>) (List<?>) deTipo(raiz, ComboBox.class);
            var pelea = combos.get(0);
            pelea.setValue(pelea.getItems().get(pelea.getItems().size() - 1));
            combos.get(2).getItems().add("SORTEO");
            combos.get(2).setValue("SORTEO");
            medir(raiz);
            var tabla = deTipo(raiz, TableView.class).get(0);
            assertEquals("Ningún evento con esos filtros.", ((Label) tabla.getPlaceholder()).getText());
            return null;
        });
    }

    private Node terminos() {
        var screens = new Screens<Node>();
        TermsScreen.register(screens, new TermsGate(db), () -> { });
        return screens.all().iterator().next().factory().get();
    }

    @Test
    void terminosYAyudaUsanMontserratYTokens() throws Exception {
        for (var modo : Theme.Mode.values()) {
            boolean claro = modo == Theme.Mode.LIGHT;
            var superficie = Color.web(claro ? "#FFFFFF" : "#132B52");
            var marino = Color.web(claro ? "#0A1F44" : "#1D3A6B");
            enFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                var raiz = ventana(terminos());
                todoEnMontserrat(raiz);
                var titulo = (Label) conClase(raiz, "screen-title").get(0);
                assertEquals("ANTES DE EMPEZAR", titulo.getText());
                assertEquals(3, conClase(raiz, "terminos-seccion").size(), "cada sección con su título");
                assertEquals(superficie, fondo((Region) conClase(raiz, "terminos-tarjeta").get(0)));
                var aceptar = boton(raiz, "Aceptar y continuar");
                assertTrue(aceptar.isDisabled());
                assertEquals(1, aceptar.getOpacity(), 0.01, "deshabilitado se lee: gris sobre gris suave, no transparente");
                assertEquals(Color.web(claro ? "#D7DBE2" : "#252F40"), fondo(aceptar));
                for (var texto : List.of("Aceptar y continuar", "No acepto (salir)")) {
                    var b = boton(raiz, texto);
                    var limites = b.localToScene(b.getBoundsInLocal());
                    assertTrue(limites.getMaxY() <= 700, texto + " queda visible sin desplazarse: " + limites);
                }
                deTipo(raiz, javafx.scene.control.CheckBox.class).get(0).setSelected(true);
                medir(raiz);
                assertEquals(marino, fondo(aceptar), "aceptar va en marino");

                HelpPanel.estado(() -> new HelpPanel.Estado("192.168.43.1:8765", 2, 3));
                var abrir = HelpButton.reconnect();
                var ayuda = ventana(new VBox(abrir));
                abrir.fire();
                medir(ayuda);
                var panel = (HelpPanel) ayuda.getRight();
                assertEquals(superficie, fondo(panel));
                todoEnMontserrat(panel);
                var numero = (Label) conClase(panel, "help-number").get(0);
                assertEquals(Color.web(claro ? "#0A1F44" : "#F3F5F9"), numero.getTextFill(), "números en texto, sin dorado");
                assertEquals(marino, fondo(panel.closeButton()));
                return null;
            });
        }
    }

    /** Ayuda, v7 §5.6 y §5.2: el punto de jueces mide 8 px y su color dice el estado (ámbar si faltan jueces). */
    @Test
    void elPuntoDeJuecesEsDeOchoPxYSuColorDiceElEstado() throws Exception {
        enFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            HelpPanel.estado(() -> new HelpPanel.Estado("192.168.43.1:8765", 2, 3));
            var abrir = HelpButton.reconnect();
            var raiz = ventana(new VBox(abrir));
            abrir.fire();
            medir(raiz);
            var punto = (javafx.scene.shape.Circle) conClase(raiz.getRight(), "dot").get(0);
            assertEquals(8, punto.getRadius() * 2, 0.5, "el punto mide 8 px");
            assertEquals(Color.web("#6A421D"), punto.getFill(), "2 de 3: faltan jueces, ámbar");
            HelpPanel.estado(() -> new HelpPanel.Estado("192.168.43.1:8765", 3, 3));
            ((HelpPanel) raiz.getRight()).close();
            abrir.fire();
            medir(raiz);
            var todos = (javafx.scene.shape.Circle) conClase(raiz.getRight(), "dot").get(0);
            assertEquals(Color.web("#285130"), todos.getFill(), "3 de 3: verde");
            return null;
        });
    }

    @Test
    void laAyudaNoAplastaLaPantallaDeAtras() throws Exception {
        enFx(() -> {
            var abrir = HelpButton.reconnect();
            var raiz = ventana(new VBox(abrir));
            var centro = (Region) raiz.getCenter();
            double antes = centro.getWidth();
            double x = centro.getLayoutX();
            abrir.fire();
            medir(raiz);
            assertEquals(antes, centro.getWidth(), 0.5, "la pantalla conserva su ancho y el panel queda encima");
            assertEquals(x, centro.getLayoutX(), 0.5, "y no se mete bajo la barra");
            assertEquals(1100, raiz.getRight().getBoundsInParent().getMaxX(), 0.5);
            ((HelpPanel) raiz.getRight()).close();
            medir(raiz);
            assertEquals(antes, centro.getWidth(), 0.5);
            assertEquals(Region.USE_COMPUTED_SIZE, centro.getMinWidth(), "al cerrar no deja un ancho fijo");
            return null;
        });
    }

    /** Qué hacer con la ventana antes de capturarla. */
    private static final Consumer<BorderPane> NADA = raiz -> { };

    /**
     * Capturas DSK-136: Bitácora, Términos y Ayuda en claro y oscuro, a 1280 × 800 y 1100 × 700, más la bitácora vacía
     * y el foco por teclado. Solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}; datos inventados.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeBitacoraTerminosYAyuda() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        enFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true); // capturas quietas
            return null;
        });
        HelpPanel.estado(() -> new HelpPanel.Estado("192.168.43.1:8765", 2, 3));
        try {
            for (var tam : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
                for (var modo : Theme.Mode.values()) {
                    var sufijo = tam[0] + "x" + tam[1] + "-" + (modo == Theme.Mode.LIGHT ? "claro" : "oscuro");
                    write(out.resolve("bitacora-" + sufijo + ".png"),
                            capturar(modo, tam[0], tam[1], () -> bitacora(12), NADA, LogScreen.ID));
                    write(out.resolve("terminos-" + sufijo + ".png"),
                            capturar(modo, tam[0], tam[1], this::terminos, NADA, TermsScreen.ID));
                    write(out.resolve("ayuda-" + sufijo + ".png"),
                            capturar(modo, tam[0], tam[1], () -> bitacora(12),
                                    raiz -> HelpPanel.openIn(raiz.getLeft()), LogScreen.ID));
                }
            }
            var cerrada = Database.open(dir.resolve("cerrada.db")); // la lectura falla: la base ya está cerrada
            var consultaCerrada = new LogQuery(cerrada);
            cerrada.close();
            try (var vacia = Database.open(dir.resolve("vacia.db"))) { // sin eventos: otra base, sin los de arriba
                for (var modo : Theme.Mode.values()) {
                    var tema = modo == Theme.Mode.LIGHT ? "claro" : "oscuro";
                    write(out.resolve("bitacora-error-1100x700-" + tema + ".png"),
                            capturar(modo, 1100, 700, () -> LogScreen.build(consultaCerrada, LiveRefresh.DIRECT),
                                    NADA, LogScreen.ID));
                    write(out.resolve("bitacora-error-reintentar-foco-1100x700-" + tema + ".png"),
                            capturar(modo, 1100, 700, () -> LogScreen.build(consultaCerrada, LiveRefresh.DIRECT),
                                    raiz -> boton(raiz, "Reintentar").requestFocus(), LogScreen.ID));
                    write(out.resolve("bitacora-cargando-1100x700-" + tema + ".png"),
                            capturar(modo, 1100, 700, () -> LogScreen.build(new LogQuery(vacia), lectura -> { }),
                                    NADA, LogScreen.ID));
                    var sufijo = "1100x700-" + (modo == Theme.Mode.LIGHT ? "claro" : "oscuro");
                    write(out.resolve("bitacora-vacia-" + sufijo + ".png"),
                            capturar(modo, 1100, 700, () -> LogScreen.build(new LogQuery(vacia), LiveRefresh.DIRECT),
                                    NADA, LogScreen.ID));
                    write(out.resolve("bitacora-foco-" + sufijo + ".png"),
                            capturar(modo, 1100, 700, () -> bitacora(12),
                                    raiz -> deTipo(raiz, ComboBox.class).get(0).requestFocus(), LogScreen.ID));
                    write(out.resolve("terminos-foco-" + sufijo + ".png"),
                            capturar(modo, 1100, 700, this::terminos,
                                    raiz -> boton(raiz, "No acepto (salir)").requestFocus(), TermsScreen.ID));
                    write(out.resolve("terminos-marcada-" + sufijo + ".png"),
                            capturar(modo, 1100, 700, this::terminos,
                                    raiz -> deTipo(raiz, CheckBox.class).get(0).setSelected(true), TermsScreen.ID));
                    write(out.resolve("bitacora-tabla-foco-" + sufijo + ".png"),
                            capturar(modo, 1100, 700, () -> bitacora(12),
                                    raiz -> deTipo(raiz, TableView.class).get(0).requestFocus(), LogScreen.ID));
                    write(out.resolve("bitacora-divisiones-" + sufijo + ".png"),
                            capturar(modo, 1100, 700, this::bitacoraConDivisiones, NADA, LogScreen.ID));
                }
            }
        } finally {
            HelpPanel.estado(null);
            enFx(() -> {
                HelpPanel.estado(null);
                Theme.setReducedMotion(null);
                if (Theme.mode() != Theme.Mode.LIGHT) {
                    Theme.toggle();
                }
                return null;
            });
        }
    }

    /**
     * Muestra la pantalla dentro de la barra real de la central y devuelve la imagen de la ventana. {@code activa} es
     * el ítem de la barra que queda marcado; {@code null} deja la barra deshabilitada, como en {@code App} con Términos.
     */
    private WritableImage capturar(Theme.Mode modo, int ancho, int alto, Callable<Node> pantalla,
            Consumer<BorderPane> accion, String activa) throws Exception {
        var stage = enFx(() -> {
            if (Theme.mode() != modo) {
                Theme.toggle();
            }
            var page = new VBox(pantalla.call());
            page.getStyleClass().add("content");
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            var root = new BorderPane(new StackPane(scroll));
            root.getStyleClass().add("app-root");
            var bar = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, id -> { });
            Nav.apply(bar, activa); // como App: pasos del evento y la pantalla marcada
            bar.setDisable(TermsScreen.ID.equals(activa));
            root.setLeft(bar);
            var scene = new Scene(root, ancho, alto);
            Theme.apply(scene);
            var s = new Stage();
            s.setScene(scene);
            s.show();
            s.requestFocus();
            return s;
        });
        Thread.sleep(900); // el primer refresco de la bitácora pinta sus filas
        enFx(() -> {
            accion.accept((BorderPane) stage.getScene().getRoot());
            return null;
        });
        Thread.sleep(500);
        return enFx(() -> {
            var img = stage.getScene().snapshot(null);
            stage.close();
            return img;
        });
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
}
