package com.example.voiceassistant.features.perms;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** One line of the Permissions centre: what Jarvis asks for, in plain words, and how it is granted. Pure data. */
public final class PermItem {
    /** RUNTIME: the Android dialog; SECURE: Jarvis's own accessibility service or notification listener; SPECIAL: a Settings screen or role dialog only. */
    public enum Kind { RUNTIME, SECURE, SPECIAL }

    public final String id;
    public final Kind kind;
    public final String group;
    public final String titleEn, titleTa, whyEn, whyTa;
    /** The Manifest permission names for a RUNTIME item (all must be granted); empty otherwise. */
    public final List<String> perms;
    /** Ticked from the start. */
    public final boolean recommended;

    PermItem(String id, Kind kind, String group, String titleEn, String titleTa, String whyEn, String whyTa,
             boolean recommended, String... perms) {
        this.id = id;
        this.kind = kind;
        this.group = group;
        this.titleEn = titleEn;
        this.titleTa = titleTa;
        this.whyEn = whyEn;
        this.whyTa = whyTa;
        this.recommended = recommended;
        this.perms = perms.length == 0 ? Collections.<String>emptyList() : Collections.unmodifiableList(Arrays.asList(perms));
    }

    public String title(boolean ta) {
        return ta ? titleTa : titleEn;
    }

    public String why(boolean ta) {
        return ta ? whyTa : whyEn;
    }
}
