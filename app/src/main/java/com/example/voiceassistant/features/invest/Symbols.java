package com.example.voiceassistant.features.invest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Spoken company names to NSE symbols, for the shares people ask about most (each symbol was checked
 * against the Yahoo Finance chart on 2026-11-13). Names that aren't here are looked up online by
 * {@link MarketData}. Pure Java.
 */
public final class Symbols {
    private Symbols() {}

    /** Symbol, spoken name, then the ways people say it (lower case). */
    private static final String[][] TABLE = {
            {"^NSEI", "Nifty 50", "nifty", "nifty 50", "nifty fifty", "nifty50", "the nifty"},
            {"^BSESN", "Sensex", "sensex", "bse sensex", "the sensex"},
            {"^NSEBANK", "Bank Nifty", "bank nifty", "nifty bank", "banknifty"},
            {"^CNXIT", "Nifty IT", "nifty it", "it index"},
            {"RELIANCE.NS", "Reliance Industries", "reliance", "reliance industries", "ril"},
            {"TCS.NS", "TCS", "tcs", "tata consultancy", "tata consultancy services"},
            {"INFY.NS", "Infosys", "infosys", "infy"},
            {"HDFCBANK.NS", "HDFC Bank", "hdfc bank", "hdfc"},
            {"ICICIBANK.NS", "ICICI Bank", "icici bank", "icici"},
            {"SBIN.NS", "State Bank of India", "sbi", "state bank", "state bank of india"},
            {"ITC.NS", "ITC", "itc"},
            {"COALINDIA.NS", "Coal India", "coal india"},
            {"HINDUNILVR.NS", "Hindustan Unilever", "hindustan unilever", "hul", "unilever"},
            {"BHARTIARTL.NS", "Bharti Airtel", "airtel", "bharti airtel", "bharti"},
            {"KOTAKBANK.NS", "Kotak Mahindra Bank", "kotak", "kotak bank", "kotak mahindra", "kotak mahindra bank"},
            {"LT.NS", "Larsen and Toubro", "l and t", "l&t", "l t", "lt", "larsen", "larsen and toubro", "larsen toubro"},
            {"AXISBANK.NS", "Axis Bank", "axis bank", "axis"},
            {"BAJFINANCE.NS", "Bajaj Finance", "bajaj finance"},
            {"BAJAJFINSV.NS", "Bajaj Finserv", "bajaj finserv"},
            {"MARUTI.NS", "Maruti Suzuki", "maruti", "maruti suzuki"},
            {"ASIANPAINT.NS", "Asian Paints", "asian paints", "asian paint"},
            {"HCLTECH.NS", "HCL Technologies", "hcl", "hcl tech", "hcl technologies"},
            {"WIPRO.NS", "Wipro", "wipro"},
            {"TECHM.NS", "Tech Mahindra", "tech mahindra"},
            {"SUNPHARMA.NS", "Sun Pharma", "sun pharma", "sun pharmaceutical", "sun pharmaceuticals"},
            {"TITAN.NS", "Titan", "titan", "titan company"},
            {"ULTRACEMCO.NS", "UltraTech Cement", "ultratech", "ultratech cement", "ultra tech cement"},
            {"NESTLEIND.NS", "Nestle India", "nestle", "nestle india"},
            {"POWERGRID.NS", "Power Grid", "power grid", "powergrid"},
            {"NTPC.NS", "NTPC", "ntpc"},
            {"ONGC.NS", "ONGC", "ongc"},
            {"TMPV.NS", "Tata Motors Passenger Vehicles", "tata motors", "tata motors passenger vehicles", "tata motors passenger"},
            {"TMCV.NS", "Tata Motors Commercial Vehicles", "tata motors commercial vehicles", "tata motors commercial"},
            {"TATASTEEL.NS", "Tata Steel", "tata steel"},
            {"JSWSTEEL.NS", "JSW Steel", "jsw steel", "jsw"},
            {"ADANIENT.NS", "Adani Enterprises", "adani", "adani enterprises"},
            {"ADANIPORTS.NS", "Adani Ports", "adani ports"},
            {"ADANIGREEN.NS", "Adani Green", "adani green", "adani green energy"},
            {"ADANIPOWER.NS", "Adani Power", "adani power"},
            {"HINDALCO.NS", "Hindalco", "hindalco"},
            {"GRASIM.NS", "Grasim", "grasim"},
            {"CIPLA.NS", "Cipla", "cipla"},
            {"DRREDDY.NS", "Dr Reddy's", "dr reddy", "dr reddy's", "dr reddys", "doctor reddy", "doctor reddy's"},
            {"DIVISLAB.NS", "Divi's Labs", "divis", "divi's", "divis lab", "divis labs", "divi's labs"},
            {"APOLLOHOSP.NS", "Apollo Hospitals", "apollo hospitals", "apollo hospital", "apollo"},
            {"EICHERMOT.NS", "Eicher Motors", "eicher", "eicher motors", "royal enfield"},
            {"HEROMOTOCO.NS", "Hero MotoCorp", "hero motocorp", "hero moto", "hero honda"},
            {"BAJAJ-AUTO.NS", "Bajaj Auto", "bajaj auto"},
            {"M&M.NS", "Mahindra and Mahindra", "mahindra", "mahindra and mahindra", "m and m", "m&m", "m m"},
            {"BRITANNIA.NS", "Britannia", "britannia"},
            {"TATACONSUM.NS", "Tata Consumer", "tata consumer", "tata consumer products"},
            {"INDUSINDBK.NS", "IndusInd Bank", "indusind", "indusind bank"},
            {"SBILIFE.NS", "SBI Life", "sbi life"},
            {"HDFCLIFE.NS", "HDFC Life", "hdfc life"},
            {"LICI.NS", "LIC", "lic", "lic india", "life insurance corporation"},
            {"BPCL.NS", "BPCL", "bpcl", "bharat petroleum"},
            {"IOC.NS", "Indian Oil", "ioc", "iocl", "indian oil"},
            {"HINDPETRO.NS", "HPCL", "hpcl", "hindustan petroleum"},
            {"GAIL.NS", "GAIL", "gail"},
            {"VEDL.NS", "Vedanta", "vedanta"},
            {"HINDZINC.NS", "Hindustan Zinc", "hindustan zinc"},
            {"PFC.NS", "Power Finance Corporation", "pfc", "power finance", "power finance corporation"},
            {"RECLTD.NS", "REC", "rec limited", "rec ltd", "rural electrification"},
            {"IRCTC.NS", "IRCTC", "irctc"},
            {"IRFC.NS", "IRFC", "irfc"},
            {"BEL.NS", "Bharat Electronics", "bharat electronics"},
            {"HAL.NS", "Hindustan Aeronautics", "hal", "hindustan aeronautics"},
            {"ETERNAL.NS", "Eternal (Zomato)", "zomato", "eternal"},
            {"SWIGGY.NS", "Swiggy", "swiggy"},
            {"PAYTM.NS", "Paytm", "paytm", "one97", "one 97"},
            {"NYKAA.NS", "Nykaa", "nykaa"},
            {"POLICYBZR.NS", "PB Fintech", "policybazaar", "policy bazaar", "pb fintech"},
            {"DMART.NS", "DMart", "dmart", "d mart", "avenue supermarts"},
            {"PIDILITIND.NS", "Pidilite", "pidilite"},
            {"DABUR.NS", "Dabur", "dabur"},
            {"MARICO.NS", "Marico", "marico"},
            {"GODREJCP.NS", "Godrej Consumer", "godrej consumer", "godrej"},
            {"COLPAL.NS", "Colgate", "colgate", "colgate palmolive"},
            {"HAVELLS.NS", "Havells", "havells"},
            {"SIEMENS.NS", "Siemens", "siemens"},
            {"ABB.NS", "ABB India", "abb", "abb india"},
            {"DLF.NS", "DLF", "dlf"},
            {"BANKBARODA.NS", "Bank of Baroda", "bank of baroda"},
            {"PNB.NS", "Punjab National Bank", "pnb", "punjab national bank"},
            {"CANBK.NS", "Canara Bank", "canara bank", "canara"},
            {"UNIONBANK.NS", "Union Bank of India", "union bank", "union bank of india"},
            {"BANKINDIA.NS", "Bank of India", "bank of india"},
            {"INDIANB.NS", "Indian Bank", "indian bank"},
            {"IOB.NS", "Indian Overseas Bank", "iob", "indian overseas bank"},
            {"IDFCFIRSTB.NS", "IDFC First Bank", "idfc", "idfc first", "idfc first bank"},
            {"YESBANK.NS", "Yes Bank", "yes bank"},
            {"FEDERALBNK.NS", "Federal Bank", "federal bank"},
            {"CUB.NS", "City Union Bank", "city union bank"},
            {"KARURVYSYA.NS", "Karur Vysya Bank", "karur vysya", "karur vysya bank", "kvb"},
            {"IDEA.NS", "Vodafone Idea", "vodafone idea", "vodafone"},
            {"TATAPOWER.NS", "Tata Power", "tata power"},
            {"TATAELXSI.NS", "Tata Elxsi", "tata elxsi"},
            {"TATATECH.NS", "Tata Technologies", "tata technologies", "tata tech"},
            {"TRENT.NS", "Trent", "trent"},
            {"JIOFIN.NS", "Jio Financial", "jio financial", "jio finance", "jio financial services"},
            {"SUZLON.NS", "Suzlon", "suzlon", "suzlon energy"},
            {"NHPC.NS", "NHPC", "nhpc"},
            {"SAIL.NS", "SAIL", "steel authority", "steel authority of india"},
            {"NMDC.NS", "NMDC", "nmdc"},
            {"BHEL.NS", "BHEL", "bhel", "bharat heavy electricals"},
            {"ASHOKLEY.NS", "Ashok Leyland", "ashok leyland"},
            {"TVSMOTOR.NS", "TVS Motor", "tvs", "tvs motor", "tvs motors"},
            {"MRF.NS", "MRF", "mrf"},
            {"INDIGO.NS", "IndiGo", "indigo", "interglobe", "interglobe aviation"},
            {"LTM.NS", "LTIMindtree", "ltimindtree", "lti mindtree", "ltm", "mindtree"},
            {"PERSISTENT.NS", "Persistent Systems", "persistent", "persistent systems"},
            {"MPHASIS.NS", "Mphasis", "mphasis"},
            {"ZYDUSLIFE.NS", "Zydus", "zydus", "zydus lifesciences", "cadila"},
            {"LUPIN.NS", "Lupin", "lupin"},
            {"TORNTPHARM.NS", "Torrent Pharma", "torrent pharma", "torrent pharmaceuticals"},
            {"AUROPHARMA.NS", "Aurobindo Pharma", "aurobindo", "aurobindo pharma"},
            {"BIOCON.NS", "Biocon", "biocon"},
            {"MAXHEALTH.NS", "Max Healthcare", "max healthcare", "max health"},
            {"MUTHOOTFIN.NS", "Muthoot Finance", "muthoot", "muthoot finance"},
            {"MANAPPURAM.NS", "Manappuram Finance", "manappuram", "manappuram finance"},
            {"CHOLAFIN.NS", "Cholamandalam Finance", "cholamandalam", "chola", "chola finance", "cholamandalam finance"},
            {"SHRIRAMFIN.NS", "Shriram Finance", "shriram finance", "shriram"},
            {"LICHSGFIN.NS", "LIC Housing Finance", "lic housing", "lic housing finance"},
            {"SBICARD.NS", "SBI Card", "sbi card", "sbi cards"},
            {"HDFCAMC.NS", "HDFC AMC", "hdfc amc", "hdfc asset management"},
            {"OIL.NS", "Oil India", "oil india"},
            {"PETRONET.NS", "Petronet LNG", "petronet", "petronet lng"},
            {"IGL.NS", "Indraprastha Gas", "igl", "indraprastha gas"},
            {"SUNTV.NS", "Sun TV", "sun tv", "sun tv network"},
            {"RAMCOCEM.NS", "Ramco Cements", "ramco", "ramco cement", "ramco cements"},
            {"AMBUJACEM.NS", "Ambuja Cements", "ambuja", "ambuja cement", "ambuja cements"},
            {"ACC.NS", "ACC", "acc", "acc cement"},
            {"SHREECEM.NS", "Shree Cement", "shree cement"},
            {"VBL.NS", "Varun Beverages", "varun beverages", "vbl"},
            {"JSWENERGY.NS", "JSW Energy", "jsw energy"},
            {"NAUKRI.NS", "Info Edge", "naukri", "info edge"},
            {"DIXON.NS", "Dixon Technologies", "dixon", "dixon technologies"},
            {"POLYCAB.NS", "Polycab", "polycab"},
            {"BOSCHLTD.NS", "Bosch", "bosch"},
            {"PAGEIND.NS", "Page Industries", "page industries", "jockey"},
            {"INDUSTOWER.NS", "Indus Towers", "indus towers"},
            {"MOTHERSON.NS", "Motherson", "motherson", "samvardhana motherson"},
            {"NIFTYBEES.NS", "Nifty BeES", "nifty bees", "niftybees"},
            {"GOLDBEES.NS", "Gold BeES", "gold bees", "goldbees"},
    };

