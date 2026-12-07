package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.money.Rupees;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The trader's calculators: position size, risk-reward, charges on a trade, SIP, lump sum, CAGR,
 * EMI, FD against a debt fund, and tax on share gains. Pure Java.
 *
 * <p>Rates and rules, with where they stand (checked on 13 November 2026 against news reports and
 * broker charge pages, not against the Finance Act or exchange circulars themselves):
 * <ul>
 *   <li>Tax on listed shares and equity funds: short-term (held up to 12 months) 20 percent;
 *       long-term 12.5 percent on gains above 1.25 lakh rupees a year; 4 percent cess on the tax.
 *       In force since 23 July 2024 and unchanged by the 2026 Budget.</li>
 *   <li>STT: delivery 0.1 percent on both sides; intraday 0.025 percent on the sale; futures 0.05
 *       percent and options 0.15 percent of premium on the sale (the last two from 1 April 2026).</li>
 *   <li>NSE transaction charge (from 1 March 2026): shares 0.00307 percent, futures 0.00183 percent,
 *       options 0.03553 percent of premium. SEBI fee 10 rupees a crore. Stamp duty on the buy:
 *       delivery 0.015 percent, intraday and options 0.003 percent, futures 0.002 percent.
 *       GST 18 percent on brokerage, exchange charge and SEBI fee.</li>
 * </ul>
 */
public final class Calc {
    private Calc() {}

    /** Said with every charge and tax answer. */
    public static final String AS_OF = "November 2026";
    public static final String AS_OF_TA = "நவம்பர் 2026";

    public static final double STCG_PCT = 20, LTCG_PCT = 12.5, LTCG_EXEMPT = 125_000, CESS_PCT = 4;

    private static String rs(double v, boolean ta) {
        return Rupees.speak(Math.round(v), ta);
    }

    /** Rupees with paise when the amount is small. */
    private static String exact(double v, boolean ta) {
        return Math.abs(v) < 1000 ? InvestText.rupees(v, ta) : rs(v, ta);
    }

