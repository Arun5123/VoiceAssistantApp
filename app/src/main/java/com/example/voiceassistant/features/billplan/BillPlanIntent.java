package com.example.voiceassistant.features.billplan;

import com.example.voiceassistant.features.schemes.Amounts;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a bill-planning sentence asks. Pure Java; input is the normalized English command. Null when
 * it isn't ours: "any bills due this week", "when is my electricity bill due", "did I pay the rent"
 * and "my bills" stay with the features that had them.
 */
public final class BillPlanIntent {
    public enum Type { PLAN, AFFORD, PAY_ORDER, SET_SALARY }

    public enum Period { WEEK, NEXT_WEEK, MONTH, NEXT_MONTH }

    public final Type type;
    public final Period period;
    /** SET_SALARY: day of the month (31 = the last day), 0 when not said. */
    public final int salaryDay;
    /** SET_SALARY: rupees, 0 when not said. */
    public final double salary;

    BillPlanIntent(Type type, Period period, int salaryDay, double salary) {
        this.type = type;
        this.period = period;
        this.salaryDay = salaryDay;
        this.salary = salary;
    }

    private static final Pattern NOT_OURS = Pattern.compile("\\b(?:remind me|reminder|set a|how much did i|did i pay|have i paid|split|bill alerts?|"
            + "pay (?:my|the|all) bills?$)\\b");
    private static final String BILLS = "(?:bills?|bill payments?|dues|payments)";
    private static final Pattern PLAN = Pattern.compile("\\b(?:plan|schedule|organi[sz]e|map out|sort out|lay out)(?: out)? (?:my |the |our |all (?:my )?)?" + BILLS + "\\b"
            + "|\\bbills? (?:plan|planner|planning|calendar|schedule|overview)\\b"
            + "|^(?:what|which) (?:all )?bills (?:are|do i have|have i got|will be)(?: due| coming up| coming| pending| left| to pay)*"
            + "(?: (?:for |in |during )?(?:the )?(?:rest of )?(?:this|next|the coming) (?:week|month))?$"
            + "|^(?:what|how much) (?:do|will) i (?:have|need) to pay (?:(?:for |in )?(?:this|next) (?:week|month))$"
            + "|^(?:all )?(?:my )?bills (?:for |due )?(?:this|next) month$");
    private static final Pattern AFFORD = Pattern.compile("\\b(?:can i afford|afford (?:my|the|all)|do i have enough|have i got enough|will i have enough|"
            + "enough (?:money|balance|funds)|what(?:'s| is| will be) left after|how much (?:is|will be|do i have|will i have) left after|"
            + "left (?:over )?after (?:my |the |paying |all )*bills|cover (?:my|the|all)(?: my)? bills|manage (?:my|the|all)(?: my)? bills)\\b");
    private static final Pattern BILL_WORD = Pattern.compile("\\b(?:bills?|dues|emis?)\\b");
    private static final Pattern PAY_ORDER = Pattern.compile("\\bwhich (?:bill|one)s? (?:should|do|must) i pay (?:first|next)\\b"
            + "|^(?:what|which bill) (?:should|do|must) i pay (?:first|next)$|\\b(?:pay order|payment order)\\b"
            + "|\\b(?:what|which) order (?:should|do) i pay\\b|\\bprioriti[sz]e (?:my|the) bills\\b");

    private static final Pattern SALARY = Pattern.compile("^(?:my|our|i)\\b.*\\b(?:salary|pay ?day|paycheck|pay cheque|get paid|stipend|pension)\\b");
    private static final Pattern ARRIVES = Pattern.compile("\\b(?:comes?|credited|arrives?|get paid|gets paid|is paid|lands|hits|is on|falls on|pay ?day is)\\b");
    private static final Pattern DAY = Pattern.compile("\\b(?:on|by|around|is) (?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: (?:of|day of) (?:every|each|the) month)?(?: every month)?$"
            + "|\\b(?:on|by|around|is) (?:the )?(\\d{1,2})(?:st|nd|rd|th)\\b");
    private static final Pattern WORD_DAY = Pattern.compile("\\b(?:on|by|is) (?:the )?(first|second|third|fourth|fifth|tenth|last day|last working day)\\b"
            + "|\\b(month end|end of (?:the|every|each) month)\\b");

    public static BillPlanIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (c.isEmpty() || c.length() > 120) return null;

        if (SALARY.matcher(c).find() && ARRIVES.matcher(c).find()) {
            int day = day(c);
            if (day > 0) {
                // The amount is whatever number isn't the day.
                String rest = DAY.matcher(c).replaceAll(" ");
                return new BillPlanIntent(Type.SET_SALARY, Period.MONTH, day, Amounts.rupees(rest));
            }
        }
        if (NOT_OURS.matcher(c).find()) return null;
        if (AFFORD.matcher(c).find() && BILL_WORD.matcher(c).find()) return new BillPlanIntent(Type.AFFORD, Period.MONTH, 0, 0);
        if (PAY_ORDER.matcher(c).find()) return new BillPlanIntent(Type.PAY_ORDER, Period.MONTH, 0, 0);
        if (PLAN.matcher(c).find()) return new BillPlanIntent(Type.PLAN, period(c), 0, 0);
        return null;
    }

    static Period period(String c) {
        if (c.contains("next month")) return Period.NEXT_MONTH;
        if (c.contains("next week")) return Period.NEXT_WEEK;
        if (c.matches(".*\\b(?:this week|coming week|next 7 days|next seven days|next few days)\\b.*")) return Period.WEEK;
        return Period.MONTH;
    }

    private static int day(String c) {
        Matcher w = WORD_DAY.matcher(c);
        if (w.find()) {
            String d = w.group(1) != null ? w.group(1) : w.group(2);
            switch (d) {
                case "first": return 1;
                case "second": return 2;
                case "third": return 3;
                case "fourth": return 4;
                case "fifth": return 5;
                case "tenth": return 10;
                default: return 31;
            }
        }
        Matcher m = DAY.matcher(c);
        if (!m.find()) return 0;
        int day = Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2));
        return day >= 1 && day <= 31 ? day : 0;
    }

    @Override
    public String toString() {
        return type + (type == Type.PLAN ? "/" + period : type == Type.SET_SALARY ? "/" + salaryDay + "/" + salary : "");
    }
}
