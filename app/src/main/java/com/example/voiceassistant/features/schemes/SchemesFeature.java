package com.example.voiceassistant.features.schemes;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.invest.InvestStore;
import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Interest schemes and fixed deposits, from a bundled table whose as-of date is always spoken:
 * <ul>
 *   <li>"Best interest scheme", "which scheme gives the highest interest", "small savings rates"</li>
 *   <li>"Best FD rates", "SBI FD rate", "post office FD rate"</li>
 *   <li>"PPF interest rate", "what does NSC pay", "Sukanya Samriddhi interest"</li>
 *   <li>"Where should I keep 1 lakh for 1 year", "best place to put 5 lakhs for 5 years"</li>
 *   <li>"How much will 1 lakh become in NSC", "maturity value of 50000 in PPF for 15 years"</li>
 *   <li>"My FD gives 6.5 percent" (remembered for the investment ideas),
 *       "update the PPF rate to 7.2 percent" (corrects the table)</li>
 * </ul>
 * Facts only: it compares rates and does the arithmetic, and says so once a day. No network.
 */
public class SchemesFeature implements Feature {
    @Override
    public String id() {
        return "schemes";
    }

    @Override
    public boolean matches(String command) {
        return SchemeIntent.parse(command) != null;
    }

    /** Before memory and money, which would take "my FD gives 6.5 percent" and "keep 1 lakh". */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        SchemeIntent i = SchemeIntent.parse(command);
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        boolean ta = c.tamil();
        LocalDate today = LocalDate.now();
        List<Schemes.Scheme> table = SchemeRates.table(ctx);
        boolean fd = i.text.matches(".*\\b(?:fds?|fixed deposits?|bank deposits?|term deposits?|time deposits?)\\b.*");
        List<Schemes.Scheme> named = Schemes.named(i.text, table, fd);
        switch (i.type) {
            case SET_MY_FD:
                if (Double.isNaN(i.percent) || i.percent <= 0 || i.percent > 20) {
                    c.reply(c.t("வட்டி விகிதம் சரியாகக் கேட்கவில்லை. 'என் FD 6.5 சதவீதம் தருகிறது' என்று சொல்லுங்கள்.",
                            "I didn't catch the rate. Say something like: my FD gives 6.5 percent."));
                    return;
                }
                SchemeRates.setMyFdRate(ctx, i.percent);
                String better = SchemeText.beatsFd(table, i.percent, today, ta);
                c.reply(c.t("சரி, உங்கள் FD வட்டி " + SchemeText.pct(i.percent, true) + " என்று நினைவில் வைத்தேன். ",
                        "Okay, I've noted that your FD earns " + SchemeText.pct(i.percent, false) + ". ") + better);
                return;
            case UPDATE_RATE: {
                List<Schemes.Scheme> which = new ArrayList<>(named);
                if (which.size() != 1) {
                    c.reply(c.t("எந்தத் திட்டம் என்று தெளிவாகச் சொல்லுங்கள்; உதாரணமாக 'PPF வட்டியை 7.2 சதவீதமாக மாற்று'.",
                            "Tell me exactly which one, for example: update the PPF rate to 7.2 percent."));
                    return;
                }
                Schemes.Scheme s = which.get(0);
                c.ask(c.t(s.name + " வட்டியை " + SchemeText.pct(s.rate, true) + " இலிருந்து " + SchemeText.pct(i.percent, true) + " ஆக மாற்றட்டுமா?",
                        "Change " + s.name + " from " + SchemeText.pct(s.rate, false) + " to " + SchemeText.pct(i.percent, false) + "?"), reply -> {
                    if (c.isYes(reply)) {
                        SchemeRates.correct(ctx, s.id, i.percent, LocalDate.now());
                        c.reply(c.t("சரி, மாற்றிவிட்டேன்.", "Done. I'll use " + SchemeText.pct(i.percent, false) + " for " + s.name + " from now on."));
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, மாற்றவில்லை.", "Okay, I've left it as it was."));
                        return true;
                    }
                    return false;
                });
                return;
            }
            case MATURITY: {
                Schemes.Scheme s = pick(named, i.days, table);
                if (s == null) {
                    c.reply(SchemeText.where(table, i.amount, i.days > 0 ? i.days : 365, i.days <= 0, today, ta));
                    return;
                }
                c.reply(SchemeText.maturity(s, i.amount, i.days, today, ta));
                return;
            }
            case WHERE: {
                String text = SchemeText.where(table, i.amount, i.days > 0 ? i.days : 365, i.days <= 0, today, ta);
                c.reply(InvestStore.disclaimerDue(ctx) ? text + " " + InvestText.disclaimer(ta) : text);
                return;
            }
            case RATE_OF:
                if (named.isEmpty()) {
                    c.reply(SchemeText.best(table, today, ta));
                    return;
                }
                boolean allBanks = true;
                for (Schemes.Scheme s : named) allBanks &= s.bank;
                c.reply(allBanks ? SchemeText.fdRates(table, named, today, ta) : SchemeText.rateOf(named, today, ta));
                return;
            case FD_RATES:
                c.reply(SchemeText.fdRates(table, new ArrayList<>(), today, ta));
                return;
            default:
                c.reply(SchemeText.best(table, today, ta));
        }
    }

    /** The named scheme whose term suits the time asked for (a bank has several). */
    private static Schemes.Scheme pick(List<Schemes.Scheme> named, int days, List<Schemes.Scheme> table) {
        if (named.isEmpty()) return null;
        if (days > 0) {
            for (Schemes.Scheme s : named) if (s.minDays <= days + 3 && days <= s.maxDays + 3) return s;
        }
        return named.get(0);
    }
}
