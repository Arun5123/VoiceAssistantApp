package com.example.voiceassistant.features.easy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What an easy-mode sentence asks (pure Java; input is the normalized English command, Tamil speech is already
 * translated). Null when it is not ours. Every pattern is anchored so everyday commands ("read the screen",
 * "what's my PAN number", "how do I send a message") stay with their old owners.
 */
public final class EasyIntent {
    public enum Type {
        EXPLAIN_SMS, EXPLAIN_SCREEN, CAMERA, CHECK_LINK, SCAM_DESCRIBE, SCAM_SHARE_ASK,
        SIMPLE_ON, SIMPLE_OFF, GUIDE,
        SUM_CHANGE, SUM_WAGE, SUM_LOAN, SUM_NOTES, SUM_WEIGHT,
        GOVT, TIME, DATE, BATTERY, WHO_SENT, HOME
    }

    public final Type type;
    public final PaperExplainer.Hint hint;
    public final Guides.Topic guide;
    public final GovtGuide.Topic govt;
    public final double[] nums;
    /** EXPLAIN_SMS: the person asked "is it real / a scam" rather than "what does it mean". */
    public final boolean scamFocus;
    /** TIME/DATE/BATTERY: asked in explicit simple words (answer even when simple mode is off). */
    public final boolean explicit;
    public final String text;
    public final Map<Integer, Integer> notes;

    private EasyIntent(Type type, PaperExplainer.Hint hint, Guides.Topic guide, GovtGuide.Topic govt, double[] nums, boolean scamFocus,
                       boolean explicit, String text, Map<Integer, Integer> notes) {
        this.type = type;
        this.hint = hint;
        this.guide = guide;
        this.govt = govt;
        this.nums = nums == null ? new double[0] : nums;
        this.scamFocus = scamFocus;
        this.explicit = explicit;
        this.text = text == null ? "" : text;
        this.notes = notes;
    }

    private static EasyIntent of(Type t) {
        return new EasyIntent(t, null, null, null, null, false, false, "", null);
    }

    private static Pattern p(String re) {
        return Pattern.compile(re);
    }

    private static final String POLITE = "^(?:(?:hey )?jarvis )?(?:(?:please|kindly|can you|could you|will you|would you) )*";

    private static final String PAPER = "(letter|bill|paper|notice|form|receipt|document|slip|prescription|certificate|card|medicine|medicine strip|medicines|tablet|tablets|tablet strip|strip|"
            + "bus board|bus|board|price tag|tag|note|currency note|rupee note|money|electricity bill|water bill|gas bill|phone bill|bank passbook|passbook|label|pamphlet)";

