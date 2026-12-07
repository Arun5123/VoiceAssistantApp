package com.example.voiceassistant.utils;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Batch 15 (meeting 2026-12-02, action 7): a ratchet on raw threads. Every {@code new Thread(} in the main sources is work that
 * can touch the main-thread-only safety core (ConversationState) from the wrong thread. The count may only go down: a new raw
 * thread fails this test (post to MainThread, or use an existing executor). When threads are removed, LOWER {@link #MAX} to
 * the new count so they cannot come back.
 */
public class ThreadRatchetTest {
    /** Raw {@code new Thread(} occurrences in app/src/main/java on 2026-12-02. Lower it when threads are removed; never raise it. */
    static final int MAX = 97;
    private static final Pattern RAW = Pattern.compile("new\\s+Thread\\s*\\(");

    @Test
    public void rawThreadsNeverGrow() throws IOException {
        Path root = Paths.get(System.getProperty("user.dir"), "app/src/main/java");
        if (!Files.isDirectory(root)) root = Paths.get(System.getProperty("user.dir"), "src/main/java");
        int count = 0;
        List<String> where = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
                String src = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
                Matcher m = RAW.matcher(src);
                int n = 0;
                while (m.find()) n++;
                if (n > 0) where.add(root.relativize(p) + " " + n);
                count += n;
            }
        }
        assertTrue("found no sources under " + root, count > 0);
        assertTrue("raw `new Thread(` count went up to " + count + " (allowed " + MAX + "). Post to MainThread or use an executor"
                + " instead. Files: " + where, count <= MAX);
        if (count < MAX) System.out.println("ThreadRatchetTest: " + count + " raw threads now, lower MAX from " + MAX);
    }
}
