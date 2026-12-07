package com.example.voiceassistant.assist;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.example.voiceassistant.features.tamil.Kurals;
import com.example.voiceassistant.features.tamil.TamilWisdomFeature;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.time.LocalDate;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * What Jarvis says when the mic is tapped. The first time each day: a greeting by name, "How
 * are you today?", then the day's Thirukkural with an offer to explain it. Later, the first
 * time each afternoon/evening: the greeting. Then an offer: unread notifications first,
 * otherwise news, weather or today's calendar.
 */
public final class GreetingFlow {
    private static final String PREFS = "Greetings";
    private static final long TRANSLATE_TIMEOUT_MS = 6000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Pattern MEANING = TextMatcher.keywords("meaning", "explain", "what does it mean", "tell me",
            "பொருள்", "அர்த்தம்", "விளக்கம்");

    public interface CommandRunner {
        /** Runs a command as if the user had said it. */
        void run(String command);
    }

    private GreetingFlow() {}

    /** "Good morning, Arun!" with the name from Settings (just "Good morning!" when none is set). */
    public static String timeGreeting(Conversation c) {
        String name = SmallTalk.name(c);
        String ta = name.isEmpty() ? "" : ", " + name;
        String en = name.isEmpty() ? "" : ", " + name;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour < 12) return c.t("காலை வணக்கம்" + ta + "!", "Good morning" + en + "!");
        if (hour < 17) return c.t("மதிய வணக்கம்" + ta + "!", "Good afternoon" + en + "!");
        return c.t("மாலை வணக்கம்" + ta + "!", "Good evening" + en + "!");
    }

    /** morning/afternoon/evening + date, so each period greets once. */
    private static String periodKey() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return dayKey() + "-" + (hour < 12 ? 0 : hour < 17 ? 1 : 2);
    }

    private static String dayKey() {
        Calendar now = Calendar.getInstance();
        return now.get(Calendar.YEAR) + "-" + now.get(Calendar.DAY_OF_YEAR);
    }

    /**
     * True once a day, when the app is opened and today's greeting (with the Thirukkural) hasn't
     * been given yet: the app then starts the conversation by itself.
     */
    public static boolean greetOnOpen(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String today = dayKey();
        if (today.equals(prefs.getString("last_day", "")) || today.equals(prefs.getString("last_auto_day", ""))) {
            return false;
        }
        prefs.edit().putString("last_auto_day", today).apply();
        return true;
    }

    public static void start(Conversation c, CommandRunner runner) {
        SharedPreferences prefs = c.context().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String period = periodKey();
        String today = dayKey();
        boolean firstToday = !today.equals(prefs.getString("last_day", ""));
        boolean firstThisPeriod = !period.equals(prefs.getString("last_period", ""));
        prefs.edit().putString("last_period", period).putString("last_day", today).apply();

        if (firstToday) {
            SmallTalk.askHowAreYou(c, timeGreeting(c), runner, () -> kuralOfTheDay(c, runner));
            return;
        }
        offer(c, runner, firstThisPeriod ? timeGreeting(c) + " " : "", firstThisPeriod);
    }

    /** "Here's today's Thirukkural: ... Shall I tell you what it means?" */
    private static void kuralOfTheDay(Conversation c, CommandRunner runner) {
        Context ctx = c.context().getApplicationContext();
        new Thread(() -> {
            Kurals k = TamilWisdomFeature.kurals(ctx);
            MAIN.post(() -> {
                Kurals.Kural kural = k == null ? null : k.get(Kurals.ofTheDay(LocalDate.now()));
                if (kural == null) {
                    // No Thirukkural collection: a proverb instead.
                    offer(c, runner, Proverbs.ofTheDay(c.tamil()) + " ", true);
                    return;
                }
                String lines = (kural.line1 + " " + kural.line2).replaceAll("[.\\s]+$", "");
                c.ask(c.t("இன்றைய திருக்குறள், குறள் " + kural.number + ": " + lines + ". பொருள் சொல்லட்டுமா?",
                        "Here's today's Thirukkural, number " + kural.number + ". " + lines + ". Shall I tell you what it means?"),
                        reply -> {
                            if (c.isYes(reply) || TextMatcher.contains(reply, MEANING)) {
                                meaning(c, kural.meaning, text -> offer(c, runner, text + " ", true));
                                return true;
                            }
                            if (c.isNo(reply)) {
                                offer(c, runner, c.t("சரி. ", "Okay. "), true);
                                return true;
                            }
                            return false;
                        });
            });
        }, "kural-of-the-day").start();
    }

    private interface TextReady {
        void ready(String text);
    }

    /** The bundled English meaning, or its on-phone Tamil translation (English if that is slow). */
    private static void meaning(Conversation c, String english, TextReady ready) {
        if (!c.tamil()) {
            ready.ready("It means: " + english);
            return;
        }
        AtomicBoolean done = new AtomicBoolean(false);
        Runnable fallback = () -> {
            if (done.compareAndSet(false, true)) ready.ready("பொருள் ஆங்கிலத்தில்: " + english);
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
            ready.ready("பொருள்: " + text);
        }));
    }

    /** Offers unread notifications, else (once a period) news, weather or the calendar. */
    private static void offer(Conversation c, CommandRunner runner, String lead, boolean suggest) {
        List<NotificationReaderService.Item> unread = NotificationReaderService.isEnabled(c.context())
                ? NotificationReaderService.unread() : java.util.Collections.emptyList();
        String offer;
        String command;
        if (!unread.isEmpty()) {
            offer = c.t(unread.size() + " புதிய அறிவிப்புகள் உள்ளன. சொல்லட்டுமா?",
                    "You have " + unread.size() + " new notification" + (unread.size() == 1 ? "" : "s") + ". Shall I go through them?");
            command = "read my notifications";
        } else if (suggest) {
            int pick = (int) (System.currentTimeMillis() / 1000 % 3);
            if (pick == 0) {
                offer = c.t("இன்றைய செய்திகளைச் சொல்லட்டுமா?", "Shall I tell you today's news?");
                command = "today's news";
            } else if (pick == 1) {
                offer = c.t("வானிலையைச் சொல்லட்டுமா?", "Shall I tell you the weather?");
                command = "what's the weather";
            } else {
                offer = c.t("இன்றைய நிகழ்வுகளைச் சொல்லட்டுமா?", "Shall I go through your calendar for today?");
                command = "what's on my calendar today";
            }
        } else {
            String name = SmallTalk.name(c);
            c.say(c.t("சொல்லுங்க" + (name.isEmpty() ? "" : ", " + name), "Yes" + (name.isEmpty() ? "" : ", " + name) + "?"),
                    true, null);
            return;
        }
        // "It means: ... a fault" runs straight into the offer without a full stop.
        if (!lead.isEmpty() && !lead.trim().matches("(?s).*[.!?।]$")) lead = lead.trim() + ". ";
        c.ask(lead + offer, reply -> {
            // "go through my WhatsApp messages" echoes "go through them" but is its own request.
            if (TextMatcher.wordCount(reply) > 3 && !c.isNo(reply)
                    && com.example.voiceassistant.features.FeatureRegistry.matchesAny(reply)) return false;
            if (c.isYes(reply)) {
                runner.run(command);
                return true;
            }
            if (c.isNo(reply)) {
                c.say(c.t("சரி, என்ன செய்யட்டும்?", "Alright. What can I do for you?"), true, null);
                return true;
            }
            return false; // they asked something else instead
        });
    }
}