    private static final Pattern EXPLAIN_SMS_STRICT = p(POLITE + "(?:explain (?:this|that|the last|my last|my latest|the latest|the new|my new) (?:message|sms|text message|msg)(?: from [a-z ]+)?(?: to me)?"
            + "|what does (?:this|that|the last|my last|my latest|the latest|the new|my new) (?:message|sms|text message|msg)(?: from [a-z ]+)? mean"
            + "|what is (?:this|that|the last|my last|my latest|the new|my new) (?:message|sms|text message|msg) about"
            + "|what is (?:the )?(?:message|sms) (?:i got|i received) about)$");
    private static final Pattern SCAM_FOCUS = p(POLITE + "(?:is|are) (?:this|that|the last|my last|my latest|the latest|the new|my new) (?:message|sms|text|msg|text message)(?: from [a-z ]+)? (?:real|genuine|fake|a scam|a cheat|a fraud|safe|true|okay|ok|correct|a cheating message|a fraud message|a fake message)$"
            + "|" + POLITE + "(?:is|are) (?:this|that|it) (?:a )?(?:scam|cheat|cheating|fraud|fake)(?: message| sms| text)?$"
            + "|" + POLITE + "check (?:this|that|the last|my last|my latest|the latest|my new|the new) (?:message|sms|text|msg|text message) for (?:a )?(?:scam|scams|cheat|cheating|fraud)$"
            + "|" + POLITE + "(?:scam|fraud|cheat) check(?: this message| my last message| the last message)?$");
    private static final Pattern EXPLAIN_SCREEN = p(POLITE + "(?:explain|tell me about) (?:this|the|my) (?:screen|page|app screen)(?: to me)?$"
            + "|" + POLITE + "what does (?:this|the) (?:screen|page) (?:mean|say)$");
    private static final Pattern CAMERA = p(POLITE + "(?:(?:read and )?explain|read and tell me about|tell me (?:what|about)|what does|what is written on|help me understand|help me with) (?:this|that|the|my) " + PAPER
            + "(?: to me| mean| means| say| says| is| for| about)*$");
    private static final Pattern VISION_SAY = p("^(?:(?:please|can you) )*what does (?:this|that|the|my) (?:notice|card|label|board|bus board|price tag|tag|bus|note|money|currency note|rupee note) say$");
    private static final Pattern CAMERA_ASK = p(POLITE + "(?:what|which) (?:medicine|tablet|note|bus|route|currency|paper|letter) is (?:this|that)$"
            + "|" + POLITE + "(?:how much|what) (?:is|note is) this (?:note|money)$|" + POLITE + "what is this (?:medicine|tablet|note|paper|letter|bill|strip)$"
            + "|" + POLITE + "(?:which|what) note is this$");
    private static final Pattern CAMERA_READ_SIMPLE = p(POLITE + "read (?:out )?(?:this|the|that|my) (?:letter|bill|paper|notice|form|receipt|document|slip|prescription|medicine|tablet strip|medicine strip|bus board|price tag)(?: to me| for me| aloud)?$");
    private static final Pattern LINK_CHECK = p(POLITE + "(?:is|are) (?:this|that|the|it|my|a) (?:link|url|website|web site|site)(?: .{0,60})? (?:safe|real|genuine|fake|a scam|a cheat|a fraud|ok|okay|correct|trusted|true|good)$"
            + "|" + POLITE + "(?:check|verify|scan) (?:this|that|the|my|a) (?:link|url|website|web site|site)(?: .{0,60})?$"
            + "|" + POLITE + "is (?:it )?(?:safe|ok|okay) to (?:open|click|press|tap) (?:this|that|the) (?:link|url)$");
    private static final Pattern DESCRIBE_SUBJECT = p("^(?:someone|somebody|some one|a man|a woman|a person|a stranger|a caller|the caller|a bank (?:officer|person|manager)|an? unknown (?:person|number|caller)|someone from|they|he|she|"
            + "i (?:got|received|have got|just got|am getting|have received)|i've (?:got|received)|there (?:is|was)|my phone (?:got|has)|they sent me|someone sent me|someone is|a call came|a message came|a link came|one (?:man|person|woman))\\b.*");
    private static final Pattern SHARE_ASK = p(POLITE + "(?:is it (?:safe|okay|ok|fine|right|alright) to|should i|can i|do i have to|must i|do i need to|shall i) (?:share|give|tell|send|say|read out)\\b.*\\b(?:otp|pin|cvv|password|card number|card details|aadhaar number|upi pin)\\b.*");

    private static final Pattern SIMPLE_ON = p(POLITE + "(?:(?:speak|talk|answer|reply|tell me|say) (?:to me )?(?:simply|in simple (?:words|language|tamil|english|way)|in easy (?:words|language)|in an easy way)(?: from now on)?"
            + "|(?:turn on|start|switch on|enable|use|put on|go to|begin) (?:the )?(?:simple|easy) (?:mode|words|language|talk)(?: on)?"
            + "|(?:simple|easy) (?:mode|talk)(?: on)?|use simple words|speak in simple words)$");
    private static final Pattern SIMPLE_OFF = p(POLITE + "(?:(?:speak|talk|answer|reply) in (?:normal|regular|usual) (?:words|language|way)|(?:stop|quit) (?:speaking|talking|answering) (?:simply|in simple words)|(?:turn off|stop|switch off|disable|exit|leave|end|cancel) (?:the )?(?:simple|easy) (?:mode|words|language|talk)"
            + "|(?:simple|easy) (?:mode|talk) off|(?:go back to|switch to) normal (?:mode|words|talk))$");

    private static final Pattern HOW = p(POLITE + "(?:how (?:do|can|should|to) (?:i|we)|how to|show me how to|teach me (?:how )?to|guide me (?:to|through|in)|help me (?:to )?|i want to learn (?:how )?to|walk me through|step by step (?:help )?(?:for|to)?|explain step by step how to)\\b.*");

