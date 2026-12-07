package com.example.voiceassistant.features.device;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.media.AudioManager;
import android.util.Log;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs a parsed {@link DeviceCommand}; every path ends in exactly one spoken reply. */
final class DeviceActions {
    private DeviceActions() {}

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String IPIFY = "https://api.ipify.org?format=json";
    /** Lets the spoken reply finish (and the overlay fade) before the screen is captured. */
    private static final long SCREENSHOT_DELAY_MS = 1500;
    private static final long LOCK_DELAY_MS = 400;

    static void run(Conversation c, DeviceCommand cmd) {
        Context ctx = c.context();
        switch (cmd.kind) {
            case RINGER_SILENT: ringer(c, AudioManager.RINGER_MODE_SILENT); return;
            case RINGER_VIBRATE: ringer(c, AudioManager.RINGER_MODE_VIBRATE); return;
            case RINGER_NORMAL: ringer(c, AudioManager.RINGER_MODE_NORMAL); return;
            case RINGER_QUERY: c.reply(ringerStatus(c)); return;
            case DND_ON: dnd(c, true); return;
            case DND_OFF: dnd(c, false); return;
            case DND_QUERY:
                c.reply(DeviceControls.isDndOn(ctx) ? c.t("ஆம், தொந்தரவு செய்யாதே (Do Not Disturb) இயக்கத்தில் உள்ளது.", "Yes, Do Not Disturb is on.")
                        : c.t("இல்லை, தொந்தரவு செய்யாதே (Do Not Disturb) அணைக்கப்பட்டுள்ளது.", "No, Do Not Disturb is off."));
                return;
            case BRIGHT_QUERY: c.reply(brightnessStatus(c)); return;
            case BRIGHT_SET: case BRIGHT_UP: case BRIGHT_DOWN: case BRIGHT_MAX: case BRIGHT_MIN:
            case BRIGHT_AUTO_ON: case BRIGHT_AUTO_OFF:
                brightness(c, cmd);
                return;
            case SCREENSHOT: screenshot(c); return;
            case LOCK: lock(c); return;
            case HOME:
                global(c, AccessibilityService.GLOBAL_ACTION_HOME, c.t("முகப்புத் திரைக்குச் செல்கிறேன்.", "Going home."));
                return;
            case BACK:
                global(c, AccessibilityService.GLOBAL_ACTION_BACK, c.t("பின்னால் சென்றேன்.", "Done, went back."));
                return;
            case RECENTS:
                global(c, AccessibilityService.GLOBAL_ACTION_RECENTS, c.t("சமீபத்திய செயலிகள் இதோ.", "Here are your recent apps."));
                return;
            case NOTIFICATION_PANEL:
                global(c, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, c.t("அறிவிப்புப் பலகையைத் திறந்தேன்.", "Notification panel is open."));
                return;
            case QUICK_SETTINGS:
                global(c, AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, c.t("விரைவு அமைப்புகளைத் திறந்தேன்.", "Quick settings are open."));
                return;
            case POWER_MENU:
                global(c, AccessibilityService.GLOBAL_ACTION_POWER_DIALOG,
                        c.t("பவர் மெனுவைத் திறந்தேன். அணைக்க அல்லது மறுதொடக்கம் செய்ய நீங்களே தொடுங்கள்.",
                                "I've opened the power menu. Tap Power off or Restart yourself; I can't do that part."));
                return;
            case STORAGE: c.reply(PhoneStatus.storageText(c)); return;
            case RAM: c.reply(PhoneStatus.ramText(c)); return;
            case MEMORY: c.reply(PhoneStatus.ramText(c) + " " + PhoneStatus.storageText(c)); return;
            case PHONE_INFO: c.reply(PhoneStatus.phoneInfoText(c)); return;
            case ANDROID_VERSION: c.reply(PhoneStatus.androidText(c)); return;
            case BATTERY_HEALTH: c.reply(PhoneStatus.batteryHealthText(c)); return;
            case BATTERY_TEMP: c.reply(PhoneStatus.batteryTempText(c)); return;
            case INTERNET: c.reply(PhoneStatus.internetText(c)); return;
            case NETWORK_STATUS: c.reply(PhoneStatus.networkStatusText(c)); return;
            case WIFI_NAME: c.reply(PhoneStatus.wifiNameText(c)); return;
            case IP: ip(c); return;
            case ALERTS_ON:
                BatteryAlerts.setEnabled(ctx, true);
                c.reply(c.t("சரி, பேட்டரி எச்சரிக்கைகள் இயக்கப்பட்டன. முழு சார்ஜ் ஆனதும், 15 சதவீதத்துக்குக் கீழே போனதும் சொல்கிறேன்.",
                        "Done. Battery alerts are on: I'll tell you when it's fully charged and when it drops to 15 percent."));
                return;
            case ALERTS_OFF:
                BatteryAlerts.setEnabled(ctx, false);
                c.reply(c.t("சரி, பேட்டரி எச்சரிக்கைகள் நிறுத்தப்பட்டன.", "Okay, battery alerts are off."));
                return;
            case ALERTS_STATUS:
                c.reply(BatteryAlerts.isEnabled(ctx)
                        ? c.t("ஆம், பேட்டரி எச்சரிக்கைகள் இயக்கத்தில் உள்ளன.", "Yes, battery alerts are on.")
                        : c.t("பேட்டரி எச்சரிக்கைகள் அணைக்கப்பட்டுள்ளன. இயக்க, பேட்டரி எச்சரிக்கையை ஆன் செய் என்று சொல்லுங்கள்.",
                                "Battery alerts are off. Say \"turn on battery alerts\" to start them."));
                return;
            default:
                c.reply(c.t("மன்னிக்கவும், அதைச் செய்ய முடியவில்லை.", "Sorry, I can't do that one."));
        }
    }

