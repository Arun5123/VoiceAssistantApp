package com.example.voiceassistant.features.money;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * Voice expense tracker: "I spent 250 rupees on lunch", "got 5000 salary", "how much did I spend on
 * food this month", "set my monthly budget to 20000". Everything stays on the phone.
 */
public class MoneyFeature implements Feature {
    private static final long DAY = 24L * 60 * 60 * 1000;

    @Override
    public String id() {
        return "money";
    }

    @Override
    public boolean matches(String command) {
        return MoneyIntent.parse(command) != null;
    }

    /** Early, because "paid 500 for the doctor appointment" would otherwise open the calendar flow. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        MoneyIntent i = MoneyIntent.parse(command);
        if (i == null) {
            c.reply(c.t("மன்னிக்கவும், அந்தத் தொகை புரியவில்லை.", "Sorry, I didn't catch the amount."));
            return;
        }
        Context ctx = c.context();
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        switch (i.type) {
            case ADD_EXPENSE: addExpense(c, ctx, i, now, tz); break;
            case ADD_INCOME: addIncome(c, ctx, i, now); break;
            case TOTAL: total(c, ctx, i, now, tz); break;
            case INCOME_TOTAL: incomeTotal(c, ctx, i, now, tz); break;
            case LIST: list(c, ctx, i, now, tz); break;
            case BIGGEST: biggest(c, ctx, i, now, tz); break;
            case BY_CATEGORY: byCategory(c, ctx, i, now, tz); break;
            case BALANCE: balance(c, ctx, i, now, tz); break;
            case DELETE_LAST: deleteLast(c, ctx, i, now, tz); break;
            case CLEAR_ALL: clearAll(c, ctx); break;
            case SET_BUDGET: setBudget(c, ctx, i, now, tz); break;
            case CLEAR_BUDGET: clearBudget(c, ctx); break;
            case NEED_AMOUNT: askAmount(c, ctx, i, tz); break;
            default: budgetStatus(c, ctx, now, tz); break;
        }
    }

    // --- Recording ---

    private void addExpense(Conversation c, Context ctx, MoneyIntent i, long now, TimeZone tz) {
        boolean ta = c.tamil();
        long at = now - i.daysAgo * DAY;
        MoneyStore.add(ctx, i.amount, false, i.category, i.note, at);
        List<Entry> all = MoneyStore.all(ctx);
        StringBuilder sb = new StringBuilder();
        String what = describe(i.amount, i.note, ta);
        String cat = Categories.label(i.category, ta);
        if (ta) {
            sb.append("சரி, ").append(what).append(" செலவாகக் குறித்துக்கொண்டேன், ").append(cat).append(" வகையில்.");
        } else {
            sb.append("Noted: ").append(what).append(", under ").append(cat).append('.');
        }
        if (i.daysAgo == 0) {
            double today = sum(all, false, Period.of(Period.Kind.TODAY), now, tz, Ledger.Filter.NONE);
            if (today > i.amount) {
                sb.append(ta ? " இன்றைய மொத்த செலவு " + Rupees.speak(today, true) + "."
                        : " That's " + Rupees.speak(today, false) + " spent today.");
            }
        } else {
            sb.append(ta ? " (" + Period.dayLabel(at, now, tz, true) + ")" : " I've dated it " + Period.dayLabel(at, now, tz, false) + ".");
        }
        String warning = budgetWarning(ctx, all, now, tz, ta);
        if (warning != null) sb.append(' ').append(warning);
        c.reply(sb.toString());
    }

    private void askAmount(Conversation c, Context ctx, MoneyIntent i, TimeZone tz) {
        String what = i.note.isEmpty() ? "" : i.note;
        c.ask(c.t("எவ்வளவு ஆனது?", what.isEmpty() ? "How much was it?" : "How much was the " + what + "?"),
                reply -> {
                    MoneyParser.Amount a = amountAnswer(reply);
                    if (a == null) {
                        if (c.isNo(reply)) {
                            c.reply(c.t("சரி, எதையும் பதிவு செய்யவில்லை.", "Okay, I haven't recorded anything."));
                            return true;
                        }
                        return false;
                    }
                    i.amount = a.value;
                    addExpense(c, ctx, i, System.currentTimeMillis(), tz);
                    return true;
                });
    }

    /** After a new expense: warns once a month at 80% and once at 100% of the budget. */
    /**
     * The amount in an answer to "How much was it?": "250", "250 rupees", "it was two hundred". A longer sentence
     * without a money word ("remind me to call amma at 5 pm") is a new command, not a 5-rupee expense.
     */
    static MoneyParser.Amount amountAnswer(String reply) {
        if (reply == null) return null;
        MoneyParser.Amount a = MoneyParser.find(reply);
        if (a == null) return null;
        String r = reply.toLowerCase(java.util.Locale.ROOT).trim();
        boolean money = r.matches(".*(?:\\b(?:rupees?|rs|inr|bucks|rupaye|paise)\\b|₹|ரூபாய்|ரூ).*");
        if (!money && (r.split("\\s+").length > 5 || r.matches(".*\\b(?:am|pm|o'clock|minutes?|hours?|remind|call|message|alarm|timer)\\b.*"))) {
            return null;
        }
        return a;
    }

