package com.example.voiceassistant.features.places;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kinds of nearby places the user can ask for, with the spoken words that name them, the
 * OpenStreetMap tags that find them (Overpass) and the Nominatim fallback phrase.
 */
public enum PlaceCategory {
    HOSPITAL("hospital", "hospitals", "மருத்துவமனை",
            new String[]{"hospital", "hospitals", "emergency room"},
            new String[]{"மருத்துவமனை", "ஆஸ்பத்திரி", "ஹாஸ்பிடல்"},
            new String[]{"[\"amenity\"=\"hospital\"]"}, "hospital", "hospital"),
    CLINIC("clinic", "clinics", "கிளினிக்",
            new String[]{"clinic", "clinics", "doctor", "doctors"},
            new String[]{"கிளினிக்", "டாக்டர்", "மருத்துவர்"},
            new String[]{"[\"amenity\"~\"^(clinic|doctors)$\"]"}, "clinic", "clinic", "doctors"),
    PHARMACY("pharmacy", "pharmacies", "மருந்தகம்",
            new String[]{"pharmacy", "pharmacies", "medical shop", "medical shops", "medical store",
                    "medical stores", "medicine shop", "chemist", "chemists", "drug store", "medicals"},
            new String[]{"மருந்தகம்", "மருந்து கடை", "மெடிக்கல்", "பார்மசி"},
            new String[]{"[\"amenity\"=\"pharmacy\"]", "[\"shop\"=\"chemist\"]"}, "pharmacy", "pharmacy", "chemist"),
    ATM("ATM", "ATMs", "ஏடிஎம்",
            new String[]{"atm", "atms", "a t m", "cash machine", "cash point"},
            new String[]{"ஏடிஎம்", "ஏ டி எம்"},
            new String[]{"[\"amenity\"=\"atm\"]"}, "atm", "atm"),
    BANK("bank", "banks", "வங்கி",
            new String[]{"bank", "banks"},
            new String[]{"வங்கி", "பேங்க்"},
            new String[]{"[\"amenity\"=\"bank\"]"}, "bank", "bank"),
    FUEL("petrol bunk", "petrol bunks", "பெட்ரோல் பங்க்",
            new String[]{"petrol bunk", "petrol bunks", "petrol pump", "petrol pumps", "petrol station",
                    "petrol stations", "petrol", "diesel", "fuel", "fuel station", "gas station", "gas stations",
                    "filling station", "bunk"},
            new String[]{"பெட்ரோல்", "பங்க்", "டீசல்", "எரிபொருள்"},
            new String[]{"[\"amenity\"=\"fuel\"]"}, "fuel", "fuel"),
    EV_CHARGING("EV charging station", "EV charging stations", "சார்ஜிங் ஸ்டேஷன்",
            new String[]{"ev charging", "ev charger", "ev chargers", "charging station", "charging stations",
                    "electric vehicle charging"},
            new String[]{"சார்ஜிங் ஸ்டேஷன்"},
            new String[]{"[\"amenity\"=\"charging_station\"]"}, "charging station", "charging_station"),
    POLICE("police station", "police stations", "காவல் நிலையம்",
            new String[]{"police station", "police stations", "police"},
            new String[]{"காவல் நிலையம்", "போலீஸ்", "காவல்"},
            new String[]{"[\"amenity\"=\"police\"]"}, "police", "police"),
    RESTAURANT("restaurant", "restaurants", "உணவகம்",
            new String[]{"restaurant", "restaurants", "place to eat", "places to eat", "eatery", "mess",
                    "food court", "biryani shop", "fast food"},
            new String[]{"உணவகம்", "ரெஸ்டாரன்ட்", "சாப்பாட்டு கடை", "மெஸ்"},
            new String[]{"[\"amenity\"~\"^(restaurant|fast_food|food_court)$\"]"}, "restaurant",
            "restaurant", "fast_food", "food_court"),
    CAFE("tea shop", "tea shops", "டீ கடை",
            new String[]{"tea shop", "tea shops", "tea stall", "coffee shop", "coffee shops", "cafe", "cafes"},
            new String[]{"டீ கடை", "டீக்கடை", "காபி கடை"},
            new String[]{"[\"amenity\"=\"cafe\"]"}, "cafe", "cafe"),
    HOTEL("hotel", "hotels", "ஹோட்டல்",
            new String[]{"hotel", "hotels", "lodge", "lodges", "place to stay", "guest house", "resort"},
            new String[]{"ஹோட்டல்", "லாட்ஜ்", "விடுதி"},
            new String[]{"[\"tourism\"~\"^(hotel|guest_house|motel|hostel)$\"]"}, "hotel",
            "hotel", "guest_house", "motel", "hostel"),
    TEMPLE("temple", "temples", "கோயில்",
            new String[]{"temple", "temples", "kovil", "koil"},
            new String[]{"கோயில்", "கோவில்", "ஆலயம்"},
            new String[]{"[\"amenity\"=\"place_of_worship\"][\"religion\"=\"hindu\"]",
                    "[\"amenity\"=\"place_of_worship\"][\"building\"=\"temple\"]"}, "temple", "place_of_worship", "temple"),
    CHURCH("church", "churches", "தேவாலயம்",
            new String[]{"church", "churches"},
            new String[]{"தேவாலயம்", "சர்ச்"},
            new String[]{"[\"amenity\"=\"place_of_worship\"][\"religion\"=\"christian\"]"}, "church",
            "place_of_worship", "church"),
    MOSQUE("mosque", "mosques", "பள்ளிவாசல்",
            new String[]{"mosque", "mosques", "masjid"},
            new String[]{"பள்ளிவாசல்", "மசூதி"},
            new String[]{"[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"]"}, "mosque",
            "place_of_worship", "mosque"),
    BUS_STATION("bus stand", "bus stands", "பேருந்து நிலையம்",
            new String[]{"bus stand", "bus stands", "bus station", "bus stations", "bus terminus", "bus terminal",
                    "bus depot"},
            new String[]{"பேருந்து நிலையம்", "பஸ் ஸ்டாண்ட்", "பஸ் நிலையம்"},
            new String[]{"[\"amenity\"=\"bus_station\"]"}, "bus station", "bus_station"),
    BUS_STOP("bus stop", "bus stops", "பேருந்து நிறுத்தம்",
            new String[]{"bus stop", "bus stops"},
            new String[]{"பேருந்து நிறுத்தம்", "பஸ் ஸ்டாப்"},
            new String[]{"[\"highway\"=\"bus_stop\"]"}, "bus stop", "bus_stop", "platform"),
    METRO("metro station", "metro stations", "மெட்ரோ நிலையம்",
            new String[]{"metro station", "metro stations", "metro"},
            new String[]{"மெட்ரோ"},
            new String[]{"[\"railway\"=\"station\"][\"station\"=\"subway\"]"}, "metro station", "station"),
    RAILWAY_STATION("railway station", "railway stations", "ரயில் நிலையம்",
            new String[]{"railway station", "railway stations", "train station", "train stations", "railway"},
            new String[]{"ரயில் நிலையம்", "ரயில்வே ஸ்டேஷன்", "ரெயில் நிலையம்", "ரயில்"},
            new String[]{"[\"railway\"=\"station\"]", "[\"railway\"=\"halt\"]"}, "railway station",
            "station", "halt", "train_station"),
    POST_OFFICE("post office", "post offices", "தபால் நிலையம்",
            new String[]{"post office", "post offices"},
            new String[]{"தபால் நிலையம்", "போஸ்ட் ஆபீஸ்", "அஞ்சல் நிலையம்"},
            new String[]{"[\"amenity\"=\"post_office\"]"}, "post office", "post_office"),
    SUPERMARKET("supermarket", "supermarkets", "சூப்பர் மார்க்கெட்",
            new String[]{"supermarket", "supermarkets", "grocery store", "grocery shop", "grocery", "provision store",
                    "departmental store", "department store"},
            new String[]{"சூப்பர் மார்க்கெட்", "மளிகை கடை", "மளிகைக் கடை"},
            new String[]{"[\"shop\"~\"^(supermarket|convenience|grocery|department_store)$\"]"}, "supermarket",
            "supermarket", "convenience", "grocery", "department_store"),
    TOILET("public toilet", "public toilets", "கழிப்பறை",
            new String[]{"toilet", "toilets", "restroom", "restrooms", "washroom", "washrooms", "public toilet"},
            new String[]{"கழிப்பறை", "டாய்லெட்"},
            new String[]{"[\"amenity\"=\"toilets\"]"}, "toilets", "toilets"),
    PARK("park", "parks", "பூங்கா",
            new String[]{"park", "parks", "playground"},
            new String[]{"பூங்கா", "பார்க்"},
            new String[]{"[\"leisure\"=\"park\"]"}, "park", "park"),
    CINEMA("cinema", "cinemas", "திரையரங்கம்",
            new String[]{"cinema", "cinemas", "movie theatre", "movie theater", "theatre", "theater", "multiplex"},
            new String[]{"திரையரங்கம்", "தியேட்டர்", "சினிமா"},
            new String[]{"[\"amenity\"=\"cinema\"]"}, "cinema", "cinema"),
    MECHANIC("mechanic", "mechanics", "மெக்கானிக் கடை",
            new String[]{"mechanic", "mechanics", "puncture shop", "puncture", "bike repair", "car repair", "garage",
                    "service center", "service centre"},
            new String[]{"மெக்கானிக்", "பஞ்சர்"},
            new String[]{"[\"shop\"~\"^(car_repair|motorcycle_repair|tyres|motorcycle)$\"]"}, "car repair",
            "car_repair", "motorcycle_repair", "tyres", "motorcycle");

