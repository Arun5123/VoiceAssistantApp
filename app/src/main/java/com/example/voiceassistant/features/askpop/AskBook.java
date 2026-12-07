package com.example.voiceassistant.features.askpop;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** What has been posted, answered and replaced (in memory; a restart makes every old question stale by expiry). Pure. */
public final class AskBook {
    private static final int KEEP = 200;

    private final Set<String> posted = new LinkedHashSet<>();
    private final Set<String> answered = new LinkedHashSet<>();
    private final Set<String> superseded = new LinkedHashSet<>();
    private final Map<String, String> slotLatest = new HashMap<>();

    /** True the first time this question id is seen: at most one notification per question. */
    public synchronized boolean firstPost(String id) {
        if (id == null || posted.contains(id) || answered.contains(id)) return false;
        posted.add(id);
        trim(posted);
        return true;
    }

    /** The question becomes its slot's current one; returns the id it replaced (to dismiss its notification), or null. */
    public synchronized String supersede(String slot, String id) {
        String old = slotLatest.put(slot, id);
        if (old != null && !old.equals(id)) {
            superseded.add(old);
            trim(superseded);
            return old;
        }
        return null;
    }

    public synchronized void markAnswered(String id) {
        answered.add(id);
        trim(answered);
    }

    public synchronized AskRules.Status status(String id) {
        if (answered.contains(id)) return AskRules.Status.ANSWERED;
        if (superseded.contains(id)) return AskRules.Status.SUPERSEDED;
        return AskRules.Status.OPEN;
    }

    private static void trim(Set<String> s) {
        while (s.size() > KEEP) {
            String first = s.iterator().next();
            s.remove(first);
        }
    }
}
