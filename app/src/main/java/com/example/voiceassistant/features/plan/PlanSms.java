package com.example.voiceassistant.features.plan;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** BUG-26: reads an operator's balance / data-left SMS (Jio, Airtel, Vi, BSNL). Pure. */
final class PlanSms {
    private PlanSms() {}

    private static final int F = Pattern.CASE_INSENSITIVE;

    static final class Info {
        String operator;     // "jio", "airtel", "vi", "bsnl"
        String dataLeft;     // "1.2 GB", "0 MB" (exhausted) or null
        String mainBalance;  // "23.45" rupees or null
        String validity;     // "20-Nov-2026" or null
        long at;
    }

    private static final Pattern SENDER_JIO = Pattern.compile("jio", F);
    private static final Pattern SENDER_AIRTEL = Pattern.compile("airtel|airtl", F);
    private static final Pattern SENDER_VI = Pattern.compile("(?:^|[-_ ])(?:vi|vf)(?:care|info|nfo|ilcare|[-_ ]|$)|vodafone|vicare|idea", F);
    private static final Pattern SENDER_BSNL = Pattern.compile("bsnl", F);
    private static final Pattern BODY_JIO = Pattern.compile("\\b(?:my ?jio|jio)\\b", F);
    private static final Pattern BODY_AIRTEL = Pattern.compile("\\bairtel\\b", F);
    private static final Pattern BODY_VI = Pattern.compile("\\b(?:vi app|vi number|vodafone|vodafone idea|myvi)\\b", F);
    private static final Pattern BODY_BSNL = Pattern.compile("\\bbsnl\\b", F);

    private static final Pattern DATA_A = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(gb|mb|tb)\\s*(?:of\\s+)?(?:\\w+\\s+){0,2}?(?:is |are )?(?:left|remaining|balance|available|unused)\\b", F);
    private static final Pattern DATA_B = Pattern.compile("\\b(?:data|quota|high[- ]speed)\\s+(?:left|remaining|balance|available)\\s*(?:is|:|-)?\\s*(\\d+(?:\\.\\d+)?)\\s*(gb|mb|tb)", F);
    private static final Pattern EXHAUSTED = Pattern.compile("\\bdata\\b[^.]{0,40}\\b(?:exhausted|finished|used up|fully consumed|has been consumed)\\b|\\b100% of (?:your )?(?:daily )?(?:\\d+(?:\\.\\d+)? ?gb )?data\\b", F);
    private static final Pattern MAIN_A = Pattern.compile("(?:main|account|talk\\s*time|tt|prepaid|current|your)?\\s*balance(?: is| of|:|=|-)?\\s*(?:rs\\.?|inr|\\u20B9)\\s*(\\d[\\d,]*(?:\\.\\d+)?)", F);
    private static final Pattern MAIN_B = Pattern.compile("(?:rs\\.?|inr|\\u20B9)\\s*(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:is )?(?:your |the )?(?:main |account |talk\\s*time )?balance", F);
    private static final Pattern VALIDITY = Pattern.compile("valid(?:ity)?(?: till| until| upto| up to| on| expires on| expiry)?\\s*[:\\-]?\\s*(\\d{1,2}[-/ ](?:\\d{1,2}|[A-Za-z]{3,9})[-/ ]\\d{2,4})", F);
    /** Bank balance messages are not the phone plan. */
    private static final Pattern BANK = Pattern.compile("\\ba/c\\b|\\bacct?\\b|account (?:no|number|xx)|\\bxx\\d{3,4}\\b|\\bupi\\b|\\bdebited\\b|\\bcredited\\b|avl\\.? bal|\\bneft\\b|\\bimps\\b", F);

    static String operatorOfSender(String sender) {
        if (sender == null) return null;
        if (SENDER_JIO.matcher(sender).find()) return "jio";
        if (SENDER_AIRTEL.matcher(sender).find()) return "airtel";
        if (SENDER_BSNL.matcher(sender).find()) return "bsnl";
        if (SENDER_VI.matcher(sender).find()) return "vi";
        return null;
    }

    /** From the SIM's operator name ("Jio 4G", "Vodafone Idea", "airtel"). */
    static String operatorOfName(String name) {
        if (name == null) return null;
        String n = name.toLowerCase(Locale.ROOT);
        if (n.contains("jio")) return "jio";
        if (n.contains("airtel")) return "airtel";
        if (n.contains("bsnl") || n.contains("cellone")) return "bsnl";
        if (n.contains("vodafone") || n.contains("idea") || n.matches(".*\\bvi\\b.*")) return "vi";
        return null;
    }

    static Info parse(String sender, String body, long at) {
        if (body == null || body.isEmpty() || BANK.matcher(body).find()) return null;
        String op = operatorOfSender(sender);
        if (op == null) {
            if (BODY_JIO.matcher(body).find()) op = "jio";
            else if (BODY_AIRTEL.matcher(body).find()) op = "airtel";
            else if (BODY_BSNL.matcher(body).find()) op = "bsnl";
            else if (BODY_VI.matcher(body).find()) op = "vi";
        }
        if (op == null) return null;
        Info i = new Info();
        i.operator = op;
        i.at = at;
        Matcher m = DATA_A.matcher(body);
        if (m.find()) i.dataLeft = m.group(1) + " " + m.group(2).toUpperCase(Locale.ROOT);
        else if ((m = DATA_B.matcher(body)).find()) i.dataLeft = m.group(1) + " " + m.group(2).toUpperCase(Locale.ROOT);
        else if (EXHAUSTED.matcher(body).find()) i.dataLeft = "0 MB";
        m = MAIN_A.matcher(body);
        if (m.find()) i.mainBalance = m.group(1).replace(",", "");
        else if ((m = MAIN_B.matcher(body)).find()) i.mainBalance = m.group(1).replace(",", "");
        m = VALIDITY.matcher(body);
        if (m.find()) i.validity = m.group(1);
        if (i.dataLeft == null && i.mainBalance == null && i.validity == null) return null;
        return i;
    }

    static String ussd(String operator) {
        if (operator == null) return null;
        switch (operator) {
            case "jio": return "*333#";
            case "airtel": return "*123#";
            case "vi": return "*199#";
            case "bsnl": return "*123#";
            default: return null;
        }
    }

    static String operatorLabel(String op) {
        switch (op) {
            case "jio": return "Jio";
            case "airtel": return "Airtel";
            case "vi": return "Vi";
            default: return "BSNL";
        }
    }

    /** "2 hours ago", "yesterday", "5 days ago". */
    static String ago(long now, long at, boolean tamil) {
        long min = Math.max(0, (now - at) / 60000);
        if (min < 60) return tamil ? "சற்று முன்" : "a few minutes ago";
        long h = min / 60;
        if (h < 24) return tamil ? h + " மணி நேரம் முன்" : h + (h == 1 ? " hour ago" : " hours ago");
        long d = h / 24;
        if (d == 1) return tamil ? "நேற்று" : "yesterday";
        return tamil ? d + " நாட்கள் முன்" : d + " days ago";
    }
}
