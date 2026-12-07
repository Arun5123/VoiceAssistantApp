package com.example.voiceassistant.features.timetools;


import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Date maths and countdowns: "what day is 15 August 2027", "what's the date 45 days from today",
 * "how many days between 1 January and 26 January", "how old will I be in 2030 if I was born in
 * 1995", "how many days until Diwali". Runs before the built-in date command but only claims
 * commands that name a date, an occasion or an amount of days.
 */
public class DateMathFeature implements Feature {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final MainThread MAIN = MainThread.get();
    /** The holiday feed is fetched at most once per process. */
    private static volatile boolean feedLoaded;

    @Override
    public String id() {
        return "datemath";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return DateMath.parse(command, LocalDate.now()) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        LocalDate today = LocalDate.now();
        DateMath.Query q = DateMath.parse(command, today);
        if (q == null) {
            c.reply(c.t("மன்னிக்கவும், அந்தத் தேதி புரியவில்லை.", "Sorry, I didn't catch that date."));
            return;
        }
        Phrase p = DateMath.answer(q, today);
        if (p != null) {
            c.reply(c.t(p.tamil, p.english));
            return;
        }
        Occasions.Occasion o = q.occasion();
        if (o == null) {
            c.reply(c.t("மன்னிக்கவும், அந்தத் தேதியைக் கணக்கிட முடியவில்லை.",
                    "Sorry, I couldn't work that date out."));
            return;
        }
        if (feedLoaded || !Occasions.fetchable(o)) {
            sayUnknown(c, q, today);
            return;
        }
        // A festival year beyond the verified table: try the public holiday calendar once.
        IO.execute(() -> {
            try {
                String ics = Http.get(Occasions.ICS_URL);
                if (ics != null) {
                    Occasions.addFromIcs(ics);
                    feedLoaded = true;
                }
            } catch (RuntimeException ignored) {
                // A malformed feed: fall through to "I don't know that date yet".
            }
            MAIN.post(() -> {
                Phrase again = DateMath.answer(q, LocalDate.now());
                if (again != null) {
                    c.reply(c.t(again.tamil, again.english));
                } else {
                    sayUnknown(c, q, today);
                }
            });
        });
    }

    private static void sayUnknown(Conversation c, DateMath.Query q, LocalDate today) {
        DateText.Found f = null;
        for (DateText.Found d : q.dates) if (d.kind == DateText.Kind.OCCASION) f = d;
        int year = f == null ? today.getYear() : DateText.unresolvedYear(f, today, q.kind != DateMath.Kind.SINCE);
        Phrase p = DateMath.unknownOccasion(q.occasion(), year);
        c.reply(c.t(p.tamil, p.english));
    }
}
