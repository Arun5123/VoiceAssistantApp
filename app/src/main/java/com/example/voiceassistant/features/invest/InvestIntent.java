package com.example.voiceassistant.features.invest;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a share-market sentence asks. Pure Java; input is the normalized English command. Null when
 * it isn't ours: a company's price is only taken for a name from {@link Symbols} or when the words
 * "share" or "stock" are said, so "how is Ravi doing", "gold rate today" and "petrol price" go
 * where they always went.
 */
public final class InvestIntent {
    public enum Type {
        QUOTE, MARKET, WATCH_ADD, WATCH_REMOVE, WATCH_SHOW, WATCH_CLEAR, BUY, SELL, HOLD_REMOVE, PORTFOLIO,
        DIVIDENDS, DIVIDEND_OF, YIELD, IDEAS, ALERTS_ON, ALERTS_OFF, TRADE
    }

    public final Type type;
    /** The company as said ("infosys", "tata steel"), "" for none. */
    public final String name;
    /** BUY / SELL: how many shares; 0 when not said. */
    public final double quantity;
    /** BUY / SELL: the price per share; NaN when not said. */
    public final double price;

    InvestIntent(Type type, String name, double quantity, double price) {
        this.type = type;
        this.name = name == null ? "" : name.trim();
        this.quantity = quantity;
        this.price = price;
    }

    private static InvestIntent of(Type type, String name) {
        return new InvestIntent(type, name, 0, Double.NaN);
    }

    private static final String SHARE = "(?:shares?|stocks?|scrip)";
    private static final Pattern SHARE_WORD = Pattern.compile("\\b" + SHARE + "\\b");
    private static final String NUM = "(\\d+(?:\\.\\d+)?|a|an|one|two|three|four|five|six|seven|eight|nine|ten|twenty|fifty|hundred)";
    private static final String MONEY = "(?:rs\\.? ?|rupees |inr |₹ ?)?(\\d+(?:\\.\\d+)?)(?: rupees| rs)?(?: each| per share| a share| apiece)?";
    private static final String TAIL = "(?: today| now| right now| currently| at the moment)?";
    private static final String WHAT = "(?:what(?:'s| is| was)? |tell me |show me |check |get me )?(?:the )?";

    private static final Pattern ALERTS = Pattern.compile("\\bdividend (?:alerts?|notifications?|reminders?|updates?)\\b");
    private static final Pattern OFF = Pattern.compile("\\b(?:stop|turn off|disable|don't|do not|no more|switch off|mute)\\b");
    private static final Pattern ON = Pattern.compile("\\b(?:start|turn on|enable|switch on|resume)\\b");

    private static final Pattern IDEAS = Pattern.compile("\\b(?:investment|investing|invest|stock|stock market|share market|trading|portfolio) "
            + "(?:ideas?|suggestions?|tips?|opportunities|picks?)\\b"
            + "|^(?:any |give me (?:some )?|got any |do you have (?:any )?)?ideas? (?:for|on|about) (?:investing|investment|my (?:portfolio|investments?|money|savings))$"
            + "|^(?:what|where|which " + SHARE + ") should i (?:invest|buy)(?: in| my money| now| today)*$"
            + "|^(?:where|how) (?:should|can|do) i invest(?: my money| now)?$");

    private static final Pattern TRADE = Pattern.compile("^(?:please )?(?:buy|sell|purchase|order|place an order for) (?:me )?"
            + "(?:" + NUM + " )?(?:" + SHARE + " (?:of|in) )?(.+?)(?: " + SHARE + ")?(?: (?:at|for) .+)?$");
    private static final Pattern BUY = Pattern.compile("^(?:i )?(?:have |had |just |also |recently )*(bought|purchased|sold) " + NUM + " "
            + "(?:" + SHARE + " (?:of|in) )?(.+?)(?: " + SHARE + ")?(?: (?:at|for|@) " + MONEY + ")?(?: today| yesterday| this morning)?$");
    private static final Pattern BUY_ADD = Pattern.compile("^(?:please )?(?:add|put|note|record) " + NUM + " (?:" + SHARE + " (?:of|in) )?(.+?)"
            + "(?: " + SHARE + ")?(?: (?:at|for|@) " + MONEY + ")? (?:to|in|into) (?:my |the )?(?:portfolio|holdings)$");
    private static final Pattern HOLD_REMOVE = Pattern.compile("^(?:please )?(?:remove|delete|drop|take) (?:my |the |all (?:my )?)?(.+?)(?: " + SHARE + ")?"
            + " (?:from|off|out of) (?:my |the )?(?:portfolio|holdings)$");

