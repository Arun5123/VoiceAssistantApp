package com.example.voiceassistant.features.phonehealth;

/** Shared test data for the phone health tests (and a sanity check of it). */
public class FixturesTest {
    static final long NOW = 1_800_000_000_000L;
    static final long DAY = AppPicks.DAY;
    static final long MIN = 60_000L;

    static AppStat app(String label, long cacheMb, long lastUsedDaysAgo, long fgMin, long svcMin) {
        return new AppStat("pkg." + label.toLowerCase().replace(' ', '_'), label, false, NOW - 400 * DAY,
                lastUsedDaysAgo < 0 ? 0 : NOW - lastUsedDaysAgo * DAY, fgMin * MIN, svcMin * MIN, cacheMb * Sizes.MB, 200 * Sizes.MB);
    }

    static MediaFile file(String name, String folder, long mb, long daysOld) {
        return new MediaFile("content://media/external/file/" + name.hashCode() + folder.hashCode(), name, folder, mb * Sizes.MB, NOW - daysOld * DAY);
    }

    static Snapshot snapshot() {
        Snapshot s = new Snapshot();
        s.now = NOW;
        s.ownPackage = "com.example.voiceassistant";
        s.ignore.add(s.ownPackage);
        s.totalBytes = 128 * Sizes.GB;
        s.freeBytes = 3 * Sizes.GB;
        s.batteryPct = 64;
        s.batteryHealth = 2;
        s.batteryTempC = 31.4;
        s.usageAccess = true;
        s.filesVisible = true;
        s.allMediaVisible = true;
        s.ownCacheBytes = 40 * Sizes.MB;
        s.apps.add(app("Chrome", 800, 0, 50, 0));
        s.apps.add(app("Instagram", 400, 0, 130, 0));
        s.apps.add(app("Spotify", 120, 1, 10, 180));
        s.apps.add(app("Candy Crush", 5, 120, 0, 0));
        s.apps.add(app("Old Game", 1, -1, 0, 0));
        s.files.add(file("movie.mkv", "Download/", 1500, 200));
        s.files.add(file("setup.apk", "Download/", 30, 120));
        s.files.add(file("new.pdf", "Download/", 40, 5));
        return s;
    }

    @org.junit.Test
    public void snapshotIsConsistent() {
        Snapshot s = snapshot();
        org.junit.Assert.assertTrue(s.storageLow());
        org.junit.Assert.assertEquals(5, s.apps.size());
    }
}
