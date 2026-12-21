package com.sigebox.juez.score;

import android.content.Intent;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.sigebox.core.protocol.Message;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.finalcard.AutoFinalCard;
import com.sigebox.juez.net.ConnectionState;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeListener;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.State;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.ui.ConfirmSheet;
import com.sigebox.juez.ui.ErrorText;
import com.sigebox.juez.ui.Screen;
import com.sigebox.juez.ui.TopBar;
import java.util.Map;
import com.sigebox.juez.tiebreak.TiebreakActivity;
import com.sigebox.juez.tiebreak.TiebreakGate;
import com.sigebox.juez.tiebreak.TiebreakStatus;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Puntuar (DESIGN.md v2 §6.4 y v5 §6): segmentos de rounds, una tarjeta por esquina con − y + y el número que rueda,
 * una hoja de confirmación antes de enviar y, tras el ACK, "Round N enviado". Nunca muestra totales ni ganador.
 */
public class ScoreActivity extends AppCompatActivity {
    /** La captura tardía la crea AND-006; se abre por nombre para no depender de ella. */
    static final String LATE_ACTIVITY = "com.sigebox.juez.late.LateScoreActivity";
    /** Extra con el round que hay que calificar tarde. */
    public static final String EXTRA_ROUND = "round";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private ScoreViewModel vm;
    private JudgeConnection connection;
    private SigeboxDatabase database;
    private CornerScore red;
    private CornerScore blue;
    private SentPanel sentPanel;
    private boolean wasOpen;

    private com.sigebox.juez.ui.CornerNames cornerNames;
    private volatile String currentFightId;
    private com.sigebox.juez.ui.StillThereDialog stillThere;

    private final JudgeListener listener = new JudgeListener() {
        @Override
        public void onMessage(Message message) {
            if (cornerNames.remember(message)) {
                runOnUiThread(() -> showNames(currentFightId));
            }
            if (message instanceof NextFight next) {
                // Con lugar, el aviso global relanza esta pantalla con la pelea nueva; sin lugar se avisa aquí.
                if (next.seat() == null) {
                    runOnUiThread(() -> NotSeatedView.show(ScoreActivity.this));
                }
                return;
            }
            if (message instanceof State) {
                runOnUiThread(() -> NotSeatedView.hide(ScoreActivity.this));
            }
            runOnUiThread(() -> {
                vm.onMessage(message);
                // AND-042: aquí y no en render: con otra pantalla encima, LiveData no llama a render.
                openTiebreakIfAsked();
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_score);
        Screen.setup(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        JudgeRuntime runtime = JudgeRuntime.get(this);
        AutoFinalCard.install(runtime); // la tarjeta final sale sola al terminar la pelea (spec 004)
        connection = runtime.connection();
        database = runtime.database();
        vm = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) new ScoreViewModel(connection::submit, drafts(database));
            }
        }).get(ScoreViewModel.class);