    private static final String WATCHLIST = "(?:stock |share )?watch ?list";
    private static final Pattern WATCH_WORD = Pattern.compile("\\bwatch ?list\\b");
    private static final Pattern WATCH_ADD = Pattern.compile("^(?:please )?(?:add|put|include|keep) (.+?) (?:to|in|into|on) (?:my |the )?" + WATCHLIST + "$"
            + "|^(?:please )?(?:watch|follow|keep an eye on|keep track of) (?:the )?(.+?) " + SHARE + "$");
    private static final Pattern WATCH_REMOVE = Pattern.compile("^(?:please )?(?:remove|delete|drop|take) (.+?) (?:from|off|out of) (?:my |the )?" + WATCHLIST + "$");
    private static final Pattern WATCH_CLEAR = Pattern.compile("^(?:please )?(?:clear|empty|reset|delete|wipe) (?:my |the )?(?:whole |entire )?" + WATCHLIST + "$");
    /** Other apps have watchlists too. */
    private static final Pattern NOT_OUR_LIST = Pattern.compile("\\b(?:netflix|prime|hotstar|youtube|movies?|films?|shows?|series|videos?|episodes?|imdb)\\b");
    private static final Pattern VAGUE = Pattern.compile("^(?:this|that|it|these|them|something|anything|everything|one)\\b.*");

    private static final Pattern PORTFOLIO = Pattern.compile("\\b(?:my|our) (?:" + SHARE + " |investment |equity )?(?:portfolio|holdings)\\b"
            + "|^how(?:'s| is| are) my (?:" + SHARE + "|investments?)(?: doing| performing| looking)?" + TAIL + "$"
            + "|\\bportfolio (?:value|worth|summary|update|status)\\b"
            + "|^(?:what|which) " + SHARE + " do i (?:have|own|hold)$"
            + "|^(?:what(?:'s| is) )?my (?:" + SHARE + " )?(?:profit and loss|p and l|pnl)$"
            + "|^how much (?:profit|loss|money) (?:have i made|did i make|am i (?:in|making)) (?:on|in|from) (?:my |the )?" + SHARE + "$");

    /** "send my portfolio to Ravi", "open my portfolio website": some other portfolio. */
    private static final Pattern NOT_HOLDINGS = Pattern.compile("\\b(?:send|email|mail|share with|open|upload|website|site|design|resume|pdf|file|link)\\b");

    private static final Pattern DIVIDEND = Pattern.compile("\\bdividends?\\b");
    private static final Pattern DEFINITION = Pattern.compile("^(?:what(?:'s| is| are| does)?|define|explain|meaning of|how (?:do|does)|tell me about|why (?:do|does))"
            + " (?:a |an |the )?(?:ex )?dividends?(?: yield| date| payout| stock| " + SHARE + ")?(?: mean| means| work| works| paid| tax| taxed)?$");
    private static final Pattern DIVIDEND_FILLER = Pattern.compile("\\b(?:when|is|are|was|were|the|a|an|any|next|last|latest|upcoming|coming|up|ex|date|dates|"
            + "record|of|for|from|by|on|did|does|do|has|have|will|would|announce|announced|announcing|declare|declared|declaring|pay|paying|pays|paid|give|"
            + "gives|giving|given|its|their|what|what's|whats|how|much|dividends?|yield|shares?|stocks?|company|companies|this|week|month|year|soon|there|"
            + "me|tell|about|to|in|my|our|watch ?list|portfolio|holdings|which|new|news|announcements?|today|tomorrow|declarations?|i|get|getting|due|be|out|"
            + "expected|expect|and|or|per|amount|payout|history|current|check|show|please|can|you|should|am|we|us|all|list|with|that|who)\\b|'s\\b");

