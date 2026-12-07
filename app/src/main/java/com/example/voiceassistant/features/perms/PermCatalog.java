package com.example.voiceassistant.features.perms;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Every permission Jarvis can use, grouped, with the one-line reason for each and the order the special ones are walked through.
 * Pure: the Android version decides which items exist, and a {@link Probe} says what is already granted.
 */
public final class PermCatalog {
    private PermCatalog() {}

    /** Live status, supplied by the phone (and by tests). */
    public interface Probe {
        boolean granted(PermItem item);
    }

    /** An item and whether it is on right now. */
    public static final class Row {
        public final PermItem item;
        public final boolean granted;

        Row(PermItem item, boolean granted) {
            this.item = item;
            this.granted = granted;
        }
    }

    // item ids
    public static final String MIC = "mic", CONTACTS = "contacts", PHONE = "phone", CALLLOG = "calllog", SMS = "sms", CALENDAR = "calendar",
            LOCATION = "location", CAMERA = "camera", NOTIFICATIONS = "notifications", NEARBY = "nearby", AUDIO = "audio",
            PHOTOS = "photos", ACTIVITY = "activity", ACCESSIBILITY = "accessibility", LISTENER = "listener", USAGE = "usage",
            OVERLAY = "overlay", BATTERY = "battery", ALARMS = "alarms", FULLSCREEN = "fullscreen", DND = "dnd",
            DIALER = "dialer", SCREENING = "screening";

    /** The order the Settings-only items are walked through (the most useful first, the owner's-choice roles last). */
    static final String[] SPECIAL_ORDER = {USAGE, OVERLAY, BATTERY, ALARMS, FULLSCREEN, DND, DIALER, SCREENING};

    private static final String G_BASIC = "Hearing and speaking", G_PEOPLE = "People and calls", G_MSG = "Messages and diary",
            G_AROUND = "Around you", G_SCREEN = "Screen and notifications", G_ALIVE = "Keeping Jarvis running", G_ROLES = "Phone roles";

    private static PermItem rt(String id, String group, String te, String tt, String we, String wt, boolean rec, String... perms) {
        return new PermItem(id, PermItem.Kind.RUNTIME, group, te, tt, we, wt, rec, perms);
    }

    private static PermItem sp(String id, String group, String te, String tt, String we, String wt, boolean rec) {
        return new PermItem(id, PermItem.Kind.SPECIAL, group, te, tt, we, wt, rec);
    }

