package com.example.voiceassistant.features.subscriptions;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Recurring payees Jarvis knows by name: streaming and app subscriptions, gyms, phone / DTH /
 * broadband recharges, insurance premiums, SIPs and loan EMIs. Most specific first ("Amazon Prime"
 * before Amazon, "Airtel Xstream" broadband before Airtel mobile). Pure Java.
 */
public final class Services {
    private Services() {}

    /** What kind of recurring payment it is; SIPs and EMIs are kept apart from subscriptions. */
    public enum Kind { SUBSCRIPTION, RECHARGE, INSURANCE, SIP, EMI }

    private static final class Known {
        final String name;
        final Kind kind;
        final Pattern pattern;
        /** Sold yearly as well as monthly: one big charge is a yearly plan. */
        final boolean yearlyPlan;

        Known(String name, Kind kind, boolean yearlyPlan, String regex) {
            this.name = name;
            this.kind = kind;
            this.yearlyPlan = yearlyPlan;
            this.pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
        }
    }

    private static final Known[] KNOWN = {
            new Known("Amazon Prime", Kind.SUBSCRIPTION, true, "\\b(?:amazon ?prime|prime ?video|primevideo|amzn ?prime)\\b"),
            new Known("Netflix", Kind.SUBSCRIPTION, false, "\\bnetflix"),
            new Known("Spotify", Kind.SUBSCRIPTION, true, "\\bspotify"),
            new Known("YouTube Premium", Kind.SUBSCRIPTION, true, "\\byoutube ?(?:premium|music)?\\b|\\bgoogle ?\\*?youtube"),
            new Known("Google One", Kind.SUBSCRIPTION, true, "\\bgoogle ?\\*?one\\b|\\bgoogle storage\\b"),
            new Known("iCloud", Kind.SUBSCRIPTION, true, "\\bicloud\\b|\\bapple\\.com/bill\\b|\\bapple services\\b|\\bitunes\\b"),
            new Known("Hotstar", Kind.SUBSCRIPTION, true, "\\b(?:jio ?)?hotstar\\b|\\bdisney\\s*\\+?\\s*hotstar\\b|\\bnovi digital\\b"),
            new Known("ZEE5", Kind.SUBSCRIPTION, true, "\\bzee ?5\\b"),
            new Known("SonyLIV", Kind.SUBSCRIPTION, true, "\\bsony ?liv\\b"),
            new Known("JioCinema", Kind.SUBSCRIPTION, true, "\\bjio ?cinema\\b"),
            new Known("JioSaavn", Kind.SUBSCRIPTION, true, "\\bjio ?saavn\\b"),
            new Known("Gaana", Kind.SUBSCRIPTION, true, "\\bgaana\\b"),
            new Known("Audible", Kind.SUBSCRIPTION, true, "\\baudible\\b"),
            new Known("Aha", Kind.SUBSCRIPTION, true, "\\baha ?video\\b"),
            new Known("Sun NXT", Kind.SUBSCRIPTION, true, "\\bsun ?nxt\\b"),
            new Known("Microsoft 365", Kind.SUBSCRIPTION, true, "\\bmicrosoft ?365\\b|\\boffice ?365\\b|\\bmicrosoft\\b"),
            new Known("ChatGPT", Kind.SUBSCRIPTION, false, "\\bchatgpt\\b|\\bopenai\\b"),
            new Known("LinkedIn Premium", Kind.SUBSCRIPTION, true, "\\blinkedin\\b"),
            new Known("Swiggy One", Kind.SUBSCRIPTION, false, "\\bswiggy ?one\\b"),
            new Known("Zomato Gold", Kind.SUBSCRIPTION, false, "\\bzomato ?gold\\b"),
            new Known("Google Play", Kind.SUBSCRIPTION, true, "\\bgoogle ?\\*?play\\b"),
            new Known("Gym", Kind.SUBSCRIPTION, true, "\\bcult ?\\.?fit\\b|\\bcurefit\\b|\\bgold'?s gym\\b|\\banytime fitness\\b"
                    + "|\\bgym\\b|\\bfitness\\b"),
            new Known("Tata Play", Kind.RECHARGE, false, "\\btata ?(?:play|sky)\\b|\\btatasky\\b"),
            new Known("Sun Direct", Kind.RECHARGE, false, "\\bsun ?direct\\b"),
            new Known("Dish TV", Kind.RECHARGE, false, "\\bdish ?tv\\b|\\bd2h\\b"),
            new Known("Airtel broadband", Kind.RECHARGE, false, "\\bairtel ?(?:xstream|broadband|fiber|fibre)\\b"),
            new Known("JioFiber", Kind.RECHARGE, false, "\\bjio ?(?:fiber|fibre|airfiber)\\b"),
            new Known("ACT Fibernet", Kind.RECHARGE, false, "\\bact ?(?:fibernet|broadband)\\b|\\batria convergence\\b"),
            new Known("Hathway", Kind.RECHARGE, false, "\\bhathway\\b"),
            new Known("Airtel", Kind.RECHARGE, false, "\\bairtel\\b(?! ?payments)"),
            new Known("Jio", Kind.RECHARGE, false, "\\b(?:reliance ?)?jio\\b(?! ?mart)"),
            new Known("Vi", Kind.RECHARGE, false, "\\bvodafone\\b|\\bvi (?:prepaid|postpaid|recharge)\\b|\\bvodafone ?idea\\b"),
            new Known("BSNL", Kind.RECHARGE, false, "\\bbsnl\\b"),
            new Known("SIP", Kind.SIP, false, "\\bsip\\b|\\bmutual ?funds?\\b|\\bsystematic investment\\b|\\bgroww\\b|\\bzerodha\\b"
                    + "|\\bkuvera\\b|\\bbse ?star\\b|\\bindian clearing corp|\\biccl\\b|\\bnse clearing\\b|\\bcams\\b|\\bkfintech\\b"),
            new Known("Loan EMI", Kind.EMI, false, "\\bemi\\b|\\bloan\\b|\\bbajaj fin|\\bhdb financial\\b|\\btata capital\\b|\\bhome credit\\b"),
            new Known("LIC premium", Kind.INSURANCE, true, "\\blic\\b|\\blife insurance corp"),
            new Known("Health insurance", Kind.INSURANCE, true, "\\bstar health\\b|\\bniva bupa\\b|\\bcare health\\b|\\bhealth insurance\\b"),
            new Known("Insurance premium", Kind.INSURANCE, true, "\\binsurance\\b|\\bpremium\\b|\\bpolicy\\b|\\bhdfc life\\b"
                    + "|\\bicici pru|\\bmax life\\b|\\bsbi life\\b|\\btata aia\\b|\\backo\\b|\\bgo digit\\b"),
    };

