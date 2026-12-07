package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import com.example.voiceassistant.utils.ConfigManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class SmartWordConfirmSettingTest {
    private Application app;
    private FakeConversation conv;
    private List<String> routed;

    @Before
    public void setUp() {
        Understand.resetForTests();
        app = RuntimeEnvironment.getApplication();
        conv = new FakeConversation(app);
        routed = new ArrayList<>();
    }

    @After
    public void tearDown() {
        Understand.resetForTests();
    }

    @Test
    public void defaultSettingAsksToConfirmSmartMatches() {
        assertTrue(ConfigManager.isConfirmSmartMatch(app));
        String messy = "hey jarvis please check if any apps are unused on my device";
        assertTrue(Understand.fallback(conv, Understand.asRouted(messy), routed::add, () -> {}));
        assertTrue(routed.isEmpty());
        assertNotNull(conv.question);
        assertTrue(conv.question.startsWith("Did you mean:"));
    }

    @Test
    public void turningConfirmOffProceedsDirectlyWithoutAskingDidYouMean() {
        ConfigManager.setConfirmSmartMatch(app, false);
        String messy = "hey jarvis please check if any apps are unused on my device";
        assertTrue(Understand.fallback(conv, Understand.asRouted(messy), routed::add, () -> {}));
        assertNull("should proceed without Did you mean question", conv.question);
        assertEquals(1, routed.size());
    }

    @Test
    public void turningConfirmOffAlsoProceedsDirectlyForCompoundClauses() {
        ConfigManager.setConfirmSmartMatch(app, false);
        String compound = "hey jarvis turn on the flashlight please and also check battery health";
        assertTrue(Understand.fallback(conv, Understand.asRouted(compound), routed::add, () -> {}));
        assertNull(conv.question);
        assertEquals(2, routed.size());
    }

    @Test
    public void intentMatcherAlsoRespectsConfirmSetting() {
        String phrasing = "could you quickly tell me which app is draining my battery";
        ConfigManager.setConfirmSmartMatch(app, true);
        assertTrue(Understand.fallback(conv, Understand.asRouted(phrasing), routed::add, () -> {}));
        assertNotNull(conv.question);
        assertTrue(conv.question.startsWith("Did you mean:"));
        assertTrue(routed.isEmpty());

        conv = new FakeConversation(app);
        ConfigManager.setConfirmSmartMatch(app, false);
        assertTrue(Understand.fallback(conv, Understand.asRouted(phrasing), routed::add, () -> {}));
        assertNull(conv.question);
        assertEquals(1, routed.size());
    }
}
