package com.example.voiceassistant.features.talklevel;

import com.example.voiceassistant.utils.ReplyPost;

/**
 * Batch 17 (meeting action 9): how much Jarvis says. The ONE place that decides it: the reply budget in {@link ReplyPost},
 * the "Anything else?" follow-up, the "Want to hear more about ...?" offer, the speaking volume and Jarvis's own nudges all
 * ask this enum. Pure (no Android), tested on the JVM.
 *
 * <ul>
 *   <li>{@link #QUIET}: the shortest answers (one sentence plus every safety or caveat sentence), no follow-up questions, no
 *       "want the rest?" or "want to hear more?" offers, no nudges Jarvis starts by itself, a softer volume.</li>
 *   <li>{@link #NORMAL}: today's behaviour exactly (the default).</li>
 *   <li>{@link #CHATTY}: fuller answers (three sentences), a follow-up after every answer with a little warmth, and the
 *       "want to hear more?" offer after every web answer.</li>
 * </ul>
 * Safety replies (crisis, scam, emergency numbers, SOS) are spoken as written at every level; caveat sentences are never cut.
 */
public enum TalkLevel {
    QUIET("quiet", "Quiet", "குறைவாக", 1, 140, 0, 0.7f),
    NORMAL("normal", "Normal", "சாதாரண", ReplyPost.SENTENCES, ReplyPost.MAX_CHARS, 2, 1f),
    CHATTY("chatty", "Chatty", "அதிகமாக", 3, 330, 1, 1f);

    public final String key;
    public final String english;
    public final String tamil;
    /** Sentences kept by the budget (inbox, stocks, news; and web answers when quiet). */
    public final int sentences;
    /** About how many characters those sentences may run to. */
    public final int maxChars;
    /** "Would you like to hear more about ...?" after every n-th web answer; 0 = never. */
    public final int offerMoreEvery;
    /** Text-to-speech volume, 0..1. 1 = unchanged (no volume parameter is passed at all). */
    public final float volume;

    TalkLevel(String key, String english, String tamil, int sentences, int maxChars, int offerMoreEvery, float volume) {
        this.key = key;
        this.english = english;
        this.tamil = tamil;
        this.sentences = sentences;
        this.maxChars = maxChars;
        this.offerMoreEvery = offerMoreEvery;
        this.volume = volume;
    }

    public static TalkLevel fromKey(String key) {
        if (key != null) {
            for (TalkLevel l : values()) if (l.key.equals(key)) return l;
        }
        return NORMAL;
    }

    /** A cut reply ends with "Want the rest?" (quiet: the short part only; "tell me more" still gives all of it). */
    public boolean offersRest() {
        return this != QUIET;
    }

    /** "Anything else?" style follow-ups after a reply. */
    public boolean followUps() {
        return this != QUIET;
    }

    /** Web answers are cut to the budget too (quiet only; normal and chatty never cut a web answer). */
    public boolean shortensAnswers() {
        return this == QUIET;
    }

    /** Nudges Jarvis starts by itself ("How did your interview go?", "It's past midnight"). */
    public boolean nudges() {
        return this != QUIET;
    }

    /** True when the volume differs from the engine's own (quiet). */
    public boolean changesVolume() {
        return volume < 1f;
    }

    private static final String[] WARM_EN = {
            " Anything else I can help with?", " Happy to help. What else can I do?", " Hope that helps! Anything else?",
            " Always glad to help. What's next?", " Anything else on your mind?"};
    private static final String[] WARM_TA = {
            " வேறு ஏதாவது உதவி வேண்டுமா?", " உதவ மகிழ்ச்சி. வேறு என்ன செய்யட்டும்?", " இது உதவும் என்று நம்புகிறேன்! வேறு என்ன?"};

    /**
     * The follow-up to add after a reply. {@code normalPick} is what the normal rotation chose (often "": people don't end every
     * answer with a question). Normal returns it untouched; quiet returns ""; chatty keeps a non-empty pick and otherwise
     * adds a warm one, so every chatty answer ends with an offer.
     */
    public String followUp(String normalPick, boolean tamil, int turn) {
        if (this == NORMAL) return normalPick;
        if (this == QUIET) return "";
        if (normalPick != null && !normalPick.isEmpty()) return normalPick;
        String[] list = tamil ? WARM_TA : WARM_EN;
        return list[Math.floorMod(turn, list.length)];
    }

    /** True when it is time for "Would you like to hear more about ...?" after {@code answersSinceOffer} answers. */
    public boolean offerMoreNow(int answersSinceOffer) {
        return offerMoreEvery > 0 && answersSinceOffer >= offerMoreEvery;
    }

    // ------------------------------------------------------------------ what Jarvis says about it

    /** The reply after switching to this level. */
    public String setReply(boolean tamil) {
        switch (this) {
            case QUIET:
                return tamil ? "சரி, இனி குறைவாகப் பேசுகிறேன்: சுருக்கமான பதில்கள், கூடுதல் கேள்விகள் இல்லை, மெதுவான ஒலி. மாற்ற, சாதாரணமாகப் பேசு என்று சொல்லுங்கள்."
                        : "Okay, I'll talk less: short answers, no extra questions, and a softer voice. Say talk normally to change it back.";
            case CHATTY:
                return tamil ? "சரி, இனி கொஞ்சம் அதிகமாகப் பேசுகிறேன்: முழுமையான பதில்கள், அவ்வப்போது வேறு ஏதாவது வேண்டுமா என்றும் கேட்பேன்."
                        : "Sure, I'll be a bit more chatty: fuller answers, and I'll check if there's anything else you need.";
            default:
                return tamil ? "சரி, வழக்கம் போல பேசுகிறேன்." : "Okay, back to my usual way of talking.";
        }
    }

    /** "what's your talk level". */
    public String statusReply(boolean tamil) {
        switch (this) {
            case QUIET:
                return tamil ? "இப்போது குறைவாகப் பேசுகிறேன்: சுருக்கமான பதில்கள், கூடுதல் கேள்விகள் இல்லை."
                        : "I'm on quiet: short answers and no extra questions. Say be more chatty or talk normally to change it.";
            case CHATTY:
                return tamil ? "இப்போது அதிகமாகப் பேசுகிறேன்: முழுமையான பதில்கள்."
                        : "I'm on chatty: fuller answers and a follow-up question now and then. Say talk less or talk normally to change it.";
            default:
                return tamil ? "இப்போது சாதாரணமாகப் பேசுகிறேன். குறைவாகப் பேசு அல்லது அதிகமாகப் பேசு என்று சொல்லலாம்."
                        : "I'm on normal. Say talk less or be more chatty to change it.";
        }
    }

    /** Already on this level. */
    public String alreadyReply(boolean tamil) {
        return tamil ? "ஏற்கனவே " + this.tamil + " பேச்சு நிலையில்தான் இருக்கிறேன்." : "I'm already on " + key + ".";
    }
}