    /** Every item that exists on this Android version ({@code sdk} is Build.VERSION.SDK_INT), in the order shown. */
    public static List<PermItem> items(int sdk) {
        List<PermItem> l = new ArrayList<>();
        l.add(rt(MIC, G_BASIC, "Microphone", "மைக்", "Hear you say Hey Jarvis and your commands", "நீங்கள் சொல்வதைக் கேட்க",
                true, "android.permission.RECORD_AUDIO"));
        if (sdk >= 33) {
            l.add(rt(NOTIFICATIONS, G_BASIC, "Show notices", "அறிவிப்புகள்", "Reminders, alerts and the Jarvis status notice",
                    "நினைவூட்டல்கள், எச்சரிக்கைகள்", true, "android.permission.POST_NOTIFICATIONS"));
        }
        l.add(rt(CONTACTS, G_PEOPLE, "Contacts", "தொடர்புகள்", "Find names and numbers, save a new contact, birthdays",
                "பெயர்கள், எண்கள், பிறந்தநாள்கள்", true, "android.permission.READ_CONTACTS", "android.permission.WRITE_CONTACTS"));
        l.add(rt(PHONE, G_PEOPLE, "Phone calls", "அழைப்புகள்", "Call someone, answer or reject a ringing call, know when the phone rings",
                "அழைக்க, அழைப்பை எடுக்க/நிராகரிக்க", true, "android.permission.CALL_PHONE", "android.permission.READ_PHONE_STATE",
                "android.permission.ANSWER_PHONE_CALLS", "android.permission.READ_PHONE_NUMBERS"));
        l.add(rt(CALLLOG, G_PEOPLE, "Call history", "அழைப்பு வரலாறு", "Who called, missed calls, call back",
                "யார் அழைத்தார், தவறிய அழைப்புகள்", true, "android.permission.READ_CALL_LOG"));
        l.add(rt(SMS, G_MSG, "Text messages", "குறுஞ்செய்திகள்", "Bills, bank balances and deliveries from SMS; SOS and find-my-phone texts",
                "SMS இல் பில், இருப்பு; SOS", true, "android.permission.READ_SMS", "android.permission.SEND_SMS",
                "android.permission.RECEIVE_SMS"));
        l.add(rt(CALENDAR, G_MSG, "Calendar", "நாட்காட்டி", "Your day's plan and adding events", "இன்றைய திட்டம், நிகழ்வுகள் சேர்க்க",
                true, "android.permission.READ_CALENDAR", "android.permission.WRITE_CALENDAR"));
        l.add(rt(LOCATION, G_AROUND, "Location", "இருப்பிடம்", "Where am I, nearby places, SOS location, Wi-Fi name",
                "நான் எங்கே, அருகிலுள்ளவை, SOS", true, "android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION"));
        l.add(rt(CAMERA, G_AROUND, "Camera", "கேமரா", "Scan QR codes and read text", "QR ஸ்கேன், எழுத்து வாசிப்பு",
                true, "android.permission.CAMERA"));
        if (sdk >= 31) {
            l.add(rt(NEARBY, G_AROUND, "Nearby devices", "அருகிலுள்ள சாதனங்கள்", "Car Bluetooth reminders and driving mode",
                    "கார் புளூடூத் நினைவூட்டல்", true, "android.permission.BLUETOOTH_CONNECT"));
        }
        if (sdk >= 33) {
            l.add(rt(AUDIO, G_AROUND, "Music and audio", "இசை", "Play songs from your phone", "போனிலுள்ள பாடல்களை இயக்க",
                    true, "android.permission.READ_MEDIA_AUDIO"));
            l.add(rt(PHOTOS, G_AROUND, "Photos", "படங்கள்", "Find photos by date, read a picture", "தேதிப்படி படங்கள்",
                    true, "android.permission.READ_MEDIA_IMAGES"));
        } else {
            l.add(rt(PHOTOS, G_AROUND, "Photos and files", "படங்கள்", "Find photos by date, read a picture", "தேதிப்படி படங்கள்",
                    true, "android.permission.READ_EXTERNAL_STORAGE"));
        }
        if (sdk >= 29) {
            l.add(rt(ACTIVITY, G_AROUND, "Physical activity", "உடல் செயல்பாடு", "Step count", "படி எண்ணிக்கை",
                    true, "android.permission.ACTIVITY_RECOGNITION"));
        }
        l.add(new PermItem(ACCESSIBILITY, PermItem.Kind.SECURE, G_SCREEN, "Screen reading", "திரை வாசிப்பு",
                "Read and tap in other apps (WhatsApp, mail, shopping); steps aside for payment apps", "பிற ஆப்களில் படிக்க, தட்ட", true));
        l.add(new PermItem(LISTENER, PermItem.Kind.SECURE, G_SCREEN, "Notification access", "அறிவிப்பு அணுகல்",
                "See new messages and alerts so Jarvis can tell you and keep your message record", "புதிய செய்திகளைப் பார்க்க", true));
        l.add(sp(USAGE, G_SCREEN, "Usage access", "பயன்பாட்டு அணுகல்", "Screen time, and knowing when a payment app has closed so screen reading can return",
                "திரை நேரம்; பணம் செலுத்தும் ஆப் மூடியதை அறிய", true));
        l.add(sp(OVERLAY, G_SCREEN, "Display over other apps", "பிற ஆப்கள் மேல் காட்சி", "The floating bubble and pop-up cards",
                "மிதக்கும் பட்டன், கார்டுகள்", true));
        l.add(sp(BATTERY, G_ALIVE, "Battery: unrestricted", "பேட்டரி: கட்டுப்பாடு இல்லை", "Stops the phone putting Jarvis to sleep",
                "ஜார்விஸ் தூங்காமல் இருக்க", true));
        if (sdk >= 31) {
            l.add(sp(ALARMS, G_ALIVE, "Alarms and reminders on time", "சரியான நேர நினைவூட்டல்", "Reminders and alarms ring at the exact minute",
                    "நினைவூட்டல்கள் சரியான நேரத்தில்", true));
        }
        if (sdk >= 34) {
            l.add(sp(FULLSCREEN, G_ALIVE, "Full-screen alerts", "முழுத்திரை எச்சரிக்கை", "Show an incoming call or alarm over the lock screen",
                    "பூட்டுத் திரையில் அழைப்பு, அலாரம்", true));
        }
        l.add(sp(DND, G_ALIVE, "Do Not Disturb access", "தொந்தரவு செய்யாதே அணுகல்", "Switch Do Not Disturb on and off for you",
                "தொந்தரவு செய்யாதே இயக்க/நிறுத்த", false));
        l.add(sp(DIALER, G_ROLES, "Default phone app", "இயல்புநிலை போன் ஆப்", "Jarvis shows and answers calls itself. Your choice: the Samsung phone app works too",
                "ஜார்விஸ் அழைப்புகளைக் காட்டி எடுக்கும். விருப்பம்", false));
        l.add(sp(SCREENING, G_ROLES, "Call screening app", "அழைப்பு வடிகட்டி", "Spam and unknown-caller checks before the phone rings. Your choice",
                "ஸ்பேம் அழைப்புகளைச் சரிபார்க்க. விருப்பம்", false));
        return l;
    }

    /** The items with their live status. */
    public static List<Row> rows(int sdk, Probe probe) {
        List<Row> rows = new ArrayList<>();
        for (PermItem i : items(sdk)) {
            boolean g = false;
            try {
                g = probe != null && probe.granted(i);
            } catch (RuntimeException e) {
                g = false;
            }
            rows.add(new Row(i, g));
        }
        return rows;
    }

    /** How many items are off. */
    public static int offCount(List<Row> rows) {
        int n = 0;
        for (Row r : rows) if (!r.granted) n++;
        return n;
    }

    /** The ids ticked from the start: the recommended items that are not already on. */
    public static Set<String> defaultTicks(List<Row> rows) {
        Set<String> ids = new LinkedHashSet<>();
        for (Row r : rows) if (r.item.recommended && !r.granted) ids.add(r.item.id);
        return ids;
    }
}
