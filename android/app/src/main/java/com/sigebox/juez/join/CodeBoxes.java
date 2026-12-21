package com.sigebox.juez.join;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.inputmethod.InputMethodManager;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;
import com.sigebox.juez.R;
import java.util.List;

/**
 * AND-037 y AND-047 (spec 013, docs/design/v7.md §5.8): el código de lugar en 6 casillas de un dígito.
 *
 * <p>Es un solo campo de texto que se dibuja como 6 casillas de 44 × 56 dp (o más anchas si hay lugar), separadas
 * 8 dp, radio 12 dp y borde de 2 dp {@code campo}; la casilla llena o la que espera el siguiente dígito llevan borde
 * {@code marino}. Así el texto sigue siendo los 6 dígitos de siempre (la unión no cambia) y el teclado, pegar y el
 * autollenado del QR funcionan como en un campo normal:
 * <ul>
 *   <li>el cursor siempre va al final: escribir un dígito pasa a la siguiente casilla y borrar en una casilla vacía
 *       regresa a la anterior y la vacía;</li>
 *   <li>pegar 6 dígitos (con guion o espacio) llena las 6, aunque ya hubiera algo escrito;</li>
 *   <li>solo acepta dígitos y a lo más 6;</li>
 *   <li>TalkBack recorre las 6 casillas, cada una «Dígito N de 6» con su dígito o «vacía».</li>
 * </ul>
 */
public class CodeBoxes extends AppCompatEditText {

    public static final int BOXES = JoinRequest.CODE_LENGTH;

    private static final float BOX_MIN_WIDTH_DP = 44;
    private static final float BOX_HEIGHT_DP = 56;
    private static final float GAP_DP = 8;
    private static final float RADIUS_DP = 12;
    private static final float STROKE_DP = 2;
    private static final float DIGIT_SP = 28;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint caret = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Boxes a11y;

    public CodeBoxes(@NonNull Context context) {
        this(context, null);
    }

