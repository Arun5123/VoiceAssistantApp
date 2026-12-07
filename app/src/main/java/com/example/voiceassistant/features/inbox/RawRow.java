package com.example.voiceassistant.features.inbox;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * One item of a list on screen as the accessibility service sees it: its texts top to bottom and,
 * separately, the content descriptions of its icons ("Muted", "Read", "3 unread messages"), plus
 * which side of the screen it sits on (chat bubbles: the owner's own are on the right).
 */
final class RawRow {
    enum Side { LEFT, CENTER, RIGHT }

    final List<String> texts;
    final List<String> descs;
    final Side side;

    RawRow(List<String> texts, List<String> descs, Side side) {
        this.texts = Collections.unmodifiableList(new ArrayList<>(texts));
        this.descs = Collections.unmodifiableList(new ArrayList<>(descs == null ? Collections.emptyList() : descs));
        this.side = side == null ? Side.LEFT : side;
    }

    /** A list row with only texts (tests and simple screens). */
    static RawRow of(String... texts) {
        return new RawRow(Arrays.asList(texts), null, Side.LEFT);
    }

    RawRow withDescs(String... descs) {
        return new RawRow(texts, Arrays.asList(descs), side);
    }

    static RawRow left(String... texts) {
        return new RawRow(Arrays.asList(texts), null, Side.LEFT);
    }

    static RawRow right(String... texts) {
        return new RawRow(Arrays.asList(texts), null, Side.RIGHT);
    }

    static RawRow center(String... texts) {
        return new RawRow(Arrays.asList(texts), null, Side.CENTER);
    }

    /** A key that stays the same while the row scrolls (to drop rows seen twice). */
    String key() {
        return String.join("\u0001", texts) + "\u0002" + String.join("\u0001", descs);
    }

    @Override
    public String toString() {
        return side + " " + texts + (descs.isEmpty() ? "" : " " + descs);
    }
}
