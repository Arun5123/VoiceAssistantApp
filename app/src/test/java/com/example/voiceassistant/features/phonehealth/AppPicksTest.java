package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class AppPicksTest {

    @Test
    public void cacheHogsBiggestFirstAboveFiftyMbNeverJarvis() {
        List<AppStat> apps = new ArrayList<>();
        apps.add(FixturesTest.app("Small", 10, 0, 0, 0));
        apps.add(FixturesTest.app("Chrome", 800, 0, 0, 0));
        apps.add(FixturesTest.app("Instagram", 400, 0, 0, 0));
        apps.add(new AppStat("me", "Jarvis", false, 0, 0, 0, 0, 900 * Sizes.MB, 0));
        List<AppStat> hogs = AppPicks.cacheHogs(apps, "me");
        assertEquals(2, hogs.size());
        assertEquals("Chrome", hogs.get(0).label);
        assertEquals("Instagram", hogs.get(1).label);
    }

    @Test
    public void cacheHogsCappedAtFive() {
        List<AppStat> apps = new ArrayList<>();
        for (int i = 0; i < 9; i++) apps.add(FixturesTest.app("App" + i, 100 + i, 0, 0, 0));
        assertEquals(AppPicks.MAX_CACHE_APPS, AppPicks.cacheHogs(apps, "x").size());
    }

    @Test
    public void unusedSkipsSystemNewAndRecentApps() {
        long now = FixturesTest.NOW, day = AppPicks.DAY;
        List<AppStat> apps = new ArrayList<>();
        apps.add(new AppStat("a", "Recent", false, now - 400 * day, now - 3 * day, 0, 0, 0, 0));
        apps.add(new AppStat("b", "Dusty", false, now - 400 * day, now - 45 * day, 0, 0, 0, 0));
        apps.add(new AppStat("c", "Never", false, now - 400 * day, 0, 0, 0, 0, 900));
        apps.add(new AppStat("d", "System", true, now - 400 * day, 0, 0, 0, 0, 0));
        apps.add(new AppStat("e", "JustInstalled", false, now - 5 * day, 0, 0, 0, 0, 0));
        apps.add(new AppStat("f", "Launcher", false, now - 400 * day, 0, 0, 0, 0, 0));
        List<AppStat> unused = AppPicks.unused(apps, Collections.singleton("f"), now);
        assertEquals(2, unused.size());
        assertEquals("Never", unused.get(0).label);
        assertEquals("Dusty", unused.get(1).label);
        assertEquals(-1, AppPicks.daysUnused(unused.get(0), now));
        assertEquals(45, AppPicks.daysUnused(unused.get(1), now));
    }

    @Test
    public void foregroundAndBackgroundUsers() {
        List<AppStat> apps = new ArrayList<>();
        apps.add(FixturesTest.app("Instagram", 0, 0, 130, 0));
        apps.add(FixturesTest.app("Chrome", 0, 0, 50, 0));
        apps.add(FixturesTest.app("Blip", 0, 0, 2, 0));
        apps.add(FixturesTest.app("Spotify", 0, 0, 10, 180));
        apps.add(FixturesTest.app("Maps", 0, 0, 40, 60));
        List<AppStat> top = AppPicks.topForeground(apps, Collections.emptySet(), 3);
        assertEquals("Instagram", top.get(0).label);
        assertEquals(3, top.size());
        assertTrue(top.stream().noneMatch(a -> a.label.equals("Blip")));
        List<AppStat> bg = AppPicks.backgroundRunners(apps, Collections.emptySet(), 2);
        assertEquals(1, bg.size());
        assertEquals("Spotify", bg.get(0).label);
    }
}
