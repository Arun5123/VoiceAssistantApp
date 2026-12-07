package com.example.voiceassistant.features.phone;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.app.AppOpsManager;
import android.app.DownloadManager;
import android.app.UiModeManager;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.nfc.NfcAdapter;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;

import com.example.voiceassistant.assist.ConversationLog;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.profile.OwnerProfile;
import com.example.voiceassistant.features.safety.LocationCache;
import com.example.voiceassistant.features.safety.LocationFix;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.Conversation;

import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs a parsed {@link PhoneCommand}; every path ends in exactly one spoken reply. */
final class PhoneActions {
    private PhoneActions() {}

    private static final String TAG = "PhoneActions";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    /** A stored location older than this is mentioned as "from N minutes ago". */
    private static final long FRESH_MS = 10 * 60_000L;

    static void run(Conversation c, PhoneCommand cmd) {
        switch (cmd.kind) {
            case TOGGLE: toggle(c, cmd); return;
            case TOGGLE_STATUS: toggleStatus(c, cmd.toggle); return;
            case SETTINGS_PAGE: page(c, cmd.page); return;
            case ROTATE_ON: rotate(c, true); return;
            case ROTATE_OFF: rotate(c, false); return;
            case ROTATE_STATUS: rotateStatus(c); return;
            case TIMEOUT_SET: timeout(c, PhoneText.clampTimeout(cmd.value)); return;
            case TIMEOUT_ASK:
                if (needWriteSettings(c)) return;
                PhoneFlows.askTimeout(c, s -> timeout(c, s));
                return;
            case TIMEOUT_STATUS: timeoutStatus(c); return;
            case VOLUME_SET: case VOLUME_STEP: volume(c, cmd); return;
            case VOLUME_STATUS: volumeStatus(c, cmd.stream); return;
            case PHOTO: case SELFIE: case VIDEO: camera(c, cmd.kind); return;
            case SPLIT_SCREEN: splitScreen(c); return;
            case UNINSTALL: case APP_INFO: case FORCE_STOP: case CLEAR_CACHE: app(c, cmd); return;
            case DATA_USAGE: dataUsage(c, cmd); return;
            case CLIP_READ: clipRead(c); return;
            case CLIP_COPY_REPLY: copyReply(c); return;
            case CLIP_COPY_LOCATION: copyLocation(c); return;
            case CLIP_COPY_NUMBER: copyNumber(c); return;
            case CLIP_CLEAR: clipClear(c); return;
            case CAB: openOneOf(c, PhoneApps.CAB_APPS, cmd, true); return;
            case FOOD: openOneOf(c, PhoneApps.FOOD_APPS, cmd, false); return;
            case DOWNLOADS: downloads(c); return;
            default:
                c.reply(c.t("மன்னிக்கவும், அதை இன்னும் செய்யத் தெரியவில்லை.", "Sorry, I can't do that one yet."));
        }
    }

    // ------------------------------------------------------------------ launching

