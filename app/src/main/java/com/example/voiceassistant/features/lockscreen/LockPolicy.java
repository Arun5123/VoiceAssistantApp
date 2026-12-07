package com.example.voiceassistant.features.lockscreen;

import java.util.regex.Pattern;

/**
 * What Jarvis may do while the phone is locked. Pure: decides from the command text alone (English,
 * lower-case, cleaned, as the router sees it). Batch 12 (decision 21): the policy is ONE table, {@link #TABLE}
 * (command class -> verdict, verdict with lock-screen reading on, acts or read-only, the reason said), read by the
 * runtime gate and by the tests. Voice-ID never unlocks anything (user decision 8).
 *
 * <p>Safe without unlocking: time, date, weather, maths, general knowledge, jokes, translations,
 * battery, alarms / timers / stopwatch (set or read), new reminders, music controls and volume,
 * the torch, Jarvis's own voice, emergencies (SOS, "call an ambulance", "call 112"), and "any
 * messages?" — answered with only how many and who from ({@link Verdict#MESSAGE_COUNT}).
 *
 * <p>Needs unlocking: sending anything, calling (except emergencies), opening apps, reading
 * message or email content (unless "read messages on the lock screen" is on, which covers chat
 * messages only), money, notes / lists / vault / diary / documents, calendar, contacts, photos,
 * the screen, phone settings, and deleting anything.
 */
public final class LockPolicy {
    private LockPolicy() {}

    public enum Verdict {
        /** Go ahead as normal. */
        SAFE,
        /** Say "please unlock" and carry on after the unlock. */
        UNLOCK,
        /** Answer with only the count and the senders' names. */
        MESSAGE_COUNT
    }

    private static Pattern p(String regex) {
        return Pattern.compile(regex);
    }

    // ---- emergencies: always allowed
    private static final Pattern EMERGENCY = p("\\b(?:sos|emergency|help me|i need help|save me|i(?:'m| am) in danger|"
            + "i(?:'ve| have) (?:fallen|had an accident)|call (?:an? |the )?(?:ambulance|police|fire (?:brigade|service|station)|"
            + "fire engine)|(?:call|dial|ring) (?:112|100|101|102|108|911|999|1091|1098|1930|14416|181|1075)|find my phone|ring my phone|where is my phone)\\b");

    // ---- Jarvis's own lock-screen setting: turning reading off, or asking what works, is always fine
    private static final Pattern LOCK_SAFE = p("^(?:turn off|stop|disable|don't|dont|do not|no more)\\b.*\\bread.*\\block ?screen\\b"
            + "|^what can (?:you|i|jarvis) do (?:on|from) the lock ?screen\\b|^is lock ?screen reading (?:on|off)$");

    // ---- message questions: count + names only
    private static final Pattern MAIL = p("\\b(?:e-?mails?|mails?|inbox|gmail|outlook)\\b");
    private static final Pattern MESSAGE_QUESTION = p("^(?:(?:do i have|have i got|did i get|have i received|is there|are there|any)\\b.*"
            + "\\b(?:messages?|msgs?|texts?|whatsapps?|notifications?|e-?mails?|mails?)\\b"
            + "|(?:any|is there) (?:anything|something) (?:new )?from\\b"
            + "|how many (?:new |unread )?(?:messages?|texts?|whatsapps?|notifications?|e-?mails?|mails?)\\b"
            + "|who (?:has )?(?:messaged|texted|whatsapped|emailed|mailed|pinged|wrote to|written to) me\\b"
            + "|did [a-z][a-z .]{0,30}? (?:message|text|whatsapp|email|mail|ping|write to|reply to|reply) me\\b"
            + "|did [a-z][a-z .]{0,30}? (?:reply|respond|answer)$"
            + "|has [a-z][a-z .]{0,30}? (?:messaged|texted|emailed|mailed|replied|responded)\\b"
            + "|what did i miss\\b|catch me up\\b|anything (?:new|important)(?: for me)?$"
            + "|(?:check|show) (?:my )?(?:messages|notifications)$"
            + "|(?:what are|what're) my notifications\\b|(?:my )?notifications$|(?:new|unread) messages$)");
    /** "did anyone call me while I was away": the missed-calls part of the "what did I miss" summary. */
    private static final Pattern MISSED_SUMMARY = p("^did (?:anyone|anybody|someone|somebody) (?:call|ring|phone|try to call)(?: me)? (?:while|when) i (?:was|were)\\b");
    /** "did Ravi call", "any missed calls", "who called me": names and times, like a lock screen shows. */
    private static final Pattern CALL_QUESTION = p("^(?:any|how many) (?:new )?missed calls?\\b|^who (?:has )?called me\\b"
            + "|^did [a-z][a-z .]{0,30}? call(?: me)?$|^has [a-z][a-z .]{0,30}? called\\b|^did i miss (?:any )?calls?\\b");

