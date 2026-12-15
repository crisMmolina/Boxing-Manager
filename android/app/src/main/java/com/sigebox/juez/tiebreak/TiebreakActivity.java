package com.sigebox.juez.tiebreak;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.card.MaterialCardView;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.protocol.Message;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionState;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeListener;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.net.KeystoreSigner;
import com.sigebox.juez.ui.CornerNames;
import com.sigebox.juez.ui.HoldToSendButton;
import com.sigebox.juez.ui.Screen;
import com.sigebox.juez.ui.TopBar;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Desempate (AND-042, spec 010 §En el teléfono del juez): la suma de los jueces empató y la central pide a cada juez
 * que elija ganador. Vibra al abrir, dice primero por qué se le pregunta y después ofrece «Gana Roja» y «Gana Azul»,
 * sin puntos. Se confirma con «Mantén para enviar» (como una tarjeta); "Atrás" no la cierra hasta que la central
 * confirma la elección, como el round tardío. La elección va firmada a la bandeja de salida, que la reenvía hasta su
 * {@code ACK}.
 */
public class TiebreakActivity extends AppCompatActivity {
    private static final long VIBRATION_MS = 1_200;

    /** Robolectric no tiene AndroidKeyStore: las pruebas ponen aquí una llave en memoria. */
    static volatile TiebreakChoice.Signer signerForTests;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private TiebreakViewModel vm;
    private JudgeConnection connection;
    private SigeboxDatabase database;
    private CornerNames cornerNames;
    private MaterialCardView red;
    private MaterialCardView blue;
    private HoldToSendButton send;
    /** {@code addListener} repite el último {@code STATE}, que puede ser de antes del pedido: no cierra la pantalla. */
    private boolean replaying;
    private boolean online;
    private int seat;
    /** La llave del Keystore, abierta en el hilo de I/O. */
    private volatile KeystoreSigner key;

    private final JudgeListener listener = new JudgeListener() {
        @Override
        public void onMessage(Message message) {
            if (replaying) {
                return;
            }
            runOnUiThread(() -> vm.onMessage(message));
        }
    };