    public CodeBoxes(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setInputType(InputType.TYPE_CLASS_NUMBER);
        // Primero se quitan guion y espacios y luego se corta a 6: «123-456» pegado deja los seis dígitos.
        setFilters(new InputFilter[] {CodeBoxes::onlyDigits, new InputFilter.LengthFilter(BOXES)});
        setMaxLines(1);
        setGravity(Gravity.CENTER);
        setBackground(null);
        setPadding(0, 0, 0, 0);
        setTypeface(ResourcesCompat.getFont(context, R.font.montserrat_extrabold));
        setTextSize(TypedValue.COMPLEX_UNIT_SP, DIGIT_SP);
        setFontFeatureSettings("tnum");
        setTextColor(ContextCompat.getColor(context, R.color.v7_texto));
        setLongClickable(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // El texto no se dibuja como texto: las asas de selección no tendrían dónde apuntar.
            setTextSelectHandle(new ColorDrawable(Color.TRANSPARENT));
            setTextSelectHandleLeft(new ColorDrawable(Color.TRANSPARENT));
            setTextSelectHandleRight(new ColorDrawable(Color.TRANSPARENT));
        }
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(STROKE_DP));
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(ContextCompat.getColor(context, R.color.v7_superficie));
        caret.setColor(ContextCompat.getColor(context, R.color.v7_texto));
        a11y = new Boxes();
        ViewCompat.setAccessibilityDelegate(this, a11y);
    }

    private static CharSequence onlyDigits(CharSequence source, int start, int end, android.text.Spanned dest,
            int dstart, int dend) {
        StringBuilder digits = new StringBuilder();
        for (int i = start; i < end; i++) {
            char c = source.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        return digits.length() == end - start ? null : digits;
    }

    /** La casilla que recibe el siguiente dígito (la última si ya están las 6). */
    int focusedBox() {
        return Math.min(length(), BOXES - 1);
    }

    /** El dígito de la casilla {@code i}, o "" si está vacía. */
    String digitAt(int i) {
        CharSequence s = getText();
        return s != null && i < s.length() ? String.valueOf(s.charAt(i)) : "";
    }

    @Override
    protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        int end = length();
        boolean all = selStart == 0 && selEnd == end;
        // El cursor no va en medio: solo al final, o todo seleccionado (para pegar encima o borrar todo).
        if (!all && (selStart != end || selEnd != end) && getText() != null) {
            setSelection(end);
        }
    }

    @Override
    public boolean onTextContextMenuItem(int id) {
        if (id == android.R.id.paste || id == android.R.id.pasteAsPlainText) {
            String digits = clipboardDigits();
            if (digits.length() == BOXES) {
                setText(digits); // pegar el código completo llena las 6 casillas de una vez
                setSelection(length());
                return true;
            }
        }
        return super.onTextContextMenuItem(id);
    }

    private String clipboardDigits() {
        ClipboardManager clipboard = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            return "";
        }
        CharSequence text = clip.getItemAt(0).coerceToText(getContext());
        StringBuilder digits = new StringBuilder();
        for (int i = 0; text != null && i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        return digits.toString();
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int before, int after) {
        super.onTextChanged(text, start, before, after);
        if (a11y != null) {
            a11y.invalidateRoot();
        }
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, @Nullable Rect previous) {
        super.onFocusChanged(focused, direction, previous);
        if (a11y != null) {
            a11y.onFocusChanged(focused, direction, previous);
        }
    }

    @Override
    protected boolean dispatchHoverEvent(MotionEvent event) {
        return a11y.dispatchHoverEvent(event) || super.dispatchHoverEvent(event);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int minWidth = Math.round(BOXES * dp(BOX_MIN_WIDTH_DP) + (BOXES - 1) * dp(GAP_DP));
        int width = resolveSize(minWidth, widthMeasureSpec);
        Paint.FontMetrics fm = getPaint().getFontMetrics();
        // Con el texto del sistema al 200 % la casilla crece para que el dígito no se corte.
        int height = Math.round(Math.max(dp(BOX_HEIGHT_DP), fm.descent - fm.ascent + dp(16)));
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    private float boxWidth() {
        return Math.max(1f, (getWidth() - (BOXES - 1) * dp(GAP_DP)) / BOXES);
    }

    private void boxRect(int i, RectF out) {
        float w = boxWidth();
        float half = dp(STROKE_DP) / 2;
        float left = i * (w + dp(GAP_DP));
        out.set(left + half, half, left + w - half, getHeight() - half);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        // No se dibuja el campo de texto: solo las 6 casillas con su dígito. TextView ya movió el lienzo según su
        // desplazamiento interno (cursor a la vista); las casillas no se desplazan.
        canvas.save();
        canvas.translate(getScrollX(), getScrollY());
        Context ctx = getContext();
        int border = ContextCompat.getColor(ctx, R.color.v7_campo);
        // marino en claro; en oscuro el texto claro, que sí se ve sobre la superficie oscura
        int active = ContextCompat.getColor(ctx, R.color.v7_texto);
        Paint text = getPaint();
        text.setColor(getCurrentTextColor());
        text.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = text.getFontMetrics();
        int filled = length();
        float radius = dp(RADIUS_DP);
        for (int i = 0; i < BOXES; i++) {
            boxRect(i, box);
            boolean current = isFocused() && i == focusedBox() && filled < BOXES;
            stroke.setColor(i < filled || current ? active : border);
            canvas.drawRoundRect(box, radius, radius, fill);
            canvas.drawRoundRect(box, radius, radius, stroke);
            if (i < filled) {
                float baseline = box.centerY() - (fm.ascent + fm.descent) / 2;
                canvas.drawText(digitAt(i), box.centerX(), baseline, text);
            } else if (current) {
                // Cursor fijo (sin parpadeo): marca la casilla que recibe el siguiente dígito.
                float h = Math.min(box.height() * 0.45f, dp(26));
                canvas.drawRect(box.centerX() - dp(1), box.centerY() - h / 2, box.centerX() + dp(1),
                        box.centerY() + h / 2, caret);
            }
        }
        canvas.restore();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    /** Etiqueta de accesibilidad de la casilla {@code i}: «Dígito N de 6». */
    String boxDescription(int i) {
        return getContext().getString(R.string.join_v7_digito, i + 1, BOXES);
    }

    /** Las 6 casillas como nodos de TalkBack; tocar una lleva el foco al código y abre el teclado. */
    private final class Boxes extends ExploreByTouchHelper {

        private final RectF hit = new RectF();

        Boxes() {
            super(CodeBoxes.this);
        }

        @Override
        protected int getVirtualViewAt(float x, float y) {
            for (int i = 0; i < BOXES; i++) {
                boxRect(i, hit);
                if (hit.contains(x, y)) {
                    return i;
                }
            }
            return INVALID_ID;
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int i = 0; i < BOXES; i++) {
                ids.add(i);
            }
        }

        @Override
        protected void onPopulateNodeForVirtualView(int id, @NonNull AccessibilityNodeInfoCompat node) {
            boxRect(id, hit);
            Rect bounds = new Rect();
            hit.roundOut(bounds);
            if (bounds.isEmpty()) {
                bounds.set(0, 0, 1, 1); // aún sin medir: ExploreByTouchHelper no acepta un rectángulo vacío
            }
            node.setBoundsInParent(bounds);
            node.setContentDescription(boxDescription(id));
            String digit = digitAt(id);
            node.setStateDescription(digit.isEmpty() ? getContext().getString(R.string.join_v7_digito_vacio) : digit);
            node.setClassName(android.widget.EditText.class.getName());
            node.setClickable(true);
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
        }

        @Override
        protected boolean onPerformActionForVirtualView(int id, int action, @Nullable Bundle arguments) {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK) {
                return false;
            }
            requestFocus();
            InputMethodManager ime = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (ime != null) {
                ime.showSoftInput(CodeBoxes.this, InputMethodManager.SHOW_IMPLICIT);
            }
            return true;
        }
    }
}
