package com.sigebox.central.service;

import com.sigebox.core.torneo.FilaConcentrado;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;

/**
 * Lee el concentrado de inscritos de un {@code .xlsx} (spec 011 §A, ADR 0007): las columnas NOMBRE COMPLETO,
 * ALCALDIA/CLUB, RAMA, CATEGORIA y DIVISION se buscan por su encabezado, sin importar el orden, las mayúsculas, los
 * acentos ni los espacios. Solo lee: devuelve las filas crudas y no cambia nada. Se valida en el borde: el tamaño
 * antes de abrir el archivo y el número de filas mientras se lee.
 *
 * <p>Los nombres son de personas (muchas menores de edad): nunca van a la consola ni a los mensajes de error.
 */
public final class ConcentradoImport {

    /** Un archivo de más de 5 MB se rechaza sin abrirlo. */
    public static final long MAX_BYTES = 5L * 1024 * 1024;
    /** Un concentrado de más de 5 000 filas de datos se rechaza. */
    public static final int MAX_FILAS = 5000;
    /** Renglones donde se busca el de encabezados (puede haber títulos arriba). */
    private static final int MAX_RENGLONES_ANTES = 20;

    /** Encabezados ya normalizados (sin acentos ni espacios, en minúsculas), en el orden de {@link FilaConcentrado}. */
    private static final List<String> COLUMNAS = List.of("nombrecompleto", "alcaldia/club", "rama", "categoria",
            "division");
    /** Como se muestran en los mensajes (en minúsculas aquí para que no parezcan tipos de bitácora). */
    private static final List<String> COMO_SE_ESCRIBEN = Stream.of("nombre completo", "alcaldia/club", "rama",
            "categoria", "division").map(s -> s.toUpperCase(Locale.ROOT)).toList();

    private static final Pattern MARCAS = Pattern.compile("\\p{M}");
    private static final Pattern ESPACIOS = Pattern.compile("[\\s\\u00A0\\u2007\\u202F]+");
    /** Un .xlsx es un ZIP: empieza con «PK\3\4». */
    private static final byte[] ZIP = {'P', 'K', 3, 4};

    /** El archivo no se puede usar como concentrado; el mensaje es para la mesa y no lleva datos de personas. */
    public static final class Rechazo extends RuntimeException {
        public Rechazo(String mensaje) {
            super(mensaje);
        }
    }

    private ConcentradoImport() {
    }

    /**
     * Lee las filas de datos de la primera hoja. Cada fila trae su renglón del archivo; las filas vacías se saltan.
     *
     * @throws Rechazo si no es un {@code .xlsx} válido, pesa más de 5 MB, tiene más de 5 000 filas o le falta una
     *     columna
     */
    public static List<FilaConcentrado> leer(Path archivo) {
        String nombre = archivo.getFileName() == null ? "" : archivo.getFileName().toString();
        if (!nombre.toLowerCase(Locale.ROOT).endsWith(".xlsx") || !Files.isRegularFile(archivo)) {
            throw new Rechazo("El concentrado debe ser un archivo .xlsx de Excel.");
        }
        try {
            if (Files.size(archivo) > MAX_BYTES) {
                throw new Rechazo("El concentrado pesa más de 5 MB; divídelo o quita hojas que no se usan.");
            }
            try (InputStream in = Files.newInputStream(archivo)) {
                if (!Arrays.equals(in.readNBytes(ZIP.length), ZIP)) {
                    throw new Rechazo("El archivo no es un .xlsx válido.");
                }
            }
            try (var wb = new ReadableWorkbook(archivo.toFile()); var filas = wb.getFirstSheet().openStream()) {
                return leer(filas.iterator());
            }
        } catch (Rechazo e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // Sin el mensaje de la librería: podría citar el contenido de una celda.
            throw new Rechazo("El archivo no es un .xlsx válido o está dañado.");
        }
    }

    private static List<FilaConcentrado> leer(Iterator<Row> renglones) {
        int[] indices = null;
        int vistos = 0;
        var out = new ArrayList<FilaConcentrado>();
        while (renglones.hasNext()) {
            Row r = renglones.next();
            if (indices == null) {
                indices = encabezados(r);
                if (indices == null && ++vistos >= MAX_RENGLONES_ANTES) {
                    break;
                }
                continue;
            }
            String[] t = new String[COLUMNAS.size()];
            boolean vacia = true;
            for (int i = 0; i < t.length; i++) {
                t[i] = texto(r, indices[i]);
                vacia &= t[i] == null || t[i].isBlank();
            }
            if (vacia) {
                continue;
            }
            if (out.size() == MAX_FILAS) {
                throw new Rechazo("El concentrado tiene más de " + MAX_FILAS + " filas.");
            }
            out.add(FilaConcentrado.cruda(r.getRowNum(), t[0], t[1], t[2], t[3], t[4]));
        }
        if (indices == null) {
            throw new Rechazo("Al concentrado le faltan columnas; debe tener " + String.join(", ", COMO_SE_ESCRIBEN)
                    + ".");
        }
        return List.copyOf(out);
    }

    /** Índices de las cinco columnas si este renglón es el de encabezados; {@code null} si no. */
    private static int[] encabezados(Row r) {
        int[] indices = new int[COLUMNAS.size()];
        Arrays.fill(indices, -1);
        for (int c = 0; c < r.getCellCount(); c++) {
            int k = COLUMNAS.indexOf(normalizar(texto(r, c)));
            if (k >= 0 && indices[k] < 0) {
                indices[k] = c;
            }
        }
        var hallados = new ArrayList<String>();
        for (int k = 0; k < indices.length; k++) {
            if (indices[k] >= 0) {
                hallados.add(COLUMNAS.get(k));
            }
        }
        if (hallados.size() == COLUMNAS.size()) {
            return indices;
        }
        if (hallados.size() >= 2) {
            throw new Rechazo("Al concentrado le faltan columnas" + faltan(hallados) + ".");
        }
        return null;
    }

    private static String faltan(List<String> hallados) {
        var faltan = new ArrayList<String>();
        for (int k = 0; k < COLUMNAS.size(); k++) {
            if (!hallados.contains(COLUMNAS.get(k))) {
                faltan.add(COMO_SE_ESCRIBEN.get(k));
            }
        }
        return hallados.isEmpty() ? "" : ": " + String.join(", ", faltan);
    }

    private static String texto(Row r, int c) {
        if (c < 0 || c >= r.getCellCount() || r.getCell(c) == null) {
            return null;
        }
        return r.getCellText(c);
    }

    /** «Alcaldía / Club » → «alcaldia/club». */
    static String normalizar(String encabezado) {
        if (encabezado == null) {
            return "";
        }
        String sinAcentos = MARCAS.matcher(Normalizer.normalize(encabezado, Normalizer.Form.NFD)).replaceAll("");
        return ESPACIOS.matcher(sinAcentos).replaceAll("").toLowerCase(Locale.ROOT);
    }
}
