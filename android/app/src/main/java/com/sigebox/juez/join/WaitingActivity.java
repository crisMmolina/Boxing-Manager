package com.sigebox.juez.join;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.sigebox.juez.R;
import com.sigebox.juez.net.ConnectionState;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.net.KeystoreSigner;
import com.sigebox.juez.ui.Motion;
import com.sigebox.juez.ui.TopBar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * "Esperando aprobación" hasta {@code JOIN_APPROVED} (→ puntuación) o {@code JOIN_REJECTED} (→ motivo).
 * v7 (AND-048, docs/design/v7.md §8.1 p.3): TU LUGAR · JUEZ N · «Nombre · Pelea N», la huella en 4 grupos de 4 y
 * tres puntos que laten mientras el organizador aprueba; el reloj ámbar va en la barra.
 */
public class WaitingActivity extends AppCompatActivity {
    public static final String EXTRA_SEAT = "seat";
    public static final String EXTRA_NAME = "name";
    /** Esquinas de CODE_INFO para la tarjeta de pelea (AND-030); pueden faltar. */
    public static final String EXTRA_RED = "red";
    public static final String EXTRA_BLUE = "blue";
    /** Número de pelea para «Nombre · Pelea N» (v7); opcional: CODE_INFO aún no lo trae y sin él va solo el nombre. */
    public static final String EXTRA_FIGHT = "fight";
    /** La pantalla de puntuación la crea AND-005; se abre por nombre para no depender de ella. */
    static final String SCORE_ACTIVITY = "com.sigebox.juez.score.ScoreActivity";
    /** v7 §6: pulso de 1,2 s por punto, con 200 ms de desfase entre uno y el siguiente. */
    static final long DOT_PULSE_MS = 1_200;
    static final long DOT_STAGGER_MS = 200;

    /** Las pruebas pasan una conexión sin red; Robolectric no tiene AndroidKeyStore. */
    static Function<Context, JudgeConnection> connections = c -> JudgeRuntime.get(c).connection();
    /** La huella del teléfono ({@code DeviceProof.fingerprint} de su llave pública). */
    static Function<Context, String> deviceIds = c -> new KeystoreSigner().deviceId();

    private JudgeConnection connection;
    private com.sigebox.juez.ui.CornerNames cornerNames;
    private com.sigebox.juez.ui.StillThereDialog stillThere;
    private final List<ObjectAnimator> pulses = new ArrayList<>();
    /** JOIN_APPROVED trae los nombres de los boxeadores; se guardan para la pantalla de puntuación (DESIGN v3 §5.2). */
    private final com.sigebox.juez.net.JudgeListener namesListener = new com.sigebox.juez.net.JudgeListener() {
        @Override
        public void onMessage(com.sigebox.core.protocol.Message message) {
            cornerNames.remember(message);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_waiting);
        com.sigebox.juez.ui.Screen.setup(this);
        int seatNumber = getIntent().getIntExtra(EXTRA_SEAT, 0);
        String name = getIntent().getStringExtra(EXTRA_NAME);
        String fight = getIntent().getStringExtra(EXTRA_FIGHT);
        TextView judge = findViewById(R.id.waiting_judge);
        judge.setText(getString(R.string.waiting_v7_juez, seatNumber));
        TextView seat = findViewById(R.id.waiting_seat);
        seat.setText(fight == null || fight.isEmpty() ? (name == null ? "" : name)
                : getString(R.string.waiting_v7_nombre_pelea, name, fight));
        com.sigebox.juez.ui.FightCard.bind(getWindow().getDecorView(),
                getIntent().getStringExtra(EXTRA_RED), getIntent().getStringExtra(EXTRA_BLUE), null);
        bindFingerprint(deviceIds.apply(this));
        bindDots();
        Button cancel = findViewById(R.id.waiting_cancel);
        cancel.setOnClickListener(v -> finish());
        connection = connections.apply(this);
        cornerNames = new com.sigebox.juez.ui.CornerNames(this);
        connection.state().observe(this, this::render);
    }

    @Override
    protected void onStart() {
        super.onStart();
        connection.addListener(namesListener);
        if (stillThere == null) {
            stillThere = new com.sigebox.juez.ui.StillThereDialog(this, () -> false);
        }
        stillThere.start();
    }

    @Override
    protected void onStop() {
        connection.removeListener(namesListener);
        stillThere.stop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        stopDots();
        super.onDestroy();
    }

    /** v7 §5.9: cuatro celdas sobre {@code fondo}, radio 12; TalkBack lee los cuatro grupos en un solo nodo. */
    private void bindFingerprint(String fingerprint) {
        List<String> groups = WaitingText.grupos(fingerprint);
        int[] ids = {R.id.waiting_fp_1, R.id.waiting_fp_2, R.id.waiting_fp_3, R.id.waiting_fp_4};
        for (int i = 0; i < ids.length; i++) {
            TextView cell = findViewById(ids[i]);
            cell.setText(groups.get(i));
            cell.setBackground(rounded(R.color.v7_fondo, 12));
        }
        String joined = String.join(" ", groups);
        findViewById(R.id.waiting_fingerprint_grid)
                .setContentDescription(getString(R.string.waiting_v7_huella_a11y, joined));
        TextView legacy = findViewById(R.id.waiting_fingerprint);
        legacy.setText(getString(R.string.waiting_fingerprint, shortFingerprint(fingerprint)));
    }

