package com.example.voiceassistant.features.invest;

import com.example.voiceassistant.features.subscriptions.Dates;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * "Any investment ideas?": facts about the user's own shares and savings, never a recommendation.
 * Upcoming ex-dividend dates, the highest-yielding holding, shares near their 52-week low or high,
 * and schemes that pay more than the user's FD. Pure Java.
 */
public final class Ideas {
    private Ideas() {}

    /** A share this close to the bottom (or top) of its 52-week range counts as "near" it. */
    static final double NEAR = 0.08;
    static final int DIVIDEND_DAYS = 30;

    /**
     * @param followed   holdings first, then the watchlist
     * @param events     the market's dividend calendar; null when it couldn't be fetched
     * @param schemeFact the scheme-versus-FD sentence, or ""
     */
    public static List<String> facts(List<Stock> followed, List<Portfolio.Holding> holdings, Map<String, Quote> quotes,
                                     List<DividendEvent> events, String schemeFact, LocalDate today, boolean ta) {
        List<String> out = new ArrayList<>();
        if (events != null) {
            List<String> parts = new ArrayList<>();
            for (DividendEvent e : DividendEvent.forStocks(events, followed, today, today.plusDays(DIVIDEND_DAYS))) {
                if (parts.size() < 3) parts.add(InvestText.eventClause(InvestText.nameFor(e, followed), e, today, ta));
            }
            if (!parts.isEmpty()) {
                out.add((ta ? "வரவிருக்கும் டிவிடெண்ட்: " : "Dividends coming up: ") + String.join("; ", parts) + ".");
            }
        }
        // The highest trailing yield: among the holdings, else on the watchlist.
        List<Stock> pool = new ArrayList<>();
        for (Portfolio.Holding h : holdings) pool.add(h.stock);
        boolean held = !pool.isEmpty();
        if (!held) pool.addAll(followed);
        Stock top = null;
        double topYield = 0;
        for (Stock s : pool) {
            Quote q = quotes.get(s.symbol);
            if (q != null && q.yieldPct(today) > topYield) {
                topYield = q.yieldPct(today);
                top = s;
            }
        }
        if (top != null && pool.size() > 1 && topYield >= 0.1) {
            out.add(ta ? (held ? "உங்கள் பங்குகளில் " : "உங்கள் வாட்ச்லிஸ்டில் ") + "அதிக டிவிடெண்ட் ஈல்ட் " + top.name + ": கடந்த 12 மாதங்களில் சுமார் "
                    + InvestText.pct(topYield, true) + "."
                    : (held ? "Of your holdings, " : "On your watchlist, ") + top.name + " has the highest dividend yield: about "
                    + InvestText.pct(topYield, false) + " over the past 12 months.");
        }
        List<String> low = new ArrayList<>();
        List<String> high = new ArrayList<>();
        for (Stock s : followed) {
            Quote q = quotes.get(s.symbol);
            if (q == null || Double.isNaN(q.position())) continue;
            if (q.position() <= NEAR && low.size() < 3) {
                low.add(ta ? s.name + " (" + InvestText.price(q.price) + "; குறைந்தபட்சம் " + InvestText.price(q.low52) + ")"
                        : s.name + " at " + InvestText.price(q.price) + " against a low of " + InvestText.price(q.low52));
            } else if (q.position() >= 1 - NEAR && high.size() < 3) {
                high.add(ta ? s.name + " (" + InvestText.price(q.price) + "; உச்சம் " + InvestText.price(q.high52) + ")"
                        : s.name + " at " + InvestText.price(q.price) + " against a high of " + InvestText.price(q.high52));
            }
        }
        if (!low.isEmpty()) out.add((ta ? "52 வார குறைந்தபட்சத்திற்கு அருகில்: " : "Near their 52-week low: ") + InvestText.join(low, ta) + ".");
        if (!high.isEmpty()) out.add((ta ? "52 வார உச்சத்திற்கு அருகில்: " : "Near their 52-week high: ") + InvestText.join(high, ta) + ".");
        if (schemeFact != null && !schemeFact.isEmpty()) out.add(schemeFact);
        return out;
    }

    /** The whole answer. {@code disclaimer}: say "information, not advice" (once a day). */
    public static String speak(List<String> facts, boolean anyStocks, boolean knowsFd, boolean disclaimer, boolean ta) {
        StringBuilder sb = new StringBuilder();
        if (facts.isEmpty()) {
            sb.append(ta ? "இப்போது சொல்லக்கூடிய குறிப்பிடத்தக்க தகவல் எதுவும் இல்லை. " : "Nothing stands out in the facts I track right now. ");
        } else {
            sb.append(ta ? "நான் கவனித்த தகவல்கள்: " : "Here's what the facts show. ").append(String.join(" ", facts)).append(" ");
        }
        if (!anyStocks) {
            sb.append(ta ? "உங்கள் பங்குகளை வாட்ச்லிஸ்டில் சேர்த்தால் அவற்றின் டிவிடெண்ட், 52 வார நிலை ஆகியவற்றைச் சொல்வேன். "
                    : "Add shares to your watchlist, or tell me what you hold, and I'll watch their dividends and 52-week levels. ");
        }
        if (!knowsFd) {
            sb.append(ta ? "உங்கள் FD வட்டியைச் சொன்னால் ('என் FD 6.5 சதவீதம் தருகிறது') அதைவிட அதிகம் தரும் திட்டங்களைச் சொல்வேன். "
                    : "Tell me what your FD earns, like \"my FD gives 6.5 percent\", and I'll say which schemes pay more. ");
        }
        if (disclaimer) sb.append(InvestText.disclaimer(ta));
        return sb.toString().trim();
    }

    /** For the morning briefing and the notification: "ITC goes ex-dividend on Friday". */
    static String soonClause(String name, DividendEvent e, double quantity, LocalDate today, boolean ta) {
        String amount = e.amount > 0 ? (ta ? ", ஒரு பங்குக்கு ₹" : ", ₹") + InvestText.price(e.amount) + (ta ? "" : " a share") : "";
        String yours = quantity > 0 && e.amount > 0 ? (ta ? " (உங்களுக்கு சுமார் ₹" + InvestText.price(Math.round(quantity * e.amount)) + ")"
                : " (about ₹" + InvestText.price(Math.round(quantity * e.amount)) + " on your " + InvestText.quantity(quantity) + " shares)") : "";
        return ta ? name + " " + Dates.when(e.exDate, today, true).replace(" அன்று", "") + " எக்ஸ்-டிவிடெண்ட்" + amount + yours
                : name + " goes ex-dividend " + Dates.when(e.exDate, today, false) + amount + yours;
    }
}
