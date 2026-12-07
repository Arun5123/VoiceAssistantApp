package com.example.voiceassistant.features.splitbill;

import java.util.ArrayList;
import java.util.List;

/**
 * The shares of a split bill. Set shares ("Ravi's share is 500") come off first, then the extras
 * ("Ravi had extra 300"), and what's left is shared equally. Everyone else's share is rounded to
 * whole rupees; the user (or, without the user, whoever paid, else the last person) takes the
 * rounding difference so the shares always add up to the bill exactly. Pure Java.
 */
public final class SplitMath {
    private SplitMath() {}

    public static final class Share {
        public final String name;
        public final boolean me;
        public final double amount;

        Share(String name, boolean me, double amount) {
            this.name = name;
            this.me = me;
            this.amount = amount;
        }

        @Override
        public String toString() {
            return (me ? "me" : name) + "=" + amount;
        }
    }

    /** The shares, or an error message key when the numbers don't work. */
    public static final class Result {
        public final List<Share> shares;
        /** null when fine; "extras" when set shares and extras are more than the bill; "fixed" when set shares don't add up. */
        public final String error;

        Result(List<Share> shares, String error) {
            this.shares = shares;
            this.error = error;
        }
    }

    public static Result compute(double total, List<SplitParser.Part> parts, String payer) {
        List<Share> out = new ArrayList<>();
        if (total <= 0 || parts.isEmpty()) return new Result(out, "empty");
        double fixedSum = 0, extraSum = 0;
        int flexible = 0;
        for (SplitParser.Part p : parts) {
            if (p.hasFixed()) {
                fixedSum += p.fixed;
            } else {
                flexible++;
                extraSum += p.extra;
            }
        }
        if (flexible == 0 && Math.abs(fixedSum - total) > 0.5) return new Result(out, "fixed");
        double rest = total - fixedSum - extraSum;
        if (rest < -0.005) return new Result(out, "extras");
        double base = flexible == 0 ? 0 : rest / flexible;
        int absorber = absorber(parts, payer);
        double sumOthers = 0;
        double[] amounts = new double[parts.size()];
        for (int i = 0; i < parts.size(); i++) {
            SplitParser.Part p = parts.get(i);
            double raw = p.hasFixed() ? p.fixed : base + p.extra;
            if (raw < -0.005) return new Result(new ArrayList<>(), "extras");
            if (i == absorber) continue;
            amounts[i] = Math.round(raw);
            sumOthers += amounts[i];
        }
        amounts[absorber] = Math.round((total - sumOthers) * 100) / 100.0;
        if (amounts[absorber] < 0) return new Result(new ArrayList<>(), "extras");
        for (int i = 0; i < parts.size(); i++) {
            SplitParser.Part p = parts.get(i);
            out.add(new Share(p.name, p.me, amounts[i]));
        }
        return new Result(out, null);
    }

    /** Equal shares for a head count: {each, the user's share} (the user takes the rounding). */
    public static double[] equalWays(double total, int people) {
        double each = Math.round(total / people);
        double mine = Math.round((total - each * (people - 1)) * 100) / 100.0;
        return new double[]{each, mine};
    }

    private static int absorber(List<SplitParser.Part> parts, String payer) {
        for (int i = 0; i < parts.size(); i++) if (parts.get(i).me && !parts.get(i).hasFixed()) return i;
        if (payer != null) {
            for (int i = 0; i < parts.size(); i++) {
                if (!parts.get(i).hasFixed() && SplitLedger.same(parts.get(i).name, payer)) return i;
            }
        }
        for (int i = parts.size() - 1; i >= 0; i--) if (!parts.get(i).hasFixed()) return i;
        return parts.size() - 1;
    }
}
