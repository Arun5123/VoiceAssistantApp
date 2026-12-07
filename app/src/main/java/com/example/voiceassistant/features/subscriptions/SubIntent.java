package com.example.voiceassistant.features.subscriptions;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a subscription question asks. Pure Java; input is the normalized English command. Null when
 * it isn't ours ("subscribe to this channel", "unsubscribe from these emails", "how much did I spend
 * on Netflix" stay with their features).
 */
public final class SubIntent {
    public enum Type { LIST, TOTAL, NEXT, STOP_TRACKING, RESUME_TRACKING, CANCEL, ALERTS_ON, ALERTS_OFF }

    public final Type type;
    /** The service named ("Netflix", or the words said), "" for none. */
    public final String name;
    /** NEXT without a name: how many days ahead to look. */
    public final int days;

    SubIntent(Type type, String name, int days) {
        this.type = type;
        this.name = name == null ? "" : name;
        this.days = days;
    }

    private static final String SUBS = "(?:subscriptions?|subscribed|recurring (?:payments?|charges?|debits?|bills?)"
            + "|auto ?debits?|autopays?|renewals?|சப்ஸ்கிரிப்ஷன்\\S*)";
    private static final Pattern SUB_WORD = Pattern.compile("\\b" + SUBS);
    private static final Pattern NOT_OURS = Pattern.compile("\\b(?:unsubscribe|subscribe to|subscribe (?:this|the|my)|"
            + "remind me|reminder to|set a|newsletter|channel|youtube channel|email list)\\b");
    private static final Pattern ALERTS = Pattern.compile("\\b(?:subscription|renewal|subscriptions|renewals) "
            + "(?:alerts?|reminders?|warnings?|notifications?|heads ups?)\\b");
    private static final Pattern OFF = Pattern.compile("\\b(?:stop|turn off|disable|don't|do not|no more|switch off|mute)\\b|நிறுத்து");
    private static final Pattern ON = Pattern.compile("\\b(?:start|turn on|enable|switch on|resume)\\b");
    private static final Pattern STOP = Pattern.compile("^(?:please )?(?:stop|don't|do not|no need to) (?:tracking|track|watching"
            + "|counting|monitoring) (?:my |the )?(.+?)(?: subscription| payments?| charges?)?$");
    private static final Pattern NOT_A_SUB = Pattern.compile("^(?:my |the )?(.+?) (?:is not|isn't|is no longer) a subscription$"
            + "|^(?:ignore|remove|forget|drop) (?:my |the )?(.+?) (?:subscription|from (?:my )?subscriptions)$");
    private static final Pattern CANCELLED = Pattern.compile("^i (?:have |just |already )?(?:cancell?ed|stopped|ended|unsubscribed from) "
            + "(?:my |the )?(.+?)(?: subscription| plan| membership)?$");
    private static final Pattern RESUME = Pattern.compile("^(?:please )?(?:start|resume|keep) (?:tracking|watching|counting) "
            + "(?:my |the )?(.+?)(?: subscription)?(?: again)?$|^track (?:my |the )?(.+?)(?: subscription)? again$");
    private static final Pattern CANCEL = Pattern.compile("^(?:please )?(?:cancel|stop|end) (?:my |the )?(.+?) "
            + "(?:subscription|membership|plan|autopay|auto debit)$");
    private static final Pattern NEXT_NAMED = Pattern.compile("\\bwhen (?:does|will|is|do) (?:my |the )?(.+?) "
            + "(?:renew|renews|renewal|subscription renew|get renewed|due for renewal|charge me|auto ?debit)\\b"
            + "|\\b(?:next|upcoming) (?:renewal|charge|payment) (?:for|of) (?:my |the )?(.+?)$");
    private static final Pattern NEXT_ANY = Pattern.compile("\\b(?:upcoming|next|coming up|due|any|which|what) .{0,25}"
            + "\\b(?:renewals?|renews?|renewing)\\b|\\b(?:renewals?|renewing|renews?) (?:this|next|coming) (?:week|month)\\b"
            + "|\\bwhat (?:renews|is renewing|subscriptions? renews?)\\b");
    private static final Pattern MONEY = Pattern.compile("\\b(?:how much|cost|costs|total|spend|spending|spent|add up|adds up|"
            + "come to|comes to|pay for|paying for|monthly bill|per month|a month|every month|எவ்வளவு)\\b");
    private static final Pattern LIST = Pattern.compile("\\b(?:what|which|list|show|tell|any|my|do i have|am i|all)\\b|^" + SUBS + "$");

    public static SubIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        if (ALERTS.matcher(c).find()) {
            if (OFF.matcher(c).find()) return new SubIntent(Type.ALERTS_OFF, "", 0);
            if (ON.matcher(c).find()) return new SubIntent(Type.ALERTS_ON, "", 0);
        }
        if (NOT_OURS.matcher(c).find()) return null;
        boolean subWord = SUB_WORD.matcher(c).find();
        Matcher m = RESUME.matcher(c);
        if (m.matches()) {
            String name = group(m);
            if (subWord || !Services.spoken(name).isEmpty()) return new SubIntent(Type.RESUME_TRACKING, clean(name), 0);
        }
        m = STOP.matcher(c);
        if (m.matches() && !ALERTS.matcher(c).find()) {
            String name = group(m);
            if (subWord || !Services.spoken(name).isEmpty()) return new SubIntent(Type.STOP_TRACKING, clean(name), 0);
        }
        m = NOT_A_SUB.matcher(c);
        if (m.matches()) return new SubIntent(Type.STOP_TRACKING, clean(group(m)), 0);
        m = CANCELLED.matcher(c);
        if (m.matches() && (subWord || !Services.spoken(group(m)).isEmpty())) {
            return new SubIntent(Type.STOP_TRACKING, clean(group(m)), 0);
        }
        m = CANCEL.matcher(c);
        if (m.matches() && !Services.spoken(group(m)).isEmpty()) return new SubIntent(Type.CANCEL, clean(group(m)), 0);
        m = NEXT_NAMED.matcher(c);
        if (m.find()) {
            String name = group(m);
            if (!Services.spoken(name).isEmpty()) return new SubIntent(Type.NEXT, clean(name), 0);
            if (name.matches("(?:my |the )?(?:subscriptions?|subscription|next one|anything)")) return new SubIntent(Type.NEXT, "", 30);
        }
        if (NEXT_ANY.matcher(c).find()) {
            int days = c.contains("this week") || c.contains("next few days") ? 7 : c.contains("next week") ? 14 : 30;
            return new SubIntent(Type.NEXT, "", days);
        }
        if (!subWord) return null;
        if (MONEY.matcher(c).find()) return new SubIntent(Type.TOTAL, "", 0);
        if (LIST.matcher(c).find()) return new SubIntent(Type.LIST, "", 0);
        return null;
    }

    private static String group(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i).trim();
        return "";
    }

    /** "netflix" -> "Netflix"; unknown words are kept as said. */
    private static String clean(String name) {
        String known = Services.spoken(name);
        return known.isEmpty() ? name.replaceAll("^(?:my|the) ", "").trim() : known;
    }
}