    private static final Map<String, Stock> BY_ALIAS = new HashMap<>();
    private static final Map<String, Stock> BY_SYMBOL = new HashMap<>();

    static {
        for (String[] row : TABLE) {
            Stock s = new Stock(row[0], row[1]);
            BY_SYMBOL.put(s.symbol, s);
            BY_ALIAS.put(key(row[1]), s);
            for (int i = 2; i < row.length; i++) BY_ALIAS.put(key(row[i]), s);
        }
    }

    public static final Stock NIFTY = BY_SYMBOL.get("^NSEI");
    public static final Stock SENSEX = BY_SYMBOL.get("^BSESN");
    public static final Stock BANK_NIFTY = BY_SYMBOL.get("^NSEBANK");

    /** "the Infosys Ltd shares" -> "infosys": the words that name the company. */
    public static String key(String spoken) {
        if (spoken == null) return "";
        String s = spoken.toLowerCase(Locale.ROOT).replace("&", " and ").replaceAll("[^a-z0-9' ]", " ").replaceAll("\\s+", " ").trim();
        s = s.replaceAll("^(?:the|my|our) ", "");
        s = s.replaceAll(" (?:limited|ltd|shares?|stocks?|company|india limited|index|scrip)$", "");
        s = s.replaceAll(" (?:shares?|stocks?)$", "");
        // "l and t", "m and m" as said letter by letter.
        return s.replaceAll("\\s+", " ").trim();
    }

