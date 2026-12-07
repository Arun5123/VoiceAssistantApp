package com.example.voiceassistant.features.understand;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;

/** A conversation that only records what was said and keeps the pending question, so flows can be driven without a phone. */
final class FakeConversation implements Conversation {
    private final Context ctx;
    final List<String> said = new ArrayList<>();
    String question;
    Reply pending;
    boolean tamil;

    FakeConversation() {
        this(null);
    }

    FakeConversation(Context ctx) {
        this.ctx = ctx;
    }

    @Override
    public Context context() {
        return ctx;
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
    }

    @Override
    public void say(String text, boolean keepConversation, Runnable after) {
        said.add(text);
    }

    @Override
    public void progress(String text, Runnable afterSpoken) {
        said.add(text);
    }

    @Override
    public void ask(String q, Reply handler) {
        question = q;
        pending = handler;
    }

    @Override
    public void launchAndEnd(boolean launched, String message) {
        said.add(message);
    }

    @Override
    public String original() {
        return "";
    }

    @Override
    public boolean isYes(String reply) {
        return reply.matches("^(?:yes|yeah|yep|ok|okay|sure|correct|right|ya)\\b.*");
    }

    @Override
    public boolean isNo(String reply) {
        return reply.matches("^(?:no|nope|nah|cancel)\\b.*");
    }

    /** Answers the pending question the way the router would. */
    boolean answer(String reply) {
        Reply p = pending;
        pending = null;
        return p != null && p.handle(reply);
    }
}
