package com.sigebox.juez.terms;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.CompoundButtonCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.sigebox.juez.R;
import com.sigebox.juez.join.JoinActivity;

/**
 * Primer uso: «Antes de empezar» v7 (spec 013, docs/design/v7.md §8.1). Cuatro tarjetas resumen los términos; el
 * enlace abre el texto completo ({@code terms_body}). Sin marcar «Leí y acepto» no se continúa (RJ-12).
 */
public class TermsActivity extends AppCompatActivity {

    /** Opacidad del borde rojo suave de la tarjeta de apuestas: el rojo de la esquina, aclarado. */
    private static final int BORDE_SUAVE_ALPHA = 0x66;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_terms);
        com.sigebox.juez.ui.Screen.setup(this);
        // La franja bajo la barra de estado sigue el marino de la cabecera v7.
        getWindow().getDecorView().setBackgroundResource(R.color.v7_fondo);
        View strip = findViewById(R.id.status_strip);
        if (strip != null) {
            strip.setBackgroundResource(R.color.v7_cabecera);
        }
        bindCards();
        TextView link = findViewById(R.id.terms_full_link);
        link.setPaintFlags(link.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        link.setOnClickListener(view -> showFullTerms());

        CheckBox check = findViewById(R.id.terms_check);
        // Casilla v7: borde «campo» sin marcar; marcada, del color del texto (marino en claro, Niebla en oscuro).
        CompoundButtonCompat.setButtonTintList(check, new ColorStateList(
                new int[][] {{android.R.attr.state_checked}, {}},
                new int[] {ContextCompat.getColor(this, R.color.v7_texto), ContextCompat.getColor(this, R.color.v7_campo)}));
        Button accept = findViewById(R.id.terms_accept);
        accept.setEnabled(check.isChecked());
        check.setOnCheckedChangeListener((view, checked) -> accept.setEnabled(checked));
        accept.setOnClickListener(view -> {
            if (!check.isChecked()) {
                return;
            }
            new TermsStore(this).accept();
            startActivity(new Intent(this, JoinActivity.class));
            finish();
        });
    }

    private void bindCards() {
        Typeface bold = ResourcesCompat.getFont(this, R.font.montserrat_extrabold);
        lead(R.id.terms_card_datos_text, R.string.terms_v7_datos_titulo, R.string.terms_v7_datos_texto, bold);
        lead(R.id.terms_card_internet_text, R.string.terms_v7_internet_titulo, R.string.terms_v7_internet_texto, bold);
        lead(R.id.terms_card_llave_text, R.string.terms_v7_llave_titulo, R.string.terms_v7_llave_texto, bold);
        lead(R.id.terms_card_apuestas_text, R.string.terms_v7_apuestas_titulo, R.string.terms_v7_apuestas_texto, bold);
        MaterialCardView bets = findViewById(R.id.terms_card_apuestas);
        int rojo = ContextCompat.getColor(this, R.color.v7_rojo_esquina);
        bets.setStrokeColor(ColorStateList.valueOf(ColorUtils.setAlphaComponent(rojo, BORDE_SUAVE_ALPHA)));
    }

    /** La frase en ExtraBold y su explicación en Medium, en un solo texto que TalkBack lee de corrido. */
    private void lead(int viewId, int titleId, int textId, Typeface bold) {
        String title = getString(titleId);
        SpannableStringBuilder text = new SpannableStringBuilder(title).append(' ').append(getString(textId));
        if (bold != null) {
            text.setSpan(new FontSpan(bold), 0, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        ((TextView) findViewById(viewId)).setText(text);
    }

    private void showFullTerms() {
        View content = LayoutInflater.from(this).inflate(R.layout.view_terms_full, null);
        // Diálogo v7: superficie con radio 16 y «Cerrar» en texto marino, sin el dorado del tema v4.
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(ContextCompat.getColor(this, R.color.v7_superficie));
        surface.setCornerRadius(16 * getResources().getDisplayMetrics().density);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setView(content)
                .setBackground(surface)
                .setPositiveButton(R.string.terms_v7_cerrar, null)
                .show();
        Button close = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        close.setTextColor(ContextCompat.getColor(this, R.color.v7_texto));
        close.setTypeface(ResourcesCompat.getFont(this, R.font.montserrat_extrabold));
    }

    /** Cambia la fuente de un tramo (TypefaceSpan(Typeface) pide API 28; minSdk es 26). */
    private static final class FontSpan extends MetricAffectingSpan {
        private final Typeface typeface;

        FontSpan(Typeface typeface) {
            this.typeface = typeface;
        }

        @Override
        public void updateDrawState(@NonNull TextPaint paint) {
            paint.setTypeface(typeface);
        }

        @Override
        public void updateMeasureState(@NonNull TextPaint paint) {
            paint.setTypeface(typeface);
        }
    }
}
