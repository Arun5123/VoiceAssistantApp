package com.example.voiceassistant.features.geo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understands the place-reminder commands. Pure Java.
 * <ul>
 *   <li>ADD: "remind me to buy milk when I reach home", "when I get to the office remind me to submit
 *       the report", "remind me when I leave the office to call amma", "on reaching home remind me…";</li>
 *   <li>LIST: "what are my place reminders", "any reminders for home";</li>
 *   <li>CANCEL: "cancel the milk reminder" (only when a place reminder matches), "delete all place reminders";</li>
 *   <li>SAVE_PLACE: "save this place as office", "this is my office", "my office is in Guindy".</li>
 * </ul>
 */
final class PlaceCommand {
    enum Kind { ADD, LIST, CANCEL, CANCEL_ALL, SAVE_PLACE, NONE }

    final Kind kind;
    /** ADD: the task ("" = ask). */
    final String task;
    /** ADD/LIST/SAVE_PLACE: place key from {@link PlaceNames#key} (ADD: null = ask "leave where?"; LIST: null = all). */
    final String place;
    /** ADD: arriving (true) or leaving (false). */
    final boolean arrive;
    /** SAVE_PLACE: the spoken address, or null for "here". CANCEL: the words naming the reminder. */
    final String text;

    private PlaceCommand(Kind kind, String task, String place, boolean arrive, String text) {
        this.kind = kind;
        this.task = task;
        this.place = place;
        this.arrive = arrive;
        this.text = text;
    }

    static final PlaceCommand NONE = new PlaceCommand(Kind.NONE, "", null, true, null);

    // ------------------------------------------------------------------ patterns

    private static final String WHEN = "(?:when|once|as soon as|soon as|after|whenever|the moment|the minute|next time|if)";
    private static final String LEAVE_V = "(?:leave|leaving|left|exit|exiting|get off|getting off|finish at|finish|finishing|step out of|stepping out of|get out of"
            + "|getting out of|go out of|head out of|heading out of|walk out of|depart from|depart|out of)";
    private static final String ARRIVE_V = "(?:reach back|reach|reached|get back to|get back|get to|get|arrive back at"
            + "|arrive at|arrive in|arrive|come back to|come back|come to|come|go back to|go back|go to|go|back at|back in"
            + "|back|at|in|reaching|arriving at|arriving|getting to|getting back to)";
    /** "Reach", "arrive", "leave", "get to": strong enough that any town name after them is a place. */
    private static final Pattern STRONG_VERB = Pattern.compile("^(?:reach|reach back|reached|reaching|arrive|arrive at|arrive in"
            + "|arriving|arriving at|get to|getting to|leave|leaving|left|exit|exiting|depart|depart from)$");
    private static final String PLACE = "([\\p{L}\\p{M}0-9' ]+?)";
    /** Where the place name stops: "home | at night", "work | on monday", "the office | tomorrow". */
    private static final String END = "(?=\\s+(?:to|remind|reminder|and|then|please|today|tonight|tomorrow|so|tell|alert|at|on|in|by"
            + "|around|this|next|with)\\b|\\s*$)";

    private static final Pattern TRIGGER = Pattern.compile("\\b" + WHEN + "\\s+(?:i|we)\\s+(am\\s+|are\\s+)?"
            + "(?:(" + LEAVE_V + ")|(" + ARRIVE_V + "))?(?:\\s+(?:the|my|our))?(?:\\s+" + PLACE + ")?" + END);
    private static final Pattern TRIGGER_ING = Pattern.compile("\\b(?:on|after|upon|while|before|when)\\s+"
            + "(?:(leaving|exiting|getting out of|stepping out of|heading out of)|(reaching|arriving at|arriving|getting to"
            + "|getting back to|getting|coming to|coming back to|coming|going to|going))(?:\\s+(?:the|my|our))?\\s+" + PLACE + END);

