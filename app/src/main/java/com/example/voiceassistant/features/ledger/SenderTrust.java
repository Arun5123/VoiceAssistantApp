package com.example.voiceassistant.features.ledger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which SMS senders may add to balances and totals (batch 12, decision 15). A money or balance message counts when its sender header
 * is a bank or wallet the app knows ({@link Banks}), or one the user said to trust. It does NOT count when the header is not
 * recognised and not trusted, or the user said to ignore it: such a message stays in the book but never reaches a total, so a
 * look-alike sender cannot move the user's money figures. The two lists are editable by voice ("ignore sender XYZ", "trust sender XYZ").
 * Messages without a sender header (older entries, phone numbers) are not judged. Pure Java.
 */
public final class SenderTrust {
    private SenderTrust() {}

    /** The user's two lists, as sender headers ("HDFCBK"). */
    public static final class Lists {
        public final Set<String> ignored = new LinkedHashSet<>();
        public final Set<String> trusted = new LinkedHashSet<>();
    }

    /** "VM-HDFCBK-S", "hdfcbk", " Hdfc-Bk " -> "HDFCBK". */
    public static String header(String raw) {
        return Banks.header(raw == null ? "" : raw.trim());
    }

    /** Whether the sender header is a bank or wallet the app knows. */
    public static boolean known(String header) {
        return header != null && !header.isEmpty() && !Banks.fromHeader(header).isEmpty();
    }

    /** True when the message must not count towards any balance or total. */
    public static boolean excluded(Parsed p, Lists lists) {
        if (p == null || p.sender == null || p.sender.isEmpty()) return false;
        if (p.kind != Parsed.Kind.TRANSACTION && p.kind != Parsed.Kind.BALANCE) return false;
        if (lists != null && lists.ignored.contains(p.sender)) return true;
        if (lists != null && lists.trusted.contains(p.sender)) return false;
        return !known(p.sender);
    }

    /** Senders of money or balance messages in the book that do not count, with how many messages each sent (user-ignored included). */
    public static Map<String, Integer> excludedSenders(List<Parsed> entries, Lists lists) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Parsed p : entries) if (excluded(p, lists)) out.merge(p.sender, 1, Integer::sum);
        return out;
    }

    // ------------------------------------------------------------------ the spoken lists

    public static String listText(Map<String, Integer> excluded, Lists lists, boolean ta) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Integer> e : excluded.entrySet()) {
            boolean mine = lists.ignored.contains(e.getKey());
            parts.add(e.getKey() + " (" + e.getValue() + (ta ? " மெசேஜ்" : e.getValue() == 1 ? " message" : " messages") + (mine ? (ta ? ", நீங்கள் தவிர்த்தது" : ", ignored by you") : "") + ")");
        }
        if (parts.isEmpty()) {
            return ta ? "எந்த அனுப்புநரும் தவிர்க்கப்படவில்லை; எல்லா வங்கி மெசேஜ்களும் கணக்கில் சேர்கின்றன."
                    : "No sender is being left out; every bank message counts.";
        }
        String names = String.join(", ", parts);
        return ta ? "இவற்றின் மெசேஜ்கள் மொத்தத்தில் சேர்க்கப்படவில்லை: " + names + ". சேர்க்க 'trust sender' என்று சொல்லுங்கள்."
                : "These senders are left out of your totals: " + names + ". Say trust sender and the name to count one.";
    }

    public static String ignored(String header, boolean ta) {
        return ta ? header + " அனுப்பும் மெசேஜ்களை இனி மொத்தத்தில் சேர்க்க மாட்டேன்." : "Okay, messages from " + header + " will not count towards your balances or totals.";
    }

    public static String trusted(String header, boolean ta) {
        return ta ? header + " அனுப்பும் மெசேஜ்களை இனி மொத்தத்தில் சேர்ப்பேன்." : "Okay, messages from " + header + " will count from now on.";
    }

    /** The new unverified senders to tell the user about once ("a message from XYZ looked like money but I don't know the sender"). */
    public static Set<String> newUnknown(List<Parsed> entries, Lists lists, Set<String> alreadyTold) {
        Set<String> out = new LinkedHashSet<>();
        for (Parsed p : entries) {
            if (excluded(p, lists) && !lists.ignored.contains(p.sender) && !alreadyTold.contains(p.sender)) out.add(p.sender);
        }
        return Collections.unmodifiableSet(out);
    }
}
