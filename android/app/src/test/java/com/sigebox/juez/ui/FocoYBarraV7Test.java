package com.sigebox.juez.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.sigebox.juez.R;
import com.sigebox.juez.help.ConnectionHelp;
import com.sigebox.juez.net.CentralSilence;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

/**
 * AND-058 (docs/design/v7.md §4.3, §5.7 y §8.4): todo botón de Box Juez muestra con teclado el anillo del color del
 * texto con una línea interior de superficie (en claro y en oscuro, nunca dorado), y con la letra del sistema al 200 %
 * a 390 dp «JUEZ N» se lee completo junto al estado y al «?», sin encimarse.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xhdpi")
public class FocoYBarraV7Test {

    private static final File RES = new File("src/main/res");
    private static final int[] HABILITADO = {android.R.attr.state_enabled, android.R.attr.state_window_focused};
    private static final int[] CON_FOCO = {android.R.attr.state_enabled, android.R.attr.state_window_focused,
        android.R.attr.state_focused};

    @After
    public void restaurarLetra() {
        RuntimeEnvironment.setFontScale(1f);
    }

    private static Activity activity() {
        var controller = Robolectric.buildActivity(AppCompatActivity.class);
        controller.get().setTheme(R.style.Theme_Sigebox);
        return controller.setup().get();
    }

    /** La barra completa como en las pantallas: dentro del margen, con sus márgenes negativos. */
    private static LinearLayout screenWithBar(Activity activity) {
        LinearLayout screen = new LinearLayout(activity);
        screen.setOrientation(LinearLayout.VERTICAL);
        int margin = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        screen.setPadding(margin, margin, margin, margin);
        screen.setClipToPadding(false);
        LayoutInflater.from(activity).inflate(R.layout.view_top_bar, screen, true);
        return screen;
    }

    private static void layout(View screen, int widthDp) {
        int width = px(screen.getContext(), widthDp);
        screen.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        screen.layout(0, 0, width, screen.getMeasuredHeight());
    }

    private static int px(Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    private static int color(Context context, int id) {
        return context.getColor(id);
    }

    private static String shown(TextView text) {
        CharSequence value = text.getText();
        if (text.getTransformationMethod() != null) {
            value = text.getTransformationMethod().getTransformation(value, text);
        }
        return value.toString();
    }

    private static Bitmap dibujo(View view) {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        return bitmap;
    }

    private static List<Button> botones(View root) {
        List<Button> out = new ArrayList<>();
        // Las casillas y los interruptores son Button por herencia, pero no son botones: su foco es el de casilla.
        if (root instanceof Button && !(root instanceof CompoundButton)) {
            out.add((Button) root);
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                out.addAll(botones(group.getChildAt(i)));
            }
        }
        return out;
    }

    /** Todas las pantallas y hojas de la app con botones, tal como están en res/layout. */
    private static List<String> layoutsConBotones() throws IOException {
        List<String> names = new ArrayList<>();
        File[] files = new File(RES, "layout").listFiles((dir, name) -> name.endsWith(".xml"));
        assertNotNull("falta res/layout", files);
        for (File file : files) {
            String xml = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            if (xml.contains("Button")) {
                names.add(file.getName().replace(".xml", ""));
            }
        }
        return names;
    }

    /**
     * El anillo de foco: con el botón enfocado (teclado) cambia la imagen; en el borde izquierdo a media altura sale
     * el color del texto (o, en un botón marino en claro, la línea de superficie que lo separa del relleno), la línea
     * interior es de superficie y no aparece nada dorado.
     */
    private static void assertAnillo(Activity activity, Button button, String donde) {
        Context c = activity;
        if (button.getWidth() == 0) {
            button.measure(View.MeasureSpec.makeMeasureSpec(px(c, 390), View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            button.layout(0, 0, button.getMeasuredWidth(), button.getMeasuredHeight());
        }
        String nombre = donde + " «" + button.getText() + "»";
        assertTrue(nombre + " se alcanza con teclado", button.isFocusable());

        // Robolectric no da el foco de ventana: se pasa el estado que pone el teléfono con teclado.
        button.getBackground().setState(HABILITADO);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        Bitmap antes = dibujo(button);
        button.getBackground().setState(CON_FOCO);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS); // el anillo entra con un fundido
        Bitmap foco = dibujo(button);
        assertFalse(nombre + " cambia al enfocar", foco.sameAs(antes));

        int texto = color(c, R.color.v7_texto);
        int superficie = color(c, R.color.v7_superficie);
        int dorado = color(c, R.color.accent);
        // El relleno del botón, 8 dp dentro del borde a media altura: ahí no llega ni el anillo ni la etiqueta.
        int relleno = antes.getPixel(px(c, 8), antes.getHeight() / 2);
        int y = foco.getHeight() / 2;
        int ancho = Math.min(foco.getWidth(), px(c, 10));
        int textoEnAnillo = 0;
        int superficieNueva = 0;
        int doradoEnAnillo = 0;
        for (int x = 0; x < ancho; x++) {
            int pixel = foco.getPixel(x, y);
            textoEnAnillo += pixel == texto ? 1 : 0;
            superficieNueva += pixel == superficie && pixel != antes.getPixel(x, y) ? 1 : 0;
            doradoEnAnillo += pixel == dorado && pixel != antes.getPixel(x, y) ? 1 : 0;
        }
        assertEquals(nombre + " sin dorado en el anillo", 0, doradoEnAnillo);
        // Con relleno de superficie (contorno blanco) la línea interior se confunde con el relleno: basta el anillo.
        if (relleno != superficie) {
            assertTrue(nombre + " línea interior de superficie: " + superficieNueva, superficieNueva >= 2);
        }
        if (relleno != texto) {
            assertTrue(nombre + " anillo del color del texto: " + textoEnAnillo, textoEnAnillo >= 4);
        }
    }

    private static void assertAnilloEnTodosLosBotones(Activity activity, String tema) throws IOException {
        int total = 0;
        for (String layout : layoutsConBotones()) {
            int id = activity.getResources().getIdentifier(layout, "layout", activity.getPackageName());
            assertTrue("falta el layout " + layout, id != 0);
            FrameLayout root = new FrameLayout(activity);
            LayoutInflater.from(activity).inflate(id, root, true);
            for (Button button : botones(root)) {
                assertAnillo(activity, button, tema + " " + layout);
                total++;
            }
        }
        assertTrue("hay botones que revisar", total > 0);
    }

    @Test
    public void elFocoSeVeEnLosBotonesDeLaApp() throws IOException {
        Activity activity = activity();
        assertAnilloEnTodosLosBotones(activity, "claro");
    }

    @Test
    @Config(qualifiers = "+night")
    public void elFocoSeVeEnLosBotonesDeLaAppEnOscuro() throws IOException {
        Activity activity = activity();
        assertAnilloEnTodosLosBotones(activity, "oscuro");
    }

    /** Los botones que la app abre sobre la pantalla (hoja de ayuda y «¿La pelea sigue?») también llevan el anillo. */
    @Test
    public void elFocoSeVeEnLosBotonesDeLosDialogos() {
        Activity activity = activity();
        BottomSheetDialog sheet = ConnectionHelp.show(activity, true);
        ShadowLooper.idleMainLooper();
        assertAnillo(activity, (Button) sheet.findViewById(R.id.help_done), "hoja de ayuda");
        sheet.dismiss();

        AlertDialog dialog = pregunta(activity);
        assertAnillo(activity, dialog.getButton(DialogInterface.BUTTON_POSITIVE), "¿La pelea sigue?");
        assertAnillo(activity, dialog.getButton(DialogInterface.BUTTON_NEGATIVE), "¿La pelea sigue?");
        dialog.dismiss();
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

    /** Como al pulsar Tab con un teclado: la vista sale del modo táctil y puede recibir el foco de teclado. */
    private static void salirDelModoTactil(View view) {
        try {
            // getViewRootImpl y ensureTouchMode son @hide: se llaman por reflexión, como en el sistema.
            Method getRoot = View.class.getDeclaredMethod("getViewRootImpl");
            getRoot.setAccessible(true);
            Object root = getRoot.invoke(view);
            Method ensure = root.getClass().getDeclaredMethod("ensureTouchMode", boolean.class);
            ensure.setAccessible(true);
            ensure.invoke(root, false);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("no se puede salir del modo táctil", e);
        }
    }

    /**
     * El «?» de la cabecera es un TextView con un círculo: con teclado tiene que verse el anillo. Sobre el marino el
     * anillo es blanco (v7_sobre_cabecera) con una línea interior del color de la cabecera; el color del texto
     * (v7_texto) es el mismo marino y no se distinguiría.
     */
    @Test
    public void elFocoSeVeEnElInterrogacionDeLaCabecera() {
        Activity activity = activity();
        LinearLayout screen = screenWithBar(activity);
        TopBar.bind(screen, TopBar.Estado.CONECTADO, "Juez 2");
        activity.setContentView(screen);
        ShadowLooper.idleMainLooper();
        View help = screen.findViewById(R.id.top_help);
        assertTrue("el «?» se alcanza con teclado", help.isFocusable());

        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        Bitmap antes = dibujo(help);
        salirDelModoTactil(help); // como con Tab en un teclado: sin el dedo, la vista puede tomar el foco
        help.requestFocus();
        assertTrue("el «?» recibe el foco", help.isFocused());
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        Bitmap foco = dibujo(help);
        assertFalse("el «?» cambia al enfocar", foco.sameAs(antes));

        int blanco = color(activity, R.color.v7_sobre_cabecera);
        int cabecera = color(activity, R.color.v7_cabecera);
        int y = foco.getHeight() / 2;
        int anilloExterior = 0;
        int lineaInterior = 0;
        for (int x = 0; x < px(activity, 6); x++) {
            int pixel = foco.getPixel(x, y);
            if (x < px(activity, 3)) {
                anilloExterior += pixel == blanco ? 1 : 0;
            } else {
                lineaInterior += pixel == cabecera ? 1 : 0;
            }
        }
        assertTrue("anillo blanco sobre la cabecera: " + anilloExterior, anilloExterior >= 2);
        assertTrue("línea interior del color de la cabecera: " + lineaInterior, lineaInterior >= 2);
    }

    /** Barra: «JUEZ 2» con la letra del sistema al 200 % y a 390 dp, completo y sin encimarse (v7 §4.3, §5.7). */
    @Test
    public void juezSeLeeCompletoConLetraAl200() {
        RuntimeEnvironment.setFontScale(2f);
        Activity activity = activity();
        assertEquals("letra al 200 %", 2f, activity.getResources().getConfiguration().fontScale, 0f);

        LinearLayout screen = screenWithBar(activity);
        TopBar.bind(screen, TopBar.Estado.CONECTADO, "Juez 2");
        layout(screen, 390);
        ViewGroup bar = screen.findViewById(R.id.top_bar);
        TextView brand = (TextView) bar.getChildAt(1);
        TextView judge = bar.findViewById(R.id.top_judge);
        ConnectionChip chip = bar.findViewById(R.id.top_pill);
        View help = bar.findViewById(R.id.top_help);

        assertEquals("JUEZ 2", shown(judge));
        assertEquals("«JUEZ 2» sin puntos suspensivos", 0, judge.getLayout().getEllipsisCount(0));
        assertTrue("«JUEZ 2» entero", judge.getWidth()
                >= judge.getPaint().measureText("JUEZ 2") + judge.getPaddingStart() + judge.getPaddingEnd());
        assertEquals("la marca no se recorta", 0, brand.getLayout().getEllipsisCount(0));
        assertTrue("la marca entera", brand.getWidth()
                >= brand.getPaint().measureText(shown(brand)) + brand.getPaddingStart() + brand.getPaddingEnd());

        assertTrue("marca y «JUEZ 2» no se encimen", brand.getRight() <= judge.getLeft());
        assertTrue("«JUEZ 2» y el estado no se encimen", judge.getRight() <= chip.getLeft());
        assertTrue("el estado y el «?» no se encimen", chip.getRight() <= help.getLeft());
        assertTrue("el «?» cabe en la barra", help.getRight() - px(activity, 8) <= bar.getWidth());
    }

    /** Sin juez la barra no cambia por la letra: el «?» y la marca siguen en su sitio. */
    @Test
    public void conLetraNormalLaBarraNoCambia() {
        Activity activity = activity();
        LinearLayout screen = screenWithBar(activity);
        TopBar.bind(screen, TopBar.Estado.CONECTADO, "Juez 2");
        layout(screen, 390);
        ViewGroup bar = screen.findViewById(R.id.top_bar);
        TextView judge = bar.findViewById(R.id.top_judge);
        assertEquals("sin recorte a letra normal", 0, judge.getLayout().getEllipsisCount(0));
        assertEquals("«JUEZ 2» a letra normal, 13 sp", 13f * activity.getResources().getDisplayMetrics().scaledDensity,
                judge.getTextSize(), 0.5f);
    }

    @Test
    public void capturas() throws IOException {
        String dir = System.getenv("SIGEBOX_SCREENSHOTS");
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", dir != null && !dir.isEmpty());
        new File(dir).mkdirs();
        for (String tema : new String[] {"claro", "oscuro"}) {
            RuntimeEnvironment.setQualifiers(tema.equals("oscuro") ? "+night" : "+notnight");
            for (float escala : new float[] {1f, 2f}) {
                RuntimeEnvironment.setFontScale(escala);
                Activity activity = activity();
                LinearLayout screen = screenWithBar(activity);
                screen.setBackgroundColor(color(activity, R.color.v7_fondo));
                TopBar.bind(screen, TopBar.Estado.CONECTADO, "Juez 2");
                layout(screen, 390);
                guarda(dir, "AND-058-barra-" + tema + "-" + (int) escala + "x", screen);
            }
            RuntimeEnvironment.setFontScale(1f);
        }
    }

    /** Capturas del foco (claro y oscuro): el rojo, el marino, el de contorno y el «?» de la cabecera. */
    @Test
    public void capturasDelFoco() throws IOException {
        String dir = System.getenv("SIGEBOX_SCREENSHOTS");
        assumeTrue("solo con SIGEBOX_SCREENSHOTS", dir != null && !dir.isEmpty());
        new File(dir).mkdirs();
        String[][] botones = {
            {"activity_join", "Escanear QR", "rojo"},
            {"activity_join", "Unirme", "marino"},
            {"activity_waiting", "Cancelar", "contorno"},
        };
        for (String tema : new String[] {"claro", "oscuro"}) {
            RuntimeEnvironment.setQualifiers(tema.equals("oscuro") ? "+night" : "+notnight");
            Activity activity = activity();
            for (String[] boton : botones) {
                int id = activity.getResources().getIdentifier(boton[0], "layout", activity.getPackageName());
                FrameLayout root = new FrameLayout(activity);
                LayoutInflater.from(activity).inflate(id, root, true);
                Button button = null;
                for (Button b : botones(root)) {
                    if (b.getText().toString().equals(boton[1])) {
                        button = b;
                    }
                }
                assertNotNull("falta «" + boton[1] + "»", button);
                medir(activity, button);
                button.getBackground().setState(HABILITADO);
                ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
                button.getBackground().setState(CON_FOCO);
                ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
                guarda(dir, "AND-058-foco-" + boton[2] + "-" + tema, button);
            }
            LinearLayout screen = screenWithBar(activity);
            screen.setBackgroundColor(color(activity, R.color.v7_fondo));
            TopBar.bind(screen, TopBar.Estado.CONECTADO, "Juez 2");
            activity.setContentView(screen);
            ShadowLooper.idleMainLooper();
            View help = screen.findViewById(R.id.top_help);
            salirDelModoTactil(help);
            help.requestFocus();
            ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
            guarda(dir, "AND-058-foco-interrogacion-cabecera-" + tema, screen);
        }
        RuntimeEnvironment.setQualifiers("w390dp-h844dp-port-xhdpi");
    }

    private static void medir(Activity activity, Button button) {
        button.measure(View.MeasureSpec.makeMeasureSpec(px(activity, 390), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        button.layout(0, 0, button.getMeasuredWidth(), button.getMeasuredHeight());
    }

    private static void guarda(String dir, String name, View view) throws IOException {
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            dibujo(view).compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
