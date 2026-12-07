package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Remove all your medicines?" must only be confirmed by a real confirmation. */
public class MedsRemoveReplyTest {
    @Test
    public void confirmations() {
        assertTrue(MedsFeature.confirmsRemove("remove them"));
        assertTrue(MedsFeature.confirmsRemove("yes delete it"));
        assertTrue(MedsFeature.confirmsRemove("delete all"));
        assertTrue(MedsFeature.confirmsRemove("Remove."));
    }

    @Test
    public void otherDeletesAreNewCommands() {
        // "delete my shopping list" used to wipe every medicine.
        assertFalse(MedsFeature.confirmsRemove("delete my shopping list"));
        assertFalse(MedsFeature.confirmsRemove("remove milk from the list"));
        assertFalse(MedsFeature.confirmsRemove("don't remove them"));
        assertFalse(MedsFeature.confirmsRemove(null));
    }
}
