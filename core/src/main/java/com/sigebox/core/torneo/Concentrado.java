package com.sigebox.core.torneo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Revisión del concentrado de inscritos y su agrupación en divisiones (spec 011 §A, ADR 0007). No lee archivos: recibe
 * las filas ya leídas como texto. Es determinista y no guarda estado.
 */
public final class Concentrado {

    /** Ramas que se reconocen, ya normalizadas. */
    public static final Set<String> RAMAS =
            Collections.unmodifiableSet(new HashSet<>(Arrays.asList("FEMENIL", "VARONIL")));

    /** Espacios duros: NBSP, el de cifras y el angosto. */
    private static final Pattern ESPACIO_DURO = Pattern.compile("[\\u00A0\\u2007\\u202F]");
    private static final Pattern ESPACIOS = Pattern.compile("\\s+");
    private static final Pattern GUION = Pattern.compile(" ?- ?");
    private static final Pattern ABRE = Pattern.compile("\\( ");
    private static final Pattern CIERRA = Pattern.compile(" \\)");
    private static final Pattern KG = Pattern.compile(" ?KGS?\\.?$");
    /** «MAS 80», «MÁS DE 90», «+ 92», «+80». */
    private static final Pattern MAS = Pattern.compile("^(?:M[AÁ]S(?: DE)? ?|\\+ ?)(\\d+(?:\\.\\d+)?)$");

    private Concentrado() {
    }

    /**
     * Quita espacios duros, espacios dobles y los de los bordes, y pasa a mayúsculas sin perder acentos ni Ñ.
     *
     * @return {@code ""} si el texto es {@code null} o solo tiene espacios
     */
    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String sinDuros = ESPACIO_DURO.matcher(texto).replaceAll(" ");
        return recortar(ESPACIOS.matcher(sinDuros).replaceAll(" ")).toUpperCase(Locale.ROOT);
    }

    /**
     * Quita los espacios de los bordes con la misma regla que {@code String.strip()} (Unicode, según
     * {@link Character#isWhitespace}). No es {@code trim()}, que solo quita los caracteres hasta U+0020; y
     * {@code String.strip()} no existe en Android 8.
     */
    private static String recortar(String texto) {
        int inicio = 0;
        int fin = texto.length();
        while (inicio < fin && Character.isWhitespace(texto.charAt(inicio))) {
            inicio++;
        }
        while (fin > inicio && Character.isWhitespace(texto.charAt(fin - 1))) {
            fin--;
        }
        return texto.substring(inicio, fin);
    }

    /** Normaliza una categoría y une sus variantes: «SUB 15 (2012 - 2013)» = «SUB 15 (2012-2013)». */
    public static String normalizarCategoria(String texto) {
        String t = normalizar(texto);
        t = GUION.matcher(t).replaceAll("-");
        t = ABRE.matcher(t).replaceAll("(");
        return CIERRA.matcher(t).replaceAll(")");
    }

    /**
     * Normaliza un peso: «MAS 80 KG», «mas 81 kg», «mas de 90 kg» → «+80», «+81», «+90»; «60 kg» → «60»; un número
     * queda igual. Lo que no se reconoce solo se normaliza como texto.
     */
    public static String normalizarPeso(String texto) {
        String t = KG.matcher(normalizar(texto)).replaceFirst("");
        Matcher mas = MAS.matcher(t);
        return mas.matches() ? "+" + mas.group(1) : t;
    }

    /**
     * Normaliza cada fila y le pone sus observaciones. Conserva el orden y el número de las filas. Se puede volver a
     * aplicar a filas ya revisadas (después de una corrección a mano): da lo mismo.
     */
    public static List<FilaConcentrado> revisar(List<FilaConcentrado> filas) {
        List<FilaConcentrado> normalizadas = new ArrayList<>(filas.size());
        Map<String, Integer> veces = new HashMap<>();
        for (FilaConcentrado f : filas) {
            FilaConcentrado n = new FilaConcentrado(f.fila(), normalizar(f.nombre()), normalizar(f.club()),
                    normalizar(f.rama()), normalizarCategoria(f.categoria()), normalizarPeso(f.peso()),
                    Collections.emptySet());
            normalizadas.add(n);
            if (!n.nombre().isEmpty()) {
                veces.merge(n.nombre(), 1, Integer::sum);
            }
        }
        List<FilaConcentrado> revisadas = new ArrayList<>(normalizadas.size());
        for (FilaConcentrado n : normalizadas) {
            EnumSet<Observacion> obs = EnumSet.noneOf(Observacion.class);
            if (n.nombre().isEmpty() || n.rama().isEmpty() || n.categoria().isEmpty() || n.peso().isEmpty()) {
                obs.add(Observacion.INCOMPLETA);
            }
            if (veces.getOrDefault(n.nombre(), 0) > 1) {
                obs.add(Observacion.REPETIDA);
            }
            if ((!n.rama().isEmpty() && !RAMAS.contains(n.rama()))
                    || (!n.peso().isEmpty() && !ClaveDivision.pesoReconocido(n.peso()))) {
                obs.add(Observacion.NO_RECONOCIDA);
            }
            revisadas.add(new FilaConcentrado(n.fila(), n.nombre(), n.club(), n.rama(), n.categoria(), n.peso(), obs));
        }
        return Collections.unmodifiableList(revisadas);
    }

    /**
     * Revisa las filas y las agrupa en una división por cada combinación rama + categoría + peso, para cualquier
     * número de filas. Las filas incompletas quedan fuera. Las divisiones salen en el orden de {@link ClaveDivision}
     * y sus inscritos en el orden del archivo. Una división puede tener un solo inscrito.
     */
    public static SortedMap<ClaveDivision, List<FilaConcentrado>> agrupar(List<FilaConcentrado> filas) {
        TreeMap<ClaveDivision, List<FilaConcentrado>> divisiones = new TreeMap<>();
        for (FilaConcentrado f : revisar(filas)) {
            if (!f.apartada()) {
                divisiones.computeIfAbsent(f.clave(), c -> new ArrayList<>()).add(f);
            }
        }
        divisiones.replaceAll((clave, inscritos) -> Collections.unmodifiableList(inscritos));
        return Collections.unmodifiableSortedMap(divisiones);
    }
}
