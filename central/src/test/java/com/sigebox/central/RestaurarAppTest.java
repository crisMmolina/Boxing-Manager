package com.sigebox.central;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.FuncionRepository.FuncionRow;
import com.sigebox.central.db.Respaldo;
import com.sigebox.central.ui.inicio.RespaldoAccion;
import com.sigebox.central.ui.terms.TermsGate;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.stream.Stream;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-134: «Restaurar respaldo» en la ventana de verdad, con una base temporal y un puerto libre. Nunca abre la base del
 * usuario. Datos inventados.
 */
class RestaurarAppTest {

    private static final String AVISO = ".respaldo-estado";

    @TempDir
    Path dir;

    private Path base;
    private App.Window app;
    private Stage stage;

    /** Respuestas fijas; guarda lo que se le preguntó a la mesa. */
    private static final class Dialogos implements RespaldoAccion.Dialogos {
        final List<String> preguntas = new ArrayList<>();
        Path archivo;
        boolean acepta = true;
        private Callable<?> alConfirmar = () -> null;

        void alConfirmar(Callable<?> tarea) {
            alConfirmar = tarea;
        }

        @Override
        public boolean confirmar(String titulo, String texto, String accion) {
            preguntas.add(titulo + " | " + texto + " | " + accion);
            try {
                alConfirmar.call();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return acepta;
        }

        @Override
        public Optional<Path> destino(Window owner, String nombre) {
            return Optional.empty();
        }

        @Override
        public Optional<Path> respaldo(Window owner) {
            return Optional.ofNullable(archivo);
        }
    }

    private final Dialogos dialogos = new Dialogos();

    @BeforeEach
    void preparar() throws Exception {
        FxTest.start();
        base = Files.createDirectories(dir.resolve("datos")).resolve("sigebox.db");
        crear(base, "Copa de hoy");
        var origen = dir.resolve("otra.db");
        crear(origen, "Copa del respaldo", "Copa anterior");
        dialogos.archivo = dir.resolve("respaldo.db");
        Respaldo.guardar(origen, dialogos.archivo);
    }

    @AfterEach
    void cerrar() throws Exception {
        FxTest.onFx(() -> {
            if (app != null) {
                app.stop();
                stage.close();
            }
            return null;
        });
    }

    private static void crear(Path archivo, String... nombres) {
        try (var db = Database.open(archivo)) {
            new TermsGate(db).accept();
            for (var n : nombres) {
                new FuncionRepository(db).save(new FuncionRow("ev-" + n.hashCode(), n, "2026-05-01", 6, 3));
            }
        }
    }

    private void abrir() throws Exception {
        FxTest.onFx(() -> {
            app = new App.Window(base, 0);
            app.dialogos = dialogos;
            stage = new Stage();
            app.start(stage);
            return null;
        });
        esperar(() -> boton() != null && textos().contains("Copa de hoy"));
    }

    private Node raiz() {
        return stage.getScene().getRoot();
    }

    private Button boton() {
        return (Button) raiz().lookup("#inicio-restaurar");
    }

    private List<String> textos() {
        return raiz().lookupAll(".label").stream().filter(Label.class::isInstance).map(n -> ((Label) n).getText()).toList();
    }

    private String aviso() {
        return raiz().lookup(AVISO) instanceof Label l ? l.getText() : "";
    }

    private void esperar(Callable<Boolean> listo) throws Exception {
        for (int i = 0; i < 400; i++) {
            if (FxTest.onFx(listo)) {
                return;
            }
            Thread.sleep(25);
        }
        assertTrue(FxTest.onFx(listo), "no llegó: " + FxTest.onFx(this::textos));
    }

    private void restaurar() throws Exception {
        FxTest.onFx(() -> {
            boton().fire();
            return null;
        });
    }

    private Path previa() throws Exception {
        try (Stream<Path> s = Files.list(base.getParent())) {
            return s.filter(p -> p.getFileName().toString().startsWith(Respaldo.PREFIJO_PREVIA)).findFirst().orElse(null);
        }
    }

    @Test
    void trasRestaurarLaAppUsaLaBaseRestaurada() throws Exception {
        abrir();
        restaurar();
        esperar(() -> aviso().startsWith("Respaldo restaurado: 2 eventos") && textos().contains("Copa del respaldo"));

        assertEquals(1, dialogos.preguntas.size());
        var pregunta = dialogos.preguntas.get(0);
        assertTrue(pregunta.contains("«respaldo.db» trae 2 eventos"), pregunta);
        assertTrue(pregunta.contains("Reemplaza todo"), pregunta);
        assertTrue(pregunta.contains("Antes se guarda una copia"), pregunta);
        FxTest.onFx(() -> {
            assertFalse(textos().contains("Copa de hoy"), textos().toString());
            assertTrue(aviso().contains(previaSinLanzar().toString()), "dice dónde quedó: " + aviso());
            assertFalse(boton().isDisabled(), "se puede volver a restaurar");
            return null;
        });

        // Lo que se escribe después llega a la base restaurada, también si se restaura otra vez.
        dialogos.archivo = previa();
        restaurar();
        esperar(() -> aviso().startsWith("Respaldo restaurado: 1 evento.") && textos().contains("Copa de hoy"));
    }

