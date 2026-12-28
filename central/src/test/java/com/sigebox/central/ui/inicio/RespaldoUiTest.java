package com.sigebox.central.ui.inicio;

import static com.sigebox.central.ui.theme.ModalTest.abrirYActuar;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.FuncionRepository.FuncionRow;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-133 (docs/design/v7.md §5.14–5.15): «Guardar respaldo» en Inicio. Diálogos y ejecutor fijos; datos inventados
 * y carpetas temporales. No abre la base real de ningún torneo.
 */
class RespaldoUiTest {

    @TempDir
    Path dir;

    private Database db;
    private ExecutorService fondo;

    @BeforeEach
    void abrirBase() throws Exception {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRow("ev-1", "Velada de prueba", "2026-05-01", 6, 3));
        fondo = Executors.newSingleThreadExecutor();
        FxTest.start();
    }

    @AfterEach
    void cerrar() {
        fondo.shutdownNow();
        db.close();
    }

    @Test
    void elBotonDiceGuardarRespaldoYElDialogoIncluyeTodo() throws Exception {
        var dialogos = new Dialogos();
        dialogos.confirma = false;
        var accion = accion(dialogos, fondo);
        var boton = FxTest.onFx(accion::boton);

        FxTest.onFx(() -> {
            assertEquals("Guardar respaldo", boton.getText());
            boton.fire();
            return null;
        });

        assertTrue(dialogos.textoVisto.contains("todos los eventos"), dialogos.textoVisto);
        assertTrue(dialogos.textoVisto.contains("datos de los peleadores"), dialogos.textoVisto);
    }

    @Test
    void cancelarEnElDialogoNoPideDestinoNiEscribe() throws Exception {
        var dialogos = new Dialogos();
        dialogos.confirma = false;
        var accion = accion(dialogos, fondo);
        var boton = FxTest.onFx(accion::boton);
        var estado = FxTest.onFx(accion::estado);

        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });

        assertEquals(0, dialogos.pidioDestino);
        assertEquals("", FxTest.onFx(estado::getText));
        assertEquals(List.of(), archivosDelRespaldo());
    }

    @Test
    void guardarEscribeElArchivoConSuNombreYLoDice() throws Exception {
        var dialogos = new Dialogos();
        dialogos.destino = dir.resolve("sigebox-respaldo-2026-12-27-1905.db");
        var accion = accion(dialogos, fondo);
        var boton = FxTest.onFx(accion::boton);
        var estado = FxTest.onFx(accion::estado);

        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        var texto = esperarEstado(estado, "Respaldo guardado");

        assertTrue(texto.contains("sigebox-respaldo-2026-12-27-1905.db"), texto);
        assertTrue(Files.exists(dialogos.destino));
        assertTrue(FxTest.onFx(() -> estado.getStyleClass().contains("respaldo-exito")));
        assertNotNull(FxTest.onFx(estado::getGraphic));
        try (var copia = Database.open(dialogos.destino)) {
            assertTrue(new FuncionRepository(copia).find("ev-1").isPresent());
        }
    }

    @Test
    void unFalloAvisaConIconoYNoDejaArchivo() throws Exception {
        // Un destino que es una carpeta con contenido no se puede reemplazar: el respaldo falla.
        var carpeta = Files.createDirectories(dir.resolve("carpeta.db"));
        Files.writeString(carpeta.resolve("dentro.txt"), "x", StandardCharsets.UTF_8);
        var dialogos = new Dialogos();
        dialogos.destino = carpeta;
        var accion = accion(dialogos, fondo);
        var boton = FxTest.onFx(accion::boton);
        var estado = FxTest.onFx(accion::estado);

        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        var texto = esperarEstado(estado, "No se guardó el respaldo");

        assertTrue(FxTest.onFx(() -> estado.getStyleClass().contains("respaldo-fallo")));
        assertNotNull(FxTest.onFx(estado::getGraphic));
        assertTrue(texto.length() > "No se guardó el respaldo".length(), "debe decir por qué");
        assertTrue(Files.isDirectory(carpeta));
        assertEquals(List.of(), archivosDelRespaldo());
    }

    @Test
    void elDestinoQueEsLaBaseSeRechazaSinTocarla() throws Exception {
        var base = dir.resolve("sigebox.db");
        var antes = Files.readAllBytes(base);
        var dialogos = new Dialogos();
        dialogos.destino = base;
        var accion = accion(dialogos, fondo);
        var boton = FxTest.onFx(accion::boton);
        var estado = FxTest.onFx(accion::estado);

        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        esperarEstado(estado, "No se guardó el respaldo");

        assertTrue(FxTest.onFx(() -> estado.getStyleClass().contains("respaldo-fallo")));
        assertArrayEquals(antes, Files.readAllBytes(base), "la base no debe cambiar");
        assertTrue(new FuncionRepository(db).find("ev-1").isPresent());
    }

    @Test
    void mientrasCorreElBotonEstaDeshabilitado() throws Exception {
        var pendiente = new AtomicReference<Runnable>();
        var listo = new CountDownLatch(1);
        var dialogos = new Dialogos();
        dialogos.destino = dir.resolve("sigebox-respaldo-2026-12-27-1905.db");
        var accion = accion(dialogos, task -> {
            pendiente.set(task);
            listo.countDown();
        });
        var boton = FxTest.onFx(accion::boton);
        var estado = FxTest.onFx(accion::estado);

        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        assertTrue(listo.await(5, TimeUnit.SECONDS));

        assertTrue(FxTest.onFx(boton::isDisable), "con el respaldo en curso, el botón no se pulsa");
        assertTrue(FxTest.onFx(() -> estado.getText().startsWith("Guardando")));

        var hilo = new Thread(pendiente.get());
        hilo.start();
        hilo.join(10_000);
        esperarEstado(estado, "Respaldo guardado");
        assertFalse(FxTest.onFx(boton::isDisable));
    }

    @Test
    void laInicioTraeElBotonDeRespaldo() throws Exception {
        var funciones = new FuncionService(db, new FightService(db, new SeatTokens(), LocalDate::now));
        var query = new InicioQuery(db, funciones);
        var dialogos = new Dialogos();
        var accion = accion(dialogos, fondo);

        Node raiz = FxTest.onFx(() -> new InicioScreen(query, id -> { }, () -> { })
                .conRespaldo(accion).build());
        Node boton = FxTest.onFx(() -> raiz.lookup("#inicio-respaldo"));

        assertNotNull(boton);
        assertTrue(boton instanceof Button);
        assertEquals("Guardar respaldo", ((Button) boton).getText());
    }

    /**
     * El botón pinta el contorno v7 con tokens en los dos temas (docs/design/v7.md §5.15): lo que lee es lo que
     * JavaFX pinta tras aplicar el CSS, no lo que dice el archivo. Normal, con foco y deshabilitado.
     */
    @Test
    void elBotonPintaElContornoV7EnLosDosTemas() throws Exception {
        var claro = new Paleta("#0A1F44", "#FFFFFF", "#D7DBE2", "#6B7385", "#E5E9EE", "#2E3D5F");
        var oscuro = new Paleta("#F3F5F9", "#132B52", "#252F40", "#8794AD", "#2A4470", "#B9C6DE");
        for (var modo : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
            var paleta = modo == Theme.Mode.LIGHT ? claro : oscuro;
            var pendiente = new AtomicReference<Runnable>();
            var dialogos = new Dialogos();
            dialogos.destino = dir.resolve("boton-" + modo + ".db");
            var accion = accion(dialogos, pendiente::set);
            var st = FxTest.onFx(() -> {
                if (Theme.mode() != modo) {
                    Theme.toggle();
                }
                // JavaFX enfoca el primer botón al mostrar: un botón de apoyo toma ese foco para medir «normal».
                var apoyo = new Button("otro");
                var sc = new Scene(new VBox(apoyo, accion.boton(), accion.estado()), 420, 120);
                Theme.apply(sc);
                var s = new Stage();
                s.setScene(sc);
                s.show();
                apoyo.requestFocus();
                return s;
            });
            try {
                var normal = FxTest.onFx(() -> pintura(botonDe(st)));
                assertEquals(Color.web(paleta.texto()), normal.texto(), modo + " texto normal");
                assertEquals(Color.web(paleta.superficie()), normal.fondo(), modo + " fondo normal");
                assertEquals(Color.web(paleta.texto()), normal.borde(), modo + " borde normal");
                assertEquals(1.5, normal.grosor(), 0.01, modo + " grosor normal");
                assertEquals(1, normal.capas(), modo + " normal sin anillo");

                FxTest.onFx(() -> {
                    botonDe(st).requestFocus();
                    return null;
                });
                var foco = FxTest.onFx(() -> pintura(botonDe(st)));
                assertEquals(Color.web(paleta.texto()), foco.borde(), modo + " anillo con foco");
                assertEquals(2.0, foco.grosor(), 0.01, modo + " grosor del anillo con foco");
                assertEquals(2, foco.capas(), modo + " el foco añade un anillo aparte del borde");
                // El anillo va separado del botón: 4 px por fuera, no pegado como antes (1.5 a 2 px).
                assertEquals(-4.0, foco.separacion(), 0.01, modo + " separación del anillo");

                // Con una copia en curso el botón queda deshabilitado (enlazado a «ocupado»), y el aviso va en superficie.
                FxTest.onFx(() -> {
                    botonDe(st).fire();
                    return null;
                });
                var deshabilitado = FxTest.onFx(() -> pintura(botonDe(st)));
                assertEquals(Color.web(paleta.campo()), deshabilitado.texto(), modo + " texto deshabilitado");
                assertEquals(Color.web(paleta.grisSuave()), deshabilitado.borde(), modo + " borde deshabilitado");
                assertEquals(1.0, deshabilitado.opacidad(), 0.001, modo + " opacidad deshabilitado");
                assertEquals(Color.web(paleta.superficie()), deshabilitado.fondo(), modo + " fondo deshabilitado");
                var aviso = FxTest.onFx(() -> pintadoDelAviso(accion.estado()));
                assertEquals(Color.web(paleta.superficie()), aviso.fondo(), modo + " aviso «Guardando» en superficie");
                assertEquals(Color.web(paleta.linea()), aviso.borde(), modo + " aviso «Guardando» con borde línea");
                assertEquals(Color.web(paleta.texto2()), aviso.texto(), modo + " aviso «Guardando» con texto texto-2");
            } finally {
                var hilo = new Thread(pendiente.get() == null ? () -> { } : pendiente.get());
                hilo.start();
                hilo.join(10_000);
                FxTest.onFx(() -> {
                    st.close();
                    return null;
                });
            }
        }
        FxTest.onFx(() -> {
            if (Theme.mode() != Theme.Mode.LIGHT) {
                Theme.toggle();
            }
            return null;
        });
    }

    /** Los tokens -sg7- del tema, de light.css y dark.css. */
    private record Paleta(String texto, String superficie, String grisSuave, String campo, String linea,
            String texto2) {}

    /**
     * Lo que el botón pinta: texto, fondo, el borde (color, grosor y separación del último trazo, que es el anillo de
     * foco) y cuántos trazos hay (1 sin foco, 2 con el anillo) y la opacidad.
     */
    private record Pintura(Paint texto, Paint fondo, Paint borde, double grosor, double separacion, int capas,
            double opacidad) {}

    /** Lo que pinta el aviso de «Guardando respaldo…»: fondo, borde y texto. */
    private record Aviso(Paint fondo, Paint borde, Paint texto) {}

    private static Button botonDe(Stage st) {
        return (Button) st.getScene().lookup("#inicio-respaldo");
    }

    private static Pintura pintura(Button b) {
        b.applyCss();
        var trazos = b.getBorder().getStrokes();
        var ultimo = trazos.get(trazos.size() - 1);
        return new Pintura(b.getTextFill(), b.getBackground().getFills().get(0).getFill(),
                ultimo.getTopStroke(), ultimo.getWidths().getTop(), ultimo.getInsets().getTop(), trazos.size(),
                b.getOpacity());
    }

    private static Aviso pintadoDelAviso(Label estado) {
        estado.applyCss();
        var stroke = estado.getBorder().getStrokes().get(0);
        return new Aviso(estado.getBackground().getFills().get(0).getFill(), stroke.getTopStroke(),
                estado.getTextFill());
    }

    /**
     * Al cerrar la central: sin copia no espera; con una copia que no termina, espera como mucho su límite y no se
     * queda colgada. Después de cerrar, la copia que quedó sigue su curso.
     */
    @Test
    void alCerrarEsperaUnaCopiaEnCursoPeroNoMasDeSuLimite() throws Exception {
        var inicio = System.nanoTime();
        RespaldoAccion.esperarCopiaEnCurso(Duration.ofSeconds(30));
        assertTrue(Duration.ofNanos(System.nanoTime() - inicio).toMillis() < 2000, "sin copia no debe esperar");

        var pendiente = new AtomicReference<Runnable>();
        var dialogos = new Dialogos();
        dialogos.destino = dir.resolve("cierre.db");
        var accion = accion(dialogos, pendiente::set);
        var boton = FxTest.onFx(accion::boton);
        FxTest.onFx(() -> {
            boton.fire();
            return null;
        });
        assertNotNull(pendiente.get(), "la copia debe quedar en curso");

        var antes = System.nanoTime();
        RespaldoAccion.esperarCopiaEnCurso(Duration.ofMillis(300));
        long esperado = Duration.ofNanos(System.nanoTime() - antes).toMillis();
        assertTrue(esperado >= 250 && esperado < 3000, "debe esperar el límite y no más: " + esperado + " ms");

        var hilo = new Thread(pendiente.get());
        hilo.start();
        hilo.join(10_000);
        esperarEstado(accion.estado(), "Respaldo guardado");
        var despues = System.nanoTime();
        RespaldoAccion.esperarCopiaEnCurso(Duration.ofSeconds(30));
        assertTrue(Duration.ofNanos(System.nanoTime() - despues).toMillis() < 2000, "copia terminada: no espera");
    }

    // ------------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    /**
     * Capturas para design-critic: «Guardar respaldo» en Inicio, el diálogo previo, el éxito y el fallo, en claro y
     * oscuro y a 1280 × 800 y 1100 × 700. Usa una base temporal propia en su subcarpeta, con datos inventados.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDelRespaldo() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var base = dir.resolve("captura").resolve("sigebox.db");
        try (var cap = Database.open(base)) {
            var funciones = new FuncionService(cap, new FightService(cap, new SeatTokens(), LocalDate::now));
            funciones.crear("Velada de prueba", LocalDate.of(2026, 5, 1), 6, 3,
                    List.of(new Esquinas("Ana Ficticia", "Bea Ficticia"), new Esquinas("Caro Ficticia", "Dani Ficticia")));
            var query = new InicioQuery(cap, funciones);
            FxTest.onFx(() -> {
                Theme.loadFonts();
                Theme.setReducedMotion(true);
                return null;
            });
            try {
                for (var tema : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
                    var sufijoTema = tema == Theme.Mode.LIGHT ? "claro" : "oscuro";
                    for (var medida : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
                        var sufijo = sufijoTema + "-" + medida[0] + "x" + medida[1];
                        FxTest.onFx(() -> {
                            if (Theme.mode() != tema) {
                                Theme.toggle();
                            }
                            return null;
                        });
                        capturarInicio(out, sufijo, medida, query, base);
                        capturarDialogo(out, sufijo, medida, query, base);
                        capturarResultado(out, sufijo, medida, query, base, "02-exito-", false);
                        capturarResultado(out, sufijo, medida, query, base, "03-fallo-", true);
                        capturarFoco(out, sufijo, medida, query, base);
                        capturarGuardando(out, sufijo, medida, query, base);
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
    }

    /** Inicio con «Guardar respaldo» junto a «Nuevo evento», sin resultado todavía. */
    private void capturarInicio(Path out, String sufijo, int[] medida, InicioQuery query, Path base) throws Exception {
        var accion = new RespaldoAccion(base, sinDialogo(null));
        var stage = ventana(query, accion, medida);
        try {
            write(out.resolve("01-inicio-" + sufijo + ".png"), foto(stage));
        } finally {
            cerrar(stage);
        }
    }

    /** El diálogo previo de la acción sobre Inicio (el mismo modal que usa la app). */
    private void capturarDialogo(Path out, String sufijo, int[] medida, InicioQuery query, Path base)
            throws Exception {
        var accion = new RespaldoAccion(base, sinDialogo(null));
        var stage = ventana(query, accion, medida);
        try {
            WritableImage[] foto = new WritableImage[1];
            // Dentro de abrirYActuar la acción ya corre en el hilo de JavaFX: la foto se toma directamente.
            abrirYActuar(() -> RespaldoAccion.DIALOGOS.confirmar(RespaldoAccion.TITULO, RespaldoAccion.AVISO,
                    "Elegir destino"), () -> foto[0] = dibujar(stage));
            write(out.resolve("04-dialogo-" + sufijo + ".png"), foto[0]);
        } finally {
            cerrar(stage);
        }
    }

    /** Inicio después de guardar: con éxito o con el fallo (un destino que es una carpeta con contenido). */
    private void capturarResultado(Path out, String sufijo, int[] medida, InicioQuery query, Path base, String prefijo,
            boolean fallo) throws Exception {
        Path destino;
        if (fallo) {
            destino = Files.createDirectories(dir.resolve("carpeta-" + sufijo + ".db"));
            Files.writeString(destino.resolve("dentro.txt"), "x", StandardCharsets.UTF_8);
        } else {
            destino = dir.resolve("sigebox-respaldo-2026-12-27-1905-" + sufijo + ".db");
        }
        var accion = new RespaldoAccion(base, sinDialogo(destino), Runnable::run,
                () -> LocalDateTime.of(2026, 12, 27, 19, 5));
        var stage = ventana(query, accion, medida);
        try {
            FxTest.onFx(() -> {
                ((Button) stage.getScene().lookup("#inicio-respaldo")).fire();
                return null;
            });
            esperarResultado(accion.estado(), fallo ? "No se guardó" : "Respaldo guardado");
            write(out.resolve(prefijo + sufijo + ".png"), foto(stage));
        } finally {
            cerrar(stage);
        }
    }

    /** «Guardar respaldo» con el foco en el botón: el anillo separado, que es lo que ve quien usa el teclado. */
    private void capturarFoco(Path out, String sufijo, int[] medida, InicioQuery query, Path base) throws Exception {
        var accion = new RespaldoAccion(base, sinDialogo(null));
        var stage = ventana(query, accion, medida);
        try {
            FxTest.onFx(() -> {
                botonDe(stage).requestFocus();
                return null;
            });
            write(out.resolve("05-foco-" + sufijo + ".png"), foto(stage));
        } finally {
            cerrar(stage);
        }
    }

    /** El aviso «Guardando respaldo…» mientras corre la copia; la copia termina después de la foto. */
    private void capturarGuardando(Path out, String sufijo, int[] medida, InicioQuery query, Path base)
            throws Exception {
        var pendiente = new AtomicReference<Runnable>();
        var destino = dir.resolve("guardando-" + sufijo + ".db");
        var accion = new RespaldoAccion(base, sinDialogo(destino), pendiente::set,
                () -> LocalDateTime.of(2026, 12, 27, 19, 5));
        var stage = ventana(query, accion, medida);
        try {
            FxTest.onFx(() -> {
                botonDe(stage).fire();
                return null;
            });
            for (int i = 0; i < 100 && pendiente.get() == null; i++) {
                Thread.sleep(20);
            }
            write(out.resolve("06-guardando-" + sufijo + ".png"), foto(stage));
            var hilo = new Thread(pendiente.get());
            hilo.start();
            hilo.join(10_000);
            esperarResultado(accion.estado(), "Respaldo guardado");
        } finally {
            cerrar(stage);
        }
    }

    private static void esperarResultado(Label estado, String prefijo) throws Exception {
        for (int i = 0; i < 100; i++) {
            var texto = FxTest.onFx(estado::getText);
            if (texto != null && texto.startsWith(prefijo)) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("el resultado no llegó a «" + prefijo + "»");
    }

    /** Diálogos fijos para las capturas: confirma siempre y guarda en {@code destino} (o no pide destino). */
    private static RespaldoAccion.Dialogos sinDialogo(Path destino) {
        return new RespaldoAccion.Dialogos() {
            @Override
            public boolean confirmar(String titulo, String texto, String accion) {
                return true;
            }

            @Override
            public Optional<Path> destino(Window owner, String nombre) {
                return Optional.ofNullable(destino);
            }
        };
    }

    /** Una ventana con la pantalla de Inicio y la barra lateral, como en la app. */
    private static Stage ventana(InicioQuery query, RespaldoAccion accion, int[] medida) throws Exception {
        return FxTest.onFx(() -> {
            var inicio = new InicioScreen(query, id -> { }, () -> { }).conRespaldo(accion).build();
            var st = new Stage();
            st.setScene(escena(inicio, medida[0], medida[1]));
            st.show();
            return st;
        });
    }

    private static Scene escena(Node pantalla, int ancho, int alto) {
        var bar = new SideNav(Nav.STEPS, Nav.LINKS, RoundsScreen.ID, x -> { });
        Nav.apply(bar, InicioScreen.ID);
        pantalla.getStyleClass().add("screen");
        var page = new VBox(pantalla);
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

    /** La foto de la ventana ya dibujada, desde el hilo de la prueba. */
    private static WritableImage foto(Stage stage) throws Exception {
        var holder = new AtomicReference<WritableImage>();
        FxTest.onFx(() -> {
            holder.set(dibujar(stage));
            return null;
        });
        return holder.get();
    }

    /** La foto en el hilo de JavaFX (el primer dibujo sale a medias y se descarta). */
    private static WritableImage dibujar(Stage stage) {
        var escena = stage.getScene();
        escena.getRoot().applyCss();
        escena.getRoot().layout();
        escena.snapshot(null);
        return escena.snapshot(null);
    }

    private static void cerrar(Stage stage) throws Exception {
        FxTest.onFx(() -> {
            stage.close();
            return null;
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

    private RespaldoAccion accion(Dialogos dialogos, Executor trabajo) {
        return new RespaldoAccion(dir.resolve("sigebox.db"), dialogos, trabajo,
                () -> LocalDateTime.of(2026, 12, 27, 19, 5));
    }

    /** Espera a que el estado empiece por {@code prefijo} (el trabajo corre en otro hilo) y devuelve su texto. */
    private static String esperarEstado(Label estado, String prefijo) throws Exception {
        String texto = "";
        for (int i = 0; i < 100; i++) {
            texto = FxTest.onFx(estado::getText);
            if (texto != null && texto.startsWith(prefijo)) {
                return texto;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("el estado no llegó a «" + prefijo + "»: «" + texto + "»");
    }

    private List<Path> archivosDelRespaldo() throws Exception {
        var out = new ArrayList<Path>();
        try (var lista = Files.list(dir)) {
            lista.filter(p -> p.getFileName().toString().startsWith("sigebox-respaldo-")
                    || p.getFileName().toString().startsWith(".sigebox-respaldo-")).forEach(out::add);
        }
        return out;
    }

    /** Diálogos fijos: lo que la mesa confirma y dónde guarda. */
    private static final class Dialogos implements RespaldoAccion.Dialogos {
        boolean confirma = true;
        Path destino;
        String textoVisto = "";
        int pidioDestino;

        @Override
        public boolean confirmar(String titulo, String texto, String accion) {
            textoVisto = texto;
            return confirma;
        }

        @Override
        public Optional<Path> destino(Window owner, String nombre) {
            pidioDestino++;
            return Optional.ofNullable(destino);
        }
    }
}
