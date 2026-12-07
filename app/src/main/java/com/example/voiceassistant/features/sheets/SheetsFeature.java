package com.example.voiceassistant.features.sheets;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.lockscreen.LockGate;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Excel sheets of the owner's money and app hours. "Show my income and spends", "open my money sheet", "export my spends to Excel",
 * "share my money sheet", "show my app usage hours", "export my app usage to Excel", "how many hours did I use Instagram this week".
 * Money and app details are not shown or spoken on a locked phone. Files go to Downloads/Jarvis/ on the phone, nowhere else.
 */
public class SheetsFeature implements Feature {
    private static final String TAG = "SheetsFeature";

    @Override
    public String id() {
        return "sheets";
    }

    @Override
    public boolean matches(String command) {
        return SheetsIntent.parse(command) != null;
    }

    /** Ahead of the expense tracker, the money book and screen time, whose looser words would otherwise catch these sentences. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        SheetsIntent i = SheetsIntent.parse(command);
        Context ctx = c.context().getApplicationContext();
        boolean ta = c.tamil();
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        if (LockGate.isLocked(ctx)) {
            c.reply(SheetsText.locked(ta));
            return;
        }
        boolean usage = i.type == SheetsIntent.Type.USAGE_SHOW || i.type == SheetsIntent.Type.USAGE_EXPORT
                || i.type == SheetsIntent.Type.USAGE_SHARE || i.type == SheetsIntent.Type.USAGE_APP;
        if (usage && !UsageReader.hasAccess(ctx)) {
            try {
                ctx.startActivity(UsageReader.settingsIntent());
            } catch (RuntimeException e) {
                Log.w(TAG, "Couldn't open Usage access: " + e.getMessage());
            }
            c.reply(SheetsText.noUsageAccess(ta));
            return;
        }
        switch (i.type) {
            case MONEY_SHOW:
            case USAGE_SHOW:
                open(c, ctx, usage ? 1 : 0, i.period, ta);
                return;
            case MONEY_EXPORT:
            case USAGE_EXPORT:
                export(c, ctx, usage, false, ta);
                return;
            case MONEY_SHARE:
            case USAGE_SHARE:
                // Sharing sends the file out of the app: a fresh spoken yes first.
                com.example.voiceassistant.utils.Confirm.ask(c, "sheets", c.t("இந்த அட்டவணையைப் பகிரட்டுமா?",
                        "Shall I share your " + (usage ? "app usage" : "money") + " sheet? You pick who gets it."), true, permit -> {
                    if (!permit.use()) {
                        c.reply(com.example.voiceassistant.utils.ConversationState.noPermitLine().in(c.tamil()));
                        return;
                    }
                    export(c, ctx, usage, true, ta);
                }, new com.example.voiceassistant.utils.ConversationState.Line("சரி, பகிரவில்லை.", "Okay, not sharing."));
                return;
            default:
                appHours(c, ctx, i, ta);
        }
    }

    private static void open(Conversation c, Context ctx, int tab, SheetPeriod period, boolean ta) {
        try {
            ctx.startActivity(SheetsActivity.intent(ctx, tab, period));
            c.launchAndEnd(true, tab == 0 ? c.t("பண அட்டவணையைத் திறக்கிறேன்.", "Opening your money sheet.")
                    : c.t("செயலி நேர அட்டவணையைத் திறக்கிறேன்.", "Opening your app usage sheet."));
        } catch (RuntimeException e) {
            c.launchAndEnd(false, c.t("அந்தத் திரையைத் திறக்க முடியவில்லை.", "I couldn't open that screen."));
        }
    }

    private static void export(Conversation c, Context ctx, boolean usage, boolean share, boolean ta) {
        SheetsData.WORK.execute(() -> {
            String text;
            Intent chooser = null;
            try {
                SheetsFiles.Saved s = usage ? SheetsData.saveUsage(ctx) : SheetsData.saveMoney(ctx);
                if (s.ok) {
                    text = ta ? "சேமித்துவிட்டேன்: " + s.where + ". தினமும் புதுப்பிப்பேன்."
                            : "Saved to " + s.where + ". I'll refresh it every day.";
                    if (share) chooser = SheetsFiles.shareIntent(s, usage ? "App usage sheet" : "Money sheet");
                    if (share && chooser == null) text += ta ? " பகிர Android 10 அல்லது அதற்கு மேல் வேண்டும்." : " Sharing needs Android 10 or newer.";
                } else {
                    text = ta ? "கோப்பைச் சேமிக்க முடியவில்லை." : "I couldn't save the file.";
                }
            } catch (RuntimeException e) {
                text = ta ? "கோப்பைச் சேமிக்க முடியவில்லை." : "I couldn't save the file.";
            }
            final String say = text;
            final Intent send = chooser;
            MainThread.get().post(() -> {
                try {
                    if (send != null) ctx.startActivity(send);
                } catch (RuntimeException e) {
                    Log.w(TAG, "Couldn't open the share sheet: " + e.getMessage());
                }
                c.reply(say);
            });
        });
    }

    private static void appHours(Conversation c, Context ctx, SheetsIntent i, boolean ta) {
        SheetsData.WORK.execute(() -> {
            String text;
            try {
                UsageData data = UsageReader.refresh(ctx);
                String pkg = UsageMath.matchApp(i.app, data.labels);
                if (pkg == null) {
                    text = SheetsText.unknownApp(i.app, ta);
                } else {
                    LocalDate[] d = i.period.days(System.currentTimeMillis(), ZoneId.systemDefault());
                    UsageMath.Rollup r = UsageMath.rollup(data.days, d[0], d[1]);
                    Long ms = r.perApp.get(pkg);
                    text = SheetsText.appAnswer(data.label(pkg), ms == null ? 0 : ms, i.period, d[0], data.earliest(), ta);
                }
            } catch (RuntimeException e) {
                text = ta ? "இப்போது கணக்கிட முடியவில்லை." : "I couldn't work that out just now.";
            }
            final String say = text;
            MainThread.get().post(() -> c.reply(say));
        });
    }
}
