package com.example.voiceassistant.features.help;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The "What I can do" screen's grouping: every routing owner in FeatureExamples belongs to one area (the same areas as the
 * files in docs/capabilities), and each area shows a few example phrases taken from the owners' examples at runtime. Pure Java.
 */
public final class HelpAreas {
    private HelpAreas() {}

    public enum Area {
        MESSAGES("📨", "Messages and email", "செய்தி, மின்னஞ்சல்", "Read, send and keep track of what comes in.", "வரும் செய்திகளைப் படிக்க, அனுப்ப, கண்காணிக்க."),
        CALLS("📞", "Calls", "அழைப்புகள்", "Answer, screen and look back at calls.", "அழைப்புகளை எடுக்க, வடிகட்ட, திரும்பப் பார்க்க."),
        MONEY("💰", "Money", "பணம்", "Spending, subscriptions, split bills and paying.", "செலவு, சந்தா, பில் பிரிப்பு, பணம் செலுத்த."),
        BILLS("💸", "Bills", "பில்கள்", "What is due, what is paid, and the plan.", "எது எப்போது, எது செலுத்தப்பட்டது, திட்டம்."),
        SHOPPING("🛒", "Shopping and orders", "கடை மற்றும் ஆர்டர்", "Find, compare and follow your orders.", "தேட, ஒப்பிட, ஆர்டரைப் பின்தொடர."),
        MARKETS("📈", "Markets and world", "சந்தை மற்றும் உலகம்", "Shares, gold, news and your daily brief.", "பங்கு, தங்கம், செய்தி, தினசரி சுருக்கம்."),
        MEDIA("🎵", "Music and radio", "இசை மற்றும் வானொலி", "Songs, radio and music controls.", "பாடல், வானொலி, இசைக் கட்டுப்பாடு."),
        DAY("📅", "Your day and time", "உங்கள் நாள் மற்றும் நேரம்", "Alarms, reminders, plans, places and birthdays.", "அலாரம், நினைவூட்டல், திட்டம், இடங்கள், பிறந்தநாள்."),
        FRIEND("🤝", "Friend and Tamil", "நண்பன் மற்றும் தமிழ்", "Someone to talk to, games and the Tamil calendar.", "பேச ஒரு துணை, விளையாட்டு, தமிழ் நாட்காட்டி."),
        PHONE("📱", "Phone and device", "போன் மற்றும் சாதனம்", "Settings, screen, camera, photos, widget, wake word.", "அமைப்புகள், திரை, கேமரா, படங்கள், விட்ஜெட், விழிப்புச் சொல்."),
        SAFETY("🛡", "Safety and privacy", "பாதுகாப்பு", "SOS, vault, lock screen and voice lock.", "SOS, பெட்டகம், பூட்டுத் திரை, குரல் பூட்டு."),
        HEALTH("🩺", "Health, notes and lists", "உடல்நலம், குறிப்புகள், பட்டியல்", "Medicines, habits, notes, lists and memory.", "மருந்து, பழக்கம், குறிப்பு, பட்டியல், நினைவு."),
        LEARN("📚", "Learning and answers", "கற்றல் மற்றும் பதில்கள்", "Translate, words, quiz and questions.", "மொழிபெயர்ப்பு, சொற்கள், வினாடி வினா, கேள்விகள்."),
        DEV("💻", "Developer", "டெவலப்பர்", "Work log, stand-up, tasks and the flight recorder.", "வேலைப் பதிவு, ஸ்டாண்ட்-அப், பணிகள்."),
        UI("🎨", "Look and voice", "தோற்றம் மற்றும் குரல்", "Voice tone and pop-up cards.", "குரல் தொனி, பாப்-அப் அட்டைகள்.");

        public final String icon, en, ta, descEn, descTa;

        Area(String icon, String en, String ta, String descEn, String descTa) {
            this.icon = icon;
            this.en = en;
            this.ta = ta;
            this.descEn = descEn;
            this.descTa = descTa;
        }

        public String title(boolean tamil) {
            return tamil ? ta : en;
        }

        public String desc(boolean tamil) {
            return tamil ? descTa : descEn;
        }
    }

    public static final class Group {
        public final Area area;
        public final List<String> phrases;

