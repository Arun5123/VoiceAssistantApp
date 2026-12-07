package com.example.voiceassistant.features.persona;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Persona, tour and help phrases (pure Java; normalized English in, null when not ours). Everything is anchored on the
 * whole sentence, so "I'm a bit sad", "help me send a message" and "what can you do on the lock screen" are left alone.
 */
public final class PersonaIntent {
    public enum Type { SET, SHOW, TOUR, HELP_ALL, HELP_TOPIC, NEW, TIP, HOWTO }

    public final Type type;
    public final int persona;
    public final boolean on;
    /** The topic of HELP_TOPIC or the query of HOWTO. */
    public final String text;

    private PersonaIntent(Type type, int persona, boolean on, String text) {
        this.type = type;
        this.persona = persona;
        this.on = on;
        this.text = text == null ? "" : text;
    }

    private static PersonaIntent of(Type t) {
        return new PersonaIntent(t, 0, true, "");
    }

    private static final String LEAD = "^(?:ok |okay |hey |please |so |jarvis )*";
    private static final String TRAIL = "(?: jarvis| please)?$";

    private static final Pattern DEV = Pattern.compile(LEAD + "(?:i am|i'm|im|i work as|i am working as) (?:a |an )?(?:software |java |android |web |backend |frontend |full stack |mobile )?"
            + "(?:developer|programmer|coder|software engineer)(?: by profession| for a living)?" + TRAIL
            + "|" + LEAD + "i (?:write code|code)(?: for a living)?" + TRAIL
            + "|" + LEAD + "(?:set me up|set this up|treat me|switch to|turn on|enable) (?:as )?(?:a |an |the )?(?:developer|programmer)(?: mode| profile)?" + TRAIL);
    private static final Pattern TRADER = Pattern.compile(LEAD + "(?:i am|i'm|im|i work as) (?:a |an )?(?:stock |day |share |options |intraday |swing |full time )?(?:trader|investor)" + TRAIL
            + "|" + LEAD + "i (?:trade|invest) (?:in )?(?:stocks|shares|the stock market|options|the market)" + TRAIL
            + "|" + LEAD + "i(?:'m| am) into (?:trading|stocks|the stock market|investing)" + TRAIL
            + "|" + LEAD + "(?:set me up|set this up|treat me|switch to|turn on|enable) (?:as )?(?:a |an |the )?(?:trader|investor)(?: mode| profile)?" + TRAIL);
    private static final Pattern SIMPLE = Pattern.compile(LEAD + "(?:keep it simple|make it simple(?: for me)?|make it easy(?: for me)?|keep things simple|keep it easy)" + TRAIL
            + "|" + LEAD + "i can(?:'t|not) read(?: or write| and write)?(?: well| properly)?" + TRAIL
            + "|" + LEAD + "i (?:don't|do not) (?:read|write)(?: or write| and write)? well" + TRAIL
            + "|" + LEAD + "i(?:'m| am) not good at (?:reading|reading and writing|reading or writing)" + TRAIL
            + "|" + LEAD + "(?:set me up|switch to|turn on|enable) (?:as )?(?:a )?(?:simple|easy)(?: mode| profile| person)?" + TRAIL);
    private static final Pattern OFF = Pattern.compile(LEAD + "(?:i am not|i'm not|im not|i am no longer|i'm no longer) (?:a |an )?(?:software |java |android )?(?:(developer|programmer|coder)|(trader|investor))(?: anymore| any more)?" + TRAIL
            + "|" + LEAD + "(?:turn off|disable|remove|stop|switch off) (?:the )?(?:(developer|programmer)|(trader|investor)) (?:mode|profile)" + TRAIL
            + "|" + LEAD + "i (?:no longer|don't|do not) (?:(code|write code)|(trade))(?: anymore| any more)?" + TRAIL);
    /** "I don't need simple mode anymore", "I'm not using simple mode any more": persona SIMPLE off (easy's own "stop speaking simply" is synced in EasyStore). */
    private static final Pattern SIMPLE_OFF = Pattern.compile(LEAD + "(?:i (?:don't|do not|dont) need (?:the )?(?:simple|easy)(?: mode| words| talk)?(?: any ?more| now)?"
            + "|i(?:'m| am|m) not (?:using|in|on) (?:the )?(?:simple|easy)(?: mode| words| talk)?(?: any ?more| now)?"
            + "|i(?:'m| am|m) (?:not|no longer) (?:simple|easy)(?: any ?more)?"
            + "|i (?:don't|do not|dont) (?:want|use|like) (?:the )?(?:simple|easy)(?: mode| words| talk)?(?: any ?more)?"
            + "|(?:turn off|disable|remove|switch off|stop|cancel|quit|exit) (?:the )?(?:simple|easy)(?: mode| profile| words| talk)"
            + "|(?:stop|quit) (?:speaking|talking|answering|replying) (?:to me )?(?:simply|in simple words)"
            + "|(?:speak|talk|answer|reply) (?:to me )?(?:normally|in normal words|in the normal way))" + TRAIL);
    private static final Pattern SHOW = Pattern.compile(LEAD + "(?:what|which) (?:profile|profiles|persona|personas) (?:am i|do i have|is set|are on|have i chosen)(?: set up)?(?: as)?" + TRAIL
            + "|" + LEAD + "what am i set up as" + TRAIL + "|" + LEAD + "(?:show|list|tell me) my (?:profile|profiles|persona|personas)" + TRAIL);
    private static final Pattern TOUR = Pattern.compile(LEAD + "(?:give me|take|start|begin|do|show me|i want|i would like) (?:me )?(?:on )?(?:a |an |the )?(?:quick |short |voice |one minute |1 minute )?(?:tour|walkthrough|walk through|introduction|intro)"
            + "(?: of (?:jarvis|the app|you|everything))?" + TRAIL
            + "|" + LEAD + "show me around" + TRAIL + "|" + LEAD + "(?:get|help me get) started" + TRAIL + "|" + LEAD + "how (?:do i|to) get started" + TRAIL
            + "|" + LEAD + "(?:set me up|set up jarvis|set up my profile)" + TRAIL);
    private static final Pattern HELP_ALL = Pattern.compile(LEAD + "(?:what (?:all )?can you do(?: for me)?|what are you able to do|what are your (?:features|skills|abilities|commands|powers)|what can you help me with"
            + "|what do you do|show me what you can do|tell me what you can do|what all do you know|how can you help me|what are the things you can do|help|help menu|show help)" + TRAIL);
    private static final Pattern HELP_TOPIC = Pattern.compile(LEAD + "(?:what (?:all )?can you do|how can you help me|what are your features|tell me what you can do|show me what you can do) "
            + "(?:for|with|about|in|regarding|on|to help with|related to) (?:me )?(?:with |in |for )?(.+?)" + TRAIL
            + "|" + LEAD + "(?:what can i do with you for|what can i ask you about|what can i ask you for) (.+?)" + TRAIL
            + "|" + LEAD + "help (?:me )?with (.+?)" + TRAIL);
    private static final Pattern NEW = Pattern.compile(LEAD + "(?:show|tell|teach) me something new(?: about you| you can do)?" + TRAIL
            + "|" + LEAD + "something new" + TRAIL + "|" + LEAD + "(?:teach|show) me a (?:new )?(?:trick|command|feature|thing you can do)" + TRAIL
            + "|" + LEAD + "what else can you do" + TRAIL + "|" + LEAD + "surprise me with (?:a |an )?(?:trick|feature|command)" + TRAIL);
    private static final Pattern TIP = Pattern.compile(LEAD + "(?:tip of the day|today'?s tip|give me a tip|tip for today|daily tip|any tips|give me a jarvis tip|a quick tip|one tip|jarvis tip|what'?s today'?s tip)" + TRAIL);
    private static final Pattern HOWTO = Pattern.compile(LEAD + "how (?:do|can|would|should) i (?:ask|tell) you (?:to |for |about )(.+?)" + TRAIL
            + "|" + LEAD + "how do i (.+?) with you" + TRAIL
            + "|" + LEAD + "what (?:do|should|can) i say to (?:ask you to |get you to |make you )(.+?)" + TRAIL
            + "|" + LEAD + "how (?:do|can) i get you to (.+?)" + TRAIL
            + "|" + LEAD + "what(?:'s| is) the command (?:for|to) (.+?)" + TRAIL
            + "|" + LEAD + "which command (?:for|to) (.+?)" + TRAIL
            + "|" + LEAD + "what (?:do|should) i say (?:if|when) i want (?:to )?(.+?)" + TRAIL);

