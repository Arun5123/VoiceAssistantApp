package com.example.voiceassistant.features.listenviz;

import static org.junit.Assert.*;

import com.example.voiceassistant.features.listenviz.ListenState.S;

import org.junit.Test;

public class ListenVizTest {
    private long now = 1_000_000L;
    private final ListenMachine m = new ListenMachine(() -> now);

    @Test
    public void normalTurn() {
        assertEquals(S.IDLE, m.state());
        assertTrue(m.set(S.WAKE_WORD_STANDBY));
        assertTrue(m.set(S.LISTENING));
        assertEquals(S.LISTENING, m.state());
        assertTrue(m.set(S.THINKING));
        assertTrue(m.set(S.SPEAKING));
        assertFalse(m.set(S.SPEAKING));
        m.set(S.WAKE_WORD_STANDBY);
        assertEquals(S.WAKE_WORD_STANDBY, m.state());
    }

    @Test
    public void staleStatesFallBackToResting() {
        m.set(S.WAKE_WORD_STANDBY);
        m.set(S.LISTENING);
        now += ListenMachine.LISTEN_STALE_MS + 1;
        assertEquals(S.WAKE_WORD_STANDBY, m.state());
        m.set(S.THINKING);
        now += ListenMachine.THINK_STALE_MS + 1;
        assertEquals(S.WAKE_WORD_STANDBY, m.state());
    }

    @Test
    public void rmsKeepsListeningAlive() {
        m.set(S.LISTENING);
        for (int i = 0; i < 5; i++) {
            now += 10_000;
            m.rms(5f);
        }
        assertEquals(S.LISTENING, m.state());
        assertTrue(m.level() > 0f);
    }

    @Test
    public void rmsIgnoredOutsideListening() {
        m.set(S.THINKING);
        assertEquals(0f, m.rms(9f), 0f);
        assertEquals(0f, m.level(), 0f);
    }

    @Test
    public void errorShowsThenClears() {
        m.set(S.IDLE);
        assertFalse(m.recogError(7));
        assertFalse(m.recogError(6));
        assertEquals(S.IDLE, m.state());
        assertTrue(m.recogError(3));
        assertEquals(S.ERROR, m.state());
        assertEquals("Microphone problem", m.errorText());
        now += ListenMachine.ERROR_SHOW_MS + 1;
        assertEquals(S.IDLE, m.state());
        assertEquals("", m.errorText());
    }

    @Test
    public void permissionErrorText() {
        m.recogError(9);
        assertEquals("Microphone permission off", m.errorText());
    }

    @Test
    public void pausedOverridesAndClears() {
        m.set(S.WAKE_WORD_STANDBY);
        assertTrue(m.setPaused(true));
        assertEquals(S.PAUSED, m.state());
        m.set(S.LISTENING);
        assertEquals(S.PAUSED, m.state());
        assertEquals(0f, m.level(), 0f);
        assertTrue(m.setPaused(false));
        assertEquals(S.LISTENING, m.state());
    }

    @Test
    public void pulseMapping() {
        assertEquals(0f, Pulse.fromDb(-10f), 0f);
        assertEquals(1f, Pulse.fromDb(30f), 0f);
        assertEquals(0.5f, Pulse.fromDb(4f), 0.001f);
        assertEquals(0f, Pulse.fromDb(Float.NaN), 0f);
        assertTrue(Pulse.smooth(0f, 1f) > Pulse.smooth(1f, 0f) * 0 + 0.5f);
        assertTrue(Pulse.smooth(1f, 0f) > 0.8f); // slow decay
        assertEquals(0.78f, Pulse.scale(-1f), 0.001f);
        assertEquals(1.0f, Pulse.scale(5f), 0.001f);
    }

    @Test
    public void serviceMapping() {
        assertEquals(S.WAKE_WORD_STANDBY, ListenState.fromService("WAKE"));
        assertEquals(S.THINKING, ListenState.fromService("BUSY"));
        assertEquals(S.LISTENING, ListenState.fromService("LISTENING"));
        assertEquals(S.PAUSED, ListenState.fromService("PAUSED"));
        assertEquals(S.IDLE, ListenState.fromService("STOPPED"));
        assertEquals(S.IDLE, ListenState.fromService(null));
    }

    @Test
    public void labelsAndDistinctColours() {
        assertEquals("Listening…", ListenLabels.label(S.LISTENING, null, false));
        assertEquals("Thinking…", ListenLabels.label(S.THINKING, null, false));
        assertEquals("Speaking", ListenLabels.label(S.SPEAKING, null, false));
        assertEquals("Wake word: say Hey Jarvis", ListenLabels.label(S.WAKE_WORD_STANDBY, "", false));
        assertEquals("Wake word: say Jarvis", ListenLabels.label(S.WAKE_WORD_STANDBY, "Jarvis", false));
        assertEquals("Mic paused", ListenLabels.label(S.PAUSED, null, false));
        assertEquals("Microphone problem", ListenLabels.label(S.ERROR, null, false, "Microphone problem"));
        java.util.Set<Integer> colours = new java.util.HashSet<>();
        java.util.Set<String> glyphs = new java.util.HashSet<>();
        for (S s : S.values()) {
            colours.add(ListenLabels.color(s));
            glyphs.add(ListenLabels.glyph(s));
            assertFalse(ListenLabels.label(s, null, true).isEmpty());
        }
        assertEquals(S.values().length, colours.size());
        assertEquals(S.values().length, glyphs.size());
    }

    @Test
    public void widgetRefreshOnlyOnRestingChanges() {
        assertTrue(ListenLabels.widgetRelevant(S.WAKE_WORD_STANDBY, S.PAUSED));
        assertTrue(ListenLabels.widgetRelevant(S.THINKING, S.WAKE_WORD_STANDBY));
        assertFalse(ListenLabels.widgetRelevant(S.THINKING, S.SPEAKING));
        assertFalse(ListenLabels.widgetRelevant(S.LISTENING, S.LISTENING));
    }

    @Test
    public void bubbleHiddenWhilePayGuardSteps() {
        assertTrue(ListenLabels.bubbleVisible(true, false));
        assertFalse(ListenLabels.bubbleVisible(true, true));
        assertFalse(ListenLabels.bubbleVisible(false, false));
    }
}