    // ---- reading content
    private static final Pattern READ_CONTENT = p("\\b(?:read|open|play|listen to|show me)\\b(?: me| out| aloud)?(?: (?:my|the|that|this|those|these|"
            + "last|latest|recent|new|unread|first|next|all|his|her|their|it|them|[a-z]+'s))*(?: [a-z]+){0,3}? "
            + "(?:messages?|msgs?|texts?|chats?|conversations?|whatsapps?|sms|notifications?|e-?mails?|mails?|inbox|voice (?:notes?|messages?))\\b"
            + "|\\bread (?:it|that|this|them|those) (?:again|out|aloud|all|in full|fully)\\b|^read (?:it|that|this|them)(?: please)?$"
            + "|\\bread (?:the )?(?:whole|full|entire) (?:thing|message|email|text)\\b"
            + "|\\bsummari[sz]e (?:it|that|this|them|those|the (?:message|email|mail|chat|text)|my|his|her)\\b|^summari[sz]e$"
            + "|^give me the gist\\b|\\bgist of (?:it|that|this|the (?:message|email|mail|chat))\\b"
            + "|^what (?:did|has) [a-z]+(?: [a-z]+)? (?:say|said|write|written|wrote|send|sent)\\b"
            + "|\\bwhat does (?:the|that|this|his|her|their) (?:message|email|mail|text|chat) say\\b"
            + "|\\b(?:go through|check|analy[sz]e)\\b.*\\b(?:messages|chats|e-?mails|mails|inbox|whatsapp|telegram)\\b"
            + "|^what e-?mails\\b|\\b(?:latest|last|newest) (?:e-?mail|mail|message)\\b");
    private static final Pattern CHAT_WORD = p("\\b(?:messages?|msgs?|texts?|chats?|conversations?|whatsapps?|sms|notifications?|telegram|whatsapp)\\b");

    // ---- sending
    private static final Pattern SEND = p("\\b(?:send|reply|respond|forward)\\b|\\bshare\\b(?! (?:price|market))|^(?:post|wish|congratulate)\\b"
            + "|^(?:text|message|msg|sms|whatsapp|email|mail|ping|tell|inform|let|ask|remind) (?!me\\b|us\\b|a joke|the time|the date|"
            + "a story|about\\b|ai\\b|jarvis\\b|google\\b)[a-z]"
            + "|^(?:write|draft|compose) (?:an? |the )?(?:e-?mail|mail|message|text|reply|letter)"
            + "|\\b(?:voice message|voice note) (?:to|for)\\b");

    // ---- calling (emergencies are allowed above)
    private static final Pattern CALL = p("^(?:make |place )?(?:a )?(?:video |voice |phone |whatsapp )?(?:call|dial|facetime)\\b"
            + "|^ring (?!my phone)[a-z]|^(?:call back|callback|return (?:the|his|her|that) call)\\b"
            + "|\\bcall (?:him|her|them|back)\\b|\\b(?:conference|video) call\\b");

    // ---- opening apps and the screen
    private static final Pattern OPEN = p("^(?:open|launch|start|run|go to|show me my)\\b"
            + "|\\b(?:navigate|directions to|take me to|book (?:a |an )?(?:cab|taxi|uber|ola|auto|ticket|table))\\b"
            + "|\\b(?:take|click|capture|record) (?:a |an )?(?:photo|picture|selfie|screenshot|video|screen recording)\\b"
            + "|\\b(?:read|what's on|whats on|what is on) (?:the |my |this )?screen\\b|\\bscan (?:a |the |this |my )?(?:document|qr|page|bill|receipt)\\b"
            + "|\\b(?:on|in) (?:youtube|spotify|netflix|prime|hotstar|instagram|facebook)\\b|\\border (?:food|from)\\b");

    // ---- money
    private static final Pattern MONEY = p("\\b(?:pay|paid|payment|payments|upi|gpay|google pay|phonepe|paytm|transfer money|money transfer|"
            + "balance|spent|spend|spending|expenses?|bank|salary|credit card|debit card|card bill|bills?|emi|loan|subscriptions?|"
            + "split|owe|owes|refund|my investments?|my portfolio|my stocks|mutual funds?)\\b");

