package com.example.voiceassistant.features.fundamentals;

import com.example.voiceassistant.features.invest.Symbols;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a fundamentals sentence asks ("analyse TCS", "PE of Infosys", "is Tata Power's debt high", "did FIIs buy HDFC Bank",
 * "compare TCS and Infosys", "which of my stocks is most expensive"). Pure Java; input is the normalized English command.
 * Null when it isn't ours. Phrases that could be about anything else ("analyse my messages", "market cap of bitcoin",
 * "is petrol expensive") are ours only when the company is a name from {@link Symbols} or the words "share", "stock"
 * or "company" are said; the sharper phrases (P/E, EPS, FII, promoter holding, pledged) need no such help.
 */
public final class FundIntent {
    public enum Type {
        ANALYSE, PE, EXPENSIVE, PROFIT, DEBT, HOLDER, PLEDGE, MCAP, METRIC, COMPARE, PORTFOLIO
    }

    public final Type type;
    /** The company as said, "" for none. */
    public final String name;
    /** COMPARE: the second company. */
    public final String other;
    /** HOLDER: promoter / fii / dii / all. METRIC: eps / pb / roe. PORTFOLIO: analyse / dear / cheap. PROFIT: profit / revenue. */
    public final String word;

    private FundIntent(Type type, String name, String other, String word) {
        this.type = type;
        this.name = name;
        this.other = other;
        this.word = word;
    }

    private static FundIntent of(Type t, String name, String word) {
        return new FundIntent(t, name, "", word);
    }

    private static final Pattern SHARE_WORD = Pattern.compile("\\b(?:shares?|stocks?|company|scrip)\\b");
    private static final String TAIL_TIME = "(?: right now| now| today| at present| at the moment| currently| these days| lately)?";
    private static final String WHAT = "(?:(?:what|how)(?:'s| is| are| was| were)? |tell me |show me |give me |find |check |get me |what about )?";
    private static final String SH = "(?: (?:share|stock|shares|stocks|company))?";

    private static final String WHO = "(promoters?|promoter group|insiders?|fiis?|fpis?|diis?|foreign institutional investors|foreign institutions|foreign investors|foreign funds"
            + "|domestic institutions|domestic investors|institutions|institutional investors|mutual funds?|public|retail investors?|retail)";

    // ---- portfolio
    private static final Pattern PORT_ANALYSE = Pattern.compile("^(?:please )?(?:analy[sz]e|analysis of|fundamental analysis of|fundamentals of|do a fundamental analysis of|run the fundamentals on)"
            + " (?:all )?(?:of )?(?:my|the) (?:whole |entire |complete )?(?:portfolio|holdings|stocks|shares|watch ?list|investments)(?: fundamentals)?$");
    private static final Pattern PORT_RANK = Pattern.compile("^(?:which|what) (?:of )?(?:my )?(?:stocks?|shares?|holdings?|investments?) (?:is|are) (?:the )?"
            + "(most expensive|costliest|dearest|most overvalued|most costly|highest priced|expensive|overvalued|cheapest|least expensive|most undervalued|undervalued|least costly|cheap)"
            + "(?: .*)?$|^(?:which|what) (?:of )?(?:my )?(?:stocks?|shares?|holdings?) (?:has|have) (?:the )?(highest|lowest) (?:pe|valuation)(?: ratio)?$");
    private static final Pattern PORT_PE = Pattern.compile("^" + WHAT + "(?:the )?(?:pe|pe ratios?|valuations?|fundamentals?) of (?:all )?(?:my|the) (?:stocks|shares|portfolio|holdings|watch ?list)$");

    // ---- compare
    private static final Pattern COMPARE = Pattern.compile("^(?:please )?compare (?:the )?(?:fundamentals |valuations? |financials |prices? |profits? |debt )?(?:of )?(.+?) (?:and|with|to|vs|versus|against|or|n) (.+?)(?: (?:fundamentals|shares?|stocks?))*$");
    private static final Pattern VERSUS = Pattern.compile("^(.+?) (?:vs|versus) (.+?)$");
    private static final Pattern CHEAPER = Pattern.compile("^(?:which|what) (?:is|are) (?:cheaper|more expensive|less expensive|costlier|dearer|more costly),? (?:the )?(.+?) (?:or|and) (.+?)(?: (?:share|stock))?$");

