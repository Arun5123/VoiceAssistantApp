package com.example.voiceassistant.features.flight;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * The ring buffer on disk: {@code flight.log} (newer) and {@code flight.old.log} (older), each up to
 * {@link FlightRules#HALF_BYTES}. When the newer half is full it becomes the older one and the oldest half is dropped, so the
 * log never passes about 500 KB. App-private ({@code files/flight/}), excluded from backup. Plain java.io; not thread safe
 * on its own ({@link Flight} serialises every call).
 */
public final class FlightStore {
    static final String CURRENT = "flight.log", OLDER = "flight.old.log", EXPORT = "flight-export.txt";

    private final File dir;
    private final long halfBytes;

    public FlightStore(File dir) {
        this(dir, FlightRules.HALF_BYTES);
    }

    FlightStore(File dir, long halfBytes) {
        this.dir = dir;
        this.halfBytes = halfBytes;
    }

    public File dir() {
        return dir;
    }

    File current() {
        return new File(dir, CURRENT);
    }

    File older() {
        return new File(dir, OLDER);
    }

    /** Total bytes on disk. */
    public long size() {
        return current().length() + older().length();
    }

    /** Appends records (already made safe by the caller). Returns false when the disk refused. */
    public boolean append(List<FlightRecord> records) {
        if (records.isEmpty()) return true;
        if (!dir.isDirectory() && !dir.mkdirs()) return false;
        StringBuilder sb = new StringBuilder();
        for (FlightRecord r : records) sb.append(r.encode()).append('\n');
        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        File cur = current();
        if (cur.length() > 0 && cur.length() + bytes.length > halfBytes) rotate();
        try (FileOutputStream out = new FileOutputStream(cur, true)) {
            out.write(bytes);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private void rotate() {
        File old = older();
        //noinspection ResultOfMethodCallIgnored
        old.delete();
        //noinspection ResultOfMethodCallIgnored
        current().renameTo(old);
    }

    /** Every record, oldest first. Torn or unknown lines are skipped. */
    public List<FlightRecord> readAll() {
        List<FlightRecord> out = new ArrayList<>();
        read(older(), out);
        read(current(), out);
        return out;
    }

    private static void read(File f, List<FlightRecord> out) {
        if (!f.isFile()) return;
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                FlightRecord r = FlightRecord.decode(line);
                if (r != null) out.add(r);
            }
        } catch (IOException ignored) {
            // A half-readable log is still better than none.
        }
    }

    /**
     * Rewrites each half through {@code change} (null drops the record). Used to drop words older than 24 h.
     * Returns how many records changed or went.
     */
    public int rewrite(UnaryOperator<FlightRecord> change) {
        return rewrite(older(), change) + rewrite(current(), change);
    }

    private static int rewrite(File f, UnaryOperator<FlightRecord> change) {
        if (!f.isFile()) return 0;
        List<FlightRecord> all = new ArrayList<>();
        read(f, all);
        int changed = 0;
        StringBuilder sb = new StringBuilder();
        for (FlightRecord r : all) {
            String before = r.encode();
            FlightRecord after = change.apply(r);
            if (after == null) {
                changed++;
                continue;
            }
            String line = after.encode();
            if (!line.equals(before)) changed++;
            sb.append(line).append('\n');
        }
        if (changed == 0) return 0;
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp, false), StandardCharsets.UTF_8)) {
            w.write(sb.toString());
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return 0;
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(f);
        return changed;
    }

    /** Deletes the log and any export. */
    public void wipe() {
        for (String name : new String[]{CURRENT, OLDER, EXPORT, CURRENT + ".tmp", OLDER + ".tmp"}) {
            //noinspection ResultOfMethodCallIgnored
            new File(dir, name).delete();
        }
    }

    /** Writes the whole log, with a header, to {@code out}. Returns false when it couldn't. */
    public boolean export(File out, String header) {
        File parent = out.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) return false;
        try (Writer w = new OutputStreamWriter(new FileOutputStream(out, false), StandardCharsets.UTF_8)) {
            if (header != null) w.write(header + "\n");
            for (FlightRecord r : readAll()) w.write(r.encode() + "\n");
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
