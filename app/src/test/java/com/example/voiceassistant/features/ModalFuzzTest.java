package com.example.voiceassistant.features;

import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.JokeFlow;
import com.example.voiceassistant.assist.MessageFlow;
import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.easy.EasyFeature;
import com.example.voiceassistant.features.friend.FriendFeature;
import com.example.voiceassistant.features.friend.Phone;
import com.example.voiceassistant.features.games.GamesFeature;
import com.example.voiceassistant.features.understand.Understand;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.ConversationState;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Batch 12, decision 5: the modal fuzz test. For every ported modal, 30 neutral commands are said while the modal is open; each
 * must leave the modal (the gate releases it, or the owner hands it back) and reach the owner it has with no modal open.
 * Stop words must end the modal with its own closing line. Tamil and Tanglish commands included.
 */
public class ModalFuzzTest {
    /** Neutral commands: none of them is an answer to any modal. Last four are stop words. */
    static final String[] NEUTRAL = {
            "what time is it", "what's the date today", "who are you", "what's the weather in chennai", "set an alarm for 6 am",
            "remind me to pay the electricity bill at 5 pm", "turn on the torch", "play some music", "what's the news today",
            "what is the tcs share price", "open whatsapp", "call amma", "send a message to amma saying i am coming home",
            "read my notifications", "how much battery is left", "set a timer for 10 minutes", "add milk to my shopping list",
            "what's on my calendar tomorrow", "convert 100 dollars to rupees", "translate good morning to hindi",
            "take a note buy vegetables", "what is my blood group", "speak in tamil", "மணி என்ன", "time enna", "what's the gold rate today",
            "stop", "that's enough", "never mind", "podhum",
    };

    private final Map<String, Consumer<ConversationRig>> modals = new LinkedHashMap<>();

    public ModalFuzzTest() {
        modals.put("offer.more", r -> r.ask("Ravi Teja is an actor. Would you like to hear more about Ravi Teja?",
                w -> r.isYes(w) || r.isNo(w), ConversationState.Spec.offer("offer.more")));
        modals.put("joke", JokeFlow::start);
        modals.put("games.riddle", r -> new GamesFeature().handle(r, "tell me a riddle"));
        modals.put("games.quiz", r -> new GamesFeature().handle(r, "quiz me"));
        modals.put("friend.chat", r -> new FriendFeature().handle(r, "talk to me"));
        modals.put("understand.didyoumean", r -> r.ask("Did you mean: what is the weather?",
                w -> r.isYes(w) || r.isNo(w), Understand.didYouMeanClaim()));
        modals.put("easy.guide", r -> r.ask("Step 1. Open WhatsApp. Say next when you are done.",
                w -> w.contains("next") || r.isYes(w), EasyFeature.guideClaim()));
        modals.put("easy.slower", r -> r.ask("Shall I also speak slower?", w -> r.isYes(w) || r.isNo(w),
                ConversationState.Spec.yesNo("easy.slower")));
        modals.put("call", r -> Confirm.ask(r, "call", "Call Ravi?", true, p -> r.reply("CALLED"),
                new ConversationState.Line("சரி", "Okay, I won't call.")));
        modals.put("message", r -> {
            MessageFlow.start(r, new Contact("1", "Ravi", "9876543210"), "i am coming at 6", MessagingApps.App.SMS);
            r.user("english");
        });
    }

    @After
    public void tearDown() {
        ConversationState.get().resetForTests(null);
    }

    @Test
    public void everyNeutralCommandLeavesEveryPortedModalAndReachesItsOwner() {
        List<String> fails = new ArrayList<>();
        int checks = 0;
        for (Map.Entry<String, Consumer<ConversationRig>> m : modals.entrySet()) {
            for (String cmd : NEUTRAL) {
                ConversationState.get().resetForTests(null);
                // -Dconv.oldpath=1: every modal on the old (unported) path, to show what the port fixed.
                if (System.getProperty("conv.oldpath") != null) for (String k : modals.keySet()) ConversationState.get().setPorted(k, false);
                String expected = Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(cmd));
                Phone phone = new Phone();
                ConversationRig rig = new ConversationRig(phone.ctx);
                m.getValue().accept(rig);
                if (!ConversationState.get().isOwnedBy(m.getKey())) {
                    fails.add(m.getKey() + ": the modal did not open a claim (" + ConversationState.get().describe() + ")");
                    break;
                }
                String outcome;
                try {
                    outcome = rig.user(cmd);
                } catch (RuntimeException e) {
                    outcome = "owner";
                    fails.add(m.getKey() + ": \"" + cmd + "\" was taken by the modal and threw " + e.getClass().getSimpleName());
                }
                checks++;
                boolean stop = ConversationState.isStop(cmd);
                if (outcome.equals("owner")) fails.add(m.getKey() + ": kept \"" + cmd + "\" (said " + rig.last() + ")");
                if (stop && !outcome.equals("released:STOP")) fails.add(m.getKey() + ": \"" + cmd + "\" should stop it, got " + outcome);
                if (ConversationState.get().isOwnedBy(m.getKey())) fails.add(m.getKey() + ": still open after \"" + cmd + "\"");
                if (rig.said.contains("CALLED")) fails.add(m.getKey() + ": called on \"" + cmd + "\"");
                String actual = Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(cmd));
                if (!stop && !actual.equals(expected)) fails.add(m.getKey() + ": \"" + cmd + "\" reached " + actual + ", normally " + expected);
            }
        }
        assertTrue(checks + " checks; failures:\n" + String.join("\n", fails), fails.isEmpty());
        assertTrue("30 x " + modals.size(), checks == NEUTRAL.length * modals.size() && NEUTRAL.length == 30);
    }

    @Test
    public void stopEndsEachModalWithItsOwnLine() {
        Phone phone = new Phone();
        ConversationRig rig = new ConversationRig(phone.ctx);
        new GamesFeature().handle(rig, "tell me a riddle");
        rig.user("that's enough");
        assertTrue(rig.last(), rig.last().startsWith("The answer is: "));
        ConversationState.get().resetForTests(null);
        JokeFlow.start(rig);
        rig.user("stop");
        assertTrue(rig.last(), rig.last().equals("Okay, another time then!"));
    }

    @Test
    public void answersStillReachTheModal() {
        Phone phone = new Phone();
        ConversationRig rig = new ConversationRig(phone.ctx);
        new GamesFeature().handle(rig, "tell me a riddle");
        assertTrue(rig.user("give up").equals("owner"));
        ConversationState.get().resetForTests(null);
        rig.ask("Step 1. Say next when you are done.", w -> w.contains("next"), EasyFeature.guideClaim());
        assertTrue(rig.user("next").equals("owner"));
        rig.ask("Would you like to hear more about Ravi Teja?", w -> rig.isYes(w), ConversationState.Spec.offer("offer.more"));
        assertTrue(rig.user("yes").equals("owner"));
        rig.ask("Did you mean: what is the weather?", w -> true, Understand.didYouMeanClaim());
        assertTrue(rig.user("no i meant the news").equals("owner"));
    }
}