    // ---- pledge
    private static final Pattern PLEDGE_1 = Pattern.compile("^(?:is|are|does|do|has|have) (?:there )?(?:any |some |the )?(?:of )?(?:the )?(?:promoter|promoters|promoter's)? ?(?:shares?|holdings?|stake)? ?(?:been )?pledged (?:in|of|for|at|with|by|on) (.+?)" + SH + TAIL_TIME + "$");
    private static final Pattern PLEDGE_2 = Pattern.compile("^(?:is|are|does|do|has|have) (.+?)(?:'s| s)? (?:promoters?(?:'s|'|s)? )?(?:shares?|stake|holdings?)(?: been)? pledged" + TAIL_TIME + "$");
    private static final Pattern PLEDGE_3 = Pattern.compile("^" + WHAT + "(?:the )?(?:promoter )?(?:pledge|pledged shares?|pledging|pledged holding|promoter pledge)(?: percentage| ratio| level| data| status)? (?:of|for|in|at) (.+?)" + SH + "$");
    private static final Pattern PLEDGE_4 = Pattern.compile("^(?:did|have|has|do|does) (?:the )?promoters? (?:of )?(.+?) (?:pledge|pledged) (?:any |their )?(?:shares?|stake)?.*$");
    private static final Pattern PLEDGE_5 = Pattern.compile("^(?:is|are) (.+?) promoters? (?:pledging|pledged)(?: any)?(?: shares?)?" + TAIL_TIME + "$");

    // ---- holders
    private static final Pattern HOLD_A = Pattern.compile("^" + WHAT + "(?:the )?(?:latest |current )?" + WHO + " (?:share ?holdings?|holdings?|stake|ownership|percentage|share) (?:of|in|for|at) (.+?)" + SH + "$");
    private static final Pattern HOLD_A2 = Pattern.compile("^" + WHAT + "(?:the )?(?:latest |current )?(?:share ?holdings?|holdings?|stake|ownership) of " + WHO + " (?:in|of|for|at) (.+?)" + SH + "$");
    private static final Pattern HOLD_B = Pattern.compile("^(?:did|do|does|have|has|are|were|is|will|would|how much did) (?:the )?" + WHO + "(?: been| recently| lately)* "
            + "(?:buy|bought|buying|sell|sold|selling|buy or sell|sell or buy|buying or selling|selling or buying|increase|increased|reduce|reduced|cut|raise|raised|add|added|exit|exited|dump|dumped|accumulate|accumulating|trim|trimmed)"
            + "(?: or (?:buy|sell|buying|selling))?(?: any| more| less)? (?:the )?(?:shares? of |stocks? of |stake in |in )?(.+?)" + SH
            + "(?: (?:recently|lately|last quarter|this quarter|in the last quarter|in the latest quarter|last month|this year))?$");
    private static final Pattern HOLD_C = Pattern.compile("^(?:what are|what is|how are) (?:the )?" + WHO + " doing (?:in|with|on) (.+?)" + SH + "$");
    private static final Pattern HOLD_D = Pattern.compile("^" + WHAT + "(?:the )?(?:share ?holding|ownership) (?:pattern|structure|breakup|split|details?)? ?(?:of|for|in) (.+?)" + SH + "$");
    private static final Pattern HOLD_E = Pattern.compile("^who (?:owns|holds|are the (?:major |main |biggest |top |largest )?(?:share ?holders|owners|investors) (?:of|in)) (.+?)" + SH + "$");