    private static final Pattern MARKET = Pattern.compile("^how(?:'s| is| are| did| was| were) (?:the )?(?:" + SHARE + " |indian )?markets?"
            + "(?: doing| performing| today| now| looking| do| close| closed| go| going| been)*$"
            + "|^(?:what(?:'s| is) )?(?:the )?(?:" + SHARE + " |indian )?markets? (?:today|now|update|status|summary|report)$"
            + "|^(?:" + SHARE + ") markets?$|^market update$");

    private static final Pattern Q_PRICE_OF = Pattern.compile("^" + WHAT + "(?:current |latest |today's |live )?" + SHARE + " (?:price|value|rate|quote) (?:of|for) (?:the )?(.+?)" + TAIL + "$");
    private static final Pattern Q_PRICE_OF_SHARE = Pattern.compile("^" + WHAT + "(?:current |latest |today's |live )?(?:price|value|rate) (?:of|for) (?:a |one |the )?(.+?) " + SHARE + TAIL + "$");
    private static final Pattern Q_SHARE_PRICE = Pattern.compile("^" + WHAT + "(?:current |latest |today's |live )?(.+?) " + SHARE + " (?:price|value|rate|quote)" + TAIL + "$");
    private static final Pattern Q_HOW_SHARE = Pattern.compile("^how(?:'s| is| are| did| was) (?:the )?(.+?) " + SHARE + "(?: price)?"
            + "(?: doing| performing| trading| moving| looking| faring| do)?" + TAIL + "$");
    private static final Pattern Q_HOW = Pattern.compile("^how(?:'s| is| are| did| was) (?:the )?(.+?)(?: doing| performing| trading| moving| looking| faring| do| close)?" + TAIL + "$");
    private static final Pattern Q_PRICE = Pattern.compile("^" + WHAT + "(?:current |latest |today's |live )?(.+?) (?:price|value|quote|level)" + TAIL + "$");
    private static final Pattern Q_PRICE_OF_KNOWN = Pattern.compile("^" + WHAT + "(?:current |latest |today's |live )?(?:price|value|level) (?:of|for) (?:the )?(.+?)" + TAIL + "$");
    private static final Pattern Q_TRADING = Pattern.compile("^(?:what(?:'s| is) |where(?:'s| is) )?(?:the )?(.+?) (?:is )?(?:trading|quoting)(?: at)?" + TAIL + "$");
    private static final Pattern Q_BARE = Pattern.compile("^" + WHAT + "(.+?)(?: " + SHARE + ")?" + TAIL + "$");

    public static InvestIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (c.isEmpty() || c.length() > 120) return null;

        if (ALERTS.matcher(c).find()) {
            if (OFF.matcher(c).find()) return of(Type.ALERTS_OFF, "");
            if (ON.matcher(c).find()) return of(Type.ALERTS_ON, "");
        }
        boolean shareWord = SHARE_WORD.matcher(c).find();

        // ---- holdings
        Matcher m = BUY.matcher(c);
        if (m.matches()) {
            String name = m.group(3);
            if (isCompany(name, shareWord)) {
                return new InvestIntent(m.group(1).equals("sold") ? Type.SELL : Type.BUY, name, number(m.group(2)), money(m.group(4)));
            }
        }
        m = BUY_ADD.matcher(c);
        if (m.matches()) return new InvestIntent(Type.BUY, m.group(2), number(m.group(1)), money(m.group(3)));
        m = HOLD_REMOVE.matcher(c);
        if (m.matches() && !VAGUE.matcher(m.group(1)).matches()) return of(Type.HOLD_REMOVE, m.group(1));

        // ---- watchlist
        if (WATCH_WORD.matcher(c).find() || shareWord) {
            boolean other = NOT_OUR_LIST.matcher(c).find();
            m = WATCH_CLEAR.matcher(c);
            if (m.matches() && !other) return of(Type.WATCH_CLEAR, "");
            m = WATCH_REMOVE.matcher(c);
            if (m.matches() && !other && !VAGUE.matcher(m.group(1)).matches()) return of(Type.WATCH_REMOVE, m.group(1));
            m = WATCH_ADD.matcher(c);
            if (m.matches() && !other) {
                String name = m.group(1) != null ? m.group(1) : m.group(2);
                if (!VAGUE.matcher(name).matches()) return of(Type.WATCH_ADD, name);
            }
        }

