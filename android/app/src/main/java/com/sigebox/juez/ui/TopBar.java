package com.sigebox.juez.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import com.sigebox.juez.R;
import com.sigebox.juez.help.ConnectionHelp;

/**
 * Barra superior v7 (docs/design/v7.md §4.3 y §5.7): cabecera marino con el logo y «BOX JUEZ»; unido, «JUEZ N», el
 * estado de conexión como ícono sin texto (verde conectado, ámbar esperando, gris sin conexión) y el «?» de ayuda,
 * siempre visible y destacado mientras no hay conexión.
 */
public final class TopBar {

    /** Estado de conexión que muestra la barra (v7 §5.7). */
    public enum Estado {
        /** Wi-Fi, verde sobre verde suave. */
        CONECTADO(R.drawable.ic_wifi, R.color.v7_verde, R.color.v7_verde_suave, R.string.a11y_connected),
        /** Reloj, ámbar sobre ámbar suave: unido a la central, esperando la aprobación. */
        ESPERANDO(R.drawable.ic_clock, R.color.v7_ambar, R.color.v7_ambar_suave, R.string.status_waiting_approval),
        /** Wi-Fi tachado, gris sobre gris suave. */
        SIN_CONEXION(R.drawable.ic_wifi_off, R.color.v7_gris, R.color.v7_gris_suave, R.string.a11y_disconnected);

        final int icon;
        final int color;
        final int soft;
        final int a11y;

        Estado(int icon, int color, int soft, int a11y) {
            this.icon = icon;
            this.color = color;
            this.soft = soft;
            this.a11y = a11y;
        }
    }

    private TopBar() {
    }

    public static void bind(View screen, boolean connected, String text) {
        bind(screen, connected ? Estado.CONECTADO : Estado.SIN_CONEXION, text);
    }

    public static void bind(View screen, Estado estado, String text) {
        var ctx = screen.getContext();
        boolean connected = estado != Estado.SIN_CONEXION;
        ConnectionChip chip = screen.findViewById(R.id.top_pill);
        chip.setConnected(connected);
        chip.setOnHelpListener(v -> ConnectionHelp.show(v.getContext(), false));
        renderChip(chip, estado);
        // El ícono ya dice el estado: «JUEZ N» solo se muestra cuando aporta algo.
        TextView judge = screen.findViewById(R.id.top_judge);
        boolean repeatsState = text.equals(ctx.getString(R.string.status_connected))
                || text.equals(ctx.getString(R.string.status_disconnected));
        judge.setText(text);
        judge.setVisibility(repeatsState ? View.GONE : View.VISIBLE);
        chip.setContentDescription(text + ", " + ctx.getString(estado.a11y));
        bindHelp((ViewGroup) chip.getParent(), connected);
    }

    /** v7 §5.7: círculo de 32 dp con el color suave del estado y el ícono de 16 dp, sin texto. */
    private static void renderChip(ConnectionChip chip, Estado estado) {
        Context ctx = chip.getContext();
        chip.setPaddingRelative(0, 0, 0, 0);
        chip.setGravity(Gravity.CENTER);
        chip.dot().setVisibility(View.GONE);
        chip.text().setVisibility(View.GONE);
        chip.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, estado.soft)));
        ImageView icon = chip.findViewById(R.id.top_conn_icon);
        if (icon == null) {
            int size = dp(ctx, 16);
            icon = new ImageView(ctx);
            icon.setId(R.id.top_conn_icon);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            chip.addView(icon, new LinearLayout.LayoutParams(size, size));
        }
        icon.setVisibility(View.VISIBLE);
        icon.setImageResource(estado.icon);
        icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, estado.color)));
    }

    private static void bindHelp(ViewGroup bar, boolean connected) {
        TextView help = bar.findViewById(R.id.top_help);
        if (help == null) {
            help = createHelp(bar.getContext());
            bar.addView(help);
        }
        Context ctx = help.getContext();
        help.setSelected(!connected);
        // Círculo de 32 dp, como el del estado, dentro del área táctil de 48 dp.
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        int stroke = dp(ctx, 2);
        if (connected) {
            circle.setStroke(stroke, ContextCompat.getColor(ctx, R.color.v7_sobre_cabecera_2));
            help.setTextColor(ContextCompat.getColor(ctx, R.color.on_bar));
        } else {
            // Sin conexión se destaca: relleno claro con el signo oscuro.
            circle.setColor(ContextCompat.getColor(ctx, R.color.v7_sobre_cabecera));
            help.setTextColor(ContextCompat.getColor(ctx, R.color.bar));
        }
        help.setBackground(new InsetDrawable(circle, dp(ctx, 8)));
        help.setOnClickListener(v -> ConnectionHelp.show(v.getContext(), connected));
    }

    private static TextView createHelp(Context ctx) {
        int size = dp(ctx, 48);
        TextView help = new TextView(ctx);
        help.setId(R.id.top_help);
        help.setText(R.string.help_icon);
        help.setContentDescription(ctx.getString(R.string.help_a11y));
        help.setGravity(Gravity.CENTER);
        help.setTextSize(17);
        help.setIncludeFontPadding(false);
        help.setTypeface(ResourcesCompat.getFont(ctx, R.font.montserrat_extrabold));
        // Con teclado se alcanza y el anillo de foco se ve (v7 §8.4); sin foco no cambia nada.
        help.setFocusable(true);
        help.setForeground(anilloDeFoco(ctx));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        // El círculo visible está a 8 dp del borde del área táctil: queda a 8 dp del estado y alineado al margen.
        params.setMarginEnd(-dp(ctx, 8));
        help.setLayoutParams(params);
        return help;
    }

    /**
     * Anillo de foco del «?» (v7 §8.4). Sobre la cabecera marino el color del texto no se distingue del fondo, así que
     * el anillo es blanco (v7_sobre_cabecera) por fuera, con una línea interior del color de la cabecera. Solo se
     * dibuja con el foco de teclado.
     */
    private static Drawable anilloDeFoco(Context ctx) {
        GradientDrawable exterior = new GradientDrawable();
        exterior.setShape(GradientDrawable.OVAL);
        exterior.setStroke(dp(ctx, 3), ContextCompat.getColor(ctx, R.color.v7_sobre_cabecera));
        GradientDrawable interior = new GradientDrawable();
        interior.setShape(GradientDrawable.OVAL);
        interior.setStroke(dp(ctx, 2), ContextCompat.getColor(ctx, R.color.v7_cabecera));
        LayerDrawable anillo = new LayerDrawable(
                new Drawable[] {exterior, new InsetDrawable(interior, dp(ctx, 3))});
        StateListDrawable foco = new StateListDrawable();
        foco.addState(new int[] {android.R.attr.state_focused}, anillo);
        return foco;
    }

    private static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
