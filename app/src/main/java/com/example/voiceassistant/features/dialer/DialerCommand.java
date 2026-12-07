package com.example.voiceassistant.features.dialer;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Voice phrases for the phone app: "make Jarvis my phone app", "switch back to Samsung phone", "is Jarvis my phone app", "open the dialer".
 * Calling a person ("call Amma") is not here.
 */
public final class DialerCommand {
    private DialerCommand() {}

    public enum Kind { MAKE_DEFAULT, SWITCH_BACK, STATUS, OPEN }

    private static Pattern p(String re) {
        return Pattern.compile("^(?:" + re + ")$");
    }

    private static final String APP = "(?:phone|dialer|dialler|calling|call|dialing|dialling)(?: app| application)?";
    private static final Pattern MAKE = p("(?:please )?(?:make|set|use|keep) jarvis (?:as )?(?:my |the |our )?(?:default |main |primary )?" + APP
            + "|(?:please )?(?:make|set) jarvis (?:as )?(?:my |the )default (?:phone|dialer|dialler|calling) app"
            + "|(?:please )?(?:make|set) (?:me |my )?(?:default |main )?(?:phone|dialer) app (?:to )?jarvis"
            + "|(?:please )?(?:set|make) jarvis (?:as )?(?:my |the )?default (?:for )?(?:calls|phone calls)");
    private static final Pattern BACK = p("(?:please )?(?:switch|go|change|move|set it) back to (?:the |my )?(?:samsung|old|normal|original|stock|default) (?:phone|dialer|dialler|calling)(?: app)?"
            + "|(?:please )?(?:stop|quit) using jarvis (?:as |for )?(?:my |the )?(?:default )?(?:phone|dialer|dialler|calls)(?: app)?"
            + "|(?:please )?(?:remove|undo) jarvis (?:as )?(?:my |the )?(?:default )?(?:phone|dialer|dialler)(?: app)?"
            + "|(?:please )?(?:use|bring back) (?:the )?samsung (?:phone|dialer|dialler)(?: app)?(?: again)?");
    private static final Pattern STATUS = p("is jarvis (?:my |the )?(?:default |main )?(?:phone|dialer|dialler|calling)(?: app)?"
            + "|(?:am i|are we) using jarvis (?:as |for )?(?:my |the )?(?:phone|dialer|dialler|calls)(?: app)?"
            + "|(?:which|what) (?:is |s )?(?:my |the )?(?:default )?(?:phone|dialer|dialler) app");
    private static final Pattern OPEN = p("(?:please )?(?:open|show|launch|start) (?:the |my )?(?:jarvis )?(?:dialer|dialler|keypad|dial pad|dialpad|phone keypad|number pad)");

    static String norm(String s) {
        if (s == null) return "";
        String c = s.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "").replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        c = c.replaceFirst("^(?:hey |ok |okay )?jarvis ", "");
        // "jarvis" alone as the target must survive the strip above ("make jarvis ...").
        return c;
    }

    public static Kind parse(String command) {
        String raw = command == null ? "" : command.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "").replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        if (raw.isEmpty()) return null;
        String[] forms = {raw, norm(command)};
        for (String c : forms) {
            if (BACK.matcher(c).matches()) return Kind.SWITCH_BACK;
            if (MAKE.matcher(c).matches()) return Kind.MAKE_DEFAULT;
            if (STATUS.matcher(c).matches()) return Kind.STATUS;
            if (OPEN.matcher(c).matches()) return Kind.OPEN;
        }
        return null;
    }
}
