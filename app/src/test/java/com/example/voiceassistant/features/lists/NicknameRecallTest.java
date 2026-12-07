package com.example.voiceassistant.features.lists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class NicknameRecallTest {
    private static NicknameParser.Parsed n(String s) {
        return NicknameParser.parse(s);
    }

    @Test
    public void setPhrasings() {
        NicknameParser.Parsed p = n("my wife is priya");
        assertEquals(NicknameParser.Kind.SET, p.kind);
        assertEquals("wife", p.alias);
        assertEquals("priya", p.name);
        p = n("amma is lakshmi kumar");
        assertEquals("amma", p.alias);
        assertEquals("lakshmi kumar", p.name);
        p = n("call lakshmi kumar as amma");
        assertEquals("amma", p.alias);
        assertEquals("lakshmi kumar", p.name);
        p = n("my wife's name is priya sharma");
        assertEquals("priya sharma", p.name);
        p = n("ravi is my best friend");
        assertEquals("best friend", p.alias);
        assertEquals("ravi", p.name);
    }

    @Test
    public void statementsAreNotNames() {
        assertNull(n("my wife is sick"));
        assertNull(n("my mom is at home"));
        assertNull(n("my boss is a nice man"));
        assertNull(n("call amma as soon as possible"));
        assertNull(n("call amma"));
        assertNull(n("she is my sister"));
        assertNull(n("save this as a note"));
    }

    @Test
    public void whoForgetList() {
        NicknameParser.Parsed p = n("who is my wife");
        assertEquals(NicknameParser.Kind.WHO, p.kind);
        assertEquals("wife", p.alias);
        assertEquals("amma", n("who is amma").alias);
        assertNull(n("who is doctor"));
        assertNull(n("who is the president of india"));
        p = n("forget the nickname amma");
        assertEquals(NicknameParser.Kind.FORGET, p.kind);
        assertEquals("amma", p.alias);
        assertEquals(NicknameParser.Kind.LIST, n("what nicknames do you know").kind);
    }

    @Test
    public void synonymsAndOptions() {
        assertTrue(NicknameParser.withSynonyms("amma").contains("mother"));
        assertEquals(1, NicknameParser.withSynonyms("boss").size());
        List<String> opts = Arrays.asList("Priya Sharma", "Priya Raman");
        assertEquals(1, NicknameParser.pickOption("priya raman", opts));
        assertEquals(1, NicknameParser.pickOption("the second one", opts));
        assertEquals(0, NicknameParser.pickOption("sharma", opts));
        assertEquals(-1, NicknameParser.pickOption("what time is it", opts));
        assertEquals("your wife", NicknameParser.spokenAlias("wife"));
        assertEquals("Amma", NicknameParser.spokenAlias("amma"));
    }

    @Test
    public void recall() {
        assertEquals(RecallParser.Kind.MY_QUESTIONS, RecallParser.parse("what did i ask you earlier"));
        assertEquals(RecallParser.Kind.MY_QUESTIONS, RecallParser.parse("what was my last question"));
        assertEquals(RecallParser.Kind.YOUR_ANSWER, RecallParser.parse("what did you say before"));
        assertNull(RecallParser.parse("what did the president say"));
        List<RecallParser.Line> log = Arrays.asList(
                new RecallParser.Line(true, "weather in chennai"),
                new RecallParser.Line(false, "It's 31 degrees."),
                new RecallParser.Line(true, "what did i ask you earlier"),
                new RecallParser.Line(false, "You asked: weather in chennai."),
                new RecallParser.Line(true, "call amma"),
                new RecallParser.Line(false, "Calling Amma."),
                new RecallParser.Line(true, "set a timer"),
                new RecallParser.Line(false, "For how long?"),
                new RecallParser.Line(true, "five minutes"),
                new RecallParser.Line(false, "Timer set."),
                new RecallParser.Line(true, "what was my last question"));
        assertEquals(Arrays.asList("call amma", "set a timer", "five minutes"), RecallParser.lastUserLines(log, 3));
        assertEquals("Timer set.", RecallParser.lastAssistantLine(log));
    }
}
