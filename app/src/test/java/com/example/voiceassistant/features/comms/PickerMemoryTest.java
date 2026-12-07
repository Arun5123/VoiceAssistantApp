package com.example.voiceassistant.features.comms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.app.Application;

import com.example.voiceassistant.models.Contact;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** The "the Ravi I called yesterday" memory: a chosen number, keyed by the spoken name. */
@RunWith(RobolectricTestRunner.class)
public class PickerMemoryTest {

    @Test
    public void remembersTheChosenNumberForThatName() {
        Application app = RuntimeEnvironment.getApplication();
        PickerMemory.remember(app, "Ravi", new Contact("1", "Ravi Kumar", "+91 98765 43210"));
        assertEquals("919876543210", PickerMemory.recallNumber(app, "ravi"));
        assertNull(PickerMemory.recallNumber(app, "Ravi S"));
        PickerMemory.forget(app, "Ravi");
        assertNull(PickerMemory.recallNumber(app, "Ravi"));
    }
}
