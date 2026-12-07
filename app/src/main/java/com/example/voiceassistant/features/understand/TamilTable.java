package com.example.voiceassistant.features.understand;

import com.example.voiceassistant.features.guard.SafetySet;
import com.example.voiceassistant.utils.Tanglish;
import com.example.voiceassistant.utils.TamilTransliterator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The local Tamil / Tanglish keyword table for the top everyday commands (batch 12, decision 14; the user approved it as decision 4):
 * it runs BEFORE ML Kit translation, needs no network, and its output is always an English command that the existing router already
 * understands ("அம்மாவுக்கு போன் பண்ணு" -> "call amma", "naalaiku weather enna" -> "what is the weather tomorrow").
 * <p>
 * How it works: every word is looked up by phonetic key ({@link TamilTransliterator#phoneticKey}), so Tamil script and the many Latin
 * spellings of the same word meet in one lexicon. The sentence becomes a small bag of concepts (TIME, CALL, WEATHER, ...) plus the
 * unknown words (names). A rule fires only when the WHOLE sentence is accounted for: no leftover words except one name, and at least
 * one word that is Tamil (plain English is never touched). Anything else returns null and the old path runs (translation, or
 * {@link Tanglish}). Dictated message bodies are never rewritten: a sentence with a body falls through untouched.
 * <p>
 * Safety first: the protected safety set (crisis, scam, emergency numbers) is handled by the router's safety band before this runs;
 * this class also returns null for any phrase the safety set recognises, so it can never take one of them over. Pure and offline.
 */
public final class TamilTable {
    private TamilTable() {}

    /** Surface forms (Tamil script or Latin) per concept; the first group is English, which does not count as "Tamil". */
    private static final Map<String, String> KEY = new HashMap<>();
    private static final Set<String> ENGLISH_KEYS = new HashSet<>();
    /** Relative and helper names: phonetic key -> the English-letter name the call and message features know. */
    private static final Map<String, String> NAMES = new HashMap<>();

    private static void add(String concept, boolean english, String... surfaces) {
        for (String s : surfaces) {
            String k = TamilTransliterator.phoneticKey(s);
            if (k.isEmpty()) continue;
            if (!KEY.containsKey(k)) KEY.put(k, concept);
            if (english) ENGLISH_KEYS.add(k);
        }
    }

    private static void name(String english, String... surfaces) {
        for (String s : surfaces) NAMES.put(TamilTransliterator.phoneticKey(s), english);
    }

    static {
        add("NOW", true, "now");
        add("NOW", false, "ippo", "ippodhu", "ipo", "ippa", "இப்போ", "இப்போது", "இப்ப", "இப்பொழுது");
        add("TODAY", true, "today");
        add("TODAY", false, "inniki", "innaiku", "innaikku", "indru", "indraiku", "inniku", "இன்று", "இன்னைக்கு", "இன்னிக்கு", "இன்றைக்கு", "இன்னைக்கி");
        add("TOMORROW", true, "tomorrow");
        add("TOMORROW", false, "naalaiku", "naalaikku", "naalai", "nalaiku", "naalaiki", "நாளை", "நாளைக்கு", "நாளைக்கி");
        add("YESTERDAY", false, "nethu", "netru", "நேற்று", "நேத்து");
        add("MORNING", true, "morning");
        add("MORNING", false, "kaalai", "kaalaila", "kaalaiyil", "காலை", "காலையில்", "காலைல");
        add("EVENING", true, "evening");
        add("EVENING", false, "maalai", "maalaila", "saayangalam", "sayankalam", "saayangaalam", "மாலை", "மாலையில்", "சாயங்காலம்", "சாயங்காலத்தில்");
        add("NIGHT", true, "night");
        add("NIGHT", false, "iravu", "raathiri", "rathri", "iravil", "இரவு", "இரவில்", "ராத்திரி", "ராத்திரில");
        add("NOON", true, "afternoon");
        add("NOON", false, "madhiyam", "mathiyam", "மதியம்", "மத்தியானம்", "மதியத்தில்");
        add("HOUR", false, "mani", "manikku", "maniku", "மணி", "மணிக்கு");
        add("TIME", true, "time");
        add("TIME", false, "டைம்", "taim");
        add("TIME", false, "neram", "nerathai", "நேரம்", "நேரத்தை");
        add("DATE", true, "date");
        add("DATE", false, "thethi", "theadhi", "thedhi", "tedhi", "தேதி", "தேதியை");
        add("DAY", false, "kizhamai", "kilamai", "kizamai", "கிழமை", "கிழமையை", "naal", "நாள்");
        add("Q_WHAT", false, "enna", "ennaa", "ennanu", "என்ன", "என்னன்னு", "என்னாது");
        add("Q_HOWMUCH", false, "evlo", "evvalavu", "evalo", "evlavu", "எவ்வளவு", "எவ்ளோ", "எவ்ளவு", "எவ்வளவு");
        add("Q_WHEN", false, "eppo", "eppodhu", "epo", "எப்போ", "எப்போது", "எப்ப");
        add("Q_HOW", false, "eppadi", "எப்படி");
        add("IS", false, "irukku", "irukkum", "iruku", "irukkuma", "irukkumaa", "aagudhu", "aachu", "இருக்கு", "இருக்கும்", "இருக்கிறது", "இருக்குமா", "ஆகுது", "ஆச்சு");
        add("WEATHER", true, "weather");
        add("WEATHER", false, "vaanilai", "vanilai", "வானிலை", "வானிலையை", "வெதர்", "வெதரு");
        add("RAIN", true, "rain");
        add("RAIN", false, "mazhai", "malai", "மழை");
        add("VARUMA", false, "varuma", "varumaa", "வருமா", "varum", "வரும்");
        add("ALARM", true, "alarm");
        add("ALARM", false, "alaram", "alarum", "அலாரம்", "அலாரத்தை", "அலாரம");
        add("WAKE", false, "ezhuppu", "ezhuppunga", "ezhuppidu", "எழுப்பு", "எழுப்புங்க", "எழுப்பிவிடு");
        add("REMINDER", true, "reminder");
        add("REMINDER", false, "ரிமைண்டர்", "ரிமைன்டர்", "நினைவூட்டல்");
        add("REMIND", true, "remind");
        add("REMIND", false, "gyabagapaduthu", "njabagapaduthu", "nyabagapaduthu", "gnabagapaduthu", "ninaivootu", "ninaivuootu", "ninaivupaduthu", "nyabagam",
                "ஞாபகப்படுத்து", "ஞாபகப்படுத்துங்க", "ஞாபகம்", "நினைவூட்டு", "நினைவூட்டுங்க", "நினைவுபடுத்து");
        add("BALANCE", true, "balance");
        add("BALANCE", false, "baalance", "பேலன்ஸ்", "பாலன்ஸ்", "பேலன்சை", "பேலன்ஸை");
        add("BANK", true, "bank", "account");
        add("BANK", false, "vangi", "பேங்க்", "வங்கி", "அக்கவுண்ட்", "அக்கவுண்டில்", "kanakku", "கணக்கு", "கணக்கில்");
        add("MESSAGE", true, "message", "msg", "sms", "messages", "text");
        add("MESSAGE", false, "messej", "mesage", "messege", "மெசேஜ்", "மெசெஜ்", "மெசேஜை", "எஸ்எம்எஸ்", "மேசேஜ்", "மெசேஜ");
        add("WHATSAPP", true, "whatsapp");
        add("WHATSAPP", false, "watsapp", "whatsap", "வாட்ஸ்அப்", "வாட்சப்", "வாட்ஸ்ஆப்", "வாட்ஸப்", "வாட்சாப்");
        add("MAIL", true, "mail", "email", "mails", "emails");
        add("MAIL", false, "மெயில்", "இமெயில்", "மெயிலை", "மெயில");
        add("MEDICINE", true, "medicine", "tablet", "tablets", "medicines", "pill", "pills");
        add("MEDICINE", false, "marundhu", "marunthu", "maathirai", "mathirai", "maathirai", "marundhugal", "மருந்து", "மாத்திரை", "மாத்திரையை", "மருந்தை", "டேப்லெட்", "மாத்திரைகள்", "மருந்துகள்");
        add("TOOK", false, "saapitten", "saapten", "saappitten", "saapiten", "சாப்பிட்டேன்", "போட்டேன்");
        add("TOOKQ", false, "saapittena", "saapitena", "saappittenaa", "saapitenaa", "சாப்பிட்டேனா", "போட்டேனா", "சாப்பிட்டேனாட்");
        add("CALL", true, "call", "phone", "calls");
        add("CALL", false, "போன்", "கால்", "ஃபோன்", "போனை", "கோல்");
        add("CALLV", false, "koopidu", "koopidunga", "kooppidu", "kooppidunga", "கூப்பிடு", "கூப்பிடுங்க", "கூப்பிடுங்கள்", "அழை", "அழையுங்க", "azhai", "azhaikka");
        add("DO", false, "pannu", "pannunga", "pannidu", "panni", "pannuga", "பண்ணு", "பண்ணுங்க", "பண்ணுங்கள்", "பண்ணிடு", "பண்ணி", "செய்", "செய்யுங்க", "செய்யுங்கள்", "செய்", "seiyyu", "seyyu", "seiyunga", "பண்ண", "panna", "pannanum", "பண்ணணும்", "பண்ணனும்");
        add("PODU", false, "podu", "podunga", "போடு", "போடுங்க", "போடுங்கள்");
        add("VEI", false, "vei", "vai", "veinga", "vaiyunga", "vaingaa", "வை", "வையுங்க", "வெய்", "வைங்க", "வைங்கள்");
        add("SAY", false, "sollu", "sollunga", "solu", "solunga", "சொல்லு", "சொல்லுங்க", "சொல்லுங்கள்", "சொல்", "சொல்லேன்", "சொல்லுப்பா");
        add("SHOW", false, "kaattu", "kaatu", "kaattunga", "kaatunga", "காட்டு", "காட்டுங்க", "காட்டுங்கள்");
        add("SEE", false, "paaru", "paru", "paarunga", "பாரு", "பாருங்க", "பார்", "பாருங்கள்");
        add("READ", false, "padi", "padinga", "படி", "படிங்க", "படித்துக்", "படிச்சு");
        add("SEND", true, "send");
        add("SEND", false, "anuppu", "anupu", "anuppunga", "anupunga", "அனுப்பு", "அனுப்புங்க", "அனுப்புங்கள்", "அனுப்பிடு");
        add("OPEN", true, "open");
        add("OPEN", false, "thira", "thiranga", "thirandhu", "thirakka", "திற", "திறங்க", "திறந்து", "திறக்க", "திறங்கள்");
        add("ON", true, "on");
        add("ON", false, "aan", "ஆன்");
        add("OFF", true, "off");
        add("OFF", false, "aaf", "anai", "anaichidu", "anaiyunga", "ஆஃப்", "அணை", "அணைத்து", "அணைச்சிடு", "அணையுங்க", "அணைங்க");
        add("TORCH", true, "torch", "flashlight", "torchlight");
        add("TORCH", false, "tarch", "tourch", "டார்ச்", "டார்ச்சை", "டார்ச்லைட்", "ஃப்ளாஷ்லைட்", "டார்ச்", "பிளாஷ்லைட்");
        add("BATTERY", true, "battery", "charge");
        add("BATTERY", false, "பேட்டரி", "சார்ஜ்", "பேட்டரியில்", "பேட்டரிய");
        add("VOLUME", true, "volume", "sound");
        add("VOLUME", false, "satham", "sattham", "வால்யூம்", "சத்தம்", "சத்தத்தை", "சவுண்ட்");
        add("UP", true, "up", "louder", "increase");
        add("UP", false, "kootu", "koottu", "kootunga", "athigam", "athigama", "jasthi", "கூட்டு", "கூட்டுங்க", "அதிகம்", "அதிகமா", "ஜாஸ்தி", "ஏத்து", "ஏத்துங்க");
        add("DOWN", true, "down", "lower", "decrease");
        add("DOWN", false, "kurai", "kuraiyu", "kammi", "kammiya", "குறை", "குறைங்க", "கம்மி", "கம்மியா", "குறைவு");
        add("SONG", true, "song", "music", "songs");
        add("SONG", false, "paattu", "paatu", "paadal", "பாட்டு", "பாடல்", "பாட்டை", "பாடலை", "மியூசிக்");
        add("NEWS", true, "news");
        add("NEWS", false, "seithi", "seidhi", "seithigal", "seidhigal", "செய்தி", "செய்திகள்", "செய்திகளை", "நியூஸ்");
        add("JOKE", true, "joke", "jokes");
        add("JOKE", false, "ஜோக்", "ஜோக்கு", "நகைச்சுவை", "jokku");
        add("CAMERA", true, "camera");
        add("CAMERA", false, "கேமரா", "கேமராவை");
        add("YOUTUBE", true, "youtube");
        add("YOUTUBE", false, "யூடியூப்", "யூட்யூப்");
        add("MAPS", true, "maps");
        add("MAPS", false, "மேப்ஸ்", "மேப்");
        add("POLICE", true, "police");
        add("POLICE", false, "போலீஸ்", "போலீசுக்கு", "காவல்துறை", "போலிஸ்");
        add("AMBULANCE", true, "ambulance");
        add("AMBULANCE", false, "ஆம்புலன்ஸ்", "ஆம்புலன்சுக்கு", "ஆம்புலன்சை");
        add("ME", false, "enakku", "எனக்கு", "ennai", "என்னை");
        add("MY", false, "en", "ennoda", "என்", "என்னோட", "என்னுடைய");
        add("FILLER", true, "please", "jarvis", "hey", "sir");
        add("FILLER", false, "konjam", "plz", "da", "di", "pa", "கொஞ்சம்", "ஜார்விஸ்", "ஜார்வீஸ்", "டா", "டி", "ப்பா", "தயவுசெய்து", "ஒரு", "oru", "ku", "kku", "ukku", "க்கு", "ுக்கு", "kitta", "கிட்ட", "va", "ஆ", "தான்", "dhaan", "thaan", "சார்");

        name("amma", "amma", "அம்மா", "ammaa", "mummy", "மம்மி", "mom");
        name("appa", "appa", "அப்பா", "appaa", "daddy", "டாடி");
        name("anna", "anna", "அண்ணா", "annaa", "அண்ணன்", "annan");
        name("akka", "akka", "அக்கா", "akkaa");
        name("thambi", "thambi", "தம்பி");
        name("thangai", "thangai", "தங்கை");
        name("mama", "mama", "மாமா");
        name("athai", "athai", "அத்தை");
        name("paati", "paati", "பாட்டி");
        name("thatha", "thatha", "தாத்தா");
        name("wife", "wife", "மனைவி");
        name("doctor", "doctor", "டாக்டர்", "டாக்டரை", "டாக்டருக்கு");
    }

    /** One word of the sentence: a concept, a number, a name, or unknown. */
    private static final class Tok {
        String concept;
        String number;
        String name;
        boolean tamil;
        boolean unknown;
    }

    private static final Pattern NUMBER = Pattern.compile("\\d{1,2}(?::\\d{2})?");
    private static final String[] SUFFIXES = {"ukkum", "yukku", "vukku", "ukku", "kku", "ku", "ode", "oda", "aiyum", "yai", "vai", "ai", "ya", "va", "kitta", "kita", "idam", "itam"};

    private static boolean tamilScript(String t) {
        for (int i = 0; i < t.length(); i++) if (t.charAt(i) >= '\u0B80' && t.charAt(i) <= '\u0BFF') return true;
        return false;
    }

    /** Words whose phonetic keys collide with another concept's (maalai evening / mazhai rain): matched by their exact Latin spelling first. */
    private static final Map<String, String> EXACT = new HashMap<>();

    static {
        for (String w : new String[]{"mazhai", "mazhaiyil", "malai", "mazhaikku"}) EXACT.put(w, "RAIN");
        for (String w : new String[]{"maalai", "maalaiyil", "maalaila", "maalaikku"}) EXACT.put(w, "EVENING");
        KEY.put("EXACT:RAIN", "RAIN");
        KEY.put("EXACT:EVENING", "EVENING");
    }

    private static String lookup(String token) {
        String exact = EXACT.get(TamilTransliterator.toLatin(token).toLowerCase(Locale.ROOT));
        if (exact != null) {
            return "EXACT:" + exact;
        }
        String k = TamilTransliterator.phoneticKey(token);
        if (!k.isEmpty() && KEY.containsKey(k)) return k;
        return null;
    }

    private static Tok tag(String token) {
        Tok t = new Tok();
        boolean ta = tamilScript(token);
        t.tamil = ta;
        if (NUMBER.matcher(token).matches()) {
            t.number = token;
            return t;
        }
        String k = lookup(token);
        if (k == null && ta) {
            // case endings stuck to a Tamil word (அலாரத்தை, மாத்திரையை): drop up to four trailing letters
            for (int cut = 1; cut <= 4 && token.length() - cut >= 2 && k == null; cut++) k = lookup(token.substring(0, token.length() - cut));
        }
        if (k != null) {
            t.concept = KEY.get(k);
            t.tamil = ta || !ENGLISH_KEYS.contains(k);
            return t;
        }
        // a name: drop the "to" ending (ammaku, ravikku, அம்மாவுக்கு, ரவிக்கு) and look for a known relative
        String latin = TamilTransliterator.toLatin(token).toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        String stripped = latin;
        for (String s : SUFFIXES) {
            if (latin.length() > s.length() + 1 && latin.endsWith(s)) {
                stripped = latin.substring(0, latin.length() - s.length());
                break;
            }
        }
        for (String cand : new String[]{token, stripped, latin}) {
            String rel = NAMES.get(TamilTransliterator.phoneticKey(cand));
            if (rel != null) {
                t.name = rel;
                return t;
            }
        }
        if (stripped.length() >= 2 && TextHas.letters(stripped)) {
            t.name = stripped;
            t.unknown = true;
            return t;
        }
        t.unknown = true;
        return t;
    }

    /** Tiny helper so the name check reads clearly. */
    private static final class TextHas {
        static boolean letters(String s) {
            return s.matches("[a-z]{2,}");
        }
    }

    /** Words of a spoken sentence: lower-cased, punctuation gone, number words as digits. */
    private static List<String> words(String spoken) {
        String s = NumberWords.normalise(spoken.trim().toLowerCase(Locale.ROOT));
        s = s.replaceAll("[\\u2019',.!?;\"“”]", " ").replaceAll("\\s+", " ").trim();
        // "6:30" keeps its colon; Tamil "மணிக்கு" stuck to the digits ("6மணிக்கு") is split
        s = s.replaceAll("(\\d)([^\\d:\\s])", "$1 $2").replaceAll("([^\\d:\\s])(\\d)", "$1 $2");
        List<String> out = new ArrayList<>();
        for (String w : s.split(" ")) if (!w.isEmpty()) out.add(w);
        return out;
    }

    /**
     * The English command for a Tamil or Tanglish sentence this table knows, or null (plain English, anything unknown, anything with a
     * dictated message body, and every safety phrase return null so the old path runs).
     */
    public static String preTranslate(String spoken) {
        if (spoken == null || spoken.trim().isEmpty()) return null;
        try {
            if (SafetySet.classify(spoken, spoken) != null) return null;
        } catch (RuntimeException e) {
            return null;
        }
        List<Tok> toks = new ArrayList<>();
        boolean tamil = false;
        for (String w : words(spoken)) {
            Tok t = tag(w);
            if (t.tamil) tamil = true;
            toks.add(t);
        }
        if (!tamil || toks.isEmpty() || toks.size() > 9) return null;
        return rules(toks);
    }

    /**
     * What the router should be given for a Tamil or Tanglish sentence before any translation: this table first, then the older Tanglish
     * word-for-word rewrite, else null (Tamil script then goes to the translator). Number words are digits in the result.
     */
    public static String toEnglish(String spoken) {
        String t = preTranslate(spoken);
        if (t != null) return t;
        if (spoken != null && Tanglish.looksTanglish(spoken)) {
            if (SafetySet.classify(spoken, spoken) != null) return null;
            return Tanglish.toEnglish(NumberWords.normalise(spoken));
        }
        return null;
    }

    // ---------------------------------------------------------------- rules

    private static final class Bag {
        final Set<String> concepts = new HashSet<>();
        final List<String> names = new ArrayList<>();
        final List<String> numbers = new ArrayList<>();
        int unknown;

        boolean has(String... c) {
            for (String x : c) if (concepts.contains(x)) return true;
            return false;
        }

        /** Every concept of the sentence is in {@code allowed} (fillers are always fine). */
        boolean only(String... allowed) {
            Set<String> a = new HashSet<>(Arrays.asList(allowed));
            for (String c : concepts) if (!a.contains(c) && !c.equals("FILLER")) return false;
            return true;
        }
    }

    private static String rules(List<Tok> toks) {
        Bag b = new Bag();
        for (Tok t : toks) {
            if (t.concept != null) b.concepts.add(t.concept);
            else if (t.number != null) b.numbers.add(t.number);
            else if (t.name != null) {
                b.names.add(t.name);
                if (t.unknown) b.unknown++;
            } else {
                return null; // a word that is neither known nor name-shaped: leave the sentence to the translator
            }
        }
        boolean noNames = b.names.isEmpty();
        boolean noNum = b.numbers.isEmpty();

        // ---- time, date, day
        if (noNames && noNum && b.has("TIME", "HOUR") && b.only("TIME", "HOUR", "NOW", "Q_WHAT", "Q_HOWMUCH", "SAY", "SHOW", "IS", "TODAY", "SEE", "DO")) return "what time is it";
        if (noNames && noNum && b.has("DATE") && b.only("DATE", "TODAY", "TOMORROW", "Q_WHAT", "SAY", "SHOW", "IS", "SEE"))
            return b.has("TOMORROW") ? "what is the date tomorrow" : "what is the date today";
        if (noNames && noNum && b.has("DAY") && b.only("DAY", "TODAY", "TOMORROW", "Q_WHAT", "SAY", "IS", "SHOW"))
            return b.has("TOMORROW") ? "what day is it tomorrow" : "what day is it today";

        // ---- weather, rain
        if (noNames && noNum && b.has("WEATHER") && b.only("WEATHER", "TODAY", "TOMORROW", "NOW", "Q_WHAT", "Q_HOW", "SAY", "SHOW", "IS", "SEE", "DO", "MORNING", "EVENING", "NIGHT"))
            return b.has("TOMORROW") ? "what is the weather tomorrow" : "what is the weather today";
        if (noNames && noNum && b.has("RAIN") && b.only("RAIN", "TODAY", "TOMORROW", "NOW", "VARUMA", "Q_WHAT", "IS", "MORNING", "EVENING", "NIGHT", "SAY", "NOON"))
            return b.has("TOMORROW") ? "will it rain tomorrow" : "will it rain today";

        // ---- alarm and wake-up
        if (noNames && (b.has("ALARM") || b.has("WAKE")) && !noNum && b.numbers.size() <= 2
                && b.only("ALARM", "WAKE", "HOUR", "MORNING", "EVENING", "NIGHT", "NOON", "TOMORROW", "TODAY", "VEI", "PODU", "DO", "ME", "SET"))
            return "set an alarm for " + clock(b) + dayWord(b);

        // ---- reminders: only the shapes the table can say whole in English
        if (b.has("REMIND") || (b.has("REMINDER") && b.has("VEI", "PODU", "DO"))) {
            String at = !noNum && b.numbers.size() <= 2 && b.has("HOUR") ? " at " + clock(b) : "";
            if (b.has("MEDICINE") && b.names.isEmpty() && b.only("REMIND", "REMINDER", "MEDICINE", "VEI", "PODU", "DO", "ME", "HOUR", "MORNING", "EVENING", "NIGHT", "NOON", "TOMORROW", "TODAY", "TOOKQ", "TOOK"))
                return "remind me to take my medicine" + at + dayWord(b);
            if (b.has("CALL", "CALLV") && b.names.size() == 1 && b.unknown <= 1 && b.only("REMIND", "REMINDER", "CALL", "CALLV", "VEI", "PODU", "DO", "ME", "HOUR", "MORNING", "EVENING", "NIGHT", "NOON", "TOMORROW", "TODAY"))
                return "remind me to call " + b.names.get(0) + at + dayWord(b);
            return null;
        }

        // ---- calls
        if (b.has("POLICE", "AMBULANCE") && b.has("CALL", "CALLV", "SAY") && noNum && b.names.isEmpty() && b.only("POLICE", "AMBULANCE", "CALL", "CALLV", "DO", "PODU", "SAY", "ME"))
            return "emergency number";
        if (b.has("CALL", "CALLV") && !b.has("MESSAGE", "WHATSAPP", "MAIL", "MEDICINE") && b.names.size() == 1 && noNum && b.unknown <= 1
                && b.only("CALL", "CALLV", "DO", "PODU", "VEI", "SAY", "ME", "NOW")) return "call " + b.names.get(0);

        // ---- messages, mail
        if (b.has("MESSAGE", "WHATSAPP") && b.has("SEND", "PODU", "DO", "SAY") && b.names.size() <= 1 && b.unknown <= 1 && noNum
                && b.only("MESSAGE", "WHATSAPP", "SEND", "PODU", "DO", "SAY", "ME", "NOW")) {
            String to = b.names.isEmpty() ? "" : " to " + b.names.get(0);
            return b.has("WHATSAPP") ? "send a whatsapp message" + to : "send a message" + to;
        }
        if (b.has("MESSAGE", "WHATSAPP") && b.has("SHOW", "SEE", "READ", "SAY", "Q_WHAT") && noNames && noNum
                && b.only("MESSAGE", "WHATSAPP", "SHOW", "SEE", "READ", "SAY", "ME", "MY", "Q_WHAT", "IS", "NOW", "TODAY", "DO"))
            return b.has("Q_WHAT") && !b.has("SHOW", "SEE", "READ") ? "any new messages" : "read my messages";
        if (b.has("MAIL") && b.has("SHOW", "SEE", "READ", "SAY", "Q_WHAT") && noNames && noNum && b.only("MAIL", "SHOW", "SEE", "READ", "SAY", "ME", "MY", "Q_WHAT", "IS", "NOW", "TODAY", "DO"))
            return "read my mails";

        // ---- money
        if (noNames && noNum && b.has("BALANCE") && b.only("BALANCE", "BANK", "Q_HOWMUCH", "Q_WHAT", "SHOW", "SAY", "SEE", "IS", "ME", "MY", "NOW", "TODAY", "DO"))
            return "what's my balance";

        // ---- medicine (reminders are above; here only asking and telling, never a dose)
        if (noNames && noNum && b.has("MEDICINE")) {
            if (b.has("TOOKQ") && b.only("MEDICINE", "TOOKQ", "TODAY", "NOW", "ME")) return "did i take my medicine today";
            if (b.has("TOOK") && b.only("MEDICINE", "TOOK", "TODAY", "NOW", "ME")) return "i took my medicine";
            if (b.only("MEDICINE", "Q_WHEN", "Q_WHAT", "SHOW", "SAY", "SEE", "TIME", "IS", "ME", "MY", "NOW", "TODAY", "DO")) return "list my medicines";
        }

        // ---- phone controls and small asks
        if (noNames && noNum && b.has("TORCH")) {
            if (b.has("OFF") && b.only("TORCH", "OFF", "DO", "PODU", "VEI", "SAY")) return "turn off the flashlight";
            if ((b.has("ON") || b.has("PODU") || b.has("VEI") || b.has("DO") || b.has("SHOW")) && b.only("TORCH", "ON", "DO", "PODU", "VEI", "SHOW", "SAY", "NOW")) return "turn on the flashlight";
        }
        if (noNames && noNum && b.has("VOLUME") && b.only("VOLUME", "UP", "DOWN", "DO", "PODU", "VEI", "SAY", "ME") && b.has("UP") != b.has("DOWN"))
            return b.has("UP") ? "volume up" : "volume down";
        if (noNames && noNum && b.has("BATTERY") && b.only("BATTERY", "Q_WHAT", "Q_HOWMUCH", "IS", "SAY", "SHOW", "SEE", "NOW", "ME", "MY"))
            return "battery percentage";
        if (noNames && noNum && b.has("NEWS") && b.only("NEWS", "SAY", "SHOW", "SEE", "PODU", "READ", "ME", "NOW", "TODAY", "DO", "Q_WHAT", "IS"))
            return "what is the news";
        if (noNames && noNum && b.has("SONG") && b.has("PODU", "DO", "VEI", "SAY", "ME") && b.only("SONG", "PODU", "DO", "VEI", "SAY", "ME", "ON", "NOW"))
            return "play a song";
        if (noNames && noNum && b.has("JOKE") && b.has("SAY", "DO", "PODU") && b.only("JOKE", "SAY", "DO", "PODU", "ME")) return "tell me a joke";
        if (noNames && noNum && b.has("OPEN") && b.names.isEmpty()) {
            String app = b.has("WHATSAPP") ? "whatsapp" : b.has("CAMERA") ? "camera" : b.has("YOUTUBE") ? "youtube" : b.has("MAPS") ? "maps" : null;
            if (app != null && b.only("OPEN", "WHATSAPP", "CAMERA", "YOUTUBE", "MAPS", "DO", "SAY", "ME", "NOW")) return "open " + app;
        }
        return null;
    }

    private static String clock(Bag b) {
        String h = b.numbers.get(0);
        String time;
        if (h.contains(":")) {
            time = h;
        } else if (b.numbers.size() == 2) {
            time = h + ":" + (b.numbers.get(1).length() == 1 ? "0" + b.numbers.get(1) : b.numbers.get(1));
        } else {
            time = h;
        }
        if (b.has("MORNING")) return time + " am";
        if (b.has("EVENING", "NIGHT", "NOON")) return time + " pm";
        return time;
    }

    private static String dayWord(Bag b) {
        return b.has("TOMORROW") ? " tomorrow" : "";
    }
}
