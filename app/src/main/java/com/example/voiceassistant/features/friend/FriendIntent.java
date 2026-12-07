package com.example.voiceassistant.features.friend;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What the user said to the friend feature, as a value. Pure; {@link #parse} is the whole of matches(). */
final class FriendIntent {
    enum Type {
        CRISIS, CHECK_IN, SERIOUS, FEELING, EVENT, WIN, CHAT, TONE, CALL_ME, CALL_ME_RESET, NICK_ASK, NUDGES_ON, NUDGES_OFF, FOLLOWUPS_ON, FOLLOWUPS_OFF,
        FORGET, COMING_UP, BETTER, ANNIVERSARY
    }

    final Type type;
    Feelings.Feeling feeling;
    LifeEvents.Found event;
    Cheers.Win win;
    ToneGate.Serious serious;
    /** CHAT: said "I'm bored". */
    boolean bored;
    /** CHAT: said "cheer me up". */
    boolean cheer;
    /** TONE: the level, or the step (+1 more casual, -1 more formal) when {@link #relative}. */
    Tone.Level level;
    boolean relative;
    int step;
    String nick = "";
    /** FORGET: the word; BETTER: the person. */
    String word = "";
    String anniversary = "";

    private FriendIntent(Type type) {
        this.type = type;
    }

    private static FriendIntent of(Type t) {
        return new FriendIntent(t);
    }

    // ------------------------------------------------------------------ patterns

    private static final Pattern TONE_STEP_CASUAL = Pattern.compile("^(?:please )?(?:be|get|become) (?:a bit |a little |much |even )?more (?:casual|informal|relaxed|friendly|chill)(?: with me)?(?: please)?$"
            + "|^(?:please )?(?:be|get) (?:a bit |a little )?less formal$|^(?:don't|dont|do not) be (?:so|too) formal$|^stop being (?:so |too )?formal$"
            + "|^(?:talk|speak|reply|chat) (?:to me )?(?:a bit |a little )?(?:more casually|less formally)$");
    private static final Pattern TONE_STEP_FORMAL = Pattern.compile("^(?:please )?(?:be|get|become) (?:a bit |a little |much |even )?more (?:formal|professional|polite|respectful)(?: with me)?(?: please)?$"
            + "|^(?:please )?(?:be|get) (?:a bit |a little )?less casual$|^(?:don't|dont|do not) be (?:so|too) casual$|^stop being (?:so |too )?casual$"
            + "|^(?:talk|speak|reply|chat) (?:to me )?(?:a bit |a little )?(?:more formally|less casually)$");
    private static final Pattern TONE_CASUAL = Pattern.compile("^(?:please )?(?:be|become) (?:very |completely |totally )?(?:casual|informal|relaxed|chill)(?: with me)?(?: from now on| please)?$"
            + "|^(?:please )?(?:talk|speak|reply|answer|respond|chat)(?: to me| with me)? (?:casually|informally|in a casual way|like a friend|like friends|like a buddy|like a close friend|like my friend|in a relaxed way)(?: from now on| please)?$"
            + "|^(?:use|switch to|go) casual (?:tone|mode|talk|language)$");
    private static final Pattern TONE_FORMAL = Pattern.compile("^(?:please )?(?:be|become) (?:very |completely |totally )?(?:formal|professional)(?: with me)?(?: from now on| please)?$"
            + "|^(?:please )?(?:talk|speak|reply|answer|respond|chat)(?: to me| with me)? (?:formally|in a formal way|professionally|in a professional way)(?: from now on| please)?$"
            + "|^(?:use|switch to|go) formal (?:tone|mode|talk|language)$");
    private static final Pattern TONE_NORMAL = Pattern.compile("^(?:please )?(?:be|get back to) (?:normal|your normal self|your usual self)$"
            + "|^(?:please )?(?:talk|speak|reply|chat)(?: to me| with me)? normally$|^(?:use|switch to|go (?:back )?to) (?:the )?(?:normal|default|usual) (?:tone|mode)$"
            + "|^reset (?:your |the )?(?:tone|talking style)$");
    private static final Pattern CALL_ME = Pattern.compile("^(?:(?:you can|please|just|from now on|hey|now|can you|could you|will you|i want you to|i'd like you to|i would like you to) )*"
            + "(?:call me|address me as|refer to me as|my nickname is|my nick name is|my pet name is|start calling me|call me as) (.+)$");
    private static final Pattern CALL_ME_RESET = Pattern.compile("^(?:please )?(?:call me by my (?:real |own |actual )?name|stop calling me .{1,24}|(?:don't|dont|do not) call me .{1,24}|"
            + "forget my nickname|remove my nickname|(?:go|get) back to my (?:real |own )?name|use my real name)$");
    private static final Pattern NICK_ASK = Pattern.compile("^(?:what|what's|whats|what is) (?:do you call me|(?:is )?my nickname)$|^(?:what|how) do you call me$|^what nickname do you use for me$");
    private static final Pattern NUDGES_OFF = Pattern.compile("^(?:please )?(?:stop|turn off|disable|switch off|cancel|no more|end) (?:the |your )?(?:friend(?:ly)? (?:nudges?|nudging|tips|pings)|friend mode nudges|nudges|nudging|nagging)(?: please)?$"
            + "|^(?:stop|don't|dont|do not) (?:nagging|nudging|pinging) me(?: like a friend)?$|^(?:stop|don't|dont|do not) (?:telling|reminding) me (?:i've been|i have been) (?:on|using|at) (?:my )?(?:phone|it)(?: so long| too long| for long)?$"
            + "|^no more (?:late night|late-night) nudges?$|^stop (?:the )?(?:late night|late-night) nudges?$");
    private static final Pattern NUDGES_ON = Pattern.compile("^(?:please )?(?:turn on|enable|switch on|start|resume|bring back|allow) (?:the |your )?(?:friend(?:ly)? (?:nudges?|nudging|tips|pings)|nudges|nudging)(?: again| please)?$"
            + "|^(?:nudge|ping) me like a friend$|^(?:look|check) (?:out )?(?:for|on) me like a friend$");
    private static final Pattern FOLLOWUPS_OFF = Pattern.compile("^(?:please )?(?:stop|don't|dont|do not|no more) (?:asking|ask) (?:me )?(?:about|how) (?:my life|my events|things went|it went|things are going|the things i tell you|what i tell you|my plans)(?: please)?$"
            + "|^(?:stop|turn off|disable|no more) (?:the )?(?:life )?(?:follow[ -]?ups?|check[ -]?ins about my (?:life|events))$|^(?:don't|dont|do not|stop) (?:keep(?:ing)? track of|remember(?:ing)?) my (?:life|events|plans)$");
    private static final Pattern FOLLOWUPS_ON = Pattern.compile("^(?:please )?(?:turn on|enable|start|resume|bring back) (?:the )?(?:life )?follow[ -]?ups?$"
            + "|^(?:ask|check) (?:me )?(?:about|how) (?:my life|my events|things went|it went|things are going|my plans)(?: again)?$|^(?:keep|start keeping) track of my (?:life|events|plans)$");
    private static final Pattern FORGET = Pattern.compile("^(?:please )?(?:stop asking (?:me )?about|(?:don't|dont|do not) ask (?:me )?about|forget (?:all )?about|forget) (?:my |the |our )?"
            + "(interview|exam|exams|surgery|operation|trip|wedding|presentation|match|results?|life events|events|move|first day|doctor visit)(?: please)?$"
            + "|^forget (?:all )?(?:my |the )?(?:life )?events$"
            + "|^(?:please )?forget (?:everything|all)(?: that)?(?: you know| you remember| i(?: have)? told you| you've kept| you are keeping)? about (?:my life|me|what(?:'s| is) going on|my events)$"
            + "|^(?:please )?forget (?:my life|my life events|everything i told you)$");
    /** "forget about the gym", "forget my release tomorrow", "forget about my mother": the words are matched to what is kept. */
    private static final Pattern FORGET_ONE = Pattern.compile("^(?:please )?forget (?:about |all about )?((?:my |the |our |that )?[a-z' -]{2,40})$");
    private static final Pattern COMING_UP = Pattern.compile("^what(?:'s| is) (?:coming up|going on|happening) (?:in|for) (?:my life|me)$|^what(?:'s| is) (?:coming up|on) in my life$"
            + "|^what (?:are|do) you (?:keep track of|remember|know) (?:about|for) (?:my )?(?:life|week|events|plans)(?: right now)?$|^what life events do you (?:know|remember)(?: about)?$"
            + "|^what are my life events$|^what do you know about my week$|^what (?:am i|are we) (?:up to|waiting for) (?:this|next) week in my life$");
    private static final Pattern BETTER = Pattern.compile("^(?:my |our )?([a-z ]{2,18}?) (?:is|has|was) (?:much |a lot |getting |doing )?(?:better|fine|ok|okay|recovered|discharged|back home|well|recovering|out of (?:the )?(?:hospital|icu))(?: now| today| already)?$"
            + "|^(?:my |our )?([a-z ]{2,18}?) (?:got|has been|is) discharged(?: today| now)?$");
    private static final Pattern CHAT = Pattern.compile("^(?:please )?(?:talk to me|talk with me|let's talk|lets talk|let us talk|let's chat|lets chat|chat with me|can we talk|can we chat|could we talk|"
            + "i want to talk|i wanna talk|i need to talk|i feel like talking|i just want to talk|i want someone to talk to|i need someone to talk to|"
            + "let's have a chat|lets have a chat|have a chat with me|keep me company|be my friend|talk to me like a friend|say something|"
            + "tell me something(?: interesting| nice| good| fun| funny| different)?|entertain me|i'm free|i am free|im free|i have nothing to do|i've nothing to do|there is nothing to do|"
            + "nothing to do|i'm so bored|i am so bored|i'm bored|i am bored|im bored|im so bored|i'm getting bored|i am getting bored|bored|so bored|very bored|i'm really bored|i am really bored|"
            + "let's gossip|lets gossip|chit chat|chitchat|let's chit chat|lets chit chat)(?: jarvis| da| yaar| macha| buddy)?$");
    private static final Pattern CHEER = Pattern.compile("^(?:please )?(?:cheer me up|make me smile|make me laugh|lift my mood|i need cheering up|i need to be cheered up|"
            + "i need a (?:pick me up|pick-me-up)|can you cheer me up)(?: jarvis| please)?$");

    /** The first thing the sentence is, or null. {@code original} (may be null) is what the user actually said, for Tamil crisis words. */
    static FriendIntent parse(String command, String original, LocalDate today) {
        if (command == null) return null;
        Crisis.Grade grade = Crisis.grade(command, original);
        if (grade == Crisis.Grade.CLEAR) return of(Type.CRISIS);
        if (grade == Crisis.Grade.CHECK_IN) return of(Type.CHECK_IN);
        String c = Feelings.norm(command);
        if (c.isEmpty()) return null;

        if (TONE_STEP_CASUAL.matcher(c).matches()) return tone(null, +1);
        if (TONE_STEP_FORMAL.matcher(c).matches()) return tone(null, -1);
        if (TONE_CASUAL.matcher(c).matches()) return tone(Tone.Level.CASUAL, 0);
        if (TONE_FORMAL.matcher(c).matches()) return tone(Tone.Level.FORMAL, 0);
        if (TONE_NORMAL.matcher(c).matches()) return tone(Tone.Level.NORMAL, 0);

        if (CALL_ME_RESET.matcher(c).matches()) return of(Type.CALL_ME_RESET);
        if (NICK_ASK.matcher(c).matches()) return of(Type.NICK_ASK);
        Matcher m = CALL_ME.matcher(c);
        if (m.matches()) {
            String nick = Tone.nick(m.group(1));
            if (nick != null) {
                FriendIntent i = of(Type.CALL_ME);
                i.nick = nick;
                return i;
            }
            return null;
        }
        if (NUDGES_OFF.matcher(c).matches()) return of(Type.NUDGES_OFF);
        if (NUDGES_ON.matcher(c).matches()) return of(Type.NUDGES_ON);
        if (FOLLOWUPS_OFF.matcher(c).matches()) return of(Type.FOLLOWUPS_OFF);
        if (FOLLOWUPS_ON.matcher(c).matches()) return of(Type.FOLLOWUPS_ON);
        m = FORGET.matcher(c);
        if (m.matches()) {
            FriendIntent i = of(Type.FORGET);
            i.word = m.group(1) == null ? "" : m.group(1).replaceAll("^(?:life )?events$", "").replaceAll("s$", "");
            return i;
        }
        m = FORGET_ONE.matcher(c);
        if (m.matches() && LifeEvents.isEventWord(m.group(1))) {
            FriendIntent i = of(Type.FORGET);
            i.word = m.group(1).trim();
            return i;
        }
        if (COMING_UP.matcher(c).matches()) return of(Type.COMING_UP);
        String ann = Cheers.anniversary(c);
        if (ann != null) {
            FriendIntent i = of(Type.ANNIVERSARY);
            i.anniversary = ann;
            return i;
        }
        m = BETTER.matcher(c);
        if (m.matches()) {
            String who = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
            People.Person p = People.find("my " + who);
            if (p == null && who.matches("[a-z]{3,14}") && !who.matches("it|that|this|everything|she|he|they|things|all|life|work|business|weather|traffic|network|internet|phone|battery")) {
                p = new People.Person(who, "name");
            }
            if (p != null) {
                FriendIntent i = of(Type.BETTER);
                i.word = p.word;
                return i;
            }
        }
        // The tone gate: serious news is answered with care before any cheerful handler can see it.
        ToneGate.Serious serious = ToneGate.detect(c);
        if (serious != null) {
            FriendIntent i = of(Type.SERIOUS);
            i.serious = serious;
            return i;
        }
        Cheers.Win w = Cheers.win(c);
        if (w != null) {
            FriendIntent i = of(Type.WIN);
            i.win = w;
            return i;
        }
        // "remember that I have an interview tomorrow" is the memory feature's; "tell Ravi I'm sad" is a message.
        if (c.matches("^(?:remember|note|note down|save|store|keep in mind|add|write|tell(?! me something)|text|message|send|ask|say|call|email|post|share)\\b.*")) return null;
        if (CHEER.matcher(c).matches()) {
            FriendIntent i = of(Type.CHAT);
            i.cheer = true;
            return i;
        }
        if (CHAT.matcher(c).matches()) {
            FriendIntent i = of(Type.CHAT);
            i.bored = c.contains("bored") || c.contains("nothing to do") || c.contains("free") || c.contains("entertain") || c.startsWith("tell me something");
            return i;
        }
        if (!Feelings.legacyOwned(c)) {
            Feelings.Feeling f = Feelings.find(c);
            if (f != null) {
                FriendIntent i = of(Type.FEELING);
                i.feeling = f;
                return i;
            }
        }
        LifeEvents.Found e = LifeEvents.extract(c, today);
        if (e != null) {
            FriendIntent i = of(Type.EVENT);
            i.event = e;
            return i;
        }
        return null;
    }

    /** The nickname with the capitals the user's own words had ("AK"), from the text as spoken; null when it isn't one. */
    static String nickFrom(String spoken) {
        if (spoken == null) return null;
        Matcher m = Pattern.compile("(?i)(?:call me|address me as|refer to me as|my nick ?name is|my pet name is|call me as) (.+)$").matcher(spoken.trim());
        return m.find() ? Tone.nick(m.group(1)) : null;
    }

    private static FriendIntent tone(Tone.Level level, int step) {
        FriendIntent i = of(Type.TONE);
        i.level = level;
        i.relative = level == null;
        i.step = step;
        return i;
    }

    /** Lower-case helper for tests. */
    static String lc(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