    private static boolean start(Context ctx, Intent intent) {
        try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "Couldn't open " + intent, e);
            return false;
        }
    }

    /** Opens the first intent that works. */
    private static boolean startFirst(Context ctx, Intent... intents) {
        for (Intent i : intents) {
            if (i != null && start(ctx, i)) return true;
        }
        return false;
    }

    private static Intent component(String pkg, String cls) {
        return new Intent(Intent.ACTION_MAIN).setClassName(pkg, cls);
    }

    // ------------------------------------------------------------------ toggles

    private static Intent[] toggleIntents(PhoneCommand.Toggle t) {
        switch (t) {
            case HOTSPOT:
                return new Intent[] {
                        component("com.android.settings", "com.android.settings.Settings$TetherSettingsActivity"),
                        component("com.android.settings", "com.android.settings.TetherSettings"),
                        new Intent(Settings.ACTION_WIRELESS_SETTINGS)};
            case NFC:
                return new Intent[] {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? new Intent(Settings.Panel.ACTION_NFC) : null,
                        new Intent(Settings.ACTION_NFC_SETTINGS)};
            case AIRPLANE: return new Intent[] {new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)};
            case BATTERY_SAVER: return new Intent[] {new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), new Intent(Intent.ACTION_POWER_USAGE_SUMMARY)};
            case DARK_MODE: return new Intent[] {new Intent("android.settings.DARK_THEME_SETTINGS"), new Intent(Settings.ACTION_DISPLAY_SETTINGS)};
            case LOCATION: return new Intent[] {new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)};
            case CAST: return new Intent[] {new Intent(Settings.ACTION_CAST_SETTINGS), new Intent(Settings.ACTION_WIRELESS_SETTINGS)};
            case VPN: return new Intent[] {new Intent(Settings.ACTION_VPN_SETTINGS)};
            default: return new Intent[] {new Intent(Settings.ACTION_SETTINGS)};
        }
    }

    /** Current state where Android lets an app read it; null when it doesn't. */
    static Boolean state(Context ctx, PhoneCommand.Toggle t) {
        try {
            switch (t) {
                case AIRPLANE:
                    return Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
                case BATTERY_SAVER: {
                    PowerManager pm = ctx.getSystemService(PowerManager.class);
                    return pm == null ? null : pm.isPowerSaveMode();
                }
                case DARK_MODE: {
                    UiModeManager um = ctx.getSystemService(UiModeManager.class);
                    if (um != null && um.getNightMode() == UiModeManager.MODE_NIGHT_YES) return true;
                    if (um != null && um.getNightMode() == UiModeManager.MODE_NIGHT_NO) return false;
                    int night = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
                    return night == Configuration.UI_MODE_NIGHT_YES;
                }
                case LOCATION: {
                    LocationManager lm = ctx.getSystemService(LocationManager.class);
                    if (lm == null) return null;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return lm.isLocationEnabled();
                    return lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
                }
                case NFC: {
                    NfcAdapter nfc = NfcAdapter.getDefaultAdapter(ctx);
                    return nfc == null ? null : nfc.isEnabled();
                }
                case VPN: {
                    ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
                    if (cm == null) return null;
                    for (Network n : cm.getAllNetworks()) {
                        NetworkCapabilities caps = cm.getNetworkCapabilities(n);
                        if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
                    }
                    return false;
                }
                default:
                    return null;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "State of " + t + " unavailable", e);
            return null;
        }
    }

    private static boolean hasNfc(Context ctx) {
        return ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_NFC);
    }

    private static void toggle(Conversation c, PhoneCommand cmd) {
        Context ctx = c.context();
        if (cmd.toggle == PhoneCommand.Toggle.NFC && !hasNfc(ctx)) {
            c.reply(c.t("இந்த போனில் NFC வசதி இல்லை.", "This phone doesn't have NFC, so there's nothing to switch."));
            return;
        }
        Boolean now = state(ctx, cmd.toggle);
        if (cmd.on != null && now != null && now.booleanValue() == cmd.on) {
            c.reply(PhoneText.already(c, cmd.toggle, cmd.on));
            return;
        }
        c.launchAndEnd(startFirst(ctx, toggleIntents(cmd.toggle)), PhoneText.opened(c, cmd.toggle, cmd.on));
    }

    private static void toggleStatus(Conversation c, PhoneCommand.Toggle t) {
        if (t == PhoneCommand.Toggle.NFC && !hasNfc(c.context())) {
            c.reply(c.t("இந்த போனில் NFC வசதி இல்லை.", "This phone doesn't have NFC."));
            return;
        }
        c.reply(PhoneText.status(c, t, state(c.context(), t)));
    }

    // ------------------------------------------------------------------ settings pages

    private static Intent[] pageIntents(PhoneCommand.Page p) {
        switch (p) {
            case DISPLAY: return new Intent[] {new Intent(Settings.ACTION_DISPLAY_SETTINGS)};
            case SOUND: return new Intent[] {new Intent(Settings.ACTION_SOUND_SETTINGS)};
            case BATTERY: return new Intent[] {new Intent(Intent.ACTION_POWER_USAGE_SUMMARY), new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)};
            case STORAGE: return new Intent[] {new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)};
            case APPS: return new Intent[] {new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS), new Intent(Settings.ACTION_APPLICATION_SETTINGS)};
            case SECURITY: return new Intent[] {new Intent(Settings.ACTION_SECURITY_SETTINGS)};
            case PRIVACY: return new Intent[] {new Intent(Settings.ACTION_PRIVACY_SETTINGS), new Intent(Settings.ACTION_SECURITY_SETTINGS)};
            case ACCESSIBILITY: return new Intent[] {new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)};
            case DEVELOPER: return new Intent[] {new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)};
            case DATE_TIME: return new Intent[] {new Intent(Settings.ACTION_DATE_SETTINGS)};
            case LANGUAGE: return new Intent[] {new Intent(Settings.ACTION_LOCALE_SETTINGS)};
            case KEYBOARD: return new Intent[] {new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)};
            case ACCOUNTS: return new Intent[] {new Intent(Settings.ACTION_SYNC_SETTINGS)};
            case ABOUT: return new Intent[] {new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)};
            case DATA_USAGE:
                return new Intent[] {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? new Intent(Settings.ACTION_DATA_USAGE_SETTINGS) : null,
                        new Intent(Settings.ACTION_WIRELESS_SETTINGS)};
            case NETWORK: return new Intent[] {new Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS), new Intent(Settings.ACTION_WIRELESS_SETTINGS)};
            case DEFAULT_APPS: return new Intent[] {new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)};
            case WALLPAPER: return new Intent[] {Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), null)};
            default: return new Intent[0];
        }
    }

    private static void page(Conversation c, PhoneCommand.Page p) {
        Context ctx = c.context();
        Intent[] intents = pageIntents(p);
        if (startFirst(ctx, intents)) {
            c.launchAndEnd(true, PhoneText.pageOpened(c, p));
        } else {
            c.launchAndEnd(start(ctx, new Intent(Settings.ACTION_SETTINGS)),
                    c.t("அந்தப் பக்கத்தை நேரடியாகத் திறக்க முடியவில்லை, அதனால் அமைப்புகளைத் திறந்துள்ளேன்.",
                            "That page wouldn't open directly, so I've opened Settings for you."));
        }
    }

    // ------------------------------------------------------------------ system settings (Modify system settings)

    private static boolean needWriteSettings(Conversation c) {
        Context ctx = c.context();
        if (Settings.System.canWrite(ctx)) return false;
        c.launchAndEnd(start(ctx, new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.getPackageName()))),
                c.t("இதை மாற்ற \"Modify system settings\" அனுமதி தேவை. திறக்கும் திரையில் Jarvis-க்கு அனுமதி கொடுத்து, மீண்டும் சொல்லுங்கள்.",
                        "For that I need the \"Modify system settings\" permission. Allow it for Jarvis on the screen I'm opening, then ask me again."));
        return true;
    }

    /**
     * System settings (rotation, screen timeout, ring/alarm/call volume) are always confirmed first,
     * whatever the "confirm actions" setting says: the brief's rule is no settings change without a clear yes.
     */
    private static boolean confirmFirst(Context ctx) {
        return true;
    }

    private static boolean autoRotate(Context ctx) {
        return Settings.System.getInt(ctx.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
    }

    private static void rotateStatus(Conversation c) {
        c.reply(autoRotate(c.context()) ? c.t("ஆம், தானியங்கி சுழற்சி (auto-rotate) இயக்கத்தில் உள்ளது.", "Yes, auto-rotate is on.")
                : c.t("இல்லை, தானியங்கி சுழற்சி அணைந்துள்ளது; திரை நேராகவே இருக்கும்.", "No, auto-rotate is off, so the screen stays upright."));
    }

    private static void rotate(Conversation c, boolean on) {
        Context ctx = c.context();
        if (autoRotate(ctx) == on) {
            c.reply(on ? c.t("தானியங்கி சுழற்சி ஏற்கனவே இயக்கத்தில் உள்ளது.", "Auto-rotate is already on.")
                    : c.t("தானியங்கி சுழற்சி ஏற்கனவே அணைந்துள்ளது.", "Auto-rotate is already off."));
            return;
        }
        if (needWriteSettings(c)) return;
        PhoneFlows.confirm(c, confirmFirst(ctx),
                on ? c.t("தானியங்கி சுழற்சியை இயக்கட்டுமா?", "Shall I turn on auto-rotate?")
                        : c.t("தானியங்கி சுழற்சியை அணைக்கட்டுமா?", "Shall I turn off auto-rotate and keep the screen upright?"), () -> {
                    boolean ok;
                    try {
                        ok = Settings.System.putInt(ctx.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, on ? 1 : 0);
                    } catch (SecurityException | IllegalArgumentException e) {
                        ok = false;
                    }
                    c.reply(!ok ? c.t("மன்னிக்கவும், மாற்ற முடியவில்லை.", "Sorry, the phone didn't let me change that.")
                            : on ? c.t("சரி, தானியங்கி சுழற்சி இயக்கப்பட்டது.", "Done, auto-rotate is on.")
                            : c.t("சரி, திரை இனி நேராகவே இருக்கும்.", "Done, the screen will stay upright now."));
                });
    }

    private static int timeoutSeconds(Context ctx) {
        return Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 30_000) / 1000;
    }

    private static void timeoutStatus(Conversation c) {
        String d = PhoneText.duration(c, timeoutSeconds(c.context()));
        c.reply(c.t("திரை " + d + " பயன்பாடு இல்லாமல் இருந்தால் அணையும்.", "Your screen turns off after " + d + " without use."));
    }

    private static void timeout(Conversation c, int seconds) {
        Context ctx = c.context();
        String d = PhoneText.duration(c, seconds);
        if (timeoutSeconds(ctx) == seconds) {
            c.reply(c.t("திரை நேரம் ஏற்கனவே " + d + " தான்.", "The screen timeout is already " + d + "."));
            return;
        }
        if (needWriteSettings(c)) return;
        PhoneFlows.confirm(c, confirmFirst(ctx), c.t("திரை நேரத்தை " + d + " ஆக மாற்றட்டுமா?", "Shall I set the screen timeout to " + d + "?"), () -> {
            boolean ok;
            try {
                ok = Settings.System.putInt(ctx.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, seconds * 1000);
            } catch (SecurityException | IllegalArgumentException e) {
                ok = false;
            }
            String text = !ok ? c.t("மன்னிக்கவும், மாற்ற முடியவில்லை.", "Sorry, the phone didn't let me change that.")
                    : c.t("சரி, திரை இனி " + d + " எரியும்.", "Done. The screen will now stay on for " + d + ".");
            if (ok && seconds >= 10 * 60) text += c.t(" இது பேட்டரியை கொஞ்சம் அதிகம் செலவழிக்கும்.", " That uses a bit more battery, just so you know.");
            c.reply(text);
        });
    }

    // ------------------------------------------------------------------ volume

    private static int streamId(PhoneCommand.Stream s) {
        switch (s) {
            case RING: return AudioManager.STREAM_RING;
            case ALARM: return AudioManager.STREAM_ALARM;
            case CALL: return AudioManager.STREAM_VOICE_CALL;
            case NOTIFICATION: return AudioManager.STREAM_NOTIFICATION;
            default: return AudioManager.STREAM_MUSIC;
        }
    }

    private static int minVolume(AudioManager am, int stream) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? am.getStreamMinVolume(stream) : 0;
    }

    private static void volume(Conversation c, PhoneCommand cmd) {
        Context ctx = c.context();
        AudioManager am = ctx.getSystemService(AudioManager.class);
        if (am == null) {
            c.reply(c.t("மன்னிக்கவும், ஒலியை மாற்ற முடியவில்லை.", "Sorry, I couldn't reach the volume controls."));
            return;
        }
        int stream = streamId(cmd.stream);
        int max = am.getStreamMaxVolume(stream);
        int min = minVolume(am, stream);
        int current = am.getStreamVolume(stream);
        int target = cmd.kind == PhoneCommand.Kind.VOLUME_STEP
                ? Math.max(min, Math.min(max, current + cmd.value * Math.max(1, max / 7)))
                : PhoneText.targetStep(cmd.percent, cmd.value, min, max);
        String name = PhoneText.streamName(c, cmd.stream);
        String level = PhoneText.volumeLevel(c, target, max);
        if (target == current) {
            c.reply(c.t(name + " ஒலி ஏற்கனவே " + level + " தான்.", PhoneText.cap(name) + " volume is already at " + level + "."));
            return;
        }
        Runnable apply = () -> {
            try {
                am.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI);
            } catch (SecurityException e) {
                // Changing the ringer to zero means silent mode, which needs Do Not Disturb access.
                c.reply(c.t("ரிங்டோனை முழுதாக அணைக்க Do Not Disturb அனுமதி தேவை. \"silent mode\" என்று சொல்லுங்கள், அது கேட்கும்.",
                        "Turning the ringtone right down needs Do Not Disturb access. Say \"silent mode\" and I'll walk you through it."));
                return;
            }
            String text = c.t(name + " ஒலி இப்போது " + level + ".", PhoneText.cap(name) + " volume is at " + level + " now.");
            if (target <= min && (cmd.stream == PhoneCommand.Stream.ALARM || cmd.stream == PhoneCommand.Stream.RING)) {
                text += cmd.stream == PhoneCommand.Stream.ALARM
                        ? c.t(" கவனம்: அலாரங்கள் சத்தமில்லாமல் அடிக்கும்.", " Heads up: your alarms will be silent now.")
                        : c.t(" கவனம்: அழைப்புகள் சத்தமில்லாமல் வரும்.", " Heads up: calls won't ring out loud.");
            }
            c.reply(text);
        };
        // Media volume is everyday (like "volume up"); ringtone, alarm and call levels are confirmed.
        boolean ask = cmd.stream != PhoneCommand.Stream.MEDIA && confirmFirst(ctx);
        PhoneFlows.confirm(c, ask, c.t(name + " ஒலியை " + level + " ஆக மாற்றட்டுமா?",
                "Shall I set the " + name + " volume to " + level + "?"), apply);
    }

    private static void volumeStatus(Conversation c, PhoneCommand.Stream s) {
        AudioManager am = c.context().getSystemService(AudioManager.class);
        if (am == null) {
            c.reply(c.t("மன்னிக்கவும், ஒலி அளவைப் பார்க்க முடியவில்லை.", "Sorry, I couldn't read the volume."));
            return;
        }
        if (s != null) {
            int st = streamId(s);
            String name = PhoneText.streamName(c, s);
            String level = PhoneText.volumeLevel(c, am.getStreamVolume(st), am.getStreamMaxVolume(st));
            c.reply(c.t(name + " ஒலி " + level + ".", PhoneText.cap(name) + " volume is at " + level + "."));
            return;
        }
        String media = PhoneText.volumeLevel(c, am.getStreamVolume(AudioManager.STREAM_MUSIC), am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        String ring = PhoneText.volumeLevel(c, am.getStreamVolume(AudioManager.STREAM_RING), am.getStreamMaxVolume(AudioManager.STREAM_RING));
        c.reply(c.t("மீடியா ஒலி " + media + ", ரிங்டோன் " + ring + ".", "Media volume is at " + media + ", and the ringtone at " + ring + "."));
    }

    // ------------------------------------------------------------------ camera

    private static void camera(Conversation c, PhoneCommand.Kind kind) {
        Context ctx = c.context();
        if (kind == PhoneCommand.Kind.VIDEO) {
            c.launchAndEnd(start(ctx, new Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)),
                    c.t("வீடியோ கேமரா தயார். பதிவு செய்ய சிவப்புப் பொத்தானைத் தொடுங்கள்.", "Video camera's ready. Tap the red button to record."));
            return;
        }
        Intent i = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
        if (kind == PhoneCommand.Kind.SELFIE) {
            // Not every camera app honours these, but Samsung's and Google's do.
            i.putExtra("android.intent.extras.CAMERA_FACING", 1)
                    .putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                    .putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
        }
        c.launchAndEnd(start(ctx, i), kind == PhoneCommand.Kind.SELFIE
                ? c.t("செல்ஃபிக்கு கேமரா தயார். சிரிங்க! முன் கேமரா வரவில்லை என்றால், திருப்பும் பொத்தானைத் தொடுங்கள்.",
                        "Camera's ready for a selfie. Smile! If it opens the back camera, tap the flip button.")
                : c.t("கேமரா தயார். புகைப்படம் எடுக்க பொத்தானைத் தொடுங்கள்.", "Camera's ready. Tap the shutter when you're set."));
    }

    // ------------------------------------------------------------------ split screen

    private static void splitScreen(Conversation c) {
        Context ctx = c.context();
        if (!AssistantAccessibilityService.isRunning()) {
            c.launchAndEnd(start(ctx, AssistantAccessibilityService.settingsIntent()),
                    c.t("இதற்கு Jarvis அணுகல் சேவை (accessibility) தேவை. திறக்கும் திரையில் Installed apps, Jarvis என்று சென்று இயக்குங்கள்.",
                            "For split screen I need the Jarvis accessibility service. On the screen I'm opening, go to Installed apps, Jarvis, and turn it on."));
            return;
        }
        if (AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)) {
            c.say(c.t("சரி. இரண்டாவது செயலியைத் தேர்ந்தெடுங்கள்; மீண்டும் \"split screen\" என்றால் மூடிவிடுவேன்.",
                    "Split screen's on. Pick the second app; say \"split screen\" again to close it."), false, null);
        } else {
            c.reply(c.t("இந்தத் திரையில் split screen வேலை செய்யவில்லை. முதலில் ஒரு செயலியைத் திறந்து, பிறகு சொல்லுங்கள்.",
                    "Split screen didn't work from here. Open an app first, then ask me again."));
        }
    }

    // ------------------------------------------------------------------ apps

    private static Intent details(String pkg) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
    }

    private static void app(Conversation c, PhoneCommand cmd) {
        Context ctx = c.context();
        PhoneApps.App app = PhoneApps.find(ctx, cmd.target);
        if (app == null) {
            c.reply(c.t("\"" + cmd.target + "\" என்ற செயலி உங்கள் போனில் கிடைக்கவில்லை.",
                    "I couldn't find an app called " + cmd.target + " on your phone."));
            return;
        }
        String label = app.label;
        switch (cmd.kind) {
            case UNINSTALL:
                if (app.pkg.equals(ctx.getPackageName())) {
                    c.reply(c.t("என்னை நானே நீக்க முடியாது! வேண்டுமென்றால் Settings, Apps-இல் செய்யலாம்.",
                            "I can't uninstall myself! If you really want to, it's under Settings, Apps."));
                    return;
                }
                // Always asked, whatever the confirmation setting: removing an app loses its data.
                PhoneFlows.confirm(c, true, c.t(label + " செயலியை நீக்கட்டுமா? அதன் தரவும் போய்விடும்.",
                        "Uninstall " + label + "? Its data on this phone goes with it."), () -> uninstall(c, app));
                return;
            case FORCE_STOP:
                c.launchAndEnd(start(ctx, details(app.pkg)), c.t(label + " விவரங்களைத் திறந்துள்ளேன். \"Force stop\" தொடுங்கள்.",
                        "Here's " + label + "'s app info. Tap Force stop; Android leaves that last tap to you."));
                return;
            case CLEAR_CACHE:
                c.launchAndEnd(start(ctx, details(app.pkg)), c.t(label + " விவரங்களைத் திறந்துள்ளேன். Storage, பிறகு \"Clear cache\" தொடுங்கள்.",
                        "Here's " + label + "'s app info. Tap Storage, then Clear cache."));
                return;
            default:
                c.launchAndEnd(start(ctx, details(app.pkg)), c.t(label + " செயலியின் விவரங்கள் இதோ.", "Here's the app info for " + label + "."));
        }
    }

    private static void uninstall(Conversation c, PhoneApps.App app) {
        Context ctx = c.context();
        boolean canAsk = ctx.checkSelfPermission(Manifest.permission.REQUEST_DELETE_PACKAGES) == PackageManager.PERMISSION_GRANTED;
        if (canAsk && start(ctx, new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg)))) {
            c.launchAndEnd(true, c.t("Android ஒருமுறை கேட்கும்; OK தொடுங்கள்.", "Android will ask once more; tap OK and it's gone."));
            return;
        }
        c.launchAndEnd(start(ctx, details(app.pkg)), c.t(app.label + " விவரங்களைத் திறந்துள்ளேன். \"Uninstall\" தொடுங்கள்.",
                "I've opened " + app.label + "'s app info. Tap Uninstall to remove it."));
    }

    // ------------------------------------------------------------------ data usage

    static boolean hasUsageAccess(Context ctx) {
        try {
            AppOpsManager ops = ctx.getSystemService(AppOpsManager.class);
            if (ops == null) return false;
            int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName())
                    : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
            if (mode == AppOpsManager.MODE_DEFAULT) {
                return ctx.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED;
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** [start, end) of the period in millis. */
    static long[] range(PhoneCommand.Period p, long now) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long midnight = cal.getTimeInMillis();
        switch (p) {
            case TODAY: return new long[] {midnight, now};
            case YESTERDAY: cal.add(Calendar.DAY_OF_MONTH, -1); return new long[] {cal.getTimeInMillis(), midnight};
            case WEEK: return new long[] {now - 7L * 24 * 3600_000L, now};
            default:
                cal.set(Calendar.DAY_OF_MONTH, 1);
                return new long[] {cal.getTimeInMillis(), now};
        }
    }

    private static long usage(NetworkStatsManager nsm, boolean wifi, long[] range) {
        try {
            NetworkStats.Bucket b = nsm.querySummaryForDevice(wifi ? ConnectivityManager.TYPE_WIFI : ConnectivityManager.TYPE_MOBILE,
                    null, range[0], range[1]);
            return b == null ? -1 : b.getRxBytes() + b.getTxBytes();
        } catch (Exception e) { // SecurityException, RemoteException
            Log.w(TAG, "Data usage query failed", e);
            return -1;
        }
    }

    private static void dataUsage(Conversation c, PhoneCommand cmd) {
        Context ctx = c.context();
        if (!hasUsageAccess(ctx)) {
            c.launchAndEnd(start(ctx, new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)),
                    c.t("டேட்டா பயன்பாட்டைப் பார்க்க \"Usage access\" அனுமதி தேவை. திறக்கும் திரையில் Jarvis-ஐ இயக்கி, மீண்டும் கேளுங்கள்.",
                            "To see your data usage I need Usage access. Turn it on for Jarvis on the screen I'm opening, then ask me again."));
            return;
        }
        NetworkStatsManager nsm = ctx.getSystemService(NetworkStatsManager.class);
        if (nsm == null) {
            c.reply(c.t("மன்னிக்கவும், டேட்டா கணக்கைப் பார்க்க முடியவில்லை.", "Sorry, I couldn't read the data usage on this phone."));
            return;
        }
        String kind = cmd.wifi ? c.t("வைஃபை", "Wi-Fi") : c.t("மொபைல் டேட்டா", "mobile data");
        long now = System.currentTimeMillis();
        IO.execute(() -> {
            String text;
            if (cmd.period == null) {
                long today = usage(nsm, cmd.wifi, range(PhoneCommand.Period.TODAY, now));
                long month = usage(nsm, cmd.wifi, range(PhoneCommand.Period.MONTH, now));
                text = today < 0 || month < 0 ? null
                        : c.t("இன்று " + PhoneText.bytes(c, today) + " " + kind + " பயன்படுத்தியுள்ளீர்கள்; இந்த மாதம் மொத்தம் " + PhoneText.bytes(c, month) + ".",
                        "You've used " + PhoneText.bytes(c, today) + " of " + kind + " today, and " + PhoneText.bytes(c, month) + " this month.");
            } else {
                long used = usage(nsm, cmd.wifi, range(cmd.period, now));
                String when = PhoneText.periodName(c, cmd.period);
                text = used < 0 ? null : c.t(when + " " + PhoneText.bytes(c, used) + " " + kind + " பயன்படுத்தியுள்ளீர்கள்.",
                        "You've used " + PhoneText.bytes(c, used) + " of " + kind + " " + when + ".");
            }
            String reply = text != null ? text : c.t("மன்னிக்கவும், டேட்டா கணக்கைப் பார்க்க முடியவில்லை.", "Sorry, I couldn't read the data usage just now.");
            MainThread.get().post(() -> c.reply(reply));
        });
    }

    // ------------------------------------------------------------------ clipboard

    private static ClipboardManager clipboard(Context ctx) {
        return ctx.getSystemService(ClipboardManager.class);
    }

    private static boolean copy(Context ctx, String label, String text) {
        ClipboardManager cm = clipboard(ctx);
        if (cm == null || text == null || text.isEmpty()) return false;
        try {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Copy failed", e);
            return false;
        }
    }

    private static void clipRead(Conversation c) {
        Context ctx = c.context();
        ClipboardManager cm = clipboard(ctx);
        CharSequence text = null;
        try {
            ClipData clip = cm == null ? null : cm.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) text = clip.getItemAt(0).coerceToText(ctx);
        } catch (RuntimeException e) {
            Log.w(TAG, "Clipboard read failed", e);
        }
        String t = text == null ? "" : PhoneText.clipForSpeech(text.toString(), 400);
        if (t.isEmpty()) {
            c.reply(c.t("கிளிப்போர்டு காலியாக இருக்கிறது, அல்லது Android அதை மறைக்கிறது. Jarvis-ஐத் திறந்து வைத்து மீண்டும் கேளுங்கள்.",
                    "I can't see anything on the clipboard. Either it's empty, or Android is keeping it private because another app is in front. Open Jarvis and ask again."));
            return;
        }
        c.reply(c.t("கிளிப்போர்டில் இருப்பது: ", "Your clipboard says: ") + t);
    }

    private static void clipClear(Conversation c) {
        ClipboardManager cm = clipboard(c.context());
        try {
            if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) cm.clearPrimaryClip();
            else if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("", ""));
            c.reply(c.t("கிளிப்போர்டு காலி செய்யப்பட்டது.", "Done, the clipboard is clear."));
        } catch (RuntimeException e) {
            c.reply(c.t("மன்னிக்கவும், காலி செய்ய முடியவில்லை.", "Sorry, I couldn't clear it."));
        }
    }

    /** The last thing Jarvis said before this command, or null. */
    static String lastReply(List<ConversationLog.Line> lines) {
        for (int i = lines.size() - 1; i >= 0; i--) {
            ConversationLog.Line l = lines.get(i);
            if (!l.fromUser && l.text != null && !l.text.trim().isEmpty()) return l.text.trim();
        }
        return null;
    }

    private static void copyReply(Conversation c) {
        Context ctx = c.context();
        String last = lastReply(ConversationLog.lines(ctx));
        if (last == null) {
            c.reply(c.t("நகலெடுக்க இன்னும் நான் எதுவும் சொல்லவில்லை.", "I haven't said anything yet that I could copy."));
            return;
        }
        c.reply(copy(ctx, "Jarvis", last) ? c.t("நகலெடுத்துவிட்டேன்; எங்கு வேண்டுமானாலும் paste செய்யலாம்.", "Copied. It's ready to paste wherever you like.")
                : c.t("மன்னிக்கவும், நகலெடுக்க முடியவில்லை.", "Sorry, I couldn't copy that."));
    }

    private static void copyNumber(Conversation c) {
        Context ctx = c.context();
        String n = OwnerProfile.mobile(ctx);
        if (n == null || n.isEmpty()) {
            c.reply(c.t("உங்கள் எண் எனக்கு இன்னும் தெரியாது. \"என் மொபைல் எண் ...\" என்று சொல்லுங்கள், நினைவில் வைத்துக்கொள்கிறேன்.",
                    "I don't have your number yet. Tell me \"my mobile number is\" followed by it, and I'll remember."));
            return;
        }
        c.reply(copy(ctx, "Mobile number", n) ? c.t("உங்கள் எண் " + n + " நகலெடுக்கப்பட்டது.", "Copied your number, " + n + ".")
                : c.t("மன்னிக்கவும், நகலெடுக்க முடியவில்லை.", "Sorry, I couldn't copy it."));
    }

    private static void copyLocation(Conversation c) {
        Context ctx = c.context();
        c.progress(c.t("இருப்பிடத்தைப் பார்க்கிறேன்…", "Getting your location…"), null);
        IO.execute(() -> {
            LocationFix fix = bestFix(ctx);
            MainThread.get().post(() -> {
                if (fix == null) {
                    boolean off = Boolean.FALSE.equals(state(ctx, PhoneCommand.Toggle.LOCATION));
                    c.reply(off ? c.t("லொகேஷன் அணைந்துள்ளது. \"turn on location\" என்று சொல்லுங்கள், பிறகு மீண்டும் கேளுங்கள்.",
                                    "Location is off, so I can't tell where you are. Say \"turn on location\", then ask me again.")
                            : c.t("மன்னிக்கவும், இப்போது இருப்பிடம் கிடைக்கவில்லை.", "Sorry, I couldn't get a location fix just now."));
                    return;
                }
                if (!copy(ctx, "My location", fix.mapsLink())) {
                    c.reply(c.t("மன்னிக்கவும், நகலெடுக்க முடியவில்லை.", "Sorry, I couldn't copy it."));
                    return;
                }
                long age = System.currentTimeMillis() - fix.timeMs;
                String text = c.t("உங்கள் இருப்பிடத்தின் Maps இணைப்பை நகலெடுத்துவிட்டேன்; எங்கும் paste செய்யலாம்.",
                        "Copied a Maps link to where you are. Paste it into any chat.");
                if (age > FRESH_MS) {
                    long min = age / 60_000L;
                    text += min < 120 ? c.t(" இது " + min + " நிமிடங்களுக்கு முந்தைய இடம்.", " It's from " + min + " minutes ago.")
                            : c.t(" இது சில மணி நேரத்துக்கு முந்தைய இடம்.", " It's from a few hours ago, though.");
                }
                c.reply(text);
            });
        });
    }

    /** Newest of the phone's last known fixes and the shared cache; no new fix is requested. */
    private static LocationFix bestFix(Context ctx) {
        LocationFix best = null;
        try {
            best = LocationCache.last(ctx);
        } catch (RuntimeException e) {
            Log.w(TAG, "Location cache unavailable", e);
        }
        boolean fine = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        LocationManager lm = ctx.getSystemService(LocationManager.class);
        if (lm == null || !(fine || coarse)) return best;
        for (String provider : new String[] {"fused", LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER}) {
            try {
                Location l = lm.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getTime() > best.timeMs)) {
                    best = new LocationFix(l.getLatitude(), l.getLongitude(), l.getAccuracy(), l.getTime());
                }
            } catch (RuntimeException ignored) {
                // Provider missing or permission revoked.
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ cab & food

    private static void openOneOf(Conversation c, String[][] table, PhoneCommand cmd, boolean cab) {
        Context ctx = c.context();
        Map<String, String> installed = PhoneApps.installed(ctx, table);
        String[] named = PhoneApps.named(table, cmd.app);
        if (named != null) {
            if (installed.containsKey(named[0])) {
                openService(c, named[0], named[1], cmd.target, cab);
                return;
            }
            if (installed.isEmpty()) {
                offerStore(c, named[0]);
                return;
            }
            List<String> names = PhoneApps.names(installed);
            if (names.size() == 1) {
                String only = names.get(0);
                PhoneFlows.confirm(c, true, c.t(named[0] + " உங்கள் போனில் இல்லை. " + only + " திறக்கட்டுமா?",
                        named[0] + " isn't installed. Shall I open " + only + " instead?"), () -> openService(c, only, installed.get(only), cmd.target, cab));
                return;
            }
            PhoneFlows.pick(c, c.t(named[0] + " உங்கள் போனில் இல்லை. " + PhoneText.orList(c, names) + "?",
                    named[0] + " isn't installed. Shall I use " + PhoneText.orList(c, names) + "?"),
                    names, n -> openService(c, n, installed.get(n), cmd.target, cab));
            return;
        }
        if (installed.isEmpty()) {
            offerStore(c, cab ? "Uber" : "Swiggy");
            return;
        }
        List<String> names = PhoneApps.names(installed);
        if (names.size() == 1) {
            openService(c, names.get(0), installed.get(names.get(0)), cmd.target, cab);
            return;
        }
        String q = cab ? c.t(PhoneText.orList(c, names) + " — எதில் புக் செய்யட்டும்?", "Sure. Which one: " + PhoneText.orList(c, names) + "?")
                : c.t(PhoneText.orList(c, names) + " — எதில் ஆர்டர் செய்யலாம்?", "Sure. Which one: " + PhoneText.orList(c, names) + "?");
        PhoneFlows.pick(c, q, names, n -> openService(c, n, installed.get(n), cmd.target, cab));
    }

    private static void openService(Conversation c, String name, String pkg, String target, boolean cab) {
        Context ctx = c.context();
        boolean copied = !target.isEmpty() && copy(ctx, cab ? "Drop location" : "Search", target);
        boolean opened = false;
        if (cab && "Uber".equals(name) && !target.isEmpty()) {
            Intent deep = new Intent(Intent.ACTION_VIEW, Uri.parse("uber://?action=setPickup&pickup=my_location&dropoff[formatted_address]="
                    + Uri.encode(target))).setPackage(pkg);
            opened = start(ctx, deep);
        }
        if (!opened) {
            Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
            opened = launch != null && start(ctx, launch);
        }
        String text;
        if (cab) {
            text = copied ? c.t(name + " திறக்கிறேன். \"" + target + "\" நகலெடுத்துள்ளேன்; இறங்குமிடமாக paste செய்யுங்கள். பயணம் இனிதாகட்டும்!",
                    "Opening " + name + ". I've copied \"" + target + "\" so you can paste it as the drop. Have a good ride!")
                    : c.t(name + " திறக்கிறேன். பயணம் இனிதாகட்டும்!", "Opening " + name + ". Have a good ride!");
        } else {
            text = copied ? c.t(name + " திறக்கிறேன். \"" + target + "\" நகலெடுத்துள்ளேன்; தேடலில் paste செய்யுங்கள். நல்ல சாப்பாடு!",
                    "Opening " + name + ". I've copied \"" + target + "\" for the search box. Enjoy your meal!")
                    : c.t(name + " திறக்கிறேன். நல்ல சாப்பாடு!", "Opening " + name + ". Enjoy your meal!");
        }
        c.launchAndEnd(opened, text);
    }

    private static void offerStore(Conversation c, String app) {
        Context ctx = c.context();
        PhoneFlows.confirm(c, true, c.t(app + " உங்கள் போனில் இல்லை. Play Store-இல் திறக்கட்டுமா?",
                app + " isn't on your phone. Shall I open it in the Play Store?"), () -> {
            String q = Uri.encode(app);
            boolean ok = startFirst(ctx, new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + q)),
                    new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=" + q + "&c=apps")));
            c.launchAndEnd(ok, c.t("Play Store திறக்கப்பட்டது.", "Here it is in the Play Store."));
        });
    }

    // ------------------------------------------------------------------ downloads

    private static void downloads(Conversation c) {
        Context ctx = c.context();
        boolean ok = startFirst(ctx, new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS),
                ctx.getPackageManager().getLaunchIntentForPackage("com.sec.android.app.myfiles"),
                ctx.getPackageManager().getLaunchIntentForPackage("com.google.android.apps.nbu.files"));
        c.launchAndEnd(ok, c.t("உங்கள் பதிவிறக்கங்கள் இதோ.", "Here are your downloads."));
    }
}
