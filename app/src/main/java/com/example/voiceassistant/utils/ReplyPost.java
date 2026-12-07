package com.example.voiceassistant.utils;

import com.example.voiceassistant.features.talklevel.TalkLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Batch 12 (decision 22): the ONE reply post-processor. Every spoken reply passes through {@link #spoken} exactly once, from
 * SpeechProcessor.speak(); a progress line ("Checking...") through {@link #interim}. Pure (no Android), so it is tested on the JVM.
 *
 * <p>The order is fixed and owned here:
 * <ol>
 *   <li>the brevity tag is removed ({@link #tag}; the budget itself is applied by the caller before this);</li>
 *   <li>nickname: a hard-coded "sir" goes, and one time in three the owner's name from Settings is used instead;</li>
 *   <li>{@link SirGuard}: no "Sir, ..." anywhere, quoted text left alone;</li>
 *   <li>speakable numbers: "27.0.1.0.3" as "27 point 0 point 1 point 0 point 3", "1500.0 rupees" as "1500 rupees", "Rs. 500" as
 *       "500 rupees", "1 messages" as "1 message";</li>
 *   <li>tone ("be more casual") and "speak simply" mode;</li>
 *   <li>a last {@link SirGuard} pass (a tone must not bring "sir" back).</li>
 * </ol>
 * A safety-set reply (crisis, scam, emergency numbers, SOS: SafetyMark active) gets only steps 1-3: it is spoken as written.
 * What is SHOWN or logged ({@link #shown}) is the spoken text with secrets masked.
 *
 * <p>Brevity (decision 22) is limited to three areas: the inbox sweep, stock analysis and news. Their text is tagged by the feature
 * ({@link #tag}); {@link #budget} keeps about two sentences plus every safety or caveat sentence ({@link #isProtected}: helplines,
 * "as of ... from Yahoo", scam advice, "ask the pharmacist", "not advice", "I couldn't refresh"), and the rest is offered
 * ("Want the rest?") and kept for the pop-up card. Nothing else is ever shortened unless the user says "shorter" ({@link #shorter}),
 * which also keeps the caveats.
 *
 * <p>Batch 17: the talk level ({@link TalkLevel}: quiet, normal, chatty) sets the budget's size ({@link #budget(String, TalkLevel)}),
 * whether the "Want the rest?" offer is spoken ({@link #withOffer(Split, boolean, TalkLevel)}) and, at quiet only, cuts web answers
 * too ({@link #answer}). Normal is exactly the behaviour above.
 */
public final class ReplyPost {
    private ReplyPost() {}

    // ------------------------------------------------------------------ the pipeline

    /** Carries the "one sir in three becomes the name" turn between replies (one per SpeechProcessor). */
    public static final class Nick {
        private int count;
    }

    private static final Pattern SIR = Pattern.compile("(,?\\s+sir|,?\\s+சார்)(?=[\\s.?!,:]|$)");

    /** Steps 2-3: "sir" goes; about one time in three the owner's name takes its place. */
    public static String nickname(String text, String ownerName, Nick nick) {
        if (text == null) return "";
        String name = ownerName == null ? "" : ownerName.trim();
        Matcher m = SIR.matcher(text);
        StringBuffer out = new StringBuffer();
        boolean first = true;
        while (m.find()) {
            String instead = "";
            if (first && !name.isEmpty() && nick != null && nick.count++ % 3 == 0) instead = (m.group(1).startsWith(",") ? ", " : " ") + name;
            first = false;
            m.appendReplacement(out, Matcher.quoteReplacement(instead));
        }
        m.appendTail(out);
        // BUG-31: the pattern above needs a space or comma before "sir", so a reply that STARTS with "Sir, ..." slipped through.
        return SirGuard.strip(out.toString().replaceAll(" {2,}", " ").trim());
    }

    /**
     * The whole reply as it will be spoken (see the class comment for the order).
     *
     * @param safety a safety-set reply: spoken as written (only the tag, "sir" and the nickname steps)
     * @param simple "speak simply" mode
     * @param tone   the user's tone ("be more casual"), or null
     * @param simplifier "speak simply" (Simplifier.forSpeech), or null for none
     */
    public static String spoken(String text, String ownerName, Nick nick, boolean safety, boolean simple, boolean tamil,
                                UnaryOperator<String> tone, Simplify simplifier) {
        if (text == null) return "";
        String t = nickname(untag(text), ownerName, nick);
        if (safety) return t;
        t = speakable(t);
        if (tone != null) t = tone.apply(t);
        if (simple && simplifier != null) t = simplifier.forSpeech(t, tamil);
        return t == null ? "" : SirGuard.strip(t);
    }

    /** "speak simply" (features/easy/Simplifier.forSpeech), passed in so this class stays free of the features tree. */
    public interface Simplify {
        String forSpeech(String text, boolean tamil);
    }

    /** A progress line ("Checking the weather..."): nickname, SirGuard, numbers; no tone, no budget. */
    public static String interim(String text, String ownerName, Nick nick) {
        if (text == null) return "";
        return speakable(nickname(untag(text), ownerName, nick));
    }

    /** What is shown on screen, in the bubble and in the chat log: the spoken text with a secret sentence masked. */
    public static String shown(String spoken) {
        return Secrets.mask(spoken);
    }

    // ------------------------------------------------------------------ speakable numbers

    /** 3+ dot-separated number groups: a version ("27.0.1.0.3"), not a date "14.11.2026" (2 digits, 2 digits, 4 digits). */
    private static final Pattern DOTTED = Pattern.compile("(?<![\\d.])\\d+(?:\\.\\d+){2,}(?![\\d.]*\\d)");
    private static final Pattern DATE_DOTS = Pattern.compile("\\d{1,2}\\.\\d{1,2}\\.\\d{2,4}");
    /** "1500.0 rupees", "₹1500.0", "2.0 percent": Java's double formatting, said as a whole number. */
    private static final Pattern POINT_ZERO = Pattern.compile("(?<=\\d)\\.0+(?=\\s*(?:rupees?|%|percent|lakhs?|crores?)\\b|\\s*%)|(?<=₹\\s?[\\d,]{1,15})\\.0+(?!\\d)(?!\\.\\d)");
    /** "Rs. 500", "Rs 1,500", "INR 500" -> "500 rupees". */
    private static final Pattern RS = Pattern.compile("\\b(?:Rs\\.?|INR)\\s?(\\d[\\d,]*(?:\\.\\d+)?)(?![\\d,])", Pattern.CASE_INSENSITIVE);
    /** "Rs 2 lakh", "₹5 crore", "INR 10 cr", "Rs 20k" -> "2 lakh rupees", "5 crore rupees", "10 crore rupees", "20 thousand rupees". */
    private static final Pattern RS_UNIT = Pattern.compile(
            "(?:\\b(?:Rs\\.?|INR)|₹)\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?(lakhs?|lacs?|crores?|cr|thousand|million|billion|k)\\b",
            Pattern.CASE_INSENSITIVE);
    /** "1 messages" -> "1 message" for the words replies count. */
    private static final Pattern ONE_PLURAL = Pattern.compile("(?<![\\d.,])\\b(1|one) (message|minute|hour|day|week|month|year|second|share|item|rupee|call|"
            + "e-?mail|notification|reminder|alarm|timer|step|stock|note|task|bill|word|person|contact|chat|app|point|unit|time)s\\b",
            Pattern.CASE_INSENSITIVE);
    /** "1 of its shares are up" -> "1 of its shares is up". */
    private static final Pattern ONE_OF_ARE = Pattern.compile("(?<![\\d.,])\\b(1|one) of (its|the|your|my|their|his|her|these|those) ([a-z]+s) are\\b",
            Pattern.CASE_INSENSITIVE);

    private static String rupeeUnits(String s) {
        Matcher m = RS_UNIT.matcher(s);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String unit = m.group(2).toLowerCase(java.util.Locale.ROOT);
            if (unit.startsWith("lac") || unit.startsWith("lakh")) unit = "lakh";
            else if (unit.startsWith("cr")) unit = "crore";
            else if (unit.equals("k")) unit = "thousand";
            m.appendReplacement(out, Matcher.quoteReplacement(m.group(1) + " " + unit + " rupees"));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** TTS-friendly numbers, rupees and plurals. Text inside quotation marks (a dictated message read back) is left exactly as said. */
    public static String speakable(String text) {
        if (text == null || text.isEmpty()) return text;
        if (text.indexOf('"') < 0 && text.indexOf('“') < 0) return speakablePart(text);
        String[] parts = text.split("(?<=[\"“”])|(?=[\"“”])", -1);
        StringBuilder out = new StringBuilder();
        boolean inside = false;
        for (String part : parts) {
            if (part.length() == 1 && "\"“”".contains(part)) {
                inside = !inside;
                out.append(part);
                continue;
            }
            out.append(inside ? part : speakablePart(part));
        }
        return out.toString();
    }

    private static String speakablePart(String s) {
        if (s.isEmpty()) return s;
        Matcher m = DOTTED.matcher(s);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String g = m.group();
            String said = DATE_DOTS.matcher(g).matches() ? g : g.replace(".", " point ");
            m.appendReplacement(out, Matcher.quoteReplacement(said));
        }
        m.appendTail(out);
        s = out.toString();
        s = rupeeUnits(s);
        s = RS.matcher(s).replaceAll("$1 rupees");
        s = POINT_ZERO.matcher(s).replaceAll("");
        s = ONE_OF_ARE.matcher(s).replaceAll("$1 of $2 $3 is");
        s = ONE_PLURAL.matcher(s).replaceAll("$1 $2");
        return s;
    }

    // ------------------------------------------------------------------ brevity: three areas only

    /** The only areas with a spoken-length budget (decision 22; no global length rule). */
    public enum Area { INBOX, STOCKS, NEWS }

    private static final char MARK = '⁣';
    private static final Pattern TAG = Pattern.compile("^⁣(INBOX|STOCKS|NEWS)⁣");

    /** A feature in one of the three areas marks its reply: {@code c.reply(ReplyPost.tag(ReplyPost.Area.NEWS, text))}. */
    public static String tag(Area area, String text) {
        if (text == null || area == null) return text;
        return MARK + area.name() + MARK + untag(text);
    }

    /** The area a reply was tagged with, or null. */
    public static Area areaOf(String text) {
        if (text == null) return null;
        Matcher m = TAG.matcher(text);
        return m.find() ? Area.valueOf(m.group(1)) : null;
    }

    /** The reply without its tag (and without any stray mark a translation left). */
    public static String untag(String text) {
        if (text == null || text.indexOf(MARK) < 0) return text;
        return TAG.matcher(text).replaceFirst("").replace(String.valueOf(MARK), "");
    }

    /** The spoken part and what is held back. {@code rest} is null when nothing was cut. */
    public static final class Split {
        public final String brief;
        public final String rest;
        public final String full;

        Split(String brief, String rest, String full) {
            this.brief = brief;
            this.rest = rest;
            this.full = full;
        }

        public boolean cut() {
            return rest != null;
        }
    }

    /** About two sentences or 12 seconds of speech. */
    public static final int SENTENCES = 2;
    public static final int MAX_CHARS = 220;

    /**
     * The budget for a tagged reply: the first two sentences (fewer when the first two run past about 12 seconds) plus every
     * protected sentence, in their original order; the rest is held back. An untagged reply is never cut.
     */
    public static Split budget(String text) {
        return budget(text, TalkLevel.NORMAL);
    }

    /**
     * Batch 17: the budget at a talk level ("talk less" / "be more chatty"). Normal is {@link #budget(String)} exactly
     * (two sentences, about 220 characters); quiet keeps one sentence, chatty three. Protected sentences are kept at every level.
     */
    public static Split budget(String text, TalkLevel level) {
        Area area = areaOf(text);
        String full = untag(text);
        if (area == null || full == null) return new Split(full, null, full);
        TalkLevel l = level == null ? TalkLevel.NORMAL : level;
        return cut(full, l.sentences, l.maxChars);
    }

    /**
     * Batch 17: a web answer at a talk level. Only quiet ("talk less") cuts it, to its budget, with the rest remembered for
     * "tell me more"; normal and chatty give the answer whole, as before. An answer that asks something is never cut.
     */
    public static Split answer(String text, TalkLevel level) {
        String full = untag(text);
        if (full == null || level == null || !level.shortensAnswers() || full.contains("?")) return new Split(full, null, full);
        return cut(full, level.sentences, level.maxChars);
    }

    /** The reply as one piece, nothing held back (for a cut reply spoken short at the quiet level). */
    public static Split whole(String text) {
        return new Split(text, null, text);
    }

    private static Split cut(String full, int maxSentences, int maxChars) {
        List<String> sentences = sentences(full);
        List<String> keep = new ArrayList<>();
        List<String> rest = new ArrayList<>();
        int kept = 0;
        int chars = 0;
        for (String s : sentences) {
            boolean room = kept < maxSentences && (kept == 0 || chars + s.length() <= maxChars);
            if (isProtected(s)) {
                keep.add(s);
            } else if (room && rest.isEmpty()) {
                keep.add(s);
                kept++;
                chars += s.length();
            } else {
                rest.add(s);
            }
        }
        if (rest.isEmpty()) return new Split(full, null, full);
        return new Split(String.join(" ", keep), String.join(" ", rest), full);
    }

    private static volatile Split lastCut;

    /** The router remembers the last cut reply, so "tell me more" / "explain in detail" can give all of it ({@link #expand}). */
    public static void rememberCut(Split split) {
        lastCut = split != null && split.cut() ? split : null;
    }

    /** The whole of the last reply when it was cut ("Want the rest?"), else the reply as given. For "explain in detail". */
    public static String expand(String lastReply) {
        Split s = lastCut;
        if (s == null || lastReply == null) return lastReply;
        String head = speakable(s.brief.trim());
        head = head.substring(0, Math.min(30, head.length()));
        return !head.isEmpty() && lastReply.contains(head) ? s.full : lastReply;
    }

    /** "Want the rest?" after a cut reply. */
    public static String restOffer(boolean tamil) {
        return tamil ? "மீதியும் சொல்லட்டுமா?" : "Want the rest?";
    }

    /** The cut reply as spoken: the brief part and the offer. */
    public static String withOffer(Split split, boolean tamil) {
        return briefEnded(split) + " " + restOffer(tamil);
    }

    /** Batch 17: the cut reply at a talk level; quiet says the brief part only (no "Want the rest?"). */
    public static String withOffer(Split split, boolean tamil, TalkLevel level) {
        return level == null || level.offersRest() ? withOffer(split, tamil) : briefEnded(split);
    }

    private static String briefEnded(Split split) {
        String b = split.brief.trim();
        if (!b.matches("(?s).*[.!?]$")) b += ".";
        return b;
    }

    /**
     * "Shorter": the first sentence (the first clause of a long one, at most about 140 characters) plus every safety or caveat
     * sentence after it, so "shorter" never drops "as of 11:42 am, from Yahoo" or "ask the pharmacist".
     */
    public static String shorter(String reply) {
        if (reply == null) return "";
        String r = untag(reply).replaceAll("\\s+", " ").trim();
        List<String> sentences = sentences(r);
        if (sentences.isEmpty()) return r;
        String first = sentences.get(0);
        if (first.length() > 140 && !isProtected(first)) {
            int cut = first.lastIndexOf(',', 140);
            first = cut > 40 ? first.substring(0, cut) + "." : first.substring(0, 137).trim() + "...";
        }
        StringBuilder out = new StringBuilder(first);
        for (int i = 1; i < sentences.size(); i++) {
            if (isProtected(sentences.get(i))) out.append(' ').append(sentences.get(i));
        }
        return out.toString();
    }

    /** Short words before a full stop that do not end a sentence ("Rs. 500", "Dr. Rao", "approx. 3"). */
    private static final Pattern ABBREV = Pattern.compile("(?i)(?:^|\\s)(?:rs|dr|mr|mrs|ms|st|vs|no|approx|e\\.g|i\\.e|etc|inc|ltd|co)\\.$");

    /** Splits on ". ", "! ", "? " (Tamil uses the same marks); decimals ("1,523.40") and "Rs. 500" stay whole. */
    public static List<String> sentences(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String t = text.replaceAll("\\s+", " ").trim();
        int start = 0;
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if ((ch == '.' || ch == '!' || ch == '?' || ch == '।') && (i + 1 == t.length() || t.charAt(i + 1) == ' ')) {
                String candidate = t.substring(start, i + 1);
                if (ch == '.' && ABBREV.matcher(candidate).find()) continue;
                out.add(candidate.trim());
                start = i + 1;
            }
        }
        if (start < t.length() && !t.substring(start).trim().isEmpty()) out.add(t.substring(start).trim());
        return out;
    }

    /**
     * Safety and caveat text that no budget and no "shorter" may drop: helplines and emergency numbers, data age and source,
     * stale-data warnings, scam advice, medical "ask the pharmacist / doctor", "not advice", honest "I couldn't / I'm not sure".
     */
    private static final Pattern PROTECTED = Pattern.compile(
            "\\b(?:helplines?|emergency|ambulance|police|suicide|crisis|kiran|tele-?manas|cyber ?crime|112|108|1930|14416|1098|1091)\\b"
                    + "|\\b1 9 3 0\\b|\\b1 1 2\\b|\\b1 4 4 1 6\\b"
                    + "|\\bas of\\b|\\bfrom (?:yahoo|nse|bse|google|open-meteo|wikipedia|the rbi|rbi|amfi)\\b|\\bdelayed\\b|\\blast good\\b"
                    + "|\\bcouldn'?t refresh\\b|\\bmay be (?:old|out of date|stale|wrong)\\b|\\b(?:minutes?|hours?|days?) old\\b"
                    + "|\\b(?:scam|scams|fraud|phishing|suspicious|never share|don'?t share|do not share|don'?t click|do not click|otp|cvv)\\b"
                    + "|\\b(?:pharmacist|doctor|chemist|not medical advice)\\b"
                    + "|\\bnot (?:financial|investment|tax|legal) advice\\b|\\bnot a recommendation\\b|\\bdo your own research\\b"
                    + "|\\bi(?:'m| am) not sure\\b|\\bi (?:couldn'?t|could not|can'?t|cannot) (?:check|verify|confirm|read|tell)\\b"
                    + "|நிலவரப்படி|விலை:|தாமத|மருந்துக்கடை|மருந்தாளர்|மருத்துவர|மோசடி|ஓடிபி|உதவி எண்|அவசர|பகிர வேண்டாம்|சொல்ல முடியாது",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public static boolean isProtected(String sentence) {
        return sentence != null && PROTECTED.matcher(sentence.toLowerCase(Locale.ROOT)).find();
    }

    // ------------------------------------------------------------------ "say that again slowly"

    private static final Pattern SLOW_REPEAT = Pattern.compile(
            "^(?:(?:can you |could you |please )?(?:say|repeat|read) (?:that|it|this)(?: again)?|(?:say|repeat) again|repeat|again|one more time)"
                    + "(?: (?:but )?(?:more )?(?:slowly|slower|slow))(?: please)?$"
                    + "|^(?:more )?(?:slowly|slower) (?:please )?(?:say|repeat) (?:that|it)(?: again)?$"
                    + "|மெதுவாக (?:மீண்டும் )?சொல்லு|மெதுவா (?:திரும்ப )?சொல்லு|திரும்ப மெதுவா சொல்லு",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** "say that again slowly", "repeat it slower", "say it again more slowly", "மெதுவாக சொல்லு". */
    public static boolean isSlowRepeat(String words) {
        if (words == null) return false;
        String w = words.trim().toLowerCase(Locale.ROOT).replaceAll("[?.!,]+", "").replaceAll("\\s+", " ");
        w = w.replaceFirst("^(?:hey )?jarvis ", "");
        return SLOW_REPEAT.matcher(w).find();
    }

    /** The one-off speech rate for a slow repeat: three quarters of the user's rate, never below half speed. */
    public static float slowRate(float userRate) {
        float r = userRate <= 0 ? 1f : userRate;
        return Math.max(0.5f, r * 0.75f);
    }
}
