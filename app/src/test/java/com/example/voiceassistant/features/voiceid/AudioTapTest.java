package com.example.voiceassistant.features.voiceid;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.speech.SpeechRecognizer;

import org.junit.Test;

/** When the conversation check gives up on a recogniser that won't take Jarvis's audio. */
public class AudioTapTest {
    @Test
    public void audioAndClientErrorsBeforeReadingCountAsRefused() {
        assertTrue(AudioTap.refusedAudio(SpeechRecognizer.ERROR_AUDIO, false));
        assertTrue(AudioTap.refusedAudio(SpeechRecognizer.ERROR_CLIENT, false));
    }

    @Test
    public void otherErrorsOrAReadPipeDontCount() {
        assertFalse(AudioTap.refusedAudio(SpeechRecognizer.ERROR_AUDIO, true));
        assertFalse(AudioTap.refusedAudio(SpeechRecognizer.ERROR_NO_MATCH, false));
        assertFalse(AudioTap.refusedAudio(SpeechRecognizer.ERROR_SPEECH_TIMEOUT, false));
        assertFalse(AudioTap.refusedAudio(SpeechRecognizer.ERROR_NETWORK, false));
        assertFalse(AudioTap.refusedAudio(SpeechRecognizer.ERROR_SERVER, false));
    }

    @Test
    public void givesUpAfterAFewAttemptsNotTheFirst() {
        assertTrue(AudioTap.MAX_FAILED_ATTEMPTS >= 2 && AudioTap.MAX_FAILED_ATTEMPTS <= 5);
    }
}
