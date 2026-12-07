package com.example.voiceassistant.assist;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.Telephony;
import android.telephony.TelephonyManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The messaging apps installed on the phone, and how to open a chat in each with text filled in. */
public final class MessagingApps {
    private static final String TAG = "MessagingApps";

    public enum App {
        WHATSAPP("WhatsApp", "வாட்ஸ்அப்", "com.whatsapp", "whatsapp|வாட்ஸ்அப்|வாட்ஸ்ஆப்|வாட்சப்"),
        WHATSAPP_BUSINESS("WhatsApp Business", "வாட்ஸ்அப் பிசினஸ்", "com.whatsapp.w4b", "business|பிசினஸ்"),
        TELEGRAM("Telegram", "டெலிகிராம்", "org.telegram.messenger", "telegram|டெலிகிராம்"),
        SIGNAL("Signal", "சிக்னல்", "org.thoughtcrime.securesms", "signal|சிக்னல்"),
        TEAMS("Teams", "டீம்ஸ்", "com.microsoft.teams", "teams|team|டீம்ஸ்|டீம்"),
        SMS("SMS", "எஸ்எம்எஸ்", null, "sms|text|message app|messages|எஸ்எம்எஸ்|மெசேஜ்");

        public final String english;
        public final String tamil;
        public final String packageName;
        final String spokenNames;

        App(String english, String tamil, String packageName, String spokenNames) {
            this.english = english;
            this.tamil = tamil;
            this.packageName = packageName;
            this.spokenNames = spokenNames;
        }

        public String label(boolean inTamil) {
            return inTamil ? tamil : english;
        }
    }

    private MessagingApps() {}

    public static List<App> installed(Context context) {
        List<App> out = new ArrayList<>();
        for (App app : App.values()) {
            if (app == App.SMS || context.getPackageManager().getLaunchIntentForPackage(app.packageName) != null) {
                out.add(app);
            }
        }
        return out;
    }

    /** The app named in a spoken reply ("WhatsApp", "டெலிகிராம்", "the second one"), or null. */
    public static App match(String spoken, List<App> options) {
        String s = spoken.toLowerCase(Locale.ROOT);
        String[][] ordinals = {{"first", "one", "1", "முதல்"}, {"second", "two", "2", "இரண்டாவது"}, {"third", "three", "3", "மூன்றாவது"}};
        for (App app : options) {
            if (s.matches(".*(" + app.spokenNames + ").*")) {
                // "whatsapp business" should not pick plain WhatsApp.
                if (app == App.WHATSAPP && options.contains(App.WHATSAPP_BUSINESS) && s.matches(".*(business|பிசினஸ்).*")) {
                    continue;
                }
                return app;
            }
        }
        for (int i = 0; i < Math.min(options.size(), ordinals.length); i++) {
            for (String o : ordinals[i]) if (s.matches(".*\\b" + o + "\\b.*") || s.contains(o) && !o.matches("\\w+")) return options.get(i);
        }
        return null;
    }

    /**
     * Opens a chat with {@code text} filled in. Returns the package that was opened, or null.
     * WhatsApp/Signal/SMS open the person's chat; Teams opens their chat when their email is in
     * contacts; Telegram (and Teams without an email) opens the share sheet to pick the chat.
     */
    public static String openChat(Context context, App app, String phone, String contactId, String text) {
        try {
            switch (app) {
                case WHATSAPP:
                case WHATSAPP_BUSINESS: {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone="
                            + internationalNumber(context, phone) + "&text=" + Uri.encode(text)));
                    i.setPackage(app.packageName);
                    start(context, i);
                    return app.packageName;
                }
                case SIGNAL: {
                    Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone)));
                    i.putExtra("sms_body", text);
                    i.setPackage(app.packageName);
                    start(context, i);
                    return app.packageName;
                }
                case TEAMS: {
                    String email = contactId == null ? null : contactEmail(context, contactId);
                    if (email != null) {
                        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://teams.microsoft.com/l/chat/0/0?users="
                                + Uri.encode(email) + "&message=" + Uri.encode(text)));
                        i.setPackage(app.packageName);
                        start(context, i);
                    } else {
                        share(context, app.packageName, text);
                    }
                    return app.packageName;
                }
                case TELEGRAM:
                    share(context, app.packageName, text);
                    return app.packageName;
                case SMS:
                default: {
                    Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone)));
                    i.putExtra("sms_body", text);
                    start(context, i);
                    return Telephony.Sms.getDefaultSmsPackage(context);
                }
            }
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.e(TAG, "Cannot open " + app + ": " + e.getMessage());
            return null;
        }
    }

    /** True when the app opens the person's chat directly (otherwise the user picks the chat). */
    public static boolean opensChatDirectly(Context context, App app, String contactId) {
        if (app == App.TELEGRAM) return false;
        if (app == App.TEAMS) return contactId != null && contactEmail(context, contactId) != null;
        return true;
    }

    private static void share(Context context, String pkg, String text) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage(pkg);
        start(context, i);
    }

    private static void start(Context context, Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    /** Digits with the country code, as WhatsApp's link expects ("98765 43210" -> "919876543210"). */
    static String internationalNumber(Context context, String phone) {
        String digits = phone.replaceAll("[^0-9+]", "");
        if (digits.startsWith("+")) return digits.substring(1);
        if (digits.startsWith("00")) return digits.substring(2);
        String code = countryCode(context);
        if (digits.startsWith("0")) digits = digits.substring(1);
        return digits.length() <= 10 ? code + digits : digits;
    }

    private static String countryCode(Context context) {
        TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
        String iso = tm == null ? "" : tm.getSimCountryIso();
        switch (iso == null ? "" : iso.toLowerCase(Locale.ROOT)) {
            case "us": case "ca": return "1";
            case "gb": return "44";
            case "ae": return "971";
            case "sa": return "966";
            case "sg": return "65";
            case "my": return "60";
            case "lk": return "94";
            case "au": return "61";
            default: return "91";
        }
    }

    private static String contactEmail(Context context, String contactId) {
        try (Cursor c = context.getContentResolver().query(ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Email.ADDRESS},
                ContactsContract.CommonDataKinds.Email.CONTACT_ID + " = ?", new String[]{contactId}, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (SecurityException e) {
            Log.w(TAG, "No contacts permission");
        }
        return null;
    }
}
