package com.example.voiceassistant.features.comms;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Shared Android plumbing for the comms features: permissions, calling, contact lookup, threads. */
final class CommsActions {
    private CommsActions() {}

    static final Handler MAIN = new Handler(Looper.getMainLooper());
    static final ExecutorService IO = Executors.newSingleThreadExecutor();

    static boolean granted(Context ctx, String permission) {
        return ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED;
    }

    /** Runs {@code work} off the main thread and hands its result back on the main thread. */
    static <T> void background(java.util.concurrent.Callable<T> work, Consumer<T> done, Runnable onError) {
        IO.execute(() -> {
            T result;
            try {
                result = work.call();
            } catch (Exception e) {
                MAIN.post(onError);
                return;
            }
            MAIN.post(() -> done.accept(result));
        });
    }

    /** Confirms, then calls (CALL_PHONE granted) or opens the dialer with the number. */
    static void confirmCall(Conversation c, String name, String number, String question) {
        c.ask(question, reply -> {
            if (c.isYes(reply)) {
                placeCall(c, name, number);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, அழைக்கவில்லை.", "Okay, I won't call."));
                return true;
            }
            return false;
        });
    }

    static void placeCall(Conversation c, String name, String number) {
        Context ctx = c.context();
        boolean direct = granted(ctx, Manifest.permission.CALL_PHONE);
        Intent intent = new Intent(direct ? Intent.ACTION_CALL : Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // Speak first: once the call starts the audio route belongs to the dialer.
        // Without CALL_PHONE only the dialer opens, so don't claim the call has started.
        String message = direct ? c.t(name + " அவர்களை அழைக்கிறேன்.", "Calling " + name + ".")
                : c.t(name + " அவர்களின் எண்ணுடன் டயலரைத் திறக்கிறேன்; அழைப்பு பட்டனை அழுத்துங்கள்.",
                        "Opening the dialer with " + name + "'s number. Just tap the call button.");
        c.say(message, false, () -> {
            try {
                ctx.startActivity(intent);
            } catch (RuntimeException e) {
                c.reply(c.t("அழைப்பைத் தொடங்க முடியவில்லை.", "Sorry, I couldn't start the call."));
            }
        });
    }

    /** Contact lookup that understands nicknames ("Amma" -> "Lakshmi Kumar"). Call off the main thread. */
    static List<Contact> findContacts(Context ctx, String spoken) {
        if (!ContactHelper.hasPermission(ctx)) return new ArrayList<>();
        String alias = ContactAliases.resolve(ctx, spoken);
        String query = alias != null ? alias : spoken.replaceAll("^(?i)my ", "");
        List<Contact> matches = ContactHelper.findMatches(ctx, query, ConfigManager.getMinSimilarity(ctx));
        if (matches.isEmpty() && alias == null && query.toLowerCase(Locale.ROOT).endsWith("s") && query.length() > 3) {
            // "ravis number": the recogniser dropped the apostrophe.
            matches = ContactHelper.findMatches(ctx, query.substring(0, query.length() - 1), ConfigManager.getMinSimilarity(ctx));
        }
        return matches;
    }

    /** True when the top matches are too close to pick one without asking. */
    static boolean ambiguous(Context ctx, String spoken, List<Contact> matches) {
        if (ContactAliases.resolve(ctx, spoken) != null) return false;
        return ContactHelper.isAmbiguous(ctx, spoken, matches);
    }

    /** Picks the contact the user meant from "the first one", "Ravi Kumar", "second"; null if unclear. */
    static Contact pick(String reply, List<Contact> options) {
        List<String> names = new ArrayList<>();
        for (Contact o : options) names.add(o.getName());
        int i = Names.pick(reply, names);
        return i < 0 ? null : options.get(i);
    }

    /**
     * "Ravi Kumar or Ravi Shankar" style list of the top options. Two contacts saved under the same name would read as
     * "Ravi or Ravi", so a duplicated name gets its last four digits (A11).
     */
    static String optionNames(List<Contact> options, boolean tamil) {
        boolean duplicate = false;
        for (int i = 1; i < options.size(); i++) {
            if (ContactPicker.key(options.get(i).getName()).equals(ContactPicker.key(options.get(0).getName()))) {
                duplicate = true;
                break;
            }
        }
        List<String> names = new ArrayList<>();
        for (Contact o : options) names.add(duplicate ? ContactPicker.hint(o) : o.getName());
        if (names.size() == 1) return names.get(0);
        String last = names.remove(names.size() - 1);
        return String.join(", ", names) + (tamil ? " அல்லது " : " or ") + last;
    }
}
