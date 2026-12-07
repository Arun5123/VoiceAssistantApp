package com.example.voiceassistant.features.sms;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.billcards.BillCardsFeature;
import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * From the SMS inbox: "where is my order", "add my bank payments to expenses"
 * (asks first), "stop / start tracking bank messages". New bank payments are added by
 * {@link SmsInsightsReceiver} as they arrive. A general bills phrase that reaches this feature ("when is my bill") gets the one
 * bills answer of {@link BillCardsFeature} (bills merge, batch 17).
 */
public class SmsFeature implements Feature {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private static final Pattern ORDERS = TextMatcher.keywords("where is my order", "where's my order", "my order",
            "my orders", "my package", "my parcel", "any deliveries", "any delivery", "track my order", "order status",
            "delivery status", "when will my order", "my amazon order", "my flipkart order", "is my order delivered",
            "ஆர்டர் எங்கே", "பார்சல்");
    private static final Pattern BILLS = TextMatcher.keywords("bills due", "bill due", "any bills", "my bills",
            "pending bills", "upcoming bills", "when is my bill", "is my bill due", "bills to pay", "பில்");
    private static final Pattern IMPORT = TextMatcher.keywords("bank messages", "bank sms", "bank transactions",
            "expenses from my messages", "expenses from sms", "expenses from my sms", "scan my messages for expenses",
            "add my bank payments", "import my expenses", "import expenses");
    private static final Pattern STOP = TextMatcher.keywords("stop tracking", "don't track", "do not track", "turn off");
    private static final Pattern START = TextMatcher.keywords("start tracking", "track", "turn on");

    @Override
    public String id() {
        return "sms";
    }

    @Override
    public boolean matches(String command) {
        return TextMatcher.contains(command, ORDERS) || TextMatcher.contains(command, BILLS)
                || TextMatcher.contains(command, IMPORT);
    }

    @Override
    public boolean overridesBuiltIns() {
        // "any bills" would otherwise be a web search, "my order" an open-app attempt.
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        if (TextMatcher.contains(command, IMPORT) && TextMatcher.contains(command, STOP)) {
            SmsInsights.setTracking(ctx, false);
            c.reply(c.t("சரி, வங்கி மெசேஜ்களிலிருந்து செலவுகளைச் சேர்க்க மாட்டேன்.",
                    "Okay, I'll stop adding bank payments from your messages to your expenses."));
            return;
        }
        if (TextMatcher.contains(command, IMPORT) && TextMatcher.contains(command, START)
                && !command.contains("import") && !command.contains("add") && !command.contains("scan")) {
            SmsInsights.setTracking(ctx, true);
            c.reply(c.t("சரி, புதிய வங்கி மெசேஜ்களை செலவுகளில் சேர்ப்பேன்.",
                    "Okay, I'll add new bank payments from your messages to your expenses."));
            return;
        }
        if (TextMatcher.contains(command, BILLS) && !TextMatcher.contains(command, ORDERS)) {
            // Bills merge (batch 17): one bills answer, the bill cards' (money is never spoken on a locked phone there).
            BillCardsFeature.answerAll(c, command);
            return;
        }
        if (!SmsInsights.canReadInbox(ctx)) {
            c.reply(c.t("மெசேஜ்களைப் படிக்க அனுமதி இல்லை. அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்.",
                    "I need permission to read your messages first. In Settings, tap Allow feature permissions."));
            return;
        }
        c.progress(c.t("மெசேஜ்களைப் பார்க்கிறேன்...", "Checking your messages..."), null);
        if (TextMatcher.contains(command, ORDERS)) {
            run(c, () -> orders(c, SmsInsights.inbox(ctx, 10)));
        } else {
            run(c, () -> offerImport(c, ctx, SmsInsights.inbox(ctx, 31)));
        }
    }

    private static void run(Conversation c, Runnable work) {
        EXECUTOR.execute(() -> {
            try {
                work.run();
            } catch (RuntimeException e) {
                MainThread.get().post(() -> c.reply(c.t("மன்னிக்கவும், மெசேஜ்களைப் படிக்க முடியவில்லை.",
                        "Sorry, I couldn't read your messages.")));
            }
        });
    }

