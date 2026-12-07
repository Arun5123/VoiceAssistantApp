package com.example.voiceassistant.features.safety;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Recognises the Location tile in the quick-settings panel and reads whether it is on, from what
 * the accessibility service sees of a node. Pure Java (unit-tested). Samsung One UI writes tiles
 * like text "Location" with content description "Location, Off" or "Location,On,Button", and a
 * state description "On"/"Off" on newer versions; AOSP tiles are checkable switches.
 */
public final class LocationTile {
    public enum State { NOT_TILE, ON, OFF, UNKNOWN }

    static final String SYSTEM_UI = "com.android.systemui";

    private LocationTile() {}

    // The tile's own label, exactly (so "Location sharing" or a notification mentioning location never match).
    private static final Set<String> LABELS = new HashSet<>(Arrays.asList(
            "location", "locations", "location services", "location service", "gps", "use location",
            "இருப்பிடம்", "இடம்", "இருப்பிடச் சேவைகள்", "லொகேஷன்",
            "स्थान", "लोकेशन", "జీపీఎస్", "స్థానం", "ಸ್ಥಳ", "സ്ഥലം", "ലൊക്കേഷൻ"));

    private static final Set<String> ON_WORDS = new HashSet<>(Arrays.asList(
            "on", "turned on", "enabled", "active", "ஆன்", "இயக்கத்தில்", "இயக்கப்பட்டது", "चालू"));
    private static final Set<String> OFF_WORDS = new HashSet<>(Arrays.asList(
            "off", "turned off", "disabled", "inactive", "ஆஃப்", "முடக்கத்தில்", "முடக்கப்பட்டது", "बंद"));

    /** Splits "Location, Off, Button" / "Location\nOff" into trimmed, lower-case parts. */
    static String[] parts(CharSequence s) {
        if (s == null) return new String[0];
        String[] p = s.toString().toLowerCase(Locale.ROOT).split("[,;\\n.]+");
        for (int i = 0; i < p.length; i++) p[i] = p[i].trim();
        return p;
    }

    private static boolean labelled(CharSequence s) {
        String[] p = parts(s);
        return p.length > 0 && LABELS.contains(p[0]);
    }

    private static State stateWord(String w) {
        if (ON_WORDS.contains(w)) return State.ON;
        if (OFF_WORDS.contains(w)) return State.OFF;
        return State.UNKNOWN;
    }

    /**
     * What a node is. {@code packageName} must be System UI (the shade), so text in an app or a
     * notification never counts. {@code checkable}/{@code checked} are the node's switch state.
     */
    public static State classify(CharSequence packageName, CharSequence text, CharSequence contentDescription,
                                 CharSequence stateDescription, boolean checkable, boolean checked) {
        if (packageName == null || !SYSTEM_UI.contentEquals(packageName)) return State.NOT_TILE;
        if (!labelled(text) && !labelled(contentDescription)) return State.NOT_TILE;
        for (String w : parts(stateDescription)) {
            State s = stateWord(w);
            if (s != State.UNKNOWN) return s;
        }
        String[] desc = parts(contentDescription);
        for (int i = 1; i < desc.length; i++) {
            State s = stateWord(desc[i]);
            if (s != State.UNKNOWN) return s;
        }
        if (checkable) return checked ? State.ON : State.OFF;
        return State.UNKNOWN;
    }

    /**
     * Whether to tap the tile. Only when the tile reads off, or when it gives no state and Android
     * itself reports Location off ({@code locationOn} is the phone's real switch, the final word).
     */
    public static boolean shouldTap(State tile, boolean locationOn) {
        if (locationOn) return false;
        return tile == State.OFF || tile == State.UNKNOWN;
    }
}
