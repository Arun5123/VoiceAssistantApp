package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.features.understand.UnderstandData;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.JarvisClock;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Batch 12 (decisions 16, 17, 18): the owner's data review by voice.
 * <ul>
 *   <li>"what do you remember about me", "what do you know about Ravi" (only when something about Ravi is kept), "what have you saved about my work";</li>
 *   <li>"forget Ravi", "forget everything about the login bug", "delete my work log", "forget everything about last week",
 *       "forget everything about me" / "delete all my data": always read back and asked first;</li>
 *   <li>"what did you not understand this week", "teach this", "add this to the test list", "wipe the test list", "clear the misses";</li>
 *   <li>"can you read Tamil?" and the other capability questions, answered from {@link Capabilities}.</li>
 * </ul>
 * A plain "forget X" yields to every other feature that claims it (memory, friend, profile, day plan, understand, vault ...):
 * this feature only takes what nobody else understands, plus the whole-store and time-range phrases that are its own.
 */
public final class DataReviewFeature implements Feature {
    public static final String ID = "datareview";

    enum Kind { CAPABILITY, ABOUT_ME, TOPIC, FORGET_TOPIC, FORGET_STORE, RANGE, EVERYTHING, MISSES, TEACH, ADD_TEST, WIPE_TEST, WIPE_MISSES, TEST_COUNT }

    static final class Intent {
        final Kind kind;
        final String topic;

        Intent(Kind kind, String topic) {
            this.kind = kind;
            this.topic = topic == null ? "" : topic.trim();
        }
    }

    private static Pattern p(String re) {
        return Pattern.compile("^(?:jarvis )?(?:please )?(?:hey jarvis )?" + re + "(?: please)?(?: jarvis)?$");
    }

    private static final Pattern ABOUT_ME = p("(?:what (?:all |else )?do you (?:remember|know|keep) about (?:me|myself)"
            + "|what (?:data|information|info|details) (?:do you have|have you (?:got|kept|saved|stored)) (?:about|on) me"
            + "|what have you (?:kept|saved|stored|remembered) about me|what do you have (?:about|on) me|what data do you keep"
            + "|show (?:me )?(?:my data|what you (?:remember|know) about me))");
    private static final Pattern REMEMBER_ABOUT = p("what (?:do|did) you remember about (.{2,60})");
    private static final Pattern KEPT_ABOUT = p("what (?:have you|did you) (?:kept|keep|saved|save|stored|store|noted|note) (?:about|on) (.{2,60})");
    private static final Pattern KNOW_ABOUT = p("what (?:do you know|do you have|have you got) about (.{2,60})");
    /** The friend feature's "what do you remember about my life / my week / my events". */
    private static final Pattern FRIEND_TOPIC = Pattern.compile("^(?:my |our )?(?:life|week|events|life events|plans)(?: right now)?$");

    private static final String RANGE_WORDS = "(today|yesterday|this week|last week|the last week|the past week|past week|this month|last month"
            + "|(?:the )?(?:last|past) (?:\\d{1,2}|two|three|four|five|six|seven|ten) days)";
    private static final Pattern RANGE = p("(?:forget|delete|erase|wipe|clear|remove) (?:everything|all|anything|all (?:the )?data|what i (?:told|said to) you)"
            + "(?: (?:you (?:know|remember|kept|saved|have)|i (?:told|said to) you))? (?:from|about|of|during|in|for) " + RANGE_WORDS
            + "|(?:forget|delete|erase) " + RANGE_WORDS);
    private static final Pattern EVERYTHING = p("(?:forget|delete|erase|wipe|clear) (?:everything|all) (?:you (?:know|remember|keep|have|have kept|have saved) )?about me"
            + "|(?:forget|delete|erase|wipe|clear) (?:all (?:of )?)?(?:my data|my personal data|everything you (?:know|remember|keep) about me)"
            + "|(?:forget|delete|erase|wipe|clear) all (?:my )?data(?: you (?:have|keep))?");
    private static final Pattern FORGET = p("(?:forget|unremember) (?:about |all about |everything about |anything about |everything on )?(.{2,60})"
            + "|(?:delete|erase|remove|clear|wipe) (?:everything|anything|all) (?:you (?:know|remember|keep|have) )?(?:about|on) (.{2,60})");
    /** "delete my work log": a whole store by its name (any delete verb). */
    private static final Pattern STORE = p("(?:forget|delete|erase|remove|clear|wipe) (?:all )?(?:of )?(?:my |the |your |all my |all the )?(.{3,40}?)");

