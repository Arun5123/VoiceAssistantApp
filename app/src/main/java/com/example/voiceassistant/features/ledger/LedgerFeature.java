package com.example.voiceassistant.features.ledger;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.cards.Card;
import com.example.voiceassistant.features.cards.DetailCard;
import com.example.voiceassistant.features.money.MoneyFeature;
import com.example.voiceassistant.features.money.Period;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * Your messages, understood and sorted, with an account-wise money book. What the user can say:
 * <ul>
 *   <li>"What's my balance", "balance in HDFC", "how much do I have in all accounts", "balance in my salary account"</li>
 *   <li>"What was credited today / this week / this month", "what was debited from SBI yesterday", "who paid me this month"</li>
 *   <li>"Show my last 5 transactions", "total credited and debited this month", "did my salary come"</li>
 *   <li>"Any spam messages today", "how many promotional messages this week", "sort my messages"</li>
 *   <li>"The account ending 1234 is my salary account", "tell me my balance after every transaction" (and stop)</li>
 *   <li>"Show my messages" / "open my money book" (the Messages and money screen), "update my money book", "delete my money book"</li>
 * </ul>
 * A stated balance is reported with its date, an estimate is called an estimate, an account with no balance message
 * gets no balance. Only the last 4 digits of any account are kept. Nothing leaves the phone.
 */
public class LedgerFeature implements Feature {
    @Override
    public String id() {
        return "ledger";
    }

    @Override
    public boolean matches(String command) {
        return LedgerIntent.parse(command) != null;
    }

