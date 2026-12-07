package com.example.voiceassistant.features.dayplan;

import android.content.Context;

import com.example.voiceassistant.answers.AnswerEngine;
import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.briefing.BriefingText;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The rest of the day, spoken: "plan the rest of my day", "plan tomorrow", "what's next on my schedule", "what should I do now",
 * "recap my day", "anything I forgot" (calendar, reminders, medicine, developer tasks, bills due). Plus three small everyday
 * helpers the app lacked: GST / discount / tip ("add 18 percent GST to 5000", "30 percent off 1200", "tip on 850"), price notes
 * ("note the price of rice 62 rupees a kilo", "what did I pay for rice last time") and trip fuel cost ("how much petrol for 120 km").
 * "Brief me" stays with the briefing feature; "plan my day" is answered here.
 */
public class DayPlanFeature implements Feature {
    private static final MainThread MAIN = MainThread.get();
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final long WEATHER_WAIT_MS = 6_000;

    @Override
    public String id() {
        return "dayplan";
    }

    @Override
    public boolean matches(String command) {
        return DayIntent.parse(command) != null || BillMath.parse(command) != null || PriceBook.parseSave(command) != null
                || PriceBook.parseAsk(command) != null || PriceBook.parseForget(command) != null || Fuel.parse(command) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        DayIntent.Type day = DayIntent.parse(command);
        if (day != null) {
            day(c, day);
            return;
        }
        BillMath.Ask math = BillMath.parse(command);
        if (math != null) {
            c.reply(BillMath.answer(math).get(c.tamil()));
            return;
        }
        PriceBook.Save save = PriceBook.parseSave(command);
        if (save != null) {
            Context ctx = c.context();
            List<PriceBook.Entry> before = DayStore.prices(ctx);
            DayStore.savePrices(ctx, PriceBook.add(before, save, LocalDate.now().toEpochDay()));
            c.reply(PriceBook.savedReply(save, before).get(c.tamil()));
            return;
        }
        String gone = PriceBook.parseForget(command);
        if (gone != null) {
            forgetPrices(c, gone);
            return;
        }
        String item = PriceBook.parseAsk(command);
        if (item != null) {
            c.reply(PriceBook.askReply(PriceBook.find(DayStore.prices(c.context()), item), item, LocalDate.now()).get(c.tamil()));
            return;
        }
        fuel(c, Fuel.parse(command));
    }

    private static void forgetPrices(Conversation c, String item) {
        Context ctx = c.context();
        List<PriceBook.Entry> all = DayStore.prices(ctx);
        if (PriceBook.ALL.equals(item)) {
            if (all.isEmpty()) {
                c.reply(c.t("நீங்கள் குறித்த விலைகள் எதுவும் இல்லை.", "You have no price notes saved."));
                return;
            }
            c.ask(c.t(all.size() + " விலை குறிப்புகளையும் அழித்துவிடட்டுமா?", "Shall I delete all " + all.size() + " price notes?"), reply -> {
                if (c.isYes(reply)) {
                    DayStore.savePrices(ctx, new java.util.ArrayList<>());
                    c.reply(c.t("சரி, எல்லா விலை குறிப்புகளையும் அழித்துவிட்டேன்.", "Done, all price notes are gone."));
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I'll keep them."));
                    return true;
                }
                return false;
            });
            return;
        }
        List<PriceBook.Entry> left = PriceBook.without(all, item);
        if (left.size() == all.size()) {
            c.reply(c.t(item + " விலை எதுவும் குறிக்கப்படவில்லை.", "I have no price saved for " + item + "."));
            return;
        }
        DayStore.savePrices(ctx, left);
        c.reply(c.t("சரி, " + item + " விலை குறிப்புகளை அழித்துவிட்டேன்.", "Okay, I've forgotten the price notes for " + item + "."));
    }

