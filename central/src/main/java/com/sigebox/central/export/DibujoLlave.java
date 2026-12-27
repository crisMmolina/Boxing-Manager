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
 * hoja, la final en las dos y el campeón en la segunda; con más, una hoja por cada 32 lugares y otra con la fase final.
 */
final class DibujoLlave {

    /** Combates de la primera ronda que caben en una hoja: 32 lugares. */
    private static final int CRUCES_POR_HOJA = 16;
    /** Rondas que se juegan dentro de un bloque de 32 lugares. */
    private static final int RONDAS_POR_BLOQUE = 5;
    /** Lo más angosta que queda la letra, sin dejar de leerse impresa; un nombre más largo se corta con «…». */
    static final float ANGOSTO_MIN = 0.7f;

    private static final float SEPARACION = 14;
    private static final float ANCHO_MAX = 220;
    private static final float ALTO_CRUCE_MAX = 180;
    private static final float FRANJA = 7;
    private static final float PALOMITA = 9;
    /** Lo más que toma el club cuando va en el mismo renglón que el nombre. */
    private static final float CLUB_MAX = 64;
    private static final String POR_DEFINIR = "Por definir";
    private static final String GANADOR_DE = "Ganador de la parte ";
    private static final BaseFont FUERTE = HojaMembretada.MONTSERRAT_EXTRABOLD;
    private static final BaseFont NORMAL = HojaMembretada.MONTSERRAT_MEDIUM;
    /** Texto que todavía no es un peleador («Por definir», «Lugar 3», «Descanso»). */
    private static final Color TENUE = new Color(0x5B, 0x67, 0x80);

    /** Un texto con el tamaño y el ancho de letra (1 = normal) a los que cabe. */
    record Texto(String texto, float tamano, float angosto) {
    }

    /** Un nombre y su club, ya a la medida de su renglón. */
    record Renglon(Texto nombre, Texto club) {
    }

    /**
     * Medidas de las cajas: menos altas cuantos más combates lleva la hoja. Con {@code alLado} el club va a
     * la derecha del nombre, porque el renglón no da para dos líneas.
     */
    private record Medida(float renglon, float nombre, float club, float resultado, boolean alLado) {

        static Medida para(int cruces) {
            if (cruces > 8) {
                return new Medida(8.8f, 6.5f, 5.5f, 5.5f, true);
            }
            if (cruces > 4) {
                return new Medida(17, 8, 6, 6.5f, false);
            }
            return cruces > 2 ? new Medida(23, 10, 7.5f, 8, false) : new Medida(30, 12, 9, 9, false);
        }

        /** Las rondas que siguen en la hoja: con la mitad de cajas o menos, el club ya cabe bajo el nombre. */
        Medida siguientes() {
            return alLado ? new Medida(15.5f, 6, 5.5f, 5.5f, false) : this;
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
            hoja(doc, writer, b, parte(b + 1, bloques), 1, bloques == 1 ? rondas : RONDAS_POR_BLOQUE,
                    bloques == 1 ? Cierre.CAMPEON : bloques > 2 ? Cierre.SIGUE
                            : b == 0 ? Cierre.FINAL : Cierre.FINAL_Y_CAMPEON);
        }
        if (bloques > 2) {
            hoja(doc, writer, 0, "Fase final · viene de las hojas 1 a " + bloques, RONDAS_POR_BLOQUE + 1, rondas,
                    Cierre.CAMPEON);
        }
    }

    /** En qué termina una hoja, después de sus rondas. */
    private enum Cierre {
        /** La columna del campeón. */
        CAMPEON,
        /** La final, a la altura de la semifinal: la primera mitad de una llave de 64. */
        FINAL,
        /** La final y, debajo, el campeón: la segunda mitad. */
        FINAL_Y_CAMPEON,
        /** Nada: la llave sigue en la hoja de la fase final. */
        SIGUE
    }

