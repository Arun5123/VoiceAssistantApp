package com.example.voiceassistant.features.payguard;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.FloatingWidgetService;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;

/**
 * Carries out {@link StepAside} plans on the phone. The accessibility service calls {@link #onForeground} on every
 * window change; {@code UpiPayFeature} calls {@link #beforeUpiLaunch} before it opens a UPI app.
 *
 * <p>Steps taken when a payment app comes to the front: the floating bubble is stopped, the Card pop-up is closed,
 * the mic is paused. When it leaves, the mic and the bubble come back. With the step-aside setting on and screen
 * reading on, Jarvis also turns its own accessibility service off and posts "tap to turn it back on". A safety timer
 * puts the mic back after ten minutes, in case the change-back is never seen.
 */
public final class PayGuard {
    private static final String TAG = "PayGuard";
    private static final int NOTIFICATION_ID = 4417;
    /** The mic is never left paused longer than this, whatever the window events say. */
    static final long STALE_PAUSE_MS = 10 * 60_000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** The payment package we are stepping aside for, or null. Main thread only. */
    private static String activePay;
    /** The last package that came to the front (not Jarvis, not the keyboard). */
    private static String lastPackage;
    private static Context appContext;
    private static final Runnable SAFETY_RESUME = PayGuard::safetyResume;

    private PayGuard() {}

    /** Called on the main thread from the accessibility service for each window-state change. Never throws. */
    public static void onForeground(Context context, String pkg) {
        try {
            if (context == null) return;
            appContext = context.getApplicationContext();
            String own = context.getPackageName();
            boolean ignorable = StepAside.isIgnorable(pkg, own);
            if (!ignorable) lastPackage = pkg;
            if (!ignorable) com.example.voiceassistant.features.billcards.PayLastUsed.noteForeground(context, pkg);
            com.example.voiceassistant.features.neverread.UpiHandlers.ensure(context); // once: UPI pay-link handlers on the phone
            java.util.Set<String> user = PayGuardPrefs.userPackages(context);
            com.example.voiceassistant.features.neverread.NeverRead.setUserPackages(user); // owner-added apps are never read either
            boolean payApp = !ignorable && PayApps.isPaymentApp(pkg, user);
            StepAside.Plan plan = StepAside.onWindow(activePay, pkg, payApp, ignorable,
                    PayGuardPrefs.isStepAside(context), AssistantAccessibilityService.isEnabled(context));
            apply(context, plan);
        } catch (RuntimeException e) {
            Log.w(TAG, "onForeground: " + e.getClass().getSimpleName());
        }
    }

    /** Called by UpiPayFeature just before it opens a UPI app. {@code pkg} is null for the app chooser. Never throws. */
    public static void beforeUpiLaunch(Context context, String pkg, String label) {
        try {
            if (context == null) return;
            appContext = context.getApplicationContext();
            StepAside.Plan plan = StepAside.beforeUpi(activePay, pkg, label,
                    PayGuardPrefs.isStepAside(context), AssistantAccessibilityService.isEnabled(context));
            apply(context, plan);
        } catch (RuntimeException e) {
            Log.w(TAG, "beforeUpiLaunch: " + e.getClass().getSimpleName());
        }
    }

    /** True while Jarvis has stepped aside for a payment app: the floating bubble must not come back meanwhile. */
    public static boolean isStepping() {
        return activePay != null;
    }

    /** The last app in front (the one the owner means by "that app"), or null. */
    public static String lastPackage() {
        return lastPackage;
    }

