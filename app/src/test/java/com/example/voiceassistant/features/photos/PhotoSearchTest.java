package com.example.voiceassistant.features.photos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;

public class PhotoSearchTest {
    /** Saturday 31 October 2026, 5 PM. */
    private static long now() {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.OCTOBER, 31, 17, 0, 0);
        return c.getTimeInMillis();
    }

    private static int[] dayOf(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return new int[]{c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)};
    }

    @Test
    public void readsPastDates() {
        long[] r = PastDates.range("from last sunday", now());
        assertEquals(25, dayOf(r[0])[2]);
        r = PastDates.range("yesterday", now());
        assertEquals(30, dayOf(r[0])[2]);
        r = PastDates.range("on 18 december", now());
        assertEquals(2025, dayOf(r[0])[0]); // still to come this year: last year's
        r = PastDates.range("from 18 october", now());
        assertEquals(2026, dayOf(r[0])[0]);
        assertNull(PastDates.range("of the beach", now()));
    }

    @Test
    public void matchesPhotoSearchesOnly() {
        PhotoSearchFeature f = new PhotoSearchFeature();
        assertTrue(f.matches("show photos from last sunday"));
        assertTrue(f.matches("photos of the beach"));
        assertTrue(f.matches("find pictures of my dog"));
        assertFalse(f.matches("open photos"));
        assertFalse(f.matches("take a photo"));
    }

    @Test
    public void matchesLabelsWithSynonyms() {
        assertTrue(PhotoLibrary.Synonyms.matches("the sea", "sky,beach,sand,"));
        assertTrue(PhotoLibrary.Synonyms.matches("dogs", "dog,pet,"));
        assertFalse(PhotoLibrary.Synonyms.matches("cat", "dog,pet,"));
    }
}
