package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

public class PhoneHealthCommandTest {

    /** Same steps as SpeechProcessor before routing. */
    private static PhoneHealthCommand.Kind parse(String spoken) {
        String normalized = TextMatcher.normalize(spoken).replace(" dot ", ".");
        return PhoneHealthCommand.parse(QueryRewriter.clean(normalized));
    }

    private static void is(PhoneHealthCommand.Kind kind, String... phrases) {
        for (String p : phrases) assertEquals(p, kind, parse(p));
    }

    @Test
    public void reports() {
        is(PhoneHealthCommand.Kind.REPORT, "How's my phone?", "how is my phone doing", "check my phone", "phone health check",
                "is my phone okay", "Jarvis, is my phone healthy?", "run a phone health check", "what's wrong with my phone",
                "phone checkup", "check my phone health");
    }

    @Test
    public void cleaning() {
        is(PhoneHealthCommand.Kind.CLEAN, "clean my phone", "Free up space", "free up some storage", "free up space on my phone",
                "my phone is full", "I'm running out of space", "speed up my phone", "fix my phone", "optimise my phone",
                "clean up storage", "please clean my phone", "my phone is so slow", "remove junk files");
    }

    @Test
    public void battery() {
        is(PhoneHealthCommand.Kind.BATTERY, "what's draining my battery", "why is my battery draining so fast",
                "which apps use the most battery", "which app is eating my battery", "battery draining fast", "battery drain");
    }

    @Test
    public void unusedApps() {
        is(PhoneHealthCommand.Kind.UNUSED, "which apps don't I use", "what apps haven't I used", "unused apps",
                "show me apps I never use", "apps I don't use");
    }

    @Test
    public void caches() {
        is(PhoneHealthCommand.Kind.CACHES, "clear cache", "clear all app caches", "clear the cache of all apps",
                "clean the app cache", "clear all caches");
    }

    @Test
    public void files() {
        is(PhoneHealthCommand.Kind.FILES, "big files", "show my largest files", "clean my downloads",
                "duplicate WhatsApp photos", "clean up whatsapp media", "what's taking up my space", "old downloads");
    }

    @Test
    public void bin() {
        is(PhoneHealthCommand.Kind.EMPTY_BIN, "empty the cleanup bin", "delete the cleaned files for good", "delete the files you cleaned permanently");
        is(PhoneHealthCommand.Kind.RESTORE, "restore the files you cleaned", "undo the cleanup", "bring back the photos you deleted");
    }

    @Test
    public void leavesOtherCommandsAlone() {
        String[] others = {
                // device / phone features
                "battery health", "battery temperature", "how much storage is left", "how much RAM", "battery", "battery percentage",
                "clear the cache of chrome", "clear chrome cache", "uninstall candy crush", "phone info", "is my phone hot",
                "open storage settings", "what's my screen time", "screen time today",
                // lists, notes, other built-ins
                "clear my shopping list", "clear notes", "check my inbox", "how are you", "check the weather",
                "call ravi", "what time is it", "stop", "thank you", "open whatsapp", "read my whatsapp notifications",
                "who is the prime minister of india", "what is photosynthesis", "send the big file to ravi",
                "how much free space", "what is a cache", "delete them for good", "delete the files permanently", "clean the kitchen", "free the slaves", "fix the bug"};
        for (String o : others) assertNull(o, parse(o));
    }
}