    /** The facts for "why can't I pay": read from settings, never throws. */
    public static PayChecklist.Facts facts(Context context, String appName) {
        boolean dev = false;
        boolean usb = false;
        boolean overlay = false;
        boolean bubble = false;
        boolean accessibility = false;
        try {
            dev = Settings.Global.getInt(context.getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
            usb = Settings.Global.getInt(context.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1;
            overlay = Settings.canDrawOverlays(context);
            bubble = ConfigManager.isFloatingWidgetEnabled(context);
            accessibility = AssistantAccessibilityService.isEnabled(context);
        } catch (RuntimeException e) {
            Log.w(TAG, "facts: " + e.getClass().getSimpleName());
        }
        return new PayChecklist.Facts(accessibility, overlay, bubble, dev, usb,
                PayGuardPrefs.isStepAside(context), appName);
    }

    private static void apply(Context context, StepAside.Plan plan) {
        if (plan.action == StepAside.Action.NONE) return;
        if (plan.action == StepAside.Action.ENTER) {
            activePay = plan.payPackage;
            if (plan.hideOverlays) {
                stopBubble(context);
                dismissCards();
            }
            if (plan.pauseMic) VoiceAssistantService.suspendListening();
            MAIN.removeCallbacks(SAFETY_RESUME);
            MAIN.postDelayed(SAFETY_RESUME, STALE_PAUSE_MS);
            Log.i(TAG, "stepped aside for " + plan.payLabel);
            if (plan.disableSelf) {
                android.accessibilityservice.AccessibilityService service = AssistantAccessibilityService.service();
                if (service != null) service.disableSelf();
            }
            if (plan.notifyTurnBack) {
                boolean auto = AutoReenable.start(context);
                postTurnBackNotice(context, plan.payLabel, auto);
            }
            return;
        }
        // LEAVE
        activePay = null;
        AutoReenable.stop(); // screen reading is on (the owner turned it back on) or was never off
        MAIN.removeCallbacks(SAFETY_RESUME);
        if (plan.resumeMic) VoiceAssistantService.resumeListening();
        restoreBubble(context);
        Log.i(TAG, "back from payment app");
    }

    /**
     * The watcher turned screen reading back on: no window event will say the payment app left (screen reading was off), so end the
     * step-aside here, then replace the tap notice with a short "back on" one. Main thread.
     */
    static void afterAutoReenable(Context context) {
        try {
            if (activePay != null) {
                activePay = null;
                MAIN.removeCallbacks(SAFETY_RESUME);
                VoiceAssistantService.resumeListening();
                restoreBubble(context);
            }
            postBackOnNotice(context);
        } catch (RuntimeException e) {
            Log.w(TAG, "afterAutoReenable: " + e.getClass().getSimpleName());
        }
    }

    private static void safetyResume() {
        if (activePay == null) return;
        activePay = null;
        VoiceAssistantService.resumeListening();
        if (appContext != null) restoreBubble(appContext);
    }

    private static void stopBubble(Context context) {
        try {
            context.stopService(new Intent(context, FloatingWidgetService.class));
        } catch (RuntimeException e) {
            Log.w(TAG, "stop bubble: " + e.getClass().getSimpleName());
        }
    }

    private static void restoreBubble(Context context) {
        try {
            if (ConfigManager.isFloatingWidgetEnabled(context) && Settings.canDrawOverlays(context)) {
                context.startService(new Intent(context, FloatingWidgetService.class));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "restore bubble: " + e.getClass().getSimpleName());
        }
    }

    /**
     * Closes the Card pop-up. CardWindow is package-private, so this goes through features.cards.CardDismiss (added by
     * the NEEDS edit for batch 14); until that class exists this does nothing.
     */
    private static void dismissCards() {
        try {
            com.example.voiceassistant.features.cards.CardDismiss.dismissForPayments();
        } catch (RuntimeException e) {
            Log.w(TAG, "cards not dismissed: " + e.getClass().getSimpleName());
        }
    }

    @SuppressLint("MissingPermission")
    private static void postBackOnNotice(Context context) {
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID,
                    new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_ALERTS)
                            .setSmallIcon(R.drawable.ic_mic)
                            .setContentTitle("Screen reading back on")
                            .setTimeoutAfter(6_000L)
                            .setAutoCancel(true)
                            .build());
        } catch (RuntimeException e) {
            Log.w(TAG, "back-on notice: " + e.getClass().getSimpleName());
        }
    }

    @SuppressLint("MissingPermission")
    private static void postTurnBackNotice(Context context, String label, boolean auto) {
        try {
            Intent settings = AssistantAccessibilityService.settingsIntent();
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent open = PendingIntent.getActivity(context, 0, settings,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID,
                    new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_ALERTS)
                            .setSmallIcon(R.drawable.ic_mic)
                            .setContentTitle("Jarvis paused screen reading so " + label + " can take payment")
                            .setContentText(auto ? "It comes back on by itself when the payment app is closed. Or tap to turn it on now."
                                    : "Tap to turn it back on.")
                            .setContentIntent(open)
                            .setAutoCancel(true)
                            .build());
        } catch (RuntimeException e) {
            Log.w(TAG, "notice: " + e.getClass().getSimpleName());
        }
    }
}
