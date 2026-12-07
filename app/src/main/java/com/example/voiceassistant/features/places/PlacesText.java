package com.example.voiceassistant.features.places;

import java.util.List;

/** Spoken sentences for distances and nearby places, in English and Tamil. Pure Java. */
public final class PlacesText {
    private PlacesText() {}

    /**
     * @param origin      spoken origin, or null for "here"
     * @param roadMeters  road distance, or a negative number when no route was found
     * @param seconds     driving time (only used with a road distance)
     * @param straightMeters great-circle distance, used when there is no road route
     * @param travelTime  the user asked "how long" rather than "how far"
     */
    public static String distance(String destination, String origin, double roadMeters, double seconds,
                                  double straightMeters, boolean travelTime, boolean tamil) {
        if (roadMeters < 0) {
            String km = GeoMath.spokenDistance(straightMeters, tamil);
            if (tamil) {
                return (origin == null ? destination + " இங்கிருந்து" : origin + " முதல் " + destination + " வரை")
                        + " நேர்கோட்டில் சுமார் " + km + ". சாலை வழியைக் கண்டுபிடிக்க முடியவில்லை"
                        + (travelTime ? ", அதனால் பயண நேரத்தைக் கணிக்க முடியவில்லை." : ".");
            }
            return (origin == null ? destination + " is about " + km + " from here in a straight line."
                    : "From " + origin + " to " + destination + " it's about " + km + " in a straight line.")
                    + " I couldn't get a road route" + (travelTime ? ", so I can't estimate the driving time." : ".");
        }
        String km = GeoMath.spokenDistance(roadMeters, tamil);
        String time = GeoMath.spokenDuration(seconds, tamil);
        if (tamil) {
            String trip = origin == null ? destination : origin + " முதல் " + destination + " வரை";
            if (travelTime) {
                return trip + " காரில் செல்ல போக்குவரத்து இல்லாமல் சுமார் " + time + " ஆகும். சாலை வழியாக " + km + ".";
            }
            return trip + (origin == null ? " சாலை வழியாக சுமார் " + km + " தொலைவில் உள்ளது."
                    : " சாலை வழியாக சுமார் " + km + ".")
                    + " காரில் போக்குவரத்து இல்லாமல் சுமார் " + time + " ஆகும்.";
        }
        if (travelTime) {
            return "Driving " + (origin == null ? "to " + destination : "from " + origin + " to " + destination)
                    + " takes about " + time + " without traffic. It's " + km + " by road.";
        }
        return (origin == null ? destination + " is about " + km + " away by road,"
                : "From " + origin + " to " + destination + " it's about " + km + " by road,")
                + " roughly " + time + " of driving without traffic.";
    }

    /** "The nearest ATMs are ...; Shall I navigate to the nearest one?" (places must not be empty). */
    public static String nearbyList(PlaceCategory category, List<Place> places, boolean approximate, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        if (places.size() == 1) {
            Place p = places.get(0);
            if (tamil) {
                sb.append("அருகிலுள்ள ").append(category.tamilLabel).append(" ").append(name(p, category, true))
                        .append(", ").append(GeoMath.spokenDistance(p.distance, true)).append(" தொலைவில் உள்ளது.");
            } else {
                sb.append("The nearest ").append(category.label).append(" is ").append(name(p, category, false))
                        .append(", ").append(GeoMath.spokenDistance(p.distance, false)).append(" away.");
            }
        } else {
            sb.append(tamil ? "உங்களுக்கு அருகிலுள்ள " + category.tamilLabel + ": "
                    : "The nearest " + category.plural + " are ");
            for (int i = 0; i < places.size(); i++) {
                Place p = places.get(i);
                if (i > 0) sb.append(i == places.size() - 1 && !tamil ? "; and " : "; ");
                sb.append(name(p, category, tamil)).append(", ").append(GeoMath.spokenDistance(p.distance, tamil));
                if (i == 0 && !tamil) sb.append(" away");
            }
            sb.append('.');
        }
        if (approximate) {
            sb.append(tamil ? " உங்கள் இருப்பிடம் தோராயமானது என்பதால் தூரங்கள் சற்று மாறலாம்."
                    : " Your location is approximate, so the distances may be a little off.");
        }
        sb.append(tamil ? (places.size() == 1 ? " அங்கே வழி காட்டட்டுமா?" : " அருகிலுள்ளதற்கு வழி காட்டட்டுமா?")
                : (places.size() == 1 ? " Shall I navigate there?" : " Shall I navigate to the nearest one?"));
        return sb.toString();
    }

    /** A place's spoken name; unnamed map entries are described instead. */
    public static String name(Place p, PlaceCategory category, boolean tamil) {
        if (!PlaceRanker.isUnnamed(p.name)) return p.name.trim();
        return tamil ? "பெயரில்லாத ஒரு " + category.tamilLabel : "an unnamed " + category.label;
    }

    public static String noneFound(PlaceCategory category, boolean tamil) {
        return tamil ? "5 கிலோமீட்டருக்குள் " + category.tamilLabel + " எதுவும் வரைபடத்தில் கிடைக்கவில்லை."
                : "I couldn't find any " + category.label + " within 5 kilometres on the map.";
    }
}
