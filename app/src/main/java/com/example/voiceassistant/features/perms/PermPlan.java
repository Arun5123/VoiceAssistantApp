package com.example.voiceassistant.features.perms;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What "Allow selected" does, in order: ONE batched request for the runtime permissions, then Jarvis's own two services switched on
 * directly (when WRITE_SECURE_SETTINGS is granted) or through their Settings pages, then the Settings-only items one at a time.
 * Items already granted are skipped. Pure.
 */
public final class PermPlan {
    /** The Manifest names for the single requestPermissions call (no duplicates). */
    public final List<String> runtimePerms;
    /** SECURE items still to switch on: ACCESSIBILITY and LISTENER. */
    public final List<PermItem> secure;
    /** SPECIAL items to walk through, in {@link PermCatalog#SPECIAL_ORDER}. */
    public final List<PermItem> specials;

    private PermPlan(List<String> runtimePerms, List<PermItem> secure, List<PermItem> specials) {
        this.runtimePerms = runtimePerms;
        this.secure = secure;
        this.specials = specials;
    }

    public boolean isEmpty() {
        return runtimePerms.isEmpty() && secure.isEmpty() && specials.isEmpty();
    }

    /**
     * @param rows     the live rows
     * @param selected ids the owner ticked
     * @param granted  Manifest permissions that are already granted (so a half-granted item only asks for the rest)
     */
    public static PermPlan build(List<PermCatalog.Row> rows, Set<String> selected, Set<String> granted) {
        Set<String> perms = new LinkedHashSet<>();
        List<PermItem> secure = new ArrayList<>();
        List<PermItem> special = new ArrayList<>();
        for (PermCatalog.Row r : rows) {
            if (r.granted || selected == null || !selected.contains(r.item.id)) continue;
            switch (r.item.kind) {
                case RUNTIME:
                    for (String p : r.item.perms) if (granted == null || !granted.contains(p)) perms.add(p);
                    break;
                case SECURE:
                    secure.add(r.item);
                    break;
                default:
                    special.add(r.item);
            }
        }
        List<PermItem> ordered = new ArrayList<>();
        for (String id : PermCatalog.SPECIAL_ORDER) {
            for (PermItem i : special) if (i.id.equals(id)) ordered.add(i);
        }
        return new PermPlan(new ArrayList<>(perms), secure, ordered);
    }

    /** The guided Next sequence: the secure items the direct switch-on did not reach (they open Android's page), then the specials. */
    public List<PermItem> guided(List<PermItem> secureLeft) {
        List<PermItem> out = new ArrayList<>();
        if (secureLeft != null) out.addAll(secureLeft);
        out.addAll(specials);
        return out;
    }
}