    /** The share for an exactly known name, else null. Safe for routing: never guesses. */
    public static Stock known(String spoken) {
        String k = key(spoken);
        return k.isEmpty() ? null : BY_ALIAS.get(k);
    }

    /** The bundled name for a symbol ("TCS.NS" -> "TCS"), or null. */
    public static Stock bySymbol(String symbol) {
        return symbol == null ? null : BY_SYMBOL.get(symbol.toUpperCase(Locale.ROOT));
    }

    /**
     * Like {@link #known}, but forgiving of how names get misheard ("infosis", "relians", "wypro"):
     * one wrong letter in names of 5 or more letters, two in names of 9 or more. Only when exactly one
     * company is that close.
     */
    public static Stock find(String spoken) {
        Stock exact = known(spoken);
        if (exact != null) return exact;
        String k = key(spoken);
        if (k.length() < 5) return null;
        int allowed = k.length() >= 9 ? 2 : 1;
        Stock best = null;
        int bestDistance = allowed + 1;
        boolean tie = false;
        for (Map.Entry<String, Stock> e : BY_ALIAS.entrySet()) {
            String alias = e.getKey();
            if (alias.length() < 5 || Math.abs(alias.length() - k.length()) > allowed) continue;
            int d = distance(k, alias, allowed);
            if (d < bestDistance) {
                bestDistance = d;
                best = e.getValue();
                tie = false;
            } else if (d == bestDistance && best != null && !best.equals(e.getValue())) {
                tie = true;
            }
        }
        return bestDistance <= allowed && !tie ? best : null;
    }

    /** Edit distance, cut off above {@code max}. */
    static int distance(String a, String b, int max) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            int rowMin = cur[0];
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
                rowMin = Math.min(rowMin, cur[j]);
            }
            if (rowMin > max) return max + 1;
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }

    /** All bundled shares (not the indices). */
    public static List<Stock> all() {
        List<Stock> out = new ArrayList<>();
        for (String[] row : TABLE) if (!row[0].startsWith("^")) out.add(BY_SYMBOL.get(row[0]));
        return out;
    }
}
