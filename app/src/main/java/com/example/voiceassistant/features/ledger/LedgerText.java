package com.example.voiceassistant.features.ledger;

import com.example.voiceassistant.features.money.Period;
import com.example.voiceassistant.features.money.Rupees;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * The words Jarvis says about messages and money, English and Tamil. A stated balance always carries its date, an
 * estimate is always called an estimate, an account with no balance message never gets a figure. Pure Java.
 */
public final class LedgerText {
    private LedgerText() {}

    private static String t(boolean ta, String tamil, String english) {
        return ta ? tamil : english;
    }

    static String rs(double v, boolean ta) {
        return Rupees.speak(v, ta);
    }

    /** "today", "yesterday", "12 Nov" (Tamil: "நவம்பர் 12"). */
    static String dateWord(long at, long now, TimeZone tz, boolean ta) {
        String s = Period.dayLabel(at, now, tz, ta);
        return s.startsWith("on ") ? s.substring(3) : s;
    }

    /** "as of today" / "இன்றைய நிலவரப்படி". */
    static String asOf(long at, long now, TimeZone tz, boolean ta) {
        String d = dateWord(at, now, tz, ta);
        if (!ta) return "as of " + d;
        if (d.equals("இன்று")) return "இன்றைய நிலவரப்படி";
        if (d.equals("நேற்று")) return "நேற்றைய நிலவரப்படி";
        return d + " நிலவரப்படி";
    }

    /** "HDFC": the bank the stated balance's SMS came from (its header when the app knows it, else the account's bank, else "bank"). */
    static String sourceName(LedgerBook.AccountView v) {
        String h = v.statedSender == null ? "" : v.statedSender;
        String bank = h.isEmpty() ? "" : Banks.fromHeader(h);
        if (!bank.isEmpty()) return bank;
        if (!v.account.bank.isEmpty()) return v.account.bank;
        return h.isEmpty() ? (/* unknown */ "bank") : h;
    }

