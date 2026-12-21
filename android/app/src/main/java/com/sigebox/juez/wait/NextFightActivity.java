package com.sigebox.juez.wait;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.juez.R;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeListener;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.ui.Screen;

import java.util.function.Function;

/**
 * Entre peleas (spec 004): "Espera la siguiente pelea", con las esquinas si ya se conocen, hasta que {@code NEXT_FIGHT}
 * lleve a puntuar; o "El evento terminó", que vuelve solo a Unirse con el nombre ya escrito.
 *
 * <p>v7 (AND-053, docs/design/v7.md §8.1 p.8): el aviso dice «Pelea N terminada. Tus tarjetas ya llegaron a la
 * central.» solo con la bandeja sin envíos pendientes de {@code ACK}; antes, que se están enviando. N sale del último
 * {@code STATE} (o del {@code NEXT_FIGHT}) que repite la conexión. Esta pantalla solo lee el estado: no reintenta ni
 * cambia la sesión.
 */
public final class NextFightActivity extends AppCompatActivity {
    public static final String EXTRA_EVENT_ENDED = "eventEnded";
    /** Nombre del juez para Unirse. */
    public static final String EXTRA_JUDGE_NAME = "judgeName";
    /** La división terminó (spec 012): nombre de la división que se muestra. */
    public static final String EXTRA_DIVISION = "division";
    /** IP de la central como se escribe en Unirse; vuelve a Unirse ya escrita. */
    public static final String EXTRA_HOST = "host";

    static final long BACK_TO_JOIN_MS = 4_000;
    /** Unirse se abre por nombre, como la puntuación en {@code JudgeRuntime}. */
    private static final String JOIN_ACTIVITY = "com.sigebox.juez.join.JoinActivity";

    static Function<Context, JudgeConnection> connections = context -> JudgeRuntime.get(context).connection();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable backToJoin = this::backToJoin;
    private final JudgeListener listener = new JudgeListener() {
        @Override
        public void onMessage(Message message) {
            if (message instanceof NextFight next) {
                runOnUiThread(() -> showCorners(next));
            } else if (message instanceof com.sigebox.core.protocol.State state) {
                runOnUiThread(() -> showClosedFight(state.fightId()));
            }
        }
    };

    private boolean ended;
    private JudgeConnection connection;
    private TextView corners;
    /** Número de la pelea que terminó, para el aviso; {@code null} si aún no se sabe. */
    private String closedFight;
    private int pendingAcks;
    private com.sigebox.juez.ui.StillThereDialog stillThere;

    /** Las pantallas de {@link FightEndFlow}: se abren desde donde esté el juez, sin dejar nada atrás. */
    public static FightEndFlow.Screens screens(Context app) {
        return new FightEndFlow.Screens() {
            @Override
            public void waitNextFight() {
                app.startActivity(intent(app));
            }

            @Override
            public void eventEnded(String judgeName) {
                app.startActivity(intent(app).putExtra(EXTRA_EVENT_ENDED, true)
                        .putExtra(EXTRA_JUDGE_NAME, judgeName));
            }

            @Override
            public void divisionEnded(String judgeName, String host, String division) {
                app.startActivity(intent(app).putExtra(EXTRA_DIVISION, division)
                        .putExtra(EXTRA_JUDGE_NAME, judgeName).putExtra(EXTRA_HOST, host));
            }
        };
    }

