package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.utils.JarvisClock;
import com.example.voiceassistant.features.invest.Symbols;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a trader's sentence asks. Pure Java; input is the normalized English command. Null when it
 * isn't ours. Every pattern is anchored on market words (a share name from {@link Symbols}, "nifty",
 * "stock", "trade", "alert"...) so everyday sentences ("tell me when Ravi reaches home", "what is my
 * EMI due date", "exam results today") stay where they were.
 */
public final class TraderIntent {
    public enum Type {
        ALERT_ADD, ALERT_LIST, ALERT_REMOVE, ALERT_CLEAR,
        BRIEF_ON, BRIEF_OFF, BRIEF_NOW,
        MOVERS, BREADTH, SECTORS, SECTOR, EXTREMES,
        OTHER_MARKET,
        LOG_TRADE, EXIT_TRADE, TRADES_OPEN, STATS, MISTAKES, REVIEW, TAG_TRADE, DELETE_TRADE,
        POSITION_SIZE, RISK_REWARD, CHARGES, SIP, LUMP_SUM, CAGR, EMI, FD_VS_DEBT, TAX,
        HOLIDAYS, MARKET_OPEN, EXPIRY, EXPIRY_TODAY, RESULTS_OF, RESULTS_CALENDAR, NEWS, IPO
    }

    public final Type type;
    /** The company or sector as said; the tag for TAG_TRADE; "" for none. */
    public final String name;
    public final PriceAlert.Kind kind;
    /** Named numbers: level, qty, entry, stop, target, capital, risk, amount, rate, years, ... */
    public final Map<String, Double> v;
    /** Flags and small words: "open"/"close"/"both", "gainers"/"losers", "high"/"low", segment, term... */
    public final String word;
    public final boolean flag;
    public final Object extra;

    private TraderIntent(Type type, String name, PriceAlert.Kind kind, Map<String, Double> v, String word, boolean flag, Object extra) {
        this.type = type;
        this.name = name == null ? "" : name.trim();
        this.kind = kind;
        this.v = v == null ? new HashMap<>() : v;
        this.word = word == null ? "" : word;
        this.flag = flag;
        this.extra = extra;
    }

    private static TraderIntent of(Type t) {
        return new TraderIntent(t, "", null, null, "", false, null);
    }

    private static TraderIntent of(Type t, String name) {
        return new TraderIntent(t, name, null, null, "", false, null);
    }

    private static TraderIntent word(Type t, String word) {
        return new TraderIntent(t, "", null, null, word, false, null);
    }

    private static TraderIntent nums(Type t, String name, String word, Map<String, Double> v) {
        return new TraderIntent(t, name, null, v, word, false, null);
    }

    public double num(String key) {
        Double d = v.get(key);
        return d == null ? Double.NaN : d;
    }

    public boolean has(String key) {
        Double d = v.get(key);
        return d != null && !Double.isNaN(d);
    }

    // ------------------------------------------------------------------ normalising

    private static final Pattern UNIT = Pattern.compile("\\b(\\d+(?:\\.\\d+)?|a|an|one) ?(k|thousand|lakhs?|lacs?|lakh|crores?|cr|million|millions)\\b");
    private static final String NUM = "(\\d+(?:\\.\\d+)?)";

    /** Lower case, commas and currency signs out of numbers, "3 lakh" -> "300000", "per cent" -> "percent". */
    static String clean(String command) {
        String c = command.trim().toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("\\s+", " ");
        c = c.replaceAll("(?<=\\d),(?=\\d{3})", "");
        c = c.replace("per cent", "percent").replace("%", " percent").replaceAll("\\s+percent", " percent");
        c = c.replaceAll("(?:₹|\\brs\\.?|\\binr)\\s?(?=\\d)", "");
        c = c.replaceAll("(\\d)\\s?(?:rupees|rupee|rs)\\b", "$1");
        Matcher m = UNIT.matcher(c);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String n = m.group(1);
            double x = n.equals("a") || n.equals("an") || n.equals("one") ? 1 : Double.parseDouble(n);
            String u = m.group(2);
            double scale = u.startsWith("cr") ? 10_000_000 : u.startsWith("l") ? 100_000 : u.startsWith("m") ? 1_000_000 : 1000;
            m.appendReplacement(sb, plain(x * scale));
        }
        m.appendTail(sb);
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    private static String plain(double d) {
        return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d);
    }

    private static double d(String s) {
        try {
            return Double.parseDouble(s);
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    private static double find(String c, String regexWithNumberGroup) {
        Matcher m = Pattern.compile(regexWithNumberGroup).matcher(c);
        return m.find() ? d(m.group(1)) : Double.NaN;
    }

    private static void put(Map<String, Double> v, String key, double value) {
        if (!Double.isNaN(value)) v.put(key, value);
    }

    // ------------------------------------------------------------------ names

    private static final Pattern SHARE_WORD = Pattern.compile("\\b(?:shares?|stocks?|scrips?)\\b");
    private static final Pattern NOT_A_NAME = Pattern.compile("^(?:i|it|he|she|they|we|you|my|me|the price|price|this|that|there|something|anything|everything|one|ravi|amma|appa)$"
            + "|\\b(?:home|office|school|there|here|work|station|airport|bus|train|flight|him|her|them)\\b");

    private static String cleanName(String n) {
        String s = n == null ? "" : n.trim().replaceAll("^(?:the|my|a|an|price of|the price of|share price of|stock price of|shares of|share of|stock of)\\s+", "")
                .replaceAll("\\s+(?:share|shares|stock|stocks|scrip|price|share price|stock price)$", "").trim();
        return s;
    }

    /** A share we know by name, or any short name when the sentence itself says share, stock or alert. */
    private static boolean company(String name, boolean explicit) {
        if (name == null || name.isEmpty() || name.split(" ").length > 5 || NOT_A_NAME.matcher(name).find()) return false;
        return Symbols.known(name) != null || explicit;
    }

    // ------------------------------------------------------------------ price alerts

    private static final String ABOVE = "(?:crosses above|crosses over|goes above|goes over|goes up to|rises above|rises to|climbs above|moves above|is above|trades above|"
            + "gets above|jumps above|breaks above|goes beyond|exceeds|touches above|goes past|is over|rallies to)";
    private static final String BELOW = "(?:crosses below|crosses under|goes below|goes under|goes down to|falls below|falls to|drops below|drops to|dips below|slips below|"
            + "moves below|is below|trades below|breaks below|gets below|touches below|slides to|is under|comes down to|dips to)";
    private static final String CROSS = "(?:crosses|touches|reaches|hits|gets to|comes to|goes to|breaks|breaches|trades at|is at|cross|touch|reach|hit)";
    private static final String MOVE = "(?:moves|moves by|changes|swings|gains|rises|rises by|jumps|falls|falls by|drops|drops by|loses|crashes|goes up|goes up by|goes down|"
            + "goes down by|moves up|moves down|moves up or down|moves more than|changes by|jumps by|gains more than|loses more than|falls more than|rises more than)";
    private static final String FILL = "(?:to |at |by |above |below |over |under |more than |beyond |past )?";
    private static final String TAIL = "(?: or more| today| in a day| in one day| intraday| in the day| rupees)*";

    /** The speech pipeline may already have dropped "tell me", so the sentence can start at "when". */
    private static final Pattern TELL = Pattern.compile("^(?:(?:please|hey|can you|could you) )?(?:(?:tell|let|inform|alert|notify|ping|warn|message|buzz) me )?(?:when|if|once|as soon as|whenever) (.+)$");
    private static final Pattern SET_ALERT = Pattern.compile("^(?:please )?(?:set|create|add|make|put|place) (?:me )?(?:a |an |new |another )?(?:price |stock |share )?alert (?:for|on|in) (.+?) "
            + "(above|over|below|under|at|near|when (?:it )?(?:crosses|touches|reaches|hits|goes above|goes below|falls below|rises above)) " + NUM + TAIL + "$");
    private static final Pattern SET_ALERT_MOVE = Pattern.compile("^(?:please )?(?:set|create|add|make|put|place) (?:me )?(?:a |an |new |another )?(?:price |stock |share )?alert (?:for|on|in) (.+?) "
            + "(?:when (?:it )?|if (?:it )?)?" + MOVE + " " + NUM + " percent" + TAIL + "$");

    private static TraderIntent alertFromBody(String body, boolean explicit) {
        boolean shareWord = explicit || SHARE_WORD.matcher(body).find();
        Matcher m = Pattern.compile("^(.+?) (?:is |gets |has )?" + MOVE + " " + FILL + NUM + " percent" + TAIL + "$").matcher(body);
        if (m.matches()) {
            String name = cleanName(m.group(1));
            if (company(name, shareWord)) return alert(name, PriceAlert.Kind.MOVE, d(m.group(2)));
        }
        String[][] kinds = {{ABOVE, "A"}, {BELOW, "B"}, {CROSS, "C"}};
        for (String[] k : kinds) {
            m = Pattern.compile("^(.+?) (?:is |gets |has )?" + k[0] + " " + FILL + NUM + TAIL + "$").matcher(body);
            if (!m.matches()) continue;
            String name = cleanName(m.group(1));
            if (!company(name, shareWord)) continue;
            return alert(name, k[1].equals("A") ? PriceAlert.Kind.ABOVE : k[1].equals("B") ? PriceAlert.Kind.BELOW : PriceAlert.Kind.CROSS, d(m.group(2)));
        }
        // "moves 3%" reaches us as "moves 3": a small number after a moving word is a percentage
        m = Pattern.compile("^(.+?) (?:is |gets |has )?" + MOVE + " " + NUM + TAIL + "$").matcher(body);
        if (m.matches() && d(m.group(2)) <= 25 && d(m.group(2)) > 0) {
            String name = cleanName(m.group(1));
            if (company(name, shareWord)) return alert(name, PriceAlert.Kind.MOVE, d(m.group(2)));
        }
        return null;
    }

    private static TraderIntent alert(String name, PriceAlert.Kind kind, double level) {
        Map<String, Double> v = new HashMap<>();
        v.put("level", level);
        return new TraderIntent(Type.ALERT_ADD, name, kind, v, "", false, null);
    }

    private static final Pattern ALERT_LIST = Pattern.compile("^(?:what(?:'s| are| is)? |which |show |list |read |tell me |give me |do i have |have i (?:set|got) |any )*(?:me )?(?:all )?"
            + "(?:my |the |any |active |pending )?(?:price|stock|share|market) alerts?(?: (?:do )?i have| have i set| i (?:have|set)| set| pending| active| left| now| please)*$");
    private static final Pattern ALERT_CLEAR = Pattern.compile("^(?:please )?(?:delete|remove|cancel|clear|stop|turn off|switch off|disable) (?:all )?(?:of )?(?:my |the )?(?:all )?(?:price|stock|share|market) alerts?$"
            + "|^(?:please )?(?:delete|remove|cancel|clear) (?:all )?(?:my |the )?alerts? (?:for )?(?:all )?(?:the )?(?:stocks|shares)$");
    private static final Pattern ALERT_REMOVE_FOR = Pattern.compile("^(?:please )?(?:delete|remove|cancel|clear|stop) (?:my |the )?(?:(price|stock|share) )?alerts? (?:for|on) (.+)$");
    private static final Pattern ALERT_REMOVE_OF = Pattern.compile("^(?:please )?(?:delete|remove|cancel|clear) (?:my |the )?(.+?) (price|stock|share) alerts?$");

    // ------------------------------------------------------------------ briefs

    private static final Pattern BRIEF_WORD = Pattern.compile("\\b(?:(?:stock |share )?market (?:open|opening|close|closing)? ?(?:brief|briefing|note|summary|update|report)s?"
            + "|(?:opening|closing) (?:bell|market) (?:brief|briefing|note|summary|update|report)s?|(?:opening|closing) (?:brief|briefing|note|summary)s? (?:of |for )?(?:the )?(?:market|nifty|stock market|share market)"
            + "|(?:opening|closing) bell|(?:market|nifty) (?:opens|closes)|when (?:the )?market (?:opens|closes)|at (?:the )?market (?:open|close))\\b");
    private static final Pattern BRIEF_OFF = Pattern.compile("\\b(?:stop|turn off|disable|switch off|cancel|no more|don't|do not|remove)\\b");
    private static final Pattern BRIEF_ON = Pattern.compile("\\b(?:turn on|start|enable|switch on|every|daily|each|automatically|set up|schedule|always|brief me|remind me|tell me|update me|message me|notify me|give me)\\b"
            + ".*\\b(?:every|daily|each|automatically|always|turn on|enable|when|at|on)\\b|\\b(?:turn on|start|enable|switch on|set up)\\b");

    // ------------------------------------------------------------------ movers and breadth

    private static final Pattern MOVERS = Pattern.compile("\\b(gainers?|losers?|movers?)\\b");
    private static final Pattern MOVER_CONTEXT = Pattern.compile("\\b(?:top|biggest|best|worst|major|nifty|stocks?|shares?|market|today|sensex|gainers|losers|movers)\\b");
    private static final Pattern MOVERS_Q = Pattern.compile("^(?:which|what|who) (?:nifty (?:50 )?)?(?:stocks|shares) (?:are|were|have been|have) (?:up|down|gaining|losing|rising|falling|green|red|rallying|dropping|the (?:top )?(?:gainers|losers))"
            + "(?: the most| most| today| the most today| in nifty| in nifty 50)*$");
    private static final Pattern BREADTH = Pattern.compile("\\b(?:market breadth|breadth of (?:the )?market|advance[s]?[ -]decline|advances and declines|advancers and decliners|advancers vs decliners"
            + "|how many (?:stocks|shares) (?:are|were) (?:up|down|rising|falling|green|red|gaining|losing)|india vix|the vix|vix today|fear (?:index|gauge))\\b");
    private static final Pattern SECTORS = Pattern.compile("^(?:how(?:'s| are| is) |what(?:'s| is) |show |tell me |give me |which |what )?(?:me )?(?:the )?(?:market )?(?:nifty )?sectors?"
            + "(?: (?:is|are))?(?: doing| performing| performance| view| wise| update| report| today| now| heat ?map| leading| lagging| strongest| weakest| best| worst| well| badly| up| down| the best| the worst| the most| in the market| of the market)*$");
    private static final Pattern SECTORS_Q = Pattern.compile("^(?:which|what) (?:market |nifty )?sectors? (?:is|are) (?:doing |performing |leading |lagging |strong|weak|up|down|the best|the worst|best|worst|gaining|falling|rising|green|red)"
            + "(?: the most| most| well| badly| today| now| in the market| in nifty)*$");
    private static final Pattern SECTOR_OF = Pattern.compile("^(?:how(?:'s| is| are| did) |what(?:'s| is) |show |tell me |give me )?(?:me )?(?:the )?(?:nifty )?(.+?) (?:sector|sector index|stocks|shares|index)(?: doing| performing| today| now| are doing| is doing)*$");
    private static final Pattern NIFTY_SECTOR = Pattern.compile("^(?:how(?:'s| is| are| did) |what(?:'s| is) |show |tell me )?(?:the )?nifty (.+?)(?: index)?(?: doing| today| now| performing)*$");
    private static final Pattern W52 = Pattern.compile("\\b(?:52|fifty two|fifty-two)[ -]?(?:week|wk|weeks)\\b");
    private static final Pattern MINE = Pattern.compile("\\b(?:my|which|any|watch ?list|portfolio|holdings)\\b");

    // ------------------------------------------------------------------ other markets

    private static final String INTL = "(?:international|global|spot|world|comex|dollar|dollars|usd|ounce|oz|us|futures)";
    private static final Pattern GOLD = Pattern.compile("\\b" + INTL + "\\b.*\\bgold\\b|\\bgold\\b.*\\b" + INTL + "\\b"
            + "|^(?:what(?:'s| is) )?(?:the )?(?:current |latest )?(?:price of gold|gold price)$|^how(?:'s| is) (?:the )?gold(?: market)?(?: doing| trading| moving| today| now)*$");
    private static final Pattern SILVER = Pattern.compile("\\b" + INTL + "\\b.*\\bsilver\\b|\\bsilver\\b.*\\b" + INTL + "\\b"
            + "|^(?:what(?:'s| is) )?(?:the )?(?:current |latest )?(?:price of silver|silver price)$|^how(?:'s| is) (?:the )?silver(?: market)?(?: doing| trading| moving| today| now)*$");
    private static final Pattern CRUDE = Pattern.compile("\\b(?:crude(?: oil)?|brent|wti)\\b");
    private static final Pattern CRUDE_ASK = Pattern.compile("\\b(?:price|rate|doing|trading|today|now|how|what|barrel|level|value|moving|at)\\b");
    private static final Pattern DOLLAR = Pattern.compile("\\busd ?(?:to |/|-)?inr\\b|\\bdollar (?:to|vs|versus|against|and) (?:the )?(?:indian )?rupee\\b|\\brupee (?:vs|versus|against|to|and) (?:the )?(?:us |american )?dollar\\b"
            + "|\\bdollar[ -]rupee\\b|^how(?:'s| is) (?:the )?(?:indian )?rupee(?: doing| today| trading| moving| now)*$"
            + "|^(?:what(?:'s| is) )?(?:the )?(?:indian )?rupee (?:rate|value|price|level)(?: today| now| against the dollar| vs dollar)*$");
    private static final Pattern BITCOIN = Pattern.compile("\\b(?:bitcoin|btc)\\b");
    private static final Pattern ETHEREUM = Pattern.compile("\\b(?:ethereum|ether)\\b");
    private static final Pattern CRYPTO_ASK = Pattern.compile("\\b(?:price|rate|value|doing|today|now|how|worth|trading|at|moving|level|crypto)\\b");
    private static final Pattern US = Pattern.compile("\\b(?:wall street|us markets?|american markets?|us stock markets?|us stocks?|us shares?|nasdaq|dow jones|the dow|dow|s and p 500|s&p 500|s&p|sp500|s p 500)\\b");
    private static final Pattern US_ASK = Pattern.compile("\\b(?:how|what|doing|today|close|closed|update|up|down|trading|level|market|markets|index|status|now|overnight|open)\\b");
    private static final Pattern GLOBAL = Pattern.compile("\\b(?:global|world|international|overseas) (?:markets?|stock markets?|market update|cues)\\b|\\bmarkets? around the world\\b|\\bglobal cues\\b");

    // ------------------------------------------------------------------ journal

    private static final Pattern LOG = Pattern.compile("^(?:please )?(?:log|record|add|save|enter|note|write|journal)(?: down)? (?:a |my |the |this )?(?:new )?(?:trade|position|entry)(?: (?:in|to|into) (?:my )?(?:trade )?journal)?[: ,]*(.*)$"
            + "|^(?:please )?(?:log|add|put|journal) (?:this |it |that )?(?:in|to|into) (?:my )?(?:trade )?journal[: ,]+(.+)$|^trade journal[: ]+(.+)$|^journal[: ]+(.+)$");
    private static final Pattern EXIT = Pattern.compile("^(?:please )?(?:i )?(?:just |have |also )*(?:log |record )?(?:exited|exit|closed|close|squared off|square off|squared|booked|got out of|cut|stopped out of|stopped out in)"
            + " (?:my |the |our |a )?(?:trade |position )?(?:in |of |on |for )?(.+?)(?: trade| position| shares?| stocks?)?(?: (?:at|@|for)) " + NUM + "(?: today| just now| now)?$");
    private static final Pattern TRADES_OPEN = Pattern.compile("\\b(?:my |the )?open (?:trades|positions)\\b|^(?:show |read |list |what are |what's |what is )?(?:me )?(?:all )?(?:my )?trades(?: so far| today| now)?$"
            + "|^(?:open |show |read )?(?:my )?trade journal$|^what trades (?:do i have|are (?:open|running|live|active)|have i (?:taken|made))(?: right now| now| today)?$");
    private static final Pattern STATS = Pattern.compile("\\b(?:win rate|win ratio|hit rate|strike rate|trading stats|trade stats|journal stats|trading statistics|trading performance|trading record|profit factor|average win|average loss|expectancy)\\b"
            + "|^how(?:'s| am| are) (?:i|my trades)(?: doing)?(?: as a trader| at trading| in trading| trading)$|\\bmy trading results\\b");
    private static final Pattern MISTAKES = Pattern.compile("\\b(?:biggest|common|most common|costly|costliest|trading|my) mistakes?\\b|\\bwhat mistakes (?:do|did) i make\\b|\\bwhich mistake (?:costs|cost|cost me)\\b");
    private static final Pattern TRADING_WORD = Pattern.compile("\\b(?:trade|trades|trading|journal|tagged|stop ?loss)\\b");
    private static final Pattern REVIEW = Pattern.compile("\\b(?:weekly |monthly )?(?:trade|trading|journal) review\\b|\\breview (?:my |the )?(?:trades|trading|trade journal)(?: (?:this|last|for the) (?:week|month))?\\b"
            + "|\\bmy trading (?:week|month)\\b|\\bhow was my (?:trading )?(?:week|month) (?:of|in|for) trad(?:ing|es)\\b");
    private static final Pattern TAG = Pattern.compile("^(?:please )?(?:tag|mark|label|flag) (?:my |the )?(?:last |latest |previous |that |this |recent )?(?:(.+?) )?(?:trade|exit|position)(?: (?:in|of) (.+?))? (?:as|with) (?:a |an |the )?(.+)$");
    private static final Pattern DELETE = Pattern.compile("^(?:please )?(?:delete|remove|undo|cancel|scrap) (?:my |the )?(?:last|latest|previous|recent) (?:logged )?(?:trade|journal entry|trade entry)$");

    // ------------------------------------------------------------------ calculators

    private static final Pattern POSITION = Pattern.compile("\\bposition siz(?:e|ing)\\b|\\bhow many (?:shares|qty|quantity|lots|units|stocks) (?:can|should|do) i (?:buy|take|trade|go for)\\b|\\bquantity (?:to|should i) (?:buy|take|trade)\\b");
    private static final Pattern RR = Pattern.compile("\\brisk[ -]?(?:to[ -]?)?reward\\b|\\brisk reward ratio\\b|\\br ?r ratio\\b");
    private static final Pattern CHARGES = Pattern.compile("\\b(?:brokerage|trading charges|trade charges|stt|transaction charges|charges and taxes|trading costs?|break ?even)\\b");
    private static final Pattern SIP_WORD = Pattern.compile("\\bsip\\b");
    private static final Pattern CALC_CUE = Pattern.compile("\\b(?:calculate|calculator|calculation|how much|grow|worth|returns?|become|maturity|corpus|will i get|compute|estimate|work out)\\b");
    private static final Pattern LUMP_CUE = Pattern.compile("\\b(?:lump ?sum|grow|become|worth|how much|corpus|maturity|value|returns?|get)\\b");
    private static final Pattern CAGR = Pattern.compile("\\bcagr\\b|compound annual growth|annuali[sz]ed (?:return|growth|gain)");
    private static final Pattern EMI = Pattern.compile("\\bemi\\b|\\binstal?lments?\\b.*\\bloan\\b|\\bloan\\b.*\\binstal?lments?\\b");
    private static final Pattern FD_DEBT = Pattern.compile("\\bfd\\b.*\\bdebt funds?\\b|\\bdebt funds?\\b.*\\bfd\\b|\\bfixed deposit\\b.*\\bdebt funds?\\b|\\bdebt funds?\\b.*\\bfixed deposit\\b");
    private static final Pattern TAX = Pattern.compile("\\b(?:capital gains?|stcg|ltcg)\\b|\\btax on (?:my |the |a )?(?:share |stock |equity |trading )?(?:profit|profits|gain|gains)\\b"
            + "|\\b(?:short|long)[ -]?term (?:capital )?(?:gains?|profits?)\\b|\\btax on (?:selling|sale of) (?:my )?(?:shares|stocks|equity|mutual funds?)\\b");
    private static final Pattern DEFINE = Pattern.compile("^(?:what|who|why|explain|define|meaning|tell me about|how does|how do)\\b.*");

    // ------------------------------------------------------------------ calendar and news

    private static final Pattern HOLIDAY = Pattern.compile("\\b(?:nse|bse|market|stock market|share market|trading|exchange|stock exchange|sensex|nifty) holidays?\\b|\\bholidays? (?:for|in|of|on) (?:the )?(?:nse|bse|stock market|share market|stock exchange|market)\\b"
            + "|\\bwhen is the (?:stock |share )?market (?:closed|shut|off) next\\b|\\bnext (?:market|trading|nse|bse) holiday\\b|\\b(?:is|are) there (?:a |any )?(?:market |trading |nse )?holidays? (?:this|next) (?:week|month)\\b");
    private static final Pattern IS_OPEN = Pattern.compile("^(?:is|will) (?:the )?(?:indian |india |stock |share )?(?:market|markets|nse|bse|sensex|nifty|exchange|stock exchange)(?: be)? (?:open|closed|working|trading|running|on|shut|off)(?: (.+))?$"
            + "|^(?:is|will) (?:there (?:be )?|it be )?(?:a )?(?:trading|market)(?: day| session)? (?:today|tomorrow|(?:on )?.+)$|^is (?:today|tomorrow|(?:on )?.+) a (?:trading day|market holiday|stock market holiday)$"
            + "|^(?:is|are) (?:the )?(?:market|markets|nse|bse) (?:open|closed) (?:right )?now$");
    private static final Pattern EXPIRY = Pattern.compile("\\b(?:expiry|expiries|expire|expires)\\b");
    private static final Pattern EXPIRY_CONTEXT = Pattern.compile("\\b(?:nifty|sensex|bank ?nifty|f ?(?:and|&) ?o|options?|futures?|derivatives?|weekly|monthly|stocks?|market|trading|nse|bse|contract)\\b");
    private static final Pattern EXPIRY_NOT = Pattern.compile("\\b(?:passport|visa|card|medicine|medicines|licen[cs]e|insurance|food|milk|coupon|offer|warranty|subscription|policy|document|aadhaar|pan|password|otp|link|plan|recharge|gift|voucher|pollution|puc|id)\\b");
    private static final Pattern EXPIRY_TODAY = Pattern.compile("^(?:is|was) (?:it |today |this )?(?:an? )?(?:weekly |monthly )?(?:expiry|expiry day)(?: today| day today| day)?$|^is today (?:the )?(?:weekly |monthly )?expiry(?: day)?$|^(?:is it|is today) expiry day(?: today)?$");
    private static final Pattern RESULTS = Pattern.compile("\\b(?:results?|earnings)\\b");
    private static final Pattern RESULTS_OF = Pattern.compile("^(?:when|what(?:'s| is)(?: the)? date)(?: (?:are|is|will|do|does|did))? (?:the )?(?:next )?(.+?) (?:q\\d )?(?:quarterly |quarter |q\\d |financial |annual )*(?:results?|earnings)(?: dates?)?"
            + "(?: (?:be )?(?:announced|declared|coming|out|due|released|reported|date))*$"
            + "|^(?:when|what time) (?:will|does|is|are) (?:the )?(.+?) (?:announce|declare|release|report|post|publish)(?: its| their| the)?(?: next| quarterly| q\\d)* (?:results?|earnings)$"
            + "|^(?:the )?(?:next )?(.+?) (?:quarterly |q\\d |financial )?(?:results?|earnings) dates?(?: of| for)?$|^(?:next )?(?:results?|earnings) dates? (?:of|for) (.+)$"
            + "|^when(?:'s| is) (?:the )?(.+?)(?:'s)? next (?:results?|earnings)(?: date)?$");
    private static final Pattern RESULTS_CAL = Pattern.compile("\\bearnings (?:calendar|schedule|season|this week|today|tomorrow|next week)\\b|\\b(?:results|earnings) (?:calendar|schedule|season)\\b"
            + "|\\b(?:stock|share|quarterly|company|corporate|nifty) results (?:today|tomorrow|this week|next week)\\b"
            + "|^(?:which|what|any|who) (?:companies|stocks|shares|nifty (?:50 )?(?:companies|stocks)|of my (?:stocks|shares)) (?:are |is )?(?:reporting|announcing|declaring|releasing|have results|report|announce|declare)(?: (?:their )?(?:quarterly )?(?:results|earnings))?(?: (?:today|tomorrow|this week|next week))?$"
            + "|^who(?: is|'s)? (?:reporting|reports|announcing) (?:results |earnings )?(?:today|tomorrow|this week|next week)$|^any of my (?:stocks|shares) (?:reporting|announcing|having) (?:results|earnings)(?: (?:today|tomorrow|this week|next week))?$");
    private static final Pattern NEWS_ON = Pattern.compile("^(?:any |the |latest |recent |top )*(?:news|headlines|updates?)(?: (?:on|about|for|of|regarding|from))? (?:the )?(.+?)(?: (?:share|stock|shares|stocks|scrip))?(?: today| now| right now| this week)?$"
            + "|^what(?:'s| is) (?:the )?(?:latest |recent )?news (?:on|about|for|with) (?:the )?(.+?)(?: (?:share|stock|shares|stocks))?(?: today| now)?$"
            + "|^(?:the )?(?:latest |recent )?(.+?) (?:share|stock|shares|stocks) (?:news|headlines|updates?)(?: today| now)?$");
    private static final Pattern NEWS_WHY = Pattern.compile("^why (?:is|are|has|have|did|was) (?:the )?(.+?)(?: (?:share|stock|shares|stocks|share price|stock price))? (?:falling|rising|up|down|crashing|jumping|surging|dropping|moving|green|red|so high|so low|volatile|tanking|rallying|sliding|slipping|gaining|losing)(?: today| now| so much| a lot)*$");
    private static final Pattern IPO = Pattern.compile("\\bipos?\\b");
    private static final Pattern IPO_NOT = Pattern.compile("^(?:what|who|why|how|explain|define|meaning|tell me about)\\b.*\\b(?:is|are|does|do|mean|means|apply|works?|an ipo|ipos)\\b.*|\\bhow (?:to|do i|can i) apply\\b|\\ballotment\\b|\\bgmp\\b|\\bsubscription status\\b");

    private static final Map<String, Integer> MONTHS = new HashMap<>();

    static {
        String[] m = {"january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"};
        for (int i = 0; i < 12; i++) {
            MONTHS.put(m[i], i + 1);
            MONTHS.put(m[i].substring(0, 3), i + 1);
        }
        MONTHS.put("sept", 9);
    }

    // ------------------------------------------------------------------ parse

    /** The reference day for relative words; tests pass a fixed one. */
    public static TraderIntent parse(String command, LocalDate today) {
        if (command == null) return null;
        String c = clean(command);
        if (c.isEmpty() || c.length() > 220) return null;
        TraderIntent r;

        // ---- price alerts
        Matcher m = SET_ALERT_MOVE.matcher(c);
        if (m.matches()) {
            String name = cleanName(m.group(1));
            if (company(name, true)) return alert(name, PriceAlert.Kind.MOVE, d(m.group(2)));
        }
        m = SET_ALERT.matcher(c);
        if (m.matches()) {
            String name = cleanName(m.group(1));
            String w = m.group(2);
            if (company(name, true)) {
                PriceAlert.Kind k = w.equals("above") || w.equals("over") || w.endsWith("goes above") || w.endsWith("rises above") ? PriceAlert.Kind.ABOVE
                        : w.equals("below") || w.equals("under") || w.endsWith("goes below") || w.endsWith("falls below") ? PriceAlert.Kind.BELOW : PriceAlert.Kind.CROSS;
                return alert(name, k, d(m.group(3)));
            }
        }
        m = TELL.matcher(c);
        if (m.matches() && (r = alertFromBody(m.group(1), false)) != null) return r;
        if (ALERT_LIST.matcher(c).matches()) return of(Type.ALERT_LIST);
        if (ALERT_CLEAR.matcher(c).matches()) return of(Type.ALERT_CLEAR);
        m = ALERT_REMOVE_FOR.matcher(c);
        if (m.matches()) {
            String name = cleanName(m.group(2));
            if (company(name, m.group(1) != null)) return of(Type.ALERT_REMOVE, name);
        }
        m = ALERT_REMOVE_OF.matcher(c);
        if (m.matches()) {
            String name = cleanName(m.group(1));
            if (company(name, true)) return of(Type.ALERT_REMOVE, name);
        }

        // ---- opening and closing notes
        if (BRIEF_WORD.matcher(c).find() && !c.matches("^how (?:did|was|is|are|has) .*")) {
            boolean closing = c.matches(".*\\b(?:close|closing|closes|closed|evening)\\b.*"), opening = c.matches(".*\\b(?:open|opening|opens|morning)\\b.*");
            String which = closing && opening ? "both" : closing ? "close" : opening ? "open" : "both";
            if (BRIEF_OFF.matcher(c).find()) return word(Type.BRIEF_OFF, which);
            if (BRIEF_ON.matcher(c).find()) return word(Type.BRIEF_ON, which);
            if (!which.equals("both") && c.matches("^(?:give me |tell me |read |what(?:'s| is) |show me |play )?(?:me )?(?:the )?(?:market |nifty )?(?:opening|closing|open|close)(?: bell)? (?:brief|briefing|note|summary|update|report)(?: now| please| today)?$"
                    + "|^(?:give me |tell me |read |show me )(?:me )?(?:the )?(?:stock |share )?market (?:opening|closing|open|close) (?:brief|briefing|note|summary|update|report)(?: now| please| today)?$")) {
                return word(Type.BRIEF_NOW, which);
            }
        }

        // ---- movers, breadth, sectors, 52-week
        if (c.length() <= 80) {
            m = MOVERS.matcher(c);
            if (m.find() && MOVER_CONTEXT.matcher(c).find() && !c.contains(" my ") && !c.matches(".*\\b(?:mutual fund|funds?|crypto|team|game)\\b.*")
                    && (m.group(1).endsWith("s") || c.matches(".*\\b(?:stock|share|nifty|market|sensex)\\b.*"))) {
                boolean g = c.matches(".*\\b(?:gainers?|winners?)\\b.*"), l = c.matches(".*\\b(?:losers?|loosers?)\\b.*");
                boolean mv = c.matches(".*\\bmovers?\\b.*");
                if (c.matches(".*\\b(?:what|how|which|who|show|tell|give|list|top|biggest|best|worst|major|today)\\b.*")) {
                    return word(Type.MOVERS, mv || (g && l) ? "both" : g ? "gainers" : "losers");
                }
            }
            if (MOVERS_Q.matcher(c).matches()) {
                boolean g = c.matches(".*\\b(?:up|gaining|rising|green|rallying|gainers)\\b.*");
                return word(Type.MOVERS, g ? "gainers" : "losers");
            }
            if (BREADTH.matcher(c).find()) return of(Type.BREADTH);
            if (SECTORS.matcher(c).matches() || SECTORS_Q.matcher(c).matches()) {
                if (!c.matches(".*\\b(?:job|jobs|career|study|degree|work|invest|government|private|public|agricultur\\w*)\\b.*")) return of(Type.SECTORS);
            }
            m = NIFTY_SECTOR.matcher(c);
            if (m.matches() && Movers.sectorIndex(m.group(1)) != null) return of(Type.SECTOR, m.group(1));
            m = SECTOR_OF.matcher(c);
            if (m.matches() && !m.group(1).startsWith("my ") && Movers.sectorIndex(m.group(1).replaceAll("^(?:the |nifty )+", "")) != null) {
                return of(Type.SECTOR, m.group(1).replaceAll("^(?:the |nifty )+", ""));
            }
            if (W52.matcher(c).find() && MINE.matcher(c).find() && c.matches(".*\\b(?:stocks?|shares?|watch ?list|portfolio|holdings)\\b.*")) {
                boolean low = c.matches(".*\\b(?:lows?|bottom)\\b.*") && !c.matches(".*\\bhighs?\\b.*");
                return word(Type.EXTREMES, low ? "low" : "high");
            }
        }

        // ---- other markets
        if (c.length() <= 80 && !c.contains(" my ")) {
            if (GOLD.matcher(c).find() && !c.matches(".*\\b(?:jewel\\w*|22 ?k|24 ?k|18 ?k|gram|grams|sovereign|pavan|chennai|tamil nadu|kerala|loan|bond|etf|fund|funds|scheme)\\b.*")) return word(Type.OTHER_MARKET, "GOLD_METAL");
            if (SILVER.matcher(c).find() && !c.matches(".*\\b(?:jewel\\w*|gram|grams|chennai|coin)\\b.*")) return word(Type.OTHER_MARKET, "SILVER_METAL");
            if (CRUDE.matcher(c).find() && CRUDE_ASK.matcher(c).find()) return word(Type.OTHER_MARKET, "CRUDE");
            if (DOLLAR.matcher(c).find()) return word(Type.OTHER_MARKET, "DOLLAR");
            if (BITCOIN.matcher(c).find() && CRYPTO_ASK.matcher(c).find()) return word(Type.OTHER_MARKET, "BITCOIN");
            if (ETHEREUM.matcher(c).find() && CRYPTO_ASK.matcher(c).find()) return word(Type.OTHER_MARKET, "ETHEREUM");
            if (c.matches("^(?:how(?:'s| is)? |what(?:'s| is) )?(?:the )?(?:price of )?(?:crypto|cryptocurrency|cryptos)(?: doing| today| now| market| prices?)*$")) return word(Type.OTHER_MARKET, "BITCOIN");
            if (GLOBAL.matcher(c).find()) return word(Type.OTHER_MARKET, "GLOBAL");
            if (US.matcher(c).find() && US_ASK.matcher(c).find() && !c.matches(".*\\b(?:visa|job|jobs|dollars? to|convert|rupees?)\\b.*")) return word(Type.OTHER_MARKET, "US");
        }

        // ---- journal
        m = LOG.matcher(c);
        if (m.matches()) {
            String body = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4);
            return trade(body == null ? "" : body.trim());
        }
        m = EXIT.matcher(c);
        if (m.matches()) {
            String name = cleanName(m.group(1));
            boolean said = c.matches(".*\\b(?:trade|position|log|record|stopped out)\\b.*");
            if (company(name, said)) {
                Map<String, Double> v = new HashMap<>();
                v.put("price", d(m.group(2)));
                return nums(Type.EXIT_TRADE, name, "", v);
            }
        }
        m = Pattern.compile("^(?:please )?(?:log|record|add) (?:an? )?exit (?:of |in |for |from )?(.+?) (?:at|@) " + NUM + "$").matcher(c);
        if (m.matches() && company(cleanName(m.group(1)), true)) {
            Map<String, Double> v = new HashMap<>();
            v.put("price", d(m.group(2)));
            return nums(Type.EXIT_TRADE, cleanName(m.group(1)), "", v);
        }
        if (DELETE.matcher(c).matches() && c.contains("trade")) return of(Type.DELETE_TRADE);
        m = TAG.matcher(c);
        if (m.matches()) {
            String name = cleanName(m.group(2) != null ? m.group(2) : m.group(1) == null ? "" : m.group(1));
            TraderIntent t = new TraderIntent(Type.TAG_TRADE, name, null, null, Journal.tagFor(m.group(3)), false, null);
            if (!t.word.isEmpty()) return t;
        }
        if (REVIEW.matcher(c).find()) {
            Map<String, Double> v = new HashMap<>();
            v.put("days", c.contains("month") ? 30.0 : 7.0);
            return nums(Type.REVIEW, "", "", v);
        }
        if (STATS.matcher(c).find()) return of(Type.STATS);
        if (MISTAKES.matcher(c).find() && TRADING_WORD.matcher(c).find()) return of(Type.MISTAKES);
        if (TRADES_OPEN.matcher(c).find()) return of(Type.TRADES_OPEN);

        // ---- calculators
        if ((r = calculator(c)) != null) return r;

        // ---- calendar and news
        if (HOLIDAY.matcher(c).find()) return holidays(c, today);
        if (EXPIRY_TODAY.matcher(c).matches()) return of(Type.EXPIRY_TODAY);
        if (EXPIRY.matcher(c).find() && EXPIRY_CONTEXT.matcher(c).find() && !EXPIRY_NOT.matcher(c).find()) {
            String which = c.matches(".*\\b(?:sensex|bankex|bse)\\b.*") ? "SENSEX" : c.matches(".*\\bbank ?nifty\\b.*") ? "BANK_NIFTY"
                    : c.matches(".*\\b(?:stock|stocks|share|shares) (?:f ?(?:and|&) ?o|options?|futures?|expiry)\\b.*|.*\\bf ?(?:and|&) ?o\\b.*") ? "STOCKS" : "NIFTY";
            return word(Type.EXPIRY, which);
        }
        m = IS_OPEN.matcher(c);
        if (m.matches() && c.length() <= 70) {
            LocalDate day = dayIn(c, today);
            if (day != null) {
                TraderIntent t = new TraderIntent(Type.MARKET_OPEN, "", null, null, day.toString(), c.contains("now"), null);
                return t;
            }
        }
        m = RESULTS_OF.matcher(c);
        if (m.matches()) {
            String raw = null;
            for (int i = 1; i <= m.groupCount() && raw == null; i++) raw = m.group(i);
            String name = cleanName(raw == null ? "" : raw.replaceAll("\\s+(?:announce|declare|release|report|post|publish)$", "").replaceAll("'s$", ""));
            if (company(name, c.matches(".*\\b(?:share|stock|shares|stocks|company)\\b.*"))) return of(Type.RESULTS_OF, name);
        }
        if (RESULTS_CAL.matcher(c).find() && RESULTS.matcher(c).find() && c.length() <= 90) {
            return new TraderIntent(Type.RESULTS_CALENDAR, "", null, null, c.contains("tomorrow") ? "tomorrow" : c.contains("next week") ? "next week" : c.contains("today") ? "today" : "week",
                    c.matches(".*\\bmy\\b.*"), null);
        }
        m = NEWS_WHY.matcher(c);
        if (m.matches() && company(cleanName(m.group(1)), false)) return of(Type.NEWS, cleanName(m.group(1)));
        m = NEWS_ON.matcher(c);
        if (m.matches()) {
            String raw = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            String name = cleanName(raw);
            boolean shareWord = SHARE_WORD.matcher(c).find();
            if (company(name, shareWord && !name.matches(".*\\b(?:market|share market|stock market|sensex|nifty)\\b.*")) && !name.matches("^(?:today|the|market|world|sports?|business|india|tamil nadu)$")) {
                return of(Type.NEWS, name);
            }
        }
        if (IPO.matcher(c).find() && c.length() <= 60 && !IPO_NOT.matcher(c).matches()) return of(Type.IPO);
        return null;
    }

    public static TraderIntent parse(String command) {
        return parse(command, JarvisClock.today(NseCalendar.IST));
    }

    // ------------------------------------------------------------------ pieces

    /** "log trade: bought 50 tata power at 410, stop loss 400, target 430". */
    private static TraderIntent trade(String body) {
        Map<String, Double> v = new HashMap<>();
        String name = "";
        boolean isLong = !body.matches(".*\\b(?:sold|sell|short|shorted|went short|selling)\\b.*");
        Matcher m = Pattern.compile("(?:bought |buy |sold |sell |long |short |shorted |went long |went short |buying |selling )?(?:in )?" + NUM
                + " (?:shares? (?:of |in )?|qty |quantity |units? (?:of )?|lots? (?:of )?)?(.+?)(?: shares?| stocks?)? (?:at|@|for|entry|entry at|entry price) " + NUM).matcher(body);
        if (m.find()) {
            put(v, "qty", d(m.group(1)));
            name = cleanName(m.group(2).replaceAll("(?:,| and)$", ""));
            put(v, "entry", d(m.group(3)));
        }
        put(v, "stop", find(body, "(?:stop ?loss|stoploss|sl|stop)(?: price| level)?(?: at| of| is| =| near)? " + NUM));
        put(v, "target", find(body, "(?:target|tgt|tp|take profit)(?: price| level)?(?: at| of| is| =| near)? " + NUM));
        return new TraderIntent(Type.LOG_TRADE, name, null, v, isLong ? "long" : "short", false, null);
    }

    private static TraderIntent holidays(String c, LocalDate today) {
        Map<String, Double> v = new HashMap<>();
        CalendarText.Span span = CalendarText.Span.YEAR;
        YearMonth month = YearMonth.from(today);
        Matcher y = Pattern.compile("\\b(20\\d\\d)\\b").matcher(c);
        if (y.find()) {
            month = YearMonth.of(Integer.parseInt(y.group(1)), 1);
            span = CalendarText.Span.YEAR;
        } else if (c.matches(".*\\bnext (?:market |trading |nse |bse )?holiday\\b.*|.*\\bwhen is the (?:stock |share )?market (?:closed|shut|off) next\\b.*")) {
            span = CalendarText.Span.NEXT;
        } else if (c.contains("this week") || c.contains("next week")) {
            span = CalendarText.Span.WEEK;
        } else if (c.contains("next month")) {
            span = CalendarText.Span.MONTH;
            month = month.plusMonths(1);
        } else if (c.contains("this month")) {
            span = CalendarText.Span.MONTH;
        } else {
            for (Map.Entry<String, Integer> e : MONTHS.entrySet()) {
                if (c.matches(".*\\b" + e.getKey() + "\\b.*") && e.getKey().length() >= 3) {
                    span = CalendarText.Span.MONTH;
                    int yr = today.getYear();
                    if (e.getValue() < today.getMonthValue() - 1) yr++;
                    month = YearMonth.of(yr, e.getValue());
                    break;
                }
            }
            if (span == CalendarText.Span.YEAR) span = c.matches(".*\\b(?:list|all|full|every|year)\\b.*") ? CalendarText.Span.YEAR : CalendarText.Span.NEXT;
        }
        v.put("year", (double) month.getYear());
        v.put("month", (double) month.getMonthValue());
        return new TraderIntent(Type.HOLIDAYS, "", null, v, span.name(), false, null);
    }

    /** The day a "is the market open ..." question is about; null when the words give none that can be read. */
    static LocalDate dayIn(String c, LocalDate today) {
        if (c.matches(".*\\bday after tomorrow\\b.*")) return today.plusDays(2);
        if (c.contains("tomorrow")) return today.plusDays(1);
        if (c.contains("yesterday")) return today.minusDays(1);
        for (DayOfWeek dow : DayOfWeek.values()) {
            String name = dow.name().toLowerCase(Locale.ROOT);
            if (c.matches(".*\\b" + name + "\\b.*")) {
                return today.with(TemporalAdjusters.nextOrSame(dow));
            }
        }
        Matcher m = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)?(?: of)? ([a-z]{3,9})\\b").matcher(c);
        if (m.find() && MONTHS.containsKey(m.group(2))) {
            return dateOf(today, Integer.parseInt(m.group(1)), MONTHS.get(m.group(2)));
        }
        m = Pattern.compile("\\b([a-z]{3,9}) (\\d{1,2})(?:st|nd|rd|th)?\\b").matcher(c);
        if (m.find() && MONTHS.containsKey(m.group(1))) {
            return dateOf(today, Integer.parseInt(m.group(2)), MONTHS.get(m.group(1)));
        }
        if (c.matches(".*\\b(?:today|now|right now|currently|this morning|this afternoon)\\b.*") || c.matches("^is (?:the )?[a-z ]+ (?:open|closed|working|trading|running)$")
                || c.matches("^(?:is|will) (?:the )?[a-z ]+ (?:open|closed|working|trading|running)$") || c.matches("^is (?:the )?(?:market|nse|bse)(?: be)? (?:open|closed)$")) {
            return today;
        }
        return null;
    }

    private static LocalDate dateOf(LocalDate today, int day, int month) {
        try {
            LocalDate d = LocalDate.of(today.getYear(), month, day);
            return d.isBefore(today.minusDays(60)) ? d.plusYears(1) : d;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static final String PER_MONTH = "(?:per month|a month|monthly|every month|each month|/month|per mth|a mth)";

    private static TraderIntent calculator(String c) {
        Map<String, Double> v = new HashMap<>();
        Matcher m;
        if (POSITION.matcher(c).find()) {
            put(v, "capital", find(c, "(?:capital|account|portfolio|fund|funds|balance|corpus)(?: size| value)?(?: of| is| as| at| =)? " + NUM));
            put(v, "risk", find(c, "(?:risk|risking)(?: of| is| per trade| per trade of| at| =)? " + NUM + " percent"));
            if (!v.containsKey("risk")) put(v, "risk", find(c, NUM + " percent (?:risk|per trade|of (?:my )?capital)"));
            if (!v.containsKey("risk")) {
                double r = find(c, "(?:risk|risking)(?: of| is| per trade| per trade of| at| =)? " + NUM + "(?! ?(?:lakhs?|crores?))");
                if (r > 0 && r <= 25) v.put("risk", r);
            }
            put(v, "entry", find(c, "(?:entry|buy price|buying price|buy at|buying at|price|entering at|enter at)(?: price)?(?: at| of| is| =)? " + NUM));
            if (!v.containsKey("entry")) put(v, "entry", find(c, "\\b(?:at|@) " + NUM));
            put(v, "stop", find(c, "(?:stop ?loss|stoploss|sl|stop)(?: price| level)?(?: at| of| is| =| near)? " + NUM));
            return nums(Type.POSITION_SIZE, "", "", v);
        }
        if (RR.matcher(c).find()) {
            put(v, "entry", find(c, "(?:entry|buy(?:ing)?|enter(?:ing)?|price)(?: price)?(?: at| of| is| =)? " + NUM));
            if (!v.containsKey("entry")) put(v, "entry", find(c, "\\b(?:at|@) " + NUM));
            put(v, "stop", find(c, "(?:stop ?loss|stoploss|sl|stop)(?: price| level)?(?: at| of| is| =| near)? " + NUM));
            put(v, "target", find(c, "(?:target|tgt|tp|take profit)(?: price| level)?(?: at| of| is| =| near)? " + NUM));
            return nums(Type.RISK_REWARD, "", "", v);
        }
        if (CHARGES.matcher(c).find() && !DEFINE.matcher(c).matches()) {
            m = Pattern.compile("\\b(?:buy|buying|bought|buys|purchase|purchasing)(?: (?:of|me))? " + NUM + "(?: [a-z&' ]+?)? (?:at|@|for) " + NUM).matcher(c);
            if (m.find()) {
                put(v, "qty", d(m.group(1)));
                put(v, "buy", d(m.group(2)));
            }
            double sell = find(c, "\\b(?:sell|selling|sold|sells|exit|exiting)(?: it| them| all)?(?: (?:at|@|for))? " + NUM);
            put(v, "sell", sell);
            if (!v.containsKey("sell") && v.containsKey("buy")) {
                Matcher at = Pattern.compile("\\b(?:at|@) " + NUM).matcher(c);
                int n = 0;
                while (at.find()) if (++n == 2) put(v, "sell", d(at.group(1)));
            }
            String seg = c.matches(".*\\b(?:intraday|day trade|day trading|mis)\\b.*") ? "INTRADAY" : c.matches(".*\\b(?:futures?|f ?and ?o|f&o)\\b.*") ? "FUTURES"
                    : c.matches(".*\\boptions?\\b.*") ? "OPTIONS" : "DELIVERY";
            double flat = find(c, "brokerage (?:of |is |at |as )?" + NUM + "(?: flat| per order| each| an order| a trade)");
            double pct = find(c, "brokerage (?:of |is |at |as )?" + NUM + " percent");
            if (Double.isNaN(pct)) pct = find(c, NUM + " percent brokerage");
            if (c.matches(".*\\b(?:zero|no|free) brokerage\\b.*")) flat = 0;
            put(v, "flat", flat);
            put(v, "pct", pct);
            return nums(Type.CHARGES, "", seg, v);
        }
        if (SIP_WORD.matcher(c).find()) {
            put(v, "amount", find(c, NUM + " " + PER_MONTH));
            if (!v.containsKey("amount")) put(v, "amount", find(c, "(?:sip|invest|investing|put|putting|start|starting|monthly sip|invest of|sip of|sip is|sip with)(?: of| is| for| with| in)? " + NUM));
            put(v, "rate", rate(c));
            put(v, "years", years(c));
            if (v.containsKey("amount") && v.containsKey("rate") && v.containsKey("years")) return nums(Type.SIP, "", "", v);
            if (CALC_CUE.matcher(c).find() && !DEFINE.matcher(c).matches()) return nums(Type.SIP, "", "", v);
            return null;
        }
        if (CAGR.matcher(c).find() && !DEFINE.matcher(c).matches()) {
            double years = years(c);
            String rest = c.replaceAll(NUM + " ?(?:years?|yrs?|months?)", " ");
            Matcher n = Pattern.compile(NUM).matcher(rest);
            double a = Double.NaN, b = Double.NaN;
            int i = 0;
            while (n.find() && i < 2) {
                if (i++ == 0) a = d(n.group(1));
                else b = d(n.group(1));
            }
            put(v, "start", a);
            put(v, "end", b);
            put(v, "years", years);
            return nums(Type.CAGR, "", "", v);
        }
        if (FD_DEBT.matcher(c).find()) {
            put(v, "amount", find(c, "(?:invest(?:ing)?|of|for|put(?:ting)?|deposit(?:ing)?|with)(?: an? )? " + NUM + "(?! ?(?:percent|years?|yrs?))"));
            if (!v.containsKey("amount")) {
                Matcher n = Pattern.compile(NUM + "(?! ?(?:percent|years?|yrs?|months?))").matcher(c);
                if (n.find()) put(v, "amount", d(n.group(1)));
            }
            put(v, "years", years(c));
            put(v, "fd", find(c, "(?:fd|fixed deposit)(?: rate| at| of| gives| giving| paying| pays| is| @)? " + NUM + " percent"));
            put(v, "fund", find(c, "debt funds?(?: return| returns| at| of| gives| giving| is| @)? " + NUM + " percent"));
            put(v, "slab", find(c, "(?:slab|bracket|tax rate|tax)(?: of| is| at| rate)? " + NUM + " percent"));
            if (!v.containsKey("slab")) put(v, "slab", find(c, NUM + " percent (?:tax )?(?:slab|bracket)"));
            return nums(Type.FD_VS_DEBT, "", "", v);
        }
        if (EMI.matcher(c).find() && !DEFINE.matcher(c).matches()) {
            Matcher n = Pattern.compile(NUM + "(?! ?(?:percent|years?|yrs?|months?))").matcher(c);
            if (n.find()) put(v, "amount", d(n.group(1)));
            put(v, "rate", rate(c));
            double yrs = years(c);
            double months = find(c, NUM + " ?(?:months?|mths?)");
            if (Double.isNaN(yrs) && !Double.isNaN(months)) yrs = months / 12;
            put(v, "years", yrs);
            if (v.containsKey("amount") && v.containsKey("rate") && v.containsKey("years")) return nums(Type.EMI, "", "", v);
            if (CALC_CUE.matcher(c).find() || c.matches(".*\\b(?:loan|installment|instalment)\\b.*") && v.size() >= 1 && !c.matches(".*\\b(?:due|date|paid|pay|missed|bounce|auto debit|autodebit|reminder|remind)\\b.*")) {
                return nums(Type.EMI, "", "", v);
            }
            return null;
        }
        if (TAX.matcher(c).find()) {
            boolean question = DEFINE.matcher(c).matches() && !c.matches(".*\\d.*");
            if (question) return null;
            double gain = Double.NaN;
            Matcher n = Pattern.compile(NUM + "(?! ?(?:percent|years?|yrs?|months?))").matcher(c);
            if (n.find()) gain = d(n.group(1));
            put(v, "gain", gain);
            String term = c.matches(".*\\b(?:long[ -]?term|ltcg|more than (?:a|one|1) year|over (?:a|one|1) year|above (?:a|one|1) year|held (?:for )?(?:more than )?(?:a|one|1) year|after (?:a|one|1) year)\\b.*") ? "long"
                    : c.matches(".*\\b(?:short[ -]?term|stcg|intraday|less than (?:a|one|1) year|within (?:a|one|1) year|few (?:days|weeks|months))\\b.*") ? "short" : "";
            return nums(Type.TAX, "", term, v);
        }
        if (c.matches("^(?:what|how)(?:'s| is)? (?:the )?(?:lump ?sum|lumpsum) .*") && false) return null;
        if (LUMP_CUE.matcher(c).find() && !c.matches(".*\\b(?:sip|emi|loan|cagr|debt fund|fd|fixed deposit|ppf|nsc|rd|recurring)\\b.*")) {
            double rate = rate(c), yrs = years(c);
            if (!Double.isNaN(rate) && !Double.isNaN(yrs)) {
                Matcher n = Pattern.compile(NUM + "(?! ?(?:percent|years?|yrs?|months?))").matcher(c);
                if (n.find() && d(n.group(1)) >= 100) {
                    put(v, "amount", d(n.group(1)));
                    put(v, "rate", rate);
                    put(v, "years", yrs);
                    if (c.matches(".*\\b(?:lump ?sum|invest|invested|put|deposit|will|worth|grow|become|how much)\\b.*")) return nums(Type.LUMP_SUM, "", "", v);
                }
            }
        }
        return null;
    }

    /** The yearly rate: "12 percent", or just "at 12" because the speech pipeline drops the percent sign. */
    private static double rate(String c) {
        double r = find(c, NUM + " percent");
        if (!Double.isNaN(r)) return r;
        r = find(c, "\\b(?:at|@|rate of|rate|returns? of|returns?|interest of|interest|growing at|growth of|yielding) " + NUM + "\\b(?! ?(?:years?|yrs?|months?|mths?|lakhs?|crores?|rupees|shares|per month|a month|monthly))");
        return r > 0 && r <= 60 ? r : Double.NaN;
    }

    private static double years(String c) {
        double y = find(c, NUM + " ?(?:years?|yrs?)");
        if (Double.isNaN(y) && c.matches(".*\\b(?:a|one) year\\b.*")) return 1;
        return y;
    }
}
