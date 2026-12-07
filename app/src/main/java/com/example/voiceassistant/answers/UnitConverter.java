package com.example.voiceassistant.answers;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline unit conversion: "5 km in miles", "100 fahrenheit to celsius", "2 kg to pounds". */
public final class UnitConverter {
    private UnitConverter() {}

    private static final class Unit {
        final String dimension;
        final double toBase; // multiply to get the base unit (metre, gram, litre)
        final String name;
        /** "1 kilogram", "1 foot", "1 degree Celsius". */
        final String singular;

        Unit(String dimension, double toBase, String name, String singular) {
            this.dimension = dimension;
            this.toBase = toBase;
            this.name = name;
            this.singular = singular;
        }

        String name(double value) {
            return Math.abs(value) == 1 ? singular : name;
        }
    }

    private static final Map<String, Unit> UNITS = new HashMap<>();

    private static void add(String dimension, double toBase, String name, String... aliases) {
        Unit unit = new Unit(dimension, toBase, name, singular(name));
        for (String alias : aliases) UNITS.put(alias, unit);
    }

    static {
        add("length", 0.001, "millimetres", "mm", "millimeter", "millimeters", "millimetre", "millimetres");
        add("length", 0.01, "centimetres", "cm", "centimeter", "centimeters", "centimetre", "centimetres");
        add("length", 1, "metres", "m", "meter", "meters", "metre", "metres", "மீட்டர்");
        add("length", 1000, "kilometres", "km", "kms", "kilometer", "kilometers", "kilometre", "kilometres", "கிலோமீட்டர்");
        add("length", 0.0254, "inches", "inch", "inches", "in");
        add("length", 0.3048, "feet", "foot", "feet", "ft", "அடி");
        add("length", 0.9144, "yards", "yard", "yards");
        add("length", 1609.344, "miles", "mile", "miles", "மைல்");
        add("mass", 0.001, "milligrams", "mg", "milligram", "milligrams");
        add("mass", 1, "grams", "g", "gram", "grams", "கிராம்");
        add("mass", 1000, "kilograms", "kg", "kgs", "kilo", "kilos", "kilogram", "kilograms", "கிலோ");
        add("mass", 453.59237, "pounds", "lb", "lbs", "pound", "pounds");
        add("mass", 28.349523125, "ounces", "oz", "ounce", "ounces");
        add("mass", 1_000_000, "tonnes", "ton", "tons", "tonne", "tonnes");
        add("volume", 0.001, "millilitres", "ml", "milliliter", "milliliters", "millilitre", "millilitres");
        add("volume", 1, "litres", "l", "liter", "liters", "litre", "litres", "லிட்டர்");
        add("volume", 3.785411784, "gallons", "gallon", "gallons");
        add("temperature", 1, "degrees Celsius", "c", "celsius", "centigrade", "°c");
        add("temperature", 1, "degrees Fahrenheit", "f", "fahrenheit", "°f");
        add("temperature", 1, "kelvin", "k", "kelvin");
    }

    /** "kilometres" -> "kilometre", "feet" -> "foot", "degrees Celsius" -> "degree Celsius". */
    private static String singular(String name) {
        if (name.equals("feet")) return "foot";
        if (name.equals("inches")) return "inch";
        if (name.equals("kelvin")) return name;
        if (name.startsWith("degrees ")) return "degree " + name.substring(8);
        return name.endsWith("s") ? name.substring(0, name.length() - 1) : name;
    }

    /** "5 feet 10 inches in cm": a height, not "10 inches in cm". */
    private static final Pattern FEET_INCHES = Pattern.compile(
            "(\\d+)\\s*(?:feet|foot|ft)\\s+(?:and\\s+)?(\\d+(?:\\.\\d+)?)\\s*(?:inches|inch)?\\s+(?:to|in|into)\\s+([a-z]+)");

    private static final Pattern QUERY = Pattern.compile(
            "(-?\\d+(?:\\.\\d+)?)\\s*(?:degrees?\\s+)?([a-z°\\u0B80-\\u0BFF]+)\\s+(?:to|in|into|=|இல்|ல)\\s+(?:degrees?\\s+)?([a-z°\\u0B80-\\u0BFF]+)");

    /** "how many grams in a kilogram", "how many inches are there in one foot". */
    private static final Pattern HOW_MANY = Pattern.compile(
            "\\bhow many ([a-z]+) (?:are )?(?:there )?in (?:a|an|one|1) ([a-z]+)\\b");
    /** "a mile in km": one of the unit. */
    private static final Pattern ONE_UNIT = Pattern.compile("^(?:what is |what's |whats )?(?:a|an|one) (?=[a-z]+ (?:to|in|into) )");

    /** The spoken conversion, or null when the text isn't a unit conversion. */
    public static String convert(String question) {
        String q = question.toLowerCase(Locale.ROOT).replace(",", "").trim();
        Matcher many = HOW_MANY.matcher(q);
        if (many.find() && UNITS.containsKey(many.group(1)) && UNITS.containsKey(many.group(2))) {
            q = "1 " + many.group(2) + " to " + many.group(1);
        }
        q = ONE_UNIT.matcher(q).replaceFirst("1 ");
        Matcher h = FEET_INCHES.matcher(q);
        if (h.find()) {
            Unit to = UNITS.get(h.group(3));
            if (to != null && to.dimension.equals("length")) {
                double feet = Double.parseDouble(h.group(1));
                double inches = Double.parseDouble(h.group(2));
                double result = (feet * 0.3048 + inches * 0.0254) / to.toBase;
                return Calculator.format(feet) + " " + (feet == 1 ? "foot " : "feet ") + Calculator.format(inches)
                        + (inches == 1 ? " inch" : " inches") + " is " + Calculator.format(round(result)) + " "
                        + to.name(round(result)) + ".";
            }
        }
        Matcher m = QUERY.matcher(q);
        if (!m.find()) return null;
        Unit from = UNITS.get(m.group(2));
        Unit to = UNITS.get(m.group(3));
        if (from == null || to == null || from == to || !from.dimension.equals(to.dimension)) return null;
        double value = Double.parseDouble(m.group(1));
        double result;
        if (from.dimension.equals("temperature")) {
            result = fromCelsius(toCelsius(value, from.name), to.name);
        } else {
            result = value * from.toBase / to.toBase;
        }
        double shown = round(result);
        return Calculator.format(value) + " " + from.name(value) + " is " + Calculator.format(shown) + " " + to.name(shown) + ".";
    }

    private static double round(double v) {
        double magnitude = Math.abs(v);
        double scale = magnitude >= 100 ? 10 : magnitude >= 1 ? 100 : 10000;
        return Math.round(v * scale) / scale;
    }

    private static double toCelsius(double v, String unit) {
        if (unit.contains("Fahrenheit")) return (v - 32) * 5 / 9;
        if (unit.equals("kelvin")) return v - 273.15;
        return v;
    }

    private static double fromCelsius(double c, String unit) {
        if (unit.contains("Fahrenheit")) return c * 9 / 5 + 32;
        if (unit.equals("kelvin")) return c + 273.15;
        return c;
    }
}
