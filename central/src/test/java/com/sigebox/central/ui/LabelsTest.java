package com.sigebox.central.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.Ganador;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.TipoDecision;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Nada de lo que muestra la central queda como código: cada enum y cada tipo de evento tiene etiqueta. */
class LabelsTest {

    @Test
    void cadaEstadoDeTarjetaTieneEtiqueta() {
        assertLabels(EstadoTarjeta.values(), Labels::of);
        assertEquals("Tardía", Labels.of(EstadoTarjeta.TARDIA));
    }

    @Test
    void cadaValorDeLosDemasEnumsTieneEtiqueta() {
        assertLabels(EstadoPelea.values(), Labels::of);
        assertLabels(EstadoRound.values(), Labels::of);
        assertLabels(EstadoConexion.values(), Labels::of);
        assertLabels(TipoDecision.values(), Labels::of);
        assertLabels(MotivoTerminacion.values(), Labels::of);
        assertLabels(Ganador.values(), Labels::of);
        assertLabels(OrigenTarjeta.values(), Labels::of);
        assertEquals("KO técnico", Labels.of(MotivoTerminacion.KOT));
        assertEquals("En curso", Labels.of(EstadoPelea.EN_CURSO));
    }

    /** Literales en mayúsculas que no son tipos de evento: carpeta, variable de entorno y palabras a teclear. */
    private static final Set<String> NO_SON_EVENTOS = Set.of("SIGEBOX", "APPDATA", "TERMINAR", "AVANZAR");

