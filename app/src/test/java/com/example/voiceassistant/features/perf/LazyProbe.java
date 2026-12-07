package com.example.voiceassistant.features.perf;

import com.example.voiceassistant.features.Feature;

import java.util.List;

/** Test bridge to the registry's package-private lazy list (declared in package features, so the bridge lives there too). */
final class LazyProbe {
    private LazyProbe() {}

    static List<Feature> fresh() {
        return com.example.voiceassistant.features.LazyProbeAccess.fresh();
    }

    static int built(List<Feature> l) {
        return com.example.voiceassistant.features.LazyProbeAccess.built(l);
    }
}
