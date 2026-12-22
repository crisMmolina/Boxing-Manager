package com.sigebox.juez.join;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.textfield.TextInputLayout;
import com.sigebox.core.protocol.CodeInfo;
import com.sigebox.core.protocol.CodeUnknown;
import com.sigebox.core.protocol.JoinUri;
import com.sigebox.core.protocol.Message;
import com.sigebox.juez.R;
import com.sigebox.juez.net.ConnectionState;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeListener;
import com.sigebox.juez.net.JudgeRuntime;
import com.sigebox.juez.terms.TermsActivity;
import com.sigebox.juez.terms.TermsStore;
import java.util.function.Function;

/**
 * Nombre, código de lugar e IP (o el QR, que los llena) → {@code CODE_LOOKUP} → espera de aprobación (spec 004,
 * ADR 0004). Un QR de la forma anterior trae pelea y lugar y se une directo, como antes. Vista v7 (AND-047): el
 * código va en las 6 casillas de {@link CodeBoxes}; la unión no cambia.
 */
public class JoinActivity extends AppCompatActivity {

    /** De dónde sale la conexión; las pruebas la cambian por una sin llave del equipo. */
    static Function<Context, JudgeConnection> connections = context -> JudgeRuntime.get(context).connection();

    /** Nombre y IP ya escritos al volver de una división terminada (mismos textos que {@code NextFightActivity}). */
    public static final String EXTRA_JUDGE_NAME = "judgeName";
    public static final String EXTRA_HOST = "host";

    private EditText name;
    private EditText host;
    private CodeBoxes code;
    private TextView seatLabel;
    private TextView error;
    private Button submit;
    /** QR de la forma anterior (pelea, lugar y token); con el QR nuevo los datos quedan en los campos. */
    private JoinUri legacy;
    /** Se mandó el código y se espera {@code CODE_INFO} o {@code CODE_UNKNOWN}. */
    private JoinRequest looking;
    private boolean codeRejected;
    /** El QR está llenando los campos: no cuenta como escritura a mano. */
    private boolean filling;
    /** Llegó de una división terminada y aún no se escribe el código: el aviso de 6 dígitos esperaría a que escriba. */
    private boolean freshAfterDivision;
    private JudgeConnection listening;
    /** Sin respuesta en este tiempo se avisa; está muy por arriba de los reintentos de la conexión. */
    static final long LOOKUP_TIMEOUT_MS = 10_000;
    /** Huella de la central que traía el QR nuevo; escribir otra IP u otro código la deja de lado. */
    private String scannedPin;
    private boolean lookupFailed;
    private final Handler timeouts = new Handler(Looper.getMainLooper());
    private final Runnable lookupTimeout = this::onLookupTimeout;
    /** Al escribir el sexto dígito se busca solo, en la siguiente vuelta del hilo (no dentro del setText). */
    private final Runnable autoJoin = this::join;
    /** Sexto dígito sin nombre: se muestra el aviso aunque el nombre siga vacío. */
    private boolean askName;