    private static void fuel(Conversation c, Fuel.Ask a) {
        Context ctx = c.context();
        switch (a.type) {
            case FORGET_MILEAGE:
                if (DayStore.mileage(ctx) <= 0) {
                    c.reply(c.t("மைலேஜ் எதுவும் குறிக்கப்படவில்லை.", "I have no mileage saved."));
                    return;
                }
                DayStore.clearMileage(ctx);
                c.reply(c.t("சரி, மைலேஜை அழித்துவிட்டேன்.", "Okay, I've forgotten your mileage."));
                return;
            case FORGET_PRICE:
                if (DayStore.fuelPrice(ctx) <= 0) {
                    c.reply(c.t("எரிபொருள் விலை எதுவும் குறிக்கப்படவில்லை.", "I have no fuel price saved."));
                    return;
                }
                DayStore.clearFuelPrice(ctx);
                c.reply(c.t("சரி, எரிபொருள் விலையை அழித்துவிட்டேன்.", "Okay, I've forgotten the fuel price."));
                return;
            case SET_MILEAGE:
                DayStore.setMileage(ctx, a.value);
                c.reply(c.t("சரி, உங்கள் வண்டி லிட்டருக்கு " + Bi.num(a.value) + " கி.மீ. தருகிறது என்று நினைவில் வைத்தேன்.",
                        "Okay, I'll remember that it gives " + Bi.num(a.value) + " km a litre."));
                return;
            case SET_PRICE:
                DayStore.setFuelPrice(ctx, a.value);
                c.reply(c.t("சரி, எரிபொருள் லிட்டர் " + Bi.rupees(a.value, true) + " என்று குறித்தேன்.",
                        "Okay, fuel at " + Bi.rupees(a.value, false) + " a litre."));
                return;
            default:
                double mileage = a.mileage > 0 ? a.mileage : DayStore.mileage(ctx);
                double price = a.price > 0 ? a.price : DayStore.fuelPrice(ctx);
                if (mileage <= 0) {
                    c.reply(c.t("முதலில் மைலேஜ் சொல்லுங்கள், உதாரணமாக \"என் பைக் லிட்டருக்கு 45 கிலோமீட்டர் தருகிறது\".",
                            "Tell me the mileage first, for example: my bike gives 45 km per litre."));
                    return;
                }
                if (price <= 0) {
                    c.reply(c.t("எரிபொருள் விலையைச் சொல்லுங்கள், உதாரணமாக \"பெட்ரோல் விலை 105\".",
                            "Tell me the fuel price first, for example: petrol price is 105."));
                    return;
                }
                c.reply(Fuel.cost(a.value, mileage, price).get(c.tamil()));
        }
    }

    // ------------------------------------------------------------------ the day

    private static void day(Conversation c, DayIntent.Type type) {
        Context ctx = c.context();
        boolean ta = c.tamil();
        c.progress(c.t("உங்கள் நாளைப் பார்க்கிறேன்...", "Looking at your day..."), null);
        boolean wantWeather = type == DayIntent.Type.PLAN_REST;
        final DayFacts[] facts = new DayFacts[1];
        final boolean[] weatherDone = {!wantWeather};
        final boolean[] spoken = {false};
        final String[] weather = new String[1];
        Runnable speak = () -> {
            if (spoken[0]) return;
            spoken[0] = true;
            DayFacts f = facts[0] != null ? facts[0] : new DayFacts();
            if (ta) f.weatherTa = weather[0];
            else f.weatherEn = weather[0];
            c.reply(render(type, f, ta));
        };
        Runnable check = () -> {
            if (facts[0] != null && weatherDone[0]) speak.run();
        };
        WORK.execute(() -> {
            DayFacts f;
            try {
                f = DayData.gather(ctx, System.currentTimeMillis());
            } catch (RuntimeException e) {
                f = new DayFacts();
            }
            DayFacts result = f;
            MAIN.post(() -> {
                facts[0] = result;
                check.run();
            });
        });
        if (wantWeather) {
            fetchWeather(ctx, ta, text -> {
                weather[0] = text;
                weatherDone[0] = true;
                check.run();
            });
            MAIN.postDelayed(() -> {
                weatherDone[0] = true;
                if (facts[0] != null) speak.run();
            }, WEATHER_WAIT_MS);
        }
        MAIN.postDelayed(() -> {
            if (facts[0] == null) speak.run();
        }, 15_000);
    }

    interface Done {
        void got(String weatherOrNull);
    }

    private static void fetchWeather(Context ctx, boolean ta, Done done) {
        AnswerEngine engine = new AnswerEngine(ctx);
        engine.answer("what's the weather", ta, new AnswerEngine.Callback() {
            @Override
            public void onAnswer(String answer, boolean inReplyLanguage) {
                engine.shutdown();
                if (!BriefingText.usableWeather(answer)) {
                    done.got(null);
                } else if (inReplyLanguage) {
                    done.got(answer);
                } else {
                    LanguageTools.translate(answer, true, (text, ok) -> MAIN.post(() -> done.got(ok ? text : null)));
                }
            }

            @Override
            public void onOffline() {
                engine.shutdown();
                done.got(null);
            }
        });
    }

    static String render(DayIntent.Type type, DayFacts f, boolean ta) {
        LocalDateTime now = LocalDateTime.now();
        int minute = now.getHour() * 60 + now.getMinute();
        switch (type) {
            case PLAN_TOMORROW: return DayText.plan(f, true, minute, ta);
            case NEXT: return DayText.next(f, minute, false, ta);
            case NOW: return DayText.next(f, minute, true, ta);
            case RECAP: return DayText.recap(f, minute, ta);
            case FORGOT: return DayText.forgot(f, minute, ta);
            default: return DayText.plan(f, false, minute, ta);
        }
    }
}
