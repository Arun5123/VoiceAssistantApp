package com.example.voiceassistant.features.ai;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Containment for the on-device 0.5B model (decision 20): the chat switch is OFF by default; the model is only consulted for plain
 * chat, never for command-shaped, health, money or family sentences; and a reply that brings in digits, names or places the user
 * never said is thrown away (the model once invented "locker number 4521").
 */
public final class AiPolicy {
    private AiPolicy() {}

    static final String PREFS = "jarvis_ai_policy";
    static final String KEY_CHAT = "chat_with_model";

    public static boolean chatEnabled(Context context) {
        try {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CHAT, false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void setChatEnabled(Context context, boolean on) {
        SharedPreferences.Editor e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        e.putBoolean(KEY_CHAT, on).apply();
        if (!on) LocalAi.release();
    }

    private static final Pattern HEALTH = Pattern.compile("\\b(?:pain|ache|sick|ill|fever|cough|cold|medicine|medicines|tablet|tablets|pill|pills|doctor|hospital|clinic|bp|sugar|diabetes|blood|headache|injury|surgery|dose|symptom|symptoms|depressed|depression|anxiety|panic|suicide|die|dying|hurt|health|pregnant|vomit|dizzy)\\b"
            + "|காய்ச்சல்|வலி|மருந்து|மாத்திரை|மருத்துவர்|டாக்டர்|உடம்பு");
    private static final Pattern MONEY = Pattern.compile("\\b(?:money|rupees?|rs|inr|salary|loan|emi|bank|balance|credit|debit|invest|investment|stock|stocks|share|shares|price|pay|paid|payment|upi|bill|bills|rent|fees?|tax|insurance|savings?|debt|cash|cost|afford|budget|expense|expenses)\\b|₹"
            + "|பணம்|ரூபாய்|சம்பளம்|கடன்|வங்கி|கட்டணம்");
    private static final Pattern FAMILY = Pattern.compile("\\b(?:family|mom|mum|mother|dad|father|wife|husband|son|daughter|brother|sister|kid|kids|child|children|baby|parents?|amma|appa|anna|akka|thambi|thangai|thatha|paati|grandma|grandpa|uncle|aunt|cousin|in-laws?|fiance|girlfriend|boyfriend)\\b"
            + "|அம்மா|அப்பா|அண்ணா|அக்கா|தம்பி|தங்கை|குடும்பம்|மனைவி|கணவர்|மகன்|மகள்|தாத்தா|பாட்டி");
    /** Sentences that start like an order or a question about the phone's own data: a feature's, never the model's. */
    private static final Pattern COMMANDISH = Pattern.compile("^(?:please |hey |ok |okay )?(?:open|launch|start|stop|call|dial|text|message|send|set|cancel|remind|play|pause|resume|turn|switch|enable|disable|show|read|search|find|look|navigate|take|record|delete|remove|add|create|save|note|schedule|book|order|buy|check|what(?:'s| is) (?:the )?(?:time|date|weather|battery)|how much|how many|when (?:is|are|do|does)|where (?:is|are)|who (?:is|are)|tell me|give me|go to|wake me|snooze)\\b");

    /** What the sentence is, for deciding whether the model may see it. */
    public static String blockReason(String said) {
        String s = said == null ? "" : said.toLowerCase(Locale.ROOT).trim();
        if (s.isEmpty()) return "empty";
        if (HEALTH.matcher(s).find()) return "health";
        if (MONEY.matcher(s).find()) return "money";
        if (FAMILY.matcher(s).find()) return "family";
        if (COMMANDISH.matcher(s).find()) return "command";
        try {
            // any feature but the friend's own (it matches chat) owning the sentence makes it a command
            for (com.example.voiceassistant.features.Feature f : com.example.voiceassistant.features.FeatureRegistry.all()) {
                if ("friend".equals(f.id())) continue;
                if (f.matches(s)) return "command";
            }
        } catch (RuntimeException | LinkageError ignored) {
            // the registry failing must not open the gate: fall through to "allowed" only when the rules above passed
        }
        return null;
    }

    /** True only when the user switched model chat on AND the sentence is plain chat. */
    public static boolean mayConsult(Context context, String said) {
        return chatEnabled(context) && blockReason(said) == null;
    }

    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final Pattern WORD = Pattern.compile("[\\p{L}][\\p{L}'’-]*");
    /** Capitalised words a friendly reply may use without the user having said them. */
    private static final Set<String> OK_CAPS = new HashSet<>(java.util.Arrays.asList(
            "i", "i'm", "i'll", "i've", "i'd", "jarvis", "oh", "ah", "wow", "hey", "hi", "okay", "ok", "yes", "no", "well", "so",
            "that", "that's", "it", "it's", "what", "how", "why", "when", "where", "who", "which", "do", "does", "did", "are", "is",
            "was", "were", "have", "has", "had", "can", "could", "would", "should", "will", "tell", "sounds", "sound", "good", "great",
            "nice", "love", "sorry", "thanks", "thank", "maybe", "sure", "right", "and", "but", "you", "you're", "your", "we", "let's",
            "glad", "hmm", "ugh", "congrats", "congratulations", "cool", "awesome", "lovely", "tough", "fun", "enjoy", "take", "hope",
            "is", "any", "anything", "something", "someone", "the", "a", "an", "if", "then", "now", "today", "tonight", "tomorrow",
            "yesterday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"));

    /**
     * Second filter: null when the reply contains a digit run, or a capitalised word in mid-sentence (a name or a place), that
     * the user's own sentence did not contain. Otherwise the reply, unchanged.
     */
    public static String filterReply(String reply, String said) {
        return filterReply(reply, said, (String[]) null);
    }

    /** Same; {@code known} are names the reply may use (the user's own name from the friend profile). */
    public static String filterReply(String reply, String said, String... known) {
        if (reply == null) return null;
        StringBuilder sb = new StringBuilder(said == null ? "" : said);
        if (known != null) for (String k : known) if (k != null) sb.append(' ').append(k);
        String heard = sb.toString().toLowerCase(Locale.ROOT);
        Matcher d = DIGITS.matcher(reply);
        while (d.find()) if (!heard.contains(d.group())) return null;
        Matcher w = WORD.matcher(reply);
        while (w.find()) {
            String word = w.group();
            if (!Character.isUpperCase(word.charAt(0))) continue;
            String low = word.toLowerCase(Locale.ROOT);
            if (OK_CAPS.contains(low) || heard.contains(low)) continue;
            // a capital at the start of a sentence is not a name by itself (an ordinary opener such as "Honestly")
            int i = w.start() - 1;
            while (i >= 0 && reply.charAt(i) == ' ') i--;
            if (i < 0 || ".!?\"“".indexOf(reply.charAt(i)) >= 0) continue;
            return null;
        }
        return reply;
    }
}
