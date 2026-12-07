package com.example.voiceassistant.features.splitbill;

import com.example.voiceassistant.features.money.Rupees;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What Jarvis says about split bills, and the payment request it drafts. Pure Java. */
public final class SplitText {
    private SplitText() {}

    static String money(double amount, boolean ta) {
        return Rupees.speak(amount, ta);
    }

    static String join(List<String> parts, boolean ta) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + (ta ? " மற்றும் " : " and ") + parts.get(parts.size() - 1);
    }

    private static String forWhat(String label, boolean ta) {
        if (label == null || label.isEmpty()) return "";
        return ta ? " (" + label + ")" : " for " + label;
    }

    /** "Ravi and Priya owe you 800 rupees each for dinner; your share is 800 rupees." */
    public static String summary(List<SplitMath.Share> shares, String payer, String label, boolean ta) {
        List<SplitMath.Share> others = new ArrayList<>();
        SplitMath.Share mine = null;
        for (SplitMath.Share s : shares) {
            if (s.me) mine = s;
            else others.add(s);
        }
        if (payer != null) {
            if (mine == null) {
                return ta ? payer + " கட்டினார்; நீங்கள் இதில் இல்லை, அதனால் நீங்கள் யாருக்கும் தர வேண்டியதில்லை."
                        : payer + " paid and you're not in this split, so you don't owe anything.";
            }
            return ta ? "நீங்கள் " + payer + " அவர்களுக்கு " + money(mine.amount, true) + " தர வேண்டும்" + forWhat(label, true) + "."
                    : "You owe " + payer + " " + money(mine.amount, false) + forWhat(label, false) + ".";
        }
        boolean equal = true;
        for (SplitMath.Share s : others) if (Math.abs(s.amount - others.get(0).amount) > 0.001) equal = false;
        StringBuilder sb = new StringBuilder();
        if (others.isEmpty()) {
            sb.append(ta ? "முழுத் தொகையும் உங்களுடையது." : "That's all yours.");
        } else if (equal && others.size() > 1) {
            List<String> names = new ArrayList<>();
            for (SplitMath.Share s : others) names.add(s.name);
            sb.append(ta ? join(names, true) + " ஒவ்வொருவரும் உங்களுக்கு " + money(others.get(0).amount, true) + " தர வேண்டும்" + forWhat(label, true)
                    : join(names, false) + " owe you " + money(others.get(0).amount, false) + " each" + forWhat(label, false));
        } else {
            List<String> parts = new ArrayList<>();
            for (int i = 0; i < others.size(); i++) {
                SplitMath.Share s = others.get(i);
                parts.add(ta ? s.name + " " + money(s.amount, true) : i == 0 ? s.name + " owes you " + money(s.amount, false)
                        : s.name + " " + money(s.amount, false));
            }
            sb.append(ta ? join(parts, true) + " உங்களுக்குத் தர வேண்டும்" + forWhat(label, true) : join(parts, false) + forWhat(label, false));
        }
        if (mine != null && !others.isEmpty()) {
            sb.append(ta ? "; உங்கள் பங்கு " + money(mine.amount, true) + "." : "; your share is " + money(mine.amount, false) + ".");
        } else if (!others.isEmpty()) {
            sb.append('.');
        }
        return sb.toString();
    }

    /** "That's 600 rupees each for 4 people." */
    public static String ways(double total, int people, boolean ta) {
        double[] s = SplitMath.equalWays(total, people);
        String mine = Math.abs(s[0] - s[1]) > 0.001 ? (ta ? " (உங்களுக்கு " + money(s[1], true) + ")" : " (" + money(s[1], false) + " for you)") : "";
        return ta ? people + " பேருக்கு ஒவ்வொருவருக்கும் " + money(s[0], true) + mine + "."
                : "That's " + money(s[0], false) + " each for " + people + " people" + mine + ".";
    }

    /** The message to a friend: "Hi Ravi, your share for dinner is ₹800. UPI: arun@okaxis. Thanks!" */
    public static String draft(String name, double amount, String label, String upi, boolean ta) {
        String first = name.split("\\s+")[0];
        String amt = "₹" + Rupees.format(amount);
        String upiPart = upi == null || upi.isEmpty() ? "" : " UPI: " + upi + ".";
        if (ta) {
            return "வணக்கம் " + first + ", " + (label.isEmpty() ? "" : label + " ") + "உங்கள் பங்கு " + amt + "." + upiPart + " நன்றி!";
        }
        return "Hi " + first + ", your share " + (label.isEmpty() ? "of the bill" : "for " + label) + " is " + amt + "." + upiPart + " Thanks!";
    }

    /** "Who owes me?" */
    public static String owed(List<SplitLedger.Entry> entries, boolean ta) {
        Map<String, Double> b = SplitLedger.balances(entries);
        List<String> owe = new ArrayList<>();
        List<String> iOwe = new ArrayList<>();
        double total = 0;
        for (Map.Entry<String, Double> e : b.entrySet()) {
            if (e.getValue() > 0) {
                owe.add(owe.isEmpty() && !ta ? e.getKey() + " owes you " + money(e.getValue(), false) : e.getKey() + " " + money(e.getValue(), ta));
                total += e.getValue();
            } else {
                iOwe.add(e.getKey() + " " + money(-e.getValue(), ta));
            }
        }
        StringBuilder sb = new StringBuilder();
        if (owe.isEmpty()) {
            sb.append(ta ? "இப்போது யாரும் உங்களுக்குப் பணம் தர வேண்டியதில்லை." : "Nobody owes you anything right now.");
        } else {
            sb.append(ta ? join(owe, true) + " உங்களுக்குத் தர வேண்டும்" : join(owe, false));
            if (owe.size() > 1) sb.append(ta ? ", மொத்தம் " + money(total, true) : ", " + money(total, false) + " in all");
            sb.append('.');
        }
        if (!iOwe.isEmpty()) {
            sb.append(ta ? " நீங்கள் தர வேண்டியது: " + join(iOwe, true) + "." : " You owe " + join(iOwe, false) + ".");
        }
        return sb.toString();
    }

    /** "How much does Ravi owe me?" */
    public static String owedBy(List<SplitLedger.Entry> entries, String who, boolean ta) {
        String name = SplitLedger.known(entries, who);
        double b = SplitLedger.balance(entries, who);
        if (Math.abs(b) < 0.5) {
            return ta ? name + " உங்களுக்கு எதுவும் தர வேண்டியதில்லை." : name + " doesn't owe you anything.";
        }
        if (b < 0) return ta ? "நீங்கள் " + name + " அவர்களுக்கு " + money(-b, true) + " தர வேண்டும்." : "You owe " + name + " " + money(-b, false) + ".";
        List<String> labels = SplitLedger.labels(entries, who);
        String what = labels.isEmpty() ? "" : (ta ? " (" + join(labels, true) + ")" : ", for " + join(labels, false));
        return ta ? name + " உங்களுக்கு " + money(b, true) + " தர வேண்டும்" + what + "." : name + " owes you " + money(b, false) + what + ".";
    }
}
