package com.example.voiceassistant.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/** The scanner must catch literal replies and nothing else (A12), including across lines and inside comments. */
public class TamilCoverageScannerTest {

    @Test
    public void flagsOnlyLiteralReplies() {
        String src = String.join("\n",
                "class F {",
                "  void a(Conversation c, int count) {",
                "    c.reply(\"Hello there\");",
                "    c.reply(c.t(\"வணக்கம்\", \"Hello\"));",
                "    c.reply(count + \" files\");",
                "    c.reply(\"Found \" + count);",
                "    c.reply(done ? \"yes\" : \"no\");",
                "    c.reply(Text.ways(1));",
                "    // c.reply(\"commented out\");",
                "    /* c.reply(\"also commented\"); */",
                "    c.ask(\"Which one?\", r -> {});",
                "    c.say(\"Done.\", false, null);",
                "  }",
                "}");
        List<TamilCoverageScanner.Hit> hits = TamilCoverageScanner.scanText("F.java", src);
        assertEquals("hits: " + hits, 4, hits.size());
        assertEquals("Hello there", hits.get(0).snippet);
        assertEquals("Found", hits.get(1).snippet);
        assertEquals(6, hits.get(1).line);
        assertEquals("Which one?", hits.get(2).snippet);
        assertEquals("Done.", hits.get(3).snippet);
    }

    @Test
    public void followsAMultiLineBilingualReply() {
        String src = String.join("\n",
                "c.reply(c.t(",
                "    \"பொருள்: \" + text,",
                "    \"It means: \" + english));",
                "c.reply(\"பொருள்: \" + text);");
        List<TamilCoverageScanner.Hit> hits = TamilCoverageScanner.scanText("T.java", src);
        assertEquals("hits: " + hits, 1, hits.size());
        assertEquals(4, hits.get(0).line);
    }

    @Test
    public void scansAFolderInPathOrder() throws Exception {
        File root = Files.createTempDirectory("tamil-scan").toFile();
        try {
            File sub = new File(root, "b");
            assertTrue(sub.mkdirs());
            Files.write(new File(root, "A.java").toPath(), "c.reply(\"one\");".getBytes(StandardCharsets.UTF_8));
            Files.write(new File(sub, "B.java").toPath(), "c.say(\"two\", true, null);".getBytes(StandardCharsets.UTF_8));
            List<TamilCoverageScanner.Hit> hits = TamilCoverageScanner.scan(root);
            assertEquals(2, hits.size());
            assertEquals("A.java", hits.get(0).path);
            assertEquals("b/B.java", hits.get(1).path);
        } finally {
            delete(root);
        }
    }

    private static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File c : children) delete(c);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
