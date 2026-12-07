package com.example.voiceassistant.features.world;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class WorldCommandsTest {
    private static WorldCommands.Kind kind(String c) {
        WorldCommands.Cmd cmd = WorldCommands.parse(c);
        assertNotNull("should match: " + c, cmd);
        return cmd.kind;
    }

    @Test
    public void knowYourWorld() {
        assertEquals(WorldCommands.Kind.KNOW, kind("know your world"));
        assertEquals(WorldCommands.Kind.KNOW, kind("open know your world"));
        assertEquals(WorldCommands.Kind.KNOW, kind("show me know your world screen"));
        assertEquals(WorldCommands.Kind.KNOW, kind("world update"));
    }

    @Test
    public void breaking() {
        assertEquals(WorldCommands.Kind.BREAKING, kind("what's the breaking news"));
        assertEquals(WorldCommands.Kind.BREAKING, kind("whats the breaking news"));
        assertEquals(WorldCommands.Kind.BREAKING, kind("any breaking news"));
        assertEquals(WorldCommands.Kind.BREAKING, kind("is there any breaking news right now"));
        assertEquals(WorldCommands.Kind.BREAKING, kind("breaking news"));
        assertEquals(WorldCommands.Kind.BREAKING, kind("read the breaking headlines"));
    }

    @Test
    public void sections() {
        assertEquals(WorldItem.TN, WorldCommands.parse("news from Tamil Nadu").place);
        assertEquals(WorldItem.TN, WorldCommands.parse("Tamil Nadu news").place);
        assertEquals(WorldItem.TN, WorldCommands.parse("what's happening in Tamil Nadu").place);
        assertEquals(WorldItem.TN, WorldCommands.parse("give me the latest tamil nadu headlines").place);
        assertEquals(WorldItem.INDIA, WorldCommands.parse("india news").place);
        assertEquals(WorldItem.INDIA, WorldCommands.parse("news from india today").place);
        assertEquals(WorldItem.WORLD, WorldCommands.parse("world news").place);
        assertEquals(WorldItem.WORLD, WorldCommands.parse("what's happening in the world").place);
        assertEquals(WorldItem.WORLD, WorldCommands.parse("news from around the world").place);
    }

    @Test
    public void brief() {
        assertEquals(WorldCommands.Kind.BRIEF, kind("today's brief"));
        assertEquals(WorldCommands.Kind.BRIEF, kind("today's world brief"));
        assertEquals(WorldCommands.Kind.BRIEF, kind("give me the evening brief"));
        assertEquals(WorldCommands.Kind.BRIEF, kind("end of day brief"));
        assertEquals(WorldCommands.Kind.BRIEF, kind("what happened today"));
        assertEquals(WorldCommands.Kind.BRIEF, kind("what happened in the world today"));
    }

    @Test
    public void settings() {
        assertEquals(WorldCommands.Kind.BREAKING_OFF, kind("turn off breaking news alerts"));
        assertEquals(WorldCommands.Kind.BREAKING_OFF, kind("stop breaking news notifications"));
        assertEquals(WorldCommands.Kind.BREAKING_ON, kind("turn on breaking news alerts"));
        assertEquals(WorldCommands.Kind.BREAKING_ON, kind("notify me about breaking news"));
        assertEquals(WorldCommands.Kind.BRIEF_OFF, kind("turn off the evening world brief"));
        assertEquals(WorldCommands.Kind.BRIEF_OFF, kind("stop the 9 pm brief"));
        assertEquals(WorldCommands.Kind.BRIEF_ON, kind("turn on the evening brief"));
        assertEquals(WorldCommands.Kind.BRIEF_ON, kind("give me the world brief every evening"));
    }

    @Test
    public void mustNotTrigger() {
        String[] others = {
                "brief me", "daily brief", "morning brief", "my brief", "what's my day like", "briefing", "brief me on cricket",
                "news", "today's news", "what's the news", "cricket news", "latest headlines", "tamil news", "explain today's news simply",
                "what happened on this day", "what happened on 15th august in history", "what happened to my order today",
                "recap my day", "end of day summary", "breaking news about cricket", "tell me about breaking news in the stock market",
                "know your customer", "what's the weather in tamil nadu", "tamil nadu election results", "how is the world cup going",
                "world cup news", "india vs australia score", "business news", "stock market news", "what is the capital of tamil nadu",
                "start a stopwatch", "stop", "turn off the lights", "good evening", "call the world", "play the news brief", "news brief"};
        for (String o : others) assertNull("must not match: " + o, WorldCommands.parse(o));
    }

    @Test
    public void nullAndEmpty() {
        assertNull(WorldCommands.parse(null));
        assertNull(WorldCommands.parse(""));
        assertNull(WorldCommands.parse("   "));
    }
}