    // ------------------------------------------------------------------ confirmation

    /** Asks first when the user wants changes to system settings confirmed (the default). */
    private static void confirmThen(Conversation c, String question, Runnable apply) {
        if (!ConfigManager.isConfirmActions(c.context())) {
            apply.run();
            return;
        }
        c.ask(question, reply -> {
            if (c.isYes(reply)) {
                apply.run();
            } else if (c.isNo(reply)) {
                c.reply(c.t("சரி, மாற்றவில்லை.", "Okay, I've left it as it is."));
            } else {
                return false;
            }
            return true;
        });
    }

    // ------------------------------------------------------------------ ringer & DND

    private static String modeName(Conversation c, int mode) {
        switch (mode) {
            case AudioManager.RINGER_MODE_SILENT: return c.t("சைலன்ட்", "silent");
            case AudioManager.RINGER_MODE_VIBRATE: return c.t("வைப்ரேட்", "vibrate");
            default: return c.t("ரிங் (சாதாரண)", "normal ring");
        }
    }

    private static String ringerStatus(Conversation c) {
        Context ctx = c.context();
        String text = c.t("உங்கள் போன் " + modeName(c, DeviceControls.ringerMode(ctx)) + " பயன்முறையில் உள்ளது.",
                "Your phone is on " + modeName(c, DeviceControls.ringerMode(ctx)) + " mode.");
        if (DeviceControls.isDndOn(ctx)) text += " " + c.t("Do Not Disturb-உம் இயக்கத்தில் உள்ளது.", "Do Not Disturb is also on.");
        return text;
    }

