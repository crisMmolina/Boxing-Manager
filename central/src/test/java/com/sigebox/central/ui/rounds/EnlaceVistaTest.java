package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.server.JudgeHub.Presencia;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.ui.theme.FxTest;
import java.util.List;
import org.junit.jupiter.api.Test;

/** DSK-059: tres estados con forma y texto, y la antigüedad del último mensaje. */
class EnlaceVistaTest {

    private static final List<RoundService.Judge> JUECES = List.of(new RoundService.Judge(1, "Ana", true),
            new RoundService.Judge(2, "María López", true));

    @Test
    void cadaEstadoTieneSuTexto() {
        assertEquals("Conectado", EnlaceVista.texto(Enlace.CONECTADO));
        assertEquals("Reconectando…", EnlaceVista.texto(Enlace.RECONECTANDO));
        assertEquals("Sin conexión", EnlaceVista.texto(Enlace.SIN_CONEXION));
    }

    @Test
    void conectadoEsPuntoLlenoReconectandoAnilloDiscontinuoYSinConexionAnillo() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            var lleno = EnlaceVista.indicador(Enlace.CONECTADO, "Juez 1");
            assertTrue(lleno.getStyleClass().contains("connected"));
            assertTrue(lleno.getStrokeDashArray().isEmpty());
            assertEquals("Juez 1, conectado", lleno.getAccessibleText());

            var discontinuo = EnlaceVista.indicador(Enlace.RECONECTANDO, "Juez 2");
            assertFalse(discontinuo.getStyleClass().contains("connected"));
            assertFalse(discontinuo.getStrokeDashArray().isEmpty(), "el anillo de Reconectando va a trazos");
            assertEquals("Juez 2, reconectando", discontinuo.getAccessibleText());

            var anillo = EnlaceVista.indicador(Enlace.SIN_CONEXION, "Juez 3");
            assertFalse(anillo.getStyleClass().contains("connected"));
            assertTrue(anillo.getStrokeDashArray().isEmpty());
            assertEquals("Juez 3, sin conexión", anillo.getAccessibleText());
            return null;
        });
    }

    @Test
    void vistoDiceHaceCuantoLlegoElUltimoMensaje() {
        assertEquals("visto hace 2 s", EnlaceVista.visto(10_000, 12_400));
        assertEquals("visto hace 0 s", EnlaceVista.visto(10_000, 10_000));
        assertEquals("visto hace 59 s", EnlaceVista.visto(0, 59_999));
        assertEquals("visto hace 1 min", EnlaceVista.visto(0, 60_000));
        assertEquals("visto hace 12 min", EnlaceVista.visto(0, 12 * 60_000 + 5_000));
        assertEquals("", EnlaceVista.visto(-1, 12_000), "nunca llegó un mensaje: no se inventa una hora");
    }

    @Test
    void elAvisoNombraAlJuezCaidoYDesdeCuando() {
        var p = List.of(new Presencia(1, Enlace.CONECTADO, 100_000), new Presencia(2, Enlace.SIN_CONEXION, 80_000));
        assertEquals("Juez 2 sin conexión desde hace 25 s", EnlaceVista.aviso(JUECES, p, 105_000));
    }

    @Test
    void conTodosConectadosNoHayAviso() {
        var p = List.of(new Presencia(1, Enlace.CONECTADO, 100_000), new Presencia(2, Enlace.CONECTADO, 99_000));
        assertNull(EnlaceVista.aviso(JUECES, p, 105_000));
    }

    @Test
    void reconectandoTrasUnHuecoTambienAvisaPeroNoAlVolver() {
        var callado = List.of(new Presencia(1, Enlace.CONECTADO, 100_000),
                new Presencia(2, Enlace.RECONECTANDO, 90_000));
        assertEquals("Juez 2 sin señal desde hace 15 s", EnlaceVista.aviso(JUECES, callado, 105_000));
        var volviendo = List.of(new Presencia(1, Enlace.CONECTADO, 100_000),
                new Presencia(2, Enlace.RECONECTANDO, 104_000));
        assertNull(EnlaceVista.aviso(JUECES, volviendo, 105_000), "ya manda mensajes: se reconectó");
    }

    @Test
    void dosJuecesCaidosVanEnElMismoAviso() {
        var p = List.of(new Presencia(1, Enlace.SIN_CONEXION, 95_000), new Presencia(2, Enlace.SIN_CONEXION, 80_000));
        assertEquals("Juez 1 sin conexión desde hace 10 s · Juez 2 sin conexión desde hace 25 s",
                EnlaceVista.aviso(JUECES, p, 105_000));
    }
}
