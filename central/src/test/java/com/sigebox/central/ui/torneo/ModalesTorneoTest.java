package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.theme.ModalTest.abrirYActuar;
import static com.sigebox.central.ui.theme.ModalTest.modalAbierto;
import static com.sigebox.central.ui.theme.ModalTest.ventanas;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.SesionService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.ui.inicio.Nav;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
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
    }

    private static Stage ventana() throws Exception {
        return FxTest.onFx(() -> {
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            raiz.setCenter(new Label("Llave de la división"));
            var st = new Stage();
            st.setScene(new Scene(raiz, 1100, 700));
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

    /** Los seis modales de DSK-115, en claro y oscuro y a 1280 × 800 y 1100 × 700, con datos ficticios. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeLosModales() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
        var moverLugar = new MoverLugarDialog(List.of("Lugar 1 · Ana Ficticia Uno", "Lugar 2 · Berta Ficticia Dos",
                "Lugar 3 · Carla Ficticia Tres", "Lugar 4 · Dora Ficticia Cuatro"));
        moverLugar.elegir(1, 3);
        var papel = new ResultadoPapelDialog("Ana Ficticia", "Bea Ficticia", 3);
        papel.ganador(Ganador.ROJA);
        papel.metodo(Metodo.WP);
        papel.votos("3:2");
        var division = new TorneoService.Division(1L, "femenil", "sub 15", "54", null, 1, 4, true);
        var pelea = new SesionService.PeleaSesion(1L, 1, 1, 3, division, 1,
                new SesionService.Esquina(1L, "Ana Ficticia", "Club Norte"),
                new SesionService.Esquina(2L, "Bea Ficticia", "Club Sur"), Avance.Estado.PENDIENTE, null, null, false,
                false);
        var fila = new FuncionService.Fila(3, "Ana Ficticia", "Bea Ficticia", 3, 3, false,
                FuncionService.Estado.PROGRAMADA, null, true);
        var modales = new LinkedHashMap<String, Supplier<?>>();
        modales.put("mover-de-lugar", () -> MoverLugarDialog.mostrar(moverLugar));
        modales.put("resultado-en-papel", () -> ResultadoPapelDialog.capturar(papel));
        modales.put("pregunta-torneo", () -> TorneoQuery.DIALOGOS.confirmar("Bloquear el sorteo",
                "¿Bloquear el sorteo de Femenil Sub 15? Después no se podrá volver a sortear sin desbloquearlo.",
                "Bloquear sorteo"));
        modales.put("papel-sesiones", () -> SesionesScreen.dialogoPapel(pelea));
        modales.put("agregar-pelea", () -> FuncionScreen.DIALOGS.nuevaPelea());
        modales.put("editar-pelea", () -> FuncionScreen.DIALOGS.esquinas(fila));
        try {
            for (var modal : modales.entrySet()) {
                for (var tema : List.of(Theme.Mode.LIGHT, Theme.Mode.DARK)) {
                    String sufijo = tema == Theme.Mode.LIGHT ? "claro" : "oscuro";
                    for (var medida : List.of(new int[] {1280, 800}, new int[] {1100, 700})) {
                        String archivo = modal.getKey() + "-" + sufijo + "-" + medida[0] + "x" + medida[1] + ".png";
                        captura(out.resolve(archivo), modal.getValue(), tema, medida[0], medida[1]);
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
    }

    /** Una ventana de la app con el modal abierto: la foto se toma dentro del bucle, sin animación. */
    private static void captura(Path archivo, Supplier<?> modal, Theme.Mode tema, int ancho, int alto)
            throws Exception {
        Stage st = FxTest.onFx(() -> {
            Theme.setReducedMotion(true);
            if (Theme.mode() != tema) {
                Theme.toggle();
            }
            var raiz = new BorderPane();
            raiz.getStyleClass().add("app-root");
            var barra = new SideNav(Nav.STEPS_CON_TORNEO, Nav.LINKS, RoundsScreen.ID, x -> { });
            barra.showProgress("Copa Inventada", 0, 0);
            raiz.setLeft(barra);
            raiz.setCenter(new VBox(16, new PageHeader("Torneo"),
                    new Label("Datos ficticios de la pantalla de fondo")));
            var escena = new Scene(raiz, ancho, alto);
            Theme.apply(escena);
            var st2 = new Stage();
            st2.setScene(escena);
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
}
