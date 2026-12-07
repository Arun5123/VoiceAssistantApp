package com.example.voiceassistant.features.durability;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * What Jarvis keeps on this phone and whether it is intact (A01). Names, sizes and modified times come from file
 * metadata; a preference file is also parsed as XML, only to prove the document is complete. No value from any store
 * is kept, copied into a row or reported: a row carries the name, byte count, time and state.
 */
public final class DataHealth {
    private DataHealth() {}

    public enum State { OK, EMPTY, DAMAGED }

    public static final class Row {
        public final String name;
        public final long bytes;
        public final long modifiedAt;
        public final State state;

        Row(String name, long bytes, long modifiedAt, State state) {
            this.name = name;
            this.bytes = bytes;
            this.modifiedAt = modifiedAt;
            this.state = state;
        }
    }

    /** Own preference files, biggest first. An empty one is the classic interrupted-write symptom. */
    public static List<Row> prefs(File dataDir) {
        List<Row> out = new ArrayList<>();
        File[] files = new File(dataDir, "shared_prefs").listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.isFile() || !isOwnPrefs(f.getName())) continue;
                State state = f.length() == 0 ? State.EMPTY
                        : (StoreSelfHeal.isWellFormed(f) ? State.OK : State.DAMAGED);
                out.add(new Row(f.getName(), f.length(), f.lastModified(), state));
            }
        }
        out.sort(Comparator.comparingLong((Row r) -> r.bytes).reversed().thenComparing(r -> r.name));
        return out;
    }

    /** The folders under files/ (voice notes, scans, exports), summarised as one row each. */
    public static List<Row> files(File dataDir) {
        List<Row> out = new ArrayList<>();
        File[] dirs = new File(dataDir, "files").listFiles();
        if (dirs != null) {
            for (File d : dirs) {
                if (!d.isDirectory() || d.getName().equals("logs")) continue;
                long bytes = 0, latest = 0;
                File[] children = d.listFiles();
                if (children != null) {
                    for (File f : children) {
                        bytes += f.length();
                        latest = Math.max(latest, f.lastModified());
                    }
                }
                out.add(new Row(d.getName() + "/", bytes, latest, bytes == 0 ? State.EMPTY : State.OK));
            }
        }
        out.sort(Comparator.comparingLong((Row r) -> r.bytes).reversed().thenComparing(r -> r.name));
        return out;
    }

    /** Jarvis's own preference files, not the libraries'. Shared with BackupManager, so there is one rule. */
    public static boolean isOwnPrefs(String name) {
        return name != null && name.endsWith(".xml") && !name.startsWith("com.google") && !name.startsWith("android.")
                && !name.startsWith("WebView") && !name.startsWith("androidx.");
    }

    /** True when a store is zero bytes or does not parse (a bad restore or a killed write). */
    public static boolean hasEmpty(List<Row> rows) {
        for (Row r : rows) if (r.state != State.OK) return true;
        return false;
    }

    public static List<Row> all(File dataDir) {
        List<Row> out = new ArrayList<>(prefs(dataDir));
        out.addAll(files(dataDir));
        return Collections.unmodifiableList(out);
    }
}
