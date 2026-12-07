package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Batch 12, decision 14(5): one prompt, only when it matters, never "sir", and the install command is narrow. */
public class TamilVoiceCheckTest {
    @Test
    public void promptsOnlyWhenTheVoiceIsMissingTamilIsOnAndNobodyWasTold() {
        assertTrue(TamilVoiceCheck.shouldPrompt(false, true, false));
        assertFalse(TamilVoiceCheck.shouldPrompt(true, true, false));
        assertFalse(TamilVoiceCheck.shouldPrompt(false, false, false));
        assertFalse(TamilVoiceCheck.shouldPrompt(false, true, true));
    }

    @Test
    public void theNoticeIsPlainAndHasTheRoute() {
        String m = TamilVoiceCheck.message();
        assertTrue(m, m.contains("Text to speech") && m.contains("Tamil voice") && m.contains("not say this again"));
        assertFalse(m.toLowerCase().matches("(?s).*\\bsir\\b.*"));
    }

    @Test
    public void installCommandIsNarrow() {
        assertTrue(TamilVoiceCheck.isInstallCommand("install Tamil voice"));
        assertTrue(TamilVoiceCheck.isInstallCommand("please download the tamil voice data"));
        assertFalse(TamilVoiceCheck.isInstallCommand("install an app"));
        assertFalse(TamilVoiceCheck.isInstallCommand("tamil voice is nice"));
        assertFalse(TamilVoiceCheck.isInstallCommand(null));
    }
}
