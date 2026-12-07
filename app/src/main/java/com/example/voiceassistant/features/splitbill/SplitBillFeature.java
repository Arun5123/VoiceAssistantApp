package com.example.voiceassistant.features.splitbill;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Splitting bills with friends. What the user can say:
 * <ul>
 *   <li>"Split 2,400 between Ravi, Priya and me", "divide 900 among Ravi Kumar, Priya and me"</li>
 *   <li>"Split 1,500 dinner, I paid, Ravi had extra 300", "Ravi had 200 less", "Priya's share is 500"</li>
 *   <li>"Split 2400 four ways" (just the shares), "split the bill" (Jarvis asks how much and with whom)</li>
 *   <li>"Split 1200 for the cab between Ravi and me, Ravi paid" (then you owe Ravi)</li>
 *   <li>"Who owes me money?", "how much does Ravi owe me?", "do I owe anyone?" (a bare "who owes me" is the follow-ups list)</li>
 *   <li>"Ravi paid me back", "Ravi paid me back 500", "I paid Ravi back", "clear Ravi's dues"</li>
 * </ul>
 * Shares are rounded to rupees (the user takes the odd rupee). After a split Jarvis offers to send
 * each friend a payment request with the user's UPI ID, on WhatsApp or SMS, each only after a yes.
 */
public class SplitBillFeature implements Feature {
    @Override
    public String id() {
        return "splitbill";
    }

    @Override
    public boolean matches(String command) {
        return SplitIntent.parse(command, null) != null;
    }

    /** Before the pay and expense features ("split 2400 ..." has an amount; "Ravi paid me back" isn't income to log). */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    /**
     * For other features' answers (e.g. the follow-ups list for a bare "who owes me"): what people owe
     * from split bills, "Ravi owes you 800 rupees and Priya 500 rupees, 1,300 rupees in all.", or ""
     * when the split ledger is empty. Reads SharedPreferences; fine on any thread.
     */
    public static String owedSummary(android.content.Context context, boolean tamil) {
        java.util.List<SplitLedger.Entry> entries = new SplitPhone(context).ledger();
        if (SplitLedger.balances(entries).isEmpty()) return "";
        return SplitText.owed(entries, tamil);
    }

    @Override
    public void handle(Conversation c, String command) {
        SplitIntent i = SplitIntent.parse(command, c.original());
        SplitPhone env = new SplitPhone(c.context());
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        switch (i.type) {
            case OWED:
                SplitFlow.owed(c, env);
                return;
            case OWED_BY:
                SplitFlow.owedBy(c, env, i.who);
                return;
            case SETTLED:
                SplitFlow.settled(c, env, i.who, i.amount, false);
                return;
            case I_SETTLED:
                SplitFlow.settled(c, env, i.who, i.amount, true);
                return;
            default: {
                // The original words keep the commas between full names ("Ravi Kumar, Priya and me").
                String original = c.original();
                String text = original != null && SplitParser.isSplit(original) ? original : command;
                SplitFlow.split(c, SplitParser.parse(text), env);
            }
        }
    }
}
