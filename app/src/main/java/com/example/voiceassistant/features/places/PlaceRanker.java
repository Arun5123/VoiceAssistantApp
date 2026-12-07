package com.example.voiceassistant.features.places;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Orders search results by distance and drops duplicates (the same place mapped twice). */
public final class PlaceRanker {
    /** Two results with the same name this close together are one place (node + building). */
    static final double SAME_PLACE_METERS = 150;

    private PlaceRanker() {}

    /**
     * Nearest first, at most {@code limit}, none beyond {@code maxMeters}. Named places are
     * preferred over unnamed ones only when the unnamed one isn't much closer (half the distance).
     */
    public static List<Place> nearest(List<Place> found, double lat, double lon, double maxMeters, int limit) {
        List<Place> withDistance = new ArrayList<>();
        for (Place p : found) {
            Place d = p.withDistanceFrom(lat, lon);
            if (d.distance <= maxMeters) withDistance.add(d);
        }
        withDistance.sort(Comparator.comparingDouble(p -> p.distance));

        List<Place> unique = new ArrayList<>();
        for (Place p : withDistance) {
            boolean dup = false;
            for (Place u : unique) {
                double apart = GeoMath.distanceMeters(p.lat, p.lon, u.lat, u.lon);
                if (apart < SAME_PLACE_METERS && sameName(p.name, u.name)) {
                    dup = true;
                    break;
                }
            }
            if (!dup) unique.add(p);
        }

        // Spoken lists of "an unnamed ATM" are useless: push unnamed ones behind named ones
        // unless they are clearly closer.
        List<Place> ordered = new ArrayList<>();
        List<Place> unnamed = new ArrayList<>();
        for (Place p : unique) {
            if (isUnnamed(p.name)) unnamed.add(p);
            else ordered.add(p);
        }
        for (Place u : unnamed) {
            int at = ordered.size();
            for (int i = 0; i < ordered.size(); i++) {
                if (u.distance * 2 < ordered.get(i).distance) {
                    at = i;
                    break;
                }
            }
            ordered.add(at, u);
        }
        return ordered.size() > limit ? new ArrayList<>(ordered.subList(0, limit)) : ordered;
    }

    static boolean isUnnamed(String name) {
        return name == null || name.trim().isEmpty();
    }

    private static boolean sameName(String a, String b) {
        if (isUnnamed(a) || isUnnamed(b)) return isUnnamed(a) && isUnnamed(b);
        return a.trim().toLowerCase(Locale.ROOT).equals(b.trim().toLowerCase(Locale.ROOT));
    }
}
