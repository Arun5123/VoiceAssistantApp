package com.example.voiceassistant.features.knowledge;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides whether an (English, normalised) command is a "tell me more", "read the full article",
 * "on this day" or "air quality" request, and pulls out its topic, date or city. Pure Java.
 */
public final class KnowledgeIntent {
    public enum Kind { NONE, MORE, FULL_ARTICLE, ON_THIS_DAY, AIR_QUALITY }

    /** City placeholder for "at home": the configured home city. */
    public static final String HOME = "\u0000home";

    public final Kind kind;
    /** MORE/FULL_ARTICLE: an explicit subject ("tell me more about cricket"), else null (last topic).
     *  AIR_QUALITY: the city, {@link #HOME}, or null (current location). */
    public final String topic;
    /** ON_THIS_DAY: a specific date, or 0/0 for today. */
    public final int month;
    public final int day;
    /** AIR_QUALITY phrased as a yes/no question ("is the air clean today"). */
    public final boolean yesNo;

    private KnowledgeIntent(Kind kind, String topic, int month, int day, boolean yesNo) {
        this.kind = kind;
        this.topic = topic;
        this.month = month;
        this.day = day;
        this.yesNo = yesNo;
    }

    private static final KnowledgeIntent NONE = new KnowledgeIntent(Kind.NONE, null, 0, 0, false);

    private static final String FILLER_START = "^(?:(?:hey |ok |okay )?jarvis |(?:ok|okay|and|yes|yeah|so|please|sir|now) )*";
    private static final String FILLER_END = "(?: (?:please|sir|jarvis|then|now))*$";
    private static final String PRONOUN = "(?:that|it|this|him|her|them|those|the topic|this topic|that topic|the same)";

    private static final Pattern MORE = Pattern.compile(FILLER_START
            + "(?:(?:can you |could you )?tell me (?:a (?:bit|little) )?more|say more|read more|go on|keep going|"
            + "continue reading|keep reading|carry on|more please|more details|more info|more information|"
            + "(?:i want to |i'd like to |id like to )?know more|give me more(?: details| info| information)?|"
            + "(?:tell me |give me )?more about " + PRONOUN + "|what more)"
            + "(?: about " + PRONOUN + ")?" + FILLER_END);

    private static final Pattern MORE_ABOUT = Pattern.compile(FILLER_START
            + "(?:(?:can you |could you )?tell me (?:a (?:bit|little) )?more|(?:i want to |i'd like to |id like to )?know more|"
            + "give me more (?:details|info|information)|read more) about (.+?)" + FILLER_END);

    private static final Pattern FULL = Pattern.compile(FILLER_START
            + "(?:(?:can you |could you )?(?:read|tell me|give me|say)(?: me)? (?:the |that )?(?:full|whole|entire|complete) "
            + "(?:wikipedia )?(?:article|thing|story|page|text)|read (?:it all|all of it|the rest(?: of it)?)|"
            + "(?:the )?(?:full|whole) article)(?: (?:on|about|for) (.+?))?" + FILLER_END);

    private static final Pattern NOT_A_TOPIC = Pattern.compile(
            "^(?:you|yourself|me|myself|jarvis|your(?:self| creator| features?)?|what you can do)$");

    // ---- on this day ----
    private static final String MONTHS = "(january|jan|february|feb|march|mar|april|apr|may|june|jun|july|jul|"
            + "august|aug|september|sept|sep|october|oct|november|nov|december|dec)";
    private static final Pattern DAY_MONTH = Pattern.compile(
            "\\b(\\d{1,2})(?:st|nd|rd|th)? (?:of )?" + MONTHS + "\\b");
    private static final Pattern MONTH_DAY = Pattern.compile(
            "\\b" + MONTHS + " (\\d{1,2})(?:st|nd|rd|th)?\\b");
    private static final Pattern NOT_HISTORY = Pattern.compile(
            "\\b(?:remind|reminder|alarm|note|notes|calendar|meeting|schedule|appointment|birthday|timer|"
            + "my history|call history|browser history|search history|history of my|"
            // "do I have any events on this day" is the user's own calendar, not world history.
            + "my|do i|i have|am i|i'm|im)\\b");
    private static final Pattern TODAY_HISTORY = Pattern.compile(
            "\\b(?:this day in history|today in history|this date in history|on this day in history|"
            + "history of (?:today|this day|this date)|today's history|todays history|"
            + "historical events? (?:of |on |for )?(?:today|this day)|historic events? (?:of |on |for )?(?:today|this day)|"
            + "what happened (?:on )?(?:this day|this date)|happened on this (?:day|date)|"
            + "famous events? (?:of |on |for )?(?:today|this day)|events? in history today|"
            + "what happened today in history|on this day)\\b");
    private static final Pattern DATE_HISTORY = Pattern.compile(
            "\\b(?:in history|what happened on|historical events?|historic events?|famous events?|"
            + "history of|happened in history)\\b");

