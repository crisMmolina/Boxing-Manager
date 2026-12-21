package com.sigebox.juez.wait;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.room.Room;

import com.google.android.material.card.MaterialCardView;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitRound;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.JudgeConnection;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.function.Function;

/**
 * AND-053 (spec 013, docs/design/v7.md §8.1 p.8 y §5.18): «Espera la siguiente pelea» v7. El aviso verde dice que las
 * tarjetas llegaron solo cuando la bandeja ya no tiene envíos sin {@code ACK}; antes, que se están enviando. La tarjeta
 * de la pelea que sigue lleva «PELEA N · M rounds», ROJA (franja roja) VS AZUL (franja azul) con sus nombres.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class NextFightV7Test {

    private final Function<Context, JudgeConnection> original = NextFightActivity.connections;
    private Application app;
    private SigeboxDatabase db;
    private JudgeConnection connection;

    @Before
    public void setUp() throws Exception {
        app = RuntimeEnvironment.getApplication();
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        connection = ConnectionTestAccess.newConnection(db);
        NextFightActivity.connections = context -> connection;
    }

    @After
    public void tearDown() {
        NextFightActivity.connections = original;
        db.close();
    }

    @Test
    public void conElAckDeLaTarjetaFinalAvisaQueLlegaron() {
        ConnectionTestAccess.dispatch(connection, endedState("4"));

        NextFightActivity activity = open();

        assertEquals("Pelea 4 terminada. Tus tarjetas ya llegaron a la central.", visibleText(activity,
                R.id.next_fight_notice_text));
        assertEquals("check", ((ImageView) activity.findViewById(R.id.next_fight_badge_icon)).getTag());
        assertEquals(color(R.color.v7_verde_suave),
                ((MaterialCardView) activity.findViewById(R.id.next_fight_notice)).getCardBackgroundColor()
                        .getDefaultColor());
        assertEquals(color(R.color.v7_verde),
                ((TextView) activity.findViewById(R.id.next_fight_notice_text)).getCurrentTextColor());
    }

    @Test
    public void sinAckAvisaQueSeEstanEnviando() throws Exception {
        ConnectionTestAccess.dispatch(connection, endedState("4"));
        connection.submit(new SubmitRound("4", 2, 3, 10, 9));
        waitForPending(1);

        NextFightActivity activity = open();

        assertEquals("Pelea 4 terminada. Enviando tus tarjetas a la central…", visibleText(activity,
                R.id.next_fight_notice_text));
        assertEquals("clock", ((ImageView) activity.findViewById(R.id.next_fight_badge_icon)).getTag());
        assertEquals(color(R.color.v7_ambar_suave),
                ((MaterialCardView) activity.findViewById(R.id.next_fight_notice)).getCardBackgroundColor()
                        .getDefaultColor());
    }

    @Test
    public void laTarjetaMuestraPeleaRoundsYLasDosEsquinasConVs() {
        NextFightActivity activity = open();
        assertEquals(View.GONE, activity.findViewById(R.id.fight_card).getVisibility());

        ConnectionTestAccess.dispatch(connection, new NextFight("4", "5", null, "Andrea Soto", "Karla Ruiz", 3));
        shadowOf(Looper.getMainLooper()).idle();

        TextView title = activity.findViewById(R.id.next_fight_title);
        assertEquals("Espera la siguiente pelea", title.getText().toString());
        assertTrue("título en mayúsculas", title.isAllCaps());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.fight_card).getVisibility());
        assertEquals("Pelea 5", visibleText(activity, R.id.fight_title));
        assertEquals("3 rounds", visibleText(activity, R.id.fight_rounds));
        assertEquals("Roja", visibleText(activity, R.id.fight_red_pill));
        assertEquals("Azul", visibleText(activity, R.id.fight_blue_pill));
        assertEquals("Andrea Soto", visibleText(activity, R.id.fight_red_name));
        assertEquals("Karla Ruiz", visibleText(activity, R.id.fight_blue_name));
        assertEquals("VS", visibleText(activity, R.id.fight_vs));
        // Sin club (AND-054 lo trae), la línea bajo el nombre no se ve.
        assertEquals(View.GONE, activity.findViewById(R.id.fight_red_club).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.fight_blue_club).getVisibility());
        assertEquals(color(R.color.v7_rojo_esquina),
                ((TextView) activity.findViewById(R.id.fight_red_pill)).getCurrentTextColor());
        assertEquals(color(R.color.v7_azul_esquina),
                ((TextView) activity.findViewById(R.id.fight_blue_pill)).getCurrentTextColor());
        assertEquals(color(R.color.v7_rojo_esquina), stripe(activity, R.id.fight_red_stripe));
        assertEquals(color(R.color.v7_azul_esquina), stripe(activity, R.id.fight_blue_stripe));
        float dp = activity.getResources().getDisplayMetrics().density;
        assertEquals(4 * dp, activity.findViewById(R.id.fight_red_stripe).getLayoutParams().width, 1f);
        assertEquals(4 * dp, activity.findViewById(R.id.fight_blue_stripe).getLayoutParams().width, 1f);
        // TalkBack lee la tarjeta de una vez, con la pelea, los rounds y las dos esquinas.
        assertEquals("Pelea 5, 3 rounds. Andrea Soto en la esquina roja contra Karla Ruiz en la azul.",
                activity.findViewById(R.id.fight_card).getContentDescription().toString());
    }

    @Test
    public void pideDejarLaAppAbierta() {
        NextFightActivity activity = open();
        assertEquals("La central la abrirá cuando esté lista. Deja la app abierta.",
                visibleText(activity, R.id.next_fight_support));

        NextFightActivity.connections = context -> {
            throw new AssertionError("la sesión ya se borró");
        };
        NextFightActivity ended = Robolectric.buildActivity(NextFightActivity.class,
                new Intent(app, NextFightActivity.class).putExtra(NextFightActivity.EXTRA_EVENT_ENDED, true)
                        .putExtra(NextFightActivity.EXTRA_JUDGE_NAME, "Ana")).setup().get();
        assertEquals("El evento terminó", visibleText(ended, R.id.next_fight_title));
        assertEquals(app.getString(R.string.next_fight_event_ended_support),
                visibleText(ended, R.id.next_fight_support));
    }

    private NextFightActivity open() {
        NextFightActivity activity = Robolectric.buildActivity(NextFightActivity.class,
                new Intent(app, NextFightActivity.class)).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        return activity;
    }

    private void waitForPending(int expected) throws InterruptedException {
        for (int i = 0; i < 200 && connection.current().pendingAcks != expected; i++) {
            Thread.sleep(10);
        }
        assertEquals(expected, connection.current().pendingAcks);
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static State endedState(String fightId) {
        return new State(fightId, 2, "Ana", "Rojo", "Azul", 3, com.sigebox.core.model.EstadoPelea.CERRADA, 3,
                com.sigebox.core.model.EstadoRound.CERRADO, java.util.List.of(), true);
    }

    private int color(int id) {
        return ContextCompat.getColor(app, id);
    }

    private static int stripe(NextFightActivity activity, int id) {
        View view = activity.findViewById(id);
        assertEquals(View.VISIBLE, view.getVisibility());
        return ((ColorDrawable) view.getBackground()).getColor();
    }

    private static String visibleText(NextFightActivity activity, int id) {
        TextView view = activity.findViewById(id);
        assertEquals(View.VISIBLE, view.getVisibility());
        return view.getText().toString();
    }
}