    // ---- numbers
    private static final Pattern MCAP = Pattern.compile("^" + WHAT + "(?:the )?(?:current |latest )?(?:market cap|market capitali[sz]ation|market value|mcap|m cap) (?:of|for|in) (.+?)" + SH + TAIL_TIME + "$");
    private static final Pattern MCAP_B = Pattern.compile("^" + WHAT + "(?:the )?(.+?) (?:market cap|market capitali[sz]ation|mcap)" + TAIL_TIME + "$");
    private static final Pattern PE_A = Pattern.compile("^" + WHAT + "(?:the )?(?:current |latest |today's |ttm |trailing )?(?:pe|price to earnings?|price earnings?)(?: ratio| multiple)?(?: of| for| in)? (.+?)" + SH + TAIL_TIME + "$");
    private static final Pattern PE_B = Pattern.compile("^" + WHAT + "(?:the )?(.+?) (?:pe|price to earnings?|price earnings?)(?: ratio| multiple)?" + TAIL_TIME + "$");
    private static final Pattern EPS_A = Pattern.compile("^" + WHAT + "(?:the )?(?:current |latest |annual |quarterly |yearly )?(eps|earnings per share)(?: of| for| in)? (.+?)" + SH + TAIL_TIME + "$");
    private static final Pattern EPS_B = Pattern.compile("^" + WHAT + "(?:the )?(.+?) (eps|earnings per share)" + TAIL_TIME + "$");
    private static final Pattern PB_A = Pattern.compile("^" + WHAT + "(?:the )?(?:current |latest )?(price to book|price book|p b|pb|book value)(?: ratio| value| multiple)?(?: per share)?(?: of| for| in)? (.+?)" + SH + TAIL_TIME + "$");
    private static final Pattern PB_B = Pattern.compile("^" + WHAT + "(?:the )?(.+?) (price to book|price book|pb|book value)(?: ratio| value| multiple)?" + TAIL_TIME + "$");
    private static final Pattern ROE_A = Pattern.compile("^" + WHAT + "(?:the )?(?:current |latest )?(roe|return on equity|return on net worth|ronw)(?: of| for| in)? (.+?)" + SH + TAIL_TIME + "$");
    private static final Pattern ROE_B = Pattern.compile("^" + WHAT + "(?:the )?(.+?) (roe|return on equity)" + TAIL_TIME + "$");

    // ---- valuation verdict, profit, debt
    private static final String CHEAP_WORDS = "(?:expensive|cheap|costly|overvalued|undervalued|overpriced|underpriced|fairly valued|fairly priced|richly valued|cheap or expensive|expensive or cheap|reasonably valued|reasonably priced)";
    private static final Pattern EXPENSIVE_A = Pattern.compile("^(?:is|are|was) (?:the )?(.+?)" + SH + " (?:too |very |really |quite |a bit |pretty )?" + CHEAP_WORDS + "(?: at (?:this|the current) price| at present)?" + TAIL_TIME + "$");
    private static final Pattern EXPENSIVE_B = Pattern.compile("^(?:how )?(?:expensive|cheap|costly) (?:is|are) (?:the )?(.+?)" + SH + TAIL_TIME + "$");
    private static final Pattern EXPENSIVE_C = Pattern.compile("^(?:is|are) (?:the )?(.+?)(?:'s| s)? (?:valuation|valuations) (?:high|low|fair|reasonable|stretched|rich|too high|too low)" + TAIL_TIME + "$");

    private static final String PROFIT_WORD = "(profit|profits|net profit|earnings|revenue|revenues|sales|turnover|net income|income|net sales)";
    private static final Pattern PROFIT_A = Pattern.compile("^" + WHAT + "(?:the )?(?:latest |last |recent |quarterly |yearly |annual |net |current |quarter |full year )*" + PROFIT_WORD
            + "(?: growth)? (?:of|for|from|at|in) (.+?)(?: (?:in |for |during )?(?:the )?(?:last|latest|recent|this|previous|current) (?:quarter|year|financial year|results?|fy))?" + SH + TAIL_TIME + "$");
    private static final Pattern PROFIT_B = Pattern.compile("^how much (?:profit|money|revenue) (?:did|has|does|is|was) (.+?) (?:make|made|earn|earned|making|earning)(?: (?:in |last |this )?(?:the )?(?:quarter|year))?" + TAIL_TIME + "$");
    private static final Pattern PROFIT_C = Pattern.compile("^(?:is|are|was|were) (?:the )?(.+?)(?:'s| s)? " + PROFIT_WORD + " (?:growing|falling|rising|increasing|declining|up|down|improving|going up|going down|shrinking)(?: .*)?$");
    private static final Pattern PROFIT_D = Pattern.compile("^(?:is|are) (.+?) (?:making|earning) (?:a )?(?:profit|profits|money|loss|losses)" + TAIL_TIME + "$");
    private static final Pattern PROFIT_E = Pattern.compile("^" + WHAT + "(?:the )?(.+?) (?:latest |last quarter |quarterly |last quarter's )?" + PROFIT_WORD + "(?: last quarter| this quarter| in the last quarter| growth)?" + TAIL_TIME + "$");

