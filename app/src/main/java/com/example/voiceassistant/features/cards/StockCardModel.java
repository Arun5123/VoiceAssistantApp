package com.example.voiceassistant.features.cards;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A stock card that fills section by section. Each section is loading (not yet fetched), ready (rows), or
 * has a message ("not available", "you don't hold this"). {@link #toCard()} renders the current state. Pure.
 */
public final class StockCardModel {
    public enum Section { PRICE, VALUATION, RESULTS, DEBT, HOLDERS, DIVIDENDS, POSITION, NEWS }

    private static final class State {
        List<String[]> rows;
        String message;
    }

    private final String name;
    private final String subtitle;
    private final boolean ta;
    private final Map<Section, State> states = new EnumMap<>(Section.class);

    public StockCardModel(String name, String subtitle, boolean tamil) {
        this.name = name;
        this.subtitle = subtitle == null ? "" : subtitle;
        this.ta = tamil;
    }

    /** Sets the section's rows; an empty list becomes "not available". */
    public synchronized StockCardModel rows(Section s, List<String[]> rows) {
        State st = new State();
        if (rows == null || rows.isEmpty()) st.message = StockRows.notAvailable(ta);
        else st.rows = new ArrayList<>(rows);
        states.put(s, st);
        return this;
    }

    /** Sets a one-line message instead of rows (for example "You don't hold this stock"). */
    public synchronized StockCardModel message(Section s, String text) {
        State st = new State();
        st.message = text;
        states.put(s, st);
        return this;
    }

    public synchronized boolean loaded(Section s) {
        return states.containsKey(s);
    }

    public synchronized boolean hasRows(Section s) {
        State st = states.get(s);
        return st != null && st.rows != null;
    }

    public synchronized Card toCard() {
        boolean holdings = hasRows(Section.POSITION);
        Card.Builder b = Card.builder(name).subtitle(subtitle).tamil(ta).sensitive(holdings);
        for (Section s : Section.values()) {
            State st = states.get(s);
            b.section(StockRows.heading(s, ta));
            if (st == null) {
                b.note(StockRows.loading(ta));
            } else if (st.rows != null) {
                for (String[] r : st.rows) {
                    if (s == Section.NEWS) b.note("\u2022 " + r[1]);
                    else b.row(r[0], r[1]);
                }
            } else {
                b.note(st.message);
            }
        }
        b.note(StockRows.footer(ta));
        return b.build();
    }
}
