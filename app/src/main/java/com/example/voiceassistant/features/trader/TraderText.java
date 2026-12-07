package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.Stock;

import java.util.List;
import java.util.Locale;

/** The fixed sentences of the trader feature: prompts for missing numbers, alert and note confirmations. Pure Java. */
public final class TraderText {
    private TraderText() {}

    public static String usage(TraderIntent.Type t, boolean ta) {
        switch (t) {
            case LOG_TRADE:
                return ta ? "இப்படிச் சொல்லுங்கள்: 'டிரேட் பதிவு: 50 டாடா பவர் 410 க்கு வாங்கினேன், ஸ்டாப் லாஸ் 400, டார்கெட் 430'."
                        : "Say it like this: log trade, bought 50 Tata Power at 410, stop loss 400, target 430.";
            case POSITION_SIZE:
                return ta ? "இப்படிச் சொல்லுங்கள்: 'பொசிஷன் சைஸ், மூலதனம் 5 லட்சம், ரிஸ்க் 1 சதவீதம், என்ட்ரி 410, ஸ்டாப் லாஸ் 400'."
                        : "Give me four numbers, for example: position size, capital 5 lakh, risk 1 percent, entry 410, stop loss 400.";
            case RISK_REWARD:
                return ta ? "இப்படிச் சொல்லுங்கள்: 'ரிஸ்க் ரிவார்டு, என்ட்ரி 410, ஸ்டாப் லாஸ் 400, டார்கெட் 430'."
                        : "Give me three numbers, for example: risk reward, entry 410, stop loss 400, target 430.";
            case CHARGES:
                return ta ? "இப்படிச் சொல்லுங்கள்: 'இன்ட்ராடே 100 பங்குகள் 410 க்கு வாங்கி 415 க்கு விற்றால் புரோக்கரேஜ் எவ்வளவு'. டெலிவரி, ஃபியூச்சர்ஸ், ஆப்ஷன்ஸ் என்றும் சொல்லலாம்."
                        : "Say, for example: brokerage for intraday buying 100 shares at 410 and selling at 415. You can also say delivery, futures or options, and brokerage of 20 rupees flat.";
            case SIP:
                return ta ? "இப்படிச் சொல்லுங்கள்: 'மாதம் 5000 SIP, 12 சதவீதம், 10 ஆண்டுகள்'." : "Say, for example: SIP of 5000 a month at 12 percent for 10 years.";
            case LUMP_SUM:
                return ta ? "இப்படிச் சொல்லுங்கள்: '1 லட்சம் 12 சதவீதத்தில் 5 ஆண்டுகளில் எவ்வளவு ஆகும்'." : "Say, for example: what will 1 lakh become at 12 percent in 5 years.";
            case CAGR:
                return ta ? "இப்படிச் சொல்லுங்கள்: 'CAGR 1 லட்சம் 2 லட்சம் ஆனது 5 ஆண்டுகளில்'." : "Say, for example: CAGR if 1 lakh became 2 lakh in 5 years.";
            case EMI:
                return ta ? "இப்படிச் சொல்லுங்கள்: '10 லட்சம் கடன் 9 சதவீதம் 20 ஆண்டுகளுக்கு EMI எவ்வளவு'." : "Say, for example: EMI for a loan of 10 lakh at 9 percent for 20 years.";
            case TAX:
                return ta ? "இப்படிச் சொல்லுங்கள்: '2 லட்சம் குறுகியகால லாபத்துக்கு வரி எவ்வளவு'." : "Say, for example: tax on a 2 lakh long term gain, or a short term one.";
            case FD_VS_DEBT:
                return ta ? "இப்படிச் சொல்லுங்கள்: '5 லட்சம் 3 ஆண்டுகளுக்கு FD அல்லது டெட் ஃபண்ட்'." : "Say, for example: FD or debt fund for 5 lakh for 3 years.";
            default:
                return ta ? "புரியவில்லை." : "Sorry, I didn't get that.";
        }
    }

    public static String offline(boolean ta) {
        return InvestText.offline(ta);
    }

    /** After "tell me when Reliance crosses 3000". */
    public static String alertSet(PriceAlert a, Tick now, boolean marketOpen, boolean ta) {
        StringBuilder sb = new StringBuilder();
        sb.append(ta ? "சரி, " + a.describe(true) + " சொல்கிறேன். " : "Okay, I'll tell you about " + a.describe(false) + ". ");
        if (now != null && !a.stock.isIndex()) {
            sb.append(ta ? "இப்போது " + InvestText.rupees(now.price, true) + ". " : "It's at " + InvestText.rupees(now.price, false) + " now. ");
        } else if (now != null) {
            sb.append(ta ? "இப்போது " + InvestText.price(now.price) + ". " : "It's at " + InvestText.price(now.price) + " now. ");
        }
        sb.append(marketOpen ? (ta ? "சந்தை நேரத்தில் ஒவ்வொரு 10 நிமிடமும் பார்க்கிறேன்." : "I check every ten minutes while the market is open.")
                : (ta ? "சந்தை திறந்திருக்கும்போது மட்டும், அடுத்த வர்த்தக நாள் 9:20 முதல் பார்க்கிறேன்." : "I only check while the market is open, from 9:20 on the next trading day."));
        return sb.toString().trim();
    }

