package com.example.voiceassistant.features.sheets;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The voice phrases of the sheets feature. Pure: reads the cleaned English command. Whole-sentence patterns only; "how much did I
 * spend on food", "show my expenses", "screen time" and "how long did I use X today" stay with their owners.
 */
public final class SheetsIntent {
    public enum Type { MONEY_SHOW, MONEY_EXPORT, MONEY_SHARE, USAGE_SHOW, USAGE_EXPORT, USAGE_SHARE, USAGE_APP }

    public final Type type;
    public final SheetPeriod period;
    /** For USAGE_APP: the app as spoken. */
    public final String app;

    private SheetsIntent(Type type, SheetPeriod period, String app) {
        this.type = type;
        this.period = period;
        this.app = app;
    }

    private static Pattern p(String re) {
        return Pattern.compile(re);
    }

    private static final String MONEY = "(?:money|income|spends?|spending|expenses?|earnings?)";
    private static final Pattern MONEY_WORD = p("\\b" + MONEY + "\\b");
    private static final Pattern SHEET_WORD = p("\\b(?:sheet|spreadsheet|excel|xlsx|workbook)\\b");
    private static final Pattern PAIR = p("\\b(?:income and (?:spends?|spending|expenses?)|(?:spends?|spending|expenses?) and income)\\b");
    private static final Pattern USAGE_WORD = p("\\b(?:app usage|apps usage|app hours|usage hours|hours (?:per|for each) app)\\b");
    private static final Pattern SHOW = p("^(?:please |jarvis )?(?:show|open|display|see|view|give me|let me see|bring up|pull up)\\b.*");
    private static final Pattern EXPORT = p("^(?:please |jarvis )?(?:export|save|download|update|refresh|make|create|generate|write|build)\\b.*");
    private static final Pattern SHARE = p("^(?:please |jarvis )?(?:share|send|email|mail)\\b.*");
    private static final Pattern HOW_MANY = p("^how (?:many hours|much time|long) (?:did|have|do) i (?:use|used|spend|spent|been on|been using|spend on|spent on)"
            + "\\s+(?:on |in |with )?(.+?)\\s+(this week|last week|this month|last month|all week|the past week|the past 7 days|in the last 7 days|past 7 days|the whole week)$");
    private static final Pattern NOISE = p("^(?:the |my )?(?:app )?");

    /** The intent, or null when the sentence is not about the sheets. */
    public static SheetsIntent parse(String raw) {
        if (raw == null) return null;
        String c = raw.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        if (c.isEmpty()) return null;
        Matcher h = HOW_MANY.matcher(c);
        if (h.matches()) {
            String app = NOISE.matcher(h.group(1)).replaceFirst("").replaceAll(" app$", "").trim();
            if (app.isEmpty() || app.equals("phone") || app.equals("my phone") || app.equals("apps")) return null;
            return new SheetsIntent(Type.USAGE_APP, periodOf(h.group(2)), app);
        }
        boolean sheet = SHEET_WORD.matcher(c).find();
        boolean usage = USAGE_WORD.matcher(c).find();
        boolean money = !usage && MONEY_WORD.matcher(c).find();
        SheetPeriod period = periodIn(c);
        if (usage) {
            if (SHARE.matcher(c).matches() && sheet) return new SheetsIntent(Type.USAGE_SHARE, period, "");
            if (EXPORT.matcher(c).matches() && sheet) return new SheetsIntent(Type.USAGE_EXPORT, period, "");
            if (SHOW.matcher(c).matches() || c.startsWith("app usage") || c.startsWith("my app usage")) {
                return new SheetsIntent(Type.USAGE_SHOW, period, "");
            }
            return null;
        }
        if (!money) return null;
        if (SHARE.matcher(c).matches() && sheet) return new SheetsIntent(Type.MONEY_SHARE, period, "");
        if (EXPORT.matcher(c).matches() && sheet) return new SheetsIntent(Type.MONEY_EXPORT, period, "");
        if (SHOW.matcher(c).matches() && (sheet || PAIR.matcher(c).find())) return new SheetsIntent(Type.MONEY_SHOW, period, "");
        return null;
    }

    private static SheetPeriod periodIn(String c) {
        if (c.contains("last month")) return SheetPeriod.LAST_MONTH;
        if (c.contains("last week")) return SheetPeriod.LAST_WEEK;
        if (c.contains("this week")) return SheetPeriod.THIS_WEEK;
        if (c.contains("all time") || c.contains("everything")) return SheetPeriod.ALL;
        return SheetPeriod.THIS_MONTH;
    }

    private static SheetPeriod periodOf(String s) {
        if (s.contains("7 days")) return SheetPeriod.LAST_7_DAYS;
        if (s.equals("last week")) return SheetPeriod.LAST_WEEK;
        if (s.equals("this month")) return SheetPeriod.THIS_MONTH;
        if (s.equals("last month")) return SheetPeriod.LAST_MONTH;
        return SheetPeriod.THIS_WEEK;
    }
}
