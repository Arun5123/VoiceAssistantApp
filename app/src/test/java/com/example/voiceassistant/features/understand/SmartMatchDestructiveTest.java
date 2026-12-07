package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import com.example.voiceassistant.features.ConversationRig;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.ConversationState;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

/**
 * P28, golden rule 3: with smart-match confirmation OFF a guessed command still needs its own fresh spoken yes for anything
 * with an outside effect. The guess is re-routed as a {@link ConversationState.Source#DID_YOU_MEAN} answer, so a send, a call
 * or a delete asks its question instead of running off a standing permit, and a "yes" to "Did you mean ...?" is never the yes
 * to the action itself.
 */
@RunWith(RobolectricTestRunner.class)
public class SmartMatchDestructiveTest {
    private Application app;
    private ConversationRig rig;
    private final List<String> guessed = new ArrayList<>();
    private final List<String> acted = new ArrayList<>();

    @Before
    public void setUp() {
        Understand.resetForTests();
        app = RuntimeEnvironment.getApplication();
        ConfigManager.setConfirmSmartMatch(app, false);
        rig = new ConversationRig(app);
    }

    @After
    public void tearDown() {
        ConfigManager.setConfirmSmartMatch(app, true);
        Understand.resetForTests();
        ConversationState.get().resetForTests(null);
    }

    /** Routes a guessed command the way the router does: through the feature registry. */
    private void dispatch(String command) {
        guessed.add(command);
        FeatureRegistry.dispatch(rig, command, true);
        FeatureRegistry.dispatch(rig, command, false);
    }

    @Test
    public void aGuessedDeleteAsksItsOwnQuestionAndDeletesNothing() {
        String messy = "hey jarvis can you please delete all of my saved messages for me";
        assertTrue(Understand.fallback(rig, Understand.asRouted(messy), this::dispatch, () -> {}));
        assertEquals("the phrase should be guessed once: " + guessed, 1, guessed.size());
        assertTrue(guessed.get(0), guessed.get(0).contains("delete"));

        // The feature's own question, not the action.
        assertTrue(rig.last(), rig.last().contains("Shall I delete every message I've saved?"));
        assertFalse(rig.said.toString(), rig.said.contains("Done. I've deleted everything I saved."));
        assertFalse("a guess must not be a live request", ConversationState.get().mayAct("companion"));

        // A no to that question leaves the messages alone.
        rig.user("no");
        assertTrue(rig.last(), rig.last().contains("I'll keep them"));
        assertFalse(rig.said.toString(), rig.said.contains("Done. I've deleted everything I saved."));
    }

    @Test
    public void aGuessedCommandNeverActsOnAStandingPermit() {
        // The confirmation-off call path (SpeechProcessor.confirmThen passes ConfigManager.isConfirmActions() as `ask`): with
        // ask=false Confirm asks the state for a standing permit. A guessed sentence must not provide one.
        final ConversationState.Source[] seen = new ConversationState.Source[1];
        String phrasing = "could you quickly tell me which app is draining my battery";
        assertTrue(Understand.fallback(rig, Understand.asRouted(phrasing), cmd -> {
            seen[0] = ConversationState.get().source();
            Confirm.ask(rig, "call", "Call Ravi?", false, permit -> {
                if (permit.use()) acted.add("CALLED");
            }, new ConversationState.Line("சரி, அழைக்கவில்லை.", "Okay, I won't call."));
        }, () -> {}));

        assertEquals("a guessed command is a Did-you-mean answer", ConversationState.Source.DID_YOU_MEAN, seen[0]);
        assertTrue("nothing may act before the question: " + acted, acted.isEmpty());
        assertTrue(rig.last(), rig.last().contains("Call Ravi?"));

        // Only a fresh yes to that question runs it.
        rig.user("yes");
        assertEquals(acted.toString(), 1, acted.size());
    }
}
