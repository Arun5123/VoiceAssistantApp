package com.example.voiceassistant.features.persona;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Example phrases by area and persona: what "what can you do", "show me something new", the tip of the day and
 * "how do I ask you to ..." draw from. The phrases, their owners and search tags are kept in
 * {@link com.example.voiceassistant.features.FeatureExamples} (the routing table of record), and FeatureExamplesTest routes
 * every one through the whole router, so none of them is a guess or can go stale. Pure Java.
 */
public final class Catalogue {
    private Catalogue() {}

    public enum Area {
        DAY("your day and planning", "உங்கள் நாள் மற்றும் திட்டம்", 0, "day plan planning schedule agenda morning evening brief calendar"),
        TIME("alarms, reminders and timers", "அலாரம், நினைவூட்டல், டைமர்", 0, "alarm reminder timer stopwatch remind clock time focus pomodoro"),
        CALLS("calls, messages and email", "அழைப்பு, செய்தி, மின்னஞ்சல்", 0, "call phone message sms text whatsapp email mail send telegram"),
        MONEY("money, bills and shopping", "பணம், பில், கடை", 0, "money bills expenses spend spending budget pay payment shopping price gst discount tip petrol fuel subscription finance"),
        HEALTH("health and medicine", "உடல்நலம் மற்றும் மருந்து", 0, "health medicine tablet pill water sleep fitness steps breathing exercise"),
        MEMORY("notes, memory and papers", "குறிப்பு, நினைவு, ஆவணங்கள்", 0, "note notes memory remember list shopping vault documents papers pan card diary"),
        ANSWERS("questions, news and learning", "கேள்விகள், செய்தி, கற்றல்", 0, "question answer news weather translate dictionary meaning learn word quiz joke convert unit currency"),
        TAMIL("the Tamil calendar", "தமிழ் நாட்காட்டி", 0, "tamil panchang calendar rahu holiday festival sunrise sunset kural"),
        PHONE("your phone and home", "உங்கள் போன்", 0, "phone settings wifi bluetooth torch flashlight battery storage tv screen volume brightness"),
        PLACES("places and travel", "இடங்கள் மற்றும் பயணம்", 0, "places near navigate leave travel map pharmacy petrol home office"),
        SAFETY("safety and privacy", "பாதுகாப்பு", 0, "safety sos emergency privacy voice lock lock screen spam calls screening vault"),
        MEDIA("music and photos", "இசை மற்றும் புகைப்படம்", 0, "music song play photos pictures radio"),
        FRIEND("a friend to talk to", "பேச ஒரு நண்பர்", 0, "friend talk feel sad stressed lonely bored cheer support emotion mood interview exam"),
        DEV("a developer's day", "டெவலப்பரின் நாள்", Persona.DEVELOPER, "developer coding programming work log standup stand-up task ticket git http linux docker sql regex cron pomodoro deploy build stack overflow"),
        TRADE("trading and markets", "பங்குச் சந்தை", Persona.TRADER, "trading trader stock stocks share shares market nifty sensex gold crude alert journal sip emi tax invest portfolio ipo dividend expiry"),
        EASY("simple mode", "எளிய முறை", Persona.SIMPLE, "simple easy read letter scam cheat otp step by step guide scheme ration card aadhaar change helpline big buttons");

        public final String en, ta, keywords;
        public final int persona;

        Area(String en, String ta, int persona, String keywords) {
            this.en = en;
            this.ta = ta;
            this.persona = persona;
            this.keywords = keywords;
        }

        public String title(boolean tamil) {
            return tamil ? ta : en;
        }
    }

    public static final class Entry {
        public final Area area;
        public final String phrase;
        /** Extra words people may use when they search ("stand-up" for the work log). */
        public final String tags;

        Entry(Area area, String phrase, String tags) {
            this.area = area;
            this.phrase = phrase;
            this.tags = tags;
        }
    }

    public static final List<Entry> ALL = new ArrayList<>();

    private static void e(Area a, String phrase, String tags) {
        ALL.add(new Entry(a, phrase, tags));
    }

    static {
        // Batch 12 (decision 8): the phrases live in the routing table of record, next to their owner, and FeatureExamplesTest
        // routes every one of them through the whole router, so the help cannot list a phrase that no longer works.
        for (com.example.voiceassistant.features.FeatureExamples.Help h : com.example.voiceassistant.features.FeatureExamples.help()) {
            e(Area.valueOf(h.area), h.phrase, h.tags);
        }
    }