    // ---- air quality ----
    private static final Pattern AIR = Pattern.compile(
            "\\b(?:aqi|air quality(?: index)?|air pollution|pollution (?:level|levels|index|today|now|outside)|"
            + "how polluted is (?:the air|it)|how (?:clean|fresh|good|bad|healthy) is the air|"
            + "is the air (?:clean|good|fresh|safe|bad|polluted|healthy|okay|ok|breathable|fine)|"
            + "how(?:'s| is) the air(?= today| now| outside| here| in |$)|pm ?2\\.?5(?: level)?)\\b");
    private static final Pattern NOT_AIR = Pattern.compile(
            "\\b(?:conditioner|conditioning|fryer|airport|airline|airlines|air force|airtel|ticket|flight|"
            + "hostess|pressure|tyre|tire|airbnb|airdrop|airpods|remind|reminder|note|alarm|message|whatsapp|"
            + "search|google|youtube|play|open|call|"
            // General-knowledge questions about pollution go to the answer engine, not a live reading.
            + "causes?|caused|effects?|meaning|mean|means|define|definition|essay|explain|why|types? of|"
            + "reduce|prevent|control|stands? for|full form|calculated|measured)\\b");
    private static final Pattern AIR_DEFINITION = Pattern.compile(
            "^(?:what|whats|what's) (?:is|are)? ?(?:an |a )?(?:aqi|air pollution|air quality index|pm ?2\\.?5)$");
    private static final Pattern CITY_AFTER = Pattern.compile(
            "\\b(?:in|at|for|of|around|near|across) (?:the )?(?:city of )?([a-z][a-z .'-]*?)$");
    private static final Pattern CITY_BEFORE = Pattern.compile(
            "^(?:(?:what's|whats|what is|what|how's|hows|how is|how|tell me|check|show me|show|give me|get|"
            + "the|today's|todays|current|currently|is|me|now|please)\\s+)*([a-z][a-z .'-]*?)'?s? "
            + "(?:aqi|air quality|air pollution|pollution level|pollution)\\b");
    private static final Pattern TRAILING_TIME = Pattern.compile(
            "(?:\\s+(?:today|now|right now|currently|at the moment|this morning|this evening|tonight|please|sir|"
            + "jarvis|like|outside|at present|presently|level|levels|index|today's|now's))+$");
    private static final Pattern HERE = Pattern.compile(
            "^(?:here|me|us|my area|my location|my place|where i am|this area|this place|outside|around here|"
            + "local|my city|my town|the area|my locality|this locality|the city|it|the air|current location|"
            + "my current location|over here|nearby)$");
    private static final Pattern HOME_WORDS = Pattern.compile("^(?:home|my home|my house|my home town|my hometown|hometown)$");
    private static final Pattern QUESTION_WORDS = Pattern.compile(
            "^(?:what|whats|what's|how|hows|how's|tell|check|show|give|get|is|the|today|todays|today's|current|me)$");