    private final ActivityResultLauncher<Intent> scanLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    onQrScanned(result.getData().getStringExtra(ScanActivity.EXTRA_QR));
                }
            });

    private final JudgeListener codeListener = new JudgeListener() {
        @Override
        public void onState(ConnectionState state) {}

        @Override
        public void onMessage(Message message) {
            if (message instanceof CodeInfo || message instanceof CodeUnknown) {
                runOnUiThread(() -> onCodeAnswer(message));
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!new TermsStore(this).isAccepted()) {
            startActivity(new Intent(this, TermsActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_join);
        com.sigebox.juez.ui.Screen.setup(this);
        com.sigebox.juez.ui.TopBar.bind(findViewById(R.id.join_root), false, getString(R.string.status_disconnected));
        // v7 p2: Unirme no muestra el Wi-Fi tachado de la cabecera; el «?» de ayuda sigue (es hermano del chip).
        findViewById(R.id.top_pill).setVisibility(View.GONE);
        name = findViewById(R.id.join_name);
        host = findViewById(R.id.join_host);
        code = findViewById(R.id.join_code);
        seatLabel = findViewById(R.id.join_seat);
        error = findViewById(R.id.join_error);
        submit = findViewById(R.id.join_submit);
        styleV7();
        // Va antes del watcher común, que llama a render() y ya ve el aviso de nombre.
        code.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (!filling) {
                    freshAfterDivision = false;
                }
                timeouts.removeCallbacks(autoJoin);
                askName = false;
                if (filling || s.length() != JoinRequest.CODE_LENGTH) {
                    return;
                }
                if (text(name).trim().isEmpty()) {
                    askName = true; // el sexto dígito sin nombre: se pide el nombre en vez de buscar
                    name.requestFocus();
                } else {
                    timeouts.post(autoJoin);
                }
            }
        });

        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (!filling && s != name.getText()) {
                    legacy = null; // escribir IP o código a mano deja de lado el QR viejo
                    scannedPin = null;
                }
                if (s == name.getText() && !text(name).isEmpty()) {
                    askName = false;
                }
                codeRejected = false;
                lookupFailed = false;
                render();
            }
        };
        for (EditText field : new EditText[] {name, host, code}) {
            field.addTextChangedListener(watcher);
        }
        findViewById(R.id.join_scan).setOnClickListener(v -> scanLauncher.launch(new Intent(this, ScanActivity.class)));
        submit.setOnClickListener(v -> join());
        prefillAfterDivision();
        render();
    }

    /**
     * v7 §5.8 y §5.14: campos sobre superficie con borde {@code campo} de 12 dp de radio, que pasa a {@code marino}
     * con el foco (en vez del anillo dorado v4); el aviso de error va en superficie con borde {@code linea}.
     */
    private void styleV7() {
        int campo = getColor(R.color.v7_campo);
        int marino = getColor(R.color.v7_texto); // marino en claro; claro en oscuro, donde el marino no se ve
        int superficie = getColor(R.color.v7_superficie);
        float density = getResources().getDisplayMetrics().density;
        float radius = 12 * density;
        ColorStateList strokes = new ColorStateList(
                new int[][] {{android.R.attr.state_focused}, {android.R.attr.state_hovered}, {}},
                new int[] {marino, marino, campo});
        for (int id : new int[] {R.id.join_name_layout, R.id.join_host_layout}) {
            TextInputLayout box = findViewById(id);
            ((View) box.getParent()).setBackground(null); // sin el anillo v4: el borde marino marca el foco
            box.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
            box.setBoxBackgroundColor(superficie);
            box.setBoxStrokeColorStateList(strokes);
            box.setBoxStrokeWidth(Math.round(1.5f * density));
            box.setBoxStrokeWidthFocused(Math.round(2 * density));
            box.setBoxCornerRadii(radius, radius, radius, radius);
        }
        GradientDrawable notice = new GradientDrawable();
        notice.setColor(superficie);
        notice.setCornerRadius(radius);
        notice.setStroke(Math.round(density), getColor(R.color.v7_linea));
        error.setBackground(notice);
    }

    /**
     * Spec 012 §C: al terminar la división vuelven Nombre e IP ya escritos; solo falta el código del nuevo lugar, que
     * queda vacío y con el foco.
     */
    private void prefillAfterDivision() {
        Intent intent = getIntent();
        String judge = intent.getStringExtra(EXTRA_JUDGE_NAME);
        String central = intent.getStringExtra(EXTRA_HOST);
        if (judge == null && central == null) {
            return;
        }
        filling = true;
        if (judge != null) {
            name.setText(judge);
        }
        if (central != null) {
            host.setText(central);
        }
        filling = false;
        freshAfterDivision = true;
        setTitle(R.string.join_after_division_announce); // TalkBack lo anuncia al abrir la ventana
        code.requestFocus();
    }

    @Override
    protected void onDestroy() {
        timeouts.removeCallbacks(lookupTimeout);
        timeouts.removeCallbacks(autoJoin);
        if (listening != null) {
            listening.removeListener(codeListener);
            if (looking != null) {
                listening.stop(); // nadie va a leer la respuesta: no sigue reintentando
            }
        }
        super.onDestroy();
    }

    /** Resultado del escáner (o de una prueba): llena IP y código. Un QR ajeno deja todo como estaba y avisa. */
    public void onQrScanned(String raw) {
        JoinUri uri = QrParser.parse(raw);
        if (uri == null) {
            error.setText(R.string.join_not_sigebox);
            error.setVisibility(View.VISIBLE);
            return;
        }
        filling = true;
        host.setText(uri.port() == JoinRequest.DEFAULT_PORT ? uri.host() : uri.host() + ":" + uri.port());
        code.setText(uri.code() == null ? "" : uri.code());
        filling = false;
        legacy = uri.code() == null ? uri : null;
        scannedPin = uri.code() != null ? uri.certFingerprint() : null;
        render();
    }

    JoinRequest.Result current() {
        if (legacy != null) {
            return JoinRequest.fromQr(legacy, text(name));
        }
        return JoinRequest.withCode(text(host), text(code), text(name), scannedPin);
    }

    private void render() {
        if (legacy != null) {
            seatLabel.setText(getString(R.string.join_seat, legacy.seat(), legacy.fightId()));
            seatLabel.setVisibility(View.VISIBLE);
        } else {
            seatLabel.setVisibility(View.GONE);
        }
        JoinRequest.Result result = current();
        submit.setEnabled(result.error == null && looking == null);
        int message = codeRejected ? R.string.join_code_unknown
                : lookupFailed ? R.string.join_lookup_timeout
                : looking != null ? R.string.join_looking : messageFor(result.error);
        boolean show = message != 0
                && (codeRejected || lookupFailed || looking != null || askName || !text(name).isEmpty())
                && !(freshAfterDivision && message == R.string.join_error_code);
        error.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            error.setText(message);
        }
    }

    private void join() {
        timeouts.removeCallbacks(autoJoin);
        JoinRequest.Result result = current();
        if (result.error != null || looking != null) {
            return;
        }
        JoinRequest request = result.request;
        JudgeConnection connection = connections.apply(this);
        if (listening == null && request.uri.code() != null) {
            listening = connection;
            connection.addListener(codeListener);
        }
        connection.join(request.uri, request.judgeName);
        if (request.uri.code() == null) {
            openWaiting(request.uri.seat(), request.judgeName, null, null); // QR sin código: aún sin esquinas
            return;
        }
        // Con el código, la pelea y el lugar los dice la central; se espera aquí para avisar si no es válido.
        looking = request;
        codeRejected = false;
        lookupFailed = false;
        timeouts.postDelayed(lookupTimeout, LOOKUP_TIMEOUT_MS);
        render();
    }

    private void onCodeAnswer(Message message) {
        JoinRequest request = looking;
        if (request == null || !request.uri.code().equals(code(message))) {
            return;
        }
        looking = null;
        timeouts.removeCallbacks(lookupTimeout);
        if (message instanceof CodeInfo info) {
            openWaiting(info.seat(), request.judgeName, info.redCorner(), info.blueCorner());
        } else {
            codeRejected = true;
        }
        render();
    }

    /** Nadie contestó: se deja de buscar y se puede reintentar; una respuesta tardía ya no cuenta. */
    private void onLookupTimeout() {
        looking = null;
        lookupFailed = true;
        if (listening != null) {
            listening.stop();
        }
        render();
    }

    private static String code(Message message) {
        return message instanceof CodeInfo info ? info.code() : ((CodeUnknown) message).code();
    }

    private void openWaiting(int seat, String judgeName, String red, String blue) {
        startActivity(new Intent(this, WaitingActivity.class)
                .putExtra(WaitingActivity.EXTRA_SEAT, seat)
                .putExtra(WaitingActivity.EXTRA_NAME, judgeName)
                .putExtra(WaitingActivity.EXTRA_RED, red)
                .putExtra(WaitingActivity.EXTRA_BLUE, blue));
    }

    private static int messageFor(JoinRequest.Error error) {
        if (error == null) {
            return 0;
        }
        switch (error) {
            case NAME_EMPTY:
                return R.string.join_error_name_empty;
            case NAME_TOO_LONG:
                return R.string.join_error_name_too_long;
            case HOST_INVALID:
                return R.string.join_error_host;
            case FIGHT_INVALID:
                return R.string.join_error_fight;
            case SEAT_INVALID:
                return R.string.join_error_seat;
            case CODE_INVALID:
                return R.string.join_error_code;
            case NO_SEAT:
            default:
                return 0;
        }
    }

    private static String text(EditText field) {
        return field.getText() == null ? "" : field.getText().toString();
    }
}
