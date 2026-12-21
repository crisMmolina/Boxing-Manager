package com.sigebox.juez.ui;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.sigebox.juez.R;

/**
 * Tarjeta de pelea de Esperando y Siguiente pelea. Dos formas con los mismos ids:
 * <ul>
 *   <li>v6 «Esquina» ({@code view_fight_card}, Esperando): píldora roja, chip de rounds y píldora azul, más la línea
 *   de nombres {@code fight_names} si la pantalla la tiene.</li>
 *   <li>v7 (AND-053, docs/design/v7.md §5.18, Siguiente pelea): encabezado {@code fight_title} «PELEA N» y
 *   {@code fight_rounds} «N rounds»; etiquetas {@code fight_red_pill}/{@code fight_blue_pill}, nombres
 *   {@code fight_red_name}/{@code fight_blue_name} y clubes {@code fight_red_club}/{@code fight_blue_club}
 *   (los llena {@link #bindClubs}, AND-054).</li>
 * </ul>
 * Sin las dos esquinas todo queda oculto; sin rounds, el chip. Lo que la pantalla no tiene se ignora. Nunca muestra
 * puntos (principio 3).
 */
public final class FightCard {
    private FightCard() {
    }

    /** Sin número de pelea (Esperando, v6). */
    public static void bind(View root, @Nullable String red, @Nullable String blue, @Nullable Integer rounds) {
        bind(root, null, red, blue, rounds);
    }

    /**
     * @param fightId número de pelea del evento para «PELEA N» (v7); {@code null} oculta el encabezado.
     */
    public static void bind(View root, @Nullable String fightId, @Nullable String red, @Nullable String blue,
            @Nullable Integer rounds) {
        View card = root.findViewById(R.id.fight_card);
        if (card == null) {
            return;
        }
        Context ctx = root.getContext();
        boolean known = red != null && !red.isEmpty() && blue != null && !blue.isEmpty();
        card.setVisibility(known ? View.VISIBLE : View.GONE);
        TextView chip = root.findViewById(R.id.fight_rounds);
        boolean hasRounds = known && rounds != null && rounds > 0;
        String roundsText = hasRounds
                ? ctx.getResources().getQuantityString(R.plurals.fight_rounds, rounds, rounds) : null;
        chip.setVisibility(hasRounds ? View.VISIBLE : View.GONE);
        if (hasRounds) {
            chip.setText(roundsText);
        }
        TextView names = root.findViewById(R.id.fight_names);
        if (names != null) {
            names.setVisibility(known ? View.VISIBLE : View.GONE);
            if (known) {
                names.setText(ctx.getString(R.string.next_fight_corners, red, blue));
            }
        }
        boolean hasFight = fightId != null && !fightId.isEmpty();
        String fightText = hasFight ? ctx.getString(R.string.next_fight_v7_fight, fightId) : null;
        TextView title = root.findViewById(R.id.fight_title);
        if (title != null) {
            title.setText(fightText);
            title.setVisibility(hasFight ? View.VISIBLE : View.INVISIBLE);
        }
        setText(root, R.id.fight_red_name, red);
        setText(root, R.id.fight_blue_name, blue);
        boolean v7 = root.findViewById(R.id.fight_red_name) != null;
        CharSequence description = null;
        if (known && v7 && hasFight) {
            description = hasRounds
                    ? ctx.getString(R.string.next_fight_v7_card_a11y, fightText, roundsText, red, blue)
                    : ctx.getString(R.string.next_fight_v7_card_a11y_no_rounds, fightText, red, blue);
        } else if (known) {
            description = ctx.getString(R.string.fight_card_a11y, red, blue);
        }
        card.setContentDescription(description);
    }

    /**
     * Club de cada esquina bajo su nombre (v7 §5.18; los datos los conecta AND-054). Vacío o {@code null} oculta la
     * línea. Sin las vistas de club (v6) no hace nada.
     */
    public static void bindClubs(View root, @Nullable String redClub, @Nullable String blueClub) {
        showOptional(root, R.id.fight_red_club, redClub);
        showOptional(root, R.id.fight_blue_club, blueClub);
    }

    private static void setText(View root, int id, @Nullable String text) {
        TextView view = root.findViewById(id);
        if (view != null) {
            view.setText(text);
        }
    }

    private static void showOptional(View root, int id, @Nullable String text) {
        TextView view = root.findViewById(id);
        if (view == null) {
            return;
        }
        boolean has = text != null && !text.isEmpty();
        view.setText(has ? text : null);
        view.setVisibility(has ? View.VISIBLE : View.GONE);
    }
}
