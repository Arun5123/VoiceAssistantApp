package com.example.voiceassistant.features.voicenote;

import com.example.voiceassistant.features.wishes.Occasion;
import com.example.voiceassistant.features.wishes.WishCommands;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure parsing of "send a birthday wish voice note to Arun on WhatsApp", "send Amma a good-night
 * voice message on Telegram", "send Ravi a voice note in your voice saying I'll be late".
 *
 * <p>A plain "send a voice message to Ravi" (no occasion, no words, not "your voice") is the user
 * recording their own voice: that stays with the messaging flow.
 */
public final class VoiceNoteCommands {
    private VoiceNoteCommands() {}

    public static final class Parsed {
        /** Spoken name ("amma", "arun"), or null to ask. */
        public final String name;
        public final Occasion occasion;
        /** "whatsapp", "whatsapp business", "telegram", other app words, or null. */
        public final String app;
        public final Boolean tamil;
        /** The words to say ("saying ..."), or null. */
        public final String text;

        Parsed(String name, Occasion occasion, String app, Boolean tamil, String text) {
            this.name = name;
            this.occasion = occasion;
            this.app = app;
            this.tamil = tamil;
            this.text = text;
        }

        @Override
        public String toString() {
            return name + "|" + occasion + "|" + app + "|" + tamil + "|" + text;
        }
    }

    private static final Pattern VOICE = Pattern.compile(
            "\\b(?:voice (?:note|notes|message|messages|msg|clip|wish|greeting)|audio (?:message|note|clip|wish|greeting))\\b");
    private static final Pattern SEND = Pattern.compile("\\b(?:send|forward|share)\\b");
    private static final Pattern JARVIS_VOICE = Pattern.compile(
            "\\s*\\b(?:in|with|using) (?:your|jarvis|jarvis's|jarviss|the assistant's|a generated|an ai) voice\\b|\\bgenerated\\b|\\btts\\b");
    private static final Pattern RECORD = Pattern.compile("\\brecord(?:ing)?\\b");
    private static final Pattern SAYING = Pattern.compile(
            "\\s+(?:saying|that says|which says|to say|and say|telling (?:him|her|them)|with the words)\\s+(.+)$");
    private static final Pattern APP = Pattern.compile(
            "\\s+(?:on|via|through|using|by|over|in)\\s+(?:the\\s+)?(whatsapp business|whatsapp|telegram|signal|sms|teams|instagram|text message)\\b");
    private static final Pattern LANG = Pattern.compile("\\s+(?:in|into)\\s+(tamil|english)\\b");
    private static final Pattern TO_NAME = Pattern.compile("^(?:to|for)\\s+(.+)$");
    private static final Pattern LEAD = Pattern.compile("^(?:please |can you |could you |jarvis |now )*(?:send|forward|share)\\s+");
    private static final Pattern TAIL_TO = Pattern.compile("\\b(?:to|for)\\s+(.+?)(?:\\s+(?:as|in|with)(?:\\s+an?)?)?$");

    /** The request, or null when it isn't a generated voice note. */
    public static Parsed parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).replace('-', ' ').replaceAll("\\s+", " ").trim();
        if (!SEND.matcher(c).find() || !VOICE.matcher(c).find()) return null;

        String text = null;
        Matcher say = SAYING.matcher(c);
        if (say.find()) {
            text = say.group(1).trim();
            c = c.substring(0, say.start()).trim();
        }
        boolean jarvisVoice = JARVIS_VOICE.matcher(c).find();
        c = JARVIS_VOICE.matcher(c).replaceAll(" ").replaceAll("\\s+", " ").trim();
        Occasion occasion = Occasion.in(c);
        if (occasion == null && text == null && !jarvisVoice) return null; // their own recorded voice
        if (RECORD.matcher(c).find() && !jarvisVoice) return null;

        String app = null;
        Matcher a = APP.matcher(c);
        if (a.find()) {
            app = a.group(1).equals("text message") ? "sms" : a.group(1);
            c = (c.substring(0, a.start()) + c.substring(a.end())).trim();
        }
        Boolean tamil = null;
        Matcher l = LANG.matcher(c);
        if (l.find()) {
            tamil = l.group(1).equals("tamil");
            c = (c.substring(0, l.start()) + c.substring(l.end())).trim();
        }

        Matcher v = VOICE.matcher(c);
        if (!v.find()) return null;
        String before = c.substring(0, v.start()).trim();
        String after = c.substring(v.end()).trim();
        String name = null;
        Matcher to = TO_NAME.matcher(after);
        if (to.find()) name = to.group(1);
        if (name == null) {
            Matcher t = TAIL_TO.matcher(before);
            if (t.find()) name = t.group(1);
        }
        if (name == null) {
            // "send amma a good night voice message": the words between "send" and "a".
            Matcher lead = LEAD.matcher(before);
            if (lead.find()) {
                String rest = before.substring(lead.end());
                Matcher art = Pattern.compile("^(.+?)\\s+(?:a|an|my|the|one)\\b").matcher(rest);
                if (art.find() && !art.group(1).matches("(?:a|an|my|the)")) name = art.group(1);
            }
        }
        return new Parsed(WishCommands.cleanName(name), occasion, app, tamil, text);
    }
}