    private static void ringer(Conversation c, int mode) {
        Context ctx = c.context();
        if (DeviceControls.ringerMode(ctx) == mode && !(mode == AudioManager.RINGER_MODE_NORMAL && DeviceControls.isDndOn(ctx))) {
            c.reply(c.t("போன் ஏற்கனவே " + modeName(c, mode) + " பயன்முறையில் தான் உள்ளது.",
                    "Your phone is already on " + modeName(c, mode) + " mode."));
            return;
        }
        if (DeviceControls.ringerNeedsPolicyAccess(ctx, mode)) {
            askPolicyAccess(c);
            return;
        }
        confirmThen(c, c.t("போனை " + modeName(c, mode) + " பயன்முறைக்கு மாற்றட்டுமா?",
                "Shall I switch your phone to " + modeName(c, mode) + " mode?"), () -> {
            if (DeviceControls.setRinger(ctx, mode)) {
                c.reply(c.t("சரி, போன் இப்போது " + modeName(c, mode) + " பயன்முறையில் உள்ளது.",
                        "Done. Your phone is now on " + modeName(c, mode) + " mode."));
            } else if (!DeviceControls.hasPolicyAccess(ctx)) {
                askPolicyAccess(c);
            } else {
                c.reply(c.t("மன்னிக்கவும், ஒலி பயன்முறையை மாற்ற முடியவில்லை.", "Sorry, I couldn't change the sound mode."));
            }
        });
    }

    private static void dnd(Conversation c, boolean on) {
        Context ctx = c.context();
        if (DeviceControls.isDndOn(ctx) == on) {
            c.reply(on ? c.t("Do Not Disturb ஏற்கனவே இயக்கத்தில் உள்ளது.", "Do Not Disturb is already on.")
                    : c.t("Do Not Disturb ஏற்கனவே அணைக்கப்பட்டுள்ளது.", "Do Not Disturb is already off."));
            return;
        }
        if (!DeviceControls.hasPolicyAccess(ctx)) {
            askPolicyAccess(c);
            return;
        }
        confirmThen(c, on ? c.t("Do Not Disturb-ஐ இயக்கட்டுமா?", "Shall I turn on Do Not Disturb?")
                : c.t("Do Not Disturb-ஐ அணைக்கட்டுமா?", "Shall I turn off Do Not Disturb?"), () -> {
            if (DeviceControls.setDnd(ctx, on)) {
                c.reply(on ? c.t("சரி, Do Not Disturb இயக்கப்பட்டது. அலாரங்களும் முக்கியமான அழைப்புகளும் வரும்.",
                                "Done. Do Not Disturb is on; alarms and priority calls still come through.")
                        : c.t("சரி, Do Not Disturb அணைக்கப்பட்டது.", "Done. Do Not Disturb is off."));
            } else {
                askPolicyAccess(c);
            }
        });
    }

    private static void askPolicyAccess(Conversation c) {
        c.launchAndEnd(DeviceControls.launch(c.context(), DeviceControls.policyAccessIntent()),
                c.t("சைலன்ட் மற்றும் Do Not Disturb-ஐ மாற்ற எனக்கு \"Do Not Disturb அனுமதி\" தேவை. திறக்கும் திரையில் Jarvis-ஐ இயக்குங்கள், பிறகு மீண்டும் சொல்லுங்கள்.",
                        "To change silent mode and Do Not Disturb I need Do Not Disturb access. On the screen I'm opening, turn on Jarvis, then ask me again."));
    }

    // ------------------------------------------------------------------ brightness

    private static String brightnessStatus(Conversation c) {
        Context ctx = c.context();
        int pct = DeviceControls.brightnessPercent(ctx);
        return DeviceControls.isAutoBrightness(ctx)
                ? c.t("தானியங்கி பிரகாசம் இயக்கத்தில் உள்ளது; இப்போது சுமார் " + pct + " சதவீதம்.",
                        "Auto brightness is on; the level is around " + pct + " percent.")
                : c.t("திரை பிரகாசம் " + pct + " சதவீதம்.", "Screen brightness is at " + pct + " percent.");
    }

