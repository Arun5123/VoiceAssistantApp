package com.example.voiceassistant.features.survival;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;

/**
 * Everything the survival feature keeps, in plain files under one folder (no Android types, so tests
 * can use a temp folder).
 * <ul>
 *   <li>The heartbeat is the modified time of an empty file: one cheap syscall every minute, no bytes written.</li>
 *   <li>The exit ring buffer is a small text file, rewritten only when Android reports a new exit.</li>
 *   <li>A few rare values (banner dismissed, last notification, service start time) live in a properties file.</li>
 * </ul>
 */
public final class SurvivalStore {
    private final File dir;
    private final File heartbeat;
    private final File ring;
    private final File values;

    public SurvivalStore(File dir) {
        this.dir = dir;
        this.heartbeat = new File(dir, "heartbeat");
        this.ring = new File(dir, "exits.txt");
        this.values = new File(dir, "values.properties");
    }

    private void ensureDir() {
        if (!dir.isDirectory()) //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
    }

    /** Stamps "alive now". */
    public void touchHeartbeat(long now) {
        try {
            if (!heartbeat.exists()) {
                ensureDir();
                if (!heartbeat.createNewFile() && !heartbeat.exists()) return;
            }
            //noinspection ResultOfMethodCallIgnored
            heartbeat.setLastModified(now);
        } catch (IOException | SecurityException ignored) {
            // A missed beat only makes the stop time a minute older.
        }
    }

    /** The last "alive" time in milliseconds, 0 when there has never been one. */
    public long lastHeartbeat() {
        return heartbeat.exists() ? heartbeat.lastModified() : 0L;
    }

    public List<ExitRecord> readRing() {
        return ExitRing.decode(readText(ring));
    }

    /** Merges new exits in; true when the ring changed. */
    public synchronized boolean addExits(List<ExitRecord> incoming) {
        List<ExitRecord> before = readRing();
        List<ExitRecord> after = ExitRing.merge(before, incoming, ExitRing.CAPACITY);
        if (after.equals(before)) return false;
        writeText(ring, ExitRing.encode(after));
        return true;
    }

    public synchronized long getLong(String key, long fallback) {
        try {
            return Long.parseLong(props().getProperty(key, String.valueOf(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public synchronized void putLong(String key, long value) {
        Properties p = props();
        p.setProperty(key, String.valueOf(value));
        ensureDir();
        try (OutputStream out = new FileOutputStream(values)) {
            p.store(out, null);
        } catch (IOException ignored) {
            // Losing a flag only repeats a notification once.
        }
    }

    private Properties props() {
        Properties p = new Properties();
        if (values.exists()) {
            try (InputStream in = new FileInputStream(values)) {
                p.load(in);
            } catch (IOException ignored) {
                // start empty
            }
        }
        return p;
    }

    private static String readText(File f) {
        if (!f.exists()) return "";
        try (InputStream in = new FileInputStream(f)) {
            return new String(readAll(in), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[1024];
        int n;
        while ((n = in.read(chunk)) > 0) buf.write(chunk, 0, n);
        return buf.toByteArray();
    }

    private void writeText(File f, String text) {
        ensureDir();
        File tmp = new File(dir, f.getName() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            return;
        }
        if (!tmp.renameTo(f)) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(f);
        }
    }
}