    private static final Pattern MISSES = p("what (?:did|didn't|didnt) you (?:not )?(?:understand|get)(?: (?:this|last) week| today| lately| recently)?"
            + "|what (?:didn't|didnt|did) you (?:not )?understand(?: from me)?(?: (?:this|last) week)?"
            + "|(?:show|read|list|tell) (?:me )?(?:my |your |the )?(?:misses|miss list|misses list|things you didn't understand)"
            + "|what (?:have you|did you) (?:missed|miss) (?:this week|from me)");
    private static final Pattern TEACH = p("(?:teach (?:you )?(?:this|that|it)|let me teach you(?: (?:this|that))?|i'll teach you(?: that| this)?|teach this one)");
    private static final Pattern ADD_TEST = p("(?:add|put|save|keep) (?:this|that|it|that phrase|this phrase) (?:to|in|into|as|on) (?:the |my |your )?(?:test list|tests|replay list|test corpus|replay corpus|a test)");
    private static final Pattern WIPE_TEST = p("(?:wipe|clear|delete|erase|empty|forget) (?:the |my |your |whole )?(?:test list|replay corpus|test corpus|replay list)");
    private static final Pattern WIPE_MISSES = p("(?:wipe|clear|delete|erase|empty|forget) (?:the |my |your )?(?:misses|miss list|misses list)"
            + "|forget (?:what|everything|the things) you (?:didn't|didnt|did not) understand");
    private static final Pattern TEST_COUNT = p("(?:what(?:'s| is) (?:in )?(?:the |my )?test list|how many (?:phrases |things )?(?:are )?(?:in|on) (?:the |my )?test list)");

    private static final Set<String> STORE_NAMES = new HashSet<>(Arrays.asList("work log", "worklog", "work logs", "work tasks", "dev tasks",
            "test list", "misses", "saved cards", "cards", "payment cards", "account names", "price notes", "learned phrases",
            "taught phrases", "life events", "mileage", "vehicle mileage", "personas", "persona"));

    @Override
    public String id() {
        return ID;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return parse(command, true) != null;
    }

