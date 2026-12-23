package com.sigebox.central.export;

import com.sigebox.core.torneo.Llave;
import com.sigebox.core.torneo.Ronda;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.openpdf.text.Document;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfWriter;

/**
 * La llave de una división dibujada en el PDF (DSK-124): una columna por ronda, una caja por combate con la franja de
 * cada esquina, las líneas a la ronda siguiente y el campeón. Hasta 32 lugares va en una hoja; con 64, una mitad por
 * hoja, las dos con la final; con más, una hoja por cada 32 lugares y otra con la fase final.
 */
final class DibujoLlave {

    /** Combates de la primera ronda que caben en una hoja: 32 lugares. */
    private static final int CRUCES_POR_HOJA = 16;
    /** Rondas que se juegan dentro de un bloque de 32 lugares. */
    private static final int RONDAS_POR_BLOQUE = 5;
    /** La letra más chica: un nombre que ni así cabe se angosta, y solo después se corta con «…». */
    static final float LETRA_MIN = 5f;
    /** Lo más angosta que queda la letra, sin dejar de leerse impresa. */
    static final float ANGOSTO_MIN = 0.7f;

    private static final float SEPARACION = 14;
    private static final float ANCHO_MAX = 190;
    private static final float ALTO_CRUCE_MAX = 130;
    private static final float FRANJA = 3;
    private static final float PALOMITA = 9;
    private static final String POR_DEFINIR = "Por definir";
    private static final BaseFont FUERTE = HojaMembretada.MONTSERRAT_EXTRABOLD;
    private static final BaseFont NORMAL = HojaMembretada.MONTSERRAT_MEDIUM;
    /** Texto que todavía no es un peleador («Por definir», «Lugar 3», «Descanso»). */
    private static final Color TENUE = new Color(0x5B, 0x67, 0x80);

    /** Un texto con el tamaño y el ancho de letra (1 = normal) a los que cabe. */
    record Texto(String texto, float tamano, float angosto) {
    }

    /** Medidas de las cajas: menos altas y sin club cuantos más combates lleva la hoja. */
    private record Medida(float renglon, float nombre, float club, float resultado) {

        static Medida para(int cruces) {
            if (cruces > 8) {
                return new Medida(8.8f, 6.5f, 0, 5.5f);
            }
            return cruces > 4 ? new Medida(17, 8, 6, 6.5f) : new Medida(23, 10, 7.5f, 8);
        }

        float caja() {
            return 2 * renglon;
        }
    }

    private final ReporteLlave llave;
    private final int rondas;
    private final Map<Integer, List<ReporteLlave.Renglon>> porRonda = new HashMap<>();

    DibujoLlave(ReporteLlave llave) {
        this.llave = llave;
        this.rondas = llave.combates().isEmpty()
                ? Integer.numberOfTrailingZeros(Llave.para(llave.inscritos()).tamano())
                : llave.combates().stream().mapToInt(ReporteLlave.Renglon::ronda).max().orElseThrow();
        completar();
    }

    /** Dibuja la llave en las hojas que necesite, a partir de la actual. */
    void dibujar(Document doc, PdfWriter writer) {
        int bloques = Math.max(1, (1 << rondas) / 2 / CRUCES_POR_HOJA);
        for (int b = 0; b < bloques; b++) {
            hoja(doc, writer, b, bloques == 1 ? "" : "Parte " + (b + 1) + " de " + bloques, 1,
                    bloques == 1 ? rondas : RONDAS_POR_BLOQUE, bloques == 2);
        }
        if (bloques > 2) {
            hoja(doc, writer, 0, "Fase final", RONDAS_POR_BLOQUE + 1, rondas, false);
        }
    }

    // ---------------------------------------------------------------- datos

    /** Todas las casillas de la llave: los combates del reporte, los descansos y, sin sorteo, los lugares. */
    private void completar() {
        var conocidos = new HashMap<String, ReporteLlave.Renglon>();
        llave.combates().forEach(c -> conocidos.put(c.ronda() + "-" + c.posicion(), c));
        for (int ronda = 1; ronda <= rondas; ronda++) {
            var casillas = new ArrayList<ReporteLlave.Renglon>();
            for (int p = 1; p <= 1 << (rondas - ronda); p++) {
                var c = conocidos.get(ronda + "-" + p);
                casillas.add(c != null ? c : conocidos.isEmpty() ? sinSorteo(ronda, p)
                        : ronda == 1 ? descanso(p, conocidos.get("2-" + (p + 1) / 2)) : porDefinir(ronda, p));
            }
            porRonda.put(ronda, casillas);
        }
    }

