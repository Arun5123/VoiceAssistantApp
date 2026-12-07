package com.example.voiceassistant.features.cards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What a detail pop-up shows: a title, an optional subtitle, then sections of label/value rows and notes.
 * Pure data (no Android), built with {@link #builder(String)}:
 * <pre>Card.builder("TCS").subtitle("NSE").section("Price").row("Price", "Rs 3,512").note("Facts, not advice").build()</pre>
 */
public final class Card {
    public enum Kind { SECTION, ROW, NOTE }

    /** One line of the card. SECTION: a = heading. ROW: a = label, b = value. NOTE: a = text. */
    public static final class Item {
        public final Kind kind;
        public final String a;
        public final String b;

        Item(Kind kind, String a, String b) {
            this.kind = kind;
            this.a = a;
            this.b = b;
        }
    }

    public final String title;
    public final String subtitle;
    public final List<Item> items;
    /** True when the rows hold balances or holdings: shown only while the phone is unlocked. */
    public final boolean sensitive;
    /** Seconds after which the pop-up closes itself; 0 = stays until dismissed. */
    public final int autoCloseSeconds;
    /** Tamil card: close button and fallback labels are Tamil. */
    public final boolean tamil;

    private Card(Builder b) {
        this.title = b.title;
        this.subtitle = b.subtitle;
        this.items = Collections.unmodifiableList(new ArrayList<>(b.items));
        this.sensitive = b.sensitive;
        this.autoCloseSeconds = b.autoCloseSeconds;
        this.tamil = b.tamil;
    }

    public static Builder builder(String title) {
        return new Builder(title);
    }

    /** Number of ROW items. */
    public int rowCount() {
        int n = 0;
        for (Item i : items) if (i.kind == Kind.ROW) n++;
        return n;
    }

    public static final class Builder {
        private final String title;
        private String subtitle = "";
        private final List<Item> items = new ArrayList<>();
        private boolean sensitive;
        private int autoCloseSeconds;
        private boolean tamil;

        private Builder(String title) {
            this.title = title == null ? "" : title.trim();
        }

        public Builder subtitle(String s) {
            this.subtitle = s == null ? "" : s.trim();
            return this;
        }

        public Builder section(String heading) {
            if (heading != null && !heading.trim().isEmpty()) items.add(new Item(Kind.SECTION, heading.trim(), ""));
            return this;
        }

        /** A label/value row; a row whose value is null or blank is skipped. */
        public Builder row(String label, String value) {
            if (label == null || value == null || value.trim().isEmpty()) return this;
            items.add(new Item(Kind.ROW, label.trim(), value.trim()));
            return this;
        }

        public Builder note(String text) {
            if (text != null && !text.trim().isEmpty()) items.add(new Item(Kind.NOTE, text.trim(), ""));
            return this;
        }

        /** Mark balances / holdings so the card is withheld on the lock screen. */
        public Builder sensitive(boolean v) {
            this.sensitive = v;
            return this;
        }

        public Builder autoCloseSeconds(int s) {
            this.autoCloseSeconds = Math.max(0, s);
            return this;
        }

        public Builder tamil(boolean v) {
            this.tamil = v;
            return this;
        }

        public Card build() {
            return new Card(this);
        }
    }
}