    private static String parte(int n, int bloques) {
        if (bloques == 1) {
            return "";
        }
        return "Parte " + n + " de " + bloques + (bloques > 2 ? " · sigue en la hoja " + (bloques + 1)
                : n == 1 ? " · sigue en la hoja 2" : " · viene de la hoja 1");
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
            if (ronda == RONDAS_POR_BLOQUE + 1) {
                casillas.replaceAll(this::deOtraHoja);
            }
            porRonda.put(ronda, casillas);
        }
    }

    /** La primera ronda que junta hojas: mientras no se sepa quién pasa, dice de qué parte viene. */
    private ReporteLlave.Renglon deOtraHoja(ReporteLlave.Renglon c) {
        int azul = 2 * c.posicion();
        return new ReporteLlave.Renglon(c.ronda(), c.posicion(), vieneDe(c.roja(), azul - 1), vieneDe(c.azul(), azul),
                c.resultado(), c.rojaClub(), c.azulClub());
    }

    private String vieneDe(String nombre, int parte) {
        var previo = porRonda.get(RONDAS_POR_BLOQUE).get(parte - 1).resultado();
        return POR_DEFINIR.equals(nombre) && !previo.startsWith("Sin ganador") ? GANADOR_DE + parte : nombre;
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
     */
    private void hoja(Document doc, PdfWriter writer, int bloque, String parte, int desde, int hasta,
            Cierre cierre) {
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
        int columnas = hasta - desde + (cierre == Cierre.SIGUE ? 1 : 2);
        // La primera ronda va más ancha: ahí sale completo el nombre que en las siguientes se puede cortar.
        float masAncha = cruces > 8 ? 2.05f : 1.3f;
        float peso = columnas - 1 + masAncha;
        float base = Math.min(ANCHO_MAX, (util - SEPARACION * (columnas - 1)) / peso);
        float primera = base * masAncha;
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
                if (ronda < hasta || cierre != Cierre.SIGUE) {
                    conector(cb, x + ancho, centro, destino);
                }
                caja(cb, porRonda.get(ronda).get(bloque * enHoja + i), x, centro, ancho,
                        ronda == desde ? m : m.siguientes());
            }
            x += ancho + SEPARACION;
        }
        float medio = tope - cruce * cruces / 2;
        if (cierre == Cierre.CAMPEON) {
            titulo(cb, "Campeón", x, tope);
            campeon(cb, x, medio, base, m);
        } else if (cierre != Cierre.SIGUE) {
            titulo(cb, new Ronda(2).nombre(), x, tope);
            caja(cb, porRonda.get(rondas).get(0), x, medio, base, m.siguientes());
            if (cierre == Cierre.FINAL_Y_CAMPEON) {
                float abajo = medio - m.siguientes().caja() / 2 - 46;
                titulo(cb, "Campeón", x, abajo + 16);
                campeon(cb, x, abajo, base, m);
            }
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
        if (color != null) {
            // La letra de la esquina: en blanco y negro las dos franjas salen del mismo gris.
            var letra = new Texto(color == HojaMembretada.ROJO ? "R" : "A", 6, 1);
            escribir(cb, letra, FUERTE, Color.WHITE, x + (FRANJA - FUERTE.getWidthPoint(letra.texto(), 6)) / 2,
                    abajo + m.renglon() / 2 - 2.1f);
        }
        float tx = x + FRANJA + 4;
        // Con el club al lado se aparta siempre el lugar de la palomita: así los clubes quedan en columna.
        float cabe = ancho - FRANJA - 7 - (gana || m.alLado() ? PALOMITA : 0);
        var fuente = gana ? FUERTE : NORMAL;
        boolean peleador = color != null && !POR_DEFINIR.equals(nombre) && !nombre.startsWith("Lugar ")
                && !nombre.startsWith(GANADOR_DE);
        boolean conClub = club != null && !club.isBlank();
        boolean alLado = conClub && m.alLado();
        var r = alLado ? enRenglon(nombre, club, fuente, m.nombre(), m.club(), cabe) : null;
        var t = alLado ? r.nombre() : ajustar(nombre, fuente, m.nombre(), cabe);
        float y = conClub && !alLado ? abajo + m.renglon() - m.nombre() - 0.5f
                : abajo + (m.renglon() - t.tamano() * 0.7f) / 2;
        escribir(cb, t, fuente, peleador ? HojaMembretada.MARINO : TENUE, tx, y);
        if (alLado) {
            escribir(cb, r.club(), NORMAL, HojaMembretada.MUTED, tx + cabe - ancho(r.club(), NORMAL),
                    abajo + (m.renglon() - r.club().tamano() * 0.7f) / 2);
        } else if (conClub) {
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

    /**
     * El texto a {@code tamano}, sin achicarlo nunca: todos los nombres de una hoja van del mismo tamaño. Si no cabe en
     * {@code ancho} se angosta la letra y, si ni así, se corta con «…».
     */
    static Texto ajustar(String texto, BaseFont fuente, float tamano, float ancho) {
        var s = ExportService.pdfText(texto);
        // Hacia abajo: el redondeo no saca el texto de su caja.
        float angosto = (float) Math.floor(ancho / fuente.getWidthPoint(s, tamano) * 100) / 100;
        if (angosto >= ANGOSTO_MIN) {
            return new Texto(s, tamano, Math.min(1, angosto));
        }
        int fin = s.length();
        while (fin > 1 && fuente.getWidthPoint(s.substring(0, fin).stripTrailing() + "…", tamano) * ANGOSTO_MIN
                > ancho) {
            fin--;
        }
        return new Texto(s.substring(0, fin).stripTrailing() + "…", tamano, ANGOSTO_MIN);
    }

    /**
     * Nombre y club en un mismo renglón de {@code ancho}: el club, a la derecha, toma a lo más {@link #CLUB_MAX} y el
     * nombre cabe en lo que queda, así que nunca se enciman.
     */
    static Renglon enRenglon(String nombre, String club, BaseFont fuente, float tamano, float tamanoClub, float ancho) {
        var c = ajustar(club, NORMAL, tamanoClub, CLUB_MAX);
        var n = ajustar(nombre, fuente, tamano, ancho - ancho(c, NORMAL) - 4);
        if (n.texto().endsWith("…")) {
            // Primero se angosta el club: el nombre es lo último que se corta.
            c = new Texto(c.texto(), c.tamano(), ANGOSTO_MIN);
            n = ajustar(nombre, fuente, tamano, ancho - ancho(c, NORMAL) - 4);
        }
        return new Renglon(n, c);
    }

    private static float ancho(Texto t, BaseFont fuente) {
        return fuente.getWidthPoint(t.texto(), t.tamano()) * t.angosto();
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
