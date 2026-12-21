package com.sigebox.juez.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.room.Room;

import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.State;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.wait.NextFightActivity;

import java.lang.reflect.Field;
import java.util.List;
import java.util.function.Function;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * AND-054 (ADR 0009, spec 013 §Inventario, ref. juez p.8): el club de cada esquina llega en JOIN_APPROVED, STATE y
 * NEXT_FIGHT (CORE-018). {@link CornerNames} lo guarda junto al nombre y la tarjeta de la siguiente pelea lo pone
 * bajo el nombre; sin club (central vieja) la línea no existe y todo se ve como antes.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class CornerClubsTest {

    private Application app;
    private SigeboxDatabase db;
    private JudgeConnection connection;
    private Function<Context, JudgeConnection> original;

    @Before
    @SuppressWarnings("unchecked")
    public void setUp() throws Exception {
        app = RuntimeEnvironment.getApplication();
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        connection = ConnectionTestAccess.newConnection(db);
        original = (Function<Context, JudgeConnection>) connectionsField().get(null);
        connectionsField().set(null, (Function<Context, JudgeConnection>) context -> connection);
    }

    @After
    public void tearDown() throws Exception {
        connectionsField().set(null, original);
        db.close();
    }

    @Test
    public void guardaElClubDeLosTresMensajes() {
        CornerNames names = new CornerNames(app);
        assertTrue(names.remember(new JoinApproved("F1", 2, "María López", "Andrea Soto", "Karla Ruiz", 3,
                "Club Tlalpan", "Box Coyoacán")));
        CornerNames reopened = new CornerNames(app);
        assertEquals("Club Tlalpan", reopened.redClub("F1"));
        assertEquals("Box Coyoacán", reopened.blueClub("F1"));
        assertEquals("Andrea Soto", reopened.red("F1"));

        names.remember(new State("F1", 2, "María López", "Andrea Soto", "Karla Ruiz", 3, EstadoPelea.EN_CURSO, 1,
                EstadoRound.ABIERTO, List.of(), false, null, "Club Iztapalapa", "Box Coyoacán"));
        assertEquals("Club Iztapalapa", new CornerNames(app).redClub("F1"));

        names.remember(new NextFight("F1", "F2", 2, "Roja Dos", "Azul Dos", 3, "Club Tlalpan", null));
        CornerNames next = new CornerNames(app);
        assertEquals("Club Tlalpan", next.redClub("F2"));
        assertNull("sin club azul no hay club azul", next.blueClub("F2"));
        assertEquals("la pelea anterior conserva el suyo", "Club Iztapalapa", next.redClub("F1"));
        assertNull("otra pelea no hereda clubes", next.redClub("F3"));
    }

    @Test
    public void laTarjetaMuestraElClubBajoElNombre() {
        NextFightActivity activity = open();
        ConnectionTestAccess.dispatch(connection,
                new NextFight("4", "5", null, "Andrea Soto", "Karla Ruiz", 3, "Club Tlalpan", "Box Coyoacán"));
        shadowOf(Looper.getMainLooper()).idle();

        TextView redClub = activity.findViewById(R.id.fight_red_club);
        TextView blueClub = activity.findViewById(R.id.fight_blue_club);
        assertEquals(View.VISIBLE, redClub.getVisibility());
        assertEquals("Club Tlalpan", redClub.getText().toString());
        assertEquals(View.VISIBLE, blueClub.getVisibility());
        assertEquals("Box Coyoacán", blueClub.getText().toString());
        assertBelow(activity.findViewById(R.id.fight_red_name), redClub);
        assertBelow(activity.findViewById(R.id.fight_blue_name), blueClub);
    }

    @Test
    public void sinClubNoDejaHueco() {
        // Central vieja: NEXT_FIGHT sin club. La tarjeta es la de antes: el nombre y nada debajo.
        NextFightActivity activity = open();
        ConnectionTestAccess.dispatch(connection, new NextFight("4", "5", null, "Andrea Soto", "Karla Ruiz", 3));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(View.GONE, activity.findViewById(R.id.fight_red_club).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.fight_blue_club).getVisibility());
        assertEquals("Andrea Soto",
                ((TextView) activity.findViewById(R.id.fight_red_name)).getText().toString());

        // Un club que llegó antes no se queda pegado cuando la pelea siguiente no trae.
        ConnectionTestAccess.dispatch(connection,
                new NextFight("5", "6", null, "Roja Tres", "Azul Tres", 3, "Club Tlalpan", null));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(View.VISIBLE, activity.findViewById(R.id.fight_red_club).getVisibility());
        assertEquals("solo con un club, el otro no deja hueco", View.GONE,
                activity.findViewById(R.id.fight_blue_club).getVisibility());
        ConnectionTestAccess.dispatch(connection, new NextFight("6", "7", null, "Roja Cuatro", "Azul Cuatro", 3));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(View.GONE, activity.findViewById(R.id.fight_red_club).getVisibility());

        // La caché tampoco inventa clubes con mensajes viejos, y los nombres siguen como siempre.
        CornerNames names = new CornerNames(app);
        names.remember(new JoinApproved("F9", 1, "María López", "Roja", "Azul", 3));
        names.remember(new NextFight("F8", "F9", 1, "Roja", "Azul", 3, "Club Tlalpan", "Box Coyoacán"));
        names.remember(new State("F9", 1, "María López", "Roja", "Azul", 3, EstadoPelea.EN_CURSO, 1,
                EstadoRound.ABIERTO, List.of(), false));
        CornerNames reopened = new CornerNames(app);
        assertNull(reopened.redClub("F9"));
        assertNull(reopened.blueClub("F9"));
        assertEquals("Roja", reopened.red("F9"));
        assertEquals(Integer.valueOf(3), reopened.rounds("F9"));
    }

    private NextFightActivity open() {
        NextFightActivity activity = Robolectric.buildActivity(NextFightActivity.class,
                new Intent(app, NextFightActivity.class)).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        return activity;
    }

    /** El club va en la misma columna que el nombre, justo después. */
    private static void assertBelow(View name, View club) {
        ViewGroup column = (ViewGroup) name.getParent();
        assertEquals("misma columna", column, club.getParent());
        assertEquals("justo bajo el nombre", column.indexOfChild(name) + 1, column.indexOfChild(club));
    }

    private static Field connectionsField() throws NoSuchFieldException {
        Field field = NextFightActivity.class.getDeclaredField("connections");
        field.setAccessible(true);
        return field;
    }
}
