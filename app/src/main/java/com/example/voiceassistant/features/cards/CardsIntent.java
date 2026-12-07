package com.example.voiceassistant.features.cards;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What the user says about the pop-up itself (command is English, lower-case, punctuation stripped). Pure. */
public final class CardsIntent {
    public enum Type { CLOSE, AGAIN, POPUPS_OFF, POPUPS_ON, PORTFOLIO, WATCHLIST }

    public final Type type;

    private CardsIntent(Type type) {
        this.type = type;
    }

    private static final String POP = "pop ?ups?|popups?|pop up windows?|cards?|detail cards?";
    private static final Pattern CLOSE = Pattern.compile(
            "^(?:(?:ok |okay |please |jarvis )*)(?:close|dismiss|hide|remove|clear|get rid of)(?: (?:it|this|that|the details?|the window|the (?:" + POP + ")|(?:" + POP + ")))(?: now| please)?$");
    private static final Pattern AGAIN = Pattern.compile(
            "^(?:(?:ok |okay |please |jarvis )*)(?:"
                    + "show (?:me )?(?:it|that|this|the (?:" + POP + ")|(?:" + POP + ")) again"
                    + "|show (?:me )?(?:the )?(?:details|detail|full details|more details)(?: again)?"
                    + "|show (?:me )?(?:that|it|this) in detail"
                    + "|(?:pop|bring) (?:it|that|the (?:" + POP + ")) (?:up|back)(?: again)?"
                    + "|(?:open|show) the (?:" + POP + ")(?: again)?"
                    + "|(?:" + POP + ") again)(?: please)?$");
    private static final Pattern OFF = Pattern.compile(
            "^(?:(?:ok |okay |please |jarvis )*)(?:stop showing (?:the |any |me )?(?:" + POP + ")"
                    + "|no more (?:" + POP + ")"
                    + "|(?:turn|switch) off (?:the |all )?(?:" + POP + ")"
                    + "|disable (?:the |all )?(?:" + POP + ")"
                    + "|(?:do not|don't|dont) show (?:me )?(?:the |any )?(?:" + POP + "))(?: please)?$");
    private static final Pattern ON = Pattern.compile(
            "^(?:(?:ok |okay |please |jarvis )*)(?:show (?:the |me )?(?:pop ?ups?|popups?) again"
                    + "|start showing (?:the )?(?:" + POP + ")"
                    + "|(?:turn|switch) on (?:the |all )?(?:" + POP + ")"
                    + "|enable (?:the |all )?(?:" + POP + ")"
                    + "|(?:" + POP + ") on)(?: please)?$");
    private static final Pattern LIST = Pattern.compile(
            "^(?:(?:ok |okay |please |jarvis )*)(?:(?:show|give|open) (?:me )?(?:my |the )?(portfolio|watch ?list)(?: in)? (?:details?|in detail|breakdown|as a card|in a (?:pop ?up|popup|card)|as a (?:pop ?up|popup))"
                    + "|(?:show|give) (?:me )?(?:my |the )?(portfolio|watch ?list) (?:details?|breakdown)"
                    + "|(?:my |the )?(portfolio|watch ?list) (?:details?|in detail|breakdown))(?: please)?$");

    /** Null when the command isn't about the pop-up. POPUPS_ON is checked first: "show pop ups again" is not AGAIN. */
    public static CardsIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim().replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        if (ON.matcher(c).matches()) return new CardsIntent(Type.POPUPS_ON);
        if (OFF.matcher(c).matches()) return new CardsIntent(Type.POPUPS_OFF);
        if (CLOSE.matcher(c).matches()) return new CardsIntent(Type.CLOSE);
        if (AGAIN.matcher(c).matches()) return new CardsIntent(Type.AGAIN);
        Matcher m = LIST.matcher(c);
        if (m.matches()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            return new CardsIntent(w.startsWith("portfolio") ? Type.PORTFOLIO : Type.WATCHLIST);
        }
        return null;
    }
}
