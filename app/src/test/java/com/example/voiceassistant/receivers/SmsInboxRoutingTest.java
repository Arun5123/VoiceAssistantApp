package com.example.voiceassistant.receivers;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Batch 16 (S10): a find-my-phone command SMS ("<code> locate / ring", right or wrong code) reaches find-my-phone only, so the code
 * is never kept by companion mode, the money book or the expense tracker. Everything else still goes to all four handlers.
 */
public class SmsInboxRoutingTest {
    @Test
    public void findPhoneCommandsGoToFindPhoneOnly() {
        for (String body : new String[]{"tiger42x locate", "TIGER42X LOCATE", "wrongcode ring", " abcdef  locate "}) {
            assertEquals(body, 1, SmsInbox.handlersFor(body).size());
            assertEquals(body, "findphone", SmsInbox.handlersFor(body).get(0).name);
        }
    }

    @Test
    public void ordinarySmsGoesToEveryHandler() {
        for (String body : new String[]{"Rs 500 debited from a/c XX1234", "please locate the file", "abc locate", "call me", "", null}) {
            assertEquals(String.valueOf(body), 4, SmsInbox.handlersFor(body).size());
        }
    }
}