    private String budgetWarning(Context ctx, List<Entry> all, long now, TimeZone tz, boolean ta) {
        double budget = MoneyStore.budget(ctx);
        if (budget <= 0) return null;
        double spent = sum(all, false, Period.of(Period.Kind.THIS_MONTH), now, tz, Ledger.Filter.NONE);
        String month = Period.monthKey(now, tz);
        int level = BudgetAlert.level(budget, spent, MoneyStore.warned(ctx, month));
        if (level == 0) return null;
        MoneyStore.setWarned(ctx, month, level);
        if (level >= 100) {
            return ta ? "கவனிக்கவும், இந்த மாத பட்ஜெட் " + Rupees.speak(budget, true) + " தாண்டிவிட்டது; இதுவரை "
                    + Rupees.speak(spent, true) + " செலவு."
                    : "Heads up: you've gone over your monthly budget of " + Rupees.speak(budget, false)
                    + ". You've spent " + Rupees.speak(spent, false) + " this month.";
        }
        int pct = BudgetAlert.percent(budget, spent);
        return ta ? "கவனிக்கவும், இந்த மாத பட்ஜெட்டில் " + pct + " சதவீதம் செலவாகிவிட்டது; இன்னும் "
                + Rupees.speak(budget - spent, true) + " மீதம் உள்ளது."
                : "Heads up: you've used " + pct + " percent of your monthly budget, with "
                + Rupees.speak(budget - spent, false) + " left.";
    }

    private void addIncome(Conversation c, Context ctx, MoneyIntent i, long now) {
        boolean ta = c.tamil();
        MoneyStore.add(ctx, i.amount, true, Categories.INCOME, i.note, now - i.daysAgo * DAY);
        String amount = Rupees.speak(i.amount, ta);
        String note = i.note.isEmpty() ? "" : " " + i.note;
        c.reply(ta ? "சரி, " + amount + (i.note.isEmpty() ? "" : " (" + i.note + ")") + " வருமானமாகச் சேர்த்துவிட்டேன்."
                : "Got it. I've added " + amount + note + " to your income.");
    }

    // --- Queries ---

    private void total(Conversation c, Context ctx, MoneyIntent i, long now, TimeZone tz) {
        boolean ta = c.tamil();
        Period p = i.period != null ? i.period : Period.of(Period.Kind.THIS_MONTH);
        List<Entry> entries = select(MoneyStore.all(ctx), false, p, now, tz, i.filter);
        double total = Ledger.sum(entries);
        String when = p.label(ta);
        String on = filterLabel(i.filter, ta);
        if (entries.isEmpty()) {
            c.reply(ta ? when + (on.isEmpty() ? "" : " " + on + " வகையில்") + " எந்தச் செலவும் பதிவாகவில்லை."
                    : "You haven't recorded any spending" + (on.isEmpty() ? "" : " on " + on) + " " + when + ".");
            return;
        }
        String count = entries.size() == 1 ? (ta ? "ஒரு செலவு" : "one expense") : entries.size() + (ta ? " செலவுகள்" : " expenses");
        StringBuilder sb = new StringBuilder();
        if (ta) {
            sb.append(when).append(on.isEmpty() ? "" : " " + on + " வகையில்").append(" நீங்கள் ")
                    .append(Rupees.speak(total, true)).append(" செலவு செய்துள்ளீர்கள் (").append(count).append(").");
        } else {
            sb.append("You spent ").append(Rupees.speak(total, false)).append(on.isEmpty() ? "" : " on " + on)
                    .append(' ').append(when).append(", across ").append(count).append('.');
        }
        if (i.filter.isNone() && entries.size() > 1) {
            Map<String, Double> cats = Ledger.byCategory(entries);
            if (cats.size() > 1) {
                Map.Entry<String, Double> top = cats.entrySet().iterator().next();
                sb.append(ta ? " அதிகம் " + Categories.label(top.getKey(), true) + " வகையில், " + Rupees.speak(top.getValue(), true) + "."
                        : " The most went on " + Categories.label(top.getKey(), false) + ", " + Rupees.speak(top.getValue(), false) + ".");
            }
        }
        c.reply(sb.toString());
    }