    private static ReporteLlave.Renglon porDefinir(int ronda, int p) {
        return new ReporteLlave.Renglon(ronda, p, POR_DEFINIR, POR_DEFINIR, POR_DEFINIR);
    }

    /** El descanso no viene en el reporte: quien pasa solo es la esquina que le toca en la ronda 2. */
    private static ReporteLlave.Renglon descanso(int p, ReporteLlave.Renglon siguiente) {
        if (siguiente == null) {
            return porDefinir(1, p);
        }
        boolean roja = p % 2 == 1;
        return new ReporteLlave.Renglon(1, p, roja ? siguiente.roja() : siguiente.azul(), null, "",
                roja ? siguiente.rojaClub() : siguiente.azulClub(), null);
    }

    /** Sin sorteo: los lugares en la primera ronda; quien descansa ya aparece en la segunda, como en la pantalla. */
    private ReporteLlave.Renglon sinSorteo(int ronda, int p) {
        var cruces = Llave.para(llave.inscritos()).primeraRonda();
        if (ronda == 1) {
            var c = cruces.get(p - 1);
            return new ReporteLlave.Renglon(1, p, "Lugar " + c.primero(),
                    c.segundo() == null ? null : "Lugar " + c.segundo(), "");
        }
        if (ronda > 2) {
            return new ReporteLlave.Renglon(ronda, p, POR_DEFINIR, POR_DEFINIR, "");
        }
        return new ReporteLlave.Renglon(2, p, pasa(cruces.get(2 * p - 2)), pasa(cruces.get(2 * p - 1)), "");
    }

    private static String pasa(Llave.Cruce c) {
        return c.segundo() == null ? "Lugar " + c.primero() : POR_DEFINIR;
    }

    // ---------------------------------------------------------------- hoja

    /**
     * Una hoja con las rondas {@code desde}..{@code hasta} del bloque {@code bloque}.
     *
     * @param conFinal la llave de 64: la final y el campeón van en una columna más, a la altura de la semifinal
     */
    private void hoja(Document doc, PdfWriter writer, int bloque, String parte, int desde, int hasta,
            boolean conFinal) {
        if (writer.getPageNumber() > 1 || !writer.isPageEmpty()) {
            doc.newPage();
        }
        writer.setPageEmpty(false);
        var cb = writer.getDirectContent();
        float izq = doc.left();
        float util = doc.right() - doc.left();
        float y = doc.top() - 12;
        escribir(cb, ajustar(llave.evento(), FUERTE, 14, util), FUERTE, HojaMembretada.MARINO, izq, y);
        escribir(cb, ajustar(encabezado(parte), NORMAL, 9, util), NORMAL, HojaMembretada.MUTED, izq, y - 14);

        int cruces = 1 << (hasta - desde);
        int columnas = hasta - desde + 2;
        float peso = columnas + 0.3f;
        float base = Math.min(ANCHO_MAX, (util - SEPARACION * (columnas - 1)) / peso);
        float primera = base * 1.3f;
        float total = primera + base * (columnas - 1) + SEPARACION * (columnas - 1);
        float x0 = izq + (util - total) / 2;

        float tope = y - 38;
        float alto = tope - doc.bottom();
        float cruce = Math.min(ALTO_CRUCE_MAX, alto / cruces);
        var m = Medida.para(cruces);

        float x = x0;
        for (int ronda = desde; ronda <= hasta; ronda++) {
            float ancho = ronda == desde ? primera : base;
            float paso = cruce * (1 << (ronda - desde));
            int enHoja = cruces >> (ronda - desde);
            titulo(cb, new Ronda(1 << (rondas - ronda + 1)).nombre(), x, tope);
            for (int i = 0; i < enHoja; i++) {
                float centro = tope - paso * (i + 0.5f);
                // La línea sale hacia la caja siguiente (o hacia la final o el campeón, a la misma altura).
                float destino = enHoja == 1 ? centro : tope - paso * 2 * (i / 2 + 0.5f);
                conector(cb, x + ancho, centro, destino);
                caja(cb, porRonda.get(ronda).get(bloque * enHoja + i), x, centro, ancho, m);
            }
            x += ancho + SEPARACION;
        }
        float medio = tope - cruce * cruces / 2;
        if (conFinal) {
            titulo(cb, new Ronda(2).nombre(), x, tope);
            caja(cb, porRonda.get(rondas).get(0), x, medio, base, m);
            float abajo = medio - m.caja() / 2 - 46;
            titulo(cb, "Campeón", x, abajo + 16);
            campeon(cb, x, abajo, base, m);
        } else {
            titulo(cb, "Campeón", x, tope);
            campeon(cb, x, medio, base, m);
        }
    }

