package com.example.voiceassistant.features.photos;

import android.content.Context;

import com.example.voiceassistant.assist.ScreenGate;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "On this day", "show me my memories from this day", "what was I doing this day last year",
 * "on this day 2 years ago": photos from today's date in past years (shown in the photo grid) plus
 * diary entries and saved notes from the same date. "Stop the on this day mentions" / "turn on
 * on this day mentions" switch the gentle morning mention. ("Photos from this day last year" is a
 * plain photo search.) Needs the phone unlocked: it's private.
 */
public class OnThisDayFeature implements Feature {
    private static final String WHEN = "(?:on )?this (?:day|date)(?: (last year|(?:a|one|two|three|four|five|six|seven|eight|nine|ten|\\d{1,2}) years? ago))?"
            + "|(?:a|one|two|three|four|five|\\d{1,2}) years? ago today|today (?:last year|(?:a|one|two|three|four|five|\\d{1,2}) years? ago)";
    private static final Pattern ASK = Pattern.compile(
            "^(?:show me |tell me |give me |any |read me )?(?:my |the )?(?:memories |photos and notes |memory )?(?:from |of )?(?:" + WHEN + ")$"
                    + "|^(?:show me |any |what are )?(?:my )?memories (?:from |of |for )(?:" + WHEN + ")$"
                    + "|^what was i doing (?:" + WHEN + ")$");
    private static final Pattern TOGGLE = Pattern.compile(
            "^(?:please )?(stop|turn off|no more|disable|pause|start|turn on|enable|resume) (?:the |my )?(?:on this day|memories|memory)"
                    + " (?:mentions?|reminders?|alerts?|notifications?|in the morning)$");

    @Override
    public String id() {
        return "onthisday";
    }

    @Override
    public boolean matches(String command) {
        if (command.contains("history") || command.contains("famous") || command.contains("born")) return false;
        return ASK.matcher(command).matches() || TOGGLE.matcher(command).matches();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // before the knowledge answers ("this day" facts)
    }

    @Override
    public void handle(Conversation c, String command) {
        Matcher toggle = TOGGLE.matcher(command);
        if (toggle.matches()) {
            boolean on = toggle.group(1).matches("start|turn on|enable|resume");
            OnThisDayMorning.setOn(c.context(), on);
            c.reply(on ? c.t("சரி, பழைய வருடங்களில் இதே நாளின் புகைப்படங்கள் இருந்தால் காலையில் சொல்கிறேன்.",
                    "Okay, I'll mention it in the morning when there are photos from this day in past years.")
                    : c.t("சரி, காலையில் பழைய நினைவுகளைச் சொல்லமாட்டேன்.", "Okay, no more morning 'on this day' mentions."));
            return;
        }
        int years = PastDates.yearsAgo(command);
        int[] which = years > 0 ? new int[]{years} : OnThisDay.allYears();
        ScreenGate.whenUnlocked(c, c.t("உங்கள் நினைவுகள்", "your memories"), () -> show(c, which));
    }

    /** Looks up the years in the background, then speaks and opens the photos. */
    static void show(Conversation c, int[] years) {
        Context ctx = c.context().getApplicationContext();
        boolean photosOk = PhotoLibrary.hasPermission(ctx);
        c.progress(c.t("பழைய நினைவுகளைப் பார்க்கிறேன்...", "Looking back..."), null);
        new Thread(() -> {
            List<OnThisDay.Year> found = OnThisDay.gather(ctx, System.currentTimeMillis(), years, true);
            MainThread.get().post(() -> speak(c, found, photosOk));
        }, "on-this-day").start();
    }

    private static void speak(Conversation c, List<OnThisDay.Year> found, boolean photosOk) {
        String text = OnThisDay.summary(found, c.tamil(), true);
        long[] ids = OnThisDay.photoIds(found);
        if (!photosOk) {
            text += " " + c.t("புகைப்படங்களைப் பார்க்க அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்.",
                    "To include photos, tap Allow feature permissions in Settings.");
        }
        if (ids.length == 0) {
            c.reply(text);
            return;
        }
        boolean opened = PhotoGridActivity.open(c.context(), ids, c.t("இதே நாளில்", "On this day"));
        c.launchAndEnd(opened, text + " " + c.t("இதோ புகைப்படங்கள்.", "Here are the photos."));
    }
}
