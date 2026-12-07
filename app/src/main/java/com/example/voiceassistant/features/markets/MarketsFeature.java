package com.example.voiceassistant.features.markets;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.JarvisClock;

/**
 * Breakouts, the rupee, gold and silver, as information only. What the user can say:
 * <ul>
 *   <li>"today's breakouts", "breakout stocks in India", "US breakout stocks"</li>
 *   <li>"gold rate today in Dubai", "gold price in India", "22 carat gold rate", "silver price", "gold and silver rates"</li>
 *   <li>"how is the rupee today", "currency update", "rupee against the euro", "dollar rate today"</li>
 *   <li>"refresh the market data", "stop the market scans" / "start the market scans"</li>
 * </ul>
 * The answers come from the last background scan or refresh (see {@link MarketsClock}); a scan is run on the spot only when there
 * is nothing recent. Jarvis never trades: every breakout answer says it is for information only.
 */
public class MarketsFeature implements Feature {
    private static final MainThread MAIN = MainThread.get();

    @Override
    public String id() {
        return "markets";
    }

    @Override
    public boolean matches(String command) {
        return MarketsIntent.parse(command) != null;
    }

    /** Before the trader feature, which keeps only the international-price and USD/INR phrases. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    private interface Work {
        String run();
    }

    private static void async(Conversation c, String progress, Work work) {
        boolean ta = c.tamil();
        c.progress(progress, null);
        MarketsData.SCAN.execute(() -> {
            String text;
            try {
                text = work.run();
            } catch (RuntimeException e) {
                text = null;
            }
            String reply = text == null || text.isEmpty() ? MarketsText.offline(ta) : text;
            MAIN.post(() -> c.reply(reply));
        });
    }

    @Override
    public void handle(Conversation c, String command) {
        MarketsIntent i = MarketsIntent.parse(command);
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        boolean ta = c.tamil();
        switch (i.type) {
            case AUTO_ON:
            case AUTO_OFF: {
                boolean on = i.type == MarketsIntent.Type.AUTO_ON;
                MarketsStore.setAuto(ctx, on);
                MarketsClock.schedule(ctx);
                c.reply(on ? c.t("சரி, சந்தை ஸ்கேன்களை மீண்டும் தொடங்கிவிட்டேன். அவை தானாகவே பின்னணியில் நடக்கும்.",
                        "Done, the market scans are back on. They run by themselves in the background.")
                        : c.t("சரி, பின்னணி சந்தை ஸ்கேன்களை நிறுத்திவிட்டேன். நீங்கள் கேட்டால் மட்டும் பார்ப்பேன்.",
                        "Done, the background market scans are off. I'll only look when you ask."));
                return;
            }
            case REFRESH:
                async(c, c.t("சந்தையைப் புதுப்பிக்கிறேன், ஒன்றிரண்டு நிமிடம் ஆகும்...", "Refreshing the markets, this takes a minute or two..."), () -> refreshAll(ctx, ta));
                return;
            case BREAKOUTS:
                breakouts(c, ctx, i.word);
                return;
            case METALS:
                async(c, c.t("விலையைப் பார்க்கிறேன்...", "Checking the rates..."), () -> {
                    MarketsRunner.refreshRates(ctx, false);
                    return MarketsText.metals(MarketsStore.latest(ctx), i.word.isEmpty() ? null : i.word, i.region.isEmpty() ? null : i.region, ta);
                });
                return;
            case FX_ALL:
            case FX_ONE:
                async(c, c.t("பார்க்கிறேன்...", "Checking the rupee..."), () -> {
                    MarketsRunner.refreshRates(ctx, false);
                    MarketsSnapshot s = MarketsStore.latest(ctx);
                    return i.type == MarketsIntent.Type.FX_ONE ? MarketsText.currency(s, i.word, ta) : MarketsText.currencies(s, ta);
                });
                return;
            default:
                c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
        }
    }

    private static void breakouts(Conversation c, Context ctx, String which) {
        boolean ta = c.tamil();
        boolean wantIn = !which.equals("US"), wantUs = !which.equals("IN");
        MarketsSnapshot s = MarketsStore.latest(ctx);
        boolean needIn = wantIn && (s.indiaAsOf <= 0 || s.indiaStale), needUs = wantUs && (s.usAsOf <= 0 || s.usStale);
        if (!needIn && !needUs) {
            c.reply(compose(s, wantIn, wantUs, ta));
            return;
        }
        if (MarketsRunner.scanning()) {
            c.reply(c.t("ஏற்கனவே ஸ்கேன் நடந்துகொண்டிருக்கிறது. சிறிது நேரம் கழித்துக் கேளுங்கள்.", "A scan is already running. Ask me again in a minute."));
            return;
        }
        async(c, c.t("பங்குகளை ஸ்கேன் செய்கிறேன், ஒன்றிரண்டு நிமிடம் ஆகும்...", "Scanning the stocks, this takes a minute or two..."), () -> {
            if (needIn) MarketsRunner.scan(ctx, "IN");
            if (needUs) MarketsRunner.scan(ctx, "US");
            MarketsSnapshot now = MarketsStore.latest(ctx);
            return compose(now, wantIn, wantUs, ta);
        });
    }

    private static String compose(MarketsSnapshot s, boolean wantIn, boolean wantUs, boolean ta) {
        long now = JarvisClock.millis();
        int speak = wantIn && wantUs ? 3 : 5;
        String in = wantIn ? MarketsText.breakouts("IN", s, speak, now, ta) : null;
        String us = wantUs ? MarketsText.breakouts("US", s, speak, now, ta) : null;
        if (in == null && us == null) return null;
        if (in != null && us != null) {
            // one disclaimer is enough
            String note = MarketsText.notAdvice(ta);
            return (in.endsWith(note) ? in.substring(0, in.length() - note.length()).trim() : in) + " " + us;
        }
        return in != null ? in : us;
    }

    private static String refreshAll(Context ctx, boolean ta) {
        boolean rates = MarketsRunner.refreshRates(ctx, true);
        boolean in = MarketsRunner.scan(ctx, "IN");
        boolean us = MarketsRunner.scan(ctx, "US");
        MarketsSnapshot s = MarketsStore.latest(ctx);
        if (!rates && !in && !us) return MarketsText.offline(ta);
        String brief = MarketsText.brief(s, ta);
        return (ta ? "புதுப்பித்துவிட்டேன். " : "Updated. ") + brief + ". " + MarketsText.notAdvice(ta);
    }
}