    private static Known find(String text) {
        if (text == null || text.isEmpty()) return null;
        for (Known k : KNOWN) if (k.pattern.matcher(text).find()) return k;
        return null;
    }

    /** The known service named in a message or a payee ("Netflix"), or "". */
    public static String nameIn(String text) {
        Known k = find(text);
        return k == null ? "" : k.name;
    }

    /** The kind of a known service name, or null when Jarvis doesn't know it. */
    public static Kind kindOf(String name) {
        for (Known k : KNOWN) if (k.name.equalsIgnoreCase(name)) return k.kind;
        return null;
    }

    static boolean yearlyPlan(String name) {
        for (Known k : KNOWN) if (k.name.equalsIgnoreCase(name)) return k.yearlyPlan;
        return false;
    }

    /** The known service a spoken phrase names ("netflix", "my youtube premium", "prime"), or "". */
    public static String spoken(String phrase) {
        if (phrase == null) return "";
        String p = phrase.toLowerCase(Locale.ROOT).trim();
        if (p.matches("(?:the |my )?prime")) return "Amazon Prime";
        if (p.matches("(?:the |my )?(?:youtube|yt) ?(?:premium|music)?")) return "YouTube Premium";
        if (p.matches("(?:the |my )?(?:cult|cult fit|cultfit)")) return "Gym";
        return nameIn(p);
    }
}
