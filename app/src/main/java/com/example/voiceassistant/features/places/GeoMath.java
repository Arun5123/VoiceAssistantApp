package com.example.voiceassistant.features.places;

import java.util.Locale;

/** Distances, bounding boxes, spoken distances/durations and map links. Pure Java. */
public final class GeoMath {
    private static final double EARTH_RADIUS_M = 6_371_000;

    private GeoMath() {}

    /** Great-circle distance in metres. */
    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** {west, north, east, south} around a point, the order Nominatim's viewbox expects. */
    public static double[] viewbox(double lat, double lon, double radiusMeters) {
        double dLat = Math.toDegrees(radiusMeters / EARTH_RADIUS_M);
        double cos = Math.max(0.01, Math.cos(Math.toRadians(lat)));
        double dLon = dLat / cos;
        return new double[]{lon - dLon, lat + dLat, lon + dLon, lat - dLat};
    }

    public static String viewboxParam(double lat, double lon, double radiusMeters) {
        double[] b = viewbox(lat, lon, radiusMeters);
        return String.format(Locale.ROOT, "%.5f,%.5f,%.5f,%.5f", b[0], b[1], b[2], b[3]);
    }

    /** "350 metres", "1.2 kilometres", "455 kilometres" (Tamil: "1.2 கிலோமீட்டர்"). */
    public static String spokenDistance(double meters, boolean tamil) {
        if (meters < 950) {
            long m = Math.max(10, Math.round(meters / 10.0) * 10);
            return m + (tamil ? " மீட்டர்" : " metres");
        }
        double km = meters / 1000.0;
        String number;
        if (km < 10) {
            number = String.format(Locale.ROOT, "%.1f", km);
            if (number.endsWith(".0")) number = number.substring(0, number.length() - 2);
        } else {
            number = String.valueOf(Math.round(km));
        }
        boolean one = number.equals("1");
        return number + (tamil ? " கிலோமீட்டர்" : one ? " kilometre" : " kilometres");
    }

    /** "45 minutes", "2 hours 15 minutes", "1 hour" (rounded to 5 minutes above an hour). */
    public static String spokenDuration(double seconds, boolean tamil) {
        long minutes = Math.max(1, Math.round(seconds / 60.0));
        if (minutes >= 60) minutes = Math.round(minutes / 5.0) * 5;
        long h = minutes / 60;
        long m = minutes % 60;
        StringBuilder sb = new StringBuilder();
        if (h > 0) {
            sb.append(h).append(tamil ? " மணி நேரம்" : h == 1 ? " hour" : " hours");
        }
        if (m > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(m).append(tamil ? " நிமிடம்" : m == 1 ? " minute" : " minutes");
        }
        return sb.toString();
    }

    /** A pin anyone can open, used when sharing the user's location. */
    public static String mapsLink(double lat, double lon) {
        return String.format(Locale.ROOT, "https://maps.google.com/?q=%.6f,%.6f", lat, lon);
    }

    public static String latLon(double lat, double lon) {
        return String.format(Locale.ROOT, "%.6f,%.6f", lat, lon);
    }

    /** Google Maps turn-by-turn intent URI. */
    public static String navigationUri(String destination) {
        return "google.navigation:q=" + encode(destination);
    }

    /** Works in any browser when the Maps app is missing. */
    public static String directionsUrl(String destination) {
        return "https://www.google.com/maps/dir/?api=1&destination=" + encode(destination);
    }

    public static String searchUrl(String query) {
        return "https://www.google.com/maps/search/?api=1&query=" + encode(query);
    }

    static String encode(String s) {
        try {
            // Commas stay literal so "lat,lon" destinations read as coordinates.
            return java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20").replace("%2C", ",");
        } catch (java.io.UnsupportedEncodingException e) {
            return s;
        }
    }
}
