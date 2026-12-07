package com.example.voiceassistant.features.wakegate;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.File;

/**
 * The owner's false-reject check (see .jarvis-work/batch16/WAKEGATE-CLIPS.md): runs the wake gate over the recorded clips
 * in the folder named by the system property {@code wakeclips.dir} or the environment variable {@code WAKECLIPS_DIR},
 * else {@code app/src/test/resources/wakeclips/}. No clips: nothing to check (passes). Any false reject fails.
 */
public class WakeClipFolderTest {
    @Test
    public void noFalseRejectsOnRecordedClips() {
        String path = System.getProperty("wakeclips.dir");
        if (path == null || path.isEmpty()) path = System.getenv("WAKECLIPS_DIR");
        File dir = path != null && !path.isEmpty() ? new File(path) : new File("app/src/test/resources/wakeclips");
        if (!dir.isDirectory()) dir = new File("src/test/resources/wakeclips"); // Gradle runs tests from app/
        ClipCheck.Report r = ClipCheck.run(dir);
        if (r.clips.isEmpty()) {
            System.out.println("WakeClipFolderTest: no clips in " + dir.getAbsolutePath() + " (nothing to check)");
            return;
        }
        System.out.print(r.text());
        assertEquals("false rejects (see the report above)", 0, r.falseRejects());
    }
}