        Group(Area area, List<String> phrases) {
            this.area = area;
            this.phrases = phrases;
        }
    }

    private static final Map<String, Area> OWNER = new HashMap<>();

    private static void put(Area a, String... owners) {
        for (String o : owners) OWNER.put(o, a);
    }

    static {
        put(Area.MESSAGES, "companion", "inbox", "mailsweep", "whatsapp", "email-compose", "sms", "schedmsg", "groupmsg", "chatread",
                "readaloud", "comms.otp", "autoreply", "builtin:notifications", "builtin:message");
        put(Area.CALLS, "callanswer", "callfollow", "callnotes", "callscreen", "autodecline", "comms.calllog", "comms.contacts",
                "comms.modes", "dialer", "family", "missed", "builtin:call");
        put(Area.MONEY, "money", "ledger", "expenses", "subscriptions", "splitbill", "schemes", "sheets", "pay");
        put(Area.BILLS, "billcards", "billcheck", "billdue", "billplan");
        put(Area.SHOPPING, "shop", "delivery");
        put(Area.MARKETS, "trader", "invest", "fundamentals", "markets", "world");
        put(Area.MEDIA, "media", "media-play", "music", "playlists", "musicui", "karaoke");
        put(Area.DAY, "alarms.list", "routines.hourly", "routines.list", "routines.recurring", "plan", "dayplan", "briefing", "morning",
                "digest", "meetingprep", "birthdays", "wishes", "places", "geo", "leave", "rain_alerts", "worldclock", "stopwatch",
                "focus", "datemath", "followups", "builtin:alarm", "builtin:timer", "builtin:reminder");
        put(Area.LEARN, "web", "builtin:joke");
        put(Area.FRIEND, "friend", "persona", "easy", "games", "nicknames", "tamil-times", "tamil-wisdom");
        put(Area.PHONE, "phone", "device", "device_status", "phonehealth", "screen", "vision", "docscan", "photos", "irremote", "widget",
                "wakeword", "triggers", "shortcuts", "focusfilter", "builtin:torch");
        put(Area.SAFETY, "safety_sos", "safety_torch_sos", "safety", "vault", "lockscreen", "voiceid", "datareview", "survival", "payguard", "perms", "guard:EMERGENCY_NUMBER");
        put(Area.HEALTH, "meds", "health", "health.reminders", "habits", "diary", "lists", "memory", "recall", "recorder", "search",
                "profile", "voicenote");
        put(Area.LEARN, "translate", "dictionary", "vocabulary", "practice", "wordquiz", "learning", "knowledge", "onthisday", "ai",
                "understand");
        put(Area.DEV, "devkit", "flight");
        put(Area.UI, "voicetone", "talklevel", "ttsvoices", "builtin:voice", "cards", "hud");
    }

    /** The area an owner's phrases show under, or null when nobody assigned it (a test fails on that). */
    public static Area of(String owner) {
        return owner == null ? null : OWNER.get(owner);
    }

    /** Areas with 3 to {@code cap} phrases each, in enum order; phrases are taken in turn from each owner so one feature cannot fill the card. */
    public static List<Group> build(Collection<String> owners, java.util.function.Function<String, List<String>> examples, int cap) {
        Map<Area, List<List<String>>> byArea = new LinkedHashMap<>();
        for (Area a : Area.values()) byArea.put(a, new ArrayList<>());
        for (String o : owners) {
            Area a = of(o);
            List<String> ex = examples.apply(o);
            if (a != null && ex != null && !ex.isEmpty()) byArea.get(a).add(ex);
        }
        List<Group> out = new ArrayList<>();
        for (Map.Entry<Area, List<List<String>>> e : byArea.entrySet()) {
            List<String> phrases = new ArrayList<>();
            for (int round = 0; phrases.size() < cap && round < 4; round++) {
                boolean any = false;
                for (List<String> ex : e.getValue()) {
                    if (round < ex.size() && phrases.size() < cap && !phrases.contains(ex.get(round))) {
                        phrases.add(ex.get(round));
                        any = true;
                    }
                }
                if (!any) break;
            }
            if (!phrases.isEmpty()) out.add(new Group(e.getKey(), phrases));
        }
        return out;
    }
}