    private static final Pattern WHO_SENT = p(POLITE + "who (?:just )?(?:sent|messaged|texted) (?:me )?(?:the |this |that |a )?(?:last |latest |new |recent )?(?:message|sms|text|msg)(?: to me| just now)?$"
            + "|" + POLITE + "who (?:just )?(?:messaged|texted) me(?: last| just now)?$");
    private static final Pattern HOME = p(POLITE + "(?:(?:open|show|go to|start|switch to|bring up|take me to) (?:me )?(?:the |my )?(?:simple|easy|big button|big buttons|big icon|big icons) (?:home|home screen|screen|buttons|menu|mode screen|page)"
            + "|show (?:me )?(?:the )?big buttons|(?:big buttons|simple home|easy home))$");
    private static final Pattern TIME_Q = p(POLITE + "(?:what(?:'s| is) the time(?: now)?|what time is it(?: now)?|tell me the time|time please|what is the time now)(?: now| please)?(?: (?:in|with) simple words| simply| in easy words)?$");
    private static final Pattern DATE_Q = p(POLITE + "(?:what(?:'s| is) (?:the )?date(?: today| now)?|what day is (?:it|today)(?: today)?|today's date|what is today|what(?:'s| is) today's date|which day is today)(?: please)?(?: (?:in|with) simple words| simply| in easy words)?$");
    private static final Pattern BATTERY_Q = p(POLITE + "(?:how much battery(?: (?:is )?(?:left|do i have))?|battery (?:level|percentage|status|left)|how is my battery|what(?:'s| is) (?:the |my )?battery(?: level)?|is my phone charged|how much charge(?: is left)?)(?: please)?(?: (?:in|with) simple words| simply| in easy words)?$");
    private static final Pattern EXPLICIT_SIMPLE = p("\\b(?:simple words|simply|easy words)$");

    private static final Pattern GOVT_CUE = p("\\b(?:how (?:do|can|to|should)|where (?:do|can|to)|what is|what are|what(?:'s)|tell me about|tell me|explain|apply|applying|documents?|papers?|helpline|help line|number|numbers|scheme|schemes|correction|update|link|renew|eligible|who gets|who can get|get a|get my|make a|make my)\\b");

    private static final Pattern WAGE_WORD = p("\\b(?:wage|wages|earn|earned|earning|work|worked|working|salary|labour|labor|coolie|income|paid|pay)\\b|\\brs\\.? ?[0-9]+ (?:a|per) day\\b|\\brupees? (?:a|per|each|every) day\\b");

    /** Numbers in a sentence with lakh/thousand/k multipliers. */
    static List<Double> numbers(String t) {
        List<Double> out = new ArrayList<>();
        Matcher m = Pattern.compile("(?<![\\w.])([0-9]+(?:\\.[0-9]+)?)\\s*(lakhs?|thousand|crore|k)?\\b").matcher(t);
        while (m.find()) {
            double v = Double.parseDouble(m.group(1));
            String u = m.group(2);
            if (u != null) v *= u.startsWith("lakh") ? 100_000 : u.equals("crore") ? 10_000_000 : 1000;
            out.add(v);
        }
        return out;
    }

    private static double first(Pattern pat, String t) {
        Matcher m = pat.matcher(t);
        return m.find() ? Double.parseDouble(m.group(1)) : -1;
    }

