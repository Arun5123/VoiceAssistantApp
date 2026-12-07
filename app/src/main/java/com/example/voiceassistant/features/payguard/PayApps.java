package com.example.voiceassistant.features.payguard;

import java.util.Locale;
import java.util.Set;

/**
 * Which apps are payment or bank apps, so Jarvis can step aside for them. Pure: package names in, answers out.
 *
 * <p>A known list (GPay, PhonePe, Paytm, BHIM, CRED, Samsung Pay, a few banks) plus a word heuristic on the package
 * name: a segment that is "upi", "pay", "payment", "banking", "yono", "paisa" and so on, or any segment with "bank"
 * in it, or a bank's short name as a whole segment ("sbi", "hdfc", "icici", "axis", "kotak"...). The owner can add
 * more by voice ("that app is a payment app"), stored in {@link PayGuardPrefs}.
 *
 * <p>The package names in {@link #KNOWN} were written from memory; the heuristic is the safety net if one is wrong.
 * Since batch 16 (review S8) the one "never read" list ({@code features.neverread.NeverRead}) adds its known banks, UPI apps,
 * publisher prefixes and the apps on this phone that handle UPI pay links, so step-aside covers at least what screen reading
 * refuses to read.
 */
public final class PayApps {
    private PayApps() {}

    /** Known payment and bank apps: package, then the name Jarvis says aloud. */
    static final String[][] KNOWN = {
            {"com.google.android.apps.nbu.paisa.user", "Google Pay"},
            {"com.phonepe.app", "PhonePe"},
            {"net.one97.paytm", "Paytm"},
            {"in.org.npci.upiapp", "BHIM"},
            {"com.dreamplug.androidapp", "CRED"},
            {"com.sbi.lotusintouch", "SBI YONO"},
            {"com.sbi.SBIFreedomPlus", "SBI YONO Lite"},
            {"com.snapwork.hdfc", "HDFC Bank"},
            {"com.csam.icici.bank.imobile", "ICICI iMobile"},
            {"com.axis.mobile", "Axis Mobile"},
            {"com.msf.kbank.mobile", "Kotak 811"},
            {"com.samsung.android.spay", "Samsung Pay"},
            {"com.google.android.apps.walletnfcrel", "Google Wallet"}
    };

    /** Package-name segments that mean payments or banking. */
    private static final String[] PAY_SEGMENTS = {"upi", "bhim", "npci", "paisa", "phonepe", "paytm", "gpay", "spay",
            "pay", "payment", "payments", "netbanking", "yono", "imobile", "banking"};

    /** Bank short names, matched only as a whole segment ("com.sbi.x"), never inside a word. */
    private static final String[] BANK_SEGMENTS = {"sbi", "hdfc", "icici", "axis", "kotak", "yesbank", "indusind", "idfc",
            "canara", "pnb", "rbl", "idbi", "bandhan"};

    /** True for a known payment or bank app, a user-added package, or one that looks like one. */
    public static boolean isPaymentApp(String pkg, Set<String> userPackages) {
        if (pkg == null || pkg.trim().isEmpty()) return false;
        String p = pkg.trim();
        if (userPackages != null && userPackages.contains(p)) return true;
        return knownName(p) != null || looksLikePayment(p)
                || com.example.voiceassistant.features.neverread.NeverRead.isPaymentLike(p);
    }

    /** The spoken name for a payment app: the known name, else "the payment app". Never null. */
    public static String labelOf(String pkg) {
        String known = knownName(pkg == null ? "" : pkg.trim());
        if (known == null) known = com.example.voiceassistant.features.neverread.NeverRead.labelOf(pkg);
        return known != null ? known : "the payment app";
    }

    /** The known name for a package in {@link #KNOWN}, or null. */
    static String knownName(String pkg) {
        for (String[] row : KNOWN) if (row[0].equals(pkg)) return row[1];
        return null;
    }

    /** The word heuristic on the package name alone. */
    static boolean looksLikePayment(String pkg) {
        String[] segments = pkg.toLowerCase(Locale.ROOT).split("\\.");
        for (String s : segments) {
            if (s.isEmpty()) continue;
            if (s.contains("bank")) return true;
            for (String w : PAY_SEGMENTS) if (s.equals(w)) return true;
            for (String b : BANK_SEGMENTS) if (s.equals(b)) return true;
        }
        return false;
    }
}
