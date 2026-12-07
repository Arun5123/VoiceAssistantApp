package com.example.voiceassistant.features.world;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Voice phrases for the world-news feature. Input is the router's English command. Narrow on purpose: plain "news", "today's
 * news", "cricket news", "brief me", "daily brief", "morning brief" and "recap my day" belong to the news answers, the briefing
 * and the day plan and are never matched here.
 */
public final class WorldCommands {
    private WorldCommands() {}

    public enum Kind { KNOW, BREAKING, SECTION, BRIEF, BREAKING_ON, BREAKING_OFF, BRIEF_ON, BRIEF_OFF }

    public static final class Cmd {
        public final Kind kind;
        /** For SECTION: WORLD, INDIA or TN. */
        public final String place;

        Cmd(Kind kind, String place) {
            this.kind = kind;
            this.place = place;
        }
    }

    private static final String LEAD = "(?:please )?(?:(?:whats|what is|any|give me|tell me|read me|read out|read|show me|show|get me|check|"
            + "can you read|can you give me|play)(?: me)?(?: the| some| any)? )?";
    private static final String QUAL = "(?:latest |top |todays |current |recent )?";
    private static final String TAIL = "(?: today| now| right now)?$";

    private static final Pattern KNOW = Pattern.compile(
            "^(?:please )?(?:(?:open|show me|show|launch|start|go to|take me to) )?(?:the )?(?:know your world|know my world|know the world)"
                    + "(?: screen| page| app)?$|^(?:my |the )?world update$");
    private static final Pattern BREAKING = Pattern.compile(
            "^" + LEAD + "(?:any |is there any |are there any )?breaking (?:news|headlines|stories|updates?)" + TAIL);
    private static final Pattern BREAKING_WORDS = Pattern.compile("\\bbreaking (?:news |story |stories )?(?:alerts?|notifications?|pings?)\\b"
            + "|\\b(?:notify|alert|ping) me (?:about|of|on|when there is) breaking news\\b");
    private static final Pattern WORLD_BRIEF_WORDS = Pattern.compile(
            "\\b(?:world|evening|end of day|end of the day|9 pm|9pm|nine pm|9 oclock|night) (?:news )?brief\\b");
    private static final Pattern OFF = Pattern.compile("\\b(?:turn off|switch off|stop|disable|cancel|no more|dont|do not|mute|turn it off)\\b");
    private static final Pattern ON = Pattern.compile("\\b(?:turn on|switch on|enable|set up|schedule|notify me|alert me|ping me|send me|every evening|every night|every day|daily)\\b");
    private static final Pattern BRIEF = Pattern.compile(
            "^(?:please )?(?:(?:give me|tell me|read|play|whats|what is|get me|start) )?(?:the |my world )?"
                    + "(?:todays|todays world|evening|end of day|end of the day|night|world|world india and tamil nadu|world and india) "
                    + "(?:news )?brief" + TAIL
                    + "|^what happened (?:in the world |around the world |in india |in tamil nadu |in the news )?today$"
                    + "|^(?:whats|what is) (?:the )?(?:world )?(?:news )?summary (?:for )?today$");

    private static Pattern section(String place) {
        return Pattern.compile("^" + LEAD + QUAL + "(?:" + place + ") (?:news|headlines|updates?)" + TAIL
                + "|^" + LEAD + QUAL + "(?:news|headlines|updates?) (?:from|in|of) (?:" + place + ")" + TAIL
                + "|^(?:whats|what is) (?:happening|going on|new) (?:in|around) (?:" + place + ")" + TAIL);
    }

    private static final Pattern TN = section("tamil nadu|tamilnadu");
    private static final Pattern INDIA = section("india");
    private static final Pattern WORLD = section("the world|world|around the world");

    /** The command, or null for anything else. */
    public static Cmd parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).replace("’", "").replace("'", "").replaceAll("[?!.,]", " ")
                .replaceAll("\\s+", " ").trim();
        if (c.isEmpty() || c.split(" ").length > 12) return null;
        if (BREAKING_WORDS.matcher(c).find()) {
            if (OFF.matcher(c).find()) return new Cmd(Kind.BREAKING_OFF, null);
            return new Cmd(Kind.BREAKING_ON, null);
        }
        if (WORLD_BRIEF_WORDS.matcher(c).find() && (OFF.matcher(c).find() || ON.matcher(c).find())) {
            return new Cmd(OFF.matcher(c).find() ? Kind.BRIEF_OFF : Kind.BRIEF_ON, null);
        }
        if (KNOW.matcher(c).find()) return new Cmd(Kind.KNOW, null);
        if (BREAKING.matcher(c).find()) return new Cmd(Kind.BREAKING, null);
        if (TN.matcher(c).find()) return new Cmd(Kind.SECTION, WorldItem.TN);
        if (INDIA.matcher(c).find()) return new Cmd(Kind.SECTION, WorldItem.INDIA);
        if (WORLD.matcher(c).find()) return new Cmd(Kind.SECTION, WorldItem.WORLD);
        if (BRIEF.matcher(c).find()) return new Cmd(Kind.BRIEF, null);
        return null;
    }
}