    /** Before the expense tracker, which owns "my balance" and "recent transactions" for hand-entered expenses. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        LedgerIntent i = LedgerIntent.parse(command);
        Context ctx = c.context().getApplicationContext();
        boolean ta = c.tamil();
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        switch (i.type) {
            case IGNORE_SENDER:
                LedgerStore.ignoreSender(ctx, i.name);
                c.reply(SenderTrust.ignored(i.name, ta));
                return;
            case TRUST_SENDER:
                LedgerStore.trustSender(ctx, i.name);
                c.reply(SenderTrust.trusted(i.name, ta));
                return;
            case SENDERS:
                LedgerSync.WORK.execute(() -> {
                    SenderTrust.Lists lists = LedgerStore.senderLists(ctx);
                    String text = SenderTrust.listText(LedgerStore.read(ctx, b -> SenderTrust.excludedSenders(b.all(), lists)), lists, ta);
                    MainThread.get().post(() -> c.reply(text));
                });
                return;
            case GAP_CHECK:
                LedgerSync.WORK.execute(() -> {
                    long now = System.currentTimeMillis();
                    String text = LedgerGap.text(LedgerStore.read(ctx, b -> LedgerGap.find(b, now)), now, java.util.TimeZone.getDefault(), ta, true);
                    MainThread.get().post(() -> c.reply(text));
                });
                return;
            case AUDIT_BOOK:
                LedgerSync.WORK.execute(() -> {
                    long now = System.currentTimeMillis();
                    String text = LedgerStore.read(ctx, b -> LedgerGap.audit(b, now, java.util.TimeZone.getDefault(), ta));
                    MainThread.get().post(() -> c.reply(text));
                });
                return;
            case DOUBLE_ENTRIES:
                LedgerSync.WORK.execute(() -> {
                    long now = System.currentTimeMillis();
                    String text = LedgerStore.read(ctx, b -> LedgerGap.doubleEntriesText(b, now, java.util.TimeZone.getDefault(), ta));
                    MainThread.get().post(() -> c.reply(text));
                });
                return;
            case AFTER_ON:
                LedgerStore.setSpeak(ctx, true);
                LedgerStore.setNotify(ctx, true);
                c.reply(c.t("சரி. ஒவ்வொரு வங்கி மெசேஜுக்கும் பிறகு அமைதியான குறிப்பு காட்டுவேன்; நான் ஓய்வில் இருக்கும்போது, நீங்கள் அழைப்பிலோ வண்டி ஓட்டும்போதோ இரவிலோ இல்லாத நேரத்தில் இருப்பையும் சொல்வேன்.",
                        "Okay. After each bank message I'll show a quiet note, and say the balance aloud when I'm resting and you're not in a call, driving, busy, or asleep."));
                return;
            case AFTER_OFF:
                LedgerStore.setSpeak(ctx, false);
                c.reply(c.t("சரி, இனி குரலில் சொல்ல மாட்டேன்; அமைதியான குறிப்பு மட்டும் வரும்.", "Okay, I'll stop saying it aloud. You'll still get the quiet note."));
                return;
            case NOTIFY_ON:
                LedgerStore.setNotify(ctx, true);
                c.reply(c.t("சரி, பணப் பரிவர்த்தனைக்குப் பிறகு அமைதியான குறிப்பு காட்டுவேன்.", "Okay, I'll show a quiet note after each money message."));
                return;
            case NOTIFY_OFF:
                LedgerStore.setNotify(ctx, false);
                LedgerStore.setSpeak(ctx, false);
                c.reply(c.t("சரி, பணப் பரிவர்த்தனைக்குப் பிறகு குறிப்பு எதுவும் காட்ட மாட்டேன். மெசேஜ்களை இன்னும் படித்துப் புத்தகத்தில் சேர்ப்பேன்.",
                        "Okay, no notes after money messages. I'll still read them into your money book."));
                return;
            case OPEN:
                open(c, ctx);
                return;
            case FORGET:
                c.ask(c.t("பணப் புத்தகத்தில் உள்ள எல்லாவற்றையும் அழிக்கட்டுமா? உங்கள் மெசேஜ்கள் அப்படியே இருக்கும்.",
                        "Delete everything in your money book? Your messages themselves stay as they are."), reply -> {
                    if (c.isYes(reply)) {
                        LedgerSync.WORK.execute(() -> {
                            LedgerStore.clear(ctx);
                            MainThread.get().post(() -> c.reply(c.t("சரி, பணப் புத்தகம் அழிக்கப்பட்டது.", "Done, the money book is empty.")));
                        });
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                        return true;
                    }
                    return false;
                });
                return;
            default:
                break;
        }
        if (i.type != LedgerIntent.Type.NAME_ACCOUNT && !SmsInsights.canReadInbox(ctx) && !LedgerStore.hasData(ctx)) {
            c.reply(c.t("மெசேஜ்களைப் படிக்க அனுமதி இல்லை. அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்.",
                    "I need permission to read your messages first. In Settings, tap Allow feature permissions."));
            return;
        }
        boolean first = !LedgerStore.prefs(ctx).flag("backfilled", false);
        c.progress(first ? c.t("உங்கள் மெசேஜ்களைப் படிக்கிறேன், முதல் முறை சற்று நேரம் ஆகும்...", "Reading your messages, the first time takes a moment...")
                : c.t("உங்கள் மெசேஜ்களைப் பார்க்கிறேன்...", "Checking your messages..."), null);
        LedgerSync.WORK.execute(() -> {
            Answer a;
            try {
                a = answer(ctx, i, command, ta);
            } catch (RuntimeException e) {
                a = new Answer(ta ? "மன்னிக்கவும், மெசேஜ்களைப் படிக்க முடியவில்லை." : "Sorry, I couldn't read your messages.", null, false);
            }
            Answer fin = a;
            MainThread.get().post(() -> {
                if (fin.delegate) {
                    new MoneyFeature().handle(c, command);
                    return;
                }
                if (fin.card != null) DetailCard.show(ctx, fin.card);
                c.reply(fin.text);
            });
        });
    }

    private static void open(Conversation c, Context ctx) {
        try {
            ctx.startActivity(LedgerActivity.intent(ctx));
            c.launchAndEnd(true, c.t("செய்திகள் & பணம் திரையைத் திறக்கிறேன்.", "Opening Messages and money."));
        } catch (RuntimeException e) {
            c.launchAndEnd(false, c.t("அந்தத் திரையைத் திறக்க முடியவில்லை.", "I couldn't open that screen."));
        }
    }

    /** What to say, an optional detail card, or "hand this to the expense tracker". */
    static final class Answer {
        final String text;
        final Card card;
        final boolean delegate;

