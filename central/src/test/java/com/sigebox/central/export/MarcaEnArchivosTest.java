package com.sigebox.central.export;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.export.ReporteEvento.Campeon;
import com.sigebox.central.export.ReporteSesion.Fila;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.openpdf.text.pdf.PdfReader;

/**
 * DSK-141 (spec 014 §E, punto 11): el logo va en todos los PDF y Excel, sin encimarse con el título ni tapar celdas. El
 * CSV es solo texto y no puede llevarlo. Datos inventados.
 */
class MarcaEnArchivosTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-20T22:30:00Z"),
            ZoneId.of("America/Mexico_City"));
    private static final String DIVISION = "Femenil · Sub 15 · 54 kg";
    private static final String LARGO =
            "Campeonato Nacional Inventado de Boxeo Olímpico Infantil y Juvenil «Copa de la Amistad Ficticia» 2026";

    private static List<Fila> peleas() {
        return List.of(new Fila(1, 1, DIVISION, "Ana Ficticia", "Club Norte", "Berta Ficticia", "Club Sur", null,
                new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(3, 0), Origen.PAPEL)));
    }

    private static List<ReporteLlave.Renglon> combates() {
        return List.of(new ReporteLlave.Renglon(1, 1, "Ana Ficticia", "Berta Ficticia", "Gana Roja · WP 3:2"));
    }

    private static ReporteEvento evento(String nombre) {
        return ReporteEvento.deTorneo(nombre, "2026-12-20", peleas(),
                List.of(new Campeon(DIVISION, "Ana Ficticia", "Club Norte")));
    }

    private static ReporteAvance.Evento avance(String nombre) {
        return new ReporteAvance.Evento(nombre, "20/12/2026",
                List.of(new ReporteAvance.Division(DIVISION, "Final", "Ana Ficticia", 1, 0, 1, 0, 0)));
    }

    /** Todos los Excel de torneo, por nombre de archivo. */
    private static Map<String, byte[]> libros(String nombre) {
        var out = new LinkedHashMap<String, byte[]>();
        out.put("evento", new ExportService(RELOJ).xlsx(evento(nombre)));
        out.put("sesion", new ReporteSesion(nombre, 1, "20/12/2026 16:15", peleas()).xlsx());
        out.put("llave", new ReporteLlave(nombre, DIVISION, "20/12/2026", 2, combates(), "Ana Ficticia").xlsx());
        out.put("llave-un-inscrito", new ReporteLlave(nombre, DIVISION, "20/12/2026", 1, List.of(), "Ana Ficticia").xlsx());
        out.put("avance-evento", avance(nombre).xlsx());
        out.put("avance-division", new ReporteAvance(nombre, DIVISION, "20/12/2026", combates(), "Ana Ficticia").xlsx());
        return out;
    }

    private static Map<String, byte[]> partes(byte[] xlsx) throws Exception {
        var out = new TreeMap<String, byte[]>();
        var archivo = Files.createTempFile("marca", ".xlsx");
        try {
            Files.write(archivo, xlsx);
            try (var zip = new ZipFile(archivo.toFile())) {
                for (var e : Collections.list(zip.entries())) {
                    out.put(e.getName(), zip.getInputStream(e).readAllBytes());
                }
            }
        } finally {
            Files.delete(archivo);
        }
        return out;
    }

    private static String texto(byte[] parte) {
        return new String(parte, StandardCharsets.UTF_8);
    }

    private static int numero(String xml, String etiqueta) {
        var m = Pattern.compile("<(?:xdr:)?" + etiqueta + ">(\\d+)<").matcher(xml);
        assertTrue(m.find(), "falta " + etiqueta + " en " + xml);
        return Integer.parseInt(m.group(1));
    }

    @Test
    void todasLasExportacionesUsanElMismoDibujo() throws Exception {
        var esperado = SvgLogo.load().png(SvgLogo.EXCEL_ALTO * 4);
        var img = ImageIO.read(new ByteArrayInputStream(esperado));
        assertNotNull(img, "el logo es un PNG");
        assertEquals(SvgLogo.EXCEL_ALTO * 4, img.getHeight());
        assertEquals(SvgLogo.load().widthFor(1), img.getWidth() / (double) img.getHeight(), 0.02, "sin deformarse");
        assertEquals(0, img.getRGB(0, 0) >>> 24, "fondo transparente");
        for (var libro : libros("Copa Inventada").entrySet()) {
            var imagenes = partes(libro.getValue()).entrySet().stream().filter(e -> e.getKey().startsWith("xl/media/"))
                    .toList();
            assertEquals(1, imagenes.size(), libro.getKey() + ": un logo");
            assertArrayEquals(esperado, imagenes.get(0).getValue(), libro.getKey() + ": el mismo dibujo que el PDF");
        }
    }

    /** El logo va solo en su fila: ningún dato en ella, y la imagen no se sale de su alto. */
    @Test
    void elExcelConLogoConservaSusCeldas() throws Exception {
        for (var libro : libros(LARGO).entrySet()) {
            var que = libro.getKey();
            var partes = partes(libro.getValue());
            var dibujo = texto(partes.entrySet().stream().filter(e -> e.getKey().matches("xl/drawings/[^/]+\\.xml"))
                    .findFirst().orElseThrow().getValue());
            assertEquals(0, numero(dibujo, "row"), que + ": arriba de todo");
            assertEquals(0, numero(dibujo, "col"), que);
            var alto = Pattern.compile("<(?:xdr:)?ext cx=\"(\\d+)\" cy=\"(\\d+)\"").matcher(dibujo);
            assertTrue(alto.find(), dibujo);
            var hoja = texto(partes.get("xl/worksheets/sheet1.xml"));
            var fila = Pattern.compile("<row r=\"1\"[^>]* ht=\"([0-9.]+)\"").matcher(hoja);
            assertTrue(fila.find(), que + ": la fila del logo tiene su alto");
            double margen = numero(dibujo, "rowOff");
            assertTrue(margen + Long.parseLong(alto.group(2)) <= Double.parseDouble(fila.group(1)) * 12700,
                    que + ": la imagen cabe en su fila");
            try (var wb = new ReadableWorkbook(new ByteArrayInputStream(libro.getValue()));
                    var filas = wb.getFirstSheet().openStream()) {
                var todas = filas.toList();
                var datos = todas.stream().filter(r -> r.getRowNum() == 2).findFirst().orElseThrow();
                assertEquals("Evento", datos.getCellText(0), que + ": los datos empiezan en la fila 2, columna A");
                assertEquals(LARGO, datos.getCellText(1), que);
                assertTrue(todas.stream().filter(r -> r.getRowNum() == 1)
                        .allMatch(r -> r.stream().allMatch(c -> c == null || c.getText().isEmpty())), que + ": fila 1 libre");
            }
        }
    }

    /** Las etiquetas de la columna A («Fecha y hora») caben junto a su dato, y las esquinas son las de la marca. */
    @Test
    void elExcelNoCortaSusEtiquetasNiUsaColoresViejos() throws Exception {
        for (var libro : libros(LARGO).entrySet()) {
            var partes = partes(libro.getValue());
            var ancho = Pattern.compile("<col min=\"1\" max=\"1\" width=\"([0-9.]+)\"")
                    .matcher(texto(partes.get("xl/worksheets/sheet1.xml")));
            assertTrue(ancho.find() && Double.parseDouble(ancho.group(1)) >= 14, libro.getKey() + ": columna A");
            var b = Pattern.compile("<col min=\"2\" max=\"2\" width=\"([0-9.]+)\"")
                    .matcher(texto(partes.get("xl/worksheets/sheet1.xml")));
            assertTrue(b.find() && Double.parseDouble(b.group(1)) <= 50,
                    libro.getKey() + ": un nombre largo no estira la columna B");
            var estilos = texto(partes.get("xl/styles.xml"));
            for (var viejo : List.of("FF9F2241", "FF266CB4", "FFE8E6E1")) {
                assertTrue(!estilos.contains(viejo), libro.getKey() + ": " + viejo);
            }
        }
    }

    /** En «Campeones» la división va en la columna A con otra celda al lado: tiene que caber entera. */
    @Test
    void laDivisionDelCampeonCabeEnSuColumna() throws Exception {
        var division = "Varonil · Juvenil · 63.5 kg";
        var ev = ReporteEvento.deTorneo(LARGO, "2026-12-20", peleas(), List.of(new Campeon(division, "Ana Ficticia", "Club")));
        var hoja = texto(partes(new ExportService(RELOJ).xlsx(ev)).get("xl/worksheets/sheet1.xml"));
        var ancho = Pattern.compile("<col min=\"1\" max=\"1\" width=\"([0-9.]+)\"").matcher(hoja);
        assertTrue(ancho.find() && Double.parseDouble(ancho.group(1)) >= division.length(), "columna A");
    }

    /** Un texto pintado en el encabezado: dónde empieza, su línea base, su cuerpo y su ancho. */
    private record Pintado(String texto, float x, float y, float cuerpo, float ancho) { }

    private static final Pattern PINTADO = Pattern.compile(
            "1 0 0 1 (-?[0-9.]+) ([0-9.]+) Tm\\s+/F\\d+ ([0-9.]+) Tf\\s+(?:[0-9. ]+rg\\s+)?\\((.*?)\\)Tj");

    /** Lo que el PDF pinta en el encabezado de su primera página, de «Box Central» al filete, en orden. */
    private static List<Pintado> encabezado(byte[] pdf) throws Exception {
        var reader = new PdfReader(pdf);
        var pagina = new String(reader.getPageContent(1), StandardCharsets.ISO_8859_1);
        reader.close();
        int desde = pagina.lastIndexOf("BT", pagina.indexOf("(Box Central)"));
        var out = new ArrayList<Pintado>();
        var m = PINTADO.matcher(pagina.substring(desde, pagina.indexOf(" RG", desde)));
        while (m.find()) {
            float cuerpo = Float.parseFloat(m.group(3));
            // «Box Central» y el dato de arriba van en ExtraBold; las líneas de abajo, en Medium.
            var fuente = out.size() == 1 ? HojaMembretada.MONTSERRAT_MEDIUM : HojaMembretada.MONTSERRAT_EXTRABOLD;
            out.add(new Pintado(m.group(4), Float.parseFloat(m.group(1)), Float.parseFloat(m.group(2)), cuerpo,
                    fuente.getWidthPoint(m.group(4), cuerpo)));
        }
        return out;
    }

    /** En la hoja de verdad: ningún renglón de la derecha llega al bloque de la izquierda ni se pinta sobre otro. */
    @Test
    void elMembreteNoSeEncimaConElTitulo() throws Exception {
        var largo = LARGO + " · " + LARGO;
        var hojas = new LinkedHashMap<String, byte[]>();
        for (var nombre : List.of("Copa Inventada", LARGO, largo)) {
            hojas.put("evento · " + nombre, new ExportService(RELOJ).pdf(evento(nombre)));
            hojas.put("avance · " + nombre, avance(nombre).pdf(RELOJ));
            hojas.put("sesión · " + nombre, new ReporteSesion(nombre, 1, "20/12/2026 16:15", peleas()).pdf(RELOJ));
            hojas.put("llave · " + nombre,
                    new ReporteLlave(nombre, nombre, "20/12/2026", 2, combates(), "Ana Ficticia").pdf(RELOJ));
        }
        for (var hoja : hojas.entrySet()) {
            var que = hoja.getKey();
            var textos = encabezado(hoja.getValue());
            assertTrue(textos.size() >= 4, que + ": " + textos);
            assertEquals("Box Central", textos.get(0).texto(), que);
            float izquierda = Math.max(textos.get(0).x() + textos.get(0).ancho(), textos.get(1).x() + textos.get(1).ancho());
            var derecha = textos.subList(2, textos.size());
            for (int i = 0; i < derecha.size(); i++) {
                var t = derecha.get(i);
                assertTrue(t.x() >= izquierda + 8, que + ": se encima con «Box Central»: " + t);
                assertTrue(t.cuerpo() >= 10, que + ": se lee impreso: " + t);
                if (i > 0) {
                    var arriba = derecha.get(i - 1);
                    assertTrue(arriba.y() - t.y() >= t.cuerpo(), que + ": renglones encimados: " + arriba + " " + t);
                }
            }
        }
        // El nombre largo del evento sale completo, en dos renglones; lo que ni así cabe termina en «...».
        var completo = encabezado(hojas.get("evento · " + LARGO));
        assertEquals(LARGO, completo.get(2).texto() + " " + completo.get(3).texto());
        assertTrue(encabezado(hojas.get("evento · " + largo)).get(3).texto().endsWith("..."));
    }

    /** El dato de la derecha se achica, luego baja a dos renglones y solo entonces se corta: nunca llega al de la app. */
    @Test
    void elDatoDeLaDerechaSeAjustaASuAncho() {
        var corto = HojaMembretada.ajustar("Pelea 12", 300);
        assertEquals(List.of("Pelea 12"), corto.renglones());
        assertEquals(16, corto.cuerpo());
        for (float ancho : new float[] {300, 420}) {
            for (var s : List.of(LARGO, LARGO + " · " + LARGO, "Femenil · Sub 15 · 54 kg · Grupo especial inventado",
                    "Sinespacios".repeat(20))) {
                var r = HojaMembretada.ajustar(s, ancho);
                assertTrue(r.renglones().size() <= 2, s);
                for (var renglon : r.renglones()) {
                    assertTrue(HojaMembretada.MONTSERRAT_EXTRABOLD.getWidthPoint(renglon, r.cuerpo()) <= ancho, renglon);
                }
                assertTrue(r.cuerpo() >= 10, "se lee impreso");
                var todo = String.join(" ", r.renglones());
                assertTrue(todo.equals(s) || todo.endsWith("..."), todo);
            }
        }
        assertEquals(LARGO, String.join(" ", HojaMembretada.ajustar(LARGO, 420).renglones()), "completo, en dos renglones");
    }

    /** Archivos para abrir y revisar a mano, con un nombre de evento largo. */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void archivosParaRevisar() throws Exception {
        var out = Files.createDirectories(Path.of(System.getenv("SIGEBOX_SCREENSHOTS")));
        for (var libro : libros(LARGO).entrySet()) {
            Files.write(out.resolve(libro.getKey() + ".xlsx"), libro.getValue());
        }
        Files.write(out.resolve("avance-evento.pdf"), avance(LARGO).pdf(RELOJ));
        Files.write(out.resolve("evento.pdf"), new ExportService(RELOJ).pdf(evento(LARGO)));
        Files.write(out.resolve("llave.pdf"),
                new ReporteLlave(LARGO, DIVISION, "20/12/2026", 2, combates(), "Ana Ficticia").pdf(RELOJ));
        Files.write(out.resolve("sesion.pdf"), new ReporteSesion(LARGO, 1, "20/12/2026 16:15", peleas()).pdf(RELOJ));
    }
}
