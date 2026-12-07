package com.example.voiceassistant.features.durability;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * A backup zip that can be proved before it is trusted (batch 13, A01). Every entry is listed in a
 * {@code MANIFEST.sha256} entry with its size and SHA-256; a restore stages and hashes every entry and only then
 * replaces the live files (through {@link AtomicFile}, keeping a {@code .old} copy). A truncated, edited or
 * mixed-version archive is refused instead of half-applied, which was the real risk: the old code overwrote
 * preferences file by file and reported success.
 */
public final class BackupArchive {
    private BackupArchive() {}

    public static final String MANIFEST = "MANIFEST.sha256";
    private static final String PREFS_DIR = "shared_prefs/";
    private static final String FILES_DIR = "files/";
    private static final String STAGING = ".restore-tmp";

    /** One file to put in the archive: where it is and the entry name it gets. */
    public static final class Source {
        public final File file;
        public final String name;

        public Source(File file, String name) {
            this.file = file;
            this.name = name;
        }
    }

    /** The outcome of a verify or a restore; {@code problems} says exactly what was wrong. */
    public static final class Result {
        public final boolean ok;
        public final int files;
        public final List<String> problems;

        Result(boolean ok, int files, List<String> problems) {
            this.ok = ok;
            this.files = files;
            this.problems = problems;
        }

        public String firstProblem() {
            return problems.isEmpty() ? "" : problems.get(0);
        }
    }

    /** Writes the sources and a manifest listing every entry's size and hash; the manifest is the last entry. */
    public static void write(List<Source> sources, OutputStream out) throws IOException {
        StringBuilder manifest = new StringBuilder();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Source s : sources) {
                if (!s.file.isFile()) continue;
                String sha = StoreChecksum.sha256(s.file);
                long size = s.file.length();
                zip.putNextEntry(new ZipEntry(s.name));
                try (InputStream in = new FileInputStream(s.file)) {
                    copy(in, zip);
                }
                zip.closeEntry();
                manifest.append(sha).append('\t').append(size).append('\t').append(s.name).append('\n');
            }
            zip.putNextEntry(new ZipEntry(MANIFEST));
            zip.write(manifest.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    /** Reads the archive, hashes every entry and compares it with the manifest. Nothing is written. */
    public static Result verify(InputStream in) throws IOException {
        return read(in, null);
    }

    /**
     * Verifies the archive and, only when every entry matches, replaces the files under {@code dataDir}.
     * The previous copy of each replaced file is kept as {@code <name>.old}.
     */
    public static Result restore(File dataDir, InputStream in) throws IOException {
        return read(in, dataDir);
    }

    private static Result read(InputStream in, File dataDir) throws IOException {
        List<String> problems = new ArrayList<>();
        Map<String, String[]> manifest = new LinkedHashMap<>();   // name -> {sha, size}
        Map<String, String[]> actual = new LinkedHashMap<>();     // name -> {sha, size} as found in the zip
        Map<String, File> staged = new LinkedHashMap<>();
        File staging = dataDir == null ? null : new File(dataDir, STAGING);
        if (staging != null) deleteTree(staging);
        byte[] buf = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String name = e.getName();
                if (e.isDirectory()) continue;
                if (MANIFEST.equals(name)) {
                    manifest.putAll(parseManifest(readAll(zip)));
                    continue;
                }
                if (!isSafeEntry(name)) {
                    problems.add("unsafe entry: " + name);
                    continue;
                }
                if (dataDir == null) {
                    MessageDigest md = sha256();
                    long size = 0;
                    int n;
                    while ((n = zip.read(buf)) > 0) {
                        md.update(buf, 0, n);
                        size += n;
                    }
                    actual.put(name, new String[] {StoreChecksum.hex(md.digest()), Long.toString(size)});
                } else {
                    File target = new File(staging, name);
                    File parent = target.getParentFile();
                    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                        problems.add("cannot stage " + name);
                        continue;
                    }
                    long size = 0;
                    try (OutputStream out = new FileOutputStream(target)) {
                        int n;
                        while ((n = zip.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            size += n;
                        }
                    }
                    staged.put(name, target);
                    actual.put(name, new String[] {StoreChecksum.sha256(target), Long.toString(size)});
                }
            }
        }

        if (manifest.isEmpty()) problems.add("no " + MANIFEST + " in the archive");
        for (Map.Entry<String, String[]> m : manifest.entrySet()) {
            String name = m.getKey();
            String[] a = actual.get(name);
            if (a == null) {
                problems.add("missing entry: " + name);
                continue;
            }
            boolean sameSize;
            try {
                sameSize = Long.parseLong(m.getValue()[1]) == Long.parseLong(a[1]);
            } catch (NumberFormatException ex) {
                sameSize = false;
            }
            if (!sameSize || !a[0].equalsIgnoreCase(m.getValue()[0])) problems.add("checksum mismatch: " + name);
        }
        for (String name : actual.keySet()) {
            if (!manifest.containsKey(name)) problems.add("entry not in the manifest: " + name);
        }

        int restored = 0;
        int skipped = 0;
        if (dataDir != null) {
            if (problems.isEmpty()) {
                for (Map.Entry<String, File> s : staged.entrySet()) {
                    if (!com.example.voiceassistant.utils.BackupManager.restores(s.getKey())) {
                        skipped++; // stays-on-phone data from an old backup: keep today's copy
                        continue;
                    }
                    File target = new File(dataDir, s.getKey());
                    try (InputStream src = new FileInputStream(s.getValue())) {
                        AtomicFile.write(target, src);
                        restored++;
                    } catch (IOException ex) {
                        problems.add("could not write " + s.getKey());
                        break;
                    }
                }
            }
            deleteTree(staging);
        }
        boolean ok = problems.isEmpty() && (dataDir == null || restored + skipped == staged.size());
        return new Result(ok, dataDir == null ? actual.size() : restored, problems);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, String[]> parseManifest(byte[] raw) {
        Map<String, String[]> out = new LinkedHashMap<>();
        String text = new String(raw, StandardCharsets.UTF_8);
        for (String line : text.split("\n")) {
            String[] parts = line.split("\t", 3);
            if (parts.length != 3) continue;
            out.put(parts[2], new String[] {parts[0], parts[1]});
        }
        return out;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        copy(in, out);
        return out.toByteArray();
    }

    /** The same rule the backup always had: only Jarvis's own folders, and no {@code ../} tricks. */
    public static boolean isSafeEntry(String name) {
        if (name == null || name.contains("..") || name.startsWith("/") || name.contains("\\")) return false;
        if (name.startsWith(PREFS_DIR)) {
            String file = name.substring(PREFS_DIR.length());
            return !file.contains("/") && DataHealth.isOwnPrefs(file);
        }
        return name.startsWith(FILES_DIR) && name.length() > FILES_DIR.length() && !name.endsWith("/");
    }

    static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) for (File c : children) deleteTree(c);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }

    /** Convenience for tests and tools: the archive bytes of these sources. */
    public static byte[] toBytes(List<Source> sources) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(sources, out);
        return out.toByteArray();
    }
}