    private static void brightness(Conversation c, DeviceCommand cmd) {
        Context ctx = c.context();
        if (!DeviceControls.canWriteSettings(ctx)) {
            c.launchAndEnd(DeviceControls.launch(ctx, DeviceControls.writeSettingsIntent(ctx)),
                    c.t("பிரகாசத்தை மாற்ற \"Modify system settings\" அனுமதி தேவை. திறக்கும் திரையில் Jarvis-க்கு அனுமதி கொடுங்கள், பிறகு மீண்டும் சொல்லுங்கள்.",
                            "To change the brightness I need the \"Modify system settings\" permission. Allow it for Jarvis on the screen I'm opening, then ask me again."));
            return;
        }
        if (cmd.kind == DeviceCommand.Kind.BRIGHT_AUTO_ON || cmd.kind == DeviceCommand.Kind.BRIGHT_AUTO_OFF) {
            boolean on = cmd.kind == DeviceCommand.Kind.BRIGHT_AUTO_ON;
            if (DeviceControls.isAutoBrightness(ctx) == on) {
                c.reply(on ? c.t("தானியங்கி பிரகாசம் ஏற்கனவே இயக்கத்தில் உள்ளது.", "Auto brightness is already on.")
                        : c.t("தானியங்கி பிரகாசம் ஏற்கனவே அணைக்கப்பட்டுள்ளது.", "Auto brightness is already off."));
                return;
            }
            confirmThen(c, on ? c.t("தானியங்கி பிரகாசத்தை இயக்கட்டுமா?", "Shall I turn on auto brightness?")
                    : c.t("தானியங்கி பிரகாசத்தை அணைக்கட்டுமா?", "Shall I turn off auto brightness?"), () -> {
                boolean ok = DeviceControls.setAutoBrightness(ctx, on);
                c.reply(!ok ? c.t("மன்னிக்கவும், மாற்ற முடியவில்லை.", "Sorry, I couldn't change it.")
                        : on ? c.t("சரி, தானியங்கி பிரகாசம் இயக்கப்பட்டது.", "Done. Auto brightness is on.")
                        : c.t("சரி, தானியங்கி பிரகாசம் அணைக்கப்பட்டது.", "Done. Auto brightness is off."));
            });
            return;
        }
        int current = DeviceControls.brightnessPercent(ctx);
        int target;
        switch (cmd.kind) {
            case BRIGHT_MAX: target = 100; break;
            case BRIGHT_MIN: target = 0; break;
            case BRIGHT_UP: target = BrightnessMath.step(current, +1); break;
            case BRIGHT_DOWN: target = BrightnessMath.step(current, -1); break;
            default: target = Math.max(0, Math.min(100, cmd.value));
        }
        boolean auto = DeviceControls.isAutoBrightness(ctx);
        if (target == current && !auto) {
            c.reply(target >= 100 ? c.t("பிரகாசம் ஏற்கனவே அதிகபட்சத்தில் உள்ளது.", "Brightness is already at maximum.")
                    : target <= 0 ? c.t("பிரகாசம் ஏற்கனவே குறைந்தபட்சத்தில் உள்ளது.", "Brightness is already at the minimum.")
                    : c.t("பிரகாசம் ஏற்கனவே " + target + " சதவீதம் தான்.", "Brightness is already at " + target + " percent."));
            return;
        }
        String level = target >= 100 ? c.t("அதிகபட்சம்", "maximum") : target <= 0 ? c.t("குறைந்தபட்சம்", "minimum")
                : c.t(target + " சதவீதம்", target + " percent");
        confirmThen(c, c.t("பிரகாசத்தை " + level + " ஆக மாற்றட்டுமா?", "Shall I set the brightness to " + level + "?"), () -> {
            if (!DeviceControls.setBrightnessPercent(ctx, target)) {
                c.reply(c.t("மன்னிக்கவும், பிரகாசத்தை மாற்ற முடியவில்லை.", "Sorry, I couldn't change the brightness."));
                return;
            }
            String text = c.t("சரி, பிரகாசம் " + level + ".", "Done. Brightness is at " + level + ".");
            if (auto) text += " " + c.t("தானியங்கி பிரகாசத்தை அணைத்துவிட்டேன்.", "I turned auto brightness off so it stays there.");
            c.reply(text);
        });
    }

