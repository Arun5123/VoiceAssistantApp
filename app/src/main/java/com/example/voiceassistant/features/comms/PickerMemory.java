package com.example.voiceassistant.features.comms;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.models.Contact;

import java.util.Locale;

/**
 * Remembers which contact the user chose for a spoken name ("the Ravi I called yesterday"), so the same question is not
 * asked again for the same name. Only a number is stored, under the name key; a remembered number is used only when it
 * still matches one of today's matches. Clearing it is one call, and "forget the Ravis" style resets happen here too.
 */
public final class PickerMemory {
    private static final String PREFS = "feature_contact_picker";

    private PickerMemory() {}

    public static void remember(Context context, String spoken, Contact chosen) {
        if (context == null || chosen == null) return;
        String number = PhoneDigits.digitsOnly(chosen.getPhoneNumber());
        if (number.isEmpty()) return;
        prefs(context).edit().putString(key(spoken), number).apply();
    }

    /** The number chosen for this spoken name before, or null. */
    public static String recallNumber(Context context, String spoken) {
        if (context == null) return null;
        String value = prefs(context).getString(key(spoken), null);
        return value == null || value.isEmpty() ? null : value;
    }

    public static void forget(Context context, String spoken) {
        if (context == null) return;
        prefs(context).edit().remove(key(spoken)).apply();
    }

    private static String key(String spoken) {
        String k = ContactPicker.key(spoken);
        return "pick_" + (k.isEmpty() ? String.valueOf(spoken).toLowerCase(Locale.ROOT) : k);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
