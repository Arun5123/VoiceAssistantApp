package com.example.voiceassistant.features.chatread;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The spoken form of the last messages of a chat: "Your chat with Ravi, last 3 messages: …". */
final class ChatSpeech {
    private ChatSpeech() {}

    static final int MAX_CHARS = 300;
    private static final Map<String, String[]> MEDIA = new HashMap<>();

    static {
        media("ஒரு படம்", "a photo", "photo", "image", "picture");
        media("ஒரு வீடியோ", "a video", "video");
        media("ஒரு குரல் செய்தி", "a voice message", "voice message", "audio", "voice note", "voice call message");
        media("ஒரு GIF", "a GIF", "gif");
        media("ஒரு ஸ்டிக்கர்", "a sticker", "sticker");
        media("ஒரு ஆவணம்", "a document", "document", "pdf");
        media("ஒரு இருப்பிடம்", "a location", "location", "live location");
        media("ஒரு தொடர்பு அட்டை", "a contact card", "contact");
        media("நீக்கப்பட்ட செய்தி", "a deleted message", "this message was deleted", "you deleted this message", "message deleted",
                "this message has been deleted");
    }

    private static void media(String tamil, String english, String... shown) {
        for (String s : shown) MEDIA.put(s, new String[]{tamil, english});
    }

    /**
     * @param name the chat's name to mention (contact or group), or null
     * @param n    how many of the latest messages to read
     */
    static String speak(ChatScreen screen, String name, int n, boolean tamil) {
        List<ChatMessage> msgs = screen.last(n);
        StringBuilder sb = new StringBuilder(intro(name, msgs.size(), screen.group, tamil));
        String previous = null;
        boolean sawMine = false;
        for (ChatMessage m : msgs) {
            String speaker = m.fromMe ? (tamil ? "நீங்கள்" : "You") : m.sender;
            // In a one-to-one chat, apps mark only the owner's messages; unmarked ones after those are the other person's.
            if (speaker == null && sawMine && !screen.group && name != null) speaker = name;
            if (m.fromMe) sawMine = true;
            sb.append(' ');
            if (speaker != null && !speaker.equals(previous)) sb.append(speaker).append(": ");
            sb.append(text(m.text, tamil));
            if (speaker != null) previous = speaker;
        }
        return sb.toString().trim();
    }

    static String intro(String name, int count, boolean group, boolean tamil) {
        if (tamil) {
            String what = count == 1 ? "கடைசி செய்தி" : "கடைசி " + count + " செய்திகள்";
            return name == null ? what + ":" : name + (group ? " குழுவில் " : " உடனான உரையாடலில் ") + what + ":";
        }
        String what = count == 1 ? "the last message" : "the last " + count + " messages";
        if (name == null) return Character.toUpperCase(what.charAt(0)) + what.substring(1) + ":";
        return (group ? "In " + name + ", " : "Your chat with " + name + ", ") + what + ":";
    }

    /** One message ready for speech: media placeholders in words, long ones cut, ending in a stop. */
    static String text(String raw, boolean tamil) {
        String t = raw.trim();
        String[] m = MEDIA.get(t.toLowerCase(Locale.ROOT).replaceAll("[.\\s]+$", ""));
        if (m != null) t = tamil ? m[0] : m[1];
        if (t.length() > MAX_CHARS) {
            int cut = t.lastIndexOf(' ', MAX_CHARS);
            t = t.substring(0, cut > MAX_CHARS / 2 ? cut : MAX_CHARS) + "…";
        }
        if (!t.matches("(?s).*[.!?…।]$")) t += ".";
        return t;
    }
}
