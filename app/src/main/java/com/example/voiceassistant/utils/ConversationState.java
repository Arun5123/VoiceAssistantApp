package com.example.voiceassistant.utils;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Batch 12, decisions 5 and 6: the one owner of the next utterance, and the spoken-yes rule for anything with an outside effect.
 * <p>
 * <b>One claim at a time</b> ({@link Claim}): the feature that asked a question (its {@link Spec#owner owner}), what kind of
 * answer it expects ({@link Kind}), when the question stops being an open question ({@link Claim#expiresAt}) and what to do when
 * it is cut off ({@link Spec#onInterrupt}). A feature declares the claim with {@link Conversation#ask(String, Conversation.Reply, Spec)}
 * (or {@link #prepare(Spec)} right before {@code ask}); a plain {@code ask} is a <i>legacy</i> claim that keeps the old behaviour.
 * <p>
 * <b>The router asks first</b> ({@link #decide}): an expired claim is dropped; a strong global command (stop, cancel, that's
 * enough, never mind, the time, the date, who are you) clears it and is routed normally; another feature's command clears it;
 * an offer ("hear more about X?") is dropped by anything that is not a yes or a no (topic change). Only what fits goes to the
 * owner. Claims are also cleared on screen lock, call start and app switch ({@link #clear(Reason)}). The safety pre-router runs
 * before all of this (SpeechProcessor.safetyFirst): a claim can never hold back a safety phrase.
 * <p>
 * <b>Spoken yes</b> ({@link #permit(String)}): an action with an outside effect (send SMS / WhatsApp / email, place a call,
 * auto-reply, share, add to cart, UPI) runs only from a {@link Permit} handed out while a live, unexpired {@link Spec#confirm
 * confirm} claim of that owner is being given an utterance that is a fresh yes, said by the user just now ({@link Source#LIVE}).
 * Never from a replayed, queued, unlock-resumed, Did-you-mean-accepted or taught utterance, never after the claim expired;
 * "stop", lock, a call and expiry revoke every outstanding permit ({@link #disarm}).
 * <p>
 * Pure Java (no Android): the router, the flows and the JVM tests share it. One instance: {@link #get()}. Main thread only:
 * since batch 15 (meeting 2026-12-02, action 7) that is checked where it matters most. A permit asked for, or used, off the
 * main thread is refused with a loud log line instead of acting ({@link #onMainThread()}); a delivery off the main thread
 * is logged. Plain JVM tests have no Android looper and count as the main thread.
 */
public final class ConversationState {

    /** What the owner expects as the next utterance. */
    public enum Kind { YES_NO, FREE_TEXT, CHOICE, NONE }

    /** Where an utterance came from. Only LIVE can say yes to an outside effect. */
    public enum Source { LIVE, REPLAYED, QUEUED, UNLOCK_RESUMED, DID_YOU_MEAN, TAUGHT }

    /** Why a claim ended. */
    public enum Reason { ANSWERED, REPLACED, GLOBAL_EXIT, OTHER_COMMAND, EXPIRED, TOPIC_CHANGE, LOCK, CALL, APP_SWITCH, ENDED, SAFETY, SECRET }

    /** The router's verdict for the next utterance. */
    public enum Gate {
        /** No (ported) claim: route as before (a legacy question still gets the words first). */
        NONE,
        /** Give it to the owner. */
        OWNER,
        /** The claim was cleared (global command, another feature's command, topic change): route it normally. */
        RELEASE,
        /** The words call the flow off ("stop", "cancel", "that's enough"); the claim is cleared. Say {@link #stopLine} if set, else route. */
        STOP,
        /** The claim had expired; it is cleared. A bare yes/no to it gets {@link #expiredLine}, anything else routes normally. */
        EXPIRED
    }

    // ------------------------------------------------------------------ the claim

    /** How a feature claims the next utterance. Immutable once passed to ask. */
    public static final class Spec {
        public final String owner;
        public final Kind kind;
        long ttlMs;
        boolean outsideEffect;
        boolean offer;
        Predicate<String> leaves;
        Predicate<String> answers;
        Line stopLine;
        java.util.function.Consumer<Reason> onInterrupt;

        private Spec(String owner, Kind kind, long ttlMs) {
            this.owner = owner == null ? "unknown" : owner;
            this.kind = kind;
            this.ttlMs = ttlMs;
        }

        /** "Would you like to hear more about X?": yes/no only, about 30 s, any other words end it (topic change). */
        public static Spec offer(String owner) {
            Spec s = new Spec(owner, Kind.YES_NO, OFFER_MS);
            s.offer = true;
            return s;
        }

        /** A yes/no question with no outside effect ("Did you mean ...?"): about 20 s. */
        public static Spec yesNo(String owner) {
            return new Spec(owner, Kind.YES_NO, YES_NO_MS);
        }

        /** The question right before an outside effect ("Send Amma: ... Say yes to send."): yes/no, 20 s, permits on a fresh yes only. */
        public static Spec confirm(String owner) {
            Spec s = new Spec(owner, Kind.YES_NO, YES_NO_MS);
            s.outsideEffect = true;
            return s;
        }

        /** Free words (chat, a riddle guess, dictation). */
        public static Spec freeText(String owner, long ttlMs) {
            return new Spec(owner, Kind.FREE_TEXT, ttlMs);
        }

        /** One of a few choices (a quiz option, "which Ravi?"). */
        public static Spec choice(String owner, long ttlMs) {
            return new Spec(owner, Kind.CHOICE, ttlMs);
        }

        public Spec ttl(long ms) { this.ttlMs = ms; return this; }

        /** Words that are NOT for this owner (a command for someone else): the gate releases them. Default: the router's own test. */
        public Spec leaves(Predicate<String> p) { this.leaves = p; return this; }

        /** Words that ARE an answer even though they look like a global command (rare: a quiz answer "stop"). */
        public Spec answers(Predicate<String> p) { this.answers = p; return this; }

        /** Said when the user calls the flow off ("stop" in the quiz: the score). */
        public Spec onStop(String tamil, String english) { this.stopLine = new Line(tamil, english); return this; }

        public Spec onStop(Line line) { this.stopLine = line; return this; }

        public Spec onInterrupt(java.util.function.Consumer<Reason> r) { this.onInterrupt = r; return this; }

        /** An action with an outside effect follows a yes (only {@link #confirm} sets this). */
        public boolean outsideEffect() { return outsideEffect; }

        public boolean isOffer() { return offer; }

        public long ttlMs() { return ttlMs; }
    }

    /** A line in both languages. */
    public static final class Line {
        public final String tamil, english;

        public Line(String tamil, String english) {
            this.tamil = tamil;
            this.english = english;
        }

        public String in(boolean tamil) { return tamil ? this.tamil : english; }
    }

    /** The open question: who owns the next utterance, until when. */
    public static final class Claim {
        public final Spec spec;
        public final Object handler;
        public final String question;
        public final long openedAt;
        long expiresAt;
        /** No Spec was given (an unported ask): the gate leaves it to the old code. */
        public final boolean legacy;
        final long serial;

        Claim(Spec spec, Object handler, String question, long now, boolean legacy, long serial) {
            this.spec = spec;
            this.handler = handler;
            this.question = question;
            this.openedAt = now;
            this.expiresAt = now + spec.ttlMs;
            this.legacy = legacy;
            this.serial = serial;
        }

        public String owner() { return spec.owner; }

        public Kind kind() { return spec.kind; }

        public long expiresAt() { return expiresAt; }

        boolean expired(long now) { return !legacy && now > expiresAt; }
    }

    /** Defaults from decision 5. */
    public static final long YES_NO_MS = 20_000L;
    public static final long OFFER_MS = 30_000L;
    public static final long CHAT_MS = 3 * 60_000L;
    public static final long GAME_MS = 2 * 60_000L;
    /** An unported question: no expiry of its own (the old behaviour), but never longer than this. */
    static final long LEGACY_MS = 10 * 60_000L;
    /** A permit must be used soon after the yes (the "Calling Ravi" line is spoken first). */
    static final long PERMIT_MS = 30_000L;

    private static final ConversationState INSTANCE = new ConversationState();

    public static ConversationState get() { return INSTANCE; }

    private LongSupplier clock = System::currentTimeMillis;
    private Spec prepared;
    private Claim active;
    private long serials;
    private Reason lastClear;
    private String lastClearedOwner;
    /** Per-modal runtime flags (decision 5 mitigation): false sends that owner's claims down the old path. */
    private final Map<String, Boolean> ported = new HashMap<>();

    // the delivery in progress (the router handing an utterance to a claim's handler)
    private Claim delivering;
    private String deliveredWords;
    private Source deliveredSource;
    private long deliveredAt;
    private Source source = Source.LIVE;
    private long permitEpoch;
    private final java.util.List<String> log = new java.util.ArrayList<>();
    /** "Is this the main thread?" (the Android looper check by default; tests may swap it). */
    private java.util.function.BooleanSupplier mainThread = ConversationState::androidMainThread;
    /** Set once the Android looper turned out to be missing (a plain JVM test): every thread counts as main from then on. */
    private static volatile boolean noLooper;

    ConversationState() {}

    /** A fresh state with its own clock, for tests. */
    public static ConversationState forTests(LongSupplier clock) {
        ConversationState s = new ConversationState();
        s.clock = clock;
        return s;
    }

    /** Tests only: the shared instance's clock (null = the real clock) and a clean slate. */
    public void resetForTests(LongSupplier clock) {
        this.clock = clock == null ? System::currentTimeMillis : clock;
        prepared = null;
        active = null;
        delivering = null;
        source = Source.LIVE;
        ported.clear();
        log.clear();
        permitEpoch++;
        mainThread = ConversationState::androidMainThread;
    }

    long now() { return clock.getAsLong(); }

    // ------------------------------------------------------------------ the main-thread contract

    /** Tests only: what counts as the main thread (null = the Android looper check). */
    public void setMainThreadCheckForTests(java.util.function.BooleanSupplier check) {
        this.mainThread = check == null ? ConversationState::androidMainThread : check;
    }

    /** True on the main thread (and in plain JVM tests, which have no Android looper). Never throws. */
    boolean onMainThread() {
        try {
            return mainThread.getAsBoolean();
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean androidMainThread() {
        if (noLooper) return true;
        try {
            android.os.Looper main = android.os.Looper.getMainLooper();
            return main == null || main.isCurrentThread();
        } catch (RuntimeException | LinkageError e) {
            // The JVM test stubs ("Method ... not mocked") or no Android at all: single-threaded tests, count as main.
            noLooper = true;
            return true;
        }
    }

    /** A broken main-thread contract: logged loudly (logcat tag ConversationState) and kept in the state log. */
    private void offMain(String what) {
        String line = "OFF MAIN THREAD (" + Thread.currentThread().getName() + "): " + what;
        note(line);
        try {
            android.util.Log.e("ConversationState", line, new IllegalStateException("ConversationState is main thread only"));
        } catch (RuntimeException | LinkageError ignored) {
            // no Android log in a plain JVM test
        }
    }

    // ------------------------------------------------------------------ flags

    /** The per-modal switch between the new path (default) and the old one. */
    public void setPorted(String owner, boolean on) { ported.put(owner, on); }

    public boolean isPorted(String owner) {
        Boolean b = ported.get(owner);
        return b == null || b;
    }

    // ------------------------------------------------------------------ opening and clearing

    /** The next {@code ask} is this claim. Called by {@link Conversation#ask(String, Conversation.Reply, Spec)}. */
    public void prepare(Spec spec) { prepared = spec; }

    /**
     * The asker (SpeechProcessor.askFor, a test rig) opened a question with this handler: it is the active claim now, replacing any
     * other. Uses the prepared Spec (when its modal is ported), else a legacy claim.
     */
    public Claim open(Object handler, String question) {
        Spec spec = prepared;
        prepared = null;
        boolean legacy = spec == null || !isPorted(spec.owner);
        if (spec == null) spec = new Spec("legacy", Kind.FREE_TEXT, LEGACY_MS);
        Claim old = active;
        active = new Claim(spec, handler, question, now(), legacy, ++serials);
        if (old != null && old.handler != handler && old.spec.onInterrupt != null && !old.spec.owner.equals(spec.owner)) {
            safely(old, Reason.REPLACED);
        }
        note("open " + spec.owner + (legacy ? " (legacy)" : "") + " " + spec.kind);
        return active;
    }

    /** The question has just been spoken: the expiry counts from now (a long read-back must not eat the answer time). */
    public void questionSpoken() {
        Claim c = active;
        if (c != null && !c.legacy) c.expiresAt = Math.max(c.expiresAt, now() + c.spec.ttlMs);
    }

    /** The open claim (null when none or when it just expired: then it is cleared with EXPIRED). */
    public Claim active() {
        Claim c = active;
        if (c != null && c.expired(now())) {
            clear(Reason.EXPIRED);
            return null;
        }
        return c;
    }

    /** The claim for this handler, or null when the handler is not the active claim's (the caller's own pending state moved on). */
    public Claim claimFor(Object handler) {
        Claim c = active;
        return c != null && handler != null && c.handler == handler ? c : null;
    }

    public boolean isOwnedBy(String owner) {
        Claim c = active;
        return c != null && !c.expired(now()) && c.spec.owner.equals(owner);
    }

    /** Ends the claim (lock, call start, app switch, a global command ...). Lock, call, stop and expiry also disarm sends. */
    public void clear(Reason why) {
        Claim c = active;
        active = null;
        prepared = null;
        lastClear = why;
        lastClearedOwner = c == null ? null : c.spec.owner;
        if (disarms(why)) disarm();
        if (c != null) {
            note("clear " + c.spec.owner + " " + why);
            if (c.spec.onInterrupt != null && why != Reason.ANSWERED) safely(c, why);
        }
    }

    /** Lock, call, app switch, stop, expiry, the safety band and a secret revoke every unused permit; an answer or an ending does not. */
    static boolean disarms(Reason why) {
        switch (why) {
            case GLOBAL_EXIT: case EXPIRED: case LOCK: case CALL: case APP_SWITCH: case SAFETY: case SECRET: case OTHER_COMMAND:
                return true;
            default:
                return false;
        }
    }

    /** The answer was taken: the claim is over unless the handler asked again (a new claim). */
    void answered(Claim c) {
        if (active == c) {
            active = null;
            lastClear = Reason.ANSWERED;
            lastClearedOwner = c.spec.owner;
        }
    }

    public Reason lastClear() { return lastClear; }

    public String lastClearedOwner() { return lastClearedOwner; }

    private static void safely(Claim c, Reason why) {
        try {
            c.spec.onInterrupt.accept(why);
        } catch (RuntimeException ignored) {
            // an owner's clean-up never breaks routing
        }
    }

    // ------------------------------------------------------------------ the gate

    /**
     * What to do with the next utterance (normalised English; {@code spoken} = as said, may be Tamil). Call before the pending
     * handler. {@code otherCommand}: the router's test for "this is a command for someone else" (a feature's anchored phrase or a
     * built-in), used when the owner gave no {@link Spec#leaves} of its own.
     */
    public Gate decide(String words, String spoken, Predicate<String> otherCommand) {
        Claim c = active;
        if (c == null) return Gate.NONE;
        // An unported modal keeps exactly the old behaviour (decision 5: one modal at a time, behind a flag).
        if (c.legacy) return Gate.NONE;
        String w = words == null ? "" : words;
        if (c.expired(now())) {
            clear(Reason.EXPIRED);
            return Gate.EXPIRED;
        }
        boolean answer = c.spec.answers != null && c.spec.answers.test(w);
        if (!answer && (isStop(w) || isStop(spoken))) {
            clear(Reason.GLOBAL_EXIT);
            return Gate.STOP;
        }
        if (!answer && (isGlobalQuery(w) || isGlobalQuery(spoken))) {
            clear(Reason.GLOBAL_EXIT);
            return Gate.RELEASE;
        }
        if (answer) return Gate.OWNER;
        if (c.spec.kind == Kind.YES_NO) {
            boolean yesNo = isYesOrNo(w) || isYesOrNo(spoken);
            if (c.spec.offer && !yesNo) {
                clear(Reason.TOPIC_CHANGE);
                return Gate.RELEASE;
            }
            if (yesNo) return Gate.OWNER;
        }
        Predicate<String> leaves = c.spec.leaves != null ? c.spec.leaves : otherCommand;
        boolean other;
        try {
            other = leaves != null && leaves.test(w);
        } catch (RuntimeException e) {
            other = false;
        }
        if (other) {
            clear(Reason.OTHER_COMMAND);
            return Gate.RELEASE;
        }
        return Gate.OWNER;
    }

    /** The same claim again (the router re-asks after "say that again" / "hold on" / a muddled answer). */
    public Claim reopen(Claim old, Object handler, String question) {
        if (old != null && !old.legacy) prepare(old.spec);
        return open(handler, question);
    }

    /** For {@link Gate#STOP}: the owner's own closing line, or null (the router says its usual goodbye). */
    public Line stopLine(Claim cleared) { return cleared == null ? null : cleared.spec.stopLine; }

    /** For {@link Gate#EXPIRED} when the words were a bare yes or no: say this instead of running them as a command. */
    public static Line expiredLine(boolean outsideEffect) {
        return outsideEffect
                ? new Line("அந்தக் கேள்விக்கான நேரம் முடிந்துவிட்டது, அதனால் எதையும் அனுப்பவில்லை. வேண்டுமென்றால் மீண்டும் சொல்லுங்கள்.",
                "That question timed out, so I didn't do it. Say it again if you still want it.")
                : new Line("அந்தக் கேள்விக்கான நேரம் முடிந்துவிட்டது. மீண்டும் கேளுங்கள்.",
                "That question has timed out. Ask me again if you like.");
    }

    // ------------------------------------------------------------------ delivery and the spoken-yes permit

    /** Where the utterance being routed now came from (the router sets it around replays; LIVE otherwise). */
    public Source source() { return source; }

    /** Runs {@code r} (a re-route) with the given source, then restores the previous one. */
    public void withSource(Source s, Runnable r) {
        Source before = source;
        source = s;
        try {
            r.run();
        } finally {
            source = before;
        }
    }

    /**
     * The router hands {@code words} to the claim's handler inside this bracket; returns what the handler returned.
     * Outside effects can be permitted only inside it.
     */
    public boolean deliver(Claim c, String words, java.util.function.BooleanSupplier handler) {
        Claim before = delivering;
        String beforeWords = deliveredWords;
        Source beforeSource = deliveredSource;
        long beforeAt = deliveredAt;
        // No permit can come out of this delivery off the main thread (permit() refuses); say so loudly.
        if (!onMainThread()) offMain("delivery to " + (c == null ? "no claim" : c.spec.owner));
        delivering = c;
        deliveredWords = words;
        deliveredSource = source;
        deliveredAt = now();
        try {
            boolean took = handler.getAsBoolean();
            if (took && c != null) answered(c);
            // Handed back: the words were not an answer, so this question is over (the router may open it again: "hold on").
            if (!took && c != null && active == c) clear(Reason.OTHER_COMMAND);
            return took;
        } finally {
            delivering = before;
            deliveredWords = beforeWords;
            deliveredSource = beforeSource;
            deliveredAt = beforeAt;
        }
    }

    /** One outside effect, allowed by one fresh spoken yes. */
    public final class Permit {
        public final String owner;
        final long epoch;
        final long at;
        private boolean used;

        Permit(String owner) {
            this.owner = owner;
            this.epoch = permitEpoch;
            this.at = now();
        }

        /** True once, while not revoked (stop, lock, call, expiry) and within {@link #PERMIT_MS} of the yes. */
        public boolean use() {
            if (!onMainThread()) {
                offMain("permit refused at use " + owner);
                return false;
            }
            if (used || epoch != permitEpoch || now() - at > PERMIT_MS) {
                note("permit refused " + owner);
                return false;
            }
            used = true;
            note("permit used " + owner);
            return true;
        }
    }

    /**
     * The permit for one outside effect of {@code owner}, or null. Non-null only while the router is delivering a LIVE utterance
     * that is a fresh yes (or the question's own verb: "send it", "call him") to an unexpired, ported confirm claim of that owner.
     */
    public Permit permit(String owner) {
        String why = refusal(owner);
        if (why != null) {
            if (!onMainThread()) offMain("no permit " + owner);
            note("no permit " + owner + ": " + why);
            return null;
        }
        return new Permit(owner);
    }

    /**
     * The user switched confirmations off in Settings ("confirm actions"): a request they said just now, live, may act without the
     * question. Null for anything replayed, unlock-resumed, Did-you-mean-accepted or taught: those always ask.
     */
    public Permit standing(String owner) {
        if (!onMainThread()) {
            offMain("no standing permit " + owner);
            return null;
        }
        if (source != Source.LIVE || delivering != null && deliveredSource != Source.LIVE) {
            note("no standing permit " + owner + ": " + source);
            return null;
        }
        return new Permit(owner);
    }

    /** Said when a yes came but no permit could be given (a replay, an expired question): nothing was done. */
    public static Line noPermitLine() {
        return new Line("இதற்கு இப்போதே நீங்கள் 'ஆம்' என்று சொல்ல வேண்டும், அதனால் செய்யவில்லை. மீண்டும் கேளுங்கள்.",
                "I didn't do it: that needs a fresh yes from you right after I ask. Please ask me again.");
    }

    /** permit(owner) != null, without handing one out (for checks). */
    public boolean mayAct(String owner) { return refusal(owner) == null; }

    /** Why there is no permit now (null = there is one). */
    public String refusal(String owner) {
        if (!onMainThread()) return "asked off the main thread";
        Claim c = delivering;
        if (c == null) return "not answering a question";
        if (!c.spec.outsideEffect) return "the question was not a confirmation";
        if (owner == null || !owner.equals(c.spec.owner)) return "the confirmation belongs to " + c.spec.owner;
        if (deliveredSource != Source.LIVE) return "the words were " + deliveredSource;
        if (deliveredAt > c.expiresAt) return "the question had expired";
        if (c.openedAt > deliveredAt) return "the yes came before the question";
        if (!isFreshYes(deliveredWords, c.question)) return "not a yes";
        return null;
    }

    /** Revokes every permit handed out so far (a pending send or call does not happen). */
    public void disarm() {
        permitEpoch++;
    }

    // ------------------------------------------------------------------ words

    private static final String FILL = "(?:(?:oh|ok|okay|um|uh|hey|jarvis|please|just|no|actually|alright)\\s+)*";
    private static final String TAIL = "(?:\\s+(?:it|now|please|jarvis|then|for now|thanks|thank you|that|this))*";
    /** The whole utterance calls the flow off. Not "no": that is an answer. */
    private static final Pattern STOP = Pattern.compile("^" + FILL
            + "(?:stop|stop it|cancel|cancel it|cancel that|that's enough|thats enough|that is enough|enough|enough now|never ?mind|"
            + "forget it|forget about it|quit|exit|leave it|i'm done|im done|i am done|end|end it|"
            + "போதும்|நிறுத்து|நிறுத்துங்க|நிறுத்துங்கள்|விடு|விடுங்க|பரவாயில்ல விடு|கேன்சல்|"
            + "podhum|pothum|podum|niruthu|nirutthu|niruthunga|vidu|vidunga|cancel pannu)" + TAIL + "$");
    /** Time, date, who are you: always answered, whatever was asked before. */
    private static final Pattern GLOBAL_QUERY = Pattern.compile("^" + FILL + "(?:"
            + "(?:what|what's|whats) (?:is )?(?:the )?time(?: is it)?(?: now)?|what time is it(?: now)?|tell me the time|time now|current time|time please|the time|"
            + "(?:what|what's|whats) (?:is )?(?:the |today's |todays )?date(?: today)?|what is today's date|what day is (?:it|today)|today's date|todays date|date today|"
            + "who are you|what's your name|whats your name|what is your name|"
            + "மணி என்ன|மணி எத்தனை|நேரம் என்ன|இப்போ மணி என்ன|இன்று தேதி என்ன|இன்னைக்கு தேதி என்ன|தேதி என்ன|நீ யார்|நீங்கள் யார்|நீங்க யாரு|நீ யாரு|"
            + "mani enna|time enna|ippo mani enna|inniki date enna|innaiku date enna|date enna|nee yaaru|neenga yaaru"
            + ")[?.!]*$");
    private static final Pattern YES = Pattern.compile("(?:^|\\s)(?:yes|yeah|yep|yup|ya|yah|yea|ok|okay|sure|correct|right|go ahead|do it|"
            + "please do|send|send it|call|call him|call her|share|share it|pay|add it|confirm|confirmed|absolutely|of course|"
            + "i need it|need it|needed|"
            + "ஆம்|ஆமா|ஆமாம்|சரி|அனுப்பு|அனுப்புங்க|கூப்பிடு|போடு|பண்ணு|வேணும்|வேண்டும்|"
            + "aama|aamaa|amam|sari|seri|anuppu|anupu|kooppidu|koopidu|pannu|podu|venum|venuma)(?=$|[\\s,.!?])");
    private static final Pattern NO = Pattern.compile("(?:^|\\s)(?:no|nope|nah|not|don't|dont|do not|never|cancel|wait|hold|later|stop|"
            + "not needed|no need|leave it|skip it|forget it|never mind|nevermind|"
            + "வேண்டாம்|வேணாம்|இல்லை|இல்ல|வேண்டா|போதும்|"
            + "venam|venaam|vendam|vendaam|illa|illai|vena|podhum|pothum)(?=$|[\\s,.!?])");

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
    }

    /** "stop", "cancel", "that's enough", "never mind", "போதும்", "podhum" (the whole utterance). */
    public static boolean isStop(String words) {
        String w = norm(words);
        return !w.isEmpty() && STOP.matcher(w).matches();
    }

    /** "what's the time", "what's the date", "who are you" and their Tamil and Tanglish forms (the whole utterance). */
    public static boolean isGlobalQuery(String words) {
        String w = norm(words);
        return !w.isEmpty() && GLOBAL_QUERY.matcher(w).matches();
    }

    /** A strong global command: clears any claim. */
    public static boolean isGlobalExit(String words) {
        return isStop(words) || isGlobalQuery(words);
    }

    /** A short yes or no (the gate's own word lists; English, Tamil, Tanglish). */
    public static boolean isYesOrNo(String words) {
        // Strict yes ("call amma" / "share price" are not a yes), any short no ("not now", "wait", "வேண்டாம்").
        return isFreshYes(words, null) || isNoWord(words);
    }

    static boolean isYesWord(String words) {
        String w = norm(words);
        return !w.isEmpty() && w.split(" ").length <= 6 && YES.matcher(w).find();
    }

    static boolean isNoWord(String words) {
        String w = norm(words);
        return !w.isEmpty() && w.split(" ").length <= 6 && NO.matcher(w).find();
    }

    /**
     * A fresh yes: a short yes or the question's own action ("send it", "call him", "சரி அனுப்பு", "aama anuppu"), with no no-word
     * in it ("don't send", "not yet", "wait", "வேண்டாம்").
     */
    public static boolean isFreshYes(String words, String question) {
        String w = norm(words);
        if (w.isEmpty() || w.split(" ").length > 6) return false;
        if (NO.matcher(w).find()) return false;
        String rest = (" " + w + " ").replaceAll(YES_WORDS, " ").replaceAll("\\s+", " ").trim();
        if (rest.isEmpty()) return true;
        // Only the action itself may follow ("send it", "call him"): "call Amma instead" names someone else.
        return ACTION_ONLY.matcher(rest).matches();
    }

    private static final String YES_WORDS = "(?<= )(?:yes|yeah|yep|yup|ya|yah|yea|ok|okay|sure|correct|right|confirm|confirmed|absolutely|"
            + "of course|please|go ahead|do it|please do|that's right|thats right|jarvis|i need it|need it|needed|"
            + "ஆம்|ஆமா|ஆமாம்|சரி|ஓகே|வேணும்|வேண்டும்|aama|aamaa|amam|sari|seri|venum|venuma)(?= )";
    private static final Pattern ACTION_ONLY = Pattern.compile("^(?:send|call|share|pay|add|place|dial|ring|அனுப்பு|அனுப்புங்க|கூப்பிடு|கால் பண்ணு|"
            + "அனுப்புங்கள்|anuppu|anupu|anuppunga|kooppidu|koopidu|call pannu|anuppidu)(?: (?:it|him|her|them|now|the call|the message|the mail|"
            + "the email|that|this|to cart|it now|over|the original|the original one|original|in my words|my words|my way|as it is|right away))*"
            + "(?: to [\\p{L}]+(?: [\\p{L}]+)?)?$");

    // ------------------------------------------------------------------ diagnostics

    private void note(String s) {
        if (log.size() > 50) log.remove(0);
        log.add(s);
    }

    /** The last state changes (for the debug state dump and tests). */
    public java.util.List<String> log() { return new java.util.ArrayList<>(log); }

    /** "owner kind expires-in-ms" or "none". */
    public String describe() {
        Claim c = active;
        if (c == null) return "none";
        return c.spec.owner + (c.legacy ? " legacy" : "") + " " + c.spec.kind + " " + Math.max(0, c.expiresAt - now()) + "ms";
    }
}