    // ---- private stores
    private static final Pattern PRIVATE = p("\\b(?:notes?|diary|my journal|journal entry|vault|my documents?|pan (?:card|number)|my pan|"
            + "aadhaar|aadhar|my passport|passport number|licen[cs]e number|passwords?|my pin|atm pin|otp|cvv|policy number|"
            + "my (?:car |bike |health |life |term )?insurance|insurance (?:expire|expiry|renewal)|warranty|my lists?|shopping list|"
            + "to ?do list|grocery list|calendar|agenda|meetings?|my schedule|schedule (?:today|tomorrow)|appointments?|my events|"
            + "my reminders|reminders (?:for|today|tomorrow|this)|what reminders|my photos?|my pictures?|gallery|contacts?|"
            + "phone number|'s number|address of|'s address|what did i (?:tell|ask) you|what do you remember|remember about|"
            + "where did i (?:park|keep|put|leave)|my (?:secret|private)|call notes|on the call|my mood|my habits?|"
            + "my (?:medicines?|meds|tablets?|pills?)|refill|health record|blood pressure|sugar level|my weight|"
            + "location history|where was i|my (?:phone )?number|my email|my address)\\b");

    // ---- phone settings and destructive actions
    private static final Pattern SETTINGS = p("\\b(?:turn|switch|toggle) (?:on|off)\\b|^(?:turn|switch) [a-z ]{1,25} (?:on|off)$"
            + "|\\b(?:enable|disable|activate|deactivate)\\b"
            + "|\\b(?:wi-?fi|bluetooth|hotspot|airplane mode|aeroplane mode|flight mode|mobile data|nfc|do not disturb|dnd|brightness|"
            + "screen timeout|auto ?rotate|location services|gps|silent mode|vibrate mode|ringtone|wallpaper|dark mode|"
            + "power sav(?:ing|er)|battery saver|voice lock|lock ?screen|developer options|settings)\\b"
            + "|^(?:delete|remove|erase|uninstall|wipe|reset|factory|clear (?!it$))\\b|^forget (?!it$|about it$)[a-z]"
            + "|\\bchange (?:my |the )?(?:password|pin|name|number|email)\\b");

    // ---- safe things that would otherwise trip the patterns above
    private static final Pattern ALARM_TIMER = p("\\b(?:alarms?|timers?|stopwatch|countdown|wake me|snooze)\\b");
    private static final Pattern NEW_REMINDER = p("^(?:remind me|set (?:a |an )?reminder|add (?:a )?reminder|create (?:a )?reminder|"
            + "please remind me|can you remind me)\\b");
    private static final Pattern TORCH = p("\\b(?:torch|flash ?light)\\b");
    private static final Pattern MEDIA_CONTROL = p("^(?:pause|resume|stop|next|previous|skip|play next|play previous|"
            + "volume (?:up|down)|turn (?:it |the volume |volume )?(?:up|down)|louder|quieter|mute|unmute)"
            + "(?:(?: the)? (?:song|music|track|radio|it|this|that))?$"
            + "|^(?:play|stop|pause) (?:the )?(?:radio|fm)\\b|^stop(?: talking| it| that)?$");
    private static final Pattern VOICE = p("^(?:speak|talk|reply|answer) (?:in tamil|in english|slower|faster|louder|softer|slowly|more slowly)$"
            + "|^(?:speak|talk) (?:more )?(?:slowly|quickly)$|^change (?:your|the) voice$");


    // ------------------------------------------------------------------ the table (decision 21: the policy is data)

    /** What a row matches: the cleaned command. */
    private interface When {
        boolean test(String c);
    }

    /**
     * One row of the lock-screen policy: a command class, what it matches, what happens while locked (and with "read messages on
     * the lock screen" on), whether it acts outside the phone (sends, calls, opens, changes or deletes), and the honest reason said
     * instead of a bare "please unlock".
     */
    public static final class Rule {
        public final String cls;
        final When when;
        public final Verdict verdict;
        /** The verdict when the user turned on "read messages on the lock screen" (chat messages only). */
        public final Verdict verdictReadOn;
        /** True for anything that sends, calls, opens an app, spends or changes something: after the unlock it asks again. */
        public final boolean acts;
        public final String reasonTa;
        public final String reasonEn;

