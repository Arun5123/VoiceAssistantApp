package com.example.voiceassistant.features.understand;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Short follow-ups that keep the subject of the last request: "and Infosys?" after "TCS share price", "what about SBI" after
 * "balance in HDFC", "and Mumbai?" after "weather in Chennai". Days ("and tomorrow?") stay with ConversationMemory. Pure.
 */
final class Followups {
    /** A request whose subject can be swapped: the pattern has one group for the subject. */
    private static final Object[][] FRAMES = {
            {Pattern.compile("^(.+?) (?:share|stock) price$"), "%s share price", Kind.COMPANY},
            // BUG-19: the phrasings people really use after cleaning ("what is tcs trading at", "price of tcs") never matched a frame,
            // so nothing was remembered and "and infosys" fell through to Wikipedia.
            {Pattern.compile("^(?:what is |what's |whats |how much is )?(.+?) (?:trading|quoting|selling) (?:at|for)(?: now| today| right now)?$"), "%s share price", Kind.COMPANY},
            {Pattern.compile("^(?:what is |what's |whats )?(?:the )?(?:current |latest |live )?(?:share |stock )price (?:of|for) (.+)$"), "%s share price", Kind.COMPANY},
            {Pattern.compile("^(?:what is |what's |whats )?(?:the )?(?:price|rate) of (.+?) (?:share|stock)s?$"), "%s share price", Kind.COMPANY},
            {Pattern.compile("^how is (.+?) doing$"), "how is %s doing", Kind.COMPANY},
            {Pattern.compile("^(?:analy[sz]e|fundamentals of) (.+)$"), "analyse %s", Kind.COMPANY},
            {Pattern.compile("^(?:what is |what's |whats )?(?:the )?(?:weather|rain|temperature|forecast) (?:in|at|for) (.+)$"), "what is the weather in %s", Kind.PLACE},
            {Pattern.compile("^(?:what is |what's |whats )?(?:the )?balance (?:in|of|for) (?:my )?(.+?)(?: account)?$"), "balance in %s", Kind.ACCOUNT},
            // The same two asked without a place or account ("what is the weather", "what is my balance"): "and Mumbai?" / "and SBI?" still follow.
            {Pattern.compile("^(?:what is |what's |whats |how is |how's )?(?:the )?(?:weather|forecast|temperature)(?: like)?(?: today| now| outside| right now)?$"), "what is the weather in %s", Kind.PLACE},
            {Pattern.compile("^(?:what is |what's |whats |show )?(?:my |the )?(?:bank )?(?:account )?balance(?: please| now)?$"), "balance in %s", Kind.ACCOUNT},
            {Pattern.compile("^how far is (.+)$"), "how far is %s", Kind.PLACE},
    };

    private static final Pattern FOLLOW = Pattern.compile("^(?:and|what about|how about|and what about|also|then|and how about)\\s+(?:for |in |on )?(?:the )?(.+?)$");
    private static final Pattern NOT_A_SUBJECT = Pattern.compile(
            "(?:now|that|this|it|them|yesterday|today|tomorrow|tonight|then|me|you|more|else|again|next|previous|day|week|month|"
                    + "monday|tuesday|wednesday|thursday|friday|saturday|sunday)");

    /** BUG-30: what a frame's subject is. A follow-up only carries a subject of the same kind ("and Infosys?" is not a place). */
    private enum Kind { COMPANY, PLACE, ACCOUNT }

    private static final Pattern BANKISH = Pattern.compile("(?:hdfc|icici|sbi|state bank|axis|kotak|yes bank|indusind|idfc|canara|indian bank|iob|pnb|union bank|federal|tmb|bob|baroda|paytm|idbi|bandhan|rbl|"
            + "salary|savings|joint|current|home|office|personal|business|wallet|card|cash)(?: .*)?");

    private static boolean isCompany(String subject) {
        return com.example.voiceassistant.features.invest.Symbols.known(subject) != null;
    }

    private static boolean isPlace(String subject) {
        return com.example.voiceassistant.features.timetools.PlaceZones.lookup(subject) != null;
    }

    /** Decides with the existing company and place knowledge; a subject neither list knows is let through (new places, accounts). */
    static boolean fits(Kind kind, String subject) {
        boolean company = isCompany(subject);
        boolean place = isPlace(subject);
        switch (kind) {
            case PLACE: return !(company && !place);
            case COMPANY: return !(place && !company);
            default: return !((company || place) && !BANKISH.matcher(subject).matches());
        }
    }

    private String frameTemplate;
    private Kind frameKind;
    private long at;
    static final long WINDOW_MS = 3 * 60_000L;

    /** Call with each handled request (lower-case English). */
    synchronized void remember(String command, long now) {
        if (command == null) return;
        String c = command.trim();
        for (Object[] f : FRAMES) {
            Matcher m = ((Pattern) f[0]).matcher(c);
            if (m.matches()) {
                frameTemplate = (String) f[1];
                frameKind = (Kind) f[2];
                at = now;
                return;
            }
        }
    }

    /** The full request a follow-up stands for, or null when it isn't one (or the last request is stale). */
    synchronized String resolve(String sentence, long now) {
        if (frameTemplate == null || sentence == null || now - at > WINDOW_MS) return null;
        Matcher m = FOLLOW.matcher(sentence.trim().replaceAll("[?.!]+$", ""));
        if (!m.matches()) return null;
        String subject = m.group(1).trim();
        if (subject.isEmpty() || subject.split("\\s+").length > 3 || NOT_A_SUBJECT.matcher(subject).matches() || subject.matches(".*\\d.*")) return null;
        if (frameKind != null && !fits(frameKind, subject)) return null;
        return String.format(frameTemplate, subject);
    }

    synchronized void forget() {
        frameTemplate = null;
    }
}
