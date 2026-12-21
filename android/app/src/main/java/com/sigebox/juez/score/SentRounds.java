package com.sigebox.juez.score;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.google.android.material.card.MaterialCardView;
import com.sigebox.juez.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Lista de rounds enviados de Puntuar v7 (docs/design/v7.md §5.16, AND-049): una fila de 56 dp por round que este juez
 * ya mandó, con ✓ verde, «Round N» y sus dos números («10 – 9») cada uno en el color de su esquina. Solo las tarjetas
 * propias: nunca totales ni ganador (principio 3). Una tarjeta aún sin {@code ACK} no sale.
 */
public final class SentRounds {

    private SentRounds() {
    }

    /** Una fila: el round y los dos números que mandó este juez. */
    static final class Row {
        final int round;
        final int red;
        final int blue;

        Row(int round, int red, int blue) {
            this.round = round;
            this.red = red;
            this.blue = blue;
        }
    }

    /**
     * @param cards tarjetas propias por round, en orden
     * @param hidden round que ya se ve en «Round N enviado» (no se repite), o 0
     */
    static List<Row> rows(Map<Integer, ScoreUi.Card> cards, int hidden) {
        List<Row> rows = new ArrayList<>();
        for (Map.Entry<Integer, ScoreUi.Card> e : cards.entrySet()) {
            ScoreUi.Card card = e.getValue();
            if (card == null || card.status == ScoreUi.CardStatus.SENDING || card.red == null || card.blue == null
                    || e.getKey() == hidden) {
                continue;
            }
            rows.add(new Row(e.getKey(), card.red, card.blue));
        }
        return rows;
    }

    /** Pinta la lista en {@code list}; sin filas, la oculta. */
    public static void bind(LinearLayout list, Map<Integer, ScoreUi.Card> cards, int hidden) {
        List<Row> rows = rows(cards, hidden);
        list.removeAllViews();
        for (Row row : rows) {
            list.addView(row(list.getContext(), row));
        }
        list.setVisibility(rows.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private static View row(Context ctx, Row row) {
        MaterialCardView card = new MaterialCardView(ctx);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 8);
        card.setLayoutParams(lp);
        card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.v7_superficie));
        card.setRadius(dp(ctx, 14));
        card.setCardElevation(0);
        card.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.v7_linea)));
        card.setStrokeWidth(dp(ctx, 1));
        card.setMinimumHeight(dp(ctx, 56));
        card.setContentPadding(0, 0, 0, 0);
        card.setFocusable(true);
        card.setContentDescription(ctx.getString(R.string.score_v7_sent_row_a11y, row.round, row.red, row.blue));

        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setMinimumHeight(dp(ctx, 56));
        content.setPaddingRelative(dp(ctx, 18), dp(ctx, 8), dp(ctx, 18), dp(ctx, 8));
        content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        ImageView check = new ImageView(ctx);
        check.setId(R.id.sent_round_check);
        check.setImageResource(R.drawable.ic_check);
        check.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.v7_verde)));
        content.addView(check, new LinearLayout.LayoutParams(dp(ctx, 20), dp(ctx, 20)));

        TextView label = new TextView(ctx);
        label.setId(R.id.sent_round_label);
        label.setTextAppearance(R.style.TextAppearance_Sigebox_V7_Texto);
        label.setText(ctx.getString(R.string.score_v7_sent_row, row.round));
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        labelLp.setMarginStart(dp(ctx, 14));
        content.addView(label, labelLp);

        content.addView(number(ctx, R.id.sent_round_red, row.red, R.color.v7_rojo_esquina));
        TextView dash = number(ctx, View.NO_ID, 0, R.color.v7_texto_2);
        dash.setText(R.string.score_v7_dash);
        content.addView(dash);
        content.addView(number(ctx, R.id.sent_round_blue, row.blue, R.color.v7_azul_esquina));

        card.addView(content);
        return card;
    }

    private static TextView number(Context ctx, int id, int value, int color) {
        TextView text = new TextView(ctx);
        text.setId(id);
        text.setTypeface(ResourcesCompat.getFont(ctx, R.font.montserrat_extrabold));
        text.setFontFeatureSettings("tnum");
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        text.setTextColor(ContextCompat.getColor(ctx, color));
        text.setText(String.valueOf(value));
        return text;
    }

    private static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
