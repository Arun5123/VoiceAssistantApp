package com.example.voiceassistant.features.dayplan;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "What did I pay for rice last time": prices the user told Jarvis, kept per item (pure Java; {@link DayStore} saves the text). */
public final class PriceBook {
    private PriceBook() {}

    public static final int MAX = 300;

    public static final class Entry {
        public final String item, unit, shop;
        public final double price;
        public final long day;

        public Entry(String item, double price, String unit, String shop, long day) {
            this.item = item;
            this.price = price;
            this.unit = unit == null ? "" : unit;
            this.shop = shop == null ? "" : shop;
            this.day = day;
        }
    }

    public static final class Save {
        public final String item, unit, shop;
        public final double price;

        Save(String item, double price, String unit, String shop) {
            this.item = item;
            this.price = price;
            this.unit = unit;
            this.shop = shop;
        }
    }

    private static final String UNIT = "(?:per|a|an|for 1|for one|for a|/) ?(kg|kilo|kilos|kilogram|litre|liter|piece|dozen|packet|gram|kg\\.|each|bunch)";
    private static final String WORD = "[a-z][a-z ]{1,24}?";
    private static final String SHOP = "(?: (?:at|from|in) (?:the )?([a-z][a-z ]{1,24}))?$";

    private static final Pattern SAVE1 = Pattern.compile("^(?:note|save|record|log|remember|write down|add) (?:down )?(?:the )?(?:price|rate) of (" + WORD + ") (?:as|is|was|at|to)? ?(?:rs\\.? |rupees |₹)?(\\d+(?:\\.\\d+)?)(?: rupees| rs)?(?: " + UNIT + ")?" + SHOP);
    private static final Pattern SAVE2 = Pattern.compile("^(" + WORD + ") (?:is|was|costs|cost|costing) (?:rs\\.? |rupees |₹)?(\\d+(?:\\.\\d+)?)(?: rupees| rs)? " + UNIT + SHOP);
    private static final Pattern SAVE3 = Pattern.compile("^(?:note|save|record|log) (?:the )?(" + WORD + ") price (?:as|is|was|at)? ?(?:rs\\.? |rupees |₹)?(\\d+(?:\\.\\d+)?)(?: rupees| rs)?(?: " + UNIT + ")?" + SHOP);
    private static final Pattern ASK = Pattern.compile("^(?:what(?:'s| is| was)? (?:did i pay|i paid|the price|the last price|was the price|the rate)|how much (?:did i pay|was|did i buy)|what did it cost)(?: for| of)? (?:the )?(" + WORD + ") (?:last time|the last time|before|earlier|previously|the previous time)$");
    private static final Pattern ASK2 = Pattern.compile("^(?:what(?:'s| is) )?(?:the )?(?:last|previous) price of (" + WORD + ")$|^(?:price history|prices) (?:of|for) (" + WORD + ")$|^what (?:is|was) the price of (" + WORD + ") (?:that )?i (?:noted|saved|recorded)$");

    private static String clean(String item) {
        String s = item.trim().replaceAll("^(?:the|my|a|some|one|1) ", "").replaceAll("\\s+", " ");
        return s.replaceAll(" (?:today|now|here|again|then)$", "");
    }

    private static final Pattern NOT_ITEM = Pattern.compile("^(?:it|that|this|which|what|how|who|where|when|petrol|diesel|fuel|gold|silver|the bill|my bill|bill|salary|rent|emi|time|date|battery|gst|tax|price|rate)$");

    public static Save parseSave(String c) {
        if (c == null) return null;
        String s = c.trim().replace(",", "");
        Matcher m = SAVE1.matcher(s);
        if (m.find()) return save(m.group(1), m.group(2), m.group(3), m.group(4));
        m = SAVE3.matcher(s);
        if (m.find()) return save(m.group(1), m.group(2), m.group(3), m.group(4));
        m = SAVE2.matcher(s);
        if (m.find()) return save(m.group(1), m.group(2), m.group(3), m.group(4));
        return null;
    }

    private static Save save(String item, String price, String unit, String shop) {
        String i = clean(item);
        if (i.isEmpty() || NOT_ITEM.matcher(i).matches() || i.split(" ").length > 3) return null;
        String u = unit == null ? "" : unit.replace(".", "").replaceAll("^kilos?$|^kilogram$", "kg").replace("liter", "litre");
        return new Save(i, Double.parseDouble(price), u, shop == null ? "" : shop.trim());
    }

