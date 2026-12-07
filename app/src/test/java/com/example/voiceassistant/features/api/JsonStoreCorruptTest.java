package com.example.voiceassistant.features.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.app.Application;
import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** A value that stops parsing is copied aside, never silently dropped (A01). */
@RunWith(RobolectricTestRunner.class)
public class JsonStoreCorruptTest {

    @Test
    public void keepsTheUnparseableValueAndStillAnswers() {
        Application app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("feature_corrupt_test", Context.MODE_PRIVATE).edit()
                .putString("items", "[{\"name\":").commit();

        JsonStore store = JsonStore.of(app, "corrupt_test");
        assertEquals(0, store.array("items").length());
        assertEquals("[{\"name\":", store.string(JsonStore.CORRUPT_PREFIX + "items", null));
        assertNull(store.string(JsonStore.CORRUPT_PREFIX + "other", null));
    }

    @Test
    public void aSecondReadDoesNotOverwriteTheKeptCopy() {
        Application app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("feature_corrupt_test2", Context.MODE_PRIVATE).edit()
                .putString("obj", "{oops").commit();

        JsonStore store = JsonStore.of(app, "corrupt_test2");
        store.object("obj");
        app.getSharedPreferences("feature_corrupt_test2", Context.MODE_PRIVATE).edit()
                .putString("obj", "{oops2").commit();
        store.object("obj");
        assertEquals("{oops", store.string(JsonStore.CORRUPT_PREFIX + "obj", null));
    }
}