    private static final Pattern REMIND = Pattern.compile("\\b(?:remind|reminder|tell me to|alert me)\\b");
    private static final Pattern REMIND_LEAD = Pattern.compile("\\b(?:remind me|remind us|remind|set (?:a |an )?(?:place |location )?reminder"
            + "|add (?:a |an )?(?:place |location )?reminder|create (?:a |an )?(?:place |location )?reminder|reminder|tell me|alert me)\\b"
            + "\\s*(?:(?:to|that|about|of|for)\\b)?\\s*");
    private static final Pattern NOT_A_PLACE = Pattern.compile("^(?:time|a chance|chance|the chance|free|free time|there|here|it|that|this"
            + "|them|him|her|up|out|ready|late|early|done|bored|tired|sleepy|hungry|money|salary|paid|a call|call|message|a message"
            + "|back|online|home screen|a minute|a moment|some time|sometime|old|older|better|well|sick|angry|annoyed"
            + "|goal|target|limit|age|level|point|stage|page|end|bottom|top|result|results|marks|score|number|position|bed|sleep"
            // Events and things, not places a phone can watch: "when I get to the meeting", "when I leave the room".
            + "|meeting|party|function|wedding|event|class|lecture|call|interview|appointment|session|show|movie|match|game"
            + "|car|bike|scooter|desk|seat|room|bedroom|kitchen|bathroom|toilet|hall|door|gate|lift|floor|terrace|destination"
            + "|stop|signal|traffic|queue|line|counter|lunch|dinner|breakfast|office party|work done|the next one|next one)$");
    /** "when I get to know…", "when I reach one lakh": a verb or a number, not a place. */
    private static final Pattern NOT_A_PLACE_START = Pattern.compile("^(?:know|see|meet|talk|speak|do|finish|work on|hear|read|watch"
            + "|eat|sleep|bed|one|two|three|four|five|six|seven|eight|nine|ten|twenty|thirty|forty|fifty|hundred|thousand"
            + "|lakh|crore|million|half|level|page|chapter|step|round)\\b");

    private static final Pattern GEO_WORDS = Pattern.compile("\\b(?:place|location|location based|place based|geo|arrival|gps)\\s+reminders?\\b");
    private static final Pattern LIST_CUE = Pattern.compile("\\b(?:what|which|list|show|read|tell|any|how many|check|do i have|have i)\\b");
    private static final Pattern LIST_FOR_PLACE = Pattern.compile("\\b(?:what|which|any|list|show|read)\\b.*\\breminders?\\s+(?:do i have\\s+|have i got\\s+|are there\\s+|i have\\s+|are set\\s+)?"
            + "(?:for|at|in|when i (?:reach|get to|get|arrive at|leave))\\s+(?:the |my |our )?([\\p{L}' ]+?)\\s*$");
    private static final Pattern CANCEL_VERB = Pattern.compile("\\b(?:cancel|delete|remove|clear|forget|drop|erase|discard|get rid of|turn off)\\b");
    private static final Pattern REMINDER_WORD = Pattern.compile("\\breminders?\\b");
    private static final Pattern ALL = Pattern.compile("\\b(?:all|every|everything)\\b");

