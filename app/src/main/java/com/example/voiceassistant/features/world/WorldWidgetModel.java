package com.example.voiceassistant.features.world;

import java.util.ArrayList;
import java.util.List;

/** What the home-screen widget shows, as plain text. Pure Java. */
public final class WorldWidgetModel {
    public final List<String> headlines = new ArrayList<>();
    public String gold = "";
    public String fx = "";
    public String breakouts = "";
    public String asOf = "";

    public static WorldWidgetModel build(List<WorldItem> all, WorldMarkets.Data m, long now, boolean ta) {
        WorldWidgetModel w = new WorldWidgetModel();
        List<WorldItem> top = WorldLog.topStories(all, null, now, 24 * 3_600_000L, 12);
        // one from each place first so the three lines are not all the same region
        List<WorldItem> pick = new ArrayList<>();
        for (String sec : new String[]{WorldItem.WORLD, WorldItem.INDIA, WorldItem.TN}) {
            for (WorldItem it : top) {
                if (sec.equals(it.section()) && pick.size() < 3 && !pick.contains(it)) {
                    pick.add(it);
                    break;
                }
            }
        }
        for (WorldItem it : top) if (pick.size() < 3 && !pick.contains(it)) pick.add(it);
        pick.sort((a, b) -> b.importance - a.importance);
        for (WorldItem it : pick) w.headlines.add(it.title);
        boolean known = m != null;
        w.gold = WorldFmt.t(ta, "தங்கம் 24K ", "Gold 24K ")
                + (known && !Double.isNaN(m.goldInrPer10g) ? "₹" + WorldFmt.indian(m.goldInrPer10g) + "/10g" : "--");
        w.fx = "USD/INR " + (known && !Double.isNaN(m.usdInr) ? WorldFmt.two(m.usdInr) + " " + WorldFmt.arrow(m.usdInrPct) : "--");
        w.breakouts = WorldFmt.t(ta, "பிரேக்அவுட் ", "Breakouts ")
                + (known && (m.breakoutsIndia >= 0 || m.breakoutsUs >= 0) ? Math.max(0, m.breakoutsIndia) + Math.max(0, m.breakoutsUs) : "--");
        long newest = WorldLog.newestFetch(all, null);
        w.asOf = newest > 0 ? WorldFmt.asOf(newest, ta).replace("as of ", "").replace(" நிலவரப்படி", "") : "";
        return w;
    }
}
