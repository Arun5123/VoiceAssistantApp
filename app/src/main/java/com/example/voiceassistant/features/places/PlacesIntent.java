package com.example.voiceassistant.features.places;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides whether an (English, normalized) utterance is a location command and pulls out its
 * parts. Pure Java so the phrasings are unit-tested; deliberately narrow so it doesn't steal
 * reminders, web questions or app commands.
 */
public final class PlacesIntent {
    public enum Kind { WHERE_AM_I, NAVIGATE, NAVIGATE_HOME, NAVIGATE_THERE, SET_HOME, DISTANCE, NEARBY, SHARE }

    /** Placeholder origin/destination meaning the user's saved home. */
    public static final String HOME = "\u0000home";

    public final Kind kind;
    /** NAVIGATE / DISTANCE / SET_HOME: the place as spoken (or {@link #HOME}). */
    public final String destination;
    /** DISTANCE: where from, or null for the user's current location. */
    public final String origin;
    /** NEARBY: what to look for. */
    public final PlaceCategory category;
    /** DISTANCE: the user asked how long rather than how far. */
    public final boolean travelTime;
    /** NEARBY: "navigate to the nearest X" - go straight to the closest one. */
    public final boolean navigateNow;
    /** SHARE: the contact as spoken ("" when not said). */
    public final String contact;

    private PlacesIntent(Kind kind, String destination, String origin, PlaceCategory category,
                         boolean travelTime, boolean navigateNow, String contact) {
        this.kind = kind;
        this.destination = destination;
        this.origin = origin;
        this.category = category;
        this.travelTime = travelTime;
        this.navigateNow = navigateNow;
        this.contact = contact;
    }

    private static PlacesIntent of(Kind kind) {
        return new PlacesIntent(kind, null, null, null, false, false, null);
    }

    // Commands that belong to other features even when they mention a place.
    private static final Pattern BLOCK = Pattern.compile(
            "\\b(?:remind|reminder|reminders|alarm|timer|note down|take a note|make a note|write down|remember that"
                    + "|calendar|weather|temperature|forecast|rain|raining|news|translate|meaning of)\\b");
    private static final Pattern PRICE = Pattern.compile("\\b(?:price|prices|rate|rates|cost|costs)\\b");

    private static final Pattern LEADING = Pattern.compile(
            "^(?:(?:hey|ok|okay|hi) )?(?:jarvis )?(?:please )?(?:(?:can|could|will|would) you (?:please )?)?(?:please )?");
    private static final Pattern TRAILING = Pattern.compile("(?: please| for me| sir| jarvis)+$");

    private static final String LOCATION = "(?:my )?(?:current |live |exact |present |gps )?location(?: details| link)?";
    private static final Pattern SHARE_1 = Pattern.compile(
            "^(?:share|send|forward|text|whatsapp|message|sms) " + LOCATION + "(?: (?:with|to) (.+))?$");
    private static final Pattern SHARE_2 = Pattern.compile(
            "^(?:share|send|forward|text|whatsapp|message|sms) (.+?) my (?:current |live |exact |present )?location$");
    private static final Pattern SHARE_3 = Pattern.compile(
            "^(?:send|tell|text|whatsapp) (.+?) where i am(?: now| right now)?$");
    private static final Pattern SHARE_4 = Pattern.compile(
            "^(?:share|send) where i am(?: (?:with|to) (.+))?$");
    private static final Pattern APP_SUFFIX = Pattern.compile(
            " (?:on|via|through|using|in|by|over) (?:whatsapp|telegram|signal|teams|sms|text|text message|message)$");