    private static final String HERE_WORDS = "(?:this|the current|my current|current|this current)\\s+(?:place|location|spot|address|position)";
    private static final Pattern SAVE_HERE = Pattern.compile("^(?:please\\s+)?(?:save|set|mark|remember|store|add|keep)\\s+(?:" + HERE_WORDS
            + "|(this|here))\\s+as\\s+(?:my\\s+|the\\s+|our\\s+)?([\\p{L}\\p{M}0-9' ]+)$");
    private static final Pattern THIS_IS = Pattern.compile("^(?:this is|here is|this place is)\\s+(?:my|our|the)\\s+([\\p{L}\\p{M}' ]+)$");
    /** "work" alone is too common ("save my work as pdf", "my work is done"): it needs "address" or "location". */
    private static final String OFFICE_NAME = "(?:(?:office|workplace)(?:\\s+(?:address|location))?|work\\s+(?:address|location))";
    private static final Pattern OFFICE_AT = Pattern.compile("^(?:set|save|change|update)\\s+(?:my\\s+|the\\s+)?" + OFFICE_NAME
            + "\\s+(?:to|as|is)\\s+(?:at\\s+|in\\s+)?(.+)$");
    /** "my office is in Guindy", "my office is at Tidel Park", "my office address is …", "my office is here". */
    private static final Pattern OFFICE_IS = Pattern.compile("^my\\s+" + OFFICE_NAME + "\\s+is\\s+(?:(?:at|in|near)\\s+(.+)|(here|right here))$");
    private static final Pattern OFFICE_ADDRESS_IS = Pattern.compile("^my\\s+(?:office|work|workplace)\\s+address\\s+is\\s+(.+)$");
    /** "in progress", "in trouble": not an address. */
    private static final Pattern NOT_AN_ADDRESS = Pattern.compile("^(?:progress|trouble|danger|a mess|mess|loss|profit|bad shape|good shape"
            + "|the morning|the evening|the afternoon|the night|my mind|my head|leave|holiday|a meeting|meeting|session|full swing)$");
    private static final Pattern HERE = Pattern.compile("^(?:here|right here|this place|this location|my location|my current location"
            + "|current location|where i am|where i am now|i am here|i am here now|i am there now|i am there|here itself)$");

    private static final Pattern STOP = Pattern.compile("\\b(?:the|my|a|an|all|place|location|based|reminders?|for|about|to|at|when|i|me"
            + "|reach|leave|please|that|one|of|and|set|remind)\\b");

    // ------------------------------------------------------------------ parsing

    /**
     * @param savedPlaces keys of the places the user saved (so "when I reach Ravi's" counts)
     * @param reminders   the place reminders as {task, placeKey} (so "cancel the milk reminder" is ours)
     */
    static PlaceCommand parse(String command, Collection<String> savedPlaces, Collection<String[]> reminders) {
        String c = normalise(command);
        if (c.isEmpty()) return NONE;

        PlaceCommand save = parseSave(c);
        if (save != null) return save;

        boolean reminderWord = REMINDER_WORD.matcher(c).find();
        if (CANCEL_VERB.matcher(c).find() && reminderWord) return parseCancel(c, reminders);
        if (reminderWord && !c.contains("remind me")) {
            Matcher lp = LIST_FOR_PLACE.matcher(c);
            if (lp.find()) {
                String key = PlaceNames.key(lp.group(1));
                if (isKnownPlace(key, savedPlaces)) return new PlaceCommand(Kind.LIST, "", key, true, null);
            }
            if (GEO_WORDS.matcher(c).find() && (LIST_CUE.matcher(c).find() || c.matches("^(?:my\\s+)?(?:place|location)\\s+reminders$"))) {
                return new PlaceCommand(Kind.LIST, "", null, true, null);
            }
        }
        if (REMIND.matcher(c).find()) return parseAdd(c, savedPlaces);
        return NONE;
    }

    private static PlaceCommand parseAdd(String c, Collection<String> savedPlaces) {
        Matcher m = TRIGGER.matcher(c);
        Trigger t = null;
        while (m.find()) {
            boolean am = m.group(1) != null;
            String leaveVerb = m.group(2);
            String arriveVerb = m.group(3);
            String verb = leaveVerb != null ? leaveVerb : arriveVerb;
            String raw = m.group(4);
            if (verb == null && !am) continue;
            t = trigger(c, m.start(), m.end(), leaveVerb == null, verb == null ? "at" : verb, raw, savedPlaces);
            if (t != null) break;
        }
        if (t == null) {
            Matcher g = TRIGGER_ING.matcher(c);
            while (g.find()) {
                boolean leaving = g.group(1) != null;
                t = trigger(c, g.start(), g.end(), !leaving, leaving ? "leave" : g.group(2), g.group(3), savedPlaces);
                if (t != null) break;
            }
        }
        if (t == null) return NONE;
        String rest = (c.substring(0, t.start) + " " + c.substring(t.end)).replaceAll("\\s+", " ").trim();
        return new PlaceCommand(Kind.ADD, task(rest), t.place, t.arrive, null);
    }

