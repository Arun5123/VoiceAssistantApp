package com.example.voiceassistant.features.briefing;

import com.example.voiceassistant.features.MainThread;
import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.answers.AnswerEngine;
import com.example.voiceassistant.assist.CalendarHelper;
import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;

import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;

/**
 * "Brief me" / "what's my day like": greeting and date, weather, today's remaining calendar events,
 * reminders due today and contact birthdays, then an offer to read the headlines.
 */
public class BriefingFeature implements Feature {
    /** Speak whatever is ready by then rather than keep the user waiting on a slow weather source. */
    private static final long TIMEOUT_MS = 12_000;
    private static final long NEWS_TIMEOUT_MS = 20_000;
    private static final MainThread MAIN = MainThread.get();

    @Override
    public String id() {
        return "briefing";
    }

    @Override
    public boolean matches(String command) {
        return BriefingCommands.isBriefing(command);
    }

    @Override
    public void handle(Conversation c, String command) {
        new Run(c).start();
    }

    /** Local facts gathered off the main thread. */
    private static final class Local {
        String events;
        String reminders;
        String celebrations;
        /** Dividends due soon on the user's watchlist or holdings; null when there are none. */
        String dividends;
        List<Contact> wishable = new ArrayList<>();
    }

    /** One briefing: waits for the local data and the weather (or the timeout), then speaks once. */
    private static final class Run {
        private final Conversation c;
        private final boolean tamil;
        private Local local;
        private String weather;
        private boolean weatherDone;
        private boolean spoken;

        Run(Conversation c) {
            this.c = c;
            this.tamil = c.tamil();
        }

        void start() {
            Context ctx = c.context();
            BirthdayFeature.EXECUTOR.execute(() -> {
                Local l;
                try {
                    l = gather(ctx, tamil);
                } catch (RuntimeException e) {
                    l = new Local();
                }
                final Local result = l;
                MAIN.post(() -> {
                    local = result;
                    maybeSpeak(false);
                });
            });
            fetchWeather(ctx, "what's the weather", true);
            MAIN.postDelayed(() -> maybeSpeak(true), TIMEOUT_MS);
        }

        /**
         * Weather where the phone is (or the home city). Without either, AnswerEngine asks "Which city?";
         * the briefing then uses Chennai, like the rain alerts do, and names the city in the answer.
         */
        private void fetchWeather(Context ctx, String question, boolean mayFallBack) {
            AnswerEngine engine = new AnswerEngine(ctx);
            engine.answer(question, tamil, new AnswerEngine.Callback() {
                @Override
                public void onAnswer(String answer, boolean inReplyLanguage) {
                    engine.shutdown();
                    if (!BriefingText.usableWeather(answer)) {
                        if (mayFallBack && !spoken) {
                            fetchWeather(ctx, "what's the weather in chennai", false);
                        } else {
                            weatherReady(null);
                        }
                    } else if (inReplyLanguage) {
                        weatherReady(answer);
                    } else {
                        LanguageTools.translate(answer, true, (text, ok) -> MAIN.post(() -> weatherReady(text)));
                    }
                }

                @Override
                public void onOffline() {
                    engine.shutdown();
                    weatherReady(null);
                }
            });
        }

        private void weatherReady(String text) {
            weather = text;
            weatherDone = true;
            maybeSpeak(false);
        }

        private void maybeSpeak(boolean timedOut) {
            if (spoken) return;
            if (!timedOut && (local == null || !weatherDone)) return;
            spoken = true;
            Local l = local != null ? local : new Local();
            List<String> sections = new ArrayList<>();
            LocalDateTime now = LocalDateTime.now();
            sections.add(BriefingText.greeting(now.getHour(), tamil) + " " + BriefingText.datePhrase(now.toLocalDate(), tamil));
            // fit() drops a section that would overrun ~45 s of speech but keeps later, shorter ones.
            sections.add(weatherDone ? weather : null);
            sections.add(l.events);
            sections.add(l.reminders);
            sections.add(l.celebrations);
            sections.add(l.dividends);
            String text = BriefingText.fit(sections, tamil ? BriefingText.MAX_WORDS_TA : BriefingText.MAX_WORDS_EN);
            List<Contact> wishable = l.wishable;
            c.ask(text + " " + BriefingText.headlinesQuestion(tamil), reply -> {
                if (c.isYes(reply)) {
                    readNews(wishable);
                    return true;
                }
                if (c.isNo(reply)) {
                    finish("", wishable);
                    return true;
                }
                return false;
            });
        }

