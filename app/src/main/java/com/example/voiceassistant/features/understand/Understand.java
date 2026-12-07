package com.example.voiceassistant.features.understand;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.invest.Symbols;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.ConversationState;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understanding the same request asked in different ways. The router calls four things, each guarded so a failure means
 * today's behaviour:
 * <ul>
 * <li>{@link #prepare}: before dispatch, rewrites an unusual phrasing into the words the parsers expect (only when the
 * sentence as spoken was not already understood), using the normaliser and what the user taught;</li>
 * <li>{@link #fallback}: after the last feature and built-in, before the web search: a slot-aware match against the known
 * commands; a close read-only match runs, anything else is only offered as "Did you mean ...?";</li>
 * <li>{@link #correction}: "no, I meant ..." teaches the phrase;</li>
 * <li>{@link #followUp} and {@link #replyFollowUp}: "and Infosys?", "say it shorter", "explain in detail".</li>
 * </ul>
 */
public final class Understand {
    private static final String TAG = "Understand";

    private Understand() {}

    private static void info(String message) {
        try {
            Log.i(TAG, message);
        } catch (RuntimeException e) {
            // not on a device (unit tests)
        }
    }

    /** Batch 12 (NEEDS-guard 5): the user's words in a log line go through the Redactor (release: a word count only). */
    private static String r(String words) {
        return com.example.voiceassistant.utils.Redactor.text(words);
    }

    private static void error(String message, Throwable t) {
        try {
            Log.e(TAG, message, t);
        } catch (RuntimeException e) {
            // not on a device (unit tests)
        }
    }

    // ------------------------------------------------------------------ state

    private static volatile Learned learned;
    private static final Followups FOLLOWUPS = new Followups();
    private static volatile boolean busy;
    private static volatile String lastPhrase;
    private static volatile long lastPhraseAt;
    private static final long CORRECTION_WINDOW_MS = 3 * 60_000L;

    private static Learned learned(Context ctx) {
        Learned l = learned;
        if (l == null && ctx == null) {
            // Unit tests: no device store, phrases are kept in memory only.
            l = new Learned(null);
            learned = l;
        }
        if (l == null) {
            final JsonStore store = JsonStore.of(ctx, "understand");
            l = new Learned(new Learned.Backing() {
                @Override
                public String read() {
                    return store.string("learned", "");
                }

                @Override
                public void write(String json) {
                    store.put("learned", json);
                }
            });
            learned = l;
        }
        return l;
    }

    /** Whether guessing is on (default yes; "stop guessing what I mean" turns it off). */
    static boolean enabled(Context ctx) {
        return ctx == null || JsonStore.of(ctx, "understand").flag("guess", true);
    }

    static void setEnabled(Context ctx, boolean on) {
        if (ctx != null) JsonStore.of(ctx, "understand").put("guess", on);
    }

    static Learned learnedFor(Context ctx) {
        return learned(ctx);
    }

    /** Test hook: forget the cached store so the next call builds a fresh one. */
    static void resetForTests() {
        learned = null;
        lastPhrase = null;
        FOLLOWUPS.forget();
    }

    /** The sentence as the router sees it (normalised and cleaned), so the registry can be asked about a command text. */
    static String asRouted(String command) {
        return QueryRewriter.clean(TextMatcher.normalize(command.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", "."));
    }

    // ------------------------------------------------------------------ 1. before dispatch

    /**
     * The words to route instead of {@code c}, or {@code c} itself. Nothing changes when a feature or one of the router's
     * built-in commands already understands the sentence as spoken, so what worked yesterday works today.
     *
     * @param builtInHandles true when the router's built-ins take the sentence (the router passes {@code s -> !routesToWeb(s)})
     */
    public static String prepare(Context ctx, String c, Predicate<String> builtInHandles) {
        try {
            if (c == null || c.isEmpty()) return c;
            if (FeatureRegistry.matchesAny(c)) return c;
            // The router's own built-in commands (call, message, alarm ...) already understand it: leave it alone.
            if (builtInHandles != null && builtInHandles.test(c)) return c;
            String taught = learned(ctx).apply(c);
            if (taught != null && !taught.equals(c)) {
                info( "Taught \"" + r(c) + "\" as \"" + r(taught) + "\"");
                return taught;
            }
            String n = Normaliser.normalise(c);
            if (!n.equals(c)) {
                info( "Normalised \"" + r(c) + "\" to \"" + r(n) + "\"");
                return n;
            }
            String e = Normaliser.expandContractions(c);
            if (!e.equals(c) && FeatureRegistry.matchesAny(e)) return e;
            return c;
        } catch (RuntimeException ex) {
            error( "prepare failed", ex);
            return c;
        }
    }

    // ------------------------------------------------------------------ 2. the fallback before the web search

    enum Kind { RUN, ASK, NONE }

    static final class Decision {
        final Kind kind;
        final String command;
        final double score;
        final IntentMatcher.Match match;

        Decision(Kind kind, String command, double score) {
            this(kind, command, score, null);
        }

        Decision(Kind kind, String command, double score, IntentMatcher.Match match) {
            this.kind = kind;
            this.command = command;
            this.score = score;
            this.match = match;
        }
    }

    /** Pure-ish decision (needs the registry): what to do with a sentence nothing else handled. */
    static Decision decide(String sentence) {
        if (sentence == null) return new Decision(Kind.NONE, null, 0);
        String routed = sentence.trim();
        int words = routed.isEmpty() ? 0 : routed.split("\\s+").length;
        if (words < 2 || words > 24) return new Decision(Kind.NONE, null, 0);
        List<IntentMatcher.Match> all = IntentMatcher.match(routed, null, Understand::knownCompany);
        List<IntentMatcher.Match> usable = new ArrayList<>();
        for (IntentMatcher.Match m : all) {
            if (m.score < IntentMatcher.ASK - 0.15) break;
            // Only ever offer a command the app would really take.
            if (m.template.builtin || FeatureRegistry.matchesAny(asRouted(m.command))) usable.add(m);
            if (usable.size() == 2) break;
        }
        if (usable.isEmpty()) return new Decision(Kind.NONE, null, 0);
        IntentMatcher.Match top = usable.get(0);
        double second = 0;
        for (int i = 1; i < usable.size(); i++) if (!usable.get(i).command.equals(top.command)) second = usable.get(i).score;
        double margin = top.score - second;
        String command = top.command.toLowerCase(Locale.ROOT);
        if (top.score >= IntentMatcher.RUN && top.template.safe && margin >= 0.06) return new Decision(Kind.RUN, command, top.score, top);
        if (top.score >= IntentMatcher.ASK && margin >= 0.03) return new Decision(Kind.ASK, command, top.score, top);
        return new Decision(Kind.NONE, null, top.score);
    }

    private static boolean knownCompany(String spoken) {
        try {
            return Symbols.known(spoken) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Last stop before the web search. Returns true when it took over (ran a command or asked "Did you mean ...?").
     *
     * @param rerun routes a command text as if it had been spoken (the router's own route)
     * @param web   what to do when the user says no: the web search the sentence would have got
     */
    public static boolean fallback(Conversation conv, String c, Consumer<String> rerun, Runnable web) {
        if (busy) return false;
        try {
            Context ctx = conv.context();
            if (!enabled(ctx)) return false;
            Decision d = decide(c);
            lastPhrase = c;
            lastPhraseAt = System.currentTimeMillis();
            boolean confirmSmart = com.example.voiceassistant.utils.ConfigManager.isConfirmSmartMatch(ctx);
            if (d.kind == Kind.NONE) {
                SmartWordAnalyzer.Analysis smart = SmartWordAnalyzer.analyze(c);
                if (smart == null) return false;
                if (!confirmSmart) {
                    info("Smart-matched \"" + r(c) + "\" -> \"" + r(smart.displayCommand()) + "\" (auto)");
                    guessed(() -> runCommands(conv, smart.commands, rerun));
                    return true;
                }
                return askConfirmation(conv, ctx, c, smart.displayCommand(), () -> {
                    if (smart.commands.size() == 1) learned(ctx).learn(c, smart.commands.get(0));
                    guessed(() -> runCommands(conv, smart.commands, rerun));
                }, rerun, web);
            }
            if ((d.kind == Kind.RUN && ctx == null) || !confirmSmart) {
                info("Understood \"" + r(c) + "\" as \"" + r(d.command) + "\" (" + d.score + ")");
                guessed(() -> run(rerun, d.command));
                return true;
            }
            return askConfirmation(conv, ctx, c, d.command, () -> {
                learnConfirmed(ctx, c, d);
                guessed(() -> run(rerun, d.command));
            }, rerun, web);
        } catch (RuntimeException e) {
            error( "fallback failed", e);
            return false;
        }
    }

    private static boolean askConfirmation(Conversation conv, Context ctx, String phrase, String displayCommand,
                                           Runnable onConfirmed, Consumer<String> rerun, Runnable web) {
        com.example.voiceassistant.features.flight.Flight.claim("dym", com.example.voiceassistant.features.flight.FlightRecord.FALLBACK);
        com.example.voiceassistant.features.flight.Flight.didYouMeanAsked();
        conv.ask(conv.t("நீங்கள் சொன்னது: \"" + displayCommand + "\" தானா?", "Did you mean: " + displayCommand + "?"), reply -> {
            String fix = correctionIn(reply);
            if (fix != null) {
                com.example.voiceassistant.features.flight.Flight.didYouMeanAnswered(false);
                teach(ctx, phrase, fix);
                run(rerun, fix);
                return true;
            }
            if (conv.isYes(reply)) {
                com.example.voiceassistant.features.flight.Flight.didYouMeanAnswered(true);
                onConfirmed.run();
                return true;
            }
            // BUG-23: "no" to a guessed command is not a request to search for the first sentence; ask for it in other words.
            // Only a question-shaped sentence (general knowledge) or "search it" goes to the web.
            if (SEARCH_IT.matcher(reply.trim().toLowerCase(Locale.ROOT).replaceAll("[?.!,]+$", "")).matches()) {
                web.run();
                return true;
            }
            if (conv.isNo(reply)) {
                com.example.voiceassistant.features.flight.Flight.didYouMeanAnswered(false);
                if (QUESTION_SHAPED.matcher(phrase).find()) web.run();
                else conv.say(conv.t("சரி. வேறு வார்த்தைகளில் மீண்டும் சொல்லுங்கள்.", "Okay. Tell me again in other words."), true, null);
                return true;
            }
            return false;
        }, didYouMeanClaim());
        return true;
    }

    /**
     * P28: a guessed command is re-routed as a {@link ConversationState.Source#DID_YOU_MEAN} answer. It can still ask its own
     * question, but it never acts on a standing permit: a guessed send, call or delete needs its own fresh spoken yes even when
     * smart-match confirmation and action confirmation are switched off.
     */
    private static void guessed(Runnable route) {
        ConversationState.get().withSource(ConversationState.Source.DID_YOU_MEAN, route);
    }

    private static void runCommands(Conversation conv, List<String> commands, Consumer<String> rerun) {
        for (String cmd : commands) {
            run(rerun, cmd);
            if (conv.hasPendingQuestion()) break;
        }
    }

    /**
     * Batch 12 (decision 5): "Did you mean ...?" owns the next words for 20 s. A yes, a no, "no I meant ..." and "search it" are its
     * answers; anything else is a new request and ends it. A yes here only re-routes the guessed command (source DID_YOU_MEAN): it can
     * ask its own question but it is never the yes to a send or a call (decision 6).
     */
    public static com.example.voiceassistant.utils.ConversationState.Spec didYouMeanClaim() {
        return com.example.voiceassistant.utils.ConversationState.Spec.yesNo("understand.didyoumean")
                .leaves(w -> correctionIn(w) == null
                        && !SEARCH_IT.matcher(w.trim().toLowerCase(Locale.ROOT).replaceAll("[?.!,]+$", "")).matches());
    }

    private static final Pattern SEARCH_IT = Pattern.compile("^(?:no )?(?:please )?(?:just )?(?:search|google)(?: for)?(?: it| that| this)?(?: please)?$|^look (?:it|that) up$");
    public static final Pattern QUESTION_SHAPED = Pattern.compile("^(?:what|what's|whats|who|who's|why|how|when|where|which|is|are|was|were|can|could|does|do|did|explain|tell me about)\\b");

    private static void run(Consumer<String> rerun, String command) {
        busy = true;
        try {
            rerun.accept(command);
        } finally {
            busy = false;
        }
    }

    // ------------------------------------------------------------------ 3. "no, I meant ..."

    private static final Pattern MEANT = Pattern.compile(
            "^(?:no|nope|nah|not that|wrong)?[ ,]*(?:what )?(?:i meant|i mean|i was asking for|i was asking|i said|actually)[ ,]+(?:was )?(.+)$");

    /** What the user says they meant ("no i meant call ravi" -> "call ravi"), or null. */
    static String correctionIn(String sentence) {
        if (sentence == null) return null;
        Matcher m = MEANT.matcher(sentence.trim().toLowerCase(Locale.ROOT).replaceAll("[?.!,]+$", ""));
        if (!m.matches()) return null;
        String x = m.group(1).trim();
        return x.split("\\s+").length >= 1 && !x.isEmpty() ? x : null;
    }

    /**
     * Top of route(): "no, I meant X" right after a request Jarvis misread. Learns last phrase -> X and returns X to route
     * instead; null when this is not a correction.
     */
    public static String correction(Conversation conv, String c) {
        try {
            String fix = correctionIn(c);
            String phrase = lastPhrase;
            if (fix == null || phrase == null || System.currentTimeMillis() - lastPhraseAt > CORRECTION_WINDOW_MS) return null;
            teach(conv.context(), phrase, fix);
            lastPhrase = null;
            return fix;
        } catch (RuntimeException e) {
            error( "correction failed", e);
            return null;
        }
    }

    /** What the user said they meant is taken as given (they chose the words), within reason. */
    private static void teach(Context ctx, String phrase, String command) {
        String routed = asRouted(command);
        if (routed.isEmpty() || routed.split("\\s+").length > 16) return;
        if (learned(ctx).learn(phrase, routed)) info("Learned \"" + r(phrase) + "\" = \"" + r(routed) + "\"");
    }

    /** A confirmed "Did you mean": the phrase as said, and the same phrasing with its open parts so other names and numbers work too. */
    private static void learnConfirmed(Context ctx, String phrase, Decision d) {
        Learned l = learned(ctx);
        l.learn(phrase, d.command);
        if (d.match == null) return;
        String pattern = " " + phrase + " ";
        for (Map.Entry<String, String> v : d.match.values.entrySet()) {
            String needle = " " + v.getValue() + " ";
            int at = pattern.indexOf(needle);
            if (at < 0) return;
            pattern = pattern.substring(0, at) + " {" + v.getKey() + "} " + pattern.substring(at + needle.length());
        }
        l.learnPattern(pattern.trim(), d.match.template.canonical.toLowerCase(Locale.ROOT));
    }

    // ------------------------------------------------------------------ 4. follow-ups

    /** Call with each routed request, after it was understood, so "and Infosys?" knows what "and" refers to. */
    public static void remember(String c) {
        try {
            FOLLOWUPS.remember(c, System.currentTimeMillis());
        } catch (RuntimeException e) {
            error( "remember failed", e);
        }
    }

    /** Batch 12 (decision 5): the "and Infosys?" frame ends on stop, lock and app switch, not only after 3 minutes. */
    public static void forgetFollowUp() {
        try {
            FOLLOWUPS.forget();
        } catch (RuntimeException e) {
            error( "forget failed", e);
        }
    }

    /** "and Infosys?" -> "infosys share price" after a stock question; null when this is not a follow-up. */
    public static String followUp(String c) {
        try {
            return FOLLOWUPS.resolve(c, System.currentTimeMillis());
        } catch (RuntimeException e) {
            error( "followUp failed", e);
            return null;
        }
    }

    private static final Pattern SHORTER = Pattern.compile("^(?:say |tell me |give me )?(?:it |that )?(?:shorter|short|briefly|in short|in brief|in a few words|more briefly|make it short|keep it short|just the gist|too long)(?: please)?$"
            + "|^(?:can you )?(?:shorten|summari[sz]e) (?:it|that)$|^(?:say|tell me) (?:it|that) (?:in short|briefly|shorter)$");
    private static final Pattern DETAIL = Pattern.compile("^(?:explain|elaborate|tell me|say|give me)(?: it| that| this)?(?: more)?(?: in detail| in more detail| fully| everything| more)$"
            + "|^(?:in detail|in more detail|more details?|full details?|tell me more|explain more|explain in detail|explain it in detail|elaborate|more about that|details please)$"
            + "|^(?:tell me |say |give me |read )?(?:the rest|the rest of it|all of it)(?: please)?$");

    /**
     * "say it shorter" / "explain in detail" about the last reply. Handles it (and returns true) only when there is a last
     * reply to work on; the detail view goes to the card window when the cards feature is installed.
     */
    public static boolean replyFollowUp(Conversation conv, String c, String lastReply) {
        try {
            if (c == null || lastReply == null || lastReply.trim().isEmpty()) return false;
            // "show me the details" and the like belong to the pop-up cards feature; whatever a feature takes stays with it.
            if (FeatureRegistry.matchesAny(c)) return false;
            String s = c.trim().replaceAll("[?.!,]+$", "");
            if (SHORTER.matcher(s).matches()) {
                conv.reply(com.example.voiceassistant.utils.ReplyPost.shorter(lastReply)); // decision 22: caveats kept
                return true;
            }
            if (DETAIL.matcher(s).matches()) {
                // decision 22: the whole of a reply the budget cut
                String full = com.example.voiceassistant.utils.ReplyPost.expand(lastReply);
                if (showCard(conv.context(), full)) {
                    conv.reply(conv.t("விவரங்களைத் திரையில் காட்டுகிறேன்.", "I've put the details on your screen."));
                } else {
                    conv.reply(full);
                }
                return true;
            }
            return false;
        } catch (RuntimeException e) {
            error( "replyFollowUp failed", e);
            return false;
        }
    }

    /** The first sentence, or the first clause of a long one, at most about 140 characters. */
    static String shorten(String reply) {
        String r = reply.replaceAll("\\s+", " ").trim();
        Matcher m = Pattern.compile("^(.+?[.!?])(?:\\s|$)").matcher(r);
        String first = m.find() ? m.group(1) : r;
        if (first.length() > 140) {
            int cut = first.lastIndexOf(',', 140);
            first = cut > 40 ? first.substring(0, cut) + "." : first.substring(0, 137).trim() + "...";
        }
        return first;
    }

    private static boolean showCard(Context ctx, String text) {
        try {
            Class.forName("com.example.voiceassistant.features.cards.DetailCard")
                    .getMethod("showText", Context.class, String.class, String.class).invoke(null, ctx, "Details", text);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
