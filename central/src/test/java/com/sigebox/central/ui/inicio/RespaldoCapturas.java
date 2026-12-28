package com.sigebox.central.ui.inicio;

import static com.sigebox.central.ui.theme.ModalTest.abrirYActuar;

import com.sigebox.central.db.Database;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.FuncionService.Esquinas;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-133: capturas para design-critic de «Guardar respaldo» en Inicio: el botón, el diálogo previo, el éxito y el
 * fallo, en claro y oscuro, a 1280 × 800 y 1100 × 700. Solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}. Datos
 * inventados y una base temporal: no toca la base de ningún torneo.
 */
@EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
class RespaldoCapturas {

    @TempDir
    Path dir;

    @Test
    void capturasDelRespaldo() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        try (var db = Database.open(dir.resolve("sigebox.db"))) {
            var funciones = new FuncionService(db, new FightService(db, new SeatTokens(), LocalDate::now));
            funciones.crear("Velada de prueba", LocalDate.of(2026, 5, 1), 6, 3,
                    List.of(new Esquinas("Ana Ficticia", "Bea Ficticia"), new Esquinas("Caro Ficticia", "Dani Ficticia")));
            var query = new InicioQuery(db, funciones);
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
                        capturarInicio(out, sufijo, medida, query);
                        capturarDialogo(out, sufijo, medida, query);
                        capturarResultado(out, sufijo, medida, query, "02-exito-", false);
                        capturarResultado(out, sufijo, medida, query, "03-fallo-", true);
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
    private void capturarInicio(Path out, String sufijo, int[] medida, InicioQuery query) throws Exception {
        var accion = new RespaldoAccion(dir.resolve("sigebox.db"), sinDialogo(null));
        var stage = ventana(query, accion, medida);
        try {
            write(out.resolve("01-inicio-" + sufijo + ".png"), foto(stage));
        } finally {
            cerrar(stage);
        }
    }

    /** El diálogo previo de la acción sobre Inicio (el mismo modal que usa la app). */
    private void capturarDialogo(Path out, String sufijo, int[] medida, InicioQuery query) throws Exception {
        var accion = new RespaldoAccion(dir.resolve("sigebox.db"), sinDialogo(null));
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
    private void capturarResultado(Path out, String sufijo, int[] medida, InicioQuery query, String prefijo,
            boolean fallo) throws Exception {
        Path destino;
        if (fallo) {
            destino = Files.createDirectories(dir.resolve("carpeta-" + sufijo + ".db"));
            Files.writeString(destino.resolve("dentro.txt"), "x");
        } else {
            destino = dir.resolve("sigebox-respaldo-2026-12-27-1905-" + sufijo + ".db");
        }
        var accion = new RespaldoAccion(dir.resolve("sigebox.db"), sinDialogo(destino),
                Runnable::run, () -> LocalDateTime.of(2026, 12, 27, 19, 5));
        var stage = ventana(query, accion, medida);
        try {
            FxTest.onFx(() -> {
                ((Button) stage.getScene().lookup("#inicio-respaldo")).fire();
                return null;
            });
            esperar(accion.estado(), fallo ? "No se guardó" : "Respaldo guardado");
            write(out.resolve(prefijo + sufijo + ".png"), foto(stage));
        } finally {
            cerrar(stage);
        }
    }

    private static void esperar(Label estado, String prefijo) throws Exception {
        for (int i = 0; i < 100; i++) {
            var texto = FxTest.onFx(estado::getText);
            if (texto != null && texto.startsWith(prefijo)) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("el resultado no llegó a «" + prefijo + "»");
    }

    /** Diálogos fijos: confirma siempre y guarda en {@code destino} (o no pide destino si es {@code null}). */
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
}
