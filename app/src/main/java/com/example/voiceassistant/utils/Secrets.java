package com.example.voiceassistant.utils;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * BUG-33: card and login secrets must never leave the phone or be written down. One pure helper that every
 * path (the speech router, the web answer, translation, the chat log, the learning store, logcat) asks first.
 *
 * A sentence is a secret when it carries the secret itself: a CVV / CVC, PIN, OTP, password or an Aadhaar
 * number WITH its digits (or a long spoken digit run), a full card number (13-19 digits, spaces or dashes allowed),
 * or an expiry date next to a card word. Questions about the thing ("what is CVV", "OTP not received",
 * "PIN code of Chennai", "my pincode is 600001") are not secrets.
 */
public final class Secrets {
    private Secrets() {}

    /** What is shown or stored in place of a secret sentence. */
    public static final String HIDDEN = "[private]";

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    /** 13 to 19 digits, each optionally followed by one space or dash: 4111 1111 1111 1111, 4111-1111-1111-1111. */
    private static final Pattern CARD_NUMBER = Pattern.compile("(?<!\\d)(?:\\d[ -]?){12,18}\\d(?!\\d)");
    /** Aadhaar as it is printed: 1234 5678 9012. */
    private static final Pattern AADHAAR_SHAPE = Pattern.compile("(?<!\\d[ -]?)\\d{4}[ -]\\d{4}[ -]\\d{4}(?![ -]?\\d)");

    /** "one two three": three or more spoken digits in a row (English, Tamil script, Tanglish, Hindi; "double"/"triple" count). */
    private static final String DIGIT_WORD = "(?:zero|oh|one|two|three|four|five|six|seven|eight|nine|double|triple|"
            + "onnu|rendu|moonu|munu|naalu|nalu|anju|aaru|ezhu|ettu|onbadhu|ombadhu|sunnyam|poojyam|ek|teen|paanch|saat|aath|"
            + "பூஜ்ஜியம்|ஜீரோ|ஒன்று|இரண்டு|மூன்று|நான்கு|ஐந்து|ஆறு|ஏழு|எட்டு|ஒன்பது|ஒண்ணு|ரெண்டு|மூணு|நாலு|அஞ்சு|ஒம்பது)";
    private static final Pattern SPOKEN_DIGITS = Pattern.compile("(?<![\\p{L}\\p{M}])(?:" + DIGIT_WORD + "\\s+){2,}" + DIGIT_WORD + "(?![\\p{L}\\p{M}])", FLAGS);
    /** Twelve or more spoken digits: a card number said aloud. */
    private static final Pattern SPOKEN_CARD = Pattern.compile("(?<![\\p{L}\\p{M}])(?:" + DIGIT_WORD + "\\s+){11,}" + DIGIT_WORD + "(?![\\p{L}\\p{M}])", FLAGS);
    /** Tens and teens, for "pin twelve thirty four". */
    private static final String TENS_WORD = "(?:ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred|pathu|இருபது|முப்பது|நாற்பது|ஐம்பது|பத்து)";
    private static final Pattern NUMBER_WORDS = Pattern.compile("(?<![\\p{L}\\p{M}])(?:(?:" + DIGIT_WORD + "|" + TENS_WORD + ")\\s+){1,}(?:" + DIGIT_WORD + "|" + TENS_WORD + ")(?![\\p{L}\\p{M}])", FLAGS);
    /** "6 digit otp", "4-digit pin": a length, not a value. */
    private static final Pattern LENGTH_ONLY = Pattern.compile("\\d+[ -]?(?:digits?|characters?|chars?|letters?|numbers?|times?|attempts?|tries|days?|minutes?|mins?|seconds?)\\b", FLAGS);

