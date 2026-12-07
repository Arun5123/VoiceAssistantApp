package com.example.voiceassistant.config;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Batch 13, A12: no user-facing reply may be an English-only string literal. Every {@code .reply("...")},
 * {@code .say("...")} and {@code .ask("...")} must go through {@code c.t(tamil, english)} (or a text helper), except
 * the few listed in {@code tools/tamil_coverage_allowlist.txt} with a reason. A stale allowlist entry also fails, so
 * the list can only shrink honestly.
 */
public class TamilCoverageTest {

    private static final int MAX_ALLOWLIST = 40;

    @Test
    public void everyUserFacingReplyHasTamil() throws IOException {
        File root = projectRoot();
        File sources = new File(root, "app/src/main/java");
        assertTrue("source root not found: " + sources, sources.isDirectory());

        List<TamilCoverageScanner.Hit> hits = TamilCoverageScanner.scan(sources);
        File allowFile = new File(root, "tools/tamil_coverage_allowlist.txt");
        assertTrue("missing allowlist: " + allowFile, allowFile.isFile());
        List<String[]> allowed = readAllowlist(allowFile);
        assertTrue("allowlist has " + allowed.size() + " entries; keep it under " + MAX_ALLOWLIST,
                allowed.size() < MAX_ALLOWLIST);

        Set<String> allowedKeys = new LinkedHashSet<>();
        for (String[] a : allowed) allowedKeys.add(a[0]);

        List<String> unlisted = new ArrayList<>();
        Set<String> foundKeys = new LinkedHashSet<>();
        for (TamilCoverageScanner.Hit h : hits) {
            foundKeys.add(h.key());
            if (!allowedKeys.contains(h.key())) unlisted.add(h.toString());
        }
        List<String> stale = new ArrayList<>();
        for (String[] a : allowed) {
            if (!foundKeys.contains(a[0])) stale.add(a[0] + "  (" + a[1] + ")");
        }

        if (!unlisted.isEmpty()) {
            fail("English-only replies (" + unlisted.size() + "). Speak them through c.t(tamil, english):\n  "
                    + String.join("\n  ", unlisted));
        }
        if (!stale.isEmpty()) {
            fail("Stale allowlist entries (the string was fixed or moved), remove them:\n  " + String.join("\n  ", stale));
        }
    }

    /** Each line: {@code path|english-start<TAB>reason}; blank lines and {@code #} comments are ignored. */
    private static List<String[]> readAllowlist(File file) throws IOException {
        List<String[]> out = new ArrayList<>();
        for (String raw : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int tab = line.indexOf('\t');
            String key = tab < 0 ? line : line.substring(0, tab).trim();
            String reason = tab < 0 ? "" : line.substring(tab + 1).trim();
            out.add(new String[] {key, reason});
        }
        return out;
    }

    /** The unit tests run from app/, so walk up to the folder that holds settings.gradle and the module. */
    private static File projectRoot() {
        File dir = new File(System.getProperty("user.dir", ".")).getAbsoluteFile();
        while (dir != null) {
            if (new File(dir, "settings.gradle").isFile() && new File(dir, "app/src/main/java").isDirectory()) return dir;
            dir = dir.getParentFile();
        }
        throw new IllegalStateException("project root not found from " + System.getProperty("user.dir"));
    }
}