    /** What {@link #parseForget} returns for "forget all my price notes". */
    public static final String ALL = "*";

    private static final String DEL = "(?:forget|delete|remove|clear|erase|drop|wipe)";
    private static final Pattern FORGET_ITEM1 = Pattern.compile("^(?:please )?" + DEL + " (?:about )?(?:the |my )?(?:price|rate|prices|rates) (?:of|for) (?:the )?(" + WORD + ")(?: price| rate)?$");
    private static final Pattern FORGET_ITEM2 = Pattern.compile("^(?:please )?" + DEL + " (?:about )?(?:the |my )?(" + WORD + ") (?:price|rate)(?: notes?)?$");
    private static final Pattern FORGET_ALL = Pattern.compile("^(?:please )?" + DEL + " (?:all |every |everything in )?(?:of )?(?:the |my )?(?:price notes?|price book|prices|saved prices|price list|price history|price records?|rate notes?)$"
            + "|^(?:please )?" + DEL + " (?:all |every )(?:the |my )?(?:prices|price notes?) (?:i|you) (?:noted|saved|have)$");

    /** "forget the price of rice" / "delete the rice price" -> "rice"; "forget all my price notes" -> {@link #ALL}; else null. */
    public static String parseForget(String c) {
        if (c == null) return null;
        String s = c.trim();
        if (FORGET_ALL.matcher(s).matches()) return ALL;
        Matcher m = FORGET_ITEM1.matcher(s);
        if (!m.matches()) m = FORGET_ITEM2.matcher(s);
        if (!m.matches()) return null;
        String i = clean(m.group(1));
        if (i.isEmpty() || NOT_ITEM.matcher(i).matches() || i.split(" ").length > 3 || i.matches("(?:all|every|my|your)( .*)?")) return null;
        return i;
    }

    /** The notes without the item's entries (a loose match like "basmati rice" for "rice" counts, as in {@link #find}). */
    public static List<Entry> without(List<Entry> all, String item) {
        List<Entry> hit = find(all, item);
        List<Entry> out = new ArrayList<>();
        for (Entry e : all) if (!hit.contains(e)) out.add(e);
        return out;
    }

    /** The item asked about, or null. */
    public static String parseAsk(String c) {
        if (c == null) return null;
        String s = c.trim();
        Matcher m = ASK.matcher(s);
        if (m.find()) return clean(m.group(1));
        m = ASK2.matcher(s);
        if (m.find()) {
            for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return clean(m.group(i));
        }
        return null;
    }

    // ------------------------------------------------------------------ storage text

