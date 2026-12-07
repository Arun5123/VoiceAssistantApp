package com.example.voiceassistant.features.mailsweep;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.lockscreen.LockGate;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.ConversationState;

import java.util.ArrayList;
import java.util.List;

/**
 * "Check my email": Jarvis opens Gmail (every signed-in account it can switch to) and Outlook by itself through the accessibility
 * service, reads each inbox list, memorises the mail in the companion store, forgets what the owner has dealt with, comes back and
 * says a grouped summary, then offers to read them out three at a time.
 * <p>
 * Honest one-liners: accessibility off (offers the settings), phone locked (nothing is opened or said), an app that never came on
 * screen, an account that could not be switched to. Nothing leaves the phone.
 */
public class MailSweepFeature implements Feature {
    private static final String TAG = "MailSweepFeature";
    private static final String OWNER = "mailsweep";
    private static final int BATCH = 3;

    private static boolean sweeping;

    @Override
    public String id() {
        return "mailsweep";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "check my email" would otherwise reach the built-in email reader
    }

    @Override
    public boolean matches(String command) {
        return MailSweepCommand.matches(command);
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        try {
            if (LockGate.isLocked(ctx)) {
                c.reply(c.t("போன் லாக் ஆக இருக்கிறது. அன்லாக் செய்த பிறகு மெயில்களைப் பார்க்கிறேன்.",
                        "The phone is locked. Unlock it and I'll check your email."));
                return;
            }
            if (!AssistantAccessibilityService.isEnabled(ctx) || !AssistantAccessibilityService.isRunning()) {
                askForAccess(c, ctx);
                return;
            }
            Driver driver = new AndroidDriver(ctx);
            List<MailApp> apps = new ArrayList<>();
            for (MailApp a : MailApp.values()) if (driver.installed(a.pkg)) apps.add(a);
            if (apps.isEmpty()) {
                c.reply(c.t("ஜிமெயில் அல்லது அவுட்லுக் ஆப் இந்த போனில் இல்லை.", "Neither Gmail nor Outlook is installed on this phone."));
                return;
            }
            if (sweeping) {
                c.reply(c.t("ஏற்கனவே மெயில்களைப் பார்த்துக்கொண்டிருக்கிறேன்.", "I'm already going through your email."));
                return;
            }
            sweeping = true;
            c.progress(SweepSpeech.starting(apps, c.tamil()), null);
            new Sweeper(driver, MailCache.get(ctx)).run(apps, result -> {
                sweeping = false;
                finish(c, ctx, result);
            });
        } catch (RuntimeException e) {
            sweeping = false;
            Log.w(TAG, "Mail sweep failed", e);
            c.reply(c.t("மன்னிக்கவும், மெயில்களைப் பார்க்க முடியவில்லை.", "Sorry, I couldn't check your email."));
        }
    }

    private static void finish(Conversation c, Context ctx, SweepResult result) {
        if (LockGate.isLocked(ctx)) {
            // The phone locked while Jarvis was working: say nothing about the content.
            c.reply(c.t("மெயில்களைப் பார்த்தேன். போன் லாக் ஆக உள்ளது, அன்லாக் செய்த பிறகு கேளுங்கள்.",
                    "I've checked your email. The phone is locked, so ask me again once you unlock it."));
            return;
        }
        String summary = SweepSpeech.speak(result, c.tamil());
        List<MailRow> waiting = new ArrayList<>();
        for (SweepResult.AppResult a : result.apps) for (SweepResult.Account acc : a.accounts) waiting.addAll(acc.waiting);
        if (waiting.isEmpty()) {
            c.reply(summary.isEmpty() ? c.t("மெயில் எதுவும் இல்லை.", "There's no email waiting.") : summary);
            return;
        }
        String offer = c.t(" படிக்கட்டுமா?", " Shall I read them out?");
        c.ask(summary + offer, reply -> {
            if (c.isYes(reply)) {
                readBatch(c, ctx, waiting, 0);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        }, ConversationState.Spec.offer(OWNER));
    }

    private static void readBatch(Conversation c, Context ctx, List<MailRow> rows, int from) {
        if (LockGate.isLocked(ctx)) {
            c.reply(c.t("போன் லாக் ஆக இருக்கிறது. அன்லாக் செய்த பிறகு படிக்கிறேன்.", "The phone is locked. I'll read them once you unlock it."));
            return;
        }
        int end = Math.min(rows.size(), from + BATCH);
        StringBuilder b = new StringBuilder();
        List<MailRow> said = new ArrayList<>(rows.subList(from, end));
        for (MailRow r : said) b.append(SweepSpeech.item(r, c.tamil()));
        MailCache cache = MailCache.get(ctx);
        new Thread(() -> cache.markRead(said), "mailsweep-markread").start();
        if (end >= rows.size()) {
            c.reply(b + c.t("அவ்வளவுதான்.", "That's all."));
            return;
        }
        c.ask(b + c.t("இன்னும் படிக்கட்டுமா?", "Shall I read more?"), reply -> {
            if (c.isYes(reply)) {
                readBatch(c, ctx, rows, end);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        }, ConversationState.Spec.offer(OWNER));
    }

    private static void askForAccess(Conversation c, Context ctx) {
        c.ask(c.t("மெயில்களைப் பார்க்க ஜார்விஸின் அணுகல் சேவை தேவை, அது ஆஃப் ஆக உள்ளது. அமைப்புகளைத் திறக்கட்டுமா?",
                "To open Gmail and Outlook for you I need Jarvis's accessibility service, and it's off. Shall I open the settings?"), reply -> {
            if (c.isYes(reply)) {
                boolean opened;
                try {
                    ctx.startActivity(AssistantAccessibilityService.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    opened = true;
                } catch (RuntimeException e) {
                    opened = false;
                }
                c.launchAndEnd(opened, c.t("அங்கே ஜார்விஸை இயக்குங்கள், பிறகு மீண்டும் கேளுங்கள்.", "Turn on Jarvis there, then ask me again."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        }, ConversationState.Spec.yesNo(OWNER));
    }
}