        Rule(String cls, When when, Verdict verdict, Verdict verdictReadOn, boolean acts, String reasonTa, String reasonEn) {
            this.cls = cls;
            this.when = when;
            this.verdict = verdict;
            this.verdictReadOn = verdictReadOn == null ? verdict : verdictReadOn;
            this.acts = acts;
            this.reasonTa = reasonTa;
            this.reasonEn = reasonEn;
        }

        public Verdict verdict(boolean readMessagesOnLock) {
            return readMessagesOnLock ? verdictReadOn : verdict;
        }
    }

    private static Rule safe(String cls, When when) {
        return new Rule(cls, when, Verdict.SAFE, null, false, null, null);
    }

    private static Rule unlock(String cls, When when, boolean acts, String ta, String en) {
        return new Rule(cls, when, Verdict.UNLOCK, null, acts, ta, en);
    }

    private static boolean has(Pattern p, String c) {
        return p.matcher(c).find();
    }

    private static boolean reads(String c) {
        return has(READ_CONTENT, c);
    }

    private static final String TA_SEND = "போன் லாக் ஆக இருக்கும்போது எதையும் அனுப்ப மாட்டேன்.";
    private static final String EN_SEND = "I won't send anything while the phone is locked.";
    private static final String TA_READ = "லாக் ஆன போனில் செய்திகளையோ மின்னஞ்சல்களையோ சத்தமாகப் படிக்க மாட்டேன்.";
    private static final String EN_READ = "I won't read messages or emails aloud on a locked phone.";
    private static final String TA_MONEY = "லாக் ஆன போனில் உங்கள் பணம், வங்கி விவரங்களைப் பற்றிப் பேச மாட்டேன்.";
    private static final String EN_MONEY = "I won't talk about your money or bank details on a locked phone.";

    /**
     * THE lock-screen policy, first match wins. The runtime check ({@link #decide}) and the tests (LockTableTest) both read it.
     * Voice-ID is deliberately not a column: a recognised voice never unlocks anything (user decision 8, 2026-11-14), because
     * a recording or a family member's similar voice must not open money, messages or private notes on a locked phone.
     */
    public static final java.util.List<Rule> TABLE = java.util.Collections.unmodifiableList(java.util.Arrays.asList(
            safe("emergency", c -> has(EMERGENCY, c)),
            safe("lockscreen-setting", c -> has(LOCK_SAFE, c)),
            safe("voice", c -> has(VOICE, c)),
            // A new reminder only books it: "remind me to call Ravi" is safe; "remind Ravi ..." sends.
            safe("new-reminder", c -> has(NEW_REMINDER, c)),
            // BUG-21/22: money-book phrases ("show my messages", "any spam messages today") look like message questions but are about
            // the money book: never answered with a notification count.
            unlock("money-book", c -> com.example.voiceassistant.features.ledger.LedgerIntent.parse(c) != null, false, TA_MONEY, EN_MONEY),
            // "did anyone call me while I was away" runs the whole "what did I miss" summary, which reads messages.
            unlock("missed-summary", c -> has(MISSED_SUMMARY, c), false,
                    "முழு சுருக்கம் உங்கள் செய்திகளைப் படிக்கும், அதனால் அது அன்லாக் செய்த பிறகுதான்.",
                    "The full catch-up reads your messages, so it waits until the phone is unlocked."),
            safe("call-question", c -> has(CALL_QUESTION, c)),
            new Rule("email-question", c -> has(MESSAGE_QUESTION, c) && !reads(c) && has(MAIL, c), Verdict.MESSAGE_COUNT, null, false, null, null),
            new Rule("message-question", c -> has(MESSAGE_QUESTION, c) && !reads(c), Verdict.MESSAGE_COUNT, Verdict.SAFE, false, null, null),
            unlock("send", c -> has(SEND, c), true, TA_SEND, EN_SEND),
            unlock("call", c -> has(CALL, c), true, "லாக் ஆன போனில் இருந்து அழைக்க மாட்டேன், அவசர எண்கள் மட்டும்.",
                    "I won't place calls from a locked phone, only emergency numbers."),
            // Alarms and timers after sending ("text Ravi to set an alarm" sends), before settings ("turn off my alarm").
            safe("alarm-timer", c -> has(ALARM_TIMER, c)),
            safe("torch", c -> has(TORCH, c)),
            safe("media-control", c -> has(MEDIA_CONTROL, c)),
            unlock("read-email", c -> reads(c) && has(MAIL, c), false, TA_READ, EN_READ),
            new Rule("read-chat", c -> reads(c) && has(CHAT_WORD, c), Verdict.UNLOCK, Verdict.SAFE, false, TA_READ, EN_READ),
            unlock("read-other", LockPolicy::reads, false, TA_READ, EN_READ),
            // Settings and deleting before money and private: "delete my last note" acts (it asks again after the unlock).
            unlock("settings", c -> has(SETTINGS, c), true, "லாக் ஆக இருக்கும்போது போன் அமைப்புகளை மாற்றவோ எதையும் அழிக்கவோ மாட்டேன்.",
                    "I won't change phone settings or delete anything while the phone is locked."),
            unlock("money", c -> has(MONEY, c), false, TA_MONEY, EN_MONEY),
            unlock("private", c -> has(PRIVATE, c), false, "அது உங்கள் தனிப்பட்ட விவரம், லாக் ஆன போனில் சொல்ல மாட்டேன்.",
                    "That's your private information, so I won't say it on a locked phone."),
            unlock("open", c -> has(OPEN, c), true, "லாக் ஸ்கிரீனின் மேல் ஆப்களையோ கேமராவையோ திறக்க முடியாது.",
                    "I can't open apps or the camera over the lock screen."),
            // "play Ilaiyaraaja songs" opens a music app.
            unlock("play-music", c -> c.startsWith("play "), true, "பாட்டு போட ஒரு ஆப்பைத் திறக்க வேண்டும், அதற்கு போன் அன்லாக் ஆக வேண்டும்.",
                    "Playing that opens a music app, which needs the phone unlocked."),
            safe("general", c -> true)));

