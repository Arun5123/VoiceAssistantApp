package com.example.voiceassistant.features;

import java.util.List;

/** Same package as FeatureRegistry, to reach its package-private newLazy(). */
public final class LazyProbeAccess {
    private LazyProbeAccess() {}

    public static List<Feature> fresh() {
        return FeatureRegistry.newLazy();
    }

    public static int built(List<Feature> l) {
        return ((FeatureRegistry.Lazy) l).builtCount();
    }
}