    private static final Pattern WHERE_AM_I = Pattern.compile(
            "^(?:tell me |show me )?(?:where am i|where are we|where i am|what is my (?:current |exact |present )?location"
                    + "|what's my (?:current |exact |present )?location|whats my (?:current |exact |present )?location"
                    + "|my (?:current |exact |present )?location|current location|what is my current address"
                    + "|what's my current address|my current address|what is this place|what's this place|whats this place"
                    + "|(?:which|what) (?:area|place|city|town|street|locality|village|road) (?:is this|am i in|are we in|am i at|is it)"
                    + "|(?:which|what) (?:area|place|city|town|street|locality|village|road) i am in)"
                    + "(?: now| right now| currently| exactly)?$");
    private static final String[] WHERE_TAMIL = {"நான் எங்கே இருக்கிறேன்", "நான் எங்க இருக்கேன்", "நான் எங்கு இருக்கிறேன்",
            "என் இருப்பிடம்", "இது எந்த இடம்", "இது எந்த ஏரியா", "நான் இருக்கும் இடம்"};

    private static final Pattern SET_HOME_1 = Pattern.compile(
            "^(?:set|save|change|update|make) (?:my )?home(?: address| location)? (?:to|as|is) (?:at |in )?(.+)$");
    private static final Pattern SET_HOME_2 = Pattern.compile(
            "^(?:set|save|make) (.+?) as (?:my )?home(?: address| location)?$");
    private static final Pattern SET_HOME_3 = Pattern.compile(
            "^my home(?: address)? is (?:at |in )?(.+)$");

    // Leads that are unmistakably navigation may skip "to" ("navigate chennai airport").
    private static final String NAV_STRONG = "(?:navigate|start navigation|start navigating)";
    // Everyday words ("take me a selfie", "navigation bar", "guide me through it") need "to".
    private static final String NAV_WEAK = "(?:navigation|get (?:me )?directions|give me directions"
            + "|show (?:me )?(?:the )?directions|directions|show (?:me )?(?:the )?(?:way|route)|(?:the )?route"
            + "|take me|drive me|guide me)";
    private static final String NAV_REACH = "(?:how (?:do|can|should) (?:i|we) (?:get|go) to|how (?:do|can|should) (?:i|we) reach"
            + "|how to (?:get|go) to|how to reach)";
    private static final String NAV_LEAD = "(?:" + NAV_STRONG + "|" + NAV_WEAK + "|" + NAV_REACH + ")";
    private static final Pattern NAVIGATE = Pattern.compile(
            "^(?:" + NAV_STRONG + "(?: (?:to|for|towards|till|up to))?"
                    + "|" + NAV_WEAK + " (?:to|towards|till|up to)"
                    + "|" + NAV_REACH + ") (.+)$");
    /** Words that show the "place" is a screen, a person or a service rather than somewhere to drive. */
    private static final Pattern NOT_PLACE_WORDS = Pattern.compile(
            "\\b(?:settings|screen|menu|page|tab|app|apps|folder|file|files|level|levels|mode|option|options|website"
                    + "|customer care|customer service|helpline|support|followers|subscribers|sleep|bed)\\b"
                    + "|^(?:you|him|her|them|me|us|it|this|that)\\b");
    private static final Pattern HOME_WORDS = Pattern.compile("^(?:my |our )?(?:home|house|place|residence)$");
    private static final Pattern THERE_WORDS = Pattern.compile("^(?:there|that place|it|that location|the same place)$");
    private static final Set<String> NOT_PLACES = new HashSet<>(Arrays.asList(
            "back", "home screen", "the home screen", "settings", "the settings", "top", "the top", "bottom",
            "the bottom", "previous page", "the previous page", "next page", "the next page", "recent apps",
            "recents", "notifications", "the notifications", "inbox", "my inbox", "app", "the app", "website",
            "the website", "next song", "the next song", "next", "sleep", "bed", "main menu", "menu",
            "the main menu", "home page", "the home page", "camera", "the camera", "gallery", "the gallery",
            // apps: "take me to youtube" means open the app, not drive there
            "youtube", "whatsapp", "instagram", "facebook", "gmail", "google", "play store", "the play store",
            "spotify", "telegram", "chrome", "google maps", "maps"));
    private static final Pattern NAV_FILLER = Pattern.compile(
            "(?: (?:now|right now|immediately|from here|from my location|by car|by bike|on bike|by road"
                    + "|(?:using|on|in|with|via) (?:google )?maps?))+$");

