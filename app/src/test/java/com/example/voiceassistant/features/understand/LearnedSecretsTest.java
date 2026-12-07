package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** BUG-33: the learning store never keeps a card or login secret. */
public class LearnedSecretsTest {
    private static final class Mem implements Learned.Backing {
        String json = "";
        @Override public String read() { return json; }
        @Override public void write(String j) { json = j; }
    }

    @Test
    public void secretsAreNotLearned() {
        Mem m = new Mem();
        Learned l = new Learned(m);
        assertFalse(l.learn("my cvv is 123", "call ravi"));
        assertFalse(l.learn("buzz ravi", "call ravi 4111 1111 1111 1111"));
        assertFalse(l.learnPattern("my otp is {name} 456789", "call {name}"));
        assertNull(l.apply("my cvv is 123"));
        assertTrue(m.json.isEmpty());
        assertTrue(l.learn("buzz ravi", "call ravi"));
    }
}
