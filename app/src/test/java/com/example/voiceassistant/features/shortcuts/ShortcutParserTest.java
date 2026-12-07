package com.example.voiceassistant.features.shortcuts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.services.VoiceAssistantService;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class ShortcutParserTest {
    private static ShortcutParser.Command p(String s) {
        return ShortcutParser.parse(s, null);
    }

    @Test
    public void definesWithCommas() {
        ShortcutParser.Command c = p("when i say good night, turn on dnd, set an alarm for 6 and tell me tomorrow's first meeting");
        assertEquals(ShortcutParser.Kind.DEFINE, c.kind);
        assertEquals("good night", c.trigger);
        assertEquals(Arrays.asList("turn on dnd", "set an alarm for 6", "tell me tomorrow's first meeting"), c.steps);
    }

    @Test
    public void definesWithoutPunctuation() {
        ShortcutParser.Command c = p("when i say good night turn on dnd set an alarm for 6 and tell me tomorrows first meeting");
        assertEquals("good night", c.trigger);
        assertEquals(Arrays.asList("turn on dnd", "set an alarm for 6", "tell me tomorrows first meeting"), c.steps);
        c = p("whenever i say i'm leaving then turn off wifi and then play music");
        assertEquals("i'm leaving", c.trigger);
        assertEquals(Arrays.asList("turn off wifi", "play music"), c.steps);
        c = p("if i say movie time do turn on dnd and dim the screen");
        assertEquals("movie time", c.trigger);
        assertEquals(Arrays.asList("turn on dnd", "dim the screen"), c.steps);
    }

    @Test
    public void quotedTriggerFromOriginal() {
        ShortcutParser.Command c = ShortcutParser.parse("when i say time to read turn off wifi", "When I say 'time to read' turn off wifi");
        assertEquals("time to read", c.trigger);
        assertEquals(Arrays.asList("turn off wifi"), c.steps);
    }

    @Test
    public void triggerOnlyAsksForSteps() {
        ShortcutParser.Command c = p("create a shortcut called movie time");
        assertEquals(ShortcutParser.Kind.DEFINE, c.kind);
        assertEquals("movie time", c.trigger);
        assertTrue(c.steps.isEmpty());
        c = p("when i say good night");
        assertEquals("good night", c.trigger);
        assertTrue(c.steps.isEmpty());
    }

    @Test
    public void splitsStepsCarefully() {
        assertEquals(Arrays.asList("tell me the weather and news"), ShortcutParser.splitSteps("tell me the weather and news"));
        assertEquals(Arrays.asList("remind me to call amma at 8"), ShortcutParser.splitSteps("remind me to call amma at 8"));
        assertEquals(Arrays.asList("send amma a message saying good night", "turn off the torch"),
                ShortcutParser.splitSteps("send amma a message saying good night and turn off the torch"));
        assertEquals(Arrays.asList("turn on dnd", "set an alarm for 6"), ShortcutParser.splitSteps("turn on dnd; then set an alarm for 6."));
        List<String> many = ShortcutParser.splitSteps("open a, open b, open c, open d, open e, open f, open g, open h, open i");
        assertEquals(ShortcutParser.MAX_STEPS, many.size());
    }

    @Test
    public void managementCommands() {
        assertEquals(ShortcutParser.Kind.LIST, p("what shortcuts do i have").kind);
        assertEquals(ShortcutParser.Kind.LIST, p("list my shortcuts").kind);
        ShortcutParser.Command d = p("delete the good night shortcut");
        assertEquals(ShortcutParser.Kind.DELETE, d.kind);
        assertEquals("good night", d.trigger);
        assertEquals(ShortcutParser.Kind.DELETE_ALL, p("delete all my shortcuts").kind);
        ShortcutParser.Command ch = p("change good night");
        assertEquals(ShortcutParser.Kind.CHANGE, ch.kind);
        assertEquals("good night", ch.trigger);
        assertEquals("good night", p("change the good night shortcut").trigger);
        ShortcutParser.Command s = p("what does good night do");
        assertEquals(ShortcutParser.Kind.SHOW, s.kind);
        assertEquals("good night", s.trigger);
        assertEquals(ShortcutParser.Kind.STOP, p("stop the shortcut").kind);
        assertNull(p("turn on the torch"));
        assertNull(p("good night"));
    }

    @Test
    public void normalisesTriggers() {
        assertEquals("good night", ShortcutParser.normalize("Good night, Jarvis!"));
        assertEquals("good night", ShortcutParser.normalize("hey jarvis good night"));
        assertEquals("i'm home", ShortcutParser.normalize("I’m home."));
    }

    @Test
    public void knowsBuiltInPhrases() {
        assertTrue(ShortcutParser.looksBuiltIn("good night"));
        assertTrue(ShortcutParser.looksBuiltIn("what time is it"));
        assertFalse(ShortcutParser.looksBuiltIn("movie night"));
        assertFalse(ShortcutParser.looksBuiltIn("i'm leaving"));
    }

    @Test
    public void readsBack() {
        assertEquals("1, a; 2, b; and 3, c", ShortcutParser.readBack(Arrays.asList("a", "b", "c")));
    }

    @Test
    public void runnerWaitsForEachStep() {
        assertEquals(ShortcutRunner.Decision.WAIT, ShortcutRunner.decide(VoiceAssistantService.State.BUSY, false, 1000));
        assertEquals(ShortcutRunner.Decision.WAIT, ShortcutRunner.decide(VoiceAssistantService.State.LISTENING, true, 1000));
        assertEquals(ShortcutRunner.Decision.NEXT, ShortcutRunner.decide(VoiceAssistantService.State.LISTENING, false, 1000));
        assertEquals(ShortcutRunner.Decision.NEXT, ShortcutRunner.decide(VoiceAssistantService.State.WAKE, false, 1000));
        assertEquals(ShortcutRunner.Decision.ABORT, ShortcutRunner.decide(VoiceAssistantService.State.WAKE, true, 1000));
        assertEquals(ShortcutRunner.Decision.ABORT, ShortcutRunner.decide(VoiceAssistantService.State.PAUSED, false, 1000));
        assertEquals(ShortcutRunner.Decision.ABORT, ShortcutRunner.decide(VoiceAssistantService.State.BUSY, false, 200_000));
    }

    @Test
    public void featureMatchesOnlyItsCommands() {
        ShortcutsFeature f = new ShortcutsFeature();
        assertTrue(f.matches("when i say good night turn on dnd and set an alarm for 6"));
        assertTrue(f.matches("what shortcuts do i have"));
        assertTrue(f.matches("delete the good night shortcut"));
        assertTrue(f.matches("create a shortcut called movie time"));
        assertFalse(f.matches("good night")); // nothing saved
        assertFalse(f.matches("change the wallpaper"));
        assertFalse(f.matches("what does a lawyer do"));
        assertFalse(f.matches("stop the shortcut")); // nothing running
        assertFalse(f.matches("if i say hello in french what does it mean"));
        assertFalse(f.matches("create a routine for the morning"));
    }
}
