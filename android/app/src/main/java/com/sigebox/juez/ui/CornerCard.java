package com.sigebox.juez.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.sigebox.juez.R;

import java.util.function.IntConsumer;

/**
 * Une una {@code view_corner_card} con su esquina (DESIGN.md v3 §5.1–5.2): píldora en el color de la esquina, nombre
 * del boxeador, número en su color numeral, − en {@code surface_2} y + en el color de la esquina. − y + se aplanan al
 * presionarlos con la curva estándar ({@code motion_curve}) y cambian a un fondo presionado (AND-039).
 */
public final class CornerCard {
    /** Duración del aplanado; con movimiento reducido (escala 0) ValueAnimator salta al final. */
    private static final long PRESS_MS = 150;

    private final View root;
    private final boolean red;
    private final TextView value;
    private final TextView name;
    private final MaterialButton minus;
    private final MaterialButton plus;
    private final TextView label;
    private final boolean arena;
    /** v7 (AND-049, docs/design/v7.md §5.13): la tarjeta de Puntuar lleva el tag "v7". */
    private final boolean v7;
    private final int valueColor;

    /** @param onAdjust recibe −1 o +1 */
    public CornerCard(View root, boolean red, IntConsumer onAdjust) {
        this.root = root;
        this.red = red;
        this.value = root.findViewById(R.id.corner_value);
        this.name = root.findViewById(R.id.corner_name);
        this.minus = root.findViewById(R.id.corner_minus);
        this.plus = root.findViewById(R.id.corner_plus);
        var ctx = root.getContext();
        this.label = root.findViewById(R.id.corner_label);
        label.setText(red ? R.string.corner_red : R.string.corner_blue);
        label.setBackgroundResource(red ? R.drawable.pill_red : R.drawable.pill_blue);
        int onCorner = ContextCompat.getColor(ctx, red ? R.color.on_red : R.color.on_blue);
        label.setTextColor(onCorner);
        plus.setBackgroundTintList(ContextCompat.getColorStateList(ctx,
                red ? R.color.corner_plus_red_bg : R.color.corner_plus_blue_bg));
        plus.setIconTint(ContextCompat.getColorStateList(ctx,
                red ? R.color.corner_plus_red_icon : R.color.corner_plus_blue_icon));
        // v6: en la fila de arena (tag "arena") el número usa el tono claro de su esquina, que pasa AA sobre negro.
        arena = "arena".equals(root.getTag());
        int initialValueColor = ContextCompat.getColor(ctx, arena
                ? (red ? R.color.arena_red : R.color.arena_blue)
                : (red ? R.color.red_numeral : R.color.blue_numeral));
        if (arena) {
            // El rojo/azul del tema claro no llega a 3:1 sobre arena_2: el "+" toma el tono claro e ícono oscuro.
            plus.setStrokeWidth(0);
            plus.setBackgroundTintList(ContextCompat.getColorStateList(ctx,
                    red ? R.color.corner_plus_arena_red_bg : R.color.corner_plus_arena_blue_bg));
            plus.setIconTint(ContextCompat.getColorStateList(ctx, R.color.corner_plus_arena_icon));
        }
        v7 = "v7".equals(root.getTag());
        if (v7) {
            paintV7(ctx);
            valueColor = ContextCompat.getColor(ctx, red ? R.color.v7_rojo_esquina : R.color.v7_azul_esquina);
        } else {
            valueColor = initialValueColor;
        }
        value.setTextColor(valueColor);
        float rest = v7 ? minus.getCornerRadius()
                : root.getResources().getDimension(R.dimen.round_button) / 2f;
        float pressed = v7 ? rest / 2f : root.getResources().getDimension(R.dimen.round_button_pressed_radius);
        flattenOnPress(minus, rest, pressed);
        flattenOnPress(plus, rest, pressed);
        minus.setOnClickListener(v -> tap(v, onAdjust, -1));
        plus.setOnClickListener(v -> tap(v, onAdjust, 1));
    }

