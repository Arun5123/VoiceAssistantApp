package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** A scripted conversation for the flow tests (English unless {@code tamil}). */
public class FakeConversationTest implements Conversation {
    final List<String> said = new ArrayList<>();
    Reply pending;
    boolean ended;
    boolean launched;
    boolean tamil;

    @Override
    public Context context() {
        return null;
    }

    @Override
    public boolean tamil() {
        return tamil;
    }

    @Override
    public String t(String ta, String en) {
        return tamil ? ta : en;
    }

    @Override
    public void reply(String text) {
        said.add(text);
        pending = null;
        ended = true;
    }

    @Override
    public void say(String text, boolean keep, Runnable after) {
        said.add(text);
        if (after != null) after.run();
    }

    @Override
    public void progress(String text, Runnable after) {
        said.add("~" + text);
        if (after != null) after.run();
    }

    @Override
    public void ask(String question, Reply handler) {
        said.add(question);
        pending = handler;
    }

    @Override
    public void launchAndEnd(boolean ok, String message) {
        said.add(message);
        launched = ok;
        pending = null;
        ended = true;
    }

    @Override
    public String original() {
        return "";
    }

    @Override
    public boolean isYes(String r) {
        return r.matches("(?i)yes|yeah|ok|okay|sure|go ahead|do it|yes please");
    }

    @Override
    public boolean isNo(String r) {
        return r.matches("(?i)no|nope|no thanks|don'?t");
    }

    /** Answers the pending question; returns what the handler returned. */
    boolean answer(String reply) {
        Reply r = pending;
        if (r == null) throw new AssertionError("nothing was asked; said: " + said);
        pending = null;
        boolean handled = r.handle(reply);
        if (!handled) pending = r;
        return handled;
    }

    String last() {
        return said.isEmpty() ? "" : said.get(said.size() - 1);
    }

    @Test
    public void scripted() {
        FakeConversationTest c = new FakeConversationTest();
        c.ask("q?", r -> r.equals("yes"));
        assertFalse(c.answer("what"));
        assertTrue(c.answer("yes"));
    }
}
