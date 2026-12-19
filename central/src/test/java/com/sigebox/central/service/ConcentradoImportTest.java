package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.core.torneo.FilaConcentrado;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.dhatim.fastexcel.Workbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-075: lectura del concentrado .xlsx (spec 011 §A). Todos los datos son inventados. */
class ConcentradoImportTest {

    @TempDir
    Path dir;

    /** Encabezados en otro orden, con acentos, mayúsculas y espacios raros, debajo de un renglón de título. */
    static final Object[] ENCABEZADOS = {"División", " rama ", "Nombre  Completo", "CATEGORÍA", "alcaldía / club"};

    /** Seis filas inventadas (en el orden de {@link #ENCABEZADOS}); la última no trae peso. */
    static final Object[][] SEIS = {
        {54, "Femenil", "Ana Ficticia Uno", "SUB 15 (2012-2013)", "Club Norte"},
        {"54 kg", "femenil", "Berta Ficticia Dos", " SUB 15 (2012 - 2013)", "Club Sur"},
        {54, "FEMENIL", "Carla Ficticia Tres", "SUB 15 (2012-2013)", "Club Norte"},
        {"mas de 90 kg", "Varonil", "Diego Ficticio Cuatro", "SUB 17", "Club Este"},
        {"MAS 90 KG", "VARONIL", "Elias Ficticio Cinco", "SUB 17", "Club Oeste"},
        {"", "Varonil", "Fabian Ficticio Seis", "SUB 17", "Club Este"},
    };

    /** Escribe un .xlsx: un título en el renglón 1, los encabezados en el 2 y los datos desde el 3. */
    static Path xlsx(Path archivo, Object[] encabezados, Object[][] filas) throws IOException {
        try (var out = Files.newOutputStream(archivo)) {
            var wb = new Workbook(out, "Prueba", "1.0");
            var ws = wb.newWorksheet("Concentrado");
            ws.value(0, 0, "CONCENTRADO COPA INVENTADA");
            for (int c = 0; c < encabezados.length; c++) {
                ws.value(1, c, (String) encabezados[c]);
            }
            for (int r = 0; r < filas.length; r++) {
                for (int c = 0; c < filas[r].length; c++) {
                    Object v = filas[r][c];
                    if (v instanceof Number n) {
                        ws.value(r + 2, c, n);
                    } else if (v != null && !((String) v).isEmpty()) {
                        ws.value(r + 2, c, (String) v);
                    }
                }
            }
            wb.finish();
        }
        return archivo;
    }

    @Test
    void leeLasCincoColumnasPorEncabezadoSinImportarOrdenMayusculasAcentosNiEspacios() throws IOException {
        var filas = ConcentradoImport.leer(xlsx(dir.resolve("concentrado.xlsx"), ENCABEZADOS, SEIS));

        assertEquals(6, filas.size());
        assertEquals(FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15 (2012-2013)", "54"),
                filas.get(0));
        var segunda = filas.get(1);
        assertEquals(4, segunda.fila());
        assertEquals("Berta Ficticia Dos", segunda.nombre());
        assertEquals("Club Sur", segunda.club());
        assertEquals("femenil", segunda.rama());
        assertEquals(" SUB 15 (2012 - 2013)", segunda.categoria());
        assertEquals("54 kg", segunda.peso());
        var sinPeso = filas.get(5);
        assertEquals(8, sinPeso.fila());
        assertEquals("Fabian Ficticio Seis", sinPeso.nombre());
        assertTrue(sinPeso.peso() == null || sinPeso.peso().isBlank(), sinPeso.peso());
    }

    @Test
    void sinUnaColumnaSeRechazaConMensajeClaro() throws IOException {
        Object[] cuatro = {"NOMBRE COMPLETO", "ALCALDIA/CLUB", "RAMA", "CATEGORIA"};
        var archivo = xlsx(dir.resolve("incompleto.xlsx"), cuatro, new Object[][] {{"Ana", "Club", "Femenil", "SUB 15"}});

        var e = assertThrows(ConcentradoImport.Rechazo.class, () -> ConcentradoImport.leer(archivo));
        assertTrue(e.getMessage().contains("DIVISION"), e.getMessage());
    }

    @Test
    void unArchivoDeMasDe5MbSeRechaza() throws IOException {
        var archivo = dir.resolve("grande.xlsx");
        Files.write(archivo, new byte[(int) ConcentradoImport.MAX_BYTES + 1]);

        var e = assertThrows(ConcentradoImport.Rechazo.class, () -> ConcentradoImport.leer(archivo));
        assertTrue(e.getMessage().contains("5 MB"), e.getMessage());
    }

    @Test
    void unArchivoDeMasDe5000FilasSeRechaza() throws IOException {
        var filas = new Object[ConcentradoImport.MAX_FILAS + 1][];
        for (int i = 0; i < filas.length; i++) {
            filas[i] = new Object[] {54, "Femenil", "Persona Inventada " + i, "SUB 15", "Club"};
        }
        var archivo = xlsx(dir.resolve("largo.xlsx"), ENCABEZADOS, filas);

        var e = assertThrows(ConcentradoImport.Rechazo.class, () -> ConcentradoImport.leer(archivo));
        assertTrue(e.getMessage().contains("5000"), e.getMessage());
    }

    @Test
    void justo5000FilasSiSeLeen() throws IOException {
        var filas = new Object[ConcentradoImport.MAX_FILAS][];
        for (int i = 0; i < filas.length; i++) {
            filas[i] = new Object[] {54, "Femenil", "Persona Inventada " + i, "SUB 15", "Club"};
        }
        var archivo = xlsx(dir.resolve("limite.xlsx"), ENCABEZADOS, filas);

        assertEquals(ConcentradoImport.MAX_FILAS, ConcentradoImport.leer(archivo).size());
    }

    @Test
    void loQueNoEsXlsxSeRechaza() throws IOException {
        var csv = dir.resolve("concentrado.csv");
        Files.writeString(csv, "NOMBRE COMPLETO,ALCALDIA/CLUB,RAMA,CATEGORIA,DIVISION\n");
        var falso = dir.resolve("falso.xlsx");
        Files.writeString(falso, "esto no es un libro de Excel");
        var xlsxConOtroNombre = xlsx(dir.resolve("libro.xls"), ENCABEZADOS, SEIS);

        for (var archivo : List.of(csv, falso, xlsxConOtroNombre, dir.resolve("no-existe.xlsx"))) {
            var e = assertThrows(ConcentradoImport.Rechazo.class, () -> ConcentradoImport.leer(archivo),
                    archivo.toString());
            assertTrue(e.getMessage().contains(".xlsx"), e.getMessage());
        }
    }
}