    public static String encode(List<Entry> es) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : es) {
            sb.append(e.item.replace('\t', ' ')).append('\t').append(e.price).append('\t').append(e.unit).append('\t')
                    .append(e.shop.replace('\t', ' ')).append('\t').append(e.day).append('\n');
        }
        return sb.toString();
    }

    public static List<Entry> decode(String text) {
        List<Entry> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 5) continue;
            try {
                out.add(new Entry(f[0], Double.parseDouble(f[1]), f[2], f[3], Long.parseLong(f[4])));
            } catch (NumberFormatException ignored) {
                // skip a damaged line
            }
        }
        return out;
    }

    public static List<Entry> add(List<Entry> all, Save s, long day) {
        List<Entry> out = new ArrayList<>(all);
        out.add(new Entry(s.item, s.price, s.unit, s.shop, day));
        while (out.size() > MAX) out.remove(0);
        return out;
    }

    private static String key(String item) {
        String k = item.toLowerCase(Locale.ROOT).trim();
        return k.endsWith("s") && k.length() > 3 && !k.endsWith("ss") ? k.substring(0, k.length() - 1) : k;
    }

    /** Entries for the item, newest first. A loose match ("basmati rice" for "rice") counts when no exact one exists. */
    public static List<Entry> find(List<Entry> all, String item) {
        String k = key(item);
        List<Entry> exact = new ArrayList<>(), loose = new ArrayList<>();
        for (int i = all.size() - 1; i >= 0; i--) {
            String e = key(all.get(i).item);
            if (e.equals(k)) exact.add(all.get(i));
            else if (e.contains(k) || k.contains(e)) loose.add(all.get(i));
        }
        return exact.isEmpty() ? loose : exact;
    }

    public static Bi savedReply(Save s, List<Entry> before) {
        String per = s.unit.isEmpty() ? "" : " a " + s.unit;
        String perTa = s.unit.isEmpty() ? "" : " / " + s.unit;
        String shop = s.shop.isEmpty() ? "" : " at " + s.shop;
        String shopTa = s.shop.isEmpty() ? "" : " (" + s.shop + ")";
        List<Entry> prev = find(before, s.item);
        String compEn = "", compTa = "";
        if (!prev.isEmpty() && prev.get(0).unit.equals(s.unit)) {
            double diff = s.price - prev.get(0).price;
            if (Math.abs(diff) >= 0.005) {
                compEn = " That's " + Bi.rupees(Math.abs(diff), false) + (diff > 0 ? " more" : " less") + " than last time.";
                compTa = " கடந்த முறையை விட " + Bi.rupees(Math.abs(diff), true) + (diff > 0 ? " அதிகம்." : " குறைவு.");
            } else {
                compEn = " Same as last time.";
                compTa = " கடந்த முறை போலவே.";
            }
        }
        return new Bi("Noted: " + s.item + " at " + Bi.rupees(s.price, false) + per + shop + "." + compEn,
                "குறித்துக்கொண்டேன்: " + s.item + " " + Bi.rupees(s.price, true) + perTa + shopTa + "." + compTa);
    }

    public static Bi askReply(List<Entry> es, String item, LocalDate today) {
        if (es.isEmpty()) {
            return new Bi("I have no price saved for " + item + ". Say, for example: note the price of " + item + " 60 rupees a kilo at the market.",
                    item + " விலை என்னிடம் இல்லை. இப்படிச் சொல்லுங்கள்: " + item + " விலை 60 ரூபாய் கிலோ என்று குறித்துக்கொள்.");
        }
        Entry e = es.get(0);
        long ago = today.toEpochDay() - e.day;
        String when = ago <= 0 ? "today" : ago == 1 ? "yesterday" : ago < 14 ? ago + " days ago" : LocalDate.ofEpochDay(e.day).getDayOfMonth() + " " + month(LocalDate.ofEpochDay(e.day));
        String whenTa = ago <= 0 ? "இன்று" : ago == 1 ? "நேற்று" : ago < 14 ? ago + " நாள் முன்பு" : LocalDate.ofEpochDay(e.day).getDayOfMonth() + " " + month(LocalDate.ofEpochDay(e.day));
        String per = e.unit.isEmpty() ? "" : " a " + e.unit;
        String perTa = e.unit.isEmpty() ? "" : " / " + e.unit;
        String shop = e.shop.isEmpty() ? "" : " at " + e.shop;
        String shopTa = e.shop.isEmpty() ? "" : " (" + e.shop + ")";
        String en = "The last price I have for " + e.item + " is " + Bi.rupees(e.price, false) + per + shop + ", noted " + when + ".";
        String ta = "கடைசியாக, " + whenTa + ", " + e.item + " " + Bi.rupees(e.price, true) + perTa + shopTa + ".";
        if (es.size() > 1 && es.get(1).unit.equals(e.unit)) {
            Entry p = es.get(1);
            double diff = e.price - p.price;
            String pShop = p.shop.isEmpty() ? "" : " at " + p.shop;
            en += " Before that it was " + Bi.rupees(p.price, false) + pShop + (Math.abs(diff) < 0.005 ? ", no change." : (diff > 0 ? ", so it went up " : ", so it came down ") + Bi.rupees(Math.abs(diff), false) + ".");
            ta += " அதற்கு முன் " + Bi.rupees(p.price, true) + (Math.abs(diff) < 0.005 ? ", மாற்றம் இல்லை." : (diff > 0 ? ", அதனால் " + Bi.rupees(diff, true) + " ஏறியிருக்கிறது." : ", அதனால் " + Bi.rupees(-diff, true) + " குறைந்திருக்கிறது."));
        }
        return new Bi(en, ta);
    }

    private static String month(LocalDate d) {
        return d.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH);
    }
}
