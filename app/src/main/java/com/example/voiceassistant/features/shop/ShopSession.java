package com.example.voiceassistant.features.shop;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import java.util.ArrayList;
import java.util.List;

/** The last scan (kept in memory for follow-ups and the compare screen) and the user's cards (kept on the phone). */
public final class ShopSession {
    private ShopSession() {}

    private static final long FRESH_MS = 20 * 60_000L;

    /** Rows of the last scan, as read (unranked). */
    private static volatile List<Offer> rows = new ArrayList<>();
    private static volatile String query = "";
    private static volatile long at;
    private static volatile Ranker.Sort sort = Ranker.Sort.BEST;
    private static volatile Ranker.Result ranked;
    private static volatile List<Platform> unreadable = new ArrayList<>();
    private static volatile Platform.Kind kind = Platform.Kind.SHOPPING;
    private static volatile boolean payRuleSaid;
    /** The numbered list last shown and spoken (what "add number 2 to the cart" refers to). */
    private static volatile List<Compare.Row> numbered = new ArrayList<>();

    public static synchronized void store(String q, List<Offer> read, List<Platform> couldNot, Platform.Kind k, Ranker.Sort s) {
        rows = new ArrayList<>(read);
        query = q;
        unreadable = new ArrayList<>(couldNot);
        kind = k;
        sort = s;
        at = System.currentTimeMillis();
        ranked = Ranker.rank(q, rows, s);
        numbered = Compare.build(ranked);
        payRuleSaid = false;
    }

    public static synchronized Ranker.Result resort(Ranker.Sort s) {
        sort = s;
        ranked = Ranker.rank(query, rows, s);
        numbered = Compare.build(ranked);
        at = System.currentTimeMillis();
        return ranked;
    }

    /** The numbered list of the last compare (empty for food or before any search). */
    public static List<Compare.Row> numbered() {
        return ranked == null || ranked.food ? new ArrayList<>() : numbered;
    }

    /** How many rows the last scan read (before ranking), for "I read 14 items". */
    public static int rowCount() {
        return rows.size();
    }

    /** The row with this number, or null. */
    public static Compare.Row row(int number) {
        for (Compare.Row r : numbered()) if (r.number == number) return r;
        return null;
    }

    public static boolean fresh() {
        return ranked != null && System.currentTimeMillis() - at < FRESH_MS;
    }

    public static Ranker.Result result() {
        return ranked;
    }

    public static String query() {
        return query;
    }

    public static Ranker.Sort sort() {
        return sort;
    }

    public static Platform.Kind kind() {
        return kind;
    }

    public static List<Platform> unreadable() {
        return unreadable;
    }

    /** The "paying is always your step" line is said once per search. */
    public static boolean takePayRuleTurn() {
        boolean first = !payRuleSaid;
        payRuleSaid = true;
        return first;
    }

    public static void clear() {
        rows = new ArrayList<>();
        ranked = null;
        numbered = new ArrayList<>();
    }

    // ------------------------------------------------------------------ app health (read failures, versions)

    private static final String HEALTH = "health";

    public static synchronized AppHealth health(Context c) {
        try {
            return AppHealth.decode(JsonStore.of(c, "shop").string(HEALTH, ""));
        } catch (RuntimeException e) {
            return new AppHealth();
        }
    }

    public static synchronized void saveHealth(Context c, AppHealth h) {
        try {
            JsonStore.of(c, "shop").put(HEALTH, h.encode());
        } catch (RuntimeException ignored) {
            // not kept: the next scan simply tries every app
        }
    }

    /** One app read finished (ok = rows came back): kept for "skip after repeated failures". */
    public static synchronized void recordRead(Context c, Platform p, boolean ok) {
        AppHealth h = health(c);
        h.recordRead(p, ok, System.currentTimeMillis());
        saveHealth(c, h);
    }

    // ------------------------------------------------------------------ cards

    private static final String KEY = "cards";

    public static CardBook cards(Context c) {
        return CardBook.decode(JsonStore.of(c, "shop").string(KEY, ""));
    }

    public static void saveCards(Context c, CardBook b) {
        JsonStore.of(c, "shop").put(KEY, b.encode());
    }
}
