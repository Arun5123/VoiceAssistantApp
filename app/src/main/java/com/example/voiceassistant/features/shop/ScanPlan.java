package com.example.voiceassistant.features.shop;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Before a scan: which apps will be checked (one at a time, in this order) and which will not, and why: not installed, open
 * only (no readable screen: Domino's, and Amazon until its screens are verified), or skipped after repeated read failures.
 * Also the spoken lines of a scan: the intro, the progress line between apps and the partial-answer line. Pure Java.
 */
public final class ScanPlan {
    public enum Why { NOT_INSTALLED, OPEN_ONLY, SKIPPED }

    /** Apps to read, in order. */
    public final List<Platform> scan = new ArrayList<>();
    /** Apps left out, with the reason, in the order asked. */
    public final Map<Platform, Why> left = new LinkedHashMap<>();

    public static ScanPlan make(List<Platform> wanted, Collection<Platform> installed, AppHealth health, long now) {
        ScanPlan p = new ScanPlan();
        for (Platform x : wanted) {
            if (!installed.contains(x)) p.left.put(x, Why.NOT_INSTALLED);
            else if (!x.canRead()) p.left.put(x, Why.OPEN_ONLY);
            else if (health != null && wanted.size() > 1 && health.skip(x, now)) p.left.put(x, Why.SKIPPED); // a named app is always tried
            else p.scan.add(x);
        }
        return p;
    }

    public List<Platform> leftFor(Why w) {
        List<Platform> out = new ArrayList<>();
        for (Map.Entry<Platform, Why> e : left.entrySet()) if (e.getValue() == w) out.add(e.getKey());
        return out;
    }

    /** The first installed app that can at least be opened (for the open-only fallback), or null. */
    public Platform firstOpenable() {
        if (!scan.isEmpty()) return scan.get(0);
        for (Map.Entry<Platform, Why> e : left.entrySet()) if (e.getValue() != Why.NOT_INSTALLED) return e.getKey();
        return null;
    }

    static String names(List<Platform> ps, boolean ta) {
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < ps.size(); k++) {
            if (k > 0) b.append(k == ps.size() - 1 ? (ta ? " மற்றும் " : " and ") : ", ");
            b.append(ps.get(k).label);
        }
        return b.toString();
    }

    /** What is left out and why, one short sentence per reason ("Amazon isn't installed."), or "". */
    public String notes(boolean ta) {
        StringBuilder b = new StringBuilder();
        List<Platform> gone = leftFor(Why.NOT_INSTALLED), open = leftFor(Why.OPEN_ONLY), skip = leftFor(Why.SKIPPED);
        if (!gone.isEmpty()) {
            b.append(ta ? names(gone, true) + " இந்த போனில் நிறுவப்படவில்லை. "
                    : names(gone, false) + (gone.size() == 1 ? " isn't" : " aren't") + " installed. ");
        }
        if (!open.isEmpty()) {
            b.append(ta ? names(open, true) + " ஐத் திறக்க மட்டுமே முடியும், படிக்க முடியாது. "
                    : "I can only open " + names(open, false) + ", not read " + (open.size() == 1 ? "it" : "them") + ". ");
        }
        if (!skip.isEmpty()) {
            b.append(ta ? "கடந்த சில முறை படிக்க முடியாததால் இப்போது " + names(skip, true) + " ஐத் தவிர்க்கிறேன். "
                    : "I'm skipping " + names(skip, false) + " for now: I couldn't read " + (skip.size() == 1 ? "it" : "them") + " the last few times. ");
        }
        return b.toString().trim();
    }

    /** Said before the first app opens: what will be checked, one at a time, and what will not. */
    public String intro(String query, boolean ta) {
        String notes = notes(ta);
        if (scan.isEmpty()) return notes;
        String first = scan.get(0).label;
        String what = scan.size() == 1
                ? (ta ? first + " இல் " + query + " தேடுகிறேன்." : "Checking " + first + " for " + query + ".")
                : (ta ? names(scan, true) + " இல் ஒவ்வொன்றாக " + query + " தேடுகிறேன், முதலில் " + first + "."
                        : "Checking " + names(scan, false) + " for " + query + ", one at a time, starting with " + first + ".");
        return notes.isEmpty() ? what : notes + " " + what;
    }

    /** Between two apps: how the last one went and which is next ("Flipkart: 8 results. Now Meesho, 2 of 3."). */
    public static String progress(Platform done, int rows, Platform next, int index, int total, boolean ta) {
        String was = rows > 0
                ? (ta ? done.label + ": " + rows + " முடிவுகள்." : done.label + ": " + rows + (rows == 1 ? " result." : " results."))
                : (ta ? done.label + " ஐப் படிக்க முடியவில்லை." : "Couldn't read " + done.label + ".");
        if (next == null) return was;
        return was + (ta ? " அடுத்து " + next.label + ", " + total + " இல் " + index + "." : " Now " + next.label + ", " + index + " of " + total + ".");
    }

    /** Said with a partial answer: why the scan stopped early and which apps it did not reach, or "". */
    public static String stopped(ScanBudget.Stop why, List<Platform> notReached, boolean ta) {
        if (why == ScanBudget.Stop.NONE || why == ScanBudget.Stop.USER) return "";
        String rest = notReached.isEmpty() ? "" : (ta ? " " + names(notReached, true) + " பார்க்கவில்லை." : " I didn't get to " + names(notReached, false) + ".");
        if (why == ScanBudget.Stop.MEMORY) {
            return (ta ? "போனில் நினைவகம் குறைவாக உள்ளது, அதனால் முன்பே நிறுத்தினேன்; இது பகுதி பதில்." : "Your phone is low on memory, so I stopped early and this is a partial answer.") + rest;
        }
        return (ta ? "நேரம் அதிகமானதால் நிறுத்தினேன்; இது பகுதி பதில்." : "That was taking too long, so this is a partial answer.") + rest;
    }

    /** Said once per new app version: the screens may have changed. */
    public static String updated(Platform p, boolean ta) {
        return ta ? p.label + " புதுப்பிக்கப்பட்டுள்ளது; அதில் என் வாசிப்பு குறைவாக நம்பகமாக இருக்கலாம்."
                : p.label + " has updated since I last checked it, so reading it may be less reliable.";
    }
}