    // ------------------------------------------------------------------ accessibility actions

    private static boolean needAccessibility(Conversation c) {
        if (AssistantAccessibilityService.isRunning()) return false;
        c.launchAndEnd(DeviceControls.launch(c.context(), AssistantAccessibilityService.settingsIntent()),
                c.t("இதற்கு Jarvis அணுகல் சேவை (accessibility) தேவை. Jarvis செயலியில் \"Allow auto-send & email reading\" பொத்தானைத் தொடுங்கள், அல்லது திறக்கும் திரையில் Installed apps, Jarvis என்று சென்று இயக்குங்கள்.",
                        "For that I need the Jarvis accessibility service. Tap \"Allow auto-send and email reading\" in the Jarvis app, or on the screen I'm opening go to Installed apps, Jarvis, and turn it on."));
        return true;
    }

    private static void global(Conversation c, int action, String done) {
        if (needAccessibility(c)) return;
        if (AssistantAccessibilityService.performGlobal(action)) {
            c.say(done, false, null);
        } else {
            c.reply(c.t("மன்னிக்கவும், அதைச் செய்ய முடியவில்லை.", "Sorry, the phone didn't let me do that."));
        }
    }

    /** Screenshot and lock-screen global actions only exist from Android 9 (API 28). */
    private static boolean tooOldFor(Conversation c) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return false;
        c.reply(c.t("மன்னிக்கவும், இந்த ஆண்ட்ராய்டு பதிப்பில் அதை என்னால் செய்ய முடியாது; ஆண்ட்ராய்டு 9 அல்லது அதற்கு மேல் தேவை.",
                "Sorry, this Android version doesn't let me do that; it needs Android 9 or newer."));
        return true;
    }

    private static void screenshot(Conversation c) {
        if (tooOldFor(c) || needAccessibility(c)) return;
        boolean tamil = c.tamil();
        c.say(c.t("ஸ்கிரீன்ஷாட் எடுக்கிறேன்.", "Taking a screenshot."), false, () -> MAIN.postDelayed(() -> {
            if (!AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)) {
                VoiceAssistantService.announce(tamil ? "மன்னிக்கவும், ஸ்கிரீன்ஷாட் எடுக்க முடியவில்லை."
                        : "Sorry, I couldn't take the screenshot.");
            }
        }, SCREENSHOT_DELAY_MS));
    }

    private static void lock(Conversation c) {
        if (tooOldFor(c) || needAccessibility(c)) return;
        boolean tamil = c.tamil();
        c.say(c.t("போனை லாக் செய்கிறேன்.", "Locking the phone."), false, () -> MAIN.postDelayed(() -> {
            if (!AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) {
                VoiceAssistantService.announce(tamil ? "மன்னிக்கவும், போனை லாக் செய்ய முடியவில்லை."
                        : "Sorry, I couldn't lock the phone.");
            }
        }, LOCK_DELAY_MS));
    }

    // ------------------------------------------------------------------ IP

    private static void ip(Conversation c) {
        Context ctx = c.context();
        PhoneStatus.Net net = PhoneStatus.network(ctx);
        String local = PhoneStatus.localIp(ctx, net);
        if (!net.connected) {
            c.reply(PhoneStatus.ipText(c, local, null));
            return;
        }
        IO.execute(() -> {
            String pub = null;
            try {
                pub = DeviceText.ipFromJson(Http.get(IPIFY));
            } catch (RuntimeException e) {
                Log.w("DeviceActions", "Public IP lookup failed", e);
            }
            String found = pub;
            // Always exactly one reply, even when the lookup failed (local IP only then).
            MAIN.post(() -> c.reply(PhoneStatus.ipText(c, local, found)));
        });
    }
}