    private String encabezado(String parte) {
        String estado = llave.campeon() != null ? "Campeón: " + llave.campeon()
                : llave.combates().isEmpty() ? "En curso: falta el sorteo" : "En curso";
        return llave.division() + " · " + llave.inscritos() + " inscritos · " + estado
                + (parte.isEmpty() ? "" : " · " + parte);
    }

    private static void titulo(PdfContentByte cb, String texto, float x, float tope) {
        escribir(cb, new Texto(texto, 9, 1), FUERTE, HojaMembretada.MARINO, x, tope + 6);
    }

    private static void conector(PdfContentByte cb, float x, float y, float destino) {
        cb.saveState();
        cb.setLineWidth(0.8f);
        cb.setColorStroke(HojaMembretada.MUTED);
        cb.moveTo(x, y);
        cb.lineTo(x + SEPARACION / 2, y);
        cb.lineTo(x + SEPARACION / 2, destino);
        cb.lineTo(x + SEPARACION, destino);
        cb.stroke();
        cb.restoreState();
    }

    // ---------------------------------------------------------------- cajas

    private static void caja(PdfContentByte cb, ReporteLlave.Renglon c, float x, float centro, float ancho, Medida m) {
        float abajo = centro - m.caja() / 2;
        boolean descansa = c.azul() == null;
        cb.saveState();
        cb.setColorFill(Color.WHITE);
        cb.rectangle(x, abajo, ancho, m.caja());
        cb.fill();
        cb.restoreState();
        esquina(cb, c.roja(), c.rojaClub(), HojaMembretada.ROJO, HojaMembretada.ROJO_SUAVE, c.ganaRoja(), x, centro,
                ancho, m);
        esquina(cb, descansa ? "Descanso" : c.azul(), c.azulClub(), descansa ? null : HojaMembretada.AZUL,
                HojaMembretada.AZUL_SUAVE, c.ganaAzul(), x, abajo, ancho, m);
        cb.saveState();
        cb.setLineWidth(0.6f);
        cb.setColorStroke(HojaMembretada.MUTED);
        cb.rectangle(x, abajo, ancho, m.caja());
        cb.stroke();
        cb.setColorStroke(HojaMembretada.LINEA);
        cb.moveTo(x + FRANJA, centro);
        cb.lineTo(x + ancho - 0.3f, centro);
        cb.stroke();
        cb.restoreState();
        // «Por definir» ya lo dicen los renglones: solo se escribe lo que agrega algo.
        if (!c.resultado().isEmpty() && !POR_DEFINIR.equals(c.resultado())) {
            escribir(cb, ajustar(c.resultado(), NORMAL, m.resultado(), ancho), NORMAL, HojaMembretada.MUTED, x,
                    abajo - m.resultado());
        }
    }

