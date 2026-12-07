package com.example.voiceassistant.features.followups;

import com.example.voiceassistant.features.followups.Promise.Kind;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds a promise in a message someone sent the user, and when it falls due. Pure Java.
 *
 * <p>English: "I'll send the document by Friday", "Will call you tomorrow", "I'm going to transfer
 * the money tonight", "I'll get back to you by Monday", "Payment by 5th", "The report will be sent
 * next week". Tanglish: "naalaiku anupuren", "document velli kulla send panren", "evening call
 * panren", "5th kulla payment pannuren", "check panni solren". Tamil: "நாளைக்கு அனுப்புறேன்",
 * "சாயங்காலம் கால் பண்றேன்", "வெள்ளிக்குள் பணம் தர்றேன்".
 *
 * <p>Not promises: questions and requests ("can you send it by Friday?", "please pay by 5th"),
 * refusals ("I won't be able to send it today", "anupa maaten"), things already done ("I sent it")
 * and other people's promises ("he will send it").
 */
public final class PromiseExtractor {
    private PromiseExtractor() {}

    /** What a message promised. */
    public static final class Found {
        public final Kind kind;
        /** English verb phrase: "send the document", "call you", "pay the money". */
        public final String what;
        /** The thing for drafts: "the document"; "" when only "it". */
        public final String thing;
        public final Due due;
        public final boolean tamilScript;
        public final boolean tanglish;

        Found(Kind kind, String what, String thing, Due due, boolean tamilScript, boolean tanglish) {
            this.kind = kind;
            this.what = what;
            this.thing = thing;
            this.due = due;
            this.tamilScript = tamilScript;
            this.tanglish = tanglish;
        }

        @Override
        public String toString() {
            return kind + " '" + what + "' [" + thing + "] " + due;
        }
    }

    private static final int MAX_LENGTH = 400;

    // ------------------------------------------------------------------ word lists

    private static final Map<String, Kind> VERBS = new HashMap<>();
    private static final Map<String, String> BASE = new HashMap<>();

    private static void verbs(Kind kind, String... words) {
        for (String w : words) VERBS.put(w, kind);
    }

    static {
        verbs(Kind.SEND, "send", "share", "mail", "email", "forward", "upload", "submit", "deliver", "courier", "dispatch",
                "return", "bring", "drop", "post", "give", "hand", "provide", "attach", "whatsapp", "resend", "pass");
        verbs(Kind.PAY, "pay", "transfer", "settle", "repay", "refund", "gpay", "deposit");
        verbs(Kind.CALL, "call", "ring", "phone", "buzz");
        verbs(Kind.REPLY, "reply", "revert", "respond", "confirm", "update", "inform", "tell", "let", "get", "ping", "text",
                "message", "msg", "come");
        verbs(Kind.DO, "finish", "complete", "fix", "do", "prepare", "arrange", "book", "sort", "handle", "check", "look",
                "finalize", "finalise", "process", "organise", "organize", "make", "clear", "close", "renew", "collect");
        String[][] ing = {{"sending", "send"}, {"sharing", "share"}, {"calling", "call"}, {"paying", "pay"},
                {"transferring", "transfer"}, {"emailing", "email"}, {"mailing", "mail"}, {"forwarding", "forward"},
                {"uploading", "upload"}, {"submitting", "submit"}, {"returning", "return"}, {"giving", "give"},
                {"replying", "reply"}, {"messaging", "message"}, {"texting", "text"}, {"finishing", "finish"},
                {"completing", "complete"}, {"settling", "settle"}, {"dropping", "drop"}, {"bringing", "bring"},
                {"e-mail", "email"}, {"emai", "email"}, {"snd", "send"}, {"shre", "share"}};
        for (String[] p : ing) BASE.put(p[0], p[1]);
    }

    /** "I'll get it sent", "will have it done": the participle decides the kind. */
    private static final Map<String, String> PARTICIPLES = new HashMap<>();

