package com.sigebox.juez.score;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.protocol.State;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.DeviceSigner;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.net.JudgeRuntime;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * AND-049 (spec 013, docs/design/v7.md §8.1 «Puntuar»): Puntuar v7 sobre Niebla. Cabecera marino con «PELEA N ·
 * ROUND ABIERTO», «Round N de M» y la barra segmentada (§5.10); las dos esquinas lado a lado (§5.13); «Borrar los
 * dos»; la lista de rounds enviados por este juez (§5.16), sin totales ni ganador; el aviso «Revisa los dos números
 * antes de enviar.» sobre ENVIAR ROUND N marino.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w390dp-h844dp-port-xxhdpi")
public class ScoreV7Test {

    private SigeboxDatabase db;
    private JudgeConnection connection;
    private ScoreActivity activity;

    @Before
    public void setUp() throws Exception {
        Context app = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        DeviceSigner signer = ReflectionHelpers.callConstructor(
                Class.forName("com.sigebox.juez.net.JudgeSessionTest$TestSigner").asSubclass(DeviceSigner.class));
        JudgeRuntime runtime = ReflectionHelpers.callConstructor(JudgeRuntime.class,
                ClassParameter.from(Context.class, app),
                ClassParameter.from(SigeboxDatabase.class, db),
                ClassParameter.from(DeviceSigner.class, signer));
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", runtime);
        connection = runtime.connection();
        SessionEntity session = new SessionEntity();
        session.host = "192.168.43.1";
        session.port = 8765;
        session.fightId = "F4";
        session.seat = 2;
        session.token = "482913";
        session.judgeName = "María López";
        session.approved = true;
        db.sessionDao().save(session);
    }

    @After
    public void tearDown() {
        ReflectionHelpers.setStaticField(JudgeRuntime.class, "instance", null);
        db.close();
    }

    /** Round {@code current} de {@code rounds} abierto, con las tarjetas que este juez ya envió. */
    private void open(int rounds, int current, List<State.OwnCard> cards) {
        Context app = ApplicationProvider.getApplicationContext();
        activity = Robolectric.buildActivity(ScoreActivity.class, new Intent(app, ScoreActivity.class)).setup().get();
        settle();
        ConnectionTestAccess.dispatch(connection, new State("F4", 2, "María López", "Diego Ramírez", "Óscar Villa",
                rounds, EstadoPelea.EN_CURSO, current, EstadoRound.ABIERTO, cards, false));
        settle();
    }

    private int color(int id) {
        return ContextCompat.getColor(activity, id);
    }

    private float dp(float value) {
        return value * activity.getResources().getDisplayMetrics().density;
    }

    private static int top(View view, View ancestor) {
        int y = 0;
        for (View v = view; v != ancestor && v != null; v = (View) v.getParent()) {
            y += v.getTop();
        }
        return y;
    }

    private static int left(View view, View ancestor) {
        int x = 0;
        for (View v = view; v != ancestor && v != null; v = (View) v.getParent()) {
            x += v.getLeft();
        }
        return x;
    }

