package com.sigebox.juez.help;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.LineHeightSpan;
import android.text.style.MetricAffectingSpan;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.net.JudgeRuntime;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hoja "Recuperar la conexión" que abren el "?" de la barra y "Cómo reconectar" (v7.md §8.4, receta 33;
 * {@code docs/design/guia-conexion.md}): bloque con el estado y la IP a la que intenta conectarse, pasos numerados
 * del teléfono y después los de la central, y "Listo" fijo al pie. Todo sale de {@code strings_help.xml}; no usa
 * internet.
 */
public final class ConnectionHelp {
    private static final Function<Context, String> SAVED_HOST = context -> {
        SessionEntity session = JudgeRuntime.get(context).database().sessionDao().load();
        return session == null || session.host.isEmpty() ? null : session.host;
    };
    private static final Executor BACKGROUND = Executors.newSingleThreadExecutor();
    /** {@code N. Título. Cuerpo}: el título acaba en el primer punto seguido de espacio. */
    private static final Pattern STEP = Pattern.compile("^(\\d+)\\.\\s+(.+?\\.)\\s+(.+)$", Pattern.DOTALL);

    /** De dónde sale la IP guardada; Room no se lee en el hilo principal. Las pruebas lo reemplazan. */
    static Function<Context, String> hostSource = SAVED_HOST;
    static Executor executor = BACKGROUND;

    private ConnectionHelp() {
    }

    static void reset() {
        hostSource = SAVED_HOST;
        executor = BACKGROUND;
    }