    static {
        String[][] p = {{"sent", "send"}, {"shared", "share"}, {"mailed", "mail"}, {"emailed", "email"}, {"forwarded", "forward"},
                {"delivered", "deliver"}, {"submitted", "submit"}, {"uploaded", "upload"}, {"paid", "pay"},
                {"transferred", "transfer"}, {"credited", "pay"}, {"cleared", "pay"}, {"done", "finish"}, {"ready", "finish"},
                {"finished", "finish"}, {"completed", "complete"}, {"fixed", "fix"}, {"sorted", "sort"}};
        for (String[] x : p) PARTICIPLES.put(x[0], x[1]);
    }

    private static final Set<String> MONEY = new HashSet<>(Arrays.asList("money", "payment", "amount", "cash", "rent", "dues",
            "balance", "fee", "fees", "rs", "rupees", "rupee", "₹", "loan", "salary", "funds", "fund", "advance", "deposit",
            "emi", "panam", "kaasu", "kasu", "kaas", "paisa", "பணம்", "காசு", "பைசா", "பேமெண்ட்"));

    /** Words that end the promised thing: when, joins, fillers. */
    private static final Set<String> STOP = new HashSet<>(Arrays.asList("by", "before", "on", "at", "in", "within", "tomorrow",
            "today", "tonight", "this", "next", "after", "till", "until", "latest", "asap", "soon", "later", "shortly", "and",
            "but", "so", "once", "when", "if", "as", "because", "then", "also", "ok", "okay", "please", "pls", "plz", "eod",
            "morning", "evening", "night", "afternoon", "coming", "itself", "only", "sure", "da", "bro", "ji", "sir", "machi",
            "machan", "dude", "right", "now", "for", "from", "around", "latest", "no", "worries", "without", "fail", "definitely",
            "surely", "tmrw", "tmr", "kulla", "ku", "la", "le", "sari", "first", "end", "max", "maximum", "the end",
            "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday", "mon", "tue", "wed", "thu", "fri",
            "sat", "sun", "week", "weekend", "month", "immediately", "anyway", "hopefully", "probably", "maybe"));

    /** Tanglish/Tamil words that are not the thing promised. */
    private static final Set<String> PARTICLES = new HashSet<>(Arrays.asList("naan", "na", "nan", "unaku", "unakku", "ungaluku",
            "ungalukku", "unga", "un", "nee", "neenga", "da", "di", "ji", "sir", "bro", "machan", "macha", "machi", "ok", "okay",
            "sari", "seri", "kandippa", "kandipa", "sure", "la", "le", "ah", "ku", "kulla", "mudhal", "adhu", "athu", "idhu",
            "ithu", "antha", "andha", "inda", "indha", "intha", "unakkaga", "konjam", "oru", "naalaiku", "naalaikku", "nalaiku",
            "nalaikku", "naalai", "nalai", "inniku", "innaiku", "innaikku", "evening", "morning", "night", "kaalaila",
            "saayangalam", "sayangalam", "raathiri", "next", "week", "this", "monday", "tuesday", "wednesday", "thursday",
            "friday", "saturday", "sunday", "velli", "sani", "thingal", "sevvai", "budhan", "viyazhan", "nyayiru", "mani",
            "manikku", "maniku", "thethi", "date", "aam", "then", "apram", "aprom", "appuram", "udane", "kandippa", "kooda",
            "and", "um", "kitta", "panni", "pannitu", "pannittu", "senju", "sendhu", "check", "paathu", "pathu", "ta", "da", "en", "ennoda", "my", "the", "your", "you", "u", "it", "itha", "atha",
            "நான்", "உனக்கு", "உங்களுக்கு", "சரி", "கண்டிப்பா", "கண்டிப்பாக", "நாளைக்கு", "நாளை", "இன்னைக்கு", "இன்று",
            "சாயங்காலம்", "மாலை", "காலையில்", "காலை", "இரவு", "அந்த", "இந்த", "அதை", "இதை", "ஒரு", "கொஞ்சம்", "மணிக்கு",
            "தேதி", "அடுத்த", "வாரம்", "உடனே", "அப்புறம்"));

