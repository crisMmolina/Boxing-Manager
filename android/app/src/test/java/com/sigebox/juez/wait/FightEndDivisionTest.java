package com.sigebox.juez.wait;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.sigebox.core.protocol.DivisionEnded;
import com.sigebox.core.protocol.EventEnded;
import com.sigebox.core.protocol.FightClosed;
import com.sigebox.juez.R;
import com.sigebox.juez.data.SessionEntity;
import com.sigebox.juez.net.ConnectionState;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAccessibilityManager;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Spec 012 §C / ADR 0008 §3: al terminar su división el teléfono entrega lo pendiente y vuelve a Unirse. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class FightEndDivisionTest {
    private static final String JOIN = "com.sigebox.juez.join.JoinActivity";

    private final List<String> calls = new ArrayList<>();
    private SessionEntity session;
    private int pending;
    private FightEndFlow flow;
    private Application app;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        session = new SessionEntity();
        session.host = "192.168.43.1";
        session.port = 8765;
        session.fightId = "F1";
        session.judgeName = "Ana";
        session.approved = true;
        flow = new FightEndFlow(() -> session, () -> {
            session = null;
            calls.add("clear");
        }, () -> pending, () -> calls.add("stop"), new FightEndFlow.Screens() {
            @Override
            public void waitNextFight() {
                calls.add("wait");
            }

            @Override
            public void eventEnded(String judgeName) {
                calls.add("ended:" + judgeName);
            }

            @Override
            public void divisionEnded(String judgeName, String host, String division) {
                calls.add("division:" + judgeName + "|" + host + "|" + division);
            }
        });
    }

    @Test
    public void divisionEndedWithNothingPendingErasesTheSessionAndOpensTheNotice() {
        flow.onMessage(new DivisionEnded("F1", "Peso mosca"));

        assertNull(session);
        assertEquals(List.of("clear", "stop", "division:Ana|192.168.43.1|Peso mosca"), calls);
    }

    @Test
    public void pendingSendsAreDeliveredBeforeLeavingTheDivision() {
        pending = 1;
        flow.onMessage(new DivisionEnded("F1", "Peso mosca"));
        flow.onState(pendingState(1));
        assertNotNull(session);
        assertEquals(List.of(), calls);

        pending = 0;
        flow.onState(pendingState(0));
        flow.onState(pendingState(0));

        assertNull(session);
        assertEquals(List.of("clear", "stop", "division:Ana|192.168.43.1|Peso mosca"), calls);
    }

    @Test
    public void aStateThatDisagreesWithTheOutboxDoesNotReleaseTheDivisionNotice() {
        pending = 1;
        flow.onMessage(new DivisionEnded("F1", "Peso mosca"));

        flow.onState(pendingState(0));

        assertNotNull(session);
        assertEquals(List.of(), calls);
    }

    @Test
    public void theHostKeepsItsPortWhenItIsNotTheDefaultOne() {
        session.host = "10.0.0.5";
        session.port = 9000;

        flow.onMessage(new DivisionEnded("F1", "Peso mosca"));

        assertEquals(List.of("clear", "stop", "division:Ana|10.0.0.5:9000|Peso mosca"), calls);
    }

    @Test
    public void divisionEndedWithoutSessionDoesNothing() {
        session = null;

        flow.onMessage(new DivisionEnded("F1", "Peso mosca"));

        assertEquals(List.of(), calls);
    }

    /** Un teléfono sin lugar en la última pelea conserva una pelea anterior en la sesión. */
    @Test
    public void divisionEndedAppliesEvenIfTheSessionHasAnOlderFight() {
        flow.onMessage(new DivisionEnded("F7", "Peso mosca"));

        assertEquals(List.of("clear", "stop", "division:Ana|192.168.43.1|Peso mosca"), calls);
    }

    @Test
    public void theDivisionNoticeWinsOverTheDeferredWaitScreen() {
        pending = 1;
        flow.onMessage(new FightClosed("F1"));
        flow.onMessage(new DivisionEnded("F1", "Peso mosca"));

        pending = 0;
        flow.onState(pendingState(0));

        assertEquals(List.of("clear", "stop", "division:Ana|192.168.43.1|Peso mosca"), calls);
    }

    @Test
    public void theEndOfTheEventWinsOverTheDivisionNotice() {
        pending = 1;
        flow.onMessage(new DivisionEnded("F1", "Peso mosca"));
        flow.onMessage(new EventEnded("F1"));

        pending = 0;
        flow.onState(pendingState(0));

        assertEquals(List.of("clear", "stop", "ended:Ana"), calls);
    }

    @Test
    public void theNoticeShowsTheTitleTheDivisionAndHowToJoinTheNext() {
        TextView title = title(open(divisionIntent()));

        assertEquals("Terminó tu división", title.getText().toString());
        TextView division = (TextView) title.getRootView().findViewById(R.id.next_fight_corners);
        assertEquals(View.VISIBLE, division.getVisibility());
        assertEquals("Peso mosca", division.getText().toString());
        TextView support = (TextView) title.getRootView().findViewById(R.id.next_fight_support);
        assertEquals("Únete con el código de tu lugar en la siguiente división.", support.getText().toString());
        assertEquals(View.VISIBLE, title.getRootView().findViewById(R.id.next_fight_back).getVisibility());
    }

    @Test
    public void talkBackReadsTheWholeNoticeWhenItOpens() {
        TextView title = title(open(divisionIntent()));

        assertEquals(ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE, ViewCompat.getAccessibilityLiveRegion(title));
        assertEquals("Terminó tu división. Peso mosca. Únete con el código de tu lugar en la siguiente división.",
                title.getContentDescription().toString());
    }

    @Test
    public void theNoticeDoesNotNeedTheConnection() {
        NextFightActivity.connections = context -> {
            throw new AssertionError("la sesión ya se borró");
        };
        try {
            open(divisionIntent());
        } finally {
            NextFightActivity.connections = context -> com.sigebox.juez.net.JudgeRuntime.get(context).connection();
        }
    }

    @Test
    public void theButtonReturnsToJoinWithTheNameAndTheHost() {
        NextFightActivity activity = open(divisionIntent());

        activity.findViewById(R.id.next_fight_back).performClick();

        assertBackToJoin();
    }

    @Test
    public void returnsToJoinByItself() {
        open(divisionIntent());
        assertNull(shadowOf(app).getNextStartedActivity());

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(NextFightActivity.BACK_TO_JOIN_MS));

        assertBackToJoin();
    }

    @Test
    public void theScreensOfTheFlowOpenTheNoticeWithEverythingJoinNeeds() {
        NextFightActivity.screens(app).divisionEnded("Ana", "192.168.43.1", "Peso mosca");

        Intent opened = shadowOf(app).getNextStartedActivity();
        assertEquals(NextFightActivity.class.getName(), opened.getComponent().getClassName());
        assertEquals("Ana", opened.getStringExtra(NextFightActivity.EXTRA_JUDGE_NAME));
        assertEquals("192.168.43.1", opened.getStringExtra(NextFightActivity.EXTRA_HOST));
        assertEquals("Peso mosca", opened.getStringExtra(NextFightActivity.EXTRA_DIVISION));
        assertTrue((opened.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0);
    }

    /** TalkBack lee el aviso entero desde el título: los otros dos textos no se leen una segunda vez. */
    @Test
    public void theDivisionAndTheSupportAreNotReadTwiceByTalkBack() {
        TextView title = title(open(divisionIntent()));
        View root = title.getRootView();

        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,
                root.findViewById(R.id.next_fight_corners).getImportantForAccessibility());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,
                root.findViewById(R.id.next_fight_support).getImportantForAccessibility());
        assertTrue(title.getImportantForAccessibility() != View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Test
    public void theEventEndedNoticeKeepsItsTextsReadableByTalkBack() {
        NextFightActivity activity = open(new Intent(app, NextFightActivity.class)
                .putExtra(NextFightActivity.EXTRA_EVENT_ENDED, true)
                .putExtra(NextFightActivity.EXTRA_JUDGE_NAME, "Ana"));

        assertTrue(activity.findViewById(R.id.next_fight_support).getImportantForAccessibility()
                != View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Con texto grande o ajuste de «tiempo para actuar» el aviso tarda más en leerse: se usa el tiempo recomendado. */
    @Test
    public void returnsToJoinAfterTheRecommendedTimeoutNotBefore() {
        accessibility().setNonInteractiveUiTimeout(12_000);
        accessibility().setInteractiveUiTimeout(12_000);
        open(divisionIntent());

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(NextFightActivity.BACK_TO_JOIN_MS + 1_000));
        assertNull(shadowOf(app).getNextStartedActivity());

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(8_000));
        assertBackToJoin();
    }

    /** Con TalkBack (exploración táctil) no se va sola: el botón «Volver a Unirse» queda. */
    @Test
    public void withTalkBackItDoesNotReturnByItselfButTheButtonStillWorks() {
        accessibility().setTouchExplorationEnabled(true);
        NextFightActivity activity = open(divisionIntent());

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(120));
        assertNull(shadowOf(app).getNextStartedActivity());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.next_fight_back).getVisibility());

        activity.findViewById(R.id.next_fight_back).performClick();
        assertBackToJoin();
    }

    private ShadowAccessibilityManager accessibility() {
        return shadowOf((AccessibilityManager) app.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE));
    }

    private void assertBackToJoin() {
        Intent opened = shadowOf(app).getNextStartedActivity();
        assertNotNull(opened);
        assertEquals(JOIN, opened.getComponent().getClassName());
        assertEquals("Ana", opened.getStringExtra(NextFightActivity.EXTRA_JUDGE_NAME));
        assertEquals("192.168.43.1", opened.getStringExtra(NextFightActivity.EXTRA_HOST));
    }

    private Intent divisionIntent() {
        return new Intent(app, NextFightActivity.class)
                .putExtra(NextFightActivity.EXTRA_DIVISION, "Peso mosca")
                .putExtra(NextFightActivity.EXTRA_JUDGE_NAME, "Ana")
                .putExtra(NextFightActivity.EXTRA_HOST, "192.168.43.1");
    }

    private static NextFightActivity open(Intent intent) {
        return Robolectric.buildActivity(NextFightActivity.class, intent).setup().get();
    }

    private static TextView title(NextFightActivity activity) {
        return activity.findViewById(R.id.next_fight_title);
    }

    private static ConnectionState pendingState(int pendingAcks) {
        return new ConnectionState(ConnectionState.Status.DISCONNECTED, null, null, pendingAcks, null);
    }
}
