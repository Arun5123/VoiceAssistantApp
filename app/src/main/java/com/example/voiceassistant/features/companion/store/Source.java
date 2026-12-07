package com.example.voiceassistant.features.companion.store;

import com.example.voiceassistant.services.NotificationReaderService;

/** Where a saved message came from. */
public enum Source {
    WHATSAPP("WhatsApp", "வாட்ஸ்அப்"),
    WHATSAPP_BUSINESS("WhatsApp Business", "வாட்ஸ்அப் பிசினஸ்"),
    GMAIL("Gmail", "ஜிமெயில்"),
    OTHER_MAIL("other mail", "மற்ற மெயில்"),
    SMS("SMS", "எஸ்எம்எஸ்"),
    OTHER("other apps", "மற்ற ஆப்கள்");

    public final String english;
    public final String tamil;

    Source(String english, String tamil) {
        this.english = english;
        this.tamil = tamil;
    }

    public String label(boolean tamil) {
        return tamil ? this.tamil : english;
    }

    public boolean isWhatsApp() {
        return this == WHATSAPP || this == WHATSAPP_BUSINESS;
    }

    public boolean isMail() {
        return this == GMAIL || this == OTHER_MAIL;
    }

    /** A representative package name, for the importance rules that look at the app. */
    public String packageName() {
        switch (this) {
            case WHATSAPP: return "com.whatsapp";
            case WHATSAPP_BUSINESS: return "com.whatsapp.w4b";
            case GMAIL: return "com.google.android.gm";
            case OTHER_MAIL: return "com.microsoft.office.outlook";
            case SMS: return "com.google.android.apps.messaging";
            default: return "";
        }
    }

    public static Source parse(String name) {
        if (name != null) {
            for (Source s : values()) if (s.name().equals(name)) return s;
        }
        return OTHER;
    }

    /** The source of a notification from this app, or null when its notifications are not messages. */
    public static Source of(String pkg) {
        if (pkg == null) return null;
        switch (pkg) {
            case "com.whatsapp": return WHATSAPP;
            case "com.whatsapp.w4b": return WHATSAPP_BUSINESS;
            case "com.google.android.gm": return GMAIL;
            case "com.microsoft.office.outlook":
            case "com.samsung.android.email.provider":
            case "com.yahoo.mobile.client.android.mail":
            case "com.google.android.gm.lite":
            case "com.fsck.k9":
            case "com.my.mail": return OTHER_MAIL;
            case "com.google.android.apps.messaging":
            case "com.samsung.android.messaging":
            case "com.android.mms":
            case "com.android.messaging": return SMS;
            default:
                try {
                    return NotificationReaderService.isMessagingApp(pkg) ? OTHER : null;
                } catch (RuntimeException | LinkageError e) {
                    return null;
                }
        }
    }
}
