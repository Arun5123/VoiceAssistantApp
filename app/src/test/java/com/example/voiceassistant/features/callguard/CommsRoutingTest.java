package com.example.voiceassistant.features.callguard;

import static org.junit.Assert.assertEquals;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.features.groupmsg.GroupMsgFeature;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Batch-9 comms features in registry order: group messages, auto-decline and call screening get
 * their phrases, and don't take other features' phrases. Works with the registry before and after
 * the three lines are added (inserts them before FamilyFeature when missing).
 */
public class CommsRoutingTest {

    private static List<Feature> registry() {
        List<Feature> out = new ArrayList<>(FeatureRegistry.all());
        for (Feature f : out) if (f instanceof GroupMsgFeature) return out;
        int at = 0;
        for (int i = 0; i < out.size(); i++) {
            if (out.get(i).getClass().getSimpleName().equals("FamilyFeature")) at = i;
        }
        out.add(at, new CallScreenFeature());
        out.add(at, new AutoDeclineFeature());
        out.add(at, new GroupMsgFeature());
        return out;
    }

    private static final List<Feature> ALL = registry();

    private static String prepare(String spoken) {
        return QueryRewriter.clean(TextMatcher.normalize(spoken));
    }

    private static String first(String spoken) {
        String command = prepare(spoken);
        for (boolean early : new boolean[]{true, false}) {
            for (Feature f : ALL) {
                if (f.overridesBuiltIns() != early) continue;
                if (f.matches(command)) return f.getClass().getSimpleName();
            }
        }
        return "<none>";
    }

    private static void expect(String owner, String... phrases) {
        for (String p : phrases) assertEquals(p + "  [" + prepare(p) + "]", owner, first(p));
    }

    @Test
    public void groupMessages() {
        expect("GroupMsgFeature",
                "Tell the family group I'll be late",
                "Message the office group that the meeting is moved to 4",
                "Let the cricket group know I can't make it",
                "Family group means Kutty Family",
                "Which groups do you know?");
    }

    @Test
    public void autoDecline() {
        expect("AutoDeclineFeature",
                "If anyone calls in the next hour, text them I'm in a meeting",
                "Decline calls till 5 except Amma",
                "Stop declining",
                "Am I declining calls?");
    }

    @Test
    public void callScreening() {
        expect("CallScreenFeature",
                "Turn on call screening",
                "Silence spam calls",
                "That was spam");
        // batch 14g: call answering (spoken assistant) now owns this question.
        expect("CallAnswerFeature", "Can you answer calls for me?");
    }

    @Test
    public void othersKeepTheirPhrases() {
        for (String p : new String[]{"tell Ravi I'll be late", "message Amma that I reached", "call Amma",
                "who called me today", "I'm in a meeting until 4", "send a voice message to the family group",
                "analyse my WhatsApp messages", "remind me if I haven't called Amma in 3 days", "auto reply to Amma while I'm driving",
                "answer the call", "what did I miss"}) {
            String owner = first(p);
            if (owner.equals("GroupMsgFeature") || owner.equals("AutoDeclineFeature") || owner.equals("CallScreenFeature")) {
                throw new AssertionError(p + " was taken by " + owner);
            }
        }
    }
}