    private static final String DEBT_WORD = "(?:debt|debts|borrowings?|loans?|leverage)";
    private static final Pattern DEBT_A = Pattern.compile("^(?:is|are|was) (?:the )?(.+?)(?:'s| s|s)? " + DEBT_WORD + "(?: levels?| position| burden)? "
            + "(?:high|low|too high|too much|a problem|heavy|large|big|manageable|under control|rising|increasing|falling|growing|safe|risky|a concern|bad|a worry|okay|ok|fine)(?: .*)?$");
    private static final Pattern DEBT_B = Pattern.compile("^" + WHAT + "(?:the )?(?:total )?(?:debt|debt to equity|d e|debt equity|borrowings?|leverage)(?: ratio| level| position)? (?:of|for|at|in) (.+?)" + SH + TAIL_TIME + "$");
    private static final Pattern DEBT_C = Pattern.compile("^how much (?:debt|loan|borrowing|loans|borrowings) does (.+?) have" + TAIL_TIME + "$|^does (.+?) have (?:a lot of |much |any |too much |high |lot of )?" + DEBT_WORD + "$");
    private static final Pattern DEBT_D = Pattern.compile("^(?:is|are) (.+?) (?:debt free|debt-free|in debt|heavily indebted|over leveraged|overleveraged)" + TAIL_TIME + "$");

    // ---- analyse
    private static final Pattern ANALYSE_A = Pattern.compile("^(?:please )?(?:analy[sz]e|analysis (?:of|on|for)|fundamental analysis (?:of|on|for)|do a fundamental analysis (?:of|on|for)|fundamentals? (?:of|for|on)"
            + "|full analysis (?:of|on)|detailed analysis (?:of|on)|detailed report (?:of|on)|financial analysis (?:of|on))(?: the)? (.+?)" + SH + "$");
    private static final Pattern ANALYSE_B = Pattern.compile("^(?:please )?(?:tell me |give me |show me |i want |i need )?(?:everything|all (?:the )?(?:details|information|info|data)|the full picture|a full report|a detailed report|the complete details|complete details)"
            + " (?:about|of|on|for) (?:the )?(.+?)" + SH + "$");
    private static final Pattern ANALYSE_C = Pattern.compile("^how (?:are|is) (?:the )?(?:fundamentals|financials|financial health) (?:of|for) (.+?)" + SH + "$|^is (.+?) fundamentally (?:strong|good|sound|weak|healthy|solid)$");

    public static FundIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("\\s+", " ");
        c = c.replaceAll("\\bp ?/ ?e\\b", "pe").replaceAll("\\bp\\. ?e\\.?(?= |$)", "pe").replaceAll("\\bp e ratio\\b", "pe ratio")
                .replaceAll("\\bp ?/ ?b\\b", "pb").replaceAll("\\bd ?/ ?e\\b", "de").replaceAll("[?!.]+$", "").trim();
        if (c.isEmpty() || c.length() > 140) return null;
        boolean shareWord = SHARE_WORD.matcher(c).find();
        Matcher m;

