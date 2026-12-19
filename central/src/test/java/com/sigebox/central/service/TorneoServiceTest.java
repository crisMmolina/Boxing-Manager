package com.sigebox.central.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LlaveRepository;
import com.sigebox.central.ui.Labels;
import com.sigebox.core.torneo.FilaConcentrado;
import com.sigebox.core.torneo.Observacion;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DSK-075: concentrado → revisión → divisiones, y los cambios a mano (spec 011 §A). Datos inventados. */
class TorneoServiceTest {

    private static final String EVENTO = "ev-1";

    @TempDir
    Path dir;

    private Database db;
    private TorneoService torneo;
    private FuncionRepository funciones;

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("sigebox.db"));
        funciones = new FuncionRepository(db);
        funciones.save(new FuncionRepository.FuncionRow(EVENTO, "Copa inventada", "2026-12-20", 3, 3));
        torneo = new TorneoService(db);
    }

    @AfterEach
    void close() {
        db.close();
    }

    /** Seis filas crudas: dos divisiones (F SUB 15 54 con 3, V SUB 17 +90 con 2) y una sin peso. */
    private static List<FilaConcentrado> seis() {
        return List.of(
                FilaConcentrado.cruda(3, "Ana Ficticia Uno", "Club Norte", "Femenil", "SUB 15 (2012-2013)", "54"),
                FilaConcentrado.cruda(4, "Berta\u00A0Ficticia Dos", "Club Sur", "femenil", " SUB 15 (2012 - 2013)", "54 kg"),
                FilaConcentrado.cruda(5, "Carla Ficticia Tres", "Club Norte", "FEMENIL", "SUB 15 (2012-2013)", "54"),
                FilaConcentrado.cruda(6, "Diego Ficticio Cuatro", "Club Este", "Varonil", "SUB 17", "mas de 90 kg"),
                FilaConcentrado.cruda(7, "Elias Ficticio Cinco", "Club Oeste", "VARONIL", "SUB 17", "MAS 90 KG"),
                FilaConcentrado.cruda(8, "Fabian Ficticio Seis", "Club Este", "Varonil", "SUB 17", null));
    }

    private TorneoService.Division division(String rama, String peso) {
        return torneo.divisiones(EVENTO).stream().filter(d -> d.rama().equals(rama) && d.peso().equals(peso))
                .findFirst().orElseThrow();
    }

    private List<String> nombres(long divisionId) {
        return torneo.inscritos(EVENTO).stream().filter(i -> i.divisionId() == divisionId && !i.baja())
                .map(TorneoService.Inscrito::nombre).toList();
    }

    @Test
    void revisarGuardaLasFilasConSusObservacionesSinCrearDivisiones() {
        var filas = new ArrayList<>(seis());
        filas.add(FilaConcentrado.cruda(9, "Ana Ficticia Uno", "Club Otro", "Mixto", "SUB 17", "77 libras"));

        var revisadas = torneo.revisar(EVENTO, filas);

        assertEquals(7, revisadas.size());
        assertEquals(revisadas, torneo.filas(EVENTO));
        var berta = revisadas.get(1);
        assertEquals("BERTA FICTICIA DOS", berta.nombre());
        assertEquals("SUB 15 (2012-2013)", berta.categoria());
        assertEquals("54", berta.peso());
        assertEquals(TorneoService.EstadoFila.OK, berta.estado());
        assertEquals(Set.of(), berta.observaciones());
        assertEquals("+90", revisadas.get(3).peso());
        var sinPeso = revisadas.get(5);
        assertEquals(TorneoService.EstadoFila.APARTADA, sinPeso.estado());
        assertEquals(Set.of(Observacion.INCOMPLETA), sinPeso.observaciones());
        assertEquals(Set.of(Observacion.REPETIDA), revisadas.get(0).observaciones());
        assertEquals(Set.of(Observacion.REPETIDA, Observacion.NO_RECONOCIDA), revisadas.get(6).observaciones());
        assertEquals(TorneoService.EstadoFila.OK, revisadas.get(6).estado());
        assertEquals(List.of(), torneo.divisiones(EVENTO), "revisar no crea nada");
        assertEquals(List.of(), torneo.inscritos(EVENTO));
        assertTrue(funciones.bitacora(EVENTO).contains("CONCENTRADO_REVISADO"));
    }

    @Test
    void confirmarCreaDivisionesEInscritosSoloConLasFilasOkYLasApartadasSiguenVisibles() {
        torneo.revisar(EVENTO, seis());

        var divisiones = torneo.confirmar(EVENTO);

        assertEquals(2, divisiones.size());
        var f54 = divisiones.get(0);
        assertEquals(List.of("FEMENIL", "SUB 15 (2012-2013)", "54", 1, 3),
                List.of(f54.rama(), f54.categoria(), f54.peso(), f54.orden(), f54.inscritos()));
        var v90 = divisiones.get(1);
        assertEquals(List.of("VARONIL", "SUB 17", "+90", 2, 2),
                List.of(v90.rama(), v90.categoria(), v90.peso(), v90.orden(), v90.inscritos()));
        assertFalse(f54.nombre().isBlank());
        assertEquals(divisiones, torneo.divisiones(EVENTO));
        assertEquals(List.of("ANA FICTICIA UNO", "BERTA FICTICIA DOS", "CARLA FICTICIA TRES"), nombres(f54.id()));
        assertEquals(List.of("DIEGO FICTICIO CUATRO", "ELIAS FICTICIO CINCO"), nombres(v90.id()));
        assertEquals(5, torneo.inscritos(EVENTO).size());
        var apartadas = torneo.filas(EVENTO).stream().filter(f -> f.estado() == TorneoService.EstadoFila.APARTADA)
                .toList();
        assertEquals(1, apartadas.size());
        assertEquals("FABIAN FICTICIO SEIS", apartadas.get(0).nombre());
        assertTrue(funciones.bitacora(EVENTO).contains("CONCENTRADO_CONFIRMADO"));
    }

    @Test
    void unaFilaCorregidaAManoDejaDeEstarApartadaYUnaDescartadaNoEntra() {
        torneo.revisar(EVENTO, seis());

        var corregida = torneo.corregir(EVENTO,
                FilaConcentrado.cruda(8, "Fabian Ficticio Seis", "Club Este", "Varonil", "SUB 17", "mas 90"));
        assertEquals(TorneoService.EstadoFila.OK, corregida.estado());
        assertEquals("+90", corregida.peso());
        torneo.descartar(EVENTO, 3);

        torneo.confirmar(EVENTO);

        assertEquals(List.of("BERTA FICTICIA DOS", "CARLA FICTICIA TRES"), nombres(division("FEMENIL", "54").id()));
        assertEquals(3, nombres(division("VARONIL", "+90").id()).size());
        assertEquals(TorneoService.EstadoFila.DESCARTADA, torneo.filas(EVENTO).get(0).estado());
        var bitacora = funciones.bitacora(EVENTO);
        assertTrue(bitacora.contains("CONCENTRADO_FILA_CORREGIDA") && bitacora.contains("CONCENTRADO_FILA_DESCARTADA"),
                bitacora.toString());
    }

    @Test
    void subirUnXlsxDeSeisFilasDaDosDivisionesYUnaFilaApartada() throws Exception {
        var archivo = ConcentradoImportTest.xlsx(dir.resolve("concentrado.xlsx"), ConcentradoImportTest.ENCABEZADOS,
                ConcentradoImportTest.SEIS);

        var filas = torneo.subir(EVENTO, archivo);
        var divisiones = torneo.confirmar(EVENTO);

        assertEquals(6, filas.size());
        assertEquals(2, divisiones.size());
        assertEquals(List.of(3, 2), divisiones.stream().map(TorneoService.Division::inscritos).toList());
        assertEquals(1, torneo.filas(EVENTO).stream()
                .filter(f -> f.estado() == TorneoService.EstadoFila.APARTADA).count());
    }

    @Test
    void unArchivoRechazadoNoCambiaNada() throws Exception {
        torneo.revisar(EVENTO, seis());
        torneo.confirmar(EVENTO);
        var antesFilas = torneo.filas(EVENTO);
        var antesDivisiones = torneo.divisiones(EVENTO);
        var antesBitacora = funciones.bitacora(EVENTO);
        var falso = dir.resolve("falso.xlsx");
        Files.writeString(falso, "no es Excel");

        assertThrows(ConcentradoImport.Rechazo.class, () -> torneo.subir(EVENTO, falso));

        assertEquals(antesFilas, torneo.filas(EVENTO));
        assertEquals(antesDivisiones, torneo.divisiones(EVENTO));
        assertEquals(antesBitacora, funciones.bitacora(EVENTO));
    }

    @Test
    void volverASubirReemplazaElAnteriorSiNingunaDivisionEstaBloqueada() {
        torneo.revisar(EVENTO, seis());
        torneo.confirmar(EVENTO);

        torneo.revisar(EVENTO, List.of(
                FilaConcentrado.cruda(2, "Gala Ficticia Siete", "Club Norte", "Femenil", "SUB 19", "60"),
                FilaConcentrado.cruda(3, "Hilda Ficticia Ocho", "Club Sur", "Femenil", "SUB 19", "60")));
        var divisiones = torneo.confirmar(EVENTO);

        assertEquals(2, torneo.filas(EVENTO).size());
        assertEquals(1, divisiones.size());
        assertEquals("SUB 19", divisiones.get(0).categoria());
        assertEquals(List.of("GALA FICTICIA SIETE", "HILDA FICTICIA OCHO"),
                torneo.inscritos(EVENTO).stream().map(TorneoService.Inscrito::nombre).toList());
    }

    @Test
    void volverASubirConUnaDivisionBloqueadaSeRechazaSinCambiarNada() {
        torneo.revisar(EVENTO, seis());
        torneo.confirmar(EVENTO);
        var llaves = new LlaveRepository(db);
        long id = division("VARONIL", "+90").id();
        llaves.guardar(id, 2);
        llaves.bloquear(id, 1_000L, "boton");
        var antesFilas = torneo.filas(EVENTO);
        var antesDivisiones = torneo.divisiones(EVENTO);

        var otra = List.of(FilaConcentrado.cruda(2, "Gala Ficticia Siete", "Club Norte", "Femenil", "SUB 19", "60"));
        assertThrows(IllegalStateException.class, () -> torneo.revisar(EVENTO, otra));
        assertThrows(IllegalStateException.class, () -> torneo.confirmar(EVENTO));

        assertEquals(antesFilas, torneo.filas(EVENTO));
        assertEquals(antesDivisiones, torneo.divisiones(EVENTO));
        assertTrue(division("VARONIL", "+90").bloqueada());
    }

    @Test
    void losCambiosAManoQuedanEnLaBitacoraConSuEtiqueta() {
        torneo.revisar(EVENTO, seis());
        torneo.confirmar(EVENTO);
        long f54 = division("FEMENIL", "54").id();
        long v90 = division("VARONIL", "+90").id();

        long nueva = torneo.crearDivision(EVENTO, "femenil", "sub 15 (2012 - 2013)", "57 kg");
        var creada = torneo.divisiones(EVENTO).stream().filter(d -> d.id() == nueva).findFirst().orElseThrow();
        assertEquals(List.of("FEMENIL", "SUB 15 (2012-2013)", "57", 0), List.of(creada.rama(), creada.categoria(),
                creada.peso(), creada.inscritos()));
        assertThrows(IllegalArgumentException.class, () -> torneo.crearDivision(EVENTO, "Femenil", "SUB 15 (2012-2013)", "57"));
        torneo.renombrarDivision(EVENTO, nueva, "Femenil 57 especial");
        assertEquals("Femenil 57 especial", division("FEMENIL", "57").nombre());

        long agregado = torneo.agregarInscrito(EVENTO, nueva, " Ines  Ficticia Nueve ", "Club Centro");
        torneo.editarInscrito(EVENTO, agregado, "Ines Ficticia Nueve Bis", "Club Centro Dos");
        var ines = torneo.inscritos(EVENTO).stream().filter(i -> i.id() == agregado).findFirst().orElseThrow();
        assertEquals(List.of("INES FICTICIA NUEVE BIS", "CLUB CENTRO DOS", nueva),
                List.of(ines.nombre(), ines.club(), ines.divisionId()));

        long ana = torneo.inscritos(EVENTO).stream().filter(i -> i.nombre().equals("ANA FICTICIA UNO"))
                .findFirst().orElseThrow().id();
        torneo.moverInscrito(EVENTO, ana, nueva);
        assertEquals(List.of("ANA FICTICIA UNO", "INES FICTICIA NUEVE BIS"), nombres(nueva));
        assertEquals(2, nombres(f54).size());

        torneo.darDeBaja(EVENTO, agregado);
        assertTrue(torneo.inscritos(EVENTO).stream().anyMatch(i -> i.id() == agregado && i.baja()), "baja no borra");
        assertEquals(List.of("ANA FICTICIA UNO"), nombres(nueva));

        torneo.unirDivisiones(EVENTO, f54, nueva);
        assertEquals(List.of(f54, v90), torneo.divisiones(EVENTO).stream().map(TorneoService.Division::id).toList());
        assertEquals(3, nombres(f54).size());
        assertEquals(3, division("FEMENIL", "54").inscritos());

        var tipos = List.of("DIVISION_CREADA", "DIVISION_RENOMBRADA", "INSCRITO_AGREGADO", "INSCRITO_EDITADO",
                "INSCRITO_MOVIDO", "INSCRITO_BAJA", "DIVISIONES_UNIDAS");
        var bitacora = funciones.bitacora(EVENTO);
        for (var tipo : tipos) {
            assertTrue(bitacora.contains(tipo), tipo + " en " + bitacora);
            assertTrue(Labels.EVENTOS.containsKey(tipo), tipo);
        }
    }

    @Test
    void conLaDivisionBloqueadaNoSeMueveNiSeUneNiSeAgrega() {
        torneo.revisar(EVENTO, seis());
        torneo.confirmar(EVENTO);
        long f54 = division("FEMENIL", "54").id();
        long v90 = division("VARONIL", "+90").id();
        var llaves = new LlaveRepository(db);
        llaves.guardar(v90, 2);
        llaves.bloquear(v90, 1_000L, "boton");
        long ana = torneo.inscritos(EVENTO).get(0).id();

        assertThrows(IllegalStateException.class, () -> torneo.moverInscrito(EVENTO, ana, v90));
        assertThrows(IllegalStateException.class, () -> torneo.unirDivisiones(EVENTO, f54, v90));
        assertThrows(IllegalStateException.class, () -> torneo.agregarInscrito(EVENTO, v90, "Otra Persona", null));
        assertEquals(2, nombres(v90).size());
    }

    @Test
    void ningunNombreDelConcentradoSaleALaConsolaNiAlLogger() throws Exception {
        var out = new ByteArrayOutputStream();
        var registros = new ArrayList<String>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord r) {
                registros.add(String.valueOf(r.getMessage()) + " " + java.util.Arrays.toString(r.getParameters())
                        + " " + r.getThrown());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        var raiz = Logger.getLogger("");
        var nivel = raiz.getLevel();
        PrintStream sysOut = System.out;
        PrintStream sysErr = System.err;
        var captura = new PrintStream(out, true, StandardCharsets.UTF_8);
        raiz.addHandler(handler);
        raiz.setLevel(Level.ALL);
        System.setOut(captura);
        System.setErr(captura);
        try {
            var archivo = ConcentradoImportTest.xlsx(dir.resolve("c.xlsx"), ConcentradoImportTest.ENCABEZADOS,
                    ConcentradoImportTest.SEIS);
            torneo.subir(EVENTO, archivo);
            torneo.corregir(EVENTO, FilaConcentrado.cruda(8, "Fabian Ficticio Seis", "Club Este", "Varonil", "SUB 17", "90"));
            torneo.confirmar(EVENTO);
            long id = division("FEMENIL", "54").id();
            long nuevo = torneo.agregarInscrito(EVENTO, id, "Ines Ficticia Nueve", "Club Centro");
            torneo.editarInscrito(EVENTO, nuevo, "Ines Ficticia Diez", "Club Centro");
            torneo.darDeBaja(EVENTO, nuevo);
            assertThrows(ConcentradoImport.Rechazo.class, () -> torneo.subir(EVENTO, dir.resolve("no.xlsx")));
        } finally {
            System.setOut(sysOut);
            System.setErr(sysErr);
            raiz.removeHandler(handler);
            raiz.setLevel(nivel);
        }
        var todo = (out.toString(StandardCharsets.UTF_8) + String.join("\n", registros)).toUpperCase();
        for (var nombre : List.of("FICTICI", "CLUB NORTE", "CLUB CENTRO")) {
            assertFalse(todo.contains(nombre), nombre + " salió a la consola o al logger");
        }
    }
}