    private static final Set<String> PRONOUNS = new HashSet<>(Arrays.asList("it", "that", "this", "them", "those", "these",
            "same", "the same", "everything", "all", "all of it", "one", "the rest"));

    /** Who may come right before a bare "will": "ok will call", "sure, will send". */
    private static final Set<String> BARE_WILL_OK = new HashSet<>(Arrays.asList("", "i", "we", "ok", "okay", "k", "kk", "sure",
            "yes", "yeah", "yep", "ya", "yup", "fine", "sari", "done", "alright", "definitely", "surely", "then", "and", "sir",
            "bro", "da", "ji", "hi", "hey", "noted", "understood", "got", "it"));

    // ------------------------------------------------------------------ patterns

    private static final Pattern FIRST_PERSON = Pattern.compile("(?<![\\w'])(i'll|i ll|ill|i will|i wil|i shall|i'm going to|im going to"
            + "|i am going to|i'm gonna|im gonna|i'd|i promise to|i promise i'll|we'll|we will|we shall|we're going to"
            + "|let me|lemme|will|wil|shall|gonna|i can)(?![\\w'])");
    private static final Pattern NEGATION = Pattern.compile("(?<![\\w'])(won't|wont|will not|wil not|can't|cant|cannot|couldn't"
            + "|couldnt|unable|not able|didn't|didnt|don't|dont|never|shan't|wouldn't|wouldnt|not|no way)(?![\\w'])");
    private static final Pattern REQUEST = Pattern.compile("(?<![\\w'])(can you|can u|could you|could u|will you|will u|would you"
            + "|would u|you will|you'll|you should|you must|you need to|you have to|u need to|you can|please send|pls send"
            + "|plz send|kindly|please pay|pls pay|please share|pls share|please call|send me|share me|did you|have you"
            + "|when will|when can|shall i|should i)(?![\\w'])");
    /** A bill or a demand rather than a promise: "your payment is due by 5th", "pending amount by Friday". */
    private static final Pattern BILLISH = Pattern.compile("(?<![\\w'])(your|ur|due|overdue|pending|last date|remind|reminder"
            + "|otp|offer|valid|expires?|expiring|statement|outstanding|minimum)(?![\\w'])");
    private static final Pattern PASSIVE = Pattern.compile("(?<![\\w'])(?:the |my |our )?([\\w-]+(?: [\\w-]+)?) (?:will|shall|'ll|would) be "
            + "(done|made|sent|paid|transferred|credited|cleared|shared|delivered|ready|completed|submitted|mailed|emailed"
            + "|uploaded|returned|finished)(?![\\w'])");
    private static final Pattern BARE_NOUN = Pattern.compile("^(?:the |my )?(payment|amount|money|cash|rent|balance|document|documents|docs?"
            + "|report|file|files|details|parcel|package|cheque|invoice|quote|quotation|proposal|draft|ppt|presentation"
            + "|photos?|pics?|link|transfer|remaining amount|balance amount)\\s+(?:will (?:come |reach )?)?(by|before|on|tomorrow"
            + "|today|tonight|next|this|within|in|tmrw|[0-9]|naalaiku|nalaiku|naalaikku|inniku|innaiku)(?![\\w'])");