        // portfolio first: "analyse my portfolio" must not look for a company called "my portfolio"
        if (PORT_ANALYSE.matcher(c).matches()) return of(Type.PORTFOLIO, "", "analyse");
        if ((m = PORT_RANK.matcher(c)).matches()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2);
            return of(Type.PORTFOLIO, "", w.matches(".*(?:cheap|least|undervalued|lowest).*") ? "cheap" : "dear");
        }
        if (PORT_PE.matcher(c).matches()) return of(Type.PORTFOLIO, "", "dear");

        // compare
        if ((m = COMPARE.matcher(c)).matches() || (m = CHEAPER.matcher(c)).matches()) {
            String a = name(m.group(1)), b = name(m.group(2));
            if (!a.isEmpty() && !b.isEmpty() && !a.equals(b) && ((known(a) && known(b)) || shareWord)) return new FundIntent(Type.COMPARE, a, b, "");
            return null;
        }
        if ((m = VERSUS.matcher(c)).matches()) {
            String a = name(m.group(1)), b = name(m.group(2));
            if (known(a) && known(b) && !a.equals(b)) return new FundIntent(Type.COMPARE, a, b, "");
        }

        // pledge
        for (Pattern p : new Pattern[] {PLEDGE_1, PLEDGE_2, PLEDGE_3, PLEDGE_4, PLEDGE_5}) {
            if ((m = p.matcher(c)).matches()) {
                String n = name(m.group(1));
                if (!n.isEmpty() && (known(n) || shareWord || c.contains("promoter"))) return of(Type.PLEDGE, n, "");
            }
        }

        // holders
        if ((m = HOLD_A.matcher(c)).matches()) return holder(m.group(1), m.group(2), true);
        if ((m = HOLD_A2.matcher(c)).matches()) return holder(m.group(1), m.group(2), true);
        if ((m = HOLD_B.matcher(c)).matches()) return holder(m.group(1), m.group(2), true);
        if ((m = HOLD_C.matcher(c)).matches()) return holder(m.group(1), m.group(2), true);
        if ((m = HOLD_D.matcher(c)).matches()) return holder("all", m.group(1), shareWord || known(name(m.group(1))));
        if ((m = HOLD_E.matcher(c)).matches()) return holder("all", m.group(1), shareWord || known(name(m.group(1))));

        // single numbers (P/E, EPS, P/B and ROE are sharp enough on their own)
        if ((m = EPS_A.matcher(c)).matches()) return metric("eps", m.group(2), true);
        if ((m = EPS_B.matcher(c)).matches()) return metric("eps", m.group(1), true);
        if ((m = ROE_A.matcher(c)).matches()) return metric("roe", m.group(2), true);
        if ((m = ROE_B.matcher(c)).matches()) return metric("roe", m.group(1), true);
        if ((m = PB_A.matcher(c)).matches()) return metric("pb", m.group(2), !m.group(1).equals("book value") || shareWord || known(name(m.group(2))));
        if ((m = PB_B.matcher(c)).matches()) return metric("pb", m.group(1), !m.group(2).equals("book value") || shareWord || known(name(m.group(1))));
        if ((m = MCAP.matcher(c)).matches()) return gated(Type.MCAP, m.group(1), shareWord, "");
        if ((m = MCAP_B.matcher(c)).matches()) return gated(Type.MCAP, m.group(1), shareWord, "");
        if ((m = PE_A.matcher(c)).matches()) return plain(Type.PE, m.group(1));
        if ((m = PE_B.matcher(c)).matches()) return plain(Type.PE, m.group(1));

        // verdict words
        if ((m = EXPENSIVE_A.matcher(c)).matches()) return gated(Type.EXPENSIVE, m.group(1), shareWord, "");
        if ((m = EXPENSIVE_B.matcher(c)).matches()) return gated(Type.EXPENSIVE, m.group(1), shareWord, "");
        if ((m = EXPENSIVE_C.matcher(c)).matches()) return gated(Type.EXPENSIVE, m.group(1), shareWord, "");

        // debt
        if ((m = DEBT_A.matcher(c)).matches()) return gated(Type.DEBT, m.group(1), shareWord, "");
        if ((m = DEBT_B.matcher(c)).matches()) return gated(Type.DEBT, m.group(1), shareWord, "");
        if ((m = DEBT_C.matcher(c)).matches()) return gated(Type.DEBT, m.group(1) != null ? m.group(1) : m.group(2), shareWord, "");
        if ((m = DEBT_D.matcher(c)).matches()) return gated(Type.DEBT, m.group(1), shareWord, "");

        // profit
        if ((m = PROFIT_A.matcher(c)).matches()) return gated(Type.PROFIT, m.group(2), shareWord, profitKind(m.group(1)));
        if ((m = PROFIT_B.matcher(c)).matches()) return gated(Type.PROFIT, m.group(1), shareWord, "profit");
        if ((m = PROFIT_C.matcher(c)).matches()) return gated(Type.PROFIT, m.group(1), shareWord, profitKind(m.group(2)));
        if ((m = PROFIT_D.matcher(c)).matches()) return gated(Type.PROFIT, m.group(1), shareWord, "profit");
        if ((m = PROFIT_E.matcher(c)).matches()) return gated(Type.PROFIT, m.group(1), shareWord, profitKind(m.group(2)));

        // analyse
        if ((m = ANALYSE_A.matcher(c)).matches()) return gated(Type.ANALYSE, m.group(1), shareWord, "");
        if ((m = ANALYSE_B.matcher(c)).matches()) return gated(Type.ANALYSE, m.group(1), shareWord, "");
        if ((m = ANALYSE_C.matcher(c)).matches()) return gated(Type.ANALYSE, m.group(1) != null ? m.group(1) : m.group(2), true, "");
        return null;
    }

    private static String profitKind(String w) {
        return w.startsWith("revenue") || w.contains("sales") || w.equals("turnover") ? "revenue" : "profit";
    }

    /** Ours only when the company is a known name or the speaker said share/stock/company. */
    private static FundIntent gated(Type t, String raw, boolean shareWord, String word) {
        String n = name(raw);
        if (n.isEmpty() || !(shareWord || known(n))) return null;
        return of(t, n, word);
    }

    private static FundIntent plain(Type t, String raw) {
        String n = name(raw);
        return n.isEmpty() ? null : of(t, n, "");
    }

    private static FundIntent metric(String which, String raw, boolean ok) {
        String n = name(raw);
        return n.isEmpty() || !ok ? null : of(Type.METRIC, n, which);
    }

    private static FundIntent holder(String who, String raw, boolean ok) {
        String n = name(raw);
        if (n.isEmpty() || !ok) return null;
        String w = who.startsWith("promoter") || who.startsWith("insider") ? "promoter"
                : who.startsWith("fii") || who.startsWith("fpi") || who.startsWith("foreign") ? "fii"
                : who.startsWith("dii") || who.startsWith("domestic") || who.startsWith("institution") || who.startsWith("mutual") ? "dii" : "all";
        return of(Type.HOLDER, n, w);
    }

    // ------------------------------------------------------------------ names

    private static final Pattern NOT_A_COMPANY = Pattern.compile("^(?:a|an|the|it|this|that|ratio|my|me|stock|share|shares|stocks|company|market|portfolio|everything|something|anything|one|any|these|those|them|india|world|nifty|sensex)$");

    /** "tata power's" -> "tata power", "the infosys share" -> "infosys"; "" when nothing is left or it's no name. */
    static String name(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT).replaceAll("^(?:the |of |for |in |a |an )+", "");
        s = s.replaceAll("(?:'s| s)$", "").replaceAll("(?: (?:share|shares|stock|stocks|company|limited|ltd|scrip))+$", "")
                .replaceAll("(?: (?:right now|now|today|currently|lately|recently|last quarter|this quarter|latest quarter))+$", "").trim();
        if (s.matches("^(?:what|how|which|who|when|why|tell|is|are|does|do)\\b.*")) return "";
        if (s.length() < 2 || NOT_A_COMPANY.matcher(s).matches() || s.split(" ").length > 5) return "";
        return s;
    }

    /** A name the bundled symbol table knows (also with a stray plural "s": "tata powers"). */
    static boolean known(String name) {
        if (name == null || name.isEmpty()) return false;
        return Symbols.find(name) != null || name.endsWith("s") && Symbols.find(name.substring(0, name.length() - 1)) != null;
    }

    /** The name to resolve: as said, or without a stray plural "s" when only that form is a known name. */
    public static String resolvable(String name) {
        if (Symbols.find(name) == null && name.endsWith("s") && Symbols.find(name.substring(0, name.length() - 1)) != null) {
            return name.substring(0, name.length() - 1);
        }
        return name;
    }
}
