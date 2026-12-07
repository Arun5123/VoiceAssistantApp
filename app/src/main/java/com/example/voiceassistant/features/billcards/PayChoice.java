package com.example.voiceassistant.features.billcards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Which payment apps to offer for a bill, and in what order: the one used most recently first, then the rest by a fixed
 * popularity order, then by name. The first few are shown as buttons, the rest behind "View more". Pure Java.
 */
public final class PayChoice {
    private PayChoice() {}

    /** Buttons shown before "View more". */
    public static final int TOP = 3;

    /** Popular payment apps, in the order used when nothing is known about use. Package names are the Play Store ids. */
    private static final String[] POPULAR = {
            "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp",
            "in.amazon.mShop.android.shopping", "com.dreamplug.androidapp"};

    /** Amazon's shopping app is where Amazon Pay lives; it is not a payment app by name, so it is added here. */
    public static final String AMAZON = "in.amazon.mShop.android.shopping";

    /** One installed app that can be offered. {@code lastUsed} is epoch millis, 0 when never seen in the foreground. */
    public static final class App {
        public final String pkg;
        public final String label;
        public final long lastUsed;

        public App(String pkg, String label, long lastUsed) {
            this.pkg = pkg;
            this.label = label == null || label.isEmpty() ? pkg : label;
            this.lastUsed = lastUsed;
        }
    }

    static int popularRank(String pkg) {
        for (int i = 0; i < POPULAR.length; i++) if (POPULAR[i].equals(pkg)) return i;
        return POPULAR.length;
    }

    /** Most recently used first; never-used apps by popularity, then name. A new list. */
    public static List<App> order(List<App> apps) {
        List<App> out = new ArrayList<>(apps == null ? Collections.<App>emptyList() : apps);
        out.sort(Comparator.comparingLong((App a) -> a.lastUsed).reversed()
                .thenComparingInt((App a) -> popularRank(a.pkg))
                .thenComparing((App a) -> a.label.toLowerCase(Locale.ROOT)));
        return out;
    }

    /** The apps shown as buttons: the first {@link #TOP} of the ordered list. */
    public static List<App> top(List<App> ordered) {
        return new ArrayList<>(ordered.subList(0, Math.min(TOP, ordered.size())));
    }

    /** True when some apps do not fit as buttons, so "View more" is shown. */
    public static boolean hasMore(List<App> ordered) {
        return ordered.size() > TOP;
    }

    /** The label of a button: "Pay with Google Pay". */
    public static String buttonLabel(String appLabel, boolean ta) {
        return ta ? appLabel + " மூலம் செலுத்து" : "Pay with " + appLabel;
    }
}