    /**
     * Recorre el código de la central (sin {@code Labels}): todo literal en mayúsculas es un tipo de
     * evento y debe tener etiqueta, o estar en {@link #NO_SON_EVENTOS}.
     */
    @Test
    void cadaTipoDeEventoQueEscribeLaCentralTieneEtiqueta() throws IOException {
        var codes = new TreeSet<String>();
        var literal = Pattern.compile("\"([A-Z]{4,}(?:_[A-Z]+)*)\"");
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (var f : files.filter(p -> p.toString().endsWith(".java") && !p.endsWith("Labels.java")).toList()) {
                var m = literal.matcher(Files.readString(f));
                while (m.find()) {
                    if (!NO_SON_EVENTOS.contains(m.group(1))) {
                        codes.add(m.group(1));
                    }
                }
            }
        }
        assertTrue(codes.contains("SUBMIT_ROUND") && codes.contains("TERMS_ACCEPTED") && codes.contains("MALFORMED"), codes.toString());
        var missing = codes.stream().filter(c -> !Labels.EVENTOS.containsKey(c)).toList();
        assertEquals(List.of(), missing, "tipos sin etiqueta");
        for (var label : Labels.EVENTOS.values()) {
            assertFalse(label.isBlank());
            assertFalse(label.contains("_"), label);
        }
    }

    @Test
    void unTipoDesconocidoSeMuestraComoSuCodigo() {
        assertEquals("APP_START", Labels.evento("APP_START"));
        assertEquals("", Labels.evento(null));
    }

    @Test
    void mensajeDeTarjetaDeRound() {
        assertEquals("Tarjeta de round", Labels.evento("SUBMIT_ROUND"));
        assertEquals("Juez 2 · round 3 · tardía", Labels.mensaje("SUBMIT_ROUND", "lugar 2 round 3 TARDIA"));
        assertEquals("Tarjeta de round · Juez 2 · round 3 · tardía",
                Labels.linea("SUBMIT_ROUND", "lugar 2 round 3 TARDIA"));
    }

    @Test
    void mensajesConLugarRoundYCodigos() {
        assertEquals("Juez 1", Labels.mensaje("JOIN_APPROVED", "lugar 1"));
        assertEquals("Juez 3 · al reconectar", Labels.mensaje("NEXT_FIGHT_SENT", "lugar 3 al reconectar"));
        assertEquals("Juez 2 · round 1 · 10-9 → 9-10", Labels.mensaje("CARD_CORRECTED", "juez 2 round 1 10-9 → 9-10"));
        assertEquals("round 3 · faltantes [1, 2]", Labels.mensaje("ROUND_CLOSED_FORCED", "round 3 faltantes [1, 2]"));
        assertEquals("KO técnico · round 3 · 1:42 · gana roja",
                Labels.mensaje("FIGHT_TERMINATED", "KOT round 3 1:42 gana ROJA"));
        assertEquals("Términos aceptados", Labels.linea("TERMS_ACCEPTED", null));
    }

    @Test
    void elTitularYLosTextosLibresNoSeTocan() {
        var headline = "Gana KO Pérez por KO (round 3, 1:42)";
        assertEquals(headline, Labels.mensaje("FIGHT_CLOSED", headline));
        assertEquals("función f-1, sigue p-2", Labels.mensaje("SIGUIENTE_PELEA", "función f-1, sigue p-2"));
        assertEquals("", Labels.mensaje("FIGHT_ENDED", null));
    }

    /** DSK-075: los tipos de la bitácora del concentrado y de los cambios a mano tienen etiqueta en español. */
    @Test
    void losTiposDelConcentradoYDeLasDivisionesTienenEtiqueta() {
        for (var tipo : List.of("CONCENTRADO_REVISADO", "CONCENTRADO_CONFIRMADO", "CONCENTRADO_FILA_CORREGIDA",
                "CONCENTRADO_FILA_DESCARTADA", "DIVISION_CREADA", "DIVISION_RENOMBRADA", "DIVISIONES_UNIDAS",
                "INSCRITO_AGREGADO", "INSCRITO_EDITADO", "INSCRITO_MOVIDO", "INSCRITO_BAJA")) {
            assertNotEquals(tipo, Labels.evento(tipo), tipo);
        }
        assertEquals("Inscrito movido de división · inscrito 4 · división 1 → división 2",
                Labels.linea("INSCRITO_MOVIDO", "inscrito 4 · división 1 → división 2"));
    }

    /** DSK-078: los tipos de la bitácora del sorteo tienen etiqueta y su detalle no se reescribe ("lugar" no es juez). */
    @Test
    void losTiposDelSorteoTienenEtiquetaYSuDetalleNoSeTraduce() {
        for (var tipo : List.of("SORTEO", "SORTEO_BLOQUEADO", "SORTEO_DESBLOQUEADO", "LUGAR_MOVIDO")) {
            assertNotEquals(tipo, Labels.evento(tipo), tipo);
        }
        assertEquals("Sorteo · división 3 · sorteo 2 · semilla 22 · 5 inscritos",
                Labels.linea("SORTEO", "división 3 · sorteo 2 · semilla 22 · 5 inscritos"));
        assertEquals("Lugar movido a mano · división 3 · lugar 1 ↔ lugar 4 · motivo: pedido de la mesa",
                Labels.linea("LUGAR_MOVIDO", "división 3 · lugar 1 ↔ lugar 4 · motivo: pedido de la mesa"));
        assertEquals("Sorteo bloqueado · división 3 · sorteo 2 · Bloquear sorteo",
                Labels.linea("SORTEO_BLOQUEADO", "división 3 · sorteo 2 · Bloquear sorteo"));
        assertEquals("Sorteo desbloqueado · división 3 · motivo: se bloqueó por error",
                Labels.linea("SORTEO_DESBLOQUEADO", "división 3 · motivo: se bloqueó por error"));
    }

    /** DSK-080: la bitácora de combates y resultados de papel tiene etiqueta y su detalle no se reescribe. */
    @Test
    void losTiposDeCombatesYResultadosDePapelTienenEtiqueta() {
        for (var tipo : List.of("COMBATE_EN_VIVO", "RESULTADO_PAPEL", "RESULTADO_ANULADO", "AVANCE_WO")) {
            assertNotEquals(tipo, Labels.evento(tipo), tipo);
        }
        assertEquals("Resultado capturado desde papel · combate 4 · WP ROJA",
                Labels.linea("RESULTADO_PAPEL", "combate 4 · WP ROJA"));
    }

    /** DSK-082: los cambios a mano de las sesiones tienen etiqueta y «lugar» no se lee como juez. */
    @Test
    void losTiposDeLasSesionesTienenEtiquetaYSuDetalleNoSeTraduce() {
        for (var tipo : List.of("SESION_ORDEN", "SESION_MOVIDA")) {
            assertNotEquals(tipo, Labels.evento(tipo), tipo);
        }
        assertEquals("Orden de la sesión cambiado a mano · combate 7 · sesión 1 · lugar 3 → lugar 1",
                Labels.linea("SESION_ORDEN", "combate 7 · sesión 1 · lugar 3 → lugar 1"));
        assertEquals("Combate movido a otra sesión · combate 7 · sesión 1 → sesión 2",
                Labels.linea("SESION_MOVIDA", "combate 7 · sesión 1 → sesión 2"));
    }

    /** DSK-082 (DESIGN §7.6): el resultado de un combate dice quién ganó, el método y la decisión. */
    @Test
    void elResultadoDeUnCombateEsExplicito() {
        assertEquals("Gana Roja · WP 4:1", Labels.resultado(new ResultadoCombate(ResultadoCombate.Ganador.ROJA,
                Metodo.WP, null, new ResultadoCombate.Votos(4, 1), ResultadoCombate.Origen.PAPEL)));
        assertEquals("Gana Azul · RSC R2", Labels.resultado(new ResultadoCombate(ResultadoCombate.Ganador.AZUL,
                Metodo.RSC, 2, null, ResultadoCombate.Origen.PAPEL)));
        assertEquals("Gana Roja · WO", Labels.resultado(new ResultadoCombate(ResultadoCombate.Ganador.ROJA,
                Metodo.WO, null, null, ResultadoCombate.Origen.PAPEL)));
        assertEquals("DWO · nadie avanza", Labels.resultado(new ResultadoCombate(ResultadoCombate.Ganador.NINGUNO,
                Metodo.DWO, null, null, ResultadoCombate.Origen.PAPEL)));
        assertEquals("Gana Azul · KO R1", Labels.resultado(new ResultadoCombate(ResultadoCombate.Ganador.AZUL,
                Metodo.KO, 1, null, ResultadoCombate.Origen.SISTEMA)));
        assertEquals("Gana Roja · DSQ R3", Labels.resultado(new ResultadoCombate(ResultadoCombate.Ganador.ROJA,
                Metodo.DSQ, 3, null, ResultadoCombate.Origen.PAPEL)));
    }

    /** DSK-080: método, ganador y origen de un combate del torneo se muestran en español. */
    @Test
    void losEnumsDeLaLlaveTienenEtiqueta() {
        assertLabels(Metodo.values(), Labels::of);
        assertLabels(ResultadoCombate.Ganador.values(), Labels::of);
        assertLabels(ResultadoCombate.Origen.values(), Labels::of);
        assertEquals("Decisión por puntos", Labels.of(Metodo.WP));
        assertEquals("Papel", Labels.of(ResultadoCombate.Origen.PAPEL));
    }

    private static <E extends Enum<E>> void assertLabels(E[] values, Function<E, String> label) {
        Set<String> seen = new HashSet<>();
        for (var v : values) {
            var text = label.apply(v);
            assertFalse(text == null || text.isBlank(), v.name());
            assertFalse(text.contains("_"), text);
            if (v.name().length() > 3) { // KO y KOT se dicen igual en español
                assertNotEquals(v.name(), text);
            }
            assertTrue(seen.add(text), "etiqueta repetida: " + text);
        }
    }
}