    private static final Pattern NEAR = Pattern.compile(
            "\\b(?:nearest|nearby|near by|near me|near here|near my location|near to me|closest|around me|around here"
                    + "|close by|close to me|in my area|around my area|in this area|nearer|near my place)\\b"
                    + "|அருகில்|அருகே|அருகாமை|பக்கத்தில்|பக்கத்துல|கிட்ட");

    private static final Pattern DIST_1 = Pattern.compile(
            "^(?:what is |what's |whats |tell me |find |check |show )?(?:the |me the )?(?:road |driving |travel |total |exact )?"
                    + "distance (?:(?:by road )?)(.+)$");
    private static final Pattern DIST_2 = Pattern.compile(
            "^how far (?:away )?(?:is it|it is|will it be|is|are)(?: (?:to|till|up to))? (.+?)(?: away)?$");
    private static final Pattern DIST_3 = Pattern.compile("^how far am i from (.+)$");
    private static final Pattern DIST_4 = Pattern.compile(
            "^how (?:many|much) (kilometers|kilometres|km|kms|miles|hours)(?: is it| does it take| will it take| it takes)?"
                    + "(?: to (?:drive|travel|go|ride)(?: to| till| up to)?| to get to| to reach| to| till| up to) (.+)$");
    private static final Pattern TIME_1 = Pattern.compile(
            "^how long(?: will| does| would)?(?: it)?(?: take)?(?: me| us)?(?: to)? "
                    + "(?:(?:drive|travel|go|ride|commute)(?: to| till| up to)?|get to|reach) (.+)$");
    private static final Pattern TIME_2 = Pattern.compile(
            "^how long (?:is|will be|would be) the (?:drive|journey|trip|ride|travel|bus ride) (.+)$");
    private static final Pattern TIME_3 = Pattern.compile(
            "^(?:what is |what's |whats )?(?:the )?(?:travel|driving|journey|drive) time (.+)$");
    private static final Set<String> NOT_DESTINATIONS = new HashSet<>(Arrays.asList(
            "moon", "the moon", "sun", "the sun", "mars", "venus", "jupiter", "saturn", "mercury", "pluto", "neptune",
            "uranus", "earth", "the earth", "space", "the space", "the universe", "universe", "the stars",
            "the nearest star", "it", "that", "this", "there", "here", "the horizon", "heaven", "the sky", "sky"));
    private static final Pattern NOT_DESTINATION_WORDS = Pattern.compile(
            "\\b(?:moon|sun|planet|planets|star|stars|galaxy|orbit|light years?|universe|satellite)\\b");
    private static final Pattern HERE = Pattern.compile(
            "^(?:here|my location|my current location|current location|me|where i am|my place|this place)$");

    /** Returns null when the command isn't a location command. */
    public static PlacesIntent parse(String command) {
        if (command == null) return null;
        String c = clean(command);
        if (c.isEmpty() || BLOCK.matcher(c).find()) return null;

        PlacesIntent share = share(c);
        if (share != null) return share;

        if (WHERE_AM_I.matcher(c).matches()) return of(Kind.WHERE_AM_I);
        for (String w : WHERE_TAMIL) if (c.contains(w)) return of(Kind.WHERE_AM_I);

        PlacesIntent setHome = setHome(c);
        if (setHome != null) return setHome;

        PlacesIntent nearby = nearby(c);
        if (nearby != null) return nearby;

        PlacesIntent nav = navigate(c);
        if (nav != null) return nav;

        return distance(c);
    }

