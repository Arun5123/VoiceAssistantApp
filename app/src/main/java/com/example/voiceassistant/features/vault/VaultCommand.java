package com.example.voiceassistant.features.vault;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses what the user says to the document vault. Pure Java.
 *
 * <ul>
 *   <li>SAVE: "save my Aadhaar", "scan my PAN card", "store my car insurance policy", "save the warranty
 *       card for my fridge", "save my PAN number ABCDE1234F", "my passport number is M1234567"</li>
 *   <li>NUMBER: "what's my PAN number?", "tell me my Aadhaar number", "read the full Aadhaar number"</li>
 *   <li>EXPIRY: "when does my car insurance expire?", "is my laptop still under warranty?",
 *       "when should I renew my passport?"</li>
 *   <li>DETAILS: "what's my health insurance premium?", "who is my car insurer?", "my passport details"</li>
 *   <li>SET_EXPIRY: "my car insurance expires on 14 March 2027"</li>
 *   <li>LIST: "what documents have I saved?", "what's in my vault?"</li>
 *   <li>DELETE: "delete my passport details", "remove my PAN card"</li>
 * </ul>
 */
public final class VaultCommand {
    public enum Action { SAVE, NUMBER, EXPIRY, DETAILS, SET_EXPIRY, LIST, DELETE }

    public enum Detail { ALL, PREMIUM, INSURER, SUM, DOB, NAME, PURCHASE, SERIAL, VEHICLE }

    public final Action action;
    public final DocType type;
    /** "car", "health", "fridge", "samsung"...; null when not said. */
    public final String qualifier;
    /** "read the full number". */
    public final boolean full;
    /** A number the user said when saving by voice (cleaned), or null. */
    public final String number;
    /** The date for SET_EXPIRY. */
    public final LocalDate date;
    public final Detail detail;

    private VaultCommand(Action action, DocType type, String qualifier, boolean full, String number, LocalDate date, Detail detail) {
        this.action = action;
        this.type = type;
        this.qualifier = qualifier;
        this.full = full;
        this.number = number;
        this.date = date;
        this.detail = detail;
    }

    private static final String LEAD = "^(?:(?:hey |ok |okay )?jarvis |please |can you |could you |would you |will you |kindly |now )*";
    private static final Pattern HOW_TO = Pattern.compile(LEAD + "(?:how (?:to|do|does|can|should|much (?:does|is|for))|why|where (?:can|do|should|to)|is it (?:mandatory|necessary|compulsory|safe)"
            + "|what (?:is|are) (?:a|an|the)? ?(?:aadhaa?r|pan|passport|driving|insurance|warranty|rc)\\b|what does)");
    private static final Pattern NOT_OURS = Pattern.compile(
            "\\b(?:apply|applying|application|status|appointment|link|linked|linking|seeding|download|update|correction|lost|stolen"
                    + "|track|tracking|otp|verify|verification|booking|book an?|book my|online|website|fees?|charges|eligib\\w*|claim|claims|cashless"
                    + "|agent|agent's|customer care|helpline|toll free|phone number|mobile number|contact number|whatsapp|email|e-mail"
                    + "|pdf|list|shopping|to ?do|photo of me|selfie|reminder for|remind me to)\\b");
    private static final Pattern SAVE = Pattern.compile(LEAD + "(?:save|store|scan|add|photograph|capture|upload|digitise|digitize|keep a copy of|take (?:a )?(?:photo|picture|pic|snap|scan) of|click (?:a )?(?:photo|picture|pic) of|snap)\\b");
    private static final Pattern SAVE_SPOKEN = Pattern.compile(LEAD + "(?:remember|note|note down|keep|save|store|add)\\b|^(?:my|our) ");
    private static final Pattern DELETE = Pattern.compile(LEAD + "(?:delete|remove|erase|forget|clear|wipe|discard)\\b");
    private static final Pattern LIST = Pattern.compile(
            "\\b(?:what|which) (?:documents?|docs|ids?|id cards|cards|papers)(?: do you have| have i (?:saved|stored|given you|scanned|kept|added)| are (?:saved|stored|there)| did i (?:save|store|scan)| (?:you have|have you) (?:saved|stored|got|kept)| you have)\\b"
                    + "|\\b(?:list|show|tell me|read out|name) (?:all )?(?:of )?(?:my )?(?:saved |stored )?(?:documents?|docs|id cards|ids)\\b"
                    + "|\\b(?:what's|whats|what is) (?:there )?in (?:my|the) (?:document |doc )?vault\\b|\\b(?:open|show) (?:my|the) (?:document |doc )?vault\\b"
                    + "|\\bmy (?:saved|stored) documents\\b");
    private static final Pattern QUESTION = Pattern.compile(LEAD + "(?:when|what|what's|whats|which|who|who's|whose|is|does|did|has|have|how long|how many|till when|until when|by when"
            + "|tell me|read|say|give me|show me|show|check|do you know|do i have|can you tell me|remind me what|i need|i want)\\b");
    private static final Pattern EXPIRY_WORDS = Pattern.compile(
            "\\b(?:expir\\w*|renew\\w*|valid|validity|lapse\\w*|run(?:s|ning)? out|end|ends|ending|over|under warranty|still covered|covered|last till|due for renewal)\\b");
    private static final Pattern SET_EXPIRY = Pattern.compile("\\b(?:expires?|expiring|expiry(?: date)? is|renewal(?: date)? is|renews|is due for renewal|valid (?:till|until|up ?to))\\b");
    private static final Pattern POSSESSIVE = Pattern.compile("\\b(?:my|our|mine|the saved|saved|i saved)\\b");
    private static final Pattern FULL = Pattern.compile("\\b(?:full|whole|complete|entire|unmask\\w*|all (?:the )?(?:12 |twelve )?digits)\\b");
    private static final Pattern NUMBER_WORDS = Pattern.compile("\\b(?:number|no|num|id|code)\\b");
    private static final Pattern NUMBER_TAIL = Pattern.compile("\\b(?:number|no|card|id|details|is|as|it's|its|to|:)\\b|[:=]");