    private static final class Trigger {
        final int start;
        final int end;
        final boolean arrive;
        final String place;

        Trigger(int start, int end, boolean arrive, String place) {
            this.start = start;
            this.end = end;
            this.arrive = arrive;
            this.place = place;
        }
    }

    private static Trigger trigger(String c, int start, int end, boolean arrive, String verb, String raw, Collection<String> saved) {
        // "when I leave for the office" means leaving somewhere else (usually home): ask which.
        if (!arrive && raw != null && raw.trim().startsWith("for ")) return new Trigger(start, end, false, null);
        String key = raw == null ? "" : PlaceNames.key(raw);
        if (key.isEmpty()) {
            // "remind me to lock the door when I leave": leave where? (asked later)
            return !arrive ? new Trigger(start, end, false, null) : null;
        }
        if (key.split(" ").length > 4 || NOT_A_PLACE.matcher(key).matches() || NOT_A_PLACE_START.matcher(key).find()) return null;
        boolean ok = isKnownPlace(key, saved)
                || STRONG_VERB.matcher(verb.trim()).matches() && key.split(" ").length <= 3 && !key.matches(".*\\d.*");
        return ok ? new Trigger(start, end, arrive, key) : null;
    }

    private static boolean isKnownPlace(String key, Collection<String> saved) {
        return PlaceNames.HOME.equals(key) || PlaceNames.OFFICE.equals(key) || saved != null && saved.contains(key)
                || PlaceNames.isPlaceNoun(key);
    }

    /** What's left of "remind me to buy milk" once the place clause is cut out: "buy milk". */
    static String task(String rest) {
        Matcher m = REMIND_LEAD.matcher(rest);
        if (!m.find()) return cleanTask(rest);
        String t = rest.substring(m.end());
        String before = rest.substring(0, m.start())
                .replaceAll("\\b(?:please|hey|hi|jarvis|ok|okay|can|could|will|would|you|kindly)\\b", " ").trim();
        // "buy milk, remind me" is unusual, but keep whatever came before the "remind me" too.
        if (!before.isEmpty()) {
            t = before + " " + t;
        }
        return cleanTask(t);
    }

    private static final Pattern LEADING_TIME = Pattern.compile("^((?:at|by|around)\\s+\\d{1,2}(?:[: ]\\d{2})?\\s*(?:am|pm|a m|p m|o'clock)?)"
            + "\\s+(?:to\\s+)?(\\S.*)$");

    /** Trims filler around a spoken task: "to buy milk please" → "buy milk". */
    static String cleanTask(String t) {
        if (t == null) return "";
        String s = normalise(t);
        String before;
        do {
            before = s;
            s = s.replaceFirst("^(?:remind me to|remind me about|remind me that|remind me|tell me to|to|that|about|of|for"
                            + "|i should|i need to|i have to|i must|tomorrow|today|tonight|later)\\s+", "")
                    .replaceFirst("\\s+(?:please|okay|ok|jarvis|today|tonight|tomorrow)$", "")
                    .trim();
        } while (!s.equals(before));
        // "at 5 pm to call amma" → "call amma at 5 pm"
        Matcher time = LEADING_TIME.matcher(s);
        if (time.matches()) s = time.group(2) + " " + time.group(1);
        return s;
    }

    private static PlaceCommand parseCancel(String c, Collection<String[]> reminders) {
        String query = STOP.matcher(CANCEL_VERB.matcher(c).replaceAll(" ")).replaceAll(" ").replaceAll("\\s+", " ").trim();
        boolean geo = GEO_WORDS.matcher(c).find();
        if (geo) {
            if (query.isEmpty() && (ALL.matcher(c).find() || c.contains("reminders"))) return new PlaceCommand(Kind.CANCEL_ALL, "", null, true, null);
            return new PlaceCommand(Kind.CANCEL, "", null, true, query);
        }
        if (query.isEmpty() || reminders == null) return NONE;
        for (String[] r : reminders) {
            if (score(query, r[0], r[1]) > 0) return new PlaceCommand(Kind.CANCEL, "", null, true, query);
        }
        return NONE;
    }

