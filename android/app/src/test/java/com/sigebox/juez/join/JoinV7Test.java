package com.sigebox.juez.join;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.res.ColorStateList;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;
import android.widget.TextView;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.button.MaterialButton;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SigeboxDatabase;
import com.sigebox.juez.net.ConnectionTestAccess;
import com.sigebox.juez.net.JudgeConnection;
import com.sigebox.juez.terms.TermsStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

/**
 * AND-047 (spec 013, docs/design/v7.md §8.1 p.2): Unirme v7. Aviso ámbar del Wi‑Fi, «Escanear QR» en rojo,
 * separador «o escribe los datos», Nombre, «Código de 6 dígitos» en 6 casillas, «IP de la central» y Unirme
 * marino. La unión (CODE_LOOKUP, JOIN, firma) no cambia: Unirme manda el mismo {@code JoinRequest} de antes.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class JoinV7Test {

    private JoinActivity activity;
    private EditText name;
    private EditText host;
    private CodeBoxes code;
    private MaterialButton submit;
    private SigeboxDatabase db;
    private JudgeConnection connection;

    @Before
    public void setUp() throws Exception {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), SigeboxDatabase.class)
                .allowMainThreadQueries()
                .build();
        connection = ConnectionTestAccess.newConnection(db);
        JoinActivity.connections = context -> connection;
        new TermsStore(ApplicationProvider.getApplicationContext()).accept();
        activity = Robolectric.buildActivity(JoinActivity.class).setup().get();
        name = activity.findViewById(R.id.join_name);
        host = activity.findViewById(R.id.join_host);
        code = activity.findViewById(R.id.join_code);
        submit = activity.findViewById(R.id.join_submit);
    }

    @After
    public void tearDown() {
        JoinActivity.connections = context -> com.sigebox.juez.net.JudgeRuntime.get(context).connection();
        connection.stop();
        db.close();
    }

    private static void collect(View view, List<View> out) {
        if (view.getVisibility() != View.VISIBLE) {
            return;
        }
        out.add(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), out);
            }
        }
    }

    /** Los textos visibles de la pantalla, en orden de lectura. */
    private List<String> texts() {
        List<View> views = new ArrayList<>();
        collect(activity.findViewById(R.id.join_root), views);
        List<String> out = new ArrayList<>();
        for (View v : views) {
            if (v instanceof TextView t && !(v instanceof EditText) && t.getText().length() > 0) {
                out.add(t.getText().toString());
            }
        }
        return out;
    }

    private int indexOf(List<String> texts, String text) {
        int i = texts.indexOf(text);
        assertTrue("falta «" + text + "» en " + texts, i >= 0);
        return i;
    }

    @Test
    public void laPantallaTieneElAvisoElQrYLosCamposEnOrden() {
        List<String> t = texts();
        int aviso = indexOf(t, "Primero conéctate al Wi‑Fi de la función.");
        int scan = indexOf(t, "Escanear QR");
        int separador = indexOf(t, "o escribe los datos");
        int nombre = indexOf(t, "Nombre");
        int codigo = indexOf(t, "Código de 6 dígitos");
        int ip = indexOf(t, "IP de la central");
        int unirme = indexOf(t, "Unirme");
        assertTrue(t.toString(), aviso < scan && scan < separador && separador < nombre && nombre < codigo
                && codigo < ip && ip < unirme);
        assertEquals("el código es un CodeBoxes de 6 casillas", 6, CodeBoxes.BOXES);
        assertEquals(View.VISIBLE, code.getVisibility());
    }

    @Test
    public void avisoAmbarEscanearRojoYUnirmeMarino() {
        View aviso = activity.findViewById(R.id.join_wifi_notice);
        assertEquals(activity.getColor(R.color.v7_ambar_suave),
                ((com.google.android.material.card.MaterialCardView) aviso).getCardBackgroundColor()
                        .getDefaultColor());
        MaterialButton scan = activity.findViewById(R.id.join_scan);
        assertEquals(activity.getColor(R.color.v7_rojo_accion), tint(scan, true));
        assertEquals(activity.getColor(R.color.v7_sobre), scan.getCurrentTextColor());
        assertEquals(activity.getColor(R.color.v7_marino), tint(submit, true));
        assertEquals("Unirme es llena", 0, submit.getStrokeWidth());
    }

    private static int tint(MaterialButton b, boolean enabled) {
        ColorStateList list = b.getBackgroundTintList();
        int[] state = enabled ? new int[] {android.R.attr.state_enabled} : new int[] {-android.R.attr.state_enabled};
        return list.getColorForState(state, list.getDefaultColor());
    }

    @Test
    public void unirmeMandaElMismoCodigoQueAntes() {
        name.setText("Laura Méndez");
        host.setText("192.168.43.10");
        InputConnection keyboard = code.onCreateInputConnection(new EditorInfo());
        for (char c : "48291".toCharArray()) {
            keyboard.commitText(String.valueOf(c), 1);
        }
        assertFalse("con 5 dígitos aún no", submit.isEnabled());
        keyboard.commitText("3", 1);

        JoinRequest expected = JoinRequest.withCode("192.168.43.10", "482913", "Laura Méndez", null).request;
        JoinRequest actual = activity.current().request;
        assertEquals(expected.uri, actual.uri);
        assertEquals(expected.judgeName, actual.judgeName);
        assertEquals("482913", actual.uri.code());
        assertNull(actual.uri.fightId());

        submit.performClick();
        shadowOf(Looper.getMainLooper()).idle();
        TextView error = activity.findViewById(R.id.join_error);
        assertEquals("se manda CODE_LOOKUP y se espera la central", activity.getString(R.string.join_looking),
                error.getText().toString());
    }

    @Test
    public void unQrEscaneadoLlenaLasCasillas() {
        activity.onQrScanned("sigebox://join?h=192.168.43.10&p=8765&c=482913");
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < CodeBoxes.BOXES; i++) {
            digits.append(code.digitAt(i));
        }
        assertEquals("482913", digits.toString());
        assertEquals("192.168.43.10", host.getText().toString());
        name.setText("Ana");
        assertTrue(submit.isEnabled());
    }
}
