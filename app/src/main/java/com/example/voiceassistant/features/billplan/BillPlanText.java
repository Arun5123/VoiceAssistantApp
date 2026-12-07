package com.example.voiceassistant.features.billplan;

import com.example.voiceassistant.features.billplan.BillPlanner.Money;
import com.example.voiceassistant.features.billplan.BillPlanner.Plan;
import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.features.subscriptions.Dates;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** The spoken bill plan, in English or Tamil. Pure Java. */
public final class BillPlanText {
    private BillPlanText() {}

    /** At most this many bills are read out one by one. */
    static final int MAX_NAMED = 6;

    static String money(double amount, boolean ta) {
        return Rupees.speak(Math.round(amount), ta);
    }

    static String join(List<String> parts, boolean ta) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + (ta ? " மற்றும் " : " and ") + parts.get(parts.size() - 1);
    }

    private static String periodWords(BillPlanIntent.Period period, boolean ta) {
        switch (period) {
            case WEEK: return ta ? "அடுத்த 7 நாட்களில்" : "In the next 7 days";
            case NEXT_WEEK: return ta ? "அடுத்த வாரம்" : "Next week";
            case NEXT_MONTH: return ta ? "அடுத்த மாதம்" : "Next month";
            default: return ta ? "இந்த மாதம்" : "This month";
        }
    }

    /** "electricity bill, 1,240 rupees, due tomorrow" / "...was due on 5 November". */
    static String clause(PlanItem i, LocalDate today, boolean ta) {
        String amount = i.amount > 0 ? money(i.amount, ta) : ta ? "தொகை தெரியவில்லை" : "amount not stated";
        boolean late = i.due.isBefore(today);
        if (ta) {
            return i.name(true) + ", " + amount + ", " + (late ? Dates.day(i.due, today, true) + " அன்றே கட்டியிருக்க வேண்டும்"
                    : Dates.when(i.due, today, true).replace(" அன்று", "") + " கடைசி");
        }
        return i.name + ", " + amount + ", " + (late ? "overdue since " + Dates.day(i.due, today, false) : "due " + Dates.when(i.due, today, false));
    }

    /** "Plan my bills this month." */
    public static String plan(Plan p, BillPlanIntent.Period period, Money m, LocalDate today, boolean ta) {
        String when = periodWords(period, ta);
        if (p.items.isEmpty()) {
            return ta ? when + " கட்ட வேண்டிய பில் எதுவும் உங்கள் மெசேஜ்களில் தெரியவில்லை; தானாகப் பிடிக்கப்படும் கட்டணங்களும் இல்லை."
                    : when + ", I can't see any bill due in your messages, and no auto-debits either.";
        }
        StringBuilder sb = new StringBuilder();
        int n = p.items.size();
        if (ta) {
            sb.append(when).append(" ").append(n).append(" கட்டணங்கள், மொத்தம் சுமார் ").append(money(p.total, true)).append(". ");
            if (p.paidCount > 0) sb.append(p.paidCount).append(" ஏற்கனவே கட்டியாகிவிட்டது, ").append(money(p.paidTotal, true)).append(". ");
        } else {
            sb.append(when).append(" you have ").append(n).append(n == 1 ? " payment" : " payments").append(", about ").append(money(p.total, false)).append(" in all. ");
            if (p.paidCount > 0) {
                sb.append(p.paidCount == n ? "All of it is paid already. " : p.paidCount + (p.paidCount == 1 ? " is" : " are") + " paid already, "
                        + money(p.paidTotal, false) + ". ");
            }
        }
        List<PlanItem> order = p.payOrder();
        List<PlanItem> autos = p.autoDebits();
        if (p.unpaidCount == 0) return sb.toString().trim() + afterBills(p, m, today, ta);
        if (!order.isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (PlanItem i : order) if (parts.size() < MAX_NAMED) parts.add(clause(i, today, ta));
            double sum = 0;
            for (PlanItem i : order) sum += i.amount;
            sb.append(ta ? "நீங்கள் கட்ட வேண்டியவை, " + money(sum, true) + ": " : "Still to pay, " + money(sum, false) + ": ")
                    .append(String.join("; ", parts));
            if (order.size() > parts.size()) sb.append(ta ? "; இன்னும் " + (order.size() - parts.size()) : "; and " + (order.size() - parts.size()) + " more");
            sb.append(". ");
        }
        if (!autos.isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (PlanItem i : autos) {
                if (parts.size() < 4) parts.add(i.name(ta) + " " + money(i.amount, ta) + " " + Dates.when(i.due, today, ta));
            }
            sb.append(ta ? "தானாகப் பிடிக்கப்படுபவை: " + join(parts, true) + "; கணக்கில் " + money(p.autoTotal, true) + " வைத்திருங்கள். "
                    : "Coming out by themselves: " + join(parts, false) + (autos.size() > parts.size() ? " and " + (autos.size() - parts.size()) + " more" : "")
                    + "; keep " + money(p.autoTotal, false) + " in the account for those. ");
        }
        if (p.heaviestWeek != null && period != BillPlanIntent.Period.WEEK && period != BillPlanIntent.Period.NEXT_WEEK) {
            LocalDate start = p.heaviestWeek.isBefore(today) ? today : p.heaviestWeek;
            sb.append(ta ? "அதிகச் செலவு வரும் வாரம் " + Dates.day(start, today, true) + " தொடங்கும் வாரம்: " + money(p.heaviestWeekTotal, true) + ". "
                    : "The heaviest week is the one starting " + Dates.day(start, today, false) + ": " + money(p.heaviestWeekTotal, false) + ". ");
        }
        if (order.size() > 1) sb.append(orderLine(order, ta)).append(" ");
        return sb.toString().trim() + afterBills(p, m, today, ta);
    }

    /** "Pay the electricity bill first, then the HDFC credit card, then ..." */
    static String orderLine(List<PlanItem> order, boolean ta) {
        List<String> names = new ArrayList<>();
        for (PlanItem i : order) if (names.size() < 4) names.add(i.name(ta));
        if (ta) return "கட்ட வேண்டிய வரிசை: முதலில் " + String.join(", பிறகு ", names) + ".";
        StringBuilder sb = new StringBuilder("Suggested order, by due date and then by what costs most to miss: ").append(names.get(0)).append(" first");
        for (int k = 1; k < names.size(); k++) sb.append(", then ").append(names.get(k));
        return sb.append(".").toString();
    }

    /** "Which bill should I pay first?" */
    public static String payOrder(Plan p, LocalDate today, boolean ta) {
        List<PlanItem> order = p.payOrder();
        if (order.isEmpty()) {
            return ta ? "இப்போது நீங்கள் கட்ட வேண்டிய பில் எதுவும் தெரியவில்லை." : "I don't see any unpaid bill waiting for you right now.";
        }
        PlanItem first = order.get(0);
        String why = first.due.isBefore(today) ? (ta ? "அது ஏற்கனவே தாமதமாகிவிட்டது" : "it's already overdue")
                : first.risk >= 3 ? (ta ? "தாமதமானால் வட்டியும் அபராதமும் வரும்" : "paying it late costs interest and a late fee")
                : first.risk == 2 ? (ta ? "தாமதமானால் சேவை துண்டிக்கப்படலாம்" : "missing it can mean a disconnection or a lapsed policy")
                : (ta ? "அதுதான் முதலில் வருகிறது" : "it comes due first");
        String head = ta ? "முதலில் " + clause(first, today, true) + "; " + why + ". " : "First, " + clause(first, today, false) + ": " + why + ". ";
        if (order.size() == 1) return head.trim();
        List<String> rest = new ArrayList<>();
        for (int k = 1; k < order.size() && k < 4; k++) rest.add(clause(order.get(k), today, ta));
        return head + (ta ? "பிறகு: " : "After that: ") + String.join("; ", rest) + ".";
    }

    /** "Can I afford my bills?" */
    public static String afford(Plan p, Money m, LocalDate today, boolean ta) {
        StringBuilder sb = new StringBuilder();
        if (p.items.isEmpty()) {
            sb.append(ta ? "இந்த மாதம் கட்ட வேண்டிய பில் எதுவும் தெரியவில்லை." : "I can't see any bill due this month in your messages.");
        } else if (ta) {
            sb.append("இந்த மாத கட்டணங்கள் மொத்தம் ").append(money(p.total, true)).append("; அதில் இன்னும் கட்ட வேண்டியது ").append(money(p.unpaidTotal, true)).append(".");
        } else {
            sb.append("Your bills this month come to ").append(money(p.total, false)).append(", with ").append(money(p.unpaidTotal, false)).append(" still to pay.");
        }
        String after = afterBills(p, m, today, ta);
        if (after.isEmpty()) {
            sb.append(ta ? " உங்களிடம் எவ்வளவு இருக்கிறது என்று எனக்குத் தெரியாது. 'என் சம்பளம் 60000, 1 ஆம் தேதி வரும்' என்று சொன்னால் மீதம் எவ்வளவு என்று சொல்வேன்."
                    : " I can see what you owe but not what you have. Tell me, for example, \"my salary is 60000 and comes on the 1st\", and I'll work out what's left.");
        }
        // Batch 12 (decision 15): the bills come from SMS alone; never a verdict on "can I afford" from that.
        return sb + after + (ta ? " இந்த பில்கள் உங்கள் மெசேஜ்களிலிருந்து மட்டும்; SMS வராத பில்கள் இதில் இல்லை, அதனால் உங்களால் கட்ட முடியுமா என்று நான் சொல்ல மாட்டேன்."
                : " These bills come from your messages only, so any bill that never arrived by SMS is missing, and I won't say whether you can afford them.");
    }

    /** What is left after the bills, from the salary the user told us, else from this month's tracked income; "" when neither is known. */
    static String afterBills(Plan p, Money m, LocalDate today, boolean ta) {
        if (m == null || p.items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        if (m.salary > 0) {
            double left = m.salary - p.total;
            if (left >= 0) {
                sb.append(ta ? " உங்கள் சம்பளம் " + money(m.salary, true) + "; எல்லா பில்களுக்கும் பிறகு மற்ற செலவுகளுக்கு சுமார் " + money(left, true) + " மீதம்."
                        : " Against your salary of " + money(m.salary, false) + ", that leaves about " + money(left, false) + " for everything else.");
            } else {
                sb.append(ta ? " இது உங்கள் சம்பளமான " + money(m.salary, true) + " ஐ விட " + money(-left, true) + " அதிகம்."
                        : " That's " + money(-left, false) + " more than your salary of " + money(m.salary, false) + ".");
            }
        } else if (m.income > 0) {
            double inHand = m.income - m.spent;
            double left = inHand - p.unpaidTotal;
            sb.append(ta ? " நீங்கள் சொன்ன கணக்கின்படி இந்த மாதம் வரவு " + money(m.income, true) + ", செலவு " + money(m.spent, true) + "; "
                    + (left >= 0 ? "பில்களுக்குப் பிறகு சுமார் " + money(left, true) + " மீதம்." : "பில்களுக்கு " + money(-left, true) + " குறைவு.")
                    : " Going by what you've told me, " + money(m.income, false) + " came in this month and you've spent " + money(m.spent, false) + ", so "
                    + (left >= 0 ? "after the unpaid bills about " + money(left, false) + " is left." : "you're about " + money(-left, false) + " short for the unpaid bills."));
        }
        LocalDate payday = BillPlanner.nextSalary(m.salaryDay, today);
        if (payday != null && payday.isAfter(today) && p.unpaidCount > 0) {
            double before = BillPlanner.unpaidBefore(p, payday);
            if (before > 0) {
                sb.append(ta ? " அடுத்த சம்பள நாளான " + Dates.day(payday, today, true) + " க்கு முன் " + money(before, true) + " கட்ட வேண்டும்."
                        : " " + cap(money(before, false)) + " of it falls due before your next salary on " + Dates.day(payday, today, false) + ".");
            }
        }
        if (m.budget > 0 && p.unpaidTotal > 0) {
            double would = m.spent + p.unpaidTotal;
            sb.append(ta ? " மாத பட்ஜெட் " + money(m.budget, true) + "; இதுவரை செலவு " + money(m.spent, true) + ", பில்களுடன் " + money(would, true)
                    + (would > m.budget ? ", பட்ஜெட்டை விட அதிகம்." : ".")
                    : " Your monthly budget is " + money(m.budget, false) + ": you've recorded " + money(m.spent, false) + " so far, and the unpaid bills would take that to "
                    + money(would, false) + (would > m.budget ? ", over budget." : "."));
        }
        return sb.toString();
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String salarySaved(int day, double amount, boolean ta) {
        String d = day >= 31 ? (ta ? "மாதக் கடைசி நாள்" : "the last day of the month") : ta ? day + " ஆம் தேதி" : "day " + day + " of the month";
        if (amount > 0) {
            return ta ? "சரி, சம்பளம் " + money(amount, true) + ", " + d + " வரும் என்று நினைவில் வைத்தேன். பில் திட்டத்தில் மீதம் எவ்வளவு என்று சொல்வேன்."
                    : "Okay: a salary of " + money(amount, false) + ", arriving on " + d + ". I'll use it to say what's left after your bills.";
        }
        return ta ? "சரி, சம்பளம் " + d + " வரும் என்று நினைவில் வைத்தேன்." : "Okay, I've noted that your salary arrives on " + d + ".";
    }
}