    private void incomeTotal(Conversation c, Context ctx, MoneyIntent i, long now, TimeZone tz) {
        boolean ta = c.tamil();
        Period p = i.period != null ? i.period : Period.of(Period.Kind.THIS_MONTH);
        double income = sum(MoneyStore.all(ctx), true, p, now, tz, Ledger.Filter.NONE);
        String when = p.label(ta);
        if (income <= 0) {
            c.reply(ta ? when + " எந்த வருமானமும் பதிவாகவில்லை." : "You haven't recorded any income " + when + ".");
        } else {
            c.reply(ta ? when + " உங்கள் வருமானம் " + Rupees.speak(income, true) + "."
                    : "Your recorded income " + when + " is " + Rupees.speak(income, false) + ".");
        }
    }

    private void list(Conversation c, Context ctx, MoneyIntent i, long now, TimeZone tz) {
        boolean ta = c.tamil();
        List<Entry> all = MoneyStore.all(ctx);
        List<Entry> entries = i.period == null
                ? Ledger.select(all, false, 0, Long.MAX_VALUE, i.filter)
                : select(all, false, i.period, now, tz, i.filter);
        if (entries.isEmpty()) {
            String when = i.period == null ? "" : " " + i.period.label(ta);
            c.reply(ta ? (when.isEmpty() ? "" : when.trim() + ", ") + "எந்தச் செலவும் பதிவாகவில்லை. உதாரணமாக, \"மதிய உணவுக்கு 250 ரூபாய் செலவு\" என்று சொல்லுங்கள்."
                    : "There are no expenses recorded" + when + ". You can say, for example, I spent 250 rupees on lunch.");
            return;
        }
        List<Entry> shown = Ledger.newest(entries, 5);
        List<String> parts = new ArrayList<>();
        for (Entry e : shown) parts.add(describe(e.amount, e.note, ta) + ", " + Period.dayLabel(e.at, now, tz, ta));
        StringBuilder sb = new StringBuilder();
        if (i.period != null) {
            double total = Ledger.sum(entries);
            sb.append(ta ? i.period.label(true) + " மொத்தம் " + Rupees.speak(total, true) + ", " + entries.size() + " செலவுகள். "
                    : i.period.label(false) + " you spent " + Rupees.speak(total, false) + " in " + entries.size()
                    + (entries.size() == 1 ? " expense. " : " expenses. "));
            sb.setCharAt(0, Character.toUpperCase(sb.charAt(0)));
        }
        sb.append(ta ? "சமீபத்திய செலவுகள்: " : (shown.size() == 1 ? "Your latest expense: " : "Your latest " + shown.size() + " expenses: "));
        sb.append(String.join("; ", parts)).append('.');
        c.reply(sb.toString());
    }

    private void biggest(Conversation c, Context ctx, MoneyIntent i, long now, TimeZone tz) {
        boolean ta = c.tamil();
        Period p = i.period != null ? i.period : Period.of(Period.Kind.THIS_MONTH);
        Entry e = Ledger.biggest(select(MoneyStore.all(ctx), false, p, now, tz, i.filter));
        String when = p.label(ta);
        if (e == null) {
            c.reply(ta ? when + " எந்தச் செலவும் பதிவாகவில்லை." : "You haven't recorded any expenses " + when + ".");
            return;
        }
        c.reply(ta ? when + " உங்கள் மிகப்பெரிய செலவு " + describe(e.amount, e.note, true) + ", " + Period.dayLabel(e.at, now, tz, true) + "."
                : "Your biggest expense " + when + " was " + describe(e.amount, e.note, false) + ", "
                + Period.dayLabel(e.at, now, tz, false) + ".");
    }

    private void byCategory(Conversation c, Context ctx, MoneyIntent i, long now, TimeZone tz) {
        boolean ta = c.tamil();
        Period p = i.period != null ? i.period : Period.of(Period.Kind.THIS_MONTH);
        List<Entry> entries = select(MoneyStore.all(ctx), false, p, now, tz, Ledger.Filter.NONE);
        String when = p.label(ta);
        if (entries.isEmpty()) {
            c.reply(ta ? when + " எந்தச் செலவும் பதிவாகவில்லை." : "You haven't recorded any expenses " + when + ".");
            return;
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Double> e : Ledger.byCategory(entries).entrySet()) {
            if (parts.size() == 3) break;
            parts.add(Categories.label(e.getKey(), ta) + ", " + Rupees.speak(e.getValue(), ta));
        }
        double total = Ledger.sum(entries);
        c.reply(ta ? when + " அதிகம் செலவான வகைகள்: " + String.join("; ", parts) + ". மொத்தம் " + Rupees.speak(total, true) + "."
                : "" + capital(when) + " you spent the most on " + String.join("; then ", parts) + ". In total, "
                + Rupees.speak(total, false) + ".");
    }

