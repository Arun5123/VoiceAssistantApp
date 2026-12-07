package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Batch-9 review: everyday commands that existed before batch 9 must not be taken by a batch-9
 * feature. For each common command, the first matching feature (early pass, then normal pass)
 * must not be one of the new batch-9 feature classes. Phrases a batch-9 feature is meant to own
 * (e.g. "did I pay my electricity bill" now goes to BillCheckFeature) are not listed here.
 */
public class Batch9CollisionTest {

    /** Feature classes added in batch 9. */
    private static final Set<String> NEW = new HashSet<>(Arrays.asList(
            "LockScreenFeature", "ShortcutsFeature", "VaultFeature", "GroupMsgFeature", "AutoDeclineFeature",
            "CallScreenFeature", "TriggersFeature", "FocusFilterFeature", "SplitBillFeature", "SubscriptionsFeature",
            "BillCheckFeature", "ReadAloudFeature", "OnThisDayFeature", "IrRemoteFeature"));

    /** Everyday commands owned by older features, built-ins or the web answers. */
    static final String[] COMMON = {
            "what's the weather", "will it rain tomorrow", "weather in Chennai",
            "what time is it", "what's the date today", "what day is it",
            "call Ravi", "call Amma", "call mom on WhatsApp", "dial 9876543210",
            "message Ravi I'm on the way", "send a message to Amma", "text Priya that I'll be late",
            "send a WhatsApp to Ravi saying hi", "tell Ravi I'll be late", "reply to Ravi",
            "remind me to buy milk at 6 pm", "remind me to call Amma tomorrow", "set an alarm for 6 am",
            "set a timer for 10 minutes", "what are my reminders", "cancel my alarm",
            "play music", "play Ilaiyaraaja songs", "pause the music", "next song",
            "open WhatsApp", "open YouTube", "open the camera", "take a selfie",
            "how much did I spend this month", "how much did I spend on food", "what's my balance",
            "pay Ravi 200", "when is my electricity bill due",
            "what did I miss", "any missed calls", "who called me",
            "read my messages", "read my notifications", "any new messages", "read my emails",
            "read this text", "read the screen",
            "good night", "good morning", "how are you", "tell me a joke", "who are you",
            "turn on the torch", "turn on bluetooth", "turn off wifi", "volume up", "volume down",
            "increase the brightness", "turn on do not disturb", "battery level",
            "take a note", "what's on my shopping list", "add milk to my shopping list",
            "what's on my calendar today", "do I have any meetings tomorrow",
            "translate good morning to Hindi", "what is the capital of France", "who is the prime minister of India",
            "navigate to the airport", "where am I", "how far is Madurai",
            "show my photos", "show me photos from last year", "take a screenshot",
            "start a focus session", "I'm driving", "I'm in a meeting till 4",
            "how many steps today", "did I take my medicine", "how was my day",
            "split screen", "scan this to pdf", "remember my passport is in the cupboard",
            "what's my name", "search for biryani recipes", "set volume to 50 percent",
            "lock the phone", "send my location to Amma", "stop", "cancel",
            // borderline phrases next to the new features
            "tell my family I'll be late", "send a voice message to Ravi", "answer the call", "reject the call",
            "who owes me", "remind me to call Amma when I reach home", "is driving mode on", "turn on driving mode",
            "what happened on this day in history", "summarise this article", "read it aloud",
            "what's my wifi password", "save this contact", "delete this photo", "connect to my earbuds",
            "how much is Netflix", "what's the score", "schedule a message to Ravi tomorrow at 9",
            "set a reminder for my insurance renewal", "open settings", "how much did I spend on Netflix",
    };

    static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        // Batch 12 C4: a capability question keeps its "can you" (as SpeechProcessor.route does)
        if (com.example.voiceassistant.features.datareview.Capabilities.asked(normalized) != null) return normalized;
        return QueryRewriter.clean(normalized);
    }

    static String firstMatch(String command) {
        for (boolean early : new boolean[] {true, false}) {
            for (Feature f : FeatureRegistry.all()) {
                if (f.overridesBuiltIns() != early) continue;
                if (f.matches(command)) return f.getClass().getSimpleName() + (early ? "(early)" : "");
            }
        }
        return "-";
    }

    /** Prints the first match for every common command (used to diff against the pre-batch snapshot). */
    @Test
    public void printFirstMatches() {
        if (System.getProperty("batch9.print") == null) return;
        for (String s : COMMON) System.out.println("ROUTE\t" + s + "\t" + firstMatch(prepare(s)));
    }

    @Test
    public void commonCommandsAreNotStolenByBatch9Features() {
        List<String> problems = new ArrayList<>();
        for (String s : COMMON) {
            String got;
            try {
                got = firstMatch(prepare(s));
            } catch (RuntimeException e) {
                problems.add("'" + s + "': matches() threw " + e);
                continue;
            }
            String name = got.replace("(early)", "");
            if (NEW.contains(name)) problems.add("'" + s + "' taken by " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }
}