    /** "Reliance is already above 3,000." */
    public static String alreadyThere(PriceAlert a, Tick now, boolean ta) {
        boolean above = a.kind == PriceAlert.Kind.ABOVE;
        String price = a.stock.isIndex() ? InvestText.price(now.price) : InvestText.rupees(now.price, ta);
        return ta ? a.stock.name + " ஏற்கனவே " + price + " இல் உள்ளது, அதாவது " + (above ? "மேலே" : "கீழே") + " உள்ளது. 'தொடும்போது' என்று சொல்லுங்கள் அல்லது வேறு விலை சொல்லுங்கள்."
                : a.stock.name + " is already at " + price + ", " + (above ? "above" : "below") + " that. Say \"crosses\" instead, or give me another level.";
    }

    public static String alertDuplicate(PriceAlert a, boolean ta) {
        return ta ? "அந்த எச்சரிக்கை ஏற்கனவே உள்ளது: " + a.describe(true) + "." : "You already have that alert: " + a.describe(false) + ".";
    }

    public static String alertFull(boolean ta) {
        return ta ? "அதிகபட்சம் " + PriceAlert.MAX + " விலை எச்சரிக்கைகள் வைக்கலாம். சிலவற்றை நீக்கிவிட்டுச் சொல்லுங்கள்." : "I can keep " + PriceAlert.MAX + " price alerts. Delete a few and ask again.";
    }

    public static String alertsRemoved(List<PriceAlert> gone, boolean ta) {
        if (gone.isEmpty()) return ta ? "அந்தப் பங்குக்கு எச்சரிக்கை எதுவும் இல்லை." : "I don't have a price alert for that.";
        if (gone.size() == 1) return ta ? "நீக்கிவிட்டேன்: " + gone.get(0).describe(true) + "." : "Removed the alert for " + gone.get(0).describe(false) + ".";
        return ta ? gone.size() + " எச்சரிக்கைகளை நீக்கிவிட்டேன்." : "Removed " + gone.size() + " alerts for " + gone.get(0).stock.name + ".";
    }

    public static String briefsSet(boolean open, boolean close, boolean on, boolean ta) {
        String which = open && close ? (ta ? "காலை தொடக்க மற்றும் மாலை முடிவு குறிப்புகள்" : "opening and closing notes")
                : open ? (ta ? "தொடக்கக் குறிப்பு" : "opening note") : (ta ? "முடிவுக் குறிப்பு" : "closing note");
        String when = open && close ? "at 9:20 AM and 3:35 PM" : open ? "at 9:20 AM" : "at 3:35 PM";
        if (!on) return ta ? "சரி, " + which + " நிறுத்திவிட்டேன்." : "Okay, I've turned off the " + which + ".";
        return ta ? "சரி, வர்த்தக நாட்களில் மட்டும் " + (open ? "காலை 9:20 க்கு" : "") + (open && close ? " மற்றும் " : "") + (close ? "மாலை 3:35 க்கு" : "")
                + " சந்தைக் குறிப்பு சொல்கிறேன்: நிஃப்டி, சென்செக்ஸ், உங்கள் பங்குகள், பங்குப் பட்டியல். நிறுத்த 'சந்தைக் குறிப்பை நிறுத்து' என்று சொல்லுங்கள்."
                : "Okay, I'll give you the " + which + " " + when + " on trading days: the indices, your stocks and your portfolio. Say stop the market brief to turn it off.";
    }

    public static String tradeRejected(Journal.Trade t, boolean ta) {
        String side = t.isLong ? (ta ? "வாங்கும்" : "buy") : (ta ? "ஷார்ட்" : "short");
        return ta ? "இந்த " + side + " வர்த்தகத்தில் ஸ்டாப் லாஸ் அல்லது டார்கெட் தவறான பக்கத்தில் உள்ளது; எண்களைச் சரிபார்த்து மீண்டும் சொல்லுங்கள்."
                : "For a " + side + " trade, the stop loss or the target is on the wrong side of the entry. Check the numbers and say it again.";
    }

    public static String noOpenTrade(Stock s, boolean ta) {
        return ta ? s.name + " இல் திறந்த வர்த்தகம் எதுவும் ஜர்னலில் இல்லை. முதலில் 'டிரேட் பதிவு' என்று சொல்லுங்கள்."
                : "There's no open " + s.name + " trade in your journal. Log it first: log trade, bought 50 " + s.name + " at 410.";
    }

    public static String tagged(Journal.Trade t, String tag, boolean ta) {
        return ta ? t.stock.name + " வர்த்தகத்தில் '" + tag + "' என்று குறித்துவிட்டேன்." : "Tagged your " + t.stock.name + " trade as \"" + tag + "\".";
    }

    public static String noTrades(boolean ta) {
        return ta ? "ஜர்னலில் வர்த்தகம் எதுவும் இல்லை." : "Your trade journal is empty.";
    }

    public static String headlines(String name, List<String> items, boolean ta) {
        if (items.isEmpty()) return ta ? name + " பற்றி புதிய செய்தி எதுவும் கிடைக்கவில்லை." : "I found no fresh headlines about " + name + ".";
        String body = String.join("; ", items.size() > 3 ? items.subList(0, 3) : items);
        return (ta ? name + " பற்றிய சமீபத்திய தலைப்புச் செய்திகள் (ஆங்கிலத்தில்): " : "Latest on " + name + ": ") + body + ".";
    }

    /** Lower-case first letter helper for joining. */
    static String lower(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toLowerCase(Locale.ROOT) + s.substring(1);
    }
}