    /** BUG-31: the reply used to start with "Sir, "; now it starts with the period, capitalised. */
    private static String capital(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private void balance(Conversation c, Context ctx, MoneyIntent i, long now, TimeZone tz) {
        boolean ta = c.tamil();
        Period p = i.period != null ? i.period : Period.of(Period.Kind.THIS_MONTH);
        List<Entry> all = MoneyStore.all(ctx);
        double income = sum(all, true, p, now, tz, Ledger.Filter.NONE);
        double spent = sum(all, false, p, now, tz, Ledger.Filter.NONE);
        double diff = income - spent;
        String when = p.label(ta);
        if (income == 0 && spent == 0) {
            c.reply(ta ? when + " எந்த வரவும் செலவும் பதிவாகவில்லை."
                    : "I don't have any income or spending recorded " + when + ". I only know what you tell me, like got 5000 salary.");
            return;
        }
        String head = ta ? when + " வரவு " + Rupees.speak(income, true) + ", செலவு " + Rupees.speak(spent, true) + ". "
                : "" + capital(when) + " you received " + Rupees.speak(income, false) + " and spent " + Rupees.speak(spent, false) + ". ";
        String tail;
        if (diff > 0) tail = ta ? "மீதம் " + Rupees.speak(diff, true) + "." : "That leaves you " + Rupees.speak(diff, false) + " ahead.";
        else if (diff < 0) tail = ta ? "வருமானத்தை விட " + Rupees.speak(-diff, true) + " அதிகம் செலவு." : "That's " + Rupees.speak(-diff, false) + " more than you earned.";
        else tail = ta ? "சரியாகச் சமம்." : "You're exactly even.";
        c.reply(head + tail);
    }

    // --- Changes that need a yes ---

    private void deleteLast(Conversation c, Context ctx, MoneyIntent i, long now, TimeZone tz) {
        Entry e = Ledger.last(MoneyStore.all(ctx), i.incomeScope);
        if (e == null) {
            c.reply(c.t("நீக்க எந்தப் பதிவும் இல்லை.", "There's nothing to delete."));
            return;
        }
        boolean ta = c.tamil();
        String what = describe(e.amount, e.note, ta) + (e.income ? (ta ? " வருமானம்" : " of income") : "")
                + ", " + Period.dayLabel(e.at, now, tz, ta);
        c.ask(ta ? "கடைசி பதிவு: " + what + ". இதை நீக்கட்டுமா?" : "Your last entry is " + what + ". Shall I delete it?",
                reply -> {
                    if (c.isYes(reply)) {
                        MoneyStore.remove(ctx, e.id);
                        c.reply(c.t("நீக்கிவிட்டேன்.", "Deleted."));
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I've kept it."));
                        return true;
                    }
                    return false;
                });
    }

    private void clearAll(Conversation c, Context ctx) {
        int n = MoneyStore.all(ctx).size();
        if (n == 0) {
            c.reply(c.t("அழிக்க எந்தப் பதிவும் இல்லை.", "There are no money records to clear."));
            return;
        }
        c.ask(c.t("உங்கள் " + n + " வரவு செலவு பதிவுகளையும் நிரந்தரமாக அழிக்கட்டுமா?",
                        "That will permanently erase all " + n + " of your expense and income records. Shall I go ahead?"),
                reply -> {
                    if (c.isYes(reply)) {
                        MoneyStore.clear(ctx);
                        c.reply(c.t("எல்லாப் பதிவுகளும் அழிக்கப்பட்டன.", "All cleared. Fresh start."));
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, எதையும் அழிக்கவில்லை.", "Okay, nothing was deleted."));
                        return true;
                    }
                    return false;
                });
    }

    private void clearBudget(Conversation c, Context ctx) {
        double budget = MoneyStore.budget(ctx);
        if (budget <= 0) {
            c.reply(c.t("மாத பட்ஜெட் எதுவும் அமைக்கப்படவில்லை.", "You don't have a monthly budget set."));
            return;
        }
        boolean ta = c.tamil();
        c.ask(ta ? Rupees.speak(budget, true) + " மாத பட்ஜெட்டை நீக்கட்டுமா?"
                        : "Remove your monthly budget of " + Rupees.speak(budget, false) + "?",
                reply -> {
                    if (c.isYes(reply)) {
                        MoneyStore.setBudget(ctx, 0);
                        c.reply(c.t("பட்ஜெட் நீக்கப்பட்டது.", "Budget removed. No more budget warnings."));
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, பட்ஜெட் அப்படியே இருக்கிறது.", "Okay, your budget stays."));
                        return true;
                    }
                    return false;
                });
    }

    // --- Budget ---

    private void setBudget(Conversation c, Context ctx, MoneyIntent i, long now, TimeZone tz) {
        boolean ta = c.tamil();
        MoneyStore.setBudget(ctx, i.amount);
        double spent = sum(MoneyStore.all(ctx), false, Period.of(Period.Kind.THIS_MONTH), now, tz, Ledger.Filter.NONE);
        String extra = spent > 0
                ? (ta ? " இந்த மாதம் இதுவரை " + Rupees.speak(spent, true) + " செலவு." : " So far this month you've spent " + Rupees.speak(spent, false) + ".")
                : "";
        c.reply(ta ? "சரி, மாத பட்ஜெட் " + Rupees.speak(i.amount, true) + " ஆக அமைக்கப்பட்டது. 80 மற்றும் 100 சதவீதத்தில் நினைவூட்டுவேன்." + extra
                : "Done. Your monthly budget is " + Rupees.speak(i.amount, false)
                + ". I'll warn you at 80 percent and when you cross it." + extra);
    }

    private void budgetStatus(Conversation c, Context ctx, long now, TimeZone tz) {
        boolean ta = c.tamil();
        double budget = MoneyStore.budget(ctx);
        double spent = sum(MoneyStore.all(ctx), false, Period.of(Period.Kind.THIS_MONTH), now, tz, Ledger.Filter.NONE);
        if (budget <= 0) {
            c.reply(ta ? "மாத பட்ஜெட் இன்னும் அமைக்கவில்லை. \"என் மாத பட்ஜெட் 20000\" என்று சொல்லுங்கள்."
                    : "You haven't set a monthly budget yet. Just say, set my monthly budget to 20000."
                    + (spent > 0 ? " This month you've spent " + Rupees.speak(spent, false) + " so far." : ""));
            return;
        }
        double left = budget - spent;
        int pct = BudgetAlert.percent(budget, spent);
        if (left  >  0) {
            c.reply(ta ? "மாத பட்ஜெட் " + Rupees.speak(budget, true) + ". இதுவரை " + Rupees.speak(spent, true) + " செலவு ("
                    + pct + " சதவீதம்); இன்னும் " + Rupees.speak(left, true) + " மீதம்."
                    : "You've spent " + Rupees.speak(spent, false) + " of your " + Rupees.speak(budget, false)
                    + " monthly budget, that's " + pct + " percent. You have " + Rupees.speak(left, false) + " left.");
        } else {
            c.reply(ta ? "மாத பட்ஜெட் " + Rupees.speak(budget, true) + "; இதுவரை " + Rupees.speak(spent, true) + " செலவு, அதாவது "
                    + Rupees.speak(-left, true) + " அதிகம்."
                    : "You're over your monthly budget of " + Rupees.speak(budget, false) + " by "
                    + Rupees.speak(-left, false) + ". You've spent " + Rupees.speak(spent, false) + " this month.");
        }
    }

    // --- Helpers ---

    private static List<Entry> select(List<Entry> all, boolean income, Period p, long now, TimeZone tz, Ledger.Filter f) {
        long[] r = p.range(now, tz);
        return Ledger.select(all, income, r[0], r[1], f);
    }

    private static double sum(List<Entry> all, boolean income, Period p, long now, TimeZone tz, Ledger.Filter f) {
        return Ledger.sum(select(all, income, p, now, tz, f));
    }

    /** "250 rupees for lunch", "500 rupees to ravi", "250 ரூபாய் (lunch)". */
    static String describe(double amount, String note, boolean tamil) {
        String a = Rupees.speak(amount, tamil);
        if (note == null || note.isEmpty()) return a;
        if (tamil) return note + ", " + a;
        if (note.startsWith("to ") || note.startsWith("from ")) return a + " " + note;
        return a + " for " + note;
    }

    private static String filterLabel(Ledger.Filter f, boolean tamil) {
        if (f.category != null) return Categories.label(f.category, tamil);
        return f.term != null ? f.term : "";
    }
}