    public static EasyIntent parse(String command) {
        if (command == null) return null;
        String t = command.trim().toLowerCase();
        if (t.isEmpty() || t.length() > 400) return null;
        boolean simple = EasyStore.isSimple();

        if (SIMPLE_OFF.matcher(t).find()) return of(Type.SIMPLE_OFF);
        if (SIMPLE_ON.matcher(t).find()) return of(Type.SIMPLE_ON);
        if (HOME.matcher(t).find()) return of(Type.HOME);

        // The user's own saved documents ("read the full number on my Aadhaar") belong to the vault.
        if (p("\\b(?:number|digits)\\b.*\\bmy (?:aadhaar|aadhar|pan|passport|licen[cs]e)\\b").matcher(t).find()) return null;

        // ---- scam guard
        if (SCAM_FOCUS.matcher(t).find()) return new EasyIntent(Type.EXPLAIN_SMS, null, null, null, null, true, false, "", null);
        if (LINK_CHECK.matcher(t).find()) return new EasyIntent(Type.CHECK_LINK, null, null, null, null, true, false, ScamGuard.firstLink(t), null);
        if (SHARE_ASK.matcher(t).find()) return of(Type.SCAM_SHARE_ASK);
        if (DESCRIBE_SUBJECT.matcher(t).find()) {
            ScamGuard.Verdict v = ScamGuard.assess(t);
            if (v.level != ScamGuard.Level.SAFE && !v.genuineOtp && !v.genuineTransaction) {
                return new EasyIntent(Type.SCAM_DESCRIBE, null, null, null, null, true, false, t, null);
            }
        }

        // ---- explain
        if (EXPLAIN_SMS_STRICT.matcher(t).find()) return new EasyIntent(Type.EXPLAIN_SMS, null, null, null, null, false, false, "", null);
        if (EXPLAIN_SCREEN.matcher(t).find()) return of(Type.EXPLAIN_SCREEN);
        Matcher cm = CAMERA.matcher(t);
        // "what does this notice/card/label/board say" is the camera reader's (vision), not ours.
        if (cm.find() && !VISION_SAY.matcher(t).find()) return camera(cm.group(1));
        if (CAMERA_ASK.matcher(t).find()) return camera(t);
        if (simple && CAMERA_READ_SIMPLE.matcher(t).find()) return camera(t);

        // ---- guided help
        if (HOW.matcher(t).find()) {
            Guides.Topic g = Guides.topicOf(t);
            if (g != null) return new EasyIntent(Type.GUIDE, null, g, null, null, false, false, "", null);
        }

        // ---- government papers and schemes
        GovtGuide.Topic gt = GovtGuide.topicOf(t);
        if (gt != null && !p("\\bmy (?:aadhaar|aadhar|pan)\\b.*\\b(?:number|card|details)\\b").matcher(t).find()
                && !p("^what(?:'s| is) my\\b").matcher(t).find()
                && (GOVT_CUE.matcher(t).find() || gt == GovtGuide.Topic.HELPLINES || gt == GovtGuide.Topic.CYBER)
                && !p("\\b(?:remind|set|alarm|call|dial|message|text|play|open|navigate)\\b").matcher(t).find()) {
            return new EasyIntent(Type.GOVT, null, null, gt, null, false, false, "", null);
        }

        // ---- sums
        EasyIntent sum = sums(t);
        if (sum != null) return sum;

        // ---- safety net
        if (WHO_SENT.matcher(t).find()) return of(Type.WHO_SENT);
        boolean explicit = EXPLICIT_SIMPLE.matcher(t).find();
        if (simple || explicit) {
            if (TIME_Q.matcher(t).find()) return new EasyIntent(Type.TIME, null, null, null, null, false, explicit, "", null);
            if (DATE_Q.matcher(t).find()) return new EasyIntent(Type.DATE, null, null, null, null, false, explicit, "", null);
            if (BATTERY_Q.matcher(t).find()) return new EasyIntent(Type.BATTERY, null, null, null, null, false, explicit, "", null);
        }
        return null;
    }

    private static EasyIntent camera(String what) {
        PaperExplainer.Hint h = PaperExplainer.Hint.ANY;
        if (p("medicine|tablet|strip|prescription").matcher(what).find()) h = PaperExplainer.Hint.MEDICINE;
        else if (p("\\bnote\\b|currency|money").matcher(what).find()) h = PaperExplainer.Hint.NOTE;
        else if (p("\\bbus\\b|\\broute\\b|bus board").matcher(what).find()) h = PaperExplainer.Hint.BUS;
        else if (p("price tag|\\btag\\b").matcher(what).find()) h = PaperExplainer.Hint.PRICE;
        return new EasyIntent(Type.CAMERA, h, null, null, null, false, false, "", null);
    }

