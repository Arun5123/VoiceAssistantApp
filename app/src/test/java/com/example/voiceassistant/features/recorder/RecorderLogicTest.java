package com.example.voiceassistant.features.recorder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.recorder.RecorderCommands.Action;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

public class RecorderLogicTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    // ------------------------------------------------------------------ commands

    @Test
    public void parsesRecorderPhrases() {
        assertEquals(Action.RECORD, RecorderCommands.parse("record a voice note"));
        assertEquals(Action.RECORD, RecorderCommands.parse("start recording"));
        assertEquals(Action.RECORD, RecorderCommands.parse("please record my voice"));
        assertEquals(Action.STOP_RECORDING, RecorderCommands.parse("stop recording"));
        assertEquals(Action.STOP_RECORDING, RecorderCommands.parse("stop the recording"));
        assertEquals(Action.PLAY, RecorderCommands.parse("play my last voice note"));
        assertEquals(Action.PLAY, RecorderCommands.parse("play the recording"));
        assertEquals(Action.STOP_PLAYBACK, RecorderCommands.parse("stop the voice note"));
        assertEquals(Action.LIST, RecorderCommands.parse("list my voice notes"));
        assertEquals(Action.LIST, RecorderCommands.parse("how many voice notes do i have"));
        assertEquals(Action.LIST, RecorderCommands.parse("show my recordings"));
        assertEquals(Action.DELETE_LAST, RecorderCommands.parse("delete the last voice note"));
        assertEquals(Action.DELETE_LAST, RecorderCommands.parse("delete my last recording"));
        assertEquals(Action.DELETE_ALL, RecorderCommands.parse("delete all voice notes"));
        assertEquals(Action.DICTATE, RecorderCommands.parse("take a long note"));
        assertEquals(Action.DICTATE, RecorderCommands.parse("start dictation"));
    }

    @Test
    public void leavesOtherCommandsAlone() {
        assertNull(RecorderCommands.parse("note down buy milk"));
        assertNull(RecorderCommands.parse("take a note"));
        assertNull(RecorderCommands.parse("make a note call ravi"));
        assertNull(RecorderCommands.parse("read my notes"));
        assertNull(RecorderCommands.parse("delete my notes"));
        assertNull(RecorderCommands.parse("start screen recording"));
        assertNull(RecorderCommands.parse("record this call"));
        assertNull(RecorderCommands.parse("stop"));
        assertNull(RecorderCommands.parse("play some music"));
        assertNull(RecorderCommands.parse("who holds the world record"));
        assertNull(RecorderCommands.parse("start youtube"));
        assertNull(RecorderCommands.parse("send a voice message to ravi on whatsapp"));
        assertNull(RecorderCommands.parse("play the recording of bohemian rhapsody"));
        assertNull(RecorderCommands.parse("play my voice message from ravi"));
        assertNull(RecorderCommands.parse("delete the voice note from ravi on whatsapp"));
        assertNull(RecorderCommands.parse("how long note taking takes"));
        assertEquals(Action.PLAY, RecorderCommands.parse("play my latest voice note please"));
        assertEquals(Action.DELETE_LAST, RecorderCommands.parse("please delete the last recording"));
    }

    // ------------------------------------------------------------------ silence

    @Test
    public void stopsThreeSecondsAfterSpeech() {
        SilenceDetector d = new SilenceDetector();
        long t = 0;
        assertEquals(SilenceDetector.Verdict.CONTINUE, d.feed(0, t));
        for (t = 200; t <= 4_000; t += 200) assertEquals(SilenceDetector.Verdict.CONTINUE, d.feed(6_000, t));
        assertTrue(d.heardSpeech());
        SilenceDetector.Verdict v = SilenceDetector.Verdict.CONTINUE;
        long stopAt = -1;
        for (; t <= 10_000 && v == SilenceDetector.Verdict.CONTINUE; t += 200) {
            v = d.feed(300, t);
            if (v != SilenceDetector.Verdict.CONTINUE) stopAt = t;
        }
        assertEquals(SilenceDetector.Verdict.QUIET_AFTER_SPEECH, v);
        assertEquals(7_000, stopAt);
        assertEquals(4_500, SilenceDetector.spokenLengthMs(stopAt, v));
    }

    @Test
    public void shortPausesDoNotStop() {
        SilenceDetector d = new SilenceDetector();
        d.feed(5_000, 200);
        d.feed(5_000, 400);
        for (long t = 600; t < 2_600; t += 200) assertEquals(SilenceDetector.Verdict.CONTINUE, d.feed(100, t));
        assertEquals(SilenceDetector.Verdict.CONTINUE, d.feed(5_000, 2_600));
        assertEquals(SilenceDetector.Verdict.CONTINUE, d.feed(100, 5_000));
    }

    @Test
    public void singleClickIsNotSpeechAndSilenceGivesUp() {
        SilenceDetector d = new SilenceDetector();
        d.feed(20_000, 200);
        assertFalse(d.heardSpeech());
        assertEquals(SilenceDetector.Verdict.CONTINUE, d.feed(100, 9_800));
        assertEquals(SilenceDetector.Verdict.NOTHING_HEARD, d.feed(100, 10_000));
    }

    @Test
    public void hardLimitAtFiveMinutes() {
        SilenceDetector d = new SilenceDetector();
        assertEquals(SilenceDetector.Verdict.MAX_LENGTH, d.feed(9_000, 5 * 60_000));
    }

    // ------------------------------------------------------------------ names

    @Test
    public void fileNamesRoundTrip() {
        String name = VoiceNoteNames.finalName(1_730_370_000_000L, 25);
        VoiceNoteNames.Note n = VoiceNoteNames.parse(name);
        assertEquals(1_730_370_000_000L, n.startMillis);
        assertEquals(25, n.seconds);
        assertEquals(-1, VoiceNoteNames.parse(VoiceNoteNames.recordingName(1_730_370_000_000L)).seconds);
        assertNull(VoiceNoteNames.parse("notes.txt"));
    }

    @Test
    public void sortsNewestFirstAndSkipsUnfinished() {
        List<VoiceNoteNames.Note> list = VoiceNoteNames.sortedNotes(new String[] {
                "vn_1730000000000_10.m4a", "vn_1730300000000.m4a", "junk", "vn_1730200000000_70.m4a"});
        assertEquals(2, list.size());
        assertEquals(1_730_200_000_000L, list.get(0).startMillis);
    }

    @Test
    public void lengthsRead() {
        assertEquals("25 second", VoiceNoteNames.lengthAdjectiveEn(25));
        assertEquals("1 minute 5 second", VoiceNoteNames.lengthAdjectiveEn(65));
        assertEquals("1 second", VoiceNoteNames.lengthEn(1));
        assertEquals("2 minutes", VoiceNoteNames.lengthEn(120));
        assertEquals("1 minute 30 seconds", VoiceNoteNames.lengthEn(90));
        assertEquals("1 நிமிடம் 5 விநாடி", VoiceNoteNames.lengthTa(65));
        assertEquals(25, VoiceNoteNames.secondsFromMillis(24_600));
        assertEquals(1, VoiceNoteNames.secondsFromMillis(100));
    }

    @Test
    public void whenIsRelative() {
        long now = LocalDateTime.of(2026, 10, 31, 18, 0).atZone(IST).toInstant().toEpochMilli();
        long today = LocalDateTime.of(2026, 10, 31, 16, 5).atZone(IST).toInstant().toEpochMilli();
        long yest = LocalDateTime.of(2026, 10, 30, 9, 30).atZone(IST).toInstant().toEpochMilli();
        long older = LocalDateTime.of(2026, 10, 12, 19, 0).atZone(IST).toInstant().toEpochMilli();
        assertEquals("today at 4:05 PM", VoiceNoteNames.whenEn(today, now, IST));
        assertEquals("yesterday at 9:30 AM", VoiceNoteNames.whenEn(yest, now, IST));
        assertEquals("on 12 October at 7:00 PM", VoiceNoteNames.whenEn(older, now, IST));
        assertEquals("இன்று மாலை 4:05", VoiceNoteNames.whenTa(today, now, IST));
    }

    @Test
    public void listSummary() {
        long now = LocalDateTime.of(2026, 10, 31, 18, 0).atZone(IST).toInstant().toEpochMilli();
        long a = LocalDateTime.of(2026, 10, 31, 16, 5).atZone(IST).toInstant().toEpochMilli();
        List<VoiceNoteNames.Note> one = VoiceNoteNames.sortedNotes(new String[] {VoiceNoteNames.finalName(a, 25)});
        assertEquals("You have one voice note. It's 25 seconds, recorded today at 4:05 PM.",
                VoiceNoteNames.listEn(one, now, IST));
        assertTrue(VoiceNoteNames.listEn(VoiceNoteNames.sortedNotes(new String[0]), now, IST).startsWith("You don't"));
        List<VoiceNoteNames.Note> two = VoiceNoteNames.sortedNotes(new String[] {
                VoiceNoteNames.finalName(a, 25), VoiceNoteNames.finalName(a - 3_600_000, 61)});
        assertEquals("You have 2 voice notes. The latest is 25 seconds, recorded today at 4:05 PM. "
                        + "Before that, 1 minute 1 second, recorded today at 3:05 PM.",
                VoiceNoteNames.listEn(two, now, IST));
    }

    // ------------------------------------------------------------------ dictation

    @Test
    public void doneWords() {
        assertTrue(DictationText.isDone("done"));
        assertTrue(DictationText.isDone("okay that's all"));
        assertTrue(DictationText.isDone("stop dictation"));
        assertTrue(DictationText.isDone("I'm done."));
        assertTrue(DictationText.isDone("stop"));
        assertFalse(DictationText.isDone("the work is done"));
        assertTrue(DictationText.isCancel("cancel dictation"));
        assertFalse(DictationText.isCancel("cancel the meeting tomorrow"));
    }

    @Test
    public void trailingEndPhrase() {
        assertTrue(DictationText.endsWithDone("buy milk and eggs that's all"));
        assertFalse(DictationText.endsWithDone("the job is done"));
        assertEquals("buy milk and eggs", DictationText.stripTrailingDone("buy milk and eggs, that's all."));
        assertEquals("பால் வாங்கு", DictationText.stripTrailingDone("பால் வாங்கு அவ்வளவுதான்"));
        assertEquals("keep this", DictationText.stripTrailingDone("keep this"));
    }

    @Test
    public void appendsSentences() {
        String t = DictationText.append("", "meeting with ravi at five");
        t = DictationText.append(t, "bring the files?");
        assertEquals("Meeting with ravi at five. Bring the files?", t);
        assertEquals(t, DictationText.append(t, "  "));
        assertEquals("Meeting with ravi at five.", DictationText.firstSentence(t, 20));
        assertEquals("one two three...", DictationText.firstSentence("one two three four five", 3));
        assertEquals(8, DictationText.wordCount(t));
    }
}
