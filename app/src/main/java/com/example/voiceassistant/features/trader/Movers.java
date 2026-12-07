package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.MiniJson;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.features.invest.Symbols;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Who moved today: the Nifty 50's gainers and losers, how many shares rose and fell, the sector
 * indices, and which of the user's own shares touched a 52-week high or low. Pure Java.
 * <ul>
 *   <li>The Nifty 50 list is NSE's own ({@code nsearchives.nseindia.com/content/indices/ind_nifty50list.csv},
 *       read on 13 November 2026); {@link #parseList} reads a fresher copy.</li>
 *   <li>Sectors and breadth come from NSE's index table ({@code nseindia.com/api/allIndices}).</li>
 * </ul>
 */
public final class Movers {
    private Movers() {}

    /** NSE codes of the Nifty 50 on 13 November 2026. */
    private static final String BUNDLED = "ADANIENT ADANIPORTS APOLLOHOSP ASIANPAINT AXISBANK BSE BAJAJ-AUTO BAJFINANCE BAJAJFINSV BEL "
            + "BHARTIARTL CIPLA COALINDIA DRREDDY EICHERMOT ETERNAL GRASIM HCLTECH HDFCBANK HDFCLIFE HINDALCO HINDUNILVR ICICIBANK ITC INFY "
            + "INDIGO JSWSTEEL JIOFIN KOTAKBANK LT M&M MARUTI MAXHEALTH NTPC NESTLEIND ONGC POWERGRID RELIANCE SBILIFE SHRIRAMFIN SBIN "
            + "SUNPHARMA TCS TATACONSUM TMPV TATASTEEL TECHM TITAN TRENT ULTRACEMCO";

    /** The Nifty 50 as bundled. */
    public static List<Stock> nifty50() {
        List<Stock> out = new ArrayList<>();
        for (String code : BUNDLED.split(" ")) out.add(stock(code, ""));
        return out;
    }

    private static Stock stock(String code, String company) {
        String symbol = code.toUpperCase(Locale.ROOT) + ".NS";
        Stock known = Symbols.bySymbol(symbol);
        return known != null ? known : new Stock(symbol, company.isEmpty() ? code : Stock.spokenName(company.replaceAll("\\.$", "")));
    }

    /** NSE's constituent file ("Company Name,Industry,Symbol,Series,ISIN Code"); empty unless it lists 40 to 60 shares. */
    public static List<Stock> parseList(String csv) {
        List<Stock> out = new ArrayList<>();
        if (csv == null || !csv.startsWith("Company Name")) return out;
        for (String line : csv.split("\r?\n")) {
            String[] p = line.split(",");
            if (p.length < 5 || p[0].equals("Company Name") || !p[2].trim().matches("[A-Z0-9&-]{1,20}")) continue;
            out.add(stock(p[2].trim(), p[0].trim()));
        }
        return out.size() >= 40 && out.size() <= 60 ? out : new ArrayList<>();
    }

    public static String encodeList(List<Stock> stocks) {
        StringBuilder sb = new StringBuilder();
        for (Stock s : stocks) sb.append(s.symbol).append('\t').append(s.name.replace('\t', ' ')).append('\n');
        return sb.toString();
    }

    // ------------------------------------------------------------------ gainers and losers

    private static String clause(String name, double pct, boolean ta) {
        return ta ? name + " " + InvestText.pct(pct, true) : name + " " + InvestText.pct(pct, false);
    }

    /** The shares with a known day change, biggest riser first. */
    static List<Stock> ranked(List<Stock> stocks, Map<String, Tick> ticks) {
        List<Stock> out = new ArrayList<>();
        for (Stock s : stocks) {
            Tick t = ticks.get(s.symbol);
            if (t != null && !Double.isNaN(t.dayPct())) out.add(s);
        }
        out.sort((a, b) -> Double.compare(ticks.get(b.symbol).dayPct(), ticks.get(a.symbol).dayPct()));
        return out;
    }

    /**
     * "Top gainers / losers today."
     *
     * @param gainers say the gainers; {@code losers} likewise (both for "top movers")
     * @param stale   the prices are from an earlier day; its name ("Friday") is said instead of "today"
     */
    public static String topMovers(List<Stock> stocks, Map<String, Tick> ticks, boolean gainers, boolean losers, String stale, boolean ta) {
        List<Stock> r = ranked(stocks, ticks);
        if (r.size() < 5) return null;
        int up = 0, down = 0;
        for (Stock s : r) {
            double p = ticks.get(s.symbol).dayPct();
            if (p >= 0.005) up++;
            else if (p <= -0.005) down++;
        }
        List<String> top = new ArrayList<>(), bottom = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Tick t = ticks.get(r.get(i).symbol);
            if (t.dayPct() > 0) top.add(clause(r.get(i).name, t.dayPct(), ta));
            Tick b = ticks.get(r.get(r.size() - 1 - i).symbol);
            if (b.dayPct() < 0) bottom.add(clause(r.get(r.size() - 1 - i).name, b.dayPct(), ta));
        }
        String day = stale == null ? (ta ? "இன்று" : "today") : stale;
        StringBuilder sb = new StringBuilder();
        if (gainers) {
            sb.append(top.isEmpty() ? (ta ? "நிஃப்டி 50 இல் " + day + " எந்தப் பங்கும் உயரவில்லை. " : "No Nifty 50 share is up " + day + ". ")
                    : ta ? "நிஃப்டி 50 இல் " + day + " அதிகம் உயர்ந்தவை: " + InvestText.join(top, true) + ". "
                    : "Top Nifty 50 gainers " + day + ": " + InvestText.join(top, false) + ". ");
        }
        if (losers) {
            sb.append(bottom.isEmpty() ? (ta ? "நிஃப்டி 50 இல் " + day + " எந்தப் பங்கும் சரியவில்லை. " : "No Nifty 50 share is down " + day + ". ")
                    : ta ? (gainers ? "அதிகம் சரிந்தவை: " : "நிஃப்டி 50 இல் " + day + " அதிகம் சரிந்தவை: ") + InvestText.join(bottom, true) + ". "
                    : (gainers ? "Top losers: " : "Top Nifty 50 losers " + day + ": ") + InvestText.join(bottom, false) + ". ");
        }
        sb.append(ta ? r.size() + " பங்குகளில் " + up + " உயர்வு, " + down + " சரிவு." : "Of the " + r.size() + " shares, " + (up == 0 ? "none are up" : up == 1 ? "1 is up" : up + " are up") + " and " + downCount(down) + ".");
        return sb.toString();
    }

    // ------------------------------------------------------------------ NSE's index table

    /** One row of NSE's index table. */
    public static final class Index {
        public final String name;
        public final boolean sector;
        public final double last, pct;
        /** Shares of the index that rose / fell today; -1 when not given. */
        public final int advances, declines;

        Index(String name, boolean sector, double last, double pct, int advances, int declines) {
            this.name = name;
            this.sector = sector;
            this.last = last;
            this.pct = pct;
            this.advances = advances;
            this.declines = declines;
        }
    }

    /** NSE index name, how it is said, the words that ask for it. Broad and sub-sector duplicates are left out. */
    private static final String[][] SECTORS = {
            {"NIFTY BANK", "Banks", "வங்கி", "bank|banks|banking"},
            {"NIFTY IT", "IT", "ஐடி", "it|tech|technology|software"},
            {"NIFTY AUTO", "Auto", "ஆட்டோ", "auto|autos|automobile|automobiles"},
            {"NIFTY PHARMA", "Pharma", "மருந்து", "pharma|pharmaceutical|pharmaceuticals"},
            {"NIFTY FMCG", "FMCG", "FMCG", "fmcg|consumer goods"},
            {"NIFTY METAL", "Metals", "உலோகம்", "metal|metals|steel"},
            {"NIFTY REALTY", "Realty", "ரியல் எஸ்டேட்", "realty|real estate|property"},
            {"NIFTY PSU BANK", "PSU banks", "அரசு வங்கி", "psu bank|psu banks|public sector bank|public sector banks|government bank|government banks"},
            {"NIFTY PRIVATE BANK", "Private banks", "தனியார் வங்கி", "private bank|private banks"},
            {"NIFTY OIL & GAS", "Oil and gas", "எண்ணெய் எரிவாயு", "oil and gas|oil & gas|oil|energy"},
            {"NIFTY FINANCIAL SERVICES", "Financial services", "நிதிச் சேவை", "financial services|financials|finance|nbfc"},
            {"NIFTY MEDIA", "Media", "மீடியா", "media"},
            {"NIFTY CONSUMER DURABLES", "Consumer durables", "நுகர்வோர் பொருட்கள்", "consumer durables|durables"},
            {"NIFTY HEALTHCARE INDEX", "Healthcare", "ஹெல்த்கேர்", "healthcare|health care|hospital|hospitals"},
            {"NIFTY CEMENT", "Cement", "சிமெண்ட்", "cement"},
            {"NIFTY CHEMICALS", "Chemicals", "கெமிக்கல்", "chemical|chemicals"},
    };

    /** The NSE index a spoken sector means ("it", "psu banks"), or null. */
    public static String sectorIndex(String spoken) {
        String s = spoken == null ? "" : spoken.trim().toLowerCase(Locale.ROOT);
        for (String[] row : SECTORS) if (s.matches(row[3])) return row[0];
        return null;
    }

    /** All the words that name a sector, as a regex alternation. */
    static String sectorWords() {
        StringBuilder sb = new StringBuilder();
        for (String[] row : SECTORS) sb.append(sb.length() == 0 ? "" : "|").append(row[3].replace("&", "and"));
        return sb.toString();
    }

    private static String sectorName(String index, boolean ta) {
        for (String[] row : SECTORS) if (row[0].equals(index)) return ta ? row[2] : row[1];
        return index;
    }

    /** The rows of NSE's allIndices reply by index name; empty when it isn't that reply. */
    public static Map<String, Index> parseIndices(String json) {
        Map<String, Index> out = new java.util.LinkedHashMap<>();
        for (Object o : MiniJson.arr(MiniJson.parse(json), "data")) {
            String name = MiniJson.str(o, "index").trim();
            double last = MiniJson.num(o, "last"), pct = MiniJson.num(o, "percentChange");
            if (name.isEmpty() || Double.isNaN(last) || Double.isNaN(pct)) continue;
            double adv = MiniJson.num(o, "advances"), dec = MiniJson.num(o, "declines");
            boolean sector = false;
            for (String[] row : SECTORS) sector |= row[0].equals(name);
            out.put(name, new Index(name, sector, last, pct, Double.isNaN(adv) ? -1 : (int) adv, Double.isNaN(dec) ? -1 : (int) dec));
        }
        return out;
    }

    private static String upDown(double pct, boolean ta) {
        if (Math.abs(pct) < 0.05) return ta ? "மாற்றம் இல்லை" : "flat";
        return ta ? InvestText.pct(pct, true) + (pct >= 0 ? " உயர்வு" : " சரிவு") : (pct >= 0 ? "up " : "down ") + InvestText.pct(pct, false);
    }

    /** "none of its shares are up", "1 of its shares is up", "5 of its shares are up" (subject already in the plural). */
    static String upCount(int n, String subject, String word) {
        if (n <= 0) return "none of " + subject + " are " + word;
        if (n == 1) return "1 of " + subject + " is " + word;
        return n + " of " + subject + " are " + word;
    }

    /** "3 are down", "1 is down", "none are down". */
    static String downCount(int n) {
        return n <= 0 ? "none are down" : n == 1 ? "1 is down" : n + " are down";
    }

    private static String shares(int n) {
        return n == 1 ? "1 share" : n + " shares";
    }

    /** "How are the sectors doing?": the three strongest and the three weakest. */
    public static String sectors(Map<String, Index> indices, boolean ta) {
        List<Index> s = new ArrayList<>();
        for (Index i : indices.values()) if (i.sector) s.add(i);
        if (s.size() < 4) return null;
        s.sort((a, b) -> Double.compare(b.pct, a.pct));
        int n = Math.min(3, s.size() / 2);
        List<String> best = new ArrayList<>(), worst = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            best.add(sectorName(s.get(i).name, ta) + " " + upDown(s.get(i).pct, ta));
            worst.add(sectorName(s.get(s.size() - 1 - i).name, ta) + " " + upDown(s.get(s.size() - 1 - i).pct, ta));
        }
        int up = 0;
        for (Index i : s) if (i.pct >= 0.05) up++;
        return ta ? "துறைகளில் வலுவானவை: " + InvestText.join(best, true) + ". பலவீனமானவை: " + InvestText.join(worst, true) + ". " + s.size() + " துறைகளில் " + up + " உயர்வில் உள்ளன."
                : "Strongest sectors: " + InvestText.join(best, false) + ". Weakest: " + InvestText.join(worst, false) + ". " + Character.toUpperCase(upCount(up, "the " + s.size() + " sector indices", up == 0 ? "clearly up" : "up").charAt(0))
                + upCount(up, "the " + s.size() + " sector indices", up == 0 ? "clearly up" : "up").substring(1) + ".";
    }

    /** "How is the IT sector doing?" */
    public static String sector(Map<String, Index> indices, String index, boolean ta) {
        Index i = indices.get(index);
        if (i == null) return null;
        String breadth = i.advances < 0 ? "" : ta ? " அதில் " + i.advances + " பங்குகள் உயர்வு, " + i.declines + " சரிவு."
                : " " + Character.toUpperCase(upCount(i.advances, "its shares", "up").charAt(0)) + upCount(i.advances, "its shares", "up").substring(1) + " and " + downCount(i.declines) + ".";
        String title = "Nifty " + sectorName(index, false).replace("Banks", "Bank").replace("banks", "Bank").replace("Metals", "Metal");
        return ta ? sectorName(index, true) + " துறை (" + title + ") " + InvestText.price(i.last) + ", " + upDown(i.pct, true) + "." + breadth
                : "The " + title + " index is at " + InvestText.price(i.last) + ", " + upDown(i.pct, false) + "." + breadth;
    }

    /** "Market breadth": rises and falls across the Nifty 500, plus the fear gauge. */
    public static String breadth(Map<String, Index> indices, boolean ta) {
        Index wide = indices.get("NIFTY 500"), n50 = indices.get("NIFTY 50"), vix = indices.get("INDIA VIX");
        if (wide == null || wide.advances < 0) wide = n50;
        if (wide == null || wide.advances < 0) return null;
        String which = wide == n50 ? "Nifty 50" : "Nifty 500";
        StringBuilder sb = new StringBuilder(ta ? which + " இல் " + wide.advances + " பங்குகள் உயர்வு, " + wide.declines + " சரிவு. "
                : "In the " + which + ", " + (wide.advances == 1 ? "1 share is" : wide.advances == 0 ? "no shares are" : wide.advances + " shares are") + " up and " + downCount(wide.declines) + ". ");
        if (n50 != null && wide != n50 && n50.advances >= 0) {
            sb.append(ta ? "Nifty 50 இல் " + n50.advances + " உயர்வு, " + n50.declines + " சரிவு. " : "In the Nifty 50 it's " + n50.advances + " up and " + n50.declines + " down. ");
        }
        if (vix != null) {
            sb.append(ta ? "இந்தியா VIX " + InvestText.price(vix.last) + ", " + upDown(vix.pct, true) + "."
                    : "India VIX, the volatility gauge, is at " + InvestText.price(vix.last) + ", " + upDown(vix.pct, false) + ".");
        }
        return sb.toString().trim();
    }

    // ------------------------------------------------------------------ 52-week highs and lows

    /** "Which of my stocks hit a 52-week high?" ({@code high} false: low). */
    public static String extremes(List<Stock> mine, Map<String, Tick> ticks, boolean high, boolean ta) {
        if (mine.isEmpty()) {
            return ta ? "உங்கள் வாட்ச்லிஸ்டிலும் பங்குப் பட்டியலிலும் எதுவும் இல்லை. முதலில் 'இன்ஃபோசிஸ் ஐ என் வாட்ச்லிஸ்டில் சேர்' என்று சொல்லுங்கள்."
                    : "I don't have any stocks of yours yet. Add some first, for example: add Infosys to my watchlist.";
        }
        List<String> at = new ArrayList<>(), near = new ArrayList<>();
        int priced = 0;
        for (Stock s : mine) {
            Tick t = ticks.get(s.symbol);
            if (t == null) continue;
            priced++;
            double edge = high ? t.high52 : t.low52;
            if (Double.isNaN(edge) || edge <= 0) continue;
            if (high ? t.atHigh52() : t.atLow52()) {
                at.add(s.name + (ta ? " (" + InvestText.price(edge) + ")" : " at " + InvestText.price(edge)));
            } else if (Math.abs(t.price - edge) / edge <= 0.03) {
                near.add(s.name + (ta ? " (" + InvestText.pct((t.price - edge) / edge * 100, true) + " தொலைவில்)"
                        : ", " + InvestText.pct((t.price - edge) / edge * 100, false) + (high ? " below" : " above")));
            }
        }
        if (priced == 0) return null;
        String edgeTa = high ? "52 வார உச்சத்தை" : "52 வார குறைந்தபட்சத்தை", edgeEn = high ? "52-week high" : "52-week low";
        StringBuilder sb = new StringBuilder();
        if (at.isEmpty()) {
            sb.append(ta ? "உங்கள் " + priced + " பங்குகளில் எதுவும் இன்று " + edgeTa + " தொடவில்லை. " : "None of your " + priced + " stocks touched a " + edgeEn + " today. ");
        } else {
            sb.append(ta ? "இன்று " + edgeTa + " தொட்டவை: " + InvestText.join(at, true) + ". "
                    : (at.size() == 1 ? "One of your stocks touched its " : at.size() + " of your stocks touched their ") + edgeEn + " today: " + InvestText.join(at, false) + ". ");
        }
        if (!near.isEmpty()) {
            sb.append(ta ? "அருகில் உள்ளவை: " + InvestText.join(near, true) + "." : "Within 3 percent of it: " + InvestText.join(near, false) + ".");
        }
        return sb.toString().trim();
    }
}
