package com.example.voiceassistant.assist;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Writing and replying to emails: "send an email to Ravi", "email Ravi about the meeting saying
 * I'll be late", "write a mail to ravi at gmail dot com", "reply to this email", "reply to Ravi's
 * email". Runs before the built-ins, which would otherwise read the inbox for any "email" command.
 * Reading the inbox stays with {@link EmailFlow}.
 */
public final class EmailFeature implements Feature {
    @Override
    public String id() {
        return "email-compose";
    }

    @Override
    public boolean matches(String command) {
        return EmailComposer.isComposeRequest(command);
    }

    @Override
    public void handle(Conversation c, String command) {
        EmailDraftFlow.start(c, command);
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }
}
