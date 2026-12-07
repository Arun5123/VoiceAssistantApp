package com.example.voiceassistant.features.missed;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.Conversation;

/**
 * The real phone behind {@link MissedFlow.Actions}: runs a Jarvis command, and calls back only
 * after the user said yes (with CALL_PHONE; without it the dialer opens with the number filled in).
 */
final class PhoneActions implements MissedFlow.Actions {

    @Override
    public void run(Conversation c, String command) {
        // Like GreetingFlow's runner: the command is processed now, as if the user had said it.
        if (!VoiceAssistantService.submitText(command)) {
            c.reply(c.t("மன்னிக்கவும், இப்போது அதைச் செய்ய முடியவில்லை. '" + command + "' என்று சொல்லுங்கள்.",
                    "Sorry, I couldn't do that just now. Say \"" + command + "\" and I'll read them."));
        }
    }

    @Override
    public void call(Conversation c, String name, String number) {
        Context ctx = c.context();
        boolean named = name != null && !name.isEmpty();
        boolean direct = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED;
        Intent i = new Intent(direct ? Intent.ACTION_CALL : Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        boolean ok;
        try {
            ctx.startActivity(i);
            ok = true;
        } catch (ActivityNotFoundException | SecurityException e) {
            ok = false;
        }
        // An unknown caller is "that number": ten digits read aloud help no one.
        c.launchAndEnd(ok, direct
                ? (named ? c.t(name + "-ஐ அழைக்கிறேன்.", "Calling " + name + ".") : c.t("அந்த எண்ணை அழைக்கிறேன்.", "Calling that number."))
                : c.t("டயலரில் எண்ணை வைத்தேன்; அழைக்க பச்சை பட்டனை அழுத்துங்கள்.",
                (named ? "I've put " + name + "'s number" : "I've put the number") + " in the dialer. Tap the green button to call."));
    }
}
