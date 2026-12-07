package com.example.voiceassistant.features.world;

import java.util.ArrayList;
import java.util.List;

/** Composes the end-of-day brief and the market line, with or without market data. Pure Java. */
public final class WorldBrief {
    private WorldBrief() {}

    static final long DAY_MS = 24 * 3_600_000L;

    /** The headlines chosen for each part (already in the language they will be spoken in). */
    public static final class Parts {
        public List<String> world = new ArrayList<>();
        public List<String> india = new ArrayList<>();
        public List<String> tn = new ArrayList<>();
    }

    /** The two best stories of the last day for each part. */
    public static Parts pick(List<WorldItem> all, long now, int perSection) {
        Parts p = new Parts();
        for (WorldItem it : WorldLog.topStories(all, WorldItem.WORLD, now, DAY_MS, perSection)) p.world.add(it.title);
        for (WorldItem it : WorldLog.topStories(all, WorldItem.INDIA, now, DAY_MS, perSection)) p.india.add(it.title);
        for (WorldItem it : WorldLog.topStories(all, WorldItem.TN, now, DAY_MS, perSection)) p.tn.add(it.title);
        return p;
    }

    /** The spoken brief. Headlines in {@code p} are used as given. */
    public static String compose(Parts p, WorldMarkets.Data m, boolean ta) {
        StringBuilder sb = new StringBuilder();
        sb.append(section(p.world, WorldFmt.t(ta, "இன்று உலகில்: ", "Today in the world: "),
                WorldFmt.t(ta, "உலகில் பெரிய செய்தி எதுவும் இல்லை. ", "Nothing big in the world. ")));
        sb.append(section(p.india, WorldFmt.t(ta, "இந்தியாவில்: ", "In India: "),
                WorldFmt.t(ta, "இந்தியாவில் பெரிய செய்தி எதுவும் இல்லை. ", "Nothing big in India. ")));
        sb.append(section(p.tn, WorldFmt.t(ta, "தமிழ்நாட்டில்: ", "In Tamil Nadu: "),
                WorldFmt.t(ta, "தமிழ்நாட்டில் பெரிய செய்தி எதுவும் இல்லை. ", "Nothing big in Tamil Nadu. ")));
        String mk = marketLine(m, ta);
        if (mk.isEmpty()) {
            sb.append(WorldFmt.t(ta, "சந்தை விவரங்கள் இப்போது கிடைக்கவில்லை.", "Market numbers are not available right now."));
        } else {
            sb.append(WorldFmt.t(ta, "சந்தைகள்: ", "Markets: ")).append(mk);
        }
        return sb.toString().trim();
    }

    private static String section(List<String> lines, String head, String none) {
        if (lines == null || lines.isEmpty()) return none;
        StringBuilder sb = new StringBuilder(head);
        for (String l : lines) {
            String s = l.trim();
            if (s.isEmpty()) continue;
            sb.append(s.replaceAll("[.!?]+$", "")).append(". ");
        }
        return sb.toString();
    }

    /** Index moves, rupee, gold, silver, breakout counts; "" when nothing is known. */
    public static String marketLine(WorldMarkets.Data m, boolean ta) {
        if (m == null || m.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (WorldMarkets.Idx i : m.indices) {
            sb.append(i.name).append(' ').append(move(i.pct, ta)).append(WorldFmt.t(ta, ", ", " at ")).append(WorldFmt.indian(i.last)).append(". ");
        }
        if (!Double.isNaN(m.usdInr)) {
            sb.append(WorldFmt.t(ta, "ஒரு டாலர் ", "The dollar is ")).append(WorldFmt.two(m.usdInr)).append(WorldFmt.t(ta, " ரூபாய்", " rupees"));
            if (!Double.isNaN(m.usdInrPct) && Math.abs(m.usdInrPct) >= 0.05) {
                sb.append(WorldFmt.t(ta, m.usdInrPct > 0 ? ", ரூபாய் மதிப்பு " + WorldFmt.pct(m.usdInrPct) + " சதவீதம் குறைந்தது"
                        : ", ரூபாய் மதிப்பு " + WorldFmt.pct(m.usdInrPct) + " சதவீதம் உயர்ந்தது",
                        m.usdInrPct > 0 ? ", the rupee weaker by " + WorldFmt.pct(m.usdInrPct) + " percent"
                                : ", the rupee stronger by " + WorldFmt.pct(m.usdInrPct) + " percent"));
            }
            sb.append(". ");
        }
        if (!Double.isNaN(m.goldInrPer10g)) {
            sb.append(WorldFmt.t(ta, "இந்தியாவில் 24 காரட் தங்கம் 10 கிராம் சுமார் " + WorldFmt.indian(m.goldInrPer10g) + " ரூபாய். ",
                    "Gold 24 carat in India is about " + WorldFmt.indian(m.goldInrPer10g) + " rupees per 10 grams. "));
        }
        if (!Double.isNaN(m.silverInrPerKg)) {
            sb.append(WorldFmt.t(ta, "வெள்ளி கிலோ சுமார் " + WorldFmt.indian(m.silverInrPerKg) + " ரூபாய். ",
                    "Silver is about " + WorldFmt.indian(m.silverInrPerKg) + " rupees a kilo. "));
        }
        if (m.breakoutsIndia >= 0 || m.breakoutsUs >= 0) {
            int in = Math.max(0, m.breakoutsIndia);
            int us = Math.max(0, m.breakoutsUs);
            sb.append(WorldFmt.t(ta, "பிரேக்அவுட் பங்குகள்: இந்தியா " + in + ", அமெரிக்கா " + us + ". தகவலுக்காக மட்டும், முதலீட்டு ஆலோசனை அல்ல. ",
                    "Breakout stocks: " + in + " in India and " + us + " in the US. For information, not trading advice. "));
        }
        return sb.toString().trim();
    }

    /** "up 0.4 percent" / "down 0.2 percent" / "flat". */
    static String move(double pct, boolean ta) {
        if (Double.isNaN(pct) || Math.abs(pct) < 0.05) return WorldFmt.t(ta, "மாற்றமில்லை", "flat");
        String n = WorldFmt.pct(pct);
        return pct > 0 ? WorldFmt.t(ta, n + " சதவீதம் உயர்வு", "up " + n + " percent") : WorldFmt.t(ta, n + " சதவீதம் சரிவு", "down " + n + " percent");
    }
}