    public final String label;
    public final String plural;
    public final String tamilLabel;
    private final String[] english;
    private final String[] tamil;
    /** Overpass tag filters; each one is a separate union member. */
    final String[] overpassFilters;
    /** Nominatim free-text "special phrase" used when Overpass is unavailable. */
    final String nominatimPhrase;
    /** Nominatim result types accepted for this category (filters out streets named after it). */
    final Set<String> nominatimTypes;

    PlaceCategory(String label, String plural, String tamilLabel, String[] english, String[] tamil,
                  String[] overpassFilters, String nominatimPhrase, String... nominatimTypes) {
        this.label = label;
        this.plural = plural;
        this.tamilLabel = tamilLabel;
        this.english = english;
        this.tamil = tamil;
        this.overpassFilters = overpassFilters;
        this.nominatimPhrase = nominatimPhrase;
        this.nominatimTypes = new HashSet<>(Arrays.asList(nominatimTypes));
    }

    public String label(boolean tamilReply) {
        return tamilReply ? tamilLabel : label;
    }

    /** Whether a Nominatim result of this OSM type belongs to the category. */
    boolean acceptsType(String type) {
        return type != null && nominatimTypes.contains(type);
    }

    /** One spoken word and the category it names, longest phrases first. */
    private static final class Word {
        final String text;
        final PlaceCategory category;
        final Pattern pattern;