    private static EasyIntent sums(String t) {
        List<Double> n = numbers(t);
        if (n.size() < 1) return null;

        // counting notes
        if (p("\\bnotes?\\b|\\bcount\\b").matcher(t).find() && p("\\b(?:count|total|how much|add up|i have|altogether|sum)\\b").matcher(t).find()) {
            Map<Integer, Integer> notes = Sums.notes(t);
            if (!notes.isEmpty()) return new EasyIntent(Type.SUM_NOTES, null, null, null, null, false, false, "", notes);
        }

        // money lender interest
        if (n.size() >= 2 && p("\\b(?:interest|vaddi|meter vaddi|moneylender|money lender|lender)\\b").matcher(t).find()
                && p("\\b(?:per month|a month|every month|monthly|each month|per hundred|for every hundred|per 100|a hundred)\\b").matcher(t).find()) {
            double rate = first(p("([0-9]+(?:\\.[0-9]+)?)\\s*(?:percent|%)"), t);
            if (rate < 0) rate = first(p("([0-9]+(?:\\.[0-9]+)?)\\s*rupees? (?:interest|per hundred|for every hundred|per 100|a hundred|vaddi)"), t);
            if (rate < 0) rate = first(p("(?:interest|vaddi) (?:of |is |at )?(?:rs\\.? ?)?([0-9]+(?:\\.[0-9]+)?)\\b"), t);
            double months = first(p("([0-9]+(?:\\.[0-9]+)?)\\s*months?"), t);
            double years = first(p("([0-9]+(?:\\.[0-9]+)?)\\s*years?"), t);
            if (months < 0) months = years >= 0 ? years * 12 : p("\\b(?:a|one|1) year\\b").matcher(t).find() ? 12 : 1;
            double principal = -1;
            for (double v : n) {
                if (v == rate || v == months || (years >= 0 && v == years)) continue;
                principal = Math.max(principal, v);
            }
            if (rate > 0 && principal > 0) return new EasyIntent(Type.SUM_LOAN, null, null, null, new double[]{principal, rate, months}, false, false, "", null);
        }

        // daily wage
        if (p("\\b(?:a|per|each|every) day\\b|\\bdaily\\b|\\bdays\\b").matcher(t).find() && WAGE_WORD.matcher(t).find()) {
            double days = first(p("([0-9]+(?:\\.[0-9]+)?)\\s*days?\\b"), t);
            double rate = first(p("(?:rs\\.? ?)?([0-9]+(?:\\.[0-9]+)?)\\s*(?:rupees? )?(?:a|per|each|every) day"), t);
            if (rate < 0) rate = first(p("(?:daily )?wages? (?:of |is |at |was )?(?:rs\\.? ?)?([0-9]+(?:\\.[0-9]+)?)"), t);
            if (rate < 0) rate = first(p("\\bat (?:rs\\.? ?)?([0-9]+(?:\\.[0-9]+)?)"), t);
            if (days > 0 && rate > 0 && p("\\b(?:how much|total|altogether|what will|will i (?:get|earn)|come to|comes to|how many rupees|earn|get)\\b").matcher(t).find()) {
                return new EasyIntent(Type.SUM_WAGE, null, null, null, new double[]{rate, days}, false, false, "", null);
            }
        }

        // weight times price
        if (p("\\b(?:grams?|gms?|kilos?|kgs?|kilograms?|half a kilo|quarter kilo)\\b").matcher(t).find()
                && p("\\b(?:how much|cost|costs|price|total|comes to|come to|pay|worth|will it be)\\b").matcher(t).find()) {
            EasyIntent w = weight(t);
            if (w != null) return w;
        }

        // change
        if (n.size() >= 2 && n.size() <= 3 && p("\\bchange\\b|\\bget back\\b|\\bbalance (?:amount|money)\\b|\\bgive back\\b|\\bgive me back\\b").matcher(t).find()
                && p("\\b(?:gave|give|giving|paid|pay|paying|handed|hand|bill|price|costs?|note|rupees?|rs)\\b").matcher(t).find()
                && !p("\\bchange (?:the|my|your|language|voice|volume|wallpaper|name|password|ringtone|settings?|to|it|this|that|mode)\\b").matcher(t).find()) {
            double a = n.get(0), b = n.get(1);
            return new EasyIntent(Type.SUM_CHANGE, null, null, null, new double[]{Math.max(a, b), Math.min(a, b)}, false, false, "", null);
        }
        return null;
    }

    private static EasyIntent weight(String t) {
        double perKilo = first(p("(?:rs\\.? ?)?([0-9]+(?:\\.[0-9]+)?)\\s*(?:rupees? )?(?:a|per|for (?:a|one|1)|the|each) (?:kilo|kg|kilogram)"), t);
        if (perKilo < 0) perKilo = first(p("(?:one|1|a) (?:kilo|kg|kilogram) (?:is|costs?|=|for|at)? ?(?:rs\\.? ?)?([0-9]+(?:\\.[0-9]+)?)"), t);
        if (perKilo < 0) perKilo = first(p("\\b(?:kilo|kg) (?:is|costs?|=|for|at) (?:rs\\.? ?)?([0-9]+(?:\\.[0-9]+)?)"), t);
        if (perKilo <= 0) return null;
        double grams = first(p("([0-9]+(?:\\.[0-9]+)?)\\s*(?:grams?|gms?|g)\\b"), t);
        if (grams < 0) {
            if (p("\\bthree quarters? (?:of a )?(?:kilo|kg)").matcher(t).find()) grams = 750;
            else if (p("\\bhalf (?:a )?(?:kilo|kg)").matcher(t).find()) grams = 500;
            else if (p("\\bquarter (?:of a )?(?:kilo|kg)").matcher(t).find()) grams = 250;
        }
        if (grams < 0) {
            // "2 kilos at 80 a kilo": the number before kilo that is not the price
            Matcher m = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*(?:kilos?|kgs?|kilograms?)(?! (?:is|costs?|=))").matcher(t);
            while (m.find()) {
                double v = Double.parseDouble(m.group(1));
                int before = m.start();
                if (v == perKilo && before > 0) continue;
                if (t.substring(Math.max(0, before - 3), before).trim().matches(".*(?:a|per)$")) continue;
                grams = v * 1000;
                break;
            }
        }
        if (grams <= 0) return null;
        return new EasyIntent(Type.SUM_WEIGHT, null, null, null, new double[]{grams, perKilo}, false, false, "", null);
    }
}
