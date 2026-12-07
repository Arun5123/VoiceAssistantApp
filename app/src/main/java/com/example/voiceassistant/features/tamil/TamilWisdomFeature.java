package com.example.voiceassistant.features.tamil;

import com.example.voiceassistant.features.MainThread;
import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Thirukkural ("Thirukkural 100", "kural of the day", "a kural about friendship") and Tamil
 * proverbs ("tell me a Tamil proverb"). The kurals come from a bundled asset, so this works offline.
 */
public class TamilWisdomFeature implements Feature {
    private static final String TAG = "TamilWisdom";
    private static final MainThread MAIN = MainThread.get();
    private static final Random RANDOM = new Random();
    private static final long TRANSLATE_TIMEOUT_MS = 6000;

    private static volatile Kurals kurals;
    private static volatile int lastKural = 0;

    @Override
    public String id() {
        return "tamil-wisdom";
    }

    @Override
    public boolean matches(String command) {
        TamilCommands.Command c = TamilCommands.parse(command);
        return c != null && (c.type == TamilCommands.Type.KURAL || c.type == TamilCommands.Type.PROVERB);
    }

    @Override
    public void handle(Conversation c, String command) {
        TamilCommands.Command cmd = TamilCommands.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், அது புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        if (cmd.type == TamilCommands.Type.PROVERB) {
            proverb(c);
            return;
        }
        Context ctx = c.context().getApplicationContext();
        TamilTimesFeature.EXECUTOR.execute(() -> {
            Kurals k = load(ctx);
            MAIN.post(() -> {
                if (k == null) {
                    c.reply(c.t("மன்னிக்கவும், திருக்குறள் தொகுப்பைத் திறக்க முடியவில்லை.",
                            "Sorry, I couldn't open the Thirukkural collection."));
                    return;
                }
                kural(c, k, cmd);
            });
        });
    }

    /** The bundled Thirukkural, loaded once (null if the asset can't be read). Call off the main thread. */
    public static Kurals kurals(Context ctx) {
        return load(ctx);
    }

    private static Kurals load(Context ctx) {
        if (kurals != null) return kurals;
        try (InputStream in = ctx.getAssets().open(Kurals.ASSET)) {
            kurals = Kurals.parse(in);
        } catch (Exception e) {
            Log.e(TAG, "Couldn't load " + Kurals.ASSET, e);
        }
        return kurals;
    }

    private void kural(Conversation c, Kurals k, TamilCommands.Command cmd) {
        int n;
        switch (cmd.kuralMode) {
            case NUMBER:
                n = cmd.kuralNumber;
                if (n < 1 || n > Kurals.COUNT) {
                    c.reply(c.t("திருக்குறளில் 1 முதல் 1330 வரை குறள்கள் உள்ளன. எந்த எண் வேண்டும்?",
                            "There are 1330 kurals, numbered 1 to 1330. Which number would you like?"));
                    return;
                }
                break;
            case DAILY:
                n = Kurals.ofTheDay(LocalDate.now());
                break;
            case NEXT:
                n = lastKural > 0 ? lastKural % Kurals.COUNT + 1 : 1 + RANDOM.nextInt(Kurals.COUNT);
                break;
            case TOPIC:
                n = k.forTopic(cmd.topic, RANDOM);
                if (n < 0) {
                    c.reply(c.t("அந்தத் தலைப்பில் குறள் கிடைக்கவில்லை. நட்பு, அன்பு, கல்வி, பொறுமை போன்ற தலைப்புகளில் கேளுங்கள்.",
                            "I couldn't find a chapter on " + cmd.topic + ". Try topics like friendship, love, education or patience."));
                    return;
                }
                break;
            default:
                n = 1 + RANDOM.nextInt(Kurals.COUNT);
        }
        lastKural = n;
        speak(c, k, k.get(n));
    }

    /** Says the couplet, then asks before explaining it. */
    private void speak(Conversation c, Kurals k, Kurals.Kural kural) {
        Kurals.Chapter ch = k.chapterOf(kural.number);
        String tamilLines = (kural.line1 + " " + kural.line2).replaceAll("[.\\s]+$", "");
        String head = c.t("திருக்குறள் " + kural.number + (ch != null ? ", " + ch.tamil + " அதிகாரம்" : "") + ". ",
                "Thirukkural " + kural.number + (ch != null ? ", from the chapter " + ch.english : "") + ". ");
        c.ask(head + tamilLines + c.t(". பொருள் சொல்லட்டுமா?", ". Shall I tell you what it means?"), reply -> {
            if (c.isYes(reply) || reply.contains("meaning") || reply.contains("explain")) {
                meaning(c, kural.meaning);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    /** The bundled English meaning, or its on-phone Tamil translation (English if that is slow). */
    private void meaning(Conversation c, String english) {
        if (!c.tamil()) {
            c.reply("It means: " + english);
            return;
        }
        // The first use may wait on the language-pack download, so give up after a few seconds.
        AtomicBoolean done = new AtomicBoolean(false);
        Runnable fallback = () -> {
            if (done.compareAndSet(false, true)) c.reply("பொருள் ஆங்கிலத்தில்: " + english + ".");
        };
        c.progress("பொருளைத் தமிழில் சொல்கிறேன்...", null);
        MAIN.postDelayed(fallback, TRANSLATE_TIMEOUT_MS);
        LanguageTools.translate(english, true, (text, ok) -> MAIN.post(() -> {
            if (!ok) {
                fallback.run();
                return;
            }
            if (!done.compareAndSet(false, true)) return;
            MAIN.removeCallbacks(fallback);
            c.reply("பொருள்: " + text);
        }));
    }

    private void proverb(Conversation c) {
        TamilProverbs.Proverb p = TamilProverbs.random(RANDOM);
        c.ask(c.t("ஒரு பழமொழி: " + p.tamil + " பொருள் சொல்லட்டுமா?",
                p.tamil + " That's a Tamil proverb. Shall I tell you what it means?"), reply -> {
            if (c.isYes(reply) || reply.contains("meaning") || reply.contains("explain")) {
                c.reply(c.t("அதாவது, " + p.meaningTamil, "Literally: " + p.literal + " It means: " + p.meaning));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }
}
