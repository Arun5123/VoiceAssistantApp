package com.example.voiceassistant.features.inbox;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The apps Jarvis can go through, how the user names them, and their packages (first installed
 * one wins: Google Messages, then Samsung Messages).
 */
enum InboxApp {
    WHATSAPP("WhatsApp", "வாட்ஸ்அப்", false, "whatsapp|whats app|wats app|வாட்ஸ்\\s?அப்|வாட்சப்", "com.whatsapp"),
    WHATSAPP_BUSINESS("WhatsApp Business", "வாட்ஸ்அப் பிசினஸ்", false, "whatsapp business|whats app business|வாட்ஸ்அப் பிசினஸ்",
            "com.whatsapp.w4b"),
    TELEGRAM("Telegram", "டெலிகிராம்", false, "telegram|டெலிகிராம்", "org.telegram.messenger", "org.telegram.messenger.web"),
    GMAIL("Gmail", "ஜிமெயில்", true, "gmail|g mail|google mail|ஜிமெயில்", "com.google.android.gm"),
    MESSAGES("Messages", "மெசேஜஸ்", false,
            "sms|smses|text messages|messages app|message app|my texts|google messages|samsung messages|எஸ்எம்எஸ்|குறுஞ்செய்தி",
            "com.google.android.apps.messaging", "com.samsung.android.messaging"),
    OUTLOOK("Outlook", "அவுட்லுக்", true, "outlook|out look|அவுட்லுக்", "com.microsoft.office.outlook"),
    INSTAGRAM("Instagram", "இன்ஸ்டாகிராம்", false, "instagram|insta|இன்ஸ்டாகிராம்|இன்ஸ்டா", "com.instagram.android"),
    TEAMS("Teams", "டீம்ஸ்", false, "microsoft teams|teams|டீம்ஸ்", "com.microsoft.teams");

    final String english;
    final String tamil;
    /** Mail apps: rows are emails, replies go through the app's Reply screen. */
    final boolean email;
    final Pattern spoken;
    final String[] packages;

    InboxApp(String english, String tamil, boolean email, String spoken, String... packages) {
        this.english = english;
        this.tamil = tamil;
        this.email = email;
        this.spoken = Pattern.compile("(?:^|\\b|\\s)(?:" + spoken + ")(?:\\b|\\s|$)");
        this.packages = packages;
    }

    String label(boolean inTamil) {
        return inTamil ? tamil : english;
    }

    /** What one item is called: "chat", "email", "message". */
    String unit(boolean plural) {
        if (email) return plural ? "emails" : "email";
        if (this == MESSAGES) return plural ? "messages" : "message";
        return plural ? "chats" : "chat";
    }

    /** The app named in {@code text} (WhatsApp Business before WhatsApp), or null. */
    static InboxApp find(String text) {
        if (text == null) return null;
        String s = text.toLowerCase(Locale.ROOT);
        if (WHATSAPP_BUSINESS.spoken.matcher(s).find()) return WHATSAPP_BUSINESS;
        for (InboxApp app : values()) {
            if (app != WHATSAPP_BUSINESS && app.spoken.matcher(s).find()) return app;
        }
        return null;
    }

    static InboxApp ofPackage(String pkg) {
        if (pkg == null) return null;
        for (InboxApp app : values()) for (String p : app.packages) if (p.equals(pkg)) return app;
        return null;
    }
}