    private static Intent intent(Context app) {
        return new Intent(app, NextFightActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_next_fight);
        Screen.setup(this);
        corners = findViewById(R.id.next_fight_corners);
        fitFightCard();
        String division = getIntent().getStringExtra(EXTRA_DIVISION);
        ended = getIntent().getBooleanExtra(EXTRA_EVENT_ENDED, false) || division != null;
        if (ended) {
            // La sesión ya se borró: esta pantalla no toca la conexión.
            findViewById(R.id.next_fight_loading).setVisibility(View.GONE);
            showEndedBadge();
            TextView title = findViewById(R.id.next_fight_title);
            TextView support = findViewById(R.id.next_fight_support);
            if (division != null) {
                // FightEndFlow solo abre esta pantalla con la bandeja vacía: las tarjetas ya llegaron.
                showDivisionNotice(title, support, division);
            } else {
                // Fin del evento: el apoyo ya dice que las calificaciones llegaron; el aviso no lo repite.
                findViewById(R.id.next_fight_notice).setVisibility(View.GONE);
                var titleParams = (android.view.ViewGroup.MarginLayoutParams) title.getLayoutParams();
                titleParams.topMargin = dp(8);
                title.setLayoutParams(titleParams);
                title.setText(R.string.next_fight_event_ended);
                support.setText(R.string.next_fight_event_ended_support);
            }
            View back = findViewById(R.id.next_fight_back);
            back.setVisibility(View.VISIBLE);
            back.setOnClickListener(view -> backToJoin());
        } else {
            connection = connections.apply(this);
            // v7: sin indicador de carga (AND-031 ya lo ocultaba con «reducir movimiento»); el aviso dice el estado.
            findViewById(R.id.next_fight_loading).setVisibility(View.GONE);
            pendingAcks = connection.current().pendingAcks;
            renderNotice();
            connection.state().observe(this, state -> {
                pendingAcks = state.pendingAcks;
                renderNotice();
            });
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (ended) {
            long delay = backToJoinDelay();
            if (delay >= 0) {
                handler.postDelayed(backToJoin, delay);
            }
        } else {
            connection.addListener(listener); // repite el NEXT_FIGHT sin lugar que ya llegó
            if (stillThere == null) {
                stillThere = new com.sigebox.juez.ui.StillThereDialog(this, () -> false);
            }
            stillThere.start();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (ended) {
            handler.removeCallbacks(backToJoin);
        } else {
            connection.removeListener(listener);
            stillThere.stop();
        }
    }

    /**
     * Cuánto se deja el aviso antes de volver solo a Unirse. Con TalkBack (exploración táctil) no se vuelve solo: se
     * lee a su ritmo y queda el botón. Si no, se respeta el «tiempo para actuar» del sistema (texto y controles), que
     * crece con los ajustes de accesibilidad. Negativo = no volver solo.
     */
    private long backToJoinDelay() {
        AccessibilityManager accessibility = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        if (accessibility == null) {
            return BACK_TO_JOIN_MS;
        }
        if (accessibility.isTouchExplorationEnabled()) {
            return -1;
        }
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            return BACK_TO_JOIN_MS;
        }
        return accessibility.getRecommendedTimeoutMillis((int) BACK_TO_JOIN_MS,
                AccessibilityManager.FLAG_CONTENT_TEXT | AccessibilityManager.FLAG_CONTENT_CONTROLS);
    }

    private void showCorners(NextFight next) {
        // En v7 los nombres van en la tarjeta (§5.18); la línea «Rojo vs Azul» queda oculta, solo con el texto.
        corners.setText(getString(R.string.next_fight_corners, next.redCorner(), next.blueCorner()));
        corners.setVisibility(View.GONE);
        com.sigebox.juez.ui.FightCard.bind(getWindow().getDecorView(), next.nextFightId(), next.redCorner(),
                next.blueCorner(), next.rounds());
        com.sigebox.juez.ui.FightCard.bindClubs(getWindow().getDecorView(), next.redClub(), next.blueClub());
        showClosedFight(next.fightId());
    }

    /** Texto del sistema a partir del cual Roja, VS y Azul se apilan: en fila, «Andrea» se partía a media palabra. */
    static final float STACK_FONT_SCALE = 1.3f;

    /**
     * v7 §5.18: la tarjeta recorta sus franjas en las esquinas redondeadas; con el texto grande (§6 «Texto que
     * crece») las dos esquinas se apilan, cada nombre a lo ancho, para no cortar palabras.
     */
    private void fitFightCard() {
        findViewById(R.id.fight_card).setClipToOutline(true);
        if (getResources().getConfiguration().fontScale < STACK_FONT_SCALE) {
            return;
        }
        android.widget.LinearLayout row = findViewById(R.id.fight_corners_row);
        row.setOrientation(android.widget.LinearLayout.VERTICAL);
        stack(findViewById(R.id.fight_red_column), android.view.Gravity.START);
        stack(findViewById(R.id.fight_blue_column), android.view.Gravity.START);
        TextView blueName = findViewById(R.id.fight_blue_name);
        blueName.setGravity(android.view.Gravity.START);
        ((TextView) findViewById(R.id.fight_blue_club)).setGravity(android.view.Gravity.START);
        TextView vs = findViewById(R.id.fight_vs);
        var vsParams = (android.widget.LinearLayout.LayoutParams) vs.getLayoutParams();
        vsParams.gravity = android.view.Gravity.START;
        vsParams.setMarginStart(dp(16));
        vs.setLayoutParams(vsParams);
    }

    private void stack(android.widget.LinearLayout column, int gravity) {
        column.setGravity(gravity);
        column.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        column.setPaddingRelative(dp(16), dp(16), dp(16), dp(16));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showClosedFight(String fightId) {
        if (fightId != null && !fightId.isEmpty() && !fightId.equals(closedFight)) {
            closedFight = fightId;
            renderNotice();
        }
    }

    /**
     * v7 §5.14: éxito (verde, palomita) cuando no queda nada sin {@code ACK}; atención (ámbar, reloj) mientras la
     * bandeja aún envía. Es zona viva: TalkBack lee el cambio de «Enviando…» a «ya llegaron».
     */
    private void renderNotice() {
        if (ended) {
            return;
        }
        boolean delivered = pendingAcks == 0;
        boolean known = closedFight != null;
        TextView text = findViewById(R.id.next_fight_notice_text);
        String message = delivered
                ? (known ? getString(R.string.next_fight_v7_delivered, closedFight)
                        : getString(R.string.next_fight_v7_delivered_no_fight))
                : (known ? getString(R.string.next_fight_v7_sending, closedFight)
                        : getString(R.string.next_fight_v7_sending_no_fight));
        if (!message.contentEquals(text.getText())) {
            text.setText(message);
        }
        paintNotice(delivered);
    }

    private void paintNotice(boolean success) {
        int ink = androidx.core.content.ContextCompat.getColor(this, success ? R.color.v7_verde : R.color.v7_ambar);
        int soft = androidx.core.content.ContextCompat.getColor(this,
                success ? R.color.v7_verde_suave : R.color.v7_ambar_suave);
        var notice = (com.google.android.material.card.MaterialCardView) findViewById(R.id.next_fight_notice);
        notice.setCardBackgroundColor(soft);
        ((TextView) findViewById(R.id.next_fight_notice_text)).setTextColor(ink);
        var icon = (android.widget.ImageView) findViewById(R.id.next_fight_badge_icon);
        icon.setImageResource(success ? R.drawable.ic_check : R.drawable.ic_clock);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(ink));
        icon.setTag(success ? "check" : "clock");
    }

    /** Evento o división terminados: el ícono del aviso es la palomita sobre el verde suave (v7 §5.14). */
    private void showEndedBadge() {
        paintNotice(true);
    }

    /**
     * Spec 012: «Terminó tu división», con su nombre y cómo seguir. TalkBack lee el aviso entero al abrirse (zona viva
     * en el título), no solo el título.
     */
    private void showDivisionNotice(TextView title, TextView support, String division) {
        TextView notice = findViewById(R.id.next_fight_notice_text);
        notice.setText(R.string.next_fight_v7_delivered_no_fight);
        // Una sola zona viva al abrir: la del título, que ya lee el aviso entero.
        androidx.core.view.ViewCompat.setAccessibilityLiveRegion(notice,
                androidx.core.view.ViewCompat.ACCESSIBILITY_LIVE_REGION_NONE);
        title.setText(R.string.next_fight_division_ended);
        support.setText(R.string.next_fight_division_ended_support);
        corners.setText(division);
        corners.setVisibility(View.VISIBLE);
        title.setContentDescription(getString(R.string.next_fight_division_ended_spoken, title.getText(), division,
                support.getText()));
        androidx.core.view.ViewCompat.setAccessibilityLiveRegion(title,
                androidx.core.view.ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        // El título ya dice las tres frases: la división y el apoyo no se leen una segunda vez.
        corners.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        support.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private void backToJoin() {
        handler.removeCallbacks(backToJoin);
        startActivity(new Intent().setClassName(this, JOIN_ACTIVITY)
                .putExtra(EXTRA_JUDGE_NAME, getIntent().getStringExtra(EXTRA_JUDGE_NAME))
                .putExtra(EXTRA_HOST, getIntent().getStringExtra(EXTRA_HOST))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