        Answer(String text, Card card, boolean delegate) {
            this.text = text;
            this.card = card;
            this.delegate = delegate;
        }
    }

    /** Brings the book up to date (inbox permitting), then answers from it. Runs off the main thread. */
    static Answer answer(Context ctx, LedgerIntent i, String command, boolean ta) {
        if (i.type == LedgerIntent.Type.SYNC) {
            LedgerSync.Result r = LedgerSync.catchUp(ctx, true);
            if (r.noPermission) {
                return new Answer(ta ? "மெசேஜ்களைப் படிக்க அனுமதி இல்லை." : "I don't have permission to read your messages.", null, false);
            }
            return new Answer(ta ? r.scanned + " மெசேஜ்களைப் பார்த்தேன்; " + r.added + " புதியவை பணப் புத்தகத்தில் சேர்ந்தன."
                    : "I went through " + r.scanned + " messages and added " + r.added + " new " + (r.added == 1 ? "one" : "ones") + " to your money book.", null, false);
        }
        long last = LedgerStore.prefs(ctx).number("last_scan", 0);
        boolean backfilled = LedgerStore.prefs(ctx).flag("backfilled", false);
        if (i.type != LedgerIntent.Type.NAME_ACCOUNT && SmsInsights.canReadInbox(ctx) && (!backfilled || System.currentTimeMillis() - last > 2 * 60_000L)) {
            try {
                LedgerSync.catchUp(ctx, false);
            } catch (RuntimeException ignored) {
                // answer from what is stored
            }
        }
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        if (i.type == LedgerIntent.Type.NAME_ACCOUNT) return LedgerStore.write(ctx, book -> build(book, i, command, now, tz, ta));
        return LedgerStore.read(ctx, book -> build(book, i, command, now, tz, ta));
    }