    private static String num(double v) {
        return v == Math.rint(v) ? Long.toString((long) v) : String.format(Locale.ROOT, "%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static String years(double y, boolean ta) {
        if (y < 1 || y * 12 != Math.rint(y * 12) || y != Math.rint(y)) {
            long m = Math.round(y * 12);
            if (m % 12 != 0) return m + (ta ? " மாதங்கள்" : m == 1 ? " month" : " months");
        }
        return num(y) + (ta ? " ஆண்டுகள்" : y == 1 ? " year" : " years");
    }

    // ------------------------------------------------------------------ position size and risk-reward

    /** Shares to buy so that a stop-out loses {@code riskPct} of {@code capital}; 0 when entry equals stop. */
    public static long positionSize(double capital, double riskPct, double entry, double stop) {
        double perShare = Math.abs(entry - stop);
        return perShare <= 0 ? 0 : (long) Math.floor(capital * riskPct / 100 / perShare + 1e-9);
    }

    public static String positionSizeText(double capital, double riskPct, double entry, double stop, boolean ta) {
        long qty = positionSize(capital, riskPct, entry, stop);
        double risk = capital * riskPct / 100, perShare = Math.abs(entry - stop);
        if (perShare <= 0) return ta ? "நுழைவு விலையும் ஸ்டாப் லாஸும் ஒன்றாக இருக்க முடியாது." : "The entry and the stop loss can't be the same price.";
        if (qty <= 0) {
            return ta ? rs(capital, true) + " மூலதனத்தில் " + num(riskPct) + " சதவீதம் ரிஸ்க் என்றால் " + exact(risk, true) + " மட்டுமே; ஒரு பங்கின் ரிஸ்க் "
                    + exact(perShare, true) + ", அதனால் ஒரு பங்கு கூட வாங்க முடியாது."
                    : "Risking " + num(riskPct) + " percent of " + rs(capital, false) + " is " + exact(risk, false) + ", but one share risks " + exact(perShare, false)
                    + ", so not even one share fits.";
        }
        double value = qty * entry;
        boolean over = value > capital;
        long affordable = (long) Math.floor(capital / entry);
        if (ta) {
            return rs(capital, true) + " மூலதனத்தில் " + num(riskPct) + " சதவீதம் ரிஸ்க், அதாவது " + exact(risk, true) + ". நுழைவு " + InvestText.price(entry)
                    + ", ஸ்டாப் " + InvestText.price(stop) + ": ஒரு பங்குக்கு ரிஸ்க் " + exact(perShare, true) + ". எனவே " + qty + " பங்குகள், மதிப்பு " + rs(value, true) + "."
                    + (over ? " இது உங்கள் மூலதனத்தை விட அதிகம்; கடன் இல்லாமல் " + affordable + " பங்குகள் மட்டுமே வாங்க முடியும்." : "");
        }
        return "Risking " + num(riskPct) + " percent of " + rs(capital, false) + " means " + exact(risk, false) + " at most. From " + InvestText.price(entry)
                + " to a stop at " + InvestText.price(stop) + " is " + exact(perShare, false) + " a share, so that's " + qty + (qty == 1 ? " share" : " shares")
                + ", worth " + rs(value, false) + (over ? ". That is more than your capital: without leverage you can buy " + affordable + ", which risks "
                + exact(affordable * perShare, false) + "." : ", " + InvestText.pct(value / capital * 100, false) + " of your capital.");
    }

    /** Reward for each rupee risked; NaN when entry equals stop. */
    public static double riskReward(double entry, double stop, double target) {
        return entry == stop ? Double.NaN : Math.abs(target - entry) / Math.abs(entry - stop);
    }

    public static String riskRewardText(double entry, double stop, double target, boolean ta) {
        double rr = riskReward(entry, stop, target);
        boolean wrongSide = (target - entry) * (entry - stop) <= 0;
        if (Double.isNaN(rr) || wrongSide) {
            return ta ? "ஸ்டாப் லாஸும் டார்கெட்டும் நுழைவு விலையின் எதிரெதிர் பக்கங்களில் இருக்க வேண்டும்."
                    : "The stop loss and the target have to be on opposite sides of the entry price.";
        }
        double breakEven = 100 / (1 + rr);
        String ratio = num(Math.round(rr * 10) / 10.0);
        return ta ? "ரிஸ்க் ஒரு பங்குக்கு " + exact(Math.abs(entry - stop), true) + ", ரிவார்டு " + exact(Math.abs(target - entry), true) + ": ரிஸ்க்-ரிவார்டு 1 க்கு " + ratio
                + ". நஷ்டம் இல்லாமல் இருக்க " + InvestText.pct(breakEven, true) + " வர்த்தகங்களில் வெற்றி தேவை."
                : "You risk " + exact(Math.abs(entry - stop), false) + " a share to make " + exact(Math.abs(target - entry), false) + ": a risk-reward of 1 to " + ratio
                + ". At that ratio you break even by winning " + InvestText.pct(breakEven, false) + " of such trades, before charges.";
    }

    // ------------------------------------------------------------------ charges

    public enum Segment { DELIVERY, INTRADAY, FUTURES, OPTIONS }

    /** What the broker takes per order: a flat fee, or a percentage, or (both NaN) the usual discount-broker plan. */
    public static final class Brokerage {
        public final double flat, pct;

        public Brokerage(double flat, double pct) {
            this.flat = flat;
            this.pct = pct;
        }

        public static final Brokerage TYPICAL = new Brokerage(Double.NaN, Double.NaN);

        public boolean typical() {
            return Double.isNaN(flat) && Double.isNaN(pct);
        }

        /** For one order of {@code value} rupees. Typical plan: free delivery, else 20 rupees or 0.03 percent, whichever is less (options: 20 flat). */
        double of(Segment seg, double value) {
            if (!Double.isNaN(flat)) return flat;
            if (!Double.isNaN(pct)) return value * pct / 100;
            if (seg == Segment.DELIVERY) return 0;
            return seg == Segment.OPTIONS ? 20 : Math.min(20, value * 0.0003);
        }
    }

    public static final class Charges {
        public double turnover, brokerage, stt, exchange, sebi, stamp, gst, dp, total, gross, net;
        /** The price move per share that only pays the charges. */
        public double breakEven;
    }

    /** Buying {@code qty} at {@code buy} and selling them at {@code sell} (for options: premium per unit). */
    public static Charges charges(Segment seg, double qty, double buy, double sell, Brokerage b) {
        Charges c = new Charges();
        double bv = qty * buy, sv = qty * sell;
        c.turnover = bv + sv;
        c.brokerage = b.of(seg, bv) + b.of(seg, sv);
        double sttRate, exRate, stampRate;
        switch (seg) {
            case DELIVERY:
                c.stt = c.turnover * 0.001;
                exRate = 0.0000307;
                stampRate = 0.00015;
                c.dp = 15.34;
                break;
            case INTRADAY:
                c.stt = sv * 0.00025;
                exRate = 0.0000307;
                stampRate = 0.00003;
                break;
            case FUTURES:
                c.stt = sv * 0.0005;
                exRate = 0.0000183;
                stampRate = 0.00002;
                break;
            default:
                c.stt = sv * 0.0015;
                exRate = 0.0003553;
                stampRate = 0.00003;
        }
        c.stt = Math.round(c.stt);
        c.exchange = c.turnover * exRate;
        c.sebi = c.turnover * 0.000001;
        c.stamp = bv * stampRate;
        c.gst = (c.brokerage + c.exchange + c.sebi) * 0.18;
        c.total = c.brokerage + c.stt + c.exchange + c.sebi + c.stamp + c.gst + c.dp;
        c.gross = sv - bv;
        c.net = c.gross - c.total;
        c.breakEven = qty > 0 ? c.total / qty : 0;
        return c;
    }

    private static String segment(Segment s, boolean ta) {
        switch (s) {
            case DELIVERY: return ta ? "டெலிவரி" : "delivery";
            case INTRADAY: return ta ? "இன்ட்ராடே" : "intraday";
            case FUTURES: return ta ? "ஃபியூச்சர்ஸ்" : "futures";
            default: return ta ? "ஆப்ஷன்ஸ்" : "options";
        }
    }

    public static String chargesText(Segment seg, double qty, double buy, double sell, Brokerage b, boolean ta) {
        Charges c = charges(seg, qty, buy, sell, b);
        List<String> parts = new ArrayList<>();
        parts.add((ta ? "STT " : "STT ") + exact(c.stt, ta));
        parts.add((ta ? "புரோக்கரேஜ் " : "brokerage ") + (c.brokerage == 0 ? (ta ? "இல்லை" : "nil") : exact(c.brokerage, ta)));
        parts.add((ta ? "எக்ஸ்சேஞ்ச் மற்றும் செபி கட்டணம் " : "exchange and SEBI fees ") + exact(c.exchange + c.sebi, ta));
        parts.add((ta ? "முத்திரை வரி " : "stamp duty ") + exact(c.stamp, ta));
        parts.add("GST " + exact(c.gst, ta));
        if (c.dp > 0) parts.add((ta ? "டீமேட் கட்டணம் சுமார் " : "the demat charge on selling, about ") + exact(c.dp, ta));
        String q = InvestText.quantity(qty);
        if (ta) {
            return q + " பங்குகளை " + InvestText.price(buy) + " க்கு வாங்கி " + InvestText.price(sell) + " க்கு விற்றால் (" + segment(seg, true) + "), கட்டணங்கள் சுமார் "
                    + exact(c.total, true) + ": " + String.join(", ", parts) + ". " + (c.gross >= 0 ? "லாபம் " : "நஷ்டம் ") + rs(Math.abs(c.gross), true) + ", கட்டணங்களுக்குப் பின் "
                    + (c.net >= 0 ? "லாபம் " : "நஷ்டம் ") + rs(Math.abs(c.net), true) + ". " + AS_OF_TA + " நிலவரப்படி, " + (b.typical() ? "குறைந்த கட்டண புரோக்கர் என்ற கணக்கில்; " : "")
                    + "உங்கள் புரோக்கரின் கான்ட்ராக்ட் நோட்டே இறுதியானது.";
        }
        return "Buying " + q + " at " + InvestText.price(buy) + " and selling at " + InvestText.price(sell) + ", " + segment(seg, false) + ": charges come to about "
                + exact(c.total, false) + ". That's " + InvestText.join(parts, false) + ". The trade makes " + (c.gross >= 0 ? "" : "a loss of ") + rs(Math.abs(c.gross), false)
                + " before charges and " + (c.net >= 0 ? "" : "a loss of ") + rs(Math.abs(c.net), false) + " after; you need a move of " + exact(c.breakEven, false)
                + " a share just to cover them. Rates as of " + AS_OF + (b.typical() ? ", assuming a discount broker" : ", with the brokerage you told me")
                + "; your contract note is the final word.";
    }

    // ------------------------------------------------------------------ growth

    /** A monthly SIP's value after {@code years} at {@code annualPct}, each instalment at the start of its month. */
    public static double sip(double monthly, double annualPct, double years) {
        long n = Math.round(years * 12);
        double i = annualPct / 100 / 12;
        return i == 0 ? monthly * n : monthly * (Math.pow(1 + i, n) - 1) / i * (1 + i);
    }

    public static String sipText(double monthly, double annualPct, double years, boolean ta) {
        double fv = sip(monthly, annualPct, years), put = monthly * Math.round(years * 12);
        return ta ? "மாதம் " + rs(monthly, true) + " வீதம் " + years(years, true) + ", ஆண்டுக்கு " + num(annualPct) + " சதவீதம் வளர்ச்சியில், சுமார் " + rs(fv, true)
                + " ஆகும். நீங்கள் செலுத்துவது " + rs(put, true) + "; வளர்ச்சி " + rs(fv - put, true) + ". வருமானம் உறுதியானது அல்ல; இது ஒரு கணக்கு மட்டுமே."
                : "A SIP of " + rs(monthly, false) + " a month for " + years(years, false) + " at " + num(annualPct) + " percent a year grows to about " + rs(fv, false)
                + ". You put in " + rs(put, false) + "; the growth is " + rs(fv - put, false) + ". That assumes the same return every year, which markets don't give.";
    }

    public static double lumpSum(double amount, double annualPct, double years) {
        return amount * Math.pow(1 + annualPct / 100, years);
    }

    public static String lumpSumText(double amount, double annualPct, double years, boolean ta) {
        double fv = lumpSum(amount, annualPct, years);
        return ta ? rs(amount, true) + " ஒரே தவணையாக " + years(years, true) + ", ஆண்டுக்கு " + num(annualPct) + " சதவீதத்தில், சுமார் " + rs(fv, true) + " ஆகும்; வளர்ச்சி "
                + rs(fv - amount, true) + "."
                : rs(amount, false) + " invested once, at " + num(annualPct) + " percent a year for " + years(years, false) + ", becomes about " + rs(fv, false)
                + ": a gain of " + rs(fv - amount, false) + ", if the return held steady.";
    }

    /** Yearly growth rate in percent that turns {@code start} into {@code end} over {@code years}. */
    public static double cagr(double start, double end, double years) {
        return start <= 0 || years <= 0 ? Double.NaN : (Math.pow(end / start, 1 / years) - 1) * 100;
    }

    public static String cagrText(double start, double end, double years, boolean ta) {
        double c = cagr(start, end, years);
        if (Double.isNaN(c)) return ta ? "தொடக்கத் தொகையும் ஆண்டுகளும் பூஜ்யத்தை விட அதிகமாக இருக்க வேண்டும்." : "I need a starting amount and a number of years above zero.";
        String rate = String.format(Locale.ROOT, "%.1f", Math.abs(c));
        return ta ? rs(start, true) + " " + years(years, true) + " இல் " + rs(end, true) + " ஆனால், ஆண்டு கூட்டு வளர்ச்சி (CAGR) " + (c < 0 ? "மைனஸ் " : "") + rate + " சதவீதம்."
                : "Going from " + rs(start, false) + " to " + rs(end, false) + " in " + years(years, false) + " is a CAGR of " + (c < 0 ? "minus " : "") + rate
                + " percent a year, " + (end >= start ? num(Math.round(end / start * 100) / 100.0) + " times your money." : "a loss overall.");
    }

    /** The monthly instalment on a loan. */
    public static double emi(double principal, double annualPct, double years) {
        long n = Math.round(years * 12);
        double i = annualPct / 100 / 12;
        if (n <= 0) return Double.NaN;
        if (i == 0) return principal / n;
        double f = Math.pow(1 + i, n);
        return principal * i * f / (f - 1);
    }

    public static String emiText(double principal, double annualPct, double years, boolean ta) {
        double e = emi(principal, annualPct, years);
        long n = Math.round(years * 12);
        if (Double.isNaN(e)) return ta ? "கடன் காலத்தைச் சொல்லுங்கள்." : "Tell me how long the loan runs.";
        double interest = e * n - principal;
        return ta ? rs(principal, true) + " கடனுக்கு " + num(annualPct) + " சதவீத வட்டியில் " + years(years, true) + ": மாத EMI சுமார் " + rs(e, true) + ". மொத்த வட்டி "
                + rs(interest, true) + "; மொத்தம் திருப்பிச் செலுத்துவது " + rs(e * n, true) + "."
                : "A loan of " + rs(principal, false) + " at " + num(annualPct) + " percent for " + years(years, false) + " has an EMI of about " + rs(e, false)
                + " a month. You pay " + rs(interest, false) + " in interest, " + rs(e * n, false) + " in all.";
    }

    // ------------------------------------------------------------------ FD against a debt fund

    /** An FD's value after tax: interest compounds quarterly and is taxed at the slab rate every year. */
    public static double fdAfterTax(double amount, double fdPct, double years, double slabPct) {
        double yearly = Math.pow(1 + fdPct / 400, 4) - 1;
        return amount * Math.pow(1 + yearly * (1 - slabPct / 100), years);
    }

    /** A debt fund's value after tax: it grows untaxed and the whole gain is taxed at the slab rate when sold. */
    public static double debtFundAfterTax(double amount, double fundPct, double years, double slabPct) {
        double gain = amount * Math.pow(1 + fundPct / 100, years) - amount;
        return amount + gain * (1 - slabPct / 100);
    }

    public static String fdVsDebtText(double amount, double years, double fdPct, double fundPct, double slabPct, boolean assumed, boolean ta) {
        double fd = fdAfterTax(amount, fdPct, years, slabPct), fund = debtFundAfterTax(amount, fundPct, years, slabPct);
        double diff = fund - fd;
        String as = assumed ? (ta ? " (நீங்கள் சொல்லாதவற்றுக்கு நான் எடுத்த அனுமானம்)" : " (where you gave no figure, that's my assumption)") : "";
        if (ta) {
            return rs(amount, true) + ", " + years(years, true) + ", " + num(slabPct) + " சதவீத வரி வரம்பு" + as + ". FD " + num(fdPct) + " சதவீதத்தில் வரிக்குப் பின் சுமார் "
                    + rs(fd, true) + "; டெட் ஃபண்ட் " + num(fundPct) + " சதவீதத்தில் சுமார் " + rs(fund, true) + ". வித்தியாசம் " + rs(Math.abs(diff), true)
                    + (diff >= 0 ? ", டெட் ஃபண்டுக்கு சாதகம்" : ", FD க்கு சாதகம்") + ". இரண்டுக்கும் உங்கள் வரி வரம்பு விகிதமே (" + AS_OF_TA
                    + " விதிப்படி); FD வட்டிக்கு ஆண்டுதோறும் வரி, ஃபண்டுக்கு விற்கும்போது மட்டும். ஃபண்ட் வருமானம் உறுதியானது அல்ல.";
        }
        return "For " + rs(amount, false) + " over " + years(years, false) + " in the " + num(slabPct) + " percent tax slab" + as + ": an FD at " + num(fdPct)
                + " percent leaves about " + rs(fd, false) + " after tax, and a debt fund returning " + num(fundPct) + " percent leaves about " + rs(fund, false)
                + ". That's " + rs(Math.abs(diff), false) + (diff >= 0 ? " more from the debt fund" : " more from the FD") + ". Both are taxed at your slab rate under the rules as of "
                + AS_OF + " (debt funds bought since April 2023); the FD's interest is taxed every year, the fund's gain only when you sell. An FD's rate is fixed; a fund's return is not.";
    }

    // ------------------------------------------------------------------ tax on share gains

    /** Tax with cess on a gain from listed shares or equity funds. {@code otherLongGains}: long-term gains already made this year. */
    public static double gainsTax(double gain, boolean longTerm, double otherLongGains) {
        if (gain <= 0) return 0;
        double taxable = longTerm ? Math.max(0, gain - Math.max(0, LTCG_EXEMPT - otherLongGains)) : gain;
        return taxable * (longTerm ? LTCG_PCT : STCG_PCT) / 100 * (1 + CESS_PCT / 100);
    }

    public static String gainsTaxText(double gain, boolean longTerm, boolean ta) {
        double tax = gainsTax(gain, longTerm, 0);
        String rule = ta ? " இது " + AS_OF_TA + " நிலவரப்படி பட்டியலிடப்பட்ட பங்குகள் மற்றும் ஈக்விட்டி ஃபண்டுகளுக்கான விதி; சர்சார்ஜ் சேர்க்கவில்லை. உறுதிப்படுத்த உங்கள் ஆடிட்டரிடம் கேளுங்கள்."
                : " That's the rule for listed shares and equity funds as of " + AS_OF + ", with the 4 percent cess and without surcharge. Intraday and F&O profits are business income, taxed at your slab rate instead.";
        if (longTerm) {
            double taxable = Math.max(0, gain - LTCG_EXEMPT);
            if (taxable <= 0) {
                return ta ? rs(gain, true) + " நீண்டகால லாபத்துக்கு வரி இல்லை: ஆண்டுக்கு " + rs(LTCG_EXEMPT, true) + " வரை விலக்கு (இந்த ஆண்டின் மற்ற நீண்டகால லாபங்களையும் சேர்த்து)." + rule
                        : "A long-term gain of " + rs(gain, false) + " carries no tax: the first " + rs(LTCG_EXEMPT, false)
                        + " of long-term gains in a financial year is exempt, counting your other long-term gains too." + rule;
            }
            return ta ? rs(gain, true) + " நீண்டகால லாபத்தில் " + rs(LTCG_EXEMPT, true) + " விலக்கு; மீதி " + rs(taxable, true) + " க்கு 12.5 சதவீதம், செஸ் சேர்த்து சுமார் " + rs(tax, true) + " வரி." + rule
                    : "On a long-term gain of " + rs(gain, false) + ", held over 12 months, the first " + rs(LTCG_EXEMPT, false) + " of the year is exempt and the remaining "
                    + rs(taxable, false) + " is taxed at 12.5 percent: about " + rs(tax, false) + " with cess." + rule;
        }
        return ta ? rs(gain, true) + " குறுகியகால லாபத்துக்கு 20 சதவீதம், செஸ் சேர்த்து சுமார் " + rs(tax, true) + " வரி." + rule
                : "A short-term gain of " + rs(gain, false) + ", on shares held 12 months or less, is taxed at 20 percent: about " + rs(tax, false) + " with cess." + rule;
    }
}