    private static final Pattern KIND = Pattern.compile("\\b(car|four wheeler|bike|two wheeler|scooter|scooty|motorcycle|health|medical|mediclaim|family|life|term|lic|travel|home|house)\\b");

    /** The command, or null when it isn't for the vault. */
    public static VaultCommand parse(String command, LocalDate today) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim();
        if (c.isEmpty() || HOW_TO.matcher(c).find() || NOT_OURS.matcher(c).find()) {
            // "what documents have I saved" mentions no doc; the list exclusions only matter for docs.
            if (LIST.matcher(c).find() && !HOW_TO.matcher(c).find()) return new VaultCommand(Action.LIST, null, null, false, null, null, null);
            return null;
        }
        if (LIST.matcher(c).find()) return new VaultCommand(Action.LIST, null, null, false, null, null, null);
        DocType type = DocType.fromCommand(c);
        if (type == null) return null;
        String qualifier = qualifier(c, type);
        boolean full = FULL.matcher(c).find();
        boolean possessive = POSSESSIVE.matcher(c).find();

        if (DELETE.matcher(c).find()) {
            return possessive || c.matches(".*\\b(?:the|that)\\b.*") ? new VaultCommand(Action.DELETE, type, qualifier, false, null, null, null) : null;
        }
        String spokenNumber = spokenNumber(c, type);
        boolean question = QUESTION.matcher(c).find();
        if (spokenNumber != null && !question && SAVE_SPOKEN.matcher(c).find()) {
            return new VaultCommand(Action.SAVE, type, qualifier, false, spokenNumber, null, null);
        }
        if (SAVE.matcher(c).find()) {
            return new VaultCommand(Action.SAVE, type, qualifier, false, spokenNumber, null, null);
        }
        if (!question && SET_EXPIRY.matcher(c).find()) {
            LocalDate d = DocDates.spoken(c, today);
            if (d != null && possessive) return new VaultCommand(Action.SET_EXPIRY, type, qualifier, false, null, d, null);
        }
        if (!question || !possessive) return null;
        // "when is my insurance premium due" is the bill-due feature's (bank/biller SMS).
        if (c.matches(".*\\bdue\\b.*") && !EXPIRY_WORDS.matcher(c).find()) return null;
        Detail detail = detail(c, type);
        boolean asksNumber = NUMBER_WORDS.matcher(c).find() || full;
        if (detail == Detail.SERIAL) return new VaultCommand(Action.DETAILS, type, qualifier, full, null, null, detail);
        if (asksNumber && detail != Detail.PREMIUM && detail != Detail.SUM && !EXPIRY_WORDS.matcher(c).find()) {
            return new VaultCommand(Action.NUMBER, type, qualifier, full, null, null, null);
        }
        if (EXPIRY_WORDS.matcher(c).find() || (type == DocType.WARRANTY && detail == null)) {
            return new VaultCommand(Action.EXPIRY, type, qualifier, full, null, null, null);
        }
        if (detail != null) return new VaultCommand(Action.DETAILS, type, qualifier, full, null, null, detail);
        if (type == DocType.INSURANCE || type == DocType.VEHICLE_RC) {
            return new VaultCommand(Action.DETAILS, type, qualifier, full, null, null, Detail.ALL);
        }
        return new VaultCommand(Action.NUMBER, type, qualifier, full, null, null, null);
    }

    static Detail detail(String c, DocType type) {
        if (c.matches(".*\\bpremium\\b.*")) return Detail.PREMIUM;
        if (c.matches(".*\\b(?:insurer|insurance company|which company|who (?:is|are) (?:my|the)|who insures|provider)\\b.*")) return Detail.INSURER;
        if (c.matches(".*\\b(?:sum insured|sum assured|cover amount|coverage|how much cover|idv)\\b.*")) return Detail.SUM;
        if (c.matches(".*\\b(?:date of birth|dob|birthday)\\b.*")) return Detail.DOB;
        if (c.matches(".*\\b(?:when did i buy|purchase date|bought|date of purchase|when did i purchase)\\b.*")) return Detail.PURCHASE;
        if (c.matches(".*\\b(?:serial number|serial no|imei)\\b.*")) return Detail.SERIAL;
        if (c.matches(".*\\b(?:name on|whose name)\\b.*")) return Detail.NAME;
        if (c.matches(".*\\b(?:vehicle number|car number|bike number|registration number)\\b.*") && type == DocType.INSURANCE) return Detail.VEHICLE;
        if (c.matches(".*\\b(?:details|detail|everything|all about|info|information|summary|show me)\\b.*")) return Detail.ALL;
        return null;
    }

    /** "car" / "health" / "fridge" / "samsung"; null when the user didn't narrow it down. */
    static String qualifier(String c, DocType type) {
        if (type == DocType.INSURANCE || type == DocType.VEHICLE_RC) {
            Matcher k = KIND.matcher(c);
            if (k.find()) {
                String w = k.group(1);
                switch (w) {
                    case "four wheeler": return "car";
                    case "two wheeler": case "scooter": case "scooty": case "motorcycle": return "bike";
                    case "medical": case "mediclaim": case "family": return "health";
                    case "term": case "lic": return "life";
                    case "house": return "home";
                    default: return w;
                }
            }
            return null;
        }
        if (type == DocType.WARRANTY) {
            String p = Items.product(c);
            if (p != null) return p;
            return Items.brand(c) == null ? null : Items.brand(c).toLowerCase(Locale.ROOT);
        }
        return null;
    }

    /** A number said with the command ("save my PAN number abcde1234f"), cleaned and checked; null if none. */
    static String spokenNumber(String c, DocType type) {
        Matcher m = NUMBER_TAIL.matcher(c);
        int from = -1;
        while (m.find()) from = m.end();
        if (from < 0) return null;
        String tail = c.substring(from).replaceAll("\\b(?:please|thanks|thank you|jarvis)\\b", "").trim();
        if (tail.isEmpty()) return null;
        switch (type) {
            case AADHAAR: {
                String digits = tail.replaceAll("[^0-9]", "");
                if (digits.length() == 12 && tail.replaceAll("[0-9\\s\\-]", "").isEmpty() && digits.charAt(0) > '1') return digits;
                return null;
            }
            case PAN: return PanExtractor.clean(tail);
            case DRIVING_LICENCE: return LicenceExtractor.clean(tail);
            case PASSPORT: return PassportExtractor.clean(tail);
            case VEHICLE_RC: return RcExtractor.clean(tail);
            case INSURANCE: {
                String v = tail.toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
                return v.matches("[A-Z0-9/\\-]{6,36}") && OcrFix.digitCount(v) >= 4 ? v : null;
            }
            default: return null;
        }
    }
}
