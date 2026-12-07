package com.example.voiceassistant.features.durability;

import java.util.List;

/**
 * The spoken and shareable form of {@link DataHealth} and of the last backup/restore result (A01). Counts and states
 * only: a store's name, size and whether it is intact. English and Tamil.
 */
public final class DurabilityReport {
    private DurabilityReport() {}

    /** "I keep 14 sets of settings and 3 folders. Everything reads back correctly." */
    public static String summary(List<DataHealth.Row> rows, boolean tamil) {
        int prefs = 0, folders = 0, empty = 0;
        long bytes = 0;
        for (DataHealth.Row r : rows) {
            if (r.name.endsWith("/")) folders++;
            else prefs++;
            if (r.state != DataHealth.State.OK) empty++;
            bytes += r.bytes;
        }
        String size = bytes < 1024 ? bytes + " bytes"
                : bytes < 1048576 ? (bytes / 1024) + " KB"
                : String.format(java.util.Locale.ROOT, "%.1f MB", bytes / 1048576.0);
        String problem = empty == 0
                ? (tamil ? " எல்லாமே சரியாகப் படிக்கிறது." : " Everything reads back correctly.")
                : (tamil ? " " + empty + " கோப்பு காலியாக உள்ளது, காப்புப்பிரதியிலிருந்து மீட்டெடுக்கலாம்."
                : " " + empty + " file" + (empty == 1 ? " is" : "s are") + " empty, so I'd restore from the last backup.");
        if (tamil) {
            return "நான் " + prefs + " அமைப்புக் கோப்புகளையும் " + folders + " கோப்புறைகளையும் வைத்திருக்கிறேன், மொத்தம் " + size + "." + problem;
        }
        // Tamil wording above is used by the voice path; Settings shows this English form.
        return "I keep " + prefs + " settings file" + (prefs == 1 ? "" : "s") + " and " + folders + " folder"
                + (folders == 1 ? "" : "s") + ", " + size + " in all." + problem;
    }

    /** The last backup's verified state, said only when asked. */
    public static String backupLine(boolean verified, int files, boolean tamil) {
        if (verified) {
            return tamil ? "கடைசி காப்புப்பிரதி சரிபார்க்கப்பட்டது, " + files + " கோப்புகள்."
                    : "The last backup was verified, " + files + " files.";
        }
        if (files <= 0) return tamil ? "இன்னும் காப்புப்பிரதி எடுக்கவில்லை." : "There's no backup yet.";
        return tamil ? "கடைசி காப்புப்பிரதியைச் சரிபார்க்க முடியவில்லை; அதை நம்ப வேண்டாம்."
                : "The last backup couldn't be verified, so don't rely on it.";
    }

    /** One line per store for the share sheet or the Settings screen. */
    public static String detail(List<DataHealth.Row> rows) {
        StringBuilder sb = new StringBuilder();
        for (DataHealth.Row r : rows) {
            sb.append(r.state == DataHealth.State.OK ? "OK     " : r.state == DataHealth.State.EMPTY ? "EMPTY  " : "DAMAGED")
                    .append(r.name).append("  ").append(r.bytes).append(" bytes\n");
        }
        return sb.toString().trim();
    }
}
