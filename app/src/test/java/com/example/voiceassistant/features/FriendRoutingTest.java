package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Batch 11 friend feature: its phrases reach it through the real registry order, the neighbouring
 * phrases keep their older owner (health's breathing offer, games' bored line, memory's "remember
 * that"), and nothing in the common command list is taken by it.
 */
public class FriendRoutingTest {
    private static final String ME = "FriendFeature";

    private static final List<String> OURS = new ArrayList<>();

    private static void ours(String... phrases) {
        for (String s : phrases) OURS.add(s);
    }

    static {
        ours("I'm sad", "I'm so sad today", "I feel lonely", "I'm worried about my exam tomorrow", "my boss shouted at me", "I'm so proud of my son",
                "I'm exhausted", "I'm angry with my brother", "I had a fight with my wife", "I miss my mother", "nobody cares about me", "I hate my job",
                "I can't sleep", "I failed my exam", "my grandfather passed away", "I'm stressed about the release tomorrow", "I had a bad day",
                "I want to die", "I feel like ending my life", "I don't want to live anymore", "I'm so sad I want to die", "I want to kill myself",
                "I have an interview tomorrow", "my mother is in hospital", "I'm starting gym from Monday", "my father's surgery is tomorrow",
                "I have an exam on Friday", "I have a presentation on Monday", "I'm going to Ooty next week", "my son has fever",
                "I got promoted", "I passed my exam", "I got the job", "we won the match", "I have good news",
                "talk to me", "let's chat", "I'm bored", "tell me something", "cheer me up", "keep me company",
                "be more casual", "be formal", "talk to me like a friend", "talk normally", "call me Chief", "what do you call me", "call me by my name",
                "stop friend nudges", "turn on friend nudges", "stop asking about my life", "what's going on in my life", "my mother is better now",
                "my work anniversary is on June 5", "forget about my interview");
    }

    /** Phrases next to ours that keep their old owner ("-" = built-in or web answer). */
    private static final Map<String, String> KEPT = new LinkedHashMap<>();

    private static void k(String owner, String... phrases) {
        for (String s : phrases) KEPT.put(s, owner);
    }

    static {
        k("HealthFeature", "I'm stressed", "I am stressed", "I'm so stressed");
        k("GamesFeature", "I'm feeling bored", "tell me a fact", "tell me a story", "quiz me", "I'm bored of this song");
        k("MemoryFeature", "remember that I have an interview tomorrow", "remember that my mother's birthday is on 5 May", "do you remember my interview");
        k("DiaryFeature", "ask me about my day at 9 pm");
        k("HealthReminderFeature", "don't remind me to sleep");
        k("MoneyFeature", "I got 5000 salary");
        // "good morning" is not pinned here: MorningFeature only takes it in the morning hours, so the owner depends on the clock.
        k("ProfileFeature", "my name is Arun");
        k("-", "I have a meeting tomorrow", "remind me about my interview tomorrow", "what time is it", "how to prepare for an interview", "call me later",
                "call me back", "I'm low on battery", "I got a call from Ravi", "how are you", "I won't be late", "my phone is dead", "I'm going to be late for the interview",
                "my interview got cancelled", "I got it", "what is a surgery", "tell me something about India", "I miss my phone", "I failed to login",
                "I'm lost in Chennai", "talk to Ravi", "I want to talk to my mother", "my mother is calling", "I have a headache",
                "how are you doing today", "what is the suicide rate in India", "this heat is killing me", "I'm dying to see that movie");
    }

    private static String owner(String spoken) {
        return Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(spoken)).replace("(early)", "");
    }

    @Test
    public void friendPhrasesReachTheFriend() {
        List<String> problems = new ArrayList<>();
        for (String s : OURS) {
            String got = owner(s);
            if (!got.equals(ME)) problems.add("'" + s + "': expected " + ME + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void neighbouringPhrasesKeepTheirOwner() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : KEPT.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void commonCommandsAreNotStolenByTheFriend() {
        List<String> problems = new ArrayList<>();
        for (String s : Batch9CollisionTest.COMMON) {
            String got = owner(s);
            if (got.equals(ME)) problems.add("'" + s + "' taken by " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }
}