    private static final Pattern TANGLISH_VERB = Pattern.compile("^(anupp?[a-z]*?(?:ren|raen|rean|ven|vein|ein|ren)"
            + "|th?aa?r(?:en|aen|uven|uren|ein|een)|tharuven|thanth?iduren|kudu(?:kk?u|th?idu|pp?)?(?:ren|raen|en|ven)"
            + "|kodu(?:kk?u|th?idu)?(?:ren|raen|en|ven)|kodukiren|kupid(?:u)?(?:ren|raen)|koo?p(?:i|u)?d(?:u)?(?:ren|raen)"
            + "|sol(?:l)?(?:ren|raen|uren|iduren|idren|uven|lren)|soldren|sollidren|chollren"
            + "|mudich?(?:iduren|udren|idren|ren)|mudikk?uren|katt(?:uren|iduren|idren|ren)"
            + "|pann?(?:ren|raen|rean|uren|uven|iduren|idren|idaren|iduven|ikuren)|pannu?(?:ren|raen)|pannidaren)$");
    private static final Pattern TANGLISH_NEG = Pattern.compile("(?<![\\w'])(maaten|maatten|maattaen|mudiyadhu|mudiyathu|mudiyaadhu"
            + "|mudiyala|mudila)(?![\\w'])|மாட்டேன்|முடியாது|முடியல");
    private static final Pattern TAMIL_VERB_END = Pattern.compile("(றேன்|கிறேன்|வேன்|ரேன்|டுறேன்|டுவேன்)$");

    // ------------------------------------------------------------------ API

    /** The promise in {@code text}, or null when there is none. */
    public static Found extract(String text, LocalDateTime now) {
        if (text == null) return null;
        String raw = text.trim();
        if (raw.isEmpty() || raw.length() > MAX_LENGTH) return null;
        for (String sentence : sentences(raw)) {
            Found f = fromSentence(sentence, raw, now);
            if (f != null) return f;
        }
        return null;
    }

