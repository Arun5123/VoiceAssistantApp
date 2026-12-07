package com.example.voiceassistant.features.dialer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DialerLogicTest {
    private static CallInfo call(String key, CallKind k) {
        return new CallInfo(key, k, "98765" + key, "", k == CallKind.RINGING, 0, true);
    }

    // ------------------------------------------------------------------ call list

    @Test
    public void lonelyRingingCallIsTheIncomingScreen() {
        CallBook b = new CallBook();
        b.upsert(call("1", CallKind.RINGING));
        assertEquals("1", b.incoming().key);
        assertNull(b.waiting());
        assertEquals("1", b.primary().key);
    }

    @Test
    public void secondRingingCallWhileActiveIsWaiting() {
        CallBook b = new CallBook();
        b.upsert(call("1", CallKind.ACTIVE));
        b.upsert(call("2", CallKind.RINGING));
        assertNull(b.incoming());
        assertEquals("2", b.waiting().key);
        assertEquals("1", b.primary().key);
    }

    @Test
    public void answeringTheSecondHoldsTheFirstAndSwapWorks() {
        CallBook b = new CallBook();
        b.upsert(call("1", CallKind.ACTIVE));
        b.upsert(call("2", CallKind.RINGING));
        b.upsert(b.get("1").withKind(CallKind.HOLDING, 5));
        b.upsert(b.get("2").withKind(CallKind.ACTIVE, 6));
        assertEquals("2", b.primary().key);
        assertEquals("1", b.held().key);
        assertNull(b.waiting());
        b.upsert(b.get("2").withKind(CallKind.HOLDING, 7));
        b.upsert(b.get("1").withKind(CallKind.ACTIVE, 7));
        assertEquals("1", b.primary().key);
        assertEquals("2", b.held().key);
    }

    @Test
    public void dialingThenActiveThenDisconnected() {
        CallBook b = new CallBook();
        b.upsert(call("1", CallKind.DIALING));
        assertEquals(CallKind.DIALING, b.primary().kind);
        b.upsert(b.get("1").withKind(CallKind.ACTIVE, 1000));
        assertEquals(1000, b.get("1").connectedAt);
        b.upsert(b.get("1").withKind(CallKind.ACTIVE, 2000));
        assertEquals("connect time is kept", 1000, b.get("1").connectedAt);
        b.upsert(b.get("1").withKind(CallKind.DISCONNECTING, 3000));
        assertEquals(CallKind.DISCONNECTING, b.primary().kind);
        assertTrue(b.anyLive());
        b.remove("1");
        assertTrue(b.isEmpty());
        assertNull(b.primary());
        assertFalse(b.anyLive());
    }

    @Test
    public void upsertReplacesAndKeepsOrder() {
        CallBook b = new CallBook();
        b.upsert(call("1", CallKind.HOLDING));
        b.upsert(call("2", CallKind.HOLDING));
        b.upsert(call("1", CallKind.HOLDING));
        assertEquals(2, b.size());
        assertEquals("1", b.all().get(0).key);
    }

    @Test
    public void stateCodesMap() {
        assertEquals(CallKind.RINGING, CallKind.fromCode(2));
        assertEquals(CallKind.ACTIVE, CallKind.fromCode(4));
        assertEquals(CallKind.HOLDING, CallKind.fromCode(3));
        assertEquals(CallKind.DIALING, CallKind.fromCode(1));
        assertEquals(CallKind.DIALING, CallKind.fromCode(9));
        assertEquals(CallKind.PICK_SIM, CallKind.fromCode(8));
        assertEquals(CallKind.DISCONNECTED, CallKind.fromCode(7));
        assertEquals(CallKind.DISCONNECTING, CallKind.fromCode(10));
        assertEquals(CallKind.NEW, CallKind.fromCode(0));
    }

    // ------------------------------------------------------------------ buttons

    @Test
    public void buttonsPerState() {
        CallButtons r = CallButtons.forCall(CallKind.RINGING, true, false);
        assertTrue(r.answer && r.decline);
        assertFalse(r.mute || r.keypad || r.hold || r.end);
        CallButtons a = CallButtons.forCall(CallKind.ACTIVE, true, false);
        assertTrue(a.mute && a.speaker && a.keypad && a.hold && a.end);
        assertFalse(a.swap || a.answer || a.holdIsResume);
        assertTrue(CallButtons.forCall(CallKind.ACTIVE, true, true).swap);
        assertFalse(CallButtons.forCall(CallKind.ACTIVE, false, false).hold);
        CallButtons h = CallButtons.forCall(CallKind.HOLDING, true, false);
        assertTrue(h.hold && h.holdIsResume && h.end);
        assertFalse(h.mute || h.keypad);
        CallButtons d = CallButtons.forCall(CallKind.DIALING, true, false);
        assertTrue(d.end && d.mute && d.speaker);
        assertFalse(d.keypad || d.answer);
        CallButtons e = CallButtons.forCall(CallKind.DISCONNECTED, true, false);
        assertFalse(e.end || e.mute || e.answer);
        assertTrue(CallButtons.forCall(CallKind.PICK_SIM, false, false).end);
    }

    // ------------------------------------------------------------------ audio routes

    @Test
    public void speakerToggleGoesBackToTheBestQuietRoute() {
        int all = AudioRoutes.EARPIECE | AudioRoutes.SPEAKER | AudioRoutes.BLUETOOTH;
        assertEquals(AudioRoutes.SPEAKER, AudioRoutes.speakerToggle(AudioRoutes.EARPIECE, all));
        assertEquals(AudioRoutes.BLUETOOTH, AudioRoutes.speakerToggle(AudioRoutes.SPEAKER, all));
        assertEquals(AudioRoutes.EARPIECE, AudioRoutes.speakerToggle(AudioRoutes.SPEAKER, AudioRoutes.EARPIECE | AudioRoutes.SPEAKER));
        assertEquals(AudioRoutes.WIRED_HEADSET, AudioRoutes.speakerToggle(AudioRoutes.SPEAKER, AudioRoutes.WIRED_HEADSET | AudioRoutes.SPEAKER | AudioRoutes.EARPIECE));
    }

    @Test
    public void routeButtonCyclesOnlyThroughSupportedRoutes() {
        int all = AudioRoutes.EARPIECE | AudioRoutes.SPEAKER | AudioRoutes.BLUETOOTH;
        assertEquals(AudioRoutes.BLUETOOTH, AudioRoutes.next(AudioRoutes.EARPIECE, all));
        assertEquals(AudioRoutes.SPEAKER, AudioRoutes.next(AudioRoutes.BLUETOOTH, all));
        assertEquals(AudioRoutes.EARPIECE, AudioRoutes.next(AudioRoutes.SPEAKER, all));
        assertEquals(AudioRoutes.SPEAKER, AudioRoutes.next(AudioRoutes.EARPIECE, AudioRoutes.EARPIECE | AudioRoutes.SPEAKER));
        assertTrue(AudioRoutes.hasHeadsetRoute(all));
        assertFalse(AudioRoutes.hasHeadsetRoute(AudioRoutes.EARPIECE | AudioRoutes.SPEAKER));
        assertTrue(AudioRoutes.proximityApplies(AudioRoutes.EARPIECE));
        assertFalse(AudioRoutes.proximityApplies(AudioRoutes.SPEAKER));
        assertFalse(AudioRoutes.proximityApplies(AudioRoutes.BLUETOOTH));
    }

    // ------------------------------------------------------------------ dial strings

    @Test
    public void cleaningKeepsDigitsStarHashAndALeadingPlus() {
        assertEquals("+919876543210", DialString.clean("+91 98765-43210"));
        assertEquals("9876543210", DialString.clean("(98765) 43210"));
        assertEquals("*#06#", DialString.clean("*#06#"));
        assertEquals("919876", DialString.clean("91+9876"));
        assertEquals("", DialString.clean(null));
    }

    @Test
    public void uriPartsDecodeHashAndStripExtras() {
        assertEquals("*123#", DialString.fromUriPart("*123%23"));
        assertEquals("+919876543210", DialString.fromUriPart("+91%209876543210"));
        assertEquals("1234567890", DialString.fromUriPart("1234567890;phone-context=x"));
        assertEquals("1234", DialString.fromUriPart("1234,5"));
    }

    @Test
    public void ussdDetection() {
        assertTrue(DialString.isUssd("*#06#"));
        assertTrue(DialString.isUssd("*123#"));
        assertTrue(DialString.isUssd("#31#"));
        assertFalse(DialString.isUssd("*123"));
        assertFalse(DialString.isUssd("9876543210"));
        assertFalse(DialString.isUssd("#"));
        assertTrue(DialString.dialable("*#06#"));
        assertFalse(DialString.dialable("   "));
        assertFalse(DialString.dialable("+"));
    }

    @Test
    public void emergencyNumbersAreRecognisedAndNeverBlocked() {
        for (String n : new String[]{"112", "100", "101", "102", "108", "911", "999", "1098", " 112 ", "1-1-2"}) {
            assertTrue(n, DialString.isEmergency(n));
            assertTrue(n, DialString.dialable(n));
        }
        assertFalse(DialString.isEmergency("1123"));
        assertFalse(DialString.isEmergency("+112"));
        assertFalse(DialString.isEmergency("9876543210"));
        assertEquals("112", DialString.forPlacing("112"));
    }

    @Test
    public void prettyPrintsIndianNumbers() {
        assertEquals("+91 98765 43210", DialString.pretty("+919876543210"));
        assertEquals("98765 43210", DialString.pretty("9876543210"));
        assertEquals("*#06#", DialString.pretty("*#06#"));
    }

    @Test
    public void backspace() {
        assertEquals("12", DialString.backspace("123"));
        assertEquals("", DialString.backspace(""));
        assertEquals("", DialString.backspace(null));
    }

    // ------------------------------------------------------------------ call answering path

    @Test
    public void answerPathUsesTheInCallServiceOnlyWhenEverythingIsThere() {
        assertEquals(AnswerPath.Path.IN_CALL, AnswerPath.choose(true, true, true));
        assertEquals(AnswerPath.Path.TELECOM, AnswerPath.choose(false, true, true));
        assertEquals(AnswerPath.Path.TELECOM, AnswerPath.choose(true, false, true));
        assertEquals(AnswerPath.Path.TELECOM, AnswerPath.choose(true, true, false));
    }

    // ------------------------------------------------------------------ voice and words

    @Test
    public void voicePhrases() {
        assertEquals(DialerCommand.Kind.MAKE_DEFAULT, DialerCommand.parse("make Jarvis my phone app"));
        assertEquals(DialerCommand.Kind.MAKE_DEFAULT, DialerCommand.parse("Make Jarvis my default phone app"));
        assertEquals(DialerCommand.Kind.MAKE_DEFAULT, DialerCommand.parse("set Jarvis as my default dialer"));
        assertEquals(DialerCommand.Kind.SWITCH_BACK, DialerCommand.parse("switch back to Samsung phone"));
        assertEquals(DialerCommand.Kind.SWITCH_BACK, DialerCommand.parse("go back to the samsung dialer"));
        assertEquals(DialerCommand.Kind.SWITCH_BACK, DialerCommand.parse("stop using Jarvis as my phone app"));
        assertEquals(DialerCommand.Kind.STATUS, DialerCommand.parse("is Jarvis my phone app"));
        assertEquals(DialerCommand.Kind.OPEN, DialerCommand.parse("open the dialer"));
        assertEquals(DialerCommand.Kind.OPEN, DialerCommand.parse("open the keypad"));
    }

    @Test
    public void callingAPersonIsNotOurs() {
        for (String s : new String[]{"call Ravi", "call Amma on speaker", "open the camera", "what is my phone number", "turn on call answering",
                "make a call to Ravi", "phone app", "", null}) {
            assertNull(String.valueOf(s), DialerCommand.parse(s));
        }
    }

    @Test
    public void textsHaveNoPlaceholdersAndHaveTamil() {
        String[] keys = {"answer", "decline", "message", "jarvis", "mute", "unmute", "keypad", "hold", "resume", "swap", "end", "speaker", "call", "favourites",
                "recents", "contacts", "waitingAnswer", "jarvisAnswering", "emergency", "waiting", "pickSim", "noRecents"};
        for (String k : keys) {
            String en = DialerText.label(k, false);
            String ta = DialerText.label(k, true);
            assertFalse(k, en.equals(k));
            assertFalse(k, en.equals(ta));
            assertFalse(en + ta, en.contains("%") || en.contains("{") || ta.contains("%") || ta.contains("{"));
        }
        assertEquals("0:05", DialerText.duration(5));
        assertEquals("1:05", DialerText.duration(65));
        assertEquals("1:01:40", DialerText.duration(3700));
        assertEquals("0:00", DialerText.duration(-3));
        assertEquals(4, DialerText.quickReplies(false).length);
        assertEquals(4, DialerText.quickReplies(true).length);
    }

    @Test
    public void infoTitleFallsBackToTheNumber() {
        assertEquals("Ravi", new CallInfo("1", CallKind.ACTIVE, "123", "Ravi", false, 0, true).title());
        assertEquals("123", new CallInfo("1", CallKind.ACTIVE, "123", "", false, 0, true).title());
        assertEquals("", new CallInfo("1", CallKind.ACTIVE, null, null, false, 0, true).title());
    }
}
