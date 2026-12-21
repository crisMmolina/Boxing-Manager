package com.sigebox.juez.join;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * AND-047 (spec 013, docs/design/v7.md §5.8): el código en 6 casillas de un dígito. Avanza al escribir, retrocede al
 * borrar en una casilla vacía, pegar 6 dígitos llena las 6, solo acepta dígitos y cada casilla se anuncia
 * «Dígito N de 6».
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class CodeBoxesTest {

    private Activity activity;
    private CodeBoxes boxes;
    private InputConnection keyboard;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(com.sigebox.juez.R.style.Theme_Sigebox);
        boxes = new CodeBoxes(activity);
        FrameLayout root = new FrameLayout(activity);
        root.addView(boxes, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT));
        activity.setContentView(root);
        boxes.requestFocus();
        keyboard = boxes.onCreateInputConnection(new EditorInfo());
    }

    private void type(String keys) {
        for (char c : keys.toCharArray()) {
            keyboard.commitText(String.valueOf(c), 1);
        }
    }

    /** Borrar del teclado en pantalla (lo que manda el IME). */
    private void backspace() {
        keyboard.deleteSurroundingText(1, 0);
    }

    /** Borrar con la tecla ⌫ de un teclado físico. */
    private void backspaceKey() {
        boxes.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL));
        boxes.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL));
    }

    private String boxesText() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < CodeBoxes.BOXES; i++) {
            out.append('[').append(boxes.digitAt(i)).append(']');
        }
        return out.toString();
    }

    @Test
    public void escribirUnDigitoAvanzaALaSiguienteCasilla() {
        assertEquals(0, boxes.focusedBox());
        type("4");
        assertEquals(1, boxes.focusedBox());
        type("81");
        assertEquals("«4», «8», «1» deja el foco en la casilla 4", 3, boxes.focusedBox());
        assertEquals("[4][8][1][][][]", boxesText());
        assertEquals("481", boxes.getText().toString());
    }

    @Test
    public void borrarEnCasillaVaciaRegresaALaAnterior() {
        type("481");
        assertEquals("", boxes.digitAt(3));

        backspace();

        assertEquals("regresa a la casilla 3 y la vacía", 2, boxes.focusedBox());
        assertEquals("[4][8][][][][]", boxesText());
        backspaceKey();
        assertEquals("[4][][][][][]", boxesText());
        backspaceKey();
        assertEquals(0, boxes.focusedBox());
        backspaceKey();
        assertEquals("en la primera no hay a dónde regresar", 0, boxes.focusedBox());
        assertEquals("", boxes.getText().toString());
    }

    @Test
    public void tocarUnaCasillaNoDejaElCursorEnMedio() {
        type("481");
        boxes.setSelection(1);
        assertEquals(3, boxes.getSelectionStart());
        assertEquals(3, boxes.focusedBox());
    }

    @Test
    public void pegarSeisDigitosLlenaLasSeisCasillas() {
        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("código", "482-913"));

        boxes.onTextContextMenuItem(android.R.id.paste);

        assertEquals("[4][8][2][9][1][3]", boxesText());
        assertEquals("482913", boxes.getText().toString());
        assertEquals("la última casilla queda activa", 5, boxes.focusedBox());

        type("77");
        clipboard.setPrimaryClip(ClipData.newPlainText("código", "105 726"));
        boxes.onTextContextMenuItem(android.R.id.paste);
        assertEquals("pegar sobre un código escrito lo reemplaza completo", "105726", boxes.getText().toString());
    }

    @Test
    public void soloAceptaDigitos() {
        type("4a8-");
        assertEquals("[4][8][][][][]", boxesText());
        boxes.setText("12x4567");
        assertEquals("solo dígitos y a lo más 6", "124567", boxes.getText().toString());
    }

    @Test
    public void cadaCasillaSeAnunciaDigitoNDeSeis() {
        boxes.layout(0, 0, 1050, 168);
        type("48");
        AccessibilityNodeProvider provider = boxes.getAccessibilityNodeProvider();
        assertNotNull("las casillas son nodos de accesibilidad", provider);
        for (int i = 0; i < CodeBoxes.BOXES; i++) {
            AccessibilityNodeInfo node = provider.createAccessibilityNodeInfo(i);
            assertEquals("Dígito " + (i + 1) + " de 6", node.getContentDescription().toString());
        }
        assertEquals("4", provider.createAccessibilityNodeInfo(0).getStateDescription().toString());
        assertEquals("vacía", provider.createAccessibilityNodeInfo(2).getStateDescription().toString());
        assertTrue(provider.createAccessibilityNodeInfo(5).isClickable());
    }
}
