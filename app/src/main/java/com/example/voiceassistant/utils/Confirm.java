package com.example.voiceassistant.utils;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.FeatureRegistry;

import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Batch 12 (decision 6): the one confirmation step before an outside effect. Asks {@code question} as a
 * {@link ConversationState.Spec#confirm confirm} claim; on a fresh spoken yes runs the effect with a single-use
 * {@link ConversationState.Permit}; no, cancel, stop, expiry, lock and call drop it. The effect must call
 * {@link ConversationState.Permit#use()} right before it acts (it may run later, after a "Calling Ravi" line).
 */
public final class Confirm {
    private Confirm() {}

    /** Runs the outside effect with the permit for it. */
    public interface Effect {
        void run(ConversationState.Permit permit);
    }

    private static final Pattern CANCEL = Pattern.compile("(?i)^(?:no|nope|nah|cancel|cancel it|stop|never ?mind|forget it|leave it|"
            + "don't|dont|not now|வேண்டாம்|வேணாம்|இல்லை|இல்ல|venam|vendam|illa|illai)(?:\\s+(?:it|that|please|thanks|thank you))*[.!]*$");

    /**
     * @param ask false when the user switched confirmations off and nothing about this request is unsure: then the effect runs at
     *            once, but only for a request spoken live just now (anything replayed or resumed still asks)
     */
    public static void ask(Conversation c, String owner, String question, boolean ask, Effect effect, ConversationState.Line cancelled) {
        ConversationState state = ConversationState.get();
        if (!ask) {
            ConversationState.Permit standing = state.standing(owner);
            if (standing != null) {
                effect.run(standing);
                return;
            }
        }
        c.ask(question, reply -> {
            if (c.isNo(reply) || CANCEL.matcher(reply == null ? "" : reply.trim()).matches()) {
                c.reply(cancelled.in(c.tamil()));
                return true;
            }
            // "call him" to "Call Ravi?" is a yes too.
            if (c.isYes(reply)) {
                ConversationState.Permit permit = state.permit(owner);
                if (permit == null) {
                    c.reply(ConversationState.noPermitLine().in(c.tamil()));
                    return true;
                }
                effect.run(permit);
                return true;
            }
            // Anything else is a new command; the pending action is dropped.
            return false;
        }, ConversationState.Spec.confirm(owner).onStop(cancelled));
    }

    // ------------------------------------------------------------------ BUG-B14-1: a command is not a reply

    /** The owner of the "command or reply?" question. */
    public static final String DRAFT_CHECK = "draft.check";

    private static final Pattern SAYS_COMMAND = TextMatcher.keywords("command", "the command", "a command", "do the command",
            "run the command", "கட்டளை", "கமாண்ட்", "kattalai");
    /** In a reply these are greetings, not the morning briefing or a good-night routine. */
    private static final Pattern GREETING = Pattern.compile("^(?:(?:a )?(?:very )?good (?:morning|afternoon|evening|night|day)|"
            + "happy [a-z ]+|thank(?:s| you)[a-z ]*|welcome|congrat[a-z]*[a-z ]*)(?: (?:da|di|ma|pa|bro|sir|madam|anna|akka|all|everyone|to you))*$");
    private static final Pattern NOT = TextMatcher.keywords("not", "don't", "dont", "cancel", "stop", "வேண்டாம்", "இல்லை", "venam", "illa");
    private static final Pattern SAYS_REPLY = TextMatcher.keywords("reply", "my reply", "the reply", "message", "the message",
            "my message", "send that", "பதில்", "மெசேஜ்", "bathil", "pathil");

    /**
     * BUG-B14-1: words said while a reply or message is being dictated that a feature claims as its own command ("answer
     * everyone after 20 seconds", "is call answering on", "turn off call answering"). Only the features' own anchored phrases
     * count (FeatureRegistry), not the router's loose keywords, so "I'll call you later" or "see you at 5" stay plain replies.
     */
    public static boolean looksLikeCommand(String words) {
        String w = words == null ? "" : words.trim();
        if (w.isEmpty()) return false;
        try {
            String c = QueryRewriter.clean(TextMatcher.normalize(w));
            return !c.isEmpty() && !GREETING.matcher(c).matches() && FeatureRegistry.matchesAny(c);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * BUG-B14-1: the reply being dictated may be a command. When {@code words} (the English reply) {@link #looksLikeCommand look
     * like a command}, asks "Did you mean the command '...', or is that your reply?" and returns true (the caller's handler then
     * returns true); otherwise returns false and the caller uses the words as the reply, as before.
     * <ul>
     * <li>"command" (or a short yes): the reply is left and the command runs, as a did-you-mean answer: it never gets a standing
     * permit, so anything with an outside effect asks its own question.</li>
     * <li>"reply" (or a short no): {@code useDraft} gets {@code draft}; the flow's read-back and its own yes still follow.</li>
     * <li>stop: "Okay, no reply."; anything else is a new command and the reply is dropped.</li>
     * </ul>
     * Nothing is ever sent from here: a wrong guess costs one question, never a wrong message.
     */
    public static boolean commandOrDraft(Conversation c, String words, String draft, Consumer<String> useDraft) {
        if (!looksLikeCommand(words)) return false;
        String shown = draft == null || draft.trim().isEmpty() ? words.trim() : draft.trim();
        String command = QueryRewriter.clean(TextMatcher.normalize(words.trim()));
        ConversationState.Spec spec = ConversationState.Spec.choice(DRAFT_CHECK, ConversationState.YES_NO_MS)
                .answers(Confirm::isDraftAnswer)
                .onStop("சரி, பதில் அனுப்பவில்லை.", "Okay, no reply.");
        c.ask(c.t("\"" + shown + "\" என்பது ஒரு கட்டளையா, அல்லது உங்கள் பதிலா? கட்டளை, அல்லது பதில் என்று சொல்லுங்கள்.",
                "Did you mean the command \"" + shown + "\", or is that your reply? Say command, or reply."), reply -> {
            String r = reply == null ? "" : reply.trim();
            if (TextMatcher.wordCount(r) > 4) return false;
            // "not the command", "cancel the command": it is the reply (its read-back and yes still follow).
            boolean commandWord = TextMatcher.contains(r, SAYS_COMMAND);
            if (commandWord && !TextMatcher.contains(r, NOT)) return runCommand(c, command);
            if (commandWord || TextMatcher.contains(r, SAYS_REPLY)) {
                useDraft.accept(draft);
                return true;
            }
            if (c.isNo(r)) {
                useDraft.accept(draft);
                return true;
            }
            if (c.isYes(r)) return runCommand(c, command);
            return false;
        }, spec);
        return true;
    }

    /** "command", "reply", "it's my reply": answers to the check even when the router's keywords would call them a command. */
    static boolean isDraftAnswer(String words) {
        String w = words == null ? "" : words.trim();
        return !w.isEmpty() && TextMatcher.wordCount(w) <= 4
                && (TextMatcher.contains(w, SAYS_COMMAND) || TextMatcher.contains(w, SAYS_REPLY));
    }

    /** Leaves the reply and runs the command through the features, marked as a did-you-mean answer (never a standing yes). */
    private static boolean runCommand(Conversation c, String command) {
        c.say(c.t("சரி, பதிலை விட்டுவிடுகிறேன்.", "Okay, leaving the reply."), true, () -> {
            boolean[] ran = {false};
            try {
                ConversationState.get().withSource(ConversationState.Source.DID_YOU_MEAN, () ->
                        ran[0] = FeatureRegistry.dispatch(c, command, true) || FeatureRegistry.dispatch(c, command, false));
            } catch (RuntimeException e) {
                ran[0] = false;
            }
            if (!ran[0]) c.reply(c.t("அந்தக் கட்டளையை மீண்டும் சொல்லுங்கள்.", "Please say that command again."));
        });
        return true;
    }
}
