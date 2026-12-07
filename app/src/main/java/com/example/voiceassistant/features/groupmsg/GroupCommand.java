package com.example.voiceassistant.features.groupmsg;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the user asked about group messages (pure parsing of the lower-case English command).
 * <ul>
 *   <li>SEND: "tell the family group I'll be late", "message the office group that the meeting is moved to 4",
 *       "let the cricket group know I can't come", "send I'm on my way to the family group",
 *       "post in the school group on telegram saying ...", "tell the group Kutty Family that ..."</li>
 *   <li>ALIAS: "family group means Kutty Family", "the office group is called Team Alpha",
 *       "save Kutty Family as the family group", "when I say family group I mean Kutty Family"</li>
 *   <li>FORGET: "forget the family group"</li>
 *   <li>LIST: "which groups do you know", "list my groups"</li>
 * </ul>
 * Every pattern names the word "group", so messages to people ("tell Ravi ...") stay with messaging.
 */
final class GroupCommand {
    enum Kind { SEND, ALIAS, FORGET, LIST }

    final Kind kind;
    /** The group as spoken ("family", "kutty family"); for ALIAS, the short name. */
    final String group;
    /** SEND: the message words as spoken. ALIAS: the group's real title. */
    final String text;
    /** "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger" or "" when not said. */
    final String app;

    private GroupCommand(Kind kind, String group, String text, String app) {
        this.kind = kind;
        this.group = group == null ? "" : group.trim();
        this.text = text == null ? "" : text.trim();
        this.app = app == null ? "" : app;
    }

    static final String WHATSAPP = "com.whatsapp";
    static final String WHATSAPP_BUSINESS = "com.whatsapp.w4b";
    static final String TELEGRAM = "org.telegram.messenger";

    private static final String LEAD = "^(?:hey jarvis |jarvis |ok |okay |please |can you |could you |would you )*";
    private static final String END = "(?: please| jarvis)?$";
    private static final String DET = "(?:the |my |our |that )?";
    /** A group's short name: a few words before "group". */
    private static final String NAME = "([a-z0-9\\u0B80-\\u0BFF][a-z0-9\\u0B80-\\u0BFF'&. -]{0,40}?)";
    private static final String SEP = "(?:,? that|,? saying|,? to say|:|,)?";
    private static final Pattern APP = Pattern.compile(
            " (?:on|in|via|through|using|over) (whatsapp business|whatsapp|telegram)\\b");

    private static Pattern p(String regex) {
        return Pattern.compile(LEAD + regex + END);
    }

    private static final Pattern TELL = p("(?:tell|inform|update|let) " + DET + NAME + " group(?: know)?" + SEP + " (.+)");
    private static final Pattern MESSAGE = p("(?:message|text|ping|whatsapp|write to|post (?:to|in|on)|send (?:a |an )?(?:message|text|note|update) (?:to|in|on)"
            + "|drop (?:a )?(?:message|line|note) (?:to|in|on)|send to) " + DET + NAME + " group" + SEP + " (.+)");
    private static final Pattern SEND_TO = p("(?:send|post|say|share|write) (.+) (?:to|in|on) " + DET + NAME + " group");
    private static final Pattern NAMED = p("(?:tell|message|text|post in|send a message to|write to) (?:the )?group (?:called |named )?(.+?)"
            + "(?:,? that|,? saying|,? to say|:) (.+)");

    private static final Pattern ALIAS_MEANS = p(DET + NAME + " group (?:means|is called|is named|is|=) (.+)");
    private static final Pattern ALIAS_SAVE = p("(?:save|remember|call|set|name) (.+?) as " + DET + NAME + " group");
    private static final Pattern ALIAS_WHEN = p("(?:when i say|by) " + DET + NAME + " group,? i mean (.+)");
    private static final Pattern FORGET = p("(?:forget|remove|delete|clear) " + DET + NAME + " group(?: name| alias)?");
    private static final Pattern LIST = p("(?:which|what) (?:whatsapp |telegram )?groups(?: (?:do you know|do|can you message|have you seen|can i message|do i have|you know))?"
            + "|(?:list|show|tell me) (?:my |the )?(?:message |chat |whatsapp |telegram )?groups(?: you know)?");

    /** "my blood group is unknown" / "my age group is ...": the profile's, never a chat-group alias. */
    private static final Pattern NOT_A_GROUP = Pattern.compile("\\bblood (?:group|type|pressure)\\b|\\bage group\\b");

    /** Things that aren't a text message: photos, files, voice notes (other features). */
    private static final Pattern NOT_TEXT = Pattern.compile("\\b(?:voice (?:message|note|clip)|audio|photo|picture|pic|image|video|file|document|pdf|location|sticker)s?\\b");

    /** The parsed command, or null when this isn't about a group message. */
    static GroupCommand parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ");
        if (!c.contains("group")) return null;

        Matcher m = LIST.matcher(c);
        if (m.matches()) return new GroupCommand(Kind.LIST, "", "", "");
        m = FORGET.matcher(c);
        if (m.matches()) return new GroupCommand(Kind.FORGET, cleanName(m.group(1)), "", "");
        m = ALIAS_WHEN.matcher(c);
        if (m.matches()) return alias(m.group(1), m.group(2));
        m = ALIAS_SAVE.matcher(c);
        if (m.matches()) return alias(m.group(2), m.group(1));
        m = ALIAS_MEANS.matcher(c);
        if (m.matches() && !m.group(1).matches("(?:which|what|who|where).*")
                && !NOT_A_GROUP.matcher(c).find()) return alias(m.group(1), m.group(2));

        String app = "";
        Matcher a = APP.matcher(c);
        if (a.find()) {
            app = appPackage(a.group(1));
            c = (c.substring(0, a.start()) + c.substring(a.end())).replaceAll("\\s+", " ").trim();
        }
        if (NOT_TEXT.matcher(c).find()) return null;
        for (Pattern pattern : new Pattern[]{NAMED, TELL, MESSAGE}) {
            m = pattern.matcher(c);
            if (m.matches()) return send(m.group(1), m.group(2), app);
        }
        m = SEND_TO.matcher(c);
        if (m.matches()) return send(m.group(2), m.group(1), app);
        return null;
    }

    private static GroupCommand send(String group, String text, String app) {
        String g = cleanName(group);
        String t = text == null ? "" : text.trim();
        if (g.isEmpty() || t.isEmpty() || g.split(" ").length > 5) return null;
        return new GroupCommand(Kind.SEND, g, t, app);
    }

    private static GroupCommand alias(String shortName, String title) {
        String s = cleanName(shortName);
        String t = title == null ? "" : title.trim().replaceAll("^(?:the |called |named )", "").replaceAll(" group$", "");
        if (s.isEmpty() || t.isEmpty() || t.split(" ").length > 6 || s.split(" ").length > 4) return null;
        return new GroupCommand(Kind.ALIAS, s, t, "");
    }

    /** "the family" -> "family"; drops a doubled "group" and a trailing "whatsapp". */
    static String cleanName(String name) {
        if (name == null) return "";
        return name.trim().replaceAll("^(?:the|my|our|that) ", "").replaceAll(" (?:whatsapp|telegram|chat)$", "")
                .replaceAll("\\s+", " ").trim();
    }

    static String appPackage(String spoken) {
        if (spoken == null) return "";
        switch (spoken.trim()) {
            case "whatsapp business": return WHATSAPP_BUSINESS;
            case "whatsapp": return WHATSAPP;
            case "telegram": return TELEGRAM;
            default: return "";
        }
    }
}