    private static final Pattern CVV = Pattern.compile(
            "(?<![\\p{L}\\d])(?:cvv2?|cvc2?|cvn|cid|c v v|c v c|security code|card verification (?:value|code)|card security code|சிவிவி|சிவிசி|சி வி வி|cvv number|சிவிவி நம்பர்)(?![\\p{L}\\d])", FLAGS);
    /** "pin code" / "pincode" / "zip code" is an address, not a secret. */
    private static final Pattern PIN_CODE = Pattern.compile("\\bpin[ -]?codes?\\b", FLAGS);
    private static final Pattern PIN = Pattern.compile(
            "(?<![\\p{L}\\d])(?:pin|mpin|m pin|m-pin|tpin|t pin|t-pin|upi pin|atm pin|login pin|security pin|பின்|பின் நம்பர்)(?![\\p{L}\\d])", FLAGS);
    private static final Pattern OTP = Pattern.compile(
            "(?<![\\p{L}\\d])(?:otp|one[ -]time (?:password|pin|code|passcode)|verification code|auth code|authentication code|sms code|login code|security otp|transaction otp|ஓடிபி|ஓ டி பி|ஓடீபி)(?![\\p{L}\\d])", FLAGS);
    private static final Pattern PASSWORD_WORD = Pattern.compile(
            "(?<![\\p{L}\\d])(?:password|passcode|passphrase|pass word|கடவுச்சொல்|பாஸ்வேர்ட்|பாஸ்வேர்டு)(?![\\p{L}\\d])", FLAGS);
    /** "password is hunter2": the word is followed by what it is. "my password is wrong/not working" is a problem report. */
    private static final Pattern PASSWORD_GIVEN = Pattern.compile(
            "(?:password|passcode|passphrase|pass word|கடவுச்சொல்|பாஸ்வேர்ட்|பாஸ்வேர்டு)\\s*(?:is|was|are|will be|equals|=|:|to|as)\\s+"
                    + "(?!(?:wrong|incorrect|not|n't|expired|weak|strong|too|invalid|correct|required|case|long|short|missing|blank|hidden|saved|forgotten|different|same|safe|secret|private|working|failing|rejected|"
                    + "on|in|at|the|a|an|for|my|your|his|her|their|our|with|from|by|of|there|here|stored|written|printed|visible|set|changed|changing|good|bad|easy|hard|ok|okay|fine|updated|reset|saved)\\b)\\S+"
                    // Tanglish: "password nu abc123 vachuko", "password-a 4455". The English article "a" counts only joined with a
                    // hyphen ("password a week ago" is English), and the value must look like one: a digit or a symbol in it, or
                    // "vachuko" / "set pannu" after it.
                    + "|(?:password|passcode)(?:[ -]?(?:nu|ah|dhaan|than|aana|aa)|-a|-na)\\s+(?!(?:enna|theriyala|marandhuten|marandhuduchu|illa|venum|maathanum|mathanum|sariya|thappu)\\b)"
                    + "(?:\\S*[0-9@#$%^&*!_]\\S*|\\S{3,}\\s+(?:vachuko|vachukko|vechuko|vechukko|set pannu|save pannu|nyabagam vachuko))", FLAGS);
    /** "password abc123": the word followed by something that is clearly a made-up string (letters and digits mixed). */
    private static final Pattern PASSWORD_MIXED = Pattern.compile(
            "(?:password|passcode|passphrase|கடவுச்சொல்|பாஸ்வேர்ட்|பாஸ்வேர்டு)\\s+(?=\\S*\\d)(?=\\S*[a-z])[a-z0-9@#$%^&*!._-]{4,}(?![\\p{L}\\p{M}])", FLAGS);
    /** Seed phrase, private key, API key said with its value ("my seed phrase is apple banana ..."). */
    private static final Pattern KEY_GIVEN = Pattern.compile(
            "(?:seed phrase|recovery phrase|secret recovery phrase|wallet phrase|private key|secret key|api key|access token|auth token|bearer token|client secret|ssh key)\\s*(?:is|are|=|:|was)\\s+"
                    + "(?!(?:a|an|the|used|your|my|not|very|like|what|how|just|only|kept|stored|safe|secret|private|important|always|never|something|long|short|required|needed|different|same|public|shared|saved|wrong|invalid|expired|missing|hidden|for|in|on|to|that|this|used|generated)\\b)\\S+", FLAGS);
    /** Shapes of real tokens, whatever words are around them. */
    private static final Pattern TOKEN_SHAPE = Pattern.compile(
            "\\bsk-[a-z0-9_-]{16,}|\\bakia[0-9a-z]{16}\\b|\\bgh[pousr]_[a-z0-9]{20,}|\\baiza[0-9a-z_-]{30,}|\\bxox[abpr]-[a-z0-9-]{10,}|\\beyj[a-z0-9_-]{8,}\\.[a-z0-9_-]{8,}\\.", FLAGS);
    /** Indian PAN as printed: five letters, four digits, one letter. */
    private static final Pattern PAN_SHAPE = Pattern.compile("(?<![a-z0-9])[a-z]{5}\\d{4}[a-z](?![a-z0-9])", FLAGS);
    /** A PAN or any code spelled out one character at a time: "a b c d e 1 2 3 4 f". */
    private static final Pattern SPELLED_OUT = Pattern.compile("(?<![a-z0-9])(?:[a-z0-9]\\s+){9,}[a-z0-9](?![a-z0-9])", FLAGS);
    private static final Pattern PAN_WORD = Pattern.compile("(?<![\\p{L}\\d])(?:pan|pan card|pan number|permanent account number|பான்)(?![\\p{L}\\d])", FLAGS);
    /**
     * An account number said with its digits: one run of 9 to 18 digits (spaces or dashes inside allowed) right next to an
     * account-number phrase. A bare "account" with a phone number elsewhere in the sentence ("remind me to call 9876543210
     * about the bank account") is not one, and unrelated numbers are never added together.
     */
    /** Says "account number" outright: any 9 to 18 digit run next to it is one, even one shaped like a mobile number. */
    private static final String ACCOUNT_NUMBER_PHRASE = "(?:account (?:number|no\\.?|num)|acc(?:ount)? no\\.?|a/c (?:no\\.?|number)|ac no\\.?|"
            + "அக்கவுண்ட்\\s?(?:நம்பர்|எண்)|கணக்கு எண்|account nambar)";
    /** Names an account only: a run shaped like a mobile number next to it is a phone number. */
    private static final String ACCOUNT_PLAIN_PHRASE = "(?:bank account|savings account|current account|a/c|அக்கவுண்ட்)";
    private static final Pattern[] ACCOUNT_RUNS = {
            accountAfter(ACCOUNT_NUMBER_PHRASE), accountBefore(ACCOUNT_NUMBER_PHRASE), accountAfter(ACCOUNT_PLAIN_PHRASE), accountBefore(ACCOUNT_PLAIN_PHRASE)};

