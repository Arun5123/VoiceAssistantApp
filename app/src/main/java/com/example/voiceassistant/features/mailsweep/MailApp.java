package com.example.voiceassistant.features.mailsweep;

import com.example.voiceassistant.features.companion.store.Source;

/** The mail apps the sweep opens, in the order it visits them. */
public enum MailApp {
    GMAIL("Gmail", "ஜிமெயில்", "com.google.android.gm", Source.GMAIL),
    OUTLOOK("Outlook", "அவுட்லுக்", "com.microsoft.office.outlook", Source.OTHER_MAIL);

    public final String english;
    public final String tamil;
    public final String pkg;
    public final Source source;

    MailApp(String english, String tamil, String pkg, Source source) {
        this.english = english;
        this.tamil = tamil;
        this.pkg = pkg;
        this.source = source;
    }

    public String label(boolean inTamil) {
        return inTamil ? tamil : english;
    }
}