    private static String first(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i).trim();
        return "";
    }

    public static PersonaIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim();
        if (c.isEmpty() || c.length() > 140) return null;
        Matcher m;
        if (OFF.matcher(c).matches()) {
            boolean dev = c.contains("developer") || c.contains("programmer") || c.contains("coder") || c.contains("code");
            return new PersonaIntent(Type.SET, dev ? Persona.DEVELOPER : Persona.TRADER, false, "");
        }
        if (SIMPLE_OFF.matcher(c).matches()) return new PersonaIntent(Type.SET, Persona.SIMPLE, false, "");
        if (DEV.matcher(c).matches()) return new PersonaIntent(Type.SET, Persona.DEVELOPER, true, "");
        if (TRADER.matcher(c).matches()) return new PersonaIntent(Type.SET, Persona.TRADER, true, "");
        if (SIMPLE.matcher(c).matches()) return new PersonaIntent(Type.SET, Persona.SIMPLE, true, "");
        if (SHOW.matcher(c).matches()) return of(Type.SHOW);
        if (TOUR.matcher(c).matches()) return of(Type.TOUR);
        if (NEW.matcher(c).matches()) return of(Type.NEW);
        if (TIP.matcher(c).matches()) return of(Type.TIP);
        if (HELP_ALL.matcher(c).matches()) return of(Type.HELP_ALL);
        if ((m = HOWTO.matcher(c)).matches()) {
            String q = first(m);
            return q.isEmpty() ? null : new PersonaIntent(Type.HOWTO, 0, true, q);
        }
        if ((m = HELP_TOPIC.matcher(c)).matches()) {
            String topic = first(m);
            if (topic.matches("(?:me|us|you|it|everything|all|anything)")) return of(Type.HELP_ALL);
            if (topic.contains("lock screen")) return null;
            // "what can you do about the rain" is a question for the web; only a known area, or "for"/"with", is ours.
            boolean loose = c.matches("help (?:me )?with .*") || c.matches(".* (?:about|regarding|on|in|related to) .*");
            if (loose && Catalogue.areaFor(topic) == null) return null;
            return new PersonaIntent(Type.HELP_TOPIC, 0, true, topic);
        }
        return null;
    }

    // ------------------------------------------------------------------ answers inside the tour

    /** The personas named in the tour's first question: a mask (0 = none), or -1 when the reply is not an answer. */
    public static int tourMask(String reply) {
        if (reply == null) return -1;
        String r = " " + reply.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z' ]", " ").replaceAll("\\s+", " ").trim() + " ";
        int mask = 0;
        boolean hit = false;
        if (r.matches(".* (?:all|all of them|all three|everything|both) .*")) return Persona.DEVELOPER | Persona.TRADER | Persona.SIMPLE;
        if (r.matches(".* (?:developer|developers|programmer|coder|software|dev) .*")) {
            mask |= Persona.DEVELOPER;
            hit = true;
        }
        if (r.matches(".* (?:trader|trading|stocks|stock|shares|investor|investing|market) .*")) {
            mask |= Persona.TRADER;
            hit = true;
        }
        if (r.matches(".* (?:simple|easy|simply|reading|read) .*")) {
            mask |= Persona.SIMPLE;
            hit = true;
        }
        if (hit) return mask;
        if (r.matches(".* (?:none|nothing|neither|no|nope|skip|normal|regular|everyone|just me|ordinary|usual) .*")) return 0;
        return -1;
    }

    /** In the tour: 1 = go on, 0 = stop, -1 = something else (runs as a command). */
    public static int tourStep(String reply) {
        if (reply == null) return -1;
        String r = " " + reply.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z' ]", " ").replaceAll("\\s+", " ").trim() + " ";
        if (r.matches(".* (?:next|continue|go on|go ahead|carry on|more|proceed|yes|yeah|yep|okay|ok|sure|please|ready) .*")) return 1;
        if (r.matches(".* (?:stop|enough|skip|finish|cancel|no|nope|later|end|quit|done|exit) .*")) return 0;
        return -1;
    }
}
