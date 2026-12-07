package com.example.voiceassistant.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.example.voiceassistant.features.FeatureHooks;
import com.example.voiceassistant.features.survival.Survival;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ReminderScheduler;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }

        ReminderScheduler.rescheduleAll(context);
        DailyGreetingReceiver.schedule(context);
        FeatureHooks.onBoot(context);

        boolean replaced = Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        // An update stops the service whatever the boot setting says; a reboot only restarts it when asked to.
        boolean wanted = Survival.restartAfterBoot(context, replaced);
        // The exit-reason log is read after every reboot or update; the 15-minute watchdog alarm is booked only
        // when Jarvis is wanted back, so "start on boot" off means no restart and no alert 15 minutes later.
        Survival.onBoot(context, replaced, wanted);
        if (!wanted) {
            return;
        }
        // Android 14+ forbids starting a microphone foreground service from BOOT_COMPLETED or
        // MY_PACKAGE_REPLACED, so there the user gets one clear notification (tap opens the app, which starts it).
        long episode = System.currentTimeMillis();
        Survival.Why why = replaced ? Survival.Why.UPDATED : Survival.Why.BOOT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Survival.notifyStopped(context, why, episode);
        } else if (!VoiceAssistantService.start(context, null)) {
            Survival.notifyStopped(context, why, episode);
        }
    }
}
