package com.example.voiceassistant.features.billcards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The list the pop-up shows and the bill the owner opened last (for "mark it paid"). In memory only. */
public final class BillCardsState {
    private BillCardsState() {}

    /** "Mark it paid" works this long after a payment app was opened from a bill card. */
    static final long MARK_WINDOW_MS = 2 * 60 * 60_000L;

    private static volatile List<PendingBill> shown = Collections.emptyList();
    private static volatile PendingBill last;
    private static volatile long lastAt;

    public static void setShown(List<PendingBill> bills) {
        shown = bills == null ? Collections.<PendingBill>emptyList() : Collections.unmodifiableList(new ArrayList<>(bills));
    }

    public static List<PendingBill> shown() {
        return shown;
    }

    /** Remembers the bill a payment app was opened for. */
    public static void opened(PendingBill bill, long now) {
        last = bill;
        lastAt = now;
    }

    /** The bill opened last, or null when none or it was long ago. */
    public static PendingBill lastOpened(long now) {
        PendingBill b = last;
        return b != null && now - lastAt <= MARK_WINDOW_MS ? b : null;
    }

    public static void clearLast() {
        last = null;
    }
}