    static String clean(String command) {
        String c = command.toLowerCase(java.util.Locale.ROOT).replaceAll("[?!,]", " ").replaceAll("\\s+", " ").trim();
        c = LEADING.matcher(c).replaceFirst("");
        c = TRAILING.matcher(c).replaceFirst("");
        return c.trim();
    }

    private static PlacesIntent share(String c) {
        String contact = null;
        boolean matched = false;
        for (Pattern p : new Pattern[]{SHARE_1, SHARE_2, SHARE_3, SHARE_4}) {
            Matcher m = p.matcher(stripAppSuffix(c));
            if (m.matches()) {
                matched = true;
                contact = m.groupCount() >= 1 ? m.group(1) : null;
                break;
            }
        }
        if (!matched) return null;
        contact = contact == null ? "" : contact.replaceFirst("^(?:to|with) ", "").trim();
        // "tell me where i am" is a where-am-I question, not a share with "me"
        if (contact.matches("(?:me|us|myself)")) return null;
        if (contact.matches("(?:everyone|everybody|someone|somebody|anyone)")) contact = "";
        return new PlacesIntent(Kind.SHARE, null, null, null, false, false, contact);
    }

    static String stripAppSuffix(String c) {
        return APP_SUFFIX.matcher(c).replaceFirst("").trim();
    }

    private static PlacesIntent setHome(String c) {
        for (Pattern p : new Pattern[]{SET_HOME_1, SET_HOME_2, SET_HOME_3}) {
            Matcher m = p.matcher(c);
            if (m.matches()) {
                String place = m.group(1).trim();
                if (place.isEmpty() || THERE_WORDS.matcher(place).matches()) return null;
                return new PlacesIntent(Kind.SET_HOME, place, null, null, false, false, null);
            }
        }
        return null;
    }

    private static PlacesIntent nearby(String c) {
        if (!NEAR.matcher(c).find() || PRICE.matcher(c).find()) return null;
        PlaceCategory category = PlaceCategory.find(c);
        if (category == null) return null;
        boolean go = Pattern.compile("^" + NAV_LEAD + "\\b").matcher(c).find();
        return new PlacesIntent(Kind.NEARBY, null, null, category, false, go, null);
    }

    private static PlacesIntent navigate(String c) {
        Matcher m = NAVIGATE.matcher(c);
        if (!m.matches()) {
            // "navigate home", "take me home": no "to"
            // ("go home" is left alone: it usually means the home screen)
            if (c.matches("^(?:navigate|take me|drive me|guide me|directions|get directions|route) (?:back )?home$")) {
                return of(Kind.NAVIGATE_HOME);
            }
            return null;
        }
        String dest = NAV_FILLER.matcher(m.group(1).trim()).replaceFirst("").trim();
        if (dest.isEmpty() || NOT_PLACES.contains(dest)) return null;
        if (HOME_WORDS.matcher(dest).matches() || dest.equals("back home")) return of(Kind.NAVIGATE_HOME);
        if (THERE_WORDS.matcher(dest).matches()) return of(Kind.NAVIGATE_THERE);
        if (wordCount(dest) > 8 || NOT_PLACE_WORDS.matcher(dest).find()) return null;
        return new PlacesIntent(Kind.NAVIGATE, dest, null, null, false, false, null);
    }

