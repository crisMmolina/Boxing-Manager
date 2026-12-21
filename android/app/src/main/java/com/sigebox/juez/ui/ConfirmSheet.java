package com.sigebox.juez.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.sigebox.juez.R;

/**
 * Hoja «Tu tarjeta» (docs/design/v7.md §8.1 p.5, AND-050): «TU TARJETA», «Pelea N · Round N de M», las dos esquinas
 * con su número y nombre, y «MANTÉN PARA ENVIAR» con una barra roja que se llena sobre marino (§5.11). Revisar cierra
 * sin enviar.
 */
public final class ConfirmSheet {

    /**
     * Lo que muestra la hoja. {@code fight}, {@code rounds} y los nombres pueden ser {@code null}: entonces la línea dice
     * solo lo que se sabe y la esquina queda sin nombre.
     */
    public record Card(String fight, int round, Integer rounds, int red, int blue, String redName, String blueName) {
    }

    private ConfirmSheet() {
    }

    /** Compatibilidad: sin pelea ni nombres (las pantallas que aún no los pasan). */
    public static BottomSheetDialog show(Context context, int round, int red, int blue, Runnable onSend) {
        return show(context, new Card(null, round, null, red, blue, null, null), onSend);
    }

    /** Muestra la hoja; {@code onSend} corre solo si el juez mantiene el botón o usa la acción «Enviar round». */
    public static BottomSheetDialog show(Context context, Card card, Runnable onSend) {
        var dialog = new BottomSheetDialog(context);
        var view = LayoutInflater.from(context).inflate(R.layout.view_confirm_sheet, null, false);
        ((TextView) view.findViewById(R.id.confirm_red)).setText(String.valueOf(card.red()));
        ((TextView) view.findViewById(R.id.confirm_blue)).setText(String.valueOf(card.blue()));
        ((TextView) view.findViewById(R.id.confirm_round)).setText(subtitle(context, card));
        corner(context, view, R.id.confirm_red_card, R.id.confirm_red_name, R.string.corner_red, card.red(),
                card.redName());
        corner(context, view, R.id.confirm_blue_card, R.id.confirm_blue_name, R.string.corner_blue, card.blue(),
                card.blueName());
        view.setContentDescription(context.getString(R.string.confirm_a11y, card.round(), card.red(), card.blue()));
        HoldToSendButton send = view.findViewById(R.id.confirm_send);
        send.setFillColor(ContextCompat.getColor(context, R.color.v7_rojo_accion));
        send.setOnClickListener(v -> {
            dialog.dismiss();
            onSend.run();
        });
        view.findViewById(R.id.confirm_review).setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(view);
        View container = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (container != null) {
            // La hoja conserva sus esquinas redondas de arriba; solo toma la superficie v7.
            ViewCompat.setBackgroundTintList(container,
                    ColorStateList.valueOf(ContextCompat.getColor(context, R.color.v7_superficie)));
        }
        dialog.show();
        return dialog;
    }

    /** «Pelea N · Round N de M»; sin pelea, «Round N de M»; sin total, sin «de M». */
    static String subtitle(Context context, Card card) {
        boolean fight = card.fight() != null && !card.fight().isEmpty();
        if (card.rounds() != null) {
            return fight
                    ? context.getString(R.string.confirm_v7_fight_round_of, card.fight(), card.round(), card.rounds())
                    : context.getString(R.string.score_round_of, card.round(), card.rounds());
        }
        return fight
                ? context.getString(R.string.confirm_v7_fight_round, card.fight(), card.round())
                : context.getString(R.string.score_round, card.round());
    }

    /** Nombre bajo el número; TalkBack lee la esquina entera de una vez. */
    private static void corner(Context context, View root, int cardId, int nameId, int label, int points, String name) {
        TextView nameView = root.findViewById(nameId);
        boolean named = name != null && !name.isEmpty();
        nameView.setText(named ? name : "");
        nameView.setVisibility(named ? View.VISIBLE : View.GONE);
        String corner = context.getString(label);
        root.findViewById(cardId).setContentDescription(named
                ? context.getString(R.string.confirm_v7_corner_a11y, corner, points, name)
                : corner + ": " + points);
    }
}