    private final OnBackPressedCallback blockBack = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {
            // Bloqueado hasta que la central confirme la elección: no hacer nada.
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tiebreak);
        Screen.setup(this);
        setTitle(R.string.tiebreak_title); // TalkBack lo dice al abrir la ventana
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getOnBackPressedDispatcher().addCallback(this, blockBack);
        JudgeRuntime runtime = JudgeRuntime.get(this);
        connection = runtime.connection();
        database = runtime.database();
        cornerNames = new CornerNames(this);
        TiebreakChoice.Signer signer = signer();
        vm = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) new TiebreakViewModel(signer, connection::submit);
            }
        }).get(TiebreakViewModel.class);

        red = findViewById(R.id.tiebreak_red);
        blue = findViewById(R.id.tiebreak_blue);
        setUpOption(red, Esquina.ROJA);
        setUpOption(blue, Esquina.AZUL);
        send = findViewById(R.id.tiebreak_send);
        send.setOnClickListener(v -> vm.submit());
        // «Mantén para enviar» con su acción de TalkBack, que envía sin mantener (WCAG 2.5.7).
        ViewCompat.replaceAccessibilityAction(send, AccessibilityActionCompat.ACTION_CLICK,
                getString(R.string.tiebreak_send_a11y), null);

        vm.ui().observe(this, this::render);
        connection.state().observe(this, this::renderConnection);
        if (savedInstanceState == null) {
            vibrate();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        replaying = true;
        try {
            connection.addListener(listener);
        } finally {
            replaying = false;
        }
        io.execute(() -> {
            SessionEntity session = database.sessionDao().load();
            if (session == null) {
                runOnUiThread(this::finish);
                return;
            }
            TiebreakStatus status = TiebreakStatus.load(database.getOpenHelper().getReadableDatabase(),
                    session.fightId);
            runOnUiThread(() -> {
                seat = session.seat;
                renderBar();
                showNames(session.fightId);
                vm.onSession(session.fightId, session.seat, status);
            });
        });
    }

    @Override
    protected void onStop() {
        connection.removeListener(listener);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        io.shutdown();
        super.onDestroy();
    }

    private void setUpOption(MaterialCardView card, Esquina corner) {
        boolean isRed = corner == Esquina.ROJA;
        TextView label = card.findViewById(R.id.tiebreak_option_label);
        label.setText(isRed ? R.string.tiebreak_red : R.string.tiebreak_blue);
        label.setTextColor(ContextCompat.getColor(this, isRed ? R.color.arena_red : R.color.arena_blue));
        card.findViewById(R.id.tiebreak_option_stripe)
                .setBackgroundColor(ContextCompat.getColor(this, isRed ? R.color.red : R.color.blue));
        card.setContentDescription(label.getText());
        card.setOnClickListener(v -> vm.select(corner));
    }

    private void showNames(String fightId) {
        bindName(red, R.string.tiebreak_red, cornerNames.red(fightId));
        bindName(blue, R.string.tiebreak_blue, cornerNames.blue(fightId));
    }

    private void bindName(MaterialCardView card, int option, String name) {
        TextView view = card.findViewById(R.id.tiebreak_option_name);
        boolean known = name != null && !name.isEmpty();
        view.setText(known ? name : "");
        view.setVisibility(known ? View.VISIBLE : View.GONE);
        card.setContentDescription(known ? getString(R.string.tiebreak_option_a11y, getString(option), name)
                : getString(option));
    }

    private void render(TiebreakUi ui) {
        boolean choosing = ui.phase == TiebreakUi.Phase.CHOOSING;
        bindOption(red, ui.selected == Esquina.ROJA, choosing, R.color.arena_red);
        bindOption(blue, ui.selected == Esquina.AZUL, choosing, R.color.arena_blue);
        send.setEnabled(ui.sendEnabled);
        if (ui.selected == Esquina.ROJA) {
            send.setText(R.string.tiebreak_send_red);
        } else if (ui.selected == Esquina.AZUL) {
            send.setText(R.string.tiebreak_send_blue);
        } else {
            send.setText(R.string.tiebreak_send);
        }
        TextView message = findViewById(R.id.tiebreak_message);
        if (ui.phase == TiebreakUi.Phase.SENDING) {
            message.setText(R.string.tiebreak_sending);
        } else if (ui.phase == TiebreakUi.Phase.SENT) {
            message.setText(R.string.tiebreak_sent);
        } else {
            message.setText(R.string.tiebreak_hint);
        }
        blockBack.setEnabled(!ui.canLeave());
        if (ui.done()) {
            finish();
        }
    }

    private void bindOption(MaterialCardView card, boolean checked, boolean enabled, int color) {
        card.setChecked(checked);
        card.setEnabled(enabled);
        float density = getResources().getDisplayMetrics().density;
        card.setStrokeWidth(Math.round((checked ? 3 : 1) * density));
        card.setStrokeColor(ColorStateList.valueOf(
                ContextCompat.getColor(this, checked ? color : R.color.arena_line)));
        card.setAlpha(enabled || checked ? 1f : 0.6f);
    }

    private void renderConnection(ConnectionState state) {
        online = state.status == ConnectionState.Status.CONNECTED;
        renderBar();
    }

    private void renderBar() {
        TopBar.bind(findViewById(R.id.tiebreak_root), online,
                seat > 0 ? getString(R.string.score_judge, seat) : getString(R.string.status_disconnected));
    }

    private TiebreakChoice.Signer signer() {
        TiebreakChoice.Signer test = signerForTests;
        if (test != null) {
            return test;
        }
        // La llave se abre en el hilo de I/O al abrir la pantalla; al mantener solo se firma.
        io.execute(() -> key = new KeystoreSigner());
        return text -> {
            KeystoreSigner opened = key;
            if (opened == null) {
                opened = new KeystoreSigner();
                key = opened;
            }
            return opened.sign(text);
        };
    }

    private void vibrate() {
        Vibrator vibrator;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager manager = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            vibrator = manager == null ? null : manager.getDefaultVibrator();
        } else {
            vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(VIBRATION_MS, VibrationEffect.DEFAULT_AMPLITUDE));
        }
    }
}
