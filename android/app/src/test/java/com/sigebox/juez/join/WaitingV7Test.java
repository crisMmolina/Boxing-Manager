package com.sigebox.juez.join;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.room.Room;

import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionState;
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

import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * AND-048 (spec 013, docs/design/v7.md §8.1 p.3, §5.9 y §6): «Esperando aprobación» v7. TU LUGAR, JUEZ N y
 * «Nombre · Pelea N»; la huella en 4 grupos de 4 que, unidos, son el inicio de {@code DeviceProof.fingerprint}
 * (lo mismo que compara la mesa, plan.md §Threat model: Spoofing); tres puntos que laten salvo con movimiento
 * reducido.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class WaitingV7Test {

    private final Function<Context, JudgeConnection> originalConnections = WaitingActivity.connections;
    private final Function<Context, String> originalDeviceIds = WaitingActivity.deviceIds;
    private Application app;
    private SigeboxDatabase db;
    private String publicKey;

    @Before
    public void setUp() throws Exception {
        app = RuntimeEnvironment.getApplication();
        db = Room.inMemoryDatabaseBuilder(app, SigeboxDatabase.class).allowMainThreadQueries().build();
        JudgeConnection connection = ConnectionTestAccess.newConnection(db);
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        publicKey = DeviceProof.encodePublicKey(gen.generateKeyPair().getPublic());
        WaitingActivity.connections = context -> connection;
        // Lo mismo que KeystoreSigner.deviceId(): la huella de la llave pública del teléfono.
        WaitingActivity.deviceIds = context -> DeviceProof.fingerprint(publicKey);
    }

    @After
    public void tearDown() {
        WaitingActivity.connections = originalConnections;
        WaitingActivity.deviceIds = originalDeviceIds;
        Settings.Global.putFloat(app.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        db.close();
    }

    private WaitingActivity open() {
        WaitingActivity activity = Robolectric.buildActivity(WaitingActivity.class,
                new Intent(app, WaitingActivity.class)
                        .putExtra(WaitingActivity.EXTRA_SEAT, 2)
                        .putExtra(WaitingActivity.EXTRA_NAME, "Laura Méndez")
                        .putExtra(WaitingActivity.EXTRA_FIGHT, "4"))
                .setup().get();
        activity.render(new ConnectionState(ConnectionState.Status.WAITING_APPROVAL, null, null, 0, null));
        return activity;
    }

    private static String text(View root, int id) {
        TextView view = root.findViewById(id);
        assertEquals(View.VISIBLE, view.getVisibility());
        return view.getText().toString();
    }

    private static String shown(TextView view) {
        CharSequence t = view.getText();
        return view.isAllCaps() ? t.toString().toUpperCase(Locale.ROOT) : t.toString();
    }

    @Test
    public void muestraTuLugarJuezNNombreYPelea() {
        WaitingActivity activity = open();

        assertEquals("TU LUGAR", shown(activity.findViewById(R.id.waiting_eyebrow)));
        assertEquals("JUEZ 2", shown(activity.findViewById(R.id.waiting_judge)));
        assertTrue("JUEZ N es encabezado", activity.findViewById(R.id.waiting_judge).isAccessibilityHeading());
        assertEquals("Laura Méndez · Pelea 4", text(activity.findViewById(android.R.id.content), R.id.waiting_seat));
    }

    @Test
    public void laHuellaSeMuestraEnCuatroGruposDeCuatro() {
        assertEquals(List.of("7F3A", "C21E", "09B4", "D85A"), WaitingText.grupos("7F3AC21E09B4D85A"));
        assertEquals(List.of("7F3A", "C21E", "09B4", "D85A"), WaitingText.grupos("7f3ac21e09b4d85a0011ffee"));

        WaitingActivity activity = open();
        ViewGroup grid = activity.findViewById(R.id.waiting_fingerprint_grid);
        assertEquals(View.VISIBLE, grid.getVisibility());
        int[] ids = {R.id.waiting_fp_1, R.id.waiting_fp_2, R.id.waiting_fp_3, R.id.waiting_fp_4};
        for (int id : ids) {
            String group = text(grid, id);
            assertTrue("grupo de 4 hex: " + group, group.matches("[0-9A-F]{4}"));
        }
        // Cuadrícula 2 × 2: dos filas de dos celdas.
        assertEquals(activity.findViewById(R.id.waiting_fp_1).getParent(),
                activity.findViewById(R.id.waiting_fp_2).getParent());
        assertEquals(activity.findViewById(R.id.waiting_fp_3).getParent(),
                activity.findViewById(R.id.waiting_fp_4).getParent());
        assertFalse(activity.findViewById(R.id.waiting_fp_1).getParent()
                .equals(activity.findViewById(R.id.waiting_fp_3).getParent()));
        assertEquals("Huella de este teléfono", text(activity.findViewById(android.R.id.content),
                R.id.waiting_fingerprint_title));
    }

    @Test
    public void losGruposUnidosSonLaHuellaDeDeviceProof() {
        WaitingActivity activity = open();
        View root = activity.findViewById(android.R.id.content);

        String joined = text(root, R.id.waiting_fp_1) + text(root, R.id.waiting_fp_2)
                + text(root, R.id.waiting_fp_3) + text(root, R.id.waiting_fp_4);
        String expected = DeviceProof.fingerprint(publicKey).substring(0, 16).toUpperCase(Locale.ROOT);
        assertEquals(expected, joined);
        // TalkBack lee la huella completa en un solo nodo.
        CharSequence a11y = activity.findViewById(R.id.waiting_fingerprint_grid).getContentDescription();
        assertTrue("la descripción trae los 4 grupos: " + a11y, a11y.toString().replace(" ", "").contains(expected));
    }

    @Test
    public void losPuntosNoSeAnimanConMovimientoReducido() {
        Settings.Global.putFloat(app.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        WaitingActivity normal = open();
        assertEquals("El organizador debe aprobarte en la central.",
                text(normal.findViewById(android.R.id.content), R.id.waiting_body));
        assertTrue("con movimiento normal los puntos laten", normal.dotsAnimating());
        normal.finish();

        Settings.Global.putFloat(app.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
        WaitingActivity reduced = open();
        assertFalse("con movimiento reducido los puntos quedan fijos", reduced.dotsAnimating());
        for (int id : new int[] {R.id.waiting_dot_1, R.id.waiting_dot_2, R.id.waiting_dot_3}) {
            View dot = reduced.findViewById(id);
            assertEquals(View.VISIBLE, dot.getVisibility());
            assertEquals(1f, dot.getAlpha(), 0.001f);
            assertEquals(1f, dot.getScaleX(), 0.001f);
        }
    }
}
