package com.example.voiceassistant.features.timetools;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline table of places -> IANA time zones. Countries spanning several zones map to the zone most
 * people mean (USA -> Eastern) and carry a note so the reply says which one was used. Unknown places
 * fall back to Open-Meteo geocoding in the feature.
 */
public final class PlaceZones {
    private PlaceZones() {}

    /** A known place. */
    public static final class Place {
        public final String name;
        public final String zone;
        /** e.g. "Eastern time" for multi-zone countries, or null. */
        public final String note;

        public Place(String name, String zone, String note) {
            this.name = name;
            this.zone = zone;
            this.note = note;
        }
    }

    /** A place mention found inside a sentence. */
    public static final class Found {
        public final Place place;
        public final int start;
        public final int end;

        Found(Place place, int start, int end) {
            this.place = place;
            this.start = start;
            this.end = end;
        }
    }

    private static final Map<String, Place> PLACES = new LinkedHashMap<>();
    private static final Pattern ANY;

    private static void addNoted(String zone, String name, String note, String... aliases) {
        Place p = new Place(name, zone, note);
        PLACES.put(name.toLowerCase(), p);
        for (String a : aliases) PLACES.put(a, p);
    }

    private static void add(String zone, String name, String... aliases) {
        addNoted(zone, name, null, aliases);
    }

