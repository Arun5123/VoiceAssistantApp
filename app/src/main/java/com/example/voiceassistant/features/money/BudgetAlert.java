package com.example.voiceassistant.features.money;

/** Decides whether a new expense crosses 80% or 100% of the monthly budget for the first time. Pure Java. */
public final class BudgetAlert {
    private BudgetAlert() {}

    /**
     * @param warned the highest level already announced this month (0, 80 or 100)
     * @return 100, 80 or 0 (nothing new to say)
     */
    public static int level(double budget, double spentThisMonth, int warned) {
        if (budget <= 0) return 0;
        if (spentThisMonth >= budget) return warned >= 100 ? 0 : 100;
        if (spentThisMonth >= 0.8 * budget) return warned >= 80 ? 0 : 80;
        return 0;
    }

    /** Whole percent used, for "you've used 85% of your budget". */
    public static int percent(double budget, double spent) {
        return budget <= 0 ? 0 : (int) Math.floor(spent * 100 / budget);
    }
}
