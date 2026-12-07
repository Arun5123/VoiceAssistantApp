package com.example.voiceassistant.features.inbox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Warm, personal follow-ups for chats the owner already wrote in last, when that message asked
 * something or waited on the other person ("Can you send the document?" two days ago, no answer).
 * Short and human, never pushy. Pure.
 */
final class FollowUpWriter {
    private FollowUpWriter() {}

    private static final Pattern WAITS = Pattern.compile(
            "\\?|\\b(?:let me know|please (?:send|share|confirm|check|call|reply|update)|can you|could you|will you|would you"
                    + "|when (?:can|will|are) you|waiting for|call me|ping me|send me|share (?:the|it|that)|update me|any update"
                    + "|did you|have you|remind me)\\b|சொல்லுங்க|அனுப்புங்க|சொல்லு|அனுப்பு");
    /** "send the document", "share the photos": what the owner was waiting for. */
    private static final Pattern THING = Pattern.compile(
            "(?i)\\b(?:send|share|forward|bring|return|give)(?: me| us)?\\s+(?:the |that |those |your )?([a-z][a-z ]{2,30}?)"
                    + "(?:\\s+(?:by|before|today|tomorrow|tonight|please|when|if|asap)\\b|[?.!,]|$)");

    static boolean worthFollowingUp(String myLast) {
        return myLast != null && !myLast.trim().isEmpty() && WAITS.matcher(myLast.toLowerCase(Locale.ROOT)).find();
    }

    /** Two or three follow-ups to {@code name} about the owner's {@code myLast} message. */
    static List<String> suggest(String name, String myLast, boolean tamil) {
        String first = firstName(name);
        List<String> out = new ArrayList<>();
        String thing = thing(myLast);
        if (tamil) {
            if (thing != null) out.add("ஹாய் " + first + ", " + thing + " பற்றி ஒரு சின்ன நினைவூட்டல். நேரம் கிடைக்கும்போது அனுப்புங்க, நன்றி!");
            out.add("ஹாய் " + first + ", என் முந்தைய மெசேஜ் பார்த்தீங்களா? அவசரம் இல்லை, நேரம் கிடைக்கும்போது சொல்லுங்க.");
            out.add("எப்படி இருக்கீங்க " + first + "? என் கடைசி மெசேஜ் பற்றி சும்மா கேட்கிறேன்.");
            return out.subList(0, Math.min(3, out.size()));
        }
        if (thing != null) out.add("Hi " + first + ", just a gentle reminder about the " + thing + ". Whenever you get a moment, thanks!");
        out.add("Hey " + first + ", just checking in on my last message. No rush, let me know when you can.");
        out.add("Hope you're doing well, " + first + "! Just following up on what I asked earlier.");
        if (out.size() < 3) out.add("Hi " + first + ", did you get a chance to see my message?");
        return out.subList(0, Math.min(3, out.size()));
    }

    static String thing(String myLast) {
        if (myLast == null) return null;
        Matcher m = THING.matcher(myLast);
        if (!m.find()) return null;
        String t = m.group(1).trim().replaceFirst("(?i)\\s+(?:to me|to us|with me)$", "");
        if (t.matches("(?i)(?:it|that|this|me|them|him|her|you|a message|message|msg)")) return null;
        return t;
    }

    static String firstName(String name) {
        if (name == null) return "";
        String n = ScreenWords.clean(name).replaceFirst("^~\\s?", "");
        if (ScreenWords.looksLikeNumber(n)) return "there";
        String[] parts = n.split("\\s+");
        String first = parts[0];
        // "Dr. Ravi", "Mr Kumar": the name after a title.
        if (parts.length > 1 && first.matches("(?i)(?:dr|mr|mrs|ms|prof|sri|shri)\\.?")) first = parts[1];
        return first;
    }
}
