package com.example.voiceassistant.features.geo;

/** A place the user named ("home", "office", "the gym") with its position. Pure Java. */
final class SavedPlace {
    /** Smallest circle: a house or an office building. */
    static final float MIN_RADIUS_M = 150f;
    /** Largest circle: a big city ("when I reach Chennai"). */
    static final float MAX_RADIUS_M = 20_000f;
    /** A "here" fix this vague widens the circle at most this far. */
    private static final float MAX_ACCURACY_RADIUS_M = 500f;

    /** Normalised name from {@link PlaceNames#key}; "" for an unsaved geocoding result. */
    final String key;
    /** How Jarvis says it: "home", "the office", "Anna Nagar, Chennai". */
    final String label;
    final double lat;
    final double lon;
    /** Accuracy of the fix in metres when saved from "here"; 0 when unknown (geocoded). */
    final float accuracy;
    /** Size of a looked-up area (a town, a suburb) in metres; 0 for a spot. */
    final float area;

    SavedPlace(String key, String label, double lat, double lon, float accuracy) {
        this(key, label, lat, lon, accuracy, 0f);
    }

    SavedPlace(String key, String label, double lat, double lon, float accuracy, float area) {
        this.key = key == null ? "" : key;
        this.label = label == null ? "" : label;
        this.lat = lat;
        this.lon = lon;
        this.accuracy = accuracy;
        this.area = area;
    }

    SavedPlace withKey(String newKey, String newLabel) {
        return new SavedPlace(newKey, newLabel, lat, lon, accuracy, area);
    }

    /**
     * The circle Android watches: 150 m for a spot, wider for a vague "here" fix, and the size of
     * the area for a town or suburb (150 m around the middle of Chennai would never be crossed).
     */
    float radius() {
        float r = area > 0 ? area : Math.min(Math.max(accuracy, 0f), MAX_ACCURACY_RADIUS_M);
        return Math.max(MIN_RADIUS_M, Math.min(r, MAX_RADIUS_M));
    }

    /**
     * Area radius from a lookup's bounding box (south, north, west, east in degrees): half its
     * shorter side, in metres; 0 for a spot-sized box.
     */
    static float areaRadius(double south, double north, double west, double east) {
        if (Double.isNaN(south) || Double.isNaN(north) || Double.isNaN(west) || Double.isNaN(east)) return 0f;
        double midLat = (south + north) / 2;
        double h = TriggerRules.distanceMetres(south, west, north, west);
        double w = TriggerRules.distanceMetres(midLat, west, midLat, east);
        double r = Math.min(h, w) / 2;
        return r <= MIN_RADIUS_M ? 0f : (float) Math.min(r, MAX_RADIUS_M);
    }
}
