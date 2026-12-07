package com.example.voiceassistant.features.guard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.friend.Phone;
import com.example.voiceassistant.utils.Secrets;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Batch 12 decision 2 mitigation: confirm before refusing an ambiguous long number. "Track my order 4992 7398 7169" is
 * asked about ("is it a card or Aadhaar number?") instead of refused at once; the question never reads the number back;
 * yes / "it's a card" refuses, no / "it's an order number" runs the sentence, anything else drops the number.
 */
public class SecretConfirmTest {
    private static final String ORDER = "track my order 499273987169";

    private static MarkedConversation conv() {
        return new MarkedConversation(new Phone().ctx);
    }

    @Test
    public void namedSecretsAreNotAskedAbout() {
        MarkedConversation c = conv();
        assertFalse(SecretConfirm.ask(c, "my card number is 4111111111111111", () -> { }));
        assertFalse(SecretConfirm.ask(c, "my otp is 482913", () -> { }));
        assertFalse(SecretConfirm.ask(c, "set an alarm for 6 am", () -> { }));
        assertTrue(c.said.isEmpty());
    }

    @Test
    public void theQuestionNeverReadsTheNumberBack() {
        MarkedConversation c = conv();
        assertTrue(SecretConfirm.ask(c, ORDER, () -> { }));
        assertEquals(SecretConfirm.question(false), c.last());
        assertFalse(c.last(), c.last().matches(".*\\d.*"));
        assertTrue(c.last().contains("card or Aadhaar"));
        c.tamil = true;
        assertTrue(SecretConfirm.ask(c, ORDER, () -> { }));
        assertTrue(c.last(), c.last().contains("ஆதார்") && !c.last().matches(".*\\d.*"));
    }

    @Test
    public void yesOrNamingTheSecretRefuses() {
        String[] yes = {"yes", "yeah it is", "it's a card", "yes my debit card", "aadhaar", "no it's a card"};
        for (String y : yes) {
            MarkedConversation c = conv();
            AtomicInteger ran = new AtomicInteger();
            SecretConfirm.ask(c, ORDER, ran::incrementAndGet);
            assertTrue(y, c.user(y));
            assertEquals(y, Secrets.refusal(false), c.last());
            assertEquals(y, 0, ran.get());
        }
    }

    @Test
    public void noOrNamingAnOrderRunsTheSentence() {
        String[] no = {"no", "no it's an order number", "it's my parcel tracking number", "not a card", "it's a ticket pnr", "இல்லை", "ஆர்டர் நம்பர்"};
        for (String n : no) {
            MarkedConversation c = conv();
            AtomicInteger ran = new AtomicInteger();
            SecretConfirm.ask(c, ORDER, ran::incrementAndGet);
            assertTrue(n, c.user(n));
            assertEquals(n, 1, ran.get());
            assertFalse(n, c.last().equals(Secrets.refusal(false)));
        }
    }

    @Test
    public void anythingElseIsANewRequestAndTheNumberIsDropped() {
        MarkedConversation c = conv();
        AtomicInteger ran = new AtomicInteger();
        SecretConfirm.ask(c, ORDER, ran::incrementAndGet);
        int said = c.said.size();
        assertFalse(c.user("set an alarm for 6 am"));
        assertEquals(0, ran.get());
        assertEquals(said, c.said.size());
    }
}
