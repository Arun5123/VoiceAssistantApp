package com.example.voiceassistant.features.billcheck;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.billdue.BillScan;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.expenses.CardBill;
import com.example.voiceassistant.features.expenses.CardBills;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.features.subscriptions.PaymentSms;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Did I pay ...?" from the bank, UPI and biller SMS. What the user can say:
 * <ul>
 *   <li>"Did I pay the EB bill?", "have I paid the electricity / current bill this month?"</li>
 *   <li>"Did I pay the gas bill / for the cylinder?", "is the water bill paid?",
 *       "did I pay the broadband / internet bill?", "did I pay my phone bill?", "did I pay the DTH recharge?"</li>
 *   <li>"Did I pay the rent?" (asks once who the rent goes to when no SMS says "rent"),
 *       "did I pay the maintenance?", "did I pay my credit card / HDFC card bill?",
 *       "did I pay the LIC premium?", "did I pay my loan EMI?"</li>
 *   <li>"EB bill கட்டினேனா?"</li>
 * </ul>
 * Answers with the date and amount, or the last payment and the new bill's due date.
 */
public class BillCheckFeature implements Feature {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "billcheck");
        t.setDaemon(true);
        return t;
    });
    static final String STORE = "billcheck";
    private static final String KEY_RENT_PAYEE = "rent_payee";
    private static final Pattern BANK = Pattern.compile("\\b(hdfc|icici|sbi|axis|kotak|amex|onecard|rbl|indusind|idfc|hsbc|citi)\\b");

    @Override
    public String id() {
        return "billcheck";
    }

    @Override
    public boolean matches(String command) {
        return BillKinds.asked(command) != null;
    }

    /** Before the card-bill and bill-due answers, which only look at bill reminders. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        String kind = BillKinds.asked(command);
        Context ctx = c.context().getApplicationContext();
        if (kind == null) {
            c.reply(c.t("எந்த பில்? உதாரணமாக, EB பில் கட்டினேனா என்று கேளுங்கள்.", "Which bill? Ask something like: did I pay the EB bill?"));
            return;
        }
        if (!SmsInsights.canReadInbox(ctx)) {
            c.reply(c.t("மெசேஜ்களைப் படிக்க அனுமதி இல்லை. அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்.",
                    "I need permission to read your messages first. In Settings, tap Allow feature permissions."));
            return;
        }
        Matcher b = BANK.matcher(command.toLowerCase(Locale.ROOT));
        String bank = b.find() ? b.group(1) : "";
        boolean ta = c.tamil();
        c.progress(c.t("வங்கி மெசேஜ்களைப் பார்க்கிறேன்...", "Checking your bank messages..."), null);
        EXECUTOR.execute(() -> {
            try {
                ZoneId zone = ZoneId.systemDefault();
                LocalDate today = LocalDate.now();
                List<SmsInsights.Message> inbox = SmsInsights.inbox(ctx, BillCheck.HISTORY_DAYS);
                List<PaymentSms.Payment> payments = byBank(PaymentSms.fromMessages(inbox), bank);
                BillCheck.Due due = due(kind, bank, inbox, zone, today);
                String payee = BillKinds.RENT.equals(kind) ? JsonStore.of(ctx, STORE).string(KEY_RENT_PAYEE, "") : "";
                BillCheck.Answer a = BillCheck.answer(kind, payments, payee, due, today, zone, ta);
                MainThread.get().post(() -> {
                    if (!a.askPayee) {
                        c.reply(a.text);
                        return;
                    }
                    askRentPayee(c, ctx, a.text, payments, today, zone);
                });
            } catch (RuntimeException e) {
                MainThread.get().post(() -> c.reply(c.t("மன்னிக்கவும், மெசேஜ்களைப் படிக்க முடியவில்லை.",
                        "Sorry, I couldn't read your messages.")));
            }
        });
    }

    /** No SMS says "rent": the user names the landlord once, and Jarvis looks for payments to them. */
    static void askRentPayee(Conversation c, Context ctx, String text, List<PaymentSms.Payment> payments, LocalDate today, ZoneId zone) {
        c.ask(text + c.t(" வாடகையை யாருக்குக் கட்டுகிறீர்கள்? அவர் பெயரைச் சொன்னால் அவருக்குப் போன பணத்தைத் தேடுகிறேன்.",
                " Rent usually goes to a person by UPI. Who do you pay it to? I'll look for payments to them."), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay, no problem."));
                return true;
            }
            String name = landlord(reply);
            if (name.isEmpty()) return false;
            JsonStore.of(ctx, STORE).put(KEY_RENT_PAYEE, name);
            BillCheck.Answer a = BillCheck.answer(BillKinds.RENT, payments, name, null, today, zone, c.tamil());
            c.reply(c.t(name + " என்று நினைவில் வைத்தேன். ", "Got it, I'll remember the rent goes to " + name + ". ") + a.text);
            return true;
        });
    }

    /** "I pay it to Kumar", "Kumar S", "my landlord Kumar" -> "Kumar S" / "Kumar". */
    static String landlord(String reply) {
        if (reply == null) return "";
        String r = reply.trim().replaceAll("(?i)^(?:i pay (?:it |the rent |rent )?to|it goes to|to|my landlord(?: is)?|landlord(?: is)?|"
                + "the owner(?: is)?|owner(?: is)?|it's|its|it is|his name is|her name is)\\s+", "")
                .replaceAll("(?i)\\b(?:by upi|on upi|every month|monthly)\\b", "").replaceAll("[.!?]+$", "").trim();
        if (r.isEmpty() || r.split("\\s+").length > 3 || !r.matches("[\\p{L} .']+")) return "";
        StringBuilder out = new StringBuilder();
        for (String w : r.split("\\s+")) {
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }

    private static List<PaymentSms.Payment> byBank(List<PaymentSms.Payment> all, String bank) {
        if (bank.isEmpty()) return all;
        List<PaymentSms.Payment> out = new ArrayList<>();
        for (PaymentSms.Payment p : all) {
            if (p.haystack().contains(bank) || p.bank.toLowerCase(Locale.ROOT).contains(bank)) out.add(p);
        }
        return out;
    }

    /** The latest bill SMS for this kind, from the card-bill or bill-due readers. */
    static BillCheck.Due due(String kind, String bank, List<SmsInsights.Message> inbox, ZoneId zone, LocalDate today) {
        if (BillKinds.CARD.equals(kind)) {
            CardBill pick = null;
            for (CardBill cb : CardBills.scan(inbox, zone)) {
                if (!bank.isEmpty() && !cb.bank.toLowerCase(Locale.ROOT).contains(bank)) continue;
                if (cb.due != null && cb.due.isBefore(today.minusDays(40))) continue;
                if (pick == null || (!cb.paid && pick.paid)) pick = cb;
            }
            return pick == null ? null : new BillCheck.Due(pick.total, pick.due, pick.sentAt, pick.paid);
        }
        String dueKind = BillKinds.billDueKind(kind);
        if (dueKind.isEmpty()) return null;
        List<SmsInsights.Message> recent = new ArrayList<>();
        long since = System.currentTimeMillis() - BillScan.DAYS * 86_400_000L;
        for (SmsInsights.Message m : inbox) if (m.at >= since) recent.add(m);
        DueBill d = BillScan.find(BillScan.scan(recent, zone), dueKind);
        return d == null || !d.kind.equals(dueKind) ? null : new BillCheck.Due(d.amount, d.due, d.sentAt, d.paid);
    }
}
