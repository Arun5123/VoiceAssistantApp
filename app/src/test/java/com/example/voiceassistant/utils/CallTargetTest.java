package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.FeatureRegistry;

import org.junit.Test;

/** BUG-27 / BUG-28: the call parser, through the same cleaning the router applies. */
public class CallTargetTest {
    /** What route() does to a spoken sentence before the call test. */
    private static String routed(String spoken) {
        String c = QueryRewriter.clean(TextMatcher.normalize(spoken));
        return CallTarget.rewrite(c);
    }

    @Test
    public void callPhrasingsBecomeCallName() {
        assertEquals("call ravi", routed("ring up Ravi"));
        assertEquals("call ravi", routed("please ring up Ravi"));
        assertEquals("call ravi", routed("give Ravi a ring"));
        assertEquals("call ravi", routed("give Ravi a call"));
        assertEquals("call amma", routed("give a ring to Amma"));
        assertEquals("call ravi kumar", routed("phone Ravi Kumar"));
        assertEquals("call ravi", routed("call up Ravi"));
        assertEquals("call ravi", routed("call Ravi"));
        for (String s : new String[]{"ring up Ravi", "give Ravi a ring", "phone Priya", "call Ravi", "dial amma", "ring ravi"}) {
            assertTrue(s, SpeechProcessor.isCallRequest(routed(s)));
        }
    }

    @Test
    public void callWordsThatAreNotCalls() {
        for (String s : new String[]{"call of duty release date", "call of duty", "call it a day", "call me later", "call center number of sbi",
                "call forwarding settings", "call history", "ring the bell", "call of the wild author"}) {
            String c = routed(s);
            assertFalse(s + " -> " + c, SpeechProcessor.isCallRequest(c));
        }
        // phone as a noun stays a noun
        for (String s : new String[]{"phone number of ravi", "phone price under 20000", "phone is slow", "phone battery"}) {
            assertEquals(s, routed(s).startsWith("call "), false);
        }
    }

    @Test
    public void emergencyCallsAreRecognised() {
        assertEquals("100", CallTarget.emergencyNumber("call the police"));
        assertEquals("108", CallTarget.emergencyNumber("call ambulance"));
        assertEquals("101", CallTarget.emergencyNumber("call the fire station"));
        assertEquals("112", CallTarget.emergencyNumber("call emergency services"));
        assertNull(CallTarget.emergencyNumber("call ravi"));
        assertNull(CallTarget.emergencyNumber("call police academy director"));
    }

    @Test
    public void noFeatureTakesThemAndTheyAreNotSwallowedByTheRegistry() {
        for (String s : new String[]{"call of duty release date", "ring up ravi", "give ravi a ring", "call it a day"}) {
            assertFalse(s, FeatureRegistry.matchesAny(routed(s)));
        }
    }
}
