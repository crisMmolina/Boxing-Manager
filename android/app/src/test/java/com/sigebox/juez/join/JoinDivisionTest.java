package com.sigebox.juez.join;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.widget.EditText;

import androidx.test.core.app.ApplicationProvider;

import com.sigebox.juez.R;
import com.sigebox.juez.terms.TermsStore;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Spec 012 §C: al volver de «Terminó tu división», Unirse trae Nombre e IP escritos y el Código vacío con el foco. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class JoinDivisionTest {

    @Before
    public void setUp() {
        new TermsStore(ApplicationProvider.getApplicationContext()).accept();
    }

    @Test
    public void returnsWithTheNameAndTheHostAlreadyWrittenAndTheCodeEmptyAndFocused() {
        JoinActivity activity = open(new Intent(ApplicationProvider.getApplicationContext(), JoinActivity.class)
                .putExtra(JoinActivity.EXTRA_JUDGE_NAME, "Ana López")
                .putExtra(JoinActivity.EXTRA_HOST, "192.168.43.1"));

        assertEquals("Ana López", text(activity, R.id.join_name));
        assertEquals("192.168.43.1", text(activity, R.id.join_host));
        assertEquals("", text(activity, R.id.join_code));
        assertTrue(activity.findViewById(R.id.join_code).hasFocus());
    }

    @Test
    public void aNonDefaultPortComesWrittenInTheHost() {
        JoinActivity activity = open(new Intent(ApplicationProvider.getApplicationContext(), JoinActivity.class)
                .putExtra(JoinActivity.EXTRA_JUDGE_NAME, "Ana")
                .putExtra(JoinActivity.EXTRA_HOST, "10.0.0.5:9000"));

        assertEquals("10.0.0.5:9000", text(activity, R.id.join_host));
    }

    @Test
    public void withoutExtrasTheFieldsStayEmptyAsBefore() {
        JoinActivity activity = open(new Intent(ApplicationProvider.getApplicationContext(), JoinActivity.class));

        assertEquals("", text(activity, R.id.join_name));
        assertEquals("", text(activity, R.id.join_host));
        assertEquals("", text(activity, R.id.join_code));
    }

    private static JoinActivity open(Intent intent) {
        return Robolectric.buildActivity(JoinActivity.class, intent).setup().get();
    }

    private static String text(JoinActivity activity, int id) {
        return ((EditText) activity.findViewById(id)).getText().toString();
    }
}
