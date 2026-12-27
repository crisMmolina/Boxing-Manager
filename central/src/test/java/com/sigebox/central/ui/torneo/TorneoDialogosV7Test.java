package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.boton;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.menu;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-138 · Concentrado, diálogos de torneo y animación del sorteo v7 (docs/design/v7.md §8.4, recetas 22 a 25). Se
 * mide en la columna de la ventana mínima (1100 × 700). Datos inventados.
 */
class TorneoDialogosV7Test {

    private static final String EVENTO = "ev-dialogos-v7";
    private static final double COLUMNA = 860;

    @TempDir
    Path dir;

    private Database db;
    private TorneoQuery query;
    private TorneoService torneo;

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrir() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
        query = new TorneoQuery(db, () -> Optional.of(EVENTO));
        torneo = query.torneo();
        enFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        enFx(() -> {
            Theme.setReducedMotion(null);
            tema(Theme.Mode.LIGHT);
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

    private static void tema(Theme.Mode modo) {
        if (Theme.mode() != modo) {
            Theme.toggle();
        }
    }

    private static Scene escena(Node pantalla, double ancho, double alto, String clase) {
        var raiz = new VBox(pantalla);
        raiz.getStyleClass().addAll(clase, "app-root");
        var scene = new Scene(raiz, ancho, alto);
        Theme.apply(scene);
        medir(raiz);
        return scene;
    }

    private static void medir(Parent raiz) {
        for (int i = 0; i < 2; i++) {
            raiz.applyCss();
            raiz.layout();
        }
    }

    private static List<Node> conClase(Node raiz, String clase) {
        return all(raiz).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
    }

    private static Color fondo(Node n) {
        var f = ((Region) n).getBackground();
        return f == null ? null : (Color) f.getFills().get(0).getFill();
    }

    private static Color borde(Node n) {
        return (Color) ((Region) n).getBorder().getStrokes().get(0).getTopStroke();
    }

    private static void todoEnMontserrat(Node raiz) {
        for (var n : all(raiz)) {
            if (n instanceof Labeled l && l.getText() != null && !l.getText().isBlank()) {
                assertTrue(l.getFont().getFamily().startsWith("Montserrat"), l.getText() + ": " + l.getFont());
            }
            if (n instanceof TextField t) {
                assertTrue(t.getFont().getFamily().startsWith("Montserrat"), t.getPromptText() + ": " + t.getFont());
            }
        }
    }

    /** Dos listas, una repetida, una sin peso, una apartada por la rama y una descartada. */
    private void subir() {
        torneo.revisar(EVENTO, List.of(
                FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(4, "Berta Ficticia Dos de los Montes", "Club Sur", "Femenil", "SUB 15", "54"),
                FilaConcentrado.cruda(5, "Ana Ficticia Uno", "Club Este", "Femenil", "SUB 17", "60"),
                FilaConcentrado.cruda(6, "Carlos Ficticio Tres", "Club Oeste", "Varonil", "SUB 15", null),
                FilaConcentrado.cruda(7, "Dora Ficticia Cuatro", "Club Norte", "Mixto", "SUB 15", "54"),
                FilaConcentrado.cruda(8, "Elsa Ficticia Cinco", "Club Norte", "Femenil", "SUB 15", "54")));
        torneo.descartar(EVENTO, 8);
    }

    private Node concentrado() {
        return new ConcentradoScreen(query, id -> { }, new ConcentradoScreenTest.Dialogos(), Runnable::run).build();
    }

    @Test
    void elConcentradoUsaLaTablaV7() throws Exception {
        subir();
        for (var modo : Theme.Mode.values()) {
            boolean claro = modo == Theme.Mode.LIGHT;
            enFx(() -> {
                tema(modo);
                var raiz = escena(concentrado(), COLUMNA, 900, "content").getRoot();
                var header = (PageHeader) all(raiz).stream().filter(PageHeader.class::isInstance).findFirst().orElseThrow();
                assertEquals("TORNEO", header.eyebrowText());
                todoEnMontserrat(raiz);

                var rojas = conClase(raiz, "accion-principal");
                assertEquals(1, rojas.size(), "una sola acción roja");
                assertEquals(boton(raiz, "Crear 3 divisiones").orElseThrow(), rojas.get(0));
                assertEquals(Color.web("#B22234"), fondo(rojas.get(0)));

                assertEquals(3, conClase(raiz, "concentrado-cifra").size(), "listas, por revisar y apartadas");
                var superficie = Color.web(claro ? "#FFFFFF" : "#132B52");
                assertEquals(superficie, fondo(conClase(raiz, "concentrado-tabla").get(0)));

                var puntos = conClase(raiz, "concentrado-punto");
                assertEquals(6, puntos.size(), "cada fila lleva su estado con punto (§5.6)");
                assertEquals(Color.web(claro ? "#285130" : "#8EE5AE"), fondo(puntos.get(1)), "lista: verde");
                assertEquals(Color.web(claro ? "#6A421D" : "#F2CF7A"), fondo(puntos.get(0)), "por revisar: ámbar");
                assertEquals(Color.web(claro ? "#475266" : "#C5CCD8"), fondo(puntos.get(5)), "descartada: gris");
                for (var n : all(raiz)) {
                    if (n instanceof Label l && "Femenil".equals(l.getText())) {
                        assertEquals("Femenil", ((Text) l.lookup(".text")).getText(), "a 1100 px la rama no se corta");
                    }
                }
                return null;
            });
        }
    }

    @Test
    void elFiltroYElBuscadorVanEnLaMismaLinea() throws Exception {
        subir();
        enFx(() -> {
            var raiz = escena(concentrado(), COLUMNA, 900, "content").getRoot();
            var chips = conClase(raiz, "filtro-chip");
            assertEquals(4, chips.size());
            assertEquals(1, chips.stream().filter(c -> c.getStyleClass().contains("activo")).count());
            var buscar = conClase(raiz, "concentrado-buscar").get(0);
            double y = chips.get(0).localToScene(0, 0).getY();
            for (var n : List.of(chips.get(3), buscar, boton(raiz, "Agregar fila").orElseThrow())) {
                assertEquals(y, n.localToScene(0, 0).getY(), 1, "en la misma línea: " + n);
                assertTrue(n.localToScene(n.getBoundsInLocal()).getMaxX() <= COLUMNA, "no se sale: " + n);
            }
            return null;
        });
    }

    @Test
    void lasColumnasSeAlineanYNingunaFilaSeEncima() throws Exception {
        subir();
        for (double ancho : List.of(COLUMNA, 1040.0)) {
            enFx(() -> {
                var raiz = escena(concentrado(), ancho, 700, "content").getRoot(); // más filas que alto
                double club = izquierda(raiz, "CLUB");
                for (var texto : List.of("Club Norte", "Club Sur", "Club Este", "Club Oeste")) {
                    assertEquals(club, izquierda(raiz, texto), 0.5, texto + " bajo su encabezado");
                }
                double abajo = 0;
                for (var fila : conClase(raiz, "cartelera-row")) {
                    double arriba = fila.localToScene(0, 0).getY();
                    assertTrue(arriba >= abajo - 0.5, "la fila empieza donde acaba la anterior");
                    for (var n : all(fila)) {
                        if (n instanceof Label l) {
                            abajo = Math.max(abajo, l.localToScene(l.getBoundsInLocal()).getMaxY());
                        }
                        if (n instanceof Label l && l.getText().startsWith("Berta")) {
                            assertTrue(l.getHeight() >= l.prefHeight(l.getWidth()) - 0.5, "el nombre completo");
                        }
                    }
                }
                return null;
            });
        }
    }

    @Test
    void loQuePasoSeLeeArribaDeLaTabla() throws Exception {
        subir();
        enFx(() -> {
            var raiz = escena(concentrado(), COLUMNA, 700, "content").getRoot();
            menu(raiz, "Más acciones de la fila 4").getItems().get(2).fire();
            medir(raiz);
            var dicho = all(raiz).stream().filter(n -> n instanceof Label l && l.getText().startsWith("Fila 4 descartada"))
                    .findFirst().orElseThrow();
            assertTrue(dicho.localToScene(0, 0).getY() < conClase(raiz, "concentrado-cifra").get(0).localToScene(0, 0)
                    .getY(), "sin bajar al final de la lista");
            return null;
        });
    }

    private static double izquierda(Node raiz, String texto) {
        return all(raiz).stream().filter(n -> n instanceof Label l && texto.equals(l.getText()))
                .mapToDouble(n -> n.localToScene(0, 0).getX()).max().orElseThrow();
    }

    @Test
    void elPanelDeLaFilaEsUnaTarjetaConGuardarEnMarino() throws Exception {
        subir();
        enFx(() -> {
            var raiz = escena(concentrado(), COLUMNA, 1100, "content").getRoot();
            menu(raiz, "Más acciones de la fila 6").getItems().get(0).fire();
            medir(raiz);
            todoEnMontserrat(raiz);
            var panel = conClase(raiz, "concentrado-panel").get(0);
            assertEquals(Color.WHITE, fondo(panel));
            assertEquals(Color.web("#0A1F44"), fondo(boton(panel, "Guardar fila").orElseThrow()));
            assertEquals(0, conClase(panel, "accion-principal").size());
            assertTrue(panel.localToScene(panel.getBoundsInLocal()).getMaxX() <= COLUMNA, "cabe en la ventana mínima");
            return null;
        });
    }

    @Test
    void unArchivoRechazadoSeVeComoAvisoDeAtencion() throws Exception {
        var dialogos = new ConcentradoScreenTest.Dialogos();
        dialogos.archivo = Files.writeString(dir.resolve("notas.txt"), "no es un concentrado");
        enFx(() -> {
            var raiz = escena(new ConcentradoScreen(query, id -> { }, dialogos, Runnable::run).build(), COLUMNA, 700,
                    "content").getRoot();
            var subir = boton(raiz, "Subir concentrado").orElseThrow();
            assertTrue(subir.getStyleClass().contains("accion-principal"));
            subir.fire();
            medir(raiz);
            var aviso = conClase(raiz, "concentrado-aviso").get(0);
            assertEquals(Color.web("#FAF2CA"), fondo(aviso), "aviso de atención (§5.14)");
            assertTrue(textos(aviso).get(0).contains(".xlsx"), textos(aviso).toString());
            return null;
        });
    }

    private static ResultadoPapelDialog papel() {
        return new ResultadoPapelDialog("Valentina Inventada del Norte y Montes", "Mariana Supuesta del Sur", 3);
    }

    private static MoverLugarDialog mover() {
        return new MoverLugarDialog(List.of("Lugar 1 · Ana Ficticia", "Lugar 2 · Berta Ficticia", "Lugar 3 · Carla Ficticia"));
    }

    @Test
    void losDialogosDeTorneoUsanElModalV7() throws Exception {
        for (var modo : Theme.Mode.values()) {
            boolean claro = modo == Theme.Mode.LIGHT;
            enFx(() -> {
                tema(modo);
                for (var contenido : List.of(papel().contenido(), mover().contenido())) {
                    var raiz = escena(contenido, 512, 420, "modal").getRoot();
                    todoEnMontserrat(raiz);
                    for (var n : all(raiz)) {
                        if (n instanceof ComboBox<?> || n instanceof TextField t && t.isVisible()) {
                            assertEquals(Color.web(claro ? "#FFFFFF" : "#132B52"), fondo(n), "campo en superficie");
                            assertEquals(Color.web(claro ? "#6B7385" : "#8794AD"), borde(n), "borde campo");
                        }
                    }
                }
                return null;
            });
        }
        enFx(() -> {
            tema(Theme.Mode.LIGHT);
            var raiz = escena(papel().contenido(), 512, 420, "modal").getRoot();
            @SuppressWarnings("unchecked")
            var ganador = (ComboBox<Ganador>) all(raiz).stream().filter(ComboBox.class::isInstance).findFirst().orElseThrow();
            ganador.setValue(Ganador.ROJA);
            medir(raiz);
            var celda = ganador.getButtonCell();
            assertEquals("Roja · Valentina Inventada del Norte y Montes", celda.getText());
            assertEquals(celda.getText(), ((Text) celda.lookup(".text")).getText(), "el nombre completo, sin «…»");
            assertEquals(Color.web("#B22234"), fondo(celda.getGraphic()), "el cuadro de su esquina");
            ganador.setValue(Ganador.AZUL);
            medir(raiz);
            assertEquals(Color.web("#1F4FA8"), fondo(ganador.getButtonCell().getGraphic()));
            return null;
        });
    }

    @Test
    void laAnimacionUsaLosColoresDeEsquina() throws Exception {
        enFx(() -> {
            Theme.setReducedMotion(false);
            var nombres = new ArrayList<Node>();
            var franjas = new ArrayList<Region>();
            var caja = new VBox();
            for (var clase : List.of("llave-franja-red", "llave-franja-blue")) {
                var franja = new Region();
                franja.getStyleClass().add(clase);
                var nombre = new Label("Inscrita Ficticia " + (nombres.size() + 1));
                var fila = new HBox(franja, new VBox(nombre));
                fila.getStyleClass().add("llave-renglon");
                caja.getChildren().add(fila);
                nombres.add(nombre);
                franjas.add(franja);
            }
            caja.getStyleClass().add("llave-view");
            escena(new StackPane(caja), 400, 200, "content");
            var pasan = new ArrayList<Node>();
            pasan.add(null);
            var a = new SorteoAnimacion(nombres, List.of(caja), pasan, () -> { });
            a.play();
            a.pausar();
            assertEquals(List.of(0.0, 0.0), franjas.stream().map(Node::getOpacity).toList(), "sin nombre no hay franja");
            a.mostrar(SorteoAnimacion.SEGUNDO_NOMBRE + 1);
            assertEquals(List.of(1.0, 0.0), franjas.stream().map(Node::getOpacity).toList(),
                    "la roja se pinta al caer su nombre");
            a.mostrar(SorteoAnimacion.CRUCE_INICIO);
            assertEquals(List.of(1.0, 1.0), franjas.stream().map(Node::getOpacity).toList());
            assertEquals(Color.web("#B22234"), fondo(franjas.get(0)));
            assertEquals(Color.web("#1F4FA8"), fondo(franjas.get(1)));
            a.mostrar(0);
            a.saltar();
            assertEquals(List.of(1.0, 1.0), franjas.stream().map(Node::getOpacity).toList(), "saltar las deja pintadas");
            return null;
        });
    }

    // ------------------------------------------------------------ capturas

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturas() throws Exception {
        var out = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        var dialogos = new ConcentradoScreenTest.Dialogos();
        dialogos.archivo = Files.writeString(dir.resolve("notas.txt"), "no es un concentrado");
        for (var modo : Theme.Mode.values()) {
            var t = modo == Theme.Mode.LIGHT ? "-claro.png" : "-oscuro.png";
            enFx(() -> {
                tema(modo);
                if (modo == Theme.Mode.LIGHT) {
                    guardar(out.resolve("concentrado-vacio-claro.png"), escena(concentrado(), COLUMNA, 700, "content"));
                    var malo = escena(new ConcentradoScreen(query, id -> { }, dialogos, Runnable::run).build(), COLUMNA, 700,
                            "content");
                    boton(malo.getRoot(), "Subir concentrado").orElseThrow().fire();
                    guardar(out.resolve("concentrado-rechazado-claro.png"), malo);
                    subir();
                }
                guardar(out.resolve("concentrado-1100" + t), escena(concentrado(), COLUMNA, 700, "content"));
                guardar(out.resolve("concentrado-1280" + t), escena(concentrado(), 1040, 800, "content"));
                var fila = escena(concentrado(), COLUMNA, 760, "content");
                menu(fila.getRoot(), "Más acciones de la fila 6").getItems().get(0).fire();
                guardar(out.resolve("concentrado-fila-1100" + t), fila);
                var nueva = escena(concentrado(), COLUMNA, 760, "content");
                boton(nueva.getRoot(), "Agregar fila").orElseThrow().fire();
                guardar(out.resolve("concentrado-nueva-1100" + t), nueva);
                return null;
            });
        }
    }

    private static void guardar(Path archivo, Scene escena) throws Exception {
        medir(escena.getRoot());
        WritableImage img = escena.snapshot(null);
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out.setRGB(x, y, img.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(out, "png", archivo.toFile());
    }
}
