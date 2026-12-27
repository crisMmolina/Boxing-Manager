package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.TorneoQuery;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Llave;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/** DSK-124: el PDF de la llave es la llave dibujada (cajas por ronda, líneas y campeón), no una tabla. */
class LlaveDibujadaPdfTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-22T18:00:00Z"), ZoneId.of("UTC"));
    private static final String[] NOMBRES = {"ANA", "BERTA", "CARLA", "DIANA", "ELENA", "FÁTIMA", "GABY", "HILDA"};
    private static final String[] APELLIDOS = {"FICTICIA UNO", "INVENTADA DEL VALLE", "EJEMPLO PÉREZ",
        "PRUEBA DE LOS ÁNGELES SANTILLÁN"};

    private static String inscrita(int lugar) {
        return NOMBRES[(lugar - 1) % 8] + " " + APELLIDOS[(lugar - 1) / 8 % 4] + String.format(" %03d", lugar);
    }

    /** Una llave sorteada de {@code n}: decide las rondas menores que {@code hasta}; siempre pasa Roja o, si toca, Azul. */
    private static ReporteLlave sorteada(int n, int hasta) {
        var llave = Llave.para(n);
        var combates = new ArrayList<ReporteLlave.Renglon>();
        var pasan = new ArrayList<Integer>();
        int p = 1;
        for (var cruce : llave.primeraRonda()) {
            pasan.add(cruce.segundo() == null ? Integer.valueOf(cruce.primero())
                    : combate(combates, 1, p, cruce.primero(), cruce.segundo(), hasta));
            p++;
        }
        for (int ronda = 2; pasan.size() > 1; ronda++) {
            var siguientes = new ArrayList<Integer>();
            for (int i = 0; i < pasan.size(); i += 2) {
                siguientes.add(combate(combates, ronda, i / 2 + 1, pasan.get(i), pasan.get(i + 1), hasta));
            }
            pasan = siguientes;
        }
        return new ReporteLlave("Copa Inventada", "Femenil · Sub 17 · 54 kg", "22/12/2026", n, combates,
                pasan.get(0) == null ? null : inscrita(pasan.get(0)));
    }

    /** Agrega el combate y dice quién pasa ({@code null} si no se ha peleado). */
    private static Integer combate(List<ReporteLlave.Renglon> out, int ronda, int pos, Integer roja, Integer azul,
            int hasta) {
        boolean sabe = roja != null && azul != null;
        boolean decidido = sabe && ronda < hasta;
        boolean ganaRoja = pos % 3 != 0;
        out.add(new ReporteLlave.Renglon(ronda, pos, roja == null ? "Por definir" : inscrita(roja),
                azul == null ? "Por definir" : inscrita(azul),
                decidido ? (ganaRoja ? "Gana Roja · WP 3:2" : "Gana Azul · RSC R2 · Papel")
                        : sabe ? "Por pelear" : "Por definir",
                roja == null ? null : "CLUB FICTICIO " + roja, azul == null ? null : "CLUB FICTICIO " + azul));
        return !decidido ? null : ganaRoja ? roja : azul;
    }

    private static List<String> paginas(byte[] pdf) throws Exception {
        var reader = new PdfReader(pdf);
        var ext = new PdfTextExtractor(reader);
        var out = new ArrayList<String>();
        for (int p = 1; p <= reader.getNumberOfPages(); p++) {
            out.add(ext.getTextFromPage(p));
        }
        return out;
    }

    private static int veces(String texto, String que) {
        return texto.split(java.util.regex.Pattern.quote(que), -1).length - 1;
    }

    @Test
    void elPdfDibujaLaLlaveYNoUnaTabla() throws Exception {
        var hojas = paginas(sorteada(8, 9).pdf(RELOJ));
        assertEquals(1, hojas.size(), "8 lugares caben en una hoja");
        var t = hojas.get(0);
        for (var ronda : List.of("Cuartos", "Semifinal", "Final", "Campeón")) {
            assertTrue(t.contains(ronda), "la columna «" + ronda + "»: " + t);
        }
        assertFalse(t.contains("Combate"), "sin la cabecera de la tabla: " + t);
        assertFalse(t.contains("Resultado"), "sin la cabecera de la tabla: " + t);
        assertTrue(t.contains("CLUB FICTICIO 3"), "el club bajo el nombre: " + t);
        assertTrue(t.contains("Gana Roja · WP 3:2"), "el resultado bajo la caja: " + t);
        assertTrue(t.contains("Campeón: " + inscrita(1)), "el campeón: " + t);
        // Quien gana todo sale en cada ronda y como campeona: sus tres cajas, la del campeón y el encabezado.
        assertEquals(5, veces(t, inscrita(1)), "avanza de caja en caja: " + t);
    }

    @Test
    void losDescansosSalenConElNombreDeQuienPasa() throws Exception {
        var r = sorteada(6, 1);
        var t = paginas(r.pdf(RELOJ)).get(0);
        assertEquals(2, veces(t, "Descanso"), "6 inscritos en 8 lugares: dos descansos: " + t);
        var descansa = Llave.para(6).primeraRonda().stream().filter(c -> c.segundo() == null).findFirst().orElseThrow();
        assertEquals(2, veces(t, inscrita(descansa.primero())),
                "sale en su descanso y en la ronda a la que pasa: " + t);
    }

    @Test
    void sinSortearSaleLaLlaveVacia() throws Exception {
        var r = new ReporteLlave("Copa Inventada", "Femenil · Sub 17 · 54 kg", "22/12/2026", 6, List.of(), null);
        var t = paginas(r.pdf(RELOJ)).get(0);
        for (int lugar = 1; lugar <= 6; lugar++) {
            assertTrue(t.contains("Lugar " + lugar), "el lugar " + lugar + ": " + t);
        }
        assertFalse(t.contains("Lugar 7"), "solo los lugares de los inscritos: " + t);
        assertEquals(2, veces(t, "Descanso"), t);
        assertTrue(t.contains("falta el sorteo"), "dice por qué está vacía: " + t);
    }

    @Test
    void losNombresLargosNoSeSalenDeSuCaja() {
        var largo = "MARÍA GUADALUPE FERNANDA MONTSERRAT DE LOS ÁNGELES SANTILLÁN VILLAVICENCIO";
        for (float ancho : new float[] {60, 85, 120, 200}) {
            for (var fuente : List.of(HojaMembretada.MONTSERRAT_EXTRABOLD, HojaMembretada.MONTSERRAT_MEDIUM)) {
                var t = DibujoLlave.ajustar(largo, fuente, 10, ancho);
                assertTrue(fuente.getWidthPoint(t.texto(), t.tamano()) * t.angosto() <= ancho, "cabe en " + ancho + ": " + t);
                assertTrue(t.tamano() == 10 && t.angosto() >= DibujoLlave.ANGOSTO_MIN, "no se achica, para que toda la hoja vaya pareja: " + t);
                assertTrue(t.texto().startsWith("MARÍA"), t.toString());
            }
        }
        assertEquals("ANA FICTICIA", DibujoLlave.ajustar("ANA FICTICIA", HojaMembretada.MONTSERRAT_EXTRABOLD, 10, 200)
                .texto(), "un nombre que cabe no se toca");
    }

    @Test
    void unaLlaveDe64LlevaUnaMitadPorHoja() throws Exception {
        var hojas = paginas(sorteada(64, 1).pdf(RELOJ));
        assertEquals(2, hojas.size());
        for (int lugar = 1; lugar <= 64; lugar++) {
            var nombre = inscrita(lugar);
            assertTrue(hojas.get(lugar <= 32 ? 0 : 1).contains(nombre), nombre + " en su mitad");
            assertFalse(hojas.get(lugar <= 32 ? 1 : 0).contains(nombre), nombre + " solo en su mitad");
        }
        assertTrue(hojas.get(0).contains("Parte 1 de 2"), hojas.get(0));
        assertTrue(hojas.get(1).contains("Parte 2 de 2"), hojas.get(1));
        assertTrue(hojas.get(0).contains("sigue en la hoja 2"), hojas.get(0));
        assertTrue(hojas.get(1).contains("viene de la hoja 1"), hojas.get(1));
        for (var hoja : hojas) {
            assertTrue(hoja.contains("Ganador de la parte 1"), "la final dice de dónde viene cada quien: " + hoja);
            assertTrue(hoja.contains("Ganador de la parte 2"), "la final dice de dónde viene cada quien: " + hoja);
        }
        assertFalse(hojas.get(0).contains("Campeón"), "el campeón va una vez, en la segunda hoja: " + hojas.get(0));
        assertTrue(hojas.get(1).contains("Campeón"), hojas.get(1));
    }

    @Test
    void unaLlaveDe128SaleEnCincoHojas() throws Exception {
        var hojas = paginas(sorteada(128, 1).pdf(RELOJ));
        assertEquals(5, hojas.size(), "cuatro cuartos y la fase final");
        assertTrue(hojas.get(4).contains("Fase final"), hojas.get(4));
        assertTrue(hojas.get(4).contains("Semifinal"), hojas.get(4));
        assertTrue(hojas.get(4).contains("Ganador de la parte 4"), hojas.get(4));
        for (int i = 0; i < 4; i++) {
            assertFalse(hojas.get(i).contains("Campeón"), "el campeón solo en la fase final: " + hojas.get(i));
        }
    }

    /** DSK-142: en la hoja de 32 el club va a la derecha del nombre y, en las rondas siguientes, debajo. */
    @Test
    void laLlaveDe32DiceElClubDeCadaPeleador() throws Exception {
        for (int n : new int[] {17, 18, 32, 64}) {
            var hojas = paginas(sorteada(n, 1).pdf(RELOJ));
            assertEquals(n == 64 ? 2 : 1, hojas.size(), "el club no agrega hojas: " + n);
            var t = String.join("\n", hojas);
            for (var cruce : Llave.para(n).primeraRonda()) {
                boolean descansa = cruce.segundo() == null;
                assertEquals(descansa ? 2 : 1, vecesClub(t, cruce.primero()),
                        n + " inscritos, lugar " + cruce.primero() + (descansa ? ": en su descanso y donde pasa" : ""));
                if (!descansa) {
                    assertEquals(1, vecesClub(t, cruce.segundo()), n + " inscritos, lugar " + cruce.segundo());
                }
            }
        }
    }

    private static int vecesClub(String texto, int lugar) {
        return (int) java.util.regex.Pattern.compile("CLUB FICTICIO " + lugar + "(?!\\d)").matcher(texto).results()
                .count();
    }

    /** La final de una llave de 64 va en las dos hojas: también ahí el nombre sale completo, con su club debajo. */
    @Test
    void laFinalDeUnaLlaveDe64DiceNombresYClubesCompletos() throws Exception {
        var r = sorteada(64, 9);
        var hojas = paginas(r.pdf(RELOJ));
        var ultima = r.combates().get(r.combates().size() - 1);
        assertEquals(6, ultima.ronda(), "la final");
        // Cada finalista jugó en una hoja: en la otra solo sale en la final.
        assertTrue(hojas.get(0).contains(ultima.azul()), "«" + ultima.azul() + "» en la final: " + hojas.get(0));
        assertTrue(hojas.get(0).contains(ultima.azulClub()), ultima.azulClub() + ": " + hojas.get(0));
        assertTrue(hojas.get(1).contains(ultima.roja()), "«" + ultima.roja() + "» en la final: " + hojas.get(1));
        assertTrue(hojas.get(1).contains(ultima.rojaClub()), ultima.rojaClub() + ": " + hojas.get(1));
    }

    @Test
    void elClubNoSeEncimaConElNombre() {
        var largo = "MARÍA GUADALUPE FERNANDA MONTSERRAT DE LOS ÁNGELES SANTILLÁN";
        for (var fuente : List.of(HojaMembretada.MONTSERRAT_EXTRABOLD, HojaMembretada.MONTSERRAT_MEDIUM)) {
            for (var nombre : List.of("ANA FICTICIA", largo)) {
                for (var club : List.of("CLUB UNO", "ASOCIACIÓN DEPORTIVA INVENTADA DEL SUR ORIENTE")) {
                    var r = DibujoLlave.enRenglon(nombre, club, fuente, 6.5f, 5.2f, 160);
                    float usa = fuente.getWidthPoint(r.nombre().texto(), r.nombre().tamano()) * r.nombre().angosto()
                            + HojaMembretada.MONTSERRAT_MEDIUM.getWidthPoint(r.club().texto(), r.club().tamano())
                                    * r.club().angosto();
                    assertTrue(usa <= 157, "queda aire entre los dos: " + usa + " de 160: " + r);
                    assertTrue(r.nombre().texto().startsWith(nombre.substring(0, 12)), "el nombre se lee: " + r);
                    assertTrue(r.club().texto().startsWith(club.substring(0, 8)), "el club se lee: " + r);
                }
            }
        }
    }

    /** Lo que descarga Divisiones: con los clubes de cada esquina y, sin sorteo, sin lugar para las bajas. */
    @Test
    void laDescargaDeDivisionesLlevaLosClubesYNoCuentaLasBajas(@TempDir Path carpeta) throws Exception {
        try (var db = Database.open(carpeta.resolve("sigebox.db"))) {
            new FuncionRepository(db).save(new FuncionRepository.FuncionRow("ev", "Copa Inventada", "2026-12-22", 3, 3));
            var query = new TorneoQuery(db, () -> Optional.of("ev"));
            var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 22));
            var resultados = new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            var torneo = query.torneo();
            query.conCombates(new CombateService(db, torneo, fights, resultados));
            long division = torneo.crearDivision("ev", "varonil", "SUB 15", "48");
            long baja = 0;
            for (int i = 1; i <= 5; i++) {
                baja = torneo.agregarInscrito("ev", division, "Inscrito Ficticio " + i, "Club Ficticio " + i);
            }
            torneo.darDeBaja("ev", baja);

            var antes = paginas(descarga(query, division)).get(0);
            assertTrue(antes.contains("Lugar 4"), antes);
            assertFalse(antes.contains("Lugar 5"), "la baja no ocupa lugar: " + antes);

            torneo.sortear("ev", division);
            var despues = paginas(descarga(query, division)).get(0);
            for (int i = 1; i <= 4; i++) {
                assertTrue(despues.contains("INSCRITO FICTICIO " + i), despues);
                assertTrue(despues.contains("CLUB FICTICIO " + i), despues);
            }
            assertTrue(despues.contains("Por pelear"), despues);
        }
    }

    private static byte[] descarga(TorneoQuery query, long division) {
        var v = query.divisiones("ev").stream().filter(x -> x.division().id() == division).findFirst().orElseThrow();
        var lv = query.combates().orElseThrow().llave("ev", division);
        return DivisionesScreen.llaveDe("Copa Inventada", "22/12/2026", v, lv).pdf(RELOJ);
    }

    /** Capturas para el crítico, en {@code $SIGEBOX_SCREENSHOTS/llave-N.pdf}. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeLaLlave() throws Exception {
        var dir = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        for (int n : new int[] {2, 4, 6, 16, 18, 32, 64, 128}) {
            Files.write(dir.resolve("llave-" + n + ".pdf"), sorteada(n, n == 6 ? 2 : n == 4 ? 9 : 3).pdf(RELOJ));
        }
        Files.write(dir.resolve("llave-64-con-final.pdf"), sorteada(64, 9).pdf(RELOJ));
        Files.write(dir.resolve("llave-sin-sortear.pdf"), new ReporteLlave("Copa Inventada",
                "Femenil · Sub 17 · 54 kg", "22/12/2026", 13, List.of(), null).pdf(RELOJ));
    }
}