    public static List<Entry> in(Area a) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : ALL) if (e.area == a) out.add(e);
        return out;
    }

    /** The areas the user sees first: persona areas that are on, then the everyday ones. */
    public static List<Area> areas(int mask) {
        List<Area> out = new ArrayList<>();
        for (Area a : Area.values()) if (a.persona != 0 && (mask & a.persona) != 0) out.add(a);
        for (Area a : Area.values()) if (a.persona == 0) out.add(a);
        for (Area a : Area.values()) if (a.persona != 0 && (mask & a.persona) == 0) out.add(a);
        return out;
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\u0B80-\\u0BFF ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** "trading", "stocks", "the market", "developers", "money", "my health" ... to an area, or null. */
    public static Area areaFor(String topic) {
        String t = " " + norm(topic) + " ";
        if (t.trim().isEmpty()) return null;
        String[][] words = {
                {"trading", "trader", "traders", "stock", "stocks", "share", "shares", "market", "markets", "investing", "investment", "invest", "nifty", "portfolio"}, // TRADE
                {"developer", "developers", "coding", "programming", "programmer", "software", "dev", "tickets", "git", "standup"}, // DEV
                {"simple", "easy", "reading", "read", "scam", "scams", "cheat", "government", "schemes", "helplines"}, // EASY
                {"day", "planning", "plan", "schedule", "agenda", "morning", "evening"}, // DAY
                {"alarm", "alarms", "reminder", "reminders", "timer", "timers", "time", "focus"}, // TIME
                {"calls", "call", "messages", "message", "email", "emails", "whatsapp", "texting", "sms"}, // CALLS
                {"money", "bills", "bill", "expenses", "finance", "shopping", "spending", "budget", "payments", "savings"}, // MONEY
                {"health", "medicine", "medicines", "fitness", "tablets", "wellness"}, // HEALTH
                {"notes", "memory", "papers", "documents", "remembering", "diary"}, // MEMORY
                {"questions", "news", "learning", "words", "language", "quiz", "answers", "weather"}, // ANSWERS
                {"tamil", "panchang", "festivals", "holidays", "calendar"}, // TAMIL
                {"phone", "battery", "settings", "tv", "device", "storage"}, // PHONE
                {"places", "travel", "navigation", "maps", "nearby", "commute"}, // PLACES
                {"safety", "privacy", "security", "emergency", "sos", "lock"}, // SAFETY
                {"music", "songs", "photos", "pictures", "radio", "media"}, // MEDIA
                {"friend", "friendship", "feelings", "emotions", "support", "chat", "talking", "mood", "stress", "company"}, // FRIEND
        };
        Area[] order = {Area.TRADE, Area.DEV, Area.EASY, Area.DAY, Area.TIME, Area.CALLS, Area.MONEY, Area.HEALTH, Area.MEMORY, Area.ANSWERS,
                Area.TAMIL, Area.PHONE, Area.PLACES, Area.SAFETY, Area.MEDIA, Area.FRIEND};
        for (int i = 0; i < order.length; i++) {
            for (String w : words[i]) if (t.contains(" " + w + " ")) return order[i];
        }
        return null;
    }

    private static final String STOP = " a an the to my me i you do does can how what for with on in of it please jarvis ask say want would like should "
            + "something some thing things that this and or is are be get use about know tell show make let ";

    /** Best matches for "how do I ask you to ...", best first; empty when nothing fits. */
    public static List<Entry> search(String query, int max) {
        List<String> words = new ArrayList<>();
        for (String w : norm(query).split(" ")) {
            if (w.length() < 2 || STOP.contains(" " + w + " ")) continue;
            words.add(stem(w));
        }
        List<Entry> out = new ArrayList<>();
        if (words.isEmpty()) return out;
        List<int[]> scored = new ArrayList<>();
        for (int i = 0; i < ALL.size(); i++) {
            Entry e = ALL.get(i);
            String phrase = " " + stemAll(norm(e.phrase)) + " ";
            String tags = " " + stemAll(norm(e.tags)) + " ";
            String area = " " + stemAll(norm(e.area.keywords)) + " ";
            int score = 0;
            for (String w : words) {
                if (phrase.contains(" " + w + " ")) score += 3;
                else if (tags.contains(" " + w + " ")) score += 2;
                else if (area.contains(" " + w + " ")) score += 1;
            }
            if (score > 0) scored.add(new int[] {score, i});
        }
        scored.sort((a, b) -> a[0] != b[0] ? Integer.compare(b[0], a[0]) : Integer.compare(a[1], b[1]));
        if (scored.isEmpty()) return out;
        int best = scored.get(0)[0];
        // Too weak a match (one area keyword only) is no answer.
        if (best < 2) return out;
        for (int[] s : scored) {
            if (out.size() >= max || s[0] < Math.max(2, best - 2)) break;
            out.add(ALL.get(s[1]));
        }
        return out;
    }

    private static String stemAll(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.split(" ")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(stem(w));
        }
        return sb.toString();
    }

    private static String stem(String w) {
        if (w.length() > 4 && w.endsWith("ing")) return w.substring(0, w.length() - 3);
        if (w.length() > 3 && w.endsWith("es")) return w.substring(0, w.length() - 2);
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) return w.substring(0, w.length() - 1);
        return w;
    }
}