    public static KnowledgeIntent parse(String command) {
        if (command == null) return NONE;
        String c = command.toLowerCase(Locale.ROOT).replaceAll("[?!,]", " ").replaceAll("\\s+", " ").trim();
        if (c.isEmpty()) return NONE;

        if (MORE.matcher(c).matches()) return new KnowledgeIntent(Kind.MORE, null, 0, 0, false);
        Matcher m = MORE_ABOUT.matcher(c);
        if (m.matches()) {
            String topic = cleanTopic(m.group(1));
            if (topic == null) return NONE;  // "tell me more about yourself" is small talk / a question
            return new KnowledgeIntent(Kind.MORE, topic, 0, 0, false);
        }
        m = FULL.matcher(c);
        if (m.matches()) {
            String topic = m.group(1) == null ? null : cleanTopic(m.group(1));
            if (m.group(1) != null && topic == null && !isPronoun(m.group(1))) return NONE;
            return new KnowledgeIntent(Kind.FULL_ARTICLE, topic, 0, 0, false);
        }

        if (!NOT_HISTORY.matcher(c).find()) {
            int[] date = findDate(c);
            if (date != null && DATE_HISTORY.matcher(c).find()) {
                return new KnowledgeIntent(Kind.ON_THIS_DAY, null, date[0], date[1], false);
            }
            if (date == null && TODAY_HISTORY.matcher(c).find() && onThisDayIsTheSubject(c)) {
                return new KnowledgeIntent(Kind.ON_THIS_DAY, null, 0, 0, false);
            }
        }

        if (AIR.matcher(c).find() && !NOT_AIR.matcher(c).find() && !AIR_DEFINITION.matcher(c).matches()) {
            boolean yesNo = c.matches("^(?:is|does|will|can|should|it's|its)\\b.*");
            return new KnowledgeIntent(Kind.AIR_QUALITY, city(c), 0, 0, yesNo);
        }
        return NONE;
    }

    /** "on this day" alone is too loose ("remind me on this day"): require history-ish words or a short command. */
    private static boolean onThisDayIsTheSubject(String c) {
        if (!c.matches(".*\\bon this day\\b.*")) return true;
        if (c.matches(".*\\b(?:happened|history|historical|historic|events?|famous|special|anything)\\b.*")) return true;
        return c.split(" ").length <= 4;
    }

    private static boolean isPronoun(String s) {
        return s.trim().matches(PRONOUN);
    }

    private static String cleanTopic(String raw) {
        if (raw == null) return null;
        String t = raw.trim().replaceAll("^(?:the topic of |the subject of )", "");
        if (t.isEmpty() || t.matches(PRONOUN) || NOT_A_TOPIC.matcher(t).matches()) return null;
        if (t.split(" ").length > 7) return null;
        return t;
    }

    /** {month, day} for "15th august" / "august 15", validated; null if absent or impossible. */
    static int[] findDate(String c) {
        Matcher m = DAY_MONTH.matcher(c);
        int month = 0;
        int day = 0;
        if (m.find()) {
            day = Integer.parseInt(m.group(1));
            month = monthNumber(m.group(2));
        } else {
            m = MONTH_DAY.matcher(c);
            if (!m.find()) return null;
            month = monthNumber(m.group(1));
            day = Integer.parseInt(m.group(2));
        }
        return validDay(month, day) ? new int[]{month, day} : null;
    }

    static boolean validDay(int month, int day) {
        if (month < 1 || month > 12 || day < 1) return false;
        int[] max = {31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
        return day <= max[month - 1];
    }

    private static int monthNumber(String name) {
        String[] prefixes = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
        for (int i = 0; i < prefixes.length; i++) if (name.startsWith(prefixes[i])) return i + 1;
        return 0;
    }

    /** The city named in an air-quality command, {@link #HOME}, or null for "here". */
    static String city(String c) {
        String cleaned = TRAILING_TIME.matcher(c).replaceAll("").trim();
        String candidate = null;
        Matcher m = CITY_AFTER.matcher(cleaned);
        if (m.find()) candidate = m.group(1);
        if (candidate == null) {
            m = CITY_BEFORE.matcher(cleaned);
            if (m.find()) candidate = m.group(1);
        }
        if (candidate == null) return null;
        candidate = TRAILING_TIME.matcher(candidate.trim()).replaceAll("").trim()
                .replaceAll("^(?:the )", "").replaceAll("'s$", "").trim();
        if (candidate.isEmpty() || HERE.matcher(candidate).matches()) return null;
        if (HOME_WORDS.matcher(candidate).matches()) return HOME;
        // Leftover question words ("what is the aqi") are not a city.
        for (String w : candidate.split(" ")) if (!QUESTION_WORDS.matcher(w).matches()) return capitalise(candidate);
        return null;
    }

    private static String capitalise(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.split(" ")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }
}
