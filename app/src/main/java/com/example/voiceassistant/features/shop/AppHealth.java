package com.example.voiceassistant.features.shop;

import java.util.EnumMap;
import java.util.Map;

/**
 * What Jarvis remembers about each shop app between scans: how many reads in a row failed (an app that failed twice in a row is
 * skipped for {@link #COOL_OFF_MS}, then tried again) and which installed version it has already warned about (an app whose
 * versionCode differs from {@link Platform#verifiedVersion} gets one "updated, may be less reliable" line per new version).
 * Pure Java; {@link #encode} / {@link #decode} give the text the store keeps.
 */
public final class AppHealth {
    /** Failed reads in a row before an app is skipped. */
    public static final int SKIP_AFTER = 2;
    /** How long a skipped app stays skipped before Jarvis tries it again. */
    public static final long COOL_OFF_MS = 6 * 3_600_000L;

    private static final class State {
        int failures;
        long lastFailAt;
        long warnedVersion;
    }

    private final Map<Platform, State> states = new EnumMap<>(Platform.class);

    private State of(Platform p) {
        State s = states.get(p);
        if (s == null) {
            s = new State();
            states.put(p, s);
        }
        return s;
    }

    /** A read finished: {@code ok} = rows came back. A success clears the failure count. */
    public void recordRead(Platform p, boolean ok, long now) {
        State s = of(p);
        if (ok) {
            s.failures = 0;
            s.lastFailAt = 0;
        } else {
            s.failures++;
            s.lastFailAt = now;
        }
    }

    public int failures(Platform p) {
        State s = states.get(p);
        return s == null ? 0 : s.failures;
    }

    /** True while the app failed {@link #SKIP_AFTER} times in a row and the cool-off has not passed. */
    public boolean skip(Platform p, long now) {
        State s = states.get(p);
        return s != null && s.failures >= SKIP_AFTER && now - s.lastFailAt < COOL_OFF_MS;
    }

    /**
     * Whether to warn that {@code p} changed since its screens were verified: true once per new installed version (the caller
     * says the line, this remembers it). False when the version is unknown (0 / negative) or equals the verified one.
     */
    public boolean versionWarning(Platform p, long installedVersion) {
        if (installedVersion <= 0 || p.verifiedVersion <= 0 || installedVersion == p.verifiedVersion) return false;
        State s = of(p);
        if (s.warnedVersion == installedVersion) return false;
        s.warnedVersion = installedVersion;
        return true;
    }

    public String encode() {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Platform, State> e : states.entrySet()) {
            State s = e.getValue();
            b.append(e.getKey().name()).append('|').append(s.failures).append('|').append(s.lastFailAt).append('|').append(s.warnedVersion).append('\n');
        }
        return b.toString();
    }

    public static AppHealth decode(String text) {
        AppHealth h = new AppHealth();
        if (text == null) return h;
        for (String line : text.split("\n")) {
            String[] f = line.trim().split("\\|");
            if (f.length != 4) continue;
            try {
                State s = h.of(Platform.valueOf(f[0]));
                s.failures = Integer.parseInt(f[1]);
                s.lastFailAt = Long.parseLong(f[2]);
                s.warnedVersion = Long.parseLong(f[3]);
            } catch (IllegalArgumentException ignored) {
                // an app this build no longer knows, or a damaged line: forget it
            }
        }
        return h;
    }
}