        private void readNews(List<Contact> wishable) {
            AnswerEngine engine = new AnswerEngine(c.context());
            String failed = c.t("மன்னிக்கவும், இப்போது செய்திகளைப் பெற முடியவில்லை.", "Sorry, I couldn't get the headlines right now.");
            boolean[] done = {false};
            // Exactly one closing reply, whether the news arrives, fails or takes too long.
            java.util.function.Consumer<String> once = text -> {
                if (done[0]) return;
                done[0] = true;
                finish(text == null || text.trim().isEmpty() ? failed : text, wishable);
            };
            MAIN.postDelayed(() -> once.accept(failed), NEWS_TIMEOUT_MS);
            engine.answer("today's news", tamil, new AnswerEngine.Callback() {
                @Override
                public void onAnswer(String answer, boolean inReplyLanguage) {
                    engine.shutdown();
                    if (answer == null || inReplyLanguage) {
                        once.accept(answer);
                    } else {
                        LanguageTools.translate(answer, true, (text, ok) -> MAIN.post(() -> once.accept(text)));
                    }
                }

                @Override
                public void onOffline() {
                    engine.shutdown();
                    once.accept(c.t("இணைய இணைப்பு இல்லை, செய்திகளைப் பெற முடியவில்லை.", "I'm offline, so I can't get the headlines."));
                }
            });
        }

        /** Ends the briefing: offers a birthday wish when someone celebrates today, else signs off. */
        private void finish(String prefix, List<Contact> wishable) {
            if (!wishable.isEmpty()) {
                BirthdayFeature.offerWish(c, prefix, wishable, ContactDates.BIRTHDAY);
                return;
            }
            c.reply(prefix.isEmpty() ? c.t("சரி. இனிய நாளாக அமையட்டும்!", "Okay. Have a great day!") : prefix);
        }
    }

    // ------------------------------------------------------------------ local data (background)

    private static Local gather(Context ctx, boolean tamil) {
        Local l = new Local();
        long now = System.currentTimeMillis();
        LocalDate today = LocalDate.now();
        long endOfDay = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long startOfDay = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();

        if (CalendarHelper.hasPermission(ctx)) {
            List<BriefingText.Item> items = new ArrayList<>();
            for (CalendarHelper.Event e : CalendarHelper.events(ctx, startOfDay, endOfDay)) {
                if (e.title == null || e.title.trim().isEmpty()) continue;
                if (e.allDay) {
                    items.add(new BriefingText.Item(e.title.trim(), -1, 0));
                } else if (e.start >= now) {
                    int[] hm = hourMinute(e.start);
                    items.add(new BriefingText.Item(e.title.trim(), hm[0], hm[1]));
                }
            }
            l.events = items.isEmpty() ? BriefingText.calendarClear(tamil) : BriefingText.events(items, tamil, 3);
        }

        List<long[]> times = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        SharedPreferences prefs = ctx.getSharedPreferences("Reminders", Context.MODE_PRIVATE);
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            try {
                JSONObject obj = new JSONObject(String.valueOf(entry.getValue()));
                long at = obj.getLong("at");
                if (at < now || at >= endOfDay) continue;
                int i = 0;
                while (i < times.size() && times.get(i)[0] <= at) i++;
                times.add(i, new long[]{at});
                texts.add(i, obj.optString("text", "").trim());
            } catch (Exception ignored) {
                // Not one of ours / corrupt: the reminder scheduler cleans those up.
            }
        }
        List<BriefingText.Item> reminders = new ArrayList<>();
        for (int i = 0; i < times.size(); i++) {
            if (texts.get(i).isEmpty()) continue;
            int[] hm = hourMinute(times.get(i)[0]);
            reminders.add(new BriefingText.Item(texts.get(i), hm[0], hm[1]));
        }
        l.reminders = BriefingText.reminders(reminders, tamil, 3);

        List<ContactDates.Upcoming> todays = ContactDates.within(ContactEvents.load(ctx), today, 0, 0, -1);
        List<String> birthdays = new ArrayList<>();
        List<String> anniversaries = new ArrayList<>();
        for (ContactDates.Upcoming u : todays) {
            (u.entry.kind == ContactDates.ANNIVERSARY ? anniversaries : birthdays).add(u.entry.name);
        }
        l.celebrations = BriefingText.celebrations(birthdays, anniversaries, tamil);
        String dividends = com.example.voiceassistant.features.invest.DividendAlerts.briefingLine(ctx, tamil);
        l.dividends = dividends.isEmpty() ? null : dividends;
        l.wishable = BirthdayFeature.wishableToday(ctx, todays);
        return l;
    }

    private static int[] hourMinute(long millis) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(millis);
        return new int[]{cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)};
    }
}