    private Path previaSinLanzar() {
        try {
            return previa();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void cancelarNoCambiaNada() throws Exception {
        abrir();
        dialogos.acepta = false;
        restaurar();
        esperar(() -> !dialogos.preguntas.isEmpty() && !boton().isDisabled());
        assertNull(previa());
        assertEquals("", FxTest.onFx(this::aviso));
        dialogos.archivo = null;
        restaurar();
        assertEquals(1, dialogos.preguntas.size(), "sin archivo no se pregunta nada");
    }

    @Test
    void unArchivoAjenoLoDiceYNoPregunta() throws Exception {
        abrir();
        dialogos.archivo = Files.writeString(dir.resolve("nota.db"), "no soy una base");
        restaurar();
        esperar(() -> aviso().equals("No se restauró. Ese archivo no es un respaldo de SIGEBOX.") && !boton().isDisabled());
        assertTrue(dialogos.preguntas.isEmpty());
        assertNull(previa());
    }

    /** El archivo se echa a perder entre la pregunta y el cambio: la central vuelve con su base de siempre. */
    @Test
    void siFallaElCambioLaCentralSigueConSuBase() throws Exception {
        abrir();
        var archivo = dialogos.archivo;
        dialogos.alConfirmar(() -> Files.writeString(archivo, "se dañó"));
        restaurar();
        esperar(() -> aviso().startsWith("No se restauró y la base sigue como estaba.") && textos().contains("Copa de hoy"));
        assertNull(previa());
        assertNotNull(FxTest.onFx(this::boton));
    }

    @Test
    void conPeleaSinCerrarNoAbreElSelector() throws Exception {
        try (var db = Database.open(base)) {
            db.inTransaction(c -> c.createStatement().executeUpdate("INSERT INTO fight (id, red_corner, blue_corner, "
                    + "rounds, judges, state, date, created_ms) VALUES ('p1', 'Ana Ficticia', 'Berta Ficticia', 3, 3, "
                    + "'EN_CURSO', '2026-05-01', 1)"));
        }
        abrir();
        restaurar();
        esperar(() -> aviso().equals("Hay una pelea sin cerrar. Termínala antes de restaurar."));
        assertTrue(dialogos.preguntas.isEmpty());
        assertNull(previa());
    }

    /** Una pelea que empieza con la pregunta en pantalla: no se desconecta a los jueces para luego rechazarlo. */
    @Test
    void siEmpiezaUnaPeleaMientrasPreguntaNoSeDesconectaNada() throws Exception {
        abrir();
        var antes = FxTest.onFx(this::raiz);
        dialogos.alConfirmar(() -> {
            peleaSinCerrar();
            return null;
        });
        restaurar();
        esperar(() -> aviso().equals("Hay una pelea sin cerrar. Termínala antes de restaurar.") && !boton().isDisabled());
        assertEquals(1, dialogos.preguntas.size());
        assertEquals(antes, FxTest.onFx(this::raiz), "la ventana no se volvió a armar");
        assertNull(previa());
    }

    private void peleaSinCerrar() {
        try (var db = Database.open(base)) {
            db.inTransaction(c -> c.createStatement().executeUpdate("INSERT INTO fight (id, red_corner, blue_corner, "
                    + "rounds, judges, state, date, created_ms) VALUES ('p1', 'Ana Ficticia', 'Berta Ficticia', 3, 3, "
                    + "'EN_CURSO', '2026-05-01', 1)"));
        }
    }

    @Test
    void siLaBaseNoSeSueltaElAvisoLoDice() {
        var aviso = App.reemplazar(base, dialogos.archivo, () -> {
            throw new com.sigebox.central.db.DbException("no se pudo cerrar " + base, null);
        }, LocalDateTime.of(2026, 5, 1, 18, 0));
        assertFalse(aviso.exito());
        assertFalse(aviso.texto().contains(base.toString()), "sin rutas: " + aviso.texto());
    }

    /** Capturas de Inicio con los dos botones y con el resultado, a 1100 y 1280 en los dos temas. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturas() throws Exception {
        var out = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        abrir();
        fotos(out, "restaurar-inicio");
        restaurar();
        esperar(() -> aviso().startsWith("Respaldo restaurado") && textos().contains("Copa del respaldo"));
        fotos(out, "restaurar-exito");
        dialogos.archivo = Files.writeString(dir.resolve("nota.db"), "no soy una base");
        restaurar();
        esperar(() -> aviso().startsWith("No se restauró") && !boton().isDisabled());
        fotos(out, "restaurar-fallo");
    }

    private void fotos(Path out, String nombre) throws Exception {
        for (int i = 0; i < 2; i++) {
            for (int[] m : new int[][] {{1100, 700}, {1280, 800}}) {
                FxTest.onFx(() -> {
                    stage.setWidth(m[0]);
                    stage.setHeight(m[1] + 28);
                    raiz().requestFocus();
                    return null;
                });
                Thread.sleep(400);
                var img = FxTest.onFx(() -> stage.getScene().snapshot(null));
                var tema = FxTest.onFx(() -> Theme.mode() == Theme.Mode.DARK ? "-oscuro" : "-claro");
                escribir(out.resolve(nombre + "-" + m[0] + tema + ".png"), img);
            }
            FxTest.onFx(() -> {
                Theme.toggle();
                return null;
            });
        }
    }

    private static void escribir(Path archivo, WritableImage i) throws Exception {
        var b = new java.awt.image.BufferedImage((int) i.getWidth(), (int) i.getHeight(),
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < b.getHeight(); y++) {
            for (int x = 0; x < b.getWidth(); x++) {
                b.setRGB(x, y, i.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(b, "png", archivo.toFile());
    }
}
