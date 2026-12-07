package com.example.voiceassistant.features.survival;

/** One entry of the exit ring buffer: when the process died, why Android says so, and how important it was. */
public final class ExitRecord {
    public final long timestamp;
    public final int reason;
    public final int importance;
    public final String description;

    public ExitRecord(long timestamp, int reason, int importance, String description) {
        this.timestamp = timestamp;
        this.reason = reason;
        this.importance = importance;
        this.description = clean(description);
    }

    private static String clean(String s) {
        if (s == null) return "";
        String t = s.replace('|', '/').replace('\n', ' ').replace('\r', ' ').trim();
        return t.length() > 120 ? t.substring(0, 120) : t;
    }

    /** "timestamp|reason|importance|description", one line. */
    public String encode() {
        return timestamp + "|" + reason + "|" + importance + "|" + description;
    }

    /** Null for a line that isn't one of ours. */
    public static ExitRecord decode(String line) {
        if (line == null) return null;
        String[] p = line.split("\\|", 4);
        if (p.length < 3) return null;
        try {
            return new ExitRecord(Long.parseLong(p[0].trim()), Integer.parseInt(p[1].trim()),
                    Integer.parseInt(p[2].trim()), p.length > 3 ? p[3] : "");
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ExitRecord && ((ExitRecord) o).timestamp == timestamp && ((ExitRecord) o).reason == reason;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(timestamp) * 31 + reason;
    }
}
