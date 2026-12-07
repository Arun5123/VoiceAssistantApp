package com.example.voiceassistant.features.readaloud;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understanding the read-aloud requests. Pure.
 * <ul>
 *   <li>{@link Kind#LAST_FROM}: "read my last WhatsApp message from Ravi", "read Ravi's last message",
 *       "what was Amma's last message", "read the latest text from Priya on Telegram"</li>
 *   <li>{@link Kind#THAT}: "read that message", "read that email", "read it to me"</li>
 *   <li>{@link Kind#AGAIN}: "read it again", "read that message again", "once more from the start"</li>
 *   <li>{@link Kind#SUMMARISE}: "summarise it", "summarise that email", "give me the gist", "what's the gist", "in short"</li>
 *   <li>{@link Kind#READ_ALL}: "read it all", "read the whole thing", "read the full message"</li>
 * </ul>
 * Reading the inbox ("read my latest email", "any emails from Ravi") stays with the email reader;
 * "read my chat with Ravi" stays with the chat reader; "summarise this page" stays with the screen reader.
 */
final class ReadCommand {

    enum Kind { LAST_FROM, THAT, AGAIN, SUMMARISE, READ_ALL }

    /** What kind of text the words named. */
    enum Source { MESSAGE, EMAIL, ANY }

    final Kind kind;
    final String name;
    /** "whatsapp", "telegram", "sms" or null. */
    final String app;
    final Source source;

    private ReadCommand(Kind kind, String name, String app, Source source) {
        this.kind = kind;
        this.name = name;
        this.app = app;
        this.source = source;
    }

    private static final String APP = "(whatsapp|whats app|telegram|sms|text|signal|instagram|teams)";
    private static final String MSG = "(?:message|msg|text|whatsapp|note|reply)";
    private static final String TAIL = "(?: (?:to me|for me|aloud|out loud|out|please|now))*$";

    private static final Pattern LAST_FROM = Pattern.compile("^(?:read|play|tell me)(?: me| out)? (?:my |the )?(?:last|latest|newest|most recent|recent|new) "
            + "(?:" + APP + " )?" + MSG + " (?:from|by|of) ([a-z][a-z .']{0,40}?)(?: (?:on|in) " + APP + ")?" + TAIL);
    private static final Pattern LAST_FROM_PLAIN = Pattern.compile("^read (?:me |out )?(?:the )?(?:" + APP + " )?" + MSG + " (?:from|by) ([a-z][a-z .']{0,40}?)"
            + "(?: (?:on|in) " + APP + ")?" + TAIL);
    private static final Pattern POSSESSIVE = Pattern.compile("^(?:read(?: me| out)?|what (?:was|is|'s)|whats) ([a-z][a-z .]{0,40}?)'s (?:last|latest|newest|new|recent) "
            + "(?:" + APP + " )?" + MSG + "(?: (?:on|in) " + APP + ")?" + TAIL);
    private static final Pattern WHAT_LAST = Pattern.compile("^what (?:was|is) the (?:last|latest) (?:" + APP + " )?" + MSG + " (?:from|by) ([a-z][a-z .']{0,40}?)(?: (?:on|in) " + APP + ")?$");

    /** "read my last WhatsApp message", "read the latest message": the newest from anyone. */
    private static final Pattern LAST_ANY = Pattern.compile("^(?:read|play|tell me)(?: me| out)? (?:my |the )?(?:last|latest|newest|most recent|new) "
            + "(?:" + APP + " )?" + MSG + "(?: (?:on|in) " + APP + ")?" + TAIL);

    private static final Pattern AGAIN = Pattern.compile("^(?:read|play) (?:it|that|this|the (?:message|email|mail|text)|that (?:message|email|mail|text)) "
            + "(?:again|once more|one more time)" + TAIL + "|^(?:read it )?(?:again )?from the (?:start|beginning)$");
    private static final Pattern READ_ALL = Pattern.compile("^(?:read|play) (?:it all|all of it|the whole (?:thing|message|email|mail|text)|"
            + "the (?:full|entire|complete) (?:thing|message|email|mail|text)|everything|it in full|it fully)" + TAIL);
    private static final Pattern THAT = Pattern.compile("^read (?:me )?(?:that (?:message|email|mail|text|one)|the (?:message|email|mail))(?: (?:to me|for me|aloud|out loud|out|please|now|in full))*$"
            + "|^read (?:that|it) (?:to me|for me|aloud|out loud)$|^read it$|^read that$");
    private static final Pattern SUMMARISE = Pattern.compile("^(?:can you |could you |please )?(?:summari[sz]e|sum up) (?:it|that|them|the (?:message|email|mail|text)|"
            + "that (?:message|email|mail|text))(?: (?:for me|please|quickly|briefly))*$|^(?:summari[sz]e|summary|summary please)$"
            + "|^(?:give me |tell me )?(?:the |a )?(?:gist|short version|summary)(?: of (?:it|that|the (?:message|email|mail)))?(?: please)?$"
            + "|^what(?:'s| is) the gist$|^in short$|^(?:tldr|tl dr)$|^(?:just )?(?:the )?main points$");

    private static final Pattern NOT_A_NAME = Pattern.compile("^(?:it|that|this|them|me|my|the|everyone|anyone|someone|whatsapp|telegram|"
            + "inbox|the screen|this chat|the chat|this page|the page|my inbox|gmail|outlook|today|yesterday)$");

    /** The request, or null when this isn't a read-aloud command. */
    static ReadCommand parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replaceAll("[.!?]+$", "");
        if (c.isEmpty()) return null;
        Matcher m;
        for (Pattern p : new Pattern[]{LAST_FROM, LAST_FROM_PLAIN, WHAT_LAST}) {
            m = p.matcher(c);
            if (m.matches()) {
                return named(m.group(2), m.group(1) != null ? m.group(1) : m.group(3));
            }
        }
        m = LAST_ANY.matcher(c);
        if (m.matches()) {
            String app = m.group(1) != null ? m.group(1) : m.group(2);
            if (app != null) app = app.replace("whats app", "whatsapp").replace("text", "sms");
            return new ReadCommand(Kind.LAST_FROM, null, app, Source.MESSAGE);
        }
        m = POSSESSIVE.matcher(c);
        if (m.matches()) return named(m.group(1), m.group(2) != null ? m.group(2) : m.group(3));
        if (AGAIN.matcher(c).matches()) return new ReadCommand(Kind.AGAIN, null, null, sourceOf(c));
        if (READ_ALL.matcher(c).matches()) return new ReadCommand(Kind.READ_ALL, null, null, sourceOf(c));
        if (THAT.matcher(c).matches()) return new ReadCommand(Kind.THAT, null, null, sourceOf(c));
        if (SUMMARISE.matcher(c).matches()) return new ReadCommand(Kind.SUMMARISE, null, null, sourceOf(c));
        return null;
    }

    private static ReadCommand named(String rawName, String app) {
        String name = rawName == null ? "" : rawName.trim().replaceFirst("^(?:my|the)\\s+", "").trim();
        if (name.isEmpty() || NOT_A_NAME.matcher(name).matches() || name.split("\\s+").length > 4) return null;
        String a = app == null ? null : app.replace("whats app", "whatsapp").replace("text", "sms");
        return new ReadCommand(Kind.LAST_FROM, name, a, Source.MESSAGE);
    }

    private static Source sourceOf(String c) {
        if (c.matches(".*\\b(?:e-?mail|mail)\\b.*")) return Source.EMAIL;
        if (c.matches(".*\\b(?:message|text|msg)\\b.*")) return Source.MESSAGE;
        return Source.ANY;
    }

    /** Whether this request needs something already read or mentioned ("it", "that") to work on. */
    boolean needsEarlier() {
        return kind == Kind.AGAIN || kind == Kind.SUMMARISE || kind == Kind.READ_ALL
                || (kind == Kind.THAT && source == Source.ANY);
    }
}