    static List<String> sentences(String raw) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("[^.!?\\n]+[.!?]*").matcher(raw);
        while (m.find()) {
            String s = m.group().trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static Found fromSentence(String sentence, String whole, LocalDateTime now) {
        if (sentence.endsWith("?")) return null;
        String s = normalize(sentence);
        if (s.isEmpty()) return null;
        if (REQUEST.matcher(s).find()) return null;
        boolean tamil = s.matches(".*[\\u0B80-\\u0BFF].*");
        Found f = english(s, sentence, whole, now);
        if (f == null) f = tanglishOrTamil(s, sentence, whole, now, tamil);
        if (f == null) f = passive(s, sentence, whole, now, tamil);
        if (f == null) f = bareNoun(s, sentence, whole, now, tamil);
        return withAmount(f, s);
    }

    private static final Pattern AMOUNT = Pattern.compile("(?:rs|inr|₹)\\s?(\\d[\\d,]*)|(?<![\\w:/])(\\d[\\d,]{2,})\\s?(?:rs|rupees?|bucks|ரூபாய்)?(?![\\w:/])");

    /** "Rs 5000 naalaiku transfer panren" -> pay Rs 5,000 (a sum of three digits or more, or after "Rs"). */
    static Found withAmount(Found f, String s) {
        if (f == null || f.kind != Kind.PAY) return f;
        Matcher m = AMOUNT.matcher(s);
        while (m.find()) {
            String digits = (m.group(1) != null ? m.group(1) : m.group(2)).replace(",", "");
            if (digits.isEmpty() || digits.length() > 9) continue;
            if (m.group(1) == null && !m.group().matches(".*\\D$") && digits.length() < 3) continue;
            long n = Long.parseLong(digits);
            if (n < 10) continue;
            String amount = "Rs " + String.format(Locale.ROOT, "%,d", n);
            return new Found(f.kind, "pay " + amount, amount, f.due, f.tamilScript, f.tanglish);
        }
        return f;
    }

    // ------------------------------------------------------------------ English

    private static Found english(String s, String sentence, String whole, LocalDateTime now) {
        Matcher m = FIRST_PERSON.matcher(s);
        while (m.find()) {
            String marker = m.group(1);
            String before = s.substring(0, m.start()).trim();
            if (marker.matches("will|wil|shall|gonna")) {
                String prev = before.isEmpty() ? "" : before.substring(before.lastIndexOf(' ') + 1);
                if (!BARE_WILL_OK.contains(prev) && !STOP.contains(prev)) continue;
            }
            String[] words = s.substring(m.end()).trim().split("\\s+");
            Found f = verbAfter(words, sentence, whole, now, s);
            if (f != null) return f;
        }
        return null;
    }

    /**
     * The promise verb in the next few words after "I'll": sending, paying or calling anywhere in
     * six words, replying in six, anything else in three. A "not"/"never" before it cancels.
     */
    private static Found verbAfter(String[] words, String sentence, String whole, LocalDateTime now, String s) {
        int limit = Math.min(words.length, 6);
        int replyAt = -1;
        int doAt = -1;
        for (int i = 0; i < limit; i++) {
            String w = base(words[i]);
            if (NEGATION.matcher(w).matches()) return null;
            if ((w.equals("get") || w.equals("have")) && i + 2 < words.length && PARTICIPLES.containsKey(words[i + 2])
                    && PRONOUNS.contains(words[i + 1])) {
                return build(PARTICIPLES.get(words[i + 2]), new String[]{words[i + 1]}, sentence, whole, now, false, false);
            }
            Kind k = VERBS.get(w);
            if (k == null) continue;
            if (w.equals("get") && !(i + 1 < words.length && words[i + 1].equals("back"))) continue;
            if (w.equals("let") && !(i + 2 < words.length && words[i + 1].matches("you|u|ya") && words[i + 2].matches("know|no"))) continue;
            if (w.equals("come") && !(i + 1 < words.length && words[i + 1].equals("back"))) continue;
            if (w.equals("look") && !(i + 1 < words.length && words[i + 1].equals("into"))) continue;
            if (k == Kind.SEND || k == Kind.PAY || k == Kind.CALL) {
                return build(w, Arrays.copyOfRange(words, i + 1, words.length), sentence, whole, now, false, false);
            }
            if (k == Kind.REPLY && replyAt < 0) replyAt = i;
            if (k == Kind.DO && doAt < 0 && i < 3) doAt = i;
        }
        int at = replyAt >= 0 ? replyAt : doAt;
        if (at < 0) return null;
        return build(base(words[at]), Arrays.copyOfRange(words, at + 1, words.length), sentence, whole, now, false, false);
    }

    private static String base(String word) {
        String w = word.replaceAll("^'+|'+$", "");
        return BASE.getOrDefault(w, w);
    }

    /** Builds the result from an English verb and the words after it. */
    private static Found build(String verb, String[] rest, String sentence, String whole, LocalDateTime now,
                               boolean tamilScript, boolean tanglish) {
        Kind kind = VERBS.getOrDefault(verb, Kind.DO);
        List<String> object = new ArrayList<>();
        for (int i = 0; i < rest.length && object.size() < 5; i++) {
            String w = rest[i];
            String next = i + 1 < rest.length ? rest[i + 1] : "";
            if (STOP.contains(w) || NEGATION.matcher(w).matches()) break;
            if (w.matches("\\d{1,2}(st|nd|rd|th|am|pm)|\\d{1,2}:\\d{2}|\\d{1,2}/\\d{1,2}.*")) break;
            if (w.matches("\\d+") && next.matches("am|pm|oclock|o'clock|days?|hours?|hrs?|mins?|minutes?|weeks?|mani.*")) break;
            object.add(w);
        }
        String obj = String.join(" ", object);
        // Phrasal forms: "give you a call", "get back to you", "let you know".
        if (verb.equals("give") && obj.matches("(you |u |ya )?a (call|ring|buzz).*")) {
            kind = Kind.CALL;
            verb = "call";
            obj = "you";
        }
        if (verb.equals("text") || verb.equals("message") || verb.equals("msg") || verb.equals("ping")) {
            if (!obj.matches("(you|u|ya)( back)?|")) {
                // "I'll text the address" sends something.
                kind = Kind.SEND;
            }
        }
        if (containsMoney(obj)) kind = Kind.PAY;
        if (kind == Kind.SEND && (verb.equals("send") || verb.equals("transfer")) && containsMoney(obj)) kind = Kind.PAY;
        String what = phrase(verb, obj);
        String thing = thing(obj, kind);
        Due due = DueParser.parse(sentence, now);
        if (due == null) due = DueParser.parse(whole, now);
        if (due == null) {
            if (!undatedOk(verb, kind, obj)) return null;
            due = defaultDue(kind, now);
        }
        return new Found(kind, what, thing, due, tamilScript, tanglish);
    }

    /** Undated promises worth tracking: sending, paying, calling back, "I'll get back to you". */
    private static boolean undatedOk(String verb, Kind kind, String obj) {
        if (kind == Kind.SEND) return !obj.isEmpty();
        if (kind == Kind.PAY || kind == Kind.CALL) return true;
        if (kind == Kind.REPLY) return verb.matches("get|let|revert|confirm|come");
        return false;
    }

    /** No time given: a call back in about three hours, anything else by tomorrow evening. */
    static Due defaultDue(Kind kind, LocalDateTime now) {
        if (kind == Kind.CALL) {
            LocalDateTime at = now.plusHours(3).withSecond(0).withNano(0);
            if (at.getHour() >= 22 || at.getHour() < 8) at = now.toLocalDate().plusDays(now.getHour() < 8 ? 0 : 1).atTime(11, 0);
            return new Due(at, true, true);
        }
        return new Due(now.toLocalDate().plusDays(1).atTime(DueParser.DAY_END), false, true);
    }

    /** "send" + "you the document" -> "send you the document"; "my" (theirs) becomes "their". */
    static String phrase(String verb, String obj) {
        String o = (" " + obj + " ").replace(" u ", " you ").replace(" ya ", " you ").replace(" ur ", " your ")
                .replace(" my ", " their ").replace(" mine ", " theirs ").replace(" me ", " you ").trim();
        if (verb.equals("let") && o.isEmpty()) o = "you know";
        if (verb.equals("get") && o.isEmpty()) o = "back to you";
        String v = verb.equals("msg") ? "message" : verb.equals("gpay") ? "pay" : verb;
        if (o.isEmpty()) {
            switch (v) {
                case "call": case "ring": case "phone": case "buzz": return "call you";
                case "pay": case "transfer": case "settle": case "repay": return "pay you";
                case "reply": case "respond": return v + " to you";
                case "revert": return "get back to you";
                case "confirm": case "update": case "message": case "text":
                case "ping": return v + " you";
                default: return v + " it";
            }
        }
        if (o.matches("(you )?back") && v.matches("call|ring|phone|pay")) return v + " you back";
        return v + " " + o;
    }

    /** The thing for a draft: "you the document" -> "the document"; "it" -> "". */
    static String thing(String obj, Kind kind) {
        if (kind == Kind.CALL) return "";
        if (obj.trim().matches("(you |u )?(know|back( to (you|u|me))?|a call)|(you |u )?back")) return "";
        String o = (" " + obj + " ").replaceAll(" (to you|to u|you|u|ya|me|him|her|them|over|across|back|out|up|it to you|across to you) ", " ")
                .replace(" my ", " the ").replace(" ur ", " your ").trim();
        o = o.replaceAll("^(you|u)\\s+", "").replaceAll("\\s+(to you|to u|over|across)$", "").trim();
        if (o.isEmpty() || PRONOUNS.contains(o)) return kind == Kind.PAY && containsMoney(obj) ? "the money" : "";
        if (o.matches("(you know|back to you|back|a call)")) return "";
        if (!o.matches("(the|a|an|your|their|this|that|those|these|some|all|\\d+) .*") && !o.contains(" ")) o = "the " + o;
        return o;
    }

    private static boolean containsMoney(String text) {
        for (String w : text.split("\\s+")) {
            if (MONEY.contains(w) || w.matches("(rs|₹)\\d.*")) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ Tanglish / Tamil

    private static Found tanglishOrTamil(String s, String sentence, String whole, LocalDateTime now, boolean tamil) {
        if (TANGLISH_NEG.matcher(s).find()) return null;
        String[] words = s.split("\\s+");
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            String verb = null;
            boolean tanglish = false;
            if (TANGLISH_VERB.matcher(w).matches()) {
                verb = tanglishVerb(w, i > 0 ? words[i - 1] : "");
                tanglish = true;
            } else if (TAMIL_VERB_END.matcher(w).find()) {
                verb = tamilVerb(w, i > 0 ? words[i - 1] : "");
            }
            if (verb == null) continue;
            // The thing comes before the verb in Tamil: "document naalaiku anupuren".
            List<String> before = new ArrayList<>(Arrays.asList(words).subList(0, i));
            if (w.startsWith("pan") || w.startsWith("பண்")) {
                if (!before.isEmpty()) before.remove(before.size() - 1); // the "send" of "send panren"
            }
            String obj = thingBefore(before);
            String moneyCheck = s;
            Kind kind = VERBS.getOrDefault(verb, Kind.DO);
            if ((kind == Kind.SEND || kind == Kind.DO) && containsMoney(moneyCheck)) {
                kind = Kind.PAY;
                verb = "pay";
            }
            String thing = obj.isEmpty() ? (kind == Kind.PAY && containsMoney(s) ? "the money" : "") : thing(obj, kind);
            String what = tamilWhat(verb, kind, thing);
            Due due = DueParser.parse(sentence, now);
            if (due == null) due = DueParser.parse(whole, now);
            if (due == null) {
                if (kind == Kind.DO || (kind == Kind.SEND && thing.isEmpty() && !verb.equals("send"))) return null;
                due = defaultDue(kind, now);
            }
            return new Found(kind, what, thing, due, tamil, tanglish && !tamil);
        }
        return null;
    }

    /** The English verb for a Tanglish verb: "anupuren" -> send, "call panren" -> call. */
    private static String tanglishVerb(String w, String prev) {
        if (w.startsWith("anup")) return "send";
        if (w.matches("th?aa?r.*|tharuven|thanth.*|kudu.*|kodu.*")) return "give";
        if (w.startsWith("kupid") || w.startsWith("koop") || w.startsWith("kup")) return "call";
        if (w.startsWith("sol") || w.startsWith("chol")) return "let";
        if (w.startsWith("mudi")) return "finish";
        if (w.startsWith("katt")) return "pay";
        // "<English word> panren": send/call/pay/share/transfer/reply/message/check...
        return verbFromWord(prev);
    }

    private static String tamilVerb(String w, String prev) {
        if (w.startsWith("மாட்ட")) return null;
        if (w.startsWith("அனுப்")) return "send";
        if (w.startsWith("தர") || w.startsWith("தா") || w.startsWith("தந்து") || w.startsWith("கொடு") || w.startsWith("குடு")) return "give";
        if (w.startsWith("கூப்பிட") || w.startsWith("கூப்டு")) return "call";
        if (w.startsWith("சொல்")) return "let";
        if (w.startsWith("முடி")) return "finish";
        if (w.startsWith("கட்டு") || w.startsWith("கட்டி")) return "pay";
        if (w.startsWith("செய்") || w.startsWith("செஞ்சு")) return "do";
        if (w.startsWith("பண்")) {
            if (prev.matches("கால்|போன்")) return "call";
            if (prev.matches("மெசேஜ்|ரிப்ளை")) return "reply";
            if (prev.matches("ஷேர்|சென்ட்")) return "send";
            if (prev.matches("பேமெண்ட்|டிரான்ஸ்பர்|ட்ரான்ஸ்பர்")) return "pay";
            String v = verbFromWord(prev);
            return v;
        }
        return null;
    }

    private static String verbFromWord(String prev) {
        String p = base(prev);
        if (p.matches("payment|gpay|upi")) return "pay";
        if (p.equals("msg") || p.equals("message")) return "reply";
        if (VERBS.containsKey(p) && !p.matches("get|let|come|look")) return p;
        return "do";
    }

    private static String thingBefore(List<String> words) {
        List<String> kept = new ArrayList<>();
        for (int i = words.size() - 1; i >= 0 && kept.size() < 2; i--) {
            String w = words.get(i).replaceAll("(kulla|ku|ah|a)$", "");
            String raw = words.get(i);
            if (PARTICLES.contains(raw) || PARTICLES.contains(w) || STOP.contains(raw) || raw.matches("\\d.*")
                    || DueParser.parse(raw, LocalDateTime.of(2000, 1, 3, 9, 0)) != null) {
                if (!kept.isEmpty()) break;
                continue;
            }
            if (!raw.matches("[a-z][a-z-]*")) {
                if (!kept.isEmpty()) break;
                continue;
            }
            if (VERBS.containsKey(raw) && !MONEY.contains(raw)) {
                if (!kept.isEmpty()) break;
                continue;
            }
            kept.add(0, raw);
        }
        return String.join(" ", kept);
    }

    private static String tamilWhat(String verb, Kind kind, String thing) {
        switch (kind) {
            case CALL: return "call you";
            case PAY: return thing.isEmpty() || thing.equals("the money") ? "pay you" : "pay " + thing;
            case REPLY: return verb.equals("let") ? "let you know" : "get back to you";
            case SEND: return "send " + (thing.isEmpty() ? "it" : thing);
            default: return "finish " + (thing.isEmpty() ? "it" : thing);
        }
    }

    // ------------------------------------------------------------------ passive and bare forms

    /** "The payment will be done by 5th", "report will be sent next week". */
    private static Found passive(String s, String sentence, String whole, LocalDateTime now, boolean tamil) {
        Matcher m = PASSIVE.matcher(s);
        if (!m.find()) return null;
        if (BILLISH.matcher(s).find()) return null;
        String noun = m.group(1).replaceAll("^.* (?=(it|this|that)$)", "");
        if (noun.matches("(.* )?(he|she|they|you|u|i|we|there|everything|which|what|who)")) return null;
        if (noun.matches("this|that")) noun = "it";
        String participle = m.group(2);
        String verb = PARTICIPLES.getOrDefault(participle, participle.equals("returned") ? "return" : "do");
        String obj = noun.equals("it") ? "it" : "the " + noun.replaceAll("^(the|my|our) ", "");
        Kind kind = VERBS.getOrDefault(verb, Kind.DO);
        if (containsMoney(noun) || participle.matches("paid|credited|transferred")) kind = Kind.PAY;
        Due due = DueParser.parse(sentence, now);
        if (due == null) return null;
        String what = kind == Kind.PAY ? (obj.equals("it") ? "pay you" : "make " + obj) : phrase(verb.equals("do") ? "finish" : verb, obj);
        return new Found(kind, what, obj.equals("it") ? "" : obj, due, tamil, false);
    }

    /** "Payment by 5th", "document tomorrow", "balance amount next week" (a short note that is a promise). */
    private static Found bareNoun(String s, String sentence, String whole, LocalDateTime now, boolean tamil) {
        Matcher m = BARE_NOUN.matcher(s);
        if (!m.find() || BILLISH.matcher(s).find()) return null;
        if (s.split("\\s+").length > 8) return null;
        Due due = DueParser.parse(sentence, now);
        if (due == null) return null;
        String noun = m.group(1);
        boolean money = containsMoney(noun) || noun.equals("transfer") || noun.endsWith("amount");
        String thing = money ? "the " + noun.replace("transfer", "money") : "the " + noun;
        Kind kind = money ? Kind.PAY : Kind.SEND;
        String what = money ? "make " + thing : "send " + thing;
        boolean tanglish = !tamil && s.matches(".*\\b(kulla|ku|naalaiku|nalaiku|inniku|innaiku|panren|pannuren)\\b.*");
        return new Found(kind, what, thing, due, tamil, tanglish);
    }

    // ------------------------------------------------------------------ text

    static String normalize(String sentence) {
        String t = sentence.toLowerCase(Locale.ROOT).replace('’', '\'').replace('‘', '\'');
        t = t.replaceAll("(?<=\\d)[.](?=\\d)", ":");
        t = t.replaceAll("[^\\p{L}\\p{M}\\p{N}:/'₹ -]", " ");
        return t.replaceAll("\\s+", " ").trim();
    }
}
