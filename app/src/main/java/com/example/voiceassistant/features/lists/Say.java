package com.example.voiceassistant.features.lists;

import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.utils.Conversation;

/**
 * Replies that carry the user's own words (list items, remembered facts, names). They are built in
 * English and, when the user asked for Tamil, translated on the device (never sent to a server).
 */
final class Say {
    private Say() {}

    static void reply(Conversation c, String english) {
        if (!c.tamil()) {
            c.reply(english);
            return;
        }
        LanguageTools.translate(english, true, (text, ok) -> c.reply(text));
    }

    static void ask(Conversation c, String english, Conversation.Reply handler) {
        if (!c.tamil()) {
            c.ask(english, handler);
            return;
        }
        LanguageTools.translate(english, true, (text, ok) -> c.ask(text, handler));
    }
}
