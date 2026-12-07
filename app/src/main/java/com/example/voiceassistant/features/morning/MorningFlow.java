package com.example.voiceassistant.features.morning;

import com.example.voiceassistant.assist.GreetingFlow;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.List;
import java.util.TimeZone;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * The talking morning as a conversation: "Good morning, Arun! Did you sleep well?" -> a reaction
 * (a bad night gets sympathy and an early-night suggestion) -> "Here's your day: ..." -> "Shall I
 * tell you the weather?" -> on no, today's Thirukkural if the greeting hasn't given it yet. "Stop"
 * or "that's all" ends it kindly; another request ("tell me a joke") runs as a new command.
 * Everything Android (calendar, settings, running commands) comes in through {@link Plan}, so the
 * whole flow runs in plain JVM tests.
 */
final class MorningFlow {
    private MorningFlow() {}

    static final String WEATHER_COMMAND = "what's the weather";
    static final String KURAL_COMMAND = "today's thirukkural";

    private static final Pattern WEATHER = TextMatcher.keywords("weather", "forecast", "tell me", "go on", "go ahead",
            "வானிலை");
    private static final Pattern KURAL = TextMatcher.keywords("kural", "thirukkural", "read it", "tell me", "go on",
            "குறள்");
    private static final Pattern NOT_NOW = TextMatcher.keywords("not now", "later", "skip", "no need", "not needed",
            "i'm good", "im good", "பிறகு", "வேண்டாம்");
    /** "stop", "that's all": the user wants Jarvis to stop talking, so no more offers. */
    private static final Pattern ENOUGH = Pattern.compile("^(?:(?:ok|okay|no|alright)\\s+)?(?:stop|cancel|bye|goodbye|"
            + "that's all|thats all|that is all|enough|nothing|leave it|never mind|nevermind|be quiet|quiet|shut up|"
            + "போதும்|நிறுத்து|பை)(?:\\s+(?:it|now|please|jarvis|thanks|thank you|for now))*$");
    /**
     * A different request instead of an answer: "tell me a joke" or "read my messages" (which
     * SpeechProcessor would otherwise take as yes, echoing "Shall I tell / read ...?"), "what's
     * the weather in Delhi", "call Ravi". These run as new commands.
     */
    private static final Pattern OTHER_REQUEST = Pattern.compile("^(?:(?:yes|yeah|ok|okay|sure|please|first|actually|"
            + "and|but|wait|hey|jarvis|just|instead|then)\\s+)*(?:(?:"
            + "what|what's|whats|who|who's|where|when|why|how|which|is|are|will|can|could|does|did|do(?!\\s+(?:it|that|so)\\b)|"
            + "call|play|open|send|message|text|whatsapp|set|remind|turn|switch|search|navigate|show|start|take|add|"
            + "delete|check|translate|book|pay|find|note|save|record)\\b"
            + "|tell me (?!(?:the |about the |today's |todays )?(?:weather|forecast|kural|thirukkural|it|that|please|now)\\b)\\S"
            + "|read (?!(?:it|that|this|out|please|now|the kural|the thirukkural|today's|todays|kural|thirukkural)\\b)\\S)");

    /** Loads today's events; hands back null when the calendar can't be read. Calls back on the main thread. */
    interface Agenda {
        void load(Consumer<List<MorningText.Event>> ready);
    }

    /** What the flow needs from the phone. */
    static final class Plan {
        /** The owner's name from Settings, or "". */
        String name = "";
        /** Ask "Did you sleep well?" (false when the greeting already asked how they are today). */
        boolean askSleep = true;
        /** Offer today's Thirukkural when the weather is declined (false when the greeting already gave it). */
        boolean offerKural = true;
        Agenda agenda = ready -> ready.accept(null);
        /** Runs "what's the weather" as if said; null: no offers, just the day. */
        GreetingFlow.CommandRunner runner;
        TimeZone tz = TimeZone.getDefault();
    }

    static void start(Conversation c, Plan p) {
        String hello = c.t("காலை வணக்கம்" + (p.name.isEmpty() ? "" : " " + p.name) + "!",
                "Good morning" + (p.name.isEmpty() ? "" : ", " + p.name) + "!");
        if (!p.askSleep) {
            day(c, p, hello);
            return;
        }
        c.ask(hello + c.t(" நன்றாகத் தூங்கினீர்களா?", " Did you sleep well?"), reply -> {
            if (enough(reply)) {
                c.say(c.t("சரி. ", "Okay. ") + bye(c, p), false, null);
                return true;
            }
            MorningText.Sleep s = MorningText.sleep(reply);
            if (s == null && c.isNo(reply)) s = MorningText.Sleep.BADLY;
            if (s == null && c.isYes(reply)) s = MorningText.Sleep.WELL;
            if (s == null) return false; // "call Ravi": a command, not an answer
            day(c, p, reaction(c, s, p.name));
            return true;
        });
    }