    /** Rojo, gris y azul: las dos esquinas con el ring en medio (v7 §4.1). */
    private void bindDots() {
        int[] ids = {R.id.waiting_dot_1, R.id.waiting_dot_2, R.id.waiting_dot_3};
        int[] colors = {R.color.v7_rojo_esquina, R.color.v7_campo, R.color.v7_azul_esquina};
        for (int i = 0; i < ids.length; i++) {
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(ContextCompat.getColor(this, colors[i]));
            findViewById(ids[i]).setBackground(dot);
        }
    }

    /** v7 §6: con movimiento reducido no hay latido; los puntos quedan fijos y el texto da el mismo estado. */
    private void startDots() {
        if (!pulses.isEmpty() || Motion.animationsOff(this)) {
            return;
        }
        int[] ids = {R.id.waiting_dot_1, R.id.waiting_dot_2, R.id.waiting_dot_3};
        for (int i = 0; i < ids.length; i++) {
            ObjectAnimator pulse = ObjectAnimator.ofPropertyValuesHolder(findViewById(ids[i]),
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.35f, 1f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.35f, 1f),
                    PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.4f, 1f));
            pulse.setDuration(DOT_PULSE_MS);
            pulse.setStartDelay(i * DOT_STAGGER_MS);
            pulse.setInterpolator(AnimationUtils.loadInterpolator(this, R.anim.motion_curve));
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.start();
            pulses.add(pulse);
        }
    }

    private void stopDots() {
        for (ObjectAnimator pulse : pulses) {
            pulse.cancel();
        }
        pulses.clear();
        for (int id : new int[] {R.id.waiting_dot_1, R.id.waiting_dot_2, R.id.waiting_dot_3}) {
            View dot = findViewById(id);
            if (dot != null) {
                dot.setScaleX(1f);
                dot.setScaleY(1f);
                dot.setAlpha(1f);
            }
        }
    }

    /** Los puntos de espera tienen su latido en marcha (se cancela al rechazo y al cerrar). */
    boolean dotsAnimating() {
        return !pulses.isEmpty();
    }

    void render(ConnectionState state) {
        boolean rejected = state.status == ConnectionState.Status.REJECTED;
        boolean disconnected = state.status == ConnectionState.Status.DISCONNECTED;
        // v7 §5.7: reloj ámbar mientras se espera; Wi-Fi tachado sin conexión o tras el rechazo.
        TopBar.Estado estado = disconnected || rejected ? TopBar.Estado.SIN_CONEXION
                : state.status == ConnectionState.Status.CONNECTED ? TopBar.Estado.CONECTADO
                : TopBar.Estado.ESPERANDO;
        TopBar.bind(getWindow().getDecorView(), estado,
                getString(R.string.waiting_v7_juez, getIntent().getIntExtra(EXTRA_SEAT, 0)));
        // JUEZ N ya es el título de la pantalla: la barra no lo repite (queda en la etiqueta de TalkBack).
        findViewById(R.id.top_judge).setVisibility(View.GONE);
        TextView status = findViewById(R.id.waiting_status);
        status.setText(WaitingText.forState(state));
        status.setVisibility(rejected || disconnected ? View.VISIBLE : View.GONE);
        status.setBackground(rounded(rejected ? R.color.v7_ambar_suave : R.color.v7_gris_suave, 12));
        status.setTextColor(ContextCompat.getColor(this, rejected ? R.color.v7_ambar : R.color.v7_gris));
        findViewById(R.id.waiting_fingerprint_card).setVisibility(rejected ? View.GONE : View.VISIBLE);
        findViewById(R.id.waiting_dots_row).setVisibility(rejected ? View.GONE : View.VISIBLE);
        TextView body = findViewById(R.id.waiting_body);
        body.setText(R.string.waiting_body); // qué hacer, en una frase (spec 003)
        if (rejected) {
            stopDots();
        } else {
            startDots();
        }
        Button cancel = findViewById(R.id.waiting_cancel);
        cancel.setText(rejected ? R.string.waiting_back : R.string.waiting_cancel);
        if (state.status == ConnectionState.Status.CONNECTED) {
            startActivity(new Intent().setClassName(this, SCORE_ACTIVITY)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        }
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(ContextCompat.getColor(this, color));
        shape.setCornerRadius(radiusDp * getResources().getDisplayMetrics().density);
        return shape;
    }

    /** Los primeros 8 caracteres en dos grupos ("AB12 CD34"): lo que el organizador compara en la central. */
    static String shortFingerprint(String fingerprint) {
        String upper = fingerprint.toUpperCase(Locale.ROOT);
        return upper.substring(0, 4) + " " + upper.substring(4, 8);
    }
}
