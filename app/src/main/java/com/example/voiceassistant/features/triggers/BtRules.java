package com.example.voiceassistant.features.triggers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Which Bluetooth reminders a connect/disconnect sets off, and how they are read out. Pure Java. */
final class BtRules {
    private BtRules() {}

    /** Bluetooth often drops and reconnects within seconds (car start, earbuds in the case): ignore repeats. */
    static final long REPEAT_GAP_MS = 3 * 60_000L;

    /**
     * @param carName the device the user called "my car Bluetooth" ("" = not set: then any car-like device counts)
     */
    static List<BtReminder> due(List<BtReminder> all, String deviceName, DeviceKind kind, boolean connected, String carName, long now) {
        List<BtReminder> out = new ArrayList<>();
        if (all == null || deviceName == null) return out;
        for (BtReminder r : all) {
            if (r.connect != connected) continue;
            if (r.lastFired > 0 && now - r.lastFired < REPEAT_GAP_MS) continue;
            if (targets(r, deviceName, kind, carName)) out.add(r);
        }
        return out;
    }

    static boolean targets(BtReminder r, String deviceName, DeviceKind kind, String carName) {
        String name = r.deviceName();
        if (name != null) return sameDevice(name, deviceName);
        DeviceKind k = r.kind();
        if (k == DeviceKind.CAR) return isCar(deviceName, kind, carName);
        return k == kind;
    }

    /** The saved car device, or (with none saved) anything that looks like a car. */
    static boolean isCar(String deviceName, DeviceKind kind, String carName) {
        if (carName != null && !carName.isEmpty()) return sameDevice(carName, deviceName);
        return kind == DeviceKind.CAR;
    }

    /** The saved name (full, or as spoken: "jbl flip") is this device ("JBL Flip 5"). */
    static boolean sameDevice(String saved, String deviceName) {
        return saved.equalsIgnoreCase(deviceName) || DeviceKind.nameMatches(saved, deviceName);
    }

    /** "Buy milk." / "Buy milk, and call Amma." */
    static String tasks(List<BtReminder> due) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < due.size(); i++) {
            if (i > 0) sb.append(i == due.size() - 1 ? ", and " : ", ");
            sb.append(i == 0 ? capitalise(due.get(i).task) : due.get(i).task);
        }
        return sb.append('.').toString();
    }

    /** "when you connect to the car" / "when you disconnect from your earbuds". */
    static String when(BtReminder r) {
        return (r.connect ? "when you connect to " : "when you disconnect from ") + r.label(false);
    }

    static String whenTamil(BtReminder r) {
        return r.label(true) + (r.connect ? " இணைந்ததும்" : " துண்டிக்கப்பட்டதும்");
    }

    /** The reminders whose task or device the words name ("milk", "car"); strongest matches only. */
    static List<BtReminder> find(List<BtReminder> all, String words) {
        List<BtReminder> out = new ArrayList<>();
        if (all == null || words == null) return out;
        int best = 0;
        for (BtReminder r : all) {
            int s = score(words, r);
            if (s > best) {
                best = s;
                out.clear();
            }
            if (s > 0 && s == best) out.add(r);
        }
        return out;
    }

    static int score(String words, BtReminder r) {
        String hay = " " + DeviceKind.normalise(r.task) + " " + DeviceKind.normalise(r.label(false)) + " "
                + (r.kind() == null ? "" : r.kind().name().toLowerCase(Locale.ROOT)) + " ";
        int found = 0;
        int total = 0;
        for (String w : DeviceKind.normalise(words).split("\\s+")) {
            if (w.length() < 3 || STOP.contains(" " + w + " ")) continue;
            total++;
            if (hay.contains(" " + w)) found++;
        }
        return total > 0 && found * 2 >= total ? found : 0;
    }

    private static final String STOP = " the my and all for about reminder reminders bluetooth when connect connecting disconnect cancel delete remove"
            + " clear forget drop one that this please your you ";

    private static String capitalise(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