    /** What Jarvis says to "slept well / so-so / badly". */
    static String reaction(Conversation c, MorningText.Sleep s, String name) {
        switch (s) {
            case WELL:
                return c.t("அருமை! நல்ல தூக்கம் நாள் முழுவதையும் நன்றாக்கும்.",
                        "Wonderful! A good night's sleep makes the whole day better.");
            case OKAY:
                return c.t("சரி, நாள் போகப் போக உற்சாகம் வரும்.", "Okay. Hopefully the day perks you up.");
            default:
                return c.t("அச்சச்சோ, கேட்க வருத்தமாக இருக்கிறது" + (name.isEmpty() ? "" : " " + name)
                                + ". இன்று நிதானமாக இருங்கள், இன்றிரவு கொஞ்சம் சீக்கிரம் தூங்கப் பாருங்கள்.",
                        "Oh, I'm sorry to hear that" + (name.isEmpty() ? "" : ", " + name)
                                + ". Go easy on yourself today, and maybe try an early night tonight.");
        }
    }

    /** "<lead> Here's your day: ... Shall I tell you the weather?" */
    private static void day(Conversation c, Plan p, String lead) {
        p.agenda.load(events -> {
            String text = lead + " " + MorningText.day(events, p.tz, c.tamil());
            if (p.runner == null) {
                c.say(text + " " + bye(c, p), false, null);
                return;
            }
            c.ask(text + " " + c.t("வானிலையைச் சொல்லட்டுமா?", "Shall I tell you the weather?"),
                    reply -> answer(c, p, reply, WEATHER, WEATHER_COMMAND, () -> kuralOrBye(c, p)));
        });
    }

    private static void kuralOrBye(Conversation c, Plan p) {
        if (!p.offerKural) {
            c.say(c.t("சரி. ", "Okay. ") + bye(c, p), false, null);
            return;
        }
        c.ask(c.t("சரி. இன்றைய திருக்குறளைச் சொல்லட்டுமா?", "Okay. Shall I read today's Thirukkural?"),
                reply -> answer(c, p, reply, KURAL, KURAL_COMMAND,
                        () -> c.say(c.t("சரி. ", "Alright. ") + bye(c, p), false, null)));
    }

    /**
     * An answer to "Shall I tell you the weather / read the Thirukkural?": yes runs {@code command},
     * no runs {@code declined}, "stop" says goodbye, anything else is a new command (false).
     */
    private static boolean answer(Conversation c, Plan p, String reply, Pattern topic, String command, Runnable declined) {
        if (enough(reply)) {
            c.say(c.t("சரி. ", "Okay. ") + bye(c, p), false, null);
            return true;
        }
        if (isOtherRequest(reply)) return false; // "tell me a joke", "call Ravi": not an answer
        if (c.isYes(reply) || (!c.isNo(reply) && TextMatcher.contains(reply, topic))) {
            p.runner.run(command);
            return true;
        }
        if (c.isNo(reply) || TextMatcher.contains(reply, NOT_NOW)) {
            declined.run();
            return true;
        }
        return false; // they asked something else instead
    }

    /** "stop", "that's all", "bye": no more offers. */
    static boolean enough(String reply) {
        return reply != null && ENOUGH.matcher(reply.trim().toLowerCase(java.util.Locale.ROOT)).matches();
    }

    /** "tell me a joke", "read my messages", "what's the time": a new request, not a yes or no. */
    static boolean isOtherRequest(String reply) {
        return reply != null && OTHER_REQUEST.matcher(reply.trim().toLowerCase(java.util.Locale.ROOT)).find();
    }

    private static String bye(Conversation c, Plan p) {
        return tip(c) + c.t("இனிய நாளாக அமையட்டும்" + (p.name.isEmpty() ? "" : " " + p.name) + "!",
                "Have a lovely day" + (p.name.isEmpty() ? "" : ", " + p.name) + "!");
    }

    /** One short "did you know you can ..." line a day, before the goodbye; nothing if it fails. */
    private static String tip(Conversation c) {
        try {
            String t = com.example.voiceassistant.features.persona.PersonaFeature.todayTip(c.context(), c.tamil());
            return t == null || t.trim().isEmpty() ? "" : t.trim() + " ";
        } catch (RuntimeException e) {
            return "";
        }
    }
}
