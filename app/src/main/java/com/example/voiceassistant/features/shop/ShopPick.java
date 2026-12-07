package com.example.voiceassistant.features.shop;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads "add number 2 to the cart" and the bare answers to "Say the number": "2", "number two", "the second one", "no. 3".
 * Pure Java. Returns -1 when the sentence names no number.
 */
public final class ShopPick {
    private ShopPick() {}

    private static final String WORDS = "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|1st|2nd|3rd|[4-9]th|1[0-9]th|\\d{1,2}";
    private static final Pattern BARE = Pattern.compile("^(?:(?:the |that )?(?:number|no|num|item|option|row|result|pick|choice|#) ?)?(?:the |that )?(" + WORDS + ")(?: one| number| item)?(?: please)?$");
    private static final Pattern ADD = Pattern.compile("^(?:add|put|place|drop|throw|get|send)(?: (?:the|this|that))? ?(?:number|no|num|item|option|row|result|pick|choice|#)? ?(" + WORDS + ")(?: one| number| item)? ?(?:to|into|in|on)(?: my| the)? (?:cart|basket|bag)(?: please)?$");
    private static final Pattern ADD_LATE = Pattern.compile("^(?:add|put) (?:to|into|in)(?: my| the)? (?:cart|basket|bag)(?: the)? ?(?:number|no|num|item|option|row)? ?(" + WORDS + ")(?: one| number| item)?$");

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replace("’", "'").replaceAll("[^a-z0-9# ]", " ").replaceAll("\\s+", " ").trim();
    }

    static int value(String w) {
        switch (w) {
            case "one": case "first": case "1st": return 1;
            case "two": case "second": case "2nd": return 2;
            case "three": case "third": case "3rd": return 3;
            case "four": case "fourth": return 4;
            case "five": case "fifth": return 5;
            case "six": case "sixth": return 6;
            case "seven": case "seventh": return 7;
            case "eight": case "eighth": return 8;
            case "nine": case "ninth": return 9;
            case "ten": case "tenth": return 10;
            case "eleven": return 11;
            case "twelve": return 12;
            default:
                try {
                    return Integer.parseInt(w.replaceAll("(?:st|nd|rd|th)$", ""));
                } catch (NumberFormatException e) {
                    return -1;
                }
        }
    }

    /** "add number 2 to the cart", "add the second one to my cart", "put 3 in the cart": the number, or -1. */
    public static int addCommand(String sentence) {
        String c = norm(sentence).replaceAll("^(?:hey )?(?:jarvis )?(?:(?:please|can you|could you) )?", "").replaceAll(" please$", "");
        Matcher m = ADD.matcher(c);
        if (m.matches()) return value(m.group(1));
        m = ADD_LATE.matcher(c);
        if (m.matches()) return value(m.group(1));
        return -1;
    }

    /** An answer to "Say the number": "2", "number two", "the second one", or a full add command. */
    public static int answer(String sentence) {
        int a = addCommand(sentence);
        if (a >= 0) return a;
        String c = norm(sentence).replaceAll("^(?:hey )?(?:jarvis )?(?:please |ok |okay |yes |yeah )+", "").replaceAll(" please$", "");
        Matcher m = BARE.matcher(c);
        if (m.matches()) return value(m.group(1));
        return -1;
    }
}