    public static BottomSheetDialog show(Context context, boolean connected) {
        var dialog = new BottomSheetDialog(context);
        var view = LayoutInflater.from(context).inflate(R.layout.dialog_help, null, false);
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.help_title), true);
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.help_phone_heading), true);
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.help_central_heading), true);
        String state = context.getString(R.string.help_state,
                context.getString(connected ? R.string.status_connected : R.string.status_disconnected));
        ((TextView) view.findViewById(R.id.help_state)).setText(state);
        // v7 §5.7: ícono y color juntos, como en la cabecera.
        view.findViewById(R.id.help_dot).setBackgroundTintList(
                tint(context, connected ? R.color.v7_verde_suave : R.color.v7_gris_suave));
        ImageView icon = view.findViewById(R.id.help_state_icon);
        icon.setImageResource(connected ? R.drawable.ic_wifi : R.drawable.ic_wifi_off);
        icon.setImageTintList(tint(context, connected ? R.color.v7_verde : R.color.v7_gris));
        View status = view.findViewById(R.id.help_status);
        ViewCompat.setScreenReaderFocusable(status, true);
        TextView host = view.findViewById(R.id.help_host);
        host.setText(R.string.help_host_none);
        status.setContentDescription(state + ". " + host.getText());
        bindSteps(view.findViewById(R.id.help_phone_steps));
        bindSteps(view.findViewById(R.id.help_central_steps));
        view.findViewById(R.id.help_done).setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(view);
        View container = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (container != null) {
            // La hoja conserva sus esquinas redondas de arriba; solo toma la superficie v7.
            ViewCompat.setBackgroundTintList(container, tint(context, R.color.v7_superficie));
        }
        // Se abre entera: sin estado intermedio, "Listo" nunca queda bajo el borde de la pantalla.
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.show();
        Context app = context.getApplicationContext();
        executor.execute(() -> {
            String ip = hostSource.apply(app);
            host.post(() -> {
                host.setText(ip == null
                        ? context.getString(R.string.help_host_none)
                        : context.getString(R.string.help_host, ip));
                status.setContentDescription(state + ". " + host.getText());
            });
        });
        return dialog;
    }

    private static ColorStateList tint(Context context, int color) {
        return ColorStateList.valueOf(ContextCompat.getColor(context, color));
    }

    /** Un paso de la guía: número, título corto y explicación. */
    static final class Step {
        final int number;
        final String title;
        final String body;

        Step(int number, String title, String body) {
            this.number = number;
            this.title = title;
            this.body = body;
        }
    }

    /** Los pasos de una sección de {@code strings_help.xml} ({@code N. <b>Título.</b> Cuerpo}). */
    static List<Step> steps(CharSequence section) {
        List<Step> steps = new ArrayList<>();
        for (String paragraph : section.toString().split("\n\n")) {
            Matcher m = STEP.matcher(paragraph.trim());
            if (m.matches()) {
                steps.add(new Step(Integer.parseInt(m.group(1)), m.group(2), m.group(3)));
            }
        }
        return steps;
    }

    /**
     * Da formato a los pasos de una sección sin sacarlos de su {@code TextView}: el número en la sangría, el
     * título en su propia línea y el cuerpo debajo, con 16 dp entre pasos. TalkBack lee "Paso N" antes de cada uno.
     */
    private static void bindSteps(TextView view) {
        Context ctx = view.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;
        TextPaint numeral = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        numeral.setTypeface(ResourcesCompat.getFont(ctx, R.font.montserrat_extrabold));
        numeral.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 22,
                ctx.getResources().getDisplayMetrics()));
        numeral.setColor(ContextCompat.getColor(ctx, R.color.v7_texto));
        // 32 dp de sangría; con el texto del sistema muy grande crece para que el número no toque el título.
        int indent = Math.max(Math.round(32 * density), Math.round(numeral.measureText("0") + 12 * density));
        Typeface extrabold = ResourcesCompat.getFont(ctx, R.font.montserrat_extrabold);
        int ink = ContextCompat.getColor(ctx, R.color.v7_texto);

        SpannableStringBuilder text = new SpannableStringBuilder();
        StringBuilder spoken = new StringBuilder();
        for (Step step : steps(view.getText())) {
            if (text.length() > 0) {
                int gap = text.length();
                text.append("\n");
                text.setSpan(new Gap(Math.round(16 * density)), gap, text.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                spoken.append("\n");
            }
            int start = text.length();
            text.append(step.title);
            text.setSpan(new Font(extrabold), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new ForegroundColorSpan(ink), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.append("\n").append(step.body).append("\n");
            text.setSpan(new NumberSpan(step.number, indent, numeral), start, text.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            spoken.append(ctx.getString(R.string.help_step_a11y, step.number, step.title, step.body));
        }
        if (text.length() > 0) {
            text.delete(text.length() - 1, text.length());
            view.setText(text);
            view.setContentDescription(spoken);
        }
    }

    /** Número del paso, dibujado en la sangría colgante sobre la línea base del título. */
    static final class NumberSpan implements LeadingMarginSpan {
        final int number;
        private final int indent;
        private final TextPaint paint;

        NumberSpan(int number, int indent, TextPaint paint) {
            this.number = number;
            this.indent = indent;
            this.paint = paint;
        }

        @Override
        public int getLeadingMargin(boolean first) {
            return indent;
        }

        @Override
        public void drawLeadingMargin(Canvas canvas, Paint p, int x, int dir, int top, int baseline, int bottom,
                CharSequence text, int start, int end, boolean first, Layout layout) {
            if (((Spanned) text).getSpanStart(this) != start) {
                return;
            }
            String label = String.valueOf(number);
            canvas.drawText(label, dir < 0 ? x - paint.measureText(label) : x, baseline, paint);
        }
    }

    /** Tipografía de un tramo ({@code TypefaceSpan} con fuente propia pide API 28; la app parte de la 26). */
    private static final class Font extends MetricAffectingSpan {
        private final Typeface typeface;

        Font(Typeface typeface) {
            this.typeface = typeface;
        }

        @Override
        public void updateMeasureState(TextPaint paint) {
            paint.setTypeface(typeface);
        }

        @Override
        public void updateDrawState(TextPaint paint) {
            paint.setTypeface(typeface);
        }
    }

    /** Línea vacía de alto fijo: el aire entre dos pasos. */
    private static final class Gap implements LineHeightSpan {
        private final int height;

        Gap(int height) {
            this.height = height;
        }

        @Override
        public void chooseHeight(CharSequence text, int start, int end, int spanstartv, int lineHeight,
                Paint.FontMetricsInt fm) {
            fm.top = -height;
            fm.ascent = -height;
            fm.descent = 0;
            fm.bottom = 0;
        }
    }
}
