package com.example.voiceassistant.features.dayplan;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "How much petrol for 120 km": mileage and fuel price remembered, trip cost worked out (pure Java). */
public final class Fuel {
    private Fuel() {}

    public enum Type { SET_MILEAGE, SET_PRICE, COST, FORGET_MILEAGE, FORGET_PRICE }

    public static final class Ask {
        public final Type type;
        /** Mileage in km per litre, price per litre, or trip kilometres; and the optional ones given with a trip. */
        public final double value, mileage, price;

        Ask(Type type, double value, double mileage, double price) {
            this.type = type;
            this.value = value;
            this.mileage = mileage;
            this.price = price;
        }
    }

    private static final String NUM = "(\\d+(?:\\.\\d+)?)";
    private static final Pattern SET_MILEAGE = Pattern.compile("^(?:my )?(?:bike|car|scooter|scooty|vehicle|activa|motorcycle)(?:'s)? (?:mileage|average)(?: is| =)? " + NUM + "(?: km ?(?:per|/|a) ?(?:litre|liter|l))?$"
            + "|^(?:my )?(?:bike|car|scooter|scooty|vehicle|activa|motorcycle) (?:gives|runs|does|gets) " + NUM + " (?:km|kilometres|kilometers)(?: ?(?:per|/|a|on a|for a|to a) ?(?:litre|liter|l))?$");
    private static final Pattern SET_PRICE = Pattern.compile("^(?:set |change |update )?(?:the )?(?:petrol|diesel|fuel) (?:price|rate)(?: is| to| =| at)? " + NUM + "(?: rupees)?(?: (?:a|per) (?:litre|liter))?$"
            + "|^(?:petrol|diesel|fuel) is " + NUM + " (?:rupees )?(?:a|per) (?:litre|liter)$");
    private static final Pattern COST = Pattern.compile("(?:how much (?:petrol|diesel|fuel)(?: (?:will|would|do|should) i (?:need|use|burn|spend|put|fill))?(?: for)?"
            + "|(?:petrol|diesel|fuel) (?:cost|expense|budget)(?: for| of)?|(?:what(?:'s| is) the )?(?:fuel )?cost of|trip cost for|how much will (?:petrol|fuel) cost for|fuel for)"
            + " ?(?:a |the )?" + NUM + " (?:km|kilometres|kilometers|kms)");
    private static final Pattern FORGET_MILEAGE = Pattern.compile("^(?:please )?(?:forget|delete|remove|clear|erase|reset) (?:about )?(?:the |my )?(?:(?:bike|car|scooter|scooty|vehicle|activa|motorcycle)(?:'s)? )?(?:mileage|average)(?: (?:note|setting|number))?$");
    private static final Pattern FORGET_PRICE = Pattern.compile("^(?:please )?(?:forget|delete|remove|clear|erase|reset) (?:about )?(?:the |my )?(?:petrol|diesel|fuel) (?:price|rate)(?: (?:note|setting))?$");
    private static final Pattern WITH_MILEAGE = Pattern.compile("(?:at|with|if (?:it )?(?:gives|runs)|mileage(?: is)?|average(?: is)?) " + NUM + " (?:km ?(?:per|/|a) ?(?:litre|liter|l)|kmpl|km)");
    private static final Pattern WITH_PRICE = Pattern.compile("(?:petrol|diesel|fuel)(?: price| rate)?(?: is| at)? " + NUM + "|" + NUM + " (?:rupees )?(?:a|per) (?:litre|liter)");

    public static Ask parse(String c) {
        if (c == null) return null;
        String s = c.trim();
        if (!(s.contains("petrol") || s.contains("diesel") || s.contains("fuel") || s.contains("mileage") || s.contains("bike") || s.contains("car ")
                || s.contains("scooter") || s.contains("scooty") || s.contains("activa") || s.contains("motorcycle") || s.contains("vehicle"))) return null;
        if (FORGET_MILEAGE.matcher(s).matches()) return new Ask(Type.FORGET_MILEAGE, 0, 0, 0);
        if (FORGET_PRICE.matcher(s).matches()) return new Ask(Type.FORGET_PRICE, 0, 0, 0);
        Matcher m = SET_MILEAGE.matcher(s);
        if (m.find()) return new Ask(Type.SET_MILEAGE, Double.parseDouble(m.group(1) != null ? m.group(1) : m.group(2)), 0, 0);
        m = SET_PRICE.matcher(s);
        if (m.find()) return new Ask(Type.SET_PRICE, Double.parseDouble(m.group(1) != null ? m.group(1) : m.group(2)), 0, 0);
        m = COST.matcher(s);
        if (m.find()) {
            double km = Double.parseDouble(m.group(m.groupCount()));
            double mileage = 0, price = 0;
            String rest = s.substring(m.end());
            Matcher a = WITH_MILEAGE.matcher(rest);
            if (a.find()) mileage = Double.parseDouble(a.group(1));
            Matcher b = WITH_PRICE.matcher(rest);
            if (b.find()) price = Double.parseDouble(b.group(1) != null ? b.group(1) : b.group(2));
            return new Ask(Type.COST, km, mileage, price);
        }
        return null;
    }

    public static Bi cost(double km, double mileage, double price) {
        double litres = km / mileage;
        double money = litres * price;
        return new Bi(Bi.num(km) + " km at " + Bi.num(mileage) + " km a litre needs about " + Bi.num(Math.round(litres * 10) / 10.0) + " litres, which is about "
                + Bi.rupees(Math.round(money), false) + " at " + Bi.rupees(price, false) + " a litre. A return trip is double.",
                Bi.num(km) + " கி.மீ., லிட்டருக்கு " + Bi.num(mileage) + " கி.மீ. என்றால் சுமார் " + Bi.num(Math.round(litres * 10) / 10.0) + " லிட்டர் தேவை; லிட்டர் "
                        + Bi.rupees(price, true) + " என்றால் சுமார் " + Bi.rupees(Math.round(money), true) + ". போய் வர இருமடங்கு.");
    }
}