    private static PlacesIntent distance(String c) {
        Matcher m;
        String rest;
        boolean time = false;
        boolean allowBareTo = false;
        if ((m = DIST_1.matcher(c)).matches()) {
            rest = m.group(1);
            // "distance learning courses" is not a trip: need from/to/between/of
            if (!rest.matches("^(?:to|till|up to|of|for|from|between) .+|.+ (?:to|and) .+")) return null;
            allowBareTo = true;
        } else if ((m = DIST_3.matcher(c)).matches()) {
            rest = m.group(1);
        } else if ((m = DIST_2.matcher(c)).matches()) {
            rest = m.group(1);
        } else if ((m = DIST_4.matcher(c)).matches()) {
            time = m.group(1).equals("hours");
            // "how many hours to sleep": hours need a travel verb or a from/to pair
            if (time && !c.matches(".*\\b(?:drive|travel|go|ride|get to|reach|from)\\b.*")) return null;
            rest = m.group(2);
        } else if ((m = TIME_1.matcher(c)).matches() || (m = TIME_2.matcher(c)).matches()
                || (m = TIME_3.matcher(c)).matches()) {
            time = true;
            rest = m.group(1);
        } else {
            return null;
        }
        String[] fromTo = splitFromTo(rest.trim(), allowBareTo);
        if (fromTo == null) return null;
        String origin = place(fromTo[0]);
        String dest = place(fromTo[1]);
        if (dest == null || dest.isEmpty() || isNotDestination(dest)) return null;
        if (dest != HOME && (NOT_PLACES.contains(dest) || NOT_PLACE_WORDS.matcher(dest).find())) return null;
        if (origin != null && isNotDestination(origin)) return null;
        if (wordCount(dest) > 8 || (origin != null && wordCount(origin) > 8)) return null;
        return new PlacesIntent(Kind.DISTANCE, dest, origin, null, time, false, null);
    }

    /** {origin or null, destination}; null when the text doesn't name a destination. */
    static String[] splitFromTo(String rest, boolean allowBareTo) {
        String r = rest.replaceFirst("^(?:to|till|up to|of|for) ", "").trim();
        r = r.replaceFirst(" (?:by road|by car|by bike|by bus|by train|away|in kilometers|in kilometres|in km)$", "").trim();
        Matcher m;
        if ((m = Pattern.compile("^from (.+?) (?:to|till|up to) (.+)$").matcher(r)).matches()) {
            return new String[]{m.group(1), m.group(2)};
        }
        if ((m = Pattern.compile("^between (.+?) and (.+)$").matcher(r)).matches()) {
            return new String[]{m.group(1), m.group(2)};
        }
        if ((m = Pattern.compile("^(.+?) (?:from|to) here$").matcher(r)).matches()) {
            return new String[]{null, m.group(1)};
        }
        if ((m = Pattern.compile("^(.+?) from (.+)$").matcher(r)).matches()) {
            return new String[]{m.group(2), m.group(1)};
        }
        if (allowBareTo && (m = Pattern.compile("^(.+?) (?:to|and) (.+)$").matcher(r)).matches()) {
            return new String[]{m.group(1), m.group(2)};
        }
        if (r.startsWith("from ") || r.startsWith("between ")) return null;
        return new String[]{null, r};
    }

    /** Null for "here"/"my location", {@link #HOME} for "home", else the trimmed place name. */
    private static String place(String s) {
        if (s == null) return null;
        String p = s.trim();
        if (HERE.matcher(p).matches()) return null;
        if (HOME_WORDS.matcher(p).matches()) return HOME;
        return p;
    }

    private static boolean isNotDestination(String place) {
        if (place == HOME) return false;
        return NOT_DESTINATIONS.contains(place) || NOT_DESTINATION_WORDS.matcher(place).find()
                || place.matches("^(?:it|that|this|you|he|she|they|a|an)\\b.*");
    }

    /**
     * True when an answer to "where's home?" is really a new command or question ("what time is it",
     * "call amma"), so it must not be saved as the home address.
     */
    public static boolean looksLikeCommand(String reply) {
        if (reply == null) return true;
        String r = clean(reply);
        if (r.isEmpty()) return true;
        if (parse(r) != null) return true;
        return r.matches("^(?:what|what's|whats|who|why|when|how|which|is|are|can|could|will|would|do|does|open|call"
                + "|dial|send|message|play|set|turn|switch|stop|cancel|remind|tell|show|search|read|start|launch)\\b.*")
                || wordCount(r) > 12;
    }

    static int wordCount(String s) {
        String t = s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }
}
