package com.example.voiceassistant.features.devkit;

import com.example.voiceassistant.features.timetools.PlaceZones;

import java.util.function.Function;

/** Place name to IANA zone, from the offline table the world clock already has. */
final class PlaceLookup {
    private PlaceLookup() {}

    static Function<String, String> fn() {
        return phrase -> {
            PlaceZones.Place p = PlaceZones.lookup(phrase);
            return p == null ? null : p.zone;
        };
    }
}