    private static Pattern accountAfter(String phrase) {
        return Pattern.compile("(?<![\\p{L}\\d])" + phrase + "(?![\\p{L}\\d])\\s*(?:is|was|:|-|=|#)?\\s*((?:\\d[ -]?){8,17}\\d)(?![\\d])", FLAGS);
    }

    private static Pattern accountBefore(String phrase) {
        return Pattern.compile("(?<![\\d])((?:\\d[ -]?){8,17}\\d)\\s+(?:is )?(?:my |the |our )?" + phrase + "(?![\\p{L}\\d])", FLAGS);
    }
    private static final Pattern AADHAAR = Pattern.compile(
            "(?<![\\p{L}\\d])(?:aadhaar|aadhar|adhaar|adhar|aadhaar card|uidai|ஆதார்)(?![\\p{L}\\d])", FLAGS);
    private static final Pattern EXPIRY = Pattern.compile(
            "(?<![\\p{L}\\d])(?:expiry|expires|expiring|expiration|expire date|exp date|valid (?:thru|through|till|until|upto|up to))(?![\\p{L}\\d])", FLAGS);
    private static final Pattern CARD_WORD = Pattern.compile(
            "(?<![\\p{L}\\d])(?:card|debit|credit|visa|mastercard|master card|rupay|amex|cvv|கார்டு|அட்டை)(?![\\p{L}\\d])", FLAGS);

    /** Hardware talk: "pin 13 on the arduino" is a pin of a board, not a PIN. */
    private static final Pattern HARDWARE = Pattern.compile(
            "(?<![\\p{L}\\d])(?:arduino|raspberry|esp32|esp8266|gpio|breadboard|microcontroller|pcb|header|pinout|pin ?mode|digitalwrite|analogread|led|sensor|servo|relay|board|circuit)(?![\\p{L}\\d])", FLAGS);

    /** Whether this sentence carries a card or login secret. Null and empty are not secrets. */
    public static boolean isSecret(String text) {
        return scan(text, false);
    }