    /** The latest status of each order from the last few days. */
    private static void orders(Conversation c, List<SmsInsights.Message> inbox) {
        Map<String, SmsParser.Delivery> latest = new LinkedHashMap<>();
        for (SmsInsights.Message m : inbox) { // newest first: the first update per order wins
            SmsParser.Delivery d = SmsParser.delivery(m.sender, m.body);
            if (d == null) continue;
            String key = !d.orderId.isEmpty() ? d.orderId : d.shop + "|" + d.item;
            if (!latest.containsKey(key)) latest.put(key, d);
        }
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (SmsParser.Delivery d : latest.values()) {
            if (n++ == 4) break;
            String what = d.item.isEmpty() ? c.t(d.shop + " ஆர்டர்", "Your " + d.shop + " order")
                    : c.t(d.shop + " ஆர்டர் " + d.item, "Your " + d.shop + " order, " + d.item + ",");
            sb.append(what).append(' ').append(statusText(c, d.status)).append(". ");
        }
        String text = sb.length() == 0
                ? c.t("கடந்த சில நாட்களில் டெலிவரி மெசேஜ் எதுவும் இல்லை.", "I don't see any delivery messages from the last few days.")
                : sb.toString().trim();
        MainThread.get().post(() -> c.reply(text));
    }

    private static String statusText(Conversation c, String status) {
        switch (status) {
            case "out for delivery": return c.t("இன்று டெலிவரிக்கு வருகிறது", "is out for delivery today");
            case "delivered": return c.t("டெலிவரி ஆகிவிட்டது", "has been delivered");
            case "delivery failed": return c.t("டெலிவரி ஆகவில்லை, ஆப்பில் பாருங்கள்", "couldn't be delivered, so check the app");
            case "shipped": return c.t("அனுப்பப்பட்டுள்ளது", "has been shipped");
            case "arriving": return c.t("விரைவில் வரும்", "is arriving soon");
            default: return c.t("ஆர்டர் செய்யப்பட்டுள்ளது", "has been placed");
        }
    }

    /** "I found 9 bank payments this month not in your expenses, 8,450 rupees. Add them?" */
    private static void offerImport(Conversation c, Context ctx, List<SmsInsights.Message> inbox) {
        List<SmsInsights.Message> found = new ArrayList<>();
        List<SmsParser.Transaction> txns = new ArrayList<>();
        double spent = 0;
        for (SmsInsights.Message m : inbox) {
            SmsParser.Transaction t = SmsParser.transaction(m.sender, m.body);
            if (t == null || t.credit || SmsInsights.seen(ctx, m)) continue;
            found.add(m);
            txns.add(t);
            spent += t.amount;
        }
        double total = spent;
        MainThread.get().post(() -> {
            if (found.isEmpty()) {
                c.reply(c.t("புதிய வங்கிச் செலவுகள் எதுவும் இல்லை, எல்லாம் ஏற்கனவே சேர்க்கப்பட்டுள்ளது.",
                        "No new bank payments: everything from the last month is already in your expenses."));
                return;
            }
            int n = found.size();
            c.ask(c.t("கடந்த ஒரு மாதத்தில் " + n + " வங்கிச் செலவுகள், மொத்தம் " + Rupees.speak(total, true) + ". செலவுகளில் சேர்க்கட்டுமா?",
                    "I found " + n + " bank payment" + (n == 1 ? "" : "s") + " from the last month that aren't in your expenses, "
                            + Rupees.speak(total, false) + " in total. Shall I add them?"), reply -> {
                if (c.isYes(reply)) {
                    int added = 0;
                    for (int i = 0; i < found.size(); i++) if (SmsInsights.addIfNew(ctx, found.get(i), txns.get(i))) added++;
                    c.reply(c.t(added + " செலவுகளைச் சேர்த்தேன். இனி புதியவை தானாகச் சேரும்.",
                            "Added " + added + ". From now on, new bank payments are added automatically."));
                } else if (c.isNo(reply)) {
                    c.reply(c.t("சரி, சேர்க்கவில்லை.", "Okay, I didn't add them."));
                } else {
                    return false;
                }
                return true;
            });
        });
    }
}
