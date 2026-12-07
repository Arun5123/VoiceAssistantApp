package com.example.voiceassistant.features.guard;

import android.app.KeyguardManager;
import android.content.Context;

/**
 * What the safety flows say when they open the dialer. On a locked phone the dialer starts behind the keyguard (or Android
 * 14+ stops a background start), so "ready on the dialer, press the green button" would be untrue: the person is told to
 * unlock, and for 112 to use the lock screen's own Emergency call button. Never dials.
 */
public final class SafetyDial {
    private SafetyDial() {}

    /** Test hook: when set, {@link #locked} answers this instead of asking the KeyguardManager. */
    private static volatile Boolean lockedForTest;

    public static void setLockedForTest(Boolean locked) {
        lockedForTest = locked;
    }

    /** Whether the lock screen is showing. False when it cannot be told (a test context, a missing service). */
    public static boolean locked(Context context) {
        Boolean forced = lockedForTest;
        if (forced != null) return forced;
        try {
            KeyguardManager km = context == null ? null : context.getSystemService(KeyguardManager.class);
            return km != null && km.isKeyguardLocked();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** "1930" -> "1 9 3 0": both voices read the digits one by one instead of as a quantity. */
    public static String digits(String number) {
        return number == null ? "" : number.replaceAll("(\\d)(?=\\d)", "$1 ");
    }

    /** The line for a locked phone: [tamil, english]. */
    public static String[] lockedLine(String number) {
        String d = digits(number);
        if ("112".equals(number)) {
            return new String[]{"போன் லாக் ஆகியிருக்கிறது. லாக் ஸ்கிரீனில் மேலே தள்ளி அவசர அழைப்பு பொத்தானைத் தொட்டு " + d + " அழையுங்கள். அல்லது அன்லாக் செய்தால் எண் டயலரில் இருக்கும்.",
                    "Your phone is locked. Swipe up, tap Emergency call on the lock screen and dial " + d + ". Or unlock the phone and the number will be on the dialer."};
        }
        return new String[]{"போன் லாக் ஆகியிருக்கிறது. அன்லாக் செய்தால் " + d + " டயலரில் இருக்கும்; பச்சை பொத்தானை அழுத்துங்கள். திறக்கவில்லை என்றால் " + d + " ஐ நீங்களே அழையுங்கள்.",
                "Your phone is locked. Unlock it and " + d + " will be on the dialer; then press the green button. If it isn't there, dial " + d + " yourself."};
    }
}