    /**
     * The same question for text about to leave the phone inside a URL: a 13 to 19 digit run is only a card when its
     * check digit is right (a cache-buster or a timestamp in a URL is not), and everything else is as strict as speech.
     */
    public static boolean isSecretInQuery(String text) {
        return scan(text, true);
    }

    private static boolean scan(String text, boolean luhnForRuns) {
        return scan(text, luhnForRuns, true);
    }

    /**
     * Decision 2 mitigation: a long number said with nothing around it that names a card, Aadhaar, account or code
     * ("track 4111111111111111", "my order is 499273987162"). It is held as a secret (never searched, logged or kept),
     * but Jarvis asks "is that a card or Aadhaar number?" before refusing, since an order, parcel or ticket number can
     * pass the same check digit. False for anything that is a secret for another reason, or names what the number is.
     */
    public static boolean isAmbiguousNumber(String text) {
        if (text == null || !scan(text, false, true) || scan(text, false, false)) return false;
        String s = text.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        return !NAMES_A_SECRET.matcher(s).find();
    }

    /** The digits of every long run in the text, joined by commas: what a "no, it's an order number" answer cleared. */
    public static String longRuns(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        Matcher m = LONG_RUN.matcher(text);
        while (m.find()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(m.group().replaceAll("\\D", ""));
        }
        return sb.toString();
    }

    /** 12 to 19 digits, spaces or dashes inside allowed. */
    private static final Pattern LONG_RUN = Pattern.compile("(?<!\\d)(?:\\d[ -]?){11,18}\\d(?!\\d)");

    /** Words that say what a long number is: with one of these, a card-shaped run is refused straight away. */
    private static final Pattern NAMES_A_SECRET = Pattern.compile(
            "(?<![\\p{L}\\d])(?:card|debit|credit|visa|mastercard|master card|rupay|amex|cvv|cvc|expiry|aadhaar|aadhar|adhaar|adhar|uidai|"
                    + "pan|account|a/c|acc|bank|ifsc|upi|otp|pin|mpin|password|passcode|secret|கார்டு|அட்டை|ஆதார்|அக்கவுண்ட்|கணக்கு|வங்கி|பின்|ஓடிபி)(?![\\p{L}\\d])", FLAGS);

    /** {@code bareRuns}: whether a long digit run with no words around it counts (the strict scan leaves it to the caller). */
    private static boolean scan(String text, boolean luhnForRuns, boolean bareRuns) {
        if (text == null || text.length() < 3) return false;
        String s = text.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        if (TOKEN_SHAPE.matcher(s).find() || PAN_SHAPE.matcher(s).find()) return true;
        if (KEY_GIVEN.matcher(s).find()) return true;
        if (AADHAAR_SHAPE.matcher(s).find()) return true;
        if (bareRuns && (cardRun(s, luhnForRuns) || (!luhnForRuns && bareAadhaar(s)))) return true;
        // Spoken numbers read without punctuation: "four one one one, one one one one" -> spaces.
        String spoken = s.replaceAll("[,.;:]+", " ").replaceAll("\\s{2,}", " ");
        if (SPOKEN_CARD.matcher(spoken).find()) return true;
        // "6 digit otp" has a length, not a value: those digits do not count.
        String stripped = LENGTH_ONLY.matcher(s).replaceAll(" ");
        int digits = 0;
        for (int i = 0; i < stripped.length(); i++) if (Character.isDigit(stripped.charAt(i))) digits++;
        boolean spokenDigits = SPOKEN_DIGITS.matcher(spoken).find();
        boolean spokenNumber = NUMBER_WORDS.matcher(spoken).find();
        // A CVV is three or four digits, a PIN four to six, an OTP four to eight: one or two digits are a pin of a board, a page number.
        boolean carriesDigits = digits >= 3 || spokenDigits || spokenNumber;
        String noPinCode = PIN_CODE.matcher(s).replaceAll(" ");
        if (carriesDigits) {
            if (CVV.matcher(s).find() || OTP.matcher(s).find()) return true;
            if (PIN.matcher(noPinCode).find() && !HARDWARE.matcher(s).find()) return true;
            if (PASSWORD_WORD.matcher(s).find()) return true;
        }
        // A password said with its value: "password is hunter2", "password nu abc123".
        if (PASSWORD_GIVEN.matcher(s).find() || PASSWORD_MIXED.matcher(s).find()) return true;
        // An Aadhaar number given as digits (eight or more; a "which aadhaar" question has none).
        if (digits >= 8 && AADHAAR.matcher(s).find()) return true;
        // PAN said with its letters: "my pan is a b c d e 1 2 3 4 f".
        if (PAN_WORD.matcher(s).find() && SPELLED_OUT.matcher(s).find()) return true;
        // "account number 123456789012": one run of nine or more digits next to an account-number phrase.
        if (accountNumber(s)) return true;
        // "my card expires 08/27", "valid thru 11 28 on the visa".
        return digits > 0 && EXPIRY.matcher(s).find() && CARD_WORD.matcher(s).find();
    }