    /** How well "milk" names the reminder "buy milk" at "home": words found, 0 when it isn't this one. */
    static int score(String query, String task, String placeKey) {
        List<String> words = significant(query);
        if (words.isEmpty()) return 0;
        String hay = " " + normalise(task) + " " + (placeKey == null ? "" : placeKey) + " ";
        int found = 0;
        for (String w : words) {
            if (hay.contains(" " + w + " ") || w.length() >= 4 && hay.contains(" " + w)) found++;
        }
        return found * 2 >= words.size() ? found : 0;
    }

    private static List<String> significant(String query) {
        if (query == null) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (String w : STOP.matcher(normalise(query)).replaceAll(" ").trim().split("\\s+")) {
            if (w.length() >= 3 || w.matches("\\d+")) out.add(PlaceNames.key(w).isEmpty() ? w : PlaceNames.key(w));
        }
        return out;
    }

    private static PlaceCommand parseSave(String c) {
        Matcher m = SAVE_HERE.matcher(c);
        if (m.matches()) {
            String key = PlaceNames.key(m.group(2));
            // "save this place as home" belongs to the places feature (navigation home address).
            if (key.isEmpty() || PlaceNames.HOME.equals(key) || key.split(" ").length > 4) return null;
            // "save this as a note": without "place/location" the name itself must be a place.
            if (m.group(1) != null && !(PlaceNames.OFFICE.equals(key) || PlaceNames.isPlaceNoun(key))) return null;
            // "save this as my work" is about a document; "save this place as work" is fine.
            if (m.group(1) != null && m.group(2).trim().matches("(?:work|job|company|place)")) return null;
            return new PlaceCommand(Kind.SAVE_PLACE, "", key, true, null);
        }
        m = THIS_IS.matcher(c);
        if (m.matches()) {
            String raw = m.group(1).trim();
            String key = PlaceNames.key(raw);
            // "this is my work" (showing something on screen) is not "this is my office".
            if (key.isEmpty() || raw.matches("(?:work|job|the job|company|place)") || key.split(" ").length > 4
                    || !(PlaceNames.isPlaceNoun(key) || PlaceNames.OFFICE.equals(key))) return null;
            return new PlaceCommand(Kind.SAVE_PLACE, "", key, true, null);
        }
        m = OFFICE_IS.matcher(c);
        if (m.matches()) {
            String address = m.group(1) == null ? null : m.group(1).trim();
            return officeAt(address);
        }
        for (Pattern p : new Pattern[]{OFFICE_AT, OFFICE_ADDRESS_IS}) {
            m = p.matcher(c);
            if (m.matches()) return officeAt(m.group(1).trim());
        }
        return null;
    }

    private static PlaceCommand officeAt(String address) {
        if (address == null || isHere(address)) return new PlaceCommand(Kind.SAVE_PLACE, "", PlaceNames.OFFICE, true, null);
        if (NOT_AN_ADDRESS.matcher(address).matches() || address.split(" ").length > 8) return null;
        return new PlaceCommand(Kind.SAVE_PLACE, "", PlaceNames.OFFICE, true, address);
    }

    /** "here", "this place", "I'm here now": use the phone's position. */
    static boolean isHere(String reply) {
        String r = normalise(reply).replaceFirst("^(?:it is|it's|its|use)\\s+", "").replaceFirst("\\s+(?:only|itself)$", "");
        return HERE.matcher(r).matches() || r.matches("^i am (?:at|in) (?:my |the )?(?:home|office|work|house)(?: now| right now)?$");
    }

    static String normalise(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{Punct}&&[^']]", " ")
                .replaceAll("\\bi'm\\b|\\bim\\b|\\bi m\\b", "i am")
                .replaceAll("\\bwe're\\b", "we are")
                .replaceAll("\\bi've\\b", "i have")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
