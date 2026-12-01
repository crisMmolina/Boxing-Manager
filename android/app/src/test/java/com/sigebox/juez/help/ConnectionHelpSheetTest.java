package com.sigebox.juez.help;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.text.Spanned;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.sigebox.juez.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AND-041 (DESIGN.md §5.8): la hoja «Recuperar la conexión» lleva arriba el estado y la IP, y debajo los pasos
 * numerados de {@code docs/design/guia-conexion.md}, primero los del teléfono; «Listo» queda fijo al pie.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w360dp-h640dp-port-xhdpi")
public class ConnectionHelpSheetTest {

    private static final File GUIDE = new File("../../docs/design/guia-conexion.md");

    private Activity activity;

    @Before
    public void setUp() {
        ConnectionHelp.hostSource = context -> "192.168.43.10";
        ConnectionHelp.executor = Runnable::run;
    }

    @After
    public void tearDown() {
        ConnectionHelp.reset();
        RuntimeEnvironment.setFontScale(1f);
    }

    private Dialog open(boolean connected) {
        var controller = Robolectric.buildActivity(Activity.class);
        activity = controller.get();
        activity.setTheme(R.style.Theme_Sigebox);
        controller.setup();
        Dialog dialog = ConnectionHelp.show(activity, connected);
        ShadowLooper.idleMainLooper();
        return dialog;
    }

    @Test
    public void laHojaMuestraElEstadoYLaIpArribaYLosPasosDelTelefonoPrimero() {
        Dialog dialog = open(false);

        View status = dialog.findViewById(R.id.help_status);
        assertNotNull("bloque de estado", status);
        assertNotNull("el estado va dentro del bloque", status.findViewById(R.id.help_state));
        assertNotNull("la IP va dentro del bloque", status.findViewById(R.id.help_host));
        View dot = status.findViewById(R.id.help_dot);
        assertNotNull("punto de conexión en el bloque", dot);

        List<Integer> order = new ArrayList<>();
        collect(dialog.findViewById(R.id.help_title).getRootView(), order);
        int[] expected = {R.id.help_title, R.id.help_status, R.id.help_phone_heading, R.id.help_phone_steps,
                R.id.help_central_heading, R.id.help_central_steps, R.id.help_done};
        int last = -1;
        for (int id : expected) {
            int at = order.indexOf(id);
            assertTrue("falta " + activity.getResources().getResourceEntryName(id), at >= 0);
            assertTrue(activity.getResources().getResourceEntryName(id) + " está fuera de orden", at > last);
            last = at;
        }
        assertEquals(activity.getString(R.string.help_phone_heading),
                ((TextView) dialog.findViewById(R.id.help_phone_heading)).getText().toString());
        assertEquals(activity.getString(R.string.help_central_heading),
                ((TextView) dialog.findViewById(R.id.help_central_heading)).getText().toString());
    }

    @Test
    public void cadaPasoTieneNumeroTituloYCuerpoBreve() {
        Dialog dialog = open(false);
        for (int id : new int[] {R.id.help_phone_steps, R.id.help_central_steps}) {
            TextView view = dialog.findViewById(id);
            assertTrue("texto con formato por paso", view.getText() instanceof Spanned);
            Spanned text = (Spanned) view.getText();
            ConnectionHelp.NumberSpan[] numbers = text.getSpans(0, text.length(), ConnectionHelp.NumberSpan.class);
            assertEquals("seis pasos numerados", 6, numbers.length);
            String plain = text.toString();
            assertFalse("el número va en la sangría, no en línea: " + plain, plain.startsWith("1."));
            List<ConnectionHelp.Step> steps = ConnectionHelp.steps(
                    activity.getText(id == R.id.help_phone_steps ? R.string.help_phone_steps
                            : R.string.help_central_steps));
            assertEquals(6, steps.size());
            for (int i = 0; i < 6; i++) {
                ConnectionHelp.Step step = steps.get(i);
                assertEquals(i + 1, step.number);
                assertEquals(i + 1, numbers[i].number);
                assertTrue("título de 6 palabras o menos: " + step.title, step.title.split("\\s+").length <= 6);
                assertTrue("el título acaba en punto: " + step.title, step.title.endsWith("."));
                assertFalse("cuerpo vacío en el paso " + step.number, step.body.isEmpty());
                assertTrue("cuerpo de 160 caracteres o menos: " + step.body, step.body.length() <= 160);
                assertTrue("título en su propia línea y el cuerpo debajo: " + plain,
                        plain.contains(step.title + "\n" + step.body));
            }
        }
    }