    private static List<String> texts(View view) {
        List<String> out = new ArrayList<>();
        if (view.getVisibility() != View.VISIBLE) {
            return out;
        }
        if (view instanceof TextView text) {
            out.add(text.getText().toString());
        }
        if (view.getContentDescription() != null) {
            out.add(view.getContentDescription().toString());
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                out.addAll(texts(group.getChildAt(i)));
            }
        }
        return out;
    }

    // --- Niebla ---

    @Test
    public void puntuarSePintaSobreNiebla() {
        open(3, 2, Collections.emptyList());
        View root = activity.findViewById(R.id.score_root);
        assertTrue(root.getBackground() instanceof ColorDrawable);
        assertEquals(color(R.color.v7_fondo), ((ColorDrawable) root.getBackground()).getColor());
        assertEquals("cabecera marino", color(R.color.v7_cabecera),
                ((ColorDrawable) activity.findViewById(R.id.score_header).getBackground()).getColor());
        View bar = activity.findViewById(R.id.top_bar);
        assertEquals("la cabecera sigue a la barra, sin franja de fondo entre las dos",
                top(bar, root) + bar.getHeight(), top(activity.findViewById(R.id.score_header), root));
    }

    // --- Cabecera y barra segmentada ---

    @Test
    public void laBarraTieneUnSegmentoPorRound() {
        open(3, 2, Collections.singletonList(new State.OwnCard(1, 10, 9, EstadoTarjeta.ENVIADA)));
        TextView eyebrow = activity.findViewById(R.id.score_status);
        assertEquals("PELEA F4 · ROUND ABIERTO",
                eyebrow.getTransformationMethod() == null ? eyebrow.getText().toString()
                        : eyebrow.getTransformationMethod().getTransformation(eyebrow.getText(), eyebrow).toString());
        assertEquals("Round 2 de 3", ((TextView) activity.findViewById(R.id.score_round)).getText().toString());

        LinearLayout bar = activity.findViewById(R.id.score_round_bar);
        assertEquals(View.VISIBLE, bar.getVisibility());
        assertEquals("un segmento por round", 3, bar.getChildCount());
        int sent = ScoreActivity.RoundBar.color(activity, ScoreActivity.RoundBar.SENT);
        int current = ScoreActivity.RoundBar.color(activity, ScoreActivity.RoundBar.CURRENT);
        int pending = ScoreActivity.RoundBar.color(activity, ScoreActivity.RoundBar.PENDING);
        assertEquals("el actual en sobre_cabecera", color(R.color.v7_sobre_cabecera), current);
        assertNotEquals(sent, current);
        assertNotEquals(sent, pending);
        assertNotEquals(current, pending);
        assertEquals(sent, segmentColor(bar, 0));
        assertEquals(current, segmentColor(bar, 1));
        assertEquals(pending, segmentColor(bar, 2));
        assertTrue("el actual es más alto (8 dp contra 6 dp)",
                bar.getChildAt(1).getHeight() > bar.getChildAt(0).getHeight());
        assertEquals(Math.round(dp(6)), bar.getChildAt(0).getHeight());
        assertEquals(Math.round(dp(8)), bar.getChildAt(1).getHeight());
        assertEquals("decorativa: el round ya se lee en el texto", View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                bar.getImportantForAccessibility());
    }

    private static int segmentColor(LinearLayout bar, int i) {
        return ((GradientDrawable) bar.getChildAt(i).getBackground()).getColor().getDefaultColor();
    }

    // --- Esquinas lado a lado ---

    @Test
    public void lasDosEsquinasVanLadoALadoConNombreYColor() {
        open(3, 2, Collections.emptyList());
        View root = activity.findViewById(R.id.score_root);
        MaterialCardView red = activity.findViewById(R.id.score_red_card);
        MaterialCardView blue = activity.findViewById(R.id.score_blue_card);
        assertEquals("a la misma altura", top(red, root), top(blue, root));
        assertTrue("roja a la izquierda", left(red, root) + red.getWidth() <= left(blue, root));
        assertEquals("mismo ancho", red.getWidth(), blue.getWidth());
        assertEquals(color(R.color.v7_rojo_suave), red.getCardBackgroundColor().getDefaultColor());
        assertEquals(color(R.color.v7_azul_suave), blue.getCardBackgroundColor().getDefaultColor());

        red.findViewById(R.id.corner_plus).performClick();
        blue.findViewById(R.id.corner_minus).performClick();
        settle();
        int[][] corners = {
            {R.id.score_red_card, R.color.v7_rojo_esquina, R.color.v7_rojo_accion},
            {R.id.score_blue_card, R.color.v7_azul_esquina, R.color.v7_azul_accion},
        };
        String[] names = {"Diego Ramírez", "Óscar Villa"};
        String[] labels = {"ROJA", "AZUL"};
        String[] values = {"10", "9"};
        for (int i = 0; i < 2; i++) {
            View card = activity.findViewById(corners[i][0]);
            TextView value = card.findViewById(R.id.corner_value);
            assertEquals(values[i], value.getText().toString());
            assertEquals("cifra en el color de la esquina", color(corners[i][1]), value.getCurrentTextColor());
            assertEquals("cifra de 88", dp(88), value.getTextSize(), 1f);
            assertNotNull(value.getFontFeatureSettings());
            assertTrue("cifras tabulares", value.getFontFeatureSettings().contains("tnum"));
            TextView name = card.findViewById(R.id.corner_name);
            assertEquals(View.VISIBLE, name.getVisibility());
            assertEquals(names[i], name.getText().toString());
            assertTrue("el nombre va debajo de la cifra", top(name, card) >= top(value, card) + value.getHeight());
            TextView label = card.findViewById(R.id.corner_label);
            assertEquals(labels[i], label.getText().toString().toUpperCase(Locale.ROOT));
            assertEquals(color(corners[i][1]), label.getCurrentTextColor());
            MaterialButton minus = card.findViewById(R.id.corner_minus);
            MaterialButton plus = card.findViewById(R.id.corner_plus);
            for (MaterialButton b : new MaterialButton[] {minus, plus}) {
                assertTrue("botón de " + b.getWidth() + "×" + b.getHeight() + " px",
                        b.getWidth() >= dp(56) - 1 && b.getHeight() >= dp(56) - 1);
                assertTrue("− y + bajo el nombre", top(b, card) >= top(name, card) + name.getHeight());
            }
            assertEquals("el − es blanco", color(R.color.v7_superficie),
                    minus.getBackgroundTintList().getDefaultColor());
            assertEquals("el + en el color de acción de la esquina", color(corners[i][2]),
                    plus.getBackgroundTintList().getDefaultColor());
            assertTrue("el − va a la izquierda del +", left(minus, card) + minus.getWidth() <= left(plus, card));
        }
    }

    // --- Borrar los dos ---

    @Test
    public void borrarLosDosVaciaLasDosEsquinasYDesactivaEnviar() {
        open(3, 2, Collections.emptyList());
        View red = activity.findViewById(R.id.score_red_card);
        View blue = activity.findViewById(R.id.score_blue_card);
        red.findViewById(R.id.corner_plus).performClick();
        blue.findViewById(R.id.corner_minus).performClick();
        settle();
        assertEquals("10", ((TextView) red.findViewById(R.id.corner_value)).getText().toString());
        assertEquals("9", ((TextView) blue.findViewById(R.id.corner_value)).getText().toString());
        View send = activity.findViewById(R.id.score_send);
        assertTrue("con 10 y 9 se puede enviar", send.isEnabled());

        MaterialButton clear = activity.findViewById(R.id.score_clear);
        assertEquals(View.VISIBLE, clear.getVisibility());
        assertEquals("Borrar los dos", clear.getText().toString());
        assertTrue("zona táctil de 48 dp", clear.getHeight() >= dp(48) - 1);
        assertTrue(clear.isEnabled());
        clear.performClick();
        settle();

        String empty = activity.getString(R.string.score_empty);
        assertEquals(empty, ((TextView) red.findViewById(R.id.corner_value)).getText().toString());
        assertEquals(empty, ((TextView) blue.findViewById(R.id.corner_value)).getText().toString());
        assertFalse("Enviar se desactiva", send.isEnabled());
        assertFalse("sin nada que borrar, Borrar los dos se apaga", clear.isEnabled());

        red.findViewById(R.id.corner_plus).performClick();
        settle();
        assertEquals("se vuelve a calificar desde 10", "10",
                ((TextView) red.findViewById(R.id.corner_value)).getText().toString());
    }

    // --- Rounds enviados ---

    @Test
    public void listaLosRoundsEnviadosConSusDosNumerosSinTotales() {
        open(3, 3, Arrays.asList(new State.OwnCard(1, 10, 9, EstadoTarjeta.ENVIADA),
                new State.OwnCard(2, 9, 10, EstadoTarjeta.CORREGIDA)));
        LinearLayout list = activity.findViewById(R.id.score_sent_rounds);
        assertEquals(View.VISIBLE, list.getVisibility());
        assertEquals("una fila por round enviado", 2, list.getChildCount());

        View first = list.getChildAt(0);
        TextView round = first.findViewById(R.id.sent_round_label);
        TextView redNumber = first.findViewById(R.id.sent_round_red);
        TextView blueNumber = first.findViewById(R.id.sent_round_blue);
        assertEquals("Round 1", round.getText().toString());
        assertEquals("10", redNumber.getText().toString());
        assertEquals("9", blueNumber.getText().toString());
        assertEquals(color(R.color.v7_rojo_esquina), redNumber.getCurrentTextColor());
        assertEquals(color(R.color.v7_azul_esquina), blueNumber.getCurrentTextColor());
        assertEquals("✓ verde de enviado", View.VISIBLE, first.findViewById(R.id.sent_round_check).getVisibility());
        assertTrue("filas de 56 dp", first.getHeight() >= dp(56) - 1);
        assertEquals("TalkBack lee la fila entera", "Round 1 enviado: roja 10, azul 9",
                first.getContentDescription().toString());
        assertEquals("Round 2",
                ((TextView) list.getChildAt(1).findViewById(R.id.sent_round_label)).getText().toString());

        // Principio 3: ni totales ni ganador en ninguna parte de la pantalla.
        for (String text : texts(activity.findViewById(R.id.score_root))) {
            String low = text.toLowerCase(Locale.ROOT);
            assertFalse("sin total: " + text, low.contains("total") || text.matches(".*\\b19\\b.*"));
            assertFalse("sin ganador: " + text, low.contains("gana") || low.contains("ganador"));
        }
    }

    // --- Aviso y Enviar ---

    @Test
    public void elAvisoVaSobreEnviarRoundMarinoAbajo() {
        open(3, 2, Collections.emptyList());
        View root = activity.findViewById(R.id.score_root);
        TextView hint = activity.findViewById(R.id.score_review_hint);
        MaterialButton send = activity.findViewById(R.id.score_send);
        assertEquals(View.VISIBLE, hint.getVisibility());
        assertEquals("Revisa los dos números antes de enviar.", hint.getText().toString());
        assertTrue("el aviso va justo encima", top(hint, root) + hint.getHeight() <= top(send, root));
        assertEquals("Enviar round 2", send.getText().toString());
        assertTrue("en mayúsculas", send.isAllCaps());
        assertTrue("alto 56 dp", send.getHeight() >= dp(56) - 1);
        assertTrue("abajo", top(send, root) >= root.getHeight() * 2 / 3);
        assertEquals(dp(16), send.getCornerRadius(), 1f);
        send.setEnabled(true);
        assertEquals("marino", color(R.color.v7_marino),
                send.getBackgroundTintList().getColorForState(new int[] {android.R.attr.state_enabled}, 0));
    }

    private static void settle() {
        for (int i = 0; i < 10; i++) {
            try {
                Thread.sleep(30);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS);
        }
    }
}
