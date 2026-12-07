package com.example.voiceassistant.features.schedmsg;

import com.example.voiceassistant.assist.TextPolisher;

import java.util.Locale;

/**
 * Writes the message itself, short and personal, the way the user would text it:
 * <ul>
 *   <li>"about the payment" -> "Hi Ravi, just a gentle reminder about the payment. Thanks!"</li>
 *   <li>"to follow up on the document" -> "Hi Ravi, just following up on the document. Any update?"</li>
 *   <li>"to send the bill" -> "Hi Ravi, just a reminder to send the bill. Thanks!"</li>
 *   <li>"saying good morning" -> "Good morning, Amma!"; "saying I'll be late" -> "I'll be late."</li>
 *   <li>"to wish him happy birthday" -> "Happy birthday, Ravi! Wishing you a wonderful year ahead."</li>
 * </ul>
 * "He/his" in the user's words become "you/your", since the message speaks to that person. Tamil
 * versions for the templates; the user's own Tamil words are kept as they are.
 */
final class SchedMsgDraft {
    private SchedMsgDraft() {}

    private static final String GREETING = "(?:good morning|good night|good evening|good afternoon|happy birthday|happy anniversary"
            + "|happy new year|happy diwali|happy pongal|happy deepavali|merry christmas|eid mubarak|congratulations|congrats"
            + "|hi|hello|hey|thank you|thanks|all the best|best of luck|good luck|get well soon|miss you|love you|take care)";

    static String draft(SchedMsgCommand.Content kind, String words, String personLabel, boolean tamil) {
        String name = firstName(personLabel);
        String w = words == null ? "" : words.trim().replaceAll("[.!]+$", "");
        if (w.matches("(?s).*[\\u0B80-\\u0BFF].*")) return TextPolisher.tidy(w);
        String low = w.toLowerCase(Locale.ROOT);
        switch (kind) {
            case ABOUT:
                return tamil ? "வணக்கம் " + name + ", " + toYou(w) + " பற்றி ஒரு சின்ன நினைவூட்டல். நன்றி!"
                        : "Hi " + name + ", just a gentle reminder about " + toYou(w) + ". Thanks!";
            case TO:
                return task(low, name, tamil);
            case SAY:
            default:
                return say(w, name);
        }
    }

    private static String say(String w, String name) {
        String low = w.toLowerCase(Locale.ROOT);
        if (low.matches(GREETING + "(?: (?:to you|dear))?")) return capital(low) + (name.isEmpty() ? "!" : ", " + name + "!");
        String t = TextPolisher.correct(toYou(w), name);
        return t.isEmpty() ? t : capital(t);
    }

    private static String task(String low, String name, boolean tamil) {
        String hi = (tamil ? "வணக்கம் " : "Hi ") + name + ", ";
        java.util.regex.Matcher m;
        if ((m = p("follow(?:ing)? up (?:on|about|regarding|with (?:him|her|them) (?:on|about))? ?(.+)").matcher(low)).matches()) {
            return tamil ? hi + toYou(m.group(1)) + " பற்றி கேட்கிறேன். ஏதாவது அப்டேட் உண்டா?"
                    : hi + "just following up on " + toYou(m.group(1)) + ". Any update?";
        }
        if ((m = p("(?:check|ask) (?:with (?:him|her|them) )?(?:on|about|in about|regarding) (.+)").matcher(low)).matches()
                || (m = p("ask (?:him|her|them) about (.+)").matcher(low)).matches()) {
            return tamil ? hi + toYou(m.group(1)) + " என்ன ஆச்சு?" : hi + "any update on " + toYou(m.group(1)) + "?";
        }
        if ((m = p("ask (?:him|her|them) (?:if|whether) (.+)").matcher(low)).matches()) {
            return hi + "just wanted to check if " + toYou(m.group(1)) + ".";
        }
        if ((m = p("(?:wish (?:him|her|them) (?:a )?)?happy (birthday|anniversary)(?: .*)?|wish (?:him|her|them) (?:on|for) (?:his|her|their) (birthday|anniversary)").matcher(low)).matches()) {
            String what = m.group(1) != null ? m.group(1) : m.group(2);
            if (tamil) return "இனிய " + ("birthday".equals(what) ? "பிறந்தநாள்" : "திருமண நாள்") + " வாழ்த்துகள் " + name + "!";
            return "Happy " + what + ", " + name + "! Wishing you a wonderful year ahead.";
        }
        if ((m = p("thank (?:him|her|them) (?:for )?(.+)").matcher(low)).matches()) {
            return tamil ? hi + toYou(m.group(1)) + " க்கு மிக்க நன்றி!" : hi + "thank you so much for " + toYou(m.group(1)) + "!";
        }
        if ((m = p("(?:tell|inform|let) (?:him|her|them) (?:know )?(?:that )?(.+)").matcher(low)).matches()) {
            return hi + uncapital(TextPolisher.correct(toYou(m.group(1)), name));
        }
        String t = toYou(low.replaceAll("^(?:please )", ""));
        return tamil ? hi + t + " — ஒரு சின்ன நினைவூட்டல். நன்றி!" : hi + "just a reminder to " + t + ". Thanks!";
    }

    /** The user's words about the person, turned to speak to them: "his bill" -> "your bill". */
    static String toYou(String s) {
        String t = " " + s.trim() + " ";
        String[][] swaps = {
                {"(?i) (?:he|she|they) (?:is|are) ", " you are "}, {"(?i) (?:he|she|they) was ", " you were "},
                {"(?i) (?:he|she|they) (?:has|have) ", " you have "}, {"(?i) (?:he's|she's|they're) ", " you're "},
                {"(?i) (?:does|do) (?:he|she|they) ", " do you "}, {"(?i) (?:is|are) (?:he|she|they) ", " are you "},
                {"(?i) (?:himself|herself|themselves) ", " yourself "}, {"(?i) (?:his|their) ", " your "},
                {"(?i) (?:he|she|they) ", " you "}, {"(?i) (?:him|them) ", " you "},
        };
        for (String[] sw : swaps) {
            String before;
            do {
                before = t;
                t = t.replaceAll(sw[0], sw[1]);
            } while (!t.equals(before));
        }
        // "her": "her bill" -> "your bill", "call her" -> "call you".
        t = t.replaceAll("(?i) her (?=[a-z])(?!(?:to|and|or|at|in|on|if|that|about|for|by)\\b)", " your ").replaceAll("(?i) her ", " you ");
        return t.trim();
    }

    /** "Ravi Kumar" -> "Ravi"; "Amma" stays. */
    static String firstName(String label) {
        if (label == null || label.trim().isEmpty()) return "";
        String first = label.trim().split("\\s+")[0];
        return capital(first);
    }

    private static java.util.regex.Pattern p(String regex) {
        return java.util.regex.Pattern.compile(regex);
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String uncapital(String s) {
        if (s.length() < 2 || s.startsWith("I ") || s.startsWith("I'")) return s;
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
