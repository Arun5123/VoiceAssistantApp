package com.example.voiceassistant.features.voicenote;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Voice notes in Jarvis's own voice, made on the phone and sent to a chat after a clear yes.
 *
 * <p>What the user can say:
 * <ul>
 *   <li>"send a birthday wish voice note to Arun on WhatsApp"</li>
 *   <li>"send Amma a good-night voice message on Telegram"</li>
 *   <li>"send Ravi a voice note in your voice saying I'll be late"</li>
 *   <li>"send Priya an anniversary voice message in Tamil"</li>
 *   <li>then: "another one", "in Tamil", "say ...", "change it", "play it", "send it", "no";
 *       "whose voice is it?" (Jarvis says it's its own voice, not the user's)</li>
 * </ul>
 * A plain "send a voice message to Ravi" stays with the messaging flow (the user records it).
 */
public class VoiceNoteFeature implements Feature {
    @Override
    public String id() {
        return "voicenote";
    }

    @Override
    public boolean matches(String command) {
        return VoiceNoteCommands.parse(command) != null;
    }

    /** Before the built-in messaging, which would otherwise record the user's own voice. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        VoiceNoteCommands.Parsed p = VoiceNoteCommands.parse(command);
        if (p == null) {
            c.reply(c.t("மன்னிக்கவும், அது புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        VoiceNoteFlow.start(c, p);
    }
}
