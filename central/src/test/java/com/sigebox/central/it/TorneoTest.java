package com.sigebox.central.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.Division;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.dhatim.fastexcel.Workbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * QA-013: el escenario de extremo a extremo del torneo, con datos inventados. Esta primera parte cubre el
 * concentrado: un {@code .xlsx} de más de 200 inscritos con filas sucias (espacio duro, variantes de categoría,
 * pesos escritos de tres maneras y una fila sin peso) da las divisiones esperadas, incluida una de un solo inscrito.
 */
class TorneoTest {

    private static final String EVENTO = "ev-qa013";
    private static final String NBSP = " ";

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
        torneo = new TorneoService(db);
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    @Test
    void elConcentradoDeMasDe200InscritosDaLasDivisionesEsperadas() throws IOException {
        var filas = new ArrayList<String[]>();
        // 100 femenil SUB 15 54 kg: espacio duro en el nombre, categoría con doble espacio, peso con «KG».
        for (int i = 1; i <= 100; i++) {
            String categoria = i % 2 == 0 ? "SUB 15" : "sub  15";
            String peso = i % 2 == 0 ? "54" : "54 KG";
            filas.add(new String[] {"Ana" + NBSP + "Ficticia " + i, "Club Norte", "Femenil", categoria, peso});
        }
        // 100 varonil SUB 17 +90 kg: el peso escrito de tres maneras.
        String[] pesos = {"mas de 90 kg", "+90", "MAS 90 KG"};
        for (int i = 1; i <= 100; i++) {
            filas.add(new String[] {"Diego Ficticio " + i, "Club Sur", "Varonil", "SUB 17", pesos[i % 3]});
        }
        // Una femenil SUB 17 60 kg: la división de un solo inscrito.
        filas.add(new String[] {"Carla Ficticia", "Club Este", "Femenil", "SUB 17", "60 kg"});
        // Una fila sin peso: no entra a ninguna división.
        filas.add(new String[] {"Elisa Ficticia", "Club Oeste", "Femenil", "SUB 17", ""});
        assertTrue(filas.size() > 200, "más de 200 filas: " + filas.size());

        var archivo = dir.resolve("concentrado.xlsx");
        escribir(archivo, filas);

        torneo.subir(EVENTO, archivo);
        var divisiones = torneo.confirmar(EVENTO);

        assertEquals(3, divisiones.size(),
                "tres divisiones: femenil SUB 15 54, varonil SUB 17 +90 y femenil SUB 17 60");
        assertTrue(divisiones.stream().anyMatch(d -> d.inscritos() == 1), "una división de un solo inscrito");
        assertEquals(201, divisiones.stream().mapToInt(Division::inscritos).sum(),
                "201 inscritos con peso; la fila sin peso queda fuera");
    }

    /** Un {@code .xlsx} como el concentrado real: título en el renglón 1, encabezados en el 2 y datos desde el 3. */
    private static void escribir(Path archivo, List<String[]> filas) throws IOException {
        String[] encabezados = {"NOMBRE COMPLETO", "ALCALDIA/CLUB", "RAMA", "CATEGORIA", "DIVISION"};
        try (var out = Files.newOutputStream(archivo)) {
            var wb = new Workbook(out, "Prueba", "1.0");
            var ws = wb.newWorksheet("Concentrado");
            ws.value(0, 0, "CONCENTRADO COPA INVENTADA");
            for (int c = 0; c < encabezados.length; c++) {
                ws.value(1, c, encabezados[c]);
            }
            for (int r = 0; r < filas.size(); r++) {
                var fila = filas.get(r);
                for (int c = 0; c < fila.length; c++) {
                    ws.value(r + 2, c, fila[c]);
                }
            }
            wb.finish();
        }
    }
}