    private static boolean accountNumber(String s) {
        for (int i = 0; i < ACCOUNT_RUNS.length; i++) {
            Matcher m = ACCOUNT_RUNS[i].matcher(s);
            while (m.find()) {
                String d = m.group(1).replaceAll("\\D", "");
                if (d.length() >= 9 && d.length() <= 18 && (i < 2 || !mobileNumber(d))) return true;
            }
        }
        return false;
    }

    /** A mobile number, not an account: 10 digits starting 6 to 9, or 91 / 0 in front of one. */
    private static boolean mobileNumber(String d) {
        return d.length() == 10 && d.charAt(0) >= '6' || phoneLike(d) || d.length() == 11 && d.startsWith("0") && d.charAt(1) >= '6';
    }

    /** A run of card digits (spaces or dashes inside allowed): 13 to 19 digits, or 12 with a valid check digit. */
    private static boolean cardRun(String s, boolean luhnForRuns) {
        Matcher m = CARD_NUMBER.matcher(s);
        while (m.find()) {
            String digits = m.group().replaceAll("\\D", "");
            if (luhnForRuns) {
                // Inside a URL a long number is a card only when it looks like one: a card prefix and a good check digit.
                if (luhn(digits) && cardPrefix(digits)) return true;
            } else {
                return true;
            }
        }
        if (luhnForRuns) return false;
        // Twelve digits: card-length only when the check digit fits (so a phone number with 91 in front stays a phone number).
        Matcher t = TWELVE.matcher(s);
        while (t.find()) {
            String d = t.group().replaceAll("\\D", "");
            if (luhn(d) && !phoneLike(d)) return true;
        }
        return false;
    }

    /** Visa, Mastercard, Amex, RuPay, Discover, Diners, JCB start like this; a timestamp or an id does not. */
    static boolean cardPrefix(String d) {
        return d.matches("4\\d{12,18}|5[1-5]\\d{14}|2[2-7]\\d{14}|3[47]\\d{13}|3(?:0[0-5]|[68])\\d{11,16}|35\\d{14,17}|6(?:011|5\\d\\d|0\\d\\d|[28]\\d\\d)\\d{10,15}|50\\d{14,17}|81\\d{14,17}|82\\d{14,17}");
    }

    /** 12 digits in one run or grouped (Aadhaar is 12 digits and starts with 2 to 9 with a Verhoeff check digit). */
    private static boolean bareAadhaar(String s) {
        Matcher t = TWELVE.matcher(s);
        while (t.find()) {
            String d = t.group().replaceAll("\\D", "");
            if (d.charAt(0) >= '2' && verhoeff(d) && !phoneLike(d)) return true;
        }
        return false;
    }

    /** Exactly 12 digits, with nothing digit-like next to them. */
    private static final Pattern TWELVE = Pattern.compile("(?<![\\d-])(?:\\d[ -]?){11}\\d(?![\\d]|[ -]\\d)");

    /** "91 98765 43210" and "919876543210": country code and a mobile number. */
    private static boolean phoneLike(String digits) {
        return digits.length() == 12 && digits.startsWith("91") && digits.charAt(2) >= '6';
    }