    /** Pure: the answer to one question from one book at one moment. */
    static Answer build(LedgerBook book, LedgerIntent i, String command, long now, TimeZone tz, boolean ta) {
        long[] range = i.period.range(now, tz);
        long from = range[0], to = Math.min(range[1], now + 60_000L);
        long firstAt = book.all().isEmpty() ? 0 : book.all().get(0).at;
        String low = command.toLowerCase(java.util.Locale.ROOT);
        switch (i.type) {
            case BALANCE: {
                List<LedgerBook.AccountView> all = book.accounts(now, tz);
                List<LedgerBook.AccountView> picked = book.select(all, i.selector);
                boolean asked = !i.selector.isAny();
                boolean anyMoney = false;
                for (LedgerBook.AccountView v : all) if (v.account.holdsMoney()) anyMoney = true;
                if (!asked && !anyMoney && !low.matches(".*\\b(?:bank|account|accounts|wallet|hdfc|sbi|icici|axis|kotak)\\b.*")) {
                    return new Answer("", null, true);
                }
                if (!i.selector.name.isEmpty() && picked.isEmpty()) {
                    return new Answer(ta ? "'" + i.selector.name + "' என்ற பெயரில் கணக்கு எதுவும் எனக்குத் தெரியாது. \"1234 இல் முடியும் கணக்கு என் " + i.selector.name + " கணக்கு\" என்று சொல்லிப் பெயர் வையுங்கள்."
                            : "I don't know an account called " + i.selector.name + " yet. Say: the account ending 1234 is my " + i.selector.name + " account.", null, false);
                }
                String text = LedgerText.balance(picked, !book.all().isEmpty(), asked, now, tz, ta);
                Card card = picked.isEmpty() ? null : LedgerCards.balances(book, picked, now, tz, ta);
                return new Answer(text, card, false);
            }
            case CREDITED:
            case DEBITED: {
                Parsed.Dir dir = i.type == LedgerIntent.Type.CREDITED ? Parsed.Dir.CREDIT : Parsed.Dir.DEBIT;
                List<Parsed> msgs = book.money(from, to, Parsed.Dir.NONE, i.selector);
                String text = LedgerText.moneyList(book, msgs, dir, i.period, firstAt, now, tz, ta);
                boolean empty = true;
                for (Parsed p : msgs) if (p.dir == dir && (p.account == null || p.account.holdsMoney())) empty = false;
                if (empty && !i.periodNamed) {
                    // "what was credited" with nothing today: say what this month looks like instead of a bare no
                    long[] m = Period.of(Period.Kind.THIS_MONTH).range(now, tz);
                    LedgerBook.Totals t = book.totals(m[0], now + 60_000L, i.selector);
                    int n = dir == Parsed.Dir.CREDIT ? t.credits : t.debits;
                    double sum = dir == Parsed.Dir.CREDIT ? t.credited : t.debited;
                    text += ta ? " இந்த மாதம்: " + n + " மெசேஜ், " + LedgerText.rs(sum, true) + "." : " This month so far: " + n + " message" + (n == 1 ? "" : "s") + ", " + LedgerText.rs(sum, false) + ".";
                }
                List<Parsed> cardRows = new ArrayList<>();
                for (Parsed p : msgs) if (p.dir == dir && (p.account == null || p.account.holdsMoney())) cardRows.add(p);
                Card card = cardRows.isEmpty() ? null : LedgerCards.transactions(book, cardRows, (dir == Parsed.Dir.CREDIT ? (ta ? "வரவு " : "Credited ") : (ta ? "செலவு " : "Debited ")) + i.period.label(ta), now, tz, ta, 30);
                return new Answer(text, card, false);
            }
            case TOTALS: {
                LedgerBook.Totals t = book.totals(from, to, i.selector);
                List<String> per = new ArrayList<>();
                for (LedgerBook.AccountView v : book.select(book.accounts(now, tz), i.selector)) {
                    if (!v.account.holdsMoney()) continue;
                    LedgerBook.Selector s = new LedgerBook.Selector();
                    s.bank = v.account.bank;
                    s.last4 = v.account.last4;
                    LedgerBook.Totals a = book.totals(from, to, s);
                    if (a.credits + a.debits > 0) per.add(LedgerText.accountTotals(v.account, v.name, a, ta));
                }
                return new Answer(LedgerText.totals(t, per, i.period, firstAt, now, tz, ta), LedgerCards.totals(t, plain(per), i.period, ta), false);
            }
            case LAST: {
                List<Parsed> txns = book.money(0, Long.MAX_VALUE, Parsed.Dir.NONE, i.selector);
                Card card = txns.isEmpty() ? null : LedgerCards.transactions(book, txns, ta ? "கடைசி பரிவர்த்தனைகள்" : "Last transactions", now, tz, ta, Math.max(i.count, 10));
                return new Answer(LedgerText.last(book, txns, i.count, now, tz, ta), card, false);
            }
            case WHO_PAID:
                return new Answer(LedgerText.payers(book.payers(from, to, i.selector), i.period, firstAt, now, tz, ta), null, false);
            case SALARY:
                return new Answer(LedgerText.salary(book.salary(from, to), book.biggestCredit(from, to), i.period, ta, now, tz), null, false);
            case SPAM: {
                int n = book.ofKind(Parsed.Kind.SPAM, from, to).size();
                return new Answer(LedgerText.kindCount("spam message", "ஸ்பேம் மெசேஜ்கள்", n, i.period, ta), null, false);
            }
            case PROMO: {
                int n = book.ofKind(Parsed.Kind.PROMOTION, from, to).size();
                return new Answer(LedgerText.kindCount("promotional message", "விளம்பர மெசேஜ்கள்", n, i.period, ta), null, false);
            }
            case SORT: {
                Map<Parsed.Kind, Integer> counts = book.counts(from, to);
                int credits = 0, debits = 0;
                for (Parsed p : book.money(from, to, Parsed.Dir.NONE, null)) {
                    if (p.dir == Parsed.Dir.CREDIT) credits++;
                    else debits++;
                }
                List<Parsed> bills = new ArrayList<>(book.ofKind(Parsed.Kind.BILL, from, to));
                return new Answer(LedgerText.sorted(counts, credits, debits, bills, i.period, now, tz, ta), null, false);
            }
            case NAME_ACCOUNT: {
                // Round-5 note: "the account ending 1234 is my salary account" renamed two banks' accounts that share the digits.
                // With no bank said and several banks on those digits, ask which; with a bank said, name only that bank's account.
                List<Account> all = new ArrayList<>();
                for (LedgerBook.AccountView v : book.accounts(now, tz)) all.add(v.account);
                List<String> banks = banksSharing(all, i.selector.last4);
                String digits = LedgerTextDigits.spaced(i.selector.last4);
                if (i.selector.bank.isEmpty() && banks.size() > 1) {
                    String list = String.join(ta ? " மற்றும் " : " and ", banks);
                    return new Answer(ta ? "கடைசி எண்கள் " + digits + " கொண்ட கணக்குகள் " + banks.size() + " உள்ளன: " + list + ". எந்த வங்கி? எடுத்துக்காட்டு: HDFC கணக்கு " + digits + " என் சம்பளக் கணக்கு."
                            : "More than one account ends in " + digits + ": " + list + ". Which bank? For example, say: the " + banks.get(0) + " account ending " + digits + " is my salary account.", null, false);
                }
                boolean known = false;
                if (!i.selector.bank.isEmpty()) {
                    for (Account a : all) {
                        if (a.last4.equals(i.selector.last4) && a.bank.equalsIgnoreCase(i.selector.bank)) {
                            book.setName(a.key(), i.name);
                            known = true;
                        }
                    }
                    if (!known) book.setName("*|" + i.selector.last4, i.name);
                } else {
                    book.setName("*|" + i.selector.last4, i.name);
                    known = !all.isEmpty() && !banks.isEmpty();
                }
                String text = ta ? "சரி, கடைசி எண்கள் " + digits + " கொண்ட கணக்கு இனி " + i.name + " என்று அழைக்கப்படும்." + (known ? "" : " அந்தக் கணக்கின் மெசேஜ் இன்னும் வரவில்லை; வந்ததும் இந்தப் பெயரைப் பயன்படுத்துவேன்.")
                        : "Okay, the account ending " + digits + " is now called " + i.name + "." + (known ? "" : " I haven't seen a message from it yet; I'll use the name when I do.");
                return new Answer(text, null, false);
            }
            default:
                return new Answer(ta ? "புரியவில்லை." : "Sorry, I didn't get that.", null, false);
        }
    }

    /** The distinct banks that have an account ending in these digits (pure; cards count too). Empty bank names are skipped. */
    static List<String> banksSharing(List<Account> accounts, String last4) {
        List<String> out = new ArrayList<>();
        if (accounts == null || last4 == null || last4.isEmpty()) return out;
        for (Account a : accounts) {
            if (a == null || !a.last4.equals(last4) || a.bank.isEmpty()) continue;
            boolean seen = false;
            for (String b : out) if (b.equalsIgnoreCase(a.bank)) seen = true;
            if (!seen) out.add(a.bank);
        }
        return out;
    }

    private static List<String> plain(List<String> spoken) {
        List<String> out = new ArrayList<>();
        for (String s : spoken) out.add(s.replaceAll("(?<=\\d) (?=\\d)", ""));
        return out;
    }
}
