package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

public class HealthFlowTest {

    static final class FakePhone implements HealthFlow.Phone {
        final List<String> did = new ArrayList<>();
        boolean accessibility = true;

        @Override
        public void clearOwnCache(LongConsumer freed) {
            did.add("own");
            freed.accept(40 * Sizes.MB);
        }

        @Override
        public boolean accessibilityOn() {
            return accessibility;
        }

        @Override
        public void clearAppCaches(List<AppStat> apps, HealthFlow.Progress progress, Consumer<List<CacheOutcome>> done) {
            List<CacheOutcome> out = new ArrayList<>();
            for (int i = 0; i < apps.size(); i++) {
                progress.before(i, apps.get(i));
                did.add("cache:" + apps.get(i).label);
                out.add(i == 0 ? CacheOutcome.CLEARED : i == 1 ? CacheOutcome.ALREADY_EMPTY : CacheOutcome.FAILED);
            }
            done.accept(out);
        }

        @Override
        public boolean moveToBin(List<MediaFile> files) {
            did.add("bin:" + files.size());
            return true;
        }

        @Override
        public boolean uninstall(AppStat app) {
            did.add("uninstall:" + app.label);
            return true;
        }

        @Override
        public boolean openBatterySettings() {
            did.add("battery");
            return true;
        }

        @Override
        public boolean openUsageAccess() {
            did.add("usage");
            return true;
        }
    }

    @Test
    public void reportThenNoChangesNothing() {
        FakeConversationTest c = new FakeConversationTest();
        FakePhone p = new FakePhone();
        HealthFlow.start(c, FixturesTest.snapshot(), PhoneHealthCommand.Kind.REPORT, p);
        assertTrue(c.last(), c.last().endsWith("Want me to fix what I can? I'll check with you before each step."));
        assertTrue(c.answer("no"));
        assertTrue(p.did.isEmpty());
        assertTrue(c.ended);
    }

    @Test
    public void unrelatedReplyIsNotTaken() {
        FakeConversationTest c = new FakeConversationTest();
        HealthFlow.start(c, FixturesTest.snapshot(), PhoneHealthCommand.Kind.REPORT, new FakePhone());
        assertFalse(c.answer("what's the weather"));
    }

    @Test
    public void fixItWalksEveryStepEachAfterItsOwnYes() {
        FakeConversationTest c = new FakeConversationTest();
        FakePhone p = new FakePhone();
        HealthFlow.start(c, FixturesTest.snapshot(), PhoneHealthCommand.Kind.REPORT, p);
        assertTrue(c.answer("yes"));
        assertTrue(c.last(), c.last().startsWith("My own cache is 40 MB. Shall I clear it?"));
        assertTrue(p.did.isEmpty());
        assertTrue(c.answer("yes"));
        assertEquals("own", p.did.get(0));
        assertTrue(c.last(), c.last().startsWith("Done, I cleared 40 MB of my own cache. Chrome, Instagram and Spotify hold"));
        assertTrue(c.answer("go ahead"));
        assertTrue(c.said.contains("~Okay, starting with Chrome."));
        assertTrue(c.said.contains("~Now Instagram, 2 of 3."));
        assertTrue(c.last(), c.last().startsWith("Cleared the cache of Chrome, about 800 MB. Instagram had nothing to clear."
                + " I couldn't find the button for Spotify"));
        // Old downloads: listed first, then a separate yes before anything moves.
        assertTrue(c.last(), c.last().endsWith("Want me to list them?"));
        assertTrue(c.answer("list them"));
        assertTrue(c.last(), c.last().startsWith("movie.mkv 1.5 GB and setup.apk 30 MB. Move these 2 to the bin?"));
        assertFalse(p.did.contains("bin:2"));
        assertTrue(c.answer("yes"));
        assertTrue(p.did.contains("bin:2"));
        assertTrue(c.last(), c.last().contains("tap Allow"));
        // Unused apps one at a time.
        assertTrue(c.last(), c.last().contains("Shall I go through them one by one"));
        assertTrue(c.answer("yes"));
        assertTrue(c.last(), c.last().startsWith("Old Game (never opened), 200 MB. Uninstall it?"));
        assertTrue(c.answer("no"));
        assertFalse(p.did.contains("uninstall:Old Game"));
        assertTrue(c.last(), c.last().startsWith("Okay, keeping it. Candy Crush (4 months), 200 MB. Uninstall it?"));
        assertTrue(c.answer("yes"));
        assertTrue(p.did.contains("uninstall:Candy Crush"));
        // Battery settings last (Spotify ran in the background for hours).
        assertTrue(c.last(), c.last().contains("Shall I open the battery settings?"));
        assertTrue(c.answer("yes"));
        assertTrue(p.did.contains("battery"));
        assertTrue(c.launched);
    }

    @Test
    public void skipAndStop() {
        FakeConversationTest c = new FakeConversationTest();
        FakePhone p = new FakePhone();
        HealthFlow.start(c, FixturesTest.snapshot(), PhoneHealthCommand.Kind.CLEAN, p);
        assertTrue(c.last(), c.last().contains("My own cache is 40 MB"));
        assertTrue(c.answer("skip"));
        assertTrue(c.last(), c.last().startsWith("Okay. Chrome, Instagram and Spotify"));
        assertTrue(c.answer("stop"));
        assertEquals("Okay, I'll leave the rest.", c.last());
        assertTrue(p.did.isEmpty());
    }

    @Test
    public void filesStepNoKeepsEverything() {
        FakeConversationTest c = new FakeConversationTest();
        FakePhone p = new FakePhone();
        HealthFlow.start(c, FixturesTest.snapshot(), PhoneHealthCommand.Kind.FILES, p);
        assertTrue(c.answer("yes"));
        assertTrue(c.answer("no"));
        assertTrue(p.did.isEmpty());
        assertTrue(c.ended);
    }

    @Test
    public void noAccessibilityExplains() {
        FakeConversationTest c = new FakeConversationTest();
        FakePhone p = new FakePhone();
        p.accessibility = false;
        Snapshot s = FixturesTest.snapshot();
        s.ownCacheBytes = 0;
        HealthFlow.start(c, s, PhoneHealthCommand.Kind.CACHES, p);
        assertTrue(c.answer("yes"));
        assertTrue(c.last(), c.last().contains("accessibility switch on"));
        assertTrue(p.did.isEmpty());
    }

    @Test
    public void missingUsageAccessOffersTheSetting() {
        FakeConversationTest c = new FakeConversationTest();
        FakePhone p = new FakePhone();
        Snapshot s = FixturesTest.snapshot();
        s.usageAccess = false;
        HealthFlow.start(c, s, PhoneHealthCommand.Kind.UNUSED, p);
        assertTrue(c.last(), c.last().contains("Usage access"));
        assertTrue(c.answer("yes"));
        assertEquals("usage", p.did.get(0));
    }

    @Test
    public void tamilReplies() {
        FakeConversationTest c = new FakeConversationTest();
        c.tamil = true;
        HealthFlow.start(c, FixturesTest.snapshot(), PhoneHealthCommand.Kind.REPORT, new FakePhone());
        assertTrue(c.last(), c.last().contains("சரிசெய்யக்கூடியதைச்"));
    }
}