    /** Un renglón: franja de la esquina, nombre y club. Quien gana va en fuerte, con fondo y palomita. */
    private static void esquina(PdfContentByte cb, String nombre, String club, Color color, Color suave, boolean gana,
            float x, float abajo, float ancho, Medida m) {
        cb.saveState();
        if (gana) {
            cb.setColorFill(suave);
            cb.rectangle(x, abajo, ancho, m.renglon());
            cb.fill();
        }
        if (color != null) {
            cb.setColorFill(color);
            cb.rectangle(x, abajo, FRANJA, m.renglon());
            cb.fill();
        }
        cb.restoreState();
        float tx = x + FRANJA + 4;
        float cabe = ancho - FRANJA - 7 - (gana ? PALOMITA : 0);
        var fuente = gana ? FUERTE : NORMAL;
        boolean peleador = color != null && !POR_DEFINIR.equals(nombre) && !nombre.startsWith("Lugar ");
        var t = ajustar(nombre, fuente, m.nombre(), cabe);
        boolean conClub = m.club() > 0 && club != null && !club.isBlank();
        float y = conClub ? abajo + m.renglon() - m.nombre() - 0.5f
                : abajo + (m.renglon() - t.tamano() * 0.7f) / 2;
        escribir(cb, t, fuente, peleador ? HojaMembretada.MARINO : TENUE, tx, y);
        if (conClub) {
            escribir(cb, ajustar(club, NORMAL, m.club(), cabe), NORMAL, HojaMembretada.MUTED, tx,
                    abajo + m.renglon() * 0.16f);
        }
        if (gana) {
            palomita(cb, x + ancho - PALOMITA, abajo + m.renglon() / 2);
        }
    }

    /** Dibujada: la fuente incrustada no trae «✓». */
    private static void palomita(PdfContentByte cb, float x, float medio) {
        cb.saveState();
        cb.setLineWidth(1.2f);
        cb.setColorStroke(HojaMembretada.MARINO);
        cb.moveTo(x, medio);
        cb.lineTo(x + 2, medio - 2.2f);
        cb.lineTo(x + 6, medio + 2.6f);
        cb.stroke();
        cb.restoreState();
    }

    private void campeon(PdfContentByte cb, float x, float centro, float ancho, Medida m) {
        float alto = Math.max(20, m.renglon() * 1.4f);
        boolean hay = llave.campeon() != null;
        cb.saveState();
        cb.setLineWidth(1);
        cb.setColorStroke(HojaMembretada.MARINO);
        cb.setColorFill(hay ? HojaMembretada.MARINO : Color.WHITE);
        cb.rectangle(x, centro - alto / 2, ancho, alto);
        cb.fillStroke();
        cb.restoreState();
        var fuente = hay ? FUERTE : NORMAL;
        var t = ajustar(hay ? llave.campeon() : POR_DEFINIR, fuente, Math.max(8, m.nombre()), ancho - 10);
        escribir(cb, t, fuente, hay ? Color.WHITE : TENUE, x + 5, centro - t.tamano() * 0.35f);
    }

    // ---------------------------------------------------------------- texto

    /** El texto al mayor tamaño que cabe en {@code ancho}, hasta {@code tamano}; si ni el mínimo cabe, se corta. */
    static Texto ajustar(String texto, BaseFont fuente, float tamano, float ancho) {
        var s = ExportService.pdfText(texto);
        float natural = fuente.getWidthPoint(s, tamano);
        if (natural <= ancho) {
            return new Texto(s, tamano, 1);
        }
        // Un décimo menos que la proporción exacta: el redondeo no saca el texto de su caja.
        float cabe = (float) Math.floor(tamano * ancho / natural * 10) / 10;
        if (cabe >= LETRA_MIN) {
            return new Texto(s, cabe, 1);
        }
        float angosto = (float) Math.floor(ancho / fuente.getWidthPoint(s, LETRA_MIN) * 100) / 100;
        if (angosto >= ANGOSTO_MIN) {
            return new Texto(s, LETRA_MIN, angosto);
        }
        int fin = s.length();
        while (fin > 1 && fuente.getWidthPoint(s.substring(0, fin).stripTrailing() + "…", LETRA_MIN) * ANGOSTO_MIN
                > ancho) {
            fin--;
        }
        return new Texto(s.substring(0, fin).stripTrailing() + "…", LETRA_MIN, ANGOSTO_MIN);
    }

    private static void escribir(PdfContentByte cb, Texto t, BaseFont fuente, Color color, float x, float y) {
        cb.saveState();
        cb.beginText();
        cb.setFontAndSize(fuente, t.tamano());
        cb.setColorFill(color);
        cb.setHorizontalScaling(t.angosto() * 100);
        cb.setTextMatrix(x, y);
        cb.showText(t.texto());
        cb.setHorizontalScaling(100);
        cb.endText();
        cb.restoreState();
    }
}
