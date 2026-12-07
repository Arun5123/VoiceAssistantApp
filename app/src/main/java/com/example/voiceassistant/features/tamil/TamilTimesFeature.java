package com.example.voiceassistant.features.tamil;

import com.example.voiceassistant.features.MainThread;
import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sunrise/sunset, Rahu kalam, Yamagandam, Kuligai, Abhijit muhurtham, the Tamil calendar date and
 * Tamil Nadu public holidays. Runs before the built-ins because "what time is sunset" would
 * otherwise be answered with the clock and "what is the tamil date today" with the English date.
 */
public class TamilTimesFeature implements Feature {
    private static final String TAG = "TamilTimes";
    static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final MainThread MAIN = MainThread.get();

    @Override
    public String id() {
        return "tamil-times";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    /** "What is the meaning of X", "define X", "translate X to Tamil": word questions for the dictionary. */
    static final java.util.regex.Pattern WORD_QUESTION = java.util.regex.Pattern.compile(
            "\\b(?:meaning|define|definition|spell|spelling|synonyms?|antonyms?|translate|pronounce|pronunciation)\\b");

    @Override
    public boolean matches(String command) {
        if (WORD_QUESTION.matcher(command).find()) return false;
        TamilCommands.Command c = TamilCommands.parse(command);
        return c != null && (c.type == TamilCommands.Type.SUN || c.type == TamilCommands.Type.PERIOD
                || c.type == TamilCommands.Type.TAMIL_DATE || c.type == TamilCommands.Type.HOLIDAY);
    }

    @Override
    public void handle(Conversation c, String command) {
        TamilCommands.Command cmd = TamilCommands.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், அது புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        boolean tamil = c.tamil();
        if (cmd.type == TamilCommands.Type.HOLIDAY) {
            c.reply(holiday(cmd, tamil));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        EXECUTOR.execute(() -> {
            String text;
            try {
                TamilPlace place = TamilPlace.resolve(ctx, cmd.place);
                if (place == null) {
                    text = tamil ? cmd.place + " என்ற இடத்தைக் கண்டுபிடிக்க முடியவில்லை. இணைய இணைப்பைச் சரிபாருங்கள் அல்லது வேறு பெயரில் சொல்லுங்கள்."
                            : "Sorry, I couldn't find " + cmd.place + ". Please check the internet or try another name.";
                } else {
                    text = answer(cmd, place, tamil);
                    // Rahu kalam and sunrise shift with the town; say when we fell back to Chennai.
                    if (place == TamilPlace.CHENNAI && cmd.type != TamilCommands.Type.TAMIL_DATE) {
                        text += tamil ? " இது சென்னை நேரப்படி; உங்கள் ஊருக்குக் கணக்கிட இருப்பிட அனுமதி கொடுங்கள் அல்லது Settings-இல் ஊரை அமைக்கவும்."
                                : " That's for Chennai; allow location or set your home city in Settings for your town.";
                    }
                }
            } catch (RuntimeException e) {
                Log.e(TAG, "Failed", e);
                text = tamil ? "மன்னிக்கவும், அதைக் கணக்கிட முடியவில்லை." : "Sorry, I couldn't work that out.";
            }
            String reply = text;
            MAIN.post(() -> c.reply(reply));
        });
    }

    static String answer(TamilCommands.Command cmd, TamilPlace place, boolean tamil) {
        ZonedDateTime now = ZonedDateTime.now(place.zone);
        LocalDate date = now.toLocalDate().plusDays(cmd.dayOffset);
        switch (cmd.type) {
            case SUN: {
                SolarCalc.SunTimes s = SolarCalc.sunTimes(date, place.lat, place.lon);
                return TamilText.sunReply(cmd.sun, s, cmd.dayOffset, date, place.name, place.zone, tamil);
            }
            case TAMIL_DATE: {
                TamilCalendar.TamilDate d = TamilCalendar.of(date, day -> sunsetOr6pm(day, place));
                return TamilText.tamilDateReply(d, cmd.dayOffset, date, cmd.monthOnly, tamil);
            }
            default:
                return period(cmd, place, now, date, tamil);
        }
    }

    private static String period(TamilCommands.Command cmd, TamilPlace place, ZonedDateTime now, LocalDate date,
                                 boolean tamil) {
        SolarCalc.SunTimes s = SolarCalc.sunTimes(date, place.lat, place.lon);
        if (s.sunrise == null || s.sunset == null) {
            return tamil ? "அந்த இடத்தில் சூரிய உதயம் இல்லாததால் கணக்கிட முடியாது."
                    : "The sun doesn't rise and set there that day, so these periods don't apply.";
        }
        long rise = s.sunrise, set = s.sunset;
        java.time.DayOfWeek dow = date.getDayOfWeek();
        if (cmd.period == TamilCommands.Period.ALL_BAD) {
            Panchang.Window r = Panchang.window(Panchang.Kind.RAHU, dow, rise, set);
            Panchang.Window y = Panchang.window(Panchang.Kind.YAMA, dow, rise, set);
            Panchang.Window k = Panchang.window(Panchang.Kind.KULIGAI, dow, rise, set);
            if (cmd.now) {
                return TamilText.goodTimeNowReply(Arrays.asList(r, y, k), null, now.toInstant().toEpochMilli(), set,
                        place.zone, tamil);
            }
            return TamilText.allBadReply(r, y, k, cmd.dayOffset, date, place.name, place.zone, tamil);
        }
        Panchang.Kind kind = kind(cmd.period);
        Panchang.Window w = Panchang.window(kind, dow, rise, set);
        if (cmd.now) {
            long t = now.toInstant().toEpochMilli();
            if (kind == Panchang.Kind.ABHIJIT) {
                List<Panchang.Window> bad = Arrays.asList(Panchang.window(Panchang.Kind.RAHU, dow, rise, set),
                        Panchang.window(Panchang.Kind.YAMA, dow, rise, set),
                        Panchang.window(Panchang.Kind.KULIGAI, dow, rise, set));
                return TamilText.goodTimeNowReply(bad, w, t, set, place.zone, tamil);
            }
            LocalDate tomorrow = date.plusDays(1);
            SolarCalc.SunTimes s2 = SolarCalc.sunTimes(tomorrow, place.lat, place.lon);
            Panchang.Window w2 = s2.sunrise == null || s2.sunset == null ? null
                    : Panchang.window(kind, tomorrow.getDayOfWeek(), s2.sunrise, s2.sunset);
            return TamilText.nowReply(kind, w, w2, t, place.zone, tamil);
        }
        return TamilText.periodReply(w, kind, cmd.dayOffset, date, place.name, place.zone, tamil);
    }

    private static Panchang.Kind kind(TamilCommands.Period p) {
        switch (p) {
            case RAHU: return Panchang.Kind.RAHU;
            case YAMA: return Panchang.Kind.YAMA;
            case KULIGAI: return Panchang.Kind.KULIGAI;
            default: return Panchang.Kind.ABHIJIT;
        }
    }

    /** Sunset for the Tamil calendar's sunset rule; 6 PM local if the sun doesn't set (far north). */
    private static long sunsetOr6pm(LocalDate day, TamilPlace place) {
        SolarCalc.SunTimes s = SolarCalc.sunTimes(day, place.lat, place.lon);
        if (s.sunset != null) return s.sunset;
        return day.atTime(18, 0).atZone(place.zone).toInstant().toEpochMilli();
    }

    private static String holiday(TamilCommands.Command cmd, boolean tamil) {
        LocalDate today = LocalDate.now();
        switch (cmd.holidayMode) {
            case NEXT: return TamilText.nextHolidayReply(today, tamil);
            case NAMED: return TamilText.namedHolidayReply(cmd.holidayName, today, tamil);
            case MONTH: return TamilText.monthHolidaysReply(cmd.year, cmd.month, tamil);
            case COUNT: return TamilText.countReply(cmd.year, tamil);
            default: {
                LocalDate d = today.plusDays(cmd.dayOffset);
                return TamilText.holidayOnDayReply(d, cmd.dayOffset, tamil);
            }
        }
    }
}