    /** What the sentence asks, or null. {@code yield}: a plain "forget X" goes to any other feature that claims it. */
    static Intent parse(String command, boolean yield) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).replaceAll("[?.!,]+", " ").replaceAll("\\s+", " ").trim();
        if (c.isEmpty()) return null;
        if (Capabilities.asked(c) != null) return new Intent(Kind.CAPABILITY, c);
        if (ABOUT_ME.matcher(c).matches()) return new Intent(Kind.ABOUT_ME, "");
        if (TEST_COUNT.matcher(c).matches()) return new Intent(Kind.TEST_COUNT, "");
        if (WIPE_TEST.matcher(c).matches()) return new Intent(Kind.WIPE_TEST, "");
        if (WIPE_MISSES.matcher(c).matches()) return new Intent(Kind.WIPE_MISSES, "");
        if (MISSES.matcher(c).matches()) return new Intent(Kind.MISSES, "");
        if (TEACH.matcher(c).matches()) return new Intent(Kind.TEACH, "");
        if (ADD_TEST.matcher(c).matches()) return new Intent(Kind.ADD_TEST, "");
        Matcher m = RANGE.matcher(c);
        if (m.matches()) return new Intent(Kind.RANGE, m.group(1) != null ? m.group(1) : m.group(2));
        if (EVERYTHING.matcher(c).matches()) return new Intent(Kind.EVERYTHING, "");
        m = REMEMBER_ABOUT.matcher(c);
        if (m.matches() && !FRIEND_TOPIC.matcher(m.group(1)).matches()) return new Intent(Kind.TOPIC, m.group(1));
        m = KEPT_ABOUT.matcher(c);
        if (m.matches() && !FRIEND_TOPIC.matcher(m.group(1)).matches()) return new Intent(Kind.TOPIC, m.group(1));
        m = KNOW_ABOUT.matcher(c);
        if (m.matches() && !FRIEND_TOPIC.matcher(m.group(1)).matches()
                && (m.group(1).matches("(?:my|our) .+") || DataReview.knows(m.group(1)))) return new Intent(Kind.TOPIC, m.group(1));
        m = STORE.matcher(c);
        if (m.matches() && STORE_NAMES.contains(m.group(1).trim())) {
            // a feature with its own phrase for this store keeps it ("forget all my price notes"); memory's catch-all doesn't
            if (yield && othersClaim(c, true)) return null;
            return new Intent(Kind.FORGET_STORE, m.group(1).trim());
        }
        m = FORGET.matcher(c);
        if (m.matches()) {
            String topic = m.group(1) != null ? m.group(1) : m.group(2);
            if (topic == null || topic.matches("(?:it|that|this|them|everything|all|all of it|all that)")) return null;
            if (yield && othersClaim(c, false)) return null;
            return new Intent(Kind.FORGET_TOPIC, topic);
        }
        return null;
    }

    /** Whether another feature claims the sentence; with {@code skipMemory}, the memory book's catch-all "forget my X" doesn't count. */
    private static boolean othersClaim(String c, boolean skipMemory) {
        try {
            for (Feature f : FeatureRegistry.all()) {
                if (f instanceof DataReviewFeature || (skipMemory && "memory".equals(f.id()))) continue;
                try {
                    if (f.matches(c)) return true;
                } catch (RuntimeException ignored) {
                    // a feature that can't answer doesn't claim
                }
            }
        } catch (RuntimeException ignored) {
            // no registry (tests): nobody else claims
        }
        return false;
    }

    // ------------------------------------------------------------------ handling

    /** Tests flip this; null = ask the keyguard. */
    static volatile Boolean lockedForTests;

    private static boolean locked(Context ctx) {
        Boolean t = lockedForTests;
        if (t != null) return t;
        try {
            return com.example.voiceassistant.features.lockscreen.LockGate.isLocked(ctx);
        } catch (RuntimeException e) {
            return false;
        }
    }

    static long now() {
        return JarvisClock.millis();
    }

    @Override
    public void handle(Conversation c, String command) {
        Intent i = parse(command, false);
        if (i == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context();
        if (i.kind == Kind.CAPABILITY) {
            Capabilities.Cap cap = Capabilities.asked(i.topic);
            c.reply(cap == null ? c.t("தெரியவில்லை.", "I'm not sure.") : c.t(cap.ta, cap.en));
            return;
        }
        if (locked(ctx)) {
            c.reply(c.t("முதலில் போனை அன்லாக் செய்யுங்கள். பூட்டுத் திரையில் நான் வைத்திருப்பவற்றைப் பற்றிப் பேசமாட்டேன்.",
                    "Please unlock your phone first. I don't talk about what I keep while the phone is locked."));
            return;
        }
        switch (i.kind) {
            case ABOUT_ME: aboutMe(c, ctx); break;
            case TOPIC: topic(c, ctx, i.topic); break;
            case FORGET_TOPIC: forgetFound(c, ctx, DataReview.find(ctx, i.topic), spoken(i.topic)); break;
            case FORGET_STORE: forgetFound(c, ctx, DataReview.find(ctx, i.topic), spoken(i.topic)); break;
            case RANGE: range(c, ctx, i.topic); break;
            case EVERYTHING: everything(c, ctx); break;
            case MISSES: misses(c, ctx); break;
            case TEACH: teach(c, ctx); break;
            case ADD_TEST: addTest(c, ctx); break;
            case WIPE_TEST: wipe(c, ctx, true); break;
            case WIPE_MISSES: wipe(c, ctx, false); break;
            case TEST_COUNT: testCount(c, ctx); break;
            default: c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't get that."));
        }
    }

    /** "my work" -> "your work" for saying it back. */
    static String spoken(String topic) {
        return (" " + topic + " ").replace(" my ", " your ").replace(" me ", " you ").replace(" i ", " you ").trim();
    }

    private static String counts(Map<DataStore, List<DataItem>> found, boolean ta) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<DataStore, List<DataItem>> e : found.entrySet()) parts.add(e.getValue().size() + " " + e.getKey().title(ta));
        return join(parts, ta);
    }

    static String join(List<String> parts, boolean ta) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        String and = ta ? " மற்றும் " : " and ";
        return String.join(", ", parts.subList(0, parts.size() - 1)) + and + parts.get(parts.size() - 1);
    }

    private static List<String> examples(Map<DataStore, List<DataItem>> found, int max) {
        List<String> out = new ArrayList<>();
        for (List<DataItem> l : found.values()) for (DataItem d : l) if (out.size() < max) out.add("\"" + d.text + "\"");
        return out;
    }

    private void aboutMe(Conversation c, Context ctx) {
        Map<DataStore, List<DataItem>> all = DataReview.everything(ctx);
        if (all.isEmpty()) {
            c.reply(c.t("இப்போது உங்களைப் பற்றி நான் எதையும் வைத்திருக்கவில்லை.", "Right now I don't keep anything about you."));
            return;
        }
        String ex = String.join("; ", examples(all, 2));
        c.reply(c.t("நான் வைத்திருப்பவை: " + counts(all, true) + ". உதாரணம்: " + ex + ". ஒரு விஷயத்தைப் பற்றி அறிய \"what do you know about\" என்று கேளுங்கள்; அழிக்க \"forget\" என்று சொல்லுங்கள், முதலில் கேட்பேன்.",
                "Here's what I keep: " + counts(all, false) + ". For example: " + ex + ". Ask \"what do you know about\" something for more, or say \"forget\" and what; I'll ask before deleting anything."));
    }

    private void topic(Conversation c, Context ctx, String topic) {
        Map<DataStore, List<DataItem>> found = DataReview.find(ctx, topic);
        String t = spoken(topic);
        if (found.isEmpty()) {
            c.reply(c.t(t + " பற்றி நான் எதையும் வைத்திருக்கவில்லை.", "I don't keep anything about " + t + "."));
            return;
        }
        int n = DataReview.count(found);
        List<String> ex = examples(found, 4);
        String more = n > ex.size() ? (n - ex.size()) + "" : "";
        c.reply(c.t(t + " பற்றி " + n + " விஷயங்கள் வைத்திருக்கிறேன்: " + String.join("; ", ex) + (more.isEmpty() ? "" : "; இன்னும் " + more)
                        + ". அழிக்க \"forget " + topic + "\" என்று சொல்லுங்கள்.",
                "About " + t + " I keep " + n + (n == 1 ? " thing: " : " things: ") + String.join("; ", ex) + (more.isEmpty() ? "" : "; and " + more + " more")
                        + ". Say \"forget " + topic + "\" to delete " + (n == 1 ? "it." : "them.")));
    }

    /** Reads back what would go and deletes it only on a clear yes. */
    private void forgetFound(Conversation c, Context ctx, Map<DataStore, List<DataItem>> found, String what) {
        if (found.isEmpty()) {
            c.reply(c.t(what + " பற்றி நான் எதையும் வைத்திருக்கவில்லை, அதனால் அழிக்க எதுவும் இல்லை.",
                    "I don't keep anything about " + what + ", so there's nothing to forget."));
            return;
        }
        int n = DataReview.count(found);
        List<String> ex = examples(found, 3);
        String q = n == 1
                ? c.t("இதை மறக்கட்டுமா: " + ex.get(0) + "?", "Shall I forget this: " + ex.get(0) + "?")
                : c.t(what + " பற்றி " + n + " விஷயங்கள் உள்ளன (" + counts(found, true) + "), உதாரணம் " + String.join("; ", ex) + ". எல்லாவற்றையும் மறக்கட்டுமா?",
                        "About " + what + " I keep " + n + " things (" + counts(found, false) + "), like " + String.join("; ", ex) + ". Shall I forget all " + n + "?");
        confirm(c, q, () -> {
            int gone = DataReview.forget(ctx, found);
            c.reply(c.t("சரி, " + gone + " விஷயங்களை மறந்துவிட்டேன்.", "Done. I've forgotten " + gone + (gone == 1 ? " thing." : " things.")));
        });
    }

    private void range(Conversation c, Context ctx, String words) {
        ZoneId zone = ZoneId.systemDefault();
        TimeRange r = TimeRange.parse(words, JarvisClock.today(zone), zone);
        if (r == null) {
            c.reply(c.t("எந்தக் காலம் என்று புரியவில்லை. உதாரணமாக \"forget everything from last week\" என்று சொல்லுங்கள்.",
                    "I didn't get which days. Say, for example, \"forget everything from last week\"."));
            return;
        }
        Map<DataStore, List<DataItem>> found = DataReview.between(ctx, r.from, r.to);
        if (found.isEmpty()) {
            c.reply(c.t(r.said + " நான் எதையும் வைக்கவில்லை. குறிப்புகள், நினைவூட்டல்கள், அமைப்புகளுக்குத் தேதி இல்லை; அவற்றை \"forget\" என்று பெயர் சொல்லி அழிக்கலாம்.",
                    "I didn't keep anything from " + r.said + ". Notes, reminders and settings have no date; say \"forget\" and their name to delete them."));
            return;
        }
        int n = DataReview.count(found);
        confirm(c, c.t(r.said + " வைத்தவை " + n + ": " + counts(found, true) + ". இவை அனைத்தையும் அழிக்கட்டுமா?",
                "From " + r.said + " I kept " + n + (n == 1 ? " thing: " : " things: ") + counts(found, false) + ". Shall I delete " + (n == 1 ? "it?" : "all of them?")), () -> {
            int gone = DataReview.forget(ctx, found);
            c.reply(c.t("சரி, " + r.said + " வைத்த " + gone + " விஷயங்களை அழித்துவிட்டேன்.", "Done. I've deleted " + gone + (gone == 1 ? " thing" : " things") + " from " + r.said + "."));
        });
    }

    private void everything(Conversation c, Context ctx) {
        Map<DataStore, List<DataItem>> all = DataReview.everything(ctx);
        if (all.isEmpty()) {
            c.reply(c.t("உங்களைப் பற்றி நான் எதையும் வைத்திருக்கவில்லை.", "I don't keep anything about you, so there's nothing to delete."));
            return;
        }
        int n = DataReview.count(all);
        confirm(c, c.t("இது நான் உங்களைப் பற்றி வைத்திருக்கும் எல்லாவற்றையும் அழிக்கும்: " + counts(all, true) + ". எல்லாவற்றையும் அழிக்கட்டுமா?",
                "That deletes everything I keep about you: " + counts(all, false) + ". Shall I delete all of it?"), () ->
                confirm(c, c.t("உறுதியாகவா? இதைத் திரும்பப் பெற முடியாது. ஆம் என்றால் அழிக்கிறேன்.", "Are you sure? This can't be undone. Say yes to delete all " + n + " things."), () -> {
                    int gone = DataReview.forgetEverything(ctx);
                    c.reply(c.t("சரி, எல்லாவற்றையும் அழித்துவிட்டேன் (" + gone + ").", "Done. I've deleted everything I kept about you (" + gone + (gone == 1 ? " thing)." : " things).")));
                }));
    }

    private static final long TEACH_WINDOW_MS = 15 * 60_000L;

    private void misses(Conversation c, Context ctx) {
        long now = now();
        List<MissLog.Miss> week = MissLog.since(ctx, now - 7L * 86_400_000L, now);
        if (week.isEmpty()) {
            c.reply(c.t("இந்த வாரம் புரியாமல் போனது எதுவும் இல்லை.", "This week there's nothing I didn't understand."));
            return;
        }
        List<String> ex = new ArrayList<>();
        for (int k = week.size() - 1; k >= 0 && ex.size() < 3; k--) ex.add("\"" + week.get(k).text + "\"");
        c.ask(c.t("இந்த வாரம் " + week.size() + " விஷயங்கள் புரியவில்லை, சமீபத்தியவை: " + String.join("; ", ex) + ". ஒவ்வொன்றாகக் கற்றுக்கொடுக்கிறீர்களா?",
                "This week I didn't understand " + week.size() + (week.size() == 1 ? " thing" : " things") + ". The latest: " + String.join("; ", ex)
                        + ". Do you want to teach me, one by one?"), reply -> {
            if (c.isYes(reply)) {
                teachNext(c, ctx, week, week.size() - 1, 0);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    /** Walks the misses newest first: "what should X do?" -> the command, "skip", or "stop". At most 5 in one go. */
    private void teachNext(Conversation c, Context ctx, List<MissLog.Miss> list, int index, int done) {
        if (index < 0 || done >= 5) {
            c.reply(c.t("அவ்வளவுதான். நன்றி!", "That's all for now. Thanks!"));
            return;
        }
        MissLog.Miss m = list.get(index);
        c.ask(c.t("\"" + m.text + "\" என்றால் நான் என்ன செய்ய வேண்டும்? கட்டளையைச் சொல்லுங்கள், அல்லது \"skip\" / \"stop\".",
                "When you said \"" + m.text + "\", what should I do? Say the command, or \"skip\" or \"stop\"."), reply -> {
            String r = reply.toLowerCase(Locale.ROOT).trim();
            if (r.matches("(?:stop|that's all|thats all|enough|done|cancel|no more)")) {
                c.reply(c.t("சரி, நிறுத்துகிறேன்.", "Okay, stopping here."));
                return true;
            }
            if (!r.matches("(?:skip|next|skip it|pass|no|don't know|dont know|leave it)")) taught(c, ctx, m.text, reply, false);
            teachNext(c, ctx, list, index - 1, done + 1);
            return true;
        });
    }

    private static boolean taught(Conversation c, Context ctx, String phrase, String command, boolean speak) {
        boolean ok = UnderstandData.teach(ctx, phrase, command);
        if (ok) lastTaught = new String[] {phrase, command};
        if (speak) {
            c.reply(ok ? c.t("புரிந்தது. இனி \"" + phrase + "\" என்றால் \"" + command + "\".", "Got it. From now on \"" + phrase + "\" means \"" + command + "\".")
                    : c.t("மன்னிக்கவும், அதைக் கற்றுக்கொள்ள முடியவில்லை.", "Sorry, I couldn't learn that one."));
        }
        return ok;
    }

    /** The last "teach this" pair (phrase, command), for "add this to the test list" right after. */
    private static volatile String[] lastTaught;

    private void teach(Conversation c, Context ctx) {
        MissLog.Miss m = MissLog.last(ctx, now(), TEACH_WINDOW_MS);
        if (m == null) {
            c.reply(c.t("சமீபத்தில் புரியாமல் போனது எதுவும் இல்லை. \"what did you not understand\" என்று கேளுங்கள்.",
                    "Nothing was missed just now. Ask \"what did you not understand\" to see the list."));
            return;
        }
        c.ask(c.t("\"" + m.text + "\" என்றால் நான் என்ன செய்ய வேண்டும்? கட்டளையைச் சொல்லுங்கள்.",
                "When you say \"" + m.text + "\", what should I do? Say the command, like \"call Ravi\"."), reply -> {
            String r = reply.toLowerCase(Locale.ROOT).trim();
            if (c.isNo(reply) || r.matches("(?:never mind|nevermind|forget it|leave it)")) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            taught(c, ctx, m.text, reply, true);
            return true;
        });
    }

    private void addTest(Conversation c, Context ctx) {
        String phrase = null, expected = "";
        String[] t = lastTaught;
        MissLog.Miss m = MissLog.last(ctx, now(), TEACH_WINDOW_MS);
        if (t != null && (m == null || m.text.equals(t[0]))) {
            phrase = t[0];
            expected = t[1];
        } else if (m != null) {
            phrase = m.text;
        }
        if (phrase == null) {
            c.reply(c.t("எதைச் சேர்க்க வேண்டும் என்று தெரியவில்லை. நான் ஒன்றைப் புரியாமல் போன உடனே சொல்லுங்கள்.",
                    "I don't know which phrase you mean. Say it right after I miss something."));
            return;
        }
        String preview = ReplayCorpus.preview(phrase);
        if (preview == null) {
            c.reply(c.t("அது தனிப்பட்டதாகத் தெரிகிறது, அதனால் சேமிக்கமாட்டேன்.", "That looks private, so I won't keep it."));
            return;
        }
        final String p = phrase, e = expected;
        confirm(c, c.t("எண்களையும் பெயர்களையும் மறைத்து இப்படிச் சேமிப்பேன்: \"" + preview + "\". சோதனைப் பட்டியலில் சேர்க்கட்டுமா?",
                "I'll keep it with numbers and names hidden, as: \"" + preview + "\". Add it to the test list?"), () -> {
            String kept = ReplayCorpus.addConfirmed(ctx, p, e, now());
            int n = ReplayCorpus.list(ctx).size();
            c.reply(kept == null ? c.t("அதைச் சேமிக்க முடியவில்லை.", "I couldn't keep that one.")
                    : c.t("சேர்த்துவிட்டேன். சோதனைப் பட்டியலில் " + n + " சொற்றொடர்கள் உள்ளன.", "Added. The test list has " + n + (n == 1 ? " phrase." : " phrases.")));
        }, c.t("சரி, சேர்க்கவில்லை.", "Okay, I didn't add it."));
    }

    private void wipe(Conversation c, Context ctx, boolean corpus) {
        int n = corpus ? ReplayCorpus.list(ctx).size() : MissLog.list(ctx, now()).size();
        if (n == 0) {
            c.reply(corpus ? c.t("சோதனைப் பட்டியல் ஏற்கனவே காலியாக உள்ளது.", "The test list is already empty.")
                    : c.t("புரியாமல் போனவை பட்டியல் ஏற்கனவே காலியாக உள்ளது.", "The misses list is already empty."));
            return;
        }
        String what = corpus ? c.t("சோதனைப் பட்டியலில் உள்ள", "the test list") : c.t("புரியாமல் போனவை பட்டியலில் உள்ள", "the misses list");
        confirm(c, c.t(what + " " + n + " சொற்றொடர்களையும் அழிக்கட்டுமா?", "Shall I delete all " + n + (n == 1 ? " phrase" : " phrases") + " in " + what + "?"), () -> {
            if (corpus) ReplayCorpus.wipe(ctx);
            else MissLog.wipe(ctx);
            c.reply(c.t("சரி, அழித்துவிட்டேன்.", "Done. It's wiped."));
        });
    }

    private void testCount(Conversation c, Context ctx) {
        int n = ReplayCorpus.list(ctx).size();
        c.reply(n == 0 ? c.t("சோதனைப் பட்டியல் காலியாக உள்ளது. நான் ஒன்றைப் புரியாமல் போனால் \"add this to the test list\" என்று சொல்லுங்கள்.",
                "The test list is empty. When I miss something, say \"add this to the test list\".")
                : c.t("சோதனைப் பட்டியலில் " + n + " சொற்றொடர்கள் உள்ளன.", "The test list has " + n + (n == 1 ? " phrase." : " phrases.")));
    }

    /** Asks; runs {@code yes} only on a clear yes. "No" keeps everything; anything else runs as a new command. */
    private static void confirm(Conversation c, String question, Runnable yes) {
        confirm(c, question, yes, c.t("சரி, எதையும் அழிக்கவில்லை.", "Okay, nothing was deleted."));
    }

    private static void confirm(Conversation c, String question, Runnable yes, String onNo) {
        c.ask(question, reply -> {
            if (c.isYes(reply) && !c.isNo(reply)) {
                yes.run();
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(onNo);
                return true;
            }
            return false;
        });
    }
}
