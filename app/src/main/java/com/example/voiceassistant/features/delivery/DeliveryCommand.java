package com.example.voiceassistant.features.delivery;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which delivery request a spoken command is. Pure. Input: the router's English, lower-case command. Null from
 * {@link #parse} when the command isn't about deliveries or orders being tracked.
 * <ul>
 *   <li>{@link Kind#TODAY}: "any deliveries today", "what's being delivered today", "is anything delivered today",
 *       "what's coming today", "my order today";</li>
 *   <li>{@link Kind#TRACK}: "where is my order", "track my Flipkart order", "any deliveries", "my orders", "order status",
 *       "is my order delivered", "when will my order come";</li>
 *   <li>{@link Kind#HEADS_UP_ON} / {@link Kind#HEADS_UP_OFF}: "delivery heads up at 7 am", "remind me about deliveries every
 *       morning", "turn off delivery alerts".</li>
 * </ul>
 * "order biryani from Swiggy", "where is my phone", "track my steps", "what's the delivery fee" are not these.
 */
public final class DeliveryCommand {
    public enum Kind { TODAY, TRACK, HEADS_UP_ON, HEADS_UP_OFF }

    public final Kind kind;
    /** The courier or shop asked for ("flipkart", "blue dart"), lower-case; "" for all. */
    public final String app;
    /** The heads-up time (0-23) and minute; 8:00 when not said. */
    public final int hour;
    public final int minute;

    private DeliveryCommand(Kind kind, String app, int hour, int minute) {
        this.kind = kind;
        this.app = app;
        this.hour = hour;
        this.minute = minute;
    }

    private static final Pattern DELIVER = Pattern.compile("\\bdeliver(?:y|ies|ed|ing)?\\b");
    private static final Pattern DELIVERY_SETTING = Pattern.compile("\\bdeliver(?:y|ies)\\b");
    private static final Pattern MY_ORDER = Pattern.compile("\\bmy (?:[a-z]+ )?(?:orders?|packages?|parcels?)\\b");
    private static final Pattern TODAY_WORD = Pattern.compile("\\b(?:today|tonight|this morning|this evening)\\b");
    private static final Pattern BEING = Pattern.compile("\\b(?:whats|what s|what is|anything) (?:coming|arriving|being delivered)\\b");
    private static final Pattern HEADS_WORD = Pattern.compile("\\b(?:heads? ?up|alerts?|reminders?|remind|notify|notifications?|every morning|each morning|daily|every day)\\b");
    private static final Pattern OFF_WORD = Pattern.compile("\\b(?:off|stop|disable|cancel|dont|don t|no more|remove|turn it off)\\b");
    private static final Pattern TRACK = Pattern.compile(
            "\\b(?:where is|wheres|where are|track|tracking|status of)\\s+(?:my|the|our|me|your)\\s+(?:[a-z]+\\s+){0,2}"
                    + "(?:orders?|packages?|parcels?|shipments?|deliver(?:y|ies))\\b"
                    + "|\\b(?:check|show|what is|whats|what s) my\\s+(?:[a-z]+\\s+){0,2}(?:orders?|packages?|parcels?|shipments?|deliver(?:y|ies))(?: status)?\\b"
                    + "|^(?:my|any|the)\\s+(?:[a-z]+\\s+){0,2}(?:orders?|packages?|parcels?|shipments?)(?: status)?$"
                    + "|\\b(?:any|what|my)\\s+(?:[a-z]+\\s+){0,2}deliver(?:y|ies)\\b(?! (?:charge|charges|fee|cost|time|slot|address|date|boy|agent|partner))"
                    + "|\\b(?:when will|is|has) my (?:[a-z]+ )?(?:order|package|parcel|shipment)\\b"
                    + "|\\b(?:order|delivery) (?:status|update)\\b");
    private static final Pattern TIME = Pattern.compile("\\b(\\d{1,2})(?::(\\d{2}))? ?(am|pm|a m|p m)\\b");

    /** The app the command names, lower-case, or "" when none. */
    static final String[] APPS = {"flipkart", "amazon", "meesho", "myntra", "ajio", "nykaa", "swiggy", "zomato", "blinkit", "zepto",
            "bigbasket", "big basket", "instamart", "jiomart", "delhivery", "blue dart", "bluedart", "dtdc", "ekart", "valmo",
            "india post", "shadowfax", "xpressbees", "ecom express", "shiprocket", "tata cliq", "croma", "dunzo"};

    /** The request in {@code command}, or null. */
    public static DeliveryCommand parse(String command) {
        if (command == null) return null;
        String s = command.toLowerCase(Locale.ROOT).replace("’", "'").replace("'", "").replaceAll("[?!.,]", " ")
                .replaceAll("\\s+", " ").trim();
        if (s.isEmpty()) return null;
        if (DELIVERY_SETTING.matcher(s).find() && HEADS_WORD.matcher(s).find()) {
            if (OFF_WORD.matcher(s).find()) return new DeliveryCommand(Kind.HEADS_UP_OFF, "", 8, 0);
            int[] at = time(s);
            return new DeliveryCommand(Kind.HEADS_UP_ON, "", at[0], at[1]);
        }
        boolean deliveryWord = DELIVER.matcher(s).find();
        if ((deliveryWord || MY_ORDER.matcher(s).find()) && TODAY_WORD.matcher(s).find() || BEING.matcher(s).find()) {
            return new DeliveryCommand(Kind.TODAY, "", 0, 0);
        }
        if (TRACK.matcher(s).find()) return new DeliveryCommand(Kind.TRACK, app(s), 0, 0);
        return null;
    }

    /** The courier or shop named in the command, lower-case; "" when none. */
    static String app(String s) {
        for (String a : APPS) {
            if (Pattern.compile("\\b" + a + "\\b").matcher(s).find()) return a;
        }
        return "";
    }

    /** {hour, minute} of a spoken time ("7 am", "7:30 pm"); 8:00 when none. */
    static int[] time(String s) {
        Matcher m = TIME.matcher(s);
        if (!m.find()) return new int[] {8, 0};
        int h = Integer.parseInt(m.group(1)) % 12;
        int min = m.group(2) == null ? 0 : Math.min(59, Integer.parseInt(m.group(2)));
        boolean pm = m.group(3).startsWith("p");
        return new int[] {pm ? h + 12 : h, min};
    }
}