    /**
     * v7 §5.13: etiqueta «ROJA»/«AZUL», cifra y nombre en el color de la esquina, sobre su superficie suave; − sobre
     * {@code v7_superficie} con el signo en el color de la esquina; + en el color de acción con el signo en
     * {@code v7_sobre}.
     */
    private void paintV7(android.content.Context ctx) {
        int corner = ContextCompat.getColor(ctx, red ? R.color.v7_rojo_esquina : R.color.v7_azul_esquina);
        label.setBackground(null);
        label.setTextColor(corner);
        name.setTextColor(corner);
        minus.setStrokeWidth(0);
        plus.setStrokeWidth(0);
        minus.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(ctx, R.color.v7_superficie)));
        minus.setIconTint(android.content.res.ColorStateList.valueOf(corner));
        plus.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(ctx, red ? R.color.v7_rojo_accion : R.color.v7_azul_accion)));
        plus.setIconTint(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.v7_sobre)));
    }

    /** Nombre del boxeador ({@code redCorner} / {@code blueCorner}); vacío hasta que la central lo manda. */
    public void setName(String boxer) {
        name.setText(boxer == null ? "" : boxer);
        // AND-031: sin boxeador (o si el nombre es la misma etiqueta "Roja"/"Azul") no se repite la píldora.
        boolean shown = boxer != null && !boxer.trim().isEmpty()
                && !boxer.trim().equalsIgnoreCase(label.getText().toString().trim());
        name.setVisibility(shown ? View.VISIBLE : View.GONE);
    }

    /** Muestra {@code v} ("—" si es null) y habilita − y + según los límites 0–10. */
    public void bind(Integer v, boolean enabled) {
        value.setText(v == null ? root.getContext().getString(R.string.score_empty) : String.valueOf(v));
        // v6: sobre arena el "—" sin calificar va apagado; el color de la esquina queda para el número.
        if (arena) {
            value.setTextColor(v == null ? ContextCompat.getColor(root.getContext(), R.color.arena_line) : valueColor);
        }
        minus.setEnabled(enabled && v != null && v > 0);
        plus.setEnabled(enabled && (v == null || v < 10));
        minus.setAlpha(minus.isEnabled() ? 1f : 0.38f);
        plus.setAlpha(plus.isEnabled() ? 1f : 0.38f);
        var ctx = root.getContext();
        var corner = ctx.getString(red ? R.string.corner_red_lower : R.string.corner_blue_lower);
        var shown = v == null ? ctx.getString(R.string.score_empty_a11y) : String.valueOf(v);
        minus.setContentDescription(ctx.getString(R.string.score_minus_a11y, corner, shown));
        plus.setContentDescription(ctx.getString(R.string.score_plus_a11y, corner, shown));
    }

    /** Opacidad de toda la tarjeta (50 % esperando round). */
    public void setDimmed(boolean dimmed) {
        root.animate().alpha(dimmed ? 0.5f : 1f).setDuration(200).start();
    }

    @SuppressLint("ClickableViewAccessibility") // el clic sigue en setOnClickListener; esto solo anima la forma
    private static void flattenOnPress(MaterialButton button, float rest, float pressed) {
        button.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN && v.isEnabled()) {
                animateCorners(button, rest, pressed);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                animateCorners(button, pressed, rest);
            }
            return false;
        });
    }

    /** Curva del aplanado: la estándar del sistema de movimiento, sin rebote. */
    static android.view.animation.Interpolator pressInterpolator(android.content.Context ctx) {
        return AnimationUtils.loadInterpolator(ctx, R.anim.motion_curve);
    }

    private static void animateCorners(MaterialButton button, float from, float to) {
        ValueAnimator animator = ValueAnimator.ofFloat(from, to);
        animator.setDuration(PRESS_MS);
        animator.setInterpolator(pressInterpolator(button.getContext()));
        animator.addUpdateListener(a -> button.setShapeAppearanceModel(
                ShapeAppearanceModel.builder().setAllCornerSizes((float) a.getAnimatedValue()).build()));
        animator.start();
    }

    private static void tap(View v, IntConsumer onAdjust, int delta) {
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        onAdjust.accept(delta);
    }
}