    /** "3:05 pm yesterday", "3:05 pm on 12 Nov" (Tamil: "நேற்று 3:05 pm"). */
    static String atWhen(long at, long now, TimeZone tz, boolean ta) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH);
        f.setTimeZone(tz);
        String time = f.format(new java.util.Date(at)).toLowerCase(java.util.Locale.ENGLISH);
        String d = dateWord(at, now, tz, ta);
        if (ta) return d + " " + time;
        return time + (d.equals("today") || d.equals("yesterday") ? " " + d : " on " + d);
    }

    /** "as of the HDFC SMS at 3:05 pm yesterday": where a stated balance came from and how old it is. */
    static String asOfSms(LedgerBook.AccountView v, long now, TimeZone tz, boolean ta) {
        String src = sourceName(v);
        return ta ? atWhen(v.statedAt, now, tz, true) + " " + src + " SMS நிலவரப்படி" : "as of the " + src + " SMS at " + atWhen(v.statedAt, now, tz, false);
    }

    /** The warnings a balance may carry: negative, or a jump the messages don't explain. "" when it looks normal. */
    static String checkNote(LedgerBook.AccountView v, boolean ta) {
        StringBuilder sb = new StringBuilder();
        if (v.negative) {
            sb.append(' ').append(t(ta, "இந்த இருப்பு மைனஸில் இருக்கிறது, இது வழக்கத்துக்கு மாறானது. உங்கள் வங்கி ஆப்பில் சரிபார்க்கவும்.",
                    "That balance is below zero, which is unusual. Please check it in your bank's app."));
        }
        if (v.implausibleJump) {
            sb.append(' ').append(t(ta, "முந்தைய இருப்பு " + rs(v.jumpFrom, true) + " இருந்தது; இந்த மாற்றத்தை என் மெசேஜ்களால் விளக்க முடியவில்லை. உங்கள் வங்கி ஆப்பில் சரிபார்க்கவும்.",
                    "It was " + rs(v.jumpFrom, false) + " before, and nothing in my messages explains such a big change. Please check it in your bank's app."));
        }
        return sb.toString();
    }

    private static String spaced(String digits) {
        StringBuilder sb = new StringBuilder();
        for (char ch : digits.toCharArray()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(ch);
        }
        return sb.toString();
    }

    /** What to call an account aloud: its name when the user gave one, else bank and the last digits, spaced for the voice. */
    public static String say(Account a, String name, boolean ta) {
        if (name != null && !name.isEmpty()) return name;
        return label(a, ta, true);
    }

    /** "HDFC account ending 1 2 3 4" (spoken) or "HDFC 1234" (screen, when {@code voice} is false). */
    public static String label(Account a, boolean ta, boolean voice) {
        String bank = a.bank.isEmpty() ? "" : a.bank + " ";
        String digits = a.last4.isEmpty() ? "" : voice ? spaced(a.last4) : a.last4;
        if (!voice) return a.label();
        switch (a.type) {
            case WALLET:
                return a.bank.isEmpty() ? t(ta, "வாலட்", "wallet") : a.bank + t(ta, " வாலட்", " wallet");
            case CREDIT_CARD:
                return bank + t(ta, "கிரெடிட் கார்டு", "credit card") + (digits.isEmpty() ? "" : t(ta, ", கடைசி எண்கள் ", " ending ") + digits);
            case DEBIT_CARD:
                return bank + t(ta, "டெபிட் கார்டு", "debit card") + (digits.isEmpty() ? "" : t(ta, ", கடைசி எண்கள் ", " ending ") + digits);
            case CARD:
                return bank + t(ta, "கார்டு", "card") + (digits.isEmpty() ? "" : t(ta, ", கடைசி எண்கள் ", " ending ") + digits);
            default:
                if (bank.isEmpty() && digits.isEmpty()) return t(ta, "வங்கிக் கணக்கு", "a bank account");
                return bank + t(ta, "கணக்கு", "account") + (digits.isEmpty() ? t(ta, " (எண் மெசேஜில் இல்லை)", " (number not in the message)")
                        : t(ta, ", கடைசி எண்கள் ", " ending ") + digits);
        }
    }

    // ------------------------------------------------------------------ balances

    /** The answer to "what's my balance" for the accounts picked. {@code any} is false when no message has been read at all. */
    public static String balance(List<LedgerBook.AccountView> picked, boolean any, boolean asked, long now, TimeZone tz, boolean ta) {
        List<LedgerBook.AccountView> money = new ArrayList<>();
        for (LedgerBook.AccountView v : picked) if (v.account.holdsMoney()) money.add(v);
        if (!any) {
            return t(ta, "இன்னும் வங்கி மெசேஜ்கள் எதையும் நான் படிக்கவில்லை. \"பணப் புத்தகத்தைப் புதுப்பி\" என்று சொல்லுங்கள், அல்லது அமைப்புகளில் மெசேஜ் அனுமதி கொடுங்கள்.",
                    "I haven't read any bank messages yet. Say update my money book, or allow message permission in Settings.");
        }
        if (money.isEmpty()) {
            return asked ? t(ta, "அந்தக் கணக்கு எதுவும் உங்கள் மெசேஜ்களில் தெரியவில்லை.", "I don't see an account like that in your messages.")
                    : t(ta, "உங்கள் மெசேஜ்களில் வங்கிக் கணக்கு எதுவும் தெரியவில்லை.", "I don't see any bank account in your messages yet.");
        }
        StringBuilder sb = new StringBuilder();
        double total = 0;
        int withBalance = 0, without = 0, estimates = 0, flagged = 0;
        int shown = 0;
        for (LedgerBook.AccountView v : money) {
            if (v.hasStatedBalance && v.estimateReliable && (v.negative || v.implausibleJump)) {
                flagged++; // a balance that needs checking is not added to anything
            } else if (v.hasStatedBalance && v.estimateReliable) {
                withBalance++;
                total += v.best();
                if (v.hasEstimate()) estimates++;
            } else if (!v.hasStatedBalance) {
                without++;
            }
            if (shown++ < 5) sb.append(accountLine(v, now, tz, ta)).append(' ');
        }
        if (money.size() > 5) sb.append(t(ta, "மேலும் " + (money.size() - 5) + " கணக்குகள் உள்ளன. ", (money.size() - 5) + " more accounts are on the screen. "));
        if (withBalance >= 2) {
            sb.append(estimates > 0
                    ? t(ta, "எல்லாம் சேர்த்து சுமார் " + rs(total, true) + ", இதில் மதிப்பீடுகளும் உள்ளன.", "Together that is about " + rs(total, false) + ", including estimates.")
                    : t(ta, "ஒவ்வொரு கணக்கின் கடைசி மெசேஜ்படி மொத்தம் " + rs(total, true) + ".", "Together, from each account's latest message, that is " + rs(total, false) + "."));
            if (without > 0) sb.append(' ').append(t(ta, without + " கணக்குகளுக்கு இருப்பு மெசேஜ் இல்லை, அவை சேர்க்கப்படவில்லை.",
                    without + " account" + (without == 1 ? " has" : "s have") + " no balance message and " + (without == 1 ? "is" : "are") + " not in that."));
        }
        if (flagged > 0 && withBalance >= 1) sb.append(' ').append(t(ta, "சரிபார்க்க வேண்டிய இருப்புகளை மொத்தத்தில் சேர்க்கவில்லை.", "I left the balances that need checking out of any total."));
        return sb.toString().trim();
    }

    /** One account in one or two sentences. */
    static String accountLine(LedgerBook.AccountView v, long now, TimeZone tz, boolean ta) {
        String who = say(v.account, v.name, ta);
        StringBuilder sb = new StringBuilder();
        if (!v.hasStatedBalance) {
            sb.append(t(ta, who + ": இருப்பு மெசேஜ் இன்னும் இல்லை.", who + ": no balance message yet."));
            if (v.monthMoves == 0) {
                sb.append(' ').append(t(ta, "இந்த மாதம் எந்த மாற்றமும் இல்லை.", "Nothing moved this month."));
            } else {
                sb.append(' ').append(t(ta, "இந்த மாதம் " + rs(v.monthCredits, true) + " வந்தது, " + rs(v.monthDebits, true) + " போனது.",
                        "This month " + rs(v.monthCredits, false) + " came in and " + rs(v.monthDebits, false) + " went out."));
            }
            return sb.toString();
        }
        String when = asOf(v.statedAt, now, tz, ta);
        boolean old = now - v.statedAt > 30L * 86_400_000L;
        if (!v.estimateReliable) {
            return t(ta, who + ": " + sourceName(v) + " SMS " + atWhen(v.statedAt, now, tz, true) + " " + rs(v.statedBalance, true) + " என்று சொன்னது. ஆனால் அதற்குப் பிறகு ரூபாய் தொகை இல்லாத ஒரு பரிவர்த்தனை வந்ததால் இப்போதைய இருப்பை மதிப்பிட முடியவில்லை.",
                    who + ": the " + sourceName(v) + " SMS said " + rs(v.statedBalance, false) + " at " + atWhen(v.statedAt, now, tz, false)
                            + ", but a later payment has no rupee amount, so I can't estimate it now.") + checkNote(v, ta);
        }
        if (!v.hasEstimate()) {
            sb.append(t(ta, who + ": " + rs(v.statedBalance, true) + " (" + asOfSms(v, now, tz, true) + ").",
                    who + ": " + rs(v.statedBalance, false) + ", " + asOfSms(v, now, tz, false) + "."));
            if (old) sb.append(' ').append(t(ta, "இது ஒரு மாதத்துக்கு மேல் பழையது.", "That is over a month old."));
        } else {
            String moves;
            if (v.creditsSince > 0 && v.debitsSince > 0) {
                moves = t(ta, rs(v.creditsSince, true) + " வந்தது, " + rs(v.debitsSince, true) + " போனது", rs(v.creditsSince, false) + " came in and " + rs(v.debitsSince, false) + " went out");
            } else if (v.creditsSince > 0) {
                moves = t(ta, rs(v.creditsSince, true) + " வந்தது", rs(v.creditsSince, false) + " came in");
            } else {
                moves = t(ta, rs(v.debitsSince, true) + " போனது", rs(v.debitsSince, false) + " went out");
            }
            sb.append(t(ta, who + ": இப்போது சுமார் " + rs(v.estimatedBalance, true) + ". இது மதிப்பீடு மட்டுமே: " + sourceName(v) + " SMS " + atWhen(v.statedAt, now, tz, true) + " " + rs(v.statedBalance, true) + " என்று சொன்னது, அதற்குப் பிறகு " + moves + ".",
                    who + ": about " + rs(v.estimatedBalance, false) + " now. That is an estimate: the " + sourceName(v) + " SMS said " + rs(v.statedBalance, false) + " at "
                            + atWhen(v.statedAt, now, tz, false) + ", and since then " + moves + "."));
            if (old) sb.append(' ').append(t(ta, "அந்த மெசேஜ் ஒரு மாதத்துக்கு மேல் பழையது.", "That message is over a month old."));
        }
        sb.append(checkNote(v, ta));
        if (v.unlinkedCardSpends > 0) {
            sb.append(' ').append(t(ta, v.account.bank + " கார்டில் " + v.unlinkedCardSpends + " செலவுகள் (" + rs(v.unlinkedCardTotal, true) + ") இந்தக் கணக்குடன் இணைக்க முடியவில்லை; அவை கணக்கில் சேர்க்கப்படவில்லை.",
                    v.unlinkedCardSpends + " card spend" + (v.unlinkedCardSpends == 1 ? "" : "s") + " on " + v.account.bank + " (" + rs(v.unlinkedCardTotal, false)
                            + ") could not be tied to this account and " + (v.unlinkedCardSpends == 1 ? "is" : "are") + " not counted."));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ credited / debited lists

    private static String partWord(Parsed p, boolean ta) {
        return p.party.isEmpty() ? "" : p.party;
    }

    static String oneMessage(Parsed p, LedgerBook book, boolean ta, boolean withDay, long now, TimeZone tz) {
        String acct = p.account == null ? "" : say(p.account, book.nameOf(p.account), ta);
        String amt = rs(p.unknownAmount ? 0 : p.amount, ta);
        String day = withDay ? ", " + dateWord(p.at, now, tz, ta) : "";
        if (p.unknownAmount) amt = t(ta, "அயல்நாட்டுப் பணத்தில் ஒரு தொகை", "a foreign-currency amount");
        String tag = "";
        switch (p.sub) {
            case SALARY: tag = t(ta, " (சம்பளம்)", " (salary)"); break;
            case REFUND: tag = t(ta, " (திரும்பப் பெற்றது)", " (refund)"); break;
            case INTEREST: tag = t(ta, " (வட்டி)", " (interest)"); break;
            case EMI: tag = t(ta, " (EMI)", " (EMI)"); break;
            case FEE: tag = t(ta, " (கட்டணம்)", " (charges)"); break;
            case CARD_PAYMENT: tag = t(ta, " (கார்டு பில் கட்டணம்)", " (card bill payment)"); break;
            case ATM: tag = t(ta, " (ATM பணம்)", " (ATM cash)"); break;
            case DEPOSIT: tag = t(ta, " (பணம் செலுத்தியது)", " (cash deposit)"); break;
            default: break;
        }
        if (p.dir == Parsed.Dir.CREDIT) {
            String from = p.party.isEmpty() ? "" : t(ta, p.party + " இடமிருந்து ", " from " + p.party);
            return t(ta, amt + " " + from + (acct.isEmpty() ? "" : acct + " இல் ") + "வந்தது" + tag + day,
                    amt + from + (acct.isEmpty() ? "" : " into " + acct) + tag + day);
        }
        String to = p.party.isEmpty() || p.sub == Parsed.Sub.ATM ? "" : t(ta, p.party + " க்கு ", " to " + p.party);
        return t(ta, amt + " " + (acct.isEmpty() ? "" : acct + " இலிருந்து ") + to + "போனது" + tag + day,
                amt + (acct.isEmpty() ? "" : " from " + acct) + to + tag + day);
    }

    /** "Credited today: 3 messages, 5,800 rupees. ..." {@code dir} CREDIT or DEBIT. */
    public static String moneyList(LedgerBook book, List<Parsed> msgs, Parsed.Dir dir, Period period, long firstAt, long now, TimeZone tz, boolean ta) {
        String label = period.label(ta);
        boolean credit = dir == Parsed.Dir.CREDIT;
        List<Parsed> mine = new ArrayList<>();
        int cards = 0;
        double cardTotal = 0;
        int unknown = 0;
        double total = 0;
        for (Parsed p : msgs) {
            if (p.account != null && !p.account.holdsMoney()) {
                if (!credit && p.dir == Parsed.Dir.DEBIT && !p.unknownAmount) {
                    cards++;
                    cardTotal += p.amount;
                }
                continue;
            }
            if (p.dir != dir) continue;
            mine.add(p);
            if (p.unknownAmount) unknown++;
            else total += p.amount;
        }
        StringBuilder sb = new StringBuilder();
        if (mine.isEmpty()) {
            sb.append(credit ? t(ta, label + " எதுவும் வரவு வைக்கப்படவில்லை.", "Nothing was credited " + label + ".")
                    : t(ta, label + " எதுவும் கழிக்கப்படவில்லை.", "Nothing was debited " + label + "."));
        } else {
            sb.append(credit ? t(ta, label + " வரவு: " + mine.size() + " மெசேஜ், மொத்தம் " + rs(total, true) + ". ", label.substring(0, 1).toUpperCase(Locale.ROOT) + label.substring(1) + ", credited: "
                    + mine.size() + " message" + (mine.size() == 1 ? "" : "s") + ", " + rs(total, false) + " in all. ")
                    : t(ta, label + " செலவு (கணக்கிலிருந்து): " + mine.size() + " மெசேஜ், மொத்தம் " + rs(total, true) + ". ", label.substring(0, 1).toUpperCase(Locale.ROOT) + label.substring(1) + ", debited: "
                    + mine.size() + " message" + (mine.size() == 1 ? "" : "s") + ", " + rs(total, false) + " in all. "));
            int n = 0;
            for (Parsed p : mine) {
                if (n == 4) break;
                sb.append(oneMessage(p, book, ta, period.kind != Period.Kind.TODAY && period.kind != Period.Kind.YESTERDAY, now, tz)).append(n < Math.min(4, mine.size()) - 1 ? ". " : ". ");
                n++;
            }
            if (mine.size() > 4) sb.append(t(ta, "மேலும் " + (mine.size() - 4) + " உள்ளன.", "And " + (mine.size() - 4) + " more. "));
            if (unknown > 0) sb.append(t(ta, unknown + " அயல்நாட்டுப் பரிவர்த்தனைகளுக்கு ரூபாய் தொகை இல்லை, மொத்தத்தில் சேர்க்கவில்லை. ",
                    unknown + " foreign-currency payment" + (unknown == 1 ? " has" : "s have") + " no rupee amount and " + (unknown == 1 ? "is" : "are") + " not in the total. "));
        }
        if (!credit && cards > 0) {
            sb.append(t(ta, "கிரெடிட் கார்டு செலவுகள் தனி: " + cards + ", " + rs(cardTotal, true) + ". ", " Credit card spends are separate: " + cards + ", " + rs(cardTotal, false) + ". "));
        }
        sb.append(coverage(period, firstAt, now, tz, ta));
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    /** "I only have messages from 12 Aug" when the period starts before the first message the book has. */
    static String coverage(Period period, long firstAt, long now, TimeZone tz, boolean ta) {
        if (firstAt <= 0) return "";
        long from = period.range(now, tz)[0];
        if (period.kind == Period.Kind.ALL || from < firstAt - 86_400_000L) {
            return t(ta, " என்னிடம் " + dateWord(firstAt, now, tz, true) + " முதல் உள்ள மெசேஜ்கள் மட்டுமே உள்ளன.", " I only have messages from " + dateWord(firstAt, now, tz, false) + " onwards.");
        }
        return "";
    }

    // ------------------------------------------------------------------ totals, last, who paid

    public static String totals(LedgerBook.Totals all, List<String> perAccount, Period period, long firstAt, long now, TimeZone tz, boolean ta) {
        String label = period.label(ta);
        StringBuilder sb = new StringBuilder();
        if (all.credits == 0 && all.debits == 0 && all.cardSpends == 0) {
            sb.append(t(ta, label + " பணம் வந்ததாகவோ போனதாகவோ எந்த மெசேஜும் இல்லை.", "No money messages " + label + "."));
        } else {
            sb.append(t(ta, label + ": வரவு " + rs(all.credited, true) + " (" + all.credits + " மெசேஜ்", label.substring(0, 1).toUpperCase(Locale.ROOT) + label.substring(1) + ": credited " + rs(all.credited, false)
                    + " (" + all.credits + " message" + (all.credits == 1 ? "" : "s")));
            if (all.refundCount > 0) sb.append(t(ta, ", இதில் " + rs(all.refundTotal, true) + " திரும்பப் பெற்றது", ", including " + rs(all.refundTotal, false) + " in refunds"));
            sb.append(t(ta, "), செலவு " + rs(all.debited, true) + " (" + all.debits + " மெசேஜ்). ", "), debited " + rs(all.debited, false) + " (" + all.debits + " message" + (all.debits == 1 ? "" : "s") + "). "));
            double net = all.credited - all.debited;
            sb.append(net >= 0 ? t(ta, "நிகர வரவு " + rs(net, true) + ". ", "Net " + rs(net, false) + " more in than out. ")
                    : t(ta, "நிகர செலவு " + rs(-net, true) + ". ", "Net " + rs(-net, false) + " more out than in. "));
            if (all.cardSpends > 0 || all.cardSpent != 0) sb.append(t(ta, "கிரெடிட் கார்டுகளில் " + rs(Math.max(0, all.cardSpent), true) + " செலவு (தனியாக). ",
                    "Credit cards spent " + rs(Math.max(0, all.cardSpent), false) + " (separate). "));
            int n = 0;
            for (String s : perAccount) {
                if (n++ == 4) break;
                sb.append(s).append(' ');
            }
            if (all.unknownAmounts > 0) sb.append(t(ta, all.unknownAmounts + " அயல்நாட்டுப் பரிவர்த்தனைகள் மொத்தத்தில் இல்லை. ", all.unknownAmounts + " foreign-currency payment(s) are not in these totals. "));
        }
        sb.append(coverage(period, firstAt, now, tz, ta));
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    /** "HDFC account ending 1 2 3 4: 85,500 in, 6,000 out." */
    public static String accountTotals(Account a, String name, LedgerBook.Totals t, boolean ta) {
        return t(ta, say(a, name, true) + ": " + rs(t.credited, true) + " வரவு, " + rs(t.debited, true) + " செலவு.", say(a, name, false) + ": " + rs(t.credited, false) + " in, " + rs(t.debited, false) + " out.");
    }

    public static String last(LedgerBook book, List<Parsed> txns, int n, long now, TimeZone tz, boolean ta) {
        if (txns.isEmpty()) return t(ta, "பரிவர்த்தனை மெசேஜ்கள் எதுவும் இல்லை.", "I don't have any transaction messages yet.");
        StringBuilder sb = new StringBuilder(t(ta, "கடைசி " + Math.min(n, txns.size()) + " பரிவர்த்தனைகள்: ", "Your last " + Math.min(n, txns.size()) + " transaction" + (Math.min(n, txns.size()) == 1 ? "" : "s") + ": "));
        int i = 0;
        for (Parsed p : txns) {
            if (i == n) break;
            i++;
            String line = oneMessage(p, book, ta, true, now, tz);
            if (p.account != null && !p.account.holdsMoney() && p.dir == Parsed.Dir.DEBIT) line += t(ta, " (கார்டு)", " (card)");
            sb.append(i).append(". ").append(line).append(". ");
        }
        return sb.toString().trim();
    }

    public static String payers(Map<String, Double> payers, Period period, long firstAt, long now, TimeZone tz, boolean ta) {
        String label = period.label(ta);
        if (payers.isEmpty()) return t(ta, label + " உங்களுக்கு யாரும் பணம் அனுப்பியதாக மெசேஜ் இல்லை.", "No message says anyone paid you " + label + ".") + coverage(period, firstAt, now, tz, ta);
        StringBuilder sb = new StringBuilder(t(ta, label + " உங்களுக்குப் பணம் வந்தவர்கள்: ", "Who paid you " + label + ": "));
        int n = 0;
        double other = 0;
        for (Map.Entry<String, Double> e : payers.entrySet()) {
            if (e.getKey().isEmpty()) {
                other += e.getValue();
                continue;
            }
            if (n++ == 5) continue;
            sb.append(e.getKey()).append(' ').append(rs(e.getValue(), ta)).append(". ");
        }
        if (n > 5) sb.append(t(ta, "மேலும் " + (n - 5) + " பேர். ", "And " + (n - 5) + " more. "));
        if (other > 0) sb.append(t(ta, "பெயர் இல்லாத வரவுகள் " + rs(other, true) + ". ", "Credits that don't name anyone: " + rs(other, false) + ". "));
        return (sb + coverage(period, firstAt, now, tz, ta)).replaceAll("\\s+", " ").trim();
    }

    public static String salary(Parsed s, Parsed biggest, Period period, boolean ta, long now, TimeZone tz) {
        String label = period.label(ta);
        if (s != null) {
            return t(ta, "ஆமாம், " + dateWord(s.at, now, tz, true) + " " + rs(s.amount, true) + " சம்பளமாக வந்துள்ளது" + (s.party.isEmpty() ? "" : ", " + s.party + " இடமிருந்து") + ".",
                    "Yes. " + rs(s.amount, false) + " came in as salary " + dateWord(s.at, now, tz, false) + (s.party.isEmpty() ? "" : " from " + s.party) + ".");
        }
        String no = t(ta, label + " 'சம்பளம்' என்று குறிப்பிட்ட வரவு மெசேஜ் எதுவும் இல்லை.", "No message " + label + " says salary.");
        if (biggest != null) {
            no += t(ta, " மிகப் பெரிய வரவு " + rs(biggest.amount, true) + (biggest.party.isEmpty() ? "" : ", " + biggest.party + " இடமிருந்து") + " (" + dateWord(biggest.at, now, tz, true) + "); அது சம்பளமா என்று மெசேஜ் சொல்லவில்லை.",
                    " The biggest credit was " + rs(biggest.amount, false) + (biggest.party.isEmpty() ? "" : " from " + biggest.party) + " " + dateWord(biggest.at, now, tz, false)
                            + ", but the message doesn't call it salary.");
        }
        return no;
    }

    // ------------------------------------------------------------------ kinds

    public static String kindCount(String kindEn, String kindTa, int n, Period period, boolean ta) {
        String label = period.label(ta);
        if (n == 0) return t(ta, label + " " + kindTa + " எதுவும் இல்லை.", "No " + kindEn + " " + label + ".");
        return t(ta, label + " " + n + " " + kindTa + " வந்துள்ளன. அவற்றைத் திறக்காதீர்கள்; \"பணப் புத்தகத்தைத் திற\" என்று சொல்லிப் பாருங்கள்.",
                n + " " + kindEn + (n == 1 ? "" : "s") + " " + label + ". Say open my money book to look at them.");
    }

    /** Counts per kind, then the important ones first. */
    public static String sorted(Map<Parsed.Kind, Integer> c, int credits, int debits, List<Parsed> bills, Period period, long now, TimeZone tz, boolean ta) {
        String label = period.label(ta);
        int tx = c.get(Parsed.Kind.TRANSACTION);
        int total = 0;
        for (int v : c.values()) total += v;
        if (total == 0) return t(ta, label + " மெசேஜ் எதுவும் இல்லை.", "No messages " + label + ".");
        StringBuilder sb = new StringBuilder();
        sb.append(t(ta, label + " " + total + " மெசேஜ்கள். ", total + " message" + (total == 1 ? "" : "s") + " " + label + ". "));
        List<String> parts = new ArrayList<>();
        if (tx > 0) parts.add(t(ta, tx + " பணப் பரிவர்த்தனை (" + credits + " வரவு, " + debits + " செலவு)", tx + " money (" + credits + " credited, " + debits + " debited)"));
        if (c.get(Parsed.Kind.BILL) > 0) parts.add(t(ta, c.get(Parsed.Kind.BILL) + " பில் அல்லது நினைவூட்டல்", c.get(Parsed.Kind.BILL) + " bill or due reminder" + (c.get(Parsed.Kind.BILL) == 1 ? "" : "s")));
        if (c.get(Parsed.Kind.BALANCE) > 0) parts.add(t(ta, c.get(Parsed.Kind.BALANCE) + " இருப்புத் தகவல்", c.get(Parsed.Kind.BALANCE) + " balance notice" + (c.get(Parsed.Kind.BALANCE) == 1 ? "" : "s")));
        if (c.get(Parsed.Kind.DELIVERY) > 0) parts.add(t(ta, c.get(Parsed.Kind.DELIVERY) + " டெலிவரி", c.get(Parsed.Kind.DELIVERY) + " deliver" + (c.get(Parsed.Kind.DELIVERY) == 1 ? "y" : "ies")));
        if (c.get(Parsed.Kind.PERSONAL) > 0) parts.add(t(ta, c.get(Parsed.Kind.PERSONAL) + " தனிப்பட்டவை", c.get(Parsed.Kind.PERSONAL) + " personal"));
        if (c.get(Parsed.Kind.OTP) > 0) parts.add(t(ta, c.get(Parsed.Kind.OTP) + " OTP", c.get(Parsed.Kind.OTP) + " OTP" + (c.get(Parsed.Kind.OTP) == 1 ? "" : "s")));
        if (c.get(Parsed.Kind.PROMOTION) > 0) parts.add(t(ta, c.get(Parsed.Kind.PROMOTION) + " விளம்பரம்", c.get(Parsed.Kind.PROMOTION) + " promotional"));
        if (c.get(Parsed.Kind.SPAM) > 0) parts.add(t(ta, c.get(Parsed.Kind.SPAM) + " ஸ்பேம்", c.get(Parsed.Kind.SPAM) + " spam"));
        if (c.get(Parsed.Kind.OTHER) > 0) parts.add(t(ta, c.get(Parsed.Kind.OTHER) + " மற்றவை", c.get(Parsed.Kind.OTHER) + " other"));
        sb.append(t(ta, "முக்கியமானவை முதலில்: ", "Important first: ")).append(String.join(", ", parts)).append(". ");
        int n = 0;
        for (Parsed b : bills) {
            if (n++ == 2) break;
            String what = b.note.isEmpty() || b.note.equals("bill") ? t(ta, "ஒரு பில்", "a bill") : b.note.replace("paid: ", "");
            if (b.note.startsWith("paid:")) continue;
            sb.append(t(ta, what + (b.amount > 0 ? " " + rs(b.amount, true) : "") + " பற்றி நினைவூட்டல் உள்ளது. ", "There is a reminder about " + what + (b.amount > 0 ? " for " + rs(b.amount, false) : "") + ". "));
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    // ------------------------------------------------------------------ after a message

    /** "1,200 rupees debited from HDFC account ending 1 2 3 4 at Amazon. Balance now about 23,400." {@code v} may be null. */
    public static String afterMessage(Parsed p, LedgerBook.AccountView v, String accountName, long now, TimeZone tz, boolean ta, boolean voice) {
        String who = p.account == null ? t(ta, "உங்கள் கணக்கு", "your account") : voice ? say(p.account, accountName, ta) : (accountName == null || accountName.isEmpty() ? p.account.label() : accountName);
        String amt = p.unknownAmount ? t(ta, "அயல்நாட்டுப் பணத்தில் ஒரு தொகை", "A foreign-currency amount") : rs(p.amount, ta);
        StringBuilder sb = new StringBuilder();
        if (p.dir == Parsed.Dir.CREDIT) {
            sb.append(t(ta, amt + " " + who + " இல் வரவு" + (p.party.isEmpty() ? "" : ", " + p.party + " இடமிருந்து") + ". ",
                    amt + " credited to " + who + (p.party.isEmpty() ? "" : " from " + p.party) + ". "));
        } else if (p.sub == Parsed.Sub.ATM) {
            sb.append(t(ta, amt + " " + who + " இலிருந்து ATM இல் எடுக்கப்பட்டது. ", amt + " withdrawn from " + who + " at an ATM. "));
        } else {
            sb.append(t(ta, amt + " " + who + " இலிருந்து போனது" + (p.party.isEmpty() ? "" : ", " + p.party + " இல்") + ". ",
                    amt + " debited from " + who + (p.party.isEmpty() ? "" : " at " + p.party) + ". "));
        }
        if (p.account != null && p.account.holdsMoney()) {
            if (p.hasBalance()) {
                sb.append(t(ta, "இருப்பு " + rs(p.balance, true) + ".", "Balance " + rs(p.balance, false) + "."));
            } else if (v != null && v.hasStatedBalance && v.estimateReliable) {
                sb.append(t(ta, "இருப்பு சுமார் " + rs(v.estimatedBalance, true) + " (மதிப்பீடு).", "Balance now about " + rs(v.estimatedBalance, false) + " (an estimate)."));
            }
        } else if (p.account != null && p.account.isCard() && !Double.isNaN(p.limit)) {
            sb.append(t(ta, "மீதமுள்ள கார்டு லிமிட் " + rs(p.limit, true) + ".", "Available card limit " + rs(p.limit, false) + "."));
        }
        return sb.toString().trim();
    }
}