    /** What the gate decided for one command: the row and its verdict under the user's setting. */
    public static final class Decision {
        public final Rule rule;
        public final Verdict verdict;

        Decision(Rule rule, Verdict verdict) {
            this.rule = rule;
            this.verdict = verdict;
        }

        /**
         * The honest refusal for an {@link Verdict#UNLOCK}: why, then what is safe. "I won't talk about your money or bank details on a
         * locked phone. Unlock and I'll carry on, or ask me the time, the weather or a timer."
         */
        public String unlockLine(boolean tamil) {
            String why = tamil ? rule.reasonTa : rule.reasonEn;
            if (why == null) why = tamil ? "அதற்கு போன் அன்லாக் ஆக வேண்டும்." : "That needs the phone unlocked.";
            return why + (tamil ? " அன்லாக் செய்தால் தொடர்கிறேன், அல்லது நேரம், வானிலை, டைமர் கேளுங்கள்."
                    : " Unlock and I'll carry on, or ask me the time, the weather or a timer.");
        }

        /** Said when the phone is unlocked and the held command runs: read-only runs now; anything that acts asks again first. */
        public String resumeLine(boolean tamil) {
            return rule.acts ? (tamil ? "அன்லாக் ஆனது." : "Unlocked.")
                    : (tamil ? "அன்லாக் ஆனது, இப்போது செய்கிறேன்." : "Unlocked, doing it now.");
        }

        /** One line for the debug state report: tells BLOCKED-LOCK apart from a real failure. */
        public String describe() {
            return "lock-policy class=" + rule.cls + " verdict=" + verdict + (rule.acts ? " acts" : "");
        }
    }

    private static final Rule EMPTY = safe("empty", c -> true);

    /**
     * @param command            the routed command: English, lower-case, punctuation stripped
     * @param readMessagesOnLock the user's "read messages on the lock screen" setting
     */
    public static Decision decide(String command, boolean readMessagesOnLock) {
        String c = command == null ? "" : command.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ");
        if (c.isEmpty()) return new Decision(EMPTY, Verdict.SAFE);
        for (Rule r : TABLE) {
            if (r.when.test(c)) return new Decision(r, r.verdict(readMessagesOnLock));
        }
        return new Decision(EMPTY, Verdict.SAFE); // unreachable: "general" matches everything
    }

    public static Verdict classify(String command, boolean readMessagesOnLock) {
        return decide(command, readMessagesOnLock).verdict;
    }

    /** Whether the command can run while locked without anything held back. */
    public static boolean safe(String command, boolean readMessagesOnLock) {
        return classify(command, readMessagesOnLock) == Verdict.SAFE;
    }

    /** For the debug state report (NEEDS-voice V5): "lock-policy class=money verdict=UNLOCK" for a phrase. */
    public static String explain(String command, boolean readMessagesOnLock) {
        return decide(command, readMessagesOnLock).describe();
    }
}