        Word(String text, PlaceCategory category, boolean ascii) {
            this.text = text;
            this.category = category;
            this.pattern = ascii
                    ? Pattern.compile("\\b" + Pattern.quote(text) + "\\b")
                    : Pattern.compile(Pattern.quote(text));
        }
    }

    private static final List<Word> WORDS = new ArrayList<>();

    static {
        for (PlaceCategory c : values()) {
            for (String w : c.english) WORDS.add(new Word(w, c, true));
            for (String w : c.tamil) WORDS.add(new Word(w, c, false));
        }
        // "police station" must win over "station", "bus stop" over "bus", ...
        WORDS.sort((a, b) -> Integer.compare(b.text.length(), a.text.length()));
    }

    /** The category named in the text (longest matching phrase wins), or null. */
    public static PlaceCategory find(String text) {
        Match m = findMatch(text);
        return m == null ? null : m.category;
    }

    /** The category and the exact words that named it, or null. */
    static Match findMatch(String text) {
        if (text == null) return null;
        String lower = text.toLowerCase(Locale.ROOT);
        for (Word w : WORDS) {
            Matcher m = w.pattern.matcher(lower);
            if (m.find()) return new Match(w.category, m.start(), m.end());
        }
        return null;
    }

    static final class Match {
        final PlaceCategory category;
        final int start;
        final int end;

        Match(PlaceCategory category, int start, int end) {
            this.category = category;
            this.start = start;
            this.end = end;
        }
    }

    /** Overpass QL for this category around a point, asking only for what we speak. */
    public String overpassQuery(double lat, double lon, int radiusMeters, int limit) {
        StringBuilder q = new StringBuilder("[out:json][timeout:8];(");
        String around = String.format(Locale.ROOT, "(around:%d,%.5f,%.5f);", radiusMeters, lat, lon);
        for (String f : overpassFilters) q.append("nwr").append(f).append(around);
        // "tags" drops way node lists (10x smaller); Overpass cuts by id, not distance, so the limit must be generous.
        q.append(");out center tags ").append(limit).append(";");
        return q.toString();
    }

    static List<String> allEnglishWords() {
        List<String> all = new ArrayList<>();
        for (PlaceCategory c : values()) Collections.addAll(all, c.english);
        return all;
    }
}
