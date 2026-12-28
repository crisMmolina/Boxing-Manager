package com.sigebox.juez.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.sigebox.juez.R;
import com.sigebox.juez.help.ConnectionHelp;
import com.sigebox.juez.join.ScanActivity;
import com.sigebox.juez.net.CentralSilence;
import com.sigebox.juez.terms.TermsActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * AND-056 (spec 014 §E, docs/design/v7.md §8.4, recetas 32 a 34): escanear QR, la hoja «Recuperar la conexión» y
 * «¿La pelea sigue?» siguen la guía v7. Los ids nuevos se buscan por nombre para que falte uno sea un fallo de la
 * prueba y no de compilación.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xhdpi")
public class PantallasRestantesV7Test {

    private static Activity activity() {
        var controller = Robolectric.buildActivity(androidx.appcompat.app.AppCompatActivity.class);
        controller.get().setTheme(R.style.Theme_Sigebox);
        return controller.setup().get();
    }

    private static int id(Context context, String name) {
        return context.getResources().getIdentifier(name, "id", context.getPackageName());
    }

    private static int color(Context context, int res) {
        return ContextCompat.getColor(context, res);
    }

    private static Typeface font(Context context, int res) {
        return ResourcesCompat.getFont(context, res);
    }

    private static void assertMontserrat(View view) {
        if (view instanceof TextView text && text.length() > 0) {
            Context c = view.getContext();
            Typeface face = text.getTypeface();
            assertTrue("«" + text.getText() + "» no va en Montserrat", face == font(c, R.font.montserrat_extrabold)
                    || face == font(c, R.font.montserrat_medium));
        } else if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                assertMontserrat(group.getChildAt(i));
            }
        }
    }

    private static void assertBoton(MaterialButton button, int radioDp) {
        float dp = button.getResources().getDisplayMetrics().density;
        assertTrue("«" + button.getText() + "» mide 56 dp", button.getMinHeight() >= 56 * dp - 1);
        assertEquals("«" + button.getText() + "» radio 16", radioDp * dp, button.getCornerRadius(), 1f);
        assertEquals(font(button.getContext(), R.font.montserrat_extrabold), button.getTypeface());
    }

    @Test
    public void escanearUsaLaCabeceraV7() {
        Application app = RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA);
        com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(app); // en el teléfono, su ContentProvider
        Activity scan = Robolectric.buildActivity(ScanActivity.class).setup().get();

        View header = scan.findViewById(id(scan, "scan_header"));
        assertNotNull("el título va en la cabecera", header);
        assertEquals("cabecera marino", color(scan, R.color.v7_cabecera),
                ((ColorDrawable) header.getBackground()).getColor());
        TextView title = header.findViewById(id(scan, "scan_title"));
        assertEquals(scan.getString(R.string.join_title), title.getText().toString());
        assertEquals(font(scan, R.font.montserrat_extrabold), title.getTypeface());
        assertEquals(color(scan, R.color.v7_sobre_cabecera), title.getCurrentTextColor());
        assertTrue("el título es encabezado", title.isAccessibilityHeading());
        assertMontserrat(header);
        assertEquals("la franja de estado sigue el marino", color(scan, R.color.v7_cabecera),
                ((ColorDrawable) scan.findViewById(R.id.status_strip).getBackground()).getColor());
        assertEquals("fondo v7", color(scan, R.color.v7_fondo),
                ((ColorDrawable) scan.getWindow().getDecorView().getBackground()).getColor());

        var card = (com.google.android.material.card.MaterialCardView) scan.findViewById(id(scan, "scan_card"));
        assertEquals(16 * scan.getResources().getDisplayMetrics().density, card.getRadius(), 1f);
        assertEquals("borde de línea", color(scan, R.color.v7_linea), card.getStrokeColor());
        assertNotNull("el visor va en la tarjeta", card.findViewById(R.id.scan_preview));
        android.widget.ImageView frame = card.findViewById(id(scan, "scan_frame"));
        assertEquals("esquinas blancas", color(scan, R.color.v7_sobre_cabecera),
                frame.getImageTintList().getDefaultColor());
        scan.finish();
    }

    @Test
    public void laAyudaUsaMontserrat() {
        for (boolean connected : new boolean[] {true, false}) {
            Activity activity = activity();
            BottomSheetDialog sheet = ConnectionHelp.show(activity, connected);

            View root = sheet.findViewById(R.id.help_scroll);
            assertMontserrat((ViewGroup) root.getParent());
            TextView title = sheet.findViewById(R.id.help_title);
            assertEquals(color(activity, R.color.v7_texto), title.getCurrentTextColor());
            assertTrue("título en mayúsculas", title.isAllCaps());
            assertNotNull("asa, como «Tu tarjeta»", sheet.findViewById(id(activity, "help_handle")));
            View container = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            assertEquals("hoja de superficie", color(activity, R.color.v7_superficie),
                    container.getBackgroundTintList().getDefaultColor());

            // §5.7: el estado lleva ícono y color juntos.
            android.widget.ImageView icon = sheet.findViewById(id(activity, "help_state_icon"));
            assertNotNull("ícono de estado", icon);
            assertEquals(connected ? R.drawable.ic_wifi : R.drawable.ic_wifi_off,
                    shadowOf(icon.getDrawable()).getCreatedFromResId());
            assertEquals(color(activity, connected ? R.color.v7_verde : R.color.v7_gris),
                    icon.getImageTintList().getDefaultColor());
            assertEquals(color(activity, connected ? R.color.v7_verde_suave : R.color.v7_gris_suave),
                    sheet.findViewById(R.id.help_dot).getBackgroundTintList().getDefaultColor());
            assertEquals("IP en cifras tabulares", "\"tnum\"",
                    ((TextView) sheet.findViewById(R.id.help_host)).getFontFeatureSettings());

            MaterialButton done = sheet.findViewById(R.id.help_done);
            assertBoton(done, 16);
            assertEquals("«Listo» marino", color(activity, R.color.v7_marino),
                    done.getBackgroundTintList().getColorForState(new int[] {android.R.attr.state_enabled}, 0));
            sheet.dismiss();
        }
    }

    private static AlertDialog pregunta(Activity activity) {
        AtomicLong now = new AtomicLong();
        CentralSilence silence = new CentralSilence(now::get);
        StillThereDialog still = new StillThereDialog(activity, () -> false, silence, () -> 2, () -> 0, Runnable::run);
        now.addAndGet(CentralSilence.ASK_AFTER_MS);
        still.start();
        ShadowLooper.idleMainLooper(StillThereDialog.CHECK_EVERY_MS, TimeUnit.MILLISECONDS);
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    @Test
    public void sigueAhiUsaElDialogoV7() {
        Activity activity = activity();
        AlertDialog dialog = pregunta(activity);

        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        assertEquals("pregunta en ExtraBold", font(activity, R.font.montserrat_extrabold), title.getTypeface());
        assertEquals(color(activity, R.color.v7_texto), title.getCurrentTextColor());
        TextView message = dialog.findViewById(android.R.id.message);
        assertEquals(font(activity, R.font.montserrat_medium), message.getTypeface());
        assertEquals(color(activity, R.color.v7_texto_2), message.getCurrentTextColor());

        MaterialButton keep = (MaterialButton) dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        MaterialButton leave = (MaterialButton) dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
        assertBoton(keep, 16);
        assertBoton(leave, 16);
        assertEquals("«Seguir esperando» marino", color(activity, R.color.v7_marino),
                keep.getBackgroundTintList().getColorForState(new int[] {android.R.attr.state_enabled}, 0));
        assertEquals("«Salir de la pelea» en contorno campo", color(activity, R.color.v7_campo),
                leave.getStrokeColor().getDefaultColor());
        assertEquals(color(activity, R.color.v7_texto), leave.getCurrentTextColor());

        // Apilados al mismo ancho, con la acción segura arriba, también tras medir.
        LinearLayout bar = (LinearLayout) keep.getParent();
        assertEquals("apilados", LinearLayout.VERTICAL, bar.getOrientation());
        assertTrue("«Seguir esperando» arriba", bar.indexOfChild(keep) < bar.indexOfChild(leave));
        assertTrue("medidos", keep.getWidth() > 0);
        assertEquals("mismo ancho", keep.getWidth(), leave.getWidth());
        assertTrue("no se enciman", keep.getBottom() < leave.getTop());
        assertEquals("alineados con el texto", left(message) + message.getPaddingLeft(), left(keep), 1);
        dialog.dismiss();
    }

    /** En oscuro los tres siguen los tokens v7, que cambian; nada queda fijo en claro. */
    @Test
    @Config(qualifiers = "+night")
    public void enOscuroSiguenLosTokens() {
        Activity activity = activity();
        BottomSheetDialog sheet = ConnectionHelp.show(activity, false);
        View container = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        assertEquals("#132B52", hex(container.getBackgroundTintList().getDefaultColor()));
        assertEquals("#F3F5F9", hex(((TextView) sheet.findViewById(R.id.help_title)).getCurrentTextColor()));
        sheet.dismiss();
        AlertDialog dialog = pregunta(activity);
        assertNotSame(sheet, dialog);
        assertEquals("#F3F5F9",
                hex(((TextView) dialog.findViewById(androidx.appcompat.R.id.alertTitle)).getCurrentTextColor()));
        dialog.dismiss();
    }

    /** §8.4: con teclado, el foco se ve en los tres botones, en los dos temas. */
    @Test
    public void elFocoDeTecladoSeVe() {
        assertFocoVisible("claro");
    }

    @Test
    @Config(qualifiers = "+night")
    public void elFocoDeTecladoSeVeEnOscuro() {
        assertFocoVisible("oscuro");
    }

    private static void assertFocoVisible(String tema) {
        Activity activity = activity();
        BottomSheetDialog sheet = ConnectionHelp.show(activity, true);
        ShadowLooper.idleMainLooper();
        assertAnillo(sheet, sheet.findViewById(R.id.help_done), "foco-hoja-conectado-" + tema);
        sheet.dismiss();
        AlertDialog dialog = pregunta(activity);
        assertAnillo(dialog, dialog.getButton(DialogInterface.BUTTON_NEGATIVE), "foco-salir-" + tema);
        assertAnillo(dialog, dialog.getButton(DialogInterface.BUTTON_POSITIVE), "foco-seguir-" + tema);
        dialog.dismiss();
    }

    /** El anillo: a media altura, del borde hacia dentro, sale el color del texto y luego el de la superficie. */
    private static void assertAnillo(Dialog dialog, Button button, String captura) {
        // Robolectric no da el foco de ventana a los diálogos: se pasa el estado que pone el teléfono con teclado.
        button.getBackground().setState(new int[] {android.R.attr.state_enabled, android.R.attr.state_window_focused});
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        Bitmap antes = dibujo(button);
        assertTrue("se alcanza con teclado", button.isFocusable());
        button.getBackground().setState(new int[] {android.R.attr.state_enabled, android.R.attr.state_window_focused,
            android.R.attr.state_focused});
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS); // el anillo entra con un fundido
        Bitmap foco = dibujo(button);
        captura(captura, dialog);
        button.getBackground().setState(new int[] {android.R.attr.state_enabled, android.R.attr.state_window_focused});
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS); // sin foco, para la captura del siguiente
        Context c = button.getContext();
        int texto = 0;
        int superficie = 0;
        int y = foco.getHeight() / 2;
        for (int x = 0; x < 10 * c.getResources().getDisplayMetrics().density; x++) {
            int pixel = foco.getPixel(x, y);
            texto += pixel == color(c, R.color.v7_texto) ? 1 : 0;
            superficie += pixel == color(c, R.color.v7_superficie) && pixel != antes.getPixel(x, y) ? 1 : 0;
        }
        assertTrue("«" + button.getText() + "» anillo del color del texto: " + texto, texto >= 4);
        assertTrue("«" + button.getText() + "» cambia al enfocar", !foco.sameAs(antes));
        if (button.getId() != android.R.id.button2) { // el de contorno ya es de superficie por dentro
            assertTrue("«" + button.getText() + "» separación de superficie: " + superficie, superficie >= 2);
        }
    }

    private static Bitmap dibujo(View view) {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        return bitmap;
    }

    private static int left(View view) {
        int[] at = new int[2];
        view.getLocationInWindow(at);
        return at[0];
    }

    /** Receta 35: con la letra al 200 % los términos completos se desplazan y «Cerrar» sigue a la vista. */
    @Test
    public void conLetraAl200SeLeeTodoYLasAccionesSiguenALaVista() {
        RuntimeEnvironment.setFontScale(2f);
        Activity terms = Robolectric.buildActivity(TermsActivity.class).setup().get();
        terms.findViewById(R.id.terms_full_link).performClick();
        ShadowLooper.idleMainLooper();
        AlertDialog full = (AlertDialog) ShadowDialog.getLatestDialog();
        assertTrue("los términos se desplazan", full.findViewById(R.id.terms_full_scroll).canScrollVertically(1));
        assertALaVista(full, full.getButton(DialogInterface.BUTTON_POSITIVE));
        captura("terminos-completos-200-claro", full);
        full.dismiss();

        Activity activity = activity();
        AlertDialog dialog = pregunta(activity);
        assertALaVista(dialog, dialog.getButton(DialogInterface.BUTTON_POSITIVE));
        assertALaVista(dialog, dialog.getButton(DialogInterface.BUTTON_NEGATIVE));
        captura("sigue-200-claro", dialog);
        dialog.dismiss();
    }

    private static void assertALaVista(AlertDialog dialog, Button button) {
        View decor = dialog.getWindow().getDecorView();
        int[] at = new int[2];
        button.getLocationInWindow(at);
        assertTrue("«" + button.getText() + "» se ve entero", button.getHeight() > 0
                && at[1] + button.getHeight() <= decor.getHeight()
                && button.getGlobalVisibleRect(new Rect()));
        assertTrue("sin cortar el texto", button.getLayout().getHeight() <= button.getHeight());
    }

    /** Solo con {@code SIGEBOX_SCREENSHOTS}: el diálogo tal como quedó medido. */
    private static void captura(String name, Dialog dialog) {
        String dir = System.getenv("SIGEBOX_SCREENSHOTS");
        if (dir == null || dir.isEmpty()) {
            return;
        }
        View decor = dialog.getWindow().getDecorView();
        Bitmap bitmap = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(color(dialog.getContext(), R.color.v7_gris));
        decor.draw(canvas);
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String hex(int color) {
        return String.format("#%06X", color & 0xFFFFFF);
    }
}
