package com.example.voiceassistant.features.perf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.example.voiceassistant.features.ai.AiPolicy;

import org.junit.Test;

/** The 0.5B model is only for plain chat, and its replies may not invent digits, names or places. */
public class AiPolicyTest {
    @Test
    public void plainChatMayConsultTheModel() {
        for (String s : new String[]{"i had a really long day at work", "the movie last night was great", "my evening was pretty quiet",
                "let us talk about something fun", "i feel like going for a walk"}) {
            assertNull(s, AiPolicy.blockReason(s));
        }
    }

    @Test
    public void commandShapedSentencesNeverGoToTheModel() {
        for (String s : new String[]{"open whatsapp", "call ravi", "set an alarm for six", "remind me to drink water", "play some music",
                "turn on the torch", "what is the time", "how much is 5 plus 5", "send a message to the team"}) {
            assertEquals(s, "command", AiPolicy.blockReason(s));
        }
    }

    @Test
    public void healthMoneyAndFamilySentencesNeverGoToTheModel() {
        assertEquals("health", AiPolicy.blockReason("i have a headache and fever"));
        assertEquals("health", AiPolicy.blockReason("should i take this medicine"));
        assertEquals("health", AiPolicy.blockReason("எனக்கு காய்ச்சல்"));
        assertEquals("money", AiPolicy.blockReason("i am worried about my salary"));
        assertEquals("money", AiPolicy.blockReason("i owe him 500 rupees"));
        assertEquals("money", AiPolicy.blockReason("பணம் இல்லை"));
        assertEquals("family", AiPolicy.blockReason("my mother is visiting tomorrow"));
        assertEquals("family", AiPolicy.blockReason("amma was angry"));
        assertEquals("family", AiPolicy.blockReason("அப்பா வந்தார்"));
        assertEquals("empty", AiPolicy.blockReason("  "));
    }

    @Test
    public void invented_digits_are_rejected_unless_the_user_said_them() {
        // the BUG-15 reply
        assertNull(AiPolicy.filterReply("Sure, your locker number is 4521. Want to hear more?", "be formal"));
        assertNull(AiPolicy.filterReply("That sounds like 3 hours of work.", "i worked all day"));
        assertNotNull(AiPolicy.filterReply("Wow, 3 hours is a lot. How did it go?", "i worked for 3 hours"));
    }

    @Test
    public void invented_names_and_places_are_rejected_unless_the_user_said_them() {
        assertNull(AiPolicy.filterReply("That sounds fun. Did Ravi come along?", "i went out last night"));
        assertNull(AiPolicy.filterReply("Was it nice in Chennai today?", "the weather is nice"));
        assertNotNull(AiPolicy.filterReply("Was it nice in Chennai today?", "it was nice in chennai today"));
        assertNotNull("sentence-initial capitals and common openers are fine",
                AiPolicy.filterReply("Honestly, that sounds relaxing. What did you do then?", "i sat by the sea"));
        assertNotNull("the user's own name is allowed", AiPolicy.filterReply("That sounds tough, Arun. How are you holding up?", "work was hard", "Arun"));
        assertNull("without it, the name is invented", AiPolicy.filterReply("That sounds tough, Arun. How are you holding up?", "work was hard"));
        assertNotNull(AiPolicy.filterReply("I like that. Jarvis is listening.", "i like music"));
        assertNull(AiPolicy.filterReply(null, "x"));
    }
}
