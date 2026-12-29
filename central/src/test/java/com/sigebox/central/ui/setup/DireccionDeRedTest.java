package com.sigebox.central.ui.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.FightService;
import com.sigebox.central.ui.LiveRefresh;
import com.sigebox.central.ui.theme.FxTest;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-154: la laptop cambia de red (se reinicia el hotspot) con la central abierta. La dirección para los jueces y los
 * QR siguen a la IP actual; antes se quedaban con la primera y ningún teléfono la encontraba.
 */
class DireccionDeRedTest {

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private JudgeHub hub;
    private SetupScreen jueces;
    private volatile List<String> ips = List.of("192.168.1.118");
    private final AtomicInteger avisos = new AtomicInteger();
    private final List<Scene> escenas = new ArrayList<>();

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    @BeforeEach
    void abrir() {
        db = Database.open(dir.resolve("sigebox.db"));
        tokens = new SeatTokens();
        var fights = new FightService(db, tokens, () -> LocalDate.of(2026, 12, 20));
        hub = new JudgeHub(db, tokens, ServerEvents.NONE);
        fights.create("Rojo inventado", "Azul inventado", 3, 1).id();
        jueces = new SetupScreen(fights, hub, 8765, () -> { }, LiveRefresh.DIRECT);
        jueces.redes(() -> ips);
        jueces.alCambiarDireccion(avisos::incrementAndGet);
    }

    @AfterEach
    void cerrar() throws Exception {
        FxTest.onFx(() -> {
            escenas.forEach(s -> s.setRoot(new StackPane()));
            return null;
        });
        hub.close();
        db.close();
    }

    private static List<String> textos(Node node) {
        var out = new ArrayList<String>();
        if (node instanceof Labeled l && l.getText() != null) {
            out.add(l.getText());
        }
        if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> out.addAll(textos(c)));
        }
        return out;
    }

    private Node abrirJueces() throws Exception {
        return FxTest.onFx(() -> {
            var node = jueces.build();
            escenas.add(new Scene(new StackPane(node), 1280, 800));
            return node;
        });
    }

    /** El código de 6 dígitos del juez 1. */
    private static String codigo(Node node) throws Exception {
        return FxTest.onFx(() -> textos(node)).stream().map(t -> t.replaceAll("\\s", ""))
                .filter(t -> t.matches("\\d{6}")).findFirst().orElseThrow();
    }

    private static boolean dice(Node node, String texto) throws Exception {
        return FxTest.onFx(() -> textos(node)).contains(texto);
    }

    /** Espera a que la pantalla abierta, que se relee sola cada segundo, diga {@code texto}. */
    private static void espera(Node node, String texto) throws Exception {
        var limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (!dice(node, texto)) {
            assertTrue(System.nanoTime() < limite, "falta «" + texto + "»: " + FxTest.onFx(() -> textos(node)));
            Thread.sleep(50);
        }
    }

    @Test
    void alCambiarLaRedLaDireccionYLosQrUsanLaIpNueva() throws Exception {
        var node = abrirJueces();
        assertTrue(dice(node, "192.168.1.118 : 8765"));
        var anterior = codigo(node);

        ips = List.of("192.168.1.45");
        assertEquals("192.168.1.45:8765", jueces.direccion(), "la barra y la ayuda la dicen en cuanto la piden");
        espera(node, "192.168.1.45 : 8765");
        assertNotEquals(anterior, codigo(node), "el QR lleva la IP: se emite otro");
        assertTrue(tokens.lookup(codigo(node)).isPresent(), "el código nuevo sirve");
        assertEquals(1, avisos.get(), "la barra lateral se entera una vez");
    }

    @Test
    void laRedElegidaSeConservaMientrasSigaActiva() throws Exception {
        ips = List.of("192.168.1.118", "10.202.0.7");
        var node = abrirJueces();
        FxTest.onFx(() -> {
            var combo = combo(node);
            assertNotNull(combo, "con dos redes se puede elegir");
            combo.setValue("10.202.0.7");
            combo.fireEvent(new ActionEvent()); // sin ventana, elegir no lo dispara
            return null;
        });
        espera(node, "10.202.0.7 : 8765");
        ips = List.of("192.168.1.45", "10.202.0.7");
        assertEquals("10.202.0.7:8765", jueces.direccion(), "la que eligió la mesa sigue activa");

        ips = List.of("192.168.1.45");
        assertEquals("192.168.1.45:8765", jueces.direccion(), "ya no existe: pasa a la que hay");
    }

    @Test
    void unCorteBreveNoCambiaLaDireccionNiLosCodigos() throws Exception {
        var node = abrirJueces();
        var antes = codigo(node);
        ips = List.of("127.0.0.1"); // lo que da FightService sin ninguna red
        assertEquals("192.168.1.118:8765", jueces.direccion());
        Thread.sleep(1_500); // al menos una relectura
        assertEquals(antes, codigo(node), "el código que el juez está escribiendo sigue sirviendo");
        assertEquals(0, avisos.get());
    }

    @Test
    void siElHotspotVuelveRegresaASuDireccionAunqueHayaOtroAdaptador() throws Exception {
        ips = List.of("192.168.43.10", "192.168.56.1"); // el hotspot y un adaptador que siempre está
        var node = abrirJueces();
        assertTrue(dice(node, "192.168.43.10 : 8765"));
        ips = List.of("192.168.56.1");
        espera(node, "192.168.56.1 : 8765");
        ips = List.of("192.168.56.1", "192.168.43.10");
        espera(node, "192.168.43.10 : 8765");
        assertEquals("192.168.43.10:8765", jueces.direccion());
    }

    @Test
    void trasMudarseDeRedUnCorteBreveConservaLaNueva() throws Exception {
        ips = List.of("127.0.0.1"); // se abre antes de prender el hotspot
        var node = abrirJueces();
        ips = List.of("192.168.1.118");
        espera(node, "192.168.1.118 : 8765");
        ips = List.of("192.168.1.45");
        espera(node, "192.168.1.45 : 8765");
        var antes = codigo(node);
        ips = List.of("127.0.0.1");
        assertEquals("192.168.1.45:8765", jueces.direccion());
        Thread.sleep(1_500); // al menos una relectura
        assertEquals(antes, codigo(node));
    }

    @SuppressWarnings("unchecked")
    private static ComboBox<String> combo(Node node) {
        if (node instanceof ComboBox<?> c) {
            return (ComboBox<String>) c;
        }
        if (node instanceof Parent p) {
            for (var hijo : p.getChildrenUnmodifiable()) {
                var c = combo(hijo);
                if (c != null) {
                    return c;
                }
            }
        }
        return null;
    }
}