    /** The Luhn check digit of a card number. */
    static boolean luhn(String digits) {
        int sum = 0;
        boolean dbl = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (d < 0 || d > 9) return false;
            if (dbl) {
                d *= 2;
                if (d > 9) d -= 9;
            }
            sum += d;
            dbl = !dbl;
        }
        return sum % 10 == 0;
    }

    private static final int[][] VD = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9}, {1, 2, 3, 4, 0, 6, 7, 8, 9, 5}, {2, 3, 4, 0, 1, 7, 8, 9, 5, 6}, {3, 4, 0, 1, 2, 8, 9, 5, 6, 7},
            {4, 0, 1, 2, 3, 9, 5, 6, 7, 8}, {5, 9, 8, 7, 6, 0, 4, 3, 2, 1}, {6, 5, 9, 8, 7, 1, 0, 4, 3, 2}, {7, 6, 5, 9, 8, 2, 1, 0, 4, 3},
            {8, 7, 6, 5, 9, 3, 2, 1, 0, 4}, {9, 8, 7, 6, 5, 4, 3, 2, 1, 0}};
    private static final int[][] VP = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9}, {1, 5, 7, 6, 2, 8, 3, 0, 9, 4}, {5, 8, 0, 3, 7, 9, 6, 1, 4, 2}, {8, 9, 1, 6, 0, 4, 3, 5, 2, 7},
            {9, 4, 5, 3, 1, 2, 6, 8, 7, 0}, {4, 2, 8, 6, 5, 7, 3, 9, 0, 1}, {2, 7, 9, 3, 8, 0, 6, 4, 1, 5}, {7, 0, 4, 6, 9, 1, 3, 2, 5, 8}};

    /** The Verhoeff check digit Aadhaar numbers carry. */
    static boolean verhoeff(String digits) {
        int c = 0;
        for (int i = 0; i < digits.length(); i++) {
            int d = digits.charAt(digits.length() - 1 - i) - '0';
            if (d < 0 || d > 9) return false;
            c = VD[c][VP[i % 8][d]];
        }
        return c == 0;
    }

    // ------------------------------------------------------------------ what is private to this phone

    private static final Set<String> PRIVATE_TOKENS = new CopyOnWriteArraySet<>();

    /**
     * Registers a value that must never leave the phone or be logged: the owner's own phone number or email, a vault
     * label ("netflix login"). Phone numbers are kept as their last ten digits. Too-short values are ignored.
     */
    public static void addPrivate(String value) {
        String t = normalisePrivate(value);
        if (t != null) PRIVATE_TOKENS.add(t);
    }

    public static void clearPrivate() {
        PRIVATE_TOKENS.clear();
    }

    private static String normalisePrivate(String value) {
        if (value == null) return null;
        String v = value.trim().toLowerCase(Locale.ROOT);
        String digits = v.replaceAll("\\D", "");
        if (digits.length() >= 10 && digits.length() == v.replaceAll("[\\s+()-]", "").length()) return "#" + digits.substring(digits.length() - 10);
        return v.length() >= 5 ? v : null;
    }

    /** Whether the text contains one of the registered private values. */
    public static boolean containsPrivate(String text) {
        if (text == null || PRIVATE_TOKENS.isEmpty()) return false;
        String t = text.toLowerCase(Locale.ROOT);
        String digits = t.replaceAll("\\D", "");
        for (String p : PRIVATE_TOKENS) {
            if (p.startsWith("#")) {
                if (digits.contains(p.substring(1))) return true;
            } else if (t.contains(p)) {
                return true;
            }
        }
        return false;
    }

    /** The text, or {@link #HIDDEN} when it is a secret: for logs, chat history and anything stored. */
    public static String mask(String text) {
        return isSecret(text) ? HIDDEN : text;
    }

    /** What Jarvis says instead of acting on a secret. */
    public static String refusal(boolean tamil) {
        // Said for an OTP, a PIN, a password or an Aadhaar number as much as for a card: no "card" in it.
        return tamil
                ? "அதை நான் போனிலேயே வைத்துவிட்டேன்: எங்கும் அனுப்பவில்லை, சேமிக்கவும் இல்லை. இப்படிப்பட்ட ரகசிய எண்களைச் சத்தமாகச் சொல்லாதீர்கள்."
                : "I kept that on the phone: I didn't send it anywhere or save it. Please don't say secret numbers like that aloud.";
    }
}
