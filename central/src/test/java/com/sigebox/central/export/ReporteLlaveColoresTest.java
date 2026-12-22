package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;

/** DSK-119: en la tabla de la llave, la esquina roja y la azul van en sus colores (rojo y azul de la marca). */
class ReporteLlaveColoresTest {

    private static final int RONDA = 0;
    private static final int COMBATE = 1;
    private static final int ROJA = 2;
    private static final int AZUL = 3;
    private static final int RESULTADO = 4;

    private static PdfPTable tabla() {
        return ReporteLlave.tabla(List.of(
                new ReporteLlave.Renglon(1, 1, "Ana Ficticia Uno", "Berta Ficticia Dos", "Gana Roja · WP 3:2"),
                new ReporteLlave.Renglon(2, 1, "Por definir", "Por definir", "Por definir")));
    }

    /** La celda de la fila {@code fila} (0 = cabecera) y la columna {@code col}. */
    private static PdfPCell celda(PdfPTable t, int fila, int col) {
        return t.getRow(fila).getCells()[col];
    }

    private static Color texto(PdfPCell c) {
        return c.getPhrase().getFont().getColor();
    }

    @Test
    void laCabeceraRojaYAzulVanEnSusColores() {
        var t = tabla();
        assertEquals(HojaMembretada.ROJO, celda(t, 0, ROJA).getBackgroundColor(), "cabecera Roja en el rojo de la marca");
        assertEquals(HojaMembretada.AZUL, celda(t, 0, AZUL).getBackgroundColor(), "cabecera Azul en el azul de la marca");
        assertEquals(Color.WHITE, texto(celda(t, 0, ROJA)), "texto blanco sobre el rojo");
        assertEquals(Color.WHITE, texto(celda(t, 0, AZUL)), "texto blanco sobre el azul");
    }

    @Test
    void lasCeldasDeCadaEsquinaTienenSuFondoClaro() {
        var t = tabla();
        for (int fila = 1; fila <= 2; fila++) {
            assertEquals(HojaMembretada.ROJO_SUAVE, celda(t, fila, ROJA).getBackgroundColor(), "fila " + fila + " Roja");
            assertEquals(HojaMembretada.AZUL_SUAVE, celda(t, fila, AZUL).getBackgroundColor(), "fila " + fila + " Azul");
            // Texto oscuro (no blanco ni el color de la esquina): se lee también en blanco y negro.
            assertNotEquals(Color.WHITE, texto(celda(t, fila, ROJA)));
            assertNotEquals(Color.WHITE, texto(celda(t, fila, AZUL)));
        }
        // «Por definir» conserva el color de su esquina (fila 2).
        assertEquals(HojaMembretada.ROJO_SUAVE, celda(t, 2, ROJA).getBackgroundColor());
        assertEquals(HojaMembretada.AZUL_SUAVE, celda(t, 2, AZUL).getBackgroundColor());
    }

    @Test
    void lasDemasColumnasNoCambian() {
        var t = tabla();
        for (int col : new int[] {RONDA, COMBATE, RESULTADO}) {
            assertEquals(ReporteLlave.HEAD, celda(t, 0, col).getBackgroundColor(), "cabecera de la columna " + col);
            for (int fila = 1; fila <= 2; fila++) {
                assertEquals(null, celda(t, fila, col).getBackgroundColor(), "fila " + fila + " columna " + col);
            }
        }
    }

    /** Captura para el crítico: una llave de 8 con resultados, en {@code $SIGEBOX_SCREENSHOTS/llave-colores.pdf}. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLaLlaveConColores() throws Exception {
        var r = new ReporteLlave("Copa Inventada", "Femenil · Sub 17 · 75 kg", "22/12/2026", 8, List.of(
                new ReporteLlave.Renglon(1, 1, "ANA FICTICIA UNO", "BERTA FICTICIA DOS", "Gana Roja · WP 3:0"),
                new ReporteLlave.Renglon(1, 2, "CARLA FICTICIA TRES", "DIANA FICTICIA CUATRO", "Gana Azul · WP 2:1"),
                new ReporteLlave.Renglon(1, 3, "ELENA FICTICIA CINCO", "FÁTIMA FICTICIA SEIS", "Gana Roja · RSC"),
                new ReporteLlave.Renglon(1, 4, "GABY FICTICIA SIETE", "HILDA FICTICIA OCHO", "Por pelear"),
                new ReporteLlave.Renglon(2, 1, "ANA FICTICIA UNO", "DIANA FICTICIA CUATRO", "Por pelear"),
                new ReporteLlave.Renglon(2, 2, "ELENA FICTICIA CINCO", "Por definir", "Por definir"),
                new ReporteLlave.Renglon(3, 1, "Por definir", "Por definir", "Por definir")), null);
        var reloj = Clock.fixed(Instant.parse("2026-12-22T18:00:00Z"), ZoneId.of("UTC"));
        var dir = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(dir);
        Files.write(dir.resolve("llave-colores.pdf"), r.pdf(reloj));
    }
}