        // ---- "buy 10 TCS": never done, but answered honestly
        m = TRADE.matcher(c);
        if (m.matches() && isCompany(m.group(2), shareWord && !m.group(2).matches(".*\\b(?:market|exchange|photos?|images?)\\b.*"))) {
            return new InvestIntent(Type.TRADE, m.group(2), m.group(1) == null ? 0 : number(m.group(1)), Double.NaN);
        }

        if (IDEAS.matcher(c).find()) return of(Type.IDEAS, "");
        if (PORTFOLIO.matcher(c).find() && !DIVIDEND.matcher(c).find() && !NOT_HOLDINGS.matcher(c).find()) return of(Type.PORTFOLIO, "");
        if (WATCH_WORD.matcher(c).find() && !NOT_OUR_LIST.matcher(c).find() && !DIVIDEND.matcher(c).find()) return of(Type.WATCH_SHOW, "");

        // ---- dividends
        if (DIVIDEND.matcher(c).find()) {
            if (DEFINITION.matcher(c).matches()) return null;
            String name = DIVIDEND_FILLER.matcher(c).replaceAll(" ").replaceAll("\\s+", " ").trim();
            boolean yield = c.contains("yield");
            if (name.isEmpty()) return of(yield ? Type.YIELD : Type.DIVIDENDS, "");
            return of(yield ? Type.YIELD : Type.DIVIDEND_OF, name);
        }

        if (MARKET.matcher(c).matches()) return of(Type.MARKET, "");

        // ---- prices: any company when "share"/"stock" is said...
        for (Pattern p : new Pattern[] {Q_PRICE_OF, Q_PRICE_OF_SHARE, Q_SHARE_PRICE, Q_HOW_SHARE}) {
            m = p.matcher(c);
            if (m.matches() && nameLike(m.group(1))) return of(Type.QUOTE, m.group(1));
        }
        // ...and only companies we know by name otherwise.
        for (Pattern p : new Pattern[] {Q_HOW, Q_PRICE, Q_PRICE_OF_KNOWN, Q_TRADING, Q_BARE}) {
            m = p.matcher(c);
            if (!m.matches()) continue;
            Stock s = Symbols.known(m.group(1));
            if (s == null) continue;
            // A bare company name is a web question ("titan", "what is paytm"); a bare index is a quote.
            if (p == Q_BARE && !s.isIndex() && !shareWord && !c.matches(".*\\b(?:today|now)$")) continue;
            return of(Type.QUOTE, m.group(1));
        }
        return null;
    }

    /** A company we know, or any short name when the sentence says "share" or "stock". */
    private static boolean isCompany(String name, boolean shareWord) {
        if (name == null || VAGUE.matcher(name).matches()) return false;
        return Symbols.known(name) != null || (shareWord && nameLike(name));
    }

    /** One to five words, none of them a sign that "stock" meant something else ("is it in stock"). */
    private static boolean nameLike(String name) {
        if (name == null) return false;
        String n = name.trim();
        if (n.isEmpty() || n.split(" ").length > 5 || VAGUE.matcher(n).matches()) return false;
        return !n.matches(".*\\b(?:in|out of|have|has|is|are|do|does|did|we|you|i|any|some|more|take|up|market|exchange|photos?|images?|chicken|vegetable|soup)\\b.*");
    }

    private static double number(String s) {
        if (s == null) return 0;
        switch (s) {
            case "a": case "an": case "one": return 1;
            case "two": return 2;
            case "three": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "eight": return 8;
            case "nine": return 9;
            case "ten": return 10;
            case "twenty": return 20;
            case "fifty": return 50;
            case "hundred": return 100;
            default:
                try {
                    return Double.parseDouble(s);
                } catch (NumberFormatException e) {
                    return 0;
                }
        }
    }

    private static double money(String s) {
        if (s == null) return Double.NaN;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