    static {
        // India and neighbours
        add("Asia/Kolkata", "India", "indian", "ist", "indian standard time", "chennai", "madras", "delhi",
                "new delhi", "mumbai", "bombay", "kolkata", "calcutta", "bangalore", "bengaluru", "hyderabad",
                "coimbatore", "madurai", "trichy", "tiruchirappalli", "salem", "tirunelveli", "tamil nadu", "kerala",
                "pune", "ahmedabad", "kochi", "cochin", "tamilnadu");
        add("Asia/Colombo", "Sri Lanka", "srilanka", "colombo", "jaffna", "kandy");
        add("Asia/Kathmandu", "Nepal", "kathmandu");
        add("Asia/Dhaka", "Bangladesh", "dhaka");
        add("Asia/Karachi", "Pakistan", "karachi", "lahore", "islamabad");
        add("Asia/Kabul", "Afghanistan", "kabul");
        add("Indian/Maldives", "Maldives", "male");
        add("Asia/Thimphu", "Bhutan", "thimphu");
        // Gulf and Middle East
        add("Asia/Dubai", "Dubai", "uae", "united arab emirates", "emirates", "abu dhabi", "sharjah", "ajman",
                "al ain", "gulf");
        add("Asia/Riyadh", "Saudi Arabia", "saudi", "ksa", "riyadh", "jeddah", "mecca", "makkah", "medina",
                "madinah", "dammam");
        add("Asia/Qatar", "Qatar", "doha");
        add("Asia/Kuwait", "Kuwait", "kuwait city");
        add("Asia/Bahrain", "Bahrain", "manama");
        add("Asia/Muscat", "Oman", "muscat");
        add("Asia/Tehran", "Iran", "tehran");
        add("Asia/Baghdad", "Iraq", "baghdad");
        add("Asia/Jerusalem", "Israel", "jerusalem", "tel aviv");
        add("Asia/Amman", "Jordan", "amman");
        add("Africa/Cairo", "Egypt", "cairo");
        // East and South-East Asia
        add("Asia/Singapore", "Singapore");
        add("Asia/Kuala_Lumpur", "Malaysia", "kuala lumpur", "kl", "penang", "johor bahru", "johor", "ipoh");
        add("Asia/Bangkok", "Thailand", "bangkok", "phuket", "pattaya");
        add("Asia/Ho_Chi_Minh", "Vietnam", "hanoi", "ho chi minh city", "ho chi minh", "saigon");
        add("Asia/Phnom_Penh", "Cambodia", "phnom penh");
        add("Asia/Yangon", "Myanmar", "burma", "yangon", "rangoon");
        addNoted("Asia/Jakarta", "Indonesia", "Western Indonesia time", "jakarta");
        add("Asia/Makassar", "Bali", "denpasar");
        add("Asia/Manila", "Philippines", "manila", "philippine");
        add("Asia/Shanghai", "China", "beijing", "shanghai", "shenzhen", "guangzhou");
        add("Asia/Hong_Kong", "Hong Kong", "hongkong");
        add("Asia/Taipei", "Taiwan", "taipei");
        add("Asia/Tokyo", "Japan", "tokyo", "osaka", "kyoto", "jst");
        add("Asia/Seoul", "South Korea", "korea", "seoul", "busan");
        add("Asia/Ulaanbaatar", "Mongolia", "ulaanbaatar");
        // Europe
        add("Europe/London", "London", "uk", "united kingdom", "britain", "great britain", "england",
                "scotland", "wales", "manchester", "birmingham", "edinburgh", "glasgow", "leicester", "bst");
        add("Europe/Dublin", "Ireland", "dublin");
        add("Europe/Paris", "France", "paris");
        add("Europe/Berlin", "Germany", "berlin", "frankfurt", "munich", "hamburg", "cologne", "stuttgart");
        add("Europe/Amsterdam", "Netherlands", "holland", "amsterdam", "rotterdam");
        add("Europe/Brussels", "Belgium", "brussels");
        add("Europe/Zurich", "Switzerland", "zurich", "geneva", "bern");
        add("Europe/Rome", "Italy", "rome", "milan", "venice");
        add("Europe/Madrid", "Spain", "madrid", "barcelona");
        add("Europe/Lisbon", "Portugal", "lisbon");
        add("Europe/Stockholm", "Sweden", "stockholm");
        add("Europe/Oslo", "Norway", "oslo");
        add("Europe/Copenhagen", "Denmark", "copenhagen");
        add("Europe/Helsinki", "Finland", "helsinki");
        add("Europe/Warsaw", "Poland", "warsaw");
        add("Europe/Vienna", "Austria", "vienna");
        add("Europe/Prague", "Czech Republic", "czechia", "czech", "prague");
        add("Europe/Budapest", "Hungary", "budapest");
        add("Europe/Athens", "Greece", "athens");
        add("Europe/Istanbul", "Turkey", "turkiye", "istanbul", "ankara");
        add("Europe/Moscow", "Moscow");
        addNoted("Europe/Moscow", "Russia", "Moscow time");
        add("Europe/Kyiv", "Ukraine", "kyiv", "kiev");
        add("Europe/Bucharest", "Romania", "bucharest");
        // North America: the USA defaults to Eastern time, where most people's relatives are.
        add("America/New_York", "New York", "new york city", "nyc", "manhattan", "washington dc", "dc",
                "washington d.c", "boston", "massachusetts", "new jersey", "philadelphia", "pennsylvania",
                "florida", "miami", "orlando", "atlanta", "virginia", "north carolina", "charlotte", "raleigh",
                "michigan", "detroit", "ohio", "columbus", "cleveland", "connecticut", "maryland", "baltimore",
                "eastern time", "est", "edt", "east coast");
        addNoted("America/New_York", "USA", "Eastern time", "us", "u.s", "u.s.a", "united states",
                "united states of america", "america", "the states");
        add("America/Chicago", "Chicago", "illinois", "texas", "dallas", "houston", "austin", "san antonio",
                "minnesota", "minneapolis", "wisconsin", "missouri", "tennessee", "nashville", "central time", "cst",
                "cdt", "louisiana", "new orleans");
        add("America/Denver", "Denver", "colorado", "utah", "salt lake city", "mountain time", "mst", "mdt");
        add("America/Phoenix", "Arizona", "phoenix");
        add("America/Los_Angeles", "California", "los angeles", "la", "san francisco", "bay area",
                "silicon valley", "san jose", "san diego", "sacramento", "seattle", "washington state", "oregon",
                "portland", "nevada", "las vegas", "pacific time", "pst", "pdt", "west coast");
        add("America/Anchorage", "Alaska", "anchorage");
        add("Pacific/Honolulu", "Hawaii", "honolulu");
        add("America/Toronto", "Toronto", "ontario", "ottawa", "montreal", "quebec");
        addNoted("America/Toronto", "Canada", "Eastern time", "canadian");
        add("America/Vancouver", "Vancouver", "british columbia");
        add("America/Edmonton", "Calgary", "alberta", "edmonton");
        add("America/Mexico_City", "Mexico", "mexico city");
        // South America and the Caribbean
        addNoted("America/Sao_Paulo", "Brazil", "Brasilia time", "sao paulo", "rio", "rio de janeiro", "brasilia");
        add("America/Argentina/Buenos_Aires", "Argentina", "buenos aires");
        add("America/Santiago", "Chile", "santiago");
        add("America/Bogota", "Colombia", "bogota");
        add("America/Lima", "Peru", "lima");
        add("America/Jamaica", "Jamaica", "kingston");
        add("America/Port_of_Spain", "Trinidad", "trinidad and tobago");
        add("America/Guyana", "Guyana", "georgetown");
        // Oceania
        add("Australia/Sydney", "Sydney", "new south wales", "canberra", "aest", "aedt");
        addNoted("Australia/Sydney", "Australia", "Sydney time", "aussie");
        add("Australia/Melbourne", "Melbourne", "victoria");
        add("Australia/Brisbane", "Brisbane", "queensland", "gold coast");
        add("Australia/Perth", "Perth", "western australia");
        add("Australia/Adelaide", "Adelaide", "south australia");
        add("Australia/Darwin", "Darwin");
        add("Pacific/Auckland", "New Zealand", "nz", "auckland", "wellington", "christchurch");
        add("Pacific/Fiji", "Fiji", "suva");
        // Africa
        add("Africa/Johannesburg", "South Africa", "johannesburg", "cape town", "durban", "pretoria");
        add("Africa/Lagos", "Nigeria", "lagos", "abuja");
        add("Africa/Nairobi", "Kenya", "nairobi");
        add("Africa/Addis_Ababa", "Ethiopia", "addis ababa");
        add("Africa/Dar_es_Salaam", "Tanzania", "dar es salaam");
        add("Africa/Accra", "Ghana", "accra");
        add("Africa/Casablanca", "Morocco", "casablanca");
        add("Indian/Mauritius", "Mauritius", "port louis");
        add("Indian/Reunion", "Reunion");
        add("Indian/Mahe", "Seychelles");
        // Reference zones
        add("UTC", "UTC", "gmt", "greenwich", "greenwich mean time", "coordinated universal time", "utc time",
                "universal time", "zulu");

        List<String> keys = new ArrayList<>(PLACES.keySet());
        keys.sort(Comparator.comparingInt(String::length).reversed());
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (sb.length() > 0) sb.append('|');
            sb.append(Pattern.quote(k));
        }
        ANY = Pattern.compile("(?<![\\w.])(?:" + sb + ")(?![\\w])");
    }

    /** Looks up a whole place phrase ("the uk", "new york city", "london time"), or null. */
    public static Place lookup(String phrase) {
        String p = clean(phrase);
        if (p.isEmpty()) return null;
        return PLACES.get(p);
    }

    /** Lower-cases and drops articles and trailing filler so "the US right now" -> "us". */
    public static String clean(String phrase) {
        if (phrase == null) return "";
        String p = phrase.toLowerCase().trim()
                .replaceAll("[?!,]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        String prev;
        do {
            prev = p;
            p = p.replaceAll("^(?:the|in|at|of|for) ", "")
                    .replaceAll(" (?:now|right now|currently|at the moment|please|sir|jarvis|today|there|"
                            + "time|local time|standard time|time zone|timezone|city|country|state)$", "")
                    .trim();
        } while (!p.equals(prev));
        return p;
    }

    /** All known places mentioned in the text, left to right, longest names first. */
    public static List<Found> findAll(String text) {
        List<Found> out = new ArrayList<>();
        if (text == null) return out;
        Matcher m = ANY.matcher(text.toLowerCase());
        while (m.find()) out.add(new Found(PLACES.get(m.group()), m.start(), m.end()));
        return out;
    }

    public static int size() {
        return PLACES.size();
    }

    /** Every zone id used, so a test can check they are valid. */
    public static List<String> zones() {
        List<String> z = new ArrayList<>();
        for (Place p : PLACES.values()) if (!z.contains(p.zone)) z.add(p.zone);
        return z;
    }
}