        red = new CornerScore(findViewById(R.id.score_red_card), true, d -> vm.adjust(ScoreUi.Corner.RED, d));
        blue = new CornerScore(findViewById(R.id.score_blue_card), false, d -> vm.adjust(ScoreUi.Corner.BLUE, d));
        // "Round N enviado" con "Corregir esta tarjeta": el mismo flujo de corrección (v5 §6).
        sentPanel = new SentPanel(findViewById(R.id.score_root), vm::startCorrection);
        cornerNames = new com.sigebox.juez.ui.CornerNames(this);
        findViewById(R.id.score_send).setOnClickListener(v -> confirm());
        findViewById(R.id.score_clear).setOnClickListener(v -> vm.clearBoth());
        paintSend(findViewById(R.id.score_send));
        stackHeaderIfLargeText();
        vm.ui().observe(this, this::render);
        connection.state().observe(this, vm::onConnection);
        stillThere = new com.sigebox.juez.ui.StillThereDialog(this, () -> judgeIsScoring(vm.ui().getValue()));
    }

    /**
     * AND-032: «¿La pelea sigue?» se calla solo mientras el juez califica (round abierto y sin tarjeta, o corrigiendo).
     * En «Round N enviado» el round sigue abierto en la central, pero el juez ya no califica: ahí sí puede preguntar.
     */
    /**
     * AND-035: el borrador en Room, escrito en un solo hilo de fondo para que los toques queden en orden (Room no
     * permite escribir en el hilo principal).
     */
    private ScoreViewModel.Drafts drafts(com.sigebox.juez.data.SigeboxDatabase db) {
        return new ScoreViewModel.Drafts() {
            @Override
            public void save(String fightId, int seat, int round, Integer redValue, Integer blueValue) {
                com.sigebox.juez.data.DraftEntity draft = new com.sigebox.juez.data.DraftEntity();
                draft.fightId = fightId;
                draft.seat = seat;
                draft.round = round;
                draft.red = redValue;
                draft.blue = blueValue;
                DRAFTS.execute(() -> db.draftDao().save(draft));
            }

            @Override
            public void clear() {
                DRAFTS.execute(() -> db.draftDao().clear());
            }
        };
    }

    private static final java.util.concurrent.ExecutorService DRAFTS =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    static boolean judgeIsScoring(ScoreUi ui) {
        return ui != null && ui.inputEnabled();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // AND-040: el tardío pedido mientras otra pantalla de tardío estaba encima se abre al volver aquí.
        openLateIfAsked(vm.ui().getValue());
        // AND-042: si el aviso no pudo abrir la pantalla (app en segundo plano), se abre al volver.
        tiebreakLaunched = false;
        openTiebreakIfAsked();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!listening) {
            // AND-040: se escucha también en segundo plano. Con la pantalla de tardío encima, un ROUND_CLOSED del
            // siguiente round llegaba sin nadie que lo oyera y su tardío no se pedía nunca.
            listening = true;
            connection.addListener(listener);
        }
        stillThere.start();
        io.execute(() -> {
            SessionEntity session = database.sessionDao().load();
            if (session == null) {
                runOnUiThread(this::finish);
                return;
            }
            Map<Integer, OwnCards.Row> rows = OwnCards.load(database.getOpenHelper().getReadableDatabase(),
                    session.fightId);
            com.sigebox.juez.data.DraftEntity draft = database.draftDao().load();
            TiebreakStatus tiebreak = TiebreakStatus.load(database.getOpenHelper().getReadableDatabase(),
                    session.fightId);
            runOnUiThread(() -> {
                currentFightId = session.fightId;
                showNames(session.fightId);
                vm.setSession(session.fightId, session.seat, session.judgeName);
                vm.onOwnCards(rows);
                if (draft != null) {
                    vm.onDraft(draft.fightId, draft.seat, draft.round, draft.red, draft.blue);
                }
                // AND-042: tras un cierre forzado, una elección de desempate sin ACK vuelve a abrir su pantalla.
                vm.onTiebreakStatus(tiebreak);
                openTiebreakIfAsked();
            });
        });
    }

    @Override
    protected void onStop() {
        stillThere.stop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (listening) {
            connection.removeListener(listener);
            listening = false;
        }
        io.shutdown();
        super.onDestroy();
    }

    /**
     * v7 §6 «texto que crece»: con letra de 130 % o más, «PELEA N · ROUND ABIERTO» va en su propia línea, encima de
     * «Round N de M», para que no se parta a media palabra.
     */
    private void stackHeaderIfLargeText() {
        if (getResources().getConfiguration().fontScale < 1.3f) {
            return;
        }
        LinearLayout row = findViewById(R.id.score_header_row);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(android.view.Gravity.START);
        View status = findViewById(R.id.score_status);
        status.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        View round = findViewById(R.id.score_round);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(4 * getResources().getDisplayMetrics().density);
        round.setLayoutParams(lp);
    }

    /** v7 §5.15: ENVIAR ROUND N marino con «sobre color»; deshabilitado en gris suave con texto gris (§2.3). */
    private static void paintSend(com.google.android.material.button.MaterialButton send) {
        android.content.Context ctx = send.getContext();
        int[][] states = {{android.R.attr.state_enabled}, {}};
        send.setBackgroundTintList(new android.content.res.ColorStateList(states, new int[] {
            getColor(ctx, R.color.v7_marino), getColor(ctx, R.color.v7_gris_suave)}));
        send.setTextColor(new android.content.res.ColorStateList(states, new int[] {
            getColor(ctx, R.color.v7_sobre), getColor(ctx, R.color.v7_gris)}));
    }

    private static int getColor(android.content.Context ctx, int id) {
        return androidx.core.content.ContextCompat.getColor(ctx, id);
    }

    /** Enviar pasa siempre por la hoja de confirmación (DESIGN.md v2 §5.6). */
    private void confirm() {
        ScoreUi ui = vm.ui().getValue();
        if (ui == null || !ui.sendEnabled || ui.red == null || ui.blue == null) {
            return;
        }
        ConfirmSheet.show(this, ui.round, ui.red, ui.blue, () -> {
            vm.submit();
        });
    }

    private SendFeedback sendFeedback;

    /** AND-036: el aviso del ACK sale por la vista raíz (vibración y TalkBack). */
    private SendFeedback sendFeedback() {
        if (sendFeedback == null) {
            View root = findViewById(R.id.score_root);
            sendFeedback = new com.sigebox.juez.score.SendFeedback(this, new com.sigebox.juez.score.SendFeedback.Sink() {
                @Override
                public void haptic(int constant) {
                    root.performHapticFeedback(constant);
                }

                @Override
                public void announce(CharSequence text) {
                    root.announceForAccessibility(text);
                }
            });
        }
        return sendFeedback;
    }

    private void render(ScoreUi ui) {
        sendFeedback().onUi(ui);
        boolean online = ui.connection == ConnectionState.Status.CONNECTED;
        TopBar.bind(findViewById(R.id.score_root), online,
                ui.seat > 0 ? getString(R.string.score_judge, ui.seat) : getString(R.string.status_disconnected));

        // Antes del primer STATE, los rounds salen del JOIN_APPROVED guardado.
        Integer rounds = ui.rounds != null ? ui.rounds
                : currentFightId == null ? null : cornerNames.rounds(currentFightId);
        ((TextView) findViewById(R.id.score_round)).setText(RoundBar.title(this, ui.round, rounds));
        renderStatus(ui);
        // v7: la barra de la cabecera reemplaza a los segmentos v5, que se quedan ocultos.
        findViewById(R.id.score_progress).setVisibility(View.GONE);
        RoundBar.bind(findViewById(R.id.score_round_bar), rounds, ui.round, ui.card != null);
        boolean sentShown = sentPanel.bind(ui, rounds);
        SentRounds.bind(findViewById(R.id.score_sent_rounds), vm.ownCards(), sentShown ? ui.round : 0);

        boolean input = ui.inputEnabled();
        boolean opened = input && !wasOpen;
        wasOpen = input;
        if (opened) {
            // Sin valor por defecto: el juez toca + o − en cada esquina antes de enviar.
            findViewById(R.id.score_root).performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
        boolean showSent = ui.card != null && !ui.editing;
        red.bind(showSent ? ui.card.red : ui.red, input);
        blue.bind(showSent ? ui.card.blue : ui.blue, input);
        red.setDimmed(!input && !showSent);
        blue.setDimmed(!input && !showSent);

        View clear = findViewById(R.id.score_clear);
        clear.setVisibility(sentShown ? View.GONE : View.VISIBLE);
        clear.setEnabled(input && (ui.red != null || ui.blue != null));
        clear.setAlpha(clear.isEnabled() ? 1f : 0.38f);

        var send = (com.google.android.material.button.MaterialButton) findViewById(R.id.score_send);
        send.setEnabled(ui.sendEnabled);
        findViewById(R.id.score_review_hint).setVisibility(send.getVisibility());
        if (showSent && ui.card.status != ScoreUi.CardStatus.SENDING) {
            send.setText(getString(R.string.score_sent_n, ui.round));
        } else if (ui.round > 0) {
            send.setText(getString(R.string.score_send_n, ui.round));
        } else {
            send.setText(R.string.score_send);
        }
        renderMessage(ui, online, sentShown);

        openLateIfAsked(ui);
    }

    private void openLateIfAsked(ScoreUi ui) {
        if (opensLate(getLifecycle().getCurrentState(), ui)) {
            vm.lateHandled();
            startActivity(new Intent().setClassName(this, LATE_ACTIVITY).putExtra(EXTRA_ROUND, (int) ui.lateRound));
        }
    }

    /** AND-040: el listener sigue puesto de {@code onStart} a {@code onDestroy}. */
    private boolean listening;

    /** AND-042: ya se lanzó la pantalla de desempate; se vuelve a intentar al volver al frente. */
    private boolean tiebreakLaunched;

    /**
     * AND-042: abre la pantalla de desempate pedida, aunque haya otra encima. Antes revisa la bandeja: con la elección
     * ya confirmada, un {@code STATE} repetido con {@code tiebreakPending} no la reabre.
     */
    private void openTiebreakIfAsked() {
        if (isFinishing() || io.isShutdown()
                || !TiebreakGate.opens(getLifecycle().getCurrentState(), vm.tiebreakRequested(), tiebreakLaunched)) {
            return;
        }
        tiebreakLaunched = true;
        io.execute(() -> {
            SessionEntity session = database.sessionDao().load();
            if (session == null) {
                return;
            }
            TiebreakStatus status = TiebreakStatus.load(database.getOpenHelper().getReadableDatabase(),
                    session.fightId);
            runOnUiThread(() -> {
                if (!status.needsScreen()) {
                    vm.onTiebreakStatus(status);
                } else if (!isDestroyed()) {
                    startActivity(new Intent(this, TiebreakActivity.class));
                }
            });
        });
    }

    /**
     * v7 §5.10: barra segmentada de rounds sobre la cabecera marino (AND-049). Un segmento por round, iguales, separados
     * 6 dp: enviado (el round ya pasó o este juez ya mandó el actual) en {@code v7_sobre_cabecera_2} al 60 %, actual en
     * {@code v7_sobre_cabecera} y 8 dp de alto, pendiente en {@code v7_sobre_cabecera_2} al 22 %. Decorativa: el round
     * se lee en «Round N de M». El cambio de round se ve al instante, sin animación (§5.4).
     */
    static final class RoundBar {
        static final int SENT = 0;
        static final int CURRENT = 1;
        static final int PENDING = 2;
        private static final int GAP_DP = 6;
        private static final int HEIGHT_DP = 6;
        private static final int CURRENT_HEIGHT_DP = 8;

        private RoundBar() {
        }

        static int color(android.content.Context ctx, int state) {
            if (state == CURRENT) {
                return androidx.core.content.ContextCompat.getColor(ctx, R.color.v7_sobre_cabecera);
            }
            int base = androidx.core.content.ContextCompat.getColor(ctx, R.color.v7_sobre_cabecera_2);
            return androidx.core.graphics.ColorUtils.setAlphaComponent(base, state == SENT ? 153 : 56);
        }

        /**
         * @param current round actual (1..rounds); 0 si aún no empieza
         * @param currentDone el juez ya envió el round actual: cuenta como enviado
         */
        static void bind(LinearLayout bar, Integer rounds, int current, boolean currentDone) {
            bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            int n = rounds == null ? 0 : rounds;
            float density = bar.getResources().getDisplayMetrics().density;
            if (bar.getChildCount() != n) {
                bar.removeAllViews();
                for (int i = 0; i < n; i++) {
                    View segment = new View(bar.getContext());
                    android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
                    shape.setCornerRadius(CURRENT_HEIGHT_DP * density / 2f);
                    segment.setBackground(shape);
                    bar.addView(segment);
                }
            }
            for (int i = 0; i < n; i++) {
                int round = i + 1;
                int state = round < current || (round == current && currentDone) ? SENT
                        : round == current ? CURRENT : PENDING;
                View segment = bar.getChildAt(i);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        Math.round((state == CURRENT ? CURRENT_HEIGHT_DP : HEIGHT_DP) * density), 1f);
                lp.setMarginEnd(i == n - 1 ? 0 : Math.round(GAP_DP * density));
                segment.setLayoutParams(lp);
                ((android.graphics.drawable.GradientDrawable) segment.getBackground())
                        .setColor(color(bar.getContext(), state));
            }
            bar.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
        }

        /** «Round 2 de 3»: «Round 2» en blanco y « de 3» en el secundario de la cabecera. */
        static CharSequence title(android.content.Context ctx, int round, Integer rounds) {
            if (round <= 0) {
                return ctx.getString(R.string.score_title_waiting);
            }
            android.text.SpannableStringBuilder out =
                    new android.text.SpannableStringBuilder(ctx.getString(R.string.score_round, round));
            if (rounds != null) {
                int start = out.length();
                out.append(ctx.getString(R.string.score_v7_of, rounds));
                out.setSpan(new android.text.style.ForegroundColorSpan(
                                androidx.core.content.ContextCompat.getColor(ctx, R.color.v7_sobre_cabecera_2)),
                        start, out.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            return out;
        }
    }

    /** AND-040: abre la pantalla de tardío pedida. */
    static boolean opensLate(androidx.lifecycle.Lifecycle.State state, ScoreUi ui) {
        // Con una pantalla de tardío encima, esta solo queda pausada y sigue recibiendo el estado: abrir ahí la del
        // siguiente round caía en la de arriba (singleTop) y el pedido se perdía. Se abre al volver al frente.
        return ui != null && ui.lateRound != null && state.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED);
    }

    /** Píldora neutra: estado del round y de la tarjeta, sin colores (DESIGN.md v2 §5.5). */
    /** Nombres de los boxeadores en sus tarjetas (DESIGN.md v3 §5.2), si la central ya los mandó. */
    private void showNames(String fightId) {
        if (fightId == null) {
            return;
        }
        red.setName(cornerNames.red(fightId));
        blue.setName(cornerNames.blue(fightId));
    }

    private void renderStatus(ScoreUi ui) {
        TextView pill = findViewById(R.id.score_status);
        findViewById(R.id.score_sending).setVisibility(
                ui.card != null && ui.card.status == ScoreUi.CardStatus.SENDING ? View.VISIBLE : View.GONE);
        int text;
        if (ui.card != null) {
            switch (ui.card.status) {
                case SENDING:
                    text = R.string.status_sending;
                    break;
                case CORRECTED:
                    text = R.string.status_corrected;
                    break;
                case LATE:
                    text = R.string.status_late;
                    break;
                case SENT:
                default:
                    text = R.string.status_round_sent;
                    break;
            }
        } else if (ui.roundOpen) {
            text = R.string.status_round_open;
        } else {
            text = R.string.status_waiting_round;
        }
        // v7: eyebrow de la cabecera, «PELEA N · ROUND ABIERTO» (mayúsculas por estilo).
        pill.setText(currentFightId == null ? getString(text)
                : getString(R.string.score_v7_eyebrow, currentFightId, getString(text)));
    }

    /** v7 §2.3: sin conexión, franja gris suave con texto gris (5,67:1), radio 14. */
    private android.graphics.drawable.Drawable offlineStrip() {
        android.graphics.drawable.GradientDrawable strip = new android.graphics.drawable.GradientDrawable();
        strip.setColor(getColor(R.color.v7_gris_suave));
        strip.setCornerRadius(14 * getResources().getDisplayMetrics().density);
        return strip;
    }

    /** @param sentShown "Round N enviado" ya dice qué esperar: aquí solo errores y sin conexión. */
    private void renderMessage(ScoreUi ui, boolean online, boolean sentShown) {
        TextView message = findViewById(R.id.score_message);
        String text = null;
        if (ui.lastError != null) {
            text = getString(ErrorText.of(ui.lastError));
        } else if (!online && ui.seat > 0) {
            text = getString(R.string.score_offline);
        } else if (sentShown) {
            text = null;
        } else if (!ui.roundOpen && ui.round == 0) {
            text = getString(R.string.score_waiting_start);
        } else if (!ui.roundOpen && ui.card != null) {
            text = getString(R.string.score_waiting_next);
        } else if (!ui.roundOpen) {
            text = getString(R.string.score_waiting_open, ui.round);
        }
        message.setVisibility(text == null ? View.GONE : View.VISIBLE);
        message.setText(text);
        // AND-041 (DESIGN.md §5.8 y §5.10): sin conexión el aviso es una franja con anillo y "Cómo reconectar".
        boolean offline = ui.lastError == null && !online && ui.seat > 0;
        // Una sola fila para que "Enviar round" se vea sin desplazar; con letra grande o pantalla estrecha el
        // botón baja a su propia línea.
        var config = getResources().getConfiguration();
        boolean row = config.fontScale < 1.3f && config.screenWidthDp >= 360;
        float density = getResources().getDisplayMetrics().density;
        LinearLayout notice = findViewById(R.id.score_notice);
        notice.setVisibility(message.getVisibility());
        notice.setBackground(offline ? offlineStrip() : null);
        notice.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        int side = offline ? Math.round(12 * density) : 0;
        int edge = offline ? Math.round((row ? 8 : 12) * density) : 0;
        // En la fila el botón queda a 8 dp del borde por los tres lados: el texto gana ancho y cabe en 3 líneas.
        notice.setPaddingRelative(side, edge, row ? edge : side, edge);
        View textRow = (View) message.getParent();
        textRow.setLayoutParams(new LinearLayout.LayoutParams(
                row ? 0 : LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, row ? 1 : 0));
        message.setGravity(offline ? android.view.Gravity.START : android.view.Gravity.CENTER);
        message.setTextColor(getColor(offline ? R.color.v7_gris : R.color.v7_texto_2));
        findViewById(R.id.score_offline_dot).setVisibility(offline ? View.VISIBLE : View.GONE);
        com.google.android.material.button.MaterialButton reconnect = findViewById(R.id.score_reconnect);
        reconnect.setVisibility(offline ? View.VISIBLE : View.GONE);
        // En la fila no cabe el ícono sin que el aviso pase de 3 líneas a 390 dp: va solo el texto.
        reconnect.setIconResource(row ? 0 : R.drawable.ic_circle_question_mark);
        LinearLayout.LayoutParams gap = (LinearLayout.LayoutParams) reconnect.getLayoutParams();
        gap.setMarginStart(row ? Math.round(8 * density) : 0);
        gap.topMargin = row ? 0 : Math.round(12 * density);
        reconnect.setLayoutParams(gap);
        reconnect.setOnClickListener(v -> com.sigebox.juez.help.ConnectionHelp.show(this, false));
    }
}