    @Test
    public void losTextosSonLaCopiaDeLaGuia() throws IOException {
        assertTrue("se corre desde app/: " + GUIDE.getAbsolutePath(), GUIDE.isFile());
        List<String> lines = Files.readAllLines(GUIDE.toPath(), StandardCharsets.UTF_8);
        Activity context = Robolectric.buildActivity(Activity.class).setup().get();

        assertEquals("# " + context.getString(R.string.help_title), lines.get(0));
        assertSection(lines, context.getString(R.string.help_phone_heading),
                ConnectionHelp.steps(context.getText(R.string.help_phone_steps)));
        assertSection(lines, context.getString(R.string.help_central_heading),
                ConnectionHelp.steps(context.getText(R.string.help_central_steps)));
        int phone = lines.indexOf("## " + context.getString(R.string.help_phone_heading));
        int central = lines.indexOf("## " + context.getString(R.string.help_central_heading));
        assertTrue("la guía trae las dos secciones", phone >= 0 && central >= 0);
        assertTrue(lines.toString(), lines.stream().anyMatch(
                line -> line.contains("\"" + context.getString(R.string.help_reconnect) + "\"")));
    }

    private static void assertSection(List<String> guide, String heading, List<ConnectionHelp.Step> steps) {
        Pattern step = Pattern.compile("^(\\d+)\\. \\*\\*(.+?)\\*\\* (.+)$");
        List<String> expected = new ArrayList<>();
        boolean inside = false;
        for (String line : guide) {
            if (line.startsWith("## ")) {
                inside = line.equals("## " + heading);
                continue;
            }
            Matcher m = step.matcher(line);
            if (inside && m.matches()) {
                expected.add(m.group(1) + "|" + m.group(2) + "|" + m.group(3));
            }
        }
        assertEquals("pasos de «" + heading + "» en la guía", 6, expected.size());
        List<String> actual = new ArrayList<>();
        for (ConnectionHelp.Step s : steps) {
            actual.add(s.number + "|" + s.title + "|" + s.body);
        }
        assertEquals(expected, actual);
    }

    @Test
    public void listoQuedaVisibleConElTextoAl200PorCiento() {
        RuntimeEnvironment.setFontScale(2f);
        BottomSheetDialog dialog = (BottomSheetDialog) open(false);

        View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        View screen = (View) sheet.getParent();
        assertTrue("la hoja está medida", sheet.getHeight() > 0);
        assertTrue("la hoja cabe en la pantalla", sheet.getHeight() <= screen.getHeight());
        assertEquals("se abre expandida", BottomSheetBehavior.STATE_EXPANDED, dialog.getBehavior().getState());
        assertTrue(dialog.getBehavior().getSkipCollapsed());

        View done = dialog.findViewById(R.id.help_done);
        int bottom = top(done, sheet) + done.getHeight();
        assertTrue("«Listo» se ve entero: " + bottom + " de " + sheet.getHeight(),
                done.getHeight() > 0 && bottom <= sheet.getHeight());
        View scroll = dialog.findViewById(R.id.help_scroll);
        assertNotNull(scroll);
        assertFalse("«Listo» queda fuera del desplazamiento", isInside(done, scroll));
        assertTrue("el contenido se desplaza", scroll.canScrollVertically(1));

        for (int id : new int[] {R.id.help_phone_steps, R.id.help_central_steps}) {
            TextView steps = dialog.findViewById(id);
            assertTrue("sin tope de líneas", steps.getMaxLines() < 0 || steps.getMaxLines() == Integer.MAX_VALUE);
            assertNull("sin puntos suspensivos", steps.getEllipsize());
            assertTrue("ningún paso se corta", steps.getLayout().getHeight()
                    + steps.getPaddingTop() + steps.getPaddingBottom() <= steps.getHeight());
            assertTrue(steps.getLayout().getWidth() <= steps.getWidth());
        }
    }

    @Test
    public void talkBackLeeEncabezadosElEstadoJuntoYPasoN() {
        Dialog dialog = open(false);

        assertTrue("el título es encabezado",
                ViewCompat.isAccessibilityHeading(dialog.findViewById(R.id.help_title)));
        View phone = dialog.findViewById(R.id.help_phone_heading);
        View central = dialog.findViewById(R.id.help_central_heading);
        assertNotNull(phone);
        assertNotNull(central);
        assertTrue(ViewCompat.isAccessibilityHeading(phone));
        assertTrue(ViewCompat.isAccessibilityHeading(central));

        View status = dialog.findViewById(R.id.help_status);
        assertNotNull(status);
        assertEquals("el bloque de estado se lee como un solo nodo",
                activity.getString(R.string.help_state, activity.getString(R.string.status_disconnected)) + ". "
                        + activity.getString(R.string.help_host, "192.168.43.10"),
                String.valueOf(status.getContentDescription()));

        String spoken = String.valueOf(dialog.findViewById(R.id.help_phone_steps).getContentDescription());
        assertTrue(spoken, spoken.contains("Paso 1. Espera unos segundos."));
        assertTrue(spoken, spoken.contains("Paso 6. Avisa a la mesa."));
    }

    private static void collect(View view, List<Integer> ids) {
        ids.add(view.getId());
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), ids);
            }
        }
    }

    private static boolean isInside(View view, View ancestor) {
        for (Object v = view.getParent(); v instanceof View; v = ((View) v).getParent()) {
            if (v == ancestor) {
                return true;
            }
        }
        return false;
    }

    private static int top(View view, View ancestor) {
        int y = 0;
        View v = view;
        while (v != ancestor && v != null) {
            y += v.getTop();
            v = (View) v.getParent();
        }
        return y;
    }
}
